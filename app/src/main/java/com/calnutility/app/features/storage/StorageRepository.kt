package com.calnutility.app.features.storage

import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.Settings
import com.calnutility.app.features.privacy.PermissionDashboardRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class StorageCategorySlice(
    val id: String,
    val label: String,
    val bytes: Long,
    val subtitle: String
)

data class AppStorageEntry(
    val packageName: String,
    val appName: String,
    val icon: Drawable?,
    val isSystemApp: Boolean,
    val appBytes: Long,
    val dataBytes: Long,
    val cacheBytes: Long
) {
    val totalBytes: Long get() = appBytes + dataBytes + cacheBytes
}

data class OemFileManagerInfo(
    val packageName: String,
    val label: String
)

data class StorageOverviewSummary(
    val totalBytes: Long,
    val freeBytes: Long,
    val usedBytes: Long,
    val usedPercent: Float,
    val usageAccessGranted: Boolean,
    val categories: List<StorageCategorySlice>,
    val totalCacheBytes: Long,
    val externalAppDataBytes: Long,
    val blockSizeBytes: Long,
    val totalAppCount: Int,
    val apps: List<AppStorageEntry>,
    val detectedOemFileManager: OemFileManagerInfo?,
    val hasAospDocumentsUi: Boolean
)

object StorageRepository {

    private const val CACHE_TTL_MS = 60_000L

    @Volatile
    private var cachedSummary: StorageOverviewSummary? = null

    @Volatile
    private var cachedAtMillis: Long = 0L

    @Volatile
    private var cachedUsageAccess: Boolean = false

    private val oemFileManagers = listOf(
        "com.coloros.filemanager" to "ColorOS Files",
        "com.oplus.filemanager" to "OPlus Files",
        "com.oneplus.filemanager" to "OnePlus Files",
        "com.mi.android.globalFileexplorer" to "Xiaomi Files",
        "com.android.fileexplorer" to "MI File Explorer",
        "com.sec.android.app.myfiles" to "Samsung My Files",
        "com.vivo.filemanager" to "Vivo Files",
        "com.android.filemanager" to "System Files",
        "com.google.android.apps.nbu.files" to "Files by Google"
    )

    private val aospDocumentsPkgs = listOf(
        "com.google.android.documentsui",
        "com.android.documentsui"
    )

    fun detectAospDocumentsUi(pm: PackageManager): Boolean {
        return aospDocumentsPkgs.any { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        }
    }

    fun detectOemFileManager(pm: PackageManager): OemFileManagerInfo? {
        for ((pkg, label) in oemFileManagers) {
            if (runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess) {
                val resolvedName = runCatching {
                    pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
                }.getOrDefault(label)
                return OemFileManagerInfo(pkg, resolvedName)
            }
        }
        return null
    }

    /**
     * Launches Android's native AOSP DocumentsUI Files app (which retains Android/data & obb access).
     * Returns true if an activity was opened, false otherwise.
     */
    fun openAospDocumentsFiles(context: Context): Boolean {
        val pm = context.packageManager
        val explicitComponents = listOf(
            "com.google.android.documentsui" to "com.android.documentsui.files.FilesActivity",
            "com.android.documentsui" to "com.android.documentsui.files.FilesActivity",
            "com.google.android.documentsui" to "com.google.android.documentsui.files.FilesActivity"
        )
        for ((pkg, cls) in explicitComponents) {
            val intent = Intent().setClassName(pkg, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
        }

        val rootUri = Uri.parse("content://com.android.externalstorage.documents/root/primary")
        for (pkg in aospDocumentsPkgs) {
            val rootIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(rootUri, "vnd.android.document/root")
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(rootIntent) }.isSuccess) return true

            pm.getLaunchIntentForPackage(pkg)?.let { launch ->
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (runCatching { context.startActivity(launch) }.isSuccess) return true
            }
        }

