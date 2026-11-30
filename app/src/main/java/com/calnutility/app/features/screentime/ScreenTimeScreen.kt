package com.calnutility.app.features.screentime

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.calnutility.app.core.haptics.LocalHapticHelper
import com.calnutility.app.features.privacy.AppIconImage
import com.calnutility.app.features.privacy.PermissionDashboardRepository
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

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

    LaunchedEffect(reloadTrigger) {
        loading = true
        hasUsageAccess = PermissionDashboardRepository.hasUsageAccess(context)
        if (hasUsageAccess) {
            summary = ScreenTimeRepository.loadSummary(context)
            ScreenTimeMonitorWorker.schedule(context)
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
                    IconButton(onClick = {
                        haptics.tap()
                        showLimitDialog = true
                    }) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = "Daily Limit Settings")
                    }
                    IconButton(onClick = {
                        haptics.tap()
                        reloadTrigger++
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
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
                            "Android locks Digital Wellbeing's private database, so CalnUtility reads your screen time directly from Android's UsageStats system API once you grant Usage Access.",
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
                        OutlinedButton(onClick = { reloadTrigger++ }) {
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
                            LinearProgressIndicator(
                                progress = { progress },
                                color = if (overLimit) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = if (overLimit) "Daily limit reached!"
                                else "${ScreenTimeRepository.formatDuration(limitMillis - data.todayTotalMillis)} remaining before alert",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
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
                            AppIconImage(entry.icon, modifier = Modifier.size(38.dp))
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
                            }
                        )
                    }
                    Text(
                        "Notify after: ${ScreenTimeRepository.formatMinutes(sliderMin)} per day",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Slider(
                        value = sliderMin.toFloat(),
                        onValueChange = { sliderMin = ((it / 30f).roundToInt() * 30).coerceIn(30, 600) },
                        valueRange = 30f..600f
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(120, 180, 240, 360).forEach { mins ->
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
                    ScreenTimeMonitorWorker.schedule(context)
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
                    .height(110.dp)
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
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                bars.forEach { bar ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(bar.dayLabel, style = MaterialTheme.typography.labelMedium)
                        Text(
                            ScreenTimeRepository.formatDuration(bar.totalMillis),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
