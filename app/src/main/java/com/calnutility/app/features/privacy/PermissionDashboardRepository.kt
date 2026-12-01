package com.calnutility.app.features.privacy

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.os.Build
import android.os.Process
import android.os.storage.StorageManager
import android.text.format.Formatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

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

enum class PermissionRisk(val label: String, val weight: Int) {
    HIGH("High", 3),
    MEDIUM("Medium", 2),
    NORMAL("Normal", 0)
}

data class AppPermissionItem(
    val name: String,
    val friendlyTitle: String,
    val description: String,
    val granted: Boolean,
    val category: PermissionCategory,
    val risk: PermissionRisk
)

data class AppPrivacyInfo(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val targetSdk: Int,
    val minSdk: Int,
    val uid: Int,
    val isSystemApp: Boolean,
    val appCategoryLabel: String,
    val icon: Drawable?,
    val installerSource: String,
    val firstInstallMillis: Long,
    val lastUpdateMillis: Long,
    val apkSizeBytes: Long,
    val splitCount: Int,
    val apkPath: String,
    val dataDir: String,
    val signingSha256: String,
    val securityFlags: List<String>,
    val activityCount: Int,
    val serviceCount: Int,
    val receiverCount: Int,
    val providerCount: Int,
    val exportedComponentCount: Int,
    val appStorageBytes: Long?,
    val dataStorageBytes: Long?,
    val cacheStorageBytes: Long?,
    val foregroundTime7dMillis: Long?,
    val permissions: List<AppPermissionItem>,
    val categoriesGranted: Set<PermissionCategory>,
    val riskScore: Int,
    val lastUsedMillis: Long?,
    val wifiBytes30d: Long?,
    val mobileBytes30d: Long?
) {
    val riskLabel: String
        get() = when {
            riskScore >= 8 -> "High Risk"
            riskScore >= 3 -> "Moderate"
            else -> "Low"
        }
}

data class PermissionSummaryGroup(
    val permissionName: String,
    val friendlyTitle: String,
    val description: String,
    val category: PermissionCategory,
    val risk: PermissionRisk,
    val appsGranted: List<AppPrivacyInfo>,
    val appsDenied: List<AppPrivacyInfo>
)

object PermissionDashboardRepository {

    private const val APPS_CACHE_TTL_MS = 60_000L

    @Volatile
    private var cachedApps: List<AppPrivacyInfo>? = null

    @Volatile
    private var cachedAtMillis: Long = 0L

    @Volatile
    private var cachedWithUsageAccess: Boolean = false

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

    suspend fun loadApps(context: Context, forceRefresh: Boolean = false): List<AppPrivacyInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val usageGranted = hasUsageAccess(context)
        val now = System.currentTimeMillis()
        val cached = cachedApps
        if (!forceRefresh && cached != null && cachedWithUsageAccess == usageGranted && (now - cachedAtMillis) < APPS_CACHE_TTL_MS) {
            return@withContext cached
        }
        val thirtyDaysAgo = now - TimeUnit.DAYS.toMillis(30)
        val sevenDaysAgo = now - TimeUnit.DAYS.toMillis(7)

        val usm = if (usageGranted) {
            context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        } else null

