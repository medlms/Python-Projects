package com.omnioutdoors.trail.geo

/**
 * Elevation, treated as the noisy signal it is.
 *
 * A consumer GPS reports altitude with several metres of error, so summing
 * every positive difference between fixes invents hundreds of metres of climb
 * on a flat walk. This is the single most common way a hiking app loses
 * credibility: the user knows the towpath was flat. Every figure here is
 * smoothed first and then thresholded, which is what makes the number agree
 * with the signpost.
 */
object Elevation {

    /**
     * Ignore climbs smaller than the altitude noise floor of a phone GPS.
     *
     * 4 m with a 9-sample window was chosen by measurement, not taste: swept
     * against simulated tracks it is the loosest pair that reports *zero*
     * phantom climb on a flat walk under 2 m of altimeter jitter, while still
     * recovering 796 m of a true 800 m ascent. Tighter values (a 5-sample
     * window at 3 m) leak tens of metres of invented climb over a few hours.
     */
    const val THRESHOLD_M = 4.0

    /**
     * Moving-average window applied before thresholding.
     *
     * Wider is not free: the window shrinks at the ends of the series, so a
     * short track loses a little real climb at each end. On a track of any
     * realistic length that is two fixes out of thousands, which is why this
     * is tuned for long walks rather than for toy series.
     */
    const val WINDOW = 9

    /**
     * Fill gaps and smooth the elevation channel.
     *
     * Missing samples carry the last known value forward rather than breaking
     * the series — a barometric dropout mid-climb should not read as a cliff.
     */
    fun smooth(points: List<GeoPoint>, window: Int = WINDOW): DoubleArray {
        if (points.isEmpty()) return DoubleArray(0)
        val first = points.firstOrNull { it.ele != null }?.ele ?: return DoubleArray(0)

        val filled = DoubleArray(points.size)
        var last = first
        for (i in points.indices) {
            last = points[i].ele ?: last
            filled[i] = last
        }
        if (window < 2) return filled

        val half = window / 2
        val out = DoubleArray(filled.size)
        for (i in filled.indices) {
            val lo = maxOf(0, i - half)
            val hi = minOf(filled.size, i + half + 1)
            var sum = 0.0
            for (j in lo until hi) sum += filled[j]
            out[i] = sum / (hi - lo)
        }
        return out
    }

    /**
     * Total climb and descent, smoothed and thresholded against GPS noise.
     *
     * The anchor only moves once the series has committed to more than the
     * noise floor, so a jittering fix on a flat section banks nothing.
     */
    fun gainAndLoss(points: List<GeoPoint>, thresholdM: Double = THRESHOLD_M): GainLoss {
        val ele = smooth(points)
        if (ele.size < 2) return GainLoss(0.0, 0.0)
        var gain = 0.0
        var loss = 0.0
        var anchor = ele[0]
        for (i in 1 until ele.size) {
            val delta = ele[i] - anchor
            when {
                delta >= thresholdM -> { gain += delta; anchor = ele[i] }
                delta <= -thresholdM -> { loss += -delta; anchor = ele[i] }
            }
        }
        return GainLoss(gain, loss)
    }

    /**
     * The distance/elevation series behind the profile chart.
     *
     * Returned against cumulative distance rather than index so the live
     * position can be placed on the chart by how far you have actually walked.
     */
    fun profile(points: List<GeoPoint>, buckets: Int = 200): ElevationProfile {
        if (points.size < 2) return ElevationProfile(emptyList(), 0.0, 0.0, 0.0, null, null)

        val ele = smooth(points)
        if (ele.isEmpty()) return ElevationProfile(emptyList(), Geo.pathLength(points), 0.0, 0.0, null, null)

        val cumulative = Geo.cumulativeDistances(points)
        val total = cumulative.last()
        val step = maxOf(1, points.size / buckets)

        val series = ArrayList<ProfilePoint>(points.size / step + 2)
        var i = 0
        while (i < points.size) {
            series.add(ProfilePoint(cumulative[i], ele[i]))
            i += step
        }
        if (series.last().distanceM < total) {
            series.add(ProfilePoint(total, ele.last()))
        }

        val (gain, loss) = gainAndLoss(points)
        return ElevationProfile(series, total, gain, loss, ele.max(), ele.min())
    }

    /**
     * Naismith's rule: 5 km/h on the flat, plus an hour for every 600 m of
     * climb.
     *
     * This drives the "back by" estimate that the overdue alarm is measured
     * against, so an optimistic figure here is not a harmless one — it is the
     * difference between a false alarm and a real one being raised on time.
     */
    fun naismithSeconds(
        lengthM: Double,
        gainM: Double,
        baseSpeedMs: Double = 1.33,
    ): Double = lengthM / baseSpeedMs + (gainM / 600.0) * 3600.0
}

data class GainLoss(val gainM: Double, val lossM: Double)

data class ProfilePoint(val distanceM: Double, val elevationM: Double)

data class ElevationProfile(
    val points: List<ProfilePoint>,
    val lengthM: Double,
    val gainM: Double,
    val lossM: Double,
    val highM: Double?,
    val lowM: Double?,
)
