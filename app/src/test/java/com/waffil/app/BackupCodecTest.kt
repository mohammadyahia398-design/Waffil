package com.waffil.app

import com.google.common.truth.Truth.assertThat
import com.waffil.app.data.backup.BackupCodec
import com.waffil.app.data.db.BookEntity
import com.waffil.app.data.db.ReaderMode
import com.waffil.app.data.settings.Settings
import org.junit.Test

class BackupCodecTest {
    private fun book(id: Long, title: String, uri: String = "content://$id", page: Int = 0, read: Long? = null, fav: Boolean = false, cat: String? = null) =
        BookEntity(id = id, uri = uri, title = title, format = "cbz", lastPage = page, lastReadAt = read, favorite = fav, category = cat, addedAt = 1)

    @Test
    fun roundTripKeepsEverything() {
        val books = listOf(book(1, "Solo", page = 4, read = 99, fav = true, cat = "Manhwa"), book(2, "Berserk"))
        val settings = Settings(defaultReaderMode = ReaderMode.WEBTOON, keepScreenOn = false)
        val decoded = BackupCodec.decode(BackupCodec.encode(books, settings))
        assertThat(decoded.settings).isEqualTo(settings)
        assertThat(decoded.books.map { it.title }).containsExactly("Solo", "Berserk").inOrder()
        assertThat(decoded.books[0].lastPage).isEqualTo(4)
        assertThat(decoded.books[0].category).isEqualTo("Manhwa")
        assertThat(decoded.books[1].lastReadAt).isNull()
    }

    @Test
    fun restoreMatchesByTitleWhenUriChanged() {
        val backup = BackupCodec.decode(BackupCodec.encode(listOf(book(1, "Solo", uri = "content://old", page = 8, read = 50, cat = "Manhwa")), Settings())).books
        val existing = listOf(book(7, "solo", uri = "content://new", page = 1, read = 10))
        val plan = BackupCodec.planRestore(existing, backup)
        assertThat(plan.skipped).isEqualTo(0)
        assertThat(plan.updates.single().id).isEqualTo(7)
        assertThat(plan.updates.single().lastPage).isEqualTo(8)
        assertThat(plan.updates.single().category).isEqualTo("Manhwa")
    }

    @Test
    fun restoreKeepsNewerLocalProgressAndSkipsUnknownTitles() {
        val backup = BackupCodec.decode(BackupCodec.encode(listOf(book(1, "Solo", page = 2, read = 10), book(2, "Gone")), Settings())).books
        val plan = BackupCodec.planRestore(listOf(book(5, "Solo", uri = "content://x", page = 9, read = 500)), backup)
        assertThat(plan.updates.single().lastPage).isEqualTo(9)
        assertThat(plan.skipped).isEqualTo(1)
    }
}
