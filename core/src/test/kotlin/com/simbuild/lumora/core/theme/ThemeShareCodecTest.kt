package com.simbuild.lumora.core.theme

import com.simbuild.lumora.core.settings.ClockFont
import com.simbuild.lumora.core.theme.ThemeShareCodec.Decoded
import com.simbuild.lumora.core.theme.ThemeShareCodec.Problem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs in CI only: the codec needs kotlinx.serialization.json, which scripts/verify-core.sh does not have (it skips files that mention it). */
class ThemeShareCodecTest {
    private fun ok(raw: String?): CustomTheme = (ThemeShareCodec.decode(raw) as Decoded.Ok).theme

    private fun problem(raw: String?): Problem = (ThemeShareCodec.decode(raw) as Decoded.Failed).problem

    private fun file(theme: String? = """{"id":"custom:t","name":"Fine"}""", version: String = "1", format: String = "\"lumora-theme\""): String {
        val parts = arrayListOf("\"format\":$format", "\"version\":$version")
        if (theme != null) parts += "\"theme\":$theme"
        return "{${parts.joinToString(",")}}"
    }

    private val sample = CustomTheme(
        id = "custom:sample", name = "Night blue", backgroundColor = "#001122",
        font = ClockFont.MONO, favorite = true,
    ).sanitized()

    @Test
    fun aThemeSurvivesARoundTripExceptFavouriteState() {
        val decoded = ok(ThemeShareCodec.encode(sample))
        assertEquals(sample.copy(favorite = decoded.favorite), decoded)
        assertEquals("Night blue", decoded.name)
        assertEquals("#001122", decoded.backgroundColor)
        assertEquals(ClockFont.MONO, decoded.font)
    }

    @Test
    fun theFileNamesItsFormatAndVersion() {
        val text = ThemeShareCodec.encode(sample)
        assertTrue(text, text.contains("\"format\":\"lumora-theme\""))
        assertTrue(text, text.contains("\"version\":${ThemeShareCodec.VERSION}"))
    }

    @Test
    fun aPhotoReferenceIsNeverWrittenOrRead() {
        val withPhoto = CustomTheme(id = "custom:p", name = "P", background = BackgroundKind.PHOTO, photoFile = "photo_9.jpg").sanitized()
        assertFalse(ThemeShareCodec.encode(withPhoto).contains("photo_9.jpg"))
        val fromFile = ok(file("""{"id":"custom:p","name":"P","background":"PHOTO","photoFile":"photo_9.jpg"}"""))
        assertNull(fromFile.photoFile)
        assertEquals(BackgroundKind.COLOR, fromFile.background)
    }

    @Test
    fun rejectsEmptyAndOversizedInput() {
        assertEquals(Problem.EMPTY, problem(null))
        assertEquals(Problem.EMPTY, problem(""))
        assertEquals(Problem.EMPTY, problem("  \n"))
        assertEquals(Problem.TOO_LARGE, problem("x".repeat(ThemeShareCodec.MAX_CHARS + 1)))
    }

    @Test
    fun rejectsBrokenAndForeignFilesWithoutThrowing() {
        assertEquals(Problem.NOT_JSON, problem("{{ nope"))
        val whole = file()
        assertEquals(Problem.NOT_JSON, problem(whole.take(whole.length / 2)))
        assertEquals(Problem.NOT_A_THEME, problem("[]"))
        assertEquals(Problem.NOT_A_THEME, problem("7"))
        assertEquals(Problem.NOT_A_THEME, problem("""{"hello":"world"}"""))
        assertEquals(Problem.NOT_A_THEME, problem(file(format = "\"lumora-backup\"")))
        assertEquals(Problem.NOT_A_THEME, problem(file(format = "3")))
    }

    @Test
    fun versionsAreChecked() {
        assertEquals(Problem.NEWER_VERSION, problem(file(version = "${ThemeShareCodec.VERSION + 1}")))
        assertEquals(Problem.NOT_A_THEME, problem(file(version = "0")))
        assertEquals(Problem.NOT_A_THEME, problem(file(version = "\"1\"")))
        assertEquals(Problem.NOT_A_THEME, problem(file(version = "1.5")))
    }

    @Test
    fun aFileWithoutAUsableThemeIsRejected() {
        assertEquals(Problem.INVALID_THEME, problem(file(theme = null)))
        assertEquals(Problem.INVALID_THEME, problem(file(theme = "[]")))
        assertEquals(Problem.INVALID_THEME, problem(file(theme = "\"text\"")))
        assertEquals(Problem.INVALID_THEME, problem(file(theme = """{"name":"no id"}""")))
    }

    @Test
    fun everyProblemHasAMessage() {
        Problem.entries.forEach { assertTrue(it.name, it.message.isNotBlank()) }
    }

    @Test
    fun badFieldsFallBackWithoutRejectingTheTheme() {
        val t = ok(file("""{"id":"custom:t","name":"Kept","dim":"high","blur":3,"unknownFutureField":{"a":1}}"""))
        assertEquals("Kept", t.name)
        assertEquals(3f, t.blur, 0f)
        assertEquals(CustomTheme(id = "custom:t").dim, t.dim, 0f)
    }

    @Test
    fun anImportedThemeCanBeAddedAsNewAndKeepsItsLook() {
        val incoming = ok(ThemeShareCodec.encode(sample))
        val list = ThemeImport.add(listOf(sample), incoming)!!
        assertEquals(2, list.size)
        assertTrue(list[0].id != list[1].id)
        assertEquals(sample.backgroundColor, list[1].backgroundColor)
        assertEquals(sample.name, list[1].name)
        assertFalse(list[1].favorite)
    }
}
