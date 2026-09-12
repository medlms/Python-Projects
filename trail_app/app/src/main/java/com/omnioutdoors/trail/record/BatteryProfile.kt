package com.omnioutdoors.trail.record

/**
 * The battery dial, made explicit.
 *
 * Battery drain is the loudest complaint against every incumbent in this
 * category, and it is not a mystery: a 1 Hz GPS fix with the screen waking for
 * each one will flatten a phone in five hours. The fix is not a cleverer
 * algorithm, it is letting the user choose the trade and then honouring it.
 *
 * [displayIntervalS] is deliberately separate from [fixIntervalS]: the map can
 * redraw far less often than the recorder samples, and decoupling the two is
 * most of the saving with none of the lost detail.
 */
enum class BatteryProfile(
    val label: String,
    val fixIntervalS: Int,
    val displayIntervalS: Int,
    val minDisplacementM: Float,
    val description: String,
) {
    /** Switchbacks and scrambles, where 30 m of displacement is a whole zigzag. */
    DETAILED(
        label = "Detailed",
        fixIntervalS = 2,
        displayIntervalS = 2,
        minDisplacementM = 0f,
        description = "A fix every 2 seconds. Best track quality, heaviest on battery — " +
            "roughly 5–7 hours of recording.",
    ),

    /** The default: indistinguishable from DETAILED on any normal trail. */
    BALANCED(
        label = "Balanced",
        fixIntervalS = 5,
        displayIntervalS = 5,
        minDisplacementM = 5f,
        description = "A fix every 5 seconds, skipping fixes you have not moved for. " +
            "Roughly 12–16 hours.",
    ),

    /** Multi-day walks, where the track is a record rather than a live guide. */
    SAVER(
        label = "Battery saver",
        fixIntervalS = 20,
        displayIntervalS = 15,
        minDisplacementM = 15f,
        description = "A fix every 20 seconds. Corners get rounded off, but the phone " +
            "lasts 30+ hours.",
    ),

    /**
     * For a phone that has to survive until the walk out.
     *
     * Off-route alerts still fire at this rate; that is the one thing worth
     * spending power on when there is little left.
     */
    EXPEDITION(
        label = "Expedition",
        fixIntervalS = 60,
        displayIntervalS = 30,
        minDisplacementM = 30f,
        description = "A fix a minute. Breadcrumbs only, but days of endurance. " +
            "Wrong-turn alerts still work.",
    );

    companion object {
        val DEFAULT = BALANCED

        fun forInterval(seconds: Int): BatteryProfile =
            entries.minBy { kotlin.math.abs(it.fixIntervalS - seconds) }
    }
}
