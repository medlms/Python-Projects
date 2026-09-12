package com.omnioutdoors.trail.data.repo

import androidx.sqlite.db.SimpleSQLiteQuery
import com.omnioutdoors.trail.data.db.RouteDao
import com.omnioutdoors.trail.data.db.RouteEntity
import com.omnioutdoors.trail.data.db.TrailDao
import com.omnioutdoors.trail.data.db.TrailEntity
import com.omnioutdoors.trail.geo.Elevation
import com.omnioutdoors.trail.geo.Geo
import com.omnioutdoors.trail.geo.GeoPoint
import com.omnioutdoors.trail.geo.PolylineCodec
import com.omnioutdoors.trail.geo.Routing
import kotlinx.coroutines.flow.Flow

/**
 * Discovery and planning: finding a walk, then drawing one.
 */
class TrailRepository(
    private val trails: TrailDao,
    private val routes: RouteDao,
) {

    fun observe(id: String): Flow<TrailEntity?> = trails.observe(id)

    suspend fun byId(id: String): TrailEntity? = trails.byId(id)

    fun favourites(): Flow<List<TrailEntity>> = trails.favourites()

    fun regions(): Flow<List<String>> = trails.regions()

    suspend fun setFavourite(id: String, favourite: Boolean) = trails.setFavourite(id, favourite)

    /**
     * Free-text search.
     *
     * User words are quoted and given a prefix wildcard, so "ben lom" finds
     * Ben Lomond. Quoting also stops a stray apostrophe or hyphen being read
     * as FTS syntax and throwing on a perfectly reasonable search.
     */
    suspend fun search(query: String, limit: Int = 60): List<TrailEntity> {
        val cleaned = query.split(Regex("\\s+"))
            .mapNotNull { word ->
                val safe = word.filter { it.isLetterOrDigit() }
                if (safe.isEmpty()) null else "\"$safe\"*"
            }
            .joinToString(" ")
        if (cleaned.isBlank()) return emptyList()
        return trails.search(cleaned, limit)
    }

    /**
     * The filter panel, assembled as a raw query.
     *
     * Every clause is only added when the caller supplied a value, which keeps
     * the indices on length and gain usable — the `(:x IS NULL OR col >= :x)`
     * pattern reads well and defeats all of them.
     */
    fun filter(filters: TrailFilters): Flow<List<TrailEntity>> {
        val clauses = mutableListOf<String>()
        val args = mutableListOf<Any>()

        filters.minLengthM?.let { clauses += "lengthM >= ?"; args += it }
        filters.maxLengthM?.let { clauses += "lengthM <= ?"; args += it }
        filters.minGainM?.let { clauses += "gainM >= ?"; args += it }
        filters.maxGainM?.let { clauses += "gainM <= ?"; args += it }
        filters.difficulty?.let { clauses += "difficulty = ?"; args += it }
        filters.shape?.let { clauses += "shape = ?"; args += it }
        filters.region?.let { clauses += "region = ?"; args += it }
        filters.maxExposure?.let { clauses += "exposure <= ?"; args += it }
        if (filters.dogsAllowed) clauses += "dogsAllowed = 1"
        if (filters.kidFriendly) clauses += "kidFriendly = 1"
        if (filters.hasWaterFeature) clauses += "hasWaterFeature = 1"
        // A blank permit column means none is needed, and both spellings of
        // "nothing" occur in imported data.
        if (filters.noPermitNeeded) clauses += "(permit IS NULL OR permit = '')"

        val sql = buildString {
            append("SELECT * FROM trails")
            if (clauses.isNotEmpty()) append(" WHERE ").append(clauses.joinToString(" AND "))
            append(" ORDER BY ").append(filters.sort.sql)
            append(" LIMIT ").append(filters.limit)
        }
        return trails.filterRaw(SimpleSQLiteQuery(sql, args.toTypedArray()))
    }

    /**
     * "Near me", box first and haversine second.
     *
     * The box is a cheap index scan; the exact distance is only paid for the
     * handful of rows that survive it. Sorting happens in Kotlin because the
     * distance is not a column.
     */
    suspend fun nearby(lat: Double, lon: Double, radiusM: Double = 25_000.0, limit: Int = 40):
        List<NearbyTrail> {
        val dLat = radiusM / 111_320.0
        val dLon = radiusM / maxOf(1.0, Geo.metresPerDegreeLon(lat))
        return trails.inBox(lat - dLat, lon - dLon, lat + dLat, lon + dLon)
            .mapNotNull { trail ->
                val trailLat = trail.lat ?: return@mapNotNull null
                val trailLon = trail.lon ?: return@mapNotNull null
                val distance = Geo.haversine(lat, lon, trailLat, trailLon)
                if (distance > radiusM) null else NearbyTrail(trail, distance)
            }
            .sortedBy { it.distanceM }
            .take(limit)
    }

    fun path(trail: TrailEntity): List<GeoPoint> =
        trail.encodedPath?.let { PolylineCodec.decode(it) } ?: emptyList()

    // --- route builder -----------------------------------------------------

    fun allRoutes(): Flow<List<RouteEntity>> = routes.all()

    suspend fun routeById(id: Long): RouteEntity? = routes.byId(id)

    /**
     * Turn dropped pins into a route.
     *
     * In `snap` mode each pin is pulled onto the nearest catalogue trail
     * within tolerance; in `direct` mode the line is drawn as dropped, which
     * is what you want for a bushwhack no trail exists for. Offering only
     * snapping is a common and infuriating limitation — it makes off-trail
     * routes impossible to plan.
     */
    suspend fun saveRoute(
        name: String,
        pins: List<GeoPoint>,
        snapTo: List<GeoPoint> = emptyList(),
        mode: String = "snap",
        trailId: String? = null,
        notes: String? = null,
    ): Long {
        val path = if (mode == "snap" && snapTo.size >= 2) {
            pins.map { Routing.snapToPath(it.lat, it.lon, snapTo) }
        } else {
            pins
        }
        val lengthM = Geo.pathLength(path)
        val (gainM, lossM) = Elevation.gainAndLoss(path)

        return routes.insert(
            RouteEntity(
                createdAt = System.currentTimeMillis(),
                name = name,
                trailId = trailId,
                mode = mode,
                lengthM = lengthM,
                gainM = gainM,
                lossM = lossM,
                encodedPath = PolylineCodec.encode(path),
                notes = notes,
            )
        )
    }

    suspend fun deleteRoute(id: Long) = routes.delete(id)
}

data class NearbyTrail(val trail: TrailEntity, val distanceM: Double)

data class TrailFilters(
    val minLengthM: Double? = null,
    val maxLengthM: Double? = null,
    val minGainM: Double? = null,
    val maxGainM: Double? = null,
    val difficulty: String? = null,
    val shape: String? = null,
    val region: String? = null,
    /** Cap on drop-offs and scrambling — the filter nervous walkers actually want. */
    val maxExposure: Int? = null,
    val dogsAllowed: Boolean = false,
    val kidFriendly: Boolean = false,
    val hasWaterFeature: Boolean = false,
    val noPermitNeeded: Boolean = false,
    val sort: TrailSort = TrailSort.NAME,
    val limit: Int = 60,
)

enum class TrailSort(val sql: String) {
    NAME("name"),
    SHORTEST("lengthM ASC"),
    LONGEST("lengthM DESC"),
    FLATTEST("gainM ASC"),
    STEEPEST("gainM DESC"),
}
