package com.simbuild.lumora.core.theme

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * The file a single custom theme is exported to and imported from: one JSON document holding the
 * theme's look. Photos are not part of it (they stay on the device), and decoding never throws:
 * a bad file gives [Decoded.Failed] with a message that can be shown to the user. Fields that are
 * missing or invalid fall back to defaults through the same tolerant decoder the app uses for its
 * own saved themes.
 */
object ThemeShareCodec {
    const val FORMAT = "lumora-theme"
    const val VERSION = 1

    /** Larger inputs are rejected before parsing. A real theme file is a kilobyte or two. */
    const val MAX_CHARS = 200_000

    enum class Problem(val message: String) {
        EMPTY("That file is empty."),
        TOO_LARGE("That file is too large to be a Lumora theme."),
        NOT_JSON("That file is not a Lumora theme (it is not valid JSON)."),
        NOT_A_THEME("That file is not a Lumora theme."),
        NEWER_VERSION("That theme was made by a newer version of Lumora. Update the app and try again."),
        INVALID_THEME("That file does not contain a usable theme."),
    }

    sealed interface Decoded {
        data class Ok(val theme: CustomTheme) : Decoded

        data class Failed(val problem: Problem) : Decoded
    }

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(theme: CustomTheme): String {
        val clean = withoutPhoto(theme)
        val themeObject = json.parseToJsonElement(CustomThemeCodec.encode(listOf(clean)))
            .jsonObject["themes"]
            .let { it as? JsonArray }
            ?.firstOrNull() as? JsonObject
            ?: JsonObject(emptyMap())
        return buildJsonObject {
            put("format", FORMAT)
            put("version", VERSION)
            put("theme", themeObject)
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
        val obj = root as? JsonObject ?: return Decoded.Failed(Problem.NOT_A_THEME)
        val format = (obj["format"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (format != FORMAT) return Decoded.Failed(Problem.NOT_A_THEME)
        val version = (obj["version"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
            ?: return Decoded.Failed(Problem.NOT_A_THEME)
        if (version < 1) return Decoded.Failed(Problem.NOT_A_THEME)
        if (version > VERSION) return Decoded.Failed(Problem.NEWER_VERSION)

        val themeObject = obj["theme"] as? JsonObject ?: return Decoded.Failed(Problem.INVALID_THEME)
        // Reuse the tolerant theme decoder, which drops a theme it cannot make sense of.
        val wrapped = buildJsonObject {
            put("version", CustomThemeCodec.VERSION)
            put("themes", JsonArray(listOf(themeObject)))
        }.toString()
        val theme = CustomThemeCodec.decode(wrapped).firstOrNull()
            ?: return Decoded.Failed(Problem.INVALID_THEME)
        return Decoded.Ok(withoutPhoto(theme))
    }

    /** The shape of a theme inside a file: a colour background and no photo reference. */
    private fun withoutPhoto(theme: CustomTheme): CustomTheme =
        theme.copy(background = BackgroundKind.COLOR, photoFile = null).sanitized()
}
