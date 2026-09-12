package com.omnioutdoors.trail.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Transaction
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteQuery
import kotlinx.coroutines.flow.Flow

/**
 * Full-text index over the catalogue.
 *
 * Kept as a separate FTS4 table rather than an FTS-backed entity so the main
 * trails table keeps its ordinary indices — the filter panel does range
 * queries on length and gain, which an FTS content table cannot serve.
 */
@Fts4
@Entity(tableName = "trails_fts")
data class TrailFts(
    val trailId: String,
    val name: String,
    val region: String?,
    val summary: String?,
    val body: String?,
)

@Dao
interface TrailDao {

    @Query("SELECT * FROM trails WHERE id = :id")
    suspend fun byId(id: String): TrailEntity?

    @Query("SELECT * FROM trails WHERE id = :id")
    fun observe(id: String): Flow<TrailEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(trails: List<TrailEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFts(rows: List<TrailFts>)

    @Transaction
    suspend fun upsertWithIndex(trails: List<TrailEntity>) {
        upsert(trails)
        upsertFts(
            trails.map { TrailFts(it.id, it.name, it.region, it.summary, it.body) }
        )
    }

    @Query(
        """
        SELECT t.* FROM trails t
        JOIN trails_fts f ON f.trailId = t.id
        WHERE trails_fts MATCH :query
        LIMIT :limit
        """
    )
    suspend fun search(query: String, limit: Int = 60): List<TrailEntity>

    /**
     * The filter panel.
     *
     * Raw rather than a fixed query because every filter is optional, and a
     * fixed query with `(:minLength IS NULL OR lengthM >= :minLength)` clauses
     * defeats the index on every one of them — on a catalogue of any size that
     * turns an instant list into a visible pause.
     */
    @RawQuery(observedEntities = [TrailEntity::class])
    fun filterRaw(query: SupportSQLiteQuery): Flow<List<TrailEntity>>

    /**
     * Bounding-box prefilter for "near me".
     *
     * SQLite has no spatial index here, so the box does the cheap culling and
     * only the survivors pay for a haversine in Kotlin.
     */
    @Query(
        """
        SELECT * FROM trails
        WHERE lat BETWEEN :minLat AND :maxLat
          AND lon BETWEEN :minLon AND :maxLon
        LIMIT :limit
        """
    )
    suspend fun inBox(
        minLat: Double,
        minLon: Double,
        maxLat: Double,
        maxLon: Double,
        limit: Int = 300,
    ): List<TrailEntity>

    @Query("SELECT * FROM trails WHERE favourite = 1 ORDER BY name")
    fun favourites(): Flow<List<TrailEntity>>

    @Query("UPDATE trails SET favourite = :favourite WHERE id = :id")
    suspend fun setFavourite(id: String, favourite: Boolean)

    @Query("UPDATE trails SET completedAt = :at WHERE id = :id")
    suspend fun markCompleted(id: String, at: Long)

    @Query("SELECT DISTINCT region FROM trails WHERE region IS NOT NULL ORDER BY region")
    fun regions(): Flow<List<String>>
}

@Dao
interface TrackDao {

    @Insert
    suspend fun insert(track: TrackEntity): Long

    @Update
    suspend fun update(track: TrackEntity)

    @Query("SELECT * FROM tracks WHERE id = :id")
    suspend fun byId(id: Long): TrackEntity?

    @Query("SELECT * FROM tracks WHERE id = :id")
    fun observe(id: Long): Flow<TrackEntity?>

    /**
     * The one in-flight recording, if any.
     *
     * A single active track is enforced here rather than in the UI so that a
     * service restarted by the system after a low-memory kill rejoins the walk
     * already in progress instead of starting a second one.
     */
    @Query("SELECT * FROM tracks WHERE state IN ('recording', 'paused') ORDER BY startedAt DESC LIMIT 1")
    suspend fun active(): TrackEntity?

    @Query("SELECT * FROM tracks WHERE state IN ('recording', 'paused') ORDER BY startedAt DESC LIMIT 1")
    fun observeActive(): Flow<TrackEntity?>

    @Query("SELECT * FROM tracks WHERE state = 'done' ORDER BY startedAt DESC")
    fun history(): Flow<List<TrackEntity>>

