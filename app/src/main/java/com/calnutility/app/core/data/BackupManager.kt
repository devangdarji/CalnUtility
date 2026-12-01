package com.calnutility.app.core.data

import android.content.Context
import com.calnutility.app.features.calendar.CalendarUserStore
import com.calnutility.app.features.calendar.RememberItem
import com.calnutility.app.features.calendar.ReminderScheduler
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SettingsBackup(
    val themeMode: String = "SYSTEM",
    val accentPalette: String = "EMERALD",
    val dynamicColor: Boolean = true,
    val hapticFeedback: Boolean = true,
    val soundFeedback: Boolean = true,
    val keepScreenOnSensors: Boolean = true,
    val rememberRingEnabled: Boolean = true,
    val radianMode: Boolean = false,
    val stripTrackingParamsByDefault: Boolean = true,
    val calcButtonShape: String = "SQUIRCLE",
    val dailyScreenTimeLimitMinutes: Int = 240,
    val screenTimeAlertsEnabled: Boolean = true
)

@Serializable
data class CalnUtilityBackup(
    val formatVersion: Int = 1,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val settings: SettingsBackup? = null,
    val rememberNotes: List<RememberItem> = emptyList()
)

data class BackupImportOutcome(
    val success: Boolean,
    val importedSettings: Boolean = false,
    val importedNotesCount: Int = 0,
    val message: String
)

object BackupManager {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun exportJson(context: Context, currentSettings: UserSettings): String {
        val notes = CalendarUserStore.loadAll(context)
        val payload = CalnUtilityBackup(
            settings = SettingsBackup(
                themeMode = currentSettings.themeMode.name,
                accentPalette = currentSettings.accentPalette.name,
                dynamicColor = currentSettings.dynamicColor,
                hapticFeedback = currentSettings.hapticFeedback,
                soundFeedback = currentSettings.soundFeedback,
                keepScreenOnSensors = currentSettings.keepScreenOnSensors,
                rememberRingEnabled = currentSettings.rememberRingEnabled,
                radianMode = currentSettings.radianMode,
                stripTrackingParamsByDefault = currentSettings.stripTrackingParamsByDefault,
                calcButtonShape = currentSettings.calcButtonShape.name,
                dailyScreenTimeLimitMinutes = currentSettings.dailyScreenTimeLimitMinutes,
                screenTimeAlertsEnabled = currentSettings.screenTimeAlertsEnabled
            ),
            rememberNotes = notes
        )
        return json.encodeToString(payload)
    }

    suspend fun importJson(
        context: Context,
        rawText: String,
        preferences: AppPreferences
    ): BackupImportOutcome {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return BackupImportOutcome(false, message = "Paste backup text or pick a backup file first.")
        }

        // Support either full CalnUtilityBackup object or a raw JSON list of RememberItem notes
        val fullBackup = runCatching { json.decodeFromString<CalnUtilityBackup>(trimmed) }.getOrNull()
        val rawNotesOnly = if (fullBackup == null) {
            runCatching { json.decodeFromString<List<RememberItem>>(trimmed) }.getOrNull()
        } else null

        if (fullBackup == null && rawNotesOnly == null) {
            return BackupImportOutcome(false, message = "Invalid backup format. Please paste valid CalnUtility JSON.")
        }

        var settingsApplied = false
        fullBackup?.settings?.let { sb ->
            preferences.applyBackupSettings(sb)
            settingsApplied = true
        }

        val incomingNotes = fullBackup?.rememberNotes ?: rawNotesOnly.orEmpty()
        var mergedNotesCount = 0
        if (incomingNotes.isNotEmpty()) {
            val existing = CalendarUserStore.loadAll(context).associateBy { it.id }.toMutableMap()
            incomingNotes.forEach { item ->
                existing[item.id] = item
                if (item.notifyEnabled) {
                    ReminderScheduler.scheduleForItem(context, item)
                }
            }
            CalendarUserStore.saveAll(context, existing.values.toList())
            mergedNotesCount = incomingNotes.size
        }

        val summary = buildList {
            if (settingsApplied) add("settings")
            if (mergedNotesCount > 0) add("$mergedNotesCount notes")
        }.joinToString(" & ").ifEmpty { "0 items" }

        return BackupImportOutcome(
            success = true,
            importedSettings = settingsApplied,
            importedNotesCount = mergedNotesCount,
            message = "Restored $summary"
        )
    }
}
