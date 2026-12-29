package com.salz.rxplayer.data

import kotlinx.serialization.Serializable

@Serializable
data class SearchResponse(
    val source: String = "",
    val query: String? = null,
    val page: Int = 1,
    val count: Int = 0,
    val hasNext: Boolean = false,
    val lastPage: Int = 1,
    val results: List<VideoItem> = emptyList(),
)

@Serializable
data class VideoItem(
    val id: String = "",
    val videoId: String = "",
    val title: String = "",
    val url: String = "",
    val image: String? = null,
    val preview: String? = null,
    val duration: String? = null,
    val durationSeconds: Int? = null,
    val quality: String? = null,
    val views: Int? = null,
    val viewsText: String? = null,
    val rating: Double? = null,
    val uploader: String? = null,
)

@Serializable
data class VideoLinks(
    val low: String? = null,
    val high: String? = null,
    val hls: String? = null,
)

@Serializable
data class Votes(
    val up: Int = 0,
    val down: Int = 0,
)

@Serializable
data class DownloadLink(
    val label: String = "",
    val url: String = "",
)

@Serializable
data class RelatedItem(
    val id: String = "",
    val videoId: String = "",
    val title: String = "",
    val url: String = "",
    val image: String? = null,
    val duration: String? = null,
    val rating: Double? = null,
    val views: Int? = null,
    val uploader: String? = null,
    val uploaderName: String? = null,
    val uploaderUrl: String? = null,
)

@Serializable
data class DetailResponse(
    val source: String = "",
    val id: String = "",
    val videoId: String = "",
    val title: String = "",
    val url: String = "",
    val description: String? = null,
    val image: String? = null,
    val duration: String? = null,
    val durationSeconds: Int? = null,
    val quality: String? = null,
    val views: Int? = null,
    val rating: Double? = null,
    val votes: Votes? = null,
    val comments: Int? = null,
    val uploader: String? = null,
    val uploaderName: String? = null,
    val uploaderUrl: String? = null,
    val categories: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val uploadDate: String? = null,
    val video: VideoLinks = VideoLinks(),
    val downloads: List<DownloadLink> = emptyList(),
    val related: List<RelatedItem> = emptyList(),
)

/** One selectable playback source shown in the resolution picker under the player. */
data class SourceOption(
    val label: String,
    val url: String,
)

/**
 * Resolves the detail payload's video links into a deduplicated, ordered list
 * of playable options: HLS first (adaptive), then High, then Low. When the API
 * returns the same URL for high and low (sd-only upload) the duplicate is
 * dropped.
 */
fun DetailResponse.sourceOptions(): List<SourceOption> {
    val out = mutableListOf<SourceOption>()
    val seen = mutableSetOf<String>()
    fun add(label: String, url: String?) {
        val clean = url?.trim().orEmpty()
        if (clean.isEmpty() || !seen.add(clean)) return
        out += SourceOption(label, clean)
    }
    add("HLS", video.hls)
    val highLabel = quality?.takeIf { it.isNotBlank() }?.let { "High · $it" } ?: "High"
    add(highLabel, video.high)
    add("Low", video.low)
    return out
}

/** One downloadable file (MP4) shown in the resolution picker. HLS playlists are excluded. */
data class DownloadOption(
    val label: String,
    val url: String,
)

/**
 * Direct-download files for the resolution picker. Sourced from `downloads`
 * (labels come from the API); HLS/m3u8 playlists are dropped because a
 * playlist file is not a video. Falls back to video.high/low when the API
 * returns no downloads array. Duplicate URLs are removed.
 */
fun DetailResponse.downloadOptions(): List<DownloadOption> {
    val out = mutableListOf<DownloadOption>()
    val seen = mutableSetOf<String>()
    fun add(label: String, url: String?) {
        val clean = url?.trim().orEmpty()
        if (clean.isEmpty() || !seen.add(clean)) return
        val ext = urlExtension(clean)
        if (ext == "m3u8" || ext == "m3u") return
        val base = label.ifBlank { "MP4" }
        val q = quality?.takeIf { it.isNotBlank() }
        val full = if (q != null && !base.contains(q, ignoreCase = true)) "$base · $q" else base
        out += DownloadOption(full, clean)
    }
    downloads.forEach { add(it.label, it.url) }
    if (out.isEmpty()) {
        add("High", video.high)
        add("Low", video.low)
    }
    return out
}

/** Matches the 10-digit Unix epoch embedded in signed CDN URLs (`secure=sig,epoch` and `/h/sig,epoch/`). */
private val SIGNED_EPOCH = Regex("""[,/](\d{10})(?=[/?]|$)""")

/** Unix epoch (seconds) when a signed CDN URL stops working, or null when the URL is unsigned. */
fun signedExpiryEpoch(url: String): Long? =
    SIGNED_EPOCH.find(url)?.groupValues?.getOrNull(1)?.toLongOrNull()

/** True when the URL carries a `secure` epoch that has already passed (with a safety skew). */
fun isSignedUrlExpired(
    url: String,
    skewMs: Long = 60_000L,
    now: Long = System.currentTimeMillis(),
): Boolean {
    val exp = signedExpiryEpoch(url) ?: return false
    return exp * 1000L <= now + skewMs
}

/** Earliest expiry across every media link in the detail payload, or null if none are signed. */
fun DetailResponse.signedExpiresAt(): Long? {
    val urls = buildList {
        video.hls?.let { add(it) }
        video.high?.let { add(it) }
        video.low?.let { add(it) }
        downloads.forEach { add(it.url) }
    }
    return urls.mapNotNull { signedExpiryEpoch(it) }.minOrNull()
}

/** True when the signed media URLs in this detail payload are at/past expiry and need a refetch. */
fun DetailResponse.isExpired(
    now: Long = System.currentTimeMillis(),
    skewMs: Long = 60_000L,
): Boolean {
    val exp = signedExpiresAt() ?: return false
    return exp * 1000L <= now + skewMs
}

private fun urlExtension(url: String): String {
    val name = url.substringBefore('?').substringBefore('#').substringAfterLast('/')
    return if (name.contains('.')) name.substringAfterLast('.').lowercase() else ""
}
