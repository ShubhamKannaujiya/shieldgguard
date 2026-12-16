package com.example.shieldguard.scanner

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

/** Scans a file the user picks, or (full scan) every file in shared storage. */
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

    data class StorageScanResult(
        val filesScanned: Int,
        val threats: List<FileVerdict>,
        val skipped: Boolean,
    )

    suspend fun scan(uri: Uri): FileVerdict = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var name = uri.lastPathSegment ?: "file"
        var size = -1L
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        name = cursor.getString(0) ?: name
                        size = cursor.getLong(1)
                    }
                }
        }

        if (size > MAX_BYTES) {
            return@withContext FileVerdict(
                name, size, null, null,
                skippedReason = "larger than ${MAX_BYTES / (1024 * 1024)} MB, not scanned on-device",
            )
        }

        try {
            val sha = resolver.openInputStream(uri)?.use { Hashing.sha256(it) }
            val threat = when {
                sha != null && signatures.isKnownBadHash(sha) -> "Known malicious file"
                else -> resolver.openInputStream(uri)?.let { signatures.matchContent(it) }
            }
            FileVerdict(name, size, sha, threat, skippedReason = null)
        } catch (e: Exception) {
            FileVerdict(name, size, null, null, skippedReason = "could not be read")
        }
    }

    /**
     * Walks shared storage (internal storage root) and checks every readable file.
     * Skips Android/data and Android/obb, which other apps own. Needs all-files access on Android 11+.
     */
    suspend fun scanStorage(
        onProgress: (count: Int, current: String) -> Unit = { _, _ -> },
    ): StorageScanResult = withContext(Dispatchers.IO) {
        val root = Environment.getExternalStorageDirectory()
        if (root == null || !root.canRead()) {
            return@withContext StorageScanResult(0, emptyList(), skipped = true)
        }
        var count = 0
        val threats = mutableListOf<FileVerdict>()
        root.walkTopDown()
            .onEnter { dir -> !(dir.name == "Android" && dir.parentFile == root) }
            .onFail { _, _ -> }
            .filter { it.isFile }
            .take(MAX_FILES)
            .forEach { file ->
                ensureActive()
                count++
                if (count % 20 == 0) onProgress(count, file.name)
                val verdict = runCatching { scanLocalFile(file) }.getOrNull()
                if (verdict?.threatName != null) threats += verdict
            }
        StorageScanResult(count, threats, skipped = false)
    }

    private fun scanLocalFile(file: File): FileVerdict {
        val size = file.length()
        val relative = file.path.removePrefix(Environment.getExternalStorageDirectory().path).trimStart('/')
        if (size > MAX_FULL_SCAN_BYTES) return FileVerdict(relative, size, null, null, "too large")
        val isApk = file.extension.equals("apk", ignoreCase = true)
        val sha = if (isApk) file.inputStream().use { Hashing.sha256(it) } else null
        val threat = if (sha != null && signatures.isKnownBadHash(sha)) {
            "Known malicious APK"
        } else {
            signatures.matchContent(file.inputStream())
        }
        return FileVerdict(relative, size, sha, threat, skippedReason = null)
    }

    private companion object {
        const val MAX_BYTES = 100L * 1024 * 1024
        const val MAX_FULL_SCAN_BYTES = 50L * 1024 * 1024
        const val MAX_FILES = 50_000
    }
}
