package com.calnutility.app.features.screentime

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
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
    val todayTotalOpens: Int,
    val todayUnlocks: Int,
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

    private fun getLaunchablePackagesExcludingHome(pm: PackageManager): Set<String> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launchables = pm.queryIntentActivities(launcherIntent, 0)
            .mapNotNull { it.activityInfo?.packageName }
            .toMutableSet()

        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homePkgs = pm.queryIntentActivities(homeIntent, 0)
            .mapNotNull { it.activityInfo?.packageName }
            .toSet()

        launchables.removeAll(homePkgs)
        launchables.remove("com.android.systemui")
        launchables.remove("android")
        return launchables
    }

    suspend fun loadSummary(context: Context): ScreenTimeSummary = withContext(Dispatchers.IO) {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return@withContext ScreenTimeSummary(0L, 0, 0, emptyList(), emptyList())
        val pm = context.packageManager
        val launchablePkgs = getLaunchablePackagesExcludingHome(pm)

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val now = System.currentTimeMillis()
        val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()

        val todayData = querySingleForegroundDay(usm, todayStart, now, launchablePkgs)
        val todayTotal = todayData.appStats.values.sumOf { it.totalMillis }
        val todayOpens = todayData.appStats.values.sumOf { it.launches }

        val todayApps = todayData.appStats.entries
            .filter { it.value.totalMillis >= 10_000L }
            .mapNotNull { (pkg, acc) ->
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
            val dayResult = if (daysAgo == 0) todayData
            else querySingleForegroundDay(usm, start, end, launchablePkgs)
            DailyUsageBar(
                date = d,
                dayLabel = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                totalMillis = dayResult.appStats.values.sumOf { it.totalMillis }
            )
        }

        ScreenTimeSummary(
            todayTotalMillis = todayTotal,
            todayTotalOpens = todayOpens,
            todayUnlocks = todayData.unlocks,
            todayApps = todayApps,
            weeklyBars = bars
        )
    }

    private data class UsageAcc(
        var totalMillis: Long = 0L,
        var lastUsed: Long = 0L,
        var launches: Int = 0
    )

    private data class DayQueryResult(
        val appStats: Map<String, UsageAcc>,
        val unlocks: Int
    )

    /**
     * Accurately computes screen time using UsageEvents for launchable user-facing apps:
     * - Tracks ONE foreground app at a time (no multi-activity double counting).
     * - Closes sessions immediately on SCREEN_NON_INTERACTIVE / KEYGUARD_SHOWN / launcher switch.
     * - Strictly bounds timestamps inside [startMillis, endMillis] and caps missed-pause gaps.
     * - Never adds phantom open-ended tail time for apps that missed their PAUSED event.
     */
    @Suppress("DEPRECATION")
    private fun querySingleForegroundDay(
        usm: UsageStatsManager,
        startMillis: Long,
        endMillis: Long,
        launchablePkgs: Set<String>
    ): DayQueryResult {
        val result = mutableMapOf<String, UsageAcc>()
        val events = runCatching { usm.queryEvents(startMillis, endMillis) }.getOrNull()
            ?: return DayQueryResult(result, 0)
        val event = UsageEvents.Event()

        var currentPkg: String? = null
        var currentStart = 0L
        var unlocks = 0
        val maxSingleSegmentMs = TimeUnit.HOURS.toMillis(3)

        fun closeCurrent(atMillis: Long) {
            val pkg = currentPkg ?: return
            if (atMillis > currentStart && pkg in launchablePkgs) {
                val delta = (atMillis - currentStart).coerceIn(0L, maxSingleSegmentMs)
                val acc = result.getOrPut(pkg) { UsageAcc() }
                acc.totalMillis += delta
                if (atMillis > acc.lastUsed) acc.lastUsed = atMillis
            }
            currentPkg = null
            currentStart = 0L
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val ts = event.timeStamp
            if (ts < startMillis || ts > endMillis) continue
            val pkg = event.packageName

            when (event.eventType) {
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN,
                26 -> { // DEVICE_SHUTDOWN
                    closeCurrent(ts)
                }
                UsageEvents.Event.KEYGUARD_HIDDEN -> {
                    unlocks++
                }
                UsageEvents.Event.ACTIVITY_RESUMED,
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    if (pkg != null && pkg in launchablePkgs) {
                        if (currentPkg != pkg) {
                            closeCurrent(ts)
                            currentPkg = pkg
                            currentStart = ts
                            val acc = result.getOrPut(pkg) { UsageAcc() }
                            acc.launches++
                            if (ts > acc.lastUsed) acc.lastUsed = ts
                        }
                    } else {
                        // User switched to Home Launcher / SystemUI / Lockscreen -> close previous app!
                        closeCurrent(ts)
                    }
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.MOVE_TO_BACKGROUND,
                23 -> { // ACTIVITY_STOPPED
                    if (pkg != null && pkg == currentPkg) {
                        closeCurrent(ts)
                    }
                }
            }
        }

        return DayQueryResult(result, unlocks)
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

    /** Compact single-line format for 7-day bar chart labels (e.g. "2.4h" or "45m"). */
    fun formatDurationCompact(millis: Long): String {
        val totalMin = TimeUnit.MILLISECONDS.toMinutes(millis)
        return when {
            totalMin >= 60 -> String.format(Locale.US, "%.1fh", totalMin / 60.0)
            totalMin > 0 -> "${totalMin}m"
            else -> "0m"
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
