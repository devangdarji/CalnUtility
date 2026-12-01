package com.calnutility.app.features.screentime

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.calnutility.app.core.haptics.LocalHapticHelper
import com.calnutility.app.core.ui.AppIconImage
import com.calnutility.app.features.privacy.PermissionDashboardRepository
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private val piePalette = listOf(
    Color(0xFF1B6B52),
    Color(0xFF1565C0),
    Color(0xFFE65100),
    Color(0xFF6A1B9A),
    Color(0xFFC62828),
    Color(0xFF78909C)
)

private fun openNativeDigitalWellbeing(context: Context) {
    val pm = context.packageManager

    // 1. Standard Android Digital Wellbeing settings action
    val settingsIntent = Intent("android.settings.DIGITAL_WELLBEING_SETTINGS")
    if (settingsIntent.resolveActivity(pm) != null) {
        runCatching {
            context.startActivity(settingsIntent)
            return
        }
    }

    // 2. Explicit known Digital Wellbeing / OEM Screen Time components
    val explicitTargets = listOf(
        "com.google.android.apps.wellbeing" to "com.google.android.apps.wellbeing.settings.TopLevelSettingsActivity",
        "com.google.android.apps.wellbeing" to "com.google.android.apps.wellbeing.home.ui.HomeActivity",
        "com.xiaomi.misettings" to "com.xiaomi.misettings.usagestats.UsageStatsMainActivity",
        "com.xiaomi.misettings" to "com.xiaomi.misettings.usagestats.home.ui.HomeActivity",
        "com.samsung.android.forest" to "com.samsung.android.forest.home.HomeActivity"
    )
    for ((pkg, cls) in explicitTargets) {
        val compIntent = Intent().setClassName(pkg, cls)
        if (compIntent.resolveActivity(pm) != null) {
            runCatching {
                context.startActivity(compIntent)
                return
            }
        }
    }

    // 3. Fallback: launch any wellbeing / greenguard package directly via launcher or exported activity
    val candidatePkgs = listOf(
        "com.google.android.apps.wellbeing",
        "com.xiaomi.misettings",
        "com.miui.greenguard",
        "com.samsung.android.forest",
        "com.coloros.digitalwellbeing",
        "com.oplus.digitalwellbeing",
        "com.vivo.familycare"
    )
    for (pkg in candidatePkgs) {
        pm.getLaunchIntentForPackage(pkg)?.let {
            runCatching {
                context.startActivity(it)
                return
            }
        }
        runCatching {
            val pkgInfo = pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES)
            val exportedAct = pkgInfo.activities?.firstOrNull {
                it.exported && (it.name.contains("Wellbeing", true) || it.name.contains("UsageStats", true) || it.name.contains("Home", true))
            }
            if (exportedAct != null) {
                context.startActivity(Intent().setClassName(pkg, exportedAct.name))
                return
            }
        }
    }

    // 4. Open System Settings (never confusingly open Usage Access permission list)
    Toast.makeText(context, "Digital Wellbeing app not exposed directly; opening Settings", Toast.LENGTH_SHORT).show()
    runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenTimeScreen(
    dailyLimitMinutes: Int,
    alertsEnabled: Boolean,
    onDailyLimitChange: (Int) -> Unit,
    onAlertsEnabledChange: (Boolean) -> Unit,
    onOpenDrawer: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticHelper.current
    val listState = rememberLazyListState()

    var hasUsageAccess by remember { mutableStateOf(PermissionDashboardRepository.hasUsageAccess(context)) }
    var summary by remember { mutableStateOf<ScreenTimeSummary?>(null) }
    var loading by remember { mutableStateOf(true) }
    var reloadTrigger by remember { mutableIntStateOf(0) }
    var appLimits by remember { mutableStateOf(ScreenTimeRepository.loadAppLimits(context)) }
    var editingAppLimit by remember { mutableStateOf<AppUsageEntry?>(null) }
    var showLimitDialog by remember { mutableStateOf(false) }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                reloadTrigger++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(reloadTrigger) {
        if (summary == null) loading = true
        hasUsageAccess = PermissionDashboardRepository.hasUsageAccess(context)
        if (hasUsageAccess) {
            summary = ScreenTimeRepository.loadSummary(context, forceRefresh = false)
            if (alertsEnabled) {
                ScreenTimeMonitorWorker.schedule(context, runImmediate = false)
            } else {
                ScreenTimeMonitorWorker.cancel(context)
            }
        }
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Screen Time", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = {
                        haptics.tap()
                        onOpenDrawer()
                    }) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu")
                    }
                },
                actions = {
                    Row(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .clickable {
                                haptics.tap()
                                openNativeDigitalWellbeing(context)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Wellbeing",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            softWrap = false
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Open Digital Wellbeing",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        if (!hasUsageAccess) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(shape = RoundedCornerShape(24.dp)) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text("Usage Access Required", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "Grant Usage Access so CalnUtility can compute your screen time, pie chart breakdown, app open counts, and limit alerts.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = {
                                haptics.tap()
                                context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Grant Usage Access")
                        }
                        OutlinedButton(onClick = {
                            haptics.tap()
                            openNativeDigitalWellbeing(context)
                        }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Digital Wellbeing")
                        }
                        TextButton(onClick = { reloadTrigger++ }) {
                            Text("I've Granted It — Refresh")
                        }
                    }
                }
            }
        } else if (loading || summary == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            val data = summary!!
            val limitMillis = TimeUnit.MINUTES.toMillis(dailyLimitMinutes.toLong()).coerceAtLeast(1L)
            val progress = (data.todayTotalMillis.toFloat() / limitMillis.toFloat()).coerceIn(0f, 1f)
            val overLimit = data.todayTotalMillis >= limitMillis

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (overLimit) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                            } else {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            }
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Today's Screen Time", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    "Goal: ${ScreenTimeRepository.formatMinutes(dailyLimitMinutes)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { showLimitDialog = true }
                                )
                            }
                            Text(
                                text = ScreenTimeRepository.formatDuration(data.todayTotalMillis),
                                style = MaterialTheme.typography.displayLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${data.todayTotalOpens} app opens • ${data.todayUnlocks} unlocks",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LinearProgressIndicator(
                                progress = { progress },
                                color = if (overLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (overLimit) "Daily limit reached!"
                                    else "${ScreenTimeRepository.formatDuration(limitMillis - data.todayTotalMillis)} remaining",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(
                                    text = "Adjust goal",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable {
                                        haptics.tap()
                                        showLimitDialog = true
                                    }
                                )
                            }
                        }
                    }
                }

                // Pie Chart breakdown of Today's Screen Time
                if (data.todayApps.isNotEmpty() && data.todayTotalMillis > 0L) {
                    item {
                        ScreenTimePieChartCard(
                            totalMillis = data.todayTotalMillis,
                            apps = data.todayApps
                        )
                    }
                }

                // 7-Day Bar Chart
                item {
                    WeeklyUsageChart(bars = data.weeklyBars)
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Apps Used Today (${data.todayApps.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Tap app to set limit",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                val maxAppMillis = data.todayApps.maxOfOrNull { it.totalMillis }?.coerceAtLeast(1L) ?: 1L
                items(data.todayApps, key = { it.packageName }) { entry ->
                    val existingLimit = appLimits.find { it.packageName == entry.packageName }
                    val appOver = existingLimit != null &&
                        TimeUnit.MILLISECONDS.toMinutes(entry.totalMillis) >= existingLimit.limitMinutes

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptics.tap()
                                editingAppLimit = entry
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIconImage(entry.icon, cacheKey = entry.packageName, modifier = Modifier.size(38.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        entry.appName,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        ScreenTimeRepository.formatDuration(entry.totalMillis),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (appOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (entry.totalMillis.toFloat() / maxAppMillis.toFloat()).coerceIn(0f, 1f) },
                                    color = if (appOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                val sub = buildList {
                                    add("${entry.launchCount} opens")
                                    if (existingLimit != null) {
                                        add("Limit: ${ScreenTimeRepository.formatMinutes(existingLimit.limitMinutes)}")
                                    }
                                }.joinToString(" • ")
                                Text(sub, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    if (showLimitDialog) {
        var sliderMin by remember(dailyLimitMinutes) { mutableIntStateOf(dailyLimitMinutes) }
        AlertDialog(
            onDismissRequest = { showLimitDialog = false },
            title = { Text("Daily Screen Time Alert") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Enable Alert Notifications")
                        Switch(
                            checked = alertsEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                                        != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                                onAlertsEnabledChange(enabled)
                                if (!enabled) {
                                    ScreenTimeMonitorWorker.cancel(context)
                                }
                            }
                        )
                    }
                    Text(
                        "Notify after: ${ScreenTimeRepository.formatMinutes(sliderMin)} per day",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Slider(
                        value = sliderMin.toFloat(),
                        onValueChange = { sliderMin = ((it / 15f).roundToInt() * 15).coerceIn(15, 600) },
                        valueRange = 15f..600f
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(60, 120, 180, 240, 360).forEach { mins ->
                            FilterChip(
                                selected = sliderMin == mins,
                                onClick = { sliderMin = mins },
                                label = { Text(ScreenTimeRepository.formatMinutes(mins)) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onDailyLimitChange(sliderMin)
                    if (alertsEnabled) {
                        ScreenTimeMonitorWorker.schedule(context)
                    } else {
                        ScreenTimeMonitorWorker.cancel(context)
                    }
                    showLimitDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showLimitDialog = false }) { Text("Cancel") }
            }
        )
    }

    editingAppLimit?.let { entry ->
        val current = appLimits.find { it.packageName == entry.packageName }?.limitMinutes ?: 45
        var selectedMin by remember { mutableIntStateOf(current) }
        AlertDialog(
            onDismissRequest = { editingAppLimit = null },
            title = { Text("Limit: ${entry.appName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Alert me when ${entry.appName} exceeds ${ScreenTimeRepository.formatMinutes(selectedMin)} today:")
                    Slider(
                        value = selectedMin.toFloat(),
                        onValueChange = { selectedMin = ((it / 15f).roundToInt() * 15).coerceIn(15, 240) },
                        valueRange = 15f..240f
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    val updated = appLimits.filterNot { it.packageName == entry.packageName } +
                        AppTimeLimit(entry.packageName, entry.appName, selectedMin)
                    appLimits = updated
                    ScreenTimeRepository.saveAppLimits(context, updated)
                    ScreenTimeMonitorWorker.schedule(context)
                    editingAppLimit = null
                }) { Text("Set Limit") }
            },
            dismissButton = {
                Row {
                    if (appLimits.any { it.packageName == entry.packageName }) {
                        TextButton(onClick = {
                            val updated = appLimits.filterNot { it.packageName == entry.packageName }
                            appLimits = updated
                            ScreenTimeRepository.saveAppLimits(context, updated)
                            editingAppLimit = null
                        }) { Text("Remove") }
                    }
                    TextButton(onClick = { editingAppLimit = null }) { Text("Cancel") }
                }
            }
        )
    }
}

@Composable
private fun ScreenTimePieChartCard(
    totalMillis: Long,
    apps: List<AppUsageEntry>
) {
    val top5 = apps.take(5)
    val topSum = top5.sumOf { it.totalMillis }
    val othersMillis = (totalMillis - topSum).coerceAtLeast(0L)
    val slices = buildList {
        top5.forEachIndexed { idx, app ->
            add(Triple(app.appName, app.totalMillis, piePalette[idx % piePalette.size]))
        }
        if (othersMillis > 0L) {
            add(Triple("Others", othersMillis, piePalette[5]))
        }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Usage Share (Pie Chart)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(modifier = Modifier.size(132.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeW = 24.dp.toPx()
                        val diameter = size.minDimension - strokeW
                        val topLeft = Offset(strokeW / 2f, strokeW / 2f)
                        var startAngle = -90f
                        slices.forEach { (_, millis, color) ->
                            val sweep = (millis.toFloat() / totalMillis.toFloat()) * 360f
                            if (sweep > 0.5f) {
                                drawArc(
                                    color = color,
                                    startAngle = startAngle,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = Size(diameter, diameter),
                                    style = Stroke(width = strokeW, cap = StrokeCap.Butt)
                                )
                                startAngle += sweep
                            }
                        }
                    }
                    Text(
                        ScreenTimeRepository.formatDuration(totalMillis),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    slices.forEach { (name, millis, color) ->
                        val pct = ((millis.toDouble() / totalMillis.toDouble()) * 100.0).roundToInt()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(color)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyUsageChart(bars: List<DailyUsageBar>) {
    val maxVal = bars.maxOfOrNull { it.totalMillis }?.coerceAtLeast(1L) ?: 1L
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondaryContainer

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Last 7 Days", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
            ) {
                val barCount = bars.size.coerceAtLeast(1)
                val slotWidth = size.width / barCount
                val barWidth = slotWidth * 0.48f
                bars.forEachIndexed { idx, bar ->
                    val ratio = (bar.totalMillis.toFloat() / maxVal.toFloat()).coerceIn(0.05f, 1f)
                    val barHeight = size.height * ratio
                    val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                    val y = size.height - barHeight
                    drawRoundRect(
                        color = if (idx == bars.lastIndex) primary else secondary,
                        topLeft = Offset(x, y),
                        size = Size(barWidth, barHeight),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f, 12f)
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                bars.forEach { bar ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = bar.dayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = ScreenTimeRepository.formatDurationCompact(bar.totalMillis),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}
