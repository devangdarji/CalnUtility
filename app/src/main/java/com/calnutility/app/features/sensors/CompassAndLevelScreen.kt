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
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calnutility.app.R
import com.calnutility.app.core.haptics.LocalHapticHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private val AlignedGreen = Color(0xFF2ED17A)

/**
 * Generates a crisp, subtle quartz-style mechanical tick sound using AudioTrack.
 */
@Composable
private fun rememberMechanicalTickPlayer(): () -> Unit {
    val pcmSamples = remember {
        val sampleRate = 44100
        val count = (sampleRate * 0.010).toInt() // 10ms crisp tick
        ShortArray(count) { i ->
            val t = i.toDouble() / sampleRate
            val env = kotlin.math.exp(-t * 480.0)
            val wave = sin(2.0 * PI * 2100.0 * t) + 0.4 * sin(2.0 * PI * 4200.0 * t)
            (wave * env * 13000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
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
                    Thread.sleep(24)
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
    onOpenDrawer: () -> Unit
) {
    val haptics = LocalHapticHelper.current
    var selectedTab by remember { mutableIntStateOf(initialTab) }
    var soundEnabled by remember { mutableStateOf(soundDefault) }
    var showCalibDialog by remember { mutableStateOf(false) }
    val orientation by rememberOrientationState()
    val playTick = rememberMechanicalTickPlayer()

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
                            contentDescription = if (soundEnabled) "Mute tick sound" else "Enable tick sound"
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
                    "• Compass: Wave your phone in a figure-8 motion away from magnets, metal desks, or magnetic cases to calibrate.\n\n" +
                        "• Level: Automatically switches between Surface (flat) and Horizon (upright) modes using the gravity sensor directly so magnets cannot trick it. Calibrate 0° only engages when the phone is placed flat (within ±2°)."
                )
            },
            confirmButton = {
                TextButton(onClick = { showCalibDialog = false }) { Text("Got it") }
            }
        )
    }
}

@Composable
private fun CompassTab(
    orientation: OrientationState,
    soundEnabled: Boolean,
    playTick: () -> Unit
) {
    val haptics = LocalHapticHelper.current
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

    val animatedRotation by animateFloatAsState(
        targetValue = -continuousDeg,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "compassRoseRotation"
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
    val accentColor by animateColorAsState(
        targetValue = if (isAligned) AlignedGreen else primary,
        label = "compassAccent"
    )
    val errorColor = MaterialTheme.colorScheme.error
    val roseTint by animateColorAsState(
        targetValue = if (isAligned) AlignedGreen else MaterialTheme.colorScheme.onBackground,
        label = "roseTint"
    )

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
                val radius = size.minDimension / 2f
                drawCircle(
                    color = if (isAligned) AlignedGreen.copy(alpha = 0.08f) else Color.Transparent,
                    radius = radius * 0.96f
                )
                drawCircle(
                    color = if (isAligned) AlignedGreen.copy(alpha = 0.7f) else primary.copy(alpha = 0.25f),
                    radius = radius * 0.96f,
                    style = Stroke(width = if (isAligned) 4.dp.toPx() else 2.dp.toPx())
                )
                drawLine(
                    color = if (isAligned) AlignedGreen else errorColor,
                    start = Offset(center.x, 2.dp.toPx()),
                    end = Offset(center.x, 22.dp.toPx()),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            Image(
                painter = painterResource(id = R.drawable.mbcompass_rose),
                contentDescription = "Compass Rose",
                colorFilter = ColorFilter.tint(roseTint),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp)
                    .graphicsLayer { rotationZ = animatedRotation }
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${targetDeg.roundToInt()}° ${cardinalLabel(targetDeg)}",
                style = MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = String.format(Locale.US, "Magnetic Field: %.1f µT", orientation.magneticStrengthUt),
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
                    label = { Text("Aligned with $aligned") }
                )
            } else if (orientation.accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW) {
                AssistChip(
                    onClick = {},
                    leadingIcon = { Icon(Icons.Default.WarningAmber, contentDescription = null) },
                    label = { Text("Low accuracy — wave in figure-8") }
                )
            } else {
                AssistChip(
                    onClick = {},
                    label = { Text("Magnetic North") }
                )
            }
        }
    }
}

