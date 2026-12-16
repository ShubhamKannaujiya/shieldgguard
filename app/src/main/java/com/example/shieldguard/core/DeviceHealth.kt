package com.example.shieldguard.core

import android.os.Build
import java.io.File
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

class DeviceHealth {

    /** Days since the Android security patch date, or null if the device does not report one. */
    fun patchAgeDays(now: Long = System.currentTimeMillis()): Int? {
        val raw = Build.VERSION.SECURITY_PATCH
        if (raw.isNullOrBlank()) return null
        return try {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(raw) ?: return null
            TimeUnit.MILLISECONDS.toDays(now - date.time).toInt().coerceAtLeast(0)
        } catch (e: ParseException) {
            null
        }
    }

    /**
     * Heuristic root check. It can be bypassed by a determined attacker and gives false
     * negatives on hardened devices. Use it as a signal, not as proof.
     */
    fun isRooted(): Boolean {
        val testKeys = Build.TAGS.orEmpty().contains("test-keys")
        val suBinaries = listOf(
            "/system/bin/su", "/system/xbin/su", "/sbin/su", "/system/su",
            "/su/bin/su", "/data/local/xbin/su", "/data/local/bin/su",
        )
        return testKeys || suBinaries.any { File(it).exists() }
    }
}
