package com.simbuild.lumora.core.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockOptionsSettingsTest {
    @Test
    fun defaultsAreSecondsOffAndBurnInShiftOn() {
        val s = AppSettings.fromRaw(RawSettings())
        assertFalse(s.showSeconds)
        assertTrue(s.burnInShift)
        assertEquals(AppSettings(), s)
    }

    @Test
    fun storedValuesAreRead() {
        val s = AppSettings.fromRaw(RawSettings(showSeconds = true, burnInShift = false))
        assertTrue(s.showSeconds)
        assertFalse(s.burnInShift)
    }

    @Test
    fun missingValuesKeepTheirDefaultsIndependently() {
        assertTrue(AppSettings.fromRaw(RawSettings(showSeconds = true)).burnInShift)
        assertFalse(AppSettings.fromRaw(RawSettings(burnInShift = false)).showSeconds)
    }

    @Test
    fun existingSettingsAreNotAffectedByTheNewOptions() {
        val s = AppSettings.fromRaw(RawSettings(use24Hour = true, showDate = false, clockScale = 1.3f, showSeconds = true))
        assertTrue(s.use24Hour)
        assertFalse(s.showDate)
        assertEquals(1.3f, s.clockScale, 0f)
    }

    @Test
    fun customisationResetKeepsTheClockOptions() {
        val s = AppSettings(showSeconds = true, burnInShift = false, clockScale = 1.4f)
        val reset = s.withDefaultCustomisation()
        assertTrue(reset.showSeconds)
        assertFalse(reset.burnInShift)
        assertEquals(1f, reset.clockScale, 0f)
    }

    @Test
    fun theNewOptionsDoNotCountAsManualCustomisation() {
        assertFalse(AppSettings(showSeconds = true, burnInShift = false).isCustomised)
    }
}
