package com.omnioutdoors.trail.data

import com.google.common.truth.Truth.assertThat
import com.omnioutdoors.trail.data.db.ConditionEntity
import com.omnioutdoors.trail.data.model.ConditionFreshness
import com.omnioutdoors.trail.data.model.Freshness
import org.junit.Test

/**
 * The rules here are the answer to the biggest trust problem in this category:
 * conditions presented as current when they are months old.
 */
class ConditionFreshnessTest {

    private val now = 1_700_000_000_000L
    private val hour = 3_600_000L
    private val day = 24 * hour

    private fun condition(
        status: String,
        ageDays: Double,
        verified: Boolean = false,
        id: Long = 0,
    ) = ConditionEntity(
        id = id,
        trailId = "t1",
        observedAt = now - (ageDays * day).toLong(),
        reportedAt = now,
        status = status,
        body = null,
        gpsVerified = verified,
    )

    @Test
    fun `a fresh report is current`() {
        assertThat(ConditionFreshness.classify(condition("clear", 0.5), now))
            .isEqualTo(Freshness.CURRENT)
    }

    @Test
    fun `an old clear report is not treated as current`() {
        // "It was fine" ages fastest: it is the claim most likely overtaken by
        // a storm nobody has reported.
        val classification = ConditionFreshness.classify(condition("clear", 40.0), now)
        assertThat(classification).isAnyOf(Freshness.STALE, Freshness.HISTORIC)
    }

    @Test
    fun `blowdown stays relevant far longer than mud`() {
        val trees = ConditionFreshness.weight(condition("blowdown", 20.0), now)
        val mud = ConditionFreshness.weight(condition("mud", 20.0), now)

        // Trees across a path stay there for months; mud dries in days.
        assertThat(trees).isGreaterThan(mud * 5)
    }

    @Test
    fun `weight decays as a report ages`() {
        val fresh = ConditionFreshness.weight(condition("snow", 1.0), now)
        val older = ConditionFreshness.weight(condition("snow", 20.0), now)

        assertThat(older).isLessThan(fresh)
    }

    @Test
    fun `a gps-verified report outweighs an unverified one of the same age`() {
        val verified = ConditionFreshness.weight(condition("mud", 2.0, verified = true), now)
        val hearsay = ConditionFreshness.weight(condition("mud", 2.0, verified = false), now)

        assertThat(verified).isGreaterThan(hearsay)
    }

    @Test
    fun `nothing recent enough produces no summary at all`() {
        // Honest silence beats a confident status derived from last spring.
        val ancient = listOf(condition("clear", 400.0), condition("mud", 380.0))
        assertThat(ConditionFreshness.summarise(ancient, now)).isNull()
    }

    @Test
    fun `an empty list produces no summary`() {
        assertThat(ConditionFreshness.summarise(emptyList(), now)).isNull()
    }

    @Test
    fun `agreeing reports outweigh a single dissenter`() {
        val reports = listOf(
            condition("mud", 1.0, id = 1),
            condition("mud", 1.2, id = 2),
            condition("mud", 1.5, id = 3),
            condition("clear", 1.1, id = 4),
        )
        val summary = ConditionFreshness.summarise(reports, now)!!

        assertThat(summary.status).isEqualTo("mud")
        assertThat(summary.reportCount).isEqualTo(4)
    }

    @Test
    fun `disagreement lowers confidence`() {
        val split = listOf(
            condition("mud", 1.0, id = 1),
            condition("clear", 1.0, id = 2),
        )
        val summary = ConditionFreshness.summarise(split, now)!!

        assertThat(summary.confidence).isLessThan(0.75)
    }

    @Test
    fun `a closure is marked authoritative`() {
        val summary = ConditionFreshness.summarise(listOf(condition("closed", 3.0)), now)!!

        assertThat(summary.status).isEqualTo("closed")
        assertThat(summary.authoritative).isTrue()
    }

    @Test
    fun `a report from the future is not given negative age`() {
        // Clock skew between devices is real and must not invert the decay.
        val skewed = condition("mud", -1.0)
        assertThat(ConditionFreshness.weight(skewed, now)).isAtMost(1.6)
        assertThat(ConditionFreshness.weight(skewed, now)).isGreaterThan(0.0)
    }
}
