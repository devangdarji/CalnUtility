package com.calnutility.app.features.linkrouter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.calnutility.app.CalnUtilityApp
import com.calnutility.app.core.data.UserSettings
import com.calnutility.app.core.haptics.LocalHapticHelper
import com.calnutility.app.core.haptics.rememberHapticHelper
import com.calnutility.app.core.theme.CalnUtilityTheme
import com.calnutility.app.core.ui.AppIconImage
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

object RecentLinksStore {
    private val json = Json { ignoreUnknownKeys = true }
    private const val FILE_NAME = "recent_links.json"

    fun load(context: Context): List<String> {
        val f = File(context.filesDir, FILE_NAME)
        if (!f.exists()) return emptyList()
        return runCatching { json.decodeFromString<List<String>>(f.readText()) }.getOrDefault(emptyList())
    }

    fun add(context: Context, url: String) {
        val clean = url.trim()
        if (clean.isBlank()) return
        val updated = (listOf(clean) + load(context).filterNot { it == clean }).take(25)
        runCatching { File(context.filesDir, FILE_NAME).writeText(json.encodeToString(updated)) }
    }

    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE_NAME).delete() }
    }
}

class LinkRouterActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val rawUrl = when (intent?.action) {
            Intent.ACTION_SEND -> LinkUrlHelper.extractFirstUrl(intent.getStringExtra(Intent.EXTRA_TEXT))
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        }

        if (rawUrl.isNullOrBlank()) {
            Toast.makeText(this, "No valid web link found in shared content", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        RecentLinksStore.add(this, rawUrl)
        val prefs = (application as CalnUtilityApp).preferences

        setContent {
            val settings by prefs.settingsFlow.collectAsState(initial = UserSettings())
            val haptics = rememberHapticHelper(enabled = settings.hapticFeedback)
            CompositionLocalProvider(LocalHapticHelper provides haptics) {
                CalnUtilityTheme(
                    themeMode = settings.themeMode,
                    accentPalette = settings.accentPalette,
                    dynamicColor = settings.dynamicColor
                ) {
                    LinkRouterSheet(
                        rawUrl = rawUrl,
                        defaultCleanUrl = settings.stripTrackingParamsByDefault,
                        onDismiss = { finish() }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkRouterSheet(
    rawUrl: String,
    defaultCleanUrl: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticHelper.current
    var cleanUrl by remember { mutableStateOf(defaultCleanUrl) }
    val activeUrl = remember(rawUrl, cleanUrl) {
        if (cleanUrl) LinkUrlHelper.cleanTrackingParams(rawUrl) else rawUrl
    }
    LaunchedEffect(activeUrl) {
        RecentLinksStore.add(context, activeUrl)
    }

    val targetApps = remember(activeUrl) {
        LinkUrlHelper.queryAppsForUrl(context, activeUrl)
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Open Link With…",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                FilterChip(
                    selected = cleanUrl,
                    onClick = {
                        haptics.tap()
                        cleanUrl = !cleanUrl
                    },
                    label = { Text("Clean Tracking") }
                )
            }

            val host = remember(activeUrl) {
                runCatching { Uri.parse(activeUrl).host }.getOrNull() ?: "Web Link"
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = host,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = activeUrl,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = {
                        haptics.tap()
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("URL", activeUrl))
                        Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy URL")
                    }
                    IconButton(onClick = {
                        haptics.tap()
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, activeUrl)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Link"))
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Share cleaned link")
                    }
                }
            }

            if (targetApps.isEmpty()) {
                Text(
                    "No compatible apps found for this link.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.height(320.dp)) {
                    items(targetApps, key = { it.packageName }) { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.tap()
                                    LinkUrlHelper.launchInApp(context, activeUrl, app.packageName)
                                    onDismiss()
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIconImage(
                                drawable = app.icon,
                                cacheKey = app.packageName,
                                modifier = Modifier.size(38.dp)
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.label, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    app.packageName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
