package com.calnutility.app.features.sensors

import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calnutility.app.core.haptics.LocalHapticHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private val AlignedGreen = Color(0xFF2ED17A)

/**
 * Generates a warm, crisp mechanical watch-detent click (no harsh sine beep).
 */
@Composable
private fun rememberWatchClickPlayer(): () -> Unit {
    val pcmSamples = remember {
        val sampleRate = 44100
        val count = (sampleRate * 0.008).toInt() // 8ms tactile click
        ShortArray(count) { i ->
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 650.0)
            // Low-mid wood/detent transient + crisp harmonic
            val wave = 0.7 * sin(2.0 * PI * 720.0 * t) + 0.3 * sin(2.0 * PI * 1550.0 * t)
            (wave * env * 18000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    return remember(pcmSamples) {
        {
            Thread {
                runCatching {
                    val bufBytes = pcmSamples.size * 2
                    val track = AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(44100)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build()
                        )
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .setBufferSizeInBytes(bufBytes)
                        .build()
                    track.write(pcmSamples, 0, pcmSamples.size)
                    track.play()
                    Thread.sleep(22)
                    track.stop()
                    track.release()
                }
            }.start()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompassAndLevelScreen(
    initialTab: Int = 0,
    soundDefault: Boolean = true,
    keepScreenOn: Boolean = true,
    onOpenDrawer: () -> Unit
) {
    val haptics = LocalHapticHelper.current
    val view = LocalView.current
    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab) }
    var soundEnabled by rememberSaveable { mutableStateOf(soundDefault) }
    var showCalibDialog by remember { mutableStateOf(false) }
    val orientation by rememberOrientationState()
    val playTick = rememberWatchClickPlayer()

    DisposableEffect(view, keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (selectedTab == 0) "Compass" else "Level",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        haptics.tap()
                        onOpenDrawer()
                    }) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        haptics.tap()
                        showCalibDialog = true
                    }) {
                        Icon(Icons.Default.Info, contentDescription = "Sensor calibration info")
                    }
                    IconButton(onClick = {
                        haptics.tap()
                        soundEnabled = !soundEnabled
                    }) {
                        Icon(
                            imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = if (soundEnabled) "Mute click sound" else "Enable click sound"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = {
                        haptics.tap()
                        selectedTab = 0
                    },
                    text = { Text("Compass") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = {
                        haptics.tap()
                        selectedTab = 1
                    },
                    text = { Text("Level") }
                )
            }

            if (!orientation.hasRotationSensor && selectedTab == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Compass magnetometer/rotation sensor is not available on this device.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            } else {
                when (selectedTab) {
                    0 -> CompassTab(
                        orientation = orientation,
                        soundEnabled = soundEnabled,
                        playTick = playTick
                    )
                    1 -> LevelerTab(
                        orientation = orientation,
                        soundEnabled = soundEnabled,
                        playTick = playTick
                    )
                }
            }
        }
    }

    if (showCalibDialog) {
        val accText = when (orientation.accuracy) {
            SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> "High Accuracy"
            SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> "Medium Accuracy"
            SensorManager.SENSOR_STATUS_ACCURACY_LOW -> "Low Accuracy"
            else -> "Unreliable"
        }
        AlertDialog(
            onDismissRequest = { showCalibDialog = false },
            title = { Text("Sensor Status: $accText") },
            text = {
                Text(
                    "• Compass: Keep the center arrow straight up and turn your phone (flat or upright in hand) toward a direction. When you meet N / E / S / W, only that direction sector glows green with a click & haptic.\n\n" +
                        "• Level: Auto-switches between Flat Surface and Upright Horizon mode using the gravity sensor directly. Calibrate 0° only works when flat within ±2°."
                )
            },
            confirmButton = {
                TextButton(onClick = { showCalibDialog = false }) { Text("Got it") }
            }
        )
    }
}

/**
 * Precision Compass:
 * - Stationary straight center arrow pointing UP.
 * - Mathematically exact Canvas outer degree & cardinal dial rotating smoothly around exact center (0px offset!).
 * - When exact cardinal (0° N, 90° E, 180° S, 270° W) is met, ONLY that top met direction sector glows green!
 */
