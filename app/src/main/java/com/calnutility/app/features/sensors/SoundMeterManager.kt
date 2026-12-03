package com.calnutility.app.features.sensors

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.tan

private const val DEFAULT_MIC_SPL_REF_DB = 114.0f

data class SoundMeterState(
    val isListening: Boolean = false,
    val hasPermission: Boolean = false,
    val currentDba: Float = 0f,
    val rawDbfs: Float = -90f,
    val minDba: Float? = null,
    val maxDba: Float? = null,
    val avgDba: Float? = null,
    val audioSourceLabel: String = "Idle",
    val sampleRateHz: Int = 44100,
    val history: List<Float> = emptyList(),
    val errorMessage: String? = null
)

/**
 * IEC 61672-1 A-weighting filter built from exact bilinear-transformed 1st-order
 * sections matching the standard poles (20.6, 107.7, 737.9, 12194.2 Hz) and
 * normalized analytically to 0.00 dB at 1000 Hz for the active sample rate.
 */
private class AWeightingFilter(sampleRate: Int) {
    private class FirstOrderSection(
        private val b0: Float,
        private val b1: Float,
        private val a1: Float
    ) {
        private var xPrev = 0f
        private var yPrev = 0f

        fun process(x: Float): Float {
            val y = b0 * x + b1 * xPrev + a1 * yPrev
            xPrev = x
            yPrev = y
            return y
        }

        fun magnitudeAt(omega: Double): Double {
            val cosW = cos(omega)
            val sinW = sin(omega)
            val numRe = b0 + b1 * cosW
            val numIm = -b1 * sinW
            val denRe = 1.0 - a1 * cosW
            val denIm = a1 * sinW
            return hypot(numRe, numIm) / hypot(denRe, denIm).coerceAtLeast(1e-12)
        }
    }

    private val sections: List<FirstOrderSection>
    private val invGain1k: Float

    init {
        val fs = sampleRate.toDouble().coerceAtLeast(8000.0)
        fun hpf(fc: Double): FirstOrderSection {
            val k = tan(PI * fc / fs)
            val norm = 1.0 / (1.0 + k)
            val a1 = (1.0 - k) * norm
            return FirstOrderSection(norm.toFloat(), (-norm).toFloat(), a1.toFloat())
        }

        fun lpf(fc: Double): FirstOrderSection {
            val k = tan(PI * fc / fs)
            val norm = 1.0 / (1.0 + k)
            val b = k * norm
            val a1 = (1.0 - k) * norm
            return FirstOrderSection(b.toFloat(), b.toFloat(), a1.toFloat())
        }

        sections = listOf(
            hpf(20.598997),
            hpf(20.598997),
            hpf(107.65265),
            hpf(737.86223),
            lpf(12194.217),
            lpf(12194.217)
        )

        val omega1k = 2.0 * PI * 1000.0 / fs
        var mag1k = 1.0
        for (sec in sections) {
            mag1k *= sec.magnitudeAt(omega1k)
        }
        invGain1k = (1.0 / mag1k.coerceAtLeast(1e-9)).toFloat()
    }

    fun process(sample: Float): Float {
        var x = sample
        for (sec in sections) {
            x = sec.process(x)
        }
        return x * invGain1k
    }
}

fun hasAudioPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

/**
 * Lifecycle-safe microphone dB(A) meter. Keeps all PCM buffers strictly in RAM,
 * disables AGC where OEM hardware allows UNPROCESSED/VOICE_RECOGNITION, and
 * tears down AudioRecord immediately on pause/tab switch.
 */
