package com.waffil.app.data.repository

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.db.ChapterDao
import com.waffil.app.data.db.ChapterEntity
import com.waffil.app.data.db.ComicType
import com.waffil.app.data.db.HistoryRow
import com.waffil.app.data.db.MangaDao
import com.waffil.app.data.db.MangaEntity
import com.waffil.app.data.db.MangaWithStats
import com.waffil.app.data.db.ReaderMode
import com.waffil.app.data.db.WaffilDatabase
import com.waffil.app.data.downloads.DownloadRepository
import com.waffil.app.data.remote.OnlineRepository
import com.waffil.app.data.settings.SettingsRepository
import com.waffil.app.data.source.ChapterNames
import com.waffil.app.data.source.LocalScanner
import com.waffil.app.data.source.PageSource
import com.waffil.app.data.source.PageNames
import com.waffil.app.data.source.PageSourceFactory
import com.waffil.app.data.source.ScannedChapter
import com.waffil.app.data.source.ScannedManga
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

private const val COVER_WIDTH = 360
private const val ROOTS_PREFS = "waffil_folders"
private const val ROOTS_KEY = "roots"
private const val ROOT_TYPE_PREFIX = "type:"

class OpenedChapter(
    val manga: MangaEntity,
    val chapter: ChapterEntity,
    val source: PageSource,
    val previousId: Long?,
    val nextId: Long?,
    val nextName: String?,
)

data class ScanSummary(val newTitles: Int, val newChapters: Int, val failedFolders: Int)

