package com.calnutility.app.features.converter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.LocalDrink
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Scale
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.TireRepair
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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

private enum class ConverterCategory(val label: String, val subtitle: String, val icon: ImageVector) {
    LENGTH("Length", "m, km, mi, ft, in", Icons.Default.Height),
    MASS("Mass", "kg, g, lb, oz, t", Icons.Default.Scale),
    TEMPERATURE("Temperature", "°C, °F, K, °R", Icons.Default.Thermostat),
    AREA("Area", "m², ha, acre, ft²", Icons.Default.Compress),
    VOLUME("Volume", "L, mL, gal, cup", Icons.Default.LocalDrink),
    SPEED("Speed", "km/h, mph, kn, Mach", Icons.Default.Speed),
    DATA("Data", "B, KB, MB, GB, TiB", Icons.Default.Storage),
    TIME("Time", "s, min, h, d, wk, yr", Icons.Default.AccessTime),
    ANGLE("Angle", "deg, rad, grad, turn", Icons.Default.Explore),
    ENERGY("Energy", "J, kcal, Wh, kWh, eV", Icons.Default.Bolt),
    PRESSURE("Pressure", "Pa, bar, psi, atm", Icons.Default.TireRepair),
    POWER("Power", "W, kW, MW, hp", Icons.Default.ElectricBolt),
    FUEL("Fuel", "km/L, L/100km, MPG", Icons.Default.LocalGasStation),
    NUMBER_BASE("Number Base", "Dec, Bin, Oct, Hex", Icons.Default.Code),
    TIME_ZONES("Time Zones", "World Clocks & Diff", Icons.Default.Public),
    BMI("BMI", "Body Mass Index", Icons.Default.MonitorWeight)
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
        linear("Micrometer", "µm", 1e-6),
        linear("Mile", "mi", 1609.344),
        linear("Yard", "yd", 0.9144),
        linear("Foot", "ft", 0.3048),
        linear("Inch", "in", 0.0254),
        linear("Nautical Mile", "nmi", 1852.0)
    ),
    ConverterCategory.MASS to listOf(
        linear("Kilogram", "kg", 1.0),
        linear("Gram", "g", 0.001),
        linear("Milligram", "mg", 1e-6),
        linear("Metric Ton", "t", 1000.0),
        linear("Quintal", "q", 100.0),
        linear("Pound", "lb", 0.45359237),
        linear("Ounce", "oz", 0.028349523125),
        linear("Stone", "st", 6.35029318)
    ),
    ConverterCategory.TEMPERATURE to listOf(
        UnitDef("Celsius", "°C", { it }, { it }),
        UnitDef("Fahrenheit", "°F", { (it - 32.0) * 5.0 / 9.0 }, { it * 9.0 / 5.0 + 32.0 }),
        UnitDef("Kelvin", "K", { it - 273.15 }, { it + 273.15 }),
        UnitDef("Rankine", "°R", { (it - 491.67) * 5.0 / 9.0 }, { (it + 273.15) * 9.0 / 5.0 })
    ),
    ConverterCategory.AREA to listOf(
        linear("Square Meter", "m²", 1.0),
        linear("Square Kilometer", "km²", 1_000_000.0),
        linear("Square Centimeter", "cm²", 0.0001),
        linear("Hectare", "ha", 10_000.0),
        linear("Acre", "ac", 4046.8564224),
        linear("Square Foot", "ft²", 0.09290304),
        linear("Square Yard", "yd²", 0.83612736),
        linear("Square Mile", "mi²", 2_589_988.110336)
    ),
    ConverterCategory.VOLUME to listOf(
        linear("Liter", "L", 1.0),
        linear("Milliliter", "mL", 0.001),
        linear("Cubic Meter", "m³", 1000.0),
        linear("Teaspoon (US)", "tsp", 0.00492892159),
        linear("Tablespoon (US)", "tbsp", 0.01478676478),
        linear("Fluid Ounce (US)", "fl oz", 0.02957352956),
        linear("Cup (US)", "cup", 0.2365882365),
        linear("Pint (US)", "pt", 0.473176473),
        linear("Quart (US)", "qt", 0.946352946),
        linear("US Gallon", "gal", 3.785411784)
    ),
    ConverterCategory.SPEED to listOf(
        linear("Meters/sec", "m/s", 1.0),
        linear("Kilometers/hr", "km/h", 1.0 / 3.6),
        linear("Miles/hr", "mph", 0.44704),
        linear("Knot", "kn", 0.514444),
        linear("Feet/sec", "ft/s", 0.3048),
        linear("Mach (sea level)", "Ma", 340.29)
    ),
    ConverterCategory.DATA to listOf(
        linear("Bit", "b", 0.125),
        linear("Byte", "B", 1.0),
        linear("Kilobyte (SI)", "KB", 1_000.0),
        linear("Megabyte (SI)", "MB", 1_000_000.0),
        linear("Gigabyte (SI)", "GB", 1_000_000_000.0),
        linear("Terabyte (SI)", "TB", 1_000_000_000_000.0),
        linear("Kibibyte", "KiB", 1024.0),
        linear("Mebibyte", "MiB", 1024.0 * 1024.0),
        linear("Gibibyte", "GiB", 1024.0 * 1024.0 * 1024.0),
        linear("Tebibyte", "TiB", 1024.0 * 1024.0 * 1024.0 * 1024.0)
    ),
    ConverterCategory.TIME to listOf(
        linear("Millisecond", "ms", 0.001),
        linear("Second", "s", 1.0),
        linear("Minute", "min", 60.0),
        linear("Hour", "h", 3600.0),
        linear("Day", "d", 86400.0),
        linear("Week", "wk", 604800.0),
        linear("Month (avg)", "mo", 2_629_746.0),
        linear("Year (365d)", "yr", 31_536_000.0)
    ),
    ConverterCategory.ANGLE to listOf(
        linear("Degree", "°", 1.0),
        linear("Radian", "rad", 180.0 / Math.PI),
        linear("Gradian", "grad", 0.9),
        linear("Arcminute", "′", 1.0 / 60.0),
        linear("Arcsecond", "″", 1.0 / 3600.0),
        linear("Turn / Revolution", "rev", 360.0)
    ),
    ConverterCategory.ENERGY to listOf(
        linear("Joule", "J", 1.0),
        linear("Kilojoule", "kJ", 1000.0),
        linear("Calorie", "cal", 4.184),
        linear("Kilocalorie", "kcal", 4184.0),
        linear("Watt-hour", "Wh", 3600.0),
        linear("Kilowatt-hour", "kWh", 3_600_000.0),
        linear("BTU", "BTU", 1055.05585),
        linear("Electronvolt", "eV", 1.602176634e-19)
    ),
    ConverterCategory.PRESSURE to listOf(
        linear("Pascal", "Pa", 1.0),
        linear("Kilopascal", "kPa", 1000.0),
        linear("Megapascal", "MPa", 1_000_000.0),
        linear("Bar", "bar", 100_000.0),
        linear("Millibar / hPa", "mbar", 100.0),
        linear("PSI", "psi", 6894.757293),
        linear("Atmosphere", "atm", 101_325.0),
        linear("mmHg / Torr", "mmHg", 133.322387)
    ),
    ConverterCategory.POWER to listOf(
        linear("Watt", "W", 1.0),
        linear("Kilowatt", "kW", 1000.0),
        linear("Megawatt", "MW", 1_000_000.0),
        linear("Horsepower (mech)", "hp", 745.699872),
        linear("BTU / hour", "BTU/h", 0.29307107)
    ),
    ConverterCategory.FUEL to listOf(
        UnitDef("Kilometers / Liter", "km/L", { it }, { it }),
        UnitDef("Liters / 100 km", "L/100km", { if (it > 0) 100.0 / it else 0.0 }, { if (it > 0) 100.0 / it else 0.0 }),
        linear("MPG (US)", "mpg US", 0.425143707),
        linear("MPG (UK)", "mpg UK", 0.35400619)
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnitConverterScreen(onOpenDrawer: () -> Unit) {
    val haptics = LocalHapticHelper.current
    var activeCategory by rememberSaveable { mutableStateOf<ConverterCategory?>(null) }
    val gridState = rememberLazyGridState()
    val detailScrollState = rememberScrollState()

    BackHandler(enabled = activeCategory != null) {
        haptics.tap()
        activeCategory = null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = activeCategory?.label ?: "Converter",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    if (activeCategory != null) {
                        IconButton(onClick = {
                            haptics.tap()
                            activeCategory = null
                        }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "All categories")
                        }
                    } else {
                        IconButton(onClick = {
                            haptics.tap()
                            onOpenDrawer()
                        }) {
                            Icon(Icons.Default.Menu, contentDescription = "Menu")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val cat = activeCategory
        if (cat == null) {
            // First Screen: Clean Category Grid (no duplicate header selector!)
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                items(ConverterCategory.entries) { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable {
                                haptics.tap()
                                activeCategory = item
                            }
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(detailScrollState)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (cat) {
                    ConverterCategory.NUMBER_BASE -> NumberBaseConverterContent()
                    ConverterCategory.TIME_ZONES -> TimeZoneConverterContent()
                    ConverterCategory.BMI -> BmiConverterContent()
                    else -> MultiOutputUnitConverterContent(cat)
                }
            }
        }
    }
}

@Composable
private fun MultiOutputUnitConverterContent(category: ConverterCategory) {
    val context = LocalContext.current
    val haptics = LocalHapticHelper.current
    val units = remember(category) { unitCatalog[category].orEmpty() }
    var fromIndex by rememberSaveable(category) { mutableIntStateOf(0) }
    var inputText by rememberSaveable(category) { mutableStateOf("1") }

    val fromUnit = units.getOrElse(fromIndex) { units.first() }
    val inputValue = inputText.toDoubleOrNull()
    val baseValue = remember(inputValue, fromUnit) {
        inputValue?.let { fromUnit.toBase(it) }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            UnitSelector(
                label = "Input Unit",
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
                label = { Text("Enter value (${fromUnit.symbol})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    Text(
        "All Converted Outputs (tap to copy)",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        units.forEachIndexed { idx, target ->
            val converted = if (baseValue != null) {
                ExpressionEvaluator.formatConverterResult(target.fromBase(baseValue))
            } else "—"
            val isSame = idx == fromIndex

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isSame) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (converted != "—") {
                            haptics.tap()
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText(target.name, converted))
                            Toast.makeText(context, "Copied $converted ${target.symbol}", Toast.LENGTH_SHORT).show()
                        }
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp)
                    ) {
                        Text(
                            text = target.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = target.symbol,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = "$converted ${target.symbol}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun NumberBaseConverterContent() {
    val context = LocalContext.current
    val haptics = LocalHapticHelper.current
    val bases = listOf(
        Triple("DEC", "Decimal (10)", 10),
        Triple("BIN", "Binary (2)", 2),
        Triple("OCT", "Octal (8)", 8),
        Triple("HEX", "Hexadecimal (16)", 16)
    )
    var selectedBaseIdx by rememberSaveable { mutableIntStateOf(0) }
    var inputText by rememberSaveable { mutableStateOf("255") }

    val radix = bases[selectedBaseIdx].third
    val parsedLong = remember(inputText, radix) {
        inputText.trim().takeIf { it.isNotEmpty() }?.let { runCatching { it.toLong(radix) }.getOrNull() }
    }

    // Equal-width pill row for DEC / BIN / OCT / HEX
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        bases.forEachIndexed { idx, (shortLabel, _, _) ->
            val selected = selectedBaseIdx == idx
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    .clickable {
                        haptics.tap()
                        selectedBaseIdx = idx
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = shortLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }

    OutlinedTextField(
        value = inputText,
        onValueChange = { inputText = it.uppercase() },
        label = { Text("Enter ${bases[selectedBaseIdx].second}") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        bases.forEach { (_, fullLabel, targetRadix) ->
            val out = parsedLong?.toString(targetRadix)?.uppercase() ?: "Invalid"
            Card(
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (parsedLong != null) {
                            haptics.tap()
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText(fullLabel, out))
                            Toast.makeText(context, "Copied $out", Toast.LENGTH_SHORT).show()
                        }
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        fullLabel,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        modifier = Modifier.padding(end = 10.dp)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            out,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(18.dp))
                    }
                }
            }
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
    var fromZoneIdx by rememberSaveable { mutableIntStateOf(1) }
    var toZoneIdx by rememberSaveable { mutableIntStateOf(4) }
    var offsetMinutes by rememberSaveable { mutableFloatStateOf(0f) }

    val baseInstant = remember(offsetMinutes) {
        Instant.now().plusSeconds((offsetMinutes.roundToInt() * 60).toLong())
    }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("hh:mm a") }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEE, dd-MM-yyyy") }

    val fromZone = worldZones[fromZoneIdx]
    val toZone = worldZones[toZoneIdx]
    val fromZdt = ZonedDateTime.ofInstant(baseInstant, ZoneId.of(fromZone.zoneId))
    val toZdt = ZonedDateTime.ofInstant(baseInstant, ZoneId.of(toZone.zoneId))
    val diffHours = (toZdt.offset.totalSeconds - fromZdt.offset.totalSeconds) / 3600.0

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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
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
    var metric by rememberSaveable { mutableStateOf(true) }
    var heightText by rememberSaveable { mutableStateOf("") }
    var weightText by rememberSaveable { mutableStateOf("") }
    var feetText by rememberSaveable { mutableStateOf("") }
    var inchesText by rememberSaveable { mutableStateOf("") }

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
