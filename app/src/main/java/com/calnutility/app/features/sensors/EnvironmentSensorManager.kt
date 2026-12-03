package com.calnutility.app.features.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.sqrt

enum class SensorHubTab(val title: String) {
    SOUND("Sound dB"),
    LIGHT("Light (Lux)"),
    EMF("EMF / Metal"),
    GPS("GPS / GNSS"),
    MOTION_ENV("Motion & Env")
}

data class SensorHardwareMeta(
    val supported: Boolean = false,
    val name: String = "Not present",
    val vendor: String = "",
    val maxRange: Float = 0f,
    val resolution: Float = 0f,
    val powerMa: Float = 0f
)

data class EnvironmentSensorState(
    // Light
    val lightMeta: SensorHardwareMeta = SensorHardwareMeta(),
    val lux: Float = 0f,
    val minLux: Float? = null,
    val maxLux: Float? = null,
    val avgLux: Float? = null,
    val luxHistory: List<Float> = emptyList(),
    // EMF / Magnetic Field
    val emfMeta: SensorHardwareMeta = SensorHardwareMeta(),
    val magX: Float = 0f,
    val magY: Float = 0f,
    val magZ: Float = 0f,
    val magTotalUt: Float = 0f,
    val minMagUt: Float? = null,
    val maxMagUt: Float? = null,
    val magAccuracy: Int = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
    val magHistory: List<Float> = emptyList(),
    // Accelerometer
    val accelMeta: SensorHardwareMeta = SensorHardwareMeta(),
    val accelX: Float = 0f,
    val accelY: Float = 0f,
    val accelZ: Float = 0f,
    val accelTotalMs2: Float = 0f,
    val accelPeakG: Float = 0f,
    // Gyroscope
    val gyroMeta: SensorHardwareMeta = SensorHardwareMeta(),
    val gyroX: Float = 0f,
    val gyroY: Float = 0f,
    val gyroZ: Float = 0f,
    // Linear Acceleration
    val linearAccelMeta: SensorHardwareMeta = SensorHardwareMeta(),
    val linX: Float = 0f,
    val linY: Float = 0f,
    val linZ: Float = 0f,
    // Proximity
    val proximityMeta: SensorHardwareMeta = SensorHardwareMeta(),
    val proximityCm: Float = 0f,
    val isProximityNear: Boolean = false,
    // Pressure (Barometer)
    val pressureMeta: SensorHardwareMeta = SensorHardwareMeta(),
    val pressureHpa: Float = 0f,
    val baroAltitudeM: Float = 0f,
    // Step Counter
    val stepMeta: SensorHardwareMeta = SensorHardwareMeta(),
    val stepsSinceBoot: Long? = null
)

private fun Sensor?.toMeta(): SensorHardwareMeta = if (this == null) {
    SensorHardwareMeta(supported = false)
} else {
    SensorHardwareMeta(
        supported = true,
        name = name,
        vendor = vendor,
        maxRange = maximumRange,
        resolution = resolution,
        powerMa = power
    )
}

/**
 * Registers ONLY the hardware sensor(s) required for the currently visible Sensor Hub tab,
 * and unregisters them cleanly whenever switching tabs or leaving RESUMED state.
 */
