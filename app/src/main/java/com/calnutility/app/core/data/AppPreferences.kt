package com.calnutility.app.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.calnutility.app.core.theme.AccentPalette
import com.calnutility.app.core.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "calnutility_prefs")

enum class CalcButtonShape(val label: String) {
    PILL("Circle / Pill"),
    SQUIRCLE("Squircle"),
    ROUNDED("Rounded Square"),
    SQUARE("Sharp Square")
}

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentPalette: AccentPalette = AccentPalette.EMERALD,
    val dynamicColor: Boolean = true,
    val hapticFeedback: Boolean = true,
    val soundFeedback: Boolean = true,
    val keepScreenOnSensors: Boolean = true,
    val rememberRingEnabled: Boolean = true,
    val radianMode: Boolean = false,
    val stripTrackingParamsByDefault: Boolean = true,
    val calcButtonShape: CalcButtonShape = CalcButtonShape.SQUIRCLE,
    val dailyScreenTimeLimitMinutes: Int = 240,
    val screenTimeAlertsEnabled: Boolean = true,
    val micCalibrationDb: Float = 0f
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val SOUND_FEEDBACK = booleanPreferencesKey("sound_feedback")
        val KEEP_SCREEN_ON_SENSORS = booleanPreferencesKey("keep_screen_on_sensors")
        val REMEMBER_RING = booleanPreferencesKey("remember_ring")
        val RADIAN_MODE = booleanPreferencesKey("radian_mode")
        val STRIP_TRACKING = booleanPreferencesKey("strip_tracking")
        val CALC_BUTTON_SHAPE = stringPreferencesKey("calc_button_shape")
        val DAILY_SCREEN_TIME_LIMIT_MIN = intPreferencesKey("daily_screen_time_limit_min")
        val SCREEN_TIME_ALERTS = booleanPreferencesKey("screen_time_alerts")
        val MIC_CALIBRATION_DB = floatPreferencesKey("mic_calibration_db")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val themeName = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val paletteName = prefs[Keys.ACCENT_PALETTE] ?: AccentPalette.EMERALD.name
        val shapeName = prefs[Keys.CALC_BUTTON_SHAPE] ?: CalcButtonShape.SQUIRCLE.name
        UserSettings(
            themeMode = runCatching { ThemeMode.valueOf(themeName) }.getOrDefault(ThemeMode.SYSTEM),
            accentPalette = runCatching { AccentPalette.valueOf(paletteName) }.getOrDefault(AccentPalette.EMERALD),
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            soundFeedback = prefs[Keys.SOUND_FEEDBACK] ?: true,
            keepScreenOnSensors = prefs[Keys.KEEP_SCREEN_ON_SENSORS] ?: true,
            rememberRingEnabled = prefs[Keys.REMEMBER_RING] ?: true,
            radianMode = prefs[Keys.RADIAN_MODE] ?: false,
            stripTrackingParamsByDefault = prefs[Keys.STRIP_TRACKING] ?: true,
            calcButtonShape = runCatching { CalcButtonShape.valueOf(shapeName) }.getOrDefault(CalcButtonShape.SQUIRCLE),
            dailyScreenTimeLimitMinutes = prefs[Keys.DAILY_SCREEN_TIME_LIMIT_MIN] ?: 240,
            screenTimeAlertsEnabled = prefs[Keys.SCREEN_TIME_ALERTS] ?: true,
            micCalibrationDb = (prefs[Keys.MIC_CALIBRATION_DB] ?: 0f).coerceIn(-20f, 20f)
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentPalette(palette: AccentPalette) {
        context.dataStore.edit { it[Keys.ACCENT_PALETTE] = palette.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setSoundFeedback(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SOUND_FEEDBACK] = enabled }
    }

    suspend fun setKeepScreenOnSensors(enabled: Boolean) {
        context.dataStore.edit { it[Keys.KEEP_SCREEN_ON_SENSORS] = enabled }
    }

    suspend fun setRememberRingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REMEMBER_RING] = enabled }
    }

    suspend fun setRadianMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.RADIAN_MODE] = enabled }
    }

    suspend fun setStripTrackingParams(enabled: Boolean) {
        context.dataStore.edit { it[Keys.STRIP_TRACKING] = enabled }
    }

    suspend fun setCalcButtonShape(shape: CalcButtonShape) {
        context.dataStore.edit { it[Keys.CALC_BUTTON_SHAPE] = shape.name }
    }

    suspend fun setDailyScreenTimeLimitMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.DAILY_SCREEN_TIME_LIMIT_MIN] = minutes }
    }

    suspend fun setScreenTimeAlertsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SCREEN_TIME_ALERTS] = enabled }
    }

    suspend fun setMicCalibrationDb(db: Float) {
        context.dataStore.edit { it[Keys.MIC_CALIBRATION_DB] = db.coerceIn(-20f, 20f) }
    }

    suspend fun applyBackupSettings(backup: SettingsBackup) {
        val safeTheme = runCatching { ThemeMode.valueOf(backup.themeMode) }.getOrNull()
        val safePalette = runCatching { AccentPalette.valueOf(backup.accentPalette) }.getOrNull()
        val safeShape = runCatching { CalcButtonShape.valueOf(backup.calcButtonShape) }.getOrNull()
        context.dataStore.edit { prefs ->
            safeTheme?.let { prefs[Keys.THEME_MODE] = it.name }
            safePalette?.let { prefs[Keys.ACCENT_PALETTE] = it.name }
            prefs[Keys.DYNAMIC_COLOR] = backup.dynamicColor
            prefs[Keys.HAPTIC_FEEDBACK] = backup.hapticFeedback
            prefs[Keys.SOUND_FEEDBACK] = backup.soundFeedback
            prefs[Keys.KEEP_SCREEN_ON_SENSORS] = backup.keepScreenOnSensors
            prefs[Keys.REMEMBER_RING] = backup.rememberRingEnabled
            prefs[Keys.RADIAN_MODE] = backup.radianMode
            prefs[Keys.STRIP_TRACKING] = backup.stripTrackingParamsByDefault
            safeShape?.let { prefs[Keys.CALC_BUTTON_SHAPE] = it.name }
            prefs[Keys.DAILY_SCREEN_TIME_LIMIT_MIN] = backup.dailyScreenTimeLimitMinutes.coerceIn(15, 600)
            prefs[Keys.SCREEN_TIME_ALERTS] = backup.screenTimeAlertsEnabled
        }
    }
}
