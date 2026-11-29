package com.waffil.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.waffil.app.data.settings.ThemeMode

/** Fixed brand green for filled surfaces that carry white text (hero, badges). */
val Brand = Color(0xFF1E594A)

@Immutable
data class WaffilColors(
    val ink: Color,
    val muted: Color,
    val canvas: Color,
    val surface: Color,
    val accent: Color,
    val mint: Color,
)

private val LightColors = WaffilColors(
    ink = Color(0xFF172A27), muted = Color(0xFF71807B), canvas = Color(0xFFF4F6F2),
    surface = Color.White, accent = Brand, mint = Color(0xFFEAF2ED),
)

private val DarkColors = WaffilColors(
    ink = Color(0xFFE3ECE8), muted = Color(0xFF94A39E), canvas = Color(0xFF121816),
    surface = Color(0xFF1B2320), accent = Color(0xFF7FC4AB), mint = Color(0xFF243530),
)

private val AmoledColors = DarkColors.copy(canvas = Color.Black, surface = Color(0xFF0D0F0E), mint = Color(0xFF16201D))

private val LocalWaffilColors = staticCompositionLocalOf { LightColors }

// Screens read these names; they follow the active theme. Keep in sync with DESIGN.md.
val Ink: Color @Composable @ReadOnlyComposable get() = LocalWaffilColors.current.ink
val Muted: Color @Composable @ReadOnlyComposable get() = LocalWaffilColors.current.muted
val Canvas: Color @Composable @ReadOnlyComposable get() = LocalWaffilColors.current.canvas
val Green: Color @Composable @ReadOnlyComposable get() = LocalWaffilColors.current.accent
val Mint: Color @Composable @ReadOnlyComposable get() = LocalWaffilColors.current.mint

@Composable
fun WaffilTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.AMOLED -> true
    }
    val colors = when {
        !dark -> LightColors
        mode == ThemeMode.AMOLED -> AmoledColors
        else -> DarkColors
    }
    val scheme = if (dark) {
        darkColorScheme(
            primary = colors.accent, onPrimary = Color(0xFF0B1F19), background = colors.canvas, onBackground = colors.ink,
            surface = colors.surface, onSurface = colors.ink, surfaceVariant = colors.mint, onSurfaceVariant = colors.muted,
            secondary = Color(0xFF3D6B5C), secondaryContainer = colors.mint, onSecondaryContainer = colors.ink,
            surfaceContainer = colors.surface, surfaceContainerHigh = colors.surface,
        )
    } else {
        lightColorScheme(
            primary = Brand, onPrimary = Color.White, background = colors.canvas,
            surface = colors.surface, onSurface = colors.ink, secondary = Color(0xFFB9D6C9),
        )
    }
    CompositionLocalProvider(LocalWaffilColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
