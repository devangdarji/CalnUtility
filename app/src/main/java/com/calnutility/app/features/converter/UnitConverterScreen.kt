package com.calnutility.app.features.converter

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.calnutility.app.core.haptics.LocalHapticHelper
import com.calnutility.app.features.calculator.ExpressionEvaluator
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private enum class ConverterCategory(val label: String, val icon: ImageVector) {
    LENGTH("Length", Icons.Default.Height),
    MASS("Mass", Icons.Default.Scale),
    TEMPERATURE("Temperature", Icons.Default.Thermostat),
    AREA("Area", Icons.Default.Compress),
    VOLUME("Volume", Icons.Default.LocalDrink),
    SPEED("Speed", Icons.Default.Speed),
    DATA("Data", Icons.Default.Storage),
    TIME("Time", Icons.Default.AccessTime),
    TIME_ZONES("Time Zones", Icons.Default.Public),
    BMI("BMI", Icons.Default.MonitorWeight)
}

private data class UnitDef(
    val name: String,
    val symbol: String,
    val toBase: (Double) -> Double,
    val fromBase: (Double) -> Double
)

private fun linear(name: String, symbol: String, factorToBase: Double) = UnitDef(
    name = name,
    symbol = symbol,
    toBase = { it * factorToBase },
    fromBase = { it / factorToBase }
)

