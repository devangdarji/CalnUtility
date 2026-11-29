package com.calnutility.app.features.bodymass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyMassScreen(onOpenDrawer: () -> Unit) {
    var metric by remember { mutableStateOf(true) }
    var heightText by remember { mutableStateOf("170") }
    var weightText by remember { mutableStateOf("65") }
    var feetText by remember { mutableStateOf("5") }
    var inchesText by remember { mutableStateOf("7") }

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("BMI Calculator") },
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
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = metric,
                    onClick = { metric = true },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) { Text("Metric (cm / kg)") }
                SegmentedButton(
                    selected = !metric,
                    onClick = { metric = false },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) { Text("Imperial (ft+in / lb)") }
            }

            if (metric) {
                OutlinedTextField(
                    value = heightText,
                    onValueChange = { heightText = it },
                    label = { Text("Height (cm)") },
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
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = inchesText,
                        onValueChange = { inchesText = it },
                        label = { Text("Inches") },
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
    }
}
