package com.omnioutdoors.trail.geo

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SimplifyTest {

    @Test
    fun `a straight line collapses to its endpoints`() {
        val straight = (0..100).map { GeoPoint(0.0, it * 0.0001) }
        assertThat(Simplify.simplify(straight)).hasSize(2)
    }

    @Test
    fun `a sharp corner is kept`() {
        val dogleg = listOf(
            GeoPoint(0.0, 0.0),
            GeoPoint(0.0, 0.005),
            GeoPoint(0.005, 0.005),
        )
        assertThat(Simplify.simplify(dogleg)).hasSize(3)
    }

    @Test
    fun `endpoints always survive`() {
        val wiggly = (0..200).map { GeoPoint(if (it % 2 == 0) 0.0 else 0.00001, it * 0.0001) }
        val simplified = Simplify.simplify(wiggly)

        assertThat(simplified.first()).isEqualTo(wiggly.first())
        assertThat(simplified.last()).isEqualTo(wiggly.last())
    }

    @Test
    fun `short paths are returned untouched`() {
        val two = listOf(GeoPoint(0.0, 0.0), GeoPoint(0.0, 0.001))
        assertThat(Simplify.simplify(two)).isEqualTo(two)
    }

    @Test
    fun `a long noisy track is reduced substantially`() {
        // A day's recording: a broadly straight walk with GPS jitter on it.
        val random = java.util.Random(42)
        val track = (0..5_000).map {
            GeoPoint(random.nextGaussian() * 0.00002, it * 0.00002)
        }
        val simplified = Simplify.simplify(track, toleranceM = 8.0)

        assertThat(simplified.size).isLessThan(track.size / 4)
        assertThat(simplified.size).isAtLeast(2)
    }

    @Test
    fun `a tighter tolerance keeps more points`() {
        val random = java.util.Random(7)
        val track = (0..2_000).map {
            GeoPoint(random.nextGaussian() * 0.00005, it * 0.00002)
        }
        val loose = Simplify.simplify(track, toleranceM = 20.0)
        val tight = Simplify.simplify(track, toleranceM = 2.0)

        assertThat(tight.size).isAtLeast(loose.size)
    }
}
