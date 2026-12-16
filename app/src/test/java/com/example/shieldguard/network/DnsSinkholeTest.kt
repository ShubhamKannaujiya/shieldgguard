package com.example.shieldguard.network

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class DnsSinkholeTest {

    private val client = byteArrayOf(10, 111, 111, 1)
    private val dns = byteArrayOf(10, 111, 111, 2)

    /** A standard A-record query: header (ID 0x1234, RD set) + QNAME + QTYPE/QCLASS. */
    private fun dnsQuery(name: String): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x12, 0x34, 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0))
        name.split('.').forEach { label ->
            out.write(label.length)
            out.write(label.toByteArray())
        }
        out.write(0)
        out.write(byteArrayOf(0, 1, 0, 1))
        return out.toByteArray()
    }

    @Test
    fun parsesQuestionNameFromQuery() {
        val query = dnsQuery("ads.phish-test.invalid")
        assertEquals("ads.phish-test.invalid", DnsQueryParser.questionName(query))
    }

    @Test
    fun blocklistMatchesDomainAndSubdomainsOnly() {
        val blocked = setOf("phish-test.invalid")
        assertTrue(DnsQueryParser.isBlocked("phish-test.invalid", blocked))
        assertTrue(DnsQueryParser.isBlocked("a.b.phish-test.invalid", blocked))
        assertTrue(!DnsQueryParser.isBlocked("notphish-test.invalid", blocked))
    }

    @Test
    fun nxdomainReplyKeepsIdAndSetsRcode3() {
        val query = dnsQuery("ads.phish-test.invalid")
        val reply = DnsSinkhole.nxdomainReply(query)!!
        assertEquals(0x12, reply[0].toInt() and 0xFF)
        assertEquals(0x34, reply[1].toInt() and 0xFF)
        assertTrue("QR bit must be set", (reply[2].toInt() and 0x80) != 0)
        assertEquals(3, reply[3].toInt() and 0x0F)                  // RCODE = NXDOMAIN
        assertEquals(0, (reply[6].toInt() shl 8) or reply[7].toInt()) // ANCOUNT = 0
    }

    @Test
    fun ipv4UdpRoundTripWithValidChecksum() {
        val query = dnsQuery("example.com")
        val packet = Ipv4Udp.build(dns, client, 53, 40000, query)

        // A valid IPv4 header sums to zero, checksum included.
        assertEquals(0, Ipv4Udp.checksum(packet, 0, 20))

        val parsed = Ipv4Udp.parse(packet)!!
        assertArrayEquals(dns, parsed.srcIp)
        assertArrayEquals(client, parsed.dstIp)
        assertEquals(53, parsed.srcPort)
        assertEquals(40000, parsed.dstPort)
        assertArrayEquals(query, parsed.payload)
    }

    @Test
    fun nonUdpPacketsAreIgnored() {
        val packet = Ipv4Udp.build(dns, client, 53, 40000, ByteArray(12))
        packet[9] = 6   // TCP
        assertEquals(null, Ipv4Udp.parse(packet))
    }
}
