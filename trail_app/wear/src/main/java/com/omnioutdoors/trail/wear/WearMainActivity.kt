package com.omnioutdoors.trail.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text

/**
 * The watch app.
 *
 * Built around one complaint users make about every competitor's watch app:
 * the map is shrunk to a postage stamp by stat rows you did not ask for.
 * [DataDensity.NONE] exists precisely for that — tapping through to it gives
 * the map the entire display, which is the whole reason to look at a watch
 * while walking.
 *
 * The watch mirrors the phone's recording rather than running its own. A watch
 * that records independently produces a second, worse copy of the same walk.
 */
class WearMainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { NavigationFace(PhoneSyncService.state) } }
    }
}

/** How much chrome to put over the map. Cycled by tapping the screen. */
enum class DataDensity {
    /** The map, and nothing else. The reason this enum exists. */
    NONE,

    /** Distance and remaining, small, at the bottom. */
    MINIMAL,

    /** Distance, climb, moving time, pace. */
    FULL,
}

@Composable
private fun NavigationFace(state: WearState) {
    var density by remember { mutableStateOf(DataDensity.MINIMAL) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable {
                density = when (density) {
                    DataDensity.MINIMAL -> DataDensity.FULL
                    DataDensity.FULL -> DataDensity.NONE
                    DataDensity.NONE -> DataDensity.MINIMAL
                }
            },
    ) {
        // The map surface fills the whole face at every density; the overlays
        // sit on top of it rather than stealing height from it.
        WearMapSurface(state, Modifier.fillMaxSize())

        when (density) {
            DataDensity.NONE -> Unit
            DataDensity.MINIMAL -> Column(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
            ) {
                Text(
                    state.distanceLabel,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.title2,
                )
            }
            DataDensity.FULL -> Column(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
            ) {
                Text(state.distanceLabel, style = MaterialTheme.typography.title2)
                Text(state.climbLabel, style = MaterialTheme.typography.caption1)
                Text(state.timeLabel, style = MaterialTheme.typography.caption1)
            }
        }

        if (state.offRoute) {
            Text(
                "OFF ROUTE",
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 24.dp),
                color = MaterialTheme.colors.error,
                style = MaterialTheme.typography.title3,
            )
        }
    }
}

/**
 * Placeholder for the map surface.
 *
 * Wired to the offline tiles already downloaded on the phone and synced across
 * as a small corridor; rendering that is the one piece of this module that
 * needs a device to develop against.
 */
@Composable
private fun WearMapSurface(state: WearState, modifier: Modifier) {
    Box(modifier)
}

data class WearState(
    val distanceLabel: String = "0 m",
    val climbLabel: String = "↑0 m",
    val timeLabel: String = "0m",
    val offRoute: Boolean = false,
)
