package com.simbuild.lumora.core.theme

/**
 * Pure rules for adding a theme that came from a file, and for naming the file a theme is saved to.
 * No storage and no JSON here, so they can be tested without Android.
 */
object ThemeImport {
    private const val MAX_SLUG = 30

    /**
     * Adds [incoming] to [list] as a **new** theme: it always gets a fresh id (so it can never
     * overwrite a theme you already have, even when the same file is imported twice), is not a
     * favourite, and has no photo (photos stay on the device they were taken on).
     * Returns null when the list already holds [CustomThemes.MAX_THEMES] themes.
     */
    fun add(list: List<CustomTheme>, incoming: CustomTheme): List<CustomTheme>? {
        if (list.size >= CustomThemes.MAX_THEMES) return null
        val theme = incoming.copy(
            id = CustomTheme.newId(),
            favorite = false,
            background = BackgroundKind.COLOR,
            photoFile = null,
        ).sanitized()
        return list + theme
    }

    // Letters and digits of any script, plus combining marks: without the marks, scripts such as
    // Tamil or Hindi would be cut apart at every vowel sign.
    private fun isNameChar(c: Char): Boolean {
        if (c.isLetterOrDigit()) return true
        val type = Character.getType(c)
        return type == Character.NON_SPACING_MARK.toInt() || type == Character.COMBINING_SPACING_MARK.toInt()
    }

    /** A safe file name for [theme], such as `lumora-theme-night-blue.json`. */
    fun fileName(theme: CustomTheme): String {
        val slug = theme.name.lowercase()
            .map { if (isNameChar(it)) it else '-' }
            .joinToString("")
            .replace(Regex("-+"), "-")
            .trim('-')
            .take(MAX_SLUG)
            .trim('-')
        return "lumora-theme-${slug.ifEmpty { "theme" }}.json"
    }
}
