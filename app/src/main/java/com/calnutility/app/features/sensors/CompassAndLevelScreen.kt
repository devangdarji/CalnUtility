package com.calnutility.app.features.sensors

import android.hardware.SensorManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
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

@Composable
private fun rememberTickPlayer(): () -> Unit {
    val toneGenerator = remember {
        runCatching { ToneGenerator(AudioManager.STREAM_SYSTEM, 45) }.getOrNull()
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { toneGenerator?.release() }
        }
    }
    return remember(toneGenerator) {
        {
            runCatching { toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 35) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompassAndLevelScreen(
    initialTab: Int = 0,
    hapticEnabled: Boolean = true,
    onOpenDrawer: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(initialTab) }
    var soundEnabled by remember { mutableStateOf(true) }
    val orientation by rememberOrientationState()
    val playTick = rememberTickPlayer()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (selectedTab == 0) "Compass" else "Bubble Leveler") },
                navigationIcon = {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu")
                    }
                },
                actions = {
                    IconButton(onClick = { soundEnabled = !soundEnabled }) {
                        Icon(
                            imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = if (soundEnabled) "Mute alignment tick" else "Enable alignment tick"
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
                    onClick = { selectedTab = 0 },
                    text = { Text("Compass") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Leveler") }
                )
            }

            if (!orientation.hasRotationSensor) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Orientation / Magnetometer sensors are not available on this device.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            } else {
                when (selectedTab) {
                    0 -> CompassTab(
                        orientation = orientation,
                        hapticEnabled = hapticEnabled,
                        soundEnabled = soundEnabled,
                        playTick = playTick
                    )
                    1 -> LevelerTab(
                        orientation = orientation,
                        hapticEnabled = hapticEnabled,
                        soundEnabled = soundEnabled,
                        playTick = playTick
                    )
                }
            }
        }
    }
}

