package com.calnutility.app.features.stats

import android.app.ActivityManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import android.os.storage.StorageManager
import android.view.WindowManager
import com.calnutility.app.features.privacy.PermissionDashboardRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class CpuCoreFreq(
    val coreIndex: Int,
    val curMhz: Int?,
    val maxMhz: Int?,
    val online: Boolean
) {
    val loadFraction: Float?
        get() = if (online && curMhz != null && maxMhz != null && maxMhz > 0) {
            (curMhz.toFloat() / maxMhz.toFloat()).coerceIn(0f, 1f)
        } else null
}

data class SystemStatsSnapshot(
    val timestampMillis: Long,
    // RAM
    val totalRamBytes: Long,
    val availRamBytes: Long,
    val usedRamBytes: Long,
    val ramUsedPercent: Float,
    val lowMemory: Boolean,
    val appHeapUsedBytes: Long,
    val appNativeHeapBytes: Long,
    // Network
    val rxBytesPerSec: Long,
    val txBytesPerSec: Long,
    val totalRxBootBytes: Long,
    val totalTxBootBytes: Long,
    val mobileRxBootBytes: Long,
    val mobileTxBootBytes: Long,
    val connectionType: String,
    val isInternetValidated: Boolean,
    val linkDownMbps: Int?,
    val linkUpMbps: Int?,
    val signalDbm: Int?,
    // CPU
    val socName: String,
    val abiList: String,
    val coreCount: Int,
    val cores: List<CpuCoreFreq>,
    val cpuClockAvgPercent: Float?,
    val loadAvgText: String?,
    val appOwnCpuPercent: Float?,
    // Battery & Thermal
    val batteryPercent: Int,
    val batteryStatus: String,
    val plugSource: String,
    val batteryTempC: Float,
    val batteryVoltageMv: Int,
    val batteryCurrentMa: Float?,
    val batteryWatts: Float?,
    val batteryHealth: String,
    val thermalStatusLabel: String,
    val isPowerSaveMode: Boolean,
    // Storage & Device
    val totalStorageBytes: Long,
    val availStorageBytes: Long,
    val usedStorageBytes: Long,
    val storageUsedPercent: Float,
    val uptimeElapsedMs: Long,
    val deepSleepMs: Long,
    val deviceModel: String,
    val androidVersion: String,
    val refreshRateHz: Int?,
    val resolutionText: String?
)

class SystemStatsSampler {

    private var prevTrafficTimeMs = 0L
    private var prevRxBytes = -1L
    private var prevTxBytes = -1L
    private var prevAppCpuMs = -1L
    private var prevWallMs = 0L
    private var cachedMaxFreqsMhz: Map<Int, Int>? = null

