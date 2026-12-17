package com.example.shieldguard.core

import android.content.Context

class AppSettings(context: Context) {

    private val prefs = context.getSharedPreferences("shieldguard_settings", Context.MODE_PRIVATE)

    var realtimeScanning: Boolean
        get() = prefs.getBoolean(KEY_REALTIME, true)
        set(value) = prefs.edit().putBoolean(KEY_REALTIME, value).apply()

    /** Whether the DNS shield should be running. Set by the Settings screen, not by the service. */
    var dnsFilterEnabled: Boolean
        get() = prefs.getBoolean(KEY_DNS_FILTER, false)
        set(value) = prefs.edit().putBoolean(KEY_DNS_FILTER, value).apply()

    /** Apps the user reviewed and marked as trusted. They don't count against the score. */
    var trustedApps: Set<String>
        get() = prefs.getStringSet(KEY_TRUSTED, emptySet())?.toSet() ?: emptySet()
        set(value) = prefs.edit().putStringSet(KEY_TRUSTED, value.toSet()).apply()

    fun setTrusted(packageName: String, trusted: Boolean) {
        trustedApps = if (trusted) trustedApps + packageName else trustedApps - packageName
    }

    private companion object {
        const val KEY_REALTIME = "realtime_scanning"
        const val KEY_DNS_FILTER = "dns_filter"
        const val KEY_TRUSTED = "trusted_apps"
    }
}
