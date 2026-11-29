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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class OrientationState(
    val azimuthDegrees: Float = 0f,
    val pitchDegrees: Float = 0f,
    val rollDegrees: Float = 0f,
    val magneticStrengthUt: Float = 0f,
    val accuracy: Int = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
    val hasRotationSensor: Boolean = true
)

@Composable
fun rememberOrientationState(): State<OrientationState> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(OrientationState()) }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnetSensor = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        val rotationMatrix = FloatArray(9)
        val adjustedMatrix = FloatArray(9)
        val orientationAngles = FloatArray(3)
        val lastAccel = FloatArray(3)
        val lastMagnet = FloatArray(3)
        var hasAccel = false
        var hasMagnet = false

        // Circular vector smoothing (sin/cos) avoids 359° -> 0° wraparound glitches
        var smoothSin = 0.0
        var smoothCos = 1.0
        var initializedAzimuth = false
        var smoothedPitch = 0f
        var smoothedRoll = 0f

        fun updateFromMatrix() {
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
            val alpha = 0.18
            if (!initializedAzimuth) {
                smoothSin = sin(azimuthRad)
                smoothCos = cos(azimuthRad)
                initializedAzimuth = true
            } else {
                smoothSin += alpha * (sin(azimuthRad) - smoothSin)
                smoothCos += alpha * (cos(azimuthRad) - smoothCos)
            }

            val smoothAzimuthDeg = ((Math.toDegrees(atan2(smoothSin, smoothCos)).toFloat()) + 360f) % 360f
            val rawPitch = Math.toDegrees(orientationAngles[1].toDouble()).toFloat()
            val rawRoll = Math.toDegrees(orientationAngles[2].toDouble()).toFloat()

            smoothedPitch += 0.22f * (rawPitch - smoothedPitch)
            smoothedRoll += 0.22f * (rawRoll - smoothedRoll)

            state.value = state.value.copy(
                azimuthDegrees = smoothAzimuthDeg,
                pitchDegrees = smoothedPitch,
                rollDegrees = smoothedRoll
            )
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                        updateFromMatrix()
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        System.arraycopy(event.values, 0, lastAccel, 0, 3)
                        hasAccel = true
                        if (rotationSensor == null && hasMagnet) {
                            if (SensorManager.getRotationMatrix(rotationMatrix, null, lastAccel, lastMagnet)) {
                                updateFromMatrix()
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
                                updateFromMatrix()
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

/**
 * Returns the aligned cardinal direction name ("N", "E", "S", "W") if within [toleranceDeg], or null.
 */
fun alignedCardinal(azimuth: Float, toleranceDeg: Float = 1.5f): String? {
    val normalized = ((azimuth % 360f) + 360f) % 360f
    return when {
        normalized <= toleranceDeg || normalized >= 360f - toleranceDeg -> "N"
        kotlin.math.abs(normalized - 90f) <= toleranceDeg -> "E"
        kotlin.math.abs(normalized - 180f) <= toleranceDeg -> "S"
        kotlin.math.abs(normalized - 270f) <= toleranceDeg -> "W"
        else -> null
    }
}