        val lastUsedMap: Map<String, Long> = usm?.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY, thirtyDaysAgo, now
        )?.groupBy { it.packageName }
            ?.mapValues { (_, stats) -> stats.maxOfOrNull { it.lastTimeUsed } ?: 0L }
            .orEmpty()

        val fg7dMap: Map<String, Long> = usm?.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY, sevenDaysAgo, now
        )?.groupBy { it.packageName }
            ?.mapValues { (_, stats) -> stats.sumOf { it.totalTimeInForeground } }
            .orEmpty()

        val wifiMap = mutableMapOf<Int, Long>()
        val mobileMap = mutableMapOf<Int, Long>()
        if (usageGranted) {
            val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            if (nsm != null) {
                collectNetworkUsage(nsm, ConnectivityManager.TYPE_WIFI, thirtyDaysAgo, now, wifiMap)
                collectNetworkUsage(nsm, ConnectivityManager.TYPE_MOBILE, thirtyDaysAgo, now, mobileMap)
            }
        }

        val ssm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && usageGranted) {
            context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
        } else null

        val flags = PackageManager.GET_PERMISSIONS or
            PackageManager.GET_ACTIVITIES or
            PackageManager.GET_SERVICES or
            PackageManager.GET_RECEIVERS or
            PackageManager.GET_PROVIDERS or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES

        val packages = runCatching { pm.getInstalledPackages(flags) }
            .getOrElse { pm.getInstalledPackages(PackageManager.GET_PERMISSIONS) }

        packages.mapNotNull { pkgInfo ->
            val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val appName = appInfo.loadLabel(pm).toString()
            val icon = runCatching { appInfo.loadIcon(pm) }.getOrNull()

            val requested = pkgInfo.requestedPermissions.orEmpty()
            val permFlags = pkgInfo.requestedPermissionsFlags ?: IntArray(0)
            val perms = requested.mapIndexed { index, perm ->
                val shortName = perm.substringAfterLast('.')
                val granted = index < permFlags.size &&
                    (permFlags[index] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
                AppPermissionItem(
                    name = shortName,
                    friendlyTitle = friendlyTitle(shortName),
                    description = describePermission(shortName),
                    granted = granted,
                    category = categorizePermission(perm),
                    risk = assessRisk(shortName)
                )
            }
            val grantedPerms = perms.filter { it.granted }
            val grantedCategories = grantedPerms.map { it.category }.toSet()
            val riskScore = grantedPerms.sumOf { it.risk.weight }
            val lastUsed = lastUsedMap[pkgInfo.packageName]?.takeIf { it > 0L }

            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode.toLong()
            }

            val apkPath = appInfo.sourceDir ?: ""
            val apkSize = runCatching { File(apkPath).length() }.getOrDefault(0L)
            val splitCount = appInfo.splitSourceDirs?.size ?: 0

            val installer = resolveInstallerName(pm, pkgInfo.packageName)
            val sha256 = extractSigningSha256(pkgInfo)
            val secFlags = extractSecurityFlags(appInfo)
            val catLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                appCategoryLabel(appInfo.category)
            } else "Uncategorized"

            val exportedCount =
                (pkgInfo.activities?.count { it.exported } ?: 0) +
                    (pkgInfo.services?.count { it.exported } ?: 0) +
                    (pkgInfo.receivers?.count { it.exported } ?: 0) +
                    (pkgInfo.providers?.count { it.exported } ?: 0)

            var appBytes: Long? = null
            var dataBytes: Long? = null
            var cacheBytes: Long? = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && ssm != null) {
                runCatching {
                    val storageStats = ssm.queryStatsForPackage(
                        StorageManager.UUID_DEFAULT,
                        pkgInfo.packageName,
                        Process.myUserHandle()
                    )
                    appBytes = storageStats.appBytes
                    dataBytes = storageStats.dataBytes
                    cacheBytes = storageStats.cacheBytes
                }
            }

            AppPrivacyInfo(
                packageName = pkgInfo.packageName,
                appName = appName,
                versionName = pkgInfo.versionName ?: "—",
                versionCode = versionCode,
                targetSdk = appInfo.targetSdkVersion,
                minSdk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) appInfo.minSdkVersion else 0,
                uid = appInfo.uid,
                isSystemApp = isSystem,
                appCategoryLabel = catLabel,
                icon = icon,
                installerSource = installer,
                firstInstallMillis = pkgInfo.firstInstallTime,
                lastUpdateMillis = pkgInfo.lastUpdateTime,
                apkSizeBytes = apkSize,
                splitCount = splitCount,
                apkPath = apkPath,
                dataDir = appInfo.dataDir ?: "",
                signingSha256 = sha256,
                securityFlags = secFlags,
                activityCount = pkgInfo.activities?.size ?: 0,
                serviceCount = pkgInfo.services?.size ?: 0,
                receiverCount = pkgInfo.receivers?.size ?: 0,
                providerCount = pkgInfo.providers?.size ?: 0,
                exportedComponentCount = exportedCount,
                appStorageBytes = appBytes,
                dataStorageBytes = dataBytes,
                cacheStorageBytes = cacheBytes,
                foregroundTime7dMillis = fg7dMap[pkgInfo.packageName],
                permissions = perms,
                categoriesGranted = grantedCategories,
                riskScore = riskScore,
                lastUsedMillis = lastUsed,
                wifiBytes30d = if (usageGranted) wifiMap[appInfo.uid] ?: 0L else null,
                mobileBytes30d = if (usageGranted) mobileMap[appInfo.uid] ?: 0L else null
            )
        }.sortedBy { it.appName.lowercase(Locale.getDefault()) }.also {
            cachedApps = it
            cachedAtMillis = System.currentTimeMillis()
            cachedWithUsageAccess = usageGranted
        }
    }

    /**
     * Reads native ABI folders inside an app's APK lazily on demand (called only when inspecting one app).
     */
    suspend fun readNativeAbis(apkPath: String): List<String> = withContext(Dispatchers.IO) {
        if (apkPath.isBlank()) return@withContext emptyList()
        runCatching {
            ZipFile(apkPath).use { zip ->
                zip.entries().asSequence()
                    .map { it.name }
                    .filter { it.startsWith("lib/") && it.count { ch -> ch == '/' } >= 2 }
                    .map { it.split('/')[1] }
                    .distinct()
                    .sorted()
                    .toList()
            }
        }.getOrDefault(emptyList())
    }

    fun groupByPermission(apps: List<AppPrivacyInfo>): List<PermissionSummaryGroup> {
        val map = mutableMapOf<String, MutableList<Pair<AppPrivacyInfo, AppPermissionItem>>>()
        for (app in apps) {
            for (perm in app.permissions) {
                map.getOrPut(perm.name) { mutableListOf() }.add(app to perm)
            }
        }
        return map.entries.map { (permName, pairs) ->
            val sample = pairs.first().second
            val granted = pairs.filter { it.second.granted }.map { it.first }
                .sortedByDescending { it.lastUsedMillis ?: 0L }
            val denied = pairs.filter { !it.second.granted }.map { it.first }
                .sortedBy { it.appName.lowercase() }
            PermissionSummaryGroup(
                permissionName = permName,
                friendlyTitle = sample.friendlyTitle,
                description = sample.description,
                category = sample.category,
                risk = sample.risk,
                appsGranted = granted,
                appsDenied = denied
            )
        }.sortedWith(
            compareByDescending<PermissionSummaryGroup> { it.risk.weight }
                .thenByDescending { it.appsGranted.size }
        )
    }

    private fun extractSecurityFlags(appInfo: ApplicationInfo): List<String> = buildList {
        if ((appInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) add("Debuggable")
        if ((appInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0) add("Allow Backup")
        if ((appInfo.flags and ApplicationInfo.FLAG_TEST_ONLY) != 0) add("Test Only")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            (appInfo.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC) != 0
        ) {
            add("Cleartext HTTP Allowed")
        }
        if ((appInfo.flags and ApplicationInfo.FLAG_LARGE_HEAP) != 0) add("Large Heap")
    }

    private fun appCategoryLabel(cat: Int): String = when (cat) {
        ApplicationInfo.CATEGORY_GAME -> "Game"
        ApplicationInfo.CATEGORY_AUDIO -> "Audio & Music"
        ApplicationInfo.CATEGORY_VIDEO -> "Video"
        ApplicationInfo.CATEGORY_IMAGE -> "Photography & Image"
        ApplicationInfo.CATEGORY_SOCIAL -> "Social"
        ApplicationInfo.CATEGORY_NEWS -> "News"
        ApplicationInfo.CATEGORY_MAPS -> "Maps & Navigation"
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> "Productivity"
        ApplicationInfo.CATEGORY_ACCESSIBILITY -> "Accessibility"
        else -> "General"
    }

    private fun resolveInstallerName(pm: PackageManager, pkg: String): String {
        val installerPkg = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(pkg).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(pkg)
            }
        }.getOrNull()

        return when (installerPkg) {
            "com.android.vending" -> "Google Play Store"
            "org.fdroid.fdroid" -> "F-Droid"
            "com.amazon.venezia" -> "Amazon Appstore"
            "com.sec.android.app.samsungapps" -> "Samsung Galaxy Store"
            null -> "Pre-installed / Sideloaded"
            else -> installerPkg
        }
    }

    private fun extractSigningSha256(pkgInfo: PackageInfo): String {
        return runCatching {
            val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.signatures?.firstOrNull()?.toByteArray()
            } ?: return "Unavailable"
            val digest = MessageDigest.getInstance("SHA-256").digest(sigBytes)
            digest.joinToString(":") { "%02X".format(it) }
        }.getOrDefault("Unavailable")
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
            permission.contains("ACTIVITY_RECOGNITION") ||
            permission.contains("BIOMETRIC") -> PermissionCategory.SENSORS
        permission.contains("CONTACT") ||
            permission.contains("CALL") ||
            permission.contains("SMS") ||
            permission.contains("PHONE_STATE") -> PermissionCategory.CONTACTS_PHONE
        permission.contains("STORAGE") ||
            permission.contains("READ_MEDIA") -> PermissionCategory.STORAGE
        else -> PermissionCategory.OTHER
    }

    private fun assessRisk(shortName: String): PermissionRisk = when (shortName) {
        "ACCESS_FINE_LOCATION",
        "ACCESS_BACKGROUND_LOCATION",
        "CAMERA",
        "RECORD_AUDIO",
        "READ_CONTACTS",
        "WRITE_CONTACTS",
        "READ_CALL_LOG",
        "READ_SMS",
        "SEND_SMS",
        "BODY_SENSORS",
        "BODY_SENSORS_BACKGROUND",
        "MANAGE_EXTERNAL_STORAGE",
        "SYSTEM_ALERT_WINDOW",
        "REQUEST_INSTALL_PACKAGES",
        "QUERY_ALL_PACKAGES" -> PermissionRisk.HIGH

        "INTERNET",
        "ACCESS_COARSE_LOCATION",
        "ACTIVITY_RECOGNITION",
        "READ_PHONE_STATE",
        "READ_EXTERNAL_STORAGE",
        "WRITE_EXTERNAL_STORAGE",
        "READ_MEDIA_IMAGES",
        "READ_MEDIA_VIDEO",
        "READ_MEDIA_AUDIO",
        "BLUETOOTH_CONNECT",
        "BLUETOOTH_SCAN",
        "PACKAGE_USAGE_STATS" -> PermissionRisk.MEDIUM

        else -> PermissionRisk.NORMAL
    }

    private fun friendlyTitle(shortName: String): String {
        return permissionTitles[shortName] ?: shortName
            .lowercase(Locale.US)
            .split('_')
            .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
    }

    private fun describePermission(shortName: String): String {
        return permissionDescriptions[shortName]
            ?: "System or app-declared permission ($shortName)."
    }

    private val permissionTitles = mapOf(
        "INTERNET" to "Full Internet Access",
        "ACCESS_NETWORK_STATE" to "View Network Connections",
        "ACCESS_WIFI_STATE" to "View Wi-Fi Connections",
        "CHANGE_WIFI_STATE" to "Connect/Disconnect Wi-Fi",
        "ACCESS_FINE_LOCATION" to "Precise Location (GPS)",
        "ACCESS_COARSE_LOCATION" to "Approximate Location",
        "ACCESS_BACKGROUND_LOCATION" to "Background Location",
        "CAMERA" to "Camera Access",
        "RECORD_AUDIO" to "Microphone / Record Audio",
        "BODY_SENSORS" to "Body Sensors",
        "BODY_SENSORS_BACKGROUND" to "Background Body Sensors",
        "ACTIVITY_RECOGNITION" to "Physical Activity Detection",
        "HIGH_SAMPLING_RATE_SENSORS" to "High-Rate Motion Sensors",
        "READ_CONTACTS" to "Read Contacts",
        "WRITE_CONTACTS" to "Modify Contacts",
        "READ_CALL_LOG" to "Read Call History",
        "READ_SMS" to "Read Text Messages (SMS)",
        "SEND_SMS" to "Send Text Messages (SMS)",
        "READ_PHONE_STATE" to "Read Phone Status & Identity",
        "CALL_PHONE" to "Make Phone Calls",
        "READ_EXTERNAL_STORAGE" to "Read Shared Storage",
        "WRITE_EXTERNAL_STORAGE" to "Write Shared Storage",
        "MANAGE_EXTERNAL_STORAGE" to "All Files Access",
        "READ_MEDIA_IMAGES" to "Read Photos & Images",
        "READ_MEDIA_VIDEO" to "Read Videos",
        "READ_MEDIA_AUDIO" to "Read Music & Audio",
        "POST_NOTIFICATIONS" to "Show Notifications",
        "BLUETOOTH_CONNECT" to "Connect to Bluetooth Devices",
        "BLUETOOTH_SCAN" to "Discover Nearby Bluetooth",
        "USE_BIOMETRIC" to "Biometric Authentication",
        "USE_FINGERPRINT" to "Fingerprint Hardware",
        "SYSTEM_ALERT_WINDOW" to "Display Over Other Apps",
        "REQUEST_INSTALL_PACKAGES" to "Install Other Apps",
        "QUERY_ALL_PACKAGES" to "See All Installed Apps",
        "PACKAGE_USAGE_STATS" to "App Usage & Data Stats",
        "FOREGROUND_SERVICE" to "Run Foreground Services",
        "WAKE_LOCK" to "Prevent Phone from Sleeping",
        "VIBRATE" to "Control Vibration",
        "RECEIVE_BOOT_COMPLETED" to "Run at Device Startup",
        "SCHEDULE_EXACT_ALARM" to "Schedule Exact Alarms"
    )

    private val permissionDescriptions = mapOf(
        "INTERNET" to "Allows the app to open network sockets and send or receive data over the internet.",
        "ACCESS_NETWORK_STATE" to "Lets the app check whether Wi-Fi or mobile data is connected.",
        "ACCESS_WIFI_STATE" to "Lets the app see information about Wi-Fi networks and connected SSIDs.",
        "CHANGE_WIFI_STATE" to "Allows turning Wi-Fi on/off or switching connected Wi-Fi access points.",
        "ACCESS_FINE_LOCATION" to "Reads your exact GPS coordinates (within a few meters).",
        "ACCESS_COARSE_LOCATION" to "Reads your approximate city/neighborhood location via cell/Wi-Fi.",
        "ACCESS_BACKGROUND_LOCATION" to "Allows tracking your location even when the app is closed or not in use.",
        "CAMERA" to "Allows taking photos and recording video using the device camera.",
        "RECORD_AUDIO" to "Allows capturing audio from the microphone at any time while active.",
        "BODY_SENSORS" to "Reads biometric/health sensors such as heart rate or skin temperature.",
        "BODY_SENSORS_BACKGROUND" to "Reads body sensors continuously in the background.",
        "ACTIVITY_RECOGNITION" to "Detects whether you are walking, running, cycling, or driving.",
        "HIGH_SAMPLING_RATE_SENSORS" to "Reads accelerometer/gyroscope at >200Hz (can infer fine motion).",
        "READ_CONTACTS" to "Allows reading names, phone numbers, and emails from your contacts.",
        "WRITE_CONTACTS" to "Allows adding, editing, or deleting entries in your contacts.",
        "READ_CALL_LOG" to "Reads your incoming, outgoing, and missed call history.",
        "READ_SMS" to "Reads your SMS text messages (including OTPs if granted).",
        "SEND_SMS" to "Can send SMS messages, which may incur carrier charges.",
        "READ_PHONE_STATE" to "Reads cellular network info, SIM state, and ongoing call state.",
        "CALL_PHONE" to "Allows initiating phone calls without going through the dialer.",
        "READ_EXTERNAL_STORAGE" to "Reads files, downloads, and media from shared storage.",
        "WRITE_EXTERNAL_STORAGE" to "Creates, modifies, or deletes files in shared storage.",
        "MANAGE_EXTERNAL_STORAGE" to "Broad access to read and modify almost all files on your device.",
        "READ_MEDIA_IMAGES" to "Accesses photos and images stored on your device.",
        "READ_MEDIA_VIDEO" to "Accesses video files stored on your device.",
        "READ_MEDIA_AUDIO" to "Accesses music and audio recordings stored on your device.",
        "POST_NOTIFICATIONS" to "Allows posting alerts and notifications in your status bar.",
        "BLUETOOTH_CONNECT" to "Allows pairing and communicating with already-paired Bluetooth devices.",
        "BLUETOOTH_SCAN" to "Scans for nearby Bluetooth devices (can also be used for proximity).",
        "USE_BIOMETRIC" to "Lets the app prompt for fingerprint or face unlock.",
        "USE_FINGERPRINT" to "Legacy permission to use the fingerprint sensor for authentication.",
        "SYSTEM_ALERT_WINDOW" to "Can draw floating overlays on top of other apps.",
        "REQUEST_INSTALL_PACKAGES" to "Can prompt you to install APK packages from outside Play Store.",
        "QUERY_ALL_PACKAGES" to "Can list every app installed on your phone.",
        "PACKAGE_USAGE_STATS" to "Reads which apps you used recently and how long you used them.",
        "FOREGROUND_SERVICE" to "Allows running persistent background tasks with a status notification.",
        "WAKE_LOCK" to "Keeps the CPU or screen awake when performing background work.",
        "VIBRATE" to "Controls the device vibration motor for haptics or alerts.",
        "RECEIVE_BOOT_COMPLETED" to "Automatically starts background tasks right after the phone boots.",
        "SCHEDULE_EXACT_ALARM" to "Schedules timers or reminders to fire at an exact wall-clock time."
    )

    fun formatDateTime(millis: Long?): String {
        if (millis == null || millis <= 0L) return "—"
        val sdf = SimpleDateFormat("dd-MM-yyyy, hh:mm a", Locale.getDefault())
        return sdf.format(Date(millis))
    }

    fun formatLastUsed(millis: Long?): String {
        if (millis == null || millis <= 0L) return "No recent activity"
        val sdf = SimpleDateFormat("dd-MM-yyyy, hh:mm a", Locale.getDefault())
        return sdf.format(Date(millis))
    }

    fun formatDurationShort(millis: Long?): String {
        if (millis == null || millis <= 0L) return "0m"
        val totalMin = TimeUnit.MILLISECONDS.toMinutes(millis)
        val hrs = totalMin / 60
        val mins = totalMin % 60
        return if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m"
    }

    fun formatBytes(context: Context, bytes: Long?): String {
        if (bytes == null) return "—"
        return Formatter.formatShortFileSize(context, bytes)
    }
}
