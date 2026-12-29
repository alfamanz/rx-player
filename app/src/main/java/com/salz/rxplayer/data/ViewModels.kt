package com.salz.rxplayer.data

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.salz.rxplayer.RxPlayerApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SearchUiState(
    val items: List<VideoItem> = emptyList(),
    val page: Int = 0,
    val hasNext: Boolean = true,
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val stale: Boolean = false,
)

class SearchViewModel(app: Application) : AndroidViewModel(app) {
    private val settings = Settings(app)
    private val api = RxApi { settings.baseUrl }
    private val repo = RxRepository(api, CacheStore(app))
    private val history = (app as RxPlayerApp).history
    private var job: Job? = null

    var query by mutableStateOf("wuwa")
        private set
    var searchedTerm by mutableStateOf<String?>(null)
        private set
    var state by mutableStateOf(SearchUiState(hasNext = false))
        private set

    init {
        submit()
    }

    fun onQueryChange(value: String) {
        query = value
    }

    fun submit() {
        val term = query.trim()
        if (term.isEmpty()) return
        history.recordSearch(term)
        searchedTerm = term
        job?.cancel()
        state = SearchUiState(loading = true, loaded = false, hasNext = false)
        job = viewModelScope.launch {
            try {
                repo.search(term, 1).collect { res ->
                    state = state.copy(
                        items = res.results,
                        page = 1,
                        hasNext = res.hasNext,
                        loaded = true,
                        error = null,
                        stale = false,
                    )
                }
            } catch (e: Exception) {
                if (state.items.isEmpty()) {
                    state = state.copy(loaded = true, error = e.message ?: "Pencarian gagal")
                } else {
                    state = state.copy(stale = true)
                }
            } finally {
                state = state.copy(loading = false)
            }
        }
    }

    fun loadMore() {
        val term = searchedTerm ?: return
        val current = state
        if (current.loading || !current.hasNext || current.page == 0) return
        val nextPage = current.page + 1
        val base = current.items
        var emitted = false
        state = current.copy(loading = true, error = null)
        job = viewModelScope.launch {
            try {
                repo.search(term, nextPage).collect { res ->
                    emitted = true
                    state = state.copy(
                        items = base + res.results,
                        page = nextPage,
                        hasNext = res.hasNext,
                        loaded = true,
                        error = null,
                        stale = false,
                    )
                }
            } catch (e: Exception) {
                if (emitted) {
                    state = state.copy(stale = true)
                } else {
                    state = state.copy(error = e.message ?: "Gagal memuat halaman berikutnya")
                }
            } finally {
                state = state.copy(loading = false)
            }
        }
    }
}

data class HomeUiState(
    val items: List<VideoItem> = emptyList(),
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
    val stale: Boolean = false,
)

/**
 * Home feed: empty until the user has local history (search / watch). Once
 * history exists, RecommendationEngine turns it into seeds, searches the API
 * for each seed, ranks the pooled candidates and persists the ranked feed to
 * the disk cache so the next app launch shows it instantly.
 */