private val unitCatalog: Map<ConverterCategory, List<UnitDef>> = mapOf(
    ConverterCategory.LENGTH to listOf(
        linear("Meter", "m", 1.0),
        linear("Kilometer", "km", 1000.0),
        linear("Centimeter", "cm", 0.01),
        linear("Millimeter", "mm", 0.001),
        linear("Mile", "mi", 1609.344),
        linear("Yard", "yd", 0.9144),
        linear("Foot", "ft", 0.3048),
        linear("Inch", "in", 0.0254)
    ),
    ConverterCategory.MASS to listOf(
        linear("Kilogram", "kg", 1.0),
        linear("Gram", "g", 0.001),
        linear("Milligram", "mg", 1e-6),
        linear("Metric Ton", "t", 1000.0),
        linear("Pound", "lb", 0.45359237),
        linear("Ounce", "oz", 0.028349523125)
    ),
    ConverterCategory.TEMPERATURE to listOf(
        UnitDef("Celsius", "°C", { it }, { it }),
        UnitDef("Fahrenheit", "°F", { (it - 32.0) * 5.0 / 9.0 }, { it * 9.0 / 5.0 + 32.0 }),
        UnitDef("Kelvin", "K", { it - 273.15 }, { it + 273.15 })
    ),
    ConverterCategory.AREA to listOf(
        linear("Square Meter", "m²", 1.0),
        linear("Square Kilometer", "km²", 1_000_000.0),
        linear("Hectare", "ha", 10_000.0),
        linear("Acre", "ac", 4046.8564224),
        linear("Square Foot", "ft²", 0.09290304)
    ),
    ConverterCategory.VOLUME to listOf(
        linear("Liter", "L", 1.0),
        linear("Milliliter", "mL", 0.001),
        linear("Cubic Meter", "m³", 1000.0),
        linear("US Gallon", "gal", 3.785411784),
        linear("Cup", "cup", 0.2365882365)
    ),
    ConverterCategory.SPEED to listOf(
        linear("Meters/sec", "m/s", 1.0),
        linear("Kilometers/hr", "km/h", 1.0 / 3.6),
        linear("Miles/hr", "mph", 0.44704),
        linear("Knot", "kn", 0.514444)
    ),
    ConverterCategory.DATA to listOf(
        linear("Byte", "B", 1.0),
        linear("Kilobyte", "KB", 1024.0),
        linear("Megabyte", "MB", 1024.0 * 1024.0),
        linear("Gigabyte", "GB", 1024.0 * 1024.0 * 1024.0),
        linear("Terabyte", "TB", 1024.0 * 1024.0 * 1024.0 * 1024.0)
    ),
    ConverterCategory.TIME to listOf(
        linear("Second", "s", 1.0),
        linear("Minute", "min", 60.0),
        linear("Hour", "h", 3600.0),
        linear("Day", "d", 86400.0),
        linear("Week", "wk", 604800.0)
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnitConverterScreen(onOpenDrawer: () -> Unit) {
    val haptics = LocalHapticHelper.current
    var selectedCategory by remember { mutableStateOf(ConverterCategory.LENGTH) }
    var showCategorySheet by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Converter", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = {
                        haptics.tap()
                        onOpenDrawer()
                    }) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu")
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = {
                            haptics.tap()
                            showCategorySheet = true
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(selectedCategory.icon, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(selectedCategory.label, maxLines = 1)
                        Spacer(Modifier.width(2.dp))
                        Icon(Icons.Default.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Single-view Category Selector Banner (opens all 10 tools in one grid!)
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptics.tap()
                        showCategorySheet = true
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Apps,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Category", style = MaterialTheme.typography.labelMedium)
                            Text(
                                selectedCategory.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Text(
                        "View All (${ConverterCategory.entries.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            when (selectedCategory) {
                ConverterCategory.TIME_ZONES -> TimeZoneConverterContent()
                ConverterCategory.BMI -> BmiConverterContent()
                else -> StandardUnitConverterContent(selectedCategory)
            }
        }
    }

    if (showCategorySheet) {
        ModalBottomSheet(onDismissRequest = { showCategorySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    "All Converters & Tools",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                )
                Spacer(Modifier.height(6.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.height(380.dp)
                ) {
                    items(ConverterCategory.entries) { cat ->
                        val isSelected = cat == selectedCategory
                        val bg = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                        val fg = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(bg)
                                .clickable {
                                    haptics.tap()
                                    selectedCategory = cat
                                    showCategorySheet = false
                                }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(cat.icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = cat.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = fg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun StandardUnitConverterContent(category: ConverterCategory) {
    val haptics = LocalHapticHelper.current
    val units = remember(category) { unitCatalog[category].orEmpty() }
    var fromIndex by remember(category) { mutableIntStateOf(0) }
    var toIndex by remember(category) { mutableIntStateOf(if (units.size > 1) 1 else 0) }
    var inputText by remember { mutableStateOf("1") }

    val fromUnit = units.getOrElse(fromIndex) { units.first() }
    val toUnit = units.getOrElse(toIndex) { units.first() }

    val convertedText = remember(inputText, fromUnit, toUnit) {
        val value = inputText.toDoubleOrNull() ?: return@remember "—"
        val base = fromUnit.toBase(value)
        val out = toUnit.fromBase(base)
        ExpressionEvaluator.formatResult(out)
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            UnitSelector(
                label = "From",
                units = units,
                selectedIndex = fromIndex,
                onSelect = {
                    haptics.tap()
                    fromIndex = it
                }
            )
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                label = { Text("Value (${fromUnit.symbol})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center
    ) {
        FilledTonalButton(onClick = {
            haptics.tap()
            val tmp = fromIndex
            fromIndex = toIndex
            toIndex = tmp
        }) {
            Icon(Icons.Default.SwapVert, contentDescription = "Swap units")
            Spacer(Modifier.width(6.dp))
            Text("Swap")
        }
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            UnitSelector(
                label = "To",
                units = units,
                selectedIndex = toIndex,
                onSelect = {
                    haptics.tap()
                    toIndex = it
                }
            )
            Text(
                text = "$convertedText ${toUnit.symbol}",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnitSelector(
    label: String,
    units: List<UnitDef>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = units.getOrElse(selectedIndex) { units.first() }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded }
    ) {
        OutlinedTextField(
            value = "${selected.name} (${selected.symbol})",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            units.forEachIndexed { idx, unit ->
                DropdownMenuItem(
                    text = { Text("${unit.name} (${unit.symbol})") },
                    onClick = {
                        onSelect(idx)
                        expanded = false
                    }
                )
            }
        }
    }
}

private data class WorldZoneItem(val city: String, val zoneId: String)

private val worldZones = listOf(
    WorldZoneItem("Local (${ZoneId.systemDefault().id})", ZoneId.systemDefault().id),
    WorldZoneItem("Mumbai / New Delhi (IST)", "Asia/Kolkata"),
    WorldZoneItem("UTC", "UTC"),
    WorldZoneItem("London (GMT/BST)", "Europe/London"),
    WorldZoneItem("New York (EST/EDT)", "America/New_York"),
    WorldZoneItem("San Francisco (PST/PDT)", "America/Los_Angeles"),
    WorldZoneItem("Dubai (GST)", "Asia/Dubai"),
    WorldZoneItem("Singapore (SGT)", "Asia/Singapore"),
    WorldZoneItem("Tokyo (JST)", "Asia/Tokyo"),
    WorldZoneItem("Sydney (AEST/AEDT)", "Australia/Sydney"),
    WorldZoneItem("Berlin (CET/CEST)", "Europe/Berlin")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeZoneConverterContent() {
    val haptics = LocalHapticHelper.current
    var fromZoneIdx by remember { mutableIntStateOf(1) } // IST
    var toZoneIdx by remember { mutableIntStateOf(4) } // New York
    var offsetMinutes by remember { mutableFloatStateOf(0f) }

    val baseInstant = remember(offsetMinutes) {
        Instant.now().plusSeconds((offsetMinutes.roundToInt() * 60).toLong())
    }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("hh:mm a") }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEE, dd MMM") }

    val fromZone = worldZones[fromZoneIdx]
    val toZone = worldZones[toZoneIdx]
    val fromZdt = ZonedDateTime.ofInstant(baseInstant, ZoneId.of(fromZone.zoneId))
    val toZdt = ZonedDateTime.ofInstant(baseInstant, ZoneId.of(toZone.zoneId))
    val diffHours = (toZdt.offset.totalSeconds - fromZdt.offset.totalSeconds) / 3600.0

    // Direct From -> To comparison card
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ZonePickerDropdown("From Zone", fromZoneIdx) {
                haptics.tap()
                fromZoneIdx = it
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        fromZdt.format(timeFormatter),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(fromZdt.format(dateFormatter), style = MaterialTheme.typography.bodyMedium)
                }
                IconButton(onClick = {
                    haptics.tap()
                    val tmp = fromZoneIdx
                    fromZoneIdx = toZoneIdx
                    toZoneIdx = tmp
                }) {
                    Icon(Icons.Default.SwapVert, contentDescription = "Swap zones")
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        toZdt.format(timeFormatter),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(toZdt.format(dateFormatter), style = MaterialTheme.typography.bodyMedium)
                }
            }
            ZonePickerDropdown("To Zone", toZoneIdx) {
                haptics.tap()
                toZoneIdx = it
            }
            val sign = if (diffHours >= 0) "+" else ""
            Text(
                "Difference: $sign${ExpressionEvaluator.formatResult(diffHours)} hours",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val hrs = offsetMinutes.roundToInt() / 60
                val mins = kotlin.math.abs(offsetMinutes.roundToInt() % 60)
                val sign = if (offsetMinutes >= 0) "+" else "-"
                Text(
                    text = if (offsetMinutes == 0f) "Reference: Now" else "Shifted: $sign${kotlin.math.abs(hrs)}h ${mins}m",
                    style = MaterialTheme.typography.titleMedium
                )
                IconButton(onClick = {
                    haptics.tap()
                    offsetMinutes = 0f
                }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reset to now")
                }
            }
            Slider(
                value = offsetMinutes,
                onValueChange = { offsetMinutes = ((it / 30f).roundToInt() * 30).toFloat() },
                valueRange = -720f..720f
            )
        }
    }

    Text("All World Clocks", style = MaterialTheme.typography.titleMedium)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        worldZones.forEach { wz ->
            val zdt = ZonedDateTime.ofInstant(baseInstant, ZoneId.of(wz.zoneId))
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(wz.city, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${zdt.format(dateFormatter)} • UTC${zdt.offset}",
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ZonePickerDropdown(
    label: String,
    selectedIdx: Int,
    onSelect: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded }
    ) {
        OutlinedTextField(
            value = worldZones[selectedIdx].city,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            worldZones.forEachIndexed { idx, wz ->
                DropdownMenuItem(
                    text = { Text(wz.city) },
                    onClick = {
                        onSelect(idx)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun BmiConverterContent() {
    val haptics = LocalHapticHelper.current
    var metric by remember { mutableStateOf(true) }
    var heightText by remember { mutableStateOf("") }
    var weightText by remember { mutableStateOf("") }
    var feetText by remember { mutableStateOf("") }
    var inchesText by remember { mutableStateOf("") }

    val heightMeters = remember(metric, heightText, feetText, inchesText) {
        if (metric) {
            (heightText.toDoubleOrNull() ?: 0.0) / 100.0
        } else {
            val ft = feetText.toDoubleOrNull() ?: 0.0
            val inch = inchesText.toDoubleOrNull() ?: 0.0
            ((ft * 12.0) + inch) * 0.0254
        }
    }

    val weightKg = remember(metric, weightText) {
        val w = weightText.toDoubleOrNull() ?: 0.0
        if (metric) w else w * 0.45359237
    }

    val bmi = if (heightMeters > 0.2 && weightKg > 1.0) weightKg / (heightMeters * heightMeters) else null

    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = metric,
            onClick = {
                haptics.tap()
                metric = true
            },
            shape = SegmentedButtonDefaults.itemShape(0, 2)
        ) { Text("Metric (cm / kg)") }
        SegmentedButton(
            selected = !metric,
            onClick = {
                haptics.tap()
                metric = false
            },
            shape = SegmentedButtonDefaults.itemShape(1, 2)
        ) { Text("Imperial (ft+in / lb)") }
    }

    if (metric) {
        OutlinedTextField(
            value = heightText,
            onValueChange = { heightText = it },
            label = { Text("Height (cm)") },
            placeholder = { Text("e.g. 172") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = feetText,
                onValueChange = { feetText = it },
                label = { Text("Feet") },
                placeholder = { Text("5") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = inchesText,
                onValueChange = { inchesText = it },
                label = { Text("Inches") },
                placeholder = { Text("7") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
    }

    OutlinedTextField(
        value = weightText,
        onValueChange = { weightText = it },
        label = { Text(if (metric) "Weight (kg)" else "Weight (lb)") },
        placeholder = { Text(if (metric) "e.g. 68" else "e.g. 150") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    if (bmi != null) {
        val (category, color) = when {
            bmi < 18.5 -> "Underweight" to Color(0xFF0288D1)
            bmi < 25.0 -> "Normal (Healthy)" to Color(0xFF2E7D32)
            bmi < 30.0 -> "Overweight" to Color(0xFFF57C00)
            else -> "Obese" to Color(0xFFC62828)
        }
        val minHealthy = 18.5 * heightMeters * heightMeters
        val maxHealthy = 24.9 * heightMeters * heightMeters
        val progress = ((bmi - 12.0) / 28.0).toFloat().coerceIn(0f, 1f)

        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Your BMI", style = MaterialTheme.typography.labelMedium)
                Text(
                    String.format(Locale.US, "%.1f", bmi),
                    style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.Bold,
                    color = color
                )
                Text(category, style = MaterialTheme.typography.titleLarge, color = color)
                LinearProgressIndicator(
                    progress = { progress },
                    color = color,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = if (metric) {
                        String.format(
                            Locale.US,
                            "Healthy weight for your height: %.1f – %.1f kg",
                            minHealthy,
                            maxHealthy
                        )
                    } else {
                        String.format(
                            Locale.US,
                            "Healthy weight for your height: %.1f – %.1f lb",
                            minHealthy / 0.45359237,
                            maxHealthy / 0.45359237
                        )
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