        // Fallback generic document root viewer before giving up
        val genericRoot = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(rootUri, "vnd.android.document/root")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(genericRoot) }.isSuccess
    }

    fun openOemFileManager(context: Context, oem: OemFileManagerInfo?): Boolean {
        val pm = context.packageManager
        val pkg = oem?.packageName ?: return false
        pm.getLaunchIntentForPackage(pkg)?.let { launch ->
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(launch) }.isSuccess) return true
        }
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val resolved = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL).firstOrNull()
        if (resolved != null) {
            val compIntent = Intent().setClassName(pkg, resolved.activityInfo.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(compIntent) }.isSuccess) return true
        }
        return false
    }

    fun openSystemStorageSettings(context: Context): Boolean {
        val actions = listOf(
            Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
            Settings.ACTION_MEMORY_CARD_SETTINGS,
            Settings.ACTION_SETTINGS
        )
        for (action in actions) {
            if (runCatching {
                    context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.isSuccess
            ) return true
        }
        return false
    }

    suspend fun loadSummary(context: Context, forceRefresh: Boolean = false): StorageOverviewSummary = withContext(Dispatchers.IO) {
        val usageGranted = PermissionDashboardRepository.hasUsageAccess(context)
        val now = System.currentTimeMillis()
        val cached = cachedSummary
        if (!forceRefresh && cached != null && cachedUsageAccess == usageGranted && (now - cachedAtMillis) < CACHE_TTL_MS) {
            return@withContext cached
        }

        val pm = context.packageManager
        val statFs = StatFs(Environment.getDataDirectory().path)
        val blockSize = statFs.blockSizeLong.coerceAtLeast(512L)

        var totalBytes = statFs.totalBytes.coerceAtLeast(1L)
        var freeBytes = statFs.availableBytes.coerceIn(0L, totalBytes)

        val ssm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && usageGranted) {
            context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
        } else null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && ssm != null) {
            runCatching {
                val devTotal = ssm.getTotalBytes(StorageManager.UUID_DEFAULT)
                val devFree = ssm.getFreeBytes(StorageManager.UUID_DEFAULT)
                if (devTotal > 0L) {
                    totalBytes = devTotal
                    freeBytes = devFree.coerceIn(0L, devTotal)
                }
            }
        }

        val usedBytes = (totalBytes - freeBytes).coerceAtLeast(0L)
        val usedPct = (usedBytes.toDouble() / totalBytes.toDouble() * 100.0).toFloat().coerceIn(0f, 100f)

        var imagesBytes = 0L
        var videosBytes = 0L
        var audioBytes = 0L
        var extAppBytes = 0L
        var extOtherBytes = 0L
        var extTotalBytes = 0L

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && ssm != null) {
            runCatching {
                val ext = ssm.queryExternalStatsForUser(StorageManager.UUID_DEFAULT, Process.myUserHandle())
                imagesBytes = ext.imageBytes.coerceAtLeast(0L)
                videosBytes = ext.videoBytes.coerceAtLeast(0L)
                audioBytes = ext.audioBytes.coerceAtLeast(0L)
                extAppBytes = ext.appBytes.coerceAtLeast(0L)
                extTotalBytes = ext.totalBytes.coerceAtLeast(0L)
                extOtherBytes = (extTotalBytes - imagesBytes - videosBytes - audioBytes - extAppBytes).coerceAtLeast(0L)
            }
        }

        val installed = runCatching {
            pm.getInstalledApplications(PackageManager.MATCH_ALL)
        }.getOrDefault(emptyList())

        val appEntries = mutableListOf<AppStorageEntry>()
        val countedDataUids = HashSet<Int>()
        var sumAppsAndData = 0L
        var sumCache = 0L

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && ssm != null) {
            val userHandle = Process.myUserHandle()
            for (appInfo in installed) {
                runCatching {
                    val st = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, appInfo.packageName, userHandle)
                    val appB = st.appBytes.coerceAtLeast(0L)
                    val dataB = st.dataBytes.coerceAtLeast(0L)
                    val cacheB = st.cacheBytes.coerceAtLeast(0L)

                    sumAppsAndData += appB
                    if (countedDataUids.add(appInfo.uid)) {
                        sumAppsAndData += dataB
                        sumCache += cacheB
                    }

                    val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                        (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                    val label = runCatching { appInfo.loadLabel(pm).toString() }.getOrDefault(appInfo.packageName)
                    val icon = runCatching { appInfo.loadIcon(pm) }.getOrNull()

                    if ((appB + dataB + cacheB) > 0L) {
                        appEntries.add(
                            AppStorageEntry(
                                packageName = appInfo.packageName,
                                appName = label,
                                icon = icon,
                                isSystemApp = isSystem,
                                appBytes = appB,
                                dataBytes = dataB,
                                cacheBytes = cacheB
                            )
                        )
                    }
                }
            }
        }

        val sortedApps = appEntries.sortedByDescending { it.totalBytes }
        val osAndSystemBytes = if (usageGranted && ssm != null) {
            (usedBytes - sumAppsAndData - sumCache - extTotalBytes).coerceAtLeast(0L)
        } else {
            usedBytes
        }

        val categories = if (usageGranted && ssm != null) {
            buildList {
                add(StorageCategorySlice("apps", "Apps & Data", sumAppsAndData, "APK binaries & internal app data"))
                add(StorageCategorySlice("cache", "App Cache", sumCache, "Temporary cache files (clearable)"))
                add(StorageCategorySlice("videos", "Videos", videosBytes, "Movies, recordings & clips"))
                add(StorageCategorySlice("images", "Photos & Images", imagesBytes, "Camera photos & pictures"))
                add(StorageCategorySlice("audio", "Audio & Music", audioBytes, "Music, podcasts & voice notes"))
                add(StorageCategorySlice("docs", "Docs, Downloads & Android/data", extOtherBytes + extAppBytes, "Documents, downloads, OBB & Android/data"))
                add(StorageCategorySlice("system", "Android OS & System", osAndSystemBytes, "OS firmware, partitions & reserved blocks"))
            }.filter { it.bytes > 0L }.sortedByDescending { it.bytes }
        } else {
            listOf(
                StorageCategorySlice("used", "Used Storage", usedBytes, "Grant Usage Access to see category split")
            )
        }

        StorageOverviewSummary(
            totalBytes = totalBytes,
            freeBytes = freeBytes,
            usedBytes = usedBytes,
            usedPercent = usedPct,
            usageAccessGranted = usageGranted,
            categories = categories,
            totalCacheBytes = sumCache,
            externalAppDataBytes = extAppBytes,
            blockSizeBytes = blockSize,
            totalAppCount = installed.size,
            apps = sortedApps,
            detectedOemFileManager = detectOemFileManager(pm),
            hasAospDocumentsUi = detectAospDocumentsUi(pm)
        ).also {
            cachedSummary = it
            cachedAtMillis = System.currentTimeMillis()
            cachedUsageAccess = usageGranted
        }
    }

    // Android Settings & file managers format storage in decimal SI (1000^3 -> 128 GB exact)
    fun formatBytes(bytes: Long): String {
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
}
