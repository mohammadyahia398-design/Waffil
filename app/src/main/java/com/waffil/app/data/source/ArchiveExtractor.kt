package com.waffil.app.data.source

import com.github.junrar.Archive
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.File

enum class ArchiveType {
    ZIP, RAR, SEVEN_Z;

    companion object {
        /** Detects the real container from its first bytes, since .cbr/.cbz extensions are often wrong. */
        fun sniff(header: ByteArray): ArchiveType? = when {
            header.size >= 4 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte() -> ZIP
            header.size >= 4 && header[0] == 'R'.code.toByte() && header[1] == 'a'.code.toByte() &&
                header[2] == 'r'.code.toByte() && header[3] == '!'.code.toByte() -> RAR
            header.size >= 4 && header[0] == '7'.code.toByte() && header[1] == 'z'.code.toByte() &&
                header[2] == 0xBC.toByte() && header[3] == 0xAF.toByte() -> SEVEN_Z
            else -> null
        }

        fun sniff(file: File): ArchiveType? =
            file.inputStream().use { input -> ByteArray(4).also { input.read(it) } }.let { sniff(it) }
    }
}

/** RAR and 7z are solid formats without cheap random access, so pages are extracted once to a folder. */
object ArchiveExtractor {

    /** Maps each image entry to its reading order (0-based); optionally only the first page. */
    fun selectPages(rawNames: List<String>, firstOnly: Boolean): Map<String, Int> {
        val sorted = PageNames.sortedImages(rawNames.map(::normalize))
        return (if (firstOnly) sorted.take(1) else sorted).withIndex().associate { it.value to it.index }
    }

    /** Sequential, zero-padded names also remove any path-traversal risk from archive entry names. */
    fun pageFileName(index: Int, entryName: String): String =
        "%05d.%s".format(index, entryName.substringAfterLast('.', "img").lowercase())

    fun extract(archive: File, type: ArchiveType, outDir: File, firstOnly: Boolean) {
        outDir.mkdirs()
        when (type) {
            ArchiveType.RAR -> extractRar(archive, outDir, firstOnly)
            ArchiveType.SEVEN_Z -> extractSevenZ(archive, outDir, firstOnly)
            ArchiveType.ZIP -> error("ZIP archives are read in place")
        }
    }

    private fun extractRar(archive: File, outDir: File, firstOnly: Boolean) {
        Archive(archive).use { rar ->
            val headers = rar.fileHeaders.filter { !it.isDirectory }
            val pages = selectPages(headers.map { it.fileName }, firstOnly)
            for (header in headers) {
                val name = normalize(header.fileName)
                val index = pages[name] ?: continue
                File(outDir, pageFileName(index, name)).outputStream().use { rar.extractFile(header, it) }
            }
        }
    }

    private fun extractSevenZ(archive: File, outDir: File, firstOnly: Boolean) {
        SevenZFile.builder().setFile(archive).get().use { sevenZ ->
            val pages = selectPages(sevenZ.entries.filter { !it.isDirectory }.map { it.name }, firstOnly)
            val buffer = ByteArray(64 * 1024)
            var entry = sevenZ.nextEntry
            while (entry != null) {
                val name = normalize(entry.name)
                val index = if (entry.isDirectory) null else pages[name]
                if (index != null) {
                    File(outDir, pageFileName(index, name)).outputStream().use { out ->
                        while (true) {
                            val read = sevenZ.read(buffer)
                            if (read < 0) break
                            out.write(buffer, 0, read)
                        }
                    }
                }
                entry = sevenZ.nextEntry
            }
        }
    }

    private fun normalize(name: String) = name.replace('\\', '/')
}
