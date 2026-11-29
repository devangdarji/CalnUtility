package com.calnutility.app.features.converter

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.calnutility.app.features.calculator.ExpressionEvaluator

private enum class UnitCategory(val label: String) {
    LENGTH("Length"),
    MASS("Mass"),
    TEMPERATURE("Temperature"),
    AREA("Area"),
    VOLUME("Volume"),
    SPEED("Speed"),
    DATA("Data"),
    TIME("Time")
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

private val unitCatalog: Map<UnitCategory, List<UnitDef>> = mapOf(
    UnitCategory.LENGTH to listOf(
        linear("Meter", "m", 1.0),
        linear("Kilometer", "km", 1000.0),
        linear("Centimeter", "cm", 0.01),
        linear("Millimeter", "mm", 0.001),
        linear("Mile", "mi", 1609.344),
        linear("Yard", "yd", 0.9144),
        linear("Foot", "ft", 0.3048),
        linear("Inch", "in", 0.0254)
    ),
    UnitCategory.MASS to listOf(
        linear("Kilogram", "kg", 1.0),
        linear("Gram", "g", 0.001),
        linear("Milligram", "mg", 1e-6),
        linear("Metric Ton", "t", 1000.0),
        linear("Pound", "lb", 0.45359237),
        linear("Ounce", "oz", 0.028349523125)
    ),
    UnitCategory.TEMPERATURE to listOf(
        UnitDef("Celsius", "°C", { it }, { it }),
        UnitDef("Fahrenheit", "°F", { (it - 32.0) * 5.0 / 9.0 }, { it * 9.0 / 5.0 + 32.0 }),
        UnitDef("Kelvin", "K", { it - 273.15 }, { it + 273.15 })
    ),
    UnitCategory.AREA to listOf(
        linear("Square Meter", "m²", 1.0),
        linear("Square Kilometer", "km²", 1_000_000.0),
        linear("Hectare", "ha", 10_000.0),
        linear("Acre", "ac", 4046.8564224),
        linear("Square Foot", "ft²", 0.09290304)
    ),
    UnitCategory.VOLUME to listOf(
        linear("Liter", "L", 1.0),
        linear("Milliliter", "mL", 0.001),
        linear("Cubic Meter", "m³", 1000.0),
        linear("US Gallon", "gal", 3.785411784),
        linear("Cup", "cup", 0.2365882365)
    ),
    UnitCategory.SPEED to listOf(
        linear("Meters/sec", "m/s", 1.0),
        linear("Kilometers/hr", "km/h", 1.0 / 3.6),
        linear("Miles/hr", "mph", 0.44704),
        linear("Knot", "kn", 0.514444)
    ),
    UnitCategory.DATA to listOf(
        linear("Byte", "B", 1.0),
        linear("Kilobyte", "KB", 1024.0),
        linear("Megabyte", "MB", 1024.0 * 1024.0),
        linear("Gigabyte", "GB", 1024.0 * 1024.0 * 1024.0),
        linear("Terabyte", "TB", 1024.0 * 1024.0 * 1024.0 * 1024.0)
    ),
    UnitCategory.TIME to listOf(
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
    var selectedCategory by remember { mutableStateOf(UnitCategory.LENGTH) }
    val units = remember(selectedCategory) { unitCatalog[selectedCategory].orEmpty() }
    var fromIndex by remember(selectedCategory) { mutableStateOf(0) }
    var toIndex by remember(selectedCategory) { mutableStateOf(if (units.size > 1) 1 else 0) }
    var inputText by remember { mutableStateOf("1") }

    val fromUnit = units.getOrElse(fromIndex) { units.first() }
    val toUnit = units.getOrElse(toIndex) { units.first() }

    val convertedText = remember(inputText, fromUnit, toUnit) {
        val value = inputText.toDoubleOrNull() ?: return@remember "—"
        val base = fromUnit.toBase(value)
        val out = toUnit.fromBase(base)
        ExpressionEvaluator.formatResult(out)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Unit Converter") },
                navigationIcon = {
                    IconButton(onClick = onOpenDrawer) {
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UnitCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = cat == selectedCategory,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat.label) }
                    )
                }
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
                        onSelect = { fromIndex = it }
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
                IconButton(onClick = {
                    val tmp = fromIndex
                    fromIndex = toIndex
                    toIndex = tmp
                }) {
                    Icon(
                        Icons.Default.SwapVert,
                        contentDescription = "Swap units",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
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
                        onSelect = { toIndex = it }
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "$convertedText ${toUnit.symbol}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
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
