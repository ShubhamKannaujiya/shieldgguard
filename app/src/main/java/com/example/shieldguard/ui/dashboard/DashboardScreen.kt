package com.example.shieldguard.ui.dashboard

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.shieldguard.core.SecurityCheckOrchestrator
import com.example.shieldguard.core.model.ThreatLevel
import com.example.shieldguard.core.scoring.ScoreBreakdown
import com.example.shieldguard.core.scoring.SecurityScoreEngine
import com.example.shieldguard.di.AppContainer
import com.example.shieldguard.ui.theme.color
import com.example.shieldguard.ui.theme.scoreColor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data class Running(val label: String, val fraction: Float) : ScanUiState
    data class Done(val result: SecurityCheckOrchestrator.QuickScanResult) : ScanUiState
    data class Failed(val message: String) : ScanUiState
}

class DashboardViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow<ScanUiState>(
        container.lastQuickScan.value?.let { ScanUiState.Done(it) } ?: ScanUiState.Idle,
    )
    val state: StateFlow<ScanUiState> = _state.asStateFlow()

    private val _fileMessage = MutableStateFlow<String?>(null)
    val fileMessage: StateFlow<String?> = _fileMessage.asStateFlow()

    fun runQuickScan() {
        if (_state.value is ScanUiState.Running) return
        viewModelScope.launch {
            _state.value = ScanUiState.Running("Starting", 0f)
            _state.value = try {
                val result = container.orchestrator.runQuickScan { label, fraction ->
                    _state.value = ScanUiState.Running(label, fraction)
                }
                container.lastQuickScan.value = result
                ScanUiState.Done(result)
            } catch (e: Exception) {
                ScanUiState.Failed(e.message ?: "Scan failed")
            }
        }
    }

    fun scanFile(uri: Uri) {
        viewModelScope.launch {
            val verdict = container.fileScanner.scan(uri)
            val message = when {
                verdict.skippedReason != null -> "${verdict.name}: ${verdict.skippedReason}"
                verdict.threatName != null -> "Threat in ${verdict.name}: ${verdict.threatName}"
                else -> "${verdict.name}: no known threats found"
            }
            container.history.record(
                kind = "FILE",
                target = verdict.name,
                score = if (verdict.threatName != null) 100 else 0,
                verdict = if (verdict.threatName != null) "CRITICAL" else "SAFE",
                detail = verdict.sha256.orEmpty(),
            )
            _fileMessage.value = message
        }
    }

    fun dismissFileMessage() {
        _fileMessage.value = null
    }
}

private fun dashboardFactory(container: AppContainer) = viewModelFactory {
    initializer { DashboardViewModel(container) }
}

@Composable
fun DashboardScreen(container: AppContainer, onOpenResults: () -> Unit) {
    val vm: DashboardViewModel = viewModel(factory = remember(container) { dashboardFactory(container) })
    val state by vm.state.collectAsState()
    val fileMessage by vm.fileMessage.collectAsState()
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::scanFile)
    }

    val done = (state as? ScanUiState.Done)?.result
    val running = state as? ScanUiState.Running

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("ShieldGuard", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)

        ScoreRing(score = done?.score?.total)

        if (done != null) {
            StatusChip(overallLevel(done))
            BreakdownCard(done.score)
            TextButton(onClick = onOpenResults) {
                Text("View ${done.apps.size} scanned apps and Wi-Fi details")
            }
        }

        if (state is ScanUiState.Failed) {
            Text((state as ScanUiState.Failed).message, color = MaterialTheme.colorScheme.error)
        }

        Button(
            onClick = vm::runQuickScan,
            enabled = running == null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (running != null) "Scanning…" else "Quick scan")
        }
        if (running != null) {
            Text(running.label, style = MaterialTheme.typography.bodySmall)
            LinearProgressIndicator(progress = { running.fraction }, modifier = Modifier.fillMaxWidth())
        }

        OutlinedButton(
            onClick = { fileLauncher.launch(arrayOf("*/*")) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Scan a file")
        }
    }

    fileMessage?.let { message ->
        AlertDialog(
            onDismissRequest = vm::dismissFileMessage,
            confirmButton = { TextButton(onClick = vm::dismissFileMessage) { Text("OK") } },
            text = { Text(message) },
        )
    }
}

@Composable
private fun ScoreRing(score: Int?) {
    val target = (score ?: 0) / 100f
    val animated by animateFloatAsState(targetValue = target, animationSpec = tween(900), label = "score")
    val track = MaterialTheme.colorScheme.surfaceVariant
    val color = scoreColor(score ?: 0)

    Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 18.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = track, startAngle = -90f, sweepAngle = 360f, useCenter = false,
                topLeft = Offset(inset, inset), size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = color, startAngle = -90f, sweepAngle = 360f * animated, useCenter = false,
                topLeft = Offset(inset, inset), size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (score == null) "—" else "$score%",
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = if (score == null) "Not scanned yet" else scoreLabel(score),
                color = color,
            )
        }
    }
}

private fun scoreLabel(score: Int): String = when {
    score >= 80 -> "Protected"
    score >= 50 -> "Needs attention"
    else -> "At risk"
}

private fun overallLevel(result: SecurityCheckOrchestrator.QuickScanResult): ThreatLevel = when {
    result.apps.any { it.level == ThreatLevel.CRITICAL } -> ThreatLevel.CRITICAL
    result.apps.any { it.level == ThreatLevel.WARNING } -> ThreatLevel.WARNING
    else -> ThreatLevel.SAFE
}

@Composable
private fun StatusChip(level: ThreatLevel) {
    AssistChip(
        onClick = {},
        label = { Text("Status: ${level.name.lowercase().replaceFirstChar { it.uppercase() }}") },
        colors = AssistChipDefaults.assistChipColors(labelColor = level.color()),
    )
}

@Composable
private fun BreakdownCard(score: ScoreBreakdown) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BreakdownRow("Scan status", score.scan, SecurityScoreEngine.W_SCAN)
            BreakdownRow("OS patch level", score.patch, SecurityScoreEngine.W_PATCH)
            BreakdownRow("Wi-Fi safety", score.wifi, SecurityScoreEngine.W_WIFI)
            BreakdownRow("Permission risk", score.permissions, SecurityScoreEngine.W_PERMS)
            BreakdownRow("Device integrity", score.integrity, SecurityScoreEngine.W_INTEGRITY)
        }
    }
}

@Composable
private fun BreakdownRow(label: String, value: Int, max: Int) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            Text("$value / $max", fontWeight = FontWeight.SemiBold)
        }
        LinearProgressIndicator(
            progress = { value.toFloat() / max },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
