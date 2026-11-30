package com.calnutility.app.features.calendar

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.calnutility.app.core.haptics.LocalHapticHelper
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val BaseYearMonth = YearMonth.of(2025, 1)
private const val TotalMonths = 72 // Jan 2025 – Dec 2030

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FestivalCalendarScreen(
    defaultRingEnabled: Boolean = true,
    onOpenDrawer: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticHelper.current
    val scope = rememberCoroutineScope()

    val allFestivals = remember { FestivalCalendarRepository.loadEvents(context) }
    var rememberItems by remember { mutableStateOf(CalendarUserStore.loadAll(context)) }

    val initialPage = remember {
        val now = YearMonth.now()
        val diff = ((now.year - BaseYearMonth.year) * 12 + (now.monthValue - BaseYearMonth.monthValue))
        diff.coerceIn(0, TotalMonths - 1)
    }
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { TotalMonths })
    val currentMonth = remember(pagerState.currentPage) {
        BaseYearMonth.plusMonths(pagerState.currentPage.toLong())
    }

    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showFestivalsSheet by remember { mutableStateOf(false) }
    var showMonthRememberSheet by remember { mutableStateOf(false) }
    var showAllRememberSheet by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<RememberItem?>(null) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    fun ensureNotifPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    fun saveItem(item: RememberItem) {
        val updated = rememberItems.filterNot { it.id == item.id } + item
        rememberItems = updated
        CalendarUserStore.saveAll(context, updated)
        if (item.notifyEnabled) {
            ensureNotifPermission()
            ReminderScheduler.scheduleForItem(context, item)
        } else {
            ReminderScheduler.cancelForItem(context, item.id)
        }
    }

    fun deleteItem(item: RememberItem) {
        val updated = rememberItems.filterNot { it.id == item.id }
        rememberItems = updated
        CalendarUserStore.saveAll(context, updated)
        ReminderScheduler.cancelForItem(context, item.id)
    }

    val festivalsByDate = remember(allFestivals) { allFestivals.groupBy { it.date } }
    val monthFestivals = remember(allFestivals, currentMonth) {
        allFestivals.filter { YearMonth.from(it.date) == currentMonth }
    }
    val monthRemembers = remember(rememberItems, currentMonth) {
        val daysInMonth = (1..currentMonth.lengthOfMonth()).map { currentMonth.atDay(it) }
        rememberItems.filter { item -> daysInMonth.any { d -> item.occursOn(d) } }
    }

    val selectedDayFestivals = remember(allFestivals, selectedDate) {
        allFestivals.filter { it.date == selectedDate }
    }
    val selectedDayRemembers = remember(rememberItems, selectedDate) {
        rememberItems.filter { it.occursOn(selectedDate) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text("Calendar n Events", maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    IconButton(onClick = {
                        haptics.tap()
                        onOpenDrawer()
                    }) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        haptics.tap()
                        showAllRememberSheet = true
                    }) {
                        Icon(Icons.Default.BookmarkAdded, contentDescription = "All Remember Items")
                    }
                    IconButton(onClick = {
                        haptics.tap()
                        showSearchBar = !showSearchBar
                        if (!showSearchBar) searchQuery = ""
                    }) {
                        Icon(
                            if (showSearchBar) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = "Search"
                        )
                    }
                    IconButton(onClick = {
                        haptics.tap()
                        selectedDate = LocalDate.now()
                        scope.launch { pagerState.animateScrollToPage(initialPage) }
                    }) {
                        Icon(Icons.Default.Today, contentDescription = "Today")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                haptics.tap()
                editingItem = null
                showCreateDialog = true
            }) {
                Icon(Icons.Default.Add, contentDescription = "Add Remember")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedVisibility(visible = showSearchBar) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text("Search festivals or remember items…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (searchQuery.isNotBlank()) {
                val matchingFestivals = allFestivals.filter {
                    it.title.contains(searchQuery, ignoreCase = true) ||
                        it.description.contains(searchQuery, ignoreCase = true)
                }
                val matchingRemembers = rememberItems.filter {
                    it.title.contains(searchQuery, ignoreCase = true) ||
                        it.content.contains(searchQuery, ignoreCase = true)
                }
                Text("Search Results", style = MaterialTheme.typography.titleMedium)
                matchingRemembers.forEach { item ->
                    RememberItemCard(
                        item = item,
                        onClick = {
                            editingItem = item
                            showCreateDialog = true
                        },
                        onDelete = { deleteItem(item) }
                    )
                }
                matchingFestivals.forEach { ev ->
                    HolidayCard(ev)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        enabled = pagerState.currentPage > 0,
                        onClick = {
                            haptics.tap()
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                    }
                    Text(
                        text = "${currentMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${currentMonth.year}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        enabled = pagerState.currentPage < TotalMonths - 1,
                        onClick = {
                            haptics.tap()
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth()
                ) { page ->
                    val month = BaseYearMonth.plusMonths(page.toLong())
                    BigMonthGridCard(
                        yearMonth = month,
                        selectedDate = selectedDate,
                        festivalsByDate = festivalsByDate,
                        rememberItems = rememberItems,
                        onSelectDate = { d ->
                            haptics.tap()
                            selectedDate = d
                        }
                    )
                }

                // Renamed to "Festivals (N)" & "Remember (N)"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            haptics.tap()
                            showFestivalsSheet = true
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Celebration, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Festivals (${monthFestivals.size})", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.tap()
                            showMonthRememberSheet = true
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.BookmarkAdded, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Remember (${monthRemembers.size})", maxLines = 1)
                    }
                }

                val dayFmt = remember { DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy") }
                Text(
                    text = selectedDate.format(dayFmt),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                if (selectedDayFestivals.isEmpty() && selectedDayRemembers.isEmpty()) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Nothing saved for this day. Tap + to add a Remember note or event.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    selectedDayRemembers.forEach { item ->
                        RememberItemCard(
                            item = item,
                            onClick = {
                                haptics.tap()
                                editingItem = item
                                showCreateDialog = true
                            },
                            onDelete = {
                                haptics.tap()
                                deleteItem(item)
                            }
                        )
                    }
                    selectedDayFestivals.forEach { ev ->
                        HolidayCard(ev)
                    }
                }

                Spacer(Modifier.height(72.dp))
            }
        }
    }

    if (showFestivalsSheet) {
        ModalBottomSheet(onDismissRequest = { showFestivalsSheet = false }) {
            var categoryFilter by remember { mutableStateOf<FestivalCategory?>(null) }
            val filtered = monthFestivals.filter { categoryFilter == null || it.category == categoryFilter }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "${currentMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${currentMonth.year} Festivals",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = categoryFilter == null,
                        onClick = { categoryFilter = null },
                        label = { Text("All") }
                    )
                    FestivalCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = categoryFilter == cat,
                            onClick = { categoryFilter = if (categoryFilter == cat) null else cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                if (filtered.isEmpty()) {
                    Text(
                        "No festivals listed for this filter.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filtered) { ev -> HolidayCard(ev) }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    // Month-scoped Remember Sheet (shows only reminders active in currentMonth)
    if (showMonthRememberSheet) {
        ModalBottomSheet(onDismissRequest = { showMonthRememberSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "${currentMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${currentMonth.year} Remember",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (monthRemembers.isEmpty()) {
                    Text(
                        "No Remember items for this month.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    val sorted = monthRemembers.sortedWith(
                        compareByDescending<RememberItem> { it.pinned }.thenBy { it.dateIso }
                    )
                    LazyColumn(
                        modifier = Modifier.height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(sorted, key = { it.id }) { item ->
                            RememberItemCard(
                                item = item,
                                onClick = {
                                    showMonthRememberSheet = false
                                    editingItem = item
                                    showCreateDialog = true
                                },
                                onDelete = { deleteItem(item) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    // All Remember Items Sheet (from top-bar icon)
    if (showAllRememberSheet) {
        ModalBottomSheet(onDismissRequest = { showAllRememberSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "All Remember Items",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (rememberItems.isEmpty()) {
                    Text(
                        "Nothing saved yet. Tap + on any date to remember an event or note.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    val sorted = rememberItems.sortedWith(
                        compareByDescending<RememberItem> { it.pinned }.thenBy { it.dateIso }
                    )
                    LazyColumn(
                        modifier = Modifier.height(380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(sorted, key = { it.id }) { item ->
                            RememberItemCard(
                                item = item,
                                onClick = {
                                    showAllRememberSheet = false
                                    editingItem = item
                                    showCreateDialog = true
                                },
                                onDelete = { deleteItem(item) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showCreateDialog) {
        CreateOrEditRememberSheet(
            initialDate = selectedDate,
            existing = editingItem,
            defaultRingEnabled = defaultRingEnabled,
            onDismiss = { showCreateDialog = false },
            onSave = { item ->
                saveItem(item)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun BigMonthGridCard(
    yearMonth: YearMonth,
    selectedDate: LocalDate,
    festivalsByDate: Map<LocalDate, List<FestivalEvent>>,
    rememberItems: List<RememberItem>,
    onSelectDate: (LocalDate) -> Unit
) {
    val today = remember { LocalDate.now() }
    val firstDayOfMonth = yearMonth.atDay(1)
    val startOffset = firstDayOfMonth.dayOfWeek.value % 7
    val daysInMonth = yearMonth.lengthOfMonth()

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { day ->
                    Text(
                        text = day,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            val totalCells = startOffset + daysInMonth
            val rows = (totalCells + 6) / 7
            for (r in 0 until rows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    for (c in 0 until 7) {
                        val cellIndex = r * 7 + c
                        val dayNum = cellIndex - startOffset + 1
                        if (dayNum in 1..daysInMonth) {
                            val date = yearMonth.atDay(dayNum)
                            val dayFestivals = festivalsByDate[date].orEmpty()
                            val hasRemember = rememberItems.any { it.occursOn(date) }
                            val isSelected = date == selectedDate
                            val isToday = date == today

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(0.85f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        when {
                                            isSelected -> MaterialTheme.colorScheme.primary
                                            isToday -> MaterialTheme.colorScheme.primaryContainer
                                            else -> Color.Transparent
                                        }
                                    )
                                    .clickable { onSelectDate(date) },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = dayNum.toString(),
                                        fontSize = 18.sp,
                                        color = when {
                                            isSelected -> MaterialTheme.colorScheme.onPrimary
                                            isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        fontWeight = if (dayFestivals.isNotEmpty() || hasRemember || isToday || isSelected) {
                                            FontWeight.Bold
                                        } else FontWeight.Medium
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        if (dayFestivals.isNotEmpty()) {
                                            val dotColor = when (dayFestivals.first().category) {
                                                FestivalCategory.HINDU -> Color(0xFFE65100)
                                                FestivalCategory.INDIAN -> Color(0xFF1565C0)
                                                FestivalCategory.WORLD -> Color(0xFF2E7D32)
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) MaterialTheme.colorScheme.onPrimary else dotColor)
                                            )
                                        }
                                        if (hasRemember) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isSelected) MaterialTheme.colorScheme.onPrimary
                                                        else MaterialTheme.colorScheme.tertiary
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HolidayCard(ev: FestivalEvent) {
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEE, dd MMM yyyy") }
    val badgeColor = when (ev.category) {
        FestivalCategory.HINDU -> Color(0xFFE65100)
        FestivalCategory.INDIAN -> Color(0xFF1565C0)
        FestivalCategory.WORLD -> Color(0xFF2E7D32)
    }
    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    ev.date.format(dateFormatter),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                // Clean pill instead of AssistChip so "World Day" text never clips/wraps awkwardly
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeColor.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = ev.category.label,
                        color = badgeColor,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            Text(ev.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (ev.description.isNotBlank()) {
                Text(
                    ev.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun RememberItemCard(
    item: RememberItem,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Default.BookmarkAdded,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 2.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    if (item.pinned) {
                        Icon(
                            Icons.Default.PushPin,
                            contentDescription = "Pinned",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (item.notifyEnabled) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Default.NotificationsActive,
                            contentDescription = "Reminder active",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (item.content.isNotBlank()) {
                    Text(item.content, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
                val h12 = if (item.hour % 12 == 0) 12 else item.hour % 12
                val amPm = if (item.hour < 12) "AM" else "PM"
                val meta = buildList {
                    add(item.dateIso)
                    add(String.format("%d:%02d %s", h12, item.minute, amPm))
                    if (item.recurrence != RecurrenceType.NONE) add(item.recurrence.label)
                    if (item.notifyEnabled) add(if (item.ringAlert) "Ring + Banner" else "Banner")
                }.joinToString(" • ")
                Text(meta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateOrEditRememberSheet(
    initialDate: LocalDate,
    existing: RememberItem?,
    defaultRingEnabled: Boolean,
    onDismiss: () -> Unit,
    onSave: (RememberItem) -> Unit
) {
    val haptics = LocalHapticHelper.current
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var content by remember { mutableStateOf(existing?.content ?: "") }
    var recurrence by remember { mutableStateOf(existing?.recurrence ?: RecurrenceType.NONE) }
    var notifyEnabled by remember { mutableStateOf(existing?.notifyEnabled ?: true) }
    var ringAlert by remember { mutableStateOf(existing?.ringAlert ?: defaultRingEnabled) }
    var pinned by remember { mutableStateOf(existing?.pinned ?: false) }
    var hour by remember { mutableIntStateOf(existing?.hour ?: 9) }
    var minute by remember { mutableIntStateOf(existing?.minute ?: 0) }
    var showTimePicker by remember { mutableStateOf(false) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (existing == null) "Remember (${initialDate})" else "Edit Remember",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title (Event, Task, or Note)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                label = { Text("Write notes, details, or checklist…") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth()
            )

            Text("Repeat / Recurring", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RecurrenceType.entries.forEach { rec ->
                    FilterChip(
                        selected = recurrence == rec,
                        onClick = {
                            haptics.tap()
                            recurrence = rec
                        },
                        label = { Text(rec.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Pin to Top", style = MaterialTheme.typography.titleMedium)
                Switch(checked = pinned, onCheckedChange = { pinned = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Reminder Banner", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Notifies 2x day before (9 AM & 7 PM) + on the day",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = notifyEnabled, onCheckedChange = { notifyEnabled = it })
            }

            if (notifyEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ring Sound + Vibration", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Play notification ringtone with heads-up banner",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = ringAlert, onCheckedChange = { ringAlert = it })
                }

                val h12 = if (hour % 12 == 0) 12 else hour % 12
                val amPm = if (hour < 12) "AM" else "PM"
                OutlinedButton(
                    onClick = { showTimePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(String.format("Alert Time on Day: %d:%02d %s", h12, minute, amPm))
                }
            }

            HorizontalDivider()

            Button(
                onClick = {
                    haptics.heavyTick()
                    val item = RememberItem(
                        id = existing?.id ?: java.util.UUID.randomUUID().toString(),
                        title = title.trim(),
                        content = content.trim(),
                        dateIso = existing?.dateIso ?: initialDate.toString(),
                        hour = hour,
                        minute = minute,
                        recurrence = recurrence,
                        notifyEnabled = notifyEnabled,
                        ringAlert = ringAlert,
                        pinned = pinned
                    )
                    onSave(item)
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Remember")
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showTimePicker) {
        val tpState = rememberTimePickerState(initialHour = hour, initialMinute = minute)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Time") },
            text = { TimePicker(state = tpState) },
            confirmButton = {
                TextButton(onClick = {
                    hour = tpState.hour
                    minute = tpState.minute
                    showTimePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            }
        )
    }
}
