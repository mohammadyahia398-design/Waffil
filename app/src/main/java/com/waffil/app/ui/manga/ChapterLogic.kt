package com.waffil.app.ui.manga

import com.waffil.app.data.db.ChapterEntity

/**
 * What "Continue" opens: the unread chapter read most recently, otherwise the first unread
 * chapter in reading order, otherwise the first chapter.
 */
fun nextChapterToRead(chapters: List<ChapterEntity>): ChapterEntity? {
    val ordered = chapters.sortedBy { it.sortIndex }
    return ordered.filter { !it.read && it.lastReadAt != null }.maxByOrNull { it.lastReadAt ?: 0L }
        ?: ordered.firstOrNull { !it.read }
        ?: ordered.firstOrNull()
}

fun displayChapters(chapters: List<ChapterEntity>, descending: Boolean): List<ChapterEntity> =
    if (descending) chapters.sortedByDescending { it.sortIndex } else chapters.sortedBy { it.sortIndex }
