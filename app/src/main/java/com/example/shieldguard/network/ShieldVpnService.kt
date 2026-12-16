package com.example.shieldguard.network

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import com.example.shieldguard.ShieldGuardApp
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * DNS-sinkhole VPN. Only DNS queries to VPN_DNS enter the tunnel, so everything else on the
 * device keeps its normal route.
 *
 * For each query: blocked names get an NXDOMAIN reply. Everything else is forwarded to
 * UPSTREAM_DNS through a socket passed to protect(), so it bypasses the tunnel and doesn't loop.
 *
 * Limits: DNS over TCP and DNS-over-HTTPS are not filtered. Only one VPN can be active at a time.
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
        startFilter()
        return START_STICKY
    }

    private fun startFilter() {
        if (running) return
        val pfd = Builder()
            .setSession("ShieldGuard DNS filter")
            .addAddress(VPN_ADDRESS, 32)
            .addDnsServer(VPN_DNS)
            .addRoute(VPN_DNS, 32)
            .setBlocking(true)
            .establish()
        if (pfd == null) {
            stopSelf()          // permission was revoked or another VPN took over
            return
        }
        tunnel = pfd
        running = true
        pool = Executors.newCachedThreadPool()
        worker = Thread({ readLoop(pfd) }, "dns-sinkhole").apply { start() }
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
                        break   // pool shut down: the filter is stopping
                    }
                }
            }
        } catch (e: IOException) {
            // Tunnel closed; the loop ends.
        }
    }

    private fun forward(datagram: Ipv4Udp.Datagram, output: FileOutputStream) {
        try {
            DatagramSocket().use { socket ->
                if (!protect(socket)) return
                socket.soTimeout = UPSTREAM_TIMEOUT_MS
                val upstream = InetAddress.getByName(UPSTREAM_DNS)
                socket.send(DatagramPacket(datagram.payload, datagram.payload.size, upstream, 53))

                val buf = ByteArray(1500)
                val response = DatagramPacket(buf, buf.size)
                socket.receive(response)
                val reply = Ipv4Udp.build(
                    datagram.dstIp, datagram.srcIp, 53, datagram.srcPort,
                    buf.copyOf(response.length),
                )
                write(output, reply)
            }
        } catch (e: IOException) {
            // Upstream timed out or failed; the client will retry.
        }
    }

    private fun write(output: FileOutputStream, packet: ByteArray) {
        synchronized(output) { output.write(packet) }
    }

    private fun stopFilter() {
        running = false
        pool?.shutdownNow()
        pool = null
        tunnel?.close()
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
        private const val UPSTREAM_DNS = "1.1.1.1"
        private const val UPSTREAM_TIMEOUT_MS = 3000
    }
}
