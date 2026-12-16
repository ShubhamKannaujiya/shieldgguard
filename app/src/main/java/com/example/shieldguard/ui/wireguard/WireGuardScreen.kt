package com.example.shieldguard.ui.wireguard

import android.app.Activity
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.shieldguard.di.AppContainer
import com.example.shieldguard.ui.components.GhostButton
import com.example.shieldguard.ui.components.GlassCard
import com.example.shieldguard.ui.components.GradientButton
import com.example.shieldguard.ui.components.ScreenHeader
import com.example.shieldguard.ui.components.StatusPill
import com.example.shieldguard.ui.theme.Palette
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
            } catch (e: Throwable) {
                "Error: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) connect() else status = "VPN permission was denied"
    }

    fun connectWithPermission() {
        val prepare = runCatching { VpnService.prepare(context) }.getOrNull()
        if (prepare == null) connect() else permissionLauncher.launch(prepare)
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenHeader("WireGuard VPN", "Hide your IP address", onBack = onBack)

        GlassCard {
            Text("Why this needs a server", fontWeight = FontWeight.Bold, color = Palette.Text)
            Text(
                "To hide your IP, your traffic must exit from another machine. Use a WireGuard server you " +
                    "own (a small cloud VPS works) or a provider that gives WireGuard configs. Paste the " +
                    ".conf text below. It stays in memory only and is never saved. Android runs one VPN at a " +
                    "time, so this turns off the Private DNS shield.",
                color = Palette.Muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        OutlinedTextField(
            value = config,
            onValueChange = { config = it },
            label = { Text("WireGuard config") },
            placeholder = { Text("[Interface] … [Peer] …") },
            minLines = 7,
            shape = RoundedCornerShape(18.dp),
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = Palette.Text),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Palette.Cyan,
                unfocusedBorderColor = Palette.Muted.copy(alpha = 0.4f),
                focusedLabelColor = Palette.Cyan,
                unfocusedLabelColor = Palette.Muted,
                cursorColor = Palette.Cyan,
                focusedTextColor = Palette.Text,
                unfocusedTextColor = Palette.Text,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        GradientButton(
            "Connect",
            onClick = { connectWithPermission() },
            enabled = config.isNotBlank(),
            icon = Icons.Filled.Link,
        )
        GhostButton(
            "Disconnect",
            onClick = {
                scope.launch {
                    status = try {
                        withContext(Dispatchers.IO) { container.wireGuard.disconnect() }
                        "Disconnected"
                    } catch (e: Throwable) {
                        "Error: ${e.message ?: e.javaClass.simpleName}"
                    }
                }
            },
            icon = Icons.Filled.LinkOff,
            tint = Palette.Muted,
        )

        val color = when {
            status == "Connected" -> Palette.Safe
            status.startsWith("Error") || status.contains("denied") -> Palette.Critical
            else -> Palette.Muted
        }
        StatusPill(status.uppercase(), color)
    }
}
