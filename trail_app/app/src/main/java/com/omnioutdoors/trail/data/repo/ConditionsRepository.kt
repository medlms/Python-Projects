package com.omnioutdoors.trail.data.repo

import com.omnioutdoors.trail.data.db.ConditionDao
import com.omnioutdoors.trail.data.db.ConditionEntity
import com.omnioutdoors.trail.data.model.ConditionFreshness
import com.omnioutdoors.trail.data.model.ConditionSummary
import com.omnioutdoors.trail.geo.Geo
import com.omnioutdoors.trail.geo.GeoPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Trail conditions, aged honestly.
 *
 * The interesting method here is [report]: it takes the reporter's own recent
 * track and checks whether they were actually on the trail, marking the report
 * verified if so. That single check is the cheapest available defence against
 * the failure mode that makes crowdsourced conditions untrustworthy — the
 * confident report from someone who was never there, or who is describing a
 * different path with the same name.
 */
class ConditionsRepository(private val conditions: ConditionDao) {

    /** How close counts as "you were there". Generous: trails move, GPS drifts. */
    private val onTrailToleranceM = 120.0

    fun forTrail(trailId: String): Flow<List<ConditionEntity>> = conditions.forTrail(trailId)

    /**
     * The one line at the top of a trail page, or null when nothing recent
     * enough survives. Saying "no recent reports" is honest; inventing
     * "Clear" from a comment last March is how apps lose trust.
     */
    fun summary(trailId: String): Flow<ConditionSummary?> =
        conditions.forTrail(trailId).map { ConditionFreshness.summarise(it) }

    suspend fun report(
        trailId: String,
        status: String,
        body: String?,
        observedAt: Long,
        author: String? = null,
        at: GeoPoint? = null,
        trailPath: List<GeoPoint> = emptyList(),
        walkerTrack: List<GeoPoint> = emptyList(),
    ): Long {
        val verified = at != null && wasThere(at, trailPath, walkerTrack, observedAt)
        return conditions.insert(
            ConditionEntity(
                trailId = trailId,
                observedAt = observedAt,
                reportedAt = System.currentTimeMillis(),
                author = author,
                status = status,
                body = body,
                gpsVerified = verified,
                lat = at?.lat,
                lon = at?.lon,
            )
        )
    }

    /**
     * Did this person stand where they say they did?
     *
     * Two conditions, both required: the report's position is on the trail,
     * and the reporter's own recorded track passed nearby around the stated
     * time. Either alone is easy to fake by accident — dropping a pin on a map
     * at home satisfies the first, and walking a parallel road satisfies
     * neither strictly enough to matter.
     */
    private fun wasThere(
        at: GeoPoint,
        trailPath: List<GeoPoint>,
        walkerTrack: List<GeoPoint>,
        observedAt: Long,
    ): Boolean {
        if (trailPath.size < 2 || walkerTrack.isEmpty()) return false

        val onTrail = com.omnioutdoors.trail.geo.Routing
            .nearestOnPath(at.lat, at.lon, trailPath)
            ?.distanceM ?: return false
        if (onTrail > onTrailToleranceM) return false

        // Within three hours either side: people write the report up at the
        // next stile, not at the exact fence post.
        val window = 3 * 60 * 60 * 1000L
        return walkerTrack.any { fix ->
            val time = fix.timeMs ?: return@any false
            kotlin.math.abs(time - observedAt) <= window &&
                Geo.haversine(fix.lat, fix.lon, at.lat, at.lon) <= onTrailToleranceM
        }
    }

    /**
     * The prompt that keeps the data fresh.
     *
     * Asked at the end of a walk, when GPS has just confirmed you were on the
     * trail and the memory is minutes old. Every incumbent instead waits for
     * people to volunteer a report days later from home, which is precisely
     * why their condition data is stale and unverifiable.
     */
    suspend fun shouldPromptAfterWalk(trailId: String, walkEndedAt: Long): Boolean {
        val recent = conditions.bestRecent(trailId, walkEndedAt - 24 * 60 * 60 * 1000L)
        // Do not nag when somebody already reported today.
        return recent == null || !recent.gpsVerified
    }
}
