package com.simbuild.lumora.core.clock

import java.time.Instant

/**
 * A small, slow position drift for a clock that stays on screen for hours.
 *
 * Moving the whole clock a few pixels every few minutes spreads the lit pixels over a slightly
 * larger area. This is a mitigation only: it does not prevent AMOLED burn-in, and it cannot
 * help with elements that never change colour. It has no state and no timer of its own; it is
 * a pure function of the current time, so a restart or a time-zone change cannot break it.
 */
object BurnInShift {
    /** The clock holds one position for this long before stepping to the next one. */
    const val STEP_MINUTES = 3L

    /** Default drift limit as a fraction of the available width / height (about 2%). */
    const val DEFAULT_MAX_FRACTION = 0.02f

    /** Upper bound accepted for the drift limit; larger values are clamped. */
    const val MAX_ALLOWED_FRACTION = 0.1f

    /** Shift as a fraction of the available width ([x]) and height ([y]); each is within ±max. */
    data class Offset(val x: Float, val y: Float) {
        companion object {
            val NONE = Offset(0f, 0f)
        }
    }

    // Centre first, then a ring around it. Neighbouring steps are always one cell apart, so the
    // clock never jumps across the screen.
    private val RING: List<Pair<Int, Int>> = listOf(
        0 to 0, 1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1, 0 to -1, 1 to -1,
    )

    /** How long one full pass through every position takes, in minutes. */
    val cycleMinutes: Long get() = RING.size * STEP_MINUTES

    /**
     * The shift to apply at [instant]. Returns [Offset.NONE] when [maxFraction] is not a positive,
     * finite number, so a bad setting can never move the clock off-screen.
     */
    fun offset(instant: Instant, maxFraction: Float = DEFAULT_MAX_FRACTION): Offset {
        if (!maxFraction.isFinite() || maxFraction <= 0f) return Offset.NONE
        val limit = maxFraction.coerceAtMost(MAX_ALLOWED_FRACTION)
        val minute = Math.floorDiv(instant.epochSecond, 60L)
        val step = Math.floorDiv(minute, STEP_MINUTES)
        val cell = RING[Math.floorMod(step, RING.size.toLong()).toInt()]
        return Offset(cell.first * limit, cell.second * limit)
    }

    /** Milliseconds until [offset] can next change; always in 1..[STEP_MINUTES] * 60_000. */
    fun millisUntilNextShift(instant: Instant): Long {
        val stepMillis = STEP_MINUTES * 60_000L
        val intoStep = Math.floorMod(instant.toEpochMilli(), stepMillis)
        return stepMillis - intoStep
    }
}
