package com.waffil.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyLibraryTest {
    @Test
    fun nullOrEmptyGivesEmptyList() {
        assertTrue(LegacyLibrary.parse(null) { it }.isEmpty())
        assertTrue(LegacyLibrary.parse(emptySet()) { it }.isEmpty())
    }

    @Test
    fun blanksAreDroppedAndValuesTrimmed() {
        val result = LegacyLibrary.parse(setOf("  content://a/1  ", "", "   ")) { it.substringAfterLast('/') }
        assertEquals(listOf(LegacyEntry("content://a/1", "1")), result)
    }

    @Test
    fun duplicatesAfterTrimmingAreMerged() {
        val result = LegacyLibrary.parse(setOf("content://a/1", " content://a/1")) { "n" }
        assertEquals(1, result.size)
    }

    @Test
    fun resultIsSortedForStableMigration() {
        val result = LegacyLibrary.parse(setOf("content://b", "content://a")) { it }
        assertEquals(listOf("content://a", "content://b"), result.map { it.uri })
    }
}
