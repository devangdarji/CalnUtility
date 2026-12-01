package com.calnutility.app.features.linkrouter

import android.content.ClipboardManager
import android.content.Context
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.calnutility.app.core.haptics.LocalHapticHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkRouterScreen(
    defaultCleanUrl: Boolean,
    onOpenDrawer: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptics = LocalHapticHelper.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val listState = rememberLazyListState()
    var inputUrl by rememberSaveable { mutableStateOf("") }
    var activeRouteUrl by remember { mutableStateOf<String?>(null) }
    var recentLinks by remember { mutableStateOf(RecentLinksStore.load(context)) }

    fun readLatestClipboardUrl(showFeedback: Boolean) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipText = cm?.primaryClip?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)
            ?.coerceToText(context)
            ?.toString()
        val extracted = LinkUrlHelper.extractFirstUrl(clipText)
        if (!extracted.isNullOrBlank()) {
            inputUrl = extracted
            RecentLinksStore.add(context, extracted)
            recentLinks = RecentLinksStore.load(context)
            if (showFeedback) {
                Toast.makeText(context, "Pasted latest copied link", Toast.LENGTH_SHORT).show()
            }
        } else if (showFeedback) {
            if (!clipText.isNullOrBlank()) {
                inputUrl = clipText
                Toast.makeText(context, "Pasted clipboard text", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        delay(220)
        if (inputUrl.isBlank()) {
            readLatestClipboardUrl(showFeedback = false)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                recentLinks = RecentLinksStore.load(context)
                if (inputUrl.isBlank()) {
                    readLatestClipboardUrl(showFeedback = false)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Open Link With", maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "Share Sheet & Clipboard Router",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "Tap Paste Latest for your active clipboard, Open Keyboard to pick from Futo/Gboard's clipboard strip, or tap any recent link below.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            OutlinedTextField(
                value = inputUrl,
                onValueChange = { inputUrl = it },
                leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                trailingIcon = {
                    if (inputUrl.isNotEmpty()) {
                        IconButton(onClick = {
                            haptics.tap()
                            inputUrl = ""
                        }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
                label = { Text("URL") },
                placeholder = { Text("https://...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        haptics.tap()
                        readLatestClipboardUrl(showFeedback = true)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Paste Latest", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        haptics.tap()
                        scope.launch {
                            focusRequester.requestFocus()
                            delay(80)
                            keyboardController?.show()
                            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                            imm?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Keyboard, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Keyboard", maxLines = 1)
                }
            }

            Button(
                onClick = {
                    haptics.heavyTick()
                    val url = LinkUrlHelper.extractFirstUrl(inputUrl) ?: inputUrl.trim()
                    RecentLinksStore.add(context, url)
                    recentLinks = RecentLinksStore.load(context)
                    activeRouteUrl = url
                },
                enabled = inputUrl.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Choose App to Open Link")
            }

            if (recentLinks.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Recent Links (${recentLinks.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    IconButton(onClick = {
                        haptics.tap()
                        RecentLinksStore.clear(context)
                        recentLinks = emptyList()
                    }) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Clear recent links")
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(recentLinks) { link ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptics.tap()
                                    inputUrl = link
                                    activeRouteUrl = link
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = link,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    activeRouteUrl?.let { url ->
        LinkRouterSheet(
            rawUrl = url,
            defaultCleanUrl = defaultCleanUrl,
            onDismiss = {
                activeRouteUrl = null
                recentLinks = RecentLinksStore.load(context)
            }
        )
    }
}
