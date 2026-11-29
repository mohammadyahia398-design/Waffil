package com.waffil.app.data.source

import android.content.Context
import android.net.Uri
import com.waffil.app.data.db.FOLDER_FORMAT

data class ScannedChapter(val uri: String, val name: String, val format: String)

data class ScannedManga(val url: String, val title: String, val isFolder: Boolean, val chapters: List<ScannedChapter>)

/**
 * Reads a picked folder the way Mihon's local source does:
 * - a folder of manga folders: each sub-folder is a title, its archives / image folders are chapters;
 * - a single manga folder: the picked folder itself is the title;
 * - a folder of images: one title with one chapter;
 * - loose archives next to manga folders: each is a single-chapter title.
 */
class LocalScanner(private val context: Context) {

    fun scanRoot(treeUri: Uri): List<ScannedManga> {
        val root = DocumentTree.rootDocument(treeUri)
        val rootName = DocumentTree.displayName(context, root) ?: "Local folder"
        val children = DocumentTree.listChildren(context, root)

        if (children.hasImages()) return listOf(ScannedManga(root.toString(), rootName, true, listOf(folderChapter(root, rootName))))

        val files = children.filter { !it.isDirectory && ChapterNames.isChapterFile(it.name) }
        val dirs = children.filter { it.isDirectory }.map { it to DocumentTree.listChildren(context, it.uri) }
        val imageDirs = dirs.filter { (_, kids) -> kids.hasImages() }.map { it.first }
        val mangaDirs = dirs.filter { (_, kids) -> !kids.hasImages() && kids.any { k -> k.isDirectory || ChapterNames.isChapterFile(k.name) } }

        if (mangaDirs.isEmpty()) {
            val chapters = files.map(::fileChapter) + imageDirs.map { folderChapter(it.uri, it.name) }
            return if (chapters.isEmpty()) emptyList() else listOf(ScannedManga(root.toString(), rootName, true, chapters))
        }

        return buildList {
            mangaDirs.forEach { (dir, kids) ->
                val chapters = chaptersFrom(kids)
                if (chapters.isNotEmpty()) add(ScannedManga(dir.uri.toString(), dir.name, true, chapters))
            }
            files.forEach { add(ScannedManga(it.uri.toString(), ChapterNames.stripExtension(it.name), false, listOf(fileChapter(it)))) }
            imageDirs.forEach { add(ScannedManga(it.uri.toString(), it.name, true, listOf(folderChapter(it.uri, it.name)))) }
        }
    }

    /** Re-reads the chapters of a folder title. Throws if the folder is gone or no longer readable. */
    fun scanMangaFolder(folderUri: Uri, title: String): List<ScannedChapter> {
        val kids = DocumentTree.listChildren(context, folderUri)
        return if (kids.hasImages()) listOf(folderChapter(folderUri, title)) else chaptersFrom(kids)
    }

    private fun chaptersFrom(kids: List<DocEntry>): List<ScannedChapter> =
        kids.filter { !it.isDirectory && ChapterNames.isChapterFile(it.name) }.map(::fileChapter) +
            kids.filter { it.isDirectory && DocumentTree.listChildren(context, it.uri).hasImages() }.map { folderChapter(it.uri, it.name) }

    private fun fileChapter(entry: DocEntry) =
        ScannedChapter(entry.uri.toString(), ChapterNames.stripExtension(entry.name), ChapterNames.extension(entry.name))

    private fun folderChapter(uri: Uri, name: String) = ScannedChapter(uri.toString(), name, FOLDER_FORMAT)

    private fun List<DocEntry>.hasImages() = any { !it.isDirectory && PageNames.isImage(it.name) }
}
