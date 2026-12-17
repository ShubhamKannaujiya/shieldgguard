package com.example.shieldguard.ui.scan

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.RemoveModerator
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.shieldguard.core.isMalware
import com.example.shieldguard.core.model.AppScanReport
import com.example.shieldguard.core.model.Severity
import com.example.shieldguard.core.model.ThreatLevel
import com.example.shieldguard.di.AppContainer
import com.example.shieldguard.scanner.FileScanner
import com.example.shieldguard.scanner.PackageQueries
import com.example.shieldguard.ui.components.AppIcon
import com.example.shieldguard.ui.components.GhostButton
import com.example.shieldguard.ui.components.GlassCard
import com.example.shieldguard.ui.components.GradientButton
import com.example.shieldguard.ui.components.IconBadge
import com.example.shieldguard.ui.components.InfoRow
import com.example.shieldguard.ui.components.ScreenHeader
import com.example.shieldguard.ui.components.SectionLabel
import com.example.shieldguard.ui.components.StatusPill
import com.example.shieldguard.ui.theme.DangerBrush
import com.example.shieldguard.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class Filter(val label: String) { REVIEW("To review"), ALL("All apps"), TRUSTED("Trusted") }

private enum class Verdict(val label: String, val color: Color) {
    MALWARE("MALWARE", Palette.Critical),
    HIGH("HIGH RISK", Palette.Critical),
    REVIEW("REVIEW", Palette.Warning),
    SAFE("SAFE", Palette.Safe),
    TRUSTED("TRUSTED", Palette.Cyan),
}

private fun verdictOf(app: AppScanReport, trusted: Set<String>): Verdict = when {
    app.isMalware() -> Verdict.MALWARE
    app.packageName in trusted -> Verdict.TRUSTED
    app.level == ThreatLevel.CRITICAL -> Verdict.HIGH
    app.level == ThreatLevel.WARNING -> Verdict.REVIEW
    else -> Verdict.SAFE
}

@Composable
fun ScanResultsScreen(container: AppContainer, onBack: () -> Unit) {
    val result by container.lastQuickScan.collectAsState()
    val trusted by container.trustedApps.collectAsState()
    val context = LocalContext.current
    var filter by remember { mutableStateOf(Filter.REVIEW) }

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
            item { GlassCard { Text("No scan yet. Run a scan from Home.", color = Palette.Muted) } }
            return@LazyColumn
        }

        val verdicts = r.apps.associate { it.packageName to verdictOf(it, trusted) }
        val malware = r.apps.count { verdicts[it.packageName] == Verdict.MALWARE }
        val review = r.apps.count { verdicts[it.packageName] == Verdict.HIGH || verdicts[it.packageName] == Verdict.REVIEW }
        val trustedCount = r.apps.count { verdicts[it.packageName] == Verdict.TRUSTED }

        item {
            GlassCard {
                InfoRow("Apps scanned", r.apps.size.toString())
                InfoRow("Malware", (malware + r.fileThreats.size).toString(), if (malware + r.fileThreats.size == 0) Palette.Safe else Palette.Critical)
                InfoRow("Apps to review", review.toString(), if (review == 0) Palette.Safe else Palette.Warning)
                InfoRow("Trusted by you", trustedCount.toString(), Palette.Cyan)
                if (r.full) InfoRow("Files scanned", if (r.storageSkipped) "Skipped" else r.filesScanned.toString())
                InfoRow("Wi-Fi", if (r.wifi.connected) r.wifi.security.name else "Not checked")
                InfoRow("Patch age", r.patchAgeDays?.let { "$it days" } ?: "Unknown")
            }
        }

        if (r.fileThreats.isNotEmpty()) {
            item { SectionLabel("Infected files") }
            items(r.fileThreats, key = { "file-" + it.name }) { file ->
                FileThreatCard(container, file)
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Filter.entries.forEach { f ->
                    val count = when (f) {
                        Filter.REVIEW -> malware + review
                        Filter.ALL -> r.apps.size
                        Filter.TRUSTED -> trustedCount
                    }
                    FilterChip("${f.label} ($count)", selected = filter == f, modifier = Modifier.weight(1f)) {
                        filter = f
                    }
                }
            }
        }

        val shown = r.apps.filter { app ->
            when (filter) {
                Filter.REVIEW -> verdicts[app.packageName] in setOf(Verdict.MALWARE, Verdict.HIGH, Verdict.REVIEW)
                Filter.ALL -> true
                Filter.TRUSTED -> verdicts[app.packageName] == Verdict.TRUSTED
            }
        }
        if (shown.isEmpty()) {
            item {
                GlassCard {
                    Text(
                        when (filter) {
                            Filter.REVIEW -> "Nothing left to review. Nice."
                            Filter.TRUSTED -> "You haven't trusted any apps yet."
                            Filter.ALL -> "No apps scanned."
                        },
                        color = Palette.Safe,
                    )
                }
            }
        }
        items(shown, key = { it.packageName }) { app ->
            AppCard(
                app = app,
                verdict = verdicts.getValue(app.packageName),
                onTrust = { container.setTrusted(app.packageName, it) },
                onUninstall = { requestUninstall(context, app.packageName) },
            )
        }
    }
}

