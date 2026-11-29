package com.waffil.app

import com.google.common.truth.Truth.assertThat
import com.waffil.app.data.db.ChapterEntity
import com.waffil.app.data.source.ChapterNames
import com.waffil.app.ui.manga.displayChapters
import com.waffil.app.ui.manga.nextChapterToRead
import com.waffil.app.ui.reader.startPage
import org.junit.Test

class ChapterLogicTest {
    private fun ch(id: Long, index: Int, read: Boolean = false, at: Long? = null, page: Int = 0) =
        ChapterEntity(id = id, mangaId = 1, uri = "u$id", name = "Ch $id", format = "cbz", sortIndex = index, read = read, lastReadAt = at, lastPage = page, addedAt = 0)

    @Test
    fun continuePrefersChapterInProgress() {
        val list = listOf(ch(1, 0, read = true, at = 5), ch(2, 1), ch(3, 2, at = 9, page = 4))
        assertThat(nextChapterToRead(list)?.id).isEqualTo(3)
    }

    @Test
    fun continueFallsBackToFirstUnreadThenFirst() {
        assertThat(nextChapterToRead(listOf(ch(2, 1), ch(1, 0, read = true)))?.id).isEqualTo(2)
        assertThat(nextChapterToRead(listOf(ch(2, 1, read = true), ch(1, 0, read = true)))?.id).isEqualTo(1)
        assertThat(nextChapterToRead(emptyList())).isNull()
    }

    @Test
    fun sortDirection() {
        val list = listOf(ch(2, 1), ch(1, 0))
        assertThat(displayChapters(list, descending = false).map { it.id }).containsExactly(1L, 2L).inOrder()
        assertThat(displayChapters(list, descending = true).map { it.id }).containsExactly(2L, 1L).inOrder()
    }

    @Test
    fun finishedChaptersRestartFromTheBeginning() {
        assertThat(startPage(ch(1, 0, read = true, page = 9), 10)).isEqualTo(0)
        assertThat(startPage(ch(1, 0, page = 4), 10)).isEqualTo(4)
        assertThat(startPage(ch(1, 0, page = 40), 10)).isEqualTo(9)
        assertThat(startPage(ch(1, 0), 0)).isEqualTo(0)
    }

    @Test
    fun chapterNumbers() {
        assertThat(ChapterNames.parseNumber("Solo Leveling Ch. 12.5.cbz", "Solo Leveling")).isEqualTo(12.5f)
        assertThat(ChapterNames.parseNumber("Kaiju No. 8 - Chapter 3.cbz", "Kaiju No. 8")).isEqualTo(3f)
        assertThat(ChapterNames.parseNumber("Vol 2 - 017.cbr")).isEqualTo(17f)
        assertThat(ChapterNames.parseNumber("Episode 40")).isEqualTo(40f)
        assertThat(ChapterNames.parseNumber("Extra.pdf")).isEqualTo(-1f)
    }

    @Test
    fun chapterFilesAndNaturalOrder() {
        assertThat(ChapterNames.isChapterFile("a.CBZ")).isTrue()
        assertThat(ChapterNames.isChapterFile("cover.jpg")).isFalse()
        assertThat(ChapterNames.stripExtension("Ch 1.cbz")).isEqualTo("Ch 1")
        assertThat(ChapterNames.sortNatural(listOf("Ch 10", "ch 2", "Ch 1"))).containsExactly("Ch 1", "ch 2", "Ch 10").inOrder()
    }
}
