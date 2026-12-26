package com.kursbul.app.feature.panel.excel

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.kursbul.core.panel.ExcelRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** A place the person chose in the system's save dialog. */
interface SaveTarget {
    suspend fun write(bytes: ByteArray)
    /** The dialog already made an empty file: removed when nothing comes. */
    suspend fun discard()
}

internal class UriTarget(private val resolver: ContentResolver, private val uri: Uri) : SaveTarget {
    override suspend fun write(bytes: ByteArray) = withContext(Dispatchers.IO) {
        val out = resolver.openOutputStream(uri, "wt") ?: throw IOException("no output stream")
        out.use { it.write(bytes) }
    }

    override suspend fun discard() {
        withContext(Dispatchers.IO) { runCatching { DocumentsContract.deleteDocument(resolver, uri) } }
    }
}

class PickedFile(val name: String, val bytes: ByteArray)

/** The picked file, read at most one byte past the limit, so a too big one is noticed without loading it. */
internal suspend fun readPicked(resolver: ContentResolver, uri: Uri): PickedFile = withContext(Dispatchers.IO) {
    val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }.orEmpty()
    val input = resolver.openInputStream(uri) ?: throw IOException("no input stream")
    val out = java.io.ByteArrayOutputStream()
    input.use {
        val buffer = ByteArray(16 * 1024)
        while (out.size() <= ExcelRules.MAX_BYTES) {
            val n = it.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
        }
    }
    PickedFile(name, out.toByteArray())
}
