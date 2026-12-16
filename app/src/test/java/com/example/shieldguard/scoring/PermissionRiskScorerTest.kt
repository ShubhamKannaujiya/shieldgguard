package com.example.shieldguard.core.scoring

import com.example.shieldguard.core.model.Severity
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionRiskScorerTest {

    @Test
    fun overlayPlusAccessibilityIsCriticalAndHighScore() {
        val assessment = PermissionRiskScorer.assess(
            requested = listOf("android.permission.SYSTEM_ALERT_WINDOW"),
            hasAccessibilityService = true,
            sideloaded = true,
        )
        assertTrue(assessment.findings.any { it.id == "combo_overlay_a11y" && it.severity == Severity.CRITICAL })
        assertTrue("score was ${assessment.score}", assessment.score >= 70)
    }
}
