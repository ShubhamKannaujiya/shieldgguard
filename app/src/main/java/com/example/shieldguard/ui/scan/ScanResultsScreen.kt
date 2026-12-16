package com.example.shieldguard.ui.scan

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.shieldguard.core.model.AppScanReport
import com.example.shieldguard.core.model.ThreatLevel
import com.example.shieldguard.di.AppContainer
import com.example.shieldguard.ui.theme.color

@Composable
fun ScanResultsScreen(container: AppContainer, onBack: () -> Unit) {
    val result by container.lastQuickScan.collectAsState()
    val context = LocalContext.current

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Scan results", style = MaterialTheme.typography.headlineSmall)
        }

        val r = result
        if (r == null) {
            Text("No scan yet. Run a quick scan from Home.")
            return@Column
        }

        val flagged = r.apps.count { it.level != ThreatLevel.SAFE }
        Text(
            "${r.apps.size} user apps · $flagged flagged · Wi-Fi: ${r.wifi.security}",
            style = MaterialTheme.typography.bodyMedium,
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(r.apps, key = { it.packageName }) { app ->
                AppCard(app, onUninstall = { requestUninstall(context, app.packageName) })
            }
        }
    }
}

@Composable
private fun AppCard(app: AppScanReport, onUninstall: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(app.label, fontWeight = FontWeight.SemiBold)
                    Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    "${app.riskScore}",
                    color = app.level.color(),
                    fontWeight = FontWeight.Bold,
                )
            }
            if (app.findings.isEmpty()) {
                Text("No risk indicators", style = MaterialTheme.typography.bodySmall)
            }
            app.findings.forEach { finding ->
                Text("${finding.title}: ${finding.detail}", style = MaterialTheme.typography.bodySmall)
            }
            if (app.level != ThreatLevel.SAFE) {
                OutlinedButton(onClick = onUninstall) { Text("Uninstall") }
            }
        }
    }
}

/** Uses the system uninstall dialog. ShieldGuard cannot remove apps silently. */
private fun requestUninstall(context: Context, packageName: String) {
    context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")))
}
