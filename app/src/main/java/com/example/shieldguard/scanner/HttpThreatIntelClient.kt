package com.example.shieldguard.scanner

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Looks up APK hashes on your backend. Only the SHA-256 is sent, never the file.
 *
 * Contract:
 *   POST {baseUrl}/v1/hash-lookup
 *   request:  {"sha256": "<hex>"}
 *   response: 404 if unknown, or 200 with {"known": true, "score": 0..100, "label": "..."}
 *
 * Failures throw IOException; AppScanner ignores them so a network problem never blocks a scan.
 */
class HttpThreatIntelClient(
    private val baseUrl: String,
    private val apiKey: String = "",
) : ThreatIntelClient {

    override suspend fun lookup(sha256: String): ThreatIntelVerdict? = withContext(Dispatchers.IO) {
        val conn = (URL("${baseUrl.trimEnd('/')}/v1/hash-lookup").openConnection() as HttpURLConnection)
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            if (apiKey.isNotBlank()) conn.setRequestProperty("Authorization", "Bearer $apiKey")

            conn.outputStream.use { it.write(JSONObject().put("sha256", sha256).toString().toByteArray()) }

            when (conn.responseCode) {
                404 -> null
                in 200..299 -> {
                    val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                    if (!json.optBoolean("known", false)) {
                        null
                    } else {
                        ThreatIntelVerdict(
                            score = json.optInt("score", 0).coerceIn(0, 100),
                            label = json.optString("label", "unknown"),
                        )
                    }
                }
                else -> throw IOException("Threat-intel HTTP ${conn.responseCode}")
            }
        } finally {
            conn.disconnect()
        }
    }

    private companion object {
        const val TIMEOUT_MS = 3000
    }
}
