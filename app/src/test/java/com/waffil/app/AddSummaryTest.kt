package com.waffil.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AddSummaryTest {
    @Test
    fun cleanAddHasNoMessage() {
        assertNull(AddSummary.message(added = 3, skipped = 0, persistFailed = false))
    }

    @Test
    fun onlyUnsupportedFilesExplainsFormats() {
        assertEquals(
            "Unsupported file type. Use CBZ, CBR, CB7, ZIP, RAR or PDF.",
            AddSummary.message(added = 0, skipped = 2, persistFailed = false)
        )
    }

    @Test
    fun mixedResultReportsCounts() {
        assertEquals("2 added, 1 skipped (unsupported type).", AddSummary.message(2, 1, false))
    }

    @Test
    fun persistFailureTakesPriority() {
        assertEquals(
            "Added, but this location may need to be re-added after a restart.",
            AddSummary.message(added = 1, skipped = 1, persistFailed = true)
        )
    }
}
