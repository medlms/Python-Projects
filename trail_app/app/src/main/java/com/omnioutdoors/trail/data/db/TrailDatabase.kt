package com.omnioutdoors.trail.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TrailEntity::class,
        TrailFts::class,
        RouteEntity::class,
        TrackEntity::class,
        TrackPointEntity::class,
        WaypointEntity::class,
        ConditionEntity::class,
        ContactEntity::class,
        LifelineEntity::class,
        LifelineContactCrossRef::class,
        AlertEntity::class,
        OfflineRegionEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class TrailDatabase : RoomDatabase() {

    abstract fun trails(): TrailDao
    abstract fun routes(): RouteDao
    abstract fun tracks(): TrackDao
    abstract fun trackPoints(): TrackPointDao
    abstract fun waypoints(): WaypointDao
    abstract fun conditions(): ConditionDao
    abstract fun safety(): SafetyDao
    abstract fun offlineRegions(): OfflineRegionDao

    companion object {
        @Volatile
        private var instance: TrailDatabase? = null

        fun get(context: Context): TrailDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context.applicationContext).also { instance = it }
            }

        private fun build(context: Context): TrailDatabase =
            Room.databaseBuilder(context, TrailDatabase::class.java, "trail.db")
                // WAL keeps the recorder's batched writes from blocking the map
                // reading the same file while you walk.
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                // No destructive fallback. This database holds walks that
                // cannot be re-recorded; a failed migration must be a loud bug
                // report, never a silently wiped history.
                .build()
    }
}
