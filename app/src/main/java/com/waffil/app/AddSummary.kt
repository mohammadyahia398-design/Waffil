package com.waffil.app

/** Pure helper that builds the message shown after files are picked. */
object AddSummary {
    fun message(added: Int, skipped: Int, persistFailed: Boolean): String? = when {
        persistFailed -> "Added, but this location may need to be re-added after a restart."
        skipped > 0 && added == 0 -> "Unsupported file type. Use CBZ, CBR, CB7, ZIP, RAR or PDF."
        skipped > 0 -> "$added added, $skipped skipped (unsupported type)."
        else -> null
    }
}
