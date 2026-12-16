package com.example.shieldguard.network

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import com.example.shieldguard.ShieldGuardApp
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.URL
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import javax.net.ssl.HttpsURLConnection

/**
 * Private DNS shield. Runs entirely on the phone, with no VPN server.
 *
 * Only DNS queries enter the tunnel; all other traffic keeps its normal route. For each query:
 * - trackers, ad servers and known-bad domains get an NXDOMAIN reply (blocked on-device);
 * - everything else is sent encrypted as DNS-over-HTTPS to Cloudflare (1.1.1.1), so your ISP and
 *   the Wi-Fi owner can't see or tamper with the names you look up.
 *
 * It does not hide your IP address: that needs a remote server (WireGuard screen) or Tor.
 * ShieldGuard itself is excluded from the tunnel, so its own DoH requests can't loop back in.
 */
class ShieldVpnService : VpnService() {

    private var tunnel: ParcelFileDescriptor? = null
    private var worker: Thread? = null
    private var pool: ExecutorService? = null
    @Volatile private var running = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopFilter()
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            startFilter()
        } catch (e: Exception) {
            stopFilter()
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun startFilter() {
        if (running) return
        val builder = Builder()
            .setSession("ShieldGuard private DNS")
            .addAddress(VPN_ADDRESS, 32)
            .addDnsServer(VPN_DNS)
            .addRoute(VPN_DNS, 32)
            .setBlocking(true)
        runCatching { builder.addDisallowedApplication(packageName) }
        val pfd = builder.establish()
        if (pfd == null) {
            stopSelf()          // permission was revoked or another VPN took over
            return
        }
        tunnel = pfd
        running = true
        pool = Executors.newFixedThreadPool(8)
        worker = Thread({ readLoop(pfd) }, "dns-shield").apply { start() }
    }

    private fun readLoop(pfd: ParcelFileDescriptor) {
        val input = FileInputStream(pfd.fileDescriptor)
        val output = FileOutputStream(pfd.fileDescriptor)
        val blocklist = (application as ShieldGuardApp).container.dnsBlocklist
        val buffer = ByteArray(32767)

        try {
            while (running) {
                val n = input.read(buffer)
                if (n < 0) break
                val datagram = Ipv4Udp.parse(buffer, n) ?: continue
                if (datagram.dstPort != 53) continue

                val name = DnsQueryParser.questionName(datagram.payload)
                if (name != null && DnsQueryParser.isBlocked(name, blocklist)) {
                    val reply = DnsSinkhole.nxdomainReply(datagram.payload) ?: continue
                    write(output, Ipv4Udp.build(datagram.dstIp, datagram.srcIp, 53, datagram.srcPort, reply))
                } else {
                    try {
                        pool?.execute { forward(datagram, output) }
                    } catch (e: RejectedExecutionException) {
                        break   // pool shut down: the shield is stopping
                    }
                }
            }
        } catch (e: IOException) {
            // Tunnel closed; the loop ends.
        } catch (e: RuntimeException) {
            // Malformed packet or shutdown race; the loop ends instead of crashing the app.
        }
    }

    private fun forward(datagram: Ipv4Udp.Datagram, output: FileOutputStream) {
        try {
            val answer = queryDoh(datagram.payload) ?: return
            write(output, Ipv4Udp.build(datagram.dstIp, datagram.srcIp, 53, datagram.srcPort, answer))
        } catch (e: Exception) {
            // Upstream failed or the tunnel closed; the client will retry.
        }
    }

    /** RFC 8484 DNS-over-HTTPS POST. Returns the raw DNS answer, or null on any failure. */
    private fun queryDoh(query: ByteArray): ByteArray? {
        val conn = URL(DOH_URL).openConnection() as HttpsURLConnection
        return try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.setRequestProperty("Content-Type", "application/dns-message")
            conn.setRequestProperty("Accept", "application/dns-message")
            conn.outputStream.use { it.write(query) }
            if (conn.responseCode != 200) null else conn.inputStream.use { it.readBytes() }
        } catch (e: IOException) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun write(output: FileOutputStream, packet: ByteArray) {
        synchronized(output) { output.write(packet) }
    }

    private fun stopFilter() {
        running = false
        pool?.shutdownNow()
        pool = null
        runCatching { tunnel?.close() }
        tunnel = null
        worker = null
    }

    override fun onRevoke() {
        stopFilter()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopFilter()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.example.shieldguard.VPN_STOP"
        private const val VPN_ADDRESS = "10.111.111.1"
        private const val VPN_DNS = "10.111.111.2"
        private const val DOH_URL = "https://1.1.1.1/dns-query"
        private const val TIMEOUT_MS = 5000
    }
}
