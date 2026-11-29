package com.waffil.app

import com.google.common.truth.Truth.assertThat
import com.waffil.app.data.db.MangaEntity
import com.waffil.app.data.db.MangaWithStats
import com.waffil.app.ui.library.CategoryFilter
import com.waffil.app.ui.library.SortOrder
import com.waffil.app.ui.library.applyLibraryFilters
import org.junit.Test

class LibraryFiltersTest {
    private fun item(id: Long, title: String, added: Long, read: Long? = null, fav: Boolean = false, cat: String? = null, unread: Int = 0) =
        MangaWithStats(
            MangaEntity(id = id, url = "content://$id", title = title, addedAt = added, lastReadAt = read, favorite = fav, category = cat),
            chapterCount = 3,
            unreadCount = unread,
        )

    private val items = listOf(
        item(1, "Solo Vol 10", added = 1, read = 50, cat = "Manhwa", unread = 1),
        item(2, "Solo Vol 2", added = 3, fav = true),
        item(3, "Berserk", added = 2, cat = "Manga", unread = 5),
    )

    private fun ids(list: List<MangaWithStats>) = list.map { it.manga.id }

    @Test
    fun searchIsCaseInsensitive() {
        assertThat(ids(applyLibraryFilters(items, "solo", CategoryFilter.All, SortOrder.TITLE))).containsExactly(2L, 1L).inOrder()
    }

    @Test
    fun filtersByCategoryFavoritesAndUnread() {
        assertThat(ids(applyLibraryFilters(items, "", CategoryFilter.Named("Manga"), SortOrder.ADDED))).containsExactly(3L)
        assertThat(ids(applyLibraryFilters(items, "", CategoryFilter.Favorites, SortOrder.ADDED))).containsExactly(2L)
        assertThat(ids(applyLibraryFilters(items, "", CategoryFilter.Unread, SortOrder.UNREAD))).containsExactly(3L, 1L).inOrder()
    }

    @Test
    fun recentSortUsesLastReadOrAddedDate() {
        assertThat(ids(applyLibraryFilters(items, "", CategoryFilter.All, SortOrder.RECENT))).containsExactly(1L, 2L, 3L).inOrder()
    }
}
