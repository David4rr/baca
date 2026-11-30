package com.baca.nativeapp.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.util.UUID

object UriFileBridge {
    fun copyToTempFile(context: Context, uri: Uri): Pair<File, String> {
        val rawName = queryFileName(context, uri)
            ?.substringAfterLast('/')
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: error("Nama berkas tidak terbaca dari URI")
        val extFromName = rawName.substringAfterLast('.', "").lowercase()
        val ext = when {
            extFromName == "epub" || extFromName == "pdf" -> extFromName
            else -> when (context.contentResolver.getType(uri)?.lowercase()) {
                "application/pdf" -> "pdf"
                "application/epub+zip" -> "epub"
                else -> error("Format berkas harus EPUB atau PDF (ditemukan: $rawName)")
            }
        }
        val name = if (extFromName == ext) rawName else "$rawName.$ext"
        val temp = File(context.cacheDir, "import_${UUID.randomUUID()}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            temp.outputStream().use { output -> input.copyTo(output, bufferSize = 8192) }
        } ?: error("Berkas tidak dapat dibaca")
        return temp to name
    }

    fun readText(context: Context, uri: Uri): String =
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: error("Berkas kosong")

    fun writeText(context: Context, uri: Uri, text: String) {
        context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
            ?: error("Tidak dapat menulis ke berkas tujuan")
    }

    private fun queryFileName(context: Context, uri: Uri): String? {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) return cursor.getString(idx)
        }
        return uri.lastPathSegment
    }
}
