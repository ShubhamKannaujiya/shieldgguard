package com.example.shieldguard.scanner

import java.io.InputStream
import java.security.MessageDigest

object Hashing {
    /** Streams the input (closing it) and returns the lowercase hex SHA-256. */
    fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        input.use { stream ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = stream.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
