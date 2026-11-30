package com.waffil.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns

/** Android-side helpers for stored document URIs. */
object BookAccess {
    fun displayName(context: Context, uri: Uri): String? =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()

    fun isReadable(context: Context, uri: Uri): Boolean =
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
        } catch (_: Exception) {
            // SecurityException (permission revoked), FileNotFoundException (moved/deleted), etc.
            false
        }
}
