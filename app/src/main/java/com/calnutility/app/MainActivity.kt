package com.calnutility.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.calnutility.app.BuildConfig
import com.calnutility.app.core.data.AppPreferences
import com.calnutility.app.core.data.UserSettings
import com.calnutility.app.core.haptics.LocalHapticHelper
import com.calnutility.app.core.haptics.rememberHapticHelper
import com.calnutility.app.core.theme.CalnUtilityTheme
import com.calnutility.app.features.calculator.CalculatorScreen
import com.calnutility.app.features.calendar.FestivalCalendarScreen
import com.calnutility.app.features.converter.UnitConverterScreen
import com.calnutility.app.features.datausage.DataUsageScreen
import com.calnutility.app.features.datecalculator.DateCalculatorScreen
import com.calnutility.app.features.linkrouter.LinkRouterScreen
import com.calnutility.app.features.privacy.PermissionDashboardScreen
import com.calnutility.app.features.screentime.ScreenTimeScreen
import com.calnutility.app.features.sensors.CompassAndLevelScreen
import com.calnutility.app.features.sensors.SensorHubScreen
import com.calnutility.app.features.settings.SettingsScreen
import com.calnutility.app.features.stats.SystemStatsScreen
import com.calnutility.app.features.storage.StorageScreen
import com.calnutility.app.navigation.AppDestination
import com.calnutility.app.navigation.AppSection
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var shortcutRouteState by mutableStateOf<String?>(null)
    private var shortcutSeqState by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val preferences = (application as CalnUtilityApp).preferences
        if (savedInstanceState == null) {
            extractShortcutRoute(intent)?.let { route ->
                shortcutRouteState = route
                shortcutSeqState += 1
            }
        }

        setContent {
            val settings by preferences.settingsFlow.collectAsState(initial = UserSettings())
            val hapticHelper = rememberHapticHelper(enabled = settings.hapticFeedback)

            CompositionLocalProvider(LocalHapticHelper provides hapticHelper) {
                CalnUtilityTheme(
                    themeMode = settings.themeMode,
                    accentPalette = settings.accentPalette,
                    dynamicColor = settings.dynamicColor
                ) {
                    CalnUtilityRoot(
                        preferences = preferences,
                        settings = settings,
                        shortcutRoute = shortcutRouteState,
                        shortcutSeq = shortcutSeqState
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractShortcutRoute(intent)?.let { route ->
            shortcutRouteState = route
            shortcutSeqState += 1
        }
    }

    private fun extractShortcutRoute(intent: Intent?): String? {
        val uri = intent?.data ?: return null
        if (uri.scheme == "calnutility" && uri.host == "shortcut") {
            val route = uri.lastPathSegment
            if (AppDestination.entries.any { it.route == route }) return route
        }
        return null
    }
}

@Composable
private fun CalnUtilityRoot(
    preferences: AppPreferences,
    settings: UserSettings,
    shortcutRoute: String?,
    shortcutSeq: Int
) {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticHelper.current
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AppDestination.CALCULATOR.route

    fun openDrawer() {
        scope.launch { drawerState.open() }
    }

    fun navigateTo(dest: AppDestination) {
        haptics.tap()
        scope.launch { drawerState.close() }
        if (currentRoute != dest.route) {
            navController.navigate(dest.route) {
                popUpTo(AppDestination.CALCULATOR.route) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    LaunchedEffect(shortcutSeq, shortcutRoute) {
        if (shortcutSeq > 0 && shortcutRoute != null) {
            AppDestination.entries.firstOrNull { it.route == shortcutRoute }?.let { dest ->
                drawerState.close()
                navController.navigate(dest.route) {
                    popUpTo(AppDestination.CALCULATOR.route) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            // Full-screen Tile Sidebar
            ModalDrawerSheet(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "CalnUtility",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = {
                        haptics.tap()
                        scope.launch { drawerState.close() }
                    }) {
                        Icon(Icons.Default.Close, contentDescription = "Close menu")
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                AppSection.entries.forEachIndexed { sectionIndex, section ->
                    if (sectionIndex > 0) {
                        Spacer(Modifier.height(10.dp))
                    }
                    Text(
                        text = section.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                    )
                    val items = AppDestination.entries.filter { it.section == section }
                    items.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { dest ->
                                DrawerTile(
                                    dest = dest,
                                    selected = currentRoute == dest.route,
                                    onClick = { navigateTo(dest) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    ) {
        NavHost(
            navController = navController,
            startDestination = AppDestination.CALCULATOR.route
        ) {
            composable(AppDestination.CALCULATOR.route) {
                CalculatorScreen(
                    radianMode = settings.radianMode,
                    buttonShape = settings.calcButtonShape,
                    onToggleRadianMode = {
                        scope.launch { preferences.setRadianMode(!settings.radianMode) }
                    },
                    onOpenDrawer = ::openDrawer
                )
            }
            composable(AppDestination.CONVERTER.route) {
                UnitConverterScreen(onOpenDrawer = ::openDrawer)
            }
            composable(AppDestination.DATE_CALC.route) {
                DateCalculatorScreen(onOpenDrawer = ::openDrawer)
            }
            composable(AppDestination.COMPASS_LEVEL.route) {
                CompassAndLevelScreen(
                    soundDefault = settings.soundFeedback,
                    keepScreenOn = settings.keepScreenOnSensors,
                    onOpenDrawer = ::openDrawer
                )
            }
            composable(AppDestination.CALENDAR.route) {
                FestivalCalendarScreen(
                    defaultRingEnabled = settings.rememberRingEnabled,
                    onOpenDrawer = ::openDrawer
                )
            }
            composable(AppDestination.LINK_ROUTER.route) {
                LinkRouterScreen(
                    defaultCleanUrl = settings.stripTrackingParamsByDefault,
                    onOpenDrawer = ::openDrawer
                )
            }
            composable(AppDestination.STORAGE.route) {
                StorageScreen(onOpenDrawer = ::openDrawer)
            }
            composable(AppDestination.SENSOR_HUB.route) {
                SensorHubScreen(
                    keepScreenOn = settings.keepScreenOnSensors,
                    initialMicCalibrationDb = settings.micCalibrationDb,
                    onMicCalibrationChange = { db ->
                        scope.launch { preferences.setMicCalibrationDb(db) }
                    },
                    onOpenDrawer = ::openDrawer
                )
            }
            composable(AppDestination.PERMISSIONS.route) {
                PermissionDashboardScreen(onOpenDrawer = ::openDrawer)
            }
            composable(AppDestination.SCREEN_TIME.route) {
                ScreenTimeScreen(
                    dailyLimitMinutes = settings.dailyScreenTimeLimitMinutes,
                    alertsEnabled = settings.screenTimeAlertsEnabled,
                    onDailyLimitChange = { mins ->
                        scope.launch { preferences.setDailyScreenTimeLimitMinutes(mins) }
                    },
                    onAlertsEnabledChange = { enabled ->
                        scope.launch { preferences.setScreenTimeAlertsEnabled(enabled) }
                    },
                    onOpenDrawer = ::openDrawer
                )
            }
            composable(AppDestination.DATA_USAGE.route) {
                DataUsageScreen(onOpenDrawer = ::openDrawer)
            }
            composable(AppDestination.SYSTEM_STATS.route) {
                SystemStatsScreen(onOpenDrawer = ::openDrawer)
            }
            composable(AppDestination.SETTINGS.route) {
                SettingsScreen(
                    settings = settings,
                    onThemeModeChange = { mode -> scope.launch { preferences.setThemeMode(mode) } },
                    onAccentPaletteChange = { pal -> scope.launch { preferences.setAccentPalette(pal) } },
                    onDynamicColorChange = { enabled -> scope.launch { preferences.setDynamicColor(enabled) } },
                    onHapticChange = { enabled -> scope.launch { preferences.setHapticFeedback(enabled) } },
                    onSoundChange = { enabled -> scope.launch { preferences.setSoundFeedback(enabled) } },
                    onKeepScreenOnSensorsChange = { enabled -> scope.launch { preferences.setKeepScreenOnSensors(enabled) } },
                    onRememberRingChange = { enabled -> scope.launch { preferences.setRememberRingEnabled(enabled) } },
                    onButtonShapeChange = { shape -> scope.launch { preferences.setCalcButtonShape(shape) } },
                    onStripTrackingChange = { enabled -> scope.launch { preferences.setStripTrackingParams(enabled) } },
                    onDailyScreenTimeLimitChange = { mins -> scope.launch { preferences.setDailyScreenTimeLimitMinutes(mins) } },
                    onOpenDrawer = ::openDrawer
                )
            }
        }
    }
}

@Composable
private fun DrawerTile(
    dest: AppDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurface
    val subColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
    else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = dest.icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary else fg,
            modifier = Modifier.size(26.dp)
        )
        Text(
            text = dest.label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = dest.subtitle,
            style = MaterialTheme.typography.labelMedium,
            color = subColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
