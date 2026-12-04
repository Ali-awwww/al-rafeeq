package com.aistudio.rafeeq.app.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val RafeeqColorScheme = darkColorScheme(
    primary = RafeeqColors.Teal,
    secondary = RafeeqColors.Gold,
    background = RafeeqColors.Background,
    surface = RafeeqColors.Surface,
    surfaceVariant = RafeeqColors.SurfaceSecondary,
    onBackground = RafeeqColors.Text,
    onSurface = RafeeqColors.Text,
    onSurfaceVariant = RafeeqColors.TextSecondary,
    outline = RafeeqColors.Divider,
    error = RafeeqColors.Error,
)

/** The single app theme — one coherent Apple-dark theme, no switcher. */
@Composable
fun RafeeqTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RafeeqColorScheme,
        typography = RafeeqTypography,
        content = content,
    )
}
