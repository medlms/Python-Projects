package com.omnioutdoors.trail.weather

import android.content.Context
import java.io.File

/**
 * Forecasts on disk, with a deliberately generous stale window.
 *
 * A four-hour-old forecast read in a col with no signal is worth having, and
 * far better than an empty panel. [getStale] exists so the client can fall
 * back to it explicitly when the network fails, rather than the cache quietly
 * serving old data as though it were fresh.
 */
class WeatherCache(context: Context) {

    private val directory = File(context.cacheDir, "weather").apply { mkdirs() }

    private val freshMs = 60 * 60 * 1000L      // an hour
    private val staleMs = 12 * 60 * 60 * 1000L // still better than nothing

    fun get(key: String): String? = read(key, freshMs)

    fun getStale(key: String): String? = read(key, staleMs)

    private fun read(key: String, maxAgeMs: Long): String? {
        val file = File(directory, safeName(key))
        if (!file.exists()) return null
        if (System.currentTimeMillis() - file.lastModified() > maxAgeMs) return null
        return runCatching { file.readText() }.getOrNull()
    }

    fun put(key: String, body: String) {
        runCatching { File(directory, safeName(key)).writeText(body) }
    }

    private fun safeName(key: String): String =
        key.map { if (it.isLetterOrDigit() || it == '.') it else '_' }.joinToString("")
}
