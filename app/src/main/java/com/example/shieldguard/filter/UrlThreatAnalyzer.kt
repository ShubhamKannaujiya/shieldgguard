package com.example.shieldguard.filter

import java.net.URI

/**
 * Scores a single link for phishing and malware indicators. Pure JVM, so it is unit-testable.
 * [blockedDomains] is matched on the host and its subdomains.
 */
class UrlThreatAnalyzer(private val blockedDomains: Set<String>) {

    data class UrlVerdict(
        val url: String,
        val host: String?,
        val score: Int,            // 0..100
        val reasons: List<String>,
    )

    fun analyze(raw: String): UrlVerdict {
        val trimmed = raw.trim()
        val hasScheme = "://" in trimmed
        val uri = try {
            URI(if (hasScheme) trimmed else "http://$trimmed")
        } catch (e: Exception) {
            return UrlVerdict(raw, null, 20, listOf("Malformed link"))
        }
        val host = uri.host?.lowercase()
            ?: return UrlVerdict(raw, null, 20, listOf("No host name"))

        val reasons = mutableListOf<String>()
        var score = 0
        fun flag(points: Int, reason: String) {
            score += points
            reasons += reason
        }

        if (isBlocked(host)) flag(100, "Known malicious domain")
        if (hasScheme && uri.scheme.equals("http", ignoreCase = true)) flag(10, "Unencrypted http://")
        if (uri.rawUserInfo != null) flag(30, "Contains user info (@) that can disguise the real host")
        if (IPV4.matches(host)) flag(35, "Raw IP address instead of a domain")
        if ("xn--" in host) flag(25, "Punycode domain (possible lookalike)")
        if (host in SHORTENERS) flag(15, "URL shortener hides the destination")
        if (host.substringAfterLast('.') in SUSPICIOUS_TLDS) flag(15, "High-abuse top-level domain")
        if (LURE_WORDS.any { it in host }) flag(20, "Login or verify wording in the domain")
        val path = uri.rawPath?.lowercase().orEmpty()
        if (LURE_WORDS.any { it in path }) flag(20, "Login or verify wording in the path")
        if (host.count { it == '.' } >= 4) flag(10, "Long chain of subdomains")

        return UrlVerdict(raw, host, score.coerceAtMost(100), reasons)
    }

    /** Finds links in free text, including bare domains such as example.xyz/path. */
    fun extractUrls(text: String): List<String> =
        URL_REGEX.findAll(text).map { it.value.trimEnd('.', ',', ')', '!', '?') }.toList()

    private fun isBlocked(host: String): Boolean =
        host in blockedDomains || blockedDomains.any { host.endsWith(".$it") }

    companion object {
        private val IPV4 = Regex("""\d{1,3}(\.\d{1,3}){3}""")
        private val URL_REGEX = Regex(
            """(?i)\b(?:https?://|www\.)\S+|\b[a-z0-9-]+\.(?:com|net|org|in|xyz|top|click|tk|ml|ga|gq|cf|zip|mov)\b(?:/\S*)?""",
        )
        private val SHORTENERS = setOf("bit.ly", "tinyurl.com", "t.co", "goo.gl", "cutt.ly", "rb.gy", "is.gd")
        private val SUSPICIOUS_TLDS = setOf("xyz", "top", "click", "tk", "ml", "ga", "gq", "cf", "zip", "mov")
        private val LURE_WORDS = listOf("login", "verify", "secure", "account", "update", "wallet", "kyc")
    }
}

/**
 * Placeholder entries. .invalid is a reserved TLD that never resolves.
 * Replace with a maintained feed and check its license before shipping.
 */
object BuiltInBlocklist {
    val domains: Set<String> = setOf("phish-test.invalid", "login-verify-account.invalid")
}
