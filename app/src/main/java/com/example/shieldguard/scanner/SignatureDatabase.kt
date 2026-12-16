package com.example.shieldguard.scanner

import java.io.InputStream

/**
 * Local signatures: exact-hash matches for known-bad APKs, plus byte-pattern matches for content.
 * The EICAR entry is the industry-standard harmless antivirus test string, useful for end-to-end testing.
 */
class SignatureDatabase(
    private val knownBadSha256: Set<String> = emptySet(),
    private val contentSignatures: List<ContentSignature> = listOf(EICAR),
) {
    data class ContentSignature(val name: String, val pattern: String)

    fun isKnownBadHash(sha256: String): Boolean = sha256.lowercase() in knownBadSha256

    /**
     * Streams [input] (closing it) and returns the name of the first matching signature, or null.
     * Keeps an overlap between chunks so a pattern split across two reads is still found.
     */
    fun matchContent(input: InputStream): String? {
        val overlap = contentSignatures.maxOf { it.pattern.length } - 1
        val buffer = ByteArray(64 * 1024)
        var carry = ""
        input.use { stream ->
            while (true) {
                val read = stream.read(buffer)
                if (read == -1) break
                val window = carry + String(buffer, 0, read, Charsets.ISO_8859_1)
                contentSignatures.firstOrNull { window.contains(it.pattern) }?.let { return it.name }
                carry = window.takeLast(overlap)
            }
        }
        return null
    }

    companion object {
        val EICAR = ContentSignature(
            name = "EICAR test file (harmless)",
            pattern = "X5O!P%@AP[4\\PZX54(P^)7CC)7}\$EICAR-STANDARD-ANTIVIRUS-TEST-FILE!\$H+H*",
        )
    }
}
