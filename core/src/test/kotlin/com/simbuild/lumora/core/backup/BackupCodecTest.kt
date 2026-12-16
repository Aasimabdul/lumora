package com.simbuild.lumora.core.backup

import com.simbuild.lumora.core.backup.BackupCodec.Decoded
import com.simbuild.lumora.core.backup.BackupCodec.Problem
import com.simbuild.lumora.core.clock.DateStyle
import com.simbuild.lumora.core.notifications.PreviewSettings
import com.simbuild.lumora.core.settings.AppSettings
import com.simbuild.lumora.core.settings.ClockFont
import com.simbuild.lumora.core.settings.ClockWeight
import com.simbuild.lumora.core.theme.BackgroundKind
import com.simbuild.lumora.core.theme.CustomTheme
import com.simbuild.lumora.core.theme.ThemeCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Runs in CI only: the codec needs kotlinx.serialization.json, which scripts/verify-core.sh does not have (it skips files that mention it). */
class BackupCodecTest {
    private val otherBuiltIn = ThemeCatalog.all.map { it.id }
        .first { it != ThemeCatalog.DEFAULT_ID && it !in ThemeCatalog.TEMPLATE_IDS }

    private fun ok(raw: String?): Decoded.Ok = decode(raw) as Decoded.Ok

    private fun decode(raw: String?) = BackupCodec.decode(raw)

    private fun problem(raw: String?): Problem = (decode(raw) as Decoded.Failed).problem

    private fun file(settings: String? = null, themes: String? = null, version: String = "1", format: String = "\"lumora-backup\""): String {
        val parts = ArrayList<String>()
        parts += "\"format\":$format"
        parts += "\"version\":$version"
        if (settings != null) parts += "\"settings\":$settings"
        if (themes != null) parts += "\"themes\":$themes"
        return "{${parts.joinToString(",")}}"
    }

    private val sample = AppSettings(
        themeId = otherBuiltIn, use24Hour = true, dateStyle = DateStyle.MEDIUM, showDate = false,
        showBattery = false, showSeconds = true, burnInShift = false, clockScale = 1.4f, infoScale = 0.8f,
        positionX = 0.3f, positionY = -0.2f, textColor = "#112233", font = ClockFont.SERIF,
        weight = ClockWeight.BOLD, favorites = setOf(otherBuiltIn),
    )

    @Test
    fun settingsAndThemesSurviveARoundTrip() {
        val theme = CustomTheme(id = "custom:one", name = "Night blue", backgroundColor = "#001122", font = ClockFont.MONO).sanitized()
        val result = ok(BackupCodec.encode(sample.copy(favorites = setOf(otherBuiltIn, theme.id)), listOf(theme)))
        assertEquals(sample.copy(favorites = setOf(otherBuiltIn, theme.id)), result.contents.settings)
        assertEquals(listOf(theme), result.contents.themes)
        assertEquals(0, result.themesDropped)
    }

    @Test
    fun theFileNamesItsFormatAndVersion() {
        val text = BackupCodec.encode(AppSettings(), emptyList())
        assertTrue(text.contains("\"format\":\"lumora-backup\""))
        assertTrue(text.contains("\"version\":${BackupCodec.VERSION}"))
    }

    @Test
    fun optInSettingsAndPhotosAreNeverWritten() {
        val settings = AppSettings(
            chargingAutomation = true,
            onboardingDone = true,
            preview = PreviewSettings(enabled = true, allowedPackages = setOf("com.secret.chat")),
        )
        val withPhoto = CustomTheme(id = "custom:p", background = BackgroundKind.PHOTO, photoFile = "photo_9.jpg").sanitized()
        val text = BackupCodec.encode(settings, listOf(withPhoto))
        assertFalse(text, text.contains("com.secret.chat"))
        assertFalse(text, text.contains("chargingAutomation"))
        assertFalse(text, text.contains("chargingEnd"))
        assertFalse(text, text.contains("onboarding"))
        assertFalse(text, text.contains("preview", ignoreCase = true))
        assertFalse(text, text.contains("photo_9.jpg"))
    }

    @Test
    fun aPhotoReferenceInAFileIsIgnored() {
        val themes = """[{"id":"custom:p","name":"P","background":"PHOTO","photoFile":"photo_9.jpg"}]"""
        val theme = ok(file(themes = themes)).contents.themes.single()
        assertNull(theme.photoFile)
        assertEquals(BackgroundKind.COLOR, theme.background)
    }

    @Test
    fun aHostileFileCannotSwitchOnPreviewsOrChargingAutomation() {
        val hostile = """{"themeId":"$otherBuiltIn","previewEnabled":true,"chargingAutomation":true,"onboardingDone":true,
            "preview":{"enabled":true,"allowedPackages":["evil.app"]}}"""
        val contents = ok(file(settings = hostile)).contents
        val out = BackupRestore.restore(AppSettings(), emptyList(), contents).settings
        assertEquals(otherBuiltIn, out.themeId)
        assertFalse(out.preview.enabled)
        assertTrue(out.preview.allowedPackages.isEmpty())
        assertFalse(out.chargingAutomation)
        assertFalse(out.onboardingDone)
    }

    @Test
    fun rejectsEmptyAndOversizedInput() {
        assertEquals(Problem.EMPTY, problem(null))
        assertEquals(Problem.EMPTY, problem(""))
        assertEquals(Problem.EMPTY, problem("  \n "))
        assertEquals(Problem.TOO_LARGE, problem("x".repeat(BackupCodec.MAX_CHARS + 1)))
    }

