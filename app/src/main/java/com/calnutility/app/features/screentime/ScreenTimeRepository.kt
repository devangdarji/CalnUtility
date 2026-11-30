package com.calnutility.app.features.screentime

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.TimeUnit

data class AppUsageEntry(
    val packageName: String,
    val appName: String,
    val icon: Drawable?,
    val totalMillis: Long,
    val lastUsedMillis: Long,
    val launchCount: Int
)

data class DailyUsageBar(
    val date: LocalDate,
    val dayLabel: String,
    val totalMillis: Long
)

data class ScreenTimeSummary(
    val todayTotalMillis: Long,
    val todayApps: List<AppUsageEntry>,
    val weeklyBars: List<DailyUsageBar>
)

@Serializable
data class AppTimeLimit(
    val packageName: String,
    val appName: String,
    val limitMinutes: Int
)

object ScreenTimeRepository {

    private val json = Json { ignoreUnknownKeys = true }
    private const val LIMITS_FILE = "app_time_limits.json"

    fun loadAppLimits(context: Context): List<AppTimeLimit> {
        val f = File(context.filesDir, LIMITS_FILE)
        if (!f.exists()) return emptyList()
        return runCatching { json.decodeFromString<List<AppTimeLimit>>(f.readText()) }.getOrDefault(emptyList())
    }

    fun saveAppLimits(context: Context, limits: List<AppTimeLimit>) {
        runCatching {
            File(context.filesDir, LIMITS_FILE).writeText(json.encodeToString(limits))
        }
    }

    suspend fun loadSummary(context: Context): ScreenTimeSummary = withContext(Dispatchers.IO) {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return@withContext ScreenTimeSummary(0L, emptyList(), emptyList())
        val pm = context.packageManager

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val now = System.currentTimeMillis()
        val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()

        val todayMap = queryDayForegroundUsage(usm, todayStart, now)
        val todayTotal = todayMap.values.sumOf { it.totalMillis }

        val todayApps = todayMap.entries
            .filter { it.value.totalMillis >= 10_000L } // 10s+ to keep list meaningful
            .mapNotNull { (pkg, acc) ->
                if (pkg == context.packageName && acc.totalMillis < 60_000L) {
                    // keep visible if significant
                }
                val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: return@mapNotNull null
                val name = runCatching { appInfo.loadLabel(pm).toString() }.getOrDefault(pkg)
                val icon = runCatching { appInfo.loadIcon(pm) }.getOrNull()
                AppUsageEntry(
                    packageName = pkg,
                    appName = name,
                    icon = icon,
                    totalMillis = acc.totalMillis,
                    lastUsedMillis = acc.lastUsed,
                    launchCount = acc.launches
                )
            }
            .sortedByDescending { it.totalMillis }

        val bars = (6 downTo 0).map { daysAgo ->
            val d = today.minusDays(daysAgo.toLong())
            val start = d.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = if (daysAgo == 0) now else d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val map = if (daysAgo == 0) todayMap else queryDayForegroundUsage(usm, start, end)
            DailyUsageBar(
                date = d,
                dayLabel = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                totalMillis = map.values.sumOf { it.totalMillis }
            )
        }

        ScreenTimeSummary(
            todayTotalMillis = todayTotal,
            todayApps = todayApps,
            weeklyBars = bars
        )
    }

    private data class UsageAcc(
        var totalMillis: Long = 0L,
        var lastUsed: Long = 0L,
        var launches: Int = 0
    )

    @Suppress("DEPRECATION")
    private fun queryDayForegroundUsage(
        usm: UsageStatsManager,
        startMillis: Long,
        endMillis: Long
    ): Map<String, UsageAcc> {
        val result = mutableMapOf<String, UsageAcc>()
        val activeStart = mutableMapOf<String, Long>()
        val events = runCatching { usm.queryEvents(startMillis, endMillis) }.getOrNull() ?: return result
        val event = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val acc = result.getOrPut(pkg) { UsageAcc() }

            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED,
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    if (!activeStart.containsKey(pkg)) {
                        activeStart[pkg] = event.timeStamp
                        acc.launches++
                    }
                    if (event.timeStamp > acc.lastUsed) acc.lastUsed = event.timeStamp
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    val started = activeStart.remove(pkg)
                    if (started != null && event.timeStamp > started) {
                        acc.totalMillis += (event.timeStamp - started)
                    }
                    if (event.timeStamp > acc.lastUsed) acc.lastUsed = event.timeStamp
                }
            }
        }

        // Close any currently open foreground app up to endMillis
        for ((pkg, started) in activeStart) {
            if (endMillis > started) {
                val acc = result.getOrPut(pkg) { UsageAcc() }
                acc.totalMillis += (endMillis - started)
            }
        }
        return result
    }

    fun formatDuration(millis: Long): String {
        val totalMin = TimeUnit.MILLISECONDS.toMinutes(millis)
        val h = totalMin / 60
        val m = totalMin % 60
        return when {
            h > 0 -> "${h}h ${m}m"
            m > 0 -> "${m}m"
            else -> "<1m"
        }
    }

    fun formatMinutes(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }
}
