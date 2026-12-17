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

/** True when the app matched a malware signature or the threat-intel service, not just risky permissions. */
fun AppScanReport.isMalware(): Boolean = findings.any { it.id == "sig_match" || it.id.startsWith("intel_") }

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
    private val settings: AppSettings,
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

        val score = computeScore(apps, fileThreats.size, wifi.risk, rooted, patch)
        val malware = apps.count { it.isMalware() } + fileThreats.size
        val verdict = when {
            malware > 0 || score.total < 50 -> "CRITICAL"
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

    /** Recomputes the score after the user trusts an app or removes an infected file. */
    fun rescore(result: QuickScanResult): QuickScanResult = result.copy(
        score = computeScore(result.apps, result.fileThreats.size, result.wifi.risk, result.rooted, result.patchAgeDays),
    )

    /**
     * Only real malware (signature or threat-intel matches, infected files) zeroes the scan component.
     * Risky-permission apps lower it partially; apps the user marked trusted are ignored.
     */
    private fun computeScore(
        apps: List<AppScanReport>,
        fileThreats: Int,
        wifiRisk: Int,
        rooted: Boolean,
        patch: Int?,
    ): ScoreBreakdown {
        val trusted = settings.trustedApps
        val untrusted = apps.filter { it.packageName !in trusted }
        val malware = untrusted.count { it.isMalware() }
        val needsReview = untrusted.count { !it.isMalware() && it.level != ThreatLevel.SAFE }
        val highRisk = untrusted.count { !it.isMalware() && it.level == ThreatLevel.CRITICAL }
        return SecurityScoreEngine.compute(
            SecuritySnapshot(
                daysSinceLastScan = 0,
                criticalAppFindings = malware + fileThreats,
                warningAppFindings = highRisk,
                patchAgeDays = patch,
                rooted = rooted,
                wifiRisk = wifiRisk,
                permissionRisk = min(100, needsReview * 6),
            ),
        )
    }
}
