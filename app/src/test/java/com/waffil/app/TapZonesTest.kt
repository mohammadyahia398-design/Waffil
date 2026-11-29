package com.waffil.app

import com.google.common.truth.Truth.assertThat
import com.waffil.app.ui.reader.TapAction
import com.waffil.app.ui.reader.clampPan
import com.waffil.app.ui.reader.tapAction
import org.junit.Test

class TapZonesTest {
    @Test
    fun leftToRightReading() {
        assertThat(tapAction(0.1f, rtl = false)).isEqualTo(TapAction.PREVIOUS)
        assertThat(tapAction(0.9f, rtl = false)).isEqualTo(TapAction.NEXT)
        assertThat(tapAction(0.5f, rtl = false)).isEqualTo(TapAction.TOGGLE_MENU)
    }

    @Test
    fun rightToLeftReadingFlipsTheSides() {
        assertThat(tapAction(0.1f, rtl = true)).isEqualTo(TapAction.NEXT)
        assertThat(tapAction(0.9f, rtl = true)).isEqualTo(TapAction.PREVIOUS)
    }

    @Test
    fun panIsClampedToTheZoomedEdges() {
        assertThat(clampPan(500f, 2f, 1000f)).isEqualTo(500f)
        assertThat(clampPan(900f, 2f, 1000f)).isEqualTo(500f)
        assertThat(clampPan(-900f, 2f, 1000f)).isEqualTo(-500f)
        assertThat(clampPan(300f, 1f, 1000f)).isEqualTo(0f)
    }
}
