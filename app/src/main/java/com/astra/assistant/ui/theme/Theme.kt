package com.astra.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ObsidianBg = Color(0xFF070B14)
val SurfaceDark = Color(0xFF101828)
val SurfaceCard = Color(0xFF162033)
val AstraCyan = Color(0xFF22D3EE)
val AstraIndigo = Color(0xFF6366F1)
val AstraEmerald = Color(0xFF34D399)
val AstraCoral = Color(0xFFFB7185)
val AstraAmber = Color(0xFFFBBF24)
val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)

private val AstraColorScheme = darkColorScheme(
    primary = AstraCyan,
    onPrimary = ObsidianBg,
    secondary = AstraIndigo,
    onSecondary = TextPrimary,
    tertiary = AstraEmerald,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceCard,
    onSurfaceVariant = TextSecondary,
    error = AstraCoral,
    onError = ObsidianBg
)

@Composable
fun AstraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AstraColorScheme,
        content = content
    )
}
