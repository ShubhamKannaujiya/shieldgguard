package com.example.shieldguard.core.model

enum class ThreatLevel { SAFE, WARNING, CRITICAL }

enum class Severity { INFO, LOW, MEDIUM, HIGH, CRITICAL }

enum class SensitiveCategory {
    SMS,
    CALL_LOG,
    CAMERA,
    MICROPHONE,
    BACKGROUND_LOCATION,
    CONTACTS,
    ALL_FILES,
    OVERLAY,
    INSTALL_PACKAGES,
    ACCESSIBILITY,
}

data class Finding(
    val id: String,
    val title: String,
    val detail: String,
    val severity: Severity,
)

data class AppScanReport(
    val packageName: String,
    val label: String,
    val sha256: String,
    val isSystemApp: Boolean,
    val installer: String?,
    val riskScore: Int,              // 0..100, higher = riskier
    val findings: List<Finding>,
) {
    val level: ThreatLevel get() = riskScore.toThreatLevel()
}

fun Int.toThreatLevel(): ThreatLevel = when {
    this >= 70 -> ThreatLevel.CRITICAL
    this >= 40 -> ThreatLevel.WARNING
    else -> ThreatLevel.SAFE
}
