package com.calnutility.app.features.datecalculator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import androidx.compose.ui.Alignment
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
import java.time.Month
import java.time.Period
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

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

    DateSelectorField("Start Date", startDate) { startDate = it }
    DateSelectorField("End Date", endDate) { endDate = it }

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

    DateSelectorField("Reference Date", baseDate) { baseDate = it }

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

/**
 * Provides direct Day, Month, and Year dropdowns plus a Calendar button so picking any birth year is instant.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateSelectorField(
    label: String,
    date: LocalDate?,
    onDateSelected: (LocalDate) -> Unit
) {
    val haptics = LocalHapticHelper.current
    var showCalendarDialog by remember { mutableStateOf(false) }

    val currentYear = remember { LocalDate.now().year }
    val years = remember(currentYear) { (currentYear downTo 1900).toList() }
    val months = remember { Month.entries }

    var selectedDay by remember(date) { mutableStateOf(date?.dayOfMonth) }
    var selectedMonth by remember(date) { mutableStateOf(date?.month) }
    var selectedYear by remember(date) { mutableStateOf(date?.year) }

    fun emitIfComplete(d: Int?, m: Month?, y: Int?) {
        if (d != null && m != null && y != null) {
            val maxDay = YearMonth.of(y, m).lengthOfMonth()
            onDateSelected(LocalDate.of(y, m, d.coerceIn(1, maxDay)))
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                IconButton(onClick = {
                    haptics.tap()
                    showCalendarDialog = true
                }) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = "Open calendar picker")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val maxDay = if (selectedYear != null && selectedMonth != null) {
                    YearMonth.of(selectedYear!!, selectedMonth!!).lengthOfMonth()
                } else 31

                SimpleDropdownPicker(
                    label = "Day",
                    selectedText = selectedDay?.toString() ?: "DD",
                    items = (1..maxDay).map { it.toString() },
                    modifier = Modifier.weight(0.9f)
                ) { idx ->
                    haptics.tap()
                    val d = idx + 1
                    selectedDay = d
                    emitIfComplete(d, selectedMonth, selectedYear)
                }

                SimpleDropdownPicker(
                    label = "Month",
                    selectedText = selectedMonth?.getDisplayName(TextStyle.SHORT, Locale.getDefault()) ?: "MM",
                    items = months.map { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) },
                    modifier = Modifier.weight(1.1f)
                ) { idx ->
                    haptics.tap()
                    val m = months[idx]
                    selectedMonth = m
                    emitIfComplete(selectedDay, m, selectedYear)
                }

                SimpleDropdownPicker(
                    label = "Year",
                    selectedText = selectedYear?.toString() ?: "YYYY",
                    items = years.map { it.toString() },
                    modifier = Modifier.weight(1.2f)
                ) { idx ->
                    haptics.tap()
                    val y = years[idx]
                    selectedYear = y
                    emitIfComplete(selectedDay, selectedMonth, y)
                }
            }
        }
    }

    if (showCalendarDialog) {
        val initial = date ?: LocalDate.now()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showCalendarDialog = false },
            confirmButton = {
                TextButton(onClick = {
                    haptics.tap()
                    state.selectedDateMillis?.let { millis ->
                        val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        onDateSelected(picked)
                    }
                    showCalendarDialog = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showCalendarDialog = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SimpleDropdownPicker(
    label: String,
    selectedText: String,
    items: List<String>,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = selectedText,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 280.dp)
        ) {
            items.forEachIndexed { idx, text ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        onSelect(idx)
                        expanded = false
                    }
                )
            }
        }
    }
}
