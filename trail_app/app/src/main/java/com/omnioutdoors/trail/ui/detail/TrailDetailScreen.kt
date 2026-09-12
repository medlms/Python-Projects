package com.omnioutdoors.trail.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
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
import com.omnioutdoors.trail.data.repo.ConditionsRepository
import com.omnioutdoors.trail.data.repo.TrailRepository
import com.omnioutdoors.trail.geo.Elevation
import com.omnioutdoors.trail.offline.OfflineMapManager
import com.omnioutdoors.trail.ui.common.ElevationProfileChart
import com.omnioutdoors.trail.ui.common.Units
import com.omnioutdoors.trail.ui.conditions.ConditionsCard
import com.omnioutdoors.trail.weather.Forecast
import com.omnioutdoors.trail.weather.WeatherClient

/**
 * Everything you want before committing to a walk, in the order you want it.
 *
 * Conditions above the fold, then the profile, then weather for the summit,
 * then whether you actually have a map for it offline. That last card is the
 * one nobody else shows, and it is checked here — while there is still signal
 * to do something about it — rather than discovered at the trailhead.
 */
@Composable
fun TrailDetailScreen(
    trailId: String,
    repository: TrailRepository,
    conditions: ConditionsRepository,
    weather: WeatherClient,
    offline: OfflineMapManager,
    onRecord: () -> Unit,
) {
    val trail by repository.observe(trailId).collectAsState(initial = null)
    val summary by conditions.summary(trailId).collectAsState(initial = null)
    var forecast by remember { mutableStateOf<Forecast?>(null) }
    var hasOfflineMap by remember { mutableStateOf<Boolean?>(null) }

    val current = trail ?: return

    LaunchedEffect(current.id) {
        current.lat?.let { lat ->
            current.lon?.let { lon ->
                forecast = weather.forecast(lat, lon)
                hasOfflineMap = offline.hasCoverage(lat, lon)
            }
        }
    }

    val path = remember(current.encodedPath) { repository.path(current) }
    val profile = remember(path) { Elevation.profile(path) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(current.name, style = MaterialTheme.typography.headlineMedium)
        Text(
            buildString {
                append(Units.distance(current.lengthM))
                append(" · ↑${Units.distance(current.gainM, forceMetres = true)}")
                current.difficulty?.let { append(" · $it") }
            },
            style = MaterialTheme.typography.bodyLarge,
        )

        ConditionsCard(summary)

        ElevationProfileChart(profile)

        forecast?.let { ForecastCard(it, current.highM) }

        // Shown only once the check has actually run, so the card never flashes
        // a false warning while the query is in flight.
        hasOfflineMap?.let { covered ->
            if (!covered) OfflineWarningCard()
        }

        current.body?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }

        Button(onClick = onRecord, modifier = Modifier.fillMaxWidth()) {
            Text("Start walking this")
        }
    }
}

@Composable
private fun ForecastCard(forecast: Forecast, highM: Double?) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Weather on the hill", style = MaterialTheme.typography.titleMedium)
            Text(
                "%.0f°C · %d%% chance of rain · wind %.0f km/h, gusting %.0f"
                    .format(
                        forecast.temperatureC,
                        forecast.precipitationChance,
                        forecast.windKph,
                        forecast.gustKph,
                    ),
            )
            // The freezing level against the trail's own high point is the most
            // useful derived number for a hill walk, and no mainstream app
            // surfaces it.
            highM?.let { high ->
                if (forecast.freezingAt(high)) {
                    Text(
                        "Freezing level is %.0f m — the top of this walk is below it."
                            .format(forecast.freezingLevelM),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (forecast.exposedRidgeWarning) {
                Text(
                    "Gusts above 65 km/h. Exposed ridges will be hard work.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun OfflineWarningCard() {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("No offline map here", style = MaterialTheme.typography.titleMedium)
            Text(
                "You have no downloaded map covering this trailhead. Download one now, " +
                    "while you still have signal.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
