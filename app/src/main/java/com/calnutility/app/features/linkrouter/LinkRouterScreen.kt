package com.calnutility.app.features.linkrouter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkRouterScreen(
    defaultCleanUrl: Boolean,
    onOpenDrawer: () -> Unit
) {
    var inputUrl by remember { mutableStateOf("https://example.com/?utm_source=share&utm_medium=android") }
    var activeRouteUrl by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Open Link With") },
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
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "How to use from any app",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "Tap Share in any app (YouTube, Chrome, Instagram, WhatsApp, etc.) and select \"Open Link With…\" (CalnUtility). It extracts the URL, strips tracking parameters, and lets you choose any compatible app.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            OutlinedTextField(
                value = inputUrl,
                onValueChange = { inputUrl = it },
                leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                label = { Text("Paste or test any URL") },
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    activeRouteUrl = LinkUrlHelper.extractFirstUrl(inputUrl) ?: inputUrl.trim()
                },
                enabled = inputUrl.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Choose App to Open Link")
            }
        }
    }

    activeRouteUrl?.let { url ->
        LinkRouterSheet(
            rawUrl = url,
            defaultCleanUrl = defaultCleanUrl,
            onDismiss = { activeRouteUrl = null }
        )
    }
}
