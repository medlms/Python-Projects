package com.omnioutdoors.trail.ui.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.omnioutdoors.trail.data.db.TrailEntity
import com.omnioutdoors.trail.data.repo.TrailFilters
import com.omnioutdoors.trail.data.repo.TrailRepository
import com.omnioutdoors.trail.ui.common.Units
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Finding a walk.
 *
 * The filters shown here are the ones people actually choose on: how far, how
 * much climb, whether the dog can come, whether a permit is needed, and how
 * exposed it is. Exposure is the one nobody else offers as a filter, and it is
 * the first question for anyone walking with children or a fear of heights.
 */
@Composable
fun DiscoverScreen(
    repository: TrailRepository,
    onOpenTrail: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var filters by remember { mutableStateOf(TrailFilters()) }
    val searchResults = remember { MutableStateFlow<List<TrailEntity>>(emptyList()) }

    LaunchedEffect(query) {
        searchResults.value = if (query.isBlank()) emptyList() else repository.search(query)
    }

    val filtered by repository.filter(filters).collectAsState(initial = emptyList())
    val results by searchResults.collectAsState()
    val shown = if (query.isBlank()) filtered else results

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search trails") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = filters.dogsAllowed,
                onClick = { filters = filters.copy(dogsAllowed = !filters.dogsAllowed) },
                label = { Text("Dogs") },
            )
            FilterChip(
                selected = filters.kidFriendly,
                onClick = { filters = filters.copy(kidFriendly = !filters.kidFriendly) },
                label = { Text("Kids") },
            )
            FilterChip(
                selected = filters.noPermitNeeded,
                onClick = { filters = filters.copy(noPermitNeeded = !filters.noPermitNeeded) },
                label = { Text("No permit") },
            )
            FilterChip(
                selected = filters.maxExposure != null,
                onClick = {
                    filters = filters.copy(maxExposure = if (filters.maxExposure == null) 1 else null)
                },
                label = { Text("Low exposure") },
            )
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.id }) { trail ->
                TrailRow(trail, onClick = { onOpenTrail(trail.id) })
            }
        }
    }
}

@Composable
private fun TrailRow(trail: TrailEntity, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp).fillMaxWidth()) {
            Text(trail.name, style = MaterialTheme.typography.titleMedium)
            Text(
                buildString {
                    append(Units.distance(trail.lengthM))
                    append(" · ↑")
                    append(Units.distance(trail.gainM, forceMetres = true))
                    trail.difficulty?.let { append(" · $it") }
                    trail.shape?.let { append(" · ${it.replace('_', ' ')}") }
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            trail.summary?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
