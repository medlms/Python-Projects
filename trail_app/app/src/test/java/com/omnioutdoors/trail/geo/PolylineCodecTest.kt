package com.omnioutdoors.trail.geo

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PolylineCodecTest {

    @Test
    fun `a path round-trips within a metre`() {
        val original = listOf(
            GeoPoint(51.50735, -0.12776, 11.0),
            GeoPoint(51.50812, -0.12690, 14.5),
            GeoPoint(51.50901, -0.12550, 22.0),
        )
        val decoded = PolylineCodec.decode(PolylineCodec.encode(original))

        assertThat(decoded).hasSize(3)
        for ((a, b) in original.zip(decoded)) {
            assertThat(Geo.distance(a, b)).isLessThan(1.0)
            assertThat(b.ele!!).isWithin(0.1).of(a.ele!!)
        }
    }

    @Test
    fun `an empty path encodes to an empty string`() {
        assertThat(PolylineCodec.encode(emptyList())).isEmpty()
        assertThat(PolylineCodec.decode("")).isEmpty()
    }

    @Test
    fun `negative coordinates survive the zig-zag`() {
        val southWest = listOf(GeoPoint(-33.8688, -151.2093, 5.0))
        val decoded = PolylineCodec.decode(PolylineCodec.encode(southWest))

        assertThat(decoded.first().lat).isWithin(1e-4).of(-33.8688)
        assertThat(decoded.first().lon).isWithin(1e-4).of(-151.2093)
    }

    @Test
    fun `missing elevation decodes as zero rather than failing`() {
        val noElevation = listOf(GeoPoint(51.5, -0.1))
        val decoded = PolylineCodec.decode(PolylineCodec.encode(noElevation))

        assertThat(decoded).hasSize(1)
        assertThat(decoded.first().ele).isEqualTo(0.0)
    }

    @Test
    fun `encoding is substantially smaller than the raw coordinates`() {
        val track = (0..1_000).map { GeoPoint(51.5 + it * 0.00001, -0.1 + it * 0.00001, 100.0) }
        val encoded = PolylineCodec.encode(track)
        val naive = track.joinToString(";") { "${it.lat},${it.lon},${it.ele}" }

        assertThat(encoded.length).isLessThan(naive.length / 3)
    }

    @Test
    fun `a truncated string decodes to what it can rather than throwing`() {
        val encoded = PolylineCodec.encode(
            listOf(GeoPoint(51.5, -0.1, 10.0), GeoPoint(51.6, -0.2, 20.0))
        )
        val decoded = PolylineCodec.decode(encoded.dropLast(2))

        assertThat(decoded.size).isAtMost(2)
    }
}
