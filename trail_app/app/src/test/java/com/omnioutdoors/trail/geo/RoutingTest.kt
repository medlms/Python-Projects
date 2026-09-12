package com.omnioutdoors.trail.geo

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RoutingTest {

    /** A straight kilometre of trail running east along the equator. */
    private val trail = listOf(
        GeoPoint(0.0, 0.0),
        GeoPoint(0.0, 0.005),
        GeoPoint(0.0, 0.009),
    )

    @Test
    fun `a fix on the line is not off route`() {
        val fix = Routing.offRoute(0.0, 0.004, trail)
        assertThat(fix.off).isFalse()
        assertThat(fix.distanceM).isLessThan(1.0)
    }

    @Test
    fun `a fix well off the line is off route`() {
        // ~220 m north of the trail.
        val fix = Routing.offRoute(0.002, 0.004, trail)
        assertThat(fix.off).isTrue()
        assertThat(fix.distanceM).isGreaterThan(Routing.OFF_ROUTE_TOLERANCE_M)
    }

    @Test
    fun `a fix inside the tolerance is not off route`() {
        // ~33 m north, comfortably inside the 50 m corridor.
        val fix = Routing.offRoute(0.0003, 0.004, trail)
        assertThat(fix.off).isFalse()
    }

    @Test
    fun `remaining distance falls as you progress`() {
        val early = Routing.offRoute(0.0, 0.001, trail)
        val late = Routing.offRoute(0.0, 0.008, trail)
        assertThat(late.remainingM).isLessThan(early.remainingM)
    }

    @Test
    fun `bearing points back towards the trail`() {
        // South of the line, so the way back is roughly north.
        val fix = Routing.offRoute(-0.002, 0.004, trail)
        assertThat(fix.bearingToRoute!!).isWithin(15.0).of(0.0)
    }

    @Test
    fun `the detector does not alert on a single bad fix`() {
        val detector = Routing.OffRouteDetector(trail)

        val first = detector.update(0.002, 0.004)
        assertThat(first.off).isTrue()
        // One fix off the line is a satellite behind a ridge, not a wrong turn.
        assertThat(first.newlyOffRoute).isFalse()
        assertThat(detector.alerting).isFalse()
    }

    @Test
    fun `the detector alerts once the condition is confirmed`() {
        val detector = Routing.OffRouteDetector(trail)

        repeat(Routing.OFF_ROUTE_CONFIRM_FIXES - 1) { detector.update(0.002, 0.004) }
        val tripping = detector.update(0.002, 0.004)

        assertThat(tripping.newlyOffRoute).isTrue()
        assertThat(detector.alerting).isTrue()
    }

    @Test
    fun `the alert does not repeat while you stay off route`() {
        val detector = Routing.OffRouteDetector(trail)
        repeat(Routing.OFF_ROUTE_CONFIRM_FIXES) { detector.update(0.002, 0.004) }

        val next = detector.update(0.002, 0.0045)
        assertThat(next.newlyOffRoute).isFalse()
        assertThat(next.alerting).isTrue()
    }

    @Test
    fun `returning to the trail clears the alarm immediately`() {
        val detector = Routing.OffRouteDetector(trail)
        repeat(Routing.OFF_ROUTE_CONFIRM_FIXES) { detector.update(0.002, 0.004) }
        assertThat(detector.alerting).isTrue()

        detector.update(0.0, 0.004)
        assertThat(detector.alerting).isFalse()
    }

    @Test
    fun `snapping pulls a near pin onto the trail`() {
        val snapped = Routing.snapToPath(0.0002, 0.004, trail)
        assertThat(snapped.lat).isWithin(1e-6).of(0.0)
    }

    @Test
    fun `snapping leaves a distant pin where it fell`() {
        // Off-trail routes have to remain possible to plan.
        val snapped = Routing.snapToPath(0.01, 0.004, trail)
        assertThat(snapped.lat).isWithin(1e-9).of(0.01)
    }
}
