package com.example.shieldguard.scanner

data class ThreatIntelVerdict(
    val score: Int,      // 0..100
    val label: String,   // e.g. "adware", "trojan"
)

/**
 * Cloud threat-intelligence contract. Send only the SHA-256 of an APK, never the file itself.
 * Return null when the hash is unknown. Implementations must be fail-safe: the scanner
 * ignores exceptions, so a network outage never blocks a scan.
 */
interface ThreatIntelClient {
    suspend fun lookup(sha256: String): ThreatIntelVerdict?
}

/** Placeholder until a real backend exists. Reports nothing. */
class NoOpThreatIntelClient : ThreatIntelClient {
    override suspend fun lookup(sha256: String): ThreatIntelVerdict? = null
}
