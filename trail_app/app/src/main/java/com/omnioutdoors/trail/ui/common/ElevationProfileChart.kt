package com.omnioutdoors.trail.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.omnioutdoors.trail.geo.ElevationProfile

/**
 * The elevation profile, with your position on it.
 *
 * The live marker is the part that earns its place. A static profile tells you
 * the walk has 600 m of climb; a profile with "you are here" tells you that
 * 400 m of it is still ahead, which is the thing you actually want to know
 * halfway up in worsening weather.
 *
 * Drawn with Canvas rather than a charting library: it is one filled path and
 * a line, it has to stay responsive while a GPS fix updates it every few
 * seconds, and a chart dependency for this would be all cost.
 */
@Composable
fun ElevationProfileChart(
    profile: ElevationProfile,
    modifier: Modifier = Modifier,
    positionAlongM: Double? = null,
) {
    if (profile.points.size < 2) return

    val lineColour = MaterialTheme.colorScheme.primary
    val fillColour = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
    val markerColour = MaterialTheme.colorScheme.error

    Column(modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .padding(vertical = 8.dp),
        ) {
            val low = profile.lowM ?: return@Canvas
            val high = profile.highM ?: return@Canvas
            // A flat walk would divide by zero and, worse, would render as a
            // dramatic mountain range once normalised. Give it a floor.
            val range = (high - low).coerceAtLeast(10.0)
            val totalM = profile.lengthM.coerceAtLeast(1.0)

            fun x(distanceM: Double) = (distanceM / totalM * size.width).toFloat()
            fun y(elevationM: Double) =
                (size.height - ((elevationM - low) / range * size.height)).toFloat()

            val line = Path().apply {
                moveTo(x(profile.points.first().distanceM), y(profile.points.first().elevationM))
                for (point in profile.points.drop(1)) {
                    lineTo(x(point.distanceM), y(point.elevationM))
                }
            }
            val fill = Path().apply {
                addPath(line)
                lineTo(x(profile.points.last().distanceM), size.height)
                lineTo(x(profile.points.first().distanceM), size.height)
                close()
            }

            drawPath(fill, fillColour)
            drawPath(line, lineColour, style = Stroke(width = 3f))

            positionAlongM?.let { along ->
                val markerX = x(along.coerceIn(0.0, totalM))
                drawLine(
                    color = markerColour,
                    start = Offset(markerX, 0f),
                    end = Offset(markerX, size.height),
                    strokeWidth = 3f,
                )
            }
        }

        Row(Modifier.fillMaxWidth()) {
            Text(
                "↑ ${Units.distance(profile.gainM, forceMetres = true)}",
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                "  ↓ ${Units.distance(profile.lossM, forceMetres = true)}",
                style = MaterialTheme.typography.labelMedium,
            )
            profile.highM?.let {
                Text(
                    "  high ${Units.distance(it, forceMetres = true)}",
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}
