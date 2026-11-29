package com.calnutility.app.features.privacy

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private enum class PrivacyFilter(val label: String) {
    USER_APPS("User"),
    ALL("All"),
    HIGH_RISK("High Risk"),
    INTERNET("Internet"),
    SENSORS("Sensors"),
    LOCATION("Location"),
    CAMERA("Camera"),
    MICROPHONE("Mic")
}

private enum class PrivacySort(val label: String) {
    NAME("Name (A–Z)"),
    RISK("Highest Risk"),
    LAST_USED("Recently Used"),
    DATA_USAGE("Most Data (30d)")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionDashboardScreen(onOpenDrawer: () -> Unit) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<AppPrivacyInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var search by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf(PrivacyFilter.USER_APPS) }
    var sortBy by remember { mutableStateOf(PrivacySort.RISK) }
    var showSortMenu by remember { mutableStateOf(false) }
    var selectedApp by remember { mutableStateOf<AppPrivacyInfo?>(null) }
    var reloadTrigger by remember { mutableIntStateOf(0) }
    var hasUsageAccess by remember { mutableStateOf(PermissionDashboardRepository.hasUsageAccess(context)) }
    var hideUsageBanner by remember { mutableStateOf(false) }

    LaunchedEffect(reloadTrigger) {
        loading = true
        hasUsageAccess = PermissionDashboardRepository.hasUsageAccess(context)
        apps = PermissionDashboardRepository.loadApps(context)
        loading = false
    }

    val filteredApps = remember(apps, search, selectedFilter, sortBy) {
        val base = apps.filter { app ->
            val matchesFilter = when (selectedFilter) {
                PrivacyFilter.USER_APPS -> !app.isSystemApp
                PrivacyFilter.ALL -> true
                PrivacyFilter.HIGH_RISK -> app.riskScore >= 8
                PrivacyFilter.INTERNET -> PermissionCategory.INTERNET in app.categoriesGranted
                PrivacyFilter.SENSORS -> PermissionCategory.SENSORS in app.categoriesGranted
                PrivacyFilter.LOCATION -> PermissionCategory.LOCATION in app.categoriesGranted
                PrivacyFilter.CAMERA -> PermissionCategory.CAMERA in app.categoriesGranted
                PrivacyFilter.MICROPHONE -> PermissionCategory.MICROPHONE in app.categoriesGranted
            }
            val matchesQuery = search.isBlank() ||
                app.appName.contains(search, ignoreCase = true) ||
                app.packageName.contains(search, ignoreCase = true)
            matchesFilter && matchesQuery
        }

        when (sortBy) {
            PrivacySort.NAME -> base.sortedBy { it.appName.lowercase() }
            PrivacySort.RISK -> base.sortedByDescending { it.riskScore }
            PrivacySort.LAST_USED -> base.sortedByDescending { it.lastUsedMillis ?: 0L }
            PrivacySort.DATA_USAGE -> base.sortedByDescending {
                (it.wifiBytes30d ?: 0L) + (it.mobileBytes30d ?: 0L)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Privacy Dashboard")
                        if (!loading) {
                            Text(
                                "${filteredApps.size} apps • ${sortBy.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        showSearchBar = !showSearchBar
                        if (!showSearchBar) search = ""
                    }) {
                        Icon(
                            if (showSearchBar) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = "Search apps"
                        )
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort")
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            PrivacySort.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    onClick = {
                                        sortBy = option
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                    IconButton(onClick = { reloadTrigger++ }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AnimatedVisibility(visible = showSearchBar) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text("Search app name or package…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!hasUsageAccess && !hideUsageBanner) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Grant Usage Access for Last Used & Data MB",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        }) {
                            Text("Enable")
                        }
                        IconButton(
                            onClick = { hideUsageBanner = true },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Dismiss",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PrivacyFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = filter == selectedFilter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label) }
                    )
                }
            }

            if (loading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredApps, key = { it.packageName }) { app ->
                        AppPrivacyRow(app = app, onClick = { selectedApp = app })
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                }
            }
        }
    }

    selectedApp?.let { app ->
        AppPermissionDetailSheet(
            app = app,
            hasUsageAccess = hasUsageAccess,
            onDismiss = { selectedApp = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppPermissionDetailSheet(
    app: AppPrivacyInfo,
    hasUsageAccess: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var grantedOnly by remember { mutableStateOf(true) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val displayedPermissions = remember(app, grantedOnly) {
        val list = if (grantedOnly) app.permissions.filter { it.granted } else app.permissions
        list.sortedWith(compareByDescending<AppPermissionItem> { it.granted }.thenByDescending { it.risk.weight })
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconImage(app.icon, modifier = Modifier.size(44.dp))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(app.appName, style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${app.packageName} • v${app.versionName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                RiskBadge(app.riskScore, app.riskLabel)
            }

            if (hasUsageAccess) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            "Last used: ${PermissionDashboardRepository.formatLastUsed(app.lastUsedMillis)}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "30d Data: Wi-Fi ${PermissionDashboardRepository.formatBytes(context, app.wifiBytes30d)} • Mobile ${PermissionDashboardRepository.formatBytes(context, app.mobileBytes30d)}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", app.packageName, null)
                    }
                    context.startActivity(intent)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Open System App Info & Revoke")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Permissions (${app.permissions.count { it.granted }}/${app.permissions.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = grantedOnly,
                        onClick = { grantedOnly = true },
                        label = { Text("Granted") }
                    )
                    FilterChip(
                        selected = !grantedOnly,
                        onClick = { grantedOnly = false },
                        label = { Text("All") }
                    )
                }
            }

            LazyColumn(modifier = Modifier.height(340.dp)) {
                items(displayedPermissions) { perm ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = perm.friendlyTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            val statusColor = if (perm.granted) {
                                when (perm.risk) {
                                    PermissionRisk.HIGH -> Color(0xFFC62828)
                                    PermissionRisk.MEDIUM -> Color(0xFFEF6C00)
                                    PermissionRisk.NORMAL -> MaterialTheme.colorScheme.primary
                                }
                            } else MaterialTheme.colorScheme.onSurfaceVariant

                            Text(
                                text = if (perm.granted) "Granted • ${perm.risk.label}" else "Denied",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = statusColor
                            )
                        }
                        Text(
                            text = perm.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${perm.category.label} • ${perm.name}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    HorizontalDivider()
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun AppPrivacyRow(app: AppPrivacyInfo, onClick: () -> Unit) {
    val context = LocalContext.current
    val grantedCount = remember(app) { app.permissions.count { it.granted } }

    Card(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIconImage(app.icon, modifier = Modifier.size(38.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        app.appName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    RiskBadge(app.riskScore, app.riskLabel)
                }

                val summaryParts = buildList {
                    add("$grantedCount granted")
                    val highlights = app.categoriesGranted
                        .filter { it != PermissionCategory.OTHER }
                        .take(3)
                        .joinToString(", ") { it.label }
                    if (highlights.isNotEmpty()) add(highlights)
                }
                Text(
                    summaryParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (app.lastUsedMillis != null || (app.wifiBytes30d != null && app.mobileBytes30d != null)) {
                    val usageText = buildList {
                        app.lastUsedMillis?.let { add("Used ${PermissionDashboardRepository.formatLastUsed(it)}") }
                        if (app.wifiBytes30d != null && app.mobileBytes30d != null) {
                            add("Net ${PermissionDashboardRepository.formatBytes(context, app.wifiBytes30d + app.mobileBytes30d)}")
                        }
                    }.joinToString(" • ")
                    Text(
                        usageText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun RiskBadge(score: Int, label: String) {
    val bgColor = when {
        score >= 8 -> Color(0xFFC62828).copy(alpha = 0.14f)
        score >= 3 -> Color(0xFFEF6C00).copy(alpha = 0.14f)
        else -> Color(0xFF2E7D32).copy(alpha = 0.14f)
    }
    val textColor = when {
        score >= 8 -> Color(0xFFC62828)
        score >= 3 -> Color(0xFFEF6C00)
        else -> Color(0xFF2E7D32)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
    }
}

@Composable
fun AppIconImage(drawable: Drawable?, modifier: Modifier = Modifier) {
    val bitmap = remember(drawable) {
        drawable?.let {
            val w = it.intrinsicWidth.coerceAtLeast(1)
            val h = it.intrinsicHeight.coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            it.setBounds(0, 0, canvas.width, canvas.height)
            it.draw(canvas)
            bmp.asImageBitmap()
        }
    }
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = null, modifier = modifier)
    } else {
        Icon(Icons.Default.Security, contentDescription = null, modifier = modifier)
    }
}
