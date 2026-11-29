package com.waffil.app.ui.library

import com.waffil.app.data.db.MangaWithStats
import com.waffil.app.data.source.PageNames

enum class SortOrder(val label: String) { RECENT("Recently read"), TITLE("Title"), ADDED("Date added"), UNREAD("Unread count") }

sealed interface CategoryFilter {
    data object All : CategoryFilter
    data object Favorites : CategoryFilter
    data object Unread : CategoryFilter
    data class Named(val name: String) : CategoryFilter
}

fun applyLibraryFilters(
    items: List<MangaWithStats>,
    query: String,
    category: CategoryFilter,
    sort: SortOrder,
): List<MangaWithStats> {
    val filtered = items.filter { item ->
        val m = item.manga
        val matchesCategory = when (category) {
            CategoryFilter.All -> true
            CategoryFilter.Favorites -> m.favorite
            CategoryFilter.Unread -> item.unreadCount > 0
            is CategoryFilter.Named -> m.category == category.name
        }
        matchesCategory && m.title.contains(query.trim(), ignoreCase = true)
    }
    return when (sort) {
        SortOrder.RECENT -> filtered.sortedByDescending { maxOf(it.manga.lastReadAt ?: 0L, it.manga.addedAt) }
        SortOrder.ADDED -> filtered.sortedByDescending { it.manga.addedAt }
        SortOrder.UNREAD -> filtered.sortedByDescending { it.unreadCount }
        SortOrder.TITLE -> filtered.sortedWith { a, b -> PageNames.compareNatural(a.manga.title.lowercase(), b.manga.title.lowercase()) }
    }
}
