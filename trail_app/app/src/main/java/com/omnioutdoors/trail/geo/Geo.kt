package com.omnioutdoors.trail.geo

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A position on the ground. Elevation is nullable because plenty of sources
 * have none, and inventing a zero there would quietly report a sea-level
 * descent off every summit.
 */
data class GeoPoint(
    val lat: Double,
    val lon: Double,
    val ele: Double? = null,
    val timeMs: Long? = null,
    /** Horizontal accuracy in metres, as reported by the fix that produced this. */
    val accuracyM: Float? = null,
)

/**
 * The geometry a trail app actually needs.
 *
 * No projection library: at trail scale a local equirectangular approximation
 * is accurate to well under a metre, and keeping it in pure Kotlin means every
 * one of these functions is unit-testable on the JVM with no emulator.
 */
object Geo {

    const val EARTH_R = 6_371_008.8 // mean radius, metres

    fun metresPerDegreeLon(lat: Double): Double = 111_320.0 * cos(Math.toRadians(lat))

    /** Great-circle distance in metres. */
    fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dPhi = phi2 - phi1
        val dLambda = Math.toRadians(lon2 - lon1)
        val a = sin(dPhi / 2) * sin(dPhi / 2) +
            cos(phi1) * cos(phi2) * sin(dLambda / 2) * sin(dLambda / 2)
        return 2 * EARTH_R * asin(min(1.0, sqrt(a)))
    }

    fun distance(a: GeoPoint, b: GeoPoint): Double = haversine(a.lat, a.lon, b.lat, b.lon)

    /** Initial bearing in degrees from true north. */
    fun bearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lon2 - lon1)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    /**
     * Project to metres on a plane tangent at [lat0]. Valid over a few hundred
     * kilometres, which comfortably covers any single route.
     */
    fun localXy(lat: Double, lon: Double, lat0: Double): Pair<Double, Double> =
        Math.toRadians(lon) * EARTH_R * cos(Math.toRadians(lat0)) to
            Math.toRadians(lat) * EARTH_R

    /** Ground distance along a polyline, in metres. */
    fun pathLength(points: List<GeoPoint>): Double {
        var total = 0.0
        for (i in 1 until points.size) total += distance(points[i - 1], points[i])
        return total
    }

    /** Cumulative distance at each vertex — what places a live fix on the profile. */
    fun cumulativeDistances(points: List<GeoPoint>): DoubleArray {
        val out = DoubleArray(points.size)
        for (i in 1 until points.size) out[i] = out[i - 1] + distance(points[i - 1], points[i])
        return out
    }

    fun boundingBox(points: List<GeoPoint>, padM: Double = 0.0): BoundingBox? {
        if (points.isEmpty()) return null
        var minLat = points[0].lat
        var maxLat = points[0].lat
        var minLon = points[0].lon
        var maxLon = points[0].lon
        for (p in points) {
            if (p.lat < minLat) minLat = p.lat
            if (p.lat > maxLat) maxLat = p.lat
            if (p.lon < minLon) minLon = p.lon
            if (p.lon > maxLon) maxLon = p.lon
        }
        if (padM <= 0.0) return BoundingBox(minLat, minLon, maxLat, maxLon)
        val midLat = (minLat + maxLat) / 2
        val dLat = padM / 111_320.0
        val dLon = padM / maxOf(1.0, metresPerDegreeLon(midLat))
        return BoundingBox(minLat - dLat, minLon - dLon, maxLat + dLat, maxLon + dLon)
    }

    /**
     * Distance in metres to a segment, and how far along it the foot falls.
     *
     * The fraction is what turns a GPS fix into a distance along the whole
     * route, which drives "3.2 km to go" and the marker on the elevation
     * profile — so it is returned rather than discarded.
     */
    fun pointToSegment(
        lat: Double,
        lon: Double,
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): SegmentHit {
        val (x, y) = localXy(lat, lon, lat)
        val (x1, y1) = localXy(lat1, lon1, lat)
        val (x2, y2) = localXy(lat2, lon2, lat)
        val dx = x2 - x1
        val dy = y2 - y1
        if (dx == 0.0 && dy == 0.0) {
            return SegmentHit(haversine(lat, lon, lat1, lon1), 0.0)
        }
        val t = (((x - x1) * dx + (y - y1) * dy) / (dx * dx + dy * dy)).coerceIn(0.0, 1.0)
        return SegmentHit(hypot(x - (x1 + t * dx), y - (y1 + t * dy)), t)
    }

    data class SegmentHit(val distanceM: Double, val fraction: Double)
}

data class BoundingBox(
    val minLat: Double,
    val minLon: Double,
    val maxLat: Double,
    val maxLon: Double,
) {
    fun contains(lat: Double, lon: Double): Boolean =
        lat in minLat..maxLat && lon in minLon..maxLon

    /** Diagonal span in metres — used to pick a sensible default zoom. */
    val diagonalM: Double
        get() = Geo.haversine(minLat, minLon, maxLat, maxLon)
}
