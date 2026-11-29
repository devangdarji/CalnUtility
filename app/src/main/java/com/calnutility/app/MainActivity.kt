package com.calnutility.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.calnutility.app.core.data.AppPreferences
import com.calnutility.app.core.data.UserSettings
import com.calnutility.app.core.theme.CalnUtilityTheme
import com.calnutility.app.features.bodymass.BodyMassScreen
import com.calnutility.app.features.calculator.CalculatorScreen
import com.calnutility.app.features.calendar.FestivalCalendarScreen
import com.calnutility.app.features.converter.UnitConverterScreen
import com.calnutility.app.features.datecalculator.DateCalculatorScreen
import com.calnutility.app.features.linkrouter.LinkRouterScreen
import com.calnutility.app.features.privacy.PermissionDashboardScreen
import com.calnutility.app.features.sensors.CompassAndLevelScreen
import com.calnutility.app.features.settings.SettingsScreen
import com.calnutility.app.features.timezone.TimeZoneScreen
import com.calnutility.app.navigation.AppDestination
import com.calnutility.app.navigation.AppSection
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val preferences = (application as CalnUtilityApp).preferences

        setContent {
            val settings by preferences.settingsFlow.collectAsState(initial = UserSettings())
            CalnUtilityTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor
            ) {
                CalnUtilityRoot(preferences = preferences, settings = settings)
            }
        }
    }
}

@Composable
private fun CalnUtilityRoot(
    preferences: AppPreferences,
    settings: UserSettings
) {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AppDestination.CALCULATOR.route

    fun openDrawer() {
        scope.launch { drawerState.open() }
    }

    fun navigateTo(dest: AppDestination) {
        scope.launch { drawerState.close() }
        if (currentRoute != dest.route) {
            navController.navigate(dest.route) {
                popUpTo(AppDestination.CALCULATOR.route) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "CalnUtility",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                AppSection.entries.forEachIndexed { sectionIndex, section ->
                    if (sectionIndex > 0) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    }
                    Text(
                        text = section.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
                    )
                    AppDestination.entries
                        .filter { it.section == section }
                        .forEach { dest ->
                            NavigationDrawerItem(
                                label = { Text(dest.label) },
                                icon = { Icon(dest.icon, contentDescription = null) },
                                selected = currentRoute == dest.route,
                                onClick = { navigateTo(dest) },
                                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                            )
                        }
                }
                Spacer(Modifier.height(16.dp))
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
                    hapticEnabled = settings.hapticFeedback,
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
            composable(AppDestination.TIME_ZONE.route) {
                TimeZoneScreen(onOpenDrawer = ::openDrawer)
            }
            composable(AppDestination.BMI.route) {
                BodyMassScreen(onOpenDrawer = ::openDrawer)
            }
            composable(AppDestination.COMPASS_LEVEL.route) {
                CompassAndLevelScreen(
                    hapticEnabled = settings.hapticFeedback,
                    onOpenDrawer = ::openDrawer
                )
            }
            composable(AppDestination.CALENDAR.route) {
                FestivalCalendarScreen(onOpenDrawer = ::openDrawer)
            }
            composable(AppDestination.LINK_ROUTER.route) {
                LinkRouterScreen(
                    defaultCleanUrl = settings.stripTrackingParamsByDefault,
                    onOpenDrawer = ::openDrawer
                )
            }
            composable(AppDestination.PERMISSIONS.route) {
                PermissionDashboardScreen(onOpenDrawer = ::openDrawer)
            }
            composable(AppDestination.SETTINGS.route) {
                SettingsScreen(
                    settings = settings,
                    onThemeModeChange = { mode -> scope.launch { preferences.setThemeMode(mode) } },
                    onDynamicColorChange = { enabled -> scope.launch { preferences.setDynamicColor(enabled) } },
                    onHapticChange = { enabled -> scope.launch { preferences.setHapticFeedback(enabled) } },
                    onStripTrackingChange = { enabled -> scope.launch { preferences.setStripTrackingParams(enabled) } },
                    onOpenDrawer = ::openDrawer
                )
            }
        }
    }
}
