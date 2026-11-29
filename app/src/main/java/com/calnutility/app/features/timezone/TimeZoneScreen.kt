package com.calnutility.app.features.timezone

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private data class WorldZone(
    val city: String,
    val zoneId: String
)

private val defaultWorldZones = listOf(
    WorldZone("Local Time", ZoneId.systemDefault().id),
    WorldZone("Mumbai / New Delhi (IST)", "Asia/Kolkata"),
    WorldZone("UTC", "UTC"),
    WorldZone("London (GMT/BST)", "Europe/London"),
    WorldZone("New York (EST/EDT)", "America/New_York"),
    WorldZone("San Francisco (PST/PDT)", "America/Los_Angeles"),
    WorldZone("Dubai (GST)", "Asia/Dubai"),
    WorldZone("Singapore (SGT)", "Asia/Singapore"),
    WorldZone("Tokyo (JST)", "Asia/Tokyo"),
    WorldZone("Sydney (AEST/AEDT)", "Australia/Sydney"),
    WorldZone("Berlin (CET/CEST)", "Europe/Berlin")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeZoneScreen(onOpenDrawer: () -> Unit) {
    var search by remember { mutableStateOf("") }
    var offsetHours by remember { mutableFloatStateOf(0f) }

    val baseInstant = remember(offsetHours) {
        Instant.now().plusSeconds((offsetHours * 3600f).roundToInt().toLong())
    }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("hh:mm a") }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEE, dd MMM") }

    val filteredZones = remember(search) {
        if (search.isBlank()) defaultWorldZones
        else defaultWorldZones.filter {
            it.city.contains(search, ignoreCase = true) ||
                it.zoneId.contains(search, ignoreCase = true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Time Zones") },
                navigationIcon = {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu")
                    }
                },
                actions = {
                    IconButton(onClick = { offsetHours = 0f }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reset to now")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search city or zone") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                )
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    val sign = if (offsetHours >= 0) "+" else ""
                    Text(
                        text = if (offsetHours == 0f) "Showing: Current Time" else "Time Shift: $sign${offsetHours.roundToInt()} hours",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Slider(
                        value = offsetHours,
                        onValueChange = { offsetHours = it.roundToInt().toFloat() },
                        valueRange = -12f..12f,
                        steps = 23
                    )
                }
            }

            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filteredZones) { wz ->
                    val zdt = ZonedDateTime.ofInstant(baseInstant, ZoneId.of(wz.zoneId))
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(wz.city, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${zdt.format(dateFormatter)} • ${zdt.offset}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                zdt.format(timeFormatter),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
