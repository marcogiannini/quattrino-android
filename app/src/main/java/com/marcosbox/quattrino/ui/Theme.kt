@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.marcosbox.quattrino.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.marcosbox.quattrino.R

/** I colori del tema "Notte" della web app, scuro e chiaro. */
data class Palette(
    val dark: Boolean, val bg: Color, val surface: Color, val raised: Color, val text: Color, val muted: Color,
    val line: Color, val lineStrong: Color, val accent: Color, val accentInk: Color, val track: Color,
)

private val DARK = Palette(
    true, Color(0xFF000000), Color(0xFF0F0F0F), Color(0xFF1A1A1A), Color(0xFFFFFFFF), Color(0xFFA3A3A3),
    Color(0xFF2B2B2B), Color(0xFF4A4A4A), Color(0xFFFF6A00), Color(0xFFFF6A00), Color(0xFF262626),
)
private val LIGHT = Palette(
    false, Color(0xFFFFFFFF), Color(0xFFF5F5F5), Color(0xFFEBEBEB), Color(0xFF000000), Color(0xFF595959),
    Color(0xFFDCDCDC), Color(0xFF8A8A8A), Color(0xFFFF6A00), Color(0xFFB34700), Color(0xFFE2E2E2),
)

val LocalPalette = staticCompositionLocalOf { DARK }

private fun family(weight: Int, width: Float) = Font(
    R.font.archivo, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
)

val BodyFont = FontFamily(listOf(400, 500, 600, 700, 800).map { family(it, 100f) })
val HeadFont = FontFamily(family(800, 75f))
val BigFont = FontFamily(family(800, 62f))

@Composable
fun QuattrinoTheme(dark: Boolean, content: @Composable () -> Unit) {
    val p = if (dark) DARK else LIGHT
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val colors = base.copy(
        primary = p.accent, onPrimary = Color.Black, primaryContainer = p.accent, onPrimaryContainer = Color.Black,
        secondaryContainer = p.raised, onSecondaryContainer = p.text,
        background = p.bg, onBackground = p.text, surface = p.bg, onSurface = p.text, onSurfaceVariant = p.muted,
        surfaceContainer = p.surface, surfaceContainerHigh = p.surface, surfaceContainerHighest = p.raised,
        surfaceContainerLow = p.surface, outline = p.lineStrong, outlineVariant = p.line,
    )
    val t = Typography()
    fun androidx.compose.ui.text.TextStyle.body() = copy(fontFamily = BodyFont)
    val type = Typography(
        displayLarge = t.displayLarge.body(), displayMedium = t.displayMedium.body(), displaySmall = t.displaySmall.body(),
        headlineLarge = t.headlineLarge.body(), headlineMedium = t.headlineMedium.body(), headlineSmall = t.headlineSmall.body(),
        titleLarge = t.titleLarge.body(), titleMedium = t.titleMedium.body(), titleSmall = t.titleSmall.body(),
        bodyLarge = t.bodyLarge.body(), bodyMedium = t.bodyMedium.body(), bodySmall = t.bodySmall.body(),
        labelLarge = t.labelLarge.body(), labelMedium = t.labelMedium.body(), labelSmall = t.labelSmall.body(),
    )
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = colors, typography = type, content = content)
    }
}
