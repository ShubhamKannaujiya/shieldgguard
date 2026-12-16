package com.example.shieldguard.network

/** Builds replies for blocked DNS queries. Pure JVM, so it is unit-testable. */
object DnsSinkhole {

    /**
     * Returns an NXDOMAIN reply for [query]: same transaction ID, QR set, RCODE 3, no answers.
     * Returns null if the query is malformed.
     */
    fun nxdomainReply(query: ByteArray): ByteArray? {
        val end = DnsQueryParser.questionEnd(query) ?: return null
        val reply = query.copyOf(end)
        val qFlags = query[2].toInt()
        reply[2] = (0x80 or (qFlags and 0x79)).toByte()     // QR=1, keep opcode and RD, AA=0, TC=0
        reply[3] = (0x80 or 0x03).toByte()                  // RA=1, RCODE=3 (NXDOMAIN)
        for (i in 6..11) reply[i] = 0                       // ANCOUNT, NSCOUNT, ARCOUNT = 0
        return reply
    }
}
