package com.example.shieldguard.core

import com.example.shieldguard.core.model.AppScanReport
import com.example.shieldguard.core.model.ThreatLevel
import com.example.shieldguard.core.scoring.ScoreBreakdown
import com.example.shieldguard.core.scoring.SecurityScoreEngine
import com.example.shieldguard.core.scoring.SecuritySnapshot
import com.example.shieldguard.data.ScanHistoryRepository
import com.example.shieldguard.network.WifiInspector
import com.example.shieldguard.network.WifiInspector.WifiReport
import com.example.shieldguard.scanner.AppScanner
import kotlin.math.min

/** Runs the dashboard's quick scan: apps, Wi-Fi, device health, then the score. */
class SecurityCheckOrchestrator(
    private val appScanner: AppScanner,
    private val wifiInspector: WifiInspector,
    private val deviceHealth: DeviceHealth,
    private val history: ScanHistoryRepository,
) {
    data class QuickScanResult(
        val score: ScoreBreakdown,
        val apps: List<AppScanReport>,
        val wifi: WifiReport,
        val rooted: Boolean,
        val patchAgeDays: Int?,
        val finishedAt: Long,
    )

    suspend fun runQuickScan(
        onProgress: (label: String, fraction: Float) -> Unit = { _, _ -> },
    ): QuickScanResult {
        onProgress("Scanning apps", 0f)
        val apps = appScanner.scanUserApps { done, total ->
            onProgress("Scanning apps ($done/$total)", 0.7f * done / total)
        }

        onProgress("Checking Wi-Fi", 0.75f)
        val wifi = wifiInspector.inspect()

        onProgress("Checking device health", 0.9f)
        val rooted = deviceHealth.isRooted()
        val patch = deviceHealth.patchAgeDays()

        val score = SecurityScoreEngine.compute(
            SecuritySnapshot(
                daysSinceLastScan = 0,                       // we just scanned
                criticalAppFindings = apps.count { it.level == ThreatLevel.CRITICAL },
                warningAppFindings = apps.count { it.level == ThreatLevel.WARNING },
                patchAgeDays = patch,
                rooted = rooted,
                wifiRisk = wifi.risk,
                permissionRisk = min(100, apps.count { it.riskScore >= 40 } * 15),
            ),
        )

        val verdict = when {
            apps.any { it.level == ThreatLevel.CRITICAL } || score.total < 50 -> "CRITICAL"
            score.total < 80 -> "WARNING"
            else -> "SAFE"
        }
        history.record(
            kind = "QUICK_SCAN",
            target = "device",
            score = score.total,
            verdict = verdict,
            detail = "apps=${apps.size}, flagged=${apps.count { it.level != ThreatLevel.SAFE }}, wifiRisk=${wifi.risk}",
        )

        onProgress("Done", 1f)
        return QuickScanResult(score, apps, wifi, rooted, patch, System.currentTimeMillis())
    }
}
