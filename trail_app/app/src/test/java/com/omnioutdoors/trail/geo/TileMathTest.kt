package com.omnioutdoors.trail.geo

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TileMathTest {

    @Test
    fun `zoom zero is a single tile`() {
        assertThat(TileMath.tileXy(0.0, 0.0, 0)).isEqualTo(0 to 0)
    }

    @Test
    fun `the prime meridian at the equator sits at the middle of the grid`() {
        val (x, y) = TileMath.tileXy(0.0, 0.0, 2)
        assertThat(x).isEqualTo(2)
        assertThat(y).isEqualTo(2)
    }

    @Test
    fun `extreme latitudes clamp instead of overflowing`() {
        val (_, y) = TileMath.tileXy(89.9, 0.0, 4)
        assertThat(y).isAtLeast(0)
        assertThat(y).isAtMost(15)
    }

    @Test
    fun `tile count grows roughly fourfold per zoom level`() {
        val box = BoundingBox(51.4, -0.2, 51.6, 0.0)
        val atTwelve = TileMath.tileCount(box, 12, 12)
        val atThirteen = TileMath.tileCount(box, 13, 13)

        assertThat(atThirteen).isAtLeast(atTwelve * 2)
    }

    @Test
    fun `an estimate reports both tiles and bytes`() {
        val estimate = TileMath.estimate(BoundingBox(51.4, -0.2, 51.6, 0.0), 10, 14)

        assertThat(estimate.tiles).isGreaterThan(0L)
        assertThat(estimate.bytes).isGreaterThan(0L)
        assertThat(estimate.megabytes).isGreaterThan(0.0)
    }

    @Test
    fun `an enormous region is flagged as too large`() {
        // Most of a continent at high zoom: the cap has to catch this.
        val estimate = TileMath.estimate(BoundingBox(35.0, -10.0, 60.0, 20.0), 10, 16)
        assertThat(estimate.tooLarge).isTrue()
    }

    @Test
    fun `a corridor is cheaper than the box containing a diagonal route`() {
        // A long diagonal walk — the case where the bounding box is mostly map
        // you will never open, and the corridor should be dramatically smaller.
        val route = (0..50).map { GeoPoint(51.0 + it * 0.01, -3.0 + it * 0.01) }

        val corridor = TileMath.corridorEstimate(route, 10, 14, widthM = 1_500.0)
        val wholeBox = TileMath.estimate(Geo.boundingBox(route)!!, 10, 14)

        assertThat(corridor.tiles).isLessThan(wholeBox.tiles)
    }

    @Test
    fun `a corridor around a single point still produces tiles`() {
        val estimate = TileMath.corridorEstimate(listOf(GeoPoint(51.5, -0.1)), 12, 14)
        assertThat(estimate.tiles).isGreaterThan(0L)
    }

    @Test
    fun `an empty route estimates nothing`() {
        val estimate = TileMath.corridorEstimate(emptyList(), 10, 14)
        assertThat(estimate.tiles).isEqualTo(0L)
    }
}
