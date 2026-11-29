package com.waffil.app.ui.reader

enum class TapAction { PREVIOUS, NEXT, TOGGLE_MENU }

/** Left and right quarters turn pages (direction follows reading mode); the middle toggles the menu. */
fun tapAction(fraction: Float, rtl: Boolean): TapAction = when {
    fraction < 0.25f -> if (rtl) TapAction.NEXT else TapAction.PREVIOUS
    fraction > 0.75f -> if (rtl) TapAction.PREVIOUS else TapAction.NEXT
    else -> TapAction.TOGGLE_MENU
}

/** Keeps a zoomed page from being dragged past its edges. */
fun clampPan(pan: Float, scale: Float, extent: Float): Float {
    val max = extent * (scale - 1f) / 2f
    return pan.coerceIn(-max, max)
}

/** Keeps a vertical offset inside the content when scaling from the top edge (webtoon zoom). */
fun clampTopPan(pan: Float, scale: Float, extent: Float): Float =
    pan.coerceIn(-(scale - 1f).coerceAtLeast(0f) * extent, 0f)

/** Horizontal offset that keeps the tapped x under the finger when zooming from the center. */
fun centerFocusOffset(tap: Float, scale: Float, extent: Float): Float =
    clampPan((extent / 2f - tap) * (scale - 1f), scale, extent)

/** Vertical offset that keeps the tapped y under the finger when zooming from the top edge. */
fun topFocusOffset(tap: Float, scale: Float, extent: Float): Float =
    clampTopPan(-tap * (scale - 1f), scale, extent)
