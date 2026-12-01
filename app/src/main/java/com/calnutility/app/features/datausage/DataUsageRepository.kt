package com.calnutility.app.features.datausage

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class DataUsagePeriod(val label: String) {
    CURRENT_MONTH("This Month"),
    LAST_MONTH("Last Month"),
    LAST_7_DAYS("7 Days"),
    TODAY("Today")
}

data class AppDataUsageEntry(
    val key: String,
    val uid: Int,
    val packageName: String?,
    val appName: String,
    val icon: Drawable?,
    val wifiRxBytes: Long,
    val wifiTxBytes: Long,
    val mobileRxBytes: Long,
    val mobileTxBytes: Long,
    val foregroundBytes: Long,
    val backgroundBytes: Long
) {
    val wifiTotalBytes: Long get() = wifiRxBytes + wifiTxBytes
    val mobileTotalBytes: Long get() = mobileRxBytes + mobileTxBytes
    val totalRxBytes: Long get() = wifiRxBytes + mobileRxBytes
    val totalTxBytes: Long get() = wifiTxBytes + mobileTxBytes
    val totalBytes: Long get() = wifiTotalBytes + mobileTotalBytes
}

data class DailyDataUsageBar(
    val date: LocalDate,
    val label: String,
    val mobileBytes: Long,
    val wifiBytes: Long
) {
    val totalBytes: Long get() = mobileBytes + wifiBytes
}

data class DataUsageSummary(
    val period: DataUsagePeriod,
    val periodRangeLabel: String,
    val totalBytes: Long,
    val mobileBytes: Long,
    val wifiBytes: Long,
    val totalRxBytes: Long,
    val totalTxBytes: Long,
    val foregroundBytes: Long,
    val backgroundBytes: Long,
    val dailyAverageBytes: Long,
    val projectedMonthEndBytes: Long?,
    val peakDayLabel: String?,
    val peakDayBytes: Long,
    val dailyBars: List<DailyDataUsageBar>,
    val apps: List<AppDataUsageEntry>
)

private data class UidAcc(
    var wifiRx: Long = 0L,
    var wifiTx: Long = 0L,
    var mobileRx: Long = 0L,
    var mobileTx: Long = 0L,
    var fg: Long = 0L,
    var bg: Long = 0L
)

object DataUsageRepository {

    private const val PREFS_NAME = "data_usage_prefs"
    private const val KEY_MOBILE_LIMIT_GB = "monthly_mobile_limit_gb"
    private const val CACHE_TTL_MS = 15_000L

    private val dateFmt = DateTimeFormatter.ofPattern("dd-MM-yyyy")
    private val shortDateFmt = DateTimeFormatter.ofPattern("dd-MM")
    private val cache = ConcurrentHashMap<DataUsagePeriod, Pair<Long, DataUsageSummary>>()

