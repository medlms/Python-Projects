package com.omnioutdoors.trail.weather

import com.omnioutdoors.trail.BuildConfig
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Weather for the hour you will actually be walking.
 *
 * The forecast that matters is not today's high in the valley town — it is
 * what the ridge will be doing at 14:00 when you get there. So this asks for
 * the hour of the planned start plus the estimated duration, at the trail's
 * own coordinates rather than the nearest settlement, and it reports the
 * freezing level, because that is what decides whether the top is snow.
 *
 * Responses are cached hard. You look at the forecast in the car park with one
 * bar; it has to be there when you look again three hours up.
 */
class WeatherClient(
    private val cache: WeatherCache,
    private val baseUrl: String = BuildConfig.WEATHER_BASE_URL,
) {

    suspend fun forecast(
        lat: Double,
        lon: Double,
        atMs: Long = System.currentTimeMillis(),
    ): Forecast? = withContext(Dispatchers.IO) {
        val key = cacheKey(lat, lon, atMs)
        cache.get(key)?.let { return@withContext parse(it, atMs) }

        val url = buildString {
            append(baseUrl.trimEnd('/'))
            append("/forecast?latitude=%.4f&longitude=%.4f".format(lat, lon))
            append("&hourly=temperature_2m,precipitation_probability,precipitation,")
            append("wind_speed_10m,wind_gusts_10m,freezing_level_height,weather_code")
            append("&forecast_days=3&timeformat=unixtime")
        }

        val body = runCatching {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 12_000
            }
            connection.inputStream.bufferedReader().use { it.readText() }
                .also { connection.disconnect() }
        }.getOrNull() ?: return@withContext cache.getStale(key)?.let { parse(it, atMs) }

        cache.put(key, body)
        parse(body, atMs)
    }

    private fun parse(body: String, atMs: Long): Forecast? = runCatching {
        val hourly = JSONObject(body).getJSONObject("hourly")
        val times = hourly.getJSONArray("time")

        // Pick the hour nearest the planned start rather than the first in the
        // array, which is what makes this a forecast for the walk instead of
        // for whenever the request happened to be made.
        val targetSeconds = atMs / 1000
        var best = 0
        var bestDelta = Long.MAX_VALUE
        for (i in 0 until times.length()) {
            val delta = kotlin.math.abs(times.getLong(i) - targetSeconds)
            if (delta < bestDelta) {
                bestDelta = delta
                best = i
            }
        }

        Forecast(
            atMs = times.getLong(best) * 1000,
            temperatureC = hourly.getJSONArray("temperature_2m").optDouble(best),
            precipitationMm = hourly.getJSONArray("precipitation").optDouble(best),
            precipitationChance = hourly.getJSONArray("precipitation_probability").optInt(best),
            windKph = hourly.getJSONArray("wind_speed_10m").optDouble(best),
            gustKph = hourly.getJSONArray("wind_gusts_10m").optDouble(best),
            freezingLevelM = hourly.getJSONArray("freezing_level_height").optDouble(best),
            code = hourly.getJSONArray("weather_code").optInt(best),
        )
    }.getOrNull()

    /** Rounded to ~1 km and to the hour: nearby requests share one cache entry. */
    private fun cacheKey(lat: Double, lon: Double, atMs: Long): String =
        "%.2f,%.2f,%d".format(lat, lon, atMs / 3_600_000)
}

data class Forecast(
    val atMs: Long,
    val temperatureC: Double,
    val precipitationMm: Double,
    val precipitationChance: Int,
    val windKph: Double,
    val gustKph: Double,
    val freezingLevelM: Double,
    val code: Int,
) {
    /**
     * Will the summit be frozen?
     *
     * The freezing level against the trail's high point is the single most
     * useful derived number for a hill walk, and none of the mainstream apps
     * surface it.
     */
    fun freezingAt(elevationM: Double): Boolean = elevationM >= freezingLevelM

    /** Gusts, not mean wind, are what blow people off ridges. */
    val exposedRidgeWarning: Boolean get() = gustKph >= 65
}