@Composable
private fun CompassTab(
    orientation: OrientationState,
    hapticEnabled: Boolean,
    soundEnabled: Boolean,
    playTick: () -> Unit
) {
    val textMeasurer = rememberTextMeasurer()
    val view = LocalView.current
    val aligned = alignedCardinal(orientation.azimuthDegrees, toleranceDeg = 1.5f)
    val isAligned = aligned != null

    var lastAligned by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(aligned) {
        if (aligned != null && aligned != lastAligned) {
            if (hapticEnabled) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            if (soundEnabled) playTick()
        }
        lastAligned = aligned
    }

    val primary = MaterialTheme.colorScheme.primary
    val accentColor by animateColorAsState(
        targetValue = if (isAligned) AlignedGreen else primary,
        label = "compassAccent"
    )
    val errorColor = MaterialTheme.colorScheme.error
    val onSurface = MaterialTheme.colorScheme.onSurface
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val labelStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${orientation.azimuthDegrees.roundToInt()}° ${cardinalLabel(orientation.azimuthDegrees)}",
                style = MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = String.format(Locale.US, "Magnetic Field: %.1f µT", orientation.magneticStrengthUt),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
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
                    label = { Text("Low accuracy — wave phone in figure-8") }
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .aspectRatio(1f),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                val center = Offset(size.width / 2f, size.height / 2f)

                drawCircle(
                    color = if (isAligned) AlignedGreen.copy(alpha = 0.10f) else surfaceVariant.copy(alpha = 0.45f),
                    radius = radius
                )
                drawCircle(
                    color = accentColor.copy(alpha = if (isAligned) 0.9f else 0.4f),
                    radius = radius,
                    style = Stroke(width = if (isAligned) 6.dp.toPx() else 4.dp.toPx())
                )

                // Fixed lubber line at top
                drawLine(
                    color = if (isAligned) AlignedGreen else errorColor,
                    start = Offset(center.x, center.y - radius - 8.dp.toPx()),
                    end = Offset(center.x, center.y - radius + 18.dp.toPx()),
                    strokeWidth = 4.5.dp.toPx(),
                    cap = StrokeCap.Round
                )

                rotate(degrees = -orientation.azimuthDegrees, pivot = center) {
                    for (deg in 0 until 360 step 5) {
                        val isMajor = deg % 30 == 0
                        val isCardinal = deg % 90 == 0
                        val isMid = deg % 15 == 0
                        val tickLen = when {
                            isCardinal -> 22.dp.toPx()
                            isMajor -> 17.dp.toPx()
                            isMid -> 11.dp.toPx()
                            else -> 6.dp.toPx()
                        }
                        val rad = Math.toRadians(deg.toDouble() - 90.0)
                        val outer = Offset(
                            center.x + (radius - 10.dp.toPx()) * cos(rad).toFloat(),
                            center.y + (radius - 10.dp.toPx()) * sin(rad).toFloat()
                        )
                        val inner = Offset(
                            center.x + (radius - 10.dp.toPx() - tickLen) * cos(rad).toFloat(),
                            center.y + (radius - 10.dp.toPx() - tickLen) * sin(rad).toFloat()
                        )
                        drawLine(
                            color = when {
                                deg == 0 -> errorColor
                                isCardinal && isAligned -> AlignedGreen
                                isMajor -> onSurface.copy(alpha = 0.9f)
                                else -> onSurface.copy(alpha = 0.35f)
                            },
                            start = inner,
                            end = outer,
                            strokeWidth = if (isCardinal) 3.dp.toPx() else if (isMajor) 2.2.dp.toPx() else 1.2.dp.toPx()
                        )
                    }

                    // North indicator triangle
                    val northPath = Path().apply {
                        moveTo(center.x, center.y - radius * 0.42f)
                        lineTo(center.x - 10.dp.toPx(), center.y)
                        lineTo(center.x + 10.dp.toPx(), center.y)
                        close()
                    }
                    drawPath(northPath, color = if (aligned == "N") AlignedGreen else errorColor)

                    val southPath = Path().apply {
                        moveTo(center.x, center.y + radius * 0.42f)
                        lineTo(center.x - 10.dp.toPx(), center.y)
                        lineTo(center.x + 10.dp.toPx(), center.y)
                        close()
                    }
                    drawPath(southPath, color = onSurface.copy(alpha = 0.35f))

                    drawCardinalText(textMeasurer, "N", center, radius * 0.65f, -90.0, if (aligned == "N") AlignedGreen else errorColor, labelStyle)
                    drawCardinalText(textMeasurer, "E", center, radius * 0.65f, 0.0, if (aligned == "E") AlignedGreen else onSurface, labelStyle)
                    drawCardinalText(textMeasurer, "S", center, radius * 0.65f, 90.0, if (aligned == "S") AlignedGreen else onSurface, labelStyle)
                    drawCardinalText(textMeasurer, "W", center, radius * 0.65f, 180.0, if (aligned == "W") AlignedGreen else onSurface, labelStyle)
                }

                drawCircle(color = onSurface, radius = 6.dp.toPx(), center = center)
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCardinalText(
    textMeasurer: TextMeasurer,
    text: String,
    center: Offset,
    dist: Float,
    angleDeg: Double,
    color: Color,
    style: androidx.compose.ui.text.TextStyle
) {
    val result = textMeasurer.measure(text, style = style.copy(color = color))
    val rad = Math.toRadians(angleDeg)
    val x = center.x + dist * cos(rad).toFloat() - result.size.width / 2f
    val y = center.y + dist * sin(rad).toFloat() - result.size.height / 2f
    drawText(result, topLeft = Offset(x, y))
}

@Composable
private fun LevelerTab(
    orientation: OrientationState,
    hapticEnabled: Boolean,
    soundEnabled: Boolean,
    playTick: () -> Unit
) {
    var mode by remember { mutableStateOf(LevelMode.SURFACE) }
    var pitchOffset by remember { mutableFloatStateOf(0f) }
    var rollOffset by remember { mutableFloatStateOf(0f) }

    val pitch = (orientation.pitchDegrees - pitchOffset).coerceIn(-90f, 90f)
    val roll = (orientation.rollDegrees - rollOffset).coerceIn(-90f, 90f)

    val isLevel = when (mode) {
        LevelMode.SURFACE -> abs(pitch) < 0.6f && abs(roll) < 0.6f
        LevelMode.HORIZONTAL -> abs(roll) < 0.6f
        LevelMode.VERTICAL -> abs(abs(pitch) - 90f) < 0.6f || abs(pitch) < 0.6f
    }

    val view = LocalView.current
    var wasLevel by remember { mutableStateOf(false) }
    LaunchedEffect(isLevel) {
        if (isLevel && !wasLevel) {
            if (hapticEnabled) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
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
                    onClick = { mode = item },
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
            Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("X (Roll)", style = MaterialTheme.typography.labelMedium)
                    Text(
                        String.format(Locale.US, "%.1f°", roll),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = activeColor
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Y (Pitch)", style = MaterialTheme.typography.labelMedium)
                    Text(
                        String.format(Locale.US, "%.1f°", pitch),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = activeColor
                    )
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
        }

        when (mode) {
            LevelMode.SURFACE -> {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth(0.8f)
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
                    val dy = (-pitch / maxTilt).coerceIn(-1f, 1f) * (radius * 0.72f)
                    val bubblePos = Offset(center.x + dx, center.y + dy)
                    val dist = sqrt(dx * dx + dy * dy)
                    val clampedPos = if (dist > radius * 0.72f) {
                        val scale = (radius * 0.72f) / dist
                        Offset(center.x + dx * scale, center.y + dy * scale)
                    } else bubblePos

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
                        .height(280.dp)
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
                    val offsetY = (-pitch / 45f).coerceIn(-1f, 1f) * (h * 0.38f)
                    drawCircle(
                        color = activeColor,
                        radius = w * 0.32f,
                        center = Offset(cx, cy + offsetY)
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = {
                pitchOffset = orientation.pitchDegrees
                rollOffset = orientation.rollDegrees
            }) {
                Text("Zero / Calibrate")
            }
            OutlinedButton(onClick = {
                pitchOffset = 0f
                rollOffset = 0f
            }) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.padding(start = 6.dp))
                Text("Reset")
            }
        }
    }
}
