package com.calnutility.app.features.linkrouter

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.util.Patterns

data class TargetAppInfo(
    val packageName: String,
    val label: String,
    val icon: Drawable?
)

object LinkUrlHelper {

    private val trackingParams = setOf(
        "fbclid", "gclid", "dclid", "msclkid", "mc_cid", "mc_eid",
        "igshid", "igsh", "si", "ref", "ref_src", "spm", "_hsenc", "_hsmi"
    )

    fun extractFirstUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val matcher = Patterns.WEB_URL.matcher(text)
        if (matcher.find()) {
            val raw = matcher.group()
            return if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) {
                raw
            } else {
                "https://$raw"
            }
        }
        return null
    }

    fun cleanTrackingParams(url: String): String {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return url
        if (!uri.isHierarchical || uri.queryParameterNames.isEmpty()) return url

        val builder = uri.buildUpon().clearQuery()
        for (name in uri.queryParameterNames) {
            val lower = name.lowercase()
            if (lower.startsWith("utm_") || lower in trackingParams) continue
            for (value in uri.getQueryParameters(name)) {
                builder.appendQueryParameter(name, value)
            }
        }
        return builder.build().toString()
    }

    fun queryAppsForUrl(context: Context, url: String): List<TargetAppInfo> {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return emptyList()
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val pm = context.packageManager
        val flags = PackageManager.MATCH_ALL

        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, flags)
        }

        return resolveInfos
            .filter { it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName }
            .map { info ->
                TargetAppInfo(
                    packageName = info.activityInfo.packageName,
                    label = info.loadLabel(pm).toString(),
                    icon = runCatching { info.loadIcon(pm) }.getOrNull()
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    fun launchInApp(context: Context, url: String, packageName: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setPackage(packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
