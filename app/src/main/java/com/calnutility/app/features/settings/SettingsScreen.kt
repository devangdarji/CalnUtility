package com.calnutility.app.features.settings

import android.os.Build
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.calnutility.app.core.data.CalcButtonShape
import com.calnutility.app.core.data.UserSettings
import com.calnutility.app.core.haptics.LocalHapticHelper
import com.calnutility.app.core.theme.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onHapticChange: (Boolean) -> Unit,
    onSoundChange: (Boolean) -> Unit,
    onButtonShapeChange: (CalcButtonShape) -> Unit,
    onStripTrackingChange: (Boolean) -> Unit,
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
            Text("Appearance", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)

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
                        Text(mode.name.lowercase().replaceFirstChar { it.uppercase() })
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SettingsToggleRow(
                    title = "Material You (Dynamic Color)",
                    subtitle = "Match app colors to your device wallpaper",
                    checked = settings.dynamicColor,
                    onCheckedChange = onDynamicColorChange
                )
            }

            Text("Calculator Button Shape", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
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

            Text("Feedback & Behavior", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)

            SettingsToggleRow(
                title = "Haptic Feedback",
                subtitle = "Tactile vibration across calculator, compass, leveler, and buttons",
                checked = settings.hapticFeedback,
                onCheckedChange = onHapticChange
            )

            SettingsToggleRow(
                title = "Alignment Tick Sound",
                subtitle = "Play a crisp mechanical click when compass or leveler aligns",
                checked = settings.soundFeedback,
                onCheckedChange = onSoundChange
            )

            SettingsToggleRow(
                title = "Clean Tracking Links by Default",
                subtitle = "Strip utm_*, fbclid, igshid, and si params in Open Link With",
                checked = settings.stripTrackingParamsByDefault,
                onCheckedChange = onStripTrackingChange
            )

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "CalnUtility v1.1.0",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "All-in-one Android utility suite: Calculator, Converter (Units, Timezone, BMI), Date & Age, Compass & Bubble Leveler, Calendar n Events, Open Link With, Privacy & App Inspector, and Screen Time Tracker.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "Inspired by open-source projects Unitto & MBCompass (GPL-3.0).",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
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
