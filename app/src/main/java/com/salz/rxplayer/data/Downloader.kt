package com.salz.rxplayer.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment

/**
 * Queues a video download through the system DownloadManager. Files land in
 * shared storage at Download/RX Player/ with a progress notification, so the
 * transfer keeps running while the app is backgrounded or swiped away.
 */
object Downloader {

    fun enqueue(
        context: Context,
        url: String,
        title: String,
        label: String,
        id: String,
    ): Boolean = runCatching {
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val ext = extensionOf(url).ifBlank { "mp4" }
        val cleanTitle = sanitizeFileName(title).take(60).ifBlank { "rx_video" }
        val cleanLabel = label.replace(Regex("""[^A-Za-z0-9]+"""), "_").trim('_').ifBlank { "video" }
        val suffix = id.replace(Regex("""[^A-Za-z0-9]+"""), "").take(16)
        val fileName = buildString {
            append(cleanTitle)
            append('_')
            append(cleanLabel)
            if (suffix.isNotBlank()) append('_').append(suffix)
            append('.')
            append(ext)
        }
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(title.ifBlank { "Video" })
            .setDescription("RX Player · $label")
            .setMimeType(if (ext == "mp4") "video/mp4" else "application/octet-stream")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)
            .addRequestHeader("User-Agent", RxApi.USER_AGENT)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "RX Player/$fileName")
        manager.enqueue(request)
        true
    }.getOrDefault(false)

    private fun sanitizeFileName(text: String): String = text
        .replace(Regex("""[\\/:*?"<>|\r\n]+"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()

    private fun extensionOf(url: String): String {
        val name = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
        return if (name.contains('.')) name.substringAfterLast('.').lowercase() else ""
    }
}
