package com.waffil.app.data.remote

import android.content.Context
import androidx.room.withTransaction
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.db.ChapterEntity
import com.waffil.app.data.db.ComicType
import com.waffil.app.data.db.MangaEntity
import com.waffil.app.data.db.WaffilDatabase
import com.waffil.app.data.extensions.ExtensionRegistry
import com.waffil.app.data.settings.SettingsRepository
import com.waffil.app.data.source.PageSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File

const val ONLINE_FORMAT = "online"

/** Browsing web sources and keeping the online titles in the library up to date. */
class OnlineRepository(
    private val context: Context,
    private val db: WaffilDatabase,
    private val client: OkHttpClient,
    private val settings: SettingsRepository,
    dispatchers: DispatcherProvider,
    private val registry: ExtensionRegistry,
) {
    private val io = dispatchers.io()
    private val mangaDao = db.mangaDao()
    private val chapterDao = db.chapterDao()

    private val builtIn: List<OnlineSource> = listOf("en", "ar").map { MangaDexSource(it, client, io) }

    /** Built-in catalogues plus the sources of installed Mihon extensions. */
    val sources: List<OnlineSource> get() = builtIn + registry.sources.value

    val sourcesFlow: Flow<List<OnlineSource>> = registry.sources.map { builtIn + it }

    fun source(id: String): OnlineSource? = sources.firstOrNull { it.id == id }

    suspend fun browse(
        sourceId: String,
        query: String,
        page: Int,
        filters: BrowseFilters = BrowseFilters(),
    ): Result<RemotePage> = withContext(io) {
        runCatching { requireSource(sourceId).browse(query, page, filters) }
    }

    fun supportsFilters(sourceId: String): Boolean = source(sourceId)?.supportsFilters == true

    suspend fun tags(sourceId: String): Result<List<SourceTag>> = withContext(io) {
        runCatching { requireSource(sourceId).tags() }
    }

    suspend fun details(sourceId: String, manga: RemoteManga): Result<RemoteManga> = withContext(io) {
        runCatching { requireSource(sourceId).details(manga.url) }
    }

    /** Library id of a title if it was already added from this source. */
    suspend fun libraryId(sourceId: String, manga: RemoteManga): Long? = withContext(io) {
        mangaDao.getByUrl(RemoteKeys.of(sourceId, manga.url))?.id
    }

    /** Adds a title with its chapter list and returns its library id. */
    suspend fun addToLibrary(sourceId: String, manga: RemoteManga): Result<Long> = withContext(io) {
        runCatching {
            val key = RemoteKeys.of(sourceId, manga.url)
            mangaDao.getByUrl(key)?.let { return@runCatching it.id }
            val mode = if (manga.type == ComicType.MANGA) settings.current().defaultReaderMode else manga.type.defaultMode
            val id = mangaDao.insert(
                MangaEntity(
                    source = sourceId, url = key, title = manga.title, coverPath = manga.coverUrl,
                    readerMode = mode.name, type = manga.type.name, addedAt = System.currentTimeMillis(),
                )
            )
            val inserted = mangaDao.get(id) ?: error("Could not add ${manga.title}")
            // A failed chapter fetch is not fatal: the title page fetches the list again when opened.
            runCatching { syncChapters(inserted) }
            inserted.id
        }
    }

    /** Fetches the chapter list again. Returns the number of new chapters. */
    suspend fun refresh(mangaId: Long): Result<Int> = withContext(io) {
        runCatching {
            val manga = mangaDao.get(mangaId) ?: error("This title is no longer in your library")
            syncChapters(manga)
        }
    }

    /** Refreshes every online title; returns new chapters and the number of titles that failed. */
    suspend fun refreshAll(): Pair<Int, Int> = withContext(io) {
        var added = 0
        var failed = 0
        mangaDao.getAll().filter { source(it.source) != null }.forEach { manga ->
            runCatching { syncChapters(manga) }.onSuccess { added += it }.onFailure { failed++ }
        }
        added to failed
    }

    suspend fun openPages(manga: MangaEntity, chapter: ChapterEntity): PageSource = withContext(io) {
        // A chapter saved on the device opens without touching the network.
        DownloadedPageSource.open(downloadDir(chapter.id), io)?.let { return@withContext it }
        val source = requireSource(manga.source)
        val urls = source.pageUrls(RemoteKeys.remoteUrl(chapter.uri))
        if (urls.size != chapter.pageCount) chapterDao.updatePageCount(chapter.id, urls.size)
        OnlinePageSource(urls, pageDir(chapter.id), io) { url -> source.image(url, client) }
    }

    fun isOnline(manga: MangaEntity): Boolean = source(manga.source) != null

    /** Where the pages of a downloaded chapter live. */
    fun downloadDir(chapterId: Long): File = File(File(context.filesDir, DOWNLOADS_DIR), chapterId.toString())

    private fun pageDir(chapterId: Long) = File(File(context.cacheDir, "archives"), "online-$chapterId")

    private suspend fun syncChapters(manga: MangaEntity): Int {
        val source = requireSource(manga.source)
        val remote = source.chapters(RemoteKeys.remoteUrl(manga.url))
        val now = System.currentTimeMillis()
        var added = 0
        db.withTransaction {
            val existing = chapterDao.getForManga(manga.id).associateBy { it.uri }
            remote.forEach { chapter ->
                val uri = RemoteKeys.of(source.id, chapter.url)
                if (uri !in existing) {
                    val row = ChapterEntity(
                        mangaId = manga.id, uri = uri, name = chapter.name, format = ONLINE_FORMAT,
                        number = chapter.number, addedAt = now,
                    )
                    if (chapterDao.insert(row) > 0) added++
                }
            }
            // The source lists oldest first; chapters it no longer lists keep their place at the end.
            val order = remote.mapIndexed { index, chapter -> RemoteKeys.of(source.id, chapter.url) to index }.toMap()
            chapterDao.getForManga(manga.id)
                .sortedWith(compareBy<ChapterEntity>({ order[it.uri] ?: Int.MAX_VALUE }, { it.sortIndex }))
                .forEachIndexed { index, chapter ->
                    if (chapter.sortIndex != index) chapterDao.updateOrder(chapter.id, index, chapter.number)
                }
        }
        return added
    }

    private fun requireSource(id: String): OnlineSource = source(id) ?: error("Source not available: $id")
}
