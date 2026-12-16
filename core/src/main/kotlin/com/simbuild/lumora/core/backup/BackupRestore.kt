package com.simbuild.lumora.core.backup

import com.simbuild.lumora.core.settings.AppSettings
import com.simbuild.lumora.core.theme.BackgroundKind
import com.simbuild.lumora.core.theme.CustomTheme
import com.simbuild.lumora.core.theme.CustomThemes
import com.simbuild.lumora.core.theme.ThemeCatalog

/**
 * What a backup file holds. [settings] is null when the file contained only themes; the
 * current settings are then left alone.
 */
data class BackupContents(val settings: AppSettings?, val themes: List<CustomTheme>)

/** The result of a restore: the new state to store, plus counts for the message shown to the user. */
data class RestoreOutcome(
    val settings: AppSettings,
    val themes: List<CustomTheme>,
    val themesAdded: Int,
    val themesUpdated: Int,
    val themesSkipped: Int,
) {
    /** One short sentence for a toast. */
    fun summary(): String {
        val parts = ArrayList<String>()
        if (themesAdded > 0) parts += "$themesAdded theme${if (themesAdded == 1) "" else "s"} added"
        if (themesUpdated > 0) parts += "$themesUpdated updated"
        if (themesSkipped > 0) parts += "$themesSkipped skipped (limit of ${CustomThemes.MAX_THEMES} reached)"
        return if (parts.isEmpty()) "Backup restored." else "Backup restored: ${parts.joinToString(", ")}."
    }
}

/**
 * Pure merge of a backup into the current state; no storage, no JSON.
 *
 * Rules:
 * - Photos are never part of a backup (they live in private storage), so a restored theme never
 *   references one. If a theme with the same id already exists here and has a photo, that photo is kept.
 * - Opt-in features are never switched by a file: notification previews (and their app list),
 *   charging automation and the first-launch flag keep their current values. The user turns
 *   those on themselves.
 * - Saved themes are merged by id, so themes made after the backup are not deleted.
 */
object BackupRestore {
    /** The theme as stored in a backup: no photo background. */
    fun withoutPhoto(theme: CustomTheme): CustomTheme =
        theme.copy(background = BackgroundKind.COLOR, photoFile = null).sanitized()

    fun restore(current: AppSettings, currentThemes: List<CustomTheme>, backup: BackupContents): RestoreOutcome {
        var themes = currentThemes
        var added = 0
        var updated = 0
        var skipped = 0
        for (incoming in backup.themes) {
            val clean = withoutPhoto(incoming)
            val existing = themes.firstOrNull { it.id == clean.id }
            val merged = if (existing?.photoFile != null) {
                clean.copy(background = existing.background, photoFile = existing.photoFile)
            } else {
                clean
            }
            val next = CustomThemes.upsert(themes, merged)
            when {
                existing != null -> updated++
                next.size == themes.size -> skipped++
                else -> added++
            }
            themes = next
        }

        val ids = themes.map { it.id }.toSet()
        fun known(id: String) = ThemeCatalog.byId(id) != null || id in ids

        val source = backup.settings ?: return RestoreOutcome(
            settings = current.copy(favorites = current.favorites.filter { known(it) }.toSet()),
            themes = themes,
            themesAdded = added,
            themesUpdated = updated,
            themesSkipped = skipped,
        )
        val settings = source.copy(
            themeId = if (known(source.themeId)) source.themeId else current.themeId,
            favorites = source.favorites.filter { known(it) }.toSet(),
            preview = current.preview,
            chargingAutomation = current.chargingAutomation,
            chargingEnd = current.chargingEnd,
            onboardingDone = current.onboardingDone,
        )
        return RestoreOutcome(settings, themes, added, updated, skipped)
    }
}
