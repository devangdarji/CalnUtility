package com.calnutility.app.features.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class OrientationState(
    val azimuthDegrees: Float = 0f,
    // Pure gravity-derived angles (unaffected by magnetic interference)
    val surfaceRollDeg: Float = 0f,
    val surfacePitchDeg: Float = 0f,
    val verticalTiltDeg: Float = 0f,
    val magneticStrengthUt: Float = 0f,
    val accuracy: Int = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
    val hasRotationSensor: Boolean = true,
    val hasGravitySensor: Boolean = true
)

@Composable
fun rememberOrientationState(): State<OrientationState> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(OrientationState()) }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val gravitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnetSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        val rotationMatrix = FloatArray(9)
        val adjustedMatrix = FloatArray(9)
        val orientationAngles = FloatArray(3)
        val lastAccel = FloatArray(3)
        val lastMagnet = FloatArray(3)
        var hasAccel = false
        var hasMagnet = false

        var smoothSin = 0.0
        var smoothCos = 1.0
        var initializedAzimuth = false

        var smoothRoll = 0f
        var smoothPitch = 0f
        var smoothVertical = 0f
        var initializedGravity = false

        fun updateCompassFromMatrix() {
            @Suppress("DEPRECATION")
            val displayRotation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.display?.rotation ?: Surface.ROTATION_0
            } else {
                (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
                    .defaultDisplay.rotation
            }

            when (displayRotation) {
                Surface.ROTATION_90 -> SensorManager.remapCoordinateSystem(
                    rotationMatrix, SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X, adjustedMatrix
                )
                Surface.ROTATION_180 -> SensorManager.remapCoordinateSystem(
                    rotationMatrix, SensorManager.AXIS_MINUS_X, SensorManager.AXIS_MINUS_Y, adjustedMatrix
                )
                Surface.ROTATION_270 -> SensorManager.remapCoordinateSystem(
                    rotationMatrix, SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X, adjustedMatrix
                )
                else -> SensorManager.remapCoordinateSystem(
                    rotationMatrix, SensorManager.AXIS_X, SensorManager.AXIS_Y, adjustedMatrix
                )
            }

            SensorManager.getOrientation(adjustedMatrix, orientationAngles)
            val azimuthRad = orientationAngles[0].toDouble()
            val alpha = 0.16
            if (!initializedAzimuth) {
                smoothSin = sin(azimuthRad)
                smoothCos = cos(azimuthRad)
                initializedAzimuth = true
            } else {
                smoothSin += alpha * (sin(azimuthRad) - smoothSin)
                smoothCos += alpha * (cos(azimuthRad) - smoothCos)
            }
            val smoothAzimuthDeg = ((Math.toDegrees(atan2(smoothSin, smoothCos)).toFloat()) + 360f) % 360f

            state.value = state.value.copy(azimuthDegrees = smoothAzimuthDeg)
        }

        fun updateLevelFromGravity(gx: Float, gy: Float, gz: Float) {
            // Pure accelerometer/gravity tilt angles (resistant to magnetic tricks)
            val norm = sqrt(gx * gx + gy * gy + gz * gz).coerceAtLeast(0.001f)
            val nx = gx / norm
            val ny = gy / norm
            val nz = gz / norm

            // Flat surface: roll (left-right X), pitch (front-back Y)
            val rawRoll = Math.toDegrees(atan2(-nx.toDouble(), sqrt((ny * ny + nz * nz).toDouble()))).toFloat()
            val rawPitch = Math.toDegrees(atan2(ny.toDouble(), sqrt((nx * nx + nz * nz).toDouble()))).toFloat()
            // Vertical plumb: how far off from upright 90° (when holding phone vertically)
            val rawVertical = Math.toDegrees(atan2(nx.toDouble(), ny.toDouble())).toFloat()

            val alpha = 0.2f
            if (!initializedGravity) {
                smoothRoll = rawRoll
                smoothPitch = rawPitch
                smoothVertical = rawVertical
                initializedGravity = true
            } else {
                smoothRoll += alpha * (rawRoll - smoothRoll)
                smoothPitch += alpha * (rawPitch - smoothPitch)
                smoothVertical += alpha * (rawVertical - smoothVertical)
            }

            state.value = state.value.copy(
                surfaceRollDeg = smoothRoll,
                surfacePitchDeg = smoothPitch,
                verticalTiltDeg = smoothVertical
            )
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                        updateCompassFromMatrix()
                    }
                    Sensor.TYPE_GRAVITY -> {
                        updateLevelFromGravity(event.values[0], event.values[1], event.values[2])
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        System.arraycopy(event.values, 0, lastAccel, 0, 3)
                        hasAccel = true
                        if (gravitySensor == null) {
                            updateLevelFromGravity(lastAccel[0], lastAccel[1], lastAccel[2])
                        }
                        if (rotationSensor == null && hasMagnet) {
                            if (SensorManager.getRotationMatrix(rotationMatrix, null, lastAccel, lastMagnet)) {
                                updateCompassFromMatrix()
                            }
                        }
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        System.arraycopy(event.values, 0, lastMagnet, 0, 3)
                        hasMagnet = true
                        val strength = sqrt(
                            lastMagnet[0] * lastMagnet[0] +
                                lastMagnet[1] * lastMagnet[1] +
                                lastMagnet[2] * lastMagnet[2]
                        )
                        state.value = state.value.copy(magneticStrengthUt = strength)
                        if (rotationSensor == null && hasAccel) {
                            if (SensorManager.getRotationMatrix(rotationMatrix, null, lastAccel, lastMagnet)) {
                                updateCompassFromMatrix()
                            }
                        }
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
                if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD || sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                    state.value = state.value.copy(accuracy = accuracy)
                }
            }
        }

        if (rotationSensor != null) {
            sensorManager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_GAME)
        } else if (accelSensor != null && magnetSensor != null) {
            sensorManager.registerListener(listener, accelSensor, SensorManager.SENSOR_DELAY_GAME)
            sensorManager.registerListener(listener, magnetSensor, SensorManager.SENSOR_DELAY_GAME)
        } else {
            state.value = state.value.copy(hasRotationSensor = false)
        }

        if (gravitySensor != null) {
            sensorManager.registerListener(listener, gravitySensor, SensorManager.SENSOR_DELAY_GAME)
        } else if (accelSensor != null) {
            sensorManager.registerListener(listener, accelSensor, SensorManager.SENSOR_DELAY_GAME)
        } else {
            state.value = state.value.copy(hasGravitySensor = false)
        }

        if (magnetSensor != null) {
            sensorManager.registerListener(listener, magnetSensor, SensorManager.SENSOR_DELAY_UI)
        }

        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    return state
}

fun cardinalLabel(azimuth: Float): String = when (azimuth) {
    in 22.5f..<67.5f -> "NE"
    in 67.5f..<112.5f -> "E"
    in 112.5f..<157.5f -> "SE"
    in 157.5f..<202.5f -> "S"
    in 202.5f..<247.5f -> "SW"
    in 247.5f..<292.5f -> "W"
    in 292.5f..<337.5f -> "NW"
    else -> "N"
}

fun alignedCardinal(azimuth: Float, toleranceDeg: Float = 1.5f): String? {
    val normalized = ((azimuth % 360f) + 360f) % 360f
    return when {
        normalized <= toleranceDeg || normalized >= 360f - toleranceDeg -> "N"
        abs(normalized - 90f) <= toleranceDeg -> "E"
        abs(normalized - 180f) <= toleranceDeg -> "S"
        abs(normalized - 270f) <= toleranceDeg -> "W"
        else -> null
    }
}
