package com.waffil.app

import com.google.common.truth.Truth.assertThat
import com.waffil.app.ui.reader.TapAction
import com.waffil.app.ui.reader.centerFocusOffset
import com.waffil.app.ui.reader.clampPan
import com.waffil.app.ui.reader.clampTopPan
import com.waffil.app.ui.reader.topFocusOffset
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

    @Test
    fun webtoonPanStaysInsideContent() {
        assertThat(clampTopPan(100f, 2f, 1000f)).isEqualTo(0f)
        assertThat(clampTopPan(-1500f, 2f, 1000f)).isEqualTo(-1000f)
        assertThat(clampTopPan(-400f, 1f, 1000f)).isEqualTo(0f)
    }

    @Test
    fun doubleTapKeepsTappedPointUnderFinger() {
        // Center origin: tapping the left quarter at 2x shifts content right by a quarter width.
        assertThat(centerFocusOffset(250f, 2f, 1000f)).isEqualTo(250f)
        assertThat(centerFocusOffset(500f, 2f, 1000f)).isEqualTo(0f)
        // Top origin: tapping y = 300 at 2x moves content up by 300.
        assertThat(topFocusOffset(300f, 2f, 1000f)).isEqualTo(-300f)
        assertThat(topFocusOffset(900f, 3f, 1000f)).isEqualTo(-1800f)
    }
}
