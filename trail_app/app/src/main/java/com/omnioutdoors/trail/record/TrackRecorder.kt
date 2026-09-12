package com.omnioutdoors.trail.record

import com.omnioutdoors.trail.data.db.TrackDao
import com.omnioutdoors.trail.data.db.TrackEntity
import com.omnioutdoors.trail.data.db.TrackPointDao
import com.omnioutdoors.trail.data.db.TrackPointEntity
import com.omnioutdoors.trail.geo.GeoPoint
import com.omnioutdoors.trail.geo.Routing
import com.omnioutdoors.trail.geo.TrackStats
import com.omnioutdoors.trail.geo.TrackSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The recording itself: what a fix does to the walk in progress.
 *
 * Kept free of Android types so the whole of it is testable on the JVM. The
 * service owns the lifecycle, the notification and the permission; this owns
 * the arithmetic and the durability.
 *
 * Fixes are buffered and flushed in batches. A transaction per fix means a
 * disk write every few seconds for six hours, which costs battery and flash
 * wear for no benefit — the buffer is small enough that a crash loses seconds,
 * not a walk.
 */
class TrackRecorder(
    private val tracks: TrackDao,
    private val points: TrackPointDao,
    private val now: () -> Long = System::currentTimeMillis,
) {

    /** Flush whenever either bound is hit, whichever comes first. */
    private val flushEveryPoints = 10
    private val flushEveryMs = 30_000L

    private val buffer = ArrayList<TrackPointEntity>()
    private val mutex = Mutex()

    private var trackId: Long = 0
    private var nextSeq: Int = 0
    private var lastFlushAt: Long = 0
    private var lastAccepted: GeoPoint? = null

    private val accepted = ArrayList<GeoPoint>()
    private var offRouteDetector: Routing.OffRouteDetector? = null

    private val _state = MutableStateFlow(RecordingState())
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    /**
     * Begin, or rejoin a walk already in progress.
     *
     * Rejoining is the important half: a service restarted by the system after
     * a low-memory kill must continue the same track, not open a second one
     * that splits the day in two.
     */
    suspend fun startOrResume(
        profile: BatteryProfile,
        trailId: String? = null,
        routeId: Long? = null,
        routePath: List<GeoPoint> = emptyList(),
        name: String? = null,
    ): Long = mutex.withLock {
        val existing = tracks.active()
        if (existing != null) {
            trackId = existing.id
            nextSeq = points.lastSeq(trackId) + 1
            accepted.clear()
            accepted.addAll(
                points.forTrack(trackId).map {
                    GeoPoint(it.lat, it.lon, it.ele, it.atMs, it.accuracyM)
                }
            )
            if (existing.state == "paused") {
                tracks.update(existing.copy(state = "recording"))
            }
        } else {
            trackId = tracks.insert(
                TrackEntity(
                    startedAt = now(),
                    name = name,
                    trailId = trailId,
                    routeId = routeId,
                    state = "recording",
                    sampleIntervalS = profile.fixIntervalS,
                )
            )
            nextSeq = 0
            accepted.clear()
        }

        offRouteDetector = routePath.takeIf { it.size >= 2 }?.let { Routing.OffRouteDetector(it) }
        lastFlushAt = now()
        _state.value = _state.value.copy(
            trackId = trackId,
            recording = true,
            paused = false,
            profile = profile,
        )
        trackId
    }

    /**
     * Accept a fix.
     *
     * Returns the off-route verdict so the service can decide whether to make
     * a noise, since only the service knows whether the user asked for one.
     */
    suspend fun onFix(fix: GeoPoint): FixOutcome = mutex.withLock {
        if (!_state.value.recording || _state.value.paused) {
            return@withLock FixOutcome(accepted = false)
        }

        // A fix that has not moved beyond its own error is not new
        // information, and recording it inflates distance by a slow drift.
        val previous = lastAccepted
        if (previous != null) {
            val moved = com.omnioutdoors.trail.geo.Geo.distance(previous, fix)
            val noiseFloor = (fix.accuracyM ?: 0f).toDouble() * 0.5
            if (moved < noiseFloor) return@withLock FixOutcome(accepted = false)
        }

        buffer.add(
            TrackPointEntity(
                trackId = trackId,
                seq = nextSeq++,
                atMs = fix.timeMs ?: now(),
                lat = fix.lat,
                lon = fix.lon,
                ele = fix.ele,
                accuracyM = fix.accuracyM,
            )
        )
        accepted.add(fix)
        lastAccepted = fix

        val summary = TrackStats.of(accepted)
        val routeFix = offRouteDetector?.update(fix.lat, fix.lon)

        _state.value = _state.value.copy(
            lastFix = fix,
            summary = summary,
            offRouteM = routeFix?.distanceM,
            offRoute = routeFix?.alerting ?: false,
            remainingM = routeFix?.remainingM,
        )

        val shouldFlush = buffer.size >= flushEveryPoints || now() - lastFlushAt >= flushEveryMs
        if (shouldFlush) flushLocked(summary)

        FixOutcome(
            accepted = true,
            newlyOffRoute = routeFix?.newlyOffRoute ?: false,
            bearingToRoute = routeFix?.bearingToRoute,
            distanceOffM = routeFix?.distanceM,
        )
    }

    suspend fun pause() = mutex.withLock {
        val track = tracks.byId(trackId) ?: return@withLock
        flushLocked(TrackStats.of(accepted))
        tracks.update(track.copy(state = "paused"))
        _state.value = _state.value.copy(paused = true)
    }

    suspend fun resume() = mutex.withLock {
        val track = tracks.byId(trackId) ?: return@withLock
        tracks.update(track.copy(state = "recording"))
        _state.value = _state.value.copy(paused = false)
    }

    /**
     * Finish and persist.
     *
     * Deliberately has no "discard" sibling: the destructive action lives in
     * the history screen behind a confirmation, not next to the stop button.
     * Putting Save and Clear side by side is how incumbents lose people's
     * walks, and an accidental tap here cannot be undone.
     */
    suspend fun stop(): TrackSummary = mutex.withLock {
        val summary = TrackStats.of(accepted)
        flushLocked(summary)
        tracks.byId(trackId)?.let { track ->
            tracks.update(
                track.copy(
                    state = "done",
                    endedAt = now(),
                    lengthM = summary.lengthM,
                    gainM = summary.gainM,
                    lossM = summary.lossM,
                    movingS = summary.movingS,
                    elapsedS = summary.elapsedS,
                )
            )
        }
        _state.value = RecordingState()
        accepted.clear()
        lastAccepted = null
        offRouteDetector = null
        summary
    }

    /** Caller must already hold [mutex]. */
    private suspend fun flushLocked(summary: TrackSummary) {
        if (buffer.isNotEmpty()) {
            points.insertAll(buffer.toList())
            buffer.clear()
        }
        lastFlushAt = now()
        tracks.byId(trackId)?.let { track ->
            tracks.update(
                track.copy(
                    lengthM = summary.lengthM,
                    gainM = summary.gainM,
                    lossM = summary.lossM,
                    movingS = summary.movingS,
                    elapsedS = summary.elapsedS,
                )
            )
        }
    }
}

data class RecordingState(
    val trackId: Long = 0,
    val recording: Boolean = false,
    val paused: Boolean = false,
    val profile: BatteryProfile = BatteryProfile.DEFAULT,
    val lastFix: GeoPoint? = null,
    val summary: TrackSummary = TrackSummary(),
    val offRoute: Boolean = false,
    val offRouteM: Double? = null,
    val remainingM: Double? = null,
)

data class FixOutcome(
    val accepted: Boolean,
    val newlyOffRoute: Boolean = false,
    val bearingToRoute: Double? = null,
    val distanceOffM: Double? = null,
)
