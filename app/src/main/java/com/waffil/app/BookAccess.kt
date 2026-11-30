package com.waffil.app

import android.content.Context
import android.net.Uri

/** Android-side checks for whether a stored document URI can still be read. */
object BookAccess {
    fun isReadable(context: Context, uri: Uri): Boolean =
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
        } catch (_: Exception) {
            // SecurityException (permission revoked), FileNotFoundException (moved/deleted), etc.
            false
        }
}
