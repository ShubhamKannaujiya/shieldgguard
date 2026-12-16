package com.example.shieldguard.filter

import com.example.shieldguard.core.model.ThreatLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsScamAnalyzerTest {

    private val analyzer = SmsScamAnalyzer(UrlThreatAnalyzer(BuiltInBlocklist.domains))

    @Test
    fun otpPhishingWithShortenedLinkIsCritical() {
        val verdict = analyzer.analyze(
            "URGENT: Your account will be blocked. Share the OTP now at http://bit.ly/verify-kyc",
        )
        assertEquals(ThreatLevel.CRITICAL, verdict.level)
    }

    @Test
    fun normalOtpMessageIsSafe() {
        val verdict = analyzer.analyze("Your OTP is 482913. Do not share it with anyone. -HDFC Bank")
        assertEquals(ThreatLevel.SAFE, verdict.level)
    }

    @Test
    fun prizeBaitIsFlaggedAndLinkExtracted() {
        val verdict = analyzer.analyze(
            "Congratulations! You won the lottery. Claim at https://prize-claim.example.xyz/now",
        )
        assertTrue(verdict.score >= 25)
        assertTrue(verdict.links.isNotEmpty())
    }
}
