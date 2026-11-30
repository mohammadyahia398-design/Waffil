package com.waffil.app

/** Pure helper that always produces a readable name for a stored book. */
object BookNames {
    const val FALLBACK = "Local file"

    fun resolve(displayName: String?, lastPathSegment: String?): String =
        displayName?.trim()?.takeIf { it.isNotEmpty() }
            ?: lastPathSegment?.substringAfterLast('/')?.trim()?.takeIf { it.isNotEmpty() }
            ?: FALLBACK
}
