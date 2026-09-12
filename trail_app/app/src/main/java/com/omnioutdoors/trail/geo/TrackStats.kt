package com.omnioutdoors.trail.geo

/**
 * What a recorded track adds up to.
 *
 * Moving time excludes the lunch stop: anything below a slow shuffle counts as
 * stationary. Without that, average pace on any walk with a summit sandwich is
 * meaningless, and pace is the number people actually compare between walks.
 */
object TrackStats {

    /** Below this, you are standing still as far as pace is concerned. */
    const val MOVING_SPEED_MS = 0.3

    /**
     * Fixes worse than this are dropped before anything is computed.
     *
     * A 60 m accuracy fix in a gorge will otherwise teleport the track across
     * the valley and add a kilometre that was never walked.
     */
    const val MAX_ACCURACY_M = 40f

    fun filterFixes(points: List<GeoPoint>, maxAccuracyM: Float = MAX_ACCURACY_M): List<GeoPoint> =
        points.filter { it.accuracyM == null || it.accuracyM <= maxAccuracyM }

    fun of(points: List<GeoPoint>): TrackSummary {
        if (points.size < 2) return TrackSummary()

        val lengthM = Geo.pathLength(points)
        val (gainM, lossM) = Elevation.gainAndLoss(points)

        var movingS = 0.0
        var maxSpeed = 0.0
        var elapsedS = 0.0

        val firstTime = points.first().timeMs
        val lastTime = points.last().timeMs
        if (firstTime != null && lastTime != null) {
            elapsedS = ((lastTime - firstTime) / 1000.0).coerceAtLeast(0.0)
            for (i in 1 until points.size) {
                val t1 = points[i - 1].timeMs ?: continue
                val t2 = points[i].timeMs ?: continue
                val dt = (t2 - t1) / 1000.0
                if (dt <= 0) continue
                val speed = Geo.distance(points[i - 1], points[i]) / dt
                if (speed > maxSpeed) maxSpeed = speed
                if (speed >= MOVING_SPEED_MS) movingS += dt
            }
        }

        return TrackSummary(
            lengthM = lengthM,
            gainM = gainM,
            lossM = lossM,
            movingS = movingS,
            elapsedS = elapsedS,
            avgSpeedMs = if (movingS > 0) lengthM / movingS else 0.0,
            maxSpeedMs = maxSpeed,
        )
    }
}

data class TrackSummary(
    val lengthM: Double = 0.0,
    val gainM: Double = 0.0,
    val lossM: Double = 0.0,
    val movingS: Double = 0.0,
    val elapsedS: Double = 0.0,
    val avgSpeedMs: Double = 0.0,
    val maxSpeedMs: Double = 0.0,
) {
    /** Minutes per kilometre — how hikers actually talk about pace. */
    val paceMinPerKm: Double
        get() = if (avgSpeedMs > 0) (1000.0 / avgSpeedMs) / 60.0 else 0.0
}