@Composable
private fun CompassTab(
    orientation: OrientationState,
    soundEnabled: Boolean,
    playTick: () -> Unit
) {
    val haptics = LocalHapticHelper.current
    val textMeasurer = rememberTextMeasurer()
    val targetDeg = orientation.azimuthDegrees
    val aligned = alignedCardinal(targetDeg)
    val isAligned = aligned != null

    var prevTarget by remember { mutableFloatStateOf(targetDeg) }
    var continuousDeg by remember { mutableFloatStateOf(targetDeg) }
    LaunchedEffect(targetDeg) {
        val diff = targetDeg - prevTarget
        continuousDeg += when {
            diff > 180f -> diff - 360f
            diff < -180f -> diff + 360f
            else -> diff
        }
        prevTarget = targetDeg
    }

    val animatedDialRotation by animateFloatAsState(
        targetValue = -continuousDeg,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "compassDialRotation"
    )

    var lastAligned by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(aligned) {
        if (aligned != null && aligned != lastAligned) {
            withContext(Dispatchers.Main) {
                haptics.heavyTick()
                if (soundEnabled) playTick()
            }
        }
        lastAligned = aligned
    }

    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val surfaceContainerHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val errorColor = MaterialTheme.colorScheme.error
    val accentColor by animateColorAsState(
        targetValue = if (isAligned) AlignedGreen else primary,
        label = "compassAccent"
    )
    val cardinalStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
    val degreeStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .aspectRatio(1f),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerRadius = size.minDimension / 2f - 4.dp.toPx()

                // Base dial background
                drawCircle(
                    color = surfaceContainerHigh.copy(alpha = 0.7f),
                    radius = outerRadius,
                    center = center
                )

                // Sector-only glow at the top direction when exact N/E/S/W is met!
                if (isAligned) {
                    drawArc(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                AlignedGreen.copy(alpha = 0.0f),
                                AlignedGreen.copy(alpha = 0.35f)
                            ),
                            center = center,
                            radius = outerRadius
                        ),
                        startAngle = -108f,
                        sweepAngle = 36f,
                        useCenter = true,
                        topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                        size = Size(outerRadius * 2f, outerRadius * 2f)
                    )
                    drawArc(
                        color = AlignedGreen,
                        startAngle = -108f,
                        sweepAngle = 36f,
                        useCenter = false,
                        topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                        size = Size(outerRadius * 2f, outerRadius * 2f),
                        style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Subtle outer ring
                drawCircle(
                    color = onSurface.copy(alpha = 0.16f),
                    radius = outerRadius,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )

                // Rotating outer compass degree ring + N/E/S/W labels
                rotate(degrees = animatedDialRotation, pivot = center) {
                    for (deg in 0 until 360 step 2) {
                        val isCardinal = deg % 90 == 0
                        val isMajor = deg % 30 == 0
                        val isTen = deg % 10 == 0
                        val tickLen = when {
                            isCardinal -> 18.dp.toPx()
                            isMajor -> 14.dp.toPx()
                            isTen -> 9.dp.toPx()
                            else -> 5.dp.toPx()
                        }
                        val rad = Math.toRadians(deg.toDouble() - 90.0)
                        val rOut = outerRadius - 6.dp.toPx()
                        val rIn = rOut - tickLen
                        val tickColor = when {
                            isCardinal && aligned == cardinalFromDeg(deg) -> AlignedGreen
                            deg == 0 -> errorColor
                            isMajor -> onSurface.copy(alpha = 0.9f)
                            isTen -> onSurface.copy(alpha = 0.45f)
                            else -> onSurface.copy(alpha = 0.18f)
                        }
                        drawLine(
                            color = tickColor,
                            start = Offset(center.x + rIn * cos(rad).toFloat(), center.y + rIn * sin(rad).toFloat()),
                            end = Offset(center.x + rOut * cos(rad).toFloat(), center.y + rOut * sin(rad).toFloat()),
                            strokeWidth = if (isCardinal) 3.dp.toPx() else if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                            cap = StrokeCap.Round
                        )

                        if (isMajor && !isCardinal) {
                            drawDialLabel(
                                textMeasurer = textMeasurer,
                                text = deg.toString(),
                                center = center,
                                radius = outerRadius - 32.dp.toPx(),
                                angleDeg = deg.toDouble() - 90.0,
                                counterRotation = -animatedDialRotation,
                                color = onSurface.copy(alpha = 0.65f),
                                style = degreeStyle
                            )
                        }
                    }

                    // Cardinal labels (only the met one glows green!)
                    drawDialLabel(
                        textMeasurer, "N", center, outerRadius - 36.dp.toPx(), -90.0,
                        -animatedDialRotation, if (aligned == "N") AlignedGreen else errorColor, cardinalStyle
                    )
                    drawDialLabel(
                        textMeasurer, "E", center, outerRadius - 36.dp.toPx(), 0.0,
                        -animatedDialRotation, if (aligned == "E") AlignedGreen else onSurface, cardinalStyle
                    )
                    drawDialLabel(
                        textMeasurer, "S", center, outerRadius - 36.dp.toPx(), 90.0,
                        -animatedDialRotation, if (aligned == "S") AlignedGreen else onSurface, cardinalStyle
                    )
                    drawDialLabel(
                        textMeasurer, "W", center, outerRadius - 36.dp.toPx(), 180.0,
                        -animatedDialRotation, if (aligned == "W") AlignedGreen else onSurface, cardinalStyle
                    )
                }

                // Fixed top lubber marker (exact center.x!)
                drawLine(
                    color = if (isAligned) AlignedGreen else errorColor,
                    start = Offset(center.x, center.y - outerRadius - 6.dp.toPx()),
                    end = Offset(center.x, center.y - outerRadius + 16.dp.toPx()),
                    strokeWidth = 3.5.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Stationary straight center arrow pointing straight UP
                val arrowRadius = outerRadius * 0.42f
                val arrowHead = Path().apply {
                    moveTo(center.x, center.y - arrowRadius)
                    lineTo(center.x - 11.dp.toPx(), center.y - 4.dp.toPx())
                    lineTo(center.x, center.y - 12.dp.toPx())
                    lineTo(center.x + 11.dp.toPx(), center.y - 4.dp.toPx())
                    close()
                }
                drawPath(arrowHead, color = if (isAligned) AlignedGreen else errorColor)

                // Straight shaft
                drawLine(
                    color = if (isAligned) AlignedGreen else onSurface.copy(alpha = 0.85f),
                    start = Offset(center.x, center.y - arrowRadius + 10.dp.toPx()),
                    end = Offset(center.x, center.y + arrowRadius * 0.72f),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = if (isAligned) AlignedGreen else onSurface,
                    radius = 5.5.dp.toPx(),
                    center = center
                )
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${targetDeg.roundToInt()}° ${cardinalLabel(targetDeg)}",
                style = MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = buildString {
                    append(String.format(Locale.US, "%.1f µT", orientation.magneticStrengthUt))
                    if (orientation.isHeldVertically) append(" • Upright Mode")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            if (isAligned) {
                AssistChip(
                    onClick = {},
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = AlignedGreen.copy(alpha = 0.16f),
                        labelColor = AlignedGreen
                    ),
                    label = { Text("Exact $aligned Alignment") }
                )
            } else if (orientation.accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW) {
                AssistChip(
                    onClick = {},
                    leadingIcon = { Icon(Icons.Default.WarningAmber, contentDescription = null) },
                    label = { Text("Low accuracy — wave in figure-8") }
                )
            }
        }
    }
}

