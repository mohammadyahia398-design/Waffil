package com.waffil.app.data.repository

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.db.BookDao
import com.waffil.app.data.db.BookEntity
import com.waffil.app.data.db.ReaderMode
import com.waffil.app.data.settings.SettingsRepository
import com.waffil.app.data.source.PageSource
import com.waffil.app.data.source.PageSourceFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

val SupportedExtensions = setOf("cbz", "cbr", "cb7", "zip", "rar", "7z", "pdf")
private const val COVER_WIDTH = 360

class OpenedBook(val book: BookEntity, val source: PageSource)

class BookRepository(
    private val context: Context,
    private val dao: BookDao,
    private val sources: PageSourceFactory,
    private val settings: SettingsRepository,
    dispatchers: DispatcherProvider,
) {
    private val io = dispatchers.io()
    private val coverDir get() = File(context.filesDir, "covers").apply { mkdirs() }

    fun observeBooks(): Flow<List<BookEntity>> = dao.observeAll()

    suspend fun addBooks(uris: List<Uri>): Result<Int> = withContext(io) {
        runCatching {
            var added = 0
            val defaultMode = settings.current().defaultReaderMode.name
            for (uri in uris) {
                val name = displayName(uri) ?: uri.lastPathSegment ?: "Local file"
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext !in SupportedExtensions) continue
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val id = dao.insert(
                    BookEntity(uri = uri.toString(), title = name.substringBeforeLast('.'), format = ext, readerMode = defaultMode, addedAt = System.currentTimeMillis())
                )
                if (id > 0) {
                    added++
                    buildCover(id)
                }
            }
            added
        }
    }

    /** One-time import of the library saved by the pre-database version of Waffil. */
    suspend fun migrateLegacyPreferences() = withContext(io) {
        val prefs = context.getSharedPreferences("waffil_library", Context.MODE_PRIVATE)
        val legacy = prefs.getStringSet("items", null) ?: return@withContext
        runCatching { addBooks(legacy.map(Uri::parse)).getOrThrow() }
            .onSuccess { prefs.edit().remove("items").apply() }
            .onFailure { Timber.e(it, "BookRepository: legacy migration failed") }
        Unit
    }

    suspend fun openBook(id: Long): Result<OpenedBook> = withContext(io) {
        runCatching {
            val book = dao.get(id) ?: error("This title is no longer in your library")
            OpenedBook(book, sources.open(book).getOrThrow())
        }
    }

    suspend fun remove(book: BookEntity) = withContext(io) {
        dao.delete(book.id)
        runCatching {
            context.contentResolver.releasePersistableUriPermission(Uri.parse(book.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        book.coverPath?.let { File(it).delete() }
        sources.clearCache(book.id)
    }

    suspend fun clearCaches() = withContext(io) { sources.clearAllCaches() }

    suspend fun saveProgress(id: Long, page: Int) = withContext(io) { dao.updateProgress(id, page, System.currentTimeMillis()) }
    suspend fun setReaderMode(id: Long, mode: ReaderMode) = withContext(io) { dao.updateReaderMode(id, mode.name) }
    suspend fun setFavorite(id: Long, favorite: Boolean) = withContext(io) { dao.updateFavorite(id, favorite) }
    suspend fun setCategory(id: Long, category: String?) = withContext(io) { dao.updateCategory(id, category?.trim()?.ifEmpty { null }) }

    private suspend fun buildCover(id: Long) {
        val book = dao.get(id) ?: return
        sources.openCover(book)
            .onSuccess { source ->
                try {
                    val bitmap = source.load(0, COVER_WIDTH)
                    val path = bitmap?.let {
                        File(coverDir, "$id.jpg").also { file ->
                            file.outputStream().use { out -> it.compress(Bitmap.CompressFormat.JPEG, 85, out) }
                        }.absolutePath
                    }
                    dao.updateCover(id, path, source.pageCount)
                } finally {
                    source.close()
                }
            }
            .onFailure { Timber.w(it, "BookRepository: no cover for ${book.title}") }
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()
}
