package com.calnutility.app.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.calnutility.app.core.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "calnutility_prefs")

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val hapticFeedback: Boolean = true,
    val radianMode: Boolean = false,
    val trueNorthCompass: Boolean = false,
    val stripTrackingParamsByDefault: Boolean = true
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val RADIAN_MODE = booleanPreferencesKey("radian_mode")
        val TRUE_NORTH = booleanPreferencesKey("true_north")
        val STRIP_TRACKING = booleanPreferencesKey("strip_tracking")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val themeName = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        UserSettings(
            themeMode = runCatching { ThemeMode.valueOf(themeName) }.getOrDefault(ThemeMode.SYSTEM),
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            radianMode = prefs[Keys.RADIAN_MODE] ?: false,
            trueNorthCompass = prefs[Keys.TRUE_NORTH] ?: false,
            stripTrackingParamsByDefault = prefs[Keys.STRIP_TRACKING] ?: true
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setRadianMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.RADIAN_MODE] = enabled }
    }

    suspend fun setTrueNorthCompass(enabled: Boolean) {
        context.dataStore.edit { it[Keys.TRUE_NORTH] = enabled }
    }

    suspend fun setStripTrackingParams(enabled: Boolean) {
        context.dataStore.edit { it[Keys.STRIP_TRACKING] = enabled }
    }
}
