package com.salz.rxplayer.data

import kotlin.math.ln

/**
 * Local, YouTube-style recommendation ranker. No server signal exists on the
 * API (search-only), so the feed is built entirely from the on-device session:
 *
 *  1. Seeds — queries derived from search history (frequency + recency),
 *     watched video titles, title tokens, tags and saved favorites.
 *  2. Candidates — the API search results for each seed, deduplicated by URL.
 *  3. Ranking — popularity (views, rating, quality) + seed match + affinity
 *     with what was watched or saved (same uploader, overlapping title tokens,
 *     weighted by recency and watch count); favorites are surfaced, already
 *     watched items are pushed down.
 */
object RecommendationEngine {

    private val STOP_WORDS = setOf(
        "the", "and", "with", "for", "video", "hd", "full", "new", "of", "in", "to",
        "a", "an", "on", "at", "by", "is", "it", "mp4",
    )

    data class Seed(val query: String, val weight: Double)

    fun seeds(
        history: HistorySnapshot,
        favorites: List<FavoriteEntry> = emptyList(),
        now: Long = System.currentTimeMillis(),
    ): List<Seed> {
        val out = mutableListOf<Seed>()
        val index = mutableMapOf<String, Int>()

        fun add(query: String, weight: Double) {
            val clean = query.trim()
            if (clean.length < 2) return
            val key = clean.lowercase()
            val at = index[key]
            if (at != null) {
                out[at] = out[at].copy(weight = out[at].weight + weight)
            } else {
                index[key] = out.size
                out += Seed(clean, weight)
            }
        }

        history.searches.forEach { s ->
            val ageDays = (now - s.lastAt).coerceAtLeast(0L) / DAY_MS
            val recency = 1.0 / (1.0 + ageDays / 7.0)
            add(s.term, 1.0 + s.count * 0.8 + recency)
        }

        history.watches.take(20).forEach { w ->
            val ageDays = (now - w.lastAt).coerceAtLeast(0L) / DAY_MS
            val recency = 1.0 / (1.0 + ageDays / 5.0)
            val weight = (1.0 + w.watchCount * 0.5) * recency
            val tokens = tokenize(w.title)
            if (tokens.isNotEmpty()) add(tokens.joinToString(" "), weight)
            tokens.forEach { t -> if (t.length >= 3) add(t, weight * 0.45) }
            w.tags.take(4).forEach { t -> add(t, weight * 0.6) }
        }

        // Saved favorites drive the feed even when nothing was searched or watched yet.
        favorites.take(20).forEachIndexed { index, f ->
            val weight = 1.4 - index.coerceAtMost(10) * 0.04
            val tokens = tokenize(f.title)
            if (tokens.isNotEmpty()) add(tokens.joinToString(" "), weight)
            tokens.forEach { t -> if (t.length >= 3) add(t, weight * 0.5) }
            f.uploader?.takeIf { it.isNotBlank() }?.let { add(it, weight * 0.7) }
        }

        return out.sortedByDescending { it.weight }.take(MAX_SEEDS)
    }

    fun score(
        candidate: VideoItem,
        seeds: List<Seed>,
        history: HistorySnapshot,
        favorites: List<FavoriteEntry> = emptyList(),
        now: Long = System.currentTimeMillis(),
    ): Double {
        val title = candidate.title.lowercase()
        var score = 0.0

        // Popularity prior.
        score += ln((candidate.views ?: 0).toDouble() + 1.0) * 0.35
        score += ((candidate.rating ?: 0.0) / 100.0) * 1.2
        val q = candidate.quality?.lowercase().orEmpty()
        score += when {
            q.contains("4k") -> 0.6
            q.contains("1080") -> 0.4
            q.contains("720") -> 0.2
            else -> 0.0
        }

        // Match against the seed queries that produced the candidate pool.
        seeds.forEach { seed ->
            val tokens = tokenize(seed.query)
            if (tokens.isEmpty()) return@forEach
            val hits = tokens.count { title.contains(it) }
            if (hits > 0) {
                score += (hits.toDouble() / tokens.size) * (1.5 + seed.weight.coerceAtMost(4.0))
            }
        }

        val candTokens = tokenize(candidate.title).toSet()

        // Affinity with watch history: same uploader, overlapping title tokens.
        history.watches.take(15).forEach { w ->
            val ageDays = (now - w.lastAt).coerceAtLeast(0L) / DAY_MS
            val recency = 1.0 / (1.0 + ageDays / 7.0)
            if (!candidate.uploader.isNullOrBlank() && candidate.uploader.equals(w.uploader, ignoreCase = true)) {
                score += 1.2 * recency * (1.0 + w.watchCount * 0.2)
            }
            val watchedTokens = tokenize(w.title).toSet()
            if (watchedTokens.isNotEmpty() && candTokens.isNotEmpty()) {
                val overlap = watchedTokens.intersect(candTokens).size.toDouble() /
                    watchedTokens.union(candTokens).size.toDouble()
                score += overlap * 2.0 * recency
            }
            if (w.url == candidate.url) score -= 1.5
        }

        // Affinity with saved favorites: surface them, match uploader and title tokens.
        favorites.take(30).forEach { f ->
            if (f.url == candidate.url) score += 1.8
            if (!candidate.uploader.isNullOrBlank() && !f.uploader.isNullOrBlank() &&
                candidate.uploader.equals(f.uploader, ignoreCase = true)
            ) {
                score += 0.7
            }
            val favTokens = tokenize(f.title).toSet()
            if (favTokens.isNotEmpty() && candTokens.isNotEmpty()) {
                val overlap = favTokens.intersect(candTokens).size.toDouble() /
                    favTokens.union(candTokens).size.toDouble()
                score += overlap * 1.6
            }
        }

        return score
    }

    fun tokenize(text: String): List<String> = text.lowercase()
        .split(Regex("[^a-z0-9]+"))
        .filter { it.length >= 2 && it !in STOP_WORDS }

    private const val MAX_SEEDS = 5
    private const val DAY_MS = 86_400_000.0
}
