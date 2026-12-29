package com.salz.rxplayer.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SearchEntry(
    val term: String = "",
    val count: Int = 1,
    val lastAt: Long = 0L,
)

@Serializable
data class WatchEntry(
    val url: String = "",
    val title: String = "",
    val image: String? = null,
    val uploader: String? = null,
    val tags: List<String> = emptyList(),
    val quality: String? = null,
    val duration: String? = null,
    val views: Int? = null,
    val rating: Double? = null,
    val lastAt: Long = 0L,
    val watchCount: Int = 1,
)

@Serializable
data class HistorySnapshot(
    val searches: List<SearchEntry> = emptyList(),
    val watches: List<WatchEntry> = emptyList(),
)

/**
 * Local session history: every search term and every opened video, persisted
 * as JSON in SharedPreferences. Feeds the home recommendation engine and
 * survives app restarts / offline use.
 */
class HistoryStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("rx_history", Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }
    private val lock = Any()
    private val _snapshot = MutableStateFlow(load())
    val snapshot: StateFlow<HistorySnapshot> = _snapshot.asStateFlow()

    fun recordSearch(term: String) {
        val clean = term.trim()
        if (clean.isEmpty()) return
        synchronized(lock) {
            val key = clean.lowercase()
            val now = System.currentTimeMillis()
            val cur = _snapshot.value
            val existing = cur.searches.firstOrNull { it.term.lowercase() == key }
            val next = if (existing != null) {
                cur.searches.map {
                    if (it.term.lowercase() == key) it.copy(term = clean, count = it.count + 1, lastAt = now) else it
                }
            } else {
                listOf(SearchEntry(term = clean, count = 1, lastAt = now)) + cur.searches
            }
            save(cur.copy(searches = next.take(MAX_SEARCHES)))
        }
    }

    fun recordWatch(detail: DetailResponse) {
        if (detail.url.isBlank()) return
        synchronized(lock) {
            val now = System.currentTimeMillis()
            val cur = _snapshot.value
            val existing = cur.watches.firstOrNull { it.url == detail.url }
            val entry = WatchEntry(
                url = detail.url,
                title = detail.title,
                image = detail.image,
                uploader = detail.uploaderName ?: detail.uploader,
                tags = detail.tags,
                quality = detail.quality,
                duration = detail.duration,
                views = detail.views,
                rating = detail.rating,
                lastAt = now,
                watchCount = (existing?.watchCount ?: 0) + 1,
            )
            val next = listOf(entry) + cur.watches.filterNot { it.url == detail.url }
            save(cur.copy(watches = next.take(MAX_WATCHES)))
        }
    }

    fun clear() {
        synchronized(lock) { save(HistorySnapshot()) }
    }

    private fun load(): HistorySnapshot {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return HistorySnapshot()
        return runCatching { json.decodeFromString<HistorySnapshot>(raw) }.getOrDefault(HistorySnapshot())
    }

    private fun save(value: HistorySnapshot) {
        _snapshot.value = value
        prefs.edit().putString(KEY_HISTORY, json.encodeToString(value)).apply()
    }

    companion object {
        private const val KEY_HISTORY = "history"
        private const val MAX_SEARCHES = 40
        private const val MAX_WATCHES = 120
    }
}
