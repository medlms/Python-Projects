package com.omnioutdoors.trail.geo

import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.tan

/**
 * Web-mercator tile arithmetic, used to size an offline download before it
 * starts.
 *
 * The user-facing point of this file is the estimate: "this valley at zoom
 * 10–15 is about 4 200 tiles, roughly 90 MB". Downloading a region and only
 * then discovering it was two gigabytes is the sort of thing that gets an app
 * uninstalled at a trailhead with one bar of signal.
 */
object TileMath {

    /**
     * Rough mean bytes per 256 px tile, per layer, for the size estimate.
     * Raster topo is heavier than slope shading; satellite heavier than both.
     */
    private val BYTES_PER_TILE = mapOf(
        "topo" to 22_000L,
        "satellite" to 45_000L,
        "slope" to 12_000L,
        "street" to 18_000L,
    )
    private const val DEFAULT_BYTES_PER_TILE = 20_000L

    /**
     * A polite cap. Anything larger is nearly always an accidental drag of the
     * whole map at high zoom, so the UI offers the estimate instead of
     * starting a download that would take an hour and fill the phone.
     */
    const val MAX_TILES_PER_REGION = 120_000

    fun tileXy(lat: Double, lon: Double, zoom: Int): Pair<Int, Int> {
        val clamped = lat.coerceIn(-85.05112878, 85.05112878)
        val n = 1 shl zoom
        val x = ((lon + 180.0) / 360.0 * n).toInt().coerceIn(0, n - 1)
        val y = ((1.0 - asinh(tan(Math.toRadians(clamped))) / PI) / 2.0 * n)
            .toInt().coerceIn(0, n - 1)
        return x to y
    }

    /** How many tiles a box covers across a zoom range. */
    fun tileCount(box: BoundingBox, minZoom: Int, maxZoom: Int): Long {
        var total = 0L
        for (zoom in minZoom..maxZoom) {
            val (x1, y1) = tileXy(box.maxLat, box.minLon, zoom)
            val (x2, y2) = tileXy(box.minLat, box.maxLon, zoom)
            val width = (maxOf(x1, x2) - minOf(x1, x2) + 1).toLong()
            val height = (maxOf(y1, y2) - minOf(y1, y2) + 1).toLong()
            total += width * height
        }
        return total
    }

    fun estimate(box: BoundingBox, minZoom: Int, maxZoom: Int, layer: String = "topo"): DownloadEstimate {
        val tiles = tileCount(box, minZoom, maxZoom)
        val perTile = BYTES_PER_TILE[layer] ?: DEFAULT_BYTES_PER_TILE
        return DownloadEstimate(
            tiles = tiles,
            bytes = tiles * perTile,
            tooLarge = tiles > MAX_TILES_PER_REGION,
        )
    }

    /**
     * The tiles in a sleeve around a route, rather than the box containing it.
     *
     * Boxing each segment separately keeps a long diagonal walk from dragging
     * in the whole rectangle it spans — for a point-to-point route that is
     * mostly map you will never open, and it is often an order of magnitude
     * fewer tiles.
     */
    fun corridorEstimate(
        path: List<GeoPoint>,
        minZoom: Int,
        maxZoom: Int,
        widthM: Double = 1_500.0,
        layer: String = "topo",
    ): DownloadEstimate {
        if (path.isEmpty()) return DownloadEstimate(0, 0, false)

        val seen = HashSet<Long>()
        val segments = if (path.size == 1) listOf(path) else path.windowed(2)
        for (segment in segments) {
            val box = Geo.boundingBox(segment, padM = widthM / 2) ?: continue
            for (zoom in minZoom..maxZoom) {
                val (x1, y1) = tileXy(box.maxLat, box.minLon, zoom)
                val (x2, y2) = tileXy(box.minLat, box.maxLon, zoom)
                for (x in minOf(x1, x2)..maxOf(x1, x2)) {
                    for (y in minOf(y1, y2)..maxOf(y1, y2)) {
                        // Pack z/x/y into one long so the dedupe set stays
                        // primitive — a big corridor is millions of probes.
                        seen.add((zoom.toLong() shl 58) or (x.toLong() shl 29) or y.toLong())
                    }
                }
            }
        }
        val perTile = BYTES_PER_TILE[layer] ?: DEFAULT_BYTES_PER_TILE
        return DownloadEstimate(
            tiles = seen.size.toLong(),
            bytes = seen.size * perTile,
            tooLarge = seen.size > MAX_TILES_PER_REGION,
        )
    }
}

data class DownloadEstimate(val tiles: Long, val bytes: Long, val tooLarge: Boolean) {
    val megabytes: Double get() = bytes / 1_048_576.0
}
