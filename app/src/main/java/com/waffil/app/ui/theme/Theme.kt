package com.waffil.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFF172A27)
val Muted = Color(0xFF71807B)
val Canvas = Color(0xFFF4F6F2)
val Green = Color(0xFF1E594A)
val Mint = Color(0xFFEAF2ED)

// Keep in sync with DESIGN.md.
@Composable
fun WaffilTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Green, onPrimary = Color.White, background = Canvas,
            surface = Color.White, onSurface = Ink, secondary = Color(0xFFB9D6C9),
        ),
        content = content,
    )
}
