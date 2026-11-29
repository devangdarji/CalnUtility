package com.calnutility.app.features.calendar

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate

enum class FestivalCategory(val label: String) {
    HINDU("Hindu"),
    INDIAN("Indian Holiday"),
    WORLD("World Day")
}

@Serializable
data class FestivalEventRaw(
    val date: String,
    val title: String,
    val category: String,
    val description: String = ""
)

data class FestivalEvent(
    val date: LocalDate,
    val title: String,
    val category: FestivalCategory,
    val description: String
)

object FestivalCalendarRepository {

    private val json = Json { ignoreUnknownKeys = true }

    fun loadEvents(context: Context): List<FestivalEvent> {
        val text = runCatching {
            context.assets.open("festivals_2025_2030.json").bufferedReader().use { it.readText() }
        }.getOrNull() ?: return emptyList()

        val rawList = runCatching {
            json.decodeFromString<List<FestivalEventRaw>>(text)
        }.getOrDefault(emptyList())

        return rawList.mapNotNull { raw ->
            val parsedDate = runCatching { LocalDate.parse(raw.date) }.getOrNull() ?: return@mapNotNull null
            val cat = runCatching { FestivalCategory.valueOf(raw.category) }.getOrDefault(FestivalCategory.WORLD)
            FestivalEvent(
                date = parsedDate,
                title = raw.title,
                category = cat,
                description = raw.description
            )
        }.sortedBy { it.date }
    }
}
