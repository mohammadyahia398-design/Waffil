package com.waffil.app.data

import android.content.SharedPreferences
import kotlinx.coroutines.flow.Flow

class BookRepository(
    private val dao: BookDao,
    private val now: () -> Long = { System.currentTimeMillis() }
) {
    val books: Flow<List<BookEntity>> = dao.observeAll()

    suspend fun add(uri: String, name: String) {
        dao.insertAll(listOf(BookEntity(uri = uri, name = name, addedAt = now())))
    }

    suspend fun remove(uri: String) = dao.delete(uri)

    suspend fun markOpened(uri: String) = dao.markOpened(uri, now())

    /** One-time import of the pre-database library stored in SharedPreferences. */
    suspend fun migrateFromPreferences(prefs: SharedPreferences, nameFor: (String) -> String) {
        if (prefs.getBoolean(MIGRATED_KEY, false)) return
        val timestamp = now()
        val entries = LegacyLibrary.parse(prefs.getStringSet(LEGACY_KEY, emptySet()), nameFor)
        dao.insertAll(entries.map { BookEntity(uri = it.uri, name = it.name, addedAt = timestamp) })
        prefs.edit().putBoolean(MIGRATED_KEY, true).apply()
    }

    private companion object {
        const val LEGACY_KEY = "items"
        const val MIGRATED_KEY = "migrated_to_room"
    }
}
