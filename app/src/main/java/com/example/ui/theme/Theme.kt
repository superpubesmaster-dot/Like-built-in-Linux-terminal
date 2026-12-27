package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

val LocalTerminalPalette = staticCompositionLocalOf { TerminalPalettes.AdwaitaDark }

private val TermShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

@Composable
fun TermShellTheme(
    palette: TerminalPalette = TerminalPalettes.AdwaitaDark,
    content: @Composable () -> Unit,
) {
    val colorScheme = darkColorScheme(
        primary = palette.accent,
        onPrimary = palette.chromeBackground,
        primaryContainer = palette.surfaceElevated,
        onPrimaryContainer = palette.foreground,
        secondary = palette.promptPath,
        onSecondary = palette.chromeBackground,
        secondaryContainer = palette.surfaceElevated,
        onSecondaryContainer = palette.foreground,
        tertiary = palette.promptUser,
        background = palette.background,
        onBackground = palette.foreground,
        surface = palette.background,
        onSurface = palette.foreground,
        surfaceVariant = palette.surfaceElevated,
        onSurfaceVariant = palette.foregroundMuted,
        surfaceContainerLowest = palette.chromeBackground,
        surfaceContainerLow = palette.chromeBackground,
        surfaceContainer = palette.surfaceElevated,
        surfaceContainerHigh = palette.surfaceElevated,
        surfaceContainerHighest = palette.borderSubtle,
        outline = palette.borderSubtle,
        outlineVariant = palette.borderSubtle,
        error = palette.promptError,
    )

    CompositionLocalProvider(LocalTerminalPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = TermShapes,
            content = content,
        )
    }
}
