package com.yamahatool.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream

class SafFileHandler(private val context: Context) {
    companion object {
        const val MAX_SIZE_BYTES = 64L * 1024L * 1024L
        const val TOO_LARGE_MSG = "File exceeds 64 MB limit"
    }

    data class OpenedFile(val uri: Uri, val displayName: String, val size: Long, val bytes: ByteArray)

    suspend fun readUri(uri: Uri): OpenedFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        try { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        catch (_: SecurityException) { }
        val name = queryDisplayName(resolver, uri) ?: "unknown"
        val size = querySize(resolver, uri) ?: -1L
        if (size > MAX_SIZE_BYTES) throw IllegalStateException(TOO_LARGE_MSG)
        val bytes = resolver.openInputStream(uri)?.use { it.readAll(MAX_SIZE_BYTES.toInt()) }
            ?: throw IllegalStateException("Cannot open input stream")
        OpenedFile(uri, name, size.coerceAtLeast(bytes.size.toLong()), bytes)
    }

    suspend fun writeUri(uri: Uri, bytes: ByteArray): Unit = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        try { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        catch (_: SecurityException) { }
        resolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
            ?: throw IllegalStateException("Cannot open output stream")
    }

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return it.getString(idx)
            }
        }
        return null
    }

    private fun querySize(resolver: ContentResolver, uri: Uri): Long? {
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && !it.isNull(idx)) return it.getLong(idx)
            }
        }
        return null
    }

    private fun InputStream.readAll(limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        var total = 0
        while (true) {
            val n = read(buf); if (n < 0) break
            total += n; if (total > limit) throw IllegalStateException(TOO_LARGE_MSG)
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
