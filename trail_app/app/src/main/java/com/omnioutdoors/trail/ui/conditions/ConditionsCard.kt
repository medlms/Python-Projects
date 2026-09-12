package com.omnioutdoors.trail.ui.conditions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.omnioutdoors.trail.data.model.ConditionSummary
import com.omnioutdoors.trail.data.model.Freshness
import com.omnioutdoors.trail.ui.common.Units

/**
 * Trail conditions, shown with their age attached.
 *
 * Every competitor renders a condition as a bare statement of fact. This one
 * cannot be read without also reading how old it is and whether the reporter's
 * GPS put them there, because that context is what separates a useful report
 * from a rumour — and the absence of it is the single biggest trust problem in
 * this category.
 *
 * A null [summary] renders "No recent reports", which is an honest and
 * genuinely useful answer, rather than a confident status derived from one
 * comment last spring.
 */
@Composable
fun ConditionsCard(summary: ConditionSummary?, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = if (summary?.authoritative == true) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (summary == null) {
                Text("Conditions", style = MaterialTheme.typography.titleMedium)
                Text(
                    "No recent reports. If you walk it, a report at the end takes ten seconds " +
                        "and is the only reason anybody else will know.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                return@Column
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = statusLabel(summary.status),
                    style = MaterialTheme.typography.titleMedium,
                )
                FreshnessChip(summary.freshness)
                if (summary.gpsVerified) {
                    AssistChip(
                        onClick = {},
                        label = { Text("GPS verified") },
                        colors = AssistChipDefaults.assistChipColors(),
                    )
                }
            }

            Text(
                "Observed ${Units.ago(System.currentTimeMillis() - summary.observedAt)}" +
                    " · ${summary.reportCount} report${if (summary.reportCount == 1) "" else "s"}",
                style = MaterialTheme.typography.labelMedium,
            )

            summary.body?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }

            // Disagreement is information, not noise: say so rather than
            // rounding it away into a single confident status.
            if (summary.confidence < 0.6) {
                Text(
                    "Reports disagree. Read them all before relying on this.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun FreshnessChip(freshness: Freshness) {
    val colour = when (freshness) {
        Freshness.CURRENT -> Color(0xFF2E7D32)
        Freshness.AGEING -> Color(0xFF9E7B00)
        Freshness.STALE -> Color(0xFFB65C00)
        Freshness.HISTORIC -> Color(0xFF757575)
    }
    AssistChip(
        onClick = {},
        label = { Text(freshness.label) },
        colors = AssistChipDefaults.assistChipColors(labelColor = colour),
    )
}

private fun statusLabel(status: String): String = when (status) {
    "clear" -> "Clear"
    "mud" -> "Muddy"
    "snow" -> "Snow on the route"
    "ice" -> "Ice — traction needed"
    "blowdown" -> "Trees across the path"
    "flooded" -> "Flooded"
    "closed" -> "Closed"
    "bugs" -> "Bad for insects"
    else -> status.replaceFirstChar { it.uppercase() }
}
