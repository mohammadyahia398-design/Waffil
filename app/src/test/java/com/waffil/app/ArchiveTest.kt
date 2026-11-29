package com.waffil.app

import com.google.common.truth.Truth.assertThat
import com.waffil.app.data.source.ArchiveExtractor
import com.waffil.app.data.source.ArchiveType
import org.junit.Test

class ArchiveTest {
    @Test
    fun sniffsRealContainerRegardlessOfExtension() {
        assertThat(ArchiveType.sniff(byteArrayOf(0x50, 0x4B, 3, 4))).isEqualTo(ArchiveType.ZIP)
        assertThat(ArchiveType.sniff("Rar!".toByteArray())).isEqualTo(ArchiveType.RAR)
        assertThat(ArchiveType.sniff(byteArrayOf('7'.code.toByte(), 'z'.code.toByte(), 0xBC.toByte(), 0xAF.toByte()))).isEqualTo(ArchiveType.SEVEN_Z)
        assertThat(ArchiveType.sniff(byteArrayOf(1, 2, 3, 4))).isNull()
    }

    @Test
    fun selectsPagesInReadingOrder() {
        val pages = ArchiveExtractor.selectPages(listOf("c\\p10.jpg", "c\\p2.jpg", "notes.txt", "c\\p1.JPG"), firstOnly = false)
        assertThat(pages).containsExactly("c/p1.JPG", 0, "c/p2.jpg", 1, "c/p10.jpg", 2)
    }

    @Test
    fun firstOnlyKeepsJustTheCover() {
        val pages = ArchiveExtractor.selectPages(listOf("b.png", "a.png"), firstOnly = true)
        assertThat(pages).containsExactly("a.png", 0)
    }

    @Test
    fun pageFileNamesAreSafeAndSortable() {
        assertThat(ArchiveExtractor.pageFileName(7, "../../evil/Page.PNG")).isEqualTo("00007.png")
    }
}
