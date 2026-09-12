package com.omnioutdoors.trail.geo

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * The behaviour these tests pin down is the reason the module exists: a flat
 * walk must report as flat even though the altimeter says otherwise.
 */
class ElevationTest {

    private fun path(vararg elevations: Double): List<GeoPoint> =
        elevations.mapIndexed { i, ele -> GeoPoint(0.0, i * 0.0001, ele) }

    @Test
    fun `gps noise on a flat walk reports no climb`() {
        // A towpath, with a metre or two of altimeter jitter on every fix.
        val noisy = path(100.0, 101.5, 99.0, 100.8, 98.7, 101.2, 99.5, 100.3, 99.1, 100.9)
        val (gain, loss) = Elevation.gainAndLoss(noisy)

        assertThat(gain).isLessThan(3.0)
        assertThat(loss).isLessThan(3.0)
    }

    /**
     * Sampled at a realistic density — a fix every few seconds — because the
     * smoothing window trims a couple of points from each end, and on an
     * eight-point toy series that is a quarter of the climb. On a real track
     * it is two fixes out of thousands.
     */
    private fun ramp(from: Double, to: Double, samples: Int): List<GeoPoint> =
        (0 until samples).map { i ->
            GeoPoint(0.0, i * 0.0001, from + (to - from) * i / (samples - 1.0))
        }

    @Test
    fun `a real climb is reported close to its true height`() {
        val climb = ramp(from = 100.0, to = 380.0, samples = 120)
        val (gain, loss) = Elevation.gainAndLoss(climb)

        // 280 m of genuine ascent, and the filter must not eat it. The
        // tolerance covers the window shrinking at the ends of a short series.
        assertThat(gain).isWithin(25.0).of(280.0)
        assertThat(loss).isLessThan(1.0)
    }

    @Test
    fun `descent is counted separately from climb`() {
        val overTheTop = ramp(100.0, 400.0, 120) + ramp(400.0, 100.0, 120)
        val (gain, loss) = Elevation.gainAndLoss(overTheTop)

        assertThat(gain).isWithin(30.0).of(300.0)
        assertThat(loss).isWithin(30.0).of(300.0)
    }

    @Test
    fun `climb is not inflated by a long noisy but level track`() {
        // The failure mode this whole module exists to prevent: six hours of
        // altimeter jitter reported as a mountain.
        val random = java.util.Random(11)
        val towpath = (0 until 2_000).map { i ->
            GeoPoint(0.0, i * 0.0001, 50.0 + random.nextGaussian() * 2.0)
        }
        val (gain, loss) = Elevation.gainAndLoss(towpath)

        // Not "small" — none. The tuned window and threshold together leave
        // nothing above the noise floor to accumulate.
        assertThat(gain).isEqualTo(0.0)
        assertThat(loss).isEqualTo(0.0)
    }

    @Test
    fun `a long climb under altimeter noise is recovered accurately`() {
        // The case that matters: 800 m of real ascent over a few hours of
        // fixes, with jitter on every one of them.
        val random = java.util.Random(3)
        val climb = (0 until 2_000).map { i ->
            GeoPoint(0.0, i * 0.0001, 200.0 + 800.0 * i / 1_999.0 + random.nextGaussian() * 2.0)
        }
        val (gain, loss) = Elevation.gainAndLoss(climb)

        assertThat(gain).isWithin(15.0).of(800.0)
        assertThat(loss).isLessThan(5.0)
    }

    @Test
    fun `missing elevations carry the last known value forward`() {
        val gappy = listOf(
            GeoPoint(0.0, 0.0, 100.0),
            GeoPoint(0.0, 0.0001, null),
            GeoPoint(0.0, 0.0002, null),
            GeoPoint(0.0, 0.0003, 130.0),
        )
        val smoothed = Elevation.smooth(gappy)

        assertThat(smoothed).hasLength(4)
        assertThat(smoothed.all { it in 100.0..130.0 }).isTrue()
    }

    @Test
    fun `a path with no elevation at all yields an empty series`() {
        val flat = listOf(GeoPoint(0.0, 0.0), GeoPoint(0.0, 0.001))
        assertThat(Elevation.smooth(flat)).isEmpty()
    }

    @Test
    fun `profile distances are cumulative and end at the full length`() {
        val walk = path(100.0, 110.0, 120.0, 130.0, 140.0, 150.0)
        val profile = Elevation.profile(walk)

        assertThat(profile.points.first().distanceM).isEqualTo(0.0)
        assertThat(profile.points.last().distanceM).isWithin(0.5).of(profile.lengthM)
        assertThat(profile.points.map { it.distanceM }).isInOrder()
    }

    @Test
    fun `naismith charges an hour for six hundred metres of climb`() {
        val flatHour = Elevation.naismithSeconds(lengthM = 4_788.0, gainM = 0.0)
        val withClimb = Elevation.naismithSeconds(lengthM = 4_788.0, gainM = 600.0)

        assertThat(withClimb - flatHour).isWithin(1.0).of(3_600.0)
    }
}
