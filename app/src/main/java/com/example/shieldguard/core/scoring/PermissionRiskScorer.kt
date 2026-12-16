package com.example.shieldguard.core.scoring

import com.example.shieldguard.core.model.Finding
import com.example.shieldguard.core.model.SensitiveCategory
import com.example.shieldguard.core.model.Severity

/**
 * Scores an app's permission set. Pure Kotlin, no Android dependencies, so it is unit-testable on the JVM.
 * ACCESSIBILITY is not a manifest permission; the caller passes it in after checking enabled accessibility services.
 */
object PermissionRiskScorer {

    private val permissionToCategory: Map<String, SensitiveCategory> = mapOf(
        "android.permission.RECEIVE_SMS" to SensitiveCategory.SMS,
        "android.permission.READ_SMS" to SensitiveCategory.SMS,
        "android.permission.SEND_SMS" to SensitiveCategory.SMS,
        "android.permission.READ_CALL_LOG" to SensitiveCategory.CALL_LOG,
        "android.permission.CAMERA" to SensitiveCategory.CAMERA,
        "android.permission.RECORD_AUDIO" to SensitiveCategory.MICROPHONE,
        "android.permission.ACCESS_BACKGROUND_LOCATION" to SensitiveCategory.BACKGROUND_LOCATION,
        "android.permission.READ_CONTACTS" to SensitiveCategory.CONTACTS,
        "android.permission.MANAGE_EXTERNAL_STORAGE" to SensitiveCategory.ALL_FILES,
        "android.permission.SYSTEM_ALERT_WINDOW" to SensitiveCategory.OVERLAY,
        "android.permission.REQUEST_INSTALL_PACKAGES" to SensitiveCategory.INSTALL_PACKAGES,
    )

    private val categoryWeight: Map<SensitiveCategory, Int> = mapOf(
        SensitiveCategory.SMS to 20,
        SensitiveCategory.CALL_LOG to 10,
        SensitiveCategory.CAMERA to 8,
        SensitiveCategory.MICROPHONE to 8,
        SensitiveCategory.BACKGROUND_LOCATION to 12,
        SensitiveCategory.CONTACTS to 8,
        SensitiveCategory.ALL_FILES to 10,
        SensitiveCategory.OVERLAY to 15,
        SensitiveCategory.INSTALL_PACKAGES to 12,
        SensitiveCategory.ACCESSIBILITY to 20,
    )

    data class Assessment(
        val categories: Set<SensitiveCategory>,
        val score: Int,              // 0..100
        val findings: List<Finding>,
    )

    fun assess(
        requested: Collection<String>,
        hasAccessibilityService: Boolean,
        sideloaded: Boolean,
    ): Assessment {
        val categories = requested.mapNotNullTo(mutableSetOf()) { permissionToCategory[it] }
        if (hasAccessibilityService) categories += SensitiveCategory.ACCESSIBILITY

        fun has(vararg c: SensitiveCategory) = c.all { it in categories }

        var score = categories.sumOf { categoryWeight.getValue(it) }
        val findings = mutableListOf<Finding>()

        if (has(SensitiveCategory.OVERLAY, SensitiveCategory.ACCESSIBILITY)) {
            score += 30
            findings += Finding(
                id = "combo_overlay_a11y",
                title = "Overlay + accessibility",
                detail = "Can draw over other apps and read or control the screen. Typical of banking trojans.",
                severity = Severity.CRITICAL,
            )
        }
        if (has(SensitiveCategory.SMS) &&
            (SensitiveCategory.OVERLAY in categories || SensitiveCategory.ACCESSIBILITY in categories)
        ) {
            score += 25
            findings += Finding(
                id = "combo_sms_intercept",
                title = "SMS access with overlay or accessibility",
                detail = "Can read incoming SMS, including one-time codes, and hide or alter what you see.",
                severity = Severity.HIGH,
            )
        }
        if (has(SensitiveCategory.INSTALL_PACKAGES, SensitiveCategory.ACCESSIBILITY)) {
            score += 20
            findings += Finding(
                id = "combo_self_install",
                title = "Can install apps and automate taps",
                detail = "Can install other apps and tap on your behalf.",
                severity = Severity.HIGH,
            )
        }
        if (sideloaded) {
            score += 15
            findings += Finding(
                id = "sideloaded",
                title = "Installed outside an app store",
                detail = "Not from a trusted store, so its origin is unverified.",
                severity = Severity.MEDIUM,
            )
        }
        categories.forEach { c ->
            findings += Finding(
                id = "perm_${c.name.lowercase()}",
                title = "Sensitive access: ${c.name.lowercase().replace('_', ' ')}",
                detail = "Declared in the app's manifest.",
                severity = Severity.LOW,
            )
        }

        return Assessment(categories, score.coerceIn(0, 100), findings)
    }
}
