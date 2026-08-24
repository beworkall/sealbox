package com.beworkall.medialocker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import com.beworkall.medialocker.data.ThemeMode

private val DarkScheme = darkColorScheme(
    primary = Steel.Brass,
    onPrimary = Steel.Ink,
    primaryContainer = Steel.BrassDim,
    onPrimaryContainer = Steel.Chalk,
    secondary = Steel.Verdigris,
    onSecondary = Steel.Ink,
    background = Steel.Ink,
    onBackground = Steel.Chalk,
    surface = Steel.Slab,
    onSurface = Steel.Chalk,
    surfaceVariant = Steel.Plate,
    onSurfaceVariant = Steel.Muted,
    outline = Steel.Etch,
    outlineVariant = Steel.Rivet,
    error = Steel.Rust,
    onError = Steel.Chalk
)

private val LightScheme = lightColorScheme(
    primary = Steel.BrassDeep,
    onPrimary = Steel.Paper,
    primaryContainer = Steel.Brass,
    onPrimaryContainer = Steel.Ink,
    secondary = Steel.Verdigris,
    onSecondary = Steel.Paper,
    background = Steel.Paper,
    onBackground = Steel.Ink,
    surface = Steel.PaperPlate,
    onSurface = Steel.Ink,
    surfaceVariant = Steel.PaperRivet,
    onSurfaceVariant = Steel.PaperMuted,
    outline = Steel.PaperEtch,
    outlineVariant = Steel.PaperRivet,
    error = Steel.Rust,
    onError = Steel.Paper
)

@Composable
fun LockerTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        typography = LockerTypography,
        content = content
    )
}
