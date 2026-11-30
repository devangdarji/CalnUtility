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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.calnutility.app.core.haptics.LocalHapticHelper
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateCalculatorScreen(onOpenDrawer: () -> Unit) {
    val haptics = LocalHapticHelper.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Age", "Difference", "Add / Sub")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Date & Age", maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = {
                            haptics.tap()
                            selectedTab = index
                        },
                        text = { Text(title) }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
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
    var birthDate by remember { mutableStateOf<LocalDate?>(null) }
    val today = remember { LocalDate.now() }

    DateSelectorField(
        label = "Date of Birth",
        date = birthDate,
        placeholder = "Tap to choose Date of Birth",
        onDateSelected = { birthDate = it }
    )

    val picked = birthDate ?: return

    if (picked.isAfter(today)) {
        Text("Birth date cannot be in the future.", color = MaterialTheme.colorScheme.error)
        return
    }

    val period = Period.between(picked, today)
    val totalDays = ChronoUnit.DAYS.between(picked, today)
    val totalWeeks = totalDays / 7
    val totalMonths = period.years * 12L + period.months
    val totalHours = totalDays * 24L
    val nextBirthday = picked.withYear(today.year).let {
        if (!it.isAfter(today)) it.plusYears(1) else it
    }
    val daysToNextBirthday = ChronoUnit.DAYS.between(today, nextBirthday)
    val nf = remember { NumberFormat.getIntegerInstance() }

    // Primary Tile: {Years, Months, Days}
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Exact Age", style = MaterialTheme.typography.labelMedium)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AgeUnitBlock("${period.years}", "Years")
                AgeUnitBlock("${period.months}", "Months")
                AgeUnitBlock("${period.days}", "Days")
            }
        }
    }

    // Separate Tiles for Total Days & Total Hours
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StatTile(
            title = "Total Days",
            value = nf.format(totalDays),
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
            modifier = Modifier.weight(1f)
        )
        StatTile(
            title = "Total Hours",
            value = nf.format(totalHours),
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
            modifier = Modifier.weight(1f)
        )
    }

    // Separate Tiles for Total Months & Total Weeks
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StatTile(
            title = "Total Months",
            value = nf.format(totalMonths),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.weight(1f)
        )
        StatTile(
            title = "Total Weeks",
            value = nf.format(totalWeeks),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.weight(1f)
        )
    }

    // Separate Tile for Next Birthday
    StatTile(
        title = "Next Birthday",
        value = "In $daysToNextBirthday days",
        subtitle = nextBirthday.format(DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy")),
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun AgeUnitBlock(value: String, unit: String) {
    Column {
        Text(
            value,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(unit, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun StatTile(
    title: String,
    value: String,
    subtitle: String? = null,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DateDifferenceTab() {
    var startDate by remember { mutableStateOf<LocalDate?>(null) }
    var endDate by remember { mutableStateOf<LocalDate?>(null) }

    DateSelectorField("Start Date", startDate, "Tap to select Start Date") { startDate = it }
    DateSelectorField("End Date", endDate, "Tap to select End Date") { endDate = it }

    val s = startDate ?: return
    val e = endDate ?: return

    val (from, to) = if (s <= e) s to e else e to s
    val period = Period.between(from, to)
    val totalDays = ChronoUnit.DAYS.between(from, to)
    val nf = remember { NumberFormat.getIntegerInstance() }

    StatTile(
        title = "Duration",
        value = "${period.years} Years, ${period.months} Months, ${period.days} Days",
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth()
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StatTile(
            title = "Total Days",
            value = nf.format(totalDays),
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.weight(1f)
        )
        StatTile(
            title = "Total Hours",
            value = nf.format(totalDays * 24L),
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun AddSubtractDaysTab() {
    val haptics = LocalHapticHelper.current
    var baseDate by remember { mutableStateOf<LocalDate?>(LocalDate.now()) }
    var isAdd by remember { mutableStateOf(true) }
    var daysText by remember { mutableStateOf("") }

    DateSelectorField("Reference Date", baseDate, "Tap to pick date") { baseDate = it }

    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        SegmentedButton(
            selected = isAdd,
            onClick = {
                haptics.tap()
                isAdd = true
            },
            shape = SegmentedButtonDefaults.itemShape(0, 2)
        ) { Text("Add (+)") }
        SegmentedButton(
            selected = !isAdd,
            onClick = {
                haptics.tap()
                isAdd = false
            },
            shape = SegmentedButtonDefaults.itemShape(1, 2)
        ) { Text("Subtract (-)") }
    }

    OutlinedTextField(
        value = daysText,
        onValueChange = { daysText = it.filter { ch -> ch.isDigit() } },
        label = { Text("Number of Days") },
        placeholder = { Text("e.g. 45") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )

    val ref = baseDate ?: return
    val days = daysText.toLongOrNull() ?: return
    val resultDate = if (isAdd) ref.plusDays(days) else ref.minusDays(days)
    val formatter = remember { DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy") }

    StatTile(
        title = "Result Date",
        value = resultDate.format(formatter),
        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateSelectorField(
    label: String,
    date: LocalDate?,
    placeholder: String,
    onDateSelected: (LocalDate) -> Unit
) {
    val haptics = LocalHapticHelper.current
    var showPicker by remember { mutableStateOf(false) }
    val formatter = remember { DateTimeFormatter.ofPattern("dd MMM yyyy") }

    OutlinedButton(
        onClick = {
            haptics.tap()
            showPicker = true
        },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(label, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = date?.format(formatter) ?: placeholder,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (date == null) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface
                )
            }
            Icon(Icons.Default.CalendarMonth, contentDescription = null)
        }
    }

    if (showPicker) {
        val initial = date ?: LocalDate.now()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    haptics.tap()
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
