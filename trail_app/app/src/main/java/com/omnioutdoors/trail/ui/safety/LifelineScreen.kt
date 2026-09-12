package com.omnioutdoors.trail.ui.safety

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.omnioutdoors.trail.data.db.SafetyDao
import com.omnioutdoors.trail.safety.LifelineManager
import com.omnioutdoors.trail.ui.common.Units
import kotlinx.coroutines.launch

/**
 * The lifeline, and the switch behind it.
 *
 * The copy here does real work. People turn safety features off when they do
 * not understand what will happen, so this screen says plainly what triggers
 * an alert, who receives it and what it will contain — and it shows the live
 * countdown, because a promise you cannot see the state of is not one anybody
 * will trust with their evening.
 */
@Composable
fun LifelineScreen(manager: LifelineManager, safety: SafetyDao) {
    val scope = rememberCoroutineScope()
    val lifeline by safety.observeActiveLifeline().collectAsState(initial = null)
    val contacts by safety.contacts().collectAsState(initial = emptyList())

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Lifeline", style = MaterialTheme.typography.headlineSmall)

        val active = lifeline
        if (active == null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Not active", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "While a lifeline is running, your chosen contacts can see where you " +
                            "are. If you stop moving for 45 minutes, miss a check-in, or are " +
                            "not back by the time you set, they are told automatically — you " +
                            "do not have to press anything.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "That last part is the bit that matters. Someone who has fallen is not " +
                            "in a position to tap an SOS button.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (contacts.isEmpty()) {
                        Text(
                            "Add a contact first — a phone number is enough, and SMS gets " +
                                "through on one bar where data will not.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            Button(
                onClick = { scope.launch { manager.start(contacts.map { it.id }) } },
                enabled = contacts.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Start a lifeline") }
        } else {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        when (active.state) {
                            "overdue" -> "Overdue"
                            "alarm" -> "Alarm raised"
                            else -> "Watching"
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    active.lastMovedAt?.let {
                        Text(
                            "Last moved ${Units.ago(System.currentTimeMillis() - it)}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    active.dueAt?.let {
                        val remaining = it - System.currentTimeMillis()
                        Text(
                            if (remaining > 0) {
                                "Due back in ${Units.duration(remaining / 1000)}"
                            } else {
                                "Overdue by ${Units.duration(-remaining / 1000)}"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Text(
                        "${contacts.size} contact${if (contacts.size == 1) "" else "s"} will be told",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            Button(
                onClick = { scope.launch { manager.checkIn() } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("I'm fine — check in") }

            OutlinedButton(
                onClick = { scope.launch { manager.close() } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Back safe — end lifeline") }

            OutlinedButton(
                onClick = { scope.launch { manager.raiseManual(null) } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Send for help now") }
        }
    }
}
