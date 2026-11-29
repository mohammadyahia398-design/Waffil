package com.waffil.app.ui.reader

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize

private const val MAX_SCALE = 4f
private const val DOUBLE_TAP_SCALE = 2.5f

/**
 * Pinch to zoom, double-tap to toggle zoom, and tap reporting (as a 0..1 horizontal fraction).
 * A one-finger drag is only consumed while zoomed, so the pager can still swipe at 1x.
 */
@Composable
fun ZoomableBox(onTap: (Float) -> Unit, content: @Composable () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap(it.x / size.width.coerceAtLeast(1)) },
                    onDoubleTap = {
                        if (scale > 1f) {
                            scale = 1f; offsetX = 0f; offsetY = 0f
                        } else {
                            scale = DOUBLE_TAP_SCALE
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.size > 1 || scale > 1f) {
                            scale = (scale * event.calculateZoom()).coerceIn(1f, MAX_SCALE)
                            val pan = event.calculatePan()
                            offsetX = clampPan(offsetX + pan.x, scale, size.width.toFloat())
                            offsetY = clampPan(offsetY + pan.y, scale, size.height.toFloat())
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offsetX, translationY = offsetY)
    ) { content() }
}

private const val WEBTOON_MAX_SCALE = 3f
private const val WEBTOON_DOUBLE_TAP_SCALE = 2f

/**
 * Zoom for the vertical webtoon strip. Two fingers pinch and pan; one finger keeps scrolling
 * the list (and pans sideways while zoomed). Double-tap zooms on the tapped point or resets.
 * Scaling starts from the top edge so the start of a chapter stays reachable.
 */
@Composable
fun WebtoonZoomBox(onTap: () -> Unit, content: @Composable () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var size by remember { mutableStateOf(IntSize.Zero) }

    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { tap ->
                        if (scale > 1f) {
                            scale = 1f; offsetX = 0f; offsetY = 0f
                        } else {
                            scale = WEBTOON_DOUBLE_TAP_SCALE
                            offsetX = centerFocusOffset(tap.x, scale, size.width.toFloat())
                            offsetY = topFocusOffset(tap.y, scale, size.height.toFloat())
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    do {
                        // Initial pass: runs before the list, so a pinch never turns into a scroll.
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pan = event.calculatePan()
                        if (event.changes.size > 1) {
                            scale = (scale * event.calculateZoom()).coerceIn(1f, WEBTOON_MAX_SCALE)
                            offsetX = clampPan(offsetX + pan.x, scale, size.width.toFloat())
                            offsetY = clampTopPan(offsetY + pan.y, scale, size.height.toFloat())
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (scale > 1f) {
                            // Sideways pan only; the list still receives the drag and scrolls vertically.
                            offsetX = clampPan(offsetX + pan.x, scale, size.width.toFloat())
                        }
                        if (scale <= 1f) { offsetX = 0f; offsetY = 0f }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offsetX
                    translationY = offsetY
                    transformOrigin = TransformOrigin(0.5f, 0f)
                }
        ) { content() }
    }
}
