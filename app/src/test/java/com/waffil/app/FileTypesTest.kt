package com.waffil.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileTypesTest {
    @Test
    fun extensionIsLowercased() {
        assertEquals("cbz", FileTypes.extensionOf("Chapter 01.CBZ"))
    }

    @Test
    fun nameWithoutDotHasNoExtension() {
        assertEquals("", FileTypes.extensionOf("README"))
    }

    @Test
    fun nullNameIsSafe() {
        assertEquals("", FileTypes.extensionOf(null))
        assertFalse(FileTypes.isSupported(null))
    }

    @Test
    fun onlyLastExtensionCounts() {
        assertEquals("pdf", FileTypes.extensionOf("vol.1.final.pdf"))
    }

    @Test
    fun allComicFormatsAreSupported() {
        listOf("cbz", "cbr", "cb7", "zip", "rar", "pdf").forEach { ext ->
            assertTrue(ext, FileTypes.isSupported("book.$ext"))
        }
    }

    @Test
    fun otherFormatsAreRejected() {
        assertFalse(FileTypes.isSupported("photo.jpg"))
        assertFalse(FileTypes.isSupported("notes.txt"))
        assertFalse(FileTypes.isSupported("archive.7z"))
    }

    @Test
    fun mimeTypesMatchFormats() {
        assertEquals("application/pdf", FileTypes.mimeFor("a.pdf"))
        assertEquals("application/zip", FileTypes.mimeFor("a.cbz"))
        assertEquals("application/zip", FileTypes.mimeFor("a.zip"))
        assertEquals("application/vnd.rar", FileTypes.mimeFor("a.cbr"))
        assertEquals("application/x-7z-compressed", FileTypes.mimeFor("a.cb7"))
        assertEquals("*/*", FileTypes.mimeFor("a.unknown"))
    }
}
