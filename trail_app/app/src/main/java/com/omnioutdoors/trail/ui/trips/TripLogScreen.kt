package com.omnioutdoors.trail.ui.trips

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.omnioutdoors.trail.data.db.TrackDao
import com.omnioutdoors.trail.data.db.TrackEntity
import com.omnioutdoors.trail.ui.common.Units
import kotlinx.coroutines.launch

/**
 * Everything you have walked, and the only place a walk can be deleted.
 *
 * Deliberately the only place. The destructive action is kept far away from
 * the recording controls and behind a confirmation that names what is being
 * lost, because a day's track cannot be re-recorded and the competing apps
 * that put Clear next to Record demonstrably lose people's walks.
 */
@Composable
fun TripLogScreen(tracks: TrackDao) {
    val scope = rememberCoroutineScope()
    val history by tracks.history().collectAsState(initial = emptyList())
    val since = remember { System.currentTimeMillis() - 365L * 24 * 3_600_000 }
    val totals by tracks.statsSince(since).collectAsState(initial = null)
    var pendingDelete by remember { mutableStateOf<TrackEntity?>(null) }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Trip log", style = MaterialTheme.typography.headlineSmall)

        totals?.let {
            Text(
                "${it.walks} walks · ${Units.distance(it.totalLengthM)} · " +
                    "↑${Units.distance(it.totalGainM, forceMetres = true)} in the last year",
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(history, key = { it.id }) { track ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            track.name ?: "Walk",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            "${Units.distance(track.lengthM)} · " +
                                "↑${Units.distance(track.gainM, forceMetres = true)} · " +
                                Units.duration(track.movingS.toLong()),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = { pendingDelete = track }) { Text("Delete") }
                    }
                }
            }
        }
    }

    pendingDelete?.let { track ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete this walk?") },
            text = {
                Text(
                    "${Units.distance(track.lengthM)} recorded on " +
                        "${java.text.DateFormat.getDateInstance().format(track.startedAt)}. " +
                        "This cannot be undone, and the track cannot be re-recorded.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { tracks.delete(track.id) }
                    pendingDelete = null
                }) { Text("Delete permanently") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Keep it") }
            },
        )
    }
}
