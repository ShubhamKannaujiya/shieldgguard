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
import com.example.shieldguard.scanner.FileScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min

/**
 * Runs scans off the main thread.
 * Quick scan: user apps, Wi-Fi, device health. Full scan: every app (system apps too) and,
 * if storage access is granted, every file in shared storage.
 */
class SecurityCheckOrchestrator(
    private val appScanner: AppScanner,
    private val fileScanner: FileScanner,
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
        val full: Boolean = false,
        val filesScanned: Int = 0,
        val fileThreats: List<FileScanner.FileVerdict> = emptyList(),
        val storageSkipped: Boolean = false,
    )

    suspend fun runQuickScan(
        onProgress: (label: String, fraction: Float) -> Unit = { _, _ -> },
    ): QuickScanResult = runScan(full = false, includeStorage = false, onProgress = onProgress)

    suspend fun runFullScan(
        includeStorage: Boolean,
        onProgress: (label: String, fraction: Float) -> Unit = { _, _ -> },
    ): QuickScanResult = runScan(full = true, includeStorage = includeStorage, onProgress = onProgress)

    private suspend fun runScan(
        full: Boolean,
        includeStorage: Boolean,
        onProgress: (label: String, fraction: Float) -> Unit,
    ): QuickScanResult = withContext(Dispatchers.IO) {
        val appShare = if (full) 0.5f else 0.75f
        onProgress("Scanning apps", 0f)
        val apps = appScanner.scanApps(includeSystem = full) { done, total ->
            onProgress("Scanning apps ($done/$total)", appShare * done / total.coerceAtLeast(1))
        }

        var filesScanned = 0
        var fileThreats = emptyList<FileScanner.FileVerdict>()
        var storageSkipped = full && !includeStorage
        if (full && includeStorage) {
            onProgress("Scanning files", appShare)
            val storage = fileScanner.scanStorage { count, _ ->
                val f = appShare + 0.3f * (1f - 1f / (1f + count / 800f))
                onProgress("Scanning files ($count)", f)
            }
            filesScanned = storage.filesScanned
            fileThreats = storage.threats
            storageSkipped = storage.skipped
        }

        onProgress("Checking Wi-Fi", 0.85f)
        val wifi = runCatching { wifiInspector.inspect() }.getOrElse { wifiInspector.unavailable() }

        onProgress("Checking device health", 0.93f)
        val rooted = runCatching { deviceHealth.isRooted() }.getOrDefault(false)
        val patch = runCatching { deviceHealth.patchAgeDays() }.getOrNull()

        val criticalApps = apps.count { it.level == ThreatLevel.CRITICAL }
        val score = SecurityScoreEngine.compute(
            SecuritySnapshot(
                daysSinceLastScan = 0,                       // we just scanned
                criticalAppFindings = criticalApps + fileThreats.size,
                warningAppFindings = apps.count { it.level == ThreatLevel.WARNING },
                patchAgeDays = patch,
                rooted = rooted,
                wifiRisk = wifi.risk,
                permissionRisk = min(100, apps.count { !it.isSystemApp && it.riskScore >= 40 } * 15),
            ),
        )

        val verdict = when {
            criticalApps > 0 || fileThreats.isNotEmpty() || score.total < 50 -> "CRITICAL"
            score.total < 80 -> "WARNING"
            else -> "SAFE"
        }
        // History is best-effort: a database problem must never break the scan.
        runCatching {
            history.record(
                kind = if (full) "FULL_SCAN" else "QUICK_SCAN",
                target = "device",
                score = score.total,
                verdict = verdict,
                detail = "apps=${apps.size}, files=$filesScanned, fileThreats=${fileThreats.size}, wifiRisk=${wifi.risk}",
            )
        }

        onProgress("Done", 1f)
        QuickScanResult(
            score = score,
            apps = apps,
            wifi = wifi,
            rooted = rooted,
            patchAgeDays = patch,
            finishedAt = System.currentTimeMillis(),
            full = full,
            filesScanned = filesScanned,
            fileThreats = fileThreats,
            storageSkipped = storageSkipped,
        )
    }
}
