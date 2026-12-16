package com.example.shieldguard.ui.settings

import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.shieldguard.di.AppContainer
import com.example.shieldguard.network.ShieldVpnService
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    container: AppContainer,
    onOpenWireGuard: () -> Unit,
    onOpenRansomware: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var realtime by remember { mutableStateOf(container.settings.realtimeScanning) }
    var dnsOn by remember { mutableStateOf(container.settings.dnsFilterEnabled) }
    var historyCleared by remember { mutableStateOf(false) }

    val vpnPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            dnsOn = true
            container.settings.dnsFilterEnabled = true
            startDnsFilter(context)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)

        ToggleCard(
            title = "Real-time app scanning",
            description = "Scan newly installed apps automatically and alert on risky ones.",
            checked = realtime,
            onChange = {
                realtime = it
                container.settings.realtimeScanning = it
            },
        )

        ToggleCard(
            title = "DNS filter (blocks known bad domains)",
            description = "Routes DNS through ShieldGuard. Turning this on asks Android for VPN permission. Only one VPN can run at a time.",
            checked = dnsOn,
            onChange = { wantOn ->
                if (wantOn) {
                    val prepare = VpnService.prepare(context)
                    if (prepare == null) {
                        dnsOn = true
                        container.settings.dnsFilterEnabled = true
                        startDnsFilter(context)
                    } else {
                        vpnPermission.launch(prepare)
                    }
                } else {
                    dnsOn = false
                    container.settings.dnsFilterEnabled = false
                    stopDnsFilter(context)
                }
            },
        )

        OutlinedButton(onClick = onOpenWireGuard, modifier = Modifier.fillMaxWidth()) {
            Text("WireGuard VPN")
        }

        OutlinedButton(onClick = onOpenRansomware, modifier = Modifier.fillMaxWidth()) {
            Text("Ransomware recovery checklist")
        }

        OutlinedButton(onClick = { requestCallScreeningRole(context) }, modifier = Modifier.fillMaxWidth()) {
            Text("Make ShieldGuard the call screener")
        }

        OutlinedButton(
            onClick = {
                scope.launch {
                    container.history.clear()
                    historyCleared = true
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Clear scan history")
        }
        if (historyCleared) Text("History cleared.")

        Text(
            "Version 0.1.0. Scan history is encrypted on this device. Cloud lookups only run if you configure a backend.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun ToggleCard(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}

private fun startDnsFilter(context: Context) {
    context.startService(Intent(context, ShieldVpnService::class.java))
}

private fun stopDnsFilter(context: Context) {
    context.startService(Intent(context, ShieldVpnService::class.java).setAction(ShieldVpnService.ACTION_STOP))
}

/** Opens the system prompt that makes ShieldGuard the call screening app. */
private fun requestCallScreeningRole(context: Context) {
    val roles = context.getSystemService(RoleManager::class.java)
    if (roles.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) && !roles.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) {
        context.startActivity(roles.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
    }
}
