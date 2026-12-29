package com.salz.rxplayer.data

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * Disk cache for API JSON responses. One file per cache key, named by SHA-256
 * of the key so arbitrary URLs/queries map to safe filenames. Bounded by entry
 * count; oldest files are evicted first.
 */
class CacheStore(context: Context) {
    private val dir = File(context.filesDir, "rx_cache").apply { mkdirs() }

    fun read(key: String): String? {
        val file = fileFor(key)
        if (!file.exists()) return null
        return runCatching { file.readText() }.getOrNull()
    }

    fun write(key: String, body: String) {
        runCatching {
            val file = fileFor(key)
            val tmp = File(dir, "${file.name}.tmp")
            tmp.writeText(body)
            if (!tmp.renameTo(file)) {
                file.writeText(body)
                tmp.delete()
            }
            prune()
        }
    }

    private fun prune() {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return
        if (files.size <= MAX_ENTRIES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_ENTRIES)
            .forEach { it.delete() }
    }

    private fun fileFor(key: String): File = File(dir, sha256(key) + ".json")

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val MAX_ENTRIES = 400
    }
}
