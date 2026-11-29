package com.waffil.app

import com.google.common.truth.Truth.assertThat
import com.waffil.app.data.source.PageNames
import org.junit.Test

class PageNamesTest {
    @Test
    fun sortsNumbersNaturally() {
        val sorted = PageNames.sortedImages(listOf("p10.jpg", "p2.jpg", "p1.jpg"))
        assertThat(sorted).containsExactly("p1.jpg", "p2.jpg", "p10.jpg").inOrder()
    }

    @Test
    fun ignoresNonImagesAndMetadata() {
        val sorted = PageNames.sortedImages(
            listOf("ch1/", "ch1/001.JPG", "ComicInfo.xml", "__MACOSX/._001.jpg", ".hidden.png", "ch1/Thumbs.db")
        )
        assertThat(sorted).containsExactly("ch1/001.JPG")
    }

    @Test
    fun comparesAcrossFolders() {
        assertThat(PageNames.compareNatural("ch2/001.jpg", "ch10/001.jpg")).isLessThan(0)
    }
}
