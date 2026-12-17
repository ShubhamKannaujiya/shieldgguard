package com.example.shieldguard.scanner

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import com.example.shieldguard.core.model.AppScanReport
import com.example.shieldguard.core.model.Finding
import com.example.shieldguard.core.model.Severity
import com.example.shieldguard.core.scoring.PermissionRiskScorer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class AppScanner(
    private val context: Context,
    private val signatures: SignatureDatabase,
    private val threatIntel: ThreatIntelClient,
) {
    private val pm: PackageManager = context.packageManager

    /** Scans every user-installed app. Calls onProgress(done, total) after each one. */
    suspend fun scanUserApps(
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): List<AppScanReport> = scanApps(includeSystem = false, onProgress = onProgress)

    /**
     * Scans installed apps; with [includeSystem] also preinstalled system apps (full scan).
     * One unreadable package is skipped instead of failing the whole scan.
     */
    suspend fun scanApps(
        includeSystem: Boolean,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): List<AppScanReport> = withContext(Dispatchers.IO) {
        val targets = runCatching { PackageQueries.installed(pm) }.getOrDefault(emptyList())
            .filter { includeSystem || !PackageQueries.isSystem(it) }
            .filter { it.packageName != context.packageName }
        val a11y = runCatching { PackageQueries.accessibilityPackages(context) }.getOrDefault(emptySet())
        val reports = ArrayList<AppScanReport>(targets.size)
        targets.forEachIndexed { index, info ->
            try {
                reports += scanInternal(info, a11y)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Skip this package; keep scanning the rest.
            }
            onProgress(index + 1, targets.size)
        }
        reports.sortedByDescending { it.riskScore }
    }

    /** Scans one package, used by the install receiver. Returns null if it is no longer installed. */
    suspend fun scanPackage(packageName: String): AppScanReport? = withContext(Dispatchers.IO) {
        @Suppress("DEPRECATION")
        val info = try {
            pm.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
        } catch (e: PackageManager.NameNotFoundException) {
            return@withContext null
        }
        runCatching { scanInternal(info, PackageQueries.accessibilityPackages(context)) }.getOrNull()
    }

    private suspend fun scanInternal(info: PackageInfo, a11yPackages: Set<String>): AppScanReport {
        val appInfo = info.applicationInfo
        val system = PackageQueries.isSystem(info)
        val installer = PackageQueries.installerOf(pm, info.packageName)
        val sideloaded = !system && installer !in PackageQueries.trustedInstallers

        val assessment = PermissionRiskScorer.assess(
            requested = info.requestedPermissions?.toList().orEmpty(),
            hasAccessibilityService = info.packageName in a11yPackages,
            sideloaded = sideloaded,
        )

        val sha = appInfo?.let {
            runCatching { File(it.sourceDir).inputStream().use { s -> Hashing.sha256(s) } }.getOrDefault("")
        } ?: ""
        val findings = assessment.findings.toMutableList()
        // Reputation discount: OEM system apps and store-vetted apps commonly need SMS/overlay for OTPs.
        var score = when {
            system -> assessment.score / 2
            installer in PackageQueries.trustedInstallers -> assessment.score * 3 / 5
            else -> assessment.score
        }

        if (sha.isNotEmpty() && signatures.isKnownBadHash(sha)) {
            score = 100
            findings += Finding(
                "sig_match", "Known malware signature",
                "This APK matches a known malicious hash.", Severity.CRITICAL,
            )
        }
        if (sha.isNotEmpty()) {
            runCatching { threatIntel.lookup(sha) }.getOrNull()?.let { verdict ->
                score = maxOf(score, verdict.score)
                findings += Finding(
                    "intel_${verdict.label}", "Threat intel: ${verdict.label}",
                    "Reported by the threat-intelligence service.", Severity.HIGH,
                )
            }
        }

        return AppScanReport(
            packageName = info.packageName,
            label = appInfo?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() }
                ?: info.packageName,
            sha256 = sha,
            isSystemApp = system,
            installer = installer,
            riskScore = score.coerceIn(0, 100),
            findings = findings,
        )
    }
}
