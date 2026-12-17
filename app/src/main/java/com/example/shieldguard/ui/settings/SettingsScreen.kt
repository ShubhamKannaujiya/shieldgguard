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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.shieldguard.di.AppContainer
import com.example.shieldguard.network.ShieldVpnService
import com.example.shieldguard.ui.components.GlassCard
import com.example.shieldguard.ui.components.IconBadge
import com.example.shieldguard.ui.components.ScreenHeader
import com.example.shieldguard.ui.components.SectionLabel
import com.example.shieldguard.ui.components.shieldSwitchColors
import com.example.shieldguard.ui.theme.AccentBrush
import com.example.shieldguard.ui.theme.Palette
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    container: AppContainer,
    onOpenWireGuard: () -> Unit,
    onOpenRansomware: () -> Unit,
    onOpenQuarantine: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var realtime by remember { mutableStateOf(container.settings.realtimeScanning) }
    var dnsOn by remember { mutableStateOf(container.settings.dnsFilterEnabled) }
    var note by remember { mutableStateOf<String?>(null) }

    fun enableDns() {
        dnsOn = startDnsShield(context)
        container.settings.dnsFilterEnabled = dnsOn
        if (!dnsOn) note = "Couldn't start the DNS shield. Try again."
    }

    val vpnPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) enableDns() else note = "VPN permission was denied."
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenHeader("Settings", "Protection and privacy controls")

        SectionLabel("Protection")
        ToggleCard(
            icon = Icons.Filled.Shield,
            tint = Palette.Cyan,
            title = "Real-time app scanning",
            description = "Scan each newly installed app and alert you if it looks risky.",
            checked = realtime,
            onChange = {
                realtime = it
                container.settings.realtimeScanning = it
            },
        )

        ToggleCard(
            icon = Icons.Filled.Dns,
            tint = Palette.Violet,
            title = "Private DNS shield",
            description = "No-server VPN. Encrypts every DNS lookup and blocks trackers, ad servers and known-bad sites on this phone.",
            checked = dnsOn,
            onChange = { wantOn ->
                note = null
                if (wantOn) {
                    val prepare = runCatching { VpnService.prepare(context) }.getOrNull()
                    if (prepare == null) enableDns() else vpnPermission.launch(prepare)
                } else {
                    dnsOn = false
                    container.settings.dnsFilterEnabled = false
                    stopDnsShield(context)
                }
            },
        )
        note?.let { Text(it, color = Palette.Warning, style = MaterialTheme.typography.bodySmall) }

        GlassCard(borderBrush = AccentBrush) {
            Text("What the no-server VPN does", fontWeight = FontWeight.Bold, color = Palette.Text)
            Bullet("Hides the sites you visit from your ISP and Wi-Fi owner (DNS over HTTPS).")
            Bullet("Blocks ad and tracking domains for every app, on the phone.")
            Bullet("Doesn't hide your IP address. Sites still see it. For that you need a VPN server (WireGuard below) or Tor.")
            Bullet("If Android's Private DNS is set to a hostname, or Chrome's Secure DNS is on, those lookups skip the shield.")
        }

        SectionLabel("More")
        NavCard(Icons.Filled.Lock, Palette.Critical, "Quarantine", "Locked infected files: restore or delete", onOpenQuarantine)
        NavCard(Icons.Filled.VpnKey, Palette.Cyan, "WireGuard VPN", "Hide your IP with your own server", onOpenWireGuard)
        NavCard(Icons.Filled.HealthAndSafety, Palette.Warning, "Ransomware recovery", "Step-by-step checklist", onOpenRansomware)
        NavCard(Icons.Filled.Phone, Palette.Safe, "Call screening", "Block premium-rate and spam numbers") {
            requestCallScreeningRole(context)
        }
        NavCard(Icons.Filled.DeleteSweep, Palette.Critical, "Clear scan history", "Delete stored scan records") {
            scope.launch {
                note = runCatching { container.history.clear() }
                    .fold(onSuccess = { "History cleared." }, onFailure = { "Couldn't clear history." })
            }
        }

        Text(
            "ShieldGuard 0.2.0 · Scan history is encrypted on this device. Nothing is uploaded.",
            color = Palette.Muted,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Bullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("•", color = Palette.Cyan, fontWeight = FontWeight.Bold)
        Text(text, color = Palette.Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ToggleCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconBadge(icon, tint)
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, color = Palette.Text)
                Text(description, color = Palette.Muted, style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = checked, onCheckedChange = onChange, colors = shieldSwitchColors())
        }
    }
}

@Composable
private fun NavCard(icon: ImageVector, tint: Color, title: String, subtitle: String, onClick: () -> Unit) {
    GlassCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconBadge(icon, tint)
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, color = Palette.Text)
                Text(subtitle, color = Palette.Muted, style = MaterialTheme.typography.bodySmall)
            }
            Text("›", color = Palette.Muted, fontSize = 28.sp)
        }
    }
}

private fun startDnsShield(context: Context): Boolean = runCatching {
    context.startService(Intent(context, ShieldVpnService::class.java))
}.isSuccess

private fun stopDnsShield(context: Context) {
    runCatching {
        context.startService(Intent(context, ShieldVpnService::class.java).setAction(ShieldVpnService.ACTION_STOP))
    }
}

/** Opens the system prompt that makes ShieldGuard the call screening app. */
private fun requestCallScreeningRole(context: Context) {
    runCatching {
        val roles = context.getSystemService(RoleManager::class.java) ?: return
        if (roles.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) && !roles.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) {
            context.startActivity(roles.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
        }
    }
}
