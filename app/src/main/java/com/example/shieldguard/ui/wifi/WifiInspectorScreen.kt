package com.example.shieldguard.ui.wifi

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.shieldguard.di.AppContainer
import com.example.shieldguard.network.WifiInspector.WifiReport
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
            report = withContext(Dispatchers.IO) { container.wifiInspector.inspect() }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Wi-Fi inspector", style = MaterialTheme.typography.headlineSmall)

        if (!hasLocation) {
            Text(
                "Location permission is required by Android to read the network name and security type. " +
                    "ShieldGuard does not track your location.",
            )
            Button(onClick = { requestLocation.launch(Manifest.permission.ACCESS_FINE_LOCATION) }) {
                Text("Grant location")
            }
            return@Column
        }

        val r = report
        if (r == null) {
            Text("Inspecting…")
            return@Column
        }

        if (!r.connected) {
            Text("Not connected to Wi-Fi. Mobile data is not inspected here.")
        } else {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    InfoRow("Network", r.ssid ?: "Unknown (location off?)")
                    InfoRow("BSSID", r.bssid ?: "—")
                    InfoRow("Security", r.security.name)
                    InfoRow("IP address", r.ipAddress ?: "—")
                    InfoRow("DNS", r.dnsServers.joinToString().ifEmpty { "—" })
                    InfoRow("Captive portal", if (r.captivePortal) "Yes" else "No")
                    InfoRow("Gateway MAC", r.gatewayMac ?: "—")
                    InfoRow("Wi-Fi risk", "${r.risk} / 100")
                }
            }
            r.findings.forEach { f ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(f.title, fontWeight = FontWeight.SemiBold)
                        Text(f.detail, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        Button(onClick = { refresh++ }) { Text("Re-check") }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}
