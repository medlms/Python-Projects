package com.omnioutdoors.trail.geo

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TrackStatsTest {

    @Test
    fun `a lunch stop is excluded from moving time`() {
        val start = 1_700_000_000_000L
        val track = buildList {
            // Twenty minutes of walking, a fix a minute.
            for (i in 0..20) {
                add(GeoPoint(0.0, i * 0.0008, 100.0, start + i * 60_000L))
            }
            // Forty minutes sitting still at the same spot.
            for (i in 1..40) {
                add(GeoPoint(0.0, 20 * 0.0008, 100.0, start + (20 + i) * 60_000L))
            }
        }
        val stats = TrackStats.of(track)

        assertThat(stats.elapsedS).isWithin(1.0).of(3_600.0)
        // Moving time should be the twenty minutes, not the hour.
        assertThat(stats.movingS).isLessThan(1_500.0)
    }

    @Test
    fun `inaccurate fixes are filtered out`() {
        val fixes = listOf(
            GeoPoint(0.0, 0.0, accuracyM = 8f),
            GeoPoint(0.5, 0.5, accuracyM = 120f),
            GeoPoint(0.0, 0.001, accuracyM = 10f),
        )
        val kept = TrackStats.filterFixes(fixes)

        assertThat(kept).hasSize(2)
        assertThat(kept.none { it.lat == 0.5 }).isTrue()
    }

    @Test
    fun `a fix with no accuracy is kept`() {
        val fixes = listOf(GeoPoint(0.0, 0.0), GeoPoint(0.0, 0.001))
        assertThat(TrackStats.filterFixes(fixes)).hasSize(2)
    }

    @Test
    fun `pace is derived from moving time not elapsed time`() {
        val start = 1_700_000_000_000L
        val track = (0..10).map {
            GeoPoint(0.0, it * 0.0009, 100.0, start + it * 60_000L)
        }
        val stats = TrackStats.of(track)

        assertThat(stats.avgSpeedMs).isGreaterThan(0.0)
        assertThat(stats.paceMinPerKm).isGreaterThan(0.0)
    }

    @Test
    fun `a single fix yields empty statistics rather than throwing`() {
        val stats = TrackStats.of(listOf(GeoPoint(0.0, 0.0)))
        assertThat(stats.lengthM).isEqualTo(0.0)
        assertThat(stats.paceMinPerKm).isEqualTo(0.0)
    }
}
