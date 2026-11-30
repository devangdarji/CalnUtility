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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.calnutility.app.R
import com.calnutility.app.core.haptics.LocalHapticHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private enum class LevelMode(val label: String) {
    SURFACE("Surface"),
    HORIZONTAL("Horizontal"),
    VERTICAL("Vertical")
}

private val AlignedGreen = Color(0xFF2E7D32)

/**
 * Generates a short, crisp mechanical tick click using AudioTrack (closer to physical compass click than a harsh beep).
 */
@Composable
private fun rememberMechanicalTickPlayer(): () -> Unit {
    val pcmSamples = remember {
        val sampleRate = 44100
        val count = (sampleRate * 0.016).toInt() // 16ms click
        ShortArray(count) { i ->
            val t = i.toDouble() / sampleRate
            val env = kotlin.math.exp(-t * 280.0)
            val wave = sin(2.0 * PI * 1400.0 * t) + 0.5 * sin(2.0 * PI * 2800.0 * t)
            (wave * env * 14000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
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
                    Thread.sleep(30)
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
                        if (selectedTab == 0) "Compass" else "Bubble Level",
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
                    text = { Text("Leveler") }
                )
            }

            if (!orientation.hasRotationSensor && selectedTab == 0) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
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
                    "• For Compass: Wave your phone in a figure-8 motion away from magnets, metal desks, or magnetic phone cases to calibrate.\n\n" +
                        "• For Leveler: Uses your phone's gravity sensor directly so magnets cannot trick it. Fine-Zero only works when the phone is already nearly flat (±5°)."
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
    val aligned = alignedCardinal(targetDeg, toleranceDeg = 1.5f)
    val isAligned = aligned != null

    // Shortest-path continuous rotation (borrowed from MBCompass)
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
        // Fixed lubber line + MBCompass Rose dial
        Box(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .aspectRatio(1f),
            contentAlignment = Alignment.Center
        ) {
            // Fixed top alignment indicator line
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

@Composable
private fun LevelerTab(
    orientation: OrientationState,
    soundEnabled: Boolean,
    playTick: () -> Unit
) {
    val haptics = LocalHapticHelper.current
    var mode by remember { mutableStateOf(LevelMode.SURFACE) }
    var pitchTrim by remember { mutableFloatStateOf(0f) }
    var rollTrim by remember { mutableFloatStateOf(0f) }
    var trimWarning by remember { mutableStateOf<String?>(null) }

    val trueRoll = orientation.surfaceRollDeg
    val truePitch = orientation.surfacePitchDeg
    val roll = (trueRoll - rollTrim).coerceIn(-90f, 90f)
    val pitch = (truePitch - pitchTrim).coerceIn(-90f, 90f)
    val verticalTilt = orientation.verticalTiltDeg

    val isLevel = when (mode) {
        LevelMode.SURFACE -> abs(pitch) < 0.6f && abs(roll) < 0.6f
        LevelMode.HORIZONTAL -> abs(roll) < 0.6f
        LevelMode.VERTICAL -> abs(verticalTilt) < 0.6f || abs(abs(verticalTilt) - 180f) < 0.6f
    }

    var wasLevel by remember { mutableStateOf(false) }
    LaunchedEffect(isLevel) {
        if (isLevel && !wasLevel) {
            haptics.heavyTick()
            if (soundEnabled) playTick()
        }
        wasLevel = isLevel
    }

    val primary = MaterialTheme.colorScheme.primary
    val activeColor by animateColorAsState(
        targetValue = if (isLevel) AlignedGreen else primary,
        label = "levelColor"
    )
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val onSurface = MaterialTheme.colorScheme.onSurface

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            LevelMode.entries.forEachIndexed { index, item ->
                SegmentedButton(
                    selected = mode == item,
                    onClick = {
                        haptics.tap()
                        mode = item
                    },
                    shape = SegmentedButtonDefaults.itemShape(index, LevelMode.entries.size)
                ) {
                    Text(item.label)
                }
            }
        }

        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = activeColor.copy(alpha = 0.14f)
            )
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (mode == LevelMode.VERTICAL) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Plumb Tilt", style = MaterialTheme.typography.labelMedium)
                            Text(
                                String.format(Locale.US, "%.1f°", verticalTilt),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = activeColor
                            )
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("X (Roll)", style = MaterialTheme.typography.labelMedium)
                            Text(
                                String.format(Locale.US, "%.1f°", roll),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = activeColor
                            )
                        }
                        if (mode == LevelMode.SURFACE) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Y (Pitch)", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    String.format(Locale.US, "%.1f°", pitch),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = activeColor
                                )
                            }
                        }
                    }
                    if (isLevel) {
                        Text(
                            "LEVEL",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = AlignedGreen
                        )
                    }
                }
                if (rollTrim != 0f || pitchTrim != 0f) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        String.format(Locale.US, "Fine-zero trim: X %.1f°, Y %.1f°", rollTrim, pitchTrim),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        when (mode) {
            LevelMode.SURFACE -> {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth(0.78f)
                        .aspectRatio(1f)
                ) {
                    val radius = size.minDimension / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)

                    drawCircle(
                        color = if (isLevel) AlignedGreen.copy(alpha = 0.12f) else surfaceVariant.copy(alpha = 0.5f),
                        radius = radius
                    )
                    drawCircle(
                        color = activeColor,
                        radius = radius,
                        style = Stroke(width = if (isLevel) 6.dp.toPx() else 4.dp.toPx())
                    )
                    drawCircle(
                        color = onSurface.copy(alpha = 0.25f),
                        radius = radius * 0.25f,
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawLine(
                        color = onSurface.copy(alpha = 0.2f),
                        start = Offset(center.x - radius, center.y),
                        end = Offset(center.x + radius, center.y),
                        strokeWidth = 1.5.dp.toPx()
                    )
                    drawLine(
                        color = onSurface.copy(alpha = 0.2f),
                        start = Offset(center.x, center.y - radius),
                        end = Offset(center.x, center.y + radius),
                        strokeWidth = 1.5.dp.toPx()
                    )

                    val maxTilt = 45f
                    val dx = (roll / maxTilt).coerceIn(-1f, 1f) * (radius * 0.72f)
                    val dy = (pitch / maxTilt).coerceIn(-1f, 1f) * (radius * 0.72f)
                    val dist = sqrt(dx * dx + dy * dy)
                    val clampedPos = if (dist > radius * 0.72f) {
                        val scale = (radius * 0.72f) / dist
                        Offset(center.x + dx * scale, center.y + dy * scale)
                    } else {
                        Offset(center.x + dx, center.y + dy)
                    }

                    drawCircle(
                        color = activeColor,
                        radius = min(radius * 0.16f, 28.dp.toPx()),
                        center = clampedPos
                    )
                }
            }
            LevelMode.HORIZONTAL -> {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                ) {
                    val h = size.height
                    val w = size.width
                    drawRoundRect(
                        color = if (isLevel) AlignedGreen.copy(alpha = 0.12f) else surfaceVariant.copy(alpha = 0.6f),
                        cornerRadius = CornerRadius(h / 2f, h / 2f),
                        size = size
                    )
                    drawRoundRect(
                        color = activeColor,
                        cornerRadius = CornerRadius(h / 2f, h / 2f),
                        size = size,
                        style = Stroke(width = if (isLevel) 5.dp.toPx() else 3.dp.toPx())
                    )
                    val cx = w / 2f
                    val cy = h / 2f
                    drawLine(
                        color = onSurface.copy(alpha = 0.35f),
                        start = Offset(cx - 24.dp.toPx(), 8.dp.toPx()),
                        end = Offset(cx - 24.dp.toPx(), h - 8.dp.toPx()),
                        strokeWidth = 2.dp.toPx()
                    )
                    drawLine(
                        color = onSurface.copy(alpha = 0.35f),
                        start = Offset(cx + 24.dp.toPx(), 8.dp.toPx()),
                        end = Offset(cx + 24.dp.toPx(), h - 8.dp.toPx()),
                        strokeWidth = 2.dp.toPx()
                    )
                    val offsetX = (roll / 45f).coerceIn(-1f, 1f) * (w * 0.38f)
                    drawCircle(
                        color = activeColor,
                        radius = h * 0.32f,
                        center = Offset(cx + offsetX, cy)
                    )
                }
            }
            LevelMode.VERTICAL -> {
                Canvas(
                    modifier = Modifier
                        .height(260.dp)
                        .fillMaxWidth(0.28f)
                ) {
                    val w = size.width
                    val h = size.height
                    drawRoundRect(
                        color = if (isLevel) AlignedGreen.copy(alpha = 0.12f) else surfaceVariant.copy(alpha = 0.6f),
                        cornerRadius = CornerRadius(w / 2f, w / 2f),
                        size = size
                    )
                    drawRoundRect(
                        color = activeColor,
                        cornerRadius = CornerRadius(w / 2f, w / 2f),
                        size = size,
                        style = Stroke(width = if (isLevel) 5.dp.toPx() else 3.dp.toPx())
                    )
                    val cx = w / 2f
                    val cy = h / 2f
                    drawLine(
                        color = onSurface.copy(alpha = 0.35f),
                        start = Offset(8.dp.toPx(), cy - 24.dp.toPx()),
                        end = Offset(w - 8.dp.toPx(), cy - 24.dp.toPx()),
                        strokeWidth = 2.dp.toPx()
                    )
                    drawLine(
                        color = onSurface.copy(alpha = 0.35f),
                        start = Offset(8.dp.toPx(), cy + 24.dp.toPx()),
                        end = Offset(w - 8.dp.toPx(), cy + 24.dp.toPx()),
                        strokeWidth = 2.dp.toPx()
                    )
                    val normalizedTilt = if (verticalTilt > 90f) verticalTilt - 180f else if (verticalTilt < -90f) verticalTilt + 180f else verticalTilt
                    val offsetY = (normalizedTilt / 45f).coerceIn(-1f, 1f) * (h * 0.38f)
                    drawCircle(
                        color = activeColor,
                        radius = w * 0.32f,
                        center = Offset(cx, cy + offsetY)
                    )
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            trimWarning?.let { warn ->
                Text(
                    text = warn,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = {
                    haptics.tap()
                    if (abs(trueRoll) <= 5f && abs(truePitch) <= 5f) {
                        rollTrim = trueRoll
                        pitchTrim = truePitch
                        trimWarning = null
                    } else {
                        trimWarning = "Lay phone nearly flat (within ±5°) to fine-zero camera bump."
                    }
                }) {
                    Text("Fine-Zero (±5°)")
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
