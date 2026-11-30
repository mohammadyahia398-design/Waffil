package com.waffil.app

import com.google.common.truth.Truth.assertThat
import com.waffil.app.data.db.DownloadEntity
import com.waffil.app.data.db.DownloadStatus
import com.waffil.app.data.downloads.formatBytes
import com.waffil.app.data.remote.DONE_MARKER
import com.waffil.app.data.remote.DownloadedPageSource
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DownloadStorageTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun formatsSizes() {
        assertThat(formatBytes(0)).isEqualTo("0 B")
        assertThat(formatBytes(1023)).isEqualTo("1023 B")
        assertThat(formatBytes(1536)).isEqualTo("1.5 KB")
        assertThat(formatBytes(5L * 1024 * 1024)).isEqualTo("5.0 MB")
        assertThat(formatBytes(3L * 1024 * 1024 * 1024)).isEqualTo("3.0 GB")
    }

    @Test
    fun openedOnlyWhenTheChapterWasFullyDownloaded() {
        val dir = tmp.newFolder("chapter")
        assertThat(DownloadedPageSource.open(dir, Dispatchers.Unconfined)).isNull()

        File(dir, "0").writeBytes(byteArrayOf(1))
        File(dir, "1").writeBytes(byteArrayOf(1))
        assertThat(DownloadedPageSource.open(dir, Dispatchers.Unconfined)).isNull() // no marker: partial download

        File(dir, DONE_MARKER).writeText("2")
        assertThat(DownloadedPageSource.open(dir, Dispatchers.Unconfined)?.pageCount).isEqualTo(2)
    }

    @Test
    fun brokenMarkersAreIgnored() {
        val dir = tmp.newFolder("broken")
        File(dir, "0").writeBytes(byteArrayOf(1))
        File(dir, DONE_MARKER).writeText("not a number")
        assertThat(DownloadedPageSource.open(dir, Dispatchers.Unconfined)).isNull()
        File(dir, DONE_MARKER).writeText("0")
        assertThat(DownloadedPageSource.open(dir, Dispatchers.Unconfined)).isNull()
    }

    @Test
    fun downloadProgressAndStatus() {
        val row = DownloadEntity(chapterId = 1, mangaId = 1, status = "DOWNLOADING", totalPages = 20, donePages = 5, queuedAt = 0)
        assertThat(row.state).isEqualTo(DownloadStatus.DOWNLOADING)
        assertThat(row.progress).isWithin(0.001f).of(0.25f)
        assertThat(row.copy(totalPages = 0).progress).isEqualTo(0f)
        assertThat(row.copy(status = "garbage").state).isEqualTo(DownloadStatus.FAILED)
    }
}
