package com.waffil.app

import com.google.common.truth.Truth.assertThat
import com.waffil.app.data.settings.LibraryDisplay
import com.waffil.app.ui.lock.RELOCK_AFTER_MS
import com.waffil.app.ui.lock.shouldRelock
import org.junit.Test

class DisplayAndLockTest {
    @Test
    fun displayButtonCyclesThroughModes() {
        assertThat(LibraryDisplay.GRID.next()).isEqualTo(LibraryDisplay.COMPACT)
        assertThat(LibraryDisplay.COMPACT.next()).isEqualTo(LibraryDisplay.LIST)
        assertThat(LibraryDisplay.LIST.next()).isEqualTo(LibraryDisplay.GRID)
    }

    @Test
    fun relocksOnlyAfterAMinuteAway() {
        val now = 1_000_000L
        assertThat(shouldRelock(backgroundedAt = 0L, now = now)).isFalse()
        assertThat(shouldRelock(backgroundedAt = now - 5_000L, now = now)).isFalse()
        assertThat(shouldRelock(backgroundedAt = now - RELOCK_AFTER_MS, now = now)).isTrue()
    }
}
