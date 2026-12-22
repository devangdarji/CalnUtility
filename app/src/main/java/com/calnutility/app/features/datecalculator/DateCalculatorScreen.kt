package com.calnutility.app.features.datecalculator

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.calnutility.app.core.haptics.LocalHapticHelper
import java.text.NumberFormat
import java.time.LocalDate
import java.time.Month
import java.time.Period
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateCalculatorScreen(onOpenDrawer: () -> Unit) {
    val haptics = LocalHapticHelper.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val scrollState = rememberScrollState()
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
                    .verticalScroll(scrollState)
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
    var birthDateIso by rememberSaveable { mutableStateOf<String?>(null) }
    val birthDate = remember(birthDateIso) { birthDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() } }
    val today = remember { LocalDate.now() }

    DateSelectorField(
        label = "Date of Birth",
        date = birthDate,
        placeholder = "Select Date of Birth",
        onDateSelected = { birthDateIso = it.toString() }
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
        subtitle = nextBirthday.format(DateTimeFormatter.ofPattern("EEEE, dd-MM-yyyy")),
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
    var startDateIso by rememberSaveable { mutableStateOf<String?>(null) }
    var endDateIso by rememberSaveable { mutableStateOf<String?>(null) }
    val startDate = remember(startDateIso) { startDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() } }
    val endDate = remember(endDateIso) { endDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() } }

    DateSelectorField("Start Date", startDate, "Select Start Date") { startDateIso = it.toString() }
    DateSelectorField("End Date", endDate, "Select End Date") { endDateIso = it.toString() }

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
    var baseDateIso by rememberSaveable { mutableStateOf<String?>(null) }
    val baseDate = remember(baseDateIso) { baseDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() } }
    var isAdd by rememberSaveable { mutableStateOf(true) }
    var daysText by rememberSaveable { mutableStateOf("") }

    DateSelectorField("Reference Date", baseDate, "Select Reference Date") { baseDateIso = it.toString() }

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
    val formatter = remember { DateTimeFormatter.ofPattern("EEEE, dd-MM-yyyy") }

    StatTile(
        title = "Result Date",
        value = resultDate.format(formatter),
        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth()
    )
}

private enum class PickerStep { YEAR, MONTH, DAY }

/**
 * Dual-option Date selector:
 * 1) Visual 3-step picker: 3-col Year Grid -> 3-col Month Grid -> Standard Calendar Grid (with breadcrumb chips to edit prior choices).
 * 2) Direct Text input (DD/MM/YYYY) toggle!
 */
@Composable
private fun DateSelectorField(
    label: String,
    date: LocalDate?,
    placeholder: String,
    onDateSelected: (LocalDate) -> Unit
) {
    val haptics = LocalHapticHelper.current
    val displayFmt = remember { DateTimeFormatter.ofPattern("dd-MM-yyyy") }
    val editFmt = remember { DateTimeFormatter.ofPattern("dd-MM-yyyy") }

    var showVisualPicker by remember { mutableStateOf(false) }
    var typeMode by rememberSaveable(label) { mutableStateOf(false) }
    var typedText by remember(date) { mutableStateOf(date?.format(editFmt) ?: "") }
    var parseError by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val today = LocalDate.now()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = date == today,
                    onClick = {
                        haptics.tap()
                        parseError = false
                        onDateSelected(today)
                    },
                    label = { Text("Today", maxLines = 1, softWrap = false) }
                )
                FilterChip(
                    selected = typeMode,
                    onClick = {
                        haptics.tap()
                        typeMode = !typeMode
                    },
                    leadingIcon = {
                        Icon(
                            if (typeMode) Icons.Default.CalendarMonth else Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(if (typeMode) "Picker" else "Type", maxLines = 1, softWrap = false) }
                )
            }
        }

        if (typeMode) {
            OutlinedTextField(
                value = typedText,
                onValueChange = { raw ->
                    typedText = raw
                    val parsed = parseFlexibleDate(raw)
                    if (parsed != null) {
                        parseError = false
                        onDateSelected(parsed)
                    } else {
                        parseError = raw.isNotBlank()
                    }
                },
                label = { Text("Enter DD-MM-YYYY") },
                placeholder = { Text("e.g. 15-08-1998") },
                isError = parseError,
                supportingText = if (parseError) {
                    { Text("Use DD-MM-YYYY format (e.g. 15-08-1998)") }
                } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            OutlinedButton(
                onClick = {
                    haptics.tap()
                    showVisualPicker = true
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = date?.format(displayFmt) ?: placeholder,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (date == null) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurface
                    )
                    Icon(Icons.Default.CalendarMonth, contentDescription = null)
                }
            }
        }
    }

    if (showVisualPicker) {
        StepByStepDateDialog(
            initialDate = date,
            onDismiss = { showVisualPicker = false },
            onConfirm = { picked ->
                onDateSelected(picked)
                showVisualPicker = false
            }
        )
    }
}

