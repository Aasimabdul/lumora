package com.simbuild.lumora.ui.screens

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException

/** Default size limit for files read through the system picker. Real backup and theme files are tiny. */
internal const val MAX_FILE_BYTES = 2_000_000

internal fun writeText(context: Context, uri: Uri, text: String) {
    val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot open the file")
    output.use { it.write(text.toByteArray(Charsets.UTF_8)) }
}

/** Reads the file as UTF-8 text, or returns null when it is larger than [maxBytes]. */
internal fun readText(context: Context, uri: Uri, maxBytes: Int = MAX_FILE_BYTES): String? {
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
            if (total > maxBytes) tooBig = true else out.write(buffer, 0, n)
        }
        if (tooBig) null else String(out.toByteArray(), Charsets.UTF_8)
    }
}
