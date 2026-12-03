package com.calnutility.app.features.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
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
    SOUND("Sound"),
    LIGHT("Light"),
    EMF("EMF"),
    GPS("GPS"),
    MOTION_ENV("Motion")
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

    DisposableEffect(context, lifecycleOwner, activeTab, isLive) {
        if (!isLive || activeTab == SensorHubTab.SOUND || activeTab == SensorHubTab.GPS) {
            return@DisposableEffect onDispose {}
        }

        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        var isRegistered = false
        var luxSum = 0.0
        var luxSamples = 0
        val luxHist = ArrayDeque<Float>(40)
        state.value.luxHistory.takeLast(40).forEach { luxHist.addLast(it) }

        val magHist = ArrayDeque<Float>(40)
        state.value.magHistory.takeLast(40).forEach { magHist.addLast(it) }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_LIGHT -> {
                        val v = event.values[0].coerceAtLeast(0f)
                        luxSum += v
                        luxSamples += 1
                        if (luxHist.size >= 40) luxHist.removeFirst()
                        luxHist.addLast(v)
                        val curMin = state.value.minLux
                        val curMax = state.value.maxLux
                        state.value = state.value.copy(
                            lux = v,
                            minLux = if (curMin == null) v else minOf(curMin, v),
                            maxLux = if (curMax == null) v else maxOf(curMax, v),
                            avgLux = (luxSum / luxSamples).toFloat(),
                            luxHistory = luxHist.toList()
                        )
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        val x = event.values[0]
                        val y = event.values[1]
                        val z = event.values[2]
                        val total = sqrt(x * x + y * y + z * z)
                        if (magHist.size >= 40) magHist.removeFirst()
                        magHist.addLast(total)
                        val curMin = state.value.minMagUt
                        val curMax = state.value.maxMagUt
                        state.value = state.value.copy(
                            magX = x,
                            magY = y,
                            magZ = z,
                            magTotalUt = total,
                            minMagUt = if (curMin == null) total else minOf(curMin, total),
                            maxMagUt = if (curMax == null) total else maxOf(curMax, total),
                            magHistory = magHist.toList()
                        )
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        val x = event.values[0]
                        val y = event.values[1]
                        val z = event.values[2]
                        val mag = sqrt(x * x + y * y + z * z)
                        val g = mag / SensorManager.STANDARD_GRAVITY
                        state.value = state.value.copy(
                            accelX = x,
                            accelY = y,
                            accelZ = z,
                            accelTotalMs2 = mag,
                            accelPeakG = maxOf(state.value.accelPeakG, g)
                        )
                    }
                    Sensor.TYPE_GYROSCOPE -> {
                        state.value = state.value.copy(
                            gyroX = event.values[0],
                            gyroY = event.values[1],
                            gyroZ = event.values[2]
                        )
                    }
                    Sensor.TYPE_LINEAR_ACCELERATION -> {
                        state.value = state.value.copy(
                            linX = event.values[0],
                            linY = event.values[1],
                            linZ = event.values[2]
                        )
                    }
                    Sensor.TYPE_PROXIMITY -> {
                        val cm = event.values[0]
                        val maxR = state.value.proximityMeta.maxRange
                        val near = cm < minOf(maxR, 5f)
                        state.value = state.value.copy(
                            proximityCm = cm,
                            isProximityNear = near
                        )
                    }
                    Sensor.TYPE_PRESSURE -> {
                        val hpa = event.values[0]
                        val alt = SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, hpa)
                        state.value = state.value.copy(
                            pressureHpa = hpa,
                            baroAltitudeM = alt
                        )
                    }
                    Sensor.TYPE_STEP_COUNTER -> {
                        state.value = state.value.copy(
                            stepsSinceBoot = event.values[0].toLong()
                        )
                    }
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
                    sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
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
