package com.calnutility.app.features.calculator

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.delete
import androidx.compose.foundation.text.input.placeCursorAtEnd
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calnutility.app.core.data.CalcButtonShape
import com.calnutility.app.core.haptics.LocalHapticHelper
import kotlinx.coroutines.awaitCancellation
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val HistoryDateFormatter = DateTimeFormatter.ofPattern("dd-MM-yyyy")
private val HistoryTimeFormatter = DateTimeFormatter.ofPattern("hh:mm a")

private fun TextFieldState.insertAtCursor(token: String) {
    edit {
        val start = selection.min
        val end = selection.max
        replace(start, end, token)
        selection = TextRange(start + token.length)
    }
}

private fun TextFieldState.deleteAtCursor() {
    val currentText = text.toString()
    edit {
        val start = selection.min
        val end = selection.max
        if (start != end) {
            delete(start, end)
            selection = TextRange(start)
        } else if (start > 0) {
            val before = currentText.substring(0, start)
            val funcMatch = Regex("(asin|acos|atan|sqrt|sin|cos|tan|log|ln)\\($").find(before)
            val delStart = if (funcMatch != null) funcMatch.range.first else start - 1
            delete(delStart, start)
            selection = TextRange(delStart)
        }
    }
}

private fun TextFieldState.insertSmartBracket() {
    val before = text.substring(0, selection.min)
    val openCount = before.count { it == '(' }
    val closeCount = before.count { it == ')' }
    val prevChar = before.lastOrNull()
    val shouldClose = openCount > closeCount &&
        prevChar != null &&
        (prevChar.isDigit() || prevChar == ')' || prevChar == 'π' || prevChar == 'e' || prevChar == '!' || prevChar == '%')
    insertAtCursor(if (shouldClose) ")" else "(")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun CalculatorScreen(
    radianMode: Boolean,
    buttonShape: CalcButtonShape,
    onToggleRadianMode: () -> Unit,
    onOpenDrawer: () -> Unit
) {
    val context = LocalContext.current
    val textState = rememberTextFieldState()
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }
    var showScientific by rememberSaveable { mutableStateOf(false) }
    var inverseMode by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    val history = remember {
        mutableStateListOf<CalcHistoryItem>().apply {
            addAll(CalcHistoryStore.load(context))
        }
    }

    val haptics = LocalHapticHelper.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val expression = textState.text.toString()
    val livePreview = remember(expression, radianMode) {
        if (expression.isBlank()) ""
        else ExpressionEvaluator.evaluate(expression, radianMode)
            .map { ExpressionEvaluator.formatResult(it) }
            .getOrElse { "" }
    }

    fun appendToken(token: String) {
        haptics.tap()
        errorText = null
        textState.insertAtCursor(token)
    }

    fun evaluateFinal() {
        haptics.heavyTick()
        val expr = textState.text.toString()
        if (expr.isBlank()) return
        ExpressionEvaluator.evaluate(expr, radianMode).fold(
            onSuccess = { value ->
                val formatted = ExpressionEvaluator.formatResult(value)
                val updated = CalcHistoryStore.add(context, expr, formatted)
                history.clear()
                history.addAll(updated)
                textState.edit {
                    replace(0, length, formatted)
                    placeCursorAtEnd()
                }
                errorText = null
            },
            onFailure = {
                errorText = it.message ?: "Error"
            }
        )
    }

    val displayBg = MaterialTheme.colorScheme.surfaceContainerHigh

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Calculator", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = {
                        haptics.tap()
                        onOpenDrawer()
                    }) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu")
                    }
                },
                actions = {
                    FilterChip(
                        selected = showScientific,
                        onClick = {
                            haptics.tap()
                            showScientific = !showScientific
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Functions,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text("Sci") },
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    IconButton(onClick = {
                        haptics.tap()
                        showHistory = true
                    }) {
                        Icon(Icons.Default.History, contentDescription = "History")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = displayBg)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Previous fixed-proportion upper area (0.34f) so keypad never resizes, with bigger input font
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.34f)
                    .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                    .background(displayBg)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Upper Scientific Drawer (slides down from TopAppBar)
                AnimatedVisibility(
                    visible = showScientific,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(bottom = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = radianMode,
                                onClick = {
                                    haptics.tap()
                                    onToggleRadianMode()
                                },
                                label = { Text(if (radianMode) "RAD" else "DEG") }
                            )
                            FilterChip(
                                selected = inverseMode,
                                onClick = {
                                    haptics.tap()
                                    inverseMode = !inverseMode
                                },
                                label = { Text("INV") }
                            )
                            if (history.isNotEmpty()) {
                                FilterChip(
                                    selected = false,
                                    onClick = { appendToken(history.first().result) },
                                    label = { Text("ANS") }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (inverseMode) {
                                SciKey("sin⁻¹", buttonShape, Modifier.weight(1f)) { appendToken("asin(") }
                                SciKey("cos⁻¹", buttonShape, Modifier.weight(1f)) { appendToken("acos(") }
                                SciKey("tan⁻¹", buttonShape, Modifier.weight(1f)) { appendToken("atan(") }
                                SciKey("e^", buttonShape, Modifier.weight(1f)) { appendToken("e^(") }
                                SciKey("10^", buttonShape, Modifier.weight(1f)) { appendToken("10^(") }
                            } else {
                                SciKey("sin", buttonShape, Modifier.weight(1f)) { appendToken("sin(") }
                                SciKey("cos", buttonShape, Modifier.weight(1f)) { appendToken("cos(") }
                                SciKey("tan", buttonShape, Modifier.weight(1f)) { appendToken("tan(") }
                                SciKey("ln", buttonShape, Modifier.weight(1f)) { appendToken("ln(") }
                                SciKey("log", buttonShape, Modifier.weight(1f)) { appendToken("log(") }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            SciKey("√", buttonShape, Modifier.weight(1f)) { appendToken("√(") }
                            SciKey("^", buttonShape, Modifier.weight(1f)) { appendToken("^") }
                            SciKey("!", buttonShape, Modifier.weight(1f)) { appendToken("!") }
                            SciKey("π", buttonShape, Modifier.weight(1f)) { appendToken("π") }
                            SciKey("e", buttonShape, Modifier.weight(1f)) { appendToken("e") }
                        }
                    }
                }

                // Expression & Result with larger readable writing font
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.End
                ) {
                    InterceptPlatformTextInput(
                        interceptor = { _, _ -> awaitCancellation() }
                    ) {
                        val exprFontSize = when {
                            showScientific && expression.length > 14 -> 28.sp
                            showScientific -> 36.sp
                            expression.length > 15 -> 40.sp
                            expression.length > 10 -> 50.sp
                            else -> 60.sp
                        }
                        BasicTextField(
                            state = textState,
                            lineLimits = TextFieldLineLimits.SingleLine,
                            textStyle = MaterialTheme.typography.displayLarge.copy(
                                fontSize = exprFontSize,
                                lineHeight = exprFontSize * 1.1f,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.End
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                            decorator = { innerTextField ->
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    if (expression.isEmpty()) {
                                        Text(
                                            text = "0",
                                            style = MaterialTheme.typography.displayLarge.copy(
                                                fontSize = exprFontSize,
                                                lineHeight = exprFontSize * 1.1f,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                                            )
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    Text(
                        text = errorText ?: livePreview,
                        style = if (showScientific) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium.copy(fontSize = 32.sp),
                        color = if (errorText != null) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Fixed 66% Keypad Area
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.66f)
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KeypadRow(
                    modifier = Modifier.weight(1f),
                    buttonShape = buttonShape,
                    keys = listOf(
                        KeySpec("AC", KeyRole.CLEAR) {
                            haptics.heavyTick()
                            textState.edit { replace(0, length, "") }
                            errorText = null
                        },
                        KeySpec("( )", KeyRole.OPERATOR) {
                            haptics.tap()
                            errorText = null
                            textState.insertSmartBracket()
                        },
                        KeySpec("%", KeyRole.OPERATOR) { appendToken("%") },
                        KeySpec("÷", KeyRole.OPERATOR) { appendToken("÷") }
                    )
                )
                KeypadRow(
                    modifier = Modifier.weight(1f),
                    buttonShape = buttonShape,
                    keys = listOf(
                        KeySpec("7", KeyRole.DIGIT) { appendToken("7") },
                        KeySpec("8", KeyRole.DIGIT) { appendToken("8") },
                        KeySpec("9", KeyRole.DIGIT) { appendToken("9") },
                        KeySpec("×", KeyRole.OPERATOR) { appendToken("×") }
                    )
                )
                KeypadRow(
                    modifier = Modifier.weight(1f),
                    buttonShape = buttonShape,
                    keys = listOf(
                        KeySpec("4", KeyRole.DIGIT) { appendToken("4") },
                        KeySpec("5", KeyRole.DIGIT) { appendToken("5") },
                        KeySpec("6", KeyRole.DIGIT) { appendToken("6") },
                        KeySpec("−", KeyRole.OPERATOR) { appendToken("−") }
                    )
                )
                KeypadRow(
                    modifier = Modifier.weight(1f),
                    buttonShape = buttonShape,
                    keys = listOf(
                        KeySpec("1", KeyRole.DIGIT) { appendToken("1") },
                        KeySpec("2", KeyRole.DIGIT) { appendToken("2") },
                        KeySpec("3", KeyRole.DIGIT) { appendToken("3") },
                        KeySpec("+", KeyRole.OPERATOR) { appendToken("+") }
                    )
                )
                // Swapped '.' and '0' as requested!
                KeypadRow(
                    modifier = Modifier.weight(1f),
                    buttonShape = buttonShape,
                    keys = listOf(
                        KeySpec(".", KeyRole.DIGIT) { appendToken(".") },
                        KeySpec("0", KeyRole.DIGIT) { appendToken("0") },
                        KeySpec(
                            label = "⌫",
                            role = KeyRole.BACKSPACE,
                            onLongClick = {
                                haptics.heavyTick()
                                textState.edit { replace(0, length, "") }
                                errorText = null
                            },
                            onClick = {
                                haptics.tap()
                                errorText = null
                                textState.deleteAtCursor()
                            }
                        ),
                        KeySpec("=", KeyRole.EQUALS) { evaluateFinal() }
                    )
                )
            }
        }
    }

    if (showHistory) {
        ModalBottomSheet(onDismissRequest = { showHistory = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Calculation History", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Last 1 year • ${history.size} calculations",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (history.isNotEmpty()) {
                        IconButton(onClick = {
                            haptics.tap()
                            CalcHistoryStore.clear(context)
                            history.clear()
                        }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Clear history")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (history.isEmpty()) {
                    Text(
                        "No calculations in the last 1 year.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(340.dp)) {
                        items(history, key = { it.id }) { item ->
                            val zdt = remember(item.timestampMillis) {
                                Instant.ofEpochMilli(item.timestampMillis).atZone(ZoneId.systemDefault())
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        haptics.tap()
                                        textState.insertAtCursor(item.result)
                                        showHistory = false
                                    }
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp),
                                    horizontalAlignment = Alignment.Start
                                ) {
                                    Text(
                                        item.expression,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "= ${item.result}",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = zdt.format(HistoryDateFormatter),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = zdt.format(HistoryTimeFormatter),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                    )
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

private enum class KeyRole { DIGIT, OPERATOR, CLEAR, BACKSPACE, EQUALS }

private data class KeySpec(
    val label: String,
    val role: KeyRole,
    val onLongClick: (() -> Unit)? = null,
    val onClick: () -> Unit
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeypadRow(
    modifier: Modifier = Modifier,
    buttonShape: CalcButtonShape,
    keys: List<KeySpec>
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        keys.forEach { key ->
            val (bg, fg) = when (key.role) {
                KeyRole.DIGIT -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurface
                KeyRole.OPERATOR -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                KeyRole.CLEAR -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                KeyRole.BACKSPACE -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                KeyRole.EQUALS -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
            }
            val interactionSource = remember { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            val targetPercent = when (buttonShape) {
                CalcButtonShape.PILL -> if (pressed) 26 else 50
                CalcButtonShape.SQUIRCLE -> if (pressed) 18 else 32
                CalcButtonShape.ROUNDED -> if (pressed) 10 else 20
                CalcButtonShape.SQUARE -> if (pressed) 4 else 8
            }
            val cornerPercent by animateIntAsState(
                targetValue = targetPercent,
                animationSpec = tween(durationMillis = 120),
                label = "keySquash"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(percent = cornerPercent))
                    .background(bg)
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = key.onClick,
                        onLongClick = key.onLongClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (key.role == KeyRole.BACKSPACE) {
                    Icon(
                        Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = "Backspace",
                        tint = fg,
                        modifier = Modifier.size(28.dp)
                    )
                } else {
                    Text(
                        text = key.label,
                        fontSize = 31.sp,
                        fontWeight = FontWeight.Medium,
                        color = fg
                    )
                }
            }
        }
    }
}

@Composable
private fun SciKey(
    label: String,
    buttonShape: CalcButtonShape,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val corner = when (buttonShape) {
        CalcButtonShape.PILL -> RoundedCornerShape(50)
        CalcButtonShape.SQUIRCLE -> RoundedCornerShape(14.dp)
        CalcButtonShape.ROUNDED -> RoundedCornerShape(10.dp)
        CalcButtonShape.SQUARE -> RoundedCornerShape(5.dp)
    }
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(corner)
            .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.8f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onTertiaryContainer
        )
    }
}
