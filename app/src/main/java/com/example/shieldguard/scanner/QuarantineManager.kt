package com.example.shieldguard.scanner

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs

/**
 * Moves infected files into ShieldGuard's private storage, where no other app can open or run them.
 * They can be restored to their original place or deleted for good.
 */
class QuarantineManager(context: Context) {

    data class Item(
        val id: String,
        val originalPath: String,
        val sizeBytes: Long,
        val threat: String,
        val quarantinedAt: Long,
    ) {
        val fileName: String get() = originalPath.substringAfterLast('/')
    }

    private val dir = File(context.filesDir, "quarantine").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("quarantine", Context.MODE_PRIVATE)

    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<Item>> = _items.asStateFlow()

    /** Returns true if the file was moved out of shared storage. */
    @Synchronized
    fun quarantine(file: File, threat: String): Boolean {
        if (!file.isFile) return false
        val id = "${System.currentTimeMillis()}_${abs(file.path.hashCode())}"
        val target = File(dir, "$id.quar")
        val size = file.length()
        if (!move(file, target)) return false
        save(_items.value + Item(id, file.path, size, threat, System.currentTimeMillis()))
        return true
    }

    /** Puts the file back where it was. Fails if something already exists at that path. */
    @Synchronized
    fun restore(item: Item): Boolean {
        val source = File(dir, "${item.id}.quar")
        val dest = File(item.originalPath)
        if (dest.exists() || !source.exists()) return false
        dest.parentFile?.mkdirs()
        if (!move(source, dest)) return false
        save(_items.value.filterNot { it.id == item.id })
        return true
    }

    @Synchronized
    fun delete(item: Item) {
        File(dir, "${item.id}.quar").delete()
        save(_items.value.filterNot { it.id == item.id })
    }

    /** rename() fails across storage volumes, so fall back to copy + delete; undo the copy on failure. */
    private fun move(from: File, to: File): Boolean {
        if (from.renameTo(to)) return true
        return try {
            from.copyTo(to, overwrite = true)
            if (from.delete()) {
                true
            } else {
                to.delete()
                false
            }
        } catch (e: Exception) {
            to.delete()
            false
        }
    }

    private fun load(): List<Item> = runCatching {
        val array = JSONArray(prefs.getString(KEY_INDEX, "[]"))
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            Item(
                id = o.getString("id"),
                originalPath = o.getString("path"),
                sizeBytes = o.optLong("size"),
                threat = o.optString("threat"),
                quarantinedAt = o.optLong("at"),
            )
        }
    }.getOrDefault(emptyList())

    private fun save(items: List<Item>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("path", item.originalPath)
                    .put("size", item.sizeBytes)
                    .put("threat", item.threat)
                    .put("at", item.quarantinedAt),
            )
        }
        prefs.edit().putString(KEY_INDEX, array.toString()).apply()
        _items.value = items
    }

    private companion object {
        const val KEY_INDEX = "index"
    }
}
