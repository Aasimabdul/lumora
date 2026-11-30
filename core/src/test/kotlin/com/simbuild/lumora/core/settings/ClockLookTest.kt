package com.simbuild.lumora.core.settings

import com.simbuild.lumora.core.theme.CustomTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockLookTest {
    @Test
    fun `sanitized clamps values and drops bad colours`() {
        val l = ClockLook(clockScale = 9f, infoScale = -1f, positionX = Float.NaN, positionY = 5f, textColor = "red").sanitized()
        assertEquals(AppSettings.SCALE_MAX, l.clockScale, 0f)
        assertEquals(AppSettings.INFO_SCALE_MIN, l.infoScale, 0f)
        assertEquals(0f, l.positionX, 0f)
        assertEquals(AppSettings.POSITION_LIMIT, l.positionY, 0f)
        assertNull(l.textColor)
    }

    @Test
    fun `colour is normalised to upper case`() {
        assertEquals("#AABBCC", ClockLook(textColor = "#aabbcc").sanitized().textColor)
    }

    @Test
    fun `settings round trip through look`() {
        val look = ClockLook(1.2f, 0.8f, 0.3f, -0.2f, "#FFAA00", ClockFont.SERIF, ClockWeight.BOLD, showDate = false, showBattery = true)
        val s = AppSettings().withLook(look)
        assertEquals(look, s.look())
        assertTrue(s.isCustomised)
    }

    @Test
    fun `custom theme round trips through look`() {
        val look = ClockLook(0.7f, 1.5f, -0.4f, 0.4f, "#00FF88", ClockFont.MONO, ClockWeight.LIGHT)
        val t = CustomTheme.create("x").withLook(look)
        assertEquals(look, t.look())
    }

    @Test
    fun `reset restores defaults but keeps show flags`() {
        val look = ClockLook(clockScale = 1.4f, textColor = "#112233", showDate = false)
        val r = look.reset()
        assertEquals(ClockLook(showDate = false), r)
        assertTrue(r.isDefault)
        assertFalse(look.isDefault)
    }

    @Test
    fun `every preset is inside the allowed ranges and survives sanitizing`() {
        TextSizePreset.entries.forEach { p ->
            val l = ClockLook().withPreset(p)
            assertEquals(p.clockScale, l.clockScale, 0f)
            assertEquals(p.infoScale, l.infoScale, 0f)
            assertEquals(p, l.sizePreset())
            assertTrue(p.clockScale in AppSettings.SCALE_MIN..AppSettings.SCALE_MAX)
            assertTrue(p.infoScale in AppSettings.INFO_SCALE_MIN..AppSettings.INFO_SCALE_MAX)
        }
    }

    @Test
    fun `preset keeps position colour font and weight`() {
        val look = ClockLook(positionX = 0.3f, textColor = "#112233", font = ClockFont.SERIF, weight = ClockWeight.BOLD, showDate = false)
        val l = look.withPreset(TextSizePreset.LARGE)
        assertEquals(0.3f, l.positionX, 0f)
        assertEquals("#112233", l.textColor)
        assertEquals(ClockFont.SERIF, l.font)
        assertEquals(ClockWeight.BOLD, l.weight)
        assertFalse(l.showDate)
    }

    @Test
    fun `custom size matches no preset and default sizes reset only the sizes`() {
        val look = ClockLook(clockScale = 1.1f, infoScale = 1f, positionY = 0.4f)
        assertNull(look.sizePreset())
        val r = look.withDefaultSizes()
        assertEquals(TextSizePreset.DEFAULT, r.sizePreset())
        assertEquals(0.4f, r.positionY, 0f)
    }

    @Test
    fun `sizes persist through settings and are clamped when stored values are out of range`() {
        val s = AppSettings().withLook(ClockLook().withPreset(TextSizePreset.EXTRA_LARGE))
        assertEquals(TextSizePreset.EXTRA_LARGE, s.look().sizePreset())
        val bad = AppSettings.fromRaw(RawSettings(clockScale = 50f, infoScale = 0f))
        assertEquals(AppSettings.SCALE_MAX, bad.clockScale, 0f)
        assertEquals(AppSettings.INFO_SCALE_MIN, bad.infoScale, 0f)
    }
}
