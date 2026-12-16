package com.simbuild.lumora.core.clock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.math.abs

class BurnInShiftTest {
    private val eps = 1e-6f

    // 1_800_000_000 s is an exact multiple of the 180 s step, so it sits on a step boundary.
    private val boundary: Instant = Instant.ofEpochSecond(1_800_000_000L)
    private val stepSeconds = BurnInShift.STEP_MINUTES * 60L

    @Test
    fun holdsOnePositionForTheWholeStep() {
        val start = BurnInShift.offset(boundary)
        assertEquals(start, BurnInShift.offset(boundary.plusSeconds(stepSeconds / 2)))
        assertEquals(start, BurnInShift.offset(boundary.plusSeconds(stepSeconds).minusMillis(1)))
    }

    @Test
    fun movesWhenTheStepEnds() {
        assertNotEquals(BurnInShift.offset(boundary), BurnInShift.offset(boundary.plusSeconds(stepSeconds)))
    }

    @Test
    fun neverLeavesTheDriftLimit() {
        val max = 0.03f
        for (minute in 0L..10_000L) {
            val o = BurnInShift.offset(boundary.plusSeconds(minute * 60L), max)
            assertTrue("x=${o.x}", abs(o.x) <= max + eps)
            assertTrue("y=${o.y}", abs(o.y) <= max + eps)
        }
    }

    @Test
    fun consecutiveStepsMoveByAtMostOneCell() {
        val max = 0.02f
        var previous = BurnInShift.offset(boundary, max)
        for (step in 1..200) {
            val current = BurnInShift.offset(boundary.plusSeconds(step * stepSeconds), max)
            assertTrue("step $step dx", abs(current.x - previous.x) <= max + eps)
            assertTrue("step $step dy", abs(current.y - previous.y) <= max + eps)
            assertNotEquals("step $step did not move", previous, current)
            previous = current
        }
    }

    @Test
    fun visitsEveryPositionAndRepeatsAfterOneCycle() {
        val seen = HashSet<BurnInShift.Offset>()
        for (step in 0 until 9) seen += BurnInShift.offset(boundary.plusSeconds(step * stepSeconds))
        assertEquals(9, seen.size)
        assertEquals(27L, BurnInShift.cycleMinutes)
        assertEquals(
            BurnInShift.offset(boundary),
            BurnInShift.offset(boundary.plusSeconds(BurnInShift.cycleMinutes * 60L)),
        )
    }

    @Test
    fun invalidLimitMeansNoShift() {
        listOf(0f, -0.5f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY).forEach {
            assertEquals("max=$it", BurnInShift.Offset.NONE, BurnInShift.offset(boundary.plusSeconds(stepSeconds), it))
        }
    }

    @Test
    fun oversizedLimitIsClamped() {
        var largest = 0f
        for (step in 0 until 9) {
            val o = BurnInShift.offset(boundary.plusSeconds(step * stepSeconds), 5f)
            largest = maxOf(largest, abs(o.x), abs(o.y))
        }
        assertEquals(BurnInShift.MAX_ALLOWED_FRACTION, largest, eps)
    }

    @Test
    fun instantsBeforeTheEpochAreHandled() {
        for (minute in 0L..100L) {
            val o = BurnInShift.offset(Instant.ofEpochSecond(-1_000_000L - minute * 60L))
            assertTrue(abs(o.x) <= BurnInShift.DEFAULT_MAX_FRACTION + eps)
            assertTrue(abs(o.y) <= BurnInShift.DEFAULT_MAX_FRACTION + eps)
        }
    }

    @Test
    fun nextShiftDelayIsInRangeAndLandsOnTheChange() {
        val limit = BurnInShift.STEP_MINUTES * 60_000L
        assertEquals(limit, BurnInShift.millisUntilNextShift(boundary))
        assertEquals(1L, BurnInShift.millisUntilNextShift(boundary.plusMillis(limit - 1)))

        for (offsetSeconds in listOf(0L, 1L, 59L, 61L, 179L, 12_345L)) {
            val t = boundary.plusSeconds(offsetSeconds).plusMillis(321)
            val delay = BurnInShift.millisUntilNextShift(t)
            assertTrue("delay=$delay", delay in 1L..limit)
            assertEquals(BurnInShift.offset(t), BurnInShift.offset(t.plusMillis(delay - 1)))
            assertNotEquals(BurnInShift.offset(t), BurnInShift.offset(t.plusMillis(delay)))
        }
    }
}
