package com.waffil.app

import com.google.common.truth.Truth.assertThat
import com.waffil.app.data.db.ChapterEntity
import com.waffil.app.data.db.DownloadEntity
import com.waffil.app.data.db.DownloadStatus
import com.waffil.app.data.remote.ONLINE_FORMAT
import com.waffil.app.ui.manga.DownloadScope
import com.waffil.app.ui.manga.chaptersToDownload
import org.junit.Test

class DownloadSelectionTest {
    private fun ch(id: Long, index: Int, read: Boolean = false, format: String = ONLINE_FORMAT) =
        ChapterEntity(id = id, mangaId = 1, uri = "u$id", name = "Ch $id", format = format, sortIndex = index, read = read, addedAt = 0)

    private fun dl(id: Long, status: DownloadStatus) =
        DownloadEntity(chapterId = id, mangaId = 1, status = status.name, queuedAt = 0)

    private val chapters = listOf(ch(3, 2), ch(1, 0, read = true), ch(2, 1), ch(4, 3), ch(5, 4))

    @Test
    fun nextUnreadTakesTheFirstUnreadInReadingOrder() {
        val ids = chaptersToDownload(chapters, DownloadScope.NextUnread(2), emptyMap()).map { it.id }
        assertThat(ids).containsExactly(2L, 3L).inOrder()
    }

    @Test
    fun nextUnreadSkipsChaptersAlreadySavedOrWaiting() {
        val downloads = mapOf(2L to dl(2, DownloadStatus.DONE), 3L to dl(3, DownloadStatus.QUEUED))
        val ids = chaptersToDownload(chapters, DownloadScope.NextUnread(2), downloads).map { it.id }
        assertThat(ids).containsExactly(4L, 5L).inOrder()
    }

    @Test
    fun allUnreadLeavesReadChaptersOut() {
        val ids = chaptersToDownload(chapters, DownloadScope.AllUnread, emptyMap()).map { it.id }
        assertThat(ids).containsExactly(2L, 3L, 4L, 5L).inOrder()
    }

    @Test
    fun allIncludesReadChapters() {
        val ids = chaptersToDownload(chapters, DownloadScope.All, emptyMap()).map { it.id }
        assertThat(ids).containsExactly(1L, 2L, 3L, 4L, 5L).inOrder()
    }

    @Test
    fun fromHereStartsAtTheChosenChapter() {
        val ids = chaptersToDownload(chapters, DownloadScope.From(ch(3, 2)), emptyMap()).map { it.id }
        assertThat(ids).containsExactly(3L, 4L, 5L).inOrder()
    }

    @Test
    fun failedAndPausedChaptersAreQueuedAgain() {
        val downloads = mapOf(2L to dl(2, DownloadStatus.FAILED), 3L to dl(3, DownloadStatus.PAUSED))
        val ids = chaptersToDownload(chapters, DownloadScope.NextUnread(2), downloads).map { it.id }
        assertThat(ids).containsExactly(2L, 3L).inOrder()
    }

    @Test
    fun localChaptersAreNeverDownloaded() {
        val local = listOf(ch(1, 0, format = "cbz"), ch(2, 1))
        assertThat(chaptersToDownload(local, DownloadScope.All, emptyMap()).map { it.id }).containsExactly(2L)
        assertThat(chaptersToDownload(local, DownloadScope.Only(ch(1, 0, format = "cbz")), emptyMap())).isEmpty()
    }

    @Test
    fun nextUnreadWithZeroCountIsEmpty() {
        assertThat(chaptersToDownload(chapters, DownloadScope.NextUnread(0), emptyMap())).isEmpty()
    }
}
