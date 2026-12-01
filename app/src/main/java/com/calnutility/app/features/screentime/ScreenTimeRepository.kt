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

data class TodayAlertSnapshot(
    val todayTotalMillis: Long,
    val appMillisByPackage: Map<String, Long>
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
    private const val SUMMARY_CACHE_TTL_MS = 30_000L

    @Volatile
    private var cachedSummary: ScreenTimeSummary? = null

    @Volatile
    private var cachedSummaryAtMillis: Long = 0L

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

    private fun getTrackedPackages(pm: PackageManager): Pair<Set<String>, Set<String>> {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launchables = pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
            .mapNotNull { it.activityInfo?.packageName }
            .toMutableSet()

        // Ensure core user-facing system settings / utility UIs are included if present
        listOf("com.android.settings", "com.android.dialer", "com.google.android.dialer").forEach { pkg ->
            if (runCatching { pm.getApplicationInfo(pkg, 0) }.isSuccess) {
                launchables.add(pkg)
            }
        }

        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homePkgs = pm.queryIntentActivities(homeIntent, PackageManager.MATCH_ALL)
            .mapNotNull { it.activityInfo?.packageName }
            .toSet()

        launchables.removeAll(homePkgs)
        launchables.remove("com.android.systemui")
        launchables.remove("android")
        return launchables to homePkgs
    }

    suspend fun loadSummary(context: Context, forceRefresh: Boolean = false): ScreenTimeSummary = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cached = cachedSummary
        if (!forceRefresh && cached != null && (now - cachedSummaryAtMillis) < SUMMARY_CACHE_TTL_MS) {
            return@withContext cached
        }

        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return@withContext ScreenTimeSummary(0L, 0, 0, emptyList(), emptyList())
        val pm = context.packageManager
        val (trackedPkgs, homePkgs) = getTrackedPackages(pm)

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()

        val todayData = querySingleForegroundDay(usm, todayStart, now, trackedPkgs, homePkgs)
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
                    launchCount = acc.launches.coerceAtLeast(1)
                )
            }
            .sortedByDescending { it.totalMillis }

        val bars = (6 downTo 0).map { daysAgo ->
            val d = today.minusDays(daysAgo.toLong())
            val start = d.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = if (daysAgo == 0) now else d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val dayResult = if (daysAgo == 0) todayData
            else querySingleForegroundDay(usm, start, end, trackedPkgs, homePkgs)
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
        ).also {
            cachedSummary = it
            cachedSummaryAtMillis = System.currentTimeMillis()
        }
    }

    /** Lightweight 1-day, zero-icon query for background alert checks. */
    suspend fun loadTodayAlertSnapshot(context: Context): TodayAlertSnapshot = withContext(Dispatchers.IO) {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return@withContext TodayAlertSnapshot(0L, emptyMap())
        val (trackedPkgs, homePkgs) = getTrackedPackages(context.packageManager)
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val todayStart = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        val todayData = querySingleForegroundDay(usm, todayStart, now, trackedPkgs, homePkgs)
        val map = todayData.appStats.mapValues { it.value.totalMillis }
        TodayAlertSnapshot(
            todayTotalMillis = map.values.sum(),
            appMillisByPackage = map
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
     * - Looks back 6 hours before [startMillis] so midnight-crossing sessions aren't dropped.
     * - Tracks active components (`className`) per foreground package so sub-activity transitions
     *   and delayed `ACTIVITY_STOPPED` from a prior activity never terminate the active session
     *   or inflate open counts.
     * - Closes sessions cleanly on SCREEN_NON_INTERACTIVE / KEYGUARD_SHOWN / launcher switch.
     */
    @Suppress("DEPRECATION")
    private fun querySingleForegroundDay(
        usm: UsageStatsManager,
        startMillis: Long,
        endMillis: Long,
        trackedPkgs: Set<String>,
        homePkgs: Set<String>
    ): DayQueryResult {
        val result = mutableMapOf<String, UsageAcc>()
        val lookbackStart = startMillis - TimeUnit.HOURS.toMillis(6)
        val events = runCatching { usm.queryEvents(lookbackStart, endMillis) }.getOrNull()
            ?: return DayQueryResult(result, 0)
        val event = UsageEvents.Event()

        var activePkg: String? = null
        val activeComponents = mutableSetOf<String>()
        var sessionStartMillis = 0L
        var lastClosedPkg: String? = null
        var lastClosedAtMillis = 0L
        var lastEventMillis = 0L
        var unlocks = 0

        val maxSingleSegmentMs = TimeUnit.HOURS.toMillis(3)
        val sameAppTransitionGraceMs = 4_000L

        fun closeActiveSession(atMillis: Long, recordStats: Boolean) {
            val pkg = activePkg ?: return
            if (recordStats && pkg in trackedPkgs && atMillis > startMillis && atMillis > sessionStartMillis) {
                val totalSpan = atMillis - sessionStartMillis
                if (totalSpan <= maxSingleSegmentMs) {
                    val effectiveStart = maxOf(sessionStartMillis, startMillis)
                    val delta = (atMillis - effectiveStart).coerceAtLeast(0L)
                    if (delta > 0L) {
                        val acc = result.getOrPut(pkg) { UsageAcc() }
                        acc.totalMillis += delta
                        if (atMillis > acc.lastUsed) acc.lastUsed = atMillis
                    }
                }
            }
            if (atMillis > 0L) {
                lastClosedPkg = pkg
                lastClosedAtMillis = atMillis
            }
            activePkg = null
            activeComponents.clear()
            sessionStartMillis = 0L
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val ts = event.timeStamp
            if (ts < lookbackStart || ts > endMillis) continue
            val inDay = ts >= startMillis
            if (inDay && ts > lastEventMillis) {
                lastEventMillis = ts
            }
            val pkg = event.packageName
            val comp = event.className ?: "*"

            when (event.eventType) {
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN,
                26 -> { // DEVICE_SHUTDOWN
                    closeActiveSession(ts, recordStats = inDay)
                    lastClosedPkg = null
                }
                UsageEvents.Event.KEYGUARD_HIDDEN -> {
                    if (inDay) unlocks++
                }
                UsageEvents.Event.ACTIVITY_RESUMED,
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    if (pkg != null && pkg in trackedPkgs) {
                        if (activePkg == pkg) {
                            // Another activity inside the same app came to foreground
                            activeComponents.add(comp)
                        } else {
                            if (activePkg != null) {
                                closeActiveSession(ts, recordStats = inDay)
                            }
                            activePkg = pkg
                            activeComponents.clear()
                            activeComponents.add(comp)
                            sessionStartMillis = ts
                            val isQuickSameAppSubTransition =
                                lastClosedPkg == pkg && (ts - lastClosedAtMillis) in 0L..sameAppTransitionGraceMs
                            if (inDay) {
                                val acc = result.getOrPut(pkg) { UsageAcc() }
                                if (!isQuickSameAppSubTransition) {
                                    acc.launches++
                                }
                                if (ts > acc.lastUsed) acc.lastUsed = ts
                            }
                        }
                    } else if (pkg != null && (pkg in homePkgs || pkg == "com.android.systemui" || pkg == "android")) {
                        closeActiveSession(ts, recordStats = inDay)
                        lastClosedPkg = null
                    }
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    if (pkg != null && pkg == activePkg) {
                        if (!activeComponents.remove(comp) && activeComponents.size == 1 && "*" in activeComponents) {
                            activeComponents.clear()
                        }
                        if (activeComponents.isEmpty()) {
                            closeActiveSession(ts, recordStats = inDay)
                        }
                    }
                }
                23 -> { // ACTIVITY_STOPPED: only remove matching component; never kill another resumed activity
                    if (pkg != null && pkg == activePkg && comp in activeComponents) {
                        activeComponents.remove(comp)
                        if (activeComponents.isEmpty()) {
                            closeActiveSession(ts, recordStats = inDay)
                        }
                    }
                }
            }
        }

        // Close still-open foreground session up to endMillis only if recently active (within 30m)
        val now = System.currentTimeMillis()
        if (activePkg != null && endMillis <= now + 5_000L && lastEventMillis > 0L &&
            (endMillis - lastEventMillis) <= TimeUnit.MINUTES.toMillis(30)
        ) {
            closeActiveSession(endMillis, recordStats = true)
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
