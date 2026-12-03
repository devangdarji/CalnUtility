package com.calnutility.app.features.sensors

import android.Manifest
import android.content.Intent
import android.hardware.SensorManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calnutility.app.core.haptics.LocalHapticHelper
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SensorHubScreen(
    keepScreenOn: Boolean,
    initialMicCalibrationDb: Float = 0f,
    onMicCalibrationChange: (Float) -> Unit = {},
    onOpenDrawer: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticHelper.current
    val view = LocalView.current

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val activeTab = SensorHubTab.entries[selectedTabIndex]

    var isLive by rememberSaveable { mutableStateOf(true) }
    var resetCounter by rememberSaveable { mutableIntStateOf(0) }
    var micCalibrationDb by rememberSaveable { mutableFloatStateOf(initialMicCalibrationDb) }

    LaunchedEffect(initialMicCalibrationDb) {
        micCalibrationDb = initialMicCalibrationDb
    }

    var audioPermGranted by remember { mutableStateOf(hasAudioPermission(context)) }
    var locationPermGranted by remember { mutableStateOf(hasLocationPermission(context)) }

    val audioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        audioPermGranted = granted
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        locationPermGranted = granted
    }

    DisposableEffect(view, keepScreenOn, isLive) {
        view.keepScreenOn = keepScreenOn && isLive
        onDispose { view.keepScreenOn = false }
    }

    val soundState by rememberSoundMeterState(
        active = activeTab == SensorHubTab.SOUND && audioPermGranted,
        enabled = isLive,
        calibrationOffsetDb = micCalibrationDb,
        resetTrigger = resetCounter
    )

    val gnssState by rememberGnssMonitorState(
        active = activeTab == SensorHubTab.GPS && locationPermGranted,
        enabled = isLive
    )

    val envState by rememberEnvironmentSensorState(
        activeTab = activeTab,
        isLive = isLive,
        resetTrigger = resetCounter
    )

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = {
                        haptics.tap()
                        onOpenDrawer()
                    }) {
                        Icon(Icons.Default.Menu, contentDescription = "Open menu")
                    }
                },
                title = {
                    Column {
                        Text(
                            "Sensor Hub",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isLive) "Live 1s • Active tab only" else "Paused • sensor listeners off",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        haptics.tap()
                        resetCounter++
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reset min/max stats")
                    }
                    IconButton(onClick = {
                        haptics.tap()
                        isLive = !isLive
                    }) {
                        Icon(
                            imageVector = if (isLive) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isLive) "Pause active sensor" else "Resume active sensor"
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 12.dp
            ) {
                SensorHubTab.entries.forEachIndexed { idx, tab ->
                    Tab(
                        selected = selectedTabIndex == idx,
                        onClick = {
                            haptics.tap()
                            selectedTabIndex = idx
                        },
                        text = {
                            Text(
                                text = tab.title,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }

            when (activeTab) {
                SensorHubTab.SOUND -> SoundMeterContent(
                    state = soundState,
                    hasPermission = audioPermGranted,
                    isLive = isLive,
                    calibrationOffsetDb = micCalibrationDb,
                    onCalibrationChange = { micCalibrationDb = it },
                    onCalibrationCommit = { onMicCalibrationChange(micCalibrationDb) },
                    onResetCalibration = {
                        micCalibrationDb = 0f
                        onMicCalibrationChange(0f)
                    },
                    onRequestPermission = {
                        haptics.tap()
                        audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                )
                SensorHubTab.LIGHT -> LightMeterContent(state = envState, isLive = isLive)
                SensorHubTab.EMF -> EmfMeterContent(state = envState, isLive = isLive)
                SensorHubTab.GPS -> GnssMonitorContent(
                    state = gnssState,
                    hasPermission = locationPermGranted,
                    isLive = isLive,
                    onRequestPermission = {
                        haptics.tap()
                        locationPermLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                    },
                    onOpenLocationSettings = {
                        haptics.tap()
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                        }
                    }
                )
                SensorHubTab.MOTION_ENV -> MotionAndEnvContent(state = envState)
            }
        }
    }
}

@Composable
private fun SoundMeterContent(
    state: SoundMeterState,
    hasPermission: Boolean,
    isLive: Boolean,
    calibrationOffsetDb: Float,
    onCalibrationChange: (Float) -> Unit,
    onCalibrationCommit: () -> Unit,
    onResetCalibration: () -> Unit,
    onRequestPermission: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!hasPermission) {
            item(key = "mic_perm") {
                PermissionCard(
                    icon = Icons.Default.Mic,
                    title = "Microphone Access Required",
                    body = "Sound Meter reads live PCM frames purely in memory to compute IEC 61672 A-weighted decibels. Nothing is recorded to storage or kept running in the background.",
                    buttonLabel = "Grant Microphone",
                    onGrant = onRequestPermission
                )
            }
        } else {
            val (levelLabel, levelColorHex) = classifySoundLevel(state.currentDba)
            val accentColor = Color(levelColorHex)

            item(key = "sound_hero") {
                SensorCard(
                    title = "Decibel Meter (dBA)",
                    icon = Icons.Default.GraphicEq,
                    badge = if (state.isListening && isLive) "LIVE" else "PAUSED"
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(176.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        DecibelArcGauge(
                            dbValue = state.currentDba,
                            accentColor = accentColor,
                            modifier = Modifier.size(210.dp, 165.dp)
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(top = 34.dp)
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.1f", state.currentDba),
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold,
                                color = accentColor
                            )
                            Text(
                                text = "dB(A) • ${String.format(Locale.US, "%.1f", state.rawDbfs)} dBFS",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = levelLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor
                        )
                        Text(
                            text = "${state.audioSourceLabel} • ${state.sampleRateHz / 1000} kHz",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricPair("Min", state.minDba?.let { String.format(Locale.US, "%.1f dB", it) } ?: "—")
                        MetricPair("Avg", state.avgDba?.let { String.format(Locale.US, "%.1f dB", it) } ?: "—")
                        MetricPair("Peak", state.maxDba?.let { String.format(Locale.US, "%.1f dB", it) } ?: "—")
                    }

                    if (state.errorMessage != null) {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            item(key = "sound_graph") {
                SensorCard(
                    title = "Live Level Trend",
                    icon = Icons.Default.Speed,
                    badge = "${state.history.size} pts"
                ) {
                    SparklineChart(
                        values = state.history,
                        minRange = 20f,
                        maxRange = 110f,
                        lineColor = accentColor,
                        unit = "dBA",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                    )
                }
            }

            item(key = "sound_calibration") {
                SensorCard(
                    title = "Mic Calibration & Reference",
                    icon = Icons.Default.Sensors,
                    badge = formatCalibrationSign(calibrationOffsetDb)
                ) {
                    Text(
                        text = "Phone MEMS microphones vary slightly by device. Adjust offset if matching an external SPL meter.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = calibrationOffsetDb,
                        onValueChange = { onCalibrationChange((it * 2f).roundToInt() / 2f) },
                        onValueChangeFinished = onCalibrationCommit,
                        valueRange = -20f..20f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("-20 dB", style = MaterialTheme.typography.labelSmall)
                        TextButton(onClick = onResetCalibration) {
                            Text("Reset 0.0 dB")
                        }
                        Text("+20 dB", style = MaterialTheme.typography.labelSmall)
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReferenceRow("20–35 dBA", "Whisper, quiet library")
                    ReferenceRow("40–55 dBA", "Quiet home / office room")
                    ReferenceRow("60–70 dBA", "Normal conversation at 1 m")
                    ReferenceRow("75–85 dBA", "Busy street / vacuum cleaner")
                    ReferenceRow("90+ dBA", "Motorcycle, loud machinery (prolonged risk)")
                }
            }
        }
    }
}

@Composable
private fun LightMeterContent(
    state: EnvironmentSensorState,
    isLive: Boolean
) {
    val (label, colorHex) = classifyLuxLevel(state.lux)
    val accent = Color(colorHex)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!state.lightMeta.supported) {
            item(key = "no_light") {
                UnsupportedSensorCard("Ambient Light Sensor (TYPE_LIGHT)")
            }
        } else {
            val formattedLux = if (state.lux < 100f) {
                String.format(Locale.US, "%.1f", state.lux)
            } else {
                String.format(Locale.US, "%.0f", state.lux)
            }
            val footCandles = state.lux * 0.092903f
            val ratio = (kotlin.math.log10(state.lux.coerceAtLeast(1f) + 1f) / 4.3f).coerceIn(0f, 1f)

            item(key = "light_hero") {
                SensorCard(
                    title = "Light / Illuminance Meter",
                    icon = Icons.Default.LightMode,
                    badge = if (isLive) "LIVE" else "PAUSED"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = "$formattedLux lx",
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                            Text(
                                text = "${String.format(Locale.US, "%.1f", footCandles)} fc (foot-candles)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accent
                        )
                    }

                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50)),
                        color = accent
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricPair("Min", state.minLux?.let { String.format(Locale.US, "%.0f lx", it) } ?: "—")
                        MetricPair("Avg", state.avgLux?.let { String.format(Locale.US, "%.0f lx", it) } ?: "—")
                        MetricPair("Peak", state.maxLux?.let { String.format(Locale.US, "%.0f lx", it) } ?: "—")
                    }
                }
            }

            item(key = "light_chart") {
                SensorCard(
                    title = "Lux History",
                    icon = Icons.Default.WbSunny,
                    badge = "${state.luxHistory.size} pts"
                ) {
                    val topLux = (state.luxHistory.maxOrNull() ?: 500f).coerceAtLeast(100f) * 1.15f
                    SparklineChart(
                        values = state.luxHistory,
                        minRange = 0f,
                        maxRange = topLux,
                        lineColor = accent,
                        unit = "lx",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    ReferenceRow("100–300 lx", "Home living room / hallway")
                    ReferenceRow("350–750 lx", "Ideal study / desk work")
                    ReferenceRow("1,000+ lx", "Overcast outdoor shade")
                    ReferenceRow("10,000+ lx", "Full daylight / direct sun")
                }
            }

            item(key = "light_hw") {
                HardwareMetaCard("Light Sensor Hardware", state.lightMeta, unit = "lx")
            }
        }
    }
}

