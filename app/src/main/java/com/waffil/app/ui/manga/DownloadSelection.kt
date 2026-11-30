package com.waffil.app.ui.manga

import com.waffil.app.data.db.ChapterEntity
import com.waffil.app.data.db.DownloadEntity
import com.waffil.app.data.db.DownloadStatus
import com.waffil.app.data.remote.ONLINE_FORMAT

/** Which chapters a download button asks for. */
sealed interface DownloadScope {
    data class NextUnread(val count: Int) : DownloadScope
    data object AllUnread : DownloadScope
    data object All : DownloadScope

    /** This chapter and every later one. */
    data class From(val chapter: ChapterEntity) : DownloadScope
    data class Only(val chapter: ChapterEntity) : DownloadScope
}

private val ALREADY_HANDLED = setOf(DownloadStatus.DONE, DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING)

/** Online chapters in reading order that still need downloading; saved and waiting ones are skipped. */
fun chaptersToDownload(
    chapters: List<ChapterEntity>,
    scope: DownloadScope,
    downloads: Map<Long, DownloadEntity>,
): List<ChapterEntity> {
    val ordered = chapters.filter { it.format == ONLINE_FORMAT }.sortedBy { it.sortIndex }
    val pool = when (scope) {
        is DownloadScope.NextUnread, DownloadScope.AllUnread -> ordered.filter { !it.read }
        DownloadScope.All -> ordered
        is DownloadScope.From -> ordered.filter { it.sortIndex >= scope.chapter.sortIndex }
        is DownloadScope.Only -> ordered.filter { it.id == scope.chapter.id }
    }
    val pending = pool.filter { chapter ->
        val state = downloads[chapter.id]?.state
        state == null || state !in ALREADY_HANDLED
    }
    return if (scope is DownloadScope.NextUnread) pending.take(scope.count.coerceAtLeast(0)) else pending
}
