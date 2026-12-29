package com.salz.rxplayer.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Disk cache for preview MP4 clips. Each preview URL maps to one file under
 * cacheDir/preview_cache (SHA-256 name). Files are downloaded once — on card
 * appearance (prefetch) or on first preview playback — and reused offline.
 * Bounded to 200 MB, oldest files evicted first.
 */
class PreviewStore(context: Context, private val client: OkHttpClient) {
    private val dir = File(context.cacheDir, "preview_cache").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val semaphore = Semaphore(2)
    private val inFlight = ConcurrentHashMap<String, Job>()

    fun localFile(url: String): File? {
        val f = fileFor(url)
        return if (f.exists() && f.length() > 0) f else null
    }

    /** Returns the local cached file, downloading it first when absent. */
    suspend fun ensure(url: String): File? {
        if (url.isBlank()) return null
        localFile(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            semaphore.withPermit {
                localFile(url) ?: download(url)
            }
        }
    }

    /** Silent background download so a card's preview is on disk before it is opened. */
    fun prefetch(url: String?) {
        if (url.isNullOrBlank()) return
        if (localFile(url) != null) return
        if (inFlight.containsKey(url)) return
        val job = scope.launch {
            try {
                ensure(url)
            } finally {
                inFlight.remove(url)
            }
        }
        inFlight[url] = job
    }

    private fun download(url: String): File? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "RxPlayer/1.0 (Android)")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val body = response.body ?: return@use null
            val dest = fileFor(url)
            val tmp = File(dir, dest.name + ".tmp")
            tmp.outputStream().use { out -> body.byteStream().copyTo(out) }
            if (tmp.renameTo(dest)) dest else {
                dest.writeBytes(tmp.readBytes())
                tmp.delete()
                dest
            }
        }
    }.getOrNull()?.also { prune() }

    private fun prune() {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".mp4") } ?: return
        var total = files.sumOf { it.length() }
        if (total <= MAX_BYTES) return
        files.sortedBy { it.lastModified() }.forEach { f ->
            if (total <= MAX_BYTES) return@forEach
            total -= f.length()
            f.delete()
        }
    }

    private fun fileFor(url: String): File = File(dir, sha256(url) + ".mp4")

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val MAX_BYTES = 200L * 1024 * 1024
    }
}
