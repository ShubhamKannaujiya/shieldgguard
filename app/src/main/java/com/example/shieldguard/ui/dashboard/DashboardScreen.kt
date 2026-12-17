package com.example.shieldguard.ui.dashboard

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.shieldguard.CrashLog
import com.example.shieldguard.core.SecurityCheckOrchestrator
import com.example.shieldguard.core.isMalware
import com.example.shieldguard.core.model.ThreatLevel
import com.example.shieldguard.core.scoring.ScoreBreakdown
import com.example.shieldguard.core.scoring.SecurityScoreEngine
import com.example.shieldguard.di.AppContainer
import com.example.shieldguard.ui.components.GhostButton
import com.example.shieldguard.ui.components.GlassCard
import com.example.shieldguard.ui.components.GradientButton
import com.example.shieldguard.ui.components.GradientProgressBar
import com.example.shieldguard.ui.components.IconBadge
import com.example.shieldguard.ui.components.SectionLabel
import com.example.shieldguard.ui.components.StatusPill
import com.example.shieldguard.ui.theme.AccentBrush
import com.example.shieldguard.ui.theme.DangerBrush
import com.example.shieldguard.ui.theme.Palette
import com.example.shieldguard.ui.theme.VioletBrush
import com.example.shieldguard.ui.theme.color
import com.example.shieldguard.ui.theme.scoreColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data class Running(val label: String, val fraction: Float, val full: Boolean) : ScanUiState
    data class Done(val result: SecurityCheckOrchestrator.QuickScanResult) : ScanUiState
    data class Failed(val message: String) : ScanUiState
}

class DashboardViewModel(private val container: AppContainer, crashReport: String?) : ViewModel() {

    private val _state = MutableStateFlow<ScanUiState>(
        container.lastQuickScan.value?.let { ScanUiState.Done(it) } ?: ScanUiState.Idle,
    )
    val state: StateFlow<ScanUiState> = _state.asStateFlow()

    private val _fileMessage = MutableStateFlow<String?>(null)
    val fileMessage: StateFlow<String?> = _fileMessage.asStateFlow()

    private val _crash = MutableStateFlow(crashReport)
    val crash: StateFlow<String?> = _crash.asStateFlow()

    fun runQuickScan() = launchScan(full = false) { onProgress ->
        container.orchestrator.runQuickScan(onProgress)
    }

    fun runFullScan(includeStorage: Boolean) = launchScan(full = true) { onProgress ->
        container.orchestrator.runFullScan(includeStorage, onProgress)
    }

    private fun launchScan(
        full: Boolean,
        block: suspend (onProgress: (String, Float) -> Unit) -> SecurityCheckOrchestrator.QuickScanResult,
    ) {
        if (_state.value is ScanUiState.Running) return
        viewModelScope.launch {
            _state.value = ScanUiState.Running("Starting", 0f, full)
            _state.value = try {
                val result = block { label, fraction ->
                    _state.value = ScanUiState.Running(label, fraction, full)
                }
                container.lastQuickScan.value = result
                ScanUiState.Done(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                ScanUiState.Failed("Scan stopped: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    fun scanFile(uri: Uri) {
        viewModelScope.launch {
            val message = try {
                val verdict = container.fileScanner.scan(uri)
                runCatching {
                    container.history.record(
                        kind = "FILE",
                        target = verdict.name,
                        score = if (verdict.threatName != null) 100 else 0,
                        verdict = if (verdict.threatName != null) "CRITICAL" else "SAFE",
                        detail = verdict.sha256.orEmpty(),
                    )
                }
                when {
                    verdict.skippedReason != null -> "${verdict.name}: ${verdict.skippedReason}"
                    verdict.threatName != null -> "Threat in ${verdict.name}: ${verdict.threatName}"
                    else -> "${verdict.name} is clean. No known threats found."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                "Couldn't scan that file: ${e.message ?: e.javaClass.simpleName}"
            }
            _fileMessage.value = message
        }
    }

    fun dismissFileMessage() {
        _fileMessage.value = null
    }

    fun dismissCrash(context: Context) {
        CrashLog.clear(context)
        _crash.value = null
    }
}

private fun dashboardFactory(container: AppContainer, crash: String?) = viewModelFactory {
    initializer { DashboardViewModel(container, crash) }
}

private fun hasStorageAccess(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= 30) {
        Environment.isExternalStorageManager()
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
    }

@Composable
fun DashboardScreen(container: AppContainer, onOpenResults: () -> Unit) {
    val context = LocalContext.current
    val vm: DashboardViewModel = viewModel(
        factory = remember(container) { dashboardFactory(container, CrashLog.read(context)) },
    )
    val state by vm.state.collectAsState()
    val fileMessage by vm.fileMessage.collectAsState()
    val crash by vm.crash.collectAsState()
    val clipboard = LocalClipboardManager.current
    var askStorage by remember { mutableStateOf(false) }

    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::scanFile)
    }
    val legacyStoragePermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            vm.runFullScan(includeStorage = granted)
        }

    fun startFullScan() {
        if (hasStorageAccess(context)) vm.runFullScan(includeStorage = true) else askStorage = true
    }

    val latest by container.lastQuickScan.collectAsState()
    val trusted by container.trustedApps.collectAsState()
    val running = state as? ScanUiState.Running
    // Follow the shared result so trusting apps or quarantining files updates the score here too.
    val done = if (running != null) null else latest

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("ShieldGuard", style = MaterialTheme.typography.headlineMedium, color = Palette.Text)
                Text("Private, on-device protection", color = Palette.Muted, style = MaterialTheme.typography.bodyMedium)
            }
            IconBadge(Icons.Filled.Shield, Palette.Cyan, size = 48.dp)
        }

