package com.waffil.app.data.remote

import android.graphics.Bitmap
import com.waffil.app.data.source.PageSource
import com.waffil.app.data.source.decodeSampled
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Pages downloaded on demand. Each page is saved once to [dir], so the reader and the
 * prefetcher never download the same image twice and re-reading works from cache.
 */
class OnlinePageSource(
    private val urls: List<String>,
    private val dir: File,
    private val client: OkHttpClient,
    private val dispatcher: CoroutineDispatcher,
) : PageSource {
    private val locks = ConcurrentHashMap<Int, Mutex>()
    override val pageCount: Int get() = urls.size

    override suspend fun load(index: Int, targetWidth: Int): Bitmap? = withContext(dispatcher) {
        val url = urls.getOrNull(index) ?: return@withContext null
        val file = File(dir, "$index")
        locks.getOrPut(index) { Mutex() }.withLock {
            if (file.length() == 0L) download(url, file)
        }
        decodeSampled(file.readBytes(), targetWidth)
    }

    private fun download(url: String, target: File) {
        dir.mkdirs()
        var lastError: IOException? = null
        repeat(3) {
            try {
                client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Page download failed (${response.code})")
                    val temp = File(dir, "${target.name}.part")
                    response.body?.byteStream()?.use { input -> temp.outputStream().use { input.copyTo(it) } }
                        ?: throw IOException("Empty page")
                    if (!temp.renameTo(target)) throw IOException("Cannot store page")
                }
                return
            } catch (e: IOException) {
                lastError = e
            }
        }
        throw lastError ?: IOException("Page download failed")
    }

    override fun close() = Unit
}