    @Query("DELETE FROM tracks WHERE id = :id")
    suspend fun delete(id: Long)

    @Query(
        """
        SELECT COUNT(*) AS walks,
               COALESCE(SUM(lengthM), 0) AS totalLengthM,
               COALESCE(SUM(gainM), 0) AS totalGainM,
               COALESCE(SUM(movingS), 0) AS totalMovingS
        FROM tracks WHERE state = 'done' AND startedAt >= :since
        """
    )
    fun statsSince(since: Long): Flow<TrackTotals>
}

data class TrackTotals(
    val walks: Int,
    val totalLengthM: Double,
    val totalGainM: Double,
    val totalMovingS: Double,
)

@Dao
interface TrackPointDao {

    /**
     * Fixes are written in batches, not one per GPS callback.
     *
     * A transaction per fix means a disk write every few seconds for hours,
     * which is both a battery cost and a wear cost for no benefit — the buffer
     * is flushed often enough that a crash loses seconds, not a walk.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(points: List<TrackPointEntity>)

    @Query("SELECT * FROM track_points WHERE trackId = :trackId ORDER BY seq")
    suspend fun forTrack(trackId: Long): List<TrackPointEntity>

    @Query("SELECT * FROM track_points WHERE trackId = :trackId ORDER BY seq")
    fun observeForTrack(trackId: Long): Flow<List<TrackPointEntity>>

    @Query("SELECT COALESCE(MAX(seq), -1) FROM track_points WHERE trackId = :trackId")
    suspend fun lastSeq(trackId: Long): Int

    @Query("SELECT * FROM track_points WHERE trackId = :trackId ORDER BY seq DESC LIMIT 1")
    suspend fun lastPoint(trackId: Long): TrackPointEntity?
}

@Dao
interface WaypointDao {

    @Insert
    suspend fun insert(waypoint: WaypointEntity): Long

    @Insert
    suspend fun insertAll(waypoints: List<WaypointEntity>)

    @Update
    suspend fun update(waypoint: WaypointEntity)

    @Query("DELETE FROM waypoints WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM waypoints WHERE trailId = :trailId ORDER BY createdAt")
    fun forTrail(trailId: String): Flow<List<WaypointEntity>>

    @Query("SELECT * FROM waypoints WHERE trackId = :trackId ORDER BY createdAt")
    fun forTrack(trackId: Long): Flow<List<WaypointEntity>>

    /**
     * Every pin in view, from every sub-app in the suite.
     *
     * [apps] is a filter rather than a hardcoded 'trail', because the whole
     * argument for a suite is that the spring you logged while fishing is
     * still a water source when you walk back through in August.
     */
    @Query(
        """
        SELECT * FROM waypoints
        WHERE lat BETWEEN :minLat AND :maxLat
          AND lon BETWEEN :minLon AND :maxLon
          AND app IN (:apps)
        ORDER BY createdAt DESC LIMIT :limit
        """
    )
    fun inBox(
        minLat: Double,
        minLon: Double,
        maxLat: Double,
        maxLon: Double,
        apps: List<String>,
        limit: Int = 500,
    ): Flow<List<WaypointEntity>>

    @Query("SELECT * FROM waypoints WHERE category = :category ORDER BY createdAt DESC")
    fun byCategory(category: String): Flow<List<WaypointEntity>>
}

@Dao
interface ConditionDao {

    @Insert
    suspend fun insert(condition: ConditionEntity): Long

    /** Newest observation first — the only ordering that makes sense here. */
    @Query("SELECT * FROM conditions WHERE trailId = :trailId ORDER BY observedAt DESC LIMIT :limit")
    fun forTrail(trailId: String, limit: Int = 50): Flow<List<ConditionEntity>>

    @Query("SELECT * FROM conditions WHERE trailId = :trailId ORDER BY observedAt DESC LIMIT 1")
    suspend fun latest(trailId: String): ConditionEntity?

    /**
     * A verified report beats an unverified one of the same age, which is what
     * stops one confident stranger outweighing three people who were there.
     */
    @Query(
        """
        SELECT * FROM conditions
        WHERE trailId = :trailId AND observedAt >= :since
        ORDER BY gpsVerified DESC, observedAt DESC
        LIMIT 1
        """
    )
    suspend fun bestRecent(trailId: String, since: Long): ConditionEntity?
}

@Dao
interface SafetyDao {

