package com.calnutility.app.features.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.calnutility.app.BuildConfig
import com.calnutility.app.CalnUtilityApp
import com.calnutility.app.core.data.BackupManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.calnutility.app.core.data.CalcButtonShape
import com.calnutility.app.core.data.UserSettings
import com.calnutility.app.core.haptics.LocalHapticHelper
import com.calnutility.app.core.theme.AccentPalette
import com.calnutility.app.core.theme.ThemeMode
import com.calnutility.app.features.screentime.ScreenTimeRepository
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAccentPaletteChange: (AccentPalette) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onHapticChange: (Boolean) -> Unit,
    onSoundChange: (Boolean) -> Unit,
    onKeepScreenOnSensorsChange: (Boolean) -> Unit,
    onRememberRingChange: (Boolean) -> Unit,
    onButtonShapeChange: (CalcButtonShape) -> Unit,
    onStripTrackingChange: (Boolean) -> Unit,
    onDailyScreenTimeLimitChange: (Int) -> Unit,
    onOpenDrawer: () -> Unit
) {
    val haptics = LocalHapticHelper.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = {
                        haptics.tap()
                        onOpenDrawer()
                    }) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Theme & Colors", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { idx, mode ->
                    SegmentedButton(
                        selected = settings.themeMode == mode,
                        onClick = {
                            haptics.tap()
                            onThemeModeChange(mode)
                        },
                        shape = SegmentedButtonDefaults.itemShape(idx, ThemeMode.entries.size)
                    ) {
                        Text(mode.label, maxLines = 1, softWrap = false)
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SettingsToggleRow(
                    title = "Material You (Dynamic Color)",
                    subtitle = "Use wallpaper colors instead of custom accent palette",
                    checked = settings.dynamicColor,
                    onCheckedChange = {
                        haptics.tap()
                        onDynamicColorChange(it)
                    }
                )
            }

            Text("App Color Palette", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AccentPalette.entries.forEach { palette ->
                    val selected = settings.accentPalette == palette
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            haptics.tap()
                            if (settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                onDynamicColorChange(false)
                            }
                            onAccentPaletteChange(palette)
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(palette.swatch)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(Modifier.size(4.dp))
                        Text(palette.label, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Text("Calculator Keypad Shape", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CalcButtonShape.entries.forEach { shape ->
                    FilterChip(
                        selected = settings.calcButtonShape == shape,
                        onClick = {
                            haptics.tap()
                            onButtonShapeChange(shape)
                        },
                        label = { Text(shape.label) }
                    )
                }
            }

            Text("Feedback & Sensors", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)

            SettingsToggleRow(
                title = "Haptic Feedback",
                subtitle = "Tactile vibration across calculator, compass, leveler, and buttons",
                checked = settings.hapticFeedback,
                onCheckedChange = onHapticChange
            )

            SettingsToggleRow(
                title = "Alignment Click Sound",
                subtitle = "Play crisp mechanical click when compass or leveler aligns",
                checked = settings.soundFeedback,
                onCheckedChange = {
                    haptics.tap()
                    onSoundChange(it)
                }
            )

            SettingsToggleRow(
                title = "Keep Screen On (Compass & Level)",
                subtitle = "Prevent screen sleep while aligning or leveling",
                checked = settings.keepScreenOnSensors,
                onCheckedChange = {
                    haptics.tap()
                    onKeepScreenOnSensorsChange(it)
                }
            )

            Text("Calendar & Link Utilities", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)

            SettingsToggleRow(
                title = "Remember Ring Alert by Default",
                subtitle = "Play notification ringtone + banner for new Calendar Remember alerts",
                checked = settings.rememberRingEnabled,
                onCheckedChange = {
                    haptics.tap()
                    onRememberRingChange(it)
                }
            )

            SettingsToggleRow(
                title = "Clean Tracking Links by Default",
                subtitle = "Strip utm_*, fbclid, igshid, and si params in Open Link With",
                checked = settings.stripTrackingParamsByDefault,
                onCheckedChange = {
                    haptics.tap()
                    onStripTrackingChange(it)
                }
            )

            Text("Daily Screen Time Goal", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(120, 180, 240, 300, 360).forEach { mins ->
                    FilterChip(
                        selected = settings.dailyScreenTimeLimitMinutes == mins,
                        onClick = {
                            haptics.tap()
                            onDailyScreenTimeLimitChange(mins)
                        },
                        label = { Text(ScreenTimeRepository.formatMinutes(mins)) }
                    )
                }
            }

            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            var showExportDialog by remember { mutableStateOf(false) }
            var exportedJson by remember { mutableStateOf("") }
            var showImportDialog by remember { mutableStateOf(false) }
            var importInput by remember { mutableStateOf("") }

            val saveBackupLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                if (uri != null) {
                    val ok = runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { os ->
                            os.write(exportedJson.toByteArray(Charsets.UTF_8))
                        }
                    }.isSuccess
                    Toast.makeText(
                        context,
                        if (ok) "Backup file saved" else "Could not write backup file",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            val openBackupLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    scope.launch {
                        BackupManager.readBackupFileSafely(context, uri)
                            .onSuccess { text ->
                                importInput = text
                            }
                            .onFailure { err ->
                                Toast.makeText(
                                    context,
                                    err.message ?: "Unsupported or unreadable backup file",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                    }
                }
            }

            Text("Backup & Restore (Settings & Notes)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        haptics.tap()
                        exportedJson = BackupManager.exportJson(context, settings)
                        showExportDialog = true
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        haptics.tap()
                        importInput = ""
                        showImportDialog = true
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import", maxLines = 1)
                }
            }

            if (showExportDialog) {
                AlertDialog(
                    onDismissRequest = { showExportDialog = false },
                    title = { Text("Export Settings & Notes") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Copy, share, or save this simple JSON text backup:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = exportedJson,
                                onValueChange = {},
                                readOnly = true,
                                maxLines = 8,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        haptics.tap()
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("CalnUtility Backup", exportedJson))
                                        Toast.makeText(context, "Backup copied to clipboard", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy")
                                }
                                OutlinedButton(
                                    onClick = {
                                        haptics.tap()
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "CalnUtility Backup")
                                            putExtra(Intent.EXTRA_TEXT, exportedJson)
                                        }
                                        context.startActivity(Intent.createChooser(share, "Export Backup"))
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Share")
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            haptics.tap()
                            val stamp = LocalDate.now().format(DateTimeFormatter.ofPattern("dd-MM-yyyy"))
                            saveBackupLauncher.launch("calnutility-backup-$stamp.json")
                        }) {
                            Text("Save File")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showExportDialog = false }) { Text("Close") }
                    }
                )
            }

            if (showImportDialog) {
                AlertDialog(
                    onDismissRequest = { showImportDialog = false },
                    title = { Text("Import Settings & Notes") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Paste exported JSON backup text below or load a .json file:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = importInput,
                                onValueChange = { importInput = it },
                                placeholder = { Text("Paste backup text here…") },
                                minLines = 5,
                                maxLines = 8,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedButton(
                                onClick = {
                                    haptics.tap()
                                    openBackupLauncher.launch(arrayOf("application/json", "text/plain"))
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Choose .json / .txt Backup File")
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            enabled = importInput.isNotBlank(),
                            onClick = {
                                haptics.heavyTick()
                                scope.launch {
                                    val prefs = (context.applicationContext as CalnUtilityApp).preferences
                                    val res = BackupManager.importJson(context, importInput, prefs)
                                    Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                                    if (res.success) showImportDialog = false
                                }
                            }
                        ) {
                            Text("Import")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
                    }
                )
            }

            Text("About App", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Surface(
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable {
                        haptics.tap()
                        val intent = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://github.com/devangdarji/CalnUtility")
                        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                        runCatching { context.startActivity(intent) }
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f)
                                )
                            )
                        )
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Code,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "CalnUtility",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                        .padding(horizontal = 10.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Text(
                                text = "Open-Source App • Find on GitHub",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            LightweightEmojiFooter()
        }
    }
}

