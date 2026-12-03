package com.calnutility.app.features.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlin.math.roundToInt

private enum class StorageAppSort(val label: String) {
    TOTAL("Total Size"),
    CACHE("Largest Cache")
}

private fun categoryColor(id: String): Color = when (id) {
    "apps" -> Color(0xFF42A5F5)
    "cache" -> Color(0xFFFFA726)
    "videos" -> Color(0xFFAB47BC)
    "images" -> Color(0xFF2ED17A)
    "audio" -> Color(0xFFEC407A)
    "docs" -> Color(0xFF26C6DA)
    "system" -> Color(0xFF78909C)
    else -> Color(0xFF66BB6A)
}

private fun launchNativeAndroidFiles(context: Context, oem: OemFileManagerInfo?) {
    if (StorageRepository.openAospDocumentsFiles(context)) return
    if (StorageRepository.openOemFileManager(context, oem)) {
        Toast.makeText(
            context,
            "Native AOSP Files disabled by ROM; opened ${oem?.label ?: "device file manager"}",
            Toast.LENGTH_SHORT
        ).show()
        return
    }
    Toast.makeText(context, "Opening Android Storage Settings", Toast.LENGTH_SHORT).show()
    StorageRepository.openSystemStorageSettings(context)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageScreen(onOpenDrawer: () -> Unit) {
    val context = LocalContext.current
    val haptics = LocalHapticHelper.current
    val listState = rememberLazyListState()
    val lifecycleOwner = LocalLifecycleOwner.current

    var reloadTrigger by remember { mutableIntStateOf(0) }
    var summary by remember { mutableStateOf<StorageOverviewSummary?>(null) }
    var loading by remember { mutableStateOf(true) }

    var appSort by rememberSaveable { mutableStateOf(StorageAppSort.TOTAL) }
    var showAllApps by rememberSaveable { mutableStateOf(false) }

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
        summary = StorageRepository.loadSummary(context, forceRefresh = false)
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Storage & Files", maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                                launchNativeAndroidFiles(context, summary?.detectedOemFileManager)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Files",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            softWrap = false
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Open Native Android Files",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        val currentSummary = summary
        if (loading || currentSummary == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            val data: StorageOverviewSummary = currentSummary
            val sortedApps = remember(data.apps, appSort) {
                data.apps.sortedByDescending {
                    when (appSort) {
                        StorageAppSort.TOTAL -> it.totalBytes
                        StorageAppSort.CACHE -> it.cacheBytes
                    }
                }
            }
            val visibleApps = remember(sortedApps, showAllApps) {
                if (showAllApps) sortedApps else sortedApps.take(10)
            }
            val maxAppBytes = sortedApps.maxOfOrNull {
                when (appSort) {
                    StorageAppSort.TOTAL -> it.totalBytes
                    StorageAppSort.CACHE -> it.cacheBytes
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
                // 1. Hero Internal Storage Card (clean single usage bar)
                item(key = "hero_storage") {
                    val healthLabel = when {
                        data.usedPercent >= 92f -> "Critically Low"
                        data.usedPercent >= 80f -> "Getting Full"
                        else -> "Healthy"
                    }
                    val healthColor = when {
                        data.usedPercent >= 92f -> MaterialTheme.colorScheme.error
                        data.usedPercent >= 80f -> Color(0xFFFFA726)
                        else -> Color(0xFF2ED17A)
                    }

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
                                Text("Internal Storage", style = MaterialTheme.typography.labelLarge)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(healthColor.copy(alpha = 0.16f))
                                        .padding(horizontal = 10.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "${data.usedPercent.roundToInt()}% • $healthLabel",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = healthColor,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            Text(
                                text = "${StorageRepository.formatBytes(data.usedBytes)} / ${StorageRepository.formatBytes(data.totalBytes)}",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold
                            )

                            LinearProgressIndicator(
                                progress = { (data.usedPercent / 100f).coerceIn(0f, 1f) },
                                color = healthColor,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("Free Space", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(StorageRepository.formatBytes(data.freeBytes), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                                if (data.usageAccessGranted) {
                                    Column {
                                        Text("App Cache", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(StorageRepository.formatBytes(data.totalCacheBytes), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFFFFA726))
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("Android/data & OBB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(StorageRepository.formatBytes(data.externalAppDataBytes), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Text(
                                text = "Installed Packages: ${data.totalAppCount} • FS Block Size: ${StorageRepository.formatBytes(data.blockSizeBytes)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Usage Access CTA if not yet granted
                if (!data.usageAccessGranted) {
                    item(key = "usage_access_banner") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "Unlock Full Storage Breakdown",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Grant Usage Access so Android's StorageStatsManager can read exact Photos, Videos, Audio, Documents, Apps & Cache sizes.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Button(
                                    onClick = {
                                        haptics.tap()
                                        context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                                    }
                                ) {
                                    Text("Grant Usage Access")
                                }
                            }
                        }
                    }
                }

                // 2. Single-View Pie / Donut Chart Card for Storage Breakdown
                item(key = "categories_pie_card") {
                    val slices = buildList {
                        addAll(data.categories)
                        if (data.freeBytes > 0L) {
                            add(StorageCategorySlice("free", "Free Space", data.freeBytes, "Available internal storage"))
                        }
                    }
                    val totalF = data.totalBytes.coerceAtLeast(1L).toFloat()

                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Storage Breakdown", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Icon(Icons.Default.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            }

                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(modifier = Modifier.size(164.dp), contentAlignment = Alignment.Center) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val strokeW = 24.dp.toPx()
                                        val diameter = size.minDimension - strokeW
                                        val topLeft = Offset(strokeW / 2f, strokeW / 2f)
                                        var startAngle = -90f
                                        slices.forEach { slice ->
                                            val sweep = (slice.bytes.toFloat() / totalF) * 360f
                                            if (sweep > 0.6f) {
                                                val sliceColor = if (slice.id == "free") {
                                                    Color.Gray.copy(alpha = 0.22f)
                                                } else {
                                                    categoryColor(slice.id)
                                                }
                                                drawArc(
                                                    color = sliceColor,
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
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "${data.usedPercent.roundToInt()}%",
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Used",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                slices.forEach { cat ->
                                    val pct = ((cat.bytes.toDouble() / data.totalBytes.toDouble()) * 100.0).coerceIn(0.0, 100.0)
                                    val dotColor = if (cat.id == "free") Color.Gray.copy(alpha = 0.45f) else categoryColor(cat.id)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 8.dp)
                                        ) {
                                            Box(Modifier.size(10.dp).clip(CircleShape).background(dotColor))
                                            Column {
                                                Text(cat.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                                Text(cat.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                StorageRepository.formatBytes(cat.bytes),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (cat.id == "free") MaterialTheme.colorScheme.onSurfaceVariant else dotColor
                                            )
                                            Text(
                                                String.format("%.1f%%", pct),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Top Storage Apps (Always All Apps, Largest 10 + Expand toggle)
                if (data.usageAccessGranted && sortedApps.isNotEmpty()) {
                    item(key = "apps_header") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (showAllApps) "All Storage Apps (${sortedApps.size})"
                                    else "Top ${visibleApps.size} Storage Apps",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text("Tap for App Info", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StorageAppSort.entries.forEach { sort ->
                                    FilterChip(
                                        selected = appSort == sort,
                                        onClick = {
                                            haptics.tap()
                                            appSort = sort
                                        },
                                        label = { Text(sort.label) }
                                    )
                                }
                            }
                        }
                    }

                    items(visibleApps, key = { it.packageName }) { app ->
                        val metricBytes = when (appSort) {
                            StorageAppSort.TOTAL -> app.totalBytes
                            StorageAppSort.CACHE -> app.cacheBytes
                        }
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.tap()
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.fromParts("package", app.packageName, null)
                                            )
                                        )
                                    }
                                }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AppIconImage(app.icon, cacheKey = app.packageName, modifier = Modifier.size(38.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = app.appName,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp)
                                            )
                                            Text(
                                                text = StorageRepository.formatBytes(metricBytes),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (appSort == StorageAppSort.CACHE) Color(0xFFFFA726) else MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { (metricBytes.toFloat() / maxAppBytes.toFloat()).coerceIn(0f, 1f) },
                                            color = if (appSort == StorageAppSort.CACHE) Color(0xFFFFA726) else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }

                                // 3-column clear display for App Size, Data Size & Cache Size
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.7f))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("App", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            StorageRepository.formatBytes(app.appBytes),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("Data", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            StorageRepository.formatBytes(app.dataBytes),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                        Text("Cache", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            StorageRepository.formatBytes(app.cacheBytes),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (app.cacheBytes > 0L) Color(0xFFFFA726) else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (sortedApps.size > 10) {
                        item(key = "expand_apps_btn") {
                            FilledTonalButton(
                                onClick = {
                                    haptics.tap()
                                    showAllApps = !showAllApps
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (showAllApps) "Show Top 10 Only"
                                    else "Show All ${sortedApps.size} Apps (+${sortedApps.size - 10} more)"
                                )
                            }
                        }
                    }
                }

                // 4. Native Android File Manager, OEM Files (ColorOS/MIUI/OneUI/etc.) & OS Storage Shortcuts
                item(key = "file_shortcuts") {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("File Managers & Storage Shortcuts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Launch Android's native AOSP Files app (with Android/data & OBB access) or jump straight to your device's built-in file manager and storage settings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            FilledTonalButton(
                                onClick = {
                                    haptics.tap()
                                    launchNativeAndroidFiles(context, data.detectedOemFileManager)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Native Android Files (Android/data)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                data.detectedOemFileManager?.let { oem ->
                                    OutlinedButton(
                                        onClick = {
                                            haptics.tap()
                                            if (!StorageRepository.openOemFileManager(context, oem)) {
                                                Toast.makeText(context, "Could not open ${oem.label}", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(oem.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptics.tap()
                                        StorageRepository.openSystemStorageSettings(context)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.SdStorage, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("OS Storage", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                item(key = "bottom_pad") { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}
