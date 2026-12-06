package com.nexogram.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object NexoColors {
    val Accent = Color(0xFF4C8DFF)
    val TextSecondary = Color(0xFFB4BAD0)
    val Error = Color(0xFFFF7A7A)
    val Field = Color(0x335B6FA6)
    val FieldBorder = Color(0x66FFFFFF)
    val Disabled = Color(0x405B6FA6)

    /** Фон как на макетах: сверху сине-фиолетовое свечение, ниже тёмный navy. */
    val Background: Brush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to Color(0xFF2E86C9),
            0.14f to Color(0xFF4B46D8),
            0.38f to Color(0xFF1C2038),
            1.00f to Color(0xFF12141F),
        )
    )
}

private val Scheme = darkColorScheme(
    primary = NexoColors.Accent,
    background = Color(0xFF12141F),
    surface = Color(0xFF1C2038),
    onBackground = Color.White,
    onSurface = Color.White,
)

@Composable
fun NexoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