    @Test
    fun rejectsBrokenAndForeignFilesWithoutThrowing() {
        assertEquals(Problem.NOT_JSON, problem("{{ not json"))
        val whole = file(settings = "{}")
        assertEquals(Problem.NOT_JSON, problem(whole.take(whole.length / 2)))
        assertEquals(Problem.NOT_A_BACKUP, problem("[]"))
        assertEquals(Problem.NOT_A_BACKUP, problem("42"))
        assertEquals(Problem.NOT_A_BACKUP, problem("\"text\""))
        assertEquals(Problem.NOT_A_BACKUP, problem("""{"hello":"world"}"""))
        assertEquals(Problem.NOT_A_BACKUP, problem(file(settings = "{}", format = "\"something-else\"")))
        assertEquals(Problem.NOT_A_BACKUP, problem(file(settings = "{}", format = "5")))
        // The custom-theme storage format is not a backup either.
        assertEquals(Problem.NOT_A_BACKUP, problem("""{"version":1,"themes":[]}"""))
    }

    @Test
    fun versionsAreChecked() {
        assertEquals(Problem.NEWER_VERSION, problem(file(settings = "{}", version = "${BackupCodec.VERSION + 1}")))
        assertEquals(Problem.NOT_A_BACKUP, problem(file(settings = "{}", version = "0")))
        assertEquals(Problem.NOT_A_BACKUP, problem(file(settings = "{}", version = "\"1\"")))
        assertEquals(Problem.NOT_A_BACKUP, problem(file(settings = "{}", version = "1.5")))
    }

    @Test
    fun aBackupWithNothingInItIsRejected() {
        assertEquals(Problem.NO_DATA, problem(file()))
        assertEquals(Problem.NO_DATA, problem(file(settings = "[]", themes = "{}")))
    }

    @Test
    fun everyProblemHasAMessage() {
        Problem.entries.forEach { assertTrue(it.name, it.message.isNotBlank()) }
    }

    @Test
    fun wrongTypedOrOutOfRangeFieldsFallBackOrAreClamped() {
        val settings = """{"use24Hour":"yes","showDate":1,"clockScale":"big","infoScale":99,"positionX":-50,
            "font":"COMIC_SANS","dateStyle":7,"textColor":"red","weight":null,"themeId":"no_such_theme"}"""
        val s = ok(file(settings = settings)).contents.settings!!
        val d = AppSettings()
        assertEquals(d.use24Hour, s.use24Hour)
        assertEquals(d.showDate, s.showDate)
        assertEquals(d.clockScale, s.clockScale, 0f)
        assertEquals(AppSettings.INFO_SCALE_MAX, s.infoScale, 0f)
        assertEquals(-AppSettings.POSITION_LIMIT, s.positionX, 0f)
        assertEquals(ClockFont.DEFAULT, s.font)
        assertEquals(d.dateStyle, s.dateStyle)
        assertNull(s.textColor)
        assertEquals(ClockWeight.THEME, s.weight)
        assertEquals(ThemeCatalog.DEFAULT_ID, s.themeId)
    }

    @Test
    fun unknownKeysAreIgnoredAndValidFieldsStillApply() {
        val s = ok(file(settings = """{"use24Hour":true,"futureOption":{"a":[1,2,3]}}""")).contents.settings!!
        assertTrue(s.use24Hour)
    }

    @Test
    fun missingFieldsKeepTheirDefaults() {
        assertEquals(AppSettings(), ok(file(settings = "{}")).contents.settings)
    }

    @Test
    fun invalidThemesAreDroppedAndCounted() {
        val themes = """[{"id":"custom:ok","name":"Fine"}, "just a string", {"name":"no id"}, 7,
            {"id":"custom:ok","name":"duplicate id"}]"""
        val result = ok(file(themes = themes))
        assertEquals(listOf("custom:ok"), result.contents.themes.map { it.id })
        assertEquals("Fine", result.contents.themes.single().name)
        assertEquals(4, result.themesDropped)
        assertNull(result.contents.settings)
    }

    @Test
    fun aThemeWithOneBadFieldKeepsTheRest() {
        val themes = """[{"id":"custom:t","name":"Kept","dim":"high","blur":3}]"""
        val t = ok(file(themes = themes)).contents.themes.single()
        assertEquals("Kept", t.name)
        assertEquals(3f, t.blur, 0f)
        assertEquals(CustomTheme(id = "custom:t").dim, t.dim, 0f)
    }

    @Test
    fun favouritesIgnoreNonStrings() {
        val s = ok(file(settings = """{"favorites":["$otherBuiltIn",5,null,true,{"x":1}]}""")).contents.settings!!
        assertEquals(setOf(otherBuiltIn), s.favorites)
    }

    @Test
    fun encodedFavouritesAreSortedSoFilesAreStable() {
        val ids = ThemeCatalog.all.map { it.id }.take(5).reversed().toSet()
        val a = BackupCodec.encode(AppSettings(favorites = ids), emptyList())
        val b = BackupCodec.encode(AppSettings(favorites = ids.toList().reversed().toSet()), emptyList())
        assertEquals(a, b)
    }

    @Test
    fun decodedBackupRestoresTwiceWithTheSameResult() {
        val theme = CustomTheme(id = "custom:r", name = "R").sanitized()
        val contents = ok(BackupCodec.encode(sample, listOf(theme))).contents
        val first = BackupRestore.restore(AppSettings(), emptyList(), contents)
        val second = BackupRestore.restore(first.settings, first.themes, contents)
        assertNotNull(first.settings)
        assertEquals(first.settings, second.settings)
        assertEquals(first.themes, second.themes)
    }
}
