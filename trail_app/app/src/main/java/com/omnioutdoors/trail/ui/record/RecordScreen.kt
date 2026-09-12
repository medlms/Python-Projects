package com.omnioutdoors.trail.ui.record

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omnioutdoors.trail.record.BatteryProfile
import com.omnioutdoors.trail.record.TrackRecorder
import com.omnioutdoors.trail.record.TrackingService
import com.omnioutdoors.trail.ui.common.Units

/**
 * The recording screen.
 *
 * Two deliberate departures from how the incumbents lay this out.
 *
 * First, there is no Clear or Discard button anywhere near Stop. AllTrails
 * puts save and clear beside the record control and users report losing walks
 * to a mis-tap; a day's recording cannot be re-made, so the destructive action
 * lives in the trip log behind a confirmation and nowhere else.
 *
 * Second, the battery profile is on this screen rather than buried in
 * settings, and it says what each choice costs in hours. Battery drain is the
 * top complaint in this category, and people can only make the trade if they
 * are shown it at the moment it matters.
 */
@Composable
fun RecordScreen(
    recorder: TrackRecorder,
    hasLocationPermission: Boolean,
    onRequestLocation: () -> Unit,
    onFinished: (String?) -> Unit,
) {
    val context = LocalContext.current
    val state by recorder.state.collectAsState()
    var profile by remember { mutableStateOf(BatteryProfile.DEFAULT) }
    var confirmFinish by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (!hasLocationPermission) {
            PermissionPrompt(onRequestLocation)
            return@Column
        }

        LiveStats(state.summary.lengthM, state.summary.gainM, state.summary.movingS)

        if (state.offRoute) {
            OffRouteBanner(state.offRouteM)
        }

        state.remainingM?.let { remaining ->
            Text(
                text = "${Units.distance(remaining)} to go",
                style = MaterialTheme.typography.titleMedium,
            )
        }

        Spacer(Modifier.height(8.dp))

        if (!state.recording) {
            BatteryProfilePicker(selected = profile, onSelect = { profile = it })
        }

        Spacer(Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                !state.recording -> {
                    Button(
                        onClick = { TrackingService.start(context, profile) },
                        modifier = Modifier.weight(1f).height(64.dp),
                    ) { Text("Start", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
                }

                state.paused -> {
                    Button(
                        onClick = { TrackingService.send(context, TrackingService.ACTION_RESUME) },
                        modifier = Modifier.weight(1f).height(64.dp),
                    ) { Text("Resume", fontSize = 18.sp) }
                    // Finish is an outlined button and set apart, so the
                    // primary-looking control is never the ending one.
                    OutlinedButton(
                        onClick = { confirmFinish = true },
                        modifier = Modifier.weight(1f).height(64.dp),
                    ) { Text("Finish") }
                }

                else -> {
                    Button(
                        onClick = { TrackingService.send(context, TrackingService.ACTION_PAUSE) },
                        modifier = Modifier.weight(1f).height(64.dp),
                    ) { Text("Pause", fontSize = 18.sp) }
                    OutlinedButton(
                        onClick = { confirmFinish = true },
                        modifier = Modifier.weight(1f).height(64.dp),
                    ) { Text("Finish") }
                }
            }
        }
    }

    if (confirmFinish) {
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text("Finish this walk?") },
            text = {
                Text(
                    "It will be saved to your trip log with " +
                        "${Units.distance(state.summary.lengthM)} recorded.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmFinish = false
                    TrackingService.send(context, TrackingService.ACTION_STOP)
                    onFinished(null)
                }) { Text("Finish and save") }
            },
            dismissButton = {
                TextButton(onClick = { confirmFinish = false }) { Text("Keep walking") }
            },
        )
    }
}

/**
 * The numbers, big.
 *
 * Sized to be read at arm's length in rain, held in one hand, which is the
 * actual viewing condition and rules out the dense stat grids these screens
 * usually turn into.
 */
@Composable
private fun LiveStats(lengthM: Double, gainM: Double, movingS: Double) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = Units.distance(lengthM),
            fontSize = 56.sp,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.displayLarge,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Stat("Climb", Units.distance(gainM, forceMetres = true))
            Stat("Moving", Units.duration(movingS.toLong()))
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun OffRouteBanner(distanceM: Double?) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Off route", style = MaterialTheme.typography.titleMedium)
            Text(
                distanceM?.let { "You are ${Units.distance(it, forceMetres = true)} from the trail." }
                    ?: "You have left the planned line.",
            )
        }
    }
}

@Composable
private fun BatteryProfilePicker(selected: BatteryProfile, onSelect: (BatteryProfile) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("GPS detail", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (option in BatteryProfile.entries) {
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    label = { Text(option.label) },
                    modifier = Modifier.clip(CircleShape),
                )
            }
        }
        Text(selected.description, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PermissionPrompt(onRequest: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Location is needed to record", style = MaterialTheme.typography.titleMedium)
            Text(
                "Your track is stored on this phone. Nothing is uploaded unless you " +
                    "share it or start a lifeline.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onRequest, modifier = Modifier.size(width = 200.dp, height = 48.dp)) {
                Text("Allow location")
            }
        }
    }
}
