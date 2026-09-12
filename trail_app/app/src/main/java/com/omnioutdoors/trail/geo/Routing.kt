package com.omnioutdoors.trail.geo

/**
 * Where you are relative to where you meant to be.
 *
 * This is the module behind the wrong-turn alert, the "2.4 km to go" readout
 * and the snap half of the route builder. The tolerances are the interesting
 * part: an alert that cries wolf gets switched off, and a switched-off alert
 * saves nobody.
 */
object Routing {

    /**
     * Default off-route corridor, deliberately loose.
     *
     * 50 m is wider than GPS error under heavy tree cover, so the alert fires
     * on a genuine wrong turn rather than every time the canopy closes in.
     */
    const val OFF_ROUTE_TOLERANCE_M = 50.0

    /**
     * How far off you must stay before the alert actually sounds.
     *
     * A single bad fix is not a wrong turn. Requiring the condition to hold
     * over consecutive fixes is what separates "you left the trail" from
     * "a satellite went behind a ridge".
     */
    const val OFF_ROUTE_CONFIRM_FIXES = 3

    /** Closest point on a polyline: how far off, which segment, how far along. */
    fun nearestOnPath(lat: Double, lon: Double, path: List<GeoPoint>): NearestHit? {
        if (path.isEmpty()) return null
        if (path.size == 1) {
            return NearestHit(
                distanceM = Geo.haversine(lat, lon, path[0].lat, path[0].lon),
                index = 0,
                alongM = 0.0,
                lat = path[0].lat,
                lon = path[0].lon,
            )
        }

        var best: NearestHit? = null
        var along = 0.0
        for (i in 0 until path.size - 1) {
            val a = path[i]
            val b = path[i + 1]
            val segmentLength = Geo.distance(a, b)
            val hit = Geo.pointToSegment(lat, lon, a.lat, a.lon, b.lat, b.lon)
            if (best == null || hit.distanceM < best.distanceM) {
                best = NearestHit(
                    distanceM = hit.distanceM,
                    index = i,
                    alongM = along + hit.fraction * segmentLength,
                    lat = a.lat + (b.lat - a.lat) * hit.fraction,
                    lon = a.lon + (b.lon - a.lon) * hit.fraction,
                )
            }
            along += segmentLength
        }
        return best
    }

    /**
     * Is this fix off the line, and by how much?
     *
     * [totalLengthM] is passed in rather than recomputed: on a 17 000-point
     * track this runs on every GPS fix, and walking the whole polyline twice a
     * second is exactly the kind of thing that drains a battery on a ridge.
     */
    fun offRoute(
        lat: Double,
        lon: Double,
        path: List<GeoPoint>,
        totalLengthM: Double = Geo.pathLength(path),
        toleranceM: Double = OFF_ROUTE_TOLERANCE_M,
    ): RouteFix {
        val nearest = nearestOnPath(lat, lon, path)
            ?: return RouteFix(false, 0.0, 0.0, 0.0, null)
        return RouteFix(
            off = nearest.distanceM > toleranceM,
            distanceM = nearest.distanceM,
            alongM = nearest.alongM,
            remainingM = (totalLengthM - nearest.alongM).coerceAtLeast(0.0),
            bearingToRoute = Geo.bearing(lat, lon, nearest.lat, nearest.lon),
        )
    }

    /**
     * Pull a dropped pin onto the trail, or leave it where it fell.
     *
     * The route builder's `snap` mode; `direct` mode simply skips this, which
     * is what you want when the line you are drawing is a bushwhack that no
     * trail exists for.
     */
    fun snapToPath(lat: Double, lon: Double, path: List<GeoPoint>, radiusM: Double = 40.0): GeoPoint {
        val nearest = nearestOnPath(lat, lon, path)
        return if (nearest != null && nearest.distanceM <= radiusM) {
            GeoPoint(nearest.lat, nearest.lon)
        } else {
            GeoPoint(lat, lon)
        }
    }

    /**
     * Debounces the off-route condition across fixes.
     *
     * Held as a tiny state machine rather than a boolean so the UI can show
     * "drifting" before it shouts, and so returning to the trail clears the
     * alarm immediately rather than after another three fixes.
     */
    class OffRouteDetector(
        private val path: List<GeoPoint>,
        private val toleranceM: Double = OFF_ROUTE_TOLERANCE_M,
        private val confirmFixes: Int = OFF_ROUTE_CONFIRM_FIXES,
    ) {
        private val totalLengthM = Geo.pathLength(path)
        private var consecutiveOff = 0
        var alerting: Boolean = false
            private set

        /** Returns true only on the fix that newly confirms a wrong turn. */
        fun update(lat: Double, lon: Double): RouteFix {
            val fix = offRoute(lat, lon, path, totalLengthM, toleranceM)
            if (fix.off) {
                consecutiveOff++
                val justTripped = !alerting && consecutiveOff >= confirmFixes
                if (justTripped) alerting = true
                return fix.copy(newlyOffRoute = justTripped, alerting = alerting)
            }
            consecutiveOff = 0
            alerting = false
            return fix.copy(newlyOffRoute = false, alerting = false)
        }
    }
}

data class NearestHit(
    val distanceM: Double,
    val index: Int,
    val alongM: Double,
    val lat: Double,
    val lon: Double,
)

data class RouteFix(
    val off: Boolean,
    val distanceM: Double,
    val alongM: Double,
    val remainingM: Double,
    val bearingToRoute: Double?,
    /** True only on the fix that newly confirms a wrong turn — the alert trigger. */
    val newlyOffRoute: Boolean = false,
    val alerting: Boolean = false,
)
