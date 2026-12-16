package com.simbuild.lumora.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.simbuild.lumora.core.theme.CustomTheme
import com.simbuild.lumora.core.theme.ThemeImport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What exporting and importing one theme needs from the app; implemented in MainActivity. */
interface ThemeShareActions {
    /** The file text for the saved theme [themeId], or null when it no longer exists. */
    suspend fun export(themeId: String): String?

    /** Null when [text] is a usable theme file, otherwise a message to show the user. */
    fun check(text: String): String?

    /** Adds the theme in [text] (already accepted by [check]) as a new theme and returns a message for the user. */
    suspend fun import(text: String): String
}

internal class ThemeFileActions(
    val export: (CustomTheme) -> Unit,
    val import: () -> Unit,
)

/**
 * Launchers for the system file picker: save one theme to a file, or add one from a file. The
 * picker means Lumora needs no storage permission. An imported theme is always added as a new
 * theme, never over an existing one.
 */
@Composable
internal fun rememberThemeFileActions(actions: ThemeShareActions): ThemeFileActions {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exporting by rememberSaveable { mutableStateOf<String?>(null) }

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val id = exporting
        exporting = null
        if (uri != null && id != null) {
            scope.launch {
                val message = try {
                    val text = actions.export(id)
                    if (text == null) {
                        "That theme no longer exists."
                    } else {
                        withContext(Dispatchers.IO) { writeText(context, uri, text) }
                        "Theme saved."
                    }
                } catch (_: Exception) {
                    "Could not save the theme."
                }
                toast(message)
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val text = try {
                    withContext(Dispatchers.IO) { readText(context, uri) }
                } catch (_: Exception) {
                    toast("Could not read that file.")
                    return@launch
                }
                if (text == null) {
                    toast("That file is too large to be a Lumora theme.")
                    return@launch
                }
                toast(actions.check(text) ?: actions.import(text))
            }
        }
    }

    return remember(exportLauncher, importLauncher) {
        ThemeFileActions(
            export = { theme ->
                exporting = theme.id
                exportLauncher.launch(ThemeImport.fileName(theme))
            },
            import = { importLauncher.launch(arrayOf("*/*")) },
        )
    }
}
