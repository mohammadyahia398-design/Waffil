package com.waffil.app

import com.google.common.truth.Truth.assertThat
import com.waffil.app.data.backup.BackupCodec
import com.waffil.app.data.db.ChapterEntity
import com.waffil.app.data.db.ComicType
import com.waffil.app.data.db.MangaEntity
import com.waffil.app.data.db.ReaderMode
import com.waffil.app.data.settings.Settings
import org.junit.Test

class BackupCodecTest {
    private fun manga(id: Long, title: String, url: String = "content://m$id", fav: Boolean = false, cat: String? = null, type: ComicType = ComicType.MANGA) =
        MangaEntity(id = id, url = url, title = title, favorite = fav, category = cat, type = type.name, addedAt = 1)

    private fun chapter(id: Long, mangaId: Long, name: String, uri: String = "content://c$id", page: Int = 0, at: Long? = null, read: Boolean = false) =
        ChapterEntity(id = id, mangaId = mangaId, uri = uri, name = name, format = "cbz", lastPage = page, lastReadAt = at, read = read, addedAt = 1)

    @Test
    fun roundTripKeepsEverything() {
        val settings = Settings(defaultReaderMode = ReaderMode.WEBTOON, keepScreenOn = false)
        val json = BackupCodec.encode(
            listOf(manga(1, "Solo", fav = true, cat = "Manhwa"), manga(2, "Berserk")),
            listOf(chapter(10, 1, "Ch 1", page = 4, at = 99, read = true), chapter(11, 1, "Ch 2")),
            settings,
        )
        val decoded = BackupCodec.decode(json)
        assertThat(decoded.settings).isEqualTo(settings)
        assertThat(decoded.manga.map { it.title }).containsExactly("Solo", "Berserk").inOrder()
        assertThat(decoded.manga[0].category).isEqualTo("Manhwa")
        assertThat(decoded.manga[0].chapters.map { it.name }).containsExactly("Ch 1", "Ch 2").inOrder()
        assertThat(decoded.manga[0].chapters[0].read).isTrue()
        assertThat(decoded.manga[0].chapters[1].lastReadAt).isNull()
        assertThat(decoded.manga[1].chapters).isEmpty()
    }

    @Test
    fun restoreMatchesByTitleAndChapterNameWhenUrisChanged() {
        val backup = BackupCodec.decode(
            BackupCodec.encode(listOf(manga(1, "Solo", cat = "Manhwa")), listOf(chapter(10, 1, "Ch 1", page = 8, at = 50)), Settings())
        ).manga
        val plan = BackupCodec.planRestore(
            listOf(manga(7, "solo", url = "content://new")),
            listOf(chapter(70, 7, "ch 1", uri = "content://new/1", page = 1, at = 10)),
            backup,
        )
        assertThat(plan.skipped).isEqualTo(0)
        assertThat(plan.manga.single().category).isEqualTo("Manhwa")
        assertThat(plan.chapters.single().id).isEqualTo(70)
        assertThat(plan.chapters.single().lastPage).isEqualTo(8)
    }

    @Test
    fun restoreKeepsNewerLocalProgressAndSkipsUnknownTitles() {
        val backup = BackupCodec.decode(
            BackupCodec.encode(listOf(manga(1, "Solo"), manga(2, "Gone")), listOf(chapter(10, 1, "Ch 1", page = 2, at = 10)), Settings())
        ).manga
        val plan = BackupCodec.planRestore(listOf(manga(5, "Solo", url = "x")), listOf(chapter(50, 5, "Ch 1", uri = "y", page = 9, at = 500)), backup)
        assertThat(plan.chapters.single().lastPage).isEqualTo(9)
        assertThat(plan.skipped).isEqualTo(1)
    }

    @Test
    fun version1BackupsBecomeSingleChapterTitles() {
        val v1 = """
            {"version":1,"settings":{"defaultReaderMode":"PAGED_LTR","keepScreenOn":true},
             "books":[{"uri":"content://a","title":"Solo","format":"cbz","lastPage":3,"lastReadAt":20,"readerMode":"PAGED_RTL","category":null,"favorite":true}]}
        """.trimIndent()
        val decoded = BackupCodec.decode(v1)
        assertThat(decoded.settings.defaultReaderMode).isEqualTo(ReaderMode.PAGED_LTR)
        val m = decoded.manga.single()
        assertThat(m.url).isEqualTo("content://a")
        assertThat(m.favorite).isTrue()
        assertThat(m.category).isNull()
        assertThat(m.chapters.single().lastPage).isEqualTo(3)
        val plan = BackupCodec.planRestore(listOf(manga(1, "Solo", url = "content://a")), listOf(chapter(1, 1, "Solo", uri = "content://a")), decoded.manga)
        assertThat(plan.chapters.single().lastPage).isEqualTo(3)
    }

    @Test
    fun typeIsSavedAndRestored() {
        val backup = BackupCodec.decode(
            BackupCodec.encode(listOf(manga(1, "Solo", type = ComicType.MANHWA)), emptyList(), Settings())
        ).manga
        assertThat(backup.single().type).isEqualTo("MANHWA")
        val plan = BackupCodec.planRestore(listOf(manga(4, "Solo")), emptyList(), backup)
        assertThat(plan.manga.single().type).isEqualTo("MANHWA")
    }

    @Test
    fun backupWithoutTypeKeepsCurrentTab() {
        val v2 = """
            {"version":2,"settings":{},"manga":[{"url":"content://a","title":"Solo","favorite":false,"category":null,"readerMode":"WEBTOON","chapters":[]}]}
        """.trimIndent()
        val backup = BackupCodec.decode(v2).manga
        assertThat(backup.single().type).isNull()
        val plan = BackupCodec.planRestore(listOf(manga(4, "Solo", url = "content://a", type = ComicType.MANHUA)), emptyList(), backup)
        assertThat(plan.manga.single().type).isEqualTo("MANHUA")
    }
}
