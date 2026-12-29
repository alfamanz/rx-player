package com.salz.rxplayer.data

import android.net.Uri
import com.salz.rxplayer.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiException(message: String, val code: String? = null) : Exception(message)

class RxApi(private val baseUrl: () -> String) {

    val base: String
        get() = baseUrl().trimEnd('/')

    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun search(query: String, page: Int): SearchResponse =
        json.decodeFromString(get("${BuildConfig.API_SEARCH_PATH}?q=${Uri.encode(query)}&page=$page"))

    suspend fun detail(postUrl: String): DetailResponse =
        json.decodeFromString(get("${BuildConfig.API_DETAIL_PATH}?url=${Uri.encode(postUrl)}"))

    /** HEAD request to read Content-Length for a download picker; null when unavailable. */
    suspend fun contentLength(url: String): Long? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", USER_AGENT)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                response.header("Content-Length")?.toLongOrNull()
                    ?: response.body?.contentLength()?.takeIf { it > 0 }
            }
        }.getOrNull()
    }

    private suspend fun get(path: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$base$path")
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw ApiException(
                        parseField(body, "error") ?: "HTTP ${response.code}",
                        parseField(body, "code"),
                    )
                }
                body
            }
        } catch (e: ApiException) {
            throw e
        } catch (e: IOException) {
            throw ApiException("Tidak dapat terhubung ke server (${e.message ?: "network error"})")
        }
    }

    private fun parseField(body: String, key: String): String? = try {
        val obj = json.parseToJsonElement(body) as? JsonObject
        (obj?.get(key) as? JsonPrimitive)?.contentOrNull
    } catch (_: Exception) {
        null
    }

    companion object {
        const val USER_AGENT = "RxPlayer/1.0 (Android)"
    }
}
