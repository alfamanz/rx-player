package com.salz.rxplayer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString

object CacheKeys {
    fun search(base: String, query: String, page: Int) = "$base|search|${query.trim().lowercase()}|$page"
    fun detail(base: String, url: String) = "$base|detail|$url"
    fun home(base: String) = "$base|home|feed|v1"
}

/**
 * Stale-while-revalidate data layer: each flow emits the disk-cached copy first
 * (instant load for anything visited before), then fetches fresh data from the
 * API, rewrites the cache and emits the fresh value. If the network call fails
 * after the cached copy was emitted, the cached data stays on screen.
 */
class RxRepository(
    private val api: RxApi,
    private val cache: CacheStore,
) {
    fun search(query: String, page: Int, skipCache: Boolean = false): Flow<SearchResponse> = flow {
        val key = CacheKeys.search(api.base, query, page)
        if (!skipCache) readSearch(key)?.let { emit(it) }
        val fresh = api.search(query, page)
        write(key, api.json.encodeToString(fresh))
        emit(fresh)
    }

    fun detail(postUrl: String, skipCache: Boolean = false): Flow<DetailResponse> = flow {
        val key = CacheKeys.detail(api.base, postUrl)
        // Signed media URLs expire after ~3h: never hand out an expired cached
        // payload as the first emission — go straight to the network for it.
        if (!skipCache) readDetail(key)?.takeIf { !it.isExpired() }?.let { emit(it) }
        val fresh = api.detail(postUrl)
        write(key, api.json.encodeToString(fresh))
        emit(fresh)
    }

    /** Fetches a fresh detail payload unconditionally (used to renew expired signed URLs). */
    suspend fun freshDetail(postUrl: String): DetailResponse {
        val fresh = api.detail(postUrl)
        write(CacheKeys.detail(api.base, postUrl), api.json.encodeToString(fresh))
        return fresh
    }

    /** Cached home feed snapshot (last ranked recommendation list). */
    fun cachedHome(): List<VideoItem>? {
        val raw = cache.read(CacheKeys.home(api.base)) ?: return null
        return runCatching { api.json.decodeFromString<List<VideoItem>>(raw) }.getOrNull()
    }

    fun saveHome(items: List<VideoItem>) {
        cache.write(CacheKeys.home(api.base), api.json.encodeToString(items))
    }

    private suspend fun readSearch(key: String): SearchResponse? {
        val raw = withContext(Dispatchers.IO) { cache.read(key) } ?: return null
        return runCatching { api.json.decodeFromString<SearchResponse>(raw) }.getOrNull()
    }

    private suspend fun readDetail(key: String): DetailResponse? {
        val raw = withContext(Dispatchers.IO) { cache.read(key) } ?: return null
        return runCatching { api.json.decodeFromString<DetailResponse>(raw) }.getOrNull()
    }

    private suspend fun write(key: String, body: String) {
        withContext(Dispatchers.IO) { cache.write(key, body) }
    }
}
