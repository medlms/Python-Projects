package com.omnioutdoors.trail.offline

import android.content.Context
import com.omnioutdoors.trail.data.db.OfflineRegionDao
import com.omnioutdoors.trail.data.db.OfflineRegionEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import org.json.JSONObject
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition

/**
 * Drives MapLibre's own offline store, and keeps our metadata beside it.
 *
 * The SDK handles the actual tile fetching, retry and storage — reimplementing
 * that would be a worse cache with the same bugs. What it does not give you is
 * anything worth showing a user: its regions are opaque blobs with no name, no
 * coverage test and no idea which route they belong to. That bookkeeping is
 * ours, which is why the two stores are reconciled by [OfflineRegionEntity.nativeId].
 *
 * Progress is exposed as a flow the manage screen observes, so backgrounding
 * the app mid-download does not lose the work already stored — the SDK keeps
 * going and the UI reattaches to wherever it got to.
 */
class TileDownloader(
    private val context: Context,
    private val regions: OfflineRegionDao,
) {

    private val _progress = MutableStateFlow<Map<Long, DownloadProgress>>(emptyMap())
    val progress: StateFlow<Map<Long, DownloadProgress>> = _progress.asStateFlow()

    private val active = mutableMapOf<Long, OfflineRegion>()

    private val offlineManager: OfflineManager
        get() = OfflineManager.getInstance(context)

    suspend fun enqueue(regionId: Long) {
        val record = regions.byId(regionId) ?: return
        val definition = OfflineTilePyramidRegionDefinition(
            record.styleUrl,
            LatLngBounds.from(record.maxLat, record.maxLon, record.minLat, record.minLon),
            record.minZoom.toDouble(),
            record.maxZoom.toDouble(),
            context.resources.displayMetrics.density,
        )

        // Our row id travels in the SDK's opaque metadata slot, which is the
        // only durable way to match a native region back to the one the user
        // named after a reinstall.
        val metadata = JSONObject().put(METADATA_KEY, regionId).toString().toByteArray()

        val created = createRegion(definition, metadata) ?: run {
            regions.update(record.copy(state = "failed"))
            return
        }

        regions.update(record.copy(nativeId = created.id, state = "downloading"))
        active[regionId] = created
        observe(regionId, created)
        created.setDownloadState(OfflineRegion.STATE_ACTIVE)
    }

    private suspend fun createRegion(
        definition: OfflineTilePyramidRegionDefinition,
        metadata: ByteArray,
    ): OfflineRegion? = suspendCancellableCoroutine { continuation ->
        offlineManager.createOfflineRegion(
            definition,
            metadata,
            object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(offlineRegion: OfflineRegion) {
                    continuation.resume(offlineRegion)
                }

                override fun onError(error: String) {
                    continuation.resume(null)
                }
            },
        )
    }

    private fun observe(regionId: Long, region: OfflineRegion) {
        region.setObserver(object : OfflineRegion.OfflineRegionObserver {
            override fun onStatusChanged(status: OfflineRegionStatus) {
                val snapshot = DownloadProgress(
                    completed = status.completedResourceCount,
                    required = status.requiredResourceCount,
                    bytes = status.completedResourceSize,
                    complete = status.isComplete,
                )
                _progress.value = _progress.value + (regionId to snapshot)

                if (status.isComplete) {
                    // The SDK stops delivering updates after completion, so
                    // this is the one chance to record the true size — the
                    // pre-download estimate is only ever an estimate.
                    finish(regionId, status.completedResourceCount, status.completedResourceSize)
                }
            }

            override fun onError(error: OfflineRegionError) {
                fail(regionId)
            }

            override fun mapboxTileCountLimitExceeded(limit: Long) {
                // Hit when a user drags a box across half a country. The cap in
                // TileMath should have caught it first; this is the backstop.
                fail(regionId)
            }
        })
    }

    private fun finish(regionId: Long, tiles: Long, bytes: Long) {
        active.remove(regionId)
        updateState(regionId) { it.copy(state = "ready", tileCount = tiles, bytes = bytes) }
    }

    private fun fail(regionId: Long) {
        active.remove(regionId)
        updateState(regionId) { it.copy(state = "failed") }
    }

    private fun updateState(regionId: Long, change: (OfflineRegionEntity) -> OfflineRegionEntity) {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            regions.byId(regionId)?.let { regions.update(change(it)) }
        }
    }

    fun cancel(regionId: Long) {
        active[regionId]?.setDownloadState(OfflineRegion.STATE_INACTIVE)
        active.remove(regionId)
        updateState(regionId) { it.copy(state = "paused") }
    }

    /**
     * Remove a region's tiles from the SDK store.
     *
     * Overlapping regions genuinely share tiles, and the SDK reference-counts
     * them, so deleting one download never punches holes in another. That is
     * the one piece of this we are glad not to have written.
     */
    suspend fun deleteTiles(record: OfflineRegionEntity) {
        val nativeId = record.nativeId ?: return
        suspendCancellableCoroutine { continuation ->
            offlineManager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
                override fun onList(offlineRegions: Array<OfflineRegion>?) {
                    val match = offlineRegions?.firstOrNull { it.id == nativeId }
                    if (match == null) {
                        continuation.resume(Unit)
                        return
                    }
                    match.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                        override fun onDelete() = continuation.resume(Unit)
                        override fun onError(error: String) = continuation.resume(Unit)
                    })
                }

                override fun onError(error: String) {
                    continuation.resume(Unit)
                }
            })
        }
    }

    companion object {
        private const val METADATA_KEY = "trailRegionId"
    }
}

data class DownloadProgress(
    val completed: Long,
    val required: Long,
    val bytes: Long,
    val complete: Boolean,
) {
    val fraction: Float
        get() = if (required > 0) (completed.toFloat() / required).coerceIn(0f, 1f) else 0f

    val megabytes: Double get() = bytes / 1_048_576.0
}