class LibraryRepository(
    private val context: Context,
    private val db: WaffilDatabase,
    private val sources: PageSourceFactory,
    private val scanner: LocalScanner,
    private val settings: SettingsRepository,
    private val online: OnlineRepository,
    private val downloads: DownloadRepository,
    dispatchers: DispatcherProvider,
) {
    private val io = dispatchers.io()
    private val mangaDao: MangaDao = db.mangaDao()
    private val chapterDao: ChapterDao = db.chapterDao()
    private val coverDir get() = File(context.filesDir, "covers").apply { mkdirs() }
    private val roots get() = context.getSharedPreferences(ROOTS_PREFS, Context.MODE_PRIVATE)

    fun observeLibrary(): Flow<List<MangaWithStats>> = mangaDao.observeLibrary()
    fun observeManga(id: Long): Flow<MangaEntity?> = mangaDao.observe(id)
    fun observeChapters(mangaId: Long): Flow<List<ChapterEntity>> = chapterDao.observeForManga(mangaId)
    fun observeHistory(): Flow<List<HistoryRow>> = chapterDao.observeHistory()

    /** Each picked file becomes a title with one chapter, filed under [type]. */
    suspend fun addFiles(uris: List<Uri>, type: ComicType = ComicType.MANGA): Result<ScanSummary> = withContext(io) {
        runCatching {
            val scanned = uris.mapNotNull { uri ->
                val name = displayName(uri) ?: uri.lastPathSegment ?: return@mapNotNull null
                if (!ChapterNames.isChapterFile(name)) return@mapNotNull null
                runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                val chapter = ScannedChapter(uri.toString(), ChapterNames.stripExtension(name), ChapterNames.extension(name))
                ScannedManga(uri.toString(), chapter.name, isFolder = false, chapters = listOf(chapter))
            }
            importScanned(scanned, type)
        }
    }

    /** A picked folder is remembered with its [type] and scanned again on every refresh. */
    suspend fun addFolder(treeUri: Uri, type: ComicType = ComicType.MANGA): Result<ScanSummary> = withContext(io) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val root = treeUri.toString()
            val set = roots.getStringSet(ROOTS_KEY, emptySet()).orEmpty() + root
            roots.edit().putStringSet(ROOTS_KEY, set).putString(ROOT_TYPE_PREFIX + root, type.name).apply()
            importScanned(scanner.scanRoot(treeUri), type)
        }
    }

    /** Picks up new titles in remembered folders and new / removed chapters in folder titles. */
    suspend fun refresh(): Result<ScanSummary> = withContext(io) {
        runCatching {
            var failed = 0
            var total = ScanSummary(0, 0, 0)
            roots.getStringSet(ROOTS_KEY, emptySet()).orEmpty().forEach { root ->
                val type = ComicType.of(roots.getString(ROOT_TYPE_PREFIX + root, null))
                runCatching { scanner.scanRoot(Uri.parse(root)) }
                    .onSuccess { total += importScanned(it, type) }
                    .onFailure { failed++; Timber.w(it, "LibraryRepository: cannot scan $root") }
            }
            mangaDao.getFolders().forEach { manga ->
                runCatching { scanner.scanMangaFolder(Uri.parse(manga.url), manga.title) }
                    .onSuccess { total += ScanSummary(0, syncChapters(manga, it), 0) }
                    .onFailure { failed++; Timber.w(it, "LibraryRepository: cannot scan ${manga.title}") }
            }
            val (onlineChapters, onlineFailed) = online.refreshAll()
            total.copy(newChapters = total.newChapters + onlineChapters, failedFolders = failed + onlineFailed)
        }
    }

    private suspend fun importScanned(scanned: List<ScannedManga>, type: ComicType): ScanSummary {
        var titles = 0
        var chapters = 0
        val defaultMode = readerModeFor(type).name
        for (item in scanned) {
            var manga = mangaDao.getByUrl(item.url)
            if (manga == null) {
                val id = mangaDao.insert(
                    MangaEntity(
                        url = item.url, title = item.title, isFolder = item.isFolder, readerMode = defaultMode,
                        type = type.name, addedAt = System.currentTimeMillis(),
                    )
                )
                manga = mangaDao.get(id) ?: continue
                titles++
            }
            chapters += syncChapters(manga, item.chapters)
            if (manga.coverPath == null) buildCover(manga.id)
        }
        return ScanSummary(titles, chapters, 0)
    }

    /** Inserts new chapters, drops vanished ones and re-orders by name. Returns the number added. */
    private suspend fun syncChapters(manga: MangaEntity, scanned: List<ScannedChapter>): Int {
        val now = System.currentTimeMillis()
        var added = 0
        db.withTransaction {
            val existing = chapterDao.getForManga(manga.id).associateBy { it.uri }
            val scannedUris = scanned.map { it.uri }.toSet()
            existing.values.filter { it.uri !in scannedUris }.forEach {
                chapterDao.delete(it.id)
                sources.clearCache(it.id)
            }
            scanned.filter { it.uri !in existing }.forEach {
                if (chapterDao.insert(ChapterEntity(mangaId = manga.id, uri = it.uri, name = it.name, format = it.format, addedAt = now)) > 0) added++
            }
            val ordered = chapterDao.getForManga(manga.id)
                .sortedWith { a, b -> PageNames.compareNatural(a.name.lowercase(), b.name.lowercase()) }
            ordered.forEachIndexed { index, chapter ->
                val number = ChapterNames.parseNumber(chapter.name, manga.title)
                if (chapter.sortIndex != index || chapter.number != number) chapterDao.updateOrder(chapter.id, index, number)
            }
        }
        return added
    }

    /** One-time import of the library saved by the pre-database version of Waffil. */
    suspend fun migrateLegacyPreferences() = withContext(io) {
        val prefs = context.getSharedPreferences("waffil_library", Context.MODE_PRIVATE)
        val legacy = prefs.getStringSet("items", null) ?: return@withContext
        addFiles(legacy.map(Uri::parse))
            .onSuccess { prefs.edit().remove("items").apply() }
            .onFailure { Timber.e(it, "LibraryRepository: legacy migration failed") }
        Unit
    }

    suspend fun openChapter(id: Long): Result<OpenedChapter> = withContext(io) {
        runCatching {
            if (settings.current().deleteReadDownloads) runCatching { downloads.pruneRead(exceptChapterId = id) }
            val chapter = chapterDao.get(id) ?: error("This chapter is no longer in your library")
            val manga = mangaDao.get(chapter.mangaId) ?: error("This title is no longer in your library")
            val siblings = chapterDao.getForManga(manga.id)
            val index = siblings.indexOfFirst { it.id == id }
            val next = siblings.getOrNull(index + 1)
            OpenedChapter(
                manga = manga,
                chapter = chapter,
                source = if (online.isOnline(manga)) online.openPages(manga, chapter) else sources.open(chapter).getOrThrow(),
                previousId = siblings.getOrNull(index - 1)?.id,
                nextId = next?.id,
                nextName = next?.name,
            )
        }
    }

    suspend fun remove(mangaId: Long) = withContext(io) {
        val manga = mangaDao.get(mangaId) ?: return@withContext
        val chapters = chapterDao.getForManga(mangaId)
        db.withTransaction {
            chapterDao.deleteForManga(mangaId)
            mangaDao.delete(mangaId)
        }
        chapters.forEach { sources.clearCache(it.id) }
        downloads.deleteFiles(chapters.map { it.id })
        manga.coverPath?.let { File(it).delete() }
        if (!manga.isFolder) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(Uri.parse(manga.url), Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    suspend fun clearCaches() = withContext(io) { sources.clearAllCaches() }

    suspend fun saveProgress(chapter: ChapterEntity, page: Int, pageCount: Int) = withContext(io) {
        val now = System.currentTimeMillis()
        val finished = pageCount > 0 && page >= pageCount - 1
        chapterDao.updateProgress(chapter.id, page.coerceIn(0, (pageCount - 1).coerceAtLeast(0)), pageCount, now, finished)
        mangaDao.updateLastRead(chapter.mangaId, now)
    }

    suspend fun setRead(chapterIds: List<Long>, read: Boolean) = withContext(io) { chapterDao.setRead(chapterIds, read) }
    suspend fun markPreviousRead(chapter: ChapterEntity) = withContext(io) { chapterDao.markPreviousRead(chapter.mangaId, chapter.sortIndex) }
    suspend fun setBookmark(chapterId: Long, bookmark: Boolean) = withContext(io) { chapterDao.setBookmark(chapterId, bookmark) }
    suspend fun removeFromHistory(mangaId: Long) = withContext(io) { chapterDao.clearHistory(mangaId) }
    suspend fun setReaderMode(mangaId: Long, mode: ReaderMode) = withContext(io) { mangaDao.updateReaderMode(mangaId, mode.name) }
    suspend fun setFavorite(mangaId: Long, favorite: Boolean) = withContext(io) { mangaDao.updateFavorite(mangaId, favorite) }
    /** Moves a title to another tab and switches it to that tab's reading mode. */
    suspend fun setType(mangaId: Long, type: ComicType) =
        withContext(io) { mangaDao.updateType(mangaId, type.name, readerModeFor(type).name) }

    /** Manga follows the default mode from Settings; Manhwa and Manhua read as a vertical strip. */
    private suspend fun readerModeFor(type: ComicType): ReaderMode =
        if (type == ComicType.MANGA) settings.current().defaultReaderMode else type.defaultMode

    suspend fun setChapterSortDesc(mangaId: Long, desc: Boolean) = withContext(io) { mangaDao.updateChapterSort(mangaId, desc) }
    suspend fun setCategory(mangaId: Long, category: String?) =
        withContext(io) { mangaDao.updateCategory(mangaId, category?.trim()?.ifEmpty { null }) }

    private suspend fun buildCover(mangaId: Long) {
        val first = chapterDao.getForManga(mangaId).firstOrNull() ?: return
        sources.openCover(first)
            .onSuccess { source ->
                try {
                    val bitmap = source.load(0, COVER_WIDTH)
                    val path = bitmap?.let {
                        File(coverDir, "$mangaId.jpg").also { file ->
                            file.outputStream().use { out -> it.compress(Bitmap.CompressFormat.JPEG, 85, out) }
                        }.absolutePath
                    }
                    mangaDao.updateCover(mangaId, path)
                    chapterDao.updatePageCount(first.id, source.pageCount)
                } finally {
                    source.close()
                }
            }
            .onFailure { Timber.w(it, "LibraryRepository: no cover for ${first.name}") }
    }

    private fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull()
}

private operator fun ScanSummary.plus(other: ScanSummary) =
    ScanSummary(newTitles + other.newTitles, newChapters + other.newChapters, failedFolders + other.failedFolders)
