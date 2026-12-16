package com.example.shieldguard.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import com.example.shieldguard.core.model.Finding
import com.example.shieldguard.core.model.Severity
import java.io.File
import java.net.Inet4Address

class WifiInspector(private val context: Context) {

    enum class Security { OPEN, WEP, WPA, WPA2, WPA3, UNKNOWN }

    data class WifiReport(
        val connected: Boolean,
        val ssid: String?,
        val bssid: String?,
        val security: Security,
        val ipAddress: String?,
        val dnsServers: List<String>,
        val captivePortal: Boolean,
        val gatewayMac: String?,
        val gatewayChanged: Boolean,
        val findings: List<Finding>,
        val risk: Int,               // 0..100, higher = worse
    )

    /**
     * Inspects the active Wi-Fi connection. SSID, BSSID and scan results need location permission;
     * without it those fields come back null and security is UNKNOWN. Every system call is guarded,
     * because OEM builds throw SecurityException in different places.
     */
    fun inspect(): WifiReport {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return unavailable()
        val wm = context.applicationContext.getSystemService(WifiManager::class.java) ?: return unavailable()

        val network = runCatching { cm.activeNetwork }.getOrNull()
        val caps = network?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }
        if (network == null || caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            return unavailable()
        }

        @Suppress("DEPRECATION")
        val info = runCatching { wm.connectionInfo }.getOrNull()
        val ssid = info?.ssid?.takeUnless { it == WifiManager.UNKNOWN_SSID }?.removeSurrounding("\"")
        val bssid = info?.bssid?.takeUnless { it == "02:00:00:00:00:00" }

        val capabilities = bssid?.let { id ->
            runCatching { wm.scanResults.orEmpty().firstOrNull { it.BSSID == id }?.capabilities }.getOrNull()
        }
        val security = capabilities?.let { classify(it) } ?: Security.UNKNOWN

        val lp = runCatching { cm.getLinkProperties(network) }.getOrNull()
        val ip = lp?.linkAddresses?.firstOrNull { it.address is Inet4Address }?.address?.hostAddress
        val dns = lp?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()
        val captive = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)

        // ARP check: if the gateway's MAC changes for the same network, someone may be spoofing it.
        val gatewayMac = runCatching { gatewayIpOf(wm)?.let { macFromArp(it) } }.getOrNull()
        val prefs = context.getSharedPreferences("wifi_inspector", Context.MODE_PRIVATE)
        val key = "gw_mac|" + (ssid ?: "unknown")
        val previous = prefs.getString(key, null)
        val changed = gatewayMac != null && previous != null && previous != gatewayMac
        if (gatewayMac != null) prefs.edit().putString(key, gatewayMac).apply()

        val findings = mutableListOf<Finding>()
        when (security) {
            Security.OPEN -> findings += Finding(
                "wifi_open", "Open network",
                "No encryption. Anyone nearby can read or alter traffic.", Severity.HIGH,
            )
            Security.WEP -> findings += Finding(
                "wifi_wep", "WEP encryption",
                "WEP is broken and can be cracked in minutes.", Severity.CRITICAL,
            )
            Security.WPA -> findings += Finding(
                "wifi_wpa", "Legacy WPA",
                "WPA1 is outdated. Prefer WPA2 or WPA3.", Severity.MEDIUM,
            )
            else -> Unit
        }
        if (captive) findings += Finding(
            "captive", "Captive portal",
            "This network wants you to sign in. Don't enter passwords or card details on unexpected pages.",
            Severity.LOW,
        )
        if (changed) findings += Finding(
            "arp_change", "Gateway changed",
            "The router's MAC address differs from the last visit. This can indicate ARP spoofing.",
            Severity.CRITICAL,
        )

        val risk = findings.sumOf { it.severity.risk() }.coerceAtMost(100)
        return WifiReport(
            connected = true,
            ssid = ssid,
            bssid = bssid,
            security = security,
            ipAddress = ip,
            dnsServers = dns,
            captivePortal = captive,
            gatewayMac = gatewayMac,
            gatewayChanged = changed,
            findings = findings,
            risk = risk,
        )
    }

    /** Maps a scan-result capability string such as "[WPA2-PSK-CCMP][ESS]" to a security level. */
    fun classify(capabilities: String): Security {
        val c = capabilities.uppercase()
        return when {
            "WPA3" in c || "SAE" in c -> Security.WPA3
            "WPA2" in c || "RSN" in c -> Security.WPA2
            "WPA" in c -> Security.WPA
            "WEP" in c -> Security.WEP
            "ESS" in c -> Security.OPEN
            else -> Security.UNKNOWN
        }
    }

    /** Report used when there is no Wi-Fi connection or it can't be read. */
    fun unavailable() = WifiReport(
        connected = false, ssid = null, bssid = null, security = Security.UNKNOWN,
        ipAddress = null, dnsServers = emptyList(), captivePortal = false,
        gatewayMac = null, gatewayChanged = false, findings = emptyList(), risk = 0,
    )

    private fun Severity.risk(): Int = when (this) {
        Severity.CRITICAL -> 80
        Severity.HIGH -> 50
        Severity.MEDIUM -> 25
        Severity.LOW -> 5
        Severity.INFO -> 0
    }

    @Suppress("DEPRECATION")
    private fun gatewayIpOf(wm: WifiManager): String? {
        val gw = wm.dhcpInfo?.gateway ?: return null
        if (gw == 0) return null
        return "${gw and 0xff}.${(gw shr 8) and 0xff}.${(gw shr 16) and 0xff}.${(gw shr 24) and 0xff}"
    }

    /** Reads the kernel ARP table. Newer Android versions may restrict this, so null is a normal result. */
    private fun macFromArp(ip: String): String? =
        File("/proc/net/arp").takeIf { it.canRead() }
            ?.readLines()
            ?.drop(1)
            ?.map { it.trim().split(Regex("\\s+")) }
            ?.firstOrNull { it.size >= 4 && it[0] == ip }
            ?.get(3)
            ?.takeIf { it != "00:00:00:00:00:00" }
}
