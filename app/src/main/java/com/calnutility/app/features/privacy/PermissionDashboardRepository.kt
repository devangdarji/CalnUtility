package com.calnutility.app.features.privacy

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.os.Build
import android.os.Process
import android.text.format.Formatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class PermissionCategory(val label: String) {
    INTERNET("Internet"),
    LOCATION("Location"),
    CAMERA("Camera"),
    MICROPHONE("Microphone"),
    SENSORS("Sensors"),
    CONTACTS_PHONE("Contacts & Calls"),
    STORAGE("Storage & Media"),
    OTHER("Other")
}

data class AppPermissionItem(
    val name: String,
    val granted: Boolean,
    val category: PermissionCategory
)

data class AppPrivacyInfo(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val uid: Int,
    val isSystemApp: Boolean,
    val icon: Drawable?,
    val permissions: List<AppPermissionItem>,
    val categoriesGranted: Set<PermissionCategory>,
    val lastUsedMillis: Long?,
    val wifiBytes30d: Long?,
    val mobileBytes30d: Long?
)

object PermissionDashboardRepository {

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    suspend fun loadApps(context: Context): List<AppPrivacyInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val usageGranted = hasUsageAccess(context)
        val now = System.currentTimeMillis()
        val thirtyDaysAgo = now - TimeUnit.DAYS.toMillis(30)

        val lastUsedMap: Map<String, Long> = if (usageGranted) {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            usm?.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, thirtyDaysAgo, now)
                ?.groupBy { it.packageName }
                ?.mapValues { (_, stats) -> stats.maxOfOrNull { it.lastTimeUsed } ?: 0L }
                .orEmpty()
        } else emptyMap()

        val wifiMap = mutableMapOf<Int, Long>()
        val mobileMap = mutableMapOf<Int, Long>()
        if (usageGranted) {
            val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            if (nsm != null) {
                collectNetworkUsage(nsm, ConnectivityManager.TYPE_WIFI, thirtyDaysAgo, now, wifiMap)
                collectNetworkUsage(nsm, ConnectivityManager.TYPE_MOBILE, thirtyDaysAgo, now, mobileMap)
            }
        }

        val packages = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
        packages.mapNotNull { pkgInfo ->
            val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val appName = appInfo.loadLabel(pm).toString()
            val icon = runCatching { appInfo.loadIcon(pm) }.getOrNull()

            val requested = pkgInfo.requestedPermissions.orEmpty()
            val flags = pkgInfo.requestedPermissionsFlags ?: IntArray(0)
            val perms = requested.mapIndexed { index, perm ->
                val granted = index < flags.size &&
                    (flags[index] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
                AppPermissionItem(
                    name = perm.substringAfterLast('.'),
                    granted = granted,
                    category = categorizePermission(perm)
                )
            }
            val grantedCategories = perms.filter { it.granted }.map { it.category }.toSet()
            val lastUsed = lastUsedMap[pkgInfo.packageName]?.takeIf { it > 0L }

            AppPrivacyInfo(
                packageName = pkgInfo.packageName,
                appName = appName,
                versionName = pkgInfo.versionName ?: "",
                uid = appInfo.uid,
                isSystemApp = isSystem,
                icon = icon,
                permissions = perms,
                categoriesGranted = grantedCategories,
                lastUsedMillis = lastUsed,
                wifiBytes30d = if (usageGranted) wifiMap[appInfo.uid] ?: 0L else null,
                mobileBytes30d = if (usageGranted) mobileMap[appInfo.uid] ?: 0L else null
            )
        }.sortedBy { it.appName.lowercase(Locale.getDefault()) }
    }

    @Suppress("DEPRECATION")
    private fun collectNetworkUsage(
        nsm: NetworkStatsManager,
        networkType: Int,
        start: Long,
        end: Long,
        out: MutableMap<Int, Long>
    ) {
        runCatching {
            val stats = nsm.querySummary(networkType, null, start, end)
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                val total = bucket.rxBytes + bucket.txBytes
                out[bucket.uid] = (out[bucket.uid] ?: 0L) + total
            }
            stats.close()
        }
    }

    private fun categorizePermission(permission: String): PermissionCategory = when {
        permission.contains("INTERNET") ||
            permission.contains("NETWORK_STATE") ||
            permission.contains("WIFI_STATE") -> PermissionCategory.INTERNET
        permission.contains("LOCATION") -> PermissionCategory.LOCATION
        permission.contains("CAMERA") -> PermissionCategory.CAMERA
        permission.contains("RECORD_AUDIO") -> PermissionCategory.MICROPHONE
        permission.contains("SENSOR") ||
            permission.contains("ACTIVITY_RECOGNITION") -> PermissionCategory.SENSORS
        permission.contains("CONTACT") ||
            permission.contains("CALL") ||
            permission.contains("SMS") -> PermissionCategory.CONTACTS_PHONE
        permission.contains("STORAGE") ||
            permission.contains("READ_MEDIA") -> PermissionCategory.STORAGE
        else -> PermissionCategory.OTHER
    }

    fun formatLastUsed(millis: Long?): String {
        if (millis == null || millis <= 0L) return "No recent activity"
        val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
        return sdf.format(Date(millis))
    }

    fun formatBytes(context: Context, bytes: Long?): String {
        if (bytes == null) return "—"
        return Formatter.formatShortFileSize(context, bytes)
    }
}
