package com.example.shieldguard.filter

import android.telecom.Call
import android.telecom.CallScreeningService

/**
 * Screens incoming calls. It only runs when the user makes ShieldGuard the call screening app
 * (Settings > Make ShieldGuard the call screener). Screening never sees call audio.
 */
class ShieldCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val number = callDetails.handle?.schemeSpecificPart.orEmpty()
        val block = SpamNumberPolicy.isLikelySpam(number)

        val response = CallResponse.Builder()
            .setDisallowCall(block)
            .setRejectCall(block)
            .setSkipCallLog(block)
            .setSkipNotification(block)
            .build()
        respondToCall(callDetails, response)
    }
}

object SpamNumberPolicy {
    // 1900: premium-rate. 140: telemarketing series in India. Extend from a maintained list.
    private val blockedPrefixes = listOf("1900", "140")

    fun isLikelySpam(raw: String): Boolean {
        val digits = raw.filter { it.isDigit() }
        val national = when {
            digits.length == 12 && digits.startsWith("91") -> digits.drop(2)
            digits.length == 11 && digits.startsWith("0") -> digits.drop(1)
            else -> digits
        }
        return blockedPrefixes.any { national.startsWith(it) }
    }
}
