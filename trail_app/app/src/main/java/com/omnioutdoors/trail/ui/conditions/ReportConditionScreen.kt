package com.omnioutdoors.trail.ui.conditions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.omnioutdoors.trail.data.repo.ConditionsRepository
import kotlinx.coroutines.launch

private val STATUSES = listOf(
    "clear" to "All clear",
    "mud" to "Muddy",
    "snow" to "Snow",
    "ice" to "Ice",
    "blowdown" to "Trees down",
    "flooded" to "Flooded",
    "closed" to "Closed",
    "bugs" to "Bad bugs",
)

/**
 * The end-of-walk prompt that keeps the condition data honest.
 *
 * Shown when a recording finishes on a known trail, which is the one moment
 * when the memory is minutes old and GPS can confirm the reporter was actually
 * there. Every competitor instead waits for people to volunteer a report days
 * later from home — which is exactly why their conditions are both stale and
 * unverifiable, and why this screen is a single tap plus an optional sentence.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportConditionScreen(
    trailId: String,
    conditions: ConditionsRepository,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("clear") }
    var note by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("How was it?", style = MaterialTheme.typography.headlineSmall)
        Text(
            "One tap is enough. Your GPS confirms you walked it, which is what makes this " +
                "worth more than a comment typed from home.",
            style = MaterialTheme.typography.bodyMedium,
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((value, label) in STATUSES) {
                FilterChip(
                    selected = status == value,
                    onClick = { status = value },
                    label = { Text(label) },
                )
            }
        }

        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Anything worth warning people about? (optional)") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3,
        )

        Button(
            onClick = {
                scope.launch {
                    conditions.report(
                        trailId = trailId,
                        status = status,
                        body = note.takeIf { it.isNotBlank() },
                        // Observed now, because the walk just ended. The
                        // distinction from reportedAt matters when somebody
                        // backfills a report days later.
                        observedAt = System.currentTimeMillis(),
                    )
                    onDone()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Post report") }
    }
}
