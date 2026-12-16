package com.simbuild.lumora.ui.screens

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.simbuild.lumora.ui.SectionCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException

/** What the backup section needs from the app; implemented in MainActivity on top of the repository. */
interface BackupActions {
    /** The backup file text for the current settings and themes. */
    suspend fun export(): String

    /** Null when [text] is a usable backup, otherwise a message to show the user. */
    fun check(text: String): String?

    /** Restores [text] (already accepted by [check]) and returns a message to show the user. */
    suspend fun restore(text: String): String
}

private const val MAX_BYTES = 2_000_000

/**
 * Save the settings and custom themes to a file the user picks, or restore from one. The system
 * file picker is used, so Lumora needs no storage permission. Restoring asks for confirmation first.
 */
@Composable
internal fun BackupSection(actions: BackupActions) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<String?>(null) }

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                val message = try {
                    val text = actions.export()
                    withContext(Dispatchers.IO) { writeText(context, uri, text) }
                    "Backup saved."
                } catch (_: Exception) {
                    "Could not save the backup."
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
                    toast("That file is too large to be a Lumora backup.")
                    return@launch
                }
                val problem = actions.check(text)
                if (problem != null) toast(problem) else pending = text
            }
        }
    }

    SectionCard("Backup and restore") {
        Text(
            "Save your clock settings and custom themes to a file, or restore them from one. " +
                "Photos, notification previews and charging automation are not included, so nothing is switched on by a file.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { exportLauncher.launch("lumora-backup.json") }) { Text("Save backup") }
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) { Text("Restore backup") }
        }
    }

    pending?.let { text ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Restore this backup?") },
            text = {
                Text(
                    "Your clock settings are replaced by the ones in the file and its custom themes are added to yours. " +
                        "Notification previews, charging automation and photos stay as they are.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    scope.launch { toast(actions.restore(text)) }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } },
        )
    }
}

private fun writeText(context: Context, uri: Uri, text: String) {
    val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot open the file")
    output.use { it.write(text.toByteArray(Charsets.UTF_8)) }
}

/** Reads the file as UTF-8 text, or returns null when it is larger than [MAX_BYTES]. */
private fun readText(context: Context, uri: Uri): String? {
    val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open the file")
    return input.use { stream ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        var tooBig = false
        while (!tooBig) {
            val n = stream.read(buffer)
            if (n < 0) break
            total += n
            if (total > MAX_BYTES) tooBig = true else out.write(buffer, 0, n)
        }
        if (tooBig) null else String(out.toByteArray(), Charsets.UTF_8)
    }
}
