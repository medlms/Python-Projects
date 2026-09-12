package com.omnioutdoors.trail.offline

import com.omnioutdoors.trail.data.db.OfflineRegionDao
import com.omnioutdoors.trail.data.db.OfflineRegionEntity
import com.omnioutdoors.trail.geo.BoundingBox
import com.omnioutdoors.trail.geo.DownloadEstimate
import com.omnioutdoors.trail.geo.GeoPoint
import com.omnioutdoors.trail.geo.TileMath
import kotlinx.coroutines.flow.Flow

/**
 * Offline maps: the feature people actually pay for, and the one they judge
 * you on at a trailhead with one bar of signal.
 *
 * Two shapes of download, because they answer different questions. A *region*
 * is a box you drew, which is what you want before a week in one valley. A
 * *corridor* is a narrow sleeve around one route, which is what you want on
 * the drive there — for anything diagonal it is often an order of magnitude
 * fewer tiles for the part of the map you will really open.
 *
 * Every download is estimated before it starts. "This valley at zoom 10–15 is
 * about 4 200 tiles, roughly 90 MB" is the difference between a considered
 * choice and a two-gigabyte surprise on a metered connection.
 */
class OfflineMapManager(
    private val regions: OfflineRegionDao,
    private val downloader: TileDownloader,
) {

    /** Zoom 10 reads the valley; 15 reads the path. Beyond that is rarely worth the bytes. */
    val defaultZoomRange = 10..15

    fun observeRegions(): Flow<List<OfflineRegionEntity>> = regions.all()

    fun totalBytes(): Flow<Long> = regions.totalBytes()

    fun estimateBox(
        box: BoundingBox,
        minZoom: Int = defaultZoomRange.first,
        maxZoom: Int = defaultZoomRange.last,
        layer: String = "topo",
    ): DownloadEstimate = TileMath.estimate(box, minZoom, maxZoom, layer)

    fun estimateCorridor(
        path: List<GeoPoint>,
        minZoom: Int = defaultZoomRange.first,
        maxZoom: Int = defaultZoomRange.last,
        widthM: Double = 1_500.0,
        layer: String = "topo",
    ): DownloadEstimate = TileMath.corridorEstimate(path, minZoom, maxZoom, widthM, layer)

    suspend fun downloadBox(
        name: String,
        box: BoundingBox,
        styleUrl: String,
        minZoom: Int = defaultZoomRange.first,
        maxZoom: Int = defaultZoomRange.last,
    ): Long {
        val estimate = TileMath.estimate(box, minZoom, maxZoom)
        require(!estimate.tooLarge) {
            "Region is ${estimate.tiles} tiles, above the ${TileMath.MAX_TILES_PER_REGION} cap"
        }
        val id = regions.insert(
            OfflineRegionEntity(
                createdAt = System.currentTimeMillis(),
                name = name,
                styleUrl = styleUrl,
                minLat = box.minLat, minLon = box.minLon,
                maxLat = box.maxLat, maxLon = box.maxLon,
                minZoom = minZoom, maxZoom = maxZoom,
                tileCount = estimate.tiles,
                bytes = estimate.bytes,
                state = "pending",
            )
        )
        downloader.enqueue(id)
        return id
    }

    /**
     * Wrap a planned route in a sleeve of map.
     *
     * The bounding box of the route is padded rather than the route itself
     * buffered per-segment here, because the download API takes a box — the
     * saving from true per-segment corridors shows up in the estimate, which
     * is what the user is deciding on.
     */
    suspend fun downloadCorridor(
        name: String,
        path: List<GeoPoint>,
        styleUrl: String,
        routeId: Long? = null,
        widthM: Double = 1_500.0,
        minZoom: Int = defaultZoomRange.first,
        maxZoom: Int = defaultZoomRange.last,
    ): Long {
        val box = com.omnioutdoors.trail.geo.Geo.boundingBox(path, padM = widthM / 2)
            ?: error("Cannot download a corridor for an empty route")
        val estimate = TileMath.corridorEstimate(path, minZoom, maxZoom, widthM)
        val id = regions.insert(
            OfflineRegionEntity(
                createdAt = System.currentTimeMillis(),
                name = name,
                styleUrl = styleUrl,
                minLat = box.minLat, minLon = box.minLon,
                maxLat = box.maxLat, maxLon = box.maxLon,
                minZoom = minZoom, maxZoom = maxZoom,
                tileCount = estimate.tiles,
                bytes = estimate.bytes,
                state = "pending",
                routeId = routeId,
            )
        )
        downloader.enqueue(id)
        return id
    }

    /**
     * Does a ready download actually cover this trailhead?
     *
     * Asked while the app still has signal, so it can say "you have no offline
     * map here" at the only moment that warning is any use. Discovering it at
     * the trailhead is the complaint, not the feature.
     */
    suspend fun hasCoverage(lat: Double, lon: Double): Boolean =
        regions.coverageAt(lat, lon) > 0

    suspend fun delete(id: Long) {
        downloader.cancel(id)
        regions.byId(id)?.let { downloader.deleteTiles(it) }
        regions.delete(id)
    }
}
