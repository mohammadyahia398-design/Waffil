package com.waffil.app.data.source

import android.content.Context
import android.net.Uri
import com.waffil.app.core.DispatcherProvider
import com.waffil.app.data.db.ChapterEntity
import com.waffil.app.data.db.FOLDER_FORMAT
import java.io.File

val ReaderFormats = ChapterNames.ArchiveExtensions + FOLDER_FORMAT

class PageSourceFactory(private val context: Context, private val dispatchers: DispatcherProvider) {

    fun open(book: ChapterEntity): Result<PageSource> = runCatching { wrap(create(book, firstOnly = false)) }

    /** Like [open], but RAR / 7z only extract the first page and clean up after themselves. */
    fun openCover(book: ChapterEntity): Result<PageSource> = runCatching { wrap(create(book, firstOnly = true)) }

    fun clearCache(bookId: Long) {
        File(archiveDir(), "$bookId.src").delete()
        File(archiveDir(), "$bookId").deleteRecursively()
    }

    fun clearAllCaches() {
        archiveDir().deleteRecursively()
    }

    private fun wrap(source: PageSource): PageSource =
        CachedPageSource(source, maxBytes = (Runtime.getRuntime().maxMemory() / 8).toInt())

    private fun create(book: ChapterEntity, firstOnly: Boolean): PageSource {
        val uri = Uri.parse(book.uri)
        if (book.format == FOLDER_FORMAT) return DocumentFolderPageSource(context, uri, dispatchers.default())
        if (book.format == "pdf") {
            val descriptor = context.contentResolver.openFileDescriptor(uri, "r") ?: error("Cannot open ${book.name}")
            return PdfPageSource(descriptor, dispatchers.default())
        }
        val extracted = File(archiveDir(), "${book.id}")
        if (!firstOnly && File(extracted, ".done").exists()) {
            return ExtractedPageSource(extracted, dispatchers.default())
        }
        val copy = cachedCopy(book.id, uri)
        return when (val type = ArchiveType.sniff(copy) ?: throw UnsupportedFormatException(book.format)) {
            ArchiveType.ZIP -> ZipPageSource(copy, dispatchers.default())
            ArchiveType.RAR, ArchiveType.SEVEN_Z -> {
                val dir = File(archiveDir(), if (firstOnly) "${book.id}.cover" else "${book.id}")
                val done = File(dir, ".done")
                if (!done.exists()) {
                    dir.deleteRecursively()
                    ArchiveExtractor.extract(copy, type, dir, firstOnly)
                    done.writeText("ok")
                }
                copy.delete() // extracted pages are all that is needed from now on
                ExtractedPageSource(dir, dispatchers.default(), deleteOnClose = firstOnly)
            }
        }
    }

    private fun archiveDir() = File(context.cacheDir, "archives").apply { mkdirs() }

    /** ZipFile / junrar / SevenZFile need a real file, so the document is copied once into app cache. */
    private fun cachedCopy(bookId: Long, uri: Uri): File {
        val target = File(archiveDir(), "$bookId.src")
        if (target.length() > 0) return target
        val temp = File(archiveDir(), "$bookId.part")
        context.contentResolver.openInputStream(uri)?.use { input ->
            temp.outputStream().use { input.copyTo(it) }
        } ?: error("Cannot read the selected file")
        check(temp.renameTo(target)) { "Cannot store archive in cache" }
        return target
    }
}
