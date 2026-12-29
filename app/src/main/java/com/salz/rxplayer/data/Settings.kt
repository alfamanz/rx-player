package com.salz.rxplayer.data

import android.content.Context
import com.salz.rxplayer.BuildConfig

class Settings(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("rx_prefs", Context.MODE_PRIVATE)

    var baseUrl: String
        get() = prefs.getString(KEY_BASE_URL, null)?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_BASE_URL
        set(value) {
            val clean = value.trim().trimEnd('/')
            prefs.edit().putString(KEY_BASE_URL, clean).apply()
        }

    companion object {
        val DEFAULT_BASE_URL: String = BuildConfig.API_BASE_URL
        private const val KEY_BASE_URL = "base_url"
    }
}