@Composable
private fun EmfMeterContent(
    state: EnvironmentSensorState,
    isLive: Boolean
) {
    val haptics = LocalHapticHelper.current
    var baselineUt by rememberSaveable { mutableStateOf<Float?>(null) }
    var hapticAlertEnabled by rememberSaveable { mutableStateOf(false) }

    val base = baselineUt
    val deltaUt = base?.let { state.magTotalUt - it }
    val (statusLabel, colorHex) = classifyEmfLevel(state.magTotalUt, deltaUt)
    val accent = Color(colorHex)

    LaunchedEffect(state.magTotalUt, baselineUt, hapticAlertEnabled) {
        if (hapticAlertEnabled && deltaUt != null && abs(deltaUt) >= 80f) {
            haptics.tap()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!state.emfMeta.supported) {
            item(key = "no_emf") {
                UnsupportedSensorCard("Geomagnetic Field Sensor (TYPE_MAGNETIC_FIELD)")
            }
        } else {
            val accuracyText = when (state.magAccuracy) {
                SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> "High Accuracy"
                SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> "Medium Accuracy"
                else -> "Low — wave in Figure-8"
            }

            item(key = "emf_hero") {
                SensorCard(
                    title = "EMF & Metal Detector",
                    icon = Icons.Default.Explore,
                    badge = if (isLive) "LIVE" else "PAUSED"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = String.format(Locale.US, "%.1f µT", state.magTotalUt),
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                            Text(
                                text = if (deltaUt != null && base != null) {
                                    val sign = if (deltaUt >= 0f) "+" else ""
                                    "Relative Δ: $sign${String.format(Locale.US, "%.1f µT", deltaUt)} (Baseline ${String.format(Locale.US, "%.1f", base)})"
                                } else {
                                    "Absolute 3-axis geomagnetic flux density"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = "$statusLabel • $accuracyText",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = accent
                    )

                    val gaugeVal = ((deltaUt?.let { abs(it) } ?: state.magTotalUt) / 250f).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { gaugeVal },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50)),
                        color = accent
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricPair("X Axis", String.format(Locale.US, "%.1f µT", state.magX))
                        MetricPair("Y Axis", String.format(Locale.US, "%.1f µT", state.magY))
                        MetricPair("Z Axis", String.format(Locale.US, "%.1f µT", state.magZ))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                haptics.tap()
                                baselineUt = state.magTotalUt
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (baselineUt == null) "Zero / Tare Earth" else "Re-Zero Baseline")
                        }
                        if (baselineUt != null) {
                            OutlinedButton(
                                onClick = {
                                    haptics.tap()
                                    baselineUt = null
                                }
                            ) {
                                Text("Clear")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Haptic pulse when |Δ| ≥ 80 µT",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Switch(
                            checked = hapticAlertEnabled,
                            onCheckedChange = {
                                haptics.tap()
                                hapticAlertEnabled = it
                            }
                        )
                    }
                }
            }

            item(key = "emf_chart") {
                SensorCard(
                    title = "Magnetic Flux Trend",
                    icon = Icons.Default.Speed,
                    badge = "${state.magHistory.size} pts"
                ) {
                    val maxFlux = (state.magHistory.maxOrNull() ?: 120f).coerceAtLeast(100f) * 1.15f
                    SparklineChart(
                        values = state.magHistory,
                        minRange = 0f,
                        maxRange = maxFlux,
                        lineColor = accent,
                        unit = "µT",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricPair("Min", state.minMagUt?.let { String.format(Locale.US, "%.1f µT", it) } ?: "—")
                        MetricPair("Peak", state.maxMagUt?.let { String.format(Locale.US, "%.1f µT", it) } ?: "—")
                        MetricPair("Earth Norm", "25–65 µT")
                    }
                }
            }

            item(key = "emf_hw") {
                HardwareMetaCard("Magnetometer Hardware", state.emfMeta, unit = "µT")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GnssMonitorContent(
    state: GnssMonitorState,
    hasPermission: Boolean,
    isLive: Boolean,
    onRequestPermission: () -> Unit,
    onOpenLocationSettings: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptics = LocalHapticHelper.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!hasPermission) {
            item(key = "gps_perm") {
                PermissionCard(
                    icon = Icons.Default.GpsFixed,
                    title = "Fine Location Needed for GNSS",
                    body = "Android requires Fine Location permission to read raw GPS/GLONASS/Galileo/BeiDou/NavIC satellite signals (C/N₀) and elevation/azimuth. Listeners stop the instant you switch tabs or leave.",
                    buttonLabel = "Grant Fine Location",
                    onGrant = onRequestPermission
                )
            }
        } else {
            item(key = "gps_summary") {
                val statusBadge = when {
                    !state.isGpsProviderEnabled -> "GPS OFF"
                    state.hasFix -> "3D FIX LOCKED"
                    state.isTracking && isLive -> "SEARCHING"
                    else -> "PAUSED"
                }
                SensorCard(
                    title = "GPS / GNSS Receiver",
                    icon = Icons.Default.GpsFixed,
                    badge = statusBadge
                ) {
                    if (!state.isGpsProviderEnabled) {
                        Text(
                            text = "Device Location / GPS toggle is currently OFF.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        OutlinedButton(onClick = onOpenLocationSettings) {
                            Text("Open Location Settings")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricPair("In Fix / View", "${state.satellitesUsedInFix} / ${state.satellitesInView}")
                        MetricPair(
                            "Avg Signal",
                            if (state.avgCn0DbHz > 0f) String.format(Locale.US, "%.1f dB-Hz", state.avgCn0DbHz) else "—"
                        )
                        MetricPair(
                            "Max Signal",
                            if (state.maxCn0DbHz > 0f) String.format(Locale.US, "%.1f dB-Hz", state.maxCn0DbHz) else "—"
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                    val latStr = state.latitude?.let { String.format(Locale.US, "%.6f", it) } ?: "Waiting for fix…"
                    val lonStr = state.longitude?.let { String.format(Locale.US, "%.6f", it) } ?: "—"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Coordinates", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = if (state.latitude != null) "$latStr, $lonStr" else latStr,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (state.latitude != null && state.longitude != null) {
                            IconButton(onClick = {
                                haptics.tap()
                                clipboard.setText(AnnotatedString("$latStr, $lonStr"))
                                Toast.makeText(context, "Coordinates copied", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy coordinates")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricPair(
                            "Accuracy",
                            state.accuracyMeters?.let { String.format(Locale.US, "±%.1f m", it) } ?: "—"
                        )
                        val altValue = state.mslAltitudeMeters ?: state.altitudeMeters
                        val altLabel = if (state.mslAltitudeMeters != null) "Altitude (MSL)" else "Altitude (WGS84)"
                        MetricPair(
                            altLabel,
                            altValue?.let { String.format(Locale.US, "%.1f m", it) } ?: "—"
                        )
                        MetricPair(
                            "Speed",
                            state.speedMps?.let { String.format(Locale.US, "%.1f km/h", it * 3.6f) } ?: "—"
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MetricPair(
                            "Bearing",
                            state.bearingDeg?.let { String.format(Locale.US, "%.0f°", it) } ?: "—"
                        )
                        MetricPair(
                            "First Fix (TTFF)",
                            state.ttffSeconds?.let { String.format(Locale.US, "%.1f s", it) } ?: "—"
                        )
                        MetricPair("Provider", "Hardware GPS")
                    }

                    if (state.constellationCounts.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            state.constellationCounts.forEach { (constellation, pair) ->
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(Color(constellation.colorHex).copy(alpha = 0.16f))
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(constellation.colorHex))
                                    )
                                    Text(
                                        text = "${constellation.label}: ${pair.first}/${pair.second}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    if (state.errorMessage != null) {
                        Text(
                            text = state.errorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item(key = "gps_skyplot") {
                SensorCard(
                    title = "Satellite Skyplot",
                    icon = Icons.Default.Explore,
                    badge = "${state.satellitesUsedInFix} fixed"
                ) {
                    GnssSkyplotCanvas(
                        satellites = state.satellites,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .padding(8.dp)
                    )
                    Text(
                        text = "Solid dot = Used in Fix • Ring = Tracked in View • Outer circle = Horizon (0°), center = Zenith (90°). Indoors, step near a window/outdoors for strong C/N₀ (>28 dB-Hz).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (state.satellites.isNotEmpty()) {
                item(key = "gps_list_hdr") {
                    Text(
                        text = "Visible Satellites (${state.satellites.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                itemsIndexed(
                    items = state.satellites.take(24),
                    key = { index, sat -> "${index}_${sat.constellation.name}_${sat.svid}" }
                ) { _, sat ->
                    SatelliteRowCard(sat)
                }
            }
        }
    }
}

@Composable
private fun MotionAndEnvContent(state: EnvironmentSensorState) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "motion_note") {
            Text(
                text = "Compass, Level & Rotation Vector live in Compass & Level; Battery, RAM & Storage live in System Stats.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item(key = "accel_card") {
            if (!state.accelMeta.supported) {
                UnsupportedSensorCard("Accelerometer (TYPE_ACCELEROMETER)")
            } else {
                val gForce = state.accelTotalMs2 / SensorManager.STANDARD_GRAVITY
                SensorCard(
                    title = "Accelerometer",
                    icon = Icons.Default.Speed,
                    badge = String.format(Locale.US, "%.2f G", gForce)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricPair("X", String.format(Locale.US, "%.2f m/s²", state.accelX))
                        MetricPair("Y", String.format(Locale.US, "%.2f m/s²", state.accelY))
                        MetricPair("Z", String.format(Locale.US, "%.2f m/s²", state.accelZ))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricPair("|a| Magnitude", String.format(Locale.US, "%.2f m/s²", state.accelTotalMs2))
                        MetricPair("Peak G", String.format(Locale.US, "%.2f G", state.accelPeakG))
                        MetricPair("Power", String.format(Locale.US, "%.2f mA", state.accelMeta.powerMa))
                    }
                }
            }
        }

        item(key = "gyro_card") {
            if (!state.gyroMeta.supported) {
                UnsupportedSensorCard("Gyroscope (TYPE_GYROSCOPE)")
            } else {
                val degPerRad = 57.29578f
                SensorCard(
                    title = "Gyroscope",
                    icon = Icons.Default.Sensors,
                    badge = "rad/s & °/s"
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricPair("X (Pitch)", String.format(Locale.US, "%.2f rad/s", state.gyroX))
                        MetricPair("Y (Roll)", String.format(Locale.US, "%.2f rad/s", state.gyroY))
                        MetricPair("Z (Yaw)", String.format(Locale.US, "%.2f rad/s", state.gyroZ))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricPair("°/s X", String.format(Locale.US, "%.0f°/s", state.gyroX * degPerRad))
                        MetricPair("°/s Y", String.format(Locale.US, "%.0f°/s", state.gyroY * degPerRad))
                        MetricPair("°/s Z", String.format(Locale.US, "%.0f°/s", state.gyroZ * degPerRad))
                    }
                }
            }
        }

        item(key = "lin_accel_card") {
            if (!state.linearAccelMeta.supported) {
                UnsupportedSensorCard("Linear Acceleration (Gravity-free)")
            } else {
                val netMag = sqrt(state.linX * state.linX + state.linY * state.linY + state.linZ * state.linZ)
                SensorCard(
                    title = "Linear Acceleration",
                    icon = Icons.Default.Speed,
                    badge = String.format(Locale.US, "%.2f m/s²", netMag)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricPair("X", String.format(Locale.US, "%.2f m/s²", state.linX))
                        MetricPair("Y", String.format(Locale.US, "%.2f m/s²", state.linY))
                        MetricPair("Z", String.format(Locale.US, "%.2f m/s²", state.linZ))
                    }
                }
            }
        }

        item(key = "proximity_card") {
            if (!state.proximityMeta.supported) {
                UnsupportedSensorCard("Proximity Sensor (TYPE_PROXIMITY)")
            } else {
                SensorCard(
                    title = "Proximity Sensor",
                    icon = Icons.Default.Sensors,
                    badge = if (state.isProximityNear) "NEAR" else "FAR"
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricPair("Distance", String.format(Locale.US, "%.1f cm", state.proximityCm))
                        MetricPair("Max Range", String.format(Locale.US, "%.1f cm", state.proximityMeta.maxRange))
                        MetricPair("State", if (state.isProximityNear) "Covered" else "Clear")
                    }
                }
            }
        }

        item(key = "barometer_card") {
            if (!state.pressureMeta.supported) {
                UnsupportedSensorCard("Barometer / Air Pressure (TYPE_PRESSURE)")
            } else {
                SensorCard(
                    title = "Barometer (Air Pressure)",
                    icon = Icons.Default.Speed,
                    badge = String.format(Locale.US, "%.1f hPa", state.pressureHpa)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MetricPair("Pressure", String.format(Locale.US, "%.2f hPa", state.pressureHpa))
                        MetricPair("mmHg", String.format(Locale.US, "%.1f mmHg", state.pressureHpa * 0.750062f))
                        MetricPair("Est. Altitude", String.format(Locale.US, "%.0f m", state.baroAltitudeM))
                    }
                }
            }
        }

        item(key = "step_card") {
            if (!state.stepMeta.supported) {
                UnsupportedSensorCard("Hardware Step Counter (TYPE_STEP_COUNTER)")
            } else {
                SensorCard(
                    title = "Hardware Step Counter",
                    icon = Icons.Default.DirectionsWalk,
                    badge = "${state.stepsSinceBoot ?: 0} steps"
                ) {
                    Text(
                        text = "Cumulative hardware steps since device boot: ${state.stepsSinceBoot ?: "Waiting for movement…"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun DecibelArcGauge(
    dbValue: Float,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val fraction = ((dbValue - 20f) / 100f).coerceIn(0f, 1f)
    Canvas(modifier = modifier) {
        val strokePx = 18.dp.toPx()
        val diameter = minOf(size.width, size.height * 1.45f) - strokePx
        val topLeft = Offset((size.width - diameter) / 2f, strokePx / 2f + 4.dp.toPx())
        val arcSize = Size(diameter, diameter)

        drawArc(
            color = trackColor,
            startAngle = 150f,
            sweepAngle = 240f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
        drawArc(
            color = accentColor,
            startAngle = 150f,
            sweepAngle = 240f * fraction,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun SparklineChart(
    values: List<Float>,
    minRange: Float,
    maxRange: Float,
    lineColor: Color,
    unit: String,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val span = (maxRange - minRange).coerceAtLeast(1f)
    Column {
        Canvas(modifier = modifier) {
            if (values.size < 2) {
                drawLine(
                    color = gridColor,
                    start = Offset(0f, size.height * 0.5f),
                    end = Offset(size.width, size.height * 0.5f),
                    strokeWidth = 1.dp.toPx()
                )
                return@Canvas
            }
            for (r in listOf(0.25f, 0.5f, 0.75f)) {
                val y = size.height * r
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val stepX = size.width / (values.size - 1).coerceAtLeast(1)
            val linePath = Path()
            val fillPath = Path()
            values.forEachIndexed { idx, v ->
                val x = idx * stepX
                val norm = ((v - minRange) / span).coerceIn(0f, 1f)
                val y = size.height * (1f - norm)
                if (idx == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, size.height)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo((values.size - 1) * stepX, size.height)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.3f), Color.Transparent)
                )
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Min scale: ${minRange.roundToInt()} $unit",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Max scale: ${maxRange.roundToInt()} $unit",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GnssSkyplotCanvas(
    satellites: List<GnssSatelliteInfo>,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val ringColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val cardTextStyle = TextStyle(color = labelColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    val svidTextStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 9.sp, fontWeight = FontWeight.Medium)

    Canvas(modifier = modifier) {
        val radius = (minOf(size.width, size.height) / 2f) - 18.dp.toPx()
        if (radius <= 0f) return@Canvas
        val center = Offset(size.width / 2f, size.height / 2f)

        // Concentric elevation circles: 0°, 30°, 60°
        listOf(1f, 2f / 3f, 1f / 3f).forEach { frac ->
            drawCircle(
                color = ringColor.copy(alpha = 0.65f),
                radius = radius * frac,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }
        // N-S and E-W crosshairs
        drawLine(ringColor.copy(alpha = 0.5f), Offset(center.x, center.y - radius), Offset(center.x, center.y + radius), 1.dp.toPx())
        drawLine(ringColor.copy(alpha = 0.5f), Offset(center.x - radius, center.y), Offset(center.x + radius, center.y), 1.dp.toPx())

        listOf("N" to Offset(center.x, center.y - radius - 10.dp.toPx()),
            "S" to Offset(center.x, center.y + radius + 10.dp.toPx()),
            "E" to Offset(center.x + radius + 10.dp.toPx(), center.y),
            "W" to Offset(center.x - radius - 10.dp.toPx(), center.y)
        ).forEach { (dir, pos) ->
            val m = textMeasurer.measure(dir, cardTextStyle)
            drawText(
                textLayoutResult = m,
                topLeft = Offset(pos.x - m.size.width / 2f, pos.y - m.size.height / 2f)
            )
        }

        satellites.forEach { sat ->
            val elev = sat.elevationDeg.coerceIn(0f, 90f)
            val r = radius * ((90f - elev) / 90f)
            val azRad = sat.azimuthDeg * (PI / 180.0)
            val sx = center.x + (r * sin(azRad)).toFloat()
            val sy = center.y - (r * cos(azRad)).toFloat()
            val dotColor = Color(sat.constellation.colorHex)

            if (sat.usedInFix) {
                drawCircle(color = dotColor, radius = 6.dp.toPx(), center = Offset(sx, sy))
            } else {
                drawCircle(
                    color = dotColor,
                    radius = 5.dp.toPx(),
                    center = Offset(sx, sy),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
            if (sat.cn0DbHz >= 18f || sat.usedInFix) {
                val label = textMeasurer.measure("${sat.svid}", svidTextStyle)
                drawText(
                    textLayoutResult = label,
                    topLeft = Offset(sx + 7.dp.toPx(), sy - label.size.height / 2f)
                )
            }
        }
    }
}

@Composable
private fun SatelliteRowCard(sat: GnssSatelliteInfo) {
    val dotColor = Color(sat.constellation.colorHex)
    val signalRatio = (sat.cn0DbHz / 50f).coerceIn(0f, 1f)
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = "${sat.constellation.label} #${sat.svid}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (sat.bandLabel != "—") {
                        Text(
                            text = sat.bandLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (sat.usedInFix) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(dotColor.copy(alpha = 0.2f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "FIX",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = dotColor
                            )
                        }
                    }
                    Text(
                        text = String.format(Locale.US, "%.1f dB-Hz", sat.cn0DbHz),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            LinearProgressIndicator(
                progress = { signalRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = dotColor
            )
            Text(
                text = "Elev ${sat.elevationDeg.roundToInt()}° • Azim ${sat.azimuthDeg.roundToInt()}°" +
                    if (sat.hasEphemeris) " • Ephemeris" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SensorCard(
    title: String,
    icon: ImageVector,
    badge: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    body: String,
    buttonLabel: String,
    onGrant: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = onGrant) {
                Text(buttonLabel)
            }
        }
    }
}

@Composable
private fun UnsupportedSensorCard(sensorName: String) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(sensorName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "Not present on this device's hardware",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text("Unavailable", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun HardwareMetaCard(title: String, meta: SensorHardwareMeta, unit: String) {
    SensorCard(
        title = title,
        icon = Icons.Default.Sensors,
        badge = String.format(Locale.US, "%.2f mA", meta.powerMa)
    ) {
        Text(
            text = "${meta.name} • ${meta.vendor}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MetricPair("Max Range", String.format(Locale.US, "%.1f %s", meta.maxRange, unit))
            MetricPair("Resolution", String.format(Locale.US, "%.4f %s", meta.resolution, unit))
        }
    }
}

@Composable
private fun MetricPair(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ReferenceRow(range: String, desc: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(range, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