        crash?.let { report ->
            GlassCard(borderBrush = DangerBrush) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconBadge(Icons.Filled.BugReport, Palette.Critical)
                    Column(Modifier.weight(1f)) {
                        Text("ShieldGuard crashed last time", fontWeight = FontWeight.Bold, color = Palette.Text)
                        Text(
                            "Copy the report and paste it in chat so it can be fixed.",
                            color = Palette.Muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GhostButton(
                        "Copy report",
                        onClick = { clipboard.setText(AnnotatedString(report)) },
                        modifier = Modifier.weight(1f),
                        tint = Palette.Critical,
                    )
                    GhostButton(
                        "Dismiss",
                        onClick = { vm.dismissCrash(context) },
                        modifier = Modifier.weight(1f),
                        tint = Palette.Muted,
                    )
                }
            }
        }

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            ScoreRing(
                score = done?.score?.total,
                scanning = running != null,
                progress = running?.fraction ?: 0f,
            )
        }

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            when {
                running != null -> StatusPill(if (running.full) "FULL SCAN RUNNING" else "QUICK SCAN RUNNING", Palette.Cyan)
                done != null -> {
                    val (text, color) = statusOf(done, trusted)
                    StatusPill(text, color)
                }
                else -> StatusPill("NOT SCANNED YET", Palette.Muted)
            }
        }

        AnimatedVisibility(visible = running != null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(running?.label.orEmpty(), color = Palette.Muted, style = MaterialTheme.typography.bodySmall)
                GradientProgressBar(running?.fraction ?: 0f)
            }
        }

        (state as? ScanUiState.Failed)?.let { failed ->
            GlassCard(borderBrush = DangerBrush) {
                Text(failed.message, color = Palette.Critical)
            }
        }

        GradientButton(
            text = if (running != null && !running.full) "Scanning…" else "Quick scan",
            onClick = vm::runQuickScan,
            enabled = running == null,
            icon = Icons.Filled.Bolt,
        )
        GradientButton(
            text = if (running?.full == true) "Deep scanning…" else "Full scan",
            onClick = { startFullScan() },
            enabled = running == null,
            icon = Icons.Filled.Search,
            brush = VioletBrush,
        )

        if (done != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniStat(
                    label = "Apps",
                    value = done.apps.size.toString(),
                    icon = Icons.Filled.Shield,
                    tint = Palette.Cyan,
                    modifier = Modifier.weight(1f),
                )
                val malware = done.apps.count { it.isMalware() } + done.fileThreats.size
                val review = reviewCount(done, trusted)
                MiniStat(
                    label = if (malware > 0) "Malware" else "To review",
                    value = (if (malware > 0) malware else review).toString(),
                    icon = Icons.Filled.BugReport,
                    tint = when {
                        malware > 0 -> Palette.Critical
                        review > 0 -> Palette.Warning
                        else -> Palette.Safe
                    },
                    modifier = Modifier.weight(1f),
                )
                MiniStat(
                    label = if (done.full) "Files" else "Wi-Fi",
                    value = if (done.full) done.filesScanned.toString() else wifiShort(done),
                    icon = if (done.full) Icons.Filled.Folder else Icons.Filled.Wifi,
                    tint = Palette.Violet,
                    modifier = Modifier.weight(1f),
                )
            }

            if (done.full && done.storageSkipped) {
                GlassCard {
                    Text(
                        "Files were skipped because storage access wasn't granted. Only apps were scanned.",
                        color = Palette.Warning,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            BreakdownCard(done.score)

            GlassCard(onClick = onOpenResults) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    IconBadge(Icons.Filled.Assessment, Palette.Violet)
                    Column(Modifier.weight(1f)) {
                        Text("Review & fix", fontWeight = FontWeight.Bold, color = Palette.Text)
                        Text(
                            "See why each app was flagged and fix it in one tap",
                            color = Palette.Muted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text("›", color = Palette.Muted, fontSize = 28.sp)
                }
            }
        }

        SectionLabel("Tools")
        GlassCard(onClick = { fileLauncher.launch(arrayOf("*/*")) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                IconBadge(Icons.Filled.Description, Palette.Cyan)
                Column(Modifier.weight(1f)) {
                    Text("Scan a file", fontWeight = FontWeight.Bold, color = Palette.Text)
                    Text(
                        "Check a download or APK before opening it",
                        color = Palette.Muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text("›", color = Palette.Muted, fontSize = 28.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    if (askStorage) {
        AlertDialog(
            onDismissRequest = { askStorage = false },
            containerColor = Palette.SurfaceHigh,
            titleContentColor = Palette.Text,
            textContentColor = Palette.Muted,
            title = { Text("Scan your files too?") },
            text = {
                Text(
                    "A full scan checks every app plus every file in your storage. Android needs " +
                        "\"All files access\" for that. Files are read on this phone only and nothing is uploaded.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    askStorage = false
                    if (Build.VERSION.SDK_INT >= 30) {
                        openAllFilesSettings(context)
                    } else {
                        legacyStoragePermission.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
                    }
                }) { Text("Grant access", color = Palette.Cyan) }
            },
            dismissButton = {
                TextButton(onClick = {
                    askStorage = false
                    vm.runFullScan(includeStorage = false)
                }) { Text("Apps only", color = Palette.Muted) }
            },
        )
    }

    fileMessage?.let { message ->
        AlertDialog(
            onDismissRequest = vm::dismissFileMessage,
            containerColor = Palette.SurfaceHigh,
            titleContentColor = Palette.Text,
            textContentColor = Palette.Muted,
            title = { Text("File scan") },
            confirmButton = { TextButton(onClick = vm::dismissFileMessage) { Text("OK", color = Palette.Cyan) } },
            text = { Text(message) },
        )
    }
}

private fun openAllFilesSettings(context: Context) {
    val specific = Intent(
        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
        Uri.parse("package:${context.packageName}"),
    )
    val generic = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
    runCatching { context.startActivity(specific) }
        .recoverCatching { context.startActivity(generic) }
}

@Composable
private fun ScoreRing(score: Int?, scanning: Boolean, progress: Float) {
    val target = if (scanning) progress else (score ?: 0) / 100f
    val animated by animateFloatAsState(targetValue = target, animationSpec = tween(900), label = "ring")
    val transition = rememberInfiniteTransition(label = "ring-fx")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing)),
        label = "spin",
    )
    val glow by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Reverse),
        label = "glow",
    )
    val accent = if (scanning || score == null) Palette.Cyan else scoreColor(score)
    val ringBrush = Brush.sweepGradient(listOf(Palette.Cyan, Palette.Violet, Palette.Pink, Palette.Cyan))

    Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 18.dp.toPx()
            val inset = stroke * 1.6f
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            drawCircle(
                brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.28f * glow), Color.Transparent)),
                radius = size.minDimension / 2,
            )
            drawArc(
                color = Color.White.copy(alpha = 0.06f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke),
            )
            if (scanning) {
                rotate(spin) {
                    drawArc(
                        color = Palette.Cyan.copy(alpha = 0.35f),
                        startAngle = 0f,
                        sweepAngle = 70f,
                        useCenter = false,
                        topLeft = Offset(inset - stroke * 0.9f, inset - stroke * 0.9f),
                        size = Size(arcSize.width + stroke * 1.8f, arcSize.height + stroke * 1.8f),
                        style = Stroke(width = stroke * 0.25f, cap = StrokeCap.Round),
                    )
                }
            }
            if (animated > 0.003f) {
                rotate(-90f) {
                    drawArc(
                        brush = ringBrush,
                        startAngle = 0f,
                        sweepAngle = 360f * animated,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = when {
                    scanning -> "${(progress * 100).toInt()}%"
                    score == null -> "--"
                    else -> score.toString()
                },
                style = MaterialTheme.typography.displayMedium,
                color = Palette.Text,
            )
            Text(
                text = when {
                    scanning -> "SCANNING"
                    score == null -> "TAP SCAN"
                    else -> scoreLabel(score)
                },
                style = MaterialTheme.typography.labelLarge,
                color = accent,
            )
        }
    }
}

