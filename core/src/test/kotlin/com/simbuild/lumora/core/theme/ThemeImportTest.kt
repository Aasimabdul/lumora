package com.simbuild.lumora.core.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeImportTest {
    private fun theme(id: String, name: String = id) =
        CustomTheme(id = "custom:$id", name = name, backgroundColor = "#001122").sanitized()

    @Test
    fun importedThemeGetsAFreshIdAndKeepsItsLook() {
        val incoming = theme("shared", "Night blue")
        val result = ThemeImport.add(emptyList(), incoming)!!
        val added = result.single()
        assertNotEquals(incoming.id, added.id)
        assertTrue(AppSettingsIds.isCustom(added.id))
        assertEquals("Night blue", added.name)
        assertEquals(incoming.backgroundColor, added.backgroundColor)
        assertEquals(incoming.font, added.font)
    }

    @Test
    fun importingNeverOverwritesAnExistingThemeWithTheSameId() {
        val existing = theme("same", "Mine")
        val result = ThemeImport.add(listOf(existing), theme("same", "From a friend"))!!
        assertEquals(2, result.size)
        assertEquals("Mine", result[0].name)
        assertEquals("From a friend", result[1].name)
        assertNotEquals(result[0].id, result[1].id)
    }

    @Test
    fun importingTheSameFileTwiceGivesTwoThemes() {
        val incoming = theme("dup")
        val once = ThemeImport.add(emptyList(), incoming)!!
        val twice = ThemeImport.add(once, incoming)!!
        assertEquals(2, twice.size)
        assertEquals(2, twice.map { it.id }.toSet().size)
    }

    @Test
    fun photoAndFavouriteAreDropped() {
        val incoming = CustomTheme(
            id = "custom:p", name = "P", favorite = true,
            background = BackgroundKind.PHOTO, photoFile = "photo_3.jpg",
        ).sanitized()
        val added = ThemeImport.add(emptyList(), incoming)!!.single()
        assertNull(added.photoFile)
        assertEquals(BackgroundKind.COLOR, added.background)
        assertFalse(added.favorite)
    }

    @Test
    fun theLimitIsRespectedAndReportedAsNull() {
        val full = (1..CustomThemes.MAX_THEMES).map { theme("t$it") }
        assertNull(ThemeImport.add(full, theme("one-too-many")))
        val oneShort = full.drop(1)
        assertEquals(CustomThemes.MAX_THEMES, ThemeImport.add(oneShort, theme("fits"))!!.size)
    }

    @Test
    fun existingThemesKeepTheirOrderAndNewOneGoesLast() {
        val list = listOf(theme("a"), theme("b"))
        val result = ThemeImport.add(list, theme("c", "Newest"))!!
        assertEquals(list, result.take(2))
        assertEquals("Newest", result.last().name)
    }

    @Test
    fun fileNamesAreSafeAndReadable() {
        assertEquals("lumora-theme-night-blue.json", ThemeImport.fileName(theme("x", "Night Blue")))
        assertEquals("lumora-theme-my-theme-2.json", ThemeImport.fileName(theme("x", "  My / theme: #2!  ")))
        assertEquals("lumora-theme-theme.json", ThemeImport.fileName(theme("x", "???")))
        // sanitized() would replace an empty name, so build this one without it.
        assertEquals("lumora-theme-theme.json", ThemeImport.fileName(CustomTheme(id = "custom:x", name = "")))
    }

    @Test
    fun fileNameNeverHasPathCharactersOrIsTooLong() {
        val name = ThemeImport.fileName(theme("x", "../../etc/passwd " + "a".repeat(200)))
        assertFalse(name.contains('/'))
        assertFalse(name.contains('\\'))
        assertFalse(name.contains(".."))
        assertTrue(name, name.length <= "lumora-theme-".length + 30 + ".json".length)
        assertTrue(name.endsWith(".json"))
        assertNotNull(name)
    }

    @Test
    fun nonLatinNamesKeepTheirLettersAndMarks() {
        // Tamil "இரவு நீலம்" written with escapes so the test does not depend on the compiler's file encoding.
        val first = "\u0B87\u0BB0\u0BB5\u0BC1"
        val second = "\u0BA8\u0BC0\u0BB2\u0BAE\u0BCD"
        assertEquals("lumora-theme-$first-$second.json", ThemeImport.fileName(CustomTheme(id = "custom:x", name = "$first $second")))
    }

    // The id check lives in AppSettings; a tiny local alias keeps the test readable.
    private object AppSettingsIds {
        fun isCustom(id: String) = com.simbuild.lumora.core.settings.AppSettings.isCustomId(id)
    }
}
