package com.waffil.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class DuoKind {
    BACK, SEARCH, CLOSE, ADD, REFRESH, SORT, FILTERS, SETTINGS, MORE, DELETE,
    DOWNLOAD, DOWNLOAD_DONE, QUEUED, PAUSE, PLAY, SKIP_PREVIOUS, SKIP_NEXT, ERROR, LOCK, BOOK,
    STAR, STAR_OUTLINE, BOOKMARK, BOOKMARK_OUTLINE, GRID, COMPACT, LIST, SWAP, NEW_FOLDER,
    BROWSE, HISTORY, EXTENSIONS, UPDATES,
}

private const val BACK_ALPHA = 0.35f

/**
 * Waffil's small icon set in a duotone style: a faded layer behind a full-colour layer,
 * both taken from [tint]. Drawn on a 24x24 grid, so it follows the theme in light and dark.
 */
@Composable
fun DuoIcon(
    kind: DuoKind,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = LocalContentColor.current,
    iconSize: Dp = 24.dp,
) {
    val semantic = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }
    val mirror = kind == DuoKind.BACK && LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.then(semantic).size(iconSize)) {
        val pen = Pen(this, this.size.width / 24f, tint, tint.copy(alpha = tint.alpha * BACK_ALPHA))
        if (mirror) {
            scale(-1f, 1f) { pen.draw(kind) }
        } else {
            pen.draw(kind)
        }
    }
}

private class Pen(val s: DrawScope, val u: Float, val f: Color, val b: Color) {

    fun rr(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color) =
        s.drawRoundRect(c, Offset(x * u, y * u), Size(w * u, h * u), CornerRadius(r * u, r * u))

    fun dot(cx: Float, cy: Float, r: Float, c: Color) =
        s.drawCircle(c, r * u, Offset(cx * u, cy * u))

    fun ring(cx: Float, cy: Float, r: Float, c: Color, w: Float = 2f) =
        s.drawCircle(c, r * u, Offset(cx * u, cy * u), style = Stroke(w * u))

