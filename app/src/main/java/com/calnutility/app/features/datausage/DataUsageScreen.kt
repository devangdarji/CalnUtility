package com.calnutility.app.features.datausage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.calnutility.app.core.haptics.LocalHapticHelper
import com.calnutility.app.core.ui.AppIconImage
import com.calnutility.app.features.privacy.PermissionDashboardRepository
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private enum class NetworkTypeFilter(val label: String) {
    ALL("All"),
    MOBILE("Mobile Data"),
    WIFI("Wi-Fi")
}

private val usagePiePalette = listOf(
    Color(0xFF1565C0),
    Color(0xFF2ED17A),
    Color(0xFFFFA726),
    Color(0xFFAB47BC),
    Color(0xFFEF5350),
    Color(0xFF78909C)
)

private val mobileColor = Color(0xFFFF9800)
private val wifiColor = Color(0xFF2196F3)

private fun openNativeDataUsageSettings(context: Context) {
    val intents = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            add(Intent(Settings.ACTION_DATA_USAGE_SETTINGS))
        }
        add(Intent(Settings.ACTION_DATA_ROAMING_SETTINGS))
        add(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        add(Intent(Settings.ACTION_SETTINGS))
    }
    for (intent in intents) {
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataUsageScreen(onOpenDrawer: () -> Unit) {
    val context = LocalContext.current
    val haptics = LocalHapticHelper.current
    val listState = rememberLazyListState()

    var selectedPeriod by rememberSaveable { mutableStateOf(DataUsagePeriod.CURRENT_MONTH) }
    var networkFilter by rememberSaveable { mutableStateOf(NetworkTypeFilter.ALL) }
    var showSearchBar by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    var hasUsageAccess by remember { mutableStateOf(PermissionDashboardRepository.hasUsageAccess(context)) }
    var summary by remember { mutableStateOf<DataUsageSummary?>(null) }
    var loading by remember { mutableStateOf(true) }
    var reloadTrigger by remember { mutableIntStateOf(0) }
    var selectedApp by remember { mutableStateOf<AppDataUsageEntry?>(null) }

    var mobileLimitGb by remember { mutableIntStateOf(DataUsageRepository.getMonthlyMobileLimitGb(context)) }
    var showPlanLimitDialog by remember { mutableStateOf(false) }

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

    LaunchedEffect(selectedPeriod, reloadTrigger) {
        if (summary == null || summary?.period != selectedPeriod) {
            loading = true
        }
        hasUsageAccess = PermissionDashboardRepository.hasUsageAccess(context)
        if (hasUsageAccess) {
            summary = DataUsageRepository.loadSummary(
                context = context,
                period = selectedPeriod,
                forceRefresh = false
            )
        }
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Data Usage", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = {
                        haptics.tap()
                        onOpenDrawer()
                    }) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu")
                    }
                },
                actions = {
                    if (hasUsageAccess) {
                        IconButton(onClick = {
                            haptics.tap()
                            showSearchBar = !showSearchBar
                            if (!showSearchBar) searchQuery = ""
                        }) {
                            Icon(
                                if (showSearchBar) Icons.Default.Close else Icons.Default.Search,
                                contentDescription = "Search apps"
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .clickable {
                                haptics.tap()
                                openNativeDataUsageSettings(context)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "OS Meter",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            softWrap = false
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Open Android Data Usage Meter",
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
                            Icons.Default.DataUsage,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text("Usage Access Required", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "Grant Usage Access so CalnUtility can read Android's NetworkStatsManager for monthly Wi-Fi & Mobile Data totals and app-wise consumption.",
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
                        OutlinedButton(
                            onClick = {
                                haptics.tap()
                                openNativeDataUsageSettings(context)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open System Data Meter")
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

            val visibleApps = remember(data.apps, networkFilter, searchQuery) {
                data.apps
                    .filter { app ->
                        val typeMatch = when (networkFilter) {
                            NetworkTypeFilter.ALL -> app.totalBytes > 0L
                            NetworkTypeFilter.MOBILE -> app.mobileTotalBytes > 0L
                            NetworkTypeFilter.WIFI -> app.wifiTotalBytes > 0L
                        }
                        val queryMatch = searchQuery.isBlank() ||
                            app.appName.contains(searchQuery, ignoreCase = true) ||
                            (app.packageName?.contains(searchQuery, ignoreCase = true) == true)
                        typeMatch && queryMatch
                    }
                    .sortedByDescending {
                        when (networkFilter) {
                            NetworkTypeFilter.ALL -> it.totalBytes
                            NetworkTypeFilter.MOBILE -> it.mobileTotalBytes
                            NetworkTypeFilter.WIFI -> it.wifiTotalBytes
                        }
                    }
            }

            val maxAppBytes = visibleApps.maxOfOrNull {
                when (networkFilter) {
                    NetworkTypeFilter.ALL -> it.totalBytes
                    NetworkTypeFilter.MOBILE -> it.mobileTotalBytes
                    NetworkTypeFilter.WIFI -> it.wifiTotalBytes
                }
            }?.coerceAtLeast(1L) ?: 1L

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "search_bar") {
                    AnimatedVisibility(visible = showSearchBar) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            placeholder = { Text("Search app name or package…") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Period selector: This Month / Last Month / 7 Days / Today
                item(key = "period_tabs") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DataUsagePeriod.entries.forEach { period ->
                            FilterChip(
                                selected = selectedPeriod == period,
                                onClick = {
                                    haptics.tap()
                                    selectedPeriod = period
                                },
                                label = { Text(period.label) }
                            )
                        }
                    }
                }

                // Hero Summary + Insights + Native Data Meter Redirect
                item(key = "hero_summary") {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${data.period.label} (${data.periodRangeLabel})",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                )
                                Text(
                                    text = if (mobileLimitGb > 0) "Plan: ${mobileLimitGb} GB" else "Set Plan",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.clickable {
                                        haptics.tap()
                                        showPlanLimitDialog = true
                                    }
                                )
                            }

                            Text(
                                text = DataUsageRepository.formatDataBytes(data.totalBytes),
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.Bold
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(mobileColor.copy(alpha = 0.14f))
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.SimCard, contentDescription = null, tint = mobileColor, modifier = Modifier.size(18.dp))
                                    Column {
                                        Text("Mobile Data", style = MaterialTheme.typography.labelSmall)
                                        Text(
                                            DataUsageRepository.formatDataBytes(data.mobileBytes),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(wifiColor.copy(alpha = 0.14f))
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.Wifi, contentDescription = null, tint = wifiColor, modifier = Modifier.size(18.dp))
                                    Column {
                                        Text("Wi-Fi", style = MaterialTheme.typography.labelSmall)
                                        Text(
                                            DataUsageRepository.formatDataBytes(data.wifiBytes),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            if (mobileLimitGb > 0 && (selectedPeriod == DataUsagePeriod.CURRENT_MONTH || selectedPeriod == DataUsagePeriod.LAST_MONTH)) {
                                val limitBytes = mobileLimitGb.toLong() * 1024L * 1024L * 1024L
                                val ratio = (data.mobileBytes.toFloat() / limitBytes.toFloat()).coerceIn(0f, 1f)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    LinearProgressIndicator(
                                        progress = { ratio },
                                        color = if (data.mobileBytes >= limitBytes) MaterialTheme.colorScheme.error else mobileColor,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        text = "Mobile Plan: ${DataUsageRepository.formatDataBytes(data.mobileBytes)} / $mobileLimitGb GB (${(ratio * 100f).roundToInt()}%)",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }

                            val fgBgTotal = (data.foregroundBytes + data.backgroundBytes).coerceAtLeast(1L)
                            val fgPct = ((data.foregroundBytes.toDouble() / fgBgTotal) * 100.0).roundToInt()
                            val bgPct = (100 - fgPct).coerceAtLeast(0)

                            Text(
                                text = "↓ Download ${DataUsageRepository.formatDataBytes(data.totalRxBytes)} • ↑ Upload ${DataUsageRepository.formatDataBytes(data.totalTxBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Foreground $fgPct% (${DataUsageRepository.formatDataBytes(data.foregroundBytes)}) • Background $bgPct% (${DataUsageRepository.formatDataBytes(data.backgroundBytes)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            val insightRow = buildList {
                                add("Daily Avg: ${DataUsageRepository.formatDataBytes(data.dailyAverageBytes)}")
                                data.projectedMonthEndBytes?.let {
                                    add("Est. Month End: ${DataUsageRepository.formatDataBytes(it)}")
                                }
                                data.peakDayLabel?.let {
                                    add("Peak ($it): ${DataUsageRepository.formatDataBytes(data.peakDayBytes)}")
                                }
                            }.joinToString(" • ")
                            Text(
                                text = insightRow,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // Interactive Daily Bar Chart (supports full month & tap/slide selection)
                if (data.dailyBars.size > 1) {
                    item(key = "daily_chart") {
                        DailyDataBarChartCard(
                            bars = data.dailyBars,
                            filter = networkFilter
                        )
                    }
                }

                // Top Apps Share Pie Chart
                if (visibleApps.isNotEmpty()) {
                    item(key = "pie_chart") {
                        DataUsagePieChartCard(
                            apps = visibleApps,
                            filter = networkFilter
                        )
                    }
                }

                // App-wise filter header
                item(key = "apps_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Apps Data Usage (${visibleApps.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Tap for details",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NetworkTypeFilter.entries.forEach { filter ->
                                FilterChip(
                                    selected = networkFilter == filter,
                                    onClick = {
                                        haptics.tap()
                                        networkFilter = filter
                                    },
                                    label = { Text(filter.label) }
                                )
                            }
                        }
                    }
                }

                items(visibleApps, key = { it.key }) { entry ->
                    val shownBytes = when (networkFilter) {
                        NetworkTypeFilter.ALL -> entry.totalBytes
                        NetworkTypeFilter.MOBILE -> entry.mobileTotalBytes
                        NetworkTypeFilter.WIFI -> entry.wifiTotalBytes
                    }
                    val fraction = (shownBytes.toFloat() / maxAppBytes.toFloat()).coerceIn(0f, 1f)

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptics.tap()
                                selectedApp = entry
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIconImage(entry.icon, cacheKey = entry.key, modifier = Modifier.size(38.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = entry.appName,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = DataUsageRepository.formatDataBytes(shownBytes),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = when (networkFilter) {
                                            NetworkTypeFilter.MOBILE -> mobileColor
                                            NetworkTypeFilter.WIFI -> wifiColor
                                            NetworkTypeFilter.ALL -> MaterialTheme.colorScheme.primary
                                        }
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    color = when (networkFilter) {
                                        NetworkTypeFilter.MOBILE -> mobileColor
                                        NetworkTypeFilter.WIFI -> wifiColor
                                        NetworkTypeFilter.ALL -> MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                val breakdown = buildList {
                                    if (entry.mobileTotalBytes > 0L) add("Mobile: ${DataUsageRepository.formatDataBytes(entry.mobileTotalBytes)}")
                                    if (entry.wifiTotalBytes > 0L) add("Wi-Fi: ${DataUsageRepository.formatDataBytes(entry.wifiTotalBytes)}")
                                    if (entry.backgroundBytes > 0L) add("BG: ${DataUsageRepository.formatDataBytes(entry.backgroundBytes)}")
                                }.joinToString(" • ")
                                Text(
                                    text = breakdown,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                item(key = "bottom_space") { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    selectedApp?.let { app ->
        val totalPeriodBytes = (summary?.totalBytes ?: 1L).coerceAtLeast(1L)
        val sharePct = ((app.totalBytes.toDouble() / totalPeriodBytes.toDouble()) * 100.0)
        AlertDialog(
            onDismissRequest = { selectedApp = null },
            title = { Text(app.appName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    app.packageName?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        "Total: ${DataUsageRepository.formatDataBytes(app.totalBytes)} (${String.format("%.1f", sharePct)}% of period)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    HorizontalDivider()
                    Text("Mobile Data: ${DataUsageRepository.formatDataBytes(app.mobileTotalBytes)} (↓ ${DataUsageRepository.formatDataBytes(app.mobileRxBytes)} / ↑ ${DataUsageRepository.formatDataBytes(app.mobileTxBytes)})")
                    Text("Wi-Fi: ${DataUsageRepository.formatDataBytes(app.wifiTotalBytes)} (↓ ${DataUsageRepository.formatDataBytes(app.wifiRxBytes)} / ↑ ${DataUsageRepository.formatDataBytes(app.wifiTxBytes)})")
                    Text("Foreground: ${DataUsageRepository.formatDataBytes(app.foregroundBytes)}")
                    Text("Background: ${DataUsageRepository.formatDataBytes(app.backgroundBytes)}")
                }
            },
            confirmButton = {
                if (app.packageName != null && app.packageName != "android") {
                    TextButton(onClick = {
                        val pkg = app.packageName
                        selectedApp = null
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", pkg, null)
                                }
                            )
                        }
                    }) {
                        Text("App Info")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedApp = null }) { Text("Close") }
            }
        )
    }

    if (showPlanLimitDialog) {
        var sliderGb by remember(mobileLimitGb) { mutableIntStateOf(mobileLimitGb.coerceIn(0, 500)) }
        AlertDialog(
            onDismissRequest = { showPlanLimitDialog = false },
            title = { Text("Monthly Mobile Data Plan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (sliderGb == 0) "No monthly limit set" else "$sliderGb GB per month",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Slider(
                        value = sliderGb.toFloat(),
                        onValueChange = { sliderGb = ((it / 5f).roundToInt() * 5).coerceIn(0, 500) },
                        valueRange = 0f..500f
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(0 to "Off", 30 to "30 GB", 50 to "50 GB", 100 to "100 GB", 200 to "200 GB").forEach { (gb, label) ->
                            FilterChip(
                                selected = sliderGb == gb,
                                onClick = { sliderGb = gb },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    mobileLimitGb = sliderGb
                    DataUsageRepository.setMonthlyMobileLimitGb(context, sliderGb)
                    showPlanLimitDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showPlanLimitDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DailyDataBarChartCard(
    bars: List<DailyDataUsageBar>,
    filter: NetworkTypeFilter
) {
    val haptics = LocalHapticHelper.current
    var selectedIdx by remember(bars) { mutableStateOf<Int?>(null) }
    val selectedColor = Color(0xFF2ED17A)
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val fullDateFmt = remember { DateTimeFormatter.ofPattern("dd-MM-yyyy") }

    fun valueForBar(bar: DailyDataUsageBar): Long = when (filter) {
        NetworkTypeFilter.ALL -> bar.totalBytes
        NetworkTypeFilter.MOBILE -> bar.mobileBytes
        NetworkTypeFilter.WIFI -> bar.wifiBytes
    }

    val maxBytes = bars.maxOfOrNull { valueForBar(it) }?.coerceAtLeast(1L) ?: 1L
    val selectedBar = selectedIdx?.let { bars.getOrNull(it) }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Daily Usage (${filter.label})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (filter == NetworkTypeFilter.ALL) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(mobileColor))
                            Text("Mobile", style = MaterialTheme.typography.labelSmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(wifiColor))
                            Text("Wi-Fi", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Selected Day Callout Pill (or tap instruction)
            if (selectedBar != null) {
                val chosenTotal = valueForBar(selectedBar)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.9f))
                        .clickable {
                            haptics.tap()
                            selectedIdx = null
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = selectedBar.date.format(fullDateFmt),
                            style = MaterialTheme.typography.labelMedium,
                            color = selectedColor,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Mobile ${DataUsageRepository.formatDataBytes(selectedBar.mobileBytes)} • Wi-Fi ${DataUsageRepository.formatDataBytes(selectedBar.wifiBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = DataUsageRepository.formatDataBytes(chosenTotal),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = selectedColor
                    )
                }
            } else {
                Text(
                    text = "Tap or slide across any bar to inspect that day",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(145.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pointerInput(bars.size) {
                            detectTapGestures { offset ->
                                val count = bars.size.coerceAtLeast(1)
                                val idx = ((offset.x / size.width.toFloat()) * count).toInt().coerceIn(0, count - 1)
                                haptics.tap()
                                selectedIdx = if (selectedIdx == idx) null else idx
                            }
                        }
                        .pointerInput(bars.size) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                val count = bars.size.coerceAtLeast(1)
                                val idx = ((change.position.x / size.width.toFloat()) * count).toInt().coerceIn(0, count - 1)
                                if (selectedIdx != idx) {
                                    haptics.tap()
                                    selectedIdx = idx
                                }
                            }
                        }
                ) {
                    val count = bars.size.coerceAtLeast(1)
                    val slotW = size.width / count
                    val barW = (slotW * 0.66f).coerceIn(4.dp.toPx(), 24.dp.toPx())
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))

                    // Subtle horizontal grid lines (half & top)
                    listOf(0f, 0.5f, 1f).forEach { frac ->
                        val y = size.height * frac
                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 0.8.dp.toPx(), pathEffect = dash)
                    }

                    bars.forEachIndexed { idx, bar ->
                        val x = idx * slotW + (slotW - barW) / 2f
                        val isSelected = selectedIdx == idx
                        val hasSelection = selectedIdx != null

                        // Full-height dark background track bar like reference screenshot
                        drawRoundRect(
                            color = if (isSelected) selectedColor.copy(alpha = 0.16f) else trackColor,
                            topLeft = Offset(x, 0f),
                            size = Size(barW, size.height),
                            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
                        )

                        val barValue = valueForBar(bar)
                        if (barValue > 0L) {
                            val totalH = (barValue.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f) * size.height
                            val alpha = if (hasSelection && !isSelected) 0.28f else 1f

                            if (isSelected) {
                                drawRoundRect(
                                    color = selectedColor,
                                    topLeft = Offset(x, size.height - totalH),
                                    size = Size(barW, totalH),
                                    cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
                                )
                            } else when (filter) {
                                NetworkTypeFilter.ALL -> {
                                    val mobileH = (bar.mobileBytes.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f) * size.height
                                    val wifiH = (totalH - mobileH).coerceAtLeast(0f)
                                    if (wifiH > 0f) {
                                        drawRoundRect(
                                            color = wifiColor.copy(alpha = alpha),
                                            topLeft = Offset(x, size.height - totalH),
                                            size = Size(barW, wifiH),
                                            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
                                        )
                                    }
                                    if (mobileH > 0f) {
                                        drawRoundRect(
                                            color = mobileColor.copy(alpha = alpha),
                                            topLeft = Offset(x, size.height - mobileH),
                                            size = Size(barW, mobileH),
                                            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
                                        )
                                    }
                                }
                                NetworkTypeFilter.MOBILE -> {
                                    drawRoundRect(
                                        color = mobileColor.copy(alpha = alpha),
                                        topLeft = Offset(x, size.height - totalH),
                                        size = Size(barW, totalH),
                                        cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
                                    )
                                }
                                NetworkTypeFilter.WIFI -> {
                                    drawRoundRect(
                                        color = wifiColor.copy(alpha = alpha),
                                        topLeft = Offset(x, size.height - totalH),
                                        size = Size(barW, totalH),
                                        cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
                                    )
                                }
                            }
                        }
                    }
                }

                // Right-side Y-axis scale labels
                Spacer(Modifier.width(8.dp))
                Column(
                    modifier = Modifier.fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        DataUsageRepository.formatCompactData(maxBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        DataUsageRepository.formatCompactData(maxBytes / 2L),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "0",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 36.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val first = bars.firstOrNull()?.label ?: ""
                val mid = bars.getOrNull(bars.size / 2)?.label ?: ""
                val last = bars.lastOrNull()?.label ?: ""
                Text(first, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (bars.size > 4) {
                    Text(mid, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(last, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DataUsagePieChartCard(
    apps: List<AppDataUsageEntry>,
    filter: NetworkTypeFilter
) {
    fun bytesFor(entry: AppDataUsageEntry) = when (filter) {
        NetworkTypeFilter.ALL -> entry.totalBytes
        NetworkTypeFilter.MOBILE -> entry.mobileTotalBytes
        NetworkTypeFilter.WIFI -> entry.wifiTotalBytes
    }

    val total = apps.sumOf { bytesFor(it) }.coerceAtLeast(1L)
    val top5 = apps.take(5)
    val topSum = top5.sumOf { bytesFor(it) }
    val others = (total - topSum).coerceAtLeast(0L)
    val slices = buildList {
        top5.forEachIndexed { idx, app ->
            add(Triple(app.appName, bytesFor(app), usagePiePalette[idx % usagePiePalette.size]))
        }
        if (others > 0L) {
            add(Triple("Others", others, usagePiePalette[5]))
        }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Data Share (${filter.label})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(modifier = Modifier.size(130.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeW = 22.dp.toPx()
                        val diameter = size.minDimension - strokeW
                        val topLeft = Offset(strokeW / 2f, strokeW / 2f)
                        var startAngle = -90f
                        slices.forEach { (_, bytes, color) ->
                            val sweep = (bytes.toFloat() / total.toFloat()) * 360f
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
                        DataUsageRepository.formatCompactData(total),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    slices.forEach { (name, bytes, color) ->
                        val pct = ((bytes.toDouble() / total.toDouble()) * 100.0).roundToInt()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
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