    @Insert
    suspend fun insertContact(contact: ContactEntity): Long

    @Query("DELETE FROM contacts WHERE id = :id")
    suspend fun deleteContact(id: Long)

    @Query("SELECT * FROM contacts ORDER BY name")
    fun contacts(): Flow<List<ContactEntity>>

    @Insert
    suspend fun insertLifeline(lifeline: LifelineEntity): Long

    @Update
    suspend fun updateLifeline(lifeline: LifelineEntity)

    @Query("SELECT * FROM lifelines WHERE state IN ('active', 'overdue') ORDER BY startedAt DESC LIMIT 1")
    suspend fun activeLifeline(): LifelineEntity?

    @Query("SELECT * FROM lifelines WHERE state IN ('active', 'overdue') ORDER BY startedAt DESC LIMIT 1")
    fun observeActiveLifeline(): Flow<LifelineEntity?>

    @Query("SELECT * FROM lifelines WHERE id = :id")
    suspend fun lifelineById(id: Long): LifelineEntity?

    @Insert
    suspend fun linkContact(link: LifelineContactCrossRef)

    @Query(
        """
        SELECT c.* FROM contacts c
        JOIN lifeline_contacts lc ON lc.contactId = c.id
        WHERE lc.lifelineId = :lifelineId
        """
    )
    suspend fun contactsFor(lifelineId: Long): List<ContactEntity>

    @Insert
    suspend fun insertAlert(alert: AlertEntity): Long

    @Query("SELECT * FROM alerts WHERE delivered = 0 ORDER BY raisedAt")
    suspend fun undeliveredAlerts(): List<AlertEntity>

    @Query("UPDATE alerts SET delivered = 1 WHERE id = :id")
    suspend fun markDelivered(id: Long)

    @Query("SELECT * FROM alerts WHERE lifelineId = :lifelineId ORDER BY raisedAt DESC")
    fun alertsFor(lifelineId: Long): Flow<List<AlertEntity>>

    /**
     * One-shot read of the alarms already raised for a lifeline.
     *
     * The dead-man switch checks this before raising, so a worker that runs
     * every fifteen minutes does not send the same "no movement" message four
     * times an hour to someone already worried.
     */
    @Query("SELECT * FROM alerts WHERE lifelineId = :lifelineId ORDER BY raisedAt DESC")
    suspend fun alertsForSync(lifelineId: Long): List<AlertEntity>
}

@Dao
interface OfflineRegionDao {

    @Insert
    suspend fun insert(region: OfflineRegionEntity): Long

    @Update
    suspend fun update(region: OfflineRegionEntity)

    @Query("SELECT * FROM offline_regions ORDER BY createdAt DESC")
    fun all(): Flow<List<OfflineRegionEntity>>

    @Query("SELECT * FROM offline_regions WHERE id = :id")
    suspend fun byId(id: Long): OfflineRegionEntity?

    @Query("DELETE FROM offline_regions WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT COALESCE(SUM(bytes), 0) FROM offline_regions WHERE state = 'ready'")
    fun totalBytes(): Flow<Long>

    /**
     * Does a downloaded region actually cover this point?
     *
     * Asked before a walk starts, so the app can say "you have no offline map
     * for this trailhead" while there is still signal to fix it — which is the
     * only moment that warning is any use.
     */
    @Query(
        """
        SELECT COUNT(*) FROM offline_regions
        WHERE state = 'ready'
          AND :lat BETWEEN minLat AND maxLat
          AND :lon BETWEEN minLon AND maxLon
        """
    )
    suspend fun coverageAt(lat: Double, lon: Double): Int
}

@Dao
interface RouteDao {

    @Insert
    suspend fun insert(route: RouteEntity): Long

    @Update
    suspend fun update(route: RouteEntity)

    @Query("SELECT * FROM routes ORDER BY createdAt DESC")
    fun all(): Flow<List<RouteEntity>>

    @Query("SELECT * FROM routes WHERE id = :id")
    suspend fun byId(id: Long): RouteEntity?

    @Query("DELETE FROM routes WHERE id = :id")
    suspend fun delete(id: Long)
}
