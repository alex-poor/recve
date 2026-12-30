package com.recve.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Deep slate-navy surfaces with an emerald accent — calm, modern, legible in the dark.
private val DarkColors = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF04221A),
    primaryContainer = Color(0xFF0E3B2C),
    onPrimaryContainer = Color(0xFF6EE7B7),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF042430),
    secondaryContainer = Color(0xFF123B4B),
    onSecondaryContainer = Color(0xFF7DD3FC),
    tertiary = Color(0xFFA78BFA),
    onTertiary = Color(0xFF221046),
    background = Color(0xFF0A0F1C),
    onBackground = Color(0xFFE6EBF4),
    surface = Color(0xFF0E1423),
    onSurface = Color(0xFFE6EBF4),
    surfaceVariant = Color(0xFF1B2335),
    onSurfaceVariant = Color(0xFF9FB0C7),
    surfaceContainerLowest = Color(0xFF080C16),
    surfaceContainerLow = Color(0xFF111826),
    surfaceContainer = Color(0xFF151D2D),
    surfaceContainerHigh = Color(0xFF1B2435),
    surfaceContainerHighest = Color(0xFF212C40),
    outline = Color(0xFF3A465C),
    outlineVariant = Color(0xFF26314A),
    error = Color(0xFFF87171),
    onError = Color(0xFF2A0A0A),
    errorContainer = Color(0xFF4C1515),
    onErrorContainer = Color(0xFFFCA5A5),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun RecveTheme(
    // Designed dark-first; keep it dark for a consistent, polished look.
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = DarkColors,
        shapes = AppShapes,
        content = content,
    )
}
