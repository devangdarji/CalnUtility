package com.calnutility.app.features.calendar

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.util.UUID

@Serializable
enum class CalendarItemType {
    EVENT, NOTE
}

@Serializable
enum class RecurrenceType(val label: String) {
    NONE("One-time"),
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly")
}

@Serializable
data class CalendarUserItem(
    val id: String = UUID.randomUUID().toString(),
    val type: CalendarItemType,
    val title: String,
    val content: String = "",
    val dateIso: String, // YYYY-MM-DD
    val hour: Int = 9,
    val minute: Int = 0,
    val recurrence: RecurrenceType = RecurrenceType.NONE,
    val notifyEnabled: Boolean = false,
    val notifyDateIso: String? = null, // Used for Notes if different from note date
    val pinned: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    fun localDate(): LocalDate = runCatching { LocalDate.parse(dateIso) }.getOrDefault(LocalDate.now())

    fun occursOn(targetDate: LocalDate): Boolean {
        val start = localDate()
        if (targetDate.isBefore(start)) return false
        if (targetDate == start) return true
        if (type == CalendarItemType.NOTE) return false
        return when (recurrence) {
            RecurrenceType.NONE -> false
            RecurrenceType.DAILY -> true
            RecurrenceType.WEEKLY -> targetDate.dayOfWeek == start.dayOfWeek
            RecurrenceType.MONTHLY -> targetDate.dayOfMonth == start.dayOfMonth
            RecurrenceType.YEARLY -> targetDate.month == start.month && targetDate.dayOfMonth == start.dayOfMonth
        }
    }
}

object CalendarUserStore {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false }
    private const val FILE_NAME = "calendar_user_items.json"

    fun loadAll(context: Context): List<CalendarUserItem> {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<CalendarUserItem>>(file.readText())
        }.getOrDefault(emptyList())
    }

    fun saveAll(context: Context, items: List<CalendarUserItem>) {
        val file = File(context.filesDir, FILE_NAME)
        runCatching {
            file.writeText(json.encodeToString(items))
        }
    }
}
