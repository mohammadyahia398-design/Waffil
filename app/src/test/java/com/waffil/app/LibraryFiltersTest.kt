package com.waffil.app

import com.google.common.truth.Truth.assertThat
import com.waffil.app.data.db.BookEntity
import com.waffil.app.ui.library.CategoryFilter
import com.waffil.app.ui.library.SortOrder
import com.waffil.app.ui.library.applyLibraryFilters
import org.junit.Test

class LibraryFiltersTest {
    private fun book(id: Long, title: String, added: Long, read: Long? = null, fav: Boolean = false, cat: String? = null) =
        BookEntity(id = id, uri = "content://$id", title = title, format = "cbz", addedAt = added, lastReadAt = read, favorite = fav, category = cat)

    private val books = listOf(
        book(1, "Solo Vol 10", added = 1, read = 50, cat = "Manhwa"),
        book(2, "Solo Vol 2", added = 3, fav = true),
        book(3, "Berserk", added = 2, cat = "Manga"),
    )

    @Test
    fun searchIsCaseInsensitive() {
        val result = applyLibraryFilters(books, "solo", CategoryFilter.All, SortOrder.TITLE)
        assertThat(result.map { it.id }).containsExactly(2L, 1L).inOrder()
    }

    @Test
    fun filtersByCategoryAndFavorites() {
        assertThat(applyLibraryFilters(books, "", CategoryFilter.Named("Manga"), SortOrder.ADDED).map { it.id }).containsExactly(3L)
        assertThat(applyLibraryFilters(books, "", CategoryFilter.Favorites, SortOrder.ADDED).map { it.id }).containsExactly(2L)
    }

    @Test
    fun recentSortUsesLastReadOrAddedDate() {
        val result = applyLibraryFilters(books, "", CategoryFilter.All, SortOrder.RECENT)
        assertThat(result.map { it.id }).containsExactly(1L, 2L, 3L).inOrder()
    }

    @Test
    fun progressIsClamped() {
        assertThat(book(9, "x", 0).copy(pageCount = 11, lastPage = 5).progress).isEqualTo(0.5f)
        assertThat(book(9, "x", 0).progress).isEqualTo(0f)
    }
}