private fun cardinalFromDeg(deg: Int): String = when (deg) {
    0 -> "N"
    90 -> "E"
    180 -> "S"
    270 -> "W"
    else -> ""
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDialLabel(
    textMeasurer: TextMeasurer,
    text: String,
    center: Offset,
    radius: Float,
    angleDeg: Double,
    counterRotation: Float,
    color: Color,
    style: TextStyle
) {
    val result = textMeasurer.measure(text, style = style.copy(color = color))
    val rad = Math.toRadians(angleDeg)
    val lx = center.x + radius * cos(rad).toFloat()
    val ly = center.y + radius * sin(rad).toFloat()
    rotate(degrees = counterRotation, pivot = Offset(lx, ly)) {
        drawText(
            textLayoutResult = result,
            topLeft = Offset(lx - result.size.width / 2f, ly - result.size.height / 2f)
        )
    }
}

/**
 * Dual-mode HyperOS/MIUI-style Leveler with exact pixel-aligned center coordinates:
 * - Surface Mode (flat): outer circle + moving eclipse bubble + '+' crosshair + Vertical/Horizontal readouts.
 * - Horizon Mode (upright/vertical): liquid top semicircle + aligned dashed equator at exact center.y + degree readout.
 * - Only turns green + haptic + click when exact 0°.
 */
@Composable
private fun LevelerTab(
    orientation: OrientationState,
    soundEnabled: Boolean,
    playTick: () -> Unit
) {
    val haptics = LocalHapticHelper.current
    var pitchTrim by remember { mutableFloatStateOf(0f) }
    var rollTrim by remember { mutableFloatStateOf(0f) }
    var trimWarning by remember { mutableStateOf<String?>(null) }

    val trueRoll = orientation.surfaceRollDeg
    val truePitch = orientation.surfacePitchDeg
    val roll = (trueRoll - rollTrim).coerceIn(-90f, 90f)
    val pitch = (truePitch - pitchTrim).coerceIn(-90f, 90f)
    val verticalTilt = orientation.verticalTiltDeg

    var isHorizonMode by remember { mutableStateOf(false) }
    val tiltMagnitude = sqrt(trueRoll * trueRoll + truePitch * truePitch)
    LaunchedEffect(tiltMagnitude) {
        if (!isHorizonMode && tiltMagnitude > 45f) isHorizonMode = true
        else if (isHorizonMode && tiltMagnitude < 35f) isHorizonMode = false
    }

    // Exact upright tilt angle relative to nearest vertical/horizontal edge (-45..45°)
    val horizonDeg = remember(verticalTilt) {
        val norm = ((verticalTilt % 360f) + 360f) % 360f
        when {
            norm <= 45f -> norm
            norm <= 135f -> norm - 90f
            norm <= 225f -> norm - 180f
            norm <= 315f -> norm - 270f
            else -> norm - 360f
        }
    }

    val isHorizontalEdge = remember(verticalTilt) {
        val a = abs(verticalTilt)
        a in 45f..135f
    }

    val isHorizAxisZero = roll.roundToInt() == 0
    val isVertAxisZero = pitch.roundToInt() == 0

    val isLevel = if (isHorizonMode) {
        horizonDeg.roundToInt() == 0
    } else {
        isVertAxisZero && isHorizAxisZero
    }

    var wasLevel by remember { mutableStateOf(false) }
    LaunchedEffect(isLevel) {
        if (isLevel && !wasLevel) {
            haptics.heavyTick()
            if (soundEnabled) playTick()
        }
        wasLevel = isLevel
    }

    val onSurface = MaterialTheme.colorScheme.onSurface
    val fillColor by animateColorAsState(
        targetValue = if (isLevel) AlignedGreen else onSurface,
        label = "levelFillColor"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .aspectRatio(1f),
            contentAlignment = Alignment.Center
        ) {
            if (isHorizonMode) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radius = size.minDimension / 2f - 2.dp.toPx()
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val center = Offset(cx, cy)

                    val circlePath = Path().apply {
                        addOval(Rect(cx - radius, cy - radius, cx + radius, cy + radius))
                    }

                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

                    if (isHorizontalEdge) {
                        // Horizontal Edge Mode: top-bottom split with horizontal reference line (—)
                        clipPath(circlePath) {
                            rotate(degrees = -horizonDeg, pivot = center) {
                                drawRect(
                                    color = fillColor.copy(alpha = 0.22f),
                                    topLeft = Offset(cx - radius * 1.5f, cy - radius * 1.5f),
                                    size = Size(radius * 3f, radius * 1.5f)
                                )
                                drawLine(
                                    color = fillColor,
                                    start = Offset(cx - radius * 1.5f, cy),
                                    end = Offset(cx + radius * 1.5f, cy),
                                    strokeWidth = 2.5.dp.toPx()
                                )
                            }
                        }

                        drawLine(
                            color = if (isLevel) AlignedGreen.copy(alpha = 0.85f) else onSurface.copy(alpha = 0.45f),
                            start = Offset(cx - radius + 6.dp.toPx(), cy),
                            end = Offset(cx - 46.dp.toPx(), cy),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = dashEffect
                        )
                        drawLine(
                            color = if (isLevel) AlignedGreen.copy(alpha = 0.85f) else onSurface.copy(alpha = 0.45f),
                            start = Offset(cx + 46.dp.toPx(), cy),
                            end = Offset(cx + radius - 6.dp.toPx(), cy),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = dashEffect
                        )
                    } else {
                        // Vertical Plumb Mode: left-right split with vertical plumb reference line (|)
                        clipPath(circlePath) {
                            rotate(degrees = -horizonDeg, pivot = center) {
                                drawRect(
                                    color = fillColor.copy(alpha = 0.22f),
                                    topLeft = Offset(cx - radius * 1.5f, cy - radius * 1.5f),
                                    size = Size(radius * 1.5f, radius * 3f)
                                )
                                drawLine(
                                    color = fillColor,
                                    start = Offset(cx, cy - radius * 1.5f),
                                    end = Offset(cx, cy + radius * 1.5f),
                                    strokeWidth = 2.5.dp.toPx()
                                )
                            }
                        }

                        drawLine(
                            color = if (isLevel) AlignedGreen.copy(alpha = 0.85f) else onSurface.copy(alpha = 0.45f),
                            start = Offset(cx, cy - radius + 6.dp.toPx()),
                            end = Offset(cx, cy - 46.dp.toPx()),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = dashEffect
                        )
                        drawLine(
                            color = if (isLevel) AlignedGreen.copy(alpha = 0.85f) else onSurface.copy(alpha = 0.45f),
                            start = Offset(cx, cy + 46.dp.toPx()),
                            end = Offset(cx, cy + radius - 6.dp.toPx()),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = dashEffect
                        )
                    }

                    drawCircle(
                        color = fillColor,
                        radius = radius,
                        center = center,
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                }

                Text(
                    text = "${horizonDeg.roundToInt()}°",
                    fontSize = 54.sp,
                    fontWeight = FontWeight.Light,
                    color = if (isLevel) AlignedGreen else onSurface
                )
            } else {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radius = size.minDimension / 2f - 2.dp.toPx()
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val center = Offset(cx, cy)

                    val circlePath = Path().apply {
                        addOval(Rect(cx - radius, cy - radius, cx + radius, cy + radius))
                    }

                    if (!isLevel) {
                        val maxAngle = 35f
                        val dx = (roll / maxAngle).coerceIn(-1f, 1f) * radius * 0.75f
                        val dy = (pitch / maxAngle).coerceIn(-1f, 1f) * radius * 0.75f
                        clipPath(circlePath) {
                            drawCircle(
                                color = onSurface,
                                radius = radius,
                                center = Offset(cx + dx, cy + dy)
                            )
                        }
                    }

                    drawCircle(
                        color = fillColor,
                        radius = radius,
                        center = center,
                        style = Stroke(width = 2.5.dp.toPx())
                    )

                    val crossLen = 14.dp.toPx()
                    val hColor = if (isLevel || isHorizAxisZero) AlignedGreen else onSurface.copy(alpha = 0.85f)
                    val vColor = if (isLevel || isVertAxisZero) AlignedGreen else onSurface.copy(alpha = 0.85f)
                    drawLine(
                        color = hColor,
                        start = Offset(cx - crossLen, cy),
                        end = Offset(cx + crossLen, cy),
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = vColor,
                        start = Offset(cx, cy - crossLen),
                        end = Offset(cx, cy + crossLen),
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isHorizonMode) {
                Text(
                    text = when {
                        isLevel && isHorizontalEdge -> "Horizontally Level"
                        isLevel -> "Vertically Level"
                        isHorizontalEdge -> "Horizontal Edge Tilt"
                        else -> "Vertical Plumb Tilt"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isLevel) AlignedGreen else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Always show BOTH X (Horizontal) and Y (Vertical) degrees in both modes!
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Vertical (Y)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${pitch.roundToInt()}°",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Light,
                        color = if (isLevel || (!isHorizonMode && isVertAxisZero) || (isHorizonMode && !isHorizontalEdge && isLevel)) AlignedGreen else onSurface
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Horizontal (X)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${roll.roundToInt()}°",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Light,
                        color = if (isLevel || (!isHorizonMode && isHorizAxisZero) || (isHorizonMode && isHorizontalEdge && isLevel)) AlignedGreen else onSurface
                    )
                }
            }

            trimWarning?.let { warn ->
                Text(
                    text = warn,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {
                    haptics.tap()
                    if (abs(trueRoll) <= 2f && abs(truePitch) <= 2f) {
                        rollTrim = trueRoll
                        pitchTrim = truePitch
                        trimWarning = null
                    } else {
                        trimWarning = "Place phone flat on a level surface first to calibrate."
                    }
                }) {
                    Text("Calibrate 0°")
                }
                OutlinedButton(onClick = {
                    haptics.tap()
                    pitchTrim = 0f
                    rollTrim = 0f
                    trimWarning = null
                }) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("True 0°")
                }
            }
        }
    }
}
