package com.simbuild.lumora.core.backup

import com.simbuild.lumora.core.clock.DateStyle
import com.simbuild.lumora.core.notifications.PreviewSettings
import com.simbuild.lumora.core.settings.AppSettings
import com.simbuild.lumora.core.settings.ChargingEndBehavior
import com.simbuild.lumora.core.settings.ClockFont
import com.simbuild.lumora.core.theme.BackgroundKind
import com.simbuild.lumora.core.theme.CustomTheme
import com.simbuild.lumora.core.theme.CustomThemes
import com.simbuild.lumora.core.theme.ThemeCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupRestoreTest {
    private val otherBuiltIn = ThemeCatalog.all.map { it.id }
        .first { it != ThemeCatalog.DEFAULT_ID && it !in ThemeCatalog.TEMPLATE_IDS }

    private fun theme(id: String, name: String = id, photo: String? = null) = CustomTheme(
        id = "custom:$id",
        name = name,
        background = if (photo != null) BackgroundKind.PHOTO else BackgroundKind.COLOR,
        photoFile = photo,
    ).sanitized()

    private val current = AppSettings(
        themeId = ThemeCatalog.DEFAULT_ID,
        use24Hour = false,
        onboardingDone = true,
        chargingAutomation = true,
        chargingEnd = ChargingEndBehavior.EXIT,
        preview = PreviewSettings(enabled = true, allowedPackages = setOf("com.example.chat")),
    )

    @Test
    fun portableSettingsAreRestored() {
        val backup = BackupContents(
            AppSettings(
                themeId = otherBuiltIn, use24Hour = true, dateStyle = DateStyle.SHORT, showDate = false,
                showBattery = false, showSeconds = true, burnInShift = false, clockScale = 1.4f,
                infoScale = 0.8f, positionX = 0.3f, positionY = -0.2f, textColor = "#112233", font = ClockFont.MONO,
            ),
            emptyList(),
        )
        val out = BackupRestore.restore(current, emptyList(), backup).settings
        assertEquals(otherBuiltIn, out.themeId)
        assertTrue(out.use24Hour)
        assertEquals(DateStyle.SHORT, out.dateStyle)
        assertFalse(out.showDate)
        assertFalse(out.showBattery)
        assertTrue(out.showSeconds)
        assertFalse(out.burnInShift)
        assertEquals(1.4f, out.clockScale, 0f)
        assertEquals(0.8f, out.infoScale, 0f)
        assertEquals(0.3f, out.positionX, 0f)
        assertEquals(-0.2f, out.positionY, 0f)
        assertEquals("#112233", out.textColor)
        assertEquals(ClockFont.MONO, out.font)
    }

    @Test
    fun optInFeaturesAreNeverSwitchedByAFile() {
        val hostile = AppSettings(
            chargingAutomation = false,
            onboardingDone = false,
            preview = PreviewSettings(enabled = false, allowedPackages = setOf("evil.app")),
        )
        val out = BackupRestore.restore(current, emptyList(), BackupContents(hostile, emptyList())).settings
        assertTrue(out.chargingAutomation)
        assertEquals(ChargingEndBehavior.EXIT, out.chargingEnd)
        assertTrue(out.onboardingDone)
        assertEquals(current.preview, out.preview)

        // And the other direction: a backup can not turn previews or charging automation on.
        val fresh = AppSettings()
        val enabling = AppSettings(chargingAutomation = true, preview = PreviewSettings(enabled = true))
        val out2 = BackupRestore.restore(fresh, emptyList(), BackupContents(enabling, emptyList())).settings
        assertFalse(out2.chargingAutomation)
        assertFalse(out2.preview.enabled)
    }

    @Test
    fun unknownSelectedThemeKeepsTheCurrentSelection() {
        val backup = BackupContents(AppSettings(themeId = "custom:not-in-the-file"), emptyList())
        assertEquals(ThemeCatalog.DEFAULT_ID, BackupRestore.restore(current, emptyList(), backup).settings.themeId)
    }

    @Test
    fun selectedCustomThemeIsKeptWhenItComesWithTheFile() {
        val t = theme("mine")
        val backup = BackupContents(AppSettings(themeId = t.id), listOf(t))
        assertEquals(t.id, BackupRestore.restore(current, emptyList(), backup).settings.themeId)
    }

    @Test
    fun favouritesPointingAtNothingAreDropped() {
        val t = theme("fav")
        val backup = BackupContents(
            AppSettings(favorites = setOf(otherBuiltIn, t.id, "custom:ghost", "bogus_builtin")),
            listOf(t),
        )
        assertEquals(setOf(otherBuiltIn, t.id), BackupRestore.restore(current, emptyList(), backup).settings.favorites)
    }

    @Test
    fun themesAreMergedByIdAndLocalOnlyThemesSurvive() {
        val local = listOf(theme("a", "Local A"), theme("b", "Local B"))
        val incoming = listOf(theme("b", "Backup B"), theme("c", "Backup C"))
        val out = BackupRestore.restore(current, local, BackupContents(null, incoming))
        assertEquals(listOf("Local A", "Backup B", "Backup C"), out.themes.map { it.name })
        assertEquals(1, out.themesAdded)
        assertEquals(1, out.themesUpdated)
        assertEquals(0, out.themesSkipped)
    }

    @Test
    fun anIncomingPhotoReferenceIsStripped() {
        val out = BackupRestore.restore(current, emptyList(), BackupContents(null, listOf(theme("p", photo = "photo_1.jpg"))))
        val t = out.themes.single()
        assertNull(t.photoFile)
        assertEquals(BackgroundKind.COLOR, t.background)
    }

    @Test
    fun anExistingLocalPhotoSurvivesAnUpdateOfTheSameTheme() {
        val local = listOf(theme("p", "Old name", photo = "photo_1.jpg"))
        val incoming = listOf(theme("p", "New name"))
        val t = BackupRestore.restore(current, local, BackupContents(null, incoming)).themes.single()
        assertEquals("New name", t.name)
        assertEquals("photo_1.jpg", t.photoFile)
        assertEquals(BackgroundKind.PHOTO, t.background)
    }

    @Test
    fun themesBeyondTheLimitAreSkippedAndCounted() {
        val full = (1..CustomThemes.MAX_THEMES).map { theme("t$it") }
        val out = BackupRestore.restore(current, full, BackupContents(null, listOf(theme("new1"), theme("t5", "Renamed"))))
        assertEquals(CustomThemes.MAX_THEMES, out.themes.size)
        assertEquals(1, out.themesSkipped)
        assertEquals(1, out.themesUpdated)
        assertEquals(0, out.themesAdded)
        assertFalse(out.themes.any { it.id == "custom:new1" })
    }

    @Test
    fun aFileWithOnlyThemesLeavesSettingsAlone() {
        val c = current.copy(use24Hour = true, favorites = setOf(otherBuiltIn, "custom:gone"))
        val out = BackupRestore.restore(c, emptyList(), BackupContents(null, listOf(theme("x"))))
        assertTrue(out.settings.use24Hour)
        assertEquals(setOf(otherBuiltIn), out.settings.favorites)
        assertEquals(c.themeId, out.settings.themeId)
    }

    @Test
    fun restoringTheSameFileTwiceChangesNothingTheSecondTime() {
        val backup = BackupContents(AppSettings(use24Hour = true), listOf(theme("a"), theme("b")))
        val first = BackupRestore.restore(current, emptyList(), backup)
        val second = BackupRestore.restore(first.settings, first.themes, backup)
        assertEquals(first.settings, second.settings)
        assertEquals(first.themes, second.themes)
        assertEquals(0, second.themesAdded)
        assertEquals(2, second.themesUpdated)
    }

    @Test
    fun summaryDescribesWhatHappened() {
        assertEquals("Backup restored.", RestoreOutcome(current, emptyList(), 0, 0, 0).summary())
        assertEquals("Backup restored: 1 theme added.", RestoreOutcome(current, emptyList(), 1, 0, 0).summary())
        assertEquals(
            "Backup restored: 3 themes added, 2 updated, 1 skipped (limit of 100 reached).",
            RestoreOutcome(current, emptyList(), 3, 2, 1).summary(),
        )
    }

    @Test
    fun withoutPhotoNeverThrowsAndAlwaysReturnsAColourTheme() {
        val t = BackupRestore.withoutPhoto(theme("q", photo = "a.jpg"))
        assertNull(t.photoFile)
        assertEquals(BackgroundKind.COLOR, t.background)
    }
}