class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val settings = Settings(app)
    private val api = RxApi { settings.baseUrl }
    private val repo = RxRepository(api, CacheStore(app))
    private val history = (app as RxPlayerApp).history
    private val favoritesStore = (app as RxPlayerApp).favorites
    private var job: Job? = null
    private var builtFrom: Pair<HistorySnapshot, List<FavoriteEntry>>? = null

    var state by mutableStateOf(HomeUiState())
        private set

    init {
        load()
    }

    /** Called when Home re-enters composition; rebuilds only if history or favorites changed. */
    fun onResume() {
        val key = history.snapshot.value to favoritesStore.items.value
        if (key != builtFrom) load()
    }

    fun load(skipCache: Boolean = false) {
        job?.cancel()
        val snapshot = history.snapshot.value
        val favorites = favoritesStore.items.value
        builtFrom = snapshot to favorites
        val seeds = RecommendationEngine.seeds(snapshot, favorites)
        state = state.copy(
            loading = state.items.isEmpty(),
            error = null,
            stale = false,
        )
        job = viewModelScope.launch {
            var showed = false
            if (!skipCache) {
                val cached = withContext(Dispatchers.IO) { repo.cachedHome() }
                if (!cached.isNullOrEmpty()) {
                    state = state.copy(items = cached, loaded = true, loading = false)
                    showed = true
                }
            }
            if (seeds.isEmpty()) {
                state = state.copy(loading = false, loaded = true, error = null)
                return@launch
            }
            val pool = LinkedHashMap<String, VideoItem>()
            for (seed in seeds) {
                try {
                    var latest: SearchResponse? = null
                    repo.search(seed.query, 1, skipCache = skipCache).collect { latest = it }
                    latest?.results?.forEach { item ->
                        if (item.url.isNotBlank()) pool.getOrPut(item.url) { item }
                    }
                } catch (_: Exception) {
                    // one failing seed must not kill the whole feed
                }
            }
            val now = System.currentTimeMillis()
            val ranked = pool.values
                .sortedByDescending { RecommendationEngine.score(it, seeds, snapshot, favorites, now) }
                .take(MAX_FEED)
            if (ranked.isNotEmpty()) {
                withContext(Dispatchers.IO) { repo.saveHome(ranked) }
                state = state.copy(items = ranked, loaded = true, loading = false, error = null, stale = false)
            } else if (!showed) {
                state = state.copy(
                    loading = false,
                    loaded = true,
                    error = if (skipCache) "Belum bisa memuat rekomendasi. Coba lagi." else null,
                )
            } else {
                state = state.copy(loading = false, stale = true)
            }
        }
    }

    companion object {
        private const val MAX_FEED = 40
    }
}

class DetailViewModel(app: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(app) {
    private val settings = Settings(app)
    private val api = RxApi { settings.baseUrl }
    private val repo = RxRepository(api, CacheStore(app))
    private val history = (app as RxPlayerApp).history
    private val postUrl: String = savedStateHandle.get<String>("url").orEmpty()
    private var recorded = false
    private var job: Job? = null
    private var probeJob: Job? = null

    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var stale by mutableStateOf(false)
        private set
    var detail by mutableStateOf<DetailResponse?>(null)
        private set

    /** Content-Length per download URL, keyed by URL; filled asynchronously while the picker is open. */
    var downloadSizes by mutableStateOf<Map<String, Long>>(emptyMap())
        private set

    init {
        load()
    }

    fun load(skipCache: Boolean = false) {
        if (postUrl.isBlank()) {
            loading = false
            error = "URL video tidak valid"
            return
        }
        job?.cancel()
        loading = detail == null
        error = null
        stale = false
        job = viewModelScope.launch {
            try {
                repo.detail(postUrl, skipCache).collect { d ->
                    detail = d
                    loading = false
                    if (!recorded) {
                        recorded = true
                        history.recordWatch(d)
                    }
                }
            } catch (e: Exception) {
                if (detail == null) {
                    error = e.message ?: "Gagal memuat detail"
                } else {
                    stale = true
                }
            } finally {
                loading = false
            }
        }
    }

    /** HEAD-probes each download URL so the picker can show file sizes. */
    fun probeSizes(options: List<DownloadOption>) {
        probeJob?.cancel()
        if (options.isEmpty()) return
        probeJob = viewModelScope.launch {
            val sizes = mutableMapOf<String, Long>()
            options.forEach { option ->
                val len = api.contentLength(option.url)
                if (len != null && len > 0) sizes[option.url] = len
            }
            downloadSizes = sizes
        }
    }

    /**
     * Returns a download URL guaranteed to be inside its signing window. When
     * the picked option's URL is at/past expiry (the ~3h `secure` epoch), the
     * detail payload is refetched and the option is matched again by label;
     * falls back to the original URL if the refresh fails.
     */
    suspend fun resolveFreshUrl(option: DownloadOption): String {
        if (!isSignedUrlExpired(option.url)) return option.url
        return try {
            val fresh = repo.freshDetail(postUrl)
            detail = fresh
            val match = fresh.downloadOptions().firstOrNull { it.label == option.label }
                ?: fresh.downloadOptions().firstOrNull()
            match?.url ?: option.url
        } catch (_: Exception) {
            option.url
        }
    }
}
