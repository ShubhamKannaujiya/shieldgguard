package com.example.shieldguard.core

import android.content.Context

class AppSettings(context: Context) {

    private val prefs = context.getSharedPreferences("shieldguard_settings", Context.MODE_PRIVATE)

    var realtimeScanning: Boolean
        get() = prefs.getBoolean(KEY_REALTIME, true)
        set(value) = prefs.edit().putBoolean(KEY_REALTIME, value).apply()

    /** Whether the DNS sinkhole should be running. Set by the Settings screen, not by the service. */
    var dnsFilterEnabled: Boolean
        get() = prefs.getBoolean(KEY_DNS_FILTER, false)
        set(value) = prefs.edit().putBoolean(KEY_DNS_FILTER, value).apply()

    private companion object {
        const val KEY_REALTIME = "realtime_scanning"
        const val KEY_DNS_FILTER = "dns_filter"
    }
}
