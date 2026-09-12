package com.omnioutdoors.trail.gpx

import android.util.Xml
import com.omnioutdoors.trail.geo.GeoPoint
import java.io.InputStream
import java.io.OutputStream
import java.io.Writer
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException

/**
 * GPX and KML in and out.
 *
 * Import and export are table stakes, but they are also the escape hatch: a
 * hiker who cannot get their tracks out of an app is right to distrust it, and
 * routes mostly arrive in the world as a GPX on the end of an email.
 *
 * Parsing is pull-based and streaming rather than DOM. Thru-hike guide files
 * run to tens of megabytes, and loading one into a document tree on a phone is
 * how an import becomes an out-of-memory crash.
 */
object GpxIo {

    private const val GPX_NS = "http://www.topografix.com/GPX/1/1"

    data class Imported(
        val name: String,
        val points: List<GeoPoint>,
        val waypoints: List<ImportedWaypoint>,
    )

    data class ImportedWaypoint(
        val name: String,
        val lat: Double,
        val lon: Double,
        val ele: Double?,
        val note: String?,
        val category: String,
    )

    /**
     * Read GPX or KML. The format is detected from the root element rather
     * than the file extension, because what arrives as `route.gpx` from a
     * mail client is frequently KML.
     */
    @Throws(XmlPullParserException::class)
    fun parse(input: InputStream): Imported {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, null)

        val points = ArrayList<GeoPoint>()
        val waypoints = ArrayList<ImportedWaypoint>()
        var name: String? = null

        // KML's <coordinates> is lon,lat[,ele] — transposed relative to
        // everything else in this file, and a classic source of tracks that
        // land in the wrong hemisphere.
        var kmlPlacemarkName: String? = null

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "wpt" -> readWaypoint(parser)?.let { waypoints.add(it) }
                    "trkpt", "rtept" -> readTrackPoint(parser)?.let { points.add(it) }
                    "name" -> {
                        val text = parser.nextText()?.trim()
                        if (!text.isNullOrEmpty()) {
                            if (name == null) name = text
                            kmlPlacemarkName = text
                        }
                    }
                    "coordinates" -> {
                        val parsed = parseKmlCoordinates(parser.nextText().orEmpty())
                        if (parsed.size == 1) {
                            val p = parsed[0]
                            waypoints.add(
                                ImportedWaypoint(
                                    name = kmlPlacemarkName ?: "Waypoint",
                                    lat = p.lat, lon = p.lon, ele = p.ele,
                                    note = null, category = "marker",
                                )
                            )
                        } else {
                            points.addAll(parsed)
                        }
                    }
                }
            }
            event = parser.next()
        }

        return Imported(name ?: "Imported", points, waypoints)
    }

    private fun readTrackPoint(parser: XmlPullParser): GeoPoint? {
        val lat = parser.getAttributeValue(null, "lat")?.toDoubleOrNull() ?: return null
        val lon = parser.getAttributeValue(null, "lon")?.toDoubleOrNull() ?: return null
        var ele: Double? = null
        var timeMs: Long? = null

        val depth = parser.depth
        while (!(parser.next() == XmlPullParser.END_TAG && parser.depth == depth)) {
            if (parser.eventType != XmlPullParser.START_TAG) continue
            when (parser.name) {
                "ele" -> ele = parser.nextText()?.trim()?.toDoubleOrNull()
                "time" -> timeMs = parseTime(parser.nextText())
            }
        }
        return GeoPoint(lat, lon, ele, timeMs)
    }

    private fun readWaypoint(parser: XmlPullParser): ImportedWaypoint? {
        val lat = parser.getAttributeValue(null, "lat")?.toDoubleOrNull() ?: return null
        val lon = parser.getAttributeValue(null, "lon")?.toDoubleOrNull() ?: return null
        var name: String? = null
        var note: String? = null
        var category: String? = null
        var ele: Double? = null

        val depth = parser.depth
        while (!(parser.next() == XmlPullParser.END_TAG && parser.depth == depth)) {
            if (parser.eventType != XmlPullParser.START_TAG) continue
            when (parser.name) {
                "ele" -> ele = parser.nextText()?.trim()?.toDoubleOrNull()
                "name" -> name = parser.nextText()?.trim()
                "desc", "cmt" -> note = note ?: parser.nextText()?.trim()
                "type", "sym" -> category = category ?: parser.nextText()?.trim()?.lowercase()
            }
        }
        return ImportedWaypoint(name ?: "Waypoint", lat, lon, ele, note, category ?: "marker")
    }

    private fun parseTime(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        return try {
            Instant.parse(raw.trim()).toEpochMilli()
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private fun parseKmlCoordinates(raw: String): List<GeoPoint> =
        raw.split(Regex("\\s+"))
            .mapNotNull { chunk ->
                val parts = chunk.split(",")
                if (parts.size < 2) return@mapNotNull null
                val lon = parts[0].toDoubleOrNull() ?: return@mapNotNull null
                val lat = parts[1].toDoubleOrNull() ?: return@mapNotNull null
                GeoPoint(lat, lon, parts.getOrNull(2)?.toDoubleOrNull())
            }

    // --- writing -----------------------------------------------------------

    /**
     * Emit GPX 1.1 — the dialect Gaia, Garmin, CalTopo and Komoot all accept.
     *
     * Written straight to the stream rather than built as a string: a
     * multi-day track serialised into memory first is a needless tens of
     * megabytes on a device that may be low on it.
     */
    fun write(
        out: OutputStream,
        name: String,
        points: List<GeoPoint>,
        waypoints: List<ImportedWaypoint> = emptyList(),
        asRoute: Boolean = false,
    ) {
        out.bufferedWriter().use { writer ->
            writer.write("""<?xml version="1.0" encoding="UTF-8"?>""")
            writer.write("\n<gpx version=\"1.1\" creator=\"Trail\" xmlns=\"$GPX_NS\">\n")
            writer.write("  <metadata><name>${escape(name)}</name>")
            writer.write("<time>${DateTimeFormatter.ISO_INSTANT.format(Instant.now())}</time></metadata>\n")

            for (waypoint in waypoints) {
                writer.write("  <wpt lat=\"%.6f\" lon=\"%.6f\">\n".format(waypoint.lat, waypoint.lon))
                waypoint.ele?.let { writer.write("    <ele>%.1f</ele>\n".format(it)) }
                writer.write("    <name>${escape(waypoint.name)}</name>\n")
                waypoint.note?.let { writer.write("    <desc>${escape(it)}</desc>\n") }
                writer.write("    <type>${escape(waypoint.category)}</type>\n")
                writer.write("  </wpt>\n")
            }

            if (points.isNotEmpty()) {
                writePath(writer, name, points, asRoute)
            }
            writer.write("</gpx>\n")
        }
    }

    private fun writePath(writer: Writer, name: String, points: List<GeoPoint>, asRoute: Boolean) {
        val container = if (asRoute) "rte" else "trk"
        val pointTag = if (asRoute) "rtept" else "trkpt"
        writer.write("  <$container>\n    <name>${escape(name)}</name>\n")
        if (!asRoute) writer.write("    <trkseg>\n")
        for (point in points) {
            writer.write("      <$pointTag lat=\"%.6f\" lon=\"%.6f\">".format(point.lat, point.lon))
            point.ele?.let { writer.write("<ele>%.1f</ele>".format(it)) }
            point.timeMs?.let {
                writer.write("<time>${DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(it))}</time>")
            }
            writer.write("</$pointTag>\n")
        }
        if (!asRoute) writer.write("    </trkseg>\n")
        writer.write("  </$container>\n")
    }

    private fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
