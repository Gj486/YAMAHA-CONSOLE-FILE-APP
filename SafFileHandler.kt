package com.yamahatool.data

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** All file I/O goes through SAF URIs, so USB-OTG drives work with no storage permission. */
class SafFileHandler(private val resolver: ContentResolver) {

    suspend fun readBytes(uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        resolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Cannot open $uri")
    }

    suspend fun writeBytes(uri: Uri, data: ByteArray) = withContext(Dispatchers.IO) {
        // "wt" = write + truncate; plain "w" can leave stale trailing bytes on some providers.
        resolver.openOutputStream(uri, "wt")?.use { it.write(data); it.flush() } ?: error("Cannot write $uri")
    }

    fun displayName(uri: Uri): String = try {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: uri.lastPathSegment.orEmpty()
    } catch (e: Exception) { uri.lastPathSegment.orEmpty() }

    fun persist(uri: Uri) {
        try {
            resolver.takePersistableUriPermission(uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        } catch (_: Exception) { /* provider doesn't support persistence; fine for this session */ }
    }
}
