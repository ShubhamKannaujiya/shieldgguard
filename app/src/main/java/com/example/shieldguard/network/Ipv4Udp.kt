package com.example.shieldguard.network

/** Minimal IPv4 + UDP packet codec for the DNS sinkhole. Pure JVM, so it is unit-testable. */
object Ipv4Udp {

    class Datagram(
        val srcIp: ByteArray,
        val dstIp: ByteArray,
        val srcPort: Int,
        val dstPort: Int,
        val payload: ByteArray,
    )

    /** Parses an IPv4/UDP packet read from the tunnel. Returns null for anything else. */
    fun parse(packet: ByteArray, length: Int = packet.size): Datagram? {
        if (length < 28) return null
        if (((packet[0].toInt() shr 4) and 0x0F) != 4) return null          // IPv4 only
        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < 20 || length < ihl + 8) return null
        if ((packet[9].toInt() and 0xFF) != PROTO_UDP) return null

        val udpLength = u16(packet, ihl + 4)
        val payloadStart = ihl + 8
        val payloadEnd = minOf(length, ihl + udpLength).coerceAtLeast(payloadStart)

        return Datagram(
            srcIp = packet.copyOfRange(12, 16),
            dstIp = packet.copyOfRange(16, 20),
            srcPort = u16(packet, ihl),
            dstPort = u16(packet, ihl + 2),
            payload = packet.copyOfRange(payloadStart, payloadEnd),
        )
    }

    /** Builds an IPv4/UDP packet with valid IP header checksum. UDP checksum is left at 0 (allowed for IPv4). */
    fun build(srcIp: ByteArray, dstIp: ByteArray, srcPort: Int, dstPort: Int, payload: ByteArray): ByteArray {
        val udpLength = 8 + payload.size
        val total = 20 + udpLength
        val p = ByteArray(total)
        p[0] = 0x45.toByte()                       // version 4, IHL 5
        putU16(p, 2, total)
        putU16(p, 6, 0x4000)                       // don't fragment
        p[8] = 64                                  // TTL
        p[9] = PROTO_UDP.toByte()
        srcIp.copyInto(p, 12)
        dstIp.copyInto(p, 16)
        putU16(p, 10, checksum(p, 0, 20))
        putU16(p, 20, srcPort)
        putU16(p, 22, dstPort)
        putU16(p, 24, udpLength)
        payload.copyInto(p, 28)
        return p
    }

    /** Internet checksum (RFC 1071). Returns 0 when run over a header that already contains a valid checksum. */
    fun checksum(buf: ByteArray, off: Int, len: Int): Int {
        var sum = 0L
        var i = 0
        while (i < len) {
            val hi = buf[off + i].toInt() and 0xFF
            val lo = if (i + 1 < len) buf[off + i + 1].toInt() and 0xFF else 0
            sum += (hi shl 8) or lo
            i += 2
        }
        while ((sum shr 16) != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }

    private const val PROTO_UDP = 17

    private fun u16(b: ByteArray, o: Int): Int =
        ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)

    private fun putU16(b: ByteArray, o: Int, v: Int) {
        b[o] = (v shr 8).toByte()
        b[o + 1] = v.toByte()
    }
}
