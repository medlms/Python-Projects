package com.omnioutdoors.trail.ui.common

import kotlin.math.roundToInt

/**
 * Formatting, in the units hikers actually speak.
 *
 * Short distances stay in metres because "0.08 km to the junction" is not how
 * anyone thinks, and climb is always metres for the same reason. Pace is
 * minutes per kilometre rather than a speed, because that is the number people
 * compare between walks.
 */
object Units {

    var imperial: Boolean = false

    fun distance(metres: Double, forceMetres: Boolean = false): String {
        if (imperial) return imperialDistance(metres, forceMetres)
        return when {
            forceMetres || metres < 1_000 -> "${metres.roundToInt()} m"
            metres < 10_000 -> "%.1f km".format(metres / 1_000)
            else -> "${(metres / 1_000).roundToInt()} km"
        }
    }

    private fun imperialDistance(metres: Double, forceMetres: Boolean): String {
        val feet = metres * 3.28084
        return when {
            forceMetres || feet < 1_000 -> "${feet.roundToInt()} ft"
            else -> "%.1f mi".format(metres / 1_609.344)
        }
    }

    fun duration(seconds: Long): String {
        val hours = seconds / 3_600
        val minutes = (seconds % 3_600) / 60
        return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
    }

    fun pace(minutesPerKm: Double): String {
        if (minutesPerKm <= 0 || minutesPerKm.isInfinite()) return "—"
        val minutes = minutesPerKm.toInt()
        val seconds = ((minutesPerKm - minutes) * 60).roundToInt()
        return "%d:%02d /km".format(minutes, seconds)
    }

    private val POINTS = arrayOf(
        "north", "north-east", "east", "south-east",
        "south", "south-west", "west", "north-west",
    )

    /**
     * Words, not degrees.
     *
     * The wrong-turn alert is read at a glance in bad weather; "north-east of
     * you" is actionable and "47°" is a puzzle.
     */
    fun compass(bearing: Double): String {
        val index = (((bearing % 360) + 360) % 360 / 45.0).roundToInt() % 8
        return POINTS[index]
    }

    fun ago(millis: Long): String {
        val minutes = millis / 60_000
        return when {
            minutes < 60 -> "$minutes min ago"
            minutes < 60 * 24 -> "${minutes / 60} h ago"
            minutes < 60 * 24 * 14 -> "${minutes / (60 * 24)} days ago"
            minutes < 60 * 24 * 60 -> "${minutes / (60 * 24 * 7)} weeks ago"
            else -> "${minutes / (60 * 24 * 30)} months ago"
        }
    }
}
