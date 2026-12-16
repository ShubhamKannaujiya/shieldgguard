package com.example.shieldguard.ui.wireguard

import android.app.Activity
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.shieldguard.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun WireGuardScreen(container: AppContainer, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Disconnected") }

    fun connect() {
        scope.launch {
            status = "Connecting…"
            status = try {
                withContext(Dispatchers.IO) { container.wireGuard.connect(config) }
                "Connected"
            } catch (e: Exception) {
                "Error: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) connect() else status = "VPN permission was denied"
    }

    fun connectWithPermission() {
        val prepare = VpnService.prepare(context)
        if (prepare == null) connect() else permissionLauncher.launch(prepare)
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("WireGuard", style = MaterialTheme.typography.headlineSmall)
        }

        Text(
            "Paste a WireGuard config from your VPN provider or your own server. " +
                "It stays in memory only and is never saved. Android allows one VPN at a time, " +
                "so connecting here turns off the DNS filter.",
            style = MaterialTheme.typography.bodySmall,
        )

        OutlinedTextField(
            value = config,
            onValueChange = { config = it },
            label = { Text("WireGuard config") },
            minLines = 6,
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = { connectWithPermission() },
            enabled = config.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Connect") }

        OutlinedButton(
            onClick = {
                scope.launch {
                    status = try {
                        withContext(Dispatchers.IO) { container.wireGuard.disconnect() }
                        "Disconnected"
                    } catch (e: Exception) {
                        "Error: ${e.message ?: e.javaClass.simpleName}"
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Disconnect") }

        Text("Status: $status")
    }
}