@Composable
fun rememberEnvironmentSensorState(
    activeTab: SensorHubTab,
    isLive: Boolean,
    resetTrigger: Int
): State<EnvironmentSensorState> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val state = remember {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        mutableStateOf(
            EnvironmentSensorState(
                lightMeta = sm.getDefaultSensor(Sensor.TYPE_LIGHT).toMeta(),
                emfMeta = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD).toMeta(),
                accelMeta = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER).toMeta(),
                gyroMeta = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE).toMeta(),
                linearAccelMeta = sm.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION).toMeta(),
                proximityMeta = sm.getDefaultSensor(Sensor.TYPE_PROXIMITY).toMeta(),
                pressureMeta = sm.getDefaultSensor(Sensor.TYPE_PRESSURE).toMeta(),
                stepMeta = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER).toMeta()
            )
        )
    }

    DisposableEffect(resetTrigger) {
        if (resetTrigger > 0) {
            state.value = state.value.copy(
                minLux = null,
                maxLux = null,
                avgLux = null,
                luxHistory = emptyList(),
                minMagUt = null,
                maxMagUt = null,
                magHistory = emptyList(),
                accelPeakG = 0f
            )
        }
        onDispose {}
    }

    DisposableEffect(context, lifecycleOwner, activeTab, isLive, resetTrigger) {
        if (!isLive || activeTab == SensorHubTab.SOUND || activeTab == SensorHubTab.GPS) {
            return@DisposableEffect onDispose {}
        }

        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        var isRegistered = false
        var lastEmitMs = 0L

        var luxLatest = state.value.lux
        var luxMin = state.value.minLux
        var luxMax = state.value.maxLux
        var luxSum = (state.value.avgLux ?: 0f).toDouble() * state.value.luxHistory.size
        var luxSamples = if (state.value.avgLux != null) state.value.luxHistory.size else 0
        val luxHist = ArrayDeque<Float>(40)
        state.value.luxHistory.takeLast(40).forEach { luxHist.addLast(it) }

        var magX = state.value.magX
        var magY = state.value.magY
        var magZ = state.value.magZ
        var magTotal = state.value.magTotalUt
        var magMin = state.value.minMagUt
        var magMax = state.value.maxMagUt
        val magHist = ArrayDeque<Float>(40)
        state.value.magHistory.takeLast(40).forEach { magHist.addLast(it) }

        var accelX = state.value.accelX
        var accelY = state.value.accelY
        var accelZ = state.value.accelZ
        var accelTotal = state.value.accelTotalMs2
        var accelPeakG = state.value.accelPeakG

        var gyroX = state.value.gyroX
        var gyroY = state.value.gyroY
        var gyroZ = state.value.gyroZ

        var linX = state.value.linX
        var linY = state.value.linY
        var linZ = state.value.linZ

        var proxCm = state.value.proximityCm
        var proxNear = state.value.isProximityNear

        var pressHpa = state.value.pressureHpa
        var baroAltM = state.value.baroAltitudeM
        var steps = state.value.stepsSinceBoot

        fun flushUiState() {
            when (activeTab) {
                SensorHubTab.LIGHT -> {
                    if (luxSamples > 0) {
                        if (luxHist.size >= 40) luxHist.removeFirst()
                        luxHist.addLast(luxLatest)
                        state.value = state.value.copy(
                            lux = luxLatest,
                            minLux = luxMin,
                            maxLux = luxMax,
                            avgLux = (luxSum / luxSamples).toFloat(),
                            luxHistory = luxHist.toList()
                        )
                    }
                }
                SensorHubTab.EMF -> {
                    if (magMin != null) {
                        if (magHist.size >= 40) magHist.removeFirst()
                        magHist.addLast(magTotal)
                        state.value = state.value.copy(
                            magX = magX,
                            magY = magY,
                            magZ = magZ,
                            magTotalUt = magTotal,
                            minMagUt = magMin,
                            maxMagUt = magMax,
                            magHistory = magHist.toList()
                        )
                    }
                }
                SensorHubTab.MOTION_ENV -> {
                    state.value = state.value.copy(
                        accelX = accelX,
                        accelY = accelY,
                        accelZ = accelZ,
                        accelTotalMs2 = accelTotal,
                        accelPeakG = accelPeakG,
                        gyroX = gyroX,
                        gyroY = gyroY,
                        gyroZ = gyroZ,
                        linX = linX,
                        linY = linY,
                        linZ = linZ,
                        proximityCm = proxCm,
                        isProximityNear = proxNear,
                        pressureHpa = pressHpa,
                        baroAltitudeM = baroAltM,
                        stepsSinceBoot = steps
                    )
                }
                else -> {}
            }
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                var forceImmediate = false
                when (event.sensor.type) {
                    Sensor.TYPE_LIGHT -> {
                        val v = event.values[0].coerceAtLeast(0f)
                        luxLatest = v
                        luxSum += v
                        luxSamples += 1
                        luxMin = luxMin?.let { minOf(it, v) } ?: v
                        luxMax = luxMax?.let { maxOf(it, v) } ?: v
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        magX = event.values[0]
                        magY = event.values[1]
                        magZ = event.values[2]
                        magTotal = sqrt(magX * magX + magY * magY + magZ * magZ)
                        magMin = magMin?.let { minOf(it, magTotal) } ?: magTotal
                        magMax = magMax?.let { maxOf(it, magTotal) } ?: magTotal
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        accelX = event.values[0]
                        accelY = event.values[1]
                        accelZ = event.values[2]
                        accelTotal = sqrt(accelX * accelX + accelY * accelY + accelZ * accelZ)
                        accelPeakG = maxOf(accelPeakG, accelTotal / SensorManager.STANDARD_GRAVITY)
                    }
                    Sensor.TYPE_GYROSCOPE -> {
                        gyroX = event.values[0]
                        gyroY = event.values[1]
                        gyroZ = event.values[2]
                    }
                    Sensor.TYPE_LINEAR_ACCELERATION -> {
                        linX = event.values[0]
                        linY = event.values[1]
                        linZ = event.values[2]
                    }
                    Sensor.TYPE_PROXIMITY -> {
                        val prevNear = proxNear
                        proxCm = event.values[0]
                        val maxR = state.value.proximityMeta.maxRange
                        proxNear = proxCm < minOf(maxR, 5f)
                        if (proxNear != prevNear) forceImmediate = true
                    }
                    Sensor.TYPE_PRESSURE -> {
                        pressHpa = event.values[0]
                        baroAltM = SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, pressHpa)
                    }
                    Sensor.TYPE_STEP_COUNTER -> {
                        steps = event.values[0].toLong()
                    }
                }

                val nowMs = SystemClock.elapsedRealtime()
                if (lastEmitMs == 0L || forceImmediate || (nowMs - lastEmitMs) >= 1000L) {
                    lastEmitMs = nowMs
                    flushUiState()
                }
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
                if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
                    state.value = state.value.copy(magAccuracy = accuracy)
                }
            }
        }

        fun registerForTab() {
            if (isRegistered) return
            lastEmitMs = 0L
            val targetTypes = when (activeTab) {
                SensorHubTab.LIGHT -> intArrayOf(Sensor.TYPE_LIGHT)
                SensorHubTab.EMF -> intArrayOf(Sensor.TYPE_MAGNETIC_FIELD)
                SensorHubTab.MOTION_ENV -> intArrayOf(
                    Sensor.TYPE_ACCELEROMETER,
                    Sensor.TYPE_GYROSCOPE,
                    Sensor.TYPE_LINEAR_ACCELERATION,
                    Sensor.TYPE_PROXIMITY,
                    Sensor.TYPE_PRESSURE,
                    Sensor.TYPE_STEP_COUNTER
                )
                else -> intArrayOf()
            }
            targetTypes.forEach { type ->
                sm.getDefaultSensor(type)?.let { sensor ->
                    sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                }
            }
            isRegistered = true
        }

        fun unregisterAll() {
            if (!isRegistered) return
            sm.unregisterListener(listener)
            isRegistered = false
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> registerForTab()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> unregisterAll()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            registerForTab()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregisterAll()
        }
    }

    return state
}

