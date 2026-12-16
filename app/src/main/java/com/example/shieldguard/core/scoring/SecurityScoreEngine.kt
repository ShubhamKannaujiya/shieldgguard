package com.example.shieldguard.core.scoring

import kotlin.math.roundToInt

/** Inputs to the dashboard score. Null means the value is unknown. */
data class SecuritySnapshot(
    val daysSinceLastScan: Int?,     // null = never scanned
    val criticalAppFindings: Int,
    val warningAppFindings: Int,
    val patchAgeDays: Int?,          // null = unknown
    val rooted: Boolean,
    val wifiRisk: Int,               // 0..100, higher = worse
    val permissionRisk: Int,         // 0..100, higher = worse
)

/** Each component is already scaled to its weight, so `total` is out of 100. */
data class ScoreBreakdown(
    val total: Int,
    val scan: Int,          // weight 35
    val patch: Int,         // weight 20
    val wifi: Int,          // weight 20
    val permissions: Int,   // weight 20
    val integrity: Int,     // weight 5
)

object SecurityScoreEngine {
    const val W_SCAN = 35
    const val W_PATCH = 20
    const val W_WIFI = 20
    const val W_PERMS = 20
    const val W_INTEGRITY = 5

    fun compute(s: SecuritySnapshot): ScoreBreakdown {
        val scanFactor = (s.daysSinceLastScan?.let { days ->
            when {
                days <= 1 -> 1.0
                days <= 7 -> 0.7
                days <= 30 -> 0.3
                else -> 0.0
            }
        } ?: 0.0) * when {
            s.criticalAppFindings > 0 -> 0.0     // unresolved critical threats zero this component
            s.warningAppFindings > 0 -> 0.6
            else -> 1.0
        }

        val patchFactor = s.patchAgeDays?.let { age ->
            when {
                age <= 30 -> 1.0
                age <= 90 -> 0.6
                age <= 180 -> 0.3
                else -> 0.0
            }
        } ?: 0.5                                  // unknown patch level gets partial credit

        val wifiFactor = (100 - s.wifiRisk.coerceIn(0, 100)) / 100.0
        val permFactor = (100 - s.permissionRisk.coerceIn(0, 100)) / 100.0
        val integrityFactor = if (s.rooted) 0.0 else 1.0

        val scan = (W_SCAN * scanFactor).roundToInt()
        val patch = (W_PATCH * patchFactor).roundToInt()
        val wifi = (W_WIFI * wifiFactor).roundToInt()
        val perms = (W_PERMS * permFactor).roundToInt()
        val integrity = (W_INTEGRITY * integrityFactor).roundToInt()

        return ScoreBreakdown(
            total = scan + patch + wifi + perms + integrity,
            scan = scan,
            patch = patch,
            wifi = wifi,
            permissions = perms,
            integrity = integrity,
        )
    }
}
