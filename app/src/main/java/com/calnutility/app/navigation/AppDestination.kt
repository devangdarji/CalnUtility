package com.calnutility.app.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.ui.graphics.vector.ImageVector

enum class AppSection(val title: String) {
    CALCULATOR("Calculator & Math"),
    UTILITIES("Sensors & Utilities"),
    PRIVACY("Privacy"),
    APP("App")
}

enum class AppDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val section: AppSection
) {
    CALCULATOR("calculator", "Calculator", Icons.Default.Calculate, AppSection.CALCULATOR),
    CONVERTER("converter", "Unit Converter", Icons.Default.SwapHoriz, AppSection.CALCULATOR),
    DATE_CALC("date_calc", "Date & Age", Icons.Default.DateRange, AppSection.CALCULATOR),
    TIME_ZONE("time_zone", "Time Zones", Icons.Default.Public, AppSection.CALCULATOR),
    BMI("bmi", "BMI Calculator", Icons.Default.MonitorWeight, AppSection.CALCULATOR),

    COMPASS_LEVEL("compass_level", "Compass & Level", Icons.Default.Explore, AppSection.UTILITIES),
    CALENDAR("calendar", "Festival Calendar", Icons.Default.CalendarMonth, AppSection.UTILITIES),
    LINK_ROUTER("link_router", "Open Link With", Icons.Default.Link, AppSection.UTILITIES),

    PERMISSIONS("permissions", "Permission Dashboard", Icons.Default.Security, AppSection.PRIVACY),

    SETTINGS("settings", "Settings", Icons.Default.Settings, AppSection.APP)
}