private fun parseFlexibleDate(raw: String): LocalDate? {
    val clean = raw.trim().replace("-", "/").replace(".", "/")
    val parts = clean.split("/")
    if (parts.size == 3) {
        val d = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val y = parts[2].toIntOrNull() ?: return null
        if (y in 1900..2100 && m in 1..12) {
            return runCatching { LocalDate.of(y, m, d) }.getOrNull()
        }
    }
    // Also accept pure 8 digits DDMMYYYY
    val digits = raw.filter { it.isDigit() }
    if (digits.length == 8) {
        val d = digits.substring(0, 2).toIntOrNull() ?: return null
        val m = digits.substring(2, 4).toIntOrNull() ?: return null
        val y = digits.substring(4, 8).toIntOrNull() ?: return null
        if (y in 1900..2100 && m in 1..12) {
            return runCatching { LocalDate.of(y, m, d) }.getOrNull()
        }
    }
    return null
}

@Composable
private fun StepByStepDateDialog(
    initialDate: LocalDate?,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit
) {
    val haptics = LocalHapticHelper.current
    var step by remember { mutableStateOf(PickerStep.YEAR) }
    var chosenYear by remember { mutableIntStateOf(initialDate?.year ?: LocalDate.now().year) }
    var chosenMonth by remember { mutableStateOf(initialDate?.month ?: LocalDate.now().month) }

    val currentYear = remember { LocalDate.now().year }
    val years = remember(currentYear) { ((currentYear + 5) downTo 1920).toList() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    when (step) {
                        PickerStep.YEAR -> "1. Select Year"
                        PickerStep.MONTH -> "2. Select Month"
                        PickerStep.DAY -> "3. Select Day"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                // Clickable breadcrumbs to jump back and change previous selection!
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = step == PickerStep.YEAR,
                        onClick = {
                            haptics.tap()
                            step = PickerStep.YEAR
                        },
                        label = { Text(chosenYear.toString()) }
                    )
                    if (step != PickerStep.YEAR) {
                        FilterChip(
                            selected = step == PickerStep.MONTH,
                            onClick = {
                                haptics.tap()
                                step = PickerStep.MONTH
                            },
                            label = { Text(chosenMonth.getDisplayName(TextStyle.SHORT, Locale.getDefault())) }
                        )
                    }
                    if (step == PickerStep.DAY) {
                        FilterChip(
                            selected = true,
                            onClick = {},
                            label = { Text("Day") }
                        )
                    }
                }
            }
        },
        text = {
            when (step) {
                PickerStep.YEAR -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(310.dp)
                    ) {
                        items(years) { y ->
                            val selected = y == chosenYear
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                    .clickable {
                                        haptics.tap()
                                        chosenYear = y
                                        step = PickerStep.MONTH
                                    }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = y.toString(),
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
                PickerStep.MONTH -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(240.dp)
                    ) {
                        items(Month.entries) { m ->
                            val selected = m == chosenMonth
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                    .clickable {
                                        haptics.tap()
                                        chosenMonth = m
                                        step = PickerStep.DAY
                                    }
                                    .padding(vertical = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = m.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
                PickerStep.DAY -> {
                    val ym = YearMonth.of(chosenYear, chosenMonth)
                    val firstOffset = ym.atDay(1).dayOfWeek.value % 7
                    val daysInMonth = ym.lengthOfMonth()
                    val rows = (firstOffset + daysInMonth + 6) / 7

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            listOf("S", "M", "T", "W", "T", "F", "S").forEach { d ->
                                Text(
                                    text = d,
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        for (r in 0 until rows) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                for (c in 0 until 7) {
                                    val dayNum = r * 7 + c - firstOffset + 1
                                    if (dayNum in 1..daysInMonth) {
                                        val candidate = ym.atDay(dayNum)
                                        val isCurrent = candidate == initialDate
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isCurrent) MaterialTheme.colorScheme.primary
                                                    else Color.Transparent
                                                )
                                                .clickable {
                                                    haptics.heavyTick()
                                                    onConfirm(candidate)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = dayNum.toString(),
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isCurrent) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    } else {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        dismissButton = {
            TextButton(onClick = {
                haptics.heavyTick()
                onConfirm(LocalDate.now())
            }) { Text("Today") }
        }
    )
}