    fun line(x1: Float, y1: Float, x2: Float, y2: Float, c: Color, w: Float = 2f) =
        s.drawLine(c, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), strokeWidth = w * u, cap = StrokeCap.Round)

    private fun path(pts: FloatArray, closed: Boolean): Path {
        val p = Path()
        p.moveTo(pts[0] * u, pts[1] * u)
        var i = 2
        while (i < pts.size) {
            p.lineTo(pts[i] * u, pts[i + 1] * u)
            i += 2
        }
        if (closed) p.close()
        return p
    }

    fun stroke(pts: FloatArray, c: Color, w: Float = 2f, closed: Boolean = false) =
        s.drawPath(path(pts, closed), c, style = Stroke(w * u, cap = StrokeCap.Round, join = StrokeJoin.Round))

    fun fill(pts: FloatArray, c: Color) = s.drawPath(path(pts, true), c)

    fun arc(cx: Float, cy: Float, r: Float, start: Float, sweep: Float, c: Color, w: Float = 2f) =
        s.drawArc(
            c, start, sweep, false,
            Offset((cx - r) * u, (cy - r) * u), Size(2f * r * u, 2f * r * u),
            style = Stroke(w * u, cap = StrokeCap.Round),
        )

    private fun starPoints(): FloatArray {
        val out = FloatArray(20)
        for (i in 0 until 10) {
            val angle = -PI / 2.0 + i * PI / 5.0
            val r = if (i % 2 == 0) 9f else 4.2f
            out[i * 2] = 12f + r * cos(angle).toFloat()
            out[i * 2 + 1] = 12.6f + r * sin(angle).toFloat()
        }
        return out
    }

    private fun bookmarkPoints() = floatArrayOf(7f, 4f, 17f, 4f, 17f, 20f, 12f, 16f, 7f, 20f)

    fun draw(kind: DuoKind) {
        when (kind) {
            DuoKind.BACK -> {
                rr(3f, 3f, 18f, 18f, 5f, b)
                stroke(floatArrayOf(13.5f, 7.5f, 9f, 12f, 13.5f, 16.5f), f, 2.4f)
            }
            DuoKind.SEARCH -> {
                dot(10.5f, 10.5f, 6.5f, b)
                ring(10.5f, 10.5f, 6.5f, f)
                line(15.5f, 15.5f, 20f, 20f, f, 2.4f)
            }
            DuoKind.CLOSE -> {
                rr(3f, 3f, 18f, 18f, 5f, b)
                line(8.5f, 8.5f, 15.5f, 15.5f, f, 2.2f)
                line(15.5f, 8.5f, 8.5f, 15.5f, f, 2.2f)
            }
            DuoKind.ADD -> {
                rr(3f, 3f, 18f, 18f, 5f, b)
                line(12f, 7.5f, 12f, 16.5f, f, 2.2f)
                line(7.5f, 12f, 16.5f, 12f, f, 2.2f)
            }
            DuoKind.REFRESH -> {
                dot(12f, 12f, 4.5f, b)
                arc(12f, 12f, 7.5f, -50f, 270f, f)
                val a = 220.0 * PI / 180.0
                val c = cos(a).toFloat()
                val sn = sin(a).toFloat()
                val ex = 12f + 7.5f * c
                val ey = 12f + 7.5f * sn
                fill(
                    floatArrayOf(
                        ex - sn * 3.4f, ey + c * 3.4f,
                        ex + c * 3.4f, ey + sn * 3.4f,
                        ex - c * 3.4f, ey - sn * 3.4f,
                    ),
                    f,
                )
            }
            DuoKind.SORT -> {
                rr(3f, 3f, 18f, 18f, 5f, b)
                line(7f, 8f, 17f, 8f, f)
                line(7f, 12f, 14f, 12f, f)
                line(7f, 16f, 11f, 16f, f)
            }
            DuoKind.FILTERS -> {
                line(4f, 8f, 20f, 8f, b)
                line(4f, 16f, 20f, 16f, b)
                dot(14.5f, 8f, 3f, f)
                dot(9.5f, 16f, 3f, f)
            }
            DuoKind.SETTINGS -> {
                rr(2.5f, 4f, 19f, 7f, 3.5f, b)
                rr(2.5f, 13f, 19f, 7f, 3.5f, b)
                dot(17.5f, 7.5f, 2.4f, f)
                dot(6.5f, 16.5f, 2.4f, f)
            }
            DuoKind.MORE -> {
                dot(12f, 5.5f, 1.9f, b)
                dot(12f, 12f, 1.9f, f)
                dot(12f, 18.5f, 1.9f, b)
            }
            DuoKind.DELETE -> {
                rr(5.5f, 8f, 13f, 12.5f, 3f, b)
                line(4f, 6f, 20f, 6f, f)
                stroke(floatArrayOf(9f, 6f, 9f, 3.8f, 15f, 3.8f, 15f, 6f), f)
                line(10f, 11.5f, 10f, 16.5f, f)
                line(14f, 11.5f, 14f, 16.5f, f)
            }
            DuoKind.DOWNLOAD -> {
                rr(4f, 16f, 16f, 4.5f, 2.2f, b)
                line(12f, 3.5f, 12f, 14f, f)
                stroke(floatArrayOf(7.5f, 10f, 12f, 14.5f, 16.5f, 10f), f)
            }
            DuoKind.DOWNLOAD_DONE -> {
                rr(4f, 16f, 16f, 4.5f, 2.2f, b)
                stroke(floatArrayOf(7f, 9.5f, 10.8f, 13.3f, 17f, 5.5f), f, 2.2f)
            }
            DuoKind.QUEUED -> {
                fill(floatArrayOf(8f, 5f, 16f, 5f, 12f, 12f), b)
                stroke(floatArrayOf(8f, 4f, 16f, 4f, 12f, 12f, 16f, 20f, 8f, 20f, 12f, 12f), f, 1.8f, closed = true)
                fill(floatArrayOf(9.6f, 18.8f, 14.4f, 18.8f, 12f, 15.6f), f)
            }
            DuoKind.PAUSE -> {
                rr(5.5f, 4.5f, 5f, 15f, 2f, b)
                rr(13.5f, 4.5f, 5f, 15f, 2f, f)
            }
            DuoKind.PLAY -> {
                fill(floatArrayOf(7f, 5f, 19f, 12f, 7f, 19f), b)
                stroke(floatArrayOf(7f, 5f, 19f, 12f, 7f, 19f), f, 2f, closed = true)
            }
            DuoKind.SKIP_PREVIOUS -> {
                fill(floatArrayOf(18f, 6f, 18f, 18f, 9f, 12f), b)
                stroke(floatArrayOf(18f, 6f, 18f, 18f, 9f, 12f), f, 2f, closed = true)
                line(6f, 5.5f, 6f, 18.5f, f, 2.4f)
            }
            DuoKind.SKIP_NEXT -> {
                fill(floatArrayOf(6f, 6f, 6f, 18f, 15f, 12f), b)
                stroke(floatArrayOf(6f, 6f, 6f, 18f, 15f, 12f), f, 2f, closed = true)
                line(18f, 5.5f, 18f, 18.5f, f, 2.4f)
            }
            DuoKind.ERROR -> {
                dot(12f, 12f, 9.5f, b)
                line(12f, 7f, 12f, 12.5f, f, 2.2f)
                dot(12f, 16.5f, 1.4f, f)
            }
            DuoKind.LOCK -> {
                rr(5f, 10f, 14f, 11f, 3f, b)
                arc(12f, 8f, 3.6f, 180f, 180f, f)
                line(8.4f, 8f, 8.4f, 10.5f, f)
                line(15.6f, 8f, 15.6f, 10.5f, f)
                dot(12f, 15f, 1.6f, f)
            }
            DuoKind.BOOK -> {
                rr(3f, 5f, 18f, 15f, 3f, b)
                line(12f, 6.5f, 12f, 18.5f, f)
                line(6.5f, 9.5f, 9.5f, 9.5f, f)
                line(6.5f, 13f, 9.5f, 13f, f)
                line(14.5f, 9.5f, 17.5f, 9.5f, f)
                line(14.5f, 13f, 17.5f, 13f, f)
            }
            DuoKind.STAR -> {
                fill(starPoints(), f)
                stroke(starPoints(), f, 1.6f, closed = true)
            }
            DuoKind.STAR_OUTLINE -> {
                fill(starPoints(), b)
                stroke(starPoints(), f, 1.8f, closed = true)
            }
            DuoKind.BOOKMARK -> {
                fill(bookmarkPoints(), f)
                stroke(bookmarkPoints(), f, 1.6f, closed = true)
            }
            DuoKind.BOOKMARK_OUTLINE -> {
                fill(bookmarkPoints(), b)
                stroke(bookmarkPoints(), f, 1.8f, closed = true)
            }
            DuoKind.GRID -> {
                rr(3.5f, 3.5f, 7.5f, 7.5f, 2.2f, f)
                rr(13f, 3.5f, 7.5f, 7.5f, 2.2f, b)
                rr(3.5f, 13f, 7.5f, 7.5f, 2.2f, b)
                rr(13f, 13f, 7.5f, 7.5f, 2.2f, b)
            }
            DuoKind.COMPACT -> {
                rr(3f, 4f, 5.2f, 6.5f, 1.6f, f)
                rr(9.4f, 4f, 5.2f, 6.5f, 1.6f, b)
                rr(15.8f, 4f, 5.2f, 6.5f, 1.6f, b)
                rr(3f, 13.5f, 5.2f, 6.5f, 1.6f, b)
                rr(9.4f, 13.5f, 5.2f, 6.5f, 1.6f, b)
                rr(15.8f, 13.5f, 5.2f, 6.5f, 1.6f, b)
            }
            DuoKind.LIST -> {
                rr(3f, 3.5f, 18f, 7.5f, 2.5f, f)
                rr(3f, 13f, 18f, 7.5f, 2.5f, b)
            }
            DuoKind.SWAP -> {
                line(8f, 19f, 8f, 5f, f)
                stroke(floatArrayOf(4.5f, 8.5f, 8f, 5f, 11.5f, 8.5f), f)
                line(16f, 5f, 16f, 19f, b, 2.2f)
                stroke(floatArrayOf(12.5f, 15.5f, 16f, 19f, 19.5f, 15.5f), f)
            }
            DuoKind.NEW_FOLDER -> {
                rr(3f, 4.5f, 8.5f, 6f, 2.2f, b)
                rr(3f, 7f, 18f, 13.5f, 3f, b)
                line(12f, 10.8f, 12f, 16.8f, f)
                line(9f, 13.8f, 15f, 13.8f, f)
            }
            DuoKind.BROWSE -> {
                dot(12f, 12f, 9.5f, b)
                fill(floatArrayOf(15.8f, 8.2f, 13.6f, 13.6f, 8.2f, 15.8f, 10.4f, 10.4f), f)
            }
            DuoKind.HISTORY -> {
                dot(12f, 12f, 9.5f, b)
                stroke(floatArrayOf(12f, 6.8f, 12f, 12f, 15.6f, 14.2f), f, 2.2f)
            }
            DuoKind.EXTENSIONS -> {
                rr(4f, 8.5f, 16f, 11.5f, 3f, b)
                rr(8.5f, 3.5f, 7f, 6f, 2.2f, f)
                line(8f, 14.5f, 16f, 14.5f, f)
            }
            DuoKind.UPDATES -> {
                fill(floatArrayOf(12f, 3.5f, 16.5f, 6f, 17.5f, 11f, 18f, 15f, 20f, 17.5f, 4f, 17.5f, 6f, 15f, 6.5f, 11f, 7.5f, 6f), b)
                line(4.5f, 17.5f, 19.5f, 17.5f, f, 2.2f)
                arc(12f, 18.5f, 2.6f, 0f, 180f, f, 2.2f)
                dot(12f, 3.2f, 1.3f, f)
            }
        }
    }
}
