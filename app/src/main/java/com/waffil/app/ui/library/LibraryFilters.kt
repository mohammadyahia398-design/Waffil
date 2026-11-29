package com.waffil.app.ui.library

import com.waffil.app.data.db.BookEntity
import com.waffil.app.data.source.PageNames

enum class SortOrder(val label: String) { RECENT("Recently read"), TITLE("Title"), ADDED("Date added") }

sealed interface CategoryFilter {
    data object All : CategoryFilter
    data object Favorites : CategoryFilter
    data class Named(val name: String) : CategoryFilter
}

fun applyLibraryFilters(
    books: List<BookEntity>,
    query: String,
    category: CategoryFilter,
    sort: SortOrder,
): List<BookEntity> {
    val filtered = books.filter { book ->
        val matchesCategory = when (category) {
            CategoryFilter.All -> true
            CategoryFilter.Favorites -> book.favorite
            is CategoryFilter.Named -> book.category == category.name
        }
        matchesCategory && book.title.contains(query.trim(), ignoreCase = true)
    }
    return when (sort) {
        SortOrder.RECENT -> filtered.sortedByDescending { maxOf(it.lastReadAt ?: 0L, it.addedAt) }
        SortOrder.ADDED -> filtered.sortedByDescending { it.addedAt }
        SortOrder.TITLE -> filtered.sortedWith { a, b -> PageNames.compareNatural(a.title.lowercase(), b.title.lowercase()) }
    }
}