@Composable
private fun LightweightEmojiFooter() {
    val lifecycleOwner = LocalLifecycleOwner.current
    val sets = remember {
        listOf(
            listOf("😍", "🔥", "🥳"),
            listOf("😎", "🤩", "💯"),
            listOf("😂", "🤯", "👏"),
            listOf("🙌", "🫶", "💖"),
            listOf("🥹", "🫡", "✨"),
            listOf("🧮", "🧭", "⚡"),
            listOf("🔒", "⏱️", "🔗"),
            listOf("🚀", "🪄", "💫"),
            listOf("🌟", "🎉", "🌈"),
            listOf("🛠️", "📱", "☕"),
            listOf("🎧", "💡", "💎"),
            listOf("🏆", "🥂", "👍"),
            listOf("🔮", "🧠", "⚙️"),
            listOf("✌️", "🤙", "🤝")
        )
    }
    var setIdx by remember { mutableIntStateOf(0) }
    var visibleCount by remember { mutableIntStateOf(0) }

    // Runs only while Settings is active in foreground; pauses at zero CPU in background
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                for (count in 1..3) {
                    visibleCount = count
                    delay(380)
                }
                delay(620)
                visibleCount = 0
                delay(260)
                setIdx = (setIdx + 1) % sets.size
            }
        }
    }

    val currentText = sets[setIdx].take(visibleCount).joinToString("  ")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f))
                .padding(horizontal = 20.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = currentText.ifEmpty { " " },
                fontSize = 23.sp
            )
        }
        Text(
            text = "Built with ❤️ by Dev",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
