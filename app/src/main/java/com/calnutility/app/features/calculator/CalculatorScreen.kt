package com.calnutility.app.features.calculator

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class CalcHistoryItem(
    val expression: String,
    val result: String
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CalculatorScreen(
    radianMode: Boolean,
    hapticEnabled: Boolean,
    onToggleRadianMode: () -> Unit,
    onOpenDrawer: () -> Unit
) {
    var expression by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showScientific by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    val history = remember { mutableStateListOf<CalcHistoryItem>() }

    val haptic = LocalHapticFeedback.current
    fun buzz() {
        if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    val livePreview = remember(expression, radianMode) {
        if (expression.isBlank()) ""
        else ExpressionEvaluator.evaluate(expression, radianMode)
            .map { ExpressionEvaluator.formatResult(it) }
            .getOrElse { "" }
    }

    fun appendToken(token: String) {
        buzz()
        errorText = null
        expression += token
    }

    fun evaluateFinal() {
        buzz()
        if (expression.isBlank()) return
        ExpressionEvaluator.evaluate(expression, radianMode).fold(
            onSuccess = { value ->
                val formatted = ExpressionEvaluator.formatResult(value)
                history.add(0, CalcHistoryItem(expression, formatted))
                expression = formatted
                errorText = null
            },
            onFailure = {
                errorText = it.message ?: "Error"
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Calculator") },
                navigationIcon = {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu")
                    }
                },
                actions = {
                    FilterChip(
                        selected = radianMode,
                        onClick = {
                            buzz()
                            onToggleRadianMode()
                        },
                        label = { Text(if (radianMode) "RAD" else "DEG") },
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    IconButton(onClick = { showHistory = true }) {
                        Icon(Icons.Default.History, contentDescription = "History")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Bottom
        ) {
            // Display card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.Bottom,
                    horizontalAlignment = Alignment.End
                ) {
                    val exprScroll = rememberScrollState()
                    Text(
                        text = expression.ifEmpty { "0" },
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = if (expression.length > 14) 34.sp else 48.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        textAlign = TextAlign.End,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(exprScroll)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = errorText ?: livePreview,
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (errorText != null) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Scientific toggle + ANS + Backspace row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = { showScientific = !showScientific },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (showScientific) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(if (showScientific) "Hide Sci" else "Scientific")
                    }

                    if (history.isNotEmpty()) {
                        FilterChip(
                            selected = false,
                            onClick = { appendToken(history.first().result) },
                            label = { Text("ANS") }
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .combinedClickable(
                            onClick = {
                                buzz()
                                if (expression.isNotEmpty()) {
                                    expression = expression.dropLast(1)
                                    errorText = null
                                }
                            },
                            onLongClick = {
                                buzz()
                                expression = ""
                                errorText = null
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Backspace (hold to clear)")
                }
            }

            AnimatedVisibility(visible = showScientific) {
                Column(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SciKey("sin", Modifier.weight(1f)) { appendToken("sin(") }
                        SciKey("cos", Modifier.weight(1f)) { appendToken("cos(") }
                        SciKey("tan", Modifier.weight(1f)) { appendToken("tan(") }
                        SciKey("ln", Modifier.weight(1f)) { appendToken("ln(") }
                        SciKey("log", Modifier.weight(1f)) { appendToken("log(") }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SciKey("√", Modifier.weight(1f)) { appendToken("√(") }
                        SciKey("^", Modifier.weight(1f)) { appendToken("^") }
                        SciKey("!", Modifier.weight(1f)) { appendToken("!") }
                        SciKey("π", Modifier.weight(1f)) { appendToken("π") }
                        SciKey("e", Modifier.weight(1f)) { appendToken("e") }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Main keypad
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                KeypadRow(
                    listOf(
                        KeySpec("AC", KeyRole.CLEAR) {
                            buzz()
                            expression = ""
                            errorText = null
                        },
                        KeySpec("( )", KeyRole.OPERATOR) {
                            val open = expression.count { it == '(' }
                            val close = expression.count { it == ')' }
                            val next = if (open > close && expression.lastOrNull()?.let { it.isDigit() || it == ')' || it == 'π' || it == 'e' } == true) ")" else "("
                            appendToken(next)
                        },
                        KeySpec("%", KeyRole.OPERATOR) { appendToken("%") },
                        KeySpec("÷", KeyRole.OPERATOR) { appendToken("÷") }
                    )
                )
                KeypadRow(
                    listOf(
                        KeySpec("7", KeyRole.DIGIT) { appendToken("7") },
                        KeySpec("8", KeyRole.DIGIT) { appendToken("8") },
                        KeySpec("9", KeyRole.DIGIT) { appendToken("9") },
                        KeySpec("×", KeyRole.OPERATOR) { appendToken("×") }
                    )
                )
                KeypadRow(
                    listOf(
                        KeySpec("4", KeyRole.DIGIT) { appendToken("4") },
                        KeySpec("5", KeyRole.DIGIT) { appendToken("5") },
                        KeySpec("6", KeyRole.DIGIT) { appendToken("6") },
                        KeySpec("−", KeyRole.OPERATOR) { appendToken("−") }
                    )
                )
                KeypadRow(
                    listOf(
                        KeySpec("1", KeyRole.DIGIT) { appendToken("1") },
                        KeySpec("2", KeyRole.DIGIT) { appendToken("2") },
                        KeySpec("3", KeyRole.DIGIT) { appendToken("3") },
                        KeySpec("+", KeyRole.OPERATOR) { appendToken("+") }
                    )
                )
                KeypadRow(
                    listOf(
                        KeySpec("00", KeyRole.DIGIT) { appendToken("00") },
                        KeySpec("0", KeyRole.DIGIT) { appendToken("0") },
                        KeySpec(".", KeyRole.DIGIT) { appendToken(".") },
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
                    Text("Calculation History", style = MaterialTheme.typography.titleLarge)
                    if (history.isNotEmpty()) {
                        IconButton(onClick = { history.clear() }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Clear history")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (history.isEmpty()) {
                    Text(
                        "No calculations yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(300.dp)) {
                        items(history) { item ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        expression = item.result
                                        showHistory = false
                                    }
                                    .padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    item.expression,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "= ${item.result}",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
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

private enum class KeyRole { DIGIT, OPERATOR, CLEAR, EQUALS }

private data class KeySpec(
    val label: String,
    val role: KeyRole,
    val onClick: () -> Unit
)

@Composable
private fun KeypadRow(keys: List<KeySpec>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        keys.forEach { key ->
            val (bg, fg) = when (key.role) {
                KeyRole.DIGIT -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f) to MaterialTheme.colorScheme.onSurface
                KeyRole.OPERATOR -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                KeyRole.CLEAR -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                KeyRole.EQUALS -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(64.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .clickable(onClick = key.onClick),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = key.label,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Medium,
                    color = fg
                )
            }
        }
    }
}

@Composable
private fun SciKey(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onTertiaryContainer
        )
    }
}
