package com.simbuild.lumora.core.clock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class ClockFormatterSecondsTest {
    private val kolkata = ZoneId.of("Asia/Kolkata")
    private val newYork = ZoneId.of("America/New_York")
    private val us = Locale.US
    private val instant = Instant.parse("2026-11-20T03:48:07Z")

    @Test
    fun secondsAreOffByDefault() {
        assertEquals("09:18", ClockFormatter.time(instant, kolkata, us, use24Hour = true).digits)
        assertEquals("09:18", ClockFormatter.time(instant, kolkata, us, use24Hour = false).digits)
    }

    @Test
    fun twentyFourHourWithSeconds() {
        val t = ClockFormatter.time(instant, kolkata, us, use24Hour = true, showSeconds = true)
        assertEquals("09:18:07", t.digits)
        assertNull(t.amPm)
    }

    @Test
    fun twelveHourWithSecondsPaddedAndUnpadded() {
        val padded = ClockFormatter.time(instant, kolkata, us, use24Hour = false, showSeconds = true)
        assertEquals("09:18:07", padded.digits)
        assertEquals("AM", padded.amPm)
        val unpadded = ClockFormatter.time(instant, kolkata, us, use24Hour = false, padHour = false, showSeconds = true)
        assertEquals("9:18:07", unpadded.digits)
    }

    @Test
    fun secondsFollowTheTimeZoneAndMidnightRollover() {
        assertEquals("22:48:07", ClockFormatter.time(instant, newYork, us, true, showSeconds = true).digits)
        val lastSecond = Instant.parse("2026-11-20T23:59:59Z")
        assertEquals("23:59:59", ClockFormatter.time(lastSecond, ZoneId.of("UTC"), us, true, showSeconds = true).digits)
        assertEquals("00:00:00", ClockFormatter.time(lastSecond.plusSeconds(1), ZoneId.of("UTC"), us, true, showSeconds = true).digits)
    }

    @Test
    fun withoutSecondsTheTickIsTheNextMinute() {
        val t = Instant.parse("2026-11-20T03:48:30.500Z")
        assertEquals(ClockFormatter.millisUntilNextMinute(t, kolkata), ClockFormatter.millisUntilNextTick(t, kolkata, false))
        assertEquals(29_500L, ClockFormatter.millisUntilNextTick(t, kolkata, false))
    }

    @Test
    fun withSecondsTheTickIsTheNextSecond() {
        assertEquals(1_000L, ClockFormatter.millisUntilNextTick(Instant.parse("2026-11-20T03:48:07Z"), kolkata, true))
        assertEquals(750L, ClockFormatter.millisUntilNextTick(Instant.parse("2026-11-20T03:48:07.250Z"), kolkata, true))
        assertEquals(1L, ClockFormatter.millisUntilNextTick(Instant.parse("2026-11-20T03:48:07.999Z"), kolkata, true))
    }

    @Test
    fun secondsTickStaysInRangeForEveryNanosecondFraction() {
        val base = Instant.parse("2026-11-20T03:48:07Z")
        for (millis in 0L..999L) {
            val delay = ClockFormatter.millisUntilNextTick(base.plusMillis(millis).plusNanos(999_999), kolkata, true)
            assertTrue("millis=$millis delay=$delay", delay in 1L..1_000L)
        }
    }

    @Test
    fun waitingTheTickLandsOnANewDisplayedValue() {
        val t = Instant.parse("2026-11-20T03:48:07.250Z")
        val delay = ClockFormatter.millisUntilNextTick(t, kolkata, true)
        val before = ClockFormatter.time(t, kolkata, us, true, showSeconds = true).digits
        val justBefore = ClockFormatter.time(t.plusMillis(delay - 1), kolkata, us, true, showSeconds = true).digits
        val after = ClockFormatter.time(t.plusMillis(delay), kolkata, us, true, showSeconds = true).digits
        assertEquals(before, justBefore)
        assertEquals("09:18:08", after)
    }
}

class FormattedTimePartsTest {
    private val kolkata = ZoneId.of("Asia/Kolkata")
    private val us = Locale.US
    private val instant = Instant.parse("2026-11-20T03:48:07Z")

    @Test
    fun minuteIsJustTheMinutesWithoutSeconds() {
        val t = ClockFormatter.time(instant, kolkata, us, use24Hour = true)
        assertEquals("09", t.hour)
        assertEquals("18", t.minute)
        assertNull(t.second)
    }

    @Test
    fun minuteIsStillJustTheMinutesWhenSecondsAreShown() {
        val t = ClockFormatter.time(instant, kolkata, us, use24Hour = true, showSeconds = true)
        assertEquals("09", t.hour)
        assertEquals("18", t.minute)
        assertEquals("07", t.second)
    }

    @Test
    fun partsWorkInTwelveHourModeToo() {
        val t = ClockFormatter.time(instant, kolkata, us, use24Hour = false, padHour = false, showSeconds = true)
        assertEquals("9", t.hour)
        assertEquals("18", t.minute)
        assertEquals("07", t.second)
        assertEquals("AM", t.amPm)
    }

    @Test
    fun partsOfHandBuiltValuesAreSafe() {
        assertEquals("", FormattedTime("", null).minute)
        assertEquals("12", FormattedTime("12", null).hour)
        assertNull(FormattedTime("12:30", null).second)
    }
}
