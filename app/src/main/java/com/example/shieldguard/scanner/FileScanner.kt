package com.example.shieldguard.scanner

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** On-demand scan of a file the user picks (e.g. a downloaded APK or the EICAR test file). */
class FileScanner(
    private val context: Context,
    private val signatures: SignatureDatabase,
) {
    data class FileVerdict(
        val name: String,
        val sizeBytes: Long,
        val sha256: String?,
        val threatName: String?,
        val skippedReason: String?,
    )

    suspend fun scan(uri: Uri): FileVerdict = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var name = uri.lastPathSegment ?: "file"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    name = cursor.getString(0) ?: name
                    size = cursor.getLong(1)
                }
            }

        if (size > MAX_BYTES) {
            return@withContext FileVerdict(
                name, size, null, null,
                skippedReason = "larger than ${MAX_BYTES / (1024 * 1024)} MB, not scanned on-device",
            )
        }

        val sha = resolver.openInputStream(uri)?.let { Hashing.sha256(it) }
        val threat = resolver.openInputStream(uri)?.let { signatures.matchContent(it) }
        FileVerdict(name, size, sha, threat, skippedReason = null)
    }

    private companion object {
        const val MAX_BYTES = 100L * 1024 * 1024
    }
}
