package com.example.musicswitcher.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Copies picked pictures into the app's private storage. Pictures from the system photo picker
 * are only readable temporarily, so we keep our own copy and store its path in the database.
 */
class ImageStore(private val context: Context) {
    private val dir: File get() = File(context.filesDir, "images").apply { mkdirs() }

    /** Returns the absolute path of the copy, or null if copying failed. */
    suspend fun import(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val out = File(dir, UUID.randomUUID().toString())
            context.contentResolver.openInputStream(uri)!!.use { input ->
                out.outputStream().use { input.copyTo(it) }
            }
            out.absolutePath
        }.getOrNull()
    }

    fun delete(path: String?) {
        if (path != null) runCatching { File(path).delete() }
    }
}
