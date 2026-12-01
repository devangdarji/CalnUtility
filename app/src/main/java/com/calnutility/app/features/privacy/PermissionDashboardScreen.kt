package com.calnutility.app.features.privacy

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Launch
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.calnutility.app.core.haptics.LocalHapticHelper
import com.calnutility.app.core.ui.AppIconImage

private enum class AppScopeFilter(val label: String) {
    USER("User Apps"),
    SYSTEM("System Apps"),
    ALL("All Apps")
}

private enum class PrivacySort(val label: String) {
    RISK("Highest Risk"),
    NAME("Name (A–Z)"),
    LAST_USED("Recently Used"),
    DATA_USAGE("Most Data (30d)")
}

private data class MultiFilterState(
    val scope: AppScopeFilter = AppScopeFilter.USER,
    val highRiskOnly: Boolean = false,
    val requiredCategories: Set<PermissionCategory> = emptySet()
) {
    val activeCount: Int
        get() = (if (scope != AppScopeFilter.USER) 1 else 0) +
            (if (highRiskOnly) 1 else 0) +
            requiredCategories.size
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionDashboardScreen(onOpenDrawer: () -> Unit) {
    val context = LocalContext.current
    val haptics = LocalHapticHelper.current

    // Hoisted above sub-screen returns so middle-of-list scroll position & filters survive Back & drawer navigation
    val appsListState = rememberLazyListState()
    val permListState = rememberLazyListState()
    val permInspectorListState = rememberLazyListState()

    var apps by remember { mutableStateOf<List<AppPrivacyInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    var search by rememberSaveable { mutableStateOf("") }
    var showSearchBar by rememberSaveable { mutableStateOf(false) }

    var scopeFilter by rememberSaveable { mutableStateOf(AppScopeFilter.USER) }
    var highRiskOnly by rememberSaveable { mutableStateOf(false) }
    var selectedCategoryNames by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val filterState = remember(scopeFilter, highRiskOnly, selectedCategoryNames) {
        val cats = selectedCategoryNames.mapNotNull { name ->
            runCatching { PermissionCategory.valueOf(name) }.getOrNull()
        }.toSet()
        MultiFilterState(scope = scopeFilter, highRiskOnly = highRiskOnly, requiredCategories = cats)
    }
    fun updateFilterState(next: MultiFilterState) {
        scopeFilter = next.scope
        highRiskOnly = next.highRiskOnly
        selectedCategoryNames = next.requiredCategories.map { it.name }
    }

    var showFilterDropdown by remember { mutableStateOf(false) }
    var sortBy by rememberSaveable { mutableStateOf(PrivacySort.RISK) }
    var showSortMenu by remember { mutableStateOf(false) }

    var inspectedAppPackage by rememberSaveable { mutableStateOf<String?>(null) }
    var inspectedPermissionName by rememberSaveable { mutableStateOf<String?>(null) }

    var reloadTrigger by remember { mutableIntStateOf(0) }
    var hasUsageAccess by remember { mutableStateOf(PermissionDashboardRepository.hasUsageAccess(context)) }
    var hideUsageBanner by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(reloadTrigger) {
        loading = true
        hasUsageAccess = PermissionDashboardRepository.hasUsageAccess(context)
        apps = PermissionDashboardRepository.loadApps(context, forceRefresh = reloadTrigger > 0)
        loading = false
    }

    val filteredApps = remember(apps, search, filterState, sortBy) {
        val base = apps.filter { app ->
            val sysOk = when (filterState.scope) {
                AppScopeFilter.USER -> !app.isSystemApp
                AppScopeFilter.SYSTEM -> app.isSystemApp
                AppScopeFilter.ALL -> true
            }
            val riskOk = !filterState.highRiskOnly || app.riskScore >= 8
            val catOk = filterState.requiredCategories.isEmpty() ||
                filterState.requiredCategories.all { it in app.categoriesGranted }
            val queryOk = search.isBlank() ||
                app.appName.contains(search, ignoreCase = true) ||
                app.packageName.contains(search, ignoreCase = true)
            sysOk && riskOk && catOk && queryOk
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

    val permissionGroups = remember(apps, search, filterState.scope) {
        val scopeApps = when (filterState.scope) {
            AppScopeFilter.USER -> apps.filter { !it.isSystemApp }
            AppScopeFilter.SYSTEM -> apps.filter { it.isSystemApp }
            AppScopeFilter.ALL -> apps
        }
        val grouped = PermissionDashboardRepository.groupByPermission(scopeApps)
        if (search.isBlank()) grouped
        else grouped.filter {
            it.friendlyTitle.contains(search, ignoreCase = true) ||
                it.permissionName.contains(search, ignoreCase = true) ||
                it.description.contains(search, ignoreCase = true)
        }
    }

    val inspectedApp = remember(apps, inspectedAppPackage) {
        inspectedAppPackage?.let { pkg -> apps.find { it.packageName == pkg } }
    }
    val inspectedPermission = remember(permissionGroups, inspectedPermissionName) {
        inspectedPermissionName?.let { name -> permissionGroups.find { it.permissionName == name } }
    }

    inspectedApp?.let { app ->
        BackHandler { inspectedAppPackage = null }
        FullScreenAppInspector(
            app = app,
            hasUsageAccess = hasUsageAccess,
            onBack = {
                haptics.tap()
                inspectedAppPackage = null
            }
        )
        return
    }

    inspectedPermission?.let { group ->
        BackHandler { inspectedPermissionName = null }
        FullScreenPermissionInspector(
            group = group,
            hasUsageAccess = hasUsageAccess,
            listState = permInspectorListState,
            onBack = {
                haptics.tap()
                inspectedPermissionName = null
            },
            onOpenApp = { app ->
                haptics.tap()
                inspectedAppPackage = app.packageName
            }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Privacy & Apps", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!loading) {
                            val sub = if (activeTab == 0) {
                                "${filteredApps.size} apps • ${sortBy.label}"
                            } else {
                                "${permissionGroups.size} permissions"
                            }
                            Text(
                                sub,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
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
                        showSearchBar = !showSearchBar
                        if (!showSearchBar) search = ""
                    }) {
                        Icon(
                            if (showSearchBar) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = "Search"
                        )
                    }
                    if (activeTab == 0) {
                        Box {
                            IconButton(onClick = {
                                haptics.tap()
                                showSortMenu = true
                            }) {
                                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort")
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                PrivacySort.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(if (sortBy == option) "✓ ${option.label}" else option.label) },
                                        onClick = {
                                            haptics.tap()
                                            sortBy = option
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(selectedTabIndex = activeTab) {
                Tab(
                    selected = activeTab == 0,
                    onClick = {
                        haptics.tap()
                        activeTab = 0
                    },
                    text = { Text("By App") }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = {
                        haptics.tap()
                        activeTab = 1
                    },
                    text = { Text("By Permission") }
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AnimatedVisibility(visible = showSearchBar) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        placeholder = {
                            Text(
                                if (activeTab == 0) "Search app name or package…"
                                else "Search permission name or purpose…"
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    )
                }

                if (!hasUsageAccess && !hideUsageBanner) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Enable Usage Access for Last Used, Storage & Data",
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
                                Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Non-scrollable Multi-Select Filter Dropdown Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        FilledTonalButton(onClick = {
                            haptics.tap()
                            showFilterDropdown = true
                        }) {
                            Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            val permSuffix = if (filterState.requiredCategories.isNotEmpty() || filterState.highRiskOnly) {
                                " + ${filterState.requiredCategories.size + if (filterState.highRiskOnly) 1 else 0}"
                            } else ""
                            Text("Filter: ${filterState.scope.label}$permSuffix")
                        }
                        DropdownMenu(
                            expanded = showFilterDropdown,
                            onDismissRequest = { showFilterDropdown = false }
                        ) {
                            AppScopeFilter.entries.forEach { scopeOption ->
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            RadioButton(
                                                selected = filterState.scope == scopeOption,
                                                onClick = null
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(scopeOption.label)
                                        }
                                    },
                                    onClick = {
                                        haptics.tap()
                                        updateFilterState(filterState.copy(scope = scopeOption))
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(
                                            checked = filterState.highRiskOnly,
                                            onCheckedChange = null
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("High Risk Only")
                                    }
                                },
                                onClick = {
                                    haptics.tap()
                                    updateFilterState(filterState.copy(highRiskOnly = !filterState.highRiskOnly))
                                }
                            )
                            HorizontalDivider()
                            PermissionCategory.entries.filter { it != PermissionCategory.OTHER }.forEach { cat ->
                                val checked = cat in filterState.requiredCategories
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Checkbox(checked = checked, onCheckedChange = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text("Has ${cat.label}")
                                        }
                                    },
                                    onClick = {
                                        haptics.tap()
                                        val next = if (checked) filterState.requiredCategories - cat
                                        else filterState.requiredCategories + cat
                                        updateFilterState(filterState.copy(requiredCategories = next))
                                    }
                                )
                            }
                            if (filterState.activeCount > 0) {
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Reset All Filters", color = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        haptics.tap()
                                        updateFilterState(MultiFilterState())
                                        showFilterDropdown = false
                                    }
                                )
                            }
                        }
                    }

                    if (filterState.activeCount > 0) {
                        TextButton(onClick = {
                            haptics.tap()
                            updateFilterState(MultiFilterState())
                        }) {
                            Text("Clear")
                        }
                    }
                }

                if (loading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (activeTab == 0) {
                    LazyColumn(
                        state = appsListState,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            AppPrivacyRow(app = app, onClick = {
                                haptics.tap()
                                inspectedAppPackage = app.packageName
                            })
                        }
                        item { Spacer(Modifier.height(12.dp)) }
                    }
                } else {
                    LazyColumn(
                        state = permListState,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(permissionGroups, key = { it.permissionName }) { group ->
                            PermissionGroupRow(group = group, onClick = {
                                haptics.tap()
                                inspectedPermissionName = group.permissionName
                            })
                        }
                        item { Spacer(Modifier.height(12.dp)) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FullScreenAppInspector(
    app: AppPrivacyInfo,
    hasUsageAccess: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticHelper.current
    var grantedOnly by rememberSaveable(app.packageName) { mutableStateOf(true) }
    var nativeAbis by remember { mutableStateOf<List<String>?>(null) }

    LaunchedEffect(app.apkPath) {
        nativeAbis = PermissionDashboardRepository.readNativeAbis(app.apkPath)
    }

    val displayedPermissions = remember(app, grantedOnly) {
        val list = if (grantedOnly) app.permissions.filter { it.granted } else app.permissions
        list.sortedWith(compareByDescending<AppPermissionItem> { it.granted }.thenByDescending { it.risk.weight })
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(app.appName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIconImage(app.icon, cacheKey = app.packageName, modifier = Modifier.size(54.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(app.appName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(app.packageName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("v${app.versionName} (${app.versionCode}) • ${app.appCategoryLabel}", style = MaterialTheme.typography.labelMedium)
                        }
                        RiskBadge(app.riskScore, app.riskLabel)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                haptics.tap()
                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", app.packageName, null)
                                }
                                context.startActivity(intent)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("App Info", maxLines = 1)
                        }

                        val launchIntent = remember(app.packageName) {
                            context.packageManager.getLaunchIntentForPackage(app.packageName)
                        }
                        if (launchIntent != null) {
                            OutlinedButton(
                                onClick = {
                                    haptics.tap()
                                    context.startActivity(launchIntent)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Launch, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open App", maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Security & Manifest Insights (App Manager / Exodus inspired)
            Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Security & Surface Insights", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    InfoRow("Exported Components", "${app.exportedComponentCount} (exposed entry points)")
                    InfoRow(
                        "Native Libraries (ABI)",
                        nativeAbis?.let { if (it.isEmpty()) "Pure Java / Kotlin" else it.joinToString(", ") } ?: "Scanning…"
                    )
                    if (app.securityFlags.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            app.securityFlags.forEach { flag ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.secondaryContainer)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(flag, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Usage, Storage & Network", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (hasUsageAccess) {
                        InfoRow("Last Used", PermissionDashboardRepository.formatLastUsed(app.lastUsedMillis))
                        InfoRow("Foreground Time (7d)", PermissionDashboardRepository.formatDurationShort(app.foregroundTime7dMillis))
                        InfoRow("Wi-Fi Data (30d)", PermissionDashboardRepository.formatBytes(context, app.wifiBytes30d))
                        InfoRow("Mobile Data (30d)", PermissionDashboardRepository.formatBytes(context, app.mobileBytes30d))
                        if (app.appStorageBytes != null) {
                            InfoRow("App Code Size", PermissionDashboardRepository.formatBytes(context, app.appStorageBytes))
                            InfoRow("User Data Size", PermissionDashboardRepository.formatBytes(context, app.dataStorageBytes))
                            InfoRow("Cache Size", PermissionDashboardRepository.formatBytes(context, app.cacheStorageBytes))
                        }
                    } else {
                        Text(
                            "Grant Usage Access in Privacy Dashboard to view Last Used, Foreground Time, Storage/Cache sizes, and 30d Network usage.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Developer & Package Info", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    InfoRow("Installer Source", app.installerSource)
                    InfoRow("Target SDK / Min SDK", "API ${app.targetSdk} / API ${app.minSdk}")
                    InfoRow("App Type", if (app.isSystemApp) "System App" else "User Installed")
                    InfoRow("UID", app.uid.toString())
                    InfoRow("Base APK Size", "${PermissionDashboardRepository.formatBytes(context, app.apkSizeBytes)}${if (app.splitCount > 0) " (+${app.splitCount} splits)" else ""}")
                    InfoRow("Installed On", PermissionDashboardRepository.formatDateTime(app.firstInstallMillis))
                    InfoRow("Last Updated", PermissionDashboardRepository.formatDateTime(app.lastUpdateMillis))
                    InfoRow(
                        "Components",
                        "${app.activityCount} Act • ${app.serviceCount} Svc • ${app.receiverCount} Rec • ${app.providerCount} Prov"
                    )
                    Text("Signing Cert (SHA-256)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(app.signingSha256, style = MaterialTheme.typography.labelMedium)
                    Text("APK Path", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(app.apkPath, style = MaterialTheme.typography.labelMedium)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Permissions (${app.permissions.count { it.granted }}/${app.permissions.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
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

            if (displayedPermissions.isEmpty()) {
                Text(
                    "No permissions in this view.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                displayedPermissions.forEach { perm ->
                    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    perm.friendlyTitle,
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
                            Text(perm.description, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${perm.category.label} • ${perm.name}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullScreenPermissionInspector(
    group: PermissionSummaryGroup,
    hasUsageAccess: Boolean,
    listState: LazyListState,
    onBack: () -> Unit,
    onOpenApp: (AppPrivacyInfo) -> Unit
) {
    var showGranted by rememberSaveable(group.permissionName) { mutableStateOf(true) }
    val appsToShow = if (showGranted) group.appsGranted else group.appsDenied

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(group.friendlyTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                )
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(group.category.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text("Risk: ${group.risk.label}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    Text(group.description, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Android ID: ${group.permissionName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        if (!hasUsageAccess) "Grant Usage Access to see when each app was last active."
                        else "Note: Android locks per-permission hardware timestamps to the OS Privacy Dashboard; showing each app's latest active time.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = showGranted,
                    onClick = { showGranted = true },
                    label = { Text("Granted (${group.appsGranted.size})") }
                )
                FilterChip(
                    selected = !showGranted,
                    onClick = { showGranted = false },
                    label = { Text("Denied (${group.appsDenied.size})") }
                )
            }

            LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(appsToShow, key = { it.packageName }) { app ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenApp(app) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIconImage(app.icon, cacheKey = app.packageName, modifier = Modifier.size(36.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.appName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (hasUsageAccess) "Last active: ${PermissionDashboardRepository.formatLastUsed(app.lastUsedMillis)}"
                                    else app.packageName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionGroupRow(group: PermissionSummaryGroup, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    group.friendlyTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "${group.appsGranted.size} apps • ${group.risk.label}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = when (group.risk) {
                        PermissionRisk.HIGH -> Color(0xFFC62828)
                        PermissionRisk.MEDIUM -> Color(0xFFEF6C00)
                        PermissionRisk.NORMAL -> MaterialTheme.colorScheme.primary
                    }
                )
            }
            Text(
                group.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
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
            AppIconImage(app.icon, cacheKey = app.packageName, modifier = Modifier.size(38.dp))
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
