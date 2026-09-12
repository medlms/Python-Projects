package com.omnioutdoors.trail.geo

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class GeoTest {

    @Test
    fun `haversine matches a known distance`() {
        // London to Paris, ~343.5 km by great circle.
        val metres = Geo.haversine(51.5074, -0.1278, 48.8566, 2.3522)
        assertThat(metres).isWithin(2_000.0).of(343_500.0)
    }

    @Test
    fun `haversine is zero for the same point`() {
        assertThat(Geo.haversine(51.5, -0.1, 51.5, -0.1)).isEqualTo(0.0)
    }

    @Test
    fun `bearing due east is ninety degrees`() {
        assertThat(Geo.bearing(0.0, 0.0, 0.0, 1.0)).isWithin(0.1).of(90.0)
    }

    @Test
    fun `bearing due north is zero`() {
        assertThat(Geo.bearing(0.0, 0.0, 1.0, 0.0)).isWithin(0.1).of(0.0)
    }

    @Test
    fun `path length sums the segments`() {
        val path = listOf(
            GeoPoint(0.0, 0.0),
            GeoPoint(0.0, 0.01),
            GeoPoint(0.0, 0.02),
        )
        val single = Geo.haversine(0.0, 0.0, 0.0, 0.01)
        assertThat(Geo.pathLength(path)).isWithin(0.5).of(single * 2)
    }

    @Test
    fun `bounding box pads outward in both axes`() {
        val box = Geo.boundingBox(listOf(GeoPoint(51.5, -0.1), GeoPoint(51.6, 0.0)), padM = 1_000.0)!!
        assertThat(box.minLat).isLessThan(51.5)
        assertThat(box.maxLat).isGreaterThan(51.6)
        assertThat(box.minLon).isLessThan(-0.1)
        assertThat(box.maxLon).isGreaterThan(0.0)
    }

    @Test
    fun `point to segment finds the perpendicular foot`() {
        // A point directly north of the midpoint of an east-west segment.
        val hit = Geo.pointToSegment(0.001, 0.005, 0.0, 0.0, 0.0, 0.01)
        assertThat(hit.fraction).isWithin(0.02).of(0.5)
        assertThat(hit.distanceM).isWithin(5.0).of(111.32)
    }

    @Test
    fun `point beyond a segment end clamps to that end`() {
        val hit = Geo.pointToSegment(0.0, 0.02, 0.0, 0.0, 0.0, 0.01)
        assertThat(hit.fraction).isEqualTo(1.0)
    }

    @Test
    fun `a degenerate segment does not divide by zero`() {
        val hit = Geo.pointToSegment(0.001, 0.0, 0.0, 0.0, 0.0, 0.0)
        assertThat(hit.fraction).isEqualTo(0.0)
        assertThat(hit.distanceM).isGreaterThan(0.0)
    }
}
