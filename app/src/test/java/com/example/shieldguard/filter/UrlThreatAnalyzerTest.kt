package com.example.shieldguard.filter

import org.junit.Assert.assertTrue
import org.junit.Test

class UrlThreatAnalyzerTest {

    private val analyzer = UrlThreatAnalyzer(BuiltInBlocklist.domains)

    @Test
    fun rawIpOverHttpWithLoginPathIsHighRisk() {
        val verdict = analyzer.analyze("http://192.168.1.5/login")
        assertTrue("score was ${verdict.score}", verdict.score >= 60)
    }

    @Test
    fun blockedDomainAndSubdomainAreBlocked() {
        assertTrue(analyzer.analyze("https://phish-test.invalid/x").score >= 100)
        assertTrue(analyzer.analyze("https://mail.phish-test.invalid/x").score >= 100)
    }

    @Test
    fun plainHttpsHomepageIsLowRisk() {
        assertTrue(analyzer.analyze("https://www.example.com").score < 40)
    }
}
