package com.calnutility.app.features.stats

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.DeveloperMode
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SettingsApplications
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.calnutility.app.core.haptics.LocalHapticHelper
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MAX_GRAPH_SAMPLES = 40

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemStatsScreen(onOpenDrawer: () -> Unit) {
    val context = LocalContext.current
    val haptics = LocalHapticHelper.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val listState = rememberLazyListState()

    var isPaused by rememberSaveable { mutableStateOf(false) }
    var intervalMs by rememberSaveable { mutableLongStateOf(1000L) }
    var showIntervalMenu by remember { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf<SystemStatsSnapshot?>(null) }

    val sampler = remember { SystemStatsSampler() }
    val ramHistory = remember { mutableStateListOf<Float>() }
    val cpuHistory = remember { mutableStateListOf<Float>() }
    val rxHistory = remember { mutableStateListOf<Float>() }
    val txHistory = remember { mutableStateListOf<Float>() }

    // Polls strictly while this screen is actively visible (STARTED); 0% background cost.
    LaunchedEffect(lifecycleOwner, isPaused, intervalMs) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (snapshot == null) {
                val first = sampler.sample(context)
                snapshot = first
                ramHistory.add(first.ramUsedPercent)
                first.cpuClockAvgPercent?.let { cpuHistory.add(it) }
                rxHistory.add(first.rxBytesPerSec / 1024f)
                txHistory.add(first.txBytesPerSec / 1024f)
            }
            if (isPaused) return@repeatOnLifecycle
            while (true) {
                delay(intervalMs)
                val next = sampler.sample(context)
                snapshot = next
                appendBounded(ramHistory, next.ramUsedPercent)
                next.cpuClockAvgPercent?.let { appendBounded(cpuHistory, it) }
                appendBounded(rxHistory, next.rxBytesPerSec / 1024f)
                appendBounded(txHistory, next.txBytesPerSec / 1024f)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("System Stats", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (isPaused) "Paused • 0% polling" else "Live • every ${intervalMs / 1000}s (foreground only)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                        isPaused = !isPaused
                    }) {
                        Icon(
                            imageVector = if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = if (isPaused) "Resume live polling" else "Pause live polling"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        val stats = snapshot
        if (stats == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Sampling interval dropdown & CalnUtility own lightweight footprint pill
                item(key = "controls") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            FilledTonalButton(onClick = {
                                haptics.tap()
                                showIntervalMenu = true
                            }) {
                                Text(
                                    text = if (isPaused) "Paused" else "Poll: ${intervalMs / 1000}s",
                                    maxLines = 1
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "Select interval")
                            }
                            DropdownMenu(
                                expanded = showIntervalMenu,
                                onDismissRequest = { showIntervalMenu = false }
                            ) {
                                listOf(1000L to "Every 1s (Default)", 2000L to "Every 2s", 5000L to "Every 5s", 10000L to "Every 10s", 30000L to "Every 30s").forEach { (ms, label) ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(if (!isPaused && intervalMs == ms) "✓ $label" else label)
                                        },
                                        onClick = {
                                            haptics.tap()
                                            intervalMs = ms
                                            isPaused = false
                                            showIntervalMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        val selfFootprint = buildString {
                            append("App: ")
                            append(StatsFormatters.formatBytes(stats.appHeapUsedBytes + stats.appNativeHeapBytes))
                            stats.appOwnCpuPercent?.let {
                                append(String.format(Locale.US, " • %.1f%% CPU", it))
                            }
                        }
                        Text(
                            text = selfFootprint,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 1. RAM Card + Live Graph
                item(key = "ram") {
                    SectionCard(
                        title = "Memory (RAM)",
                        icon = Icons.Default.Memory,
                        badge = "${stats.ramUsedPercent.roundToInt()}% used"
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatPair("Used", StatsFormatters.formatBytes(stats.usedRamBytes))
                            StatPair("Free", StatsFormatters.formatBytes(stats.availRamBytes))
                            StatPair("Total", StatsFormatters.formatBytes(stats.totalRamBytes))
                        }
                        LinearProgressIndicator(
                            progress = { (stats.ramUsedPercent / 100f).coerceIn(0f, 1f) },
                            color = if (stats.lowMemory) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (ramHistory.size >= 2) {
                            LiveSparklineChart(
                                seriesA = ramHistory.toList(),
                                colorA = MaterialTheme.colorScheme.primary,
                                maxScale = 100f,
                                labelA = "RAM %",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(78.dp)
                            )
                        }
                        Text(
                            text = "App Heap: ${StatsFormatters.formatBytes(stats.appHeapUsedBytes)} • Native: ${StatsFormatters.formatBytes(stats.appNativeHeapBytes)}" +
                                if (stats.lowMemory) " • Low Memory Warning" else "",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (stats.lowMemory) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 2. Network Card + Live Download/Upload Dual Graph
                item(key = "network") {
                    val rxColor = Color(0xFF2ED17A)
                    val txColor = Color(0xFFFFA726)
                    val maxKbps = maxOf(
                        64f,
                        (rxHistory.maxOrNull() ?: 0f),
                        (txHistory.maxOrNull() ?: 0f)
                    ) * 1.15f

                    SectionCard(
                        title = "Network & Speed",
                        icon = Icons.Default.NetworkCheck,
                        badge = if (stats.isInternetValidated) "${stats.connectionType} • Online" else stats.connectionType
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatPair("Download (Rx)", StatsFormatters.formatSpeed(stats.rxBytesPerSec), accentColor = rxColor)
                            StatPair("Upload (Tx)", StatsFormatters.formatSpeed(stats.txBytesPerSec), accentColor = txColor)
                            StatPair(
                                "Link",
                                stats.linkDownMbps?.let { "$it Mbps" } ?: "—"
                            )
                        }
                        if (rxHistory.size >= 2) {
                            LiveSparklineChart(
                                seriesA = rxHistory.toList(),
                                colorA = rxColor,
                                labelA = "Down",
                                seriesB = txHistory.toList(),
                                colorB = txColor,
                                labelB = "Up",
                                maxScale = maxKbps,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(84.dp)
                            )
                        }
                        val netMeta = buildList {
                            add("Boot Rx: ${StatsFormatters.formatBytes(stats.totalRxBootBytes)}")
                            add("Boot Tx: ${StatsFormatters.formatBytes(stats.totalTxBootBytes)}")
                            if (stats.mobileRxBootBytes + stats.mobileTxBootBytes > 0L) {
                                add("Mobile: ${StatsFormatters.formatBytes(stats.mobileRxBootBytes + stats.mobileTxBootBytes)}")
                            }
                            stats.signalDbm?.let { add("Signal: $it dBm") }
                        }.joinToString(" • ")
                        Text(
                            text = netMeta,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 3. CPU & Clocks Card + Live Graph + Per-Core Bars
                item(key = "cpu") {
                    val badgeText = stats.cpuClockAvgPercent?.let { "${it.roundToInt()}% clock" }
                        ?: "${stats.coreCount} cores"
                    SectionCard(
                        title = "CPU & Processor",
                        icon = Icons.Default.Speed,
                        badge = badgeText
                    ) {
                        Text(
                            text = "${stats.socName} • ${stats.coreCount} Cores (${stats.abiList})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        stats.loadAvgText?.let { load ->
                            Text(
                                text = "System Load Avg (1m • 5m • 15m): $load",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (cpuHistory.size >= 2) {
                            LiveSparklineChart(
                                seriesA = cpuHistory.toList(),
                                colorA = MaterialTheme.colorScheme.tertiary,
                                maxScale = 100f,
                                labelA = "Avg Clock %",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(78.dp)
                            )
                        }
                        val anyFreqReadable = stats.cores.any { it.curMhz != null }
                        if (anyFreqReadable) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                stats.cores.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        pair.forEach { core ->
                                            CpuCoreTile(core = core, modifier = Modifier.weight(1f))
                                        }
                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Note: Android SELinux on this device hides kernel CPU frequency/stat counters from third-party apps.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 4. Battery, Power & Thermal Card
                item(key = "battery") {
                    val tempColor = when {
                        stats.batteryTempC >= 42f -> MaterialTheme.colorScheme.error
                        stats.batteryTempC >= 37f -> Color(0xFFFFA726)
                        else -> Color(0xFF2ED17A)
                    }
                    SectionCard(
                        title = "Battery & Thermal",
                        icon = Icons.Default.BatteryChargingFull,
                        badge = "${stats.batteryPercent}% • ${stats.batteryStatus}"
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatPair(
                                "Temperature",
                                String.format(Locale.US, "%.1f°C", stats.batteryTempC),
                                accentColor = tempColor
                            )
                            StatPair(
                                "Current",
                                stats.batteryCurrentMa?.let { ma ->
                                    val sign = if (stats.batteryStatus == "Charging" && ma > 0) "+" else ""
                                    String.format(Locale.US, "%s%.0f mA", sign, abs(ma))
                                } ?: "—"
                            )
                            StatPair(
                                "Power",
                                stats.batteryWatts?.let { String.format(Locale.US, "%.1f W", it) } ?: "—"
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatPair("Thermal", stats.thermalStatusLabel)
                            StatPair(
                                "Voltage",
                                if (stats.batteryVoltageMv > 0) {
                                    String.format(Locale.US, "%.2f V", stats.batteryVoltageMv / 1000f)
                                } else {
                                    "—"
                                }
                            )
                            StatPair("Source", stats.plugSource)
                        }
                        Text(
                            text = "Health: ${stats.batteryHealth}" +
                                if (stats.isPowerSaveMode) " • Battery Saver ON" else "",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 5. Internal Storage & Device Runtime Card
                item(key = "storage_device") {
                    SectionCard(
                        title = "Storage & Device Runtime",
                        icon = Icons.Default.Storage,
                        badge = "${stats.storageUsedPercent.roundToInt()}% full"
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatPair("Used", StatsFormatters.formatStorageBytes(stats.usedStorageBytes))
                            StatPair("Free", StatsFormatters.formatStorageBytes(stats.availStorageBytes))
                            StatPair("Total", StatsFormatters.formatStorageBytes(stats.totalStorageBytes))
                        }
                        LinearProgressIndicator(
                            progress = { (stats.storageUsedPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatPair("Uptime", StatsFormatters.formatUptime(stats.uptimeElapsedMs))
                            StatPair("Deep Sleep", StatsFormatters.formatUptime(stats.deepSleepMs))
                            StatPair("Display", stats.refreshRateHz?.let { "$it Hz" } ?: "—")
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.PhoneAndroid,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val devText = buildList {
                                add(stats.deviceModel)
                                add(stats.androidVersion)
                                stats.resolutionText?.let { add(it) }
                            }.joinToString(" • ")
                            Text(
                                text = devText,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 6. Native Android System & Developer Shortcuts
                item(key = "native_shortcuts") {
                    SectionCard(
                        title = "Android System Shortcuts",
                        icon = Icons.Default.SettingsApplications,
                        badge = "Native OS"
                    ) {
                        Text(
                            text = "Open Android's built-in hardware specifications or Developer Options (Running Services, Memory profiler, GPU monitoring).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    haptics.tap()
                                    val opened = runCatching {
                                        context.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS))
                                    }.isSuccess
                                    if (!opened) {
                                        runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "About Phone",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    haptics.tap()
                                    val devOpened = runCatching {
                                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                                    }.isSuccess
                                    if (!devOpened) {
                                        Toast.makeText(
                                            context,
                                            "Developer Options disabled — tap Build Number 7x in About Phone",
                                            Toast.LENGTH_LONG
                                        ).show()
                                        runCatching {
                                            context.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS))
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Default.DeveloperMode, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Developer",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                item(key = "bottom_pad") { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

private fun appendBounded(list: MutableList<Float>, value: Float) {
    list.add(value)
    while (list.size > MAX_GRAPH_SAMPLES) {
        list.removeAt(0)
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: ImageVector,
    badge: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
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
private fun StatPair(
    label: String,
    value: String,
    accentColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = accentColor
        )
    }
}

@Composable
private fun CpuCoreTile(core: CpuCoreFreq, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("CPU ${core.coreIndex}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            Text(
                text = when {
                    !core.online -> "Offline"
                    core.curMhz != null -> "${core.curMhz} MHz"
                    else -> "—"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        LinearProgressIndicator(
            progress = { core.loadFraction ?: 0f },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun LiveSparklineChart(
    seriesA: List<Float>,
    colorA: Color,
    labelA: String,
    seriesB: List<Float>? = null,
    colorB: Color = Color.Transparent,
    labelB: String? = null,
    maxScale: Float,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(
            modifier = modifier
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.7f))
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            val w = size.width
            val h = size.height
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                val y = h * frac
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx(), pathEffect = dash)
            }

            fun drawSeries(values: List<Float>, color: Color, fillArea: Boolean) {
                if (values.size < 2) return
                val safeMax = maxScale.coerceAtLeast(1f)
                val stepX = w / (MAX_GRAPH_SAMPLES - 1).coerceAtLeast(1)
                val startOffset = (MAX_GRAPH_SAMPLES - values.size) * stepX

                val linePath = Path()
                val fillPath = Path()
                var lastX = 0f
                var lastY = h

                values.forEachIndexed { idx, v ->
                    val x = startOffset + idx * stepX
                    val y = h - ((v / safeMax).coerceIn(0f, 1f) * h)
                    if (idx == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, h)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                    lastX = x
                    lastY = y
                }
                fillPath.lineTo(lastX, h)
                fillPath.close()

                if (fillArea) {
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0.02f))
                        )
                    )
                }
                drawPath(
                    path = linePath,
                    color = color,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawCircle(color = color, radius = 3.5.dp.toPx(), center = Offset(lastX, lastY))
            }

            drawSeries(seriesA, colorA, fillArea = true)
            if (seriesB != null) {
                drawSeries(seriesB, colorB, fillArea = false)
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(colorA))
                Text(labelA, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (seriesB != null && labelB != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(colorB))
                    Text(labelB, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