@Composable
private fun FilterChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .height(42.dp)
            .clip(shape)
            .background(if (selected) Palette.Violet.copy(alpha = 0.35f) else Palette.SurfaceHigh)
            .border(1.dp, if (selected) Palette.Violet else Color.White.copy(alpha = 0.08f), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (selected) Palette.Text else Palette.Muted,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun FileThreatCard(container: AppContainer, file: FileScanner.FileVerdict) {
    val scope = rememberCoroutineScope()
    var message by remember(file.name) { mutableStateOf<String?>(null) }
    val absolute = File(Environment.getExternalStorageDirectory(), file.name)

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
            "Quarantine locks the file inside ShieldGuard so nothing can open it. You can restore it later from Settings.",
            color = Palette.Muted,
            style = MaterialTheme.typography.bodySmall,
        )
        GradientButton(
            "Quarantine",
            icon = Icons.Filled.Lock,
            brush = DangerBrush,
            onClick = {
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        container.quarantine.quarantine(absolute, file.threatName ?: "Threat")
                    }
                    if (ok) container.resolveFileThreat(file.name) else message = "Couldn't move it. Check storage access."
                }
            },
        )
        GhostButton(
            "Delete permanently",
            icon = Icons.Filled.DeleteForever,
            tint = Palette.Critical,
            onClick = {
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { runCatching { absolute.delete() }.getOrDefault(false) }
                    if (ok) container.resolveFileThreat(file.name) else message = "Couldn't delete it. Check storage access."
                }
            },
        )
        message?.let { Text(it, color = Palette.Warning, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun AppCard(
    app: AppScanReport,
    verdict: Verdict,
    onTrust: (Boolean) -> Unit,
    onUninstall: () -> Unit,
) {
    val context = LocalContext.current
    var expanded by remember(app.packageName) { mutableStateOf(false) }
    val fromStore = app.installer in PackageQueries.trustedInstallers
    val important = app.findings.filter { it.severity >= Severity.MEDIUM }
    val headline = (important.firstOrNull() ?: app.findings.firstOrNull())?.title

    GlassCard(
        borderBrush = if (verdict == Verdict.MALWARE || verdict == Verdict.HIGH) DangerBrush else null,
        onClick = { expanded = !expanded },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppIcon(app.packageName)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(app.label, fontWeight = FontWeight.Bold, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when {
                        app.isSystemApp -> "System app"
                        fromStore -> "From Play Store"
                        else -> "Unknown source"
                    } + " · risk ${app.riskScore}",
                    color = Palette.Muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill(verdict.label, verdict.color)
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = Palette.Muted,
                )
            }
        }
        if (!expanded && headline != null && verdict != Verdict.SAFE && verdict != Verdict.TRUSTED) {
            Text(headline, color = Palette.Text, style = MaterialTheme.typography.bodyMedium)
        }

        AnimatedVisibility(visible = expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(whyFlagged(app, fromStore), color = Palette.Muted, style = MaterialTheme.typography.bodySmall)

                if (important.isNotEmpty()) {
                    Text("Why it was flagged", color = Palette.Text, fontWeight = FontWeight.Bold)
                    important.forEach { f ->
                        Column {
                            Text(f.title, color = Palette.Text, fontWeight = FontWeight.SemiBold)
                            Text(f.detail, color = Palette.Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                val access = app.findings.filter { it.id.startsWith("perm_") }
                if (access.isNotEmpty()) {
                    Text(
                        "Can access: " + access.joinToString { it.title.removePrefix("Sensitive access: ") },
                        color = Palette.Muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                if (verdict != Verdict.SAFE) {
                    Text("How to fix", color = Palette.Text, fontWeight = FontWeight.Bold)
                    remediesFor(app).forEach { remedy ->
                        FixRow(remedy.icon, remedy.label) {
                            context.openRemedy(remedy.intentFor(app.packageName), app.packageName)
                        }
                    }
                }

                if (!app.isMalware()) {
                    if (verdict == Verdict.TRUSTED) {
                        GhostButton("Stop trusting", icon = Icons.Filled.RemoveModerator, tint = Palette.Muted, onClick = { onTrust(false) })
                    } else if (verdict != Verdict.SAFE) {
                        GhostButton("I trust this app", icon = Icons.Filled.VerifiedUser, tint = Palette.Cyan, onClick = { onTrust(true) })
                    }
                }
                if (!app.isSystemApp && verdict != Verdict.SAFE && verdict != Verdict.TRUSTED) {
                    if (verdict == Verdict.MALWARE) {
                        GradientButton("Uninstall now", icon = Icons.Filled.Delete, brush = DangerBrush, onClick = onUninstall)
                    } else {
                        GhostButton("Uninstall", icon = Icons.Filled.Delete, tint = Palette.Critical, onClick = onUninstall)
                    }
                }
            }
        }
    }
}

@Composable
private fun FixRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Palette.Violet.copy(alpha = 0.10f))
            .border(1.dp, Palette.Violet.copy(alpha = 0.35f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Palette.Violet, modifier = Modifier.size(22.dp))
        Text(label, color = Palette.Text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text("›", color = Palette.Muted, fontSize = 22.sp)
    }
}

/** Uses the system uninstall dialog. ShieldGuard cannot remove apps silently. */
private fun requestUninstall(context: Context, packageName: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")))
    }
}
