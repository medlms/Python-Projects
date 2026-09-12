package com.omnioutdoors.trail.ui.offline

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.omnioutdoors.trail.data.db.OfflineRegionEntity
import com.omnioutdoors.trail.offline.DownloadProgress
import com.omnioutdoors.trail.offline.OfflineMapManager
import com.omnioutdoors.trail.offline.TileDownloader

/**
 * Managing downloaded maps.
 *
 * Sizes are shown in megabytes throughout, and the total is at the top,
 * because "offline maps" silently consuming eight gigabytes is a real
 * complaint against the apps in this category and the only fix is to make the
 * cost visible and removable.
 */
@Composable
fun OfflineMapsScreen(manager: OfflineMapManager, downloader: TileDownloader) {
    val regions by manager.observeRegions().collectAsState(initial = emptyList())
    val totalBytes by manager.totalBytes().collectAsState(initial = 0L)
    val progress by downloader.progress.collectAsState()

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Downloaded maps", style = MaterialTheme.typography.headlineSmall)
        Text(
            "%.0f MB on this phone".format(totalBytes / 1_048_576.0),
            style = MaterialTheme.typography.bodyMedium,
        )

        if (regions.isEmpty()) {
            Text(
                "Nothing downloaded yet. Open a trail and download the corridor around it — " +
                    "it is a fraction of the size of the whole area.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(regions, key = { it.id }) { region ->
                RegionRow(region, progress[region.id])
            }
        }
    }
}

@Composable
private fun RegionRow(region: OfflineRegionEntity, progress: DownloadProgress?) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(region.name, style = MaterialTheme.typography.titleMedium)
            Text(
                "Zoom ${region.minZoom}–${region.maxZoom} · %.0f MB".format(region.bytes / 1_048_576.0),
                style = MaterialTheme.typography.bodySmall,
            )
            if (region.state == "downloading" && progress != null) {
                LinearProgressIndicator(
                    progress = { progress.fraction },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "${progress.completed} of ${progress.required} tiles",
                    style = MaterialTheme.typography.labelSmall,
                )
            } else {
                Text(region.state.replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
