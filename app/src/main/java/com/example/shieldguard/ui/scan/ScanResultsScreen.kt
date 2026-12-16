package com.example.shieldguard.ui.scan

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.shieldguard.core.model.AppScanReport
import com.example.shieldguard.core.model.ThreatLevel
import com.example.shieldguard.di.AppContainer
import com.example.shieldguard.scanner.FileScanner
import com.example.shieldguard.ui.components.AppIcon
import com.example.shieldguard.ui.components.GhostButton
import com.example.shieldguard.ui.components.GlassCard
import com.example.shieldguard.ui.components.IconBadge
import com.example.shieldguard.ui.components.InfoRow
import com.example.shieldguard.ui.components.ScreenHeader
import com.example.shieldguard.ui.components.SectionLabel
import com.example.shieldguard.ui.components.StatusPill
import com.example.shieldguard.ui.theme.DangerBrush
import com.example.shieldguard.ui.theme.Palette
import com.example.shieldguard.ui.theme.color

@Composable
fun ScanResultsScreen(container: AppContainer, onBack: () -> Unit) {
    val result by container.lastQuickScan.collectAsState()
    val context = LocalContext.current
    var flaggedOnly by remember { mutableStateOf(false) }

    val r = result
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            ScreenHeader(
                title = "Scan results",
                subtitle = if (r == null) null else if (r.full) "Full scan" else "Quick scan",
                onBack = onBack,
            )
        }

        if (r == null) {
            item {
                GlassCard { Text("No scan yet. Run a scan from Home.", color = Palette.Muted) }
            }
            return@LazyColumn
        }

        val flagged = r.apps.count { it.level != ThreatLevel.SAFE }
        item {
            GlassCard {
                InfoRow("Apps scanned", r.apps.size.toString())
                InfoRow("Apps flagged", flagged.toString(), if (flagged == 0) Palette.Safe else Palette.Warning)
                if (r.full) {
                    InfoRow("Files scanned", if (r.storageSkipped) "Skipped" else r.filesScanned.toString())
                    InfoRow(
                        "File threats",
                        r.fileThreats.size.toString(),
                        if (r.fileThreats.isEmpty()) Palette.Safe else Palette.Critical,
                    )
                }
                InfoRow("Wi-Fi", if (r.wifi.connected) r.wifi.security.name else "Not connected")
                InfoRow("Rooted", if (r.rooted) "Yes" else "No", if (r.rooted) Palette.Critical else Palette.Safe)
                InfoRow("Patch age", r.patchAgeDays?.let { "$it days" } ?: "Unknown")
            }
        }

        if (r.fileThreats.isNotEmpty()) {
            item { SectionLabel("Infected files") }
            items(r.fileThreats, key = { "file-" + it.name }) { file -> FileThreatCard(file) }
        }

        item { SectionLabel("Apps") }
        item {
            GhostButton(
                text = if (flaggedOnly) "Showing flagged apps · tap for all" else "Showing all apps · tap for flagged",
                onClick = { flaggedOnly = !flaggedOnly },
                tint = Palette.Violet,
            )
        }

        val shown = if (flaggedOnly) r.apps.filter { it.level != ThreatLevel.SAFE } else r.apps
        if (shown.isEmpty()) {
            item { GlassCard { Text("Nothing flagged. Your apps look clean.", color = Palette.Safe) } }
        }
        items(shown, key = { it.packageName }) { app ->
            AppCard(app, onUninstall = { requestUninstall(context, app.packageName) })
        }
    }
}

@Composable
private fun FileThreatCard(file: FileScanner.FileVerdict) {
    GlassCard(borderBrush = DangerBrush) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(Icons.Filled.BugReport, Palette.Critical)
            Column(Modifier.weight(1f)) {
                Text(file.threatName.orEmpty(), color = Palette.Critical, fontWeight = FontWeight.Bold)
                Text(
                    file.name,
                    color = Palette.Muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            "Delete this file with your file manager.",
            color = Palette.Muted,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun AppCard(app: AppScanReport, onUninstall: () -> Unit) {
    val levelColor = app.level.color()
    GlassCard(borderBrush = if (app.level == ThreatLevel.CRITICAL) DangerBrush else null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppIcon(app.packageName)
            Column(Modifier.weight(1f)) {
                Text(
                    app.label,
                    fontWeight = FontWeight.Bold,
                    color = Palette.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    app.packageName + if (app.isSystemApp) " · system" else "",
                    color = Palette.Muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${app.riskScore}", color = levelColor, fontWeight = FontWeight.Black, fontSize = 22.sp)
                Text("risk", color = Palette.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (app.findings.isEmpty()) {
            StatusPill("NO RISK INDICATORS", Palette.Safe)
        } else {
            app.findings.forEach { finding ->
                Column {
                    Text(finding.title, color = Palette.Text, fontWeight = FontWeight.SemiBold)
                    Text(finding.detail, color = Palette.Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (app.level != ThreatLevel.SAFE && !app.isSystemApp) {
            GhostButton("Uninstall", onClick = onUninstall, icon = Icons.Filled.Delete, tint = Palette.Critical)
        }
    }
}

/** Uses the system uninstall dialog. ShieldGuard cannot remove apps silently. */
private fun requestUninstall(context: Context, packageName: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")))
    }
}
