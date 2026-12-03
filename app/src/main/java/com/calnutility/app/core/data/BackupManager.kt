package com.calnutility.app.core.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.calnutility.app.features.calendar.CalendarUserStore
import com.calnutility.app.features.calendar.RememberItem
import com.calnutility.app.features.calendar.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream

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

    private const val MAX_BACKUP_BYTES = 2 * 1024 * 1024 // 2 MB cap prevents OOM/UI freeze on large files

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * Reads a picked backup file safely on Dispatchers.IO, rejecting unsupported file types,
     * oversized files (>2 MB), binary files, and non-JSON payloads before loading into UI state.
     */
    suspend fun readBackupFileSafely(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cr = context.contentResolver
            val mime = cr.getType(uri)?.lowercase().orEmpty()
            var displayName = ""
            var reportedSize = -1L

            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) displayName = cursor.getString(nameIdx).orEmpty()
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) reportedSize = cursor.getLong(sizeIdx)
                }
            }

            if (reportedSize > MAX_BACKUP_BYTES) {
                error("File is too large (${reportedSize / 1024} KB). Backup JSON must be under 2 MB.")
            }

            val lowerName = displayName.lowercase()
            val hasExtension = '.' in lowerName
            val validExt = lowerName.endsWith(".json") || lowerName.endsWith(".txt")
            val validMime = mime.isEmpty() ||
                mime == "application/json" ||
                mime == "text/plain" ||
                mime == "text/json" ||
                (mime == "application/octet-stream" && (!hasExtension || validExt))

            if (!validMime || (hasExtension && !validExt)) {
                error("Unsupported file type. Select a CalnUtility .json or .txt backup file.")
            }

            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            cr.openInputStream(uri)?.use { stream ->
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    if (out.size() + read > MAX_BACKUP_BYTES) {
                        error("File exceeds 2 MB limit — only CalnUtility JSON backups are supported.")
                    }
                    for (i in 0 until read) {
                        if (buf[i].toInt() == 0) {
                            error("Binary file detected. Select a valid CalnUtility JSON text backup.")
                        }
                    }
                    out.write(buf, 0, read)
                }
            } ?: error("Could not open selected file.")

            val text = out.toString(Charsets.UTF_8.name()).trim()
            if (text.isEmpty() || (!text.startsWith("{") && !text.startsWith("["))) {
                error("Selected file does not contain valid CalnUtility JSON.")
            }
            text
        }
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
        if (trimmed.length > MAX_BACKUP_BYTES) {
            return BackupImportOutcome(false, message = "Backup text is too large (max 2 MB).")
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