    suspend fun sample(context: Context): SystemStatsSnapshot = withContext(Dispatchers.IO) {
        val nowMs = SystemClock.elapsedRealtime()

        // 1. RAM
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalRam = memInfo.totalMem.coerceAtLeast(1L)
        val availRam = memInfo.availMem.coerceIn(0L, totalRam)
        val usedRam = (totalRam - availRam).coerceAtLeast(0L)
        val ramPct = (usedRam.toDouble() / totalRam.toDouble() * 100.0).toFloat().coerceIn(0f, 100f)

        val rt = Runtime.getRuntime()
        val appHeap = (rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)
        val appNative = Debug.getNativeHeapAllocatedSize().coerceAtLeast(0L)

        // 2. Network throughput + connectivity info
        val curRx = TrafficStats.getTotalRxBytes().let { if (it >= 0L) it else 0L }
        val curTx = TrafficStats.getTotalTxBytes().let { if (it >= 0L) it else 0L }
        val mobRx = TrafficStats.getMobileRxBytes().let { if (it >= 0L) it else 0L }
        val mobTx = TrafficStats.getMobileTxBytes().let { if (it >= 0L) it else 0L }

        var rxRate = 0L
        var txRate = 0L
        if (prevRxBytes >= 0L && prevTrafficTimeMs > 0L && nowMs > prevTrafficTimeMs) {
            val dtSec = (nowMs - prevTrafficTimeMs) / 1000.0
            if (dtSec >= 0.25) {
                rxRate = ((curRx - prevRxBytes).coerceAtLeast(0L) / dtSec).toLong()
                txRate = ((curTx - prevTxBytes).coerceAtLeast(0L) / dtSec).toLong()
            }
        }
        prevTrafficTimeMs = nowMs
        prevRxBytes = curRx
        prevTxBytes = curTx

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNet = cm?.activeNetwork
        val caps = activeNet?.let { cm.getNetworkCapabilities(it) }
        val transport = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Connected"
        }
        val validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val linkDownMbps = caps?.linkDownstreamBandwidthKbps?.takeIf { it > 0 }?.let { it / 1000 }
        val linkUpMbps = caps?.linkUpstreamBandwidthKbps?.takeIf { it > 0 }?.let { it / 1000 }
        val signalDbm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && caps != null) {
            caps.signalStrength.takeIf { it != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED && it in -150..-1 }
        } else null

        // 3. CPU Core Clocks & Own App Footprint
        val coreCount = rt.availableProcessors().coerceAtLeast(1)
        if (cachedMaxFreqsMhz == null) {
            cachedMaxFreqsMhz = (0 until coreCount).associateWith { idx ->
                readKHzToMhz("/sys/devices/system/cpu/cpu$idx/cpufreq/cpuinfo_max_freq")
                    ?: readKHzToMhz("/sys/devices/system/cpu/cpu$idx/cpufreq/scaling_max_freq")
                    ?: 0
            }.filterValues { it > 0 }
        }
        val maxMap = cachedMaxFreqsMhz.orEmpty()
        val cores = (0 until coreCount).map { idx ->
            val online = readIntSysfs("/sys/devices/system/cpu/cpu$idx/online")?.let { it == 1 } ?: true
            val curMhz = if (online) {
                readKHzToMhz("/sys/devices/system/cpu/cpu$idx/cpufreq/scaling_cur_freq")
            } else null
            CpuCoreFreq(
                coreIndex = idx,
                curMhz = curMhz,
                maxMhz = maxMap[idx],
                online = online
            )
        }
        val validLoads = cores.mapNotNull { it.loadFraction }
        val cpuAvgPct = if (validLoads.isNotEmpty()) {
            (validLoads.average() * 100.0).toFloat().coerceIn(0f, 100f)
        } else null

        val loadAvg = runCatching {
            val f = File("/proc/loadavg")
            if (f.canRead()) {
                f.readText().trim().split(Regex("\\s+")).take(3).joinToString(" • ")
            } else null
        }.getOrNull()

        val curAppCpuMs = Process.getElapsedCpuTime()
        val appCpuPct = if (prevAppCpuMs >= 0L && nowMs > prevWallMs) {
            val dCpu = (curAppCpuMs - prevAppCpuMs).coerceAtLeast(0L).toFloat()
            val dWall = (nowMs - prevWallMs).toFloat()
            ((dCpu / dWall) * 100f / coreCount.toFloat()).coerceIn(0f, 100f)
        } else null
        prevAppCpuMs = curAppCpuMs
        prevWallMs = nowMs

        val socName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN } ?: Build.HARDWARE
        } else {
            Build.HARDWARE
        }

        // 4. Battery & Thermal
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        val batIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val batPct = if (level >= 0) ((level * 100f) / scale).roundToInt().coerceIn(0, 100) else 0
        val tempTenths = batIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val batTempC = tempTenths / 10f
        val rawVoltage = batIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val voltageMv = StatsFormatters.normalizeBatteryVoltageMv(rawVoltage)

        val statusInt = batIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val statusLabel = when (statusInt) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not Charging"
            else -> "Unknown"
        }
        val pluggedInt = batIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val plugSource = when (pluggedInt) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC / Fast Charger"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "On Battery"
        }
        val healthInt = batIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
        val healthLabel = when (healthInt) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Normal"
        }

        val rawCur = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val currentMa = if (rawCur != Int.MIN_VALUE && rawCur != 0) {
            if (abs(rawCur) > 15_000) rawCur / 1000f else rawCur.toFloat()
        } else null
        val watts = if (currentMa != null && voltageMv > 0) {
            (abs(currentMa) / 1000f) * (voltageMv / 1000f)
        } else null

        val pmPower = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val thermalLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            when (pmPower.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Nominal (Cool)"
                PowerManager.THERMAL_STATUS_LIGHT -> "Light Warmth"
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate"
                PowerManager.THERMAL_STATUS_SEVERE -> "Severe"
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
                PowerManager.THERMAL_STATUS_EMERGENCY,
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Thermal Limit"
                else -> "Nominal"
            }
        } else {
            if (batTempC >= 42f) "Warm" else "Nominal"
        }

        // 5. Internal Storage, Uptime & Display
        val statFs = StatFs(Environment.getDataDirectory().path)
        var totalStorage = statFs.totalBytes.coerceAtLeast(1L)
        var availStorage = statFs.availableBytes.coerceIn(0L, totalStorage)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && PermissionDashboardRepository.hasUsageAccess(context)) {
            runCatching {
                val statsMgr = context.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
                val sysTotal = statsMgr.getTotalBytes(StorageManager.UUID_DEFAULT)
                val sysFree = statsMgr.getFreeBytes(StorageManager.UUID_DEFAULT)
                if (sysTotal > 0L) {
                    totalStorage = sysTotal
                    availStorage = sysFree.coerceIn(0L, totalStorage)
                }
            }
        }
        val usedStorage = (totalStorage - availStorage).coerceAtLeast(0L)
        val storagePct = (usedStorage.toDouble() / totalStorage.toDouble() * 100.0).toFloat().coerceIn(0f, 100f)

        val elapsed = SystemClock.elapsedRealtime()
        val awakeMs = SystemClock.uptimeMillis()
        val deepSleep = (elapsed - awakeMs).coerceAtLeast(0L)

        @Suppress("DEPRECATION")
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.display
        } else {
            (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay
        }
        val mode = display?.mode
        val hz = mode?.refreshRate?.roundToInt()
        val resText = mode?.let { "${it.physicalWidth} × ${it.physicalHeight}" }

        SystemStatsSnapshot(
            timestampMillis = System.currentTimeMillis(),
            totalRamBytes = totalRam,
            availRamBytes = availRam,
            usedRamBytes = usedRam,
            ramUsedPercent = ramPct,
            lowMemory = memInfo.lowMemory,
            appHeapUsedBytes = appHeap,
            appNativeHeapBytes = appNative,
            rxBytesPerSec = rxRate,
            txBytesPerSec = txRate,
            totalRxBootBytes = curRx,
            totalTxBootBytes = curTx,
            mobileRxBootBytes = mobRx,
            mobileTxBootBytes = mobTx,
            connectionType = transport,
            isInternetValidated = validated,
            linkDownMbps = linkDownMbps,
            linkUpMbps = linkUpMbps,
            signalDbm = signalDbm,
            socName = socName,
            abiList = Build.SUPPORTED_ABIS.joinToString(", "),
            coreCount = coreCount,
            cores = cores,
            cpuClockAvgPercent = cpuAvgPct,
            loadAvgText = loadAvg,
            appOwnCpuPercent = appCpuPct,
            batteryPercent = batPct,
            batteryStatus = statusLabel,
            plugSource = plugSource,
            batteryTempC = batTempC,
            batteryVoltageMv = voltageMv,
            batteryCurrentMa = currentMa,
            batteryWatts = watts,
            batteryHealth = healthLabel,
            thermalStatusLabel = thermalLabel,
            isPowerSaveMode = pmPower.isPowerSaveMode,
            totalStorageBytes = totalStorage,
            availStorageBytes = availStorage,
            usedStorageBytes = usedStorage,
            storageUsedPercent = storagePct,
            uptimeElapsedMs = elapsed,
            deepSleepMs = deepSleep,
            deviceModel = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            refreshRateHz = hz,
            resolutionText = resText
        )
    }

    private fun readKHzToMhz(path: String): Int? {
        val khz = readIntSysfs(path) ?: return null
        return if (khz > 0) khz / 1000 else null
    }

    private fun readIntSysfs(path: String): Int? = runCatching {
        val f = File(path)
        if (!f.canRead()) return null
        f.readText().trim().toIntOrNull()
    }.getOrNull()
}

