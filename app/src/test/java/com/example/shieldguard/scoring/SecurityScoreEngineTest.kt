package com.example.shieldguard.core.scoring

import org.junit.Assert.assertEquals
import org.junit.Test

class SecurityScoreEngineTest {

    @Test
    fun freshCleanDeviceScoresFull() {
        val score = SecurityScoreEngine.compute(
            SecuritySnapshot(
                daysSinceLastScan = 0, criticalAppFindings = 0, warningAppFindings = 0,
                patchAgeDays = 10, rooted = false, wifiRisk = 0, permissionRisk = 0,
            ),
        )
        assertEquals(100, score.total)
    }

    @Test
    fun rootedDeviceWithCriticalAppLosesScanAndIntegrityCredit() {
        val score = SecurityScoreEngine.compute(
            SecuritySnapshot(
                daysSinceLastScan = 0, criticalAppFindings = 1, warningAppFindings = 0,
                patchAgeDays = 10, rooted = true, wifiRisk = 0, permissionRisk = 0,
            ),
        )
        // scan 0 + patch 20 + wifi 20 + permissions 20 + integrity 0
        assertEquals(60, score.total)
    }
}
