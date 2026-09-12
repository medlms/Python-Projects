package com.omnioutdoors.trail.geo

import kotlin.math.roundToInt

/**
 * Google's encoded-polyline format, extended with a third channel for
 * elevation.
 *
 * A track is stored as one short string rather than a point table wherever it
 * only needs to be drawn. At 1e5 precision the error is about a metre, which is
 * an order of magnitude below GPS noise, and it turns a 17 000-point day into
 * roughly 100 kB of text that the map can hand straight to a line layer.
 *
 * Raw fixes are still kept in `track_points` — this is the display and
 * transport representation, never the record of what happened.
 */
object PolylineCodec {

    private const val PRECISION = 1e5
    private const val ELE_PRECISION = 1e1

    fun encode(points: List<GeoPoint>): String {
        val builder = StringBuilder()
        var lastLat = 0L
        var lastLon = 0L
        var lastEle = 0L
        for (point in points) {
            val lat = (point.lat * PRECISION).roundToInt().toLong()
            val lon = (point.lon * PRECISION).roundToInt().toLong()
            val ele = ((point.ele ?: 0.0) * ELE_PRECISION).roundToInt().toLong()
            encodeValue(builder, lat - lastLat)
            encodeValue(builder, lon - lastLon)
            encodeValue(builder, ele - lastEle)
            lastLat = lat
            lastLon = lon
            lastEle = ele
        }
        return builder.toString()
    }

    fun decode(encoded: String): List<GeoPoint> {
        val out = ArrayList<GeoPoint>()
        var index = 0
        var lat = 0L
        var lon = 0L
        var ele = 0L
        while (index < encoded.length) {
            val latResult = decodeValue(encoded, index) ?: break
            lat += latResult.value
            val lonResult = decodeValue(encoded, latResult.next) ?: break
            lon += lonResult.value
            val eleResult = decodeValue(encoded, lonResult.next) ?: break
            ele += eleResult.value
            index = eleResult.next
            out.add(GeoPoint(lat / PRECISION, lon / PRECISION, ele / ELE_PRECISION))
        }
        return out
    }

    private fun encodeValue(builder: StringBuilder, value: Long) {
        // Zig-zag so small negative deltas stay one byte, then chunk into
        // 5-bit groups with a continuation flag.
        var v = if (value < 0) (value shl 1).inv() else (value shl 1)
        while (v >= 0x20) {
            builder.append((((0x20 or (v and 0x1f).toInt()) + 63)).toChar())
            v = v shr 5
        }
        builder.append((v.toInt() + 63).toChar())
    }

    private data class Decoded(val value: Long, val next: Int)

    private fun decodeValue(encoded: String, start: Int): Decoded? {
        var index = start
        var shift = 0
        var result = 0L
        var byte: Int
        do {
            if (index >= encoded.length) return null
            byte = encoded[index++].code - 63
            result = result or ((byte and 0x1f).toLong() shl shift)
            shift += 5
        } while (byte >= 0x20)
        val value = if (result and 1L != 0L) (result shr 1).inv() else (result shr 1)
        return Decoded(value, index)
    }
}
