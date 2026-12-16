package com.example.shieldguard.ui.wifi

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.shieldguard.core.model.Severity
import com.example.shieldguard.di.AppContainer
import com.example.shieldguard.network.WifiInspector
import com.example.shieldguard.network.WifiInspector.WifiReport
import com.example.shieldguard.ui.components.GhostButton
import com.example.shieldguard.ui.components.GlassCard
import com.example.shieldguard.ui.components.GradientButton
import com.example.shieldguard.ui.components.IconBadge
import com.example.shieldguard.ui.components.InfoRow
import com.example.shieldguard.ui.components.ScreenHeader
import com.example.shieldguard.ui.components.StatusPill
import com.example.shieldguard.ui.theme.DangerBrush
import com.example.shieldguard.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun WifiInspectorScreen(container: AppContainer) {
    val context = LocalContext.current
    var hasLocation by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var report by remember { mutableStateOf<WifiReport?>(null) }
    var refresh by remember { mutableIntStateOf(0) }

    val requestLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasLocation = granted
    }

    LaunchedEffect(hasLocation, refresh) {
        if (hasLocation) {
            report = null
            report = withContext(Dispatchers.IO) {
                runCatching { container.wifiInspector.inspect() }.getOrElse { container.wifiInspector.unavailable() }
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ScreenHeader("Wi-Fi inspector", "Is this network safe to use?")

        if (!hasLocation) {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    IconBadge(Icons.Filled.LocationOn, Palette.Cyan)
                    Text(
                        "Android only shares the network name and security type with apps that have " +
                            "location permission. ShieldGuard never tracks or stores your location.",
                        color = Palette.Muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            GradientButton(
                "Grant location",
                onClick = { requestLocation.launch(Manifest.permission.ACCESS_FINE_LOCATION) },
                icon = Icons.Filled.LocationOn,
            )
            return@Column
        }

        val r = report
        if (r == null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(color = Palette.Cyan)
                Text("Inspecting network…", color = Palette.Muted)
            }
            return@Column
        }

        if (!r.connected) {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    IconBadge(Icons.Filled.WifiOff, Palette.Muted)
                    Text("Not connected to Wi-Fi. Mobile data isn't inspected here.", color = Palette.Muted)
                }
            }
        } else {
            val safe = r.findings.none { it.severity >= Severity.MEDIUM }
            GlassCard(borderBrush = if (safe) null else DangerBrush) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    IconBadge(Icons.Filled.Wifi, if (safe) Palette.Safe else Palette.Critical, size = 52.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            r.ssid ?: "Hidden network",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Palette.Text,
                        )
                        StatusPill(securityLabel(r.security), if (safe) Palette.Safe else Palette.Critical)
                    }
                }
            }
            GlassCard {
                InfoRow("BSSID", r.bssid ?: "—")
                InfoRow("IP address", r.ipAddress ?: "—")
                InfoRow("DNS", r.dnsServers.joinToString().ifEmpty { "—" })
                InfoRow("Captive portal", if (r.captivePortal) "Yes" else "No")
                InfoRow("Gateway MAC", r.gatewayMac ?: "Hidden by Android")
                InfoRow(
                    "Risk",
                    "${r.risk} / 100",
                    if (r.risk >= 50) Palette.Critical else if (r.risk > 0) Palette.Warning else Palette.Safe,
                )
            }
            r.findings.forEach { f ->
                GlassCard(borderBrush = if (f.severity >= Severity.HIGH) DangerBrush else null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconBadge(Icons.Filled.Warning, if (f.severity >= Severity.HIGH) Palette.Critical else Palette.Warning)
                        Column(Modifier.weight(1f)) {
                            Text(f.title, fontWeight = FontWeight.Bold, color = Palette.Text)
                            Text(f.detail, color = Palette.Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        GhostButton("Re-check", onClick = { refresh++ }, icon = Icons.Filled.Refresh)
    }
}

private fun securityLabel(security: WifiInspector.Security): String = when (security) {
    WifiInspector.Security.OPEN -> "OPEN · UNENCRYPTED"
    WifiInspector.Security.WEP -> "WEP · BROKEN"
    WifiInspector.Security.WPA -> "WPA · OUTDATED"
    WifiInspector.Security.WPA2 -> "WPA2 · SECURE"
    WifiInspector.Security.WPA3 -> "WPA3 · STRONG"
    WifiInspector.Security.UNKNOWN -> "SECURITY UNKNOWN"
}
