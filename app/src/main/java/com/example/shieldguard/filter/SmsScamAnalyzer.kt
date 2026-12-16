package com.example.shieldguard.filter

import com.example.shieldguard.core.model.ThreatLevel
import com.example.shieldguard.core.model.toThreatLevel

private val CI = RegexOption.IGNORE_CASE

/**
 * Rule-based scam detector for SMS and notification text. Rules are weighted and summed,
 * then the worst link's score adds in at half weight. Replace or augment with an on-device
 * model (TensorFlow Lite) later; keep this as the explainable baseline.
 */
class SmsScamAnalyzer(private val urls: UrlThreatAnalyzer) {

    data class MessageVerdict(
        val score: Int,
        val level: ThreatLevel,
        val reasons: List<String>,
        val links: List<String>,
    )

    private class Rule(val pattern: Regex, val weight: Int, val reason: String)

    private val rules = listOf(
        Rule(
            Regex("""\b(share|send|forward|tell|reply with)\b.{0,40}\b(otp|one[- ]time (password|code)|verification code|pin|cvv)\b""", CI),
            45, "Asks you to share an OTP, PIN or CVV",
        ),
        Rule(
            Regex("""\b(account|card|wallet|sim)\b.{0,30}\b(blocked|suspended|frozen|deactivated|expir(e|ed|y))\b|\bkyc\b""", CI),
            30, "Threatens to block or suspend an account",
        ),
        Rule(
            Regex("""\b(urgent|urgently|immediately|within \d+ (hours?|minutes?)|last chance|expires? today)\b""", CI),
            15, "Creates urgency",
        ),
        Rule(
            Regex("""\b(won|winner|lottery|lucky draw|prize|cashback reward)\b""", CI),
            25, "Prize or reward bait",
        ),
        Rule(
            Regex("""\b(refund|payment|parcel|customs|delivery)\b.{0,40}\b(pending|failed|required|due|fee)\b""", CI),
            15, "Payment or delivery-fee pressure",
        ),
        Rule(
            Regex("""\b(bank|upi|paytm|netflix|amazon|apple id|paypal|irs)\b""", CI),
            10, "Mentions a payment or brand name",
        ),
    )

    fun analyze(message: String): MessageVerdict {
        val reasons = mutableListOf<String>()
        var score = 0

        for (rule in rules) {
            if (rule.pattern.containsMatchIn(message)) {
                score += rule.weight
                reasons += rule.reason
            }
        }

        val links = urls.extractUrls(message)
        val worst = links.map { urls.analyze(it) }.maxByOrNull { it.score }
        if (worst != null && worst.score > 0) {
            score += worst.score / 2
            reasons += "Suspicious link: " + worst.reasons.joinToString("; ")
        }

        val capped = score.coerceIn(0, 100)
        return MessageVerdict(capped, capped.toThreatLevel(), reasons, links)
    }
}
