package com.omnioutdoors.trail.data.model

import com.omnioutdoors.trail.data.db.ConditionEntity
import kotlin.math.exp

/**
 * How much a trail condition report is still worth.
 *
 * This is the weak point of every incumbent in the category: crowdsourced
 * conditions presented as current when they are six weeks old. The fix is not
 * more reports, it is being honest about age — a decayed report shown as
 * decayed is useful, and the same report shown as fact is worse than nothing,
 * because people plan around it.
 *
 * Decay is exponential with a half-life that depends on what was reported.
 * "Blowdown" is true until somebody clears it; "mud" is true until it dries.
 * Treating them with one timeout is what produces both stale warnings and
 * missed ones.
 */
object ConditionFreshness {

    /** Half-life in hours, by what the report was about. */
    private val HALF_LIFE_HOURS = mapOf(
        // Trees across the path stay there for months.
        "blowdown" to 24 * 60.0,
        // A closure is authoritative until lifted, and dangerous to under-weight.
        "closed" to 24 * 45.0,
        // Snowpack changes over weeks, faster in spring.
        "snow" to 24 * 10.0,
        "ice" to 24 * 7.0,
        // Water levels and mud turn over in days.
        "flooded" to 24 * 3.0,
        "mud" to 24 * 4.0,
        // Bugs are a season, but an intense hatch is a fortnight.
        "bugs" to 24 * 14.0,
        // "It was fine" ages fastest of all: it is the claim most likely to
        // have been overtaken by a storm nobody has reported yet.
        "clear" to 24 * 5.0,
    )

    private const val DEFAULT_HALF_LIFE_HOURS = 24 * 7.0

    /**
     * A GPS-verified report is worth appreciably more than an unverified one.
     *
     * Not infinitely more — people do report accurately from memory — but
     * enough that one confident stranger does not outweigh somebody who was
     * demonstrably standing there.
     */
    private const val VERIFIED_WEIGHT = 1.6

    fun weight(condition: ConditionEntity, now: Long = System.currentTimeMillis()): Double {
        val ageHours = ((now - condition.observedAt).coerceAtLeast(0L)) / 3_600_000.0
        val halfLife = HALF_LIFE_HOURS[condition.status] ?: DEFAULT_HALF_LIFE_HOURS
        val decay = exp(-ln2 * ageHours / halfLife)
        return decay * if (condition.gpsVerified) VERIFIED_WEIGHT else 1.0
    }

    fun classify(condition: ConditionEntity, now: Long = System.currentTimeMillis()): Freshness {
        val ageHours = ((now - condition.observedAt).coerceAtLeast(0L)) / 3_600_000.0
        val halfLife = HALF_LIFE_HOURS[condition.status] ?: DEFAULT_HALF_LIFE_HOURS
        return when {
            ageHours <= halfLife * 0.25 -> Freshness.CURRENT
            ageHours <= halfLife -> Freshness.AGEING
            ageHours <= halfLife * 3 -> Freshness.STALE
            else -> Freshness.HISTORIC
        }
    }

    /**
     * The single line shown at the top of a trail page.
     *
     * Returns null rather than inventing a summary when nothing recent enough
     * survives. "No recent reports" is an honest and useful thing to say; a
     * confident "Clear" derived from one comment last March is not.
     */
    fun summarise(
        conditions: List<ConditionEntity>,
        now: Long = System.currentTimeMillis(),
    ): ConditionSummary? {
        if (conditions.isEmpty()) return null

        val scored = conditions
            .map { it to weight(it, now) }
            .filter { (_, weight) -> weight >= MINIMUM_USEFUL_WEIGHT }
        if (scored.isEmpty()) return null

        // Sum by status rather than taking the single heaviest report, so three
        // agreeing hikers outweigh one dissenting one of similar age.
        val byStatus = scored.groupBy { (condition, _) -> condition.status }
            .mapValues { (_, entries) -> entries.sumOf { it.second } }

        val (status, confidence) = byStatus.maxBy { it.value }
        val leading = scored
            .filter { (condition, _) -> condition.status == status }
            .maxBy { it.second }.first

        return ConditionSummary(
            status = status,
            observedAt = leading.observedAt,
            freshness = classify(leading, now),
            confidence = (confidence / scored.sumOf { it.second }).coerceIn(0.0, 1.0),
            reportCount = scored.size,
            gpsVerified = leading.gpsVerified,
            body = leading.body,
            // A closure outranks everything regardless of weight: the cost of
            // under-reporting one is a wasted drive at best.
            authoritative = status == "closed",
        )
    }

    /** Below this a report is too old to show as anything but history. */
    private const val MINIMUM_USEFUL_WEIGHT = 0.08

    private val ln2 = kotlin.math.ln(2.0)
}

enum class Freshness(val label: String) {
    CURRENT("Current"),
    AGEING("Ageing"),
    STALE("Stale"),
    HISTORIC("Historic"),
}

data class ConditionSummary(
    val status: String,
    val observedAt: Long,
    val freshness: Freshness,
    /** 0–1: how much the surviving reports agree with each other. */
    val confidence: Double,
    val reportCount: Int,
    val gpsVerified: Boolean,
    val body: String?,
    val authoritative: Boolean,
)