    fun getMonthlyMobileLimitGb(context: Context): Int {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_MOBILE_LIMIT_GB, 0)
    }

    fun setMonthlyMobileLimitGb(context: Context, limitGb: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_MOBILE_LIMIT_GB, limitGb.coerceAtLeast(0))
            .apply()
    }

    @Suppress("DEPRECATION")
    suspend fun loadSummary(
        context: Context,
        period: DataUsagePeriod,
        forceRefresh: Boolean = false
    ): DataUsageSummary = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            cache[period]?.let { (cachedAt, data) ->
                if ((now - cachedAt) < CACHE_TTL_MS) return@withContext data
            }
        }

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val (startDate, endDateInclusive, endMillis) = when (period) {
            DataUsagePeriod.CURRENT_MONTH -> {
                val first = today.withDayOfMonth(1)
                Triple(first, today, now)
            }
            DataUsagePeriod.LAST_MONTH -> {
                val prevYm = YearMonth.from(today).minusMonths(1)
                val first = prevYm.atDay(1)
                val last = prevYm.atEndOfMonth()
                val exclusiveEnd = today.withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()
                Triple(first, last, exclusiveEnd)
            }
            DataUsagePeriod.LAST_7_DAYS -> {
                Triple(today.minusDays(6), today, now)
            }
            DataUsagePeriod.TODAY -> {
                Triple(today, today, now)
            }
        }

        val startMillis = startDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
        val pm = context.packageManager

        val uidMap = mutableMapOf<Int, UidAcc>()
        if (nsm != null) {
            collectUidStats(nsm, ConnectivityManager.TYPE_WIFI, isWifi = true, startMillis, endMillis, uidMap)
            collectUidStats(nsm, ConnectivityManager.TYPE_MOBILE, isWifi = false, startMillis, endMillis, uidMap)
        }

        val apps = uidMap.entries
            .mapNotNull { (uid, acc) ->
                val total = acc.wifiRx + acc.wifiTx + acc.mobileRx + acc.mobileTx
                if (total < 1024L) return@mapNotNull null // hide < 1 KB noise

                val (pkgName, displayName, icon) = resolveUidIdentity(pm, uid)
                AppDataUsageEntry(
                    key = "uid_${uid}_${pkgName ?: "sys"}",
                    uid = uid,
                    packageName = pkgName,
                    appName = displayName,
                    icon = icon,
                    wifiRxBytes = acc.wifiRx,
                    wifiTxBytes = acc.wifiTx,
                    mobileRxBytes = acc.mobileRx,
                    mobileTxBytes = acc.mobileTx,
                    foregroundBytes = acc.fg,
                    backgroundBytes = acc.bg
                )
            }
            .sortedByDescending { it.totalBytes }

        // Build daily bars using querySummaryForDevice; pad full month (1..30/31) for This Month
        val chartEndDate = if (period == DataUsagePeriod.CURRENT_MONTH) {
            YearMonth.from(today).atEndOfMonth()
        } else {
            endDateInclusive
        }
        val dailyBars = mutableListOf<DailyDataUsageBar>()
        var cursorDate = startDate
        while (!cursorDate.isAfter(chartEndDate)) {
            if (cursorDate.isAfter(today) && period == DataUsagePeriod.CURRENT_MONTH) {
                dailyBars.add(
                    DailyDataUsageBar(
                        date = cursorDate,
                        label = cursorDate.format(shortDateFmt),
                        mobileBytes = 0L,
                        wifiBytes = 0L
                    )
                )
            } else {
                val dStart = cursorDate.atStartOfDay(zone).toInstant().toEpochMilli()
                val dEnd = if (cursorDate == today && period != DataUsagePeriod.LAST_MONTH) {
                    now
                } else {
                    cursorDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                }
                val dayWifi = nsm?.let { queryDeviceBytes(it, ConnectivityManager.TYPE_WIFI, dStart, dEnd) }
                val dayMobile = nsm?.let { queryDeviceBytes(it, ConnectivityManager.TYPE_MOBILE, dStart, dEnd) }
                dailyBars.add(
                    DailyDataUsageBar(
                        date = cursorDate,
                        label = cursorDate.format(shortDateFmt),
                        mobileBytes = (dayMobile?.first ?: 0L) + (dayMobile?.second ?: 0L),
                        wifiBytes = (dayWifi?.first ?: 0L) + (dayWifi?.second ?: 0L)
                    )
                )
            }
            cursorDate = cursorDate.plusDays(1)
        }

        val deviceWifiPair = nsm?.let { queryDeviceBytes(it, ConnectivityManager.TYPE_WIFI, startMillis, endMillis) }
        val deviceMobilePair = nsm?.let { queryDeviceBytes(it, ConnectivityManager.TYPE_MOBILE, startMillis, endMillis) }

        val deviceWifi = (deviceWifiPair?.first ?: 0L) + (deviceWifiPair?.second ?: 0L)
        val deviceMobile = (deviceMobilePair?.first ?: 0L) + (deviceMobilePair?.second ?: 0L)
        val appsWifi = apps.sumOf { it.wifiTotalBytes }
        val appsMobile = apps.sumOf { it.mobileTotalBytes }

        val wifiTotal = maxOf(deviceWifi, appsWifi)
        val mobileTotal = maxOf(deviceMobile, appsMobile)
        val combinedTotal = wifiTotal + mobileTotal

        val totalRx = maxOf(
            (deviceWifiPair?.first ?: 0L) + (deviceMobilePair?.first ?: 0L),
            apps.sumOf { it.totalRxBytes }
        )
        val totalTx = maxOf(
            (deviceWifiPair?.second ?: 0L) + (deviceMobilePair?.second ?: 0L),
            apps.sumOf { it.totalTxBytes }
        )

        val fgTotal = apps.sumOf { it.foregroundBytes }
        val bgTotal = apps.sumOf { it.backgroundBytes }

        val elapsedDaysCount = dailyBars.count { !it.date.isAfter(today) || period == DataUsagePeriod.LAST_MONTH }.coerceAtLeast(1)
        val avgDaily = combinedTotal / elapsedDaysCount
        val projectedMonth = if (period == DataUsagePeriod.CURRENT_MONTH) {
            val daysInMonth = YearMonth.from(today).lengthOfMonth()
            val elapsed = today.dayOfMonth.coerceAtLeast(1)
            (combinedTotal / elapsed) * daysInMonth
        } else null

        val peakBar = dailyBars.maxByOrNull { it.totalBytes }
        val rangeLabel = if (startDate == endDateInclusive) {
            startDate.format(dateFmt)
        } else {
            "${startDate.format(dateFmt)} – ${endDateInclusive.format(dateFmt)}"
        }

        DataUsageSummary(
            period = period,
            periodRangeLabel = rangeLabel,
            totalBytes = combinedTotal,
            mobileBytes = mobileTotal,
            wifiBytes = wifiTotal,
            totalRxBytes = totalRx,
            totalTxBytes = totalTx,
            foregroundBytes = fgTotal,
            backgroundBytes = bgTotal,
            dailyAverageBytes = avgDaily,
            projectedMonthEndBytes = projectedMonth,
            peakDayLabel = peakBar?.takeIf { it.totalBytes > 0L }?.date?.format(dateFmt),
            peakDayBytes = peakBar?.totalBytes ?: 0L,
            dailyBars = dailyBars,
            apps = apps
        ).also {
            cache[period] = System.currentTimeMillis() to it
        }
    }

    @Suppress("DEPRECATION")
    private fun collectUidStats(
        nsm: NetworkStatsManager,
        networkType: Int,
        isWifi: Boolean,
        start: Long,
        end: Long,
        out: MutableMap<Int, UidAcc>
    ) {
        runCatching {
            val stats = nsm.querySummary(networkType, null, start, end)
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                val rx = bucket.rxBytes.coerceAtLeast(0L)
                val tx = bucket.txBytes.coerceAtLeast(0L)
                if (rx == 0L && tx == 0L) continue
                val acc = out.getOrPut(bucket.uid) { UidAcc() }
                if (isWifi) {
                    acc.wifiRx += rx
                    acc.wifiTx += tx
                } else {
                    acc.mobileRx += rx
                    acc.mobileTx += tx
                }
                if (bucket.state == NetworkStats.Bucket.STATE_FOREGROUND) {
                    acc.fg += (rx + tx)
                } else {
                    acc.bg += (rx + tx)
                }
            }
            stats.close()
        }
    }

    @Suppress("DEPRECATION")
    private fun queryDeviceBytes(
        nsm: NetworkStatsManager,
        networkType: Int,
        start: Long,
        end: Long
    ): Pair<Long, Long> {
        return runCatching {
            val bucket = nsm.querySummaryForDevice(networkType, null, start, end)
            bucket.rxBytes.coerceAtLeast(0L) to bucket.txBytes.coerceAtLeast(0L)
        }.getOrDefault(0L to 0L)
    }

    private fun resolveUidIdentity(pm: PackageManager, uid: Int): Triple<String?, String, Drawable?> {
        when (uid) {
            Process.SYSTEM_UID -> return Triple("android", "Android OS & System", null)
            NetworkStats.Bucket.UID_REMOVED -> return Triple(null, "Uninstalled Apps", null)
            NetworkStats.Bucket.UID_TETHERING -> return Triple(null, "Hotspot & Tethering", null)
        }
        val pkgs = runCatching { pm.getPackagesForUid(uid) }.getOrNull()
        val primaryPkg = pkgs?.firstOrNull()
        if (primaryPkg != null) {
            val appInfo = runCatching { pm.getApplicationInfo(primaryPkg, 0) }.getOrNull()
            if (appInfo != null) {
                val label = runCatching { appInfo.loadLabel(pm).toString() }.getOrDefault(primaryPkg)
                val suffix = if ((pkgs.size) > 1) " (+${pkgs.size - 1})" else ""
                val icon = runCatching { appInfo.loadIcon(pm) }.getOrNull()
                return Triple(primaryPkg, "$label$suffix", icon)
            }
            return Triple(primaryPkg, primaryPkg, null)
        }
        val nameForUid = runCatching { pm.getNameForUid(uid) }.getOrNull()
        return Triple(null, nameForUid ?: "System UID $uid", null)
    }

    fun formatDataBytes(bytes: Long): String {
        val b = bytes.coerceAtLeast(0L).toDouble()
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            b >= gb -> String.format(Locale.US, "%.2f GB", b / gb)
            b >= mb -> String.format(Locale.US, "%.1f MB", b / mb)
            b >= kb -> String.format(Locale.US, "%.0f KB", b / kb)
            else -> "$bytes B"
        }
    }

    fun formatCompactData(bytes: Long): String {
        val b = bytes.coerceAtLeast(0L).toDouble()
        val mb = 1024.0 * 1024.0
        val gb = mb * 1024.0
        return when {
            b >= gb -> String.format(Locale.US, "%.1fG", b / gb)
            b >= mb -> String.format(Locale.US, "%.0fM", b / mb)
            b > 0 -> "<1M"
            else -> "0"
        }
    }
}
