package com.calnutility.app.features.calculator

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class CalcHistoryItem(
    val id: String = UUID.randomUUID().toString(),
    val expression: String,
    val result: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

object CalcHistoryStore {
    private val json = Json { ignoreUnknownKeys = true }
    private const val FILE_NAME = "calc_history.json"
    private const val ONE_YEAR_MILLIS = 365L * 24L * 60L * 60L * 1000L
    private const val MAX_ITEMS = 5000

    fun load(context: Context): List<CalcHistoryItem> {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return emptyList()
        val now = System.currentTimeMillis()
        val cutoff = now - ONE_YEAR_MILLIS
        val raw = runCatching {
            json.decodeFromString<List<CalcHistoryItem>>(file.readText())
        }.getOrDefault(emptyList())
        val valid = raw
            .filter { it.timestampMillis >= cutoff }
            .sortedByDescending { it.timestampMillis }
            .take(MAX_ITEMS)
        if (valid.size != raw.size) {
            save(context, valid)
        }
        return valid
    }

    fun add(context: Context, expression: String, result: String): List<CalcHistoryItem> {
        val now = System.currentTimeMillis()
        val cutoff = now - ONE_YEAR_MILLIS
        val current = load(context)
        val entry = CalcHistoryItem(
            expression = expression,
            result = result,
            timestampMillis = now
        )
        val updated = (listOf(entry) + current)
            .filter { it.timestampMillis >= cutoff }
            .take(MAX_ITEMS)
        save(context, updated)
        return updated
    }

    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE_NAME).delete() }
    }

    private fun save(context: Context, items: List<CalcHistoryItem>) {
        runCatching {
            File(context.filesDir, FILE_NAME).writeText(json.encodeToString(items))
        }
    }
}
