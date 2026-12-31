package com.eggfine.hypergo.ui.share

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID

/**
 * Hands out the packages that the user has chosen to share, and nothing else. An installed package is read where it is, without
 * a copy. The provider is not exported: another app only gets to the one address it was given, and only to read.
 */
class AppFileProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): MatrixCursor {
        val file = findFile(uri)
        val columns = (projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE))
            .filter { it == OpenableColumns.DISPLAY_NAME || it == OpenableColumns.SIZE }
        return MatrixCursor(columns.toTypedArray(), 1).apply {
            if (file != null) addRow(columns.map { if (it == OpenableColumns.SIZE) file.length() else uri.lastPathSegment })
        }
    }

    override fun getType(uri: Uri): String = typeOf(uri.lastPathSegment.orEmpty())

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("read only")
        val file = findFile(uri) ?: throw FileNotFoundException("not shared, or no longer")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private fun findFile(uri: Uri): File? {
        val key = uri.pathSegments.takeIf { it.size == 2 }?.first() ?: return null
        return shelf(requireNotNull(context)).getString(key, null)?.let { File(it.substringAfter('\n')) }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = throw UnsupportedOperationException()

    companion object {
        private const val SHELF = "shared_apps"

        /** Someone may still be sending an older one. */
        private const val KEPT = 20

        fun typeOf(name: String): String =
            if (name.endsWith(".apk")) "application/vnd.android.package-archive" else "application/octet-stream"

        private fun shelf(context: Context): SharedPreferences = context.getSharedPreferences(SHELF, Context.MODE_PRIVATE)

        /** An address for [file] under [name], which also holds after HyperGO has been closed. */
        fun addressOf(context: Context, file: File, name: String): Uri {
            val shelf = shelf(context)
            val key = UUID.randomUUID().toString()
            val old = shelf.all.entries.sortedByDescending { (it.value as? String)?.substringBefore('\n')?.toLongOrNull() ?: 0 }.drop(KEPT - 1)
            shelf.edit().apply { old.forEach { remove(it.key) } }.putString(key, "${System.currentTimeMillis()}\n${file.path}").apply()
            return Uri.Builder().scheme("content").authority("${context.packageName}.apps").appendPath(key).appendPath(name).build()
        }
    }
}
