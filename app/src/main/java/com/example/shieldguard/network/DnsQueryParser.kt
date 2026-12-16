package com.example.shieldguard.network

/** Parses DNS questions from raw DNS messages. Pure JVM, so it is unit-testable. */
object DnsQueryParser {

    private const val HEADER_SIZE = 12

    private class Question(val name: String, val end: Int)

    private fun parseQuestion(packet: ByteArray): Question? {
        if (packet.size <= HEADER_SIZE) return null
        var pos = HEADER_SIZE
        val labels = mutableListOf<String>()
        while (true) {
            if (pos >= packet.size) return null
            val len = packet[pos].toInt() and 0xFF
            if (len == 0) {
                pos += 1
                break
            }
            if ((len and 0xC0) != 0) return null          // compression pointers are invalid in questions
            val start = pos + 1
            val end = start + len
            if (end > packet.size) return null
            labels += String(packet, start, len, Charsets.US_ASCII)
            pos = end
        }
        if (pos + 4 > packet.size) return null           // QTYPE + QCLASS
        return Question(labels.joinToString(".").lowercase(), pos + 4)
    }

    /** The first question's name (e.g. "example.com"), or null if the message is malformed. */
    fun questionName(message: ByteArray): String? = parseQuestion(message)?.name

    /** Offset just past the first question, so a reply can drop trailing records. */
    fun questionEnd(message: ByteArray): Int? = parseQuestion(message)?.end

    /** True if [name] equals a blocked domain or is a subdomain of one. */
    fun isBlocked(name: String, blocked: Set<String>): Boolean =
        blocked.any { name == it || name.endsWith(".$it") }
}
