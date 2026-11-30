package com.waffil.app.data.remote

import android.graphics.Bitmap
import com.waffil.app.data.source.PageSource
import com.waffil.app.data.source.decodeSampled
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File

const val DOWNLOADS_DIR = "downloads"
const val DONE_MARKER = ".done"

/** A chapter saved on the device: one file per page ("0", "1", ...) and a marker holding the page count. */
class DownloadedPageSource(
    private val dir: File,
    override val pageCount: Int,
    private val dispatcher: CoroutineDispatcher,
) : PageSource {

    override suspend fun load(index: Int, targetWidth: Int): Bitmap? = withContext(dispatcher) {
        if (index !in 0 until pageCount) return@withContext null
        val file = File(dir, "$index")
        if (!file.isFile) return@withContext null
        decodeSampled(file.readBytes(), targetWidth)
    }

    override fun close() = Unit

    companion object {
        /** Null when the chapter was never fully downloaded. */
        fun open(dir: File, dispatcher: CoroutineDispatcher): DownloadedPageSource? {
            val marker = File(dir, DONE_MARKER)
            if (!marker.isFile) return null
            val count = marker.readText().trim().toIntOrNull() ?: return null
            if (count <= 0 || !File(dir, "0").isFile) return null
            return DownloadedPageSource(dir, count, dispatcher)
        }
    }
}
