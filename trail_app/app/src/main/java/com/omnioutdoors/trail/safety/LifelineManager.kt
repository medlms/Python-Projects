package com.omnioutdoors.trail.safety

import com.omnioutdoors.trail.data.db.AlertEntity
import com.omnioutdoors.trail.data.db.LifelineContactCrossRef
import com.omnioutdoors.trail.data.db.LifelineEntity
import com.omnioutdoors.trail.data.db.SafetyDao
import com.omnioutdoors.trail.geo.Elevation
import com.omnioutdoors.trail.geo.Geo
import java.security.SecureRandom
import kotlin.math.roundToLong

/**
 * Lifeline, and the dead-man switch.
 *
 * Live location sharing is table stakes — AllTrails has had it for years. The
 * part no major app in this category ships is the half that works when you
 * cannot: if you stop moving for [LifelineEntity.stillnessS], miss a check-in,
 * or are not back by your stated time, your contacts are told without you
 * pressing anything.
 *
 * That asymmetry is the whole design. Someone who has fallen, or is
 * hypothermic, is by definition not in a position to tap an SOS button, and
 * the incident reports that matter are exactly the ones where nobody raised
 * the alarm for hours. A panic button protects you from situations you can
 * still act in; this protects you from the ones you cannot.
 */
class LifelineManager(
    private val safety: SafetyDao,
    private val dispatcher: AlertDispatcher,
    private val now: () -> Long = System::currentTimeMillis,
) {

    /**
     * Movement below this between heartbeats counts as stillness.
     *
     * Generous on purpose: GPS drift alone will move you 15 m while you sit
     * eating lunch, and an alarm raised over a sandwich teaches people to turn
     * the feature off.
     */
    private val movementThresholdM = 60.0

    suspend fun start(
        contactIds: List<Long>,
        trackId: Long? = null,
        plannedLengthM: Double? = null,
        plannedGainM: Double? = null,
        dueAt: Long? = null,
        intervalS: Long = 3_600,
        stillnessS: Long = 2_700,
        note: String? = null,
    ): LifelineEntity {
        // Seed the expected-back time from Naismith if the caller did not give
        // one, with an hour of slack. A tight estimate produces false alarms,
        // and a false alarm is how a rescue service learns to discount you.
        val estimatedDue = dueAt ?: plannedLengthM?.let { length ->
            now() + (Elevation.naismithSeconds(length, plannedGainM ?: 0.0) * 1000).roundToLong() +
                3_600_000L
        }

        val lifeline = LifelineEntity(
            trackId = trackId,
            token = newToken(),
            startedAt = now(),
            dueAt = estimatedDue,
            intervalS = intervalS,
            stillnessS = stillnessS,
            lastSeenAt = now(),
            lastMovedAt = now(),
            state = "active",
            note = note,
        )
        val id = safety.insertLifeline(lifeline)
        contactIds.forEach { safety.linkContact(LifelineContactCrossRef(id, it)) }

        val stored = lifeline.copy(id = id)
        dispatcher.send(
            stored,
            safety.contactsFor(id),
            "Lifeline started. You will be told if they stop moving or are late back.",
        )
        return stored
    }

    /**
     * A heartbeat from the recorder.
     *
     * Movement is judged against the last position that actually moved, not
     * the last position seen — otherwise a slow drift of 20 m every ten
     * minutes reads as walking, and the switch never trips for someone lying
     * still fifty metres from where they fell.
     */
    suspend fun heartbeat(lat: Double, lon: Double) {
        val lifeline = safety.activeLifeline() ?: return
        val moved = lifeline.lastLat?.let { lastLat ->
            lifeline.lastLon?.let { lastLon ->
                Geo.haversine(lastLat, lastLon, lat, lon) >= movementThresholdM
            }
        } ?: true

        safety.updateLifeline(
            lifeline.copy(
                lastSeenAt = now(),
                lastLat = lat,
                lastLon = lon,
                lastMovedAt = if (moved) now() else lifeline.lastMovedAt,
                // Movement after an overdue alarm clears it back to active:
                // being late is not an emergency once you are visibly walking.
                state = if (moved && lifeline.state == "overdue") "active" else lifeline.state,
            )
        )
    }

    /**
     * The periodic check. Returns any alarm it raised.
     *
     * Deliberately pure of scheduling concerns so it can be driven by a worker
     * on the device, a test with a fake clock, or a server later.
     */
    suspend fun evaluate(): AlertEntity? {
        val lifeline = safety.activeLifeline() ?: return null
        val current = now()

        val stillFor = lifeline.lastMovedAt?.let { current - it } ?: 0L
        val silentFor = lifeline.lastSeenAt?.let { current - it } ?: 0L
        val overdueBy = lifeline.dueAt?.let { current - it } ?: Long.MIN_VALUE

        val kind = when {
            stillFor >= lifeline.stillnessS * 1_000 -> "stillness"
            overdueBy > 0 -> "overdue"
            // No heartbeat for twice the agreed interval means the phone is
            // off, broken or out of battery. That is worth telling someone
            // about; it is also the case a server-side lifeline cannot see.
            silentFor >= lifeline.intervalS * 2_000 -> "silence"
            else -> return null
        }

        // Do not re-raise the same alarm every time the worker runs.
        val existing = safety.alertsForSync(lifeline.id).firstOrNull { it.kind == kind }
        if (existing != null) return null

        val body = describe(kind, lifeline, stillFor, overdueBy)
        val alert = AlertEntity(lifelineId = lifeline.id, raisedAt = current, kind = kind, body = body)
        val alertId = safety.insertAlert(alert)

        safety.updateLifeline(
            lifeline.copy(state = if (kind == "overdue") "overdue" else "alarm")
        )
        val delivered = dispatcher.send(lifeline, safety.contactsFor(lifeline.id), body)
        if (delivered) safety.markDelivered(alertId)

        return alert.copy(id = alertId)
    }

    /** "I am fine" — resets the clock without ending the lifeline. */
    suspend fun checkIn() {
        val lifeline = safety.activeLifeline() ?: return
        safety.updateLifeline(
            lifeline.copy(lastSeenAt = now(), lastMovedAt = now(), state = "active")
        )
    }

    /** Deliberate SOS. Raised immediately and never deduplicated. */
    suspend fun raiseManual(message: String?): AlertEntity? {
        val lifeline = safety.activeLifeline() ?: return null
        val alert = AlertEntity(
            lifelineId = lifeline.id,
            raisedAt = now(),
            kind = "manual",
            body = message ?: "Help requested.",
        )
        val id = safety.insertAlert(alert)
        safety.updateLifeline(lifeline.copy(state = "alarm"))
        if (dispatcher.send(lifeline, safety.contactsFor(lifeline.id), alert.body!!)) {
            safety.markDelivered(id)
        }
        return alert.copy(id = id)
    }

    /**
     * Retry alarms that never got out.
     *
     * The dispatcher leaves a failed send in the database rather than
     * pretending it succeeded, because somebody is relying on that message
     * arriving. On a hillside the retry that works is usually the one twenty
     * minutes later on a ridge.
     */
    suspend fun redeliverPending() {
        for (alert in safety.undeliveredAlerts()) {
            val lifeline = safety.lifelineById(alert.lifelineId) ?: continue
            val contacts = safety.contactsFor(lifeline.id)
            if (dispatcher.send(lifeline, contacts, alert.body.orEmpty())) {
                safety.markDelivered(alert.id)
            }
        }
    }

    suspend fun close() {
        val lifeline = safety.activeLifeline() ?: return
        safety.updateLifeline(lifeline.copy(state = "closed"))
        dispatcher.send(lifeline, safety.contactsFor(lifeline.id), "Back safe. Lifeline closed.")
    }

    private fun describe(kind: String, lifeline: LifelineEntity, stillFor: Long, overdueBy: Long): String {
        val where = if (lifeline.lastLat != null && lifeline.lastLon != null) {
            " Last known position: %.5f, %.5f".format(lifeline.lastLat, lifeline.lastLon)
        } else {
            " No position has been received."
        }
        return when (kind) {
            "stillness" ->
                "No movement for ${stillFor / 60_000} minutes on a walk in progress.$where"
            "overdue" ->
                "Expected back ${overdueBy / 60_000} minutes ago and has not checked in.$where"
            else ->
                "No contact from the phone for a while — it may be off or out of battery.$where"
        }
    }

    private fun newToken(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
