package com.omnioutdoors.trail.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * The catalogue trail: what you search, filter and read before you go.
 *
 * Geometry is stored as an encoded polyline rather than a point table. A
 * region's worth of trails is tens of millions of vertices, and the search
 * screen only ever needs the line to draw it — paying a join per trail to
 * render a results list is what makes a list scroll badly.
 */
@Entity(
    tableName = "trails",
    indices = [Index("region"), Index("lengthM", "gainM"), Index("lat", "lon")],
)
data class TrailEntity(
    @PrimaryKey val id: String,
    val name: String,
    val region: String? = null,
    val summary: String? = null,
    val body: String? = null,
    /** loop | out_and_back | point_to_point */
    val shape: String? = null,
    /** easy | moderate | hard | expert */
    val difficulty: String? = null,
    val lengthM: Double = 0.0,
    val gainM: Double = 0.0,
    val lossM: Double = 0.0,
    val highM: Double? = null,
    val lowM: Double? = null,
    /** Trailhead, used for the nearby query and the drive-to link. */
    val lat: Double? = null,
    val lon: Double? = null,
    val parking: String? = null,
    /** Null or blank means no permit needed — the filter relies on that. */
    val permit: String? = null,
    val dogsAllowed: Boolean = false,
    val kidFriendly: Boolean = false,
    val hasWaterFeature: Boolean = false,
    /** 0–3: drop-offs, scrambling and anything you would not descend in the wet. */
    val exposure: Int = 0,
    val encodedPath: String? = null,
    val favourite: Boolean = false,
    val completedAt: Long? = null,
)

@Entity(tableName = "routes")
data class RouteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val name: String,
    val trailId: String? = null,
    /** snap | direct — whether the builder pulled each pin onto a trail. */
    val mode: String = "snap",
    val lengthM: Double = 0.0,
    val gainM: Double = 0.0,
    val lossM: Double = 0.0,
    val encodedPath: String,
    val notes: String? = null,
)

/**
 * A route is something you planned; a track is something you walked.
 *
 * [sampleIntervalS] is stored per track rather than globally because it is the
 * battery dial, and the right value for a two-hour loop is the wrong one for a
 * three-day traverse.
 */
@Entity(
    tableName = "tracks",
    indices = [Index("state", "startedAt")],
)
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val endedAt: Long? = null,
    val name: String? = null,
    val routeId: Long? = null,
    val trailId: String? = null,
    /** recording | paused | done */
    val state: String = "recording",
    val sampleIntervalS: Int = 5,
    val lengthM: Double = 0.0,
    val gainM: Double = 0.0,
    val lossM: Double = 0.0,
    val movingS: Double = 0.0,
    val elapsedS: Double = 0.0,
    val notes: String? = null,
)

/**
 * Fixes are kept raw, one row each, and never overwritten.
 *
 * Statistics are derived rather than stored destructively, so improving the
 * elevation filter later re-scores every walk already recorded instead of
 * leaving a permanent bad number on them.
 */
@Entity(
    tableName = "track_points",
    primaryKeys = ["trackId", "seq"],
    foreignKeys = [
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class TrackPointEntity(
    val trackId: Long,
    val seq: Int,
    val atMs: Long,
    val lat: Double,
    val lon: Double,
    val ele: Double? = null,
    val accuracyM: Float? = null,
    /** Barometric pressure where the device has it — steadier than GPS altitude. */
    val pressureHpa: Float? = null,
)

/**
 * [app] is what makes this a suite rather than four apps in a trench coat: a
 * put-in dropped in the paddle sub-app and a spring dropped here are the same
 * pin on the same map.
 */
@Entity(
    tableName = "waypoints",
    indices = [Index("category"), Index("trailId"), Index("lat", "lon")],
)
data class WaypointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val app: String = "trail",
    /** water | camp | privy | summit | trailhead | hazard | junction | view | marker */
    val category: String,
    val name: String,
    val lat: Double,
    val lon: Double,
    val ele: Double? = null,
    val note: String? = null,
    val photoUri: String? = null,
    val trailId: String? = null,
    val trackId: Long? = null,
)

/**
 * Trail conditions, stamped with when they were *observed*.
 *
 * The separation of [observedAt] from [reportedAt] is the whole point. A
 * report typed up at home three days later is not current, and presenting it
 * as though it were is the single loudest complaint against every incumbent in
 * this category. [gpsVerified] records whether the reporter's own GPS put them
 * on the trail at the time, which is the only cheap defence against confident
 * nonsense.
 */
@Entity(
    tableName = "conditions",
    indices = [Index("trailId", "observedAt")],
)
data class ConditionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trailId: String,
    val observedAt: Long,
    val reportedAt: Long,
    val author: String? = null,
    /** clear | mud | snow | ice | blowdown | flooded | closed | bugs */
    val status: String,
    val body: String? = null,
    val gpsVerified: Boolean = false,
    val lat: Double? = null,
    val lon: Double? = null,
)

@Entity(tableName = "contacts")
data class ContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** sms | email | webhook */
    val method: String,
    val address: String,
)

/**
 * Lifeline: live position shared with chosen contacts for the duration of a
 * walk, plus the dead-man switch.
 *
 * The switch is the part no major app in this category ships, and it is the
 * feature that actually saves solo hikers: if you stop moving for
 * [stillnessS], or fail to check in within [intervalS], or are not back by
 * [dueAt], your contacts are told without you doing anything. Someone who has
 * fallen is, by definition, not in a position to press a button.
 */
@Entity(tableName = "lifelines")
data class LifelineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackId: Long? = null,
    val token: String,
    val startedAt: Long,
    /** Expected back by — seeded from Naismith on the planned route. */
    val dueAt: Long? = null,
    val intervalS: Long = 3_600,
    val stillnessS: Long = 2_700,
    val lastSeenAt: Long? = null,
    val lastLat: Double? = null,
    val lastLon: Double? = null,
    val lastMovedAt: Long? = null,
    /** active | overdue | alarm | closed */
    val state: String = "active",
    val note: String? = null,
)

@Entity(tableName = "lifeline_contacts", primaryKeys = ["lifelineId", "contactId"])
data class LifelineContactCrossRef(
    val lifelineId: Long,
    val contactId: Long,
)

@Entity(tableName = "alerts", indices = [Index("lifelineId")])
data class AlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lifelineId: Long,
    val raisedAt: Long,
    /** overdue | stillness | manual | closed | battery */
    val kind: String,
    val body: String? = null,
    val delivered: Boolean = false,
)

/**
 * A downloaded map region.
 *
 * Kept as metadata beside MapLibre's own offline store so the manage screen can
 * show what a region covers, what it cost and whether it is stale, which the
 * SDK's own bookkeeping does not give you in a form worth showing a user.
 */
@Entity(tableName = "offline_regions")
data class OfflineRegionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** MapLibre's own region id, so the two stores can be reconciled. */
    val nativeId: Long? = null,
    val createdAt: Long,
    val name: String,
    val styleUrl: String,
    val minLat: Double,
    val minLon: Double,
    val maxLat: Double,
    val maxLon: Double,
    val minZoom: Int,
    val maxZoom: Int,
    val tileCount: Long = 0,
    val bytes: Long = 0,
    /** pending | downloading | ready | failed | paused */
    val state: String = "pending",
    /** Set when built as a sleeve around a route rather than a drawn box. */
    val routeId: Long? = null,
)