/**
 * Dual-mode MIUI/HyperOS-inspired Spirit Leveler:
 * - Automatically shows Surface (flat eclipse bubble + '+' crosshair) when held near horizontal (< 35° total tilt).
 * - Automatically shows Horizon (liquid semicircle + dashed equator + centered degree) when tilted upright.
 * - Turns green + haptic + crisp mechanical tick on 0° alignment.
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

    // Auto-detect Flat Surface vs Upright Horizon mode (with hysteresis around 38°..45°)
    var isHorizonMode by remember { mutableStateOf(false) }
    val tiltMagnitude = sqrt(trueRoll * trueRoll + truePitch * truePitch)
    LaunchedEffect(tiltMagnitude) {
        if (!isHorizonMode && tiltMagnitude > 45f) isHorizonMode = true
        else if (isHorizonMode && tiltMagnitude < 35f) isHorizonMode = false
    }

    val horizonDeg = remember(verticalTilt) {
        // Nearest angle to 0°, ±90°, or ±180°
        val norm = ((verticalTilt % 360f) + 360f) % 360f
        when {
            norm <= 45f -> norm
            norm <= 135f -> norm - 90f
            norm <= 225f -> norm - 180f
            norm <= 315f -> norm - 270f
            else -> norm - 360f
        }
    }

    val isLevel = if (isHorizonMode) {
        horizonDeg.roundToInt() == 0
    } else {
        pitch.roundToInt() == 0 && roll.roundToInt() == 0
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

        // Main Circular Level Dial
        Box(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .aspectRatio(1f),
            contentAlignment = Alignment.Center
        ) {
            if (isHorizonMode) {
                // Upright Horizon Mode (Liquid half-circle + dashed reference lines + center degree)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radius = size.minDimension / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)

                    val circlePath = Path().apply {
                        addOval(Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
                    }

                    clipPath(circlePath) {
                        rotate(degrees = -horizonDeg, pivot = center) {
                            drawRect(
                                color = fillColor.copy(alpha = 0.22f),
                                topLeft = Offset(center.x - radius * 1.5f, center.y - radius * 1.5f),
                                size = androidx.compose.ui.geometry.Size(radius * 3f, radius * 1.5f)
                            )
                            drawLine(
                                color = fillColor,
                                start = Offset(center.x - radius * 1.5f, center.y),
                                end = Offset(center.x + radius * 1.5f, center.y),
                                strokeWidth = 3.dp.toPx()
                            )
                        }
                    }

                    // Dashed horizontal equator lines on left & right
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    drawLine(
                        color = if (isLevel) AlignedGreen.copy(alpha = 0.7f) else onSurface.copy(alpha = 0.45f),
                        start = Offset(center.x - radius + 6.dp.toPx(), center.y),
                        end = Offset(center.x - 42.dp.toPx(), center.y),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = dashEffect
                    )
                    drawLine(
                        color = if (isLevel) AlignedGreen.copy(alpha = 0.7f) else onSurface.copy(alpha = 0.45f),
                        start = Offset(center.x + 42.dp.toPx(), center.y),
                        end = Offset(center.x + radius - 6.dp.toPx(), center.y),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = dashEffect
                    )

                    drawCircle(
                        color = fillColor,
                        radius = radius,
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
                // Flat Surface Mode (Outer ring + eclipse bubble + center '+' crosshair)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val radius = size.minDimension / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)

                    val circlePath = Path().apply {
                        addOval(Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
                    }

                    if (!isLevel) {
                        val maxAngle = 35f
                        val dx = (roll / maxAngle).coerceIn(-1f, 1f) * radius * 0.75f
                        val dy = (pitch / maxAngle).coerceIn(-1f, 1f) * radius * 0.75f
                        clipPath(circlePath) {
                            drawCircle(
                                color = onSurface,
                                radius = radius,
                                center = Offset(center.x + dx, center.y + dy)
                            )
                        }
                    }

                    // Outer crisp ring
                    drawCircle(
                        color = fillColor,
                        radius = radius,
                        style = Stroke(width = 2.5.dp.toPx())
                    )

                    // Center '+' crosshair
                    val crossLen = 14.dp.toPx()
                    val crossColor = if (isLevel) AlignedGreen else onSurface.copy(alpha = 0.85f)
                    drawLine(
                        color = crossColor,
                        start = Offset(center.x - crossLen, center.y),
                        end = Offset(center.x + crossLen, center.y),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = crossColor,
                        start = Offset(center.x, center.y - crossLen),
                        end = Offset(center.x, center.y + crossLen),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        // Bottom Vertical / Horizontal angle readout + safe calibration controls
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!isHorizonMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "Vertical",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${pitch.roundToInt()}°",
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Light,
                            color = if (isLevel) AlignedGreen else onSurface
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "Horizontal",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${roll.roundToInt()}°",
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Light,
                            color = if (isLevel) AlignedGreen else onSurface
                        )
                    }
                }
            } else {
                Text(
                    text = if (isLevel) "Perfectly Level" else "Horizon Tilt",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isLevel) AlignedGreen else MaterialTheme.colorScheme.onSurfaceVariant
                )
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