fun classifyLuxLevel(lux: Float): Pair<String, Long> = when {
    lux < 10f -> "Dark / Night" to 0xFF78909C
    lux < 100f -> "Dim Indoor" to 0xFF42A5F5
    lux < 350f -> "Home / Living Room" to 0xFF2ED17A
    lux < 1000f -> "Bright Office / Desk" to 0xFF66BB6A
    lux < 10_000f -> "Overcast Daylight" to 0xFFFFCA28
    else -> "Direct Sunlight" to 0xFFFF9800
}

fun classifyEmfLevel(totalUt: Float, deltaUt: Float?): Pair<String, Long> {
    val value = deltaUt?.let { kotlin.math.abs(it) }
    return if (value != null) {
        when {
            value < 15f -> "Baseline (Minimal Spike)" to 0xFF2ED17A
            value < 60f -> "Weak Metal / Field Near" to 0xFFFFCA28
            value < 180f -> "Strong Metal / EMF" to 0xFFFF9800
            else -> "Very Strong Magnet / Metal" to 0xFFEF5350
        }
    } else {
        when {
            totalUt in 25f..68f -> "Normal Earth Field" to 0xFF2ED17A
            totalUt < 25f || totalUt < 110f -> "Moderate Disturbance" to 0xFFFFCA28
            totalUt < 220f -> "Strong EMF / Metal Near" to 0xFFFF9800
            else -> "Intense Magnetic Field" to 0xFFEF5350
        }
    }
}