object StatsFormatters {
    fun formatBytes(bytes: Long): String {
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

    /** Decimal SI (1000-based) formatting matching Android Settings -> Storage & file managers (e.g. 128 GB). */
    fun formatStorageBytes(bytes: Long): String {
        val b = bytes.coerceAtLeast(0L).toDouble()
        val kb = 1000.0
        val mb = kb * 1000.0
        val gb = mb * 1000.0
        return when {
            b >= gb -> String.format(Locale.US, "%.2f GB", b / gb)
            b >= mb -> String.format(Locale.US, "%.1f MB", b / mb)
            b >= kb -> String.format(Locale.US, "%.0f KB", b / kb)
            else -> "$bytes B"
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        val b = bytesPerSec.coerceAtLeast(0L).toDouble()
        val kb = 1024.0
        val mb = kb * 1024.0
        return when {
            b >= mb -> String.format(Locale.US, "%.2f MB/s", b / mb)
            b >= kb -> String.format(Locale.US, "%.1f KB/s", b / kb)
            else -> "${bytesPerSec.coerceAtLeast(0L)} B/s"
        }
    }

    /** Normalizes OEM EXTRA_VOLTAGE anomalies (Volts, deci-Volts, or µV) into millivolts. */
    fun normalizeBatteryVoltageMv(rawVoltage: Int): Int = when {
        rawVoltage in 1..15 -> rawVoltage * 1000
        rawVoltage in 16..200 -> rawVoltage * 100
        rawVoltage > 100_000 -> rawVoltage / 1000
        else -> rawVoltage
    }

    fun formatUptime(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val days = totalSec / 86400
        val hours = (totalSec % 86400) / 3600
        val mins = (totalSec % 3600) / 60
        return when {
            days > 0 -> "${days}d ${hours}h ${mins}m"
            hours > 0 -> "${hours}h ${mins}m"
            else -> "${mins}m ${(totalSec % 60)}s"
        }
    }
}
