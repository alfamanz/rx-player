package com.salz.rxplayer

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import com.salz.rxplayer.data.FavoritesStore
import com.salz.rxplayer.data.HistoryStore
import com.salz.rxplayer.data.PreviewStore
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Process-wide singletons: local session stores (history, favorites, preview
 * clips) and the Coil image loader with memory + 128 MB disk thumbnail cache.
 */
class RxPlayerApp : Application(), ImageLoaderFactory {

    val history: HistoryStore by lazy { HistoryStore(this) }
    val favorites: FavoritesStore by lazy { FavoritesStore(this) }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    val previews: PreviewStore by lazy { PreviewStore(this, httpClient) }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(httpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(128L * 1024 * 1024)
                    .build()
            }
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(true)
            .build()
    }
}
