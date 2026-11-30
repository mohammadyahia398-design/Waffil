package com.waffil.app.data.downloads

import android.content.Context
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.db.ChapterEntity
import com.waffil.app.data.db.DownloadEntity
import com.waffil.app.data.db.DownloadRow
import com.waffil.app.data.db.DownloadStatus
import com.waffil.app.data.db.MangaEntity
import com.waffil.app.data.db.WaffilDatabase
import com.waffil.app.data.remote.DONE_MARKER
import com.waffil.app.data.remote.DOWNLOADS_DIR
import com.waffil.app.data.remote.ONLINE_FORMAT
import com.waffil.app.data.remote.OnlineRepository
import com.waffil.app.data.remote.RemoteKeys
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.cancellation.CancellationException

private const val PARALLEL_PAGES = 3
private const val ATTEMPTS = 3
private const val ID_CHUNK = 500

/** Thrown inside a running download when the person removed or paused it. */
private class DownloadStopped : Exception("Download stopped")

/** Saves online chapters on the device so they can be read without a connection. */
class DownloadRepository(
    private val context: Context,
    db: WaffilDatabase,
    private val online: OnlineRepository,
    private val client: OkHttpClient,
    dispatchers: DispatcherProvider,
) {
    private val io = dispatchers.io()
    private val dao = db.downloadDao()
    private val chapterDao = db.chapterDao()
    private val mangaDao = db.mangaDao()

    fun observeForManga(mangaId: Long): Flow<List<DownloadEntity>> = dao.observeForManga(mangaId)
    fun observeQueue(): Flow<List<DownloadRow>> = dao.observeQueue()
    fun observeDownloadedCount(): Flow<Int> = dao.observeDoneCount()

    /** Queues chapters that are not already saved or waiting. Returns how many were queued. */
    suspend fun enqueue(chapters: List<ChapterEntity>): Int = withContext(io) {
        val wanted = chapters.filter { it.format == ONLINE_FORMAT }
        val existing = wanted.chunked(ID_CHUNK)
            .flatMap { chunk -> dao.getMany(chunk.map { it.id }) }
            .associateBy { it.chapterId }
        val base = System.currentTimeMillis()
        var queued = 0
        wanted.forEach { chapter ->
            val state = existing[chapter.id]?.state
            if (state == DownloadStatus.DONE || state == DownloadStatus.QUEUED || state == DownloadStatus.DOWNLOADING) return@forEach
            dao.upsert(
                DownloadEntity(
                    chapterId = chapter.id, mangaId = chapter.mangaId,
                    status = DownloadStatus.QUEUED.name, queuedAt = base + queued,
                )
            )
            queued++
        }
        if (queued > 0) DownloadWorker.start(context)
        queued
    }

    /** Cancels waiting / running downloads and deletes saved chapters. */
    suspend fun delete(chapterIds: List<Long>) = withContext(io) {
        chapterIds.chunked(ID_CHUNK).forEach { dao.deleteMany(it) }
        deleteFiles(chapterIds)
    }

    /** Removes saved pages only; the rows disappear with their chapters. */
    fun deleteFiles(chapterIds: List<Long>) {
        chapterIds.forEach { online.downloadDir(it).deleteRecursively() }
    }

    suspend fun pauseAll() = withContext(io) {
        dao.pauseAll()
        DownloadWorker.stop(context)
    }

    suspend fun resumeAll() = withContext(io) {
        if (dao.resumeAll() > 0) DownloadWorker.start(context)
    }

    suspend fun retry(chapterId: Long) = withContext(io) {
        if (dao.retry(chapterId) > 0) DownloadWorker.start(context)
    }

    suspend fun retryAllFailed() = withContext(io) {
        if (dao.retryAllFailed() > 0) DownloadWorker.start(context)
    }

    suspend fun clearAll() = withContext(io) {
        DownloadWorker.stop(context)
        dao.deleteAll()
        File(context.filesDir, DOWNLOADS_DIR).deleteRecursively()
    }

    /** Frees chapters that are read, except the one being opened right now. */
    suspend fun pruneRead(exceptChapterId: Long) = withContext(io) {
        val ids = dao.readDoneIds(exceptChapterId)
        if (ids.isNotEmpty()) delete(ids)
    }

    suspend fun totalBytes(): Long = withContext(io) {
        File(context.filesDir, DOWNLOADS_DIR).walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    /** A chapter left in "downloading" by a killed process goes back to the queue. */
    suspend fun requeueInterrupted() = withContext(io) { dao.requeueInterrupted() }

    /**
     * Downloads the next queued chapter. Returns false when nothing is waiting.
     * [report] receives the chapter name and progress for the notification.
     */
    suspend fun downloadNext(report: suspend (title: String, done: Int, total: Int) -> Unit): Boolean = withContext(io) {
        val next = dao.nextQueued() ?: return@withContext false
        val chapter = chapterDao.get(next.chapterId)
        val manga = chapter?.let { mangaDao.get(it.mangaId) }
        if (chapter == null || manga == null) {
            dao.deleteMany(listOf(next.chapterId))
            return@withContext true
        }
        if (dao.markDownloading(chapter.id, next.totalPages, next.donePages) == 0) return@withContext true
        val title = "${manga.title} · ${chapter.name}"
        try {
            val pages = fetchChapter(chapter, manga) { done, total -> report(title, done, total) }
            // The row is gone when the download was cancelled at the last moment.
            if (dao.markDone(chapter.id, pages) == 0) online.downloadDir(chapter.id).deleteRecursively()
        } catch (stopped: DownloadStopped) {
            // Paused downloads keep their pages; removed ones leave nothing behind.
            if (dao.get(chapter.id) == null) online.downloadDir(chapter.id).deleteRecursively()
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) { dao.requeue(chapter.id) }
            throw cancelled
        } catch (error: Exception) {
            Timber.w(error, "DownloadRepository: ${chapter.name} failed")
            dao.markFailed(chapter.id, error.message ?: "Download failed")
        }
        true
    }

    private suspend fun fetchChapter(chapter: ChapterEntity, manga: MangaEntity, report: suspend (Int, Int) -> Unit): Int {
        val dir = online.downloadDir(chapter.id)
        val source = online.source(manga.source) ?: error("Source not available: ${manga.source}")
        val urls = withRetry { source.pageUrls(RemoteKeys.remoteUrl(chapter.uri)) }
        if (urls.isEmpty()) error("This chapter has no pages")
        dir.mkdirs()
        File(dir, DONE_MARKER).delete()
        val done = AtomicInteger(urls.indices.count { File(dir, "$it").length() > 0L })
        dao.updateProgress(chapter.id, urls.size, done.get())
        report(done.get(), urls.size)
        val gate = Semaphore(PARALLEL_PAGES)
        coroutineScope {
            urls.mapIndexed { index, url ->
                async {
                    val file = File(dir, "$index")
                    if (file.length() > 0L) return@async
                    gate.withPermit {
                        if (dao.get(chapter.id)?.state != DownloadStatus.DOWNLOADING) throw DownloadStopped()
                        fetchPage(url, file)
                        val finished = done.incrementAndGet()
                        dao.updateProgress(chapter.id, urls.size, finished)
                        report(finished, urls.size)
                    }
                }
            }.awaitAll()
        }
        File(dir, DONE_MARKER).writeText(urls.size.toString())
        chapterDao.updatePageCount(chapter.id, urls.size)
        // The offline copy replaces anything the reader cached while streaming.
        File(File(context.cacheDir, "archives"), "online-${chapter.id}").deleteRecursively()
        return urls.size
    }

    private suspend fun fetchPage(url: String, target: File) = withRetry {
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Page download failed (${response.code})")
            val body = response.body ?: throw IOException("Empty page")
            val temp = File(target.parentFile, "${target.name}.part")
            body.byteStream().use { input -> temp.outputStream().use { input.copyTo(it) } }
            if (temp.length() == 0L) {
                temp.delete()
                throw IOException("Empty page")
            }
            if (!temp.renameTo(target)) throw IOException("Cannot store page")
        }
    }

    private suspend fun <T> withRetry(block: suspend () -> T): T {
        var lastError: IOException? = null
        repeat(ATTEMPTS) { attempt ->
            try {
                return block()
            } catch (e: IOException) {
                lastError = e
                delay(1_500L * (attempt + 1))
            }
        }
        throw lastError ?: IOException("Request failed")
    }
}
