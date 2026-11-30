package com.waffil.app

import org.junit.Assert.assertEquals
import org.junit.Test

class BookNamesTest {
    @Test
    fun displayNameWins() {
        assertEquals("One Piece 01.cbz", BookNames.resolve("One Piece 01.cbz", "primary:Books/x.cbz"))
    }

    @Test
    fun blankDisplayNameFallsBackToLastSegment() {
        assertEquals("x.cbz", BookNames.resolve("   ", "primary:Books/x.cbz"))
    }

    @Test
    fun nullEverythingUsesFallback() {
        assertEquals(BookNames.FALLBACK, BookNames.resolve(null, null))
        assertEquals(BookNames.FALLBACK, BookNames.resolve("", ""))
    }
}
