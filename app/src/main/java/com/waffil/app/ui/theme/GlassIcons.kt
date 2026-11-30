package com.waffil.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class GlassKind { LIBRARY, BROWSE, HISTORY, DOWNLOADS, UPDATES, EXTENSIONS, SETTINGS }

private val BackLight = Color(0xFFD13F69)
private val BackDark = Color(0xFF8E1F43)
private val GlassTint = Color(0xFFE58AA5)
private val GlowColor = Color(0xFFA02448)

private const val FRONT = 0.64f
private const val FRONT_X = 0.06f
private const val FRONT_Y = 0.32f

/**
 * Waffil's own icon: a solid burgundy shape behind a frosted glass shape that carries the symbol.
 * The frost is a real blur on Android 12+; older versions skip the blur and keep the tint.
 */
@Composable
fun GlassIcon(
    kind: GlassKind,
    modifier: Modifier = Modifier,
    iconSize: Dp = 34.dp,
    contentDescription: String? = null,
) {
    val shape = RoundedCornerShape(iconSize * 0.2f)
    val semantic = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }
    Box(modifier.then(semantic).size(iconSize)) {
        Canvas(Modifier.fillMaxSize()) {
            val s = size.width
            drawOval(GlowColor.copy(alpha = 0.22f), topLeft = Offset(s * 0.1f, s * 0.9f), size = Size(s * 0.56f, s * 0.09f))
            drawBack(s)
        }
        Box(
            Modifier
                .offset(x = iconSize * FRONT_X, y = iconSize * FRONT_Y)
                .size(iconSize * FRONT)
                .clip(shape)
        ) {
            // The back shape again, blurred and clipped to the front: this is the frosted part.
            Canvas(Modifier.fillMaxSize().blur(5.dp)) {
                val s = size.width / FRONT
                translate(left = -s * FRONT_X, top = -s * FRONT_Y) { drawBack(s) }
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(GlassTint.copy(alpha = 0.62f), GlassTint.copy(alpha = 0.38f)))
                )
            )
            Canvas(Modifier.fillMaxSize()) { drawSymbol(kind) }
            Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.75f), shape))
        }
    }
}

private fun DrawScope.drawBack(s: Float) {
    val left = s * 0.26f
    val top = s * 0.02f
    val side = s * 0.58f
    rotate(9f, pivot = Offset(left + side / 2, top + side / 2)) {
        drawRoundRect(
            brush = Brush.linearGradient(
                listOf(BackLight, BackDark),
                start = Offset(left, top),
                end = Offset(left + side, top + side),
            ),
            topLeft = Offset(left, top),
            size = Size(side, side),
            cornerRadius = CornerRadius(s * 0.16f),
        )
    }
}

/** Symbols are drawn on a 44 x 44 grid and scaled to the front shape. */
private fun DrawScope.drawSymbol(kind: GlassKind) {
    val u = size.width / 44f
    val white = Color.White
    val stroke = Stroke(width = 3.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)

    fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
        drawLine(white, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), strokeWidth = 3.2f * u, cap = StrokeCap.Round)

    fun ring(cx: Float, cy: Float, r: Float) = drawCircle(white, r * u, Offset(cx * u, cy * u), style = stroke)
    fun dot(cx: Float, cy: Float, r: Float) = drawCircle(white, r * u, Offset(cx * u, cy * u))
    fun path(block: Path.() -> Unit) = drawPath(Path().apply(block), white, style = stroke)
    fun Path.go(x: Float, y: Float) = moveTo(x * u, y * u)
    fun Path.to(x: Float, y: Float) = lineTo(x * u, y * u)

    when (kind) {
        GlassKind.LIBRARY -> {
            line(13f, 12f, 13f, 32f)
            line(22f, 12f, 22f, 32f)
            line(30f, 13f, 35f, 31f)
        }
        GlassKind.BROWSE -> {
            ring(22f, 22f, 12f)
            path { go(27f, 17f); to(24f, 24f); to(17f, 27f); to(20f, 20f); close() }
        }
        GlassKind.HISTORY -> {
            ring(22f, 22f, 12f)
            path { go(22f, 15f); to(22f, 22f); to(27f, 25f) }
        }
        GlassKind.DOWNLOADS -> {
            line(22f, 10f, 22f, 26f)
            path { go(15f, 20f); to(22f, 27f); to(29f, 20f) }
            line(14f, 34f, 30f, 34f)
        }
        GlassKind.UPDATES -> {
            path {
                go(15f, 28f)
                to(15f, 20f)
                arcTo(Rect(15f * u, 13f * u, 29f * u, 27f * u), 180f, 180f, false)
                to(29f, 28f)
            }
            line(13f, 28f, 31f, 28f)
            line(20f, 33f, 24f, 33f)
        }
        GlassKind.EXTENSIONS -> {
            drawRoundRect(
                white,
                topLeft = Offset(13f * u, 18f * u),
                size = Size(18f * u, 15f * u),
                cornerRadius = CornerRadius(3f * u),
                style = stroke,
            )
            ring(22f, 13f, 3.5f)
        }
        GlassKind.SETTINGS -> {
            line(12f, 14f, 32f, 14f)
            line(12f, 22f, 32f, 22f)
            line(12f, 30f, 32f, 30f)
            dot(18f, 14f, 2.6f)
            dot(27f, 22f, 2.6f)
            dot(19f, 30f, 2.6f)
        }
    }
}
