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
data class FavoriteEntry(
    val id: String = "",
    val url: String = "",
    val title: String = "",
    val image: String? = null,
    val preview: String? = null,
    val duration: String? = null,
    val quality: String? = null,
    val views: Int? = null,
    val rating: Double? = null,
    val uploader: String? = null,
    val addedAt: Long = 0L,
)

fun VideoItem.toFavorite(now: Long = System.currentTimeMillis()): FavoriteEntry = FavoriteEntry(
    id = id,
    url = url,
    title = title,
    image = image,
    preview = preview,
    duration = duration,
    quality = quality,
    views = views,
    rating = rating,
    uploader = uploader,
    addedAt = now,
)

fun DetailResponse.toFavorite(now: Long = System.currentTimeMillis()): FavoriteEntry = FavoriteEntry(
    id = id,
    url = url,
    title = title,
    image = image,
    preview = null,
    duration = duration,
    quality = quality,
    views = views,
    rating = rating,
    uploader = uploaderName ?: uploader,
    addedAt = now,
)

fun RelatedItem.toFavorite(now: Long = System.currentTimeMillis()): FavoriteEntry = FavoriteEntry(
    id = id,
    url = url,
    title = title,
    image = image,
    preview = null,
    duration = duration,
    quality = null,
    views = views,
    rating = rating,
    uploader = uploaderName ?: uploader,
    addedAt = now,
)

/**
 * Local favorites store: JSON array of FavoriteEntry in SharedPreferences,
 * exposed as a StateFlow so every screen updates instantly on toggle.
 */
class FavoritesStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("rx_favorites", Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }
    private val lock = Any()
    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<FavoriteEntry>> = _items.asStateFlow()

    /** Adds (newest first) when absent, removes when present. Returns true when added. */
    fun toggle(entry: FavoriteEntry): Boolean {
        synchronized(lock) {
            val current = _items.value
            val existing = current.indexOfFirst { it.url == entry.url }
            val added = existing < 0
            val next = if (added) listOf(entry) + current else current.filterIndexed { i, _ -> i != existing }
            _items.value = next
            persist(next)
            return added
        }
    }

    fun remove(url: String) {
        synchronized(lock) {
            val current = _items.value
            val next = current.filterNot { it.url == url }
            if (next.size != current.size) {
                _items.value = next
                persist(next)
            }
        }
    }

    fun isFavorite(url: String): Boolean = _items.value.any { it.url == url }

    private fun load(): List<FavoriteEntry> {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<FavoriteEntry>>(raw) }.getOrDefault(emptyList())
    }

    private fun persist(items: List<FavoriteEntry>) {
        prefs.edit().putString(KEY_ITEMS, json.encodeToString(items)).apply()
    }

    companion object {
        private const val KEY_ITEMS = "items"
    }
}