private fun scoreLabel(score: Int): String = when {
    score >= 80 -> "PROTECTED"
    score >= 50 -> "NEEDS ATTENTION"
    else -> "AT RISK"
}

private fun reviewCount(result: SecurityCheckOrchestrator.QuickScanResult, trusted: Set<String>): Int =
    result.apps.count { !it.isMalware() && it.packageName !in trusted && it.level != ThreatLevel.SAFE }

private fun statusOf(result: SecurityCheckOrchestrator.QuickScanResult, trusted: Set<String>): Pair<String, Color> {
    val malware = result.apps.count { it.isMalware() } + result.fileThreats.size
    val review = reviewCount(result, trusted)
    return when {
        malware > 0 -> "$malware THREAT${if (malware == 1) "" else "S"} FOUND" to Palette.Critical
        review > 0 -> "$review APP${if (review == 1) "" else "S"} TO REVIEW" to Palette.Warning
        else -> "NO THREATS FOUND" to Palette.Safe
    }
}

private fun wifiShort(result: SecurityCheckOrchestrator.QuickScanResult): String = when {
    !result.wifi.connected -> "Off"
    result.wifi.risk >= 50 -> "Risky"
    else -> "OK"
}

@Composable
private fun MiniStat(label: String, value: String, icon: ImageVector, tint: Color, modifier: Modifier = Modifier) {
    GlassCard(modifier = modifier, contentPadding = 14.dp) {
        IconBadge(icon, tint, size = 34.dp)
        Text(value, color = Palette.Text, fontWeight = FontWeight.Black, fontSize = 22.sp)
        Text(label, color = Palette.Muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun BreakdownCard(score: ScoreBreakdown) {
    GlassCard {
        Text("Score breakdown", fontWeight = FontWeight.Bold, color = Palette.Text)
        BreakdownRow("Scan status", score.scan, SecurityScoreEngine.W_SCAN)
        BreakdownRow("OS patch level", score.patch, SecurityScoreEngine.W_PATCH)
        BreakdownRow("Wi-Fi safety", score.wifi, SecurityScoreEngine.W_WIFI)
        BreakdownRow("Permission risk", score.permissions, SecurityScoreEngine.W_PERMS)
        BreakdownRow("Device integrity", score.integrity, SecurityScoreEngine.W_INTEGRITY)
    }
}

@Composable
private fun BreakdownRow(label: String, value: Int, max: Int) {
    val fraction = if (max == 0) 0f else value.toFloat() / max
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Palette.Muted, style = MaterialTheme.typography.bodyMedium)
            Text("$value / $max", color = Palette.Text, fontWeight = FontWeight.SemiBold)
        }
        GradientProgressBar(
            fraction,
            brush = if (fraction < 0.5f) DangerBrush else AccentBrush,
            height = 6.dp,
        )
    }
}
