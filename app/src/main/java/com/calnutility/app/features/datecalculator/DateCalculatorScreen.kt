package com.calnutility.app.features.datecalculator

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateCalculatorScreen(onOpenDrawer: () -> Unit) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Age", "Difference", "Add / Sub")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Date & Age Calculator") },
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
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title) }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                when (selectedTab) {
                    0 -> AgeCalculatorTab()
                    1 -> DateDifferenceTab()
                    2 -> AddSubtractDaysTab()
                }
            }
        }
    }
}

@Composable
private fun AgeCalculatorTab() {
    var birthDate by remember { mutableStateOf(LocalDate.of(2000, 1, 1)) }
    val today = remember { LocalDate.now() }

    DateSelectorField(
        label = "Date of Birth",
        date = birthDate,
        onDateSelected = { birthDate = it }
    )

    if (birthDate.isAfter(today)) {
        Text("Birth date is in the future.", color = MaterialTheme.colorScheme.error)
        return
    }

    val period = Period.between(birthDate, today)
    val totalDays = ChronoUnit.DAYS.between(birthDate, today)
    val totalWeeks = totalDays / 7
    val nextBirthday = birthDate.withYear(today.year).let {
        if (!it.isAfter(today)) it.plusYears(1) else it
    }
    val daysToNextBirthday = ChronoUnit.DAYS.between(today, nextBirthday)

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Your Age", style = MaterialTheme.typography.labelMedium)
            Text(
                "${period.years} Years, ${period.months} Months, ${period.days} Days",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text("Total days lived: $totalDays days ($totalWeeks weeks)")
            Text("Next birthday in: $daysToNextBirthday days (${nextBirthday.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }})")
        }
    }
}

@Composable
private fun DateDifferenceTab() {
    var startDate by remember { mutableStateOf(LocalDate.now()) }
    var endDate by remember { mutableStateOf(LocalDate.now().plusMonths(3)) }

    DateSelectorField("Start Date", startDate) { startDate = it }
    DateSelectorField("End Date", endDate) { endDate = it }

    val (from, to) = if (startDate <= endDate) startDate to endDate else endDate to startDate
    val period = Period.between(from, to)
    val totalDays = ChronoUnit.DAYS.between(from, to)

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Difference", style = MaterialTheme.typography.labelMedium)
            Text(
                "${period.years}y ${period.months}m ${period.days}d",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text("Total days: $totalDays days (${totalDays / 7} weeks, ${totalDays % 7} days)")
        }
    }
}

@Composable
private fun AddSubtractDaysTab() {
    var baseDate by remember { mutableStateOf(LocalDate.now()) }
    var isAdd by remember { mutableStateOf(true) }
    var daysText by remember { mutableStateOf("30") }

    DateSelectorField("Reference Date", baseDate) { baseDate = it }

    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = isAdd,
            onClick = { isAdd = true },
            shape = SegmentedButtonDefaults.itemShape(0, 2)
        ) { Text("Add (+)") }
        SegmentedButton(
            selected = !isAdd,
            onClick = { isAdd = false },
            shape = SegmentedButtonDefaults.itemShape(1, 2)
        ) { Text("Subtract (-)") }
    }

    OutlinedTextField(
        value = daysText,
        onValueChange = { daysText = it.filter { ch -> ch.isDigit() } },
        label = { Text("Number of Days") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    val days = daysText.toLongOrNull() ?: 0L
    val resultDate = if (isAdd) baseDate.plusDays(days) else baseDate.minusDays(days)
    val formatter = remember { DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy") }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Result Date", style = MaterialTheme.typography.labelMedium)
            Text(
                resultDate.format(formatter),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateSelectorField(
    label: String,
    date: LocalDate,
    onDateSelected: (LocalDate) -> Unit
) {
    var showPicker by remember { mutableStateOf(false) }
    val formatter = remember { DateTimeFormatter.ofPattern("dd MMM yyyy") }

    OutlinedButton(
        onClick = { showPicker = true },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(label, style = MaterialTheme.typography.labelMedium)
                Text(date.format(formatter), style = MaterialTheme.typography.titleMedium)
            }
            Icon(Icons.Default.CalendarMonth, contentDescription = null)
        }
    }

    if (showPicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        onDateSelected(picked)
                    }
                    showPicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}