@Composable
fun rememberSoundMeterState(
    active: Boolean,
    enabled: Boolean,
    calibrationOffsetDb: Float,
    resetTrigger: Int
): State<SoundMeterState> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state = remember {
        mutableStateOf(SoundMeterState(hasPermission = hasAudioPermission(context)))
    }

    DisposableEffect(resetTrigger) {
        if (resetTrigger > 0) {
            state.value = state.value.copy(
                minDba = null,
                maxDba = null,
                avgDba = null,
                history = emptyList()
            )
        }
        onDispose {}
    }

    DisposableEffect(context, lifecycleOwner, active, enabled, calibrationOffsetDb, resetTrigger) {
        val granted = hasAudioPermission(context)
        if (!active || !enabled || !granted) {
            state.value = state.value.copy(
                isListening = false,
                hasPermission = granted,
                errorMessage = if (!granted && active && enabled) "Microphone permission needed" else null
            )
            return@DisposableEffect onDispose {}
        }

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        var readerJob: Job? = null
        var isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)

        fun stopCapture() {
            readerJob?.cancel()
            readerJob = null
            state.value = state.value.copy(isListening = false)
        }

        fun startCapture() {
            if (readerJob?.isActive == true) return
            readerJob = scope.launch {
                val sampleRate = 44100
                val minBufBytes = AudioRecord.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBufBytes <= 0) {
                    withContext(Dispatchers.Main) {
                        state.value = state.value.copy(
                            isListening = false,
                            errorMessage = "AudioRecord not supported at 44.1 kHz"
                        )
                    }
                    return@launch
                }

                val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                val supportsUnprocessed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                    audioManager.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"

                val candidateSources = buildList {
                    if (supportsUnprocessed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        add(MediaRecorder.AudioSource.UNPROCESSED to "Unprocessed Mic")
                    }
                    add(MediaRecorder.AudioSource.VOICE_RECOGNITION to "Raw Voice Mic")
                    add(MediaRecorder.AudioSource.MIC to "Standard Mic")
                }

                val frameSizeSamples = 2048 // ~46.4 ms per frame
                val bufferBytes = maxOf(minBufBytes * 2, frameSizeSamples * 2 * 2)

                var recorder: AudioRecord? = null
                var sourceLabel = "Mic"
                for ((src, label) in candidateSources) {
                    val attempt = runCatching {
                        AudioRecord(
                            src,
                            sampleRate,
                            AudioFormat.CHANNEL_IN_MONO,
                            AudioFormat.ENCODING_PCM_16BIT,
                            bufferBytes
                        )
                    }.getOrNull()
                    if (attempt != null && attempt.state == AudioRecord.STATE_INITIALIZED) {
                        recorder = attempt
                        sourceLabel = label
                        break
                    } else {
                        attempt?.release()
                    }
                }

                if (recorder == null) {
                    withContext(Dispatchers.Main) {
                        state.value = state.value.copy(
                            isListening = false,
                            errorMessage = "Could not initialize microphone"
                        )
                    }
                    return@launch
                }

                val filter = AWeightingFilter(sampleRate)
                val shortBuf = ShortArray(frameSizeSamples)
                val hist = ArrayDeque<Float>(40)
                state.value.history.takeLast(40).forEach { hist.addLast(it) }

                var minVal = state.value.minDba
                var maxVal = state.value.maxDba
                var sumVal = (state.value.avgDba ?: 0f) * hist.size.toFloat()
                var sampleCount = if (state.value.avgDba != null) hist.size else 0

                // FAST time-weighting constant (125 ms) for peak tracking + 1s UI/graph cadence
                var smoothedSqNorm = -1.0
                var lastUiEmitMs = 0L
                var winRawPowerSum = 0.0
                var winWeightedPowerSum = 0.0
                var winFrames = 0

                try {
                    recorder.startRecording()
                    withContext(Dispatchers.Main) {
                        state.value = state.value.copy(
                            isListening = true,
                            hasPermission = true,
                            audioSourceLabel = sourceLabel,
                            sampleRateHz = sampleRate,
                            errorMessage = null
                        )
                    }

                    while (isActive) {
                        val read = recorder.read(shortBuf, 0, frameSizeSamples)
                        if (read <= 0) continue

                        // Remove DC bias for raw dBFS while running IEC A-weighting for dBA
                        var dcSum = 0.0
                        for (i in 0 until read) {
                            dcSum += shortBuf[i]
                        }
                        val dcMean = dcSum / read

                        var rawSqSum = 0.0
                        var weightedSqSum = 0.0
                        for (i in 0 until read) {
                            val rawNorm = (shortBuf[i] - dcMean) / 32768.0
                            rawSqSum += rawNorm * rawNorm
                            val w = filter.process((shortBuf[i] / 32768.0).toFloat()).toDouble()
                            weightedSqSum += w * w
                        }

                        val rawMeanSq = (rawSqSum / read).coerceAtLeast(1e-12)
                        val framePower = (weightedSqSum / read).coerceAtLeast(1e-12)
                        val dtSec = read.toDouble() / sampleRate.toDouble()
                        val alpha = 1.0 - kotlin.math.exp(-dtSec / 0.125)
                        smoothedSqNorm = if (smoothedSqNorm < 0.0) {
                            framePower
                        } else {
                            smoothedSqNorm + alpha * (framePower - smoothedSqNorm)
                        }

                        val fastDbA = ((10.0 * log10(smoothedSqNorm.coerceAtLeast(1e-12))).toFloat() +
                            DEFAULT_MIC_SPL_REF_DB + calibrationOffsetDb).coerceIn(15f, 130f)

                        minVal = minVal?.let { minOf(it, fastDbA) } ?: fastDbA
                        maxVal = maxVal?.let { maxOf(it, fastDbA) } ?: fastDbA

                        winRawPowerSum += rawMeanSq
                        winWeightedPowerSum += framePower
                        winFrames += 1

                        val nowMs = SystemClock.elapsedRealtime()
                        if (lastUiEmitMs == 0L || (nowMs - lastUiEmitMs) >= 1000L) {
                            lastUiEmitMs = nowMs
                            val winRawRms = kotlin.math.sqrt((winRawPowerSum / winFrames).coerceAtLeast(1e-12))
                            val rawDbfs = (20.0 * log10(winRawRms)).toFloat().coerceIn(-96f, 0f)
                            val winLeqDbfs = 10.0 * log10((winWeightedPowerSum / winFrames).coerceAtLeast(1e-12))
                            val leqDbA = (winLeqDbfs.toFloat() + DEFAULT_MIC_SPL_REF_DB + calibrationOffsetDb)
                                .coerceIn(15f, 130f)

                            winRawPowerSum = 0.0
                            winWeightedPowerSum = 0.0
                            winFrames = 0

                            sumVal += leqDbA
                            sampleCount += 1

                            if (hist.size >= 40) hist.removeFirst()
                            hist.addLast(leqDbA)

                            val nextSnapshot = state.value.copy(
                                isListening = true,
                                currentDba = leqDbA,
                                rawDbfs = rawDbfs,
                                minDba = minVal,
                                maxDba = maxVal,
                                avgDba = (sumVal / sampleCount.coerceAtLeast(1)),
                                history = hist.toList(),
                                errorMessage = null
                            )
                            withContext(Dispatchers.Main) {
                                state.value = nextSnapshot
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        state.value = state.value.copy(
                            isListening = false,
                            errorMessage = e.message ?: "Mic stream interrupted"
                        )
                    }
                } finally {
                    runCatching { recorder.stop() }
                    runCatching { recorder.release() }
                }
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isResumed = true
                    startCapture()
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    isResumed = false
                    stopCapture()
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (isResumed) startCapture()

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            stopCapture()
            scope.cancel()
        }
    }

    return state
}

fun classifySoundLevel(dbA: Float): Pair<String, Long> = when {
    dbA < 35f -> "Whisper Quiet" to 0xFF2ED17A
    dbA < 55f -> "Quiet Room / Office" to 0xFF34A853
    dbA < 70f -> "Normal Conversation" to 0xFFFBBC04
    dbA < 85f -> "Busy Traffic / Loud" to 0xFFFF9800
    else -> "Hearing Risk (>85 dBA)" to 0xFFEF5350
}

fun formatCalibrationSign(offset: Float): String =
    if (abs(offset) < 0.05f) "0.0 dB"
    else if (offset > 0f) String.format(java.util.Locale.US, "+%.1f dB", offset)
    else String.format(java.util.Locale.US, "%.1f dB", offset)
