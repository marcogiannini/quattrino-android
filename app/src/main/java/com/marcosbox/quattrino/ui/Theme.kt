package com.marcosbox.quattrino.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Orange = Color(0xFFFF6A00)
val Muted = Color(0xFFA3A3A3)

private val colors = darkColorScheme(
    primary = Orange, onPrimary = Color.Black,
    primaryContainer = Orange, onPrimaryContainer = Color.Black,
    secondaryContainer = Color(0xFF3A2414), onSecondaryContainer = Color.White,
    background = Color.Black, onBackground = Color.White,
    surface = Color.Black, onSurface = Color.White, onSurfaceVariant = Muted,
    surfaceContainer = Color(0xFF121212), surfaceContainerHigh = Color(0xFF1A1A1A),
    surfaceContainerHighest = Color(0xFF242424), surfaceContainerLow = Color(0xFF0C0C0C),
    outline = Color(0xFF595959), outlineVariant = Color(0xFF262626),
)

@Composable
fun QuattrinoTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = colors, content = content)
