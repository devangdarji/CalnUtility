package com.calnutility.app.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.ui.graphics.vector.ImageVector

enum class AppSection(val title: String) {
    CALCULATOR("Calculator & Math"),
    UTILITIES("Sensors & Utilities"),
    PRIVACY("Privacy & Insights"),
    APP("App")
}

enum class AppDestination(
    val route: String,
    val label: String,
    val subtitle: String,
    val icon: ImageVector,
    val section: AppSection
) {
    CALCULATOR("calculator", "Calculator", "Sci & History", Icons.Default.Calculate, AppSection.CALCULATOR),
    CONVERTER("converter", "Converter", "Units, Time & BMI", Icons.Default.SwapHoriz, AppSection.CALCULATOR),
    DATE_CALC("date_calc", "Date & Age", "Age & Diff", Icons.Default.DateRange, AppSection.CALCULATOR),

    COMPASS_LEVEL("compass_level", "Compass & Level", "Rose & Spirit", Icons.Default.Explore, AppSection.UTILITIES),
    CALENDAR("calendar", "Calendar n Events", "Holidays & Notes", Icons.Default.CalendarMonth, AppSection.UTILITIES),
    STORAGE("storage", "Storage & Files", "Breakdown & Files", Icons.Default.FolderOpen, AppSection.UTILITIES),
    LINK_ROUTER("link_router", "Open Link With", "Share & Clean", Icons.Default.Link, AppSection.UTILITIES),
    SENSOR_HUB("sensor_hub", "Sensor Hub", "dB, Lux, EMF & GPS", Icons.Default.Sensors, AppSection.UTILITIES),

    PERMISSIONS("permissions", "Privacy & Apps", "Perms & Info", Icons.Default.Security, AppSection.PRIVACY),
    SCREEN_TIME("screen_time", "Screen Time", "Usage & Limits", Icons.Default.Timer, AppSection.PRIVACY),
    DATA_USAGE("data_usage", "Data Usage", "Wi-Fi & Mobile", Icons.Default.DataUsage, AppSection.PRIVACY),
    SYSTEM_STATS("system_stats", "System Stats", "Live CPU, RAM & Net", Icons.Default.Memory, AppSection.PRIVACY),

    SETTINGS("settings", "Settings", "Theme & Prefs", Icons.Default.Settings, AppSection.APP)
}
