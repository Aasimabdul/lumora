package com.simbuild.lumora.core.backup

import com.simbuild.lumora.core.settings.AppSettings
import com.simbuild.lumora.core.settings.RawSettings
import com.simbuild.lumora.core.theme.CustomTheme
import com.simbuild.lumora.core.theme.CustomThemeCodec
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * The backup file: one JSON document with the clock settings and the saved custom themes.
 *
 * What is **not** in it, on purpose: notification-preview settings and their app list, charging
 * automation, the first-launch flag, and photo files. Decoding never throws; a bad file yields
 * [Decoded.Failed] with a reason that can be shown to the user, and a good file with some broken
 * fields or themes yields the usable rest (bad fields fall back to defaults, bad themes are dropped).
 */
object BackupCodec {
    const val FORMAT = "lumora-backup"
    const val VERSION = 1

    /** Larger inputs are rejected before parsing. A real backup is a few kilobytes. */
    const val MAX_CHARS = 1_000_000

    enum class Problem(val message: String) {
        EMPTY("That file is empty."),
        TOO_LARGE("That file is too large to be a Lumora backup."),
        NOT_JSON("That file is not a Lumora backup (it is not valid JSON)."),
        NOT_A_BACKUP("That file is not a Lumora backup."),
        NEWER_VERSION("That backup was made by a newer version of Lumora. Update the app and try again."),
        NO_DATA("That backup contains no settings or themes."),
    }

    sealed interface Decoded {
        /** [themesDropped] counts themes in the file that were invalid, duplicated or over the limit. */
        data class Ok(val contents: BackupContents, val themesDropped: Int) : Decoded

        data class Failed(val problem: Problem) : Decoded
    }

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(settings: AppSettings, themes: List<CustomTheme>): String {
        val themeArray = json.parseToJsonElement(CustomThemeCodec.encode(themes.map { BackupRestore.withoutPhoto(it) }))
            .jsonObject["themes"] as? JsonArray ?: JsonArray(emptyList())
        return buildJsonObject {
            put("format", FORMAT)
            put("version", VERSION)
            put(
                "settings",
                buildJsonObject {
                    put("themeId", settings.themeId)
                    put("use24Hour", settings.use24Hour)
                    put("dateStyle", settings.dateStyle.name)
                    put("showDate", settings.showDate)
                    put("showBattery", settings.showBattery)
                    put("showSeconds", settings.showSeconds)
                    put("burnInShift", settings.burnInShift)
                    put("clockScale", settings.clockScale)
                    put("infoScale", settings.infoScale)
                    put("positionX", settings.positionX)
                    put("positionY", settings.positionY)
                    settings.textColor?.let { put("textColor", it) }
                    put("font", settings.font.name)
                    put("weight", settings.weight.name)
                    put("favorites", JsonArray(settings.favorites.sorted().map { JsonPrimitive(it) }))
                },
            )
            put("themes", themeArray)
        }.toString()
    }

    fun decode(raw: String?): Decoded {
        if (raw.isNullOrBlank()) return Decoded.Failed(Problem.EMPTY)
        if (raw.length > MAX_CHARS) return Decoded.Failed(Problem.TOO_LARGE)
        val root = try {
            json.parseToJsonElement(raw)
        } catch (_: Exception) {
            return Decoded.Failed(Problem.NOT_JSON)
        }
        val obj = root as? JsonObject ?: return Decoded.Failed(Problem.NOT_A_BACKUP)
        if (obj.str("format") != FORMAT) return Decoded.Failed(Problem.NOT_A_BACKUP)
        val version = obj.int("version") ?: return Decoded.Failed(Problem.NOT_A_BACKUP)
        if (version < 1) return Decoded.Failed(Problem.NOT_A_BACKUP)
        if (version > VERSION) return Decoded.Failed(Problem.NEWER_VERSION)

        val settingsObject = obj["settings"] as? JsonObject
        val themeElements = obj["themes"] as? JsonArray
        if (settingsObject == null && themeElements == null) return Decoded.Failed(Problem.NO_DATA)

        val themes = if (themeElements == null) {
            emptyList()
        } else {
            // Reuse the tolerant theme decoder: invalid entries are dropped, valid ones kept.
            val wrapped = buildJsonObject {
                put("version", CustomThemeCodec.VERSION)
                put("themes", themeElements)
            }.toString()
            CustomThemeCodec.decode(wrapped).map { BackupRestore.withoutPhoto(it) }
        }
        val dropped = (themeElements?.size ?: 0) - themes.size
        val settings = settingsObject?.let { AppSettings.fromRaw(it.toRawSettings()) }
        return Decoded.Ok(BackupContents(settings, themes), dropped.coerceAtLeast(0))
    }

    private fun JsonObject.toRawSettings() = RawSettings(
        themeId = str("themeId"),
        use24Hour = bool("use24Hour"),
        dateStyle = str("dateStyle"),
        showDate = bool("showDate"),
        showBattery = bool("showBattery"),
        showSeconds = bool("showSeconds"),
        burnInShift = bool("burnInShift"),
        clockScale = float("clockScale"),
        infoScale = float("infoScale"),
        positionX = float("positionX"),
        positionY = float("positionY"),
        textColor = str("textColor"),
        font = str("font"),
        weight = str("weight"),
        favorites = (this["favorites"] as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
            ?.toSet(),
    )

    // Typed reads that return null for a missing key or a value of the wrong type, never throw.
    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull

    private fun JsonObject.float(key: String): Float? =
        (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.floatOrNull
}
