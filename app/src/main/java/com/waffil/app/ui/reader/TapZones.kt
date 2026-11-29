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
