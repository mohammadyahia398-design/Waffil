package com.waffil.app.data.source

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipFile

class UnsupportedFormatException(format: String) : Exception("Format not supported by the built-in reader: $format")

/** A readable comic: a fixed number of pages that can be decoded at a target width. */
interface PageSource : AutoCloseable {
    val pageCount: Int
    suspend fun load(index: Int, targetWidth: Int): Bitmap?
}

private const val MAX_PIXELS = 16_000_000

internal fun decodeSampled(bytes: ByteArray, targetWidth: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= targetWidth ||
        (bounds.outWidth / sample).toLong() * (bounds.outHeight / sample) > MAX_PIXELS
    ) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}

class ZipPageSource(file: File, private val dispatcher: CoroutineDispatcher) : PageSource {
    private val zip = ZipFile(file)
    private val entries = PageNames.sortedImages(zip.entries().asSequence().map { it.name }.toList())
    override val pageCount: Int get() = entries.size

    override suspend fun load(index: Int, targetWidth: Int): Bitmap? = withContext(dispatcher) {
        val entry = entries.getOrNull(index)?.let { zip.getEntry(it) } ?: return@withContext null
        val bytes = zip.getInputStream(entry).use { it.readBytes() }
        decodeSampled(bytes, targetWidth)
    }

    override fun close() = zip.close()
}

class PdfPageSource(private val descriptor: ParcelFileDescriptor, private val dispatcher: CoroutineDispatcher) : PageSource {
    private val renderer = PdfRenderer(descriptor)
    private val mutex = Mutex() // PdfRenderer allows only one open page at a time.
    override val pageCount: Int get() = renderer.pageCount

    override suspend fun load(index: Int, targetWidth: Int): Bitmap? = withContext(dispatcher) {
        if (index !in 0 until renderer.pageCount) return@withContext null
        mutex.withLock {
            val page = renderer.openPage(index)
            try {
                val width = targetWidth.coerceAtLeast(1)
                val height = (width.toFloat() * page.height / page.width).toInt().coerceIn(1, 8000)
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                    it.eraseColor(Color.WHITE)
                    page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            } finally {
                page.close()
            }
        }
    }

    override fun close() {
        renderer.close()
        descriptor.close()
    }
}

/** Keeps recently decoded pages in memory so paging back and forth is instant. */
class CachedPageSource(private val delegate: PageSource, maxBytes: Int) : PageSource {
    private val cache = object : LruCache<Int, Bitmap>(maxBytes) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }
    override val pageCount: Int get() = delegate.pageCount

    override suspend fun load(index: Int, targetWidth: Int): Bitmap? =
        cache.get(index) ?: delegate.load(index, targetWidth)?.also { cache.put(index, it) }

    override fun close() {
        cache.evictAll()
        delegate.close()
    }
}

/** Pages already extracted to a folder (RAR / 7z). */
class ExtractedPageSource(
    private val dir: File,
    private val dispatcher: CoroutineDispatcher,
    private val deleteOnClose: Boolean = false,
) : PageSource {
    private val files = dir.listFiles { f -> f.isFile && PageNames.isImage(f.name) }.orEmpty().sortedBy { it.name }
    override val pageCount: Int get() = files.size

    override suspend fun load(index: Int, targetWidth: Int): Bitmap? = withContext(dispatcher) {
        files.getOrNull(index)?.let { decodeSampled(it.readBytes(), targetWidth) }
    }

    override fun close() {
        if (deleteOnClose) dir.deleteRecursively()
    }
}

/** A chapter that is a folder of images (Storage Access Framework documents). */
class DocumentFolderPageSource(
    private val context: Context,
    folder: Uri,
    private val dispatcher: CoroutineDispatcher,
) : PageSource {
    private val pages: List<Uri> = DocumentTree.listChildren(context, folder)
        .filter { !it.isDirectory && PageNames.isImage(it.name) }
        .sortedWith { a, b -> PageNames.compareNatural(a.name.lowercase(), b.name.lowercase()) }
        .map { it.uri }
    override val pageCount: Int get() = pages.size

    override suspend fun load(index: Int, targetWidth: Int): Bitmap? = withContext(dispatcher) {
        val uri = pages.getOrNull(index) ?: return@withContext null
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
        decodeSampled(bytes, targetWidth)
    }

    override fun close() = Unit
}
