package com.malhaeyo.korean.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Extra colours that Material's scheme has no slot for. */
@Immutable
data class Accents(
    val flame: Color,
    val good: Color,
    val almost: Color,
    val bad: Color,
    val ice: Color,
)

private val LightAccents = Accents(
    flame = Color(0xFFD9603B),
    good = Color(0xFF4A8A5C),
    almost = Color(0xFFB07F00),
    bad = Color(0xFFB8453F),
    ice = Color(0xFF4A8FB5),
)

private val DarkAccents = Accents(
    flame = Color(0xFFEE8A60),
    good = Color(0xFF7DBB8F),
    almost = Color(0xFFE0B23A),
    bad = Color(0xFFE5827A),
    ice = Color(0xFF7DC0DE),
)

val LocalAccents = staticCompositionLocalOf { LightAccents }

// Same notebook layout as Sag's, on a softer, warmer rose-tinted paper.
private val Light = lightColorScheme(
    primary = Color(0xFFB04A63),
    onPrimary = Color(0xFFFFFBFA),
    secondary = Color(0xFF8B6A9E),
    onSecondary = Color.White,
    background = Color(0xFFF8F1EE),
    onBackground = Color(0xFF2A2022),
    surface = Color(0xFFFFFBFA),
    onSurface = Color(0xFF2A2022),
    surfaceVariant = Color(0xFFF2E5E1),
    onSurfaceVariant = Color(0xFF75615F),
    outline = Color(0xFFE2CFCA),
    outlineVariant = Color(0xFFEDDFDA),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFE891A4),
    onPrimary = Color(0xFF2A1519),
    secondary = Color(0xFFC3A6D6),
    onSecondary = Color(0xFF231A28),
    background = Color(0xFF1C1618),
    onBackground = Color(0xFFF1E6E3),
    surface = Color(0xFF251E20),
    onSurface = Color(0xFFF1E6E3),
    surfaceVariant = Color(0xFF30272A),
    onSurfaceVariant = Color(0xFFB39F9C),
    outline = Color(0xFF473B3E),
    outlineVariant = Color(0xFF382E31),
)

val Serif = FontFamily.Serif

private val Type = Typography(
    // serif for content (words, numbers, headings) – sans for UI chrome
    displayLarge = TextStyle(fontFamily = Serif, fontSize = 64.sp, fontWeight = FontWeight.Normal, lineHeight = 68.sp),
    displaySmall = TextStyle(fontSize = 38.sp, fontWeight = FontWeight.Normal, lineHeight = 48.sp),
    headlineLarge = TextStyle(fontFamily = Serif, fontSize = 30.sp, fontWeight = FontWeight.Normal, lineHeight = 36.sp),
    headlineMedium = TextStyle(fontFamily = Serif, fontSize = 25.sp, fontWeight = FontWeight.Normal, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontFamily = Serif, fontSize = 21.sp, fontWeight = FontWeight.Normal, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Serif, fontSize = 19.sp, fontWeight = FontWeight.Normal, lineHeight = 26.sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.4.sp),
)

/** Hangul reads better in the sans system font (Serif falls back unevenly on Samsung phones). */
val KoreanLarge = TextStyle(fontSize = 34.sp, lineHeight = 44.sp, fontWeight = FontWeight.Normal)
val KoreanMedium = TextStyle(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Normal)
val KoreanSmall = TextStyle(fontSize = 18.sp, lineHeight = 25.sp, fontWeight = FontWeight.Normal)

@Composable
fun MalTheme(dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAccents provides if (dark) DarkAccents else LightAccents) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            typography = Type,
            content = content,
        )
    }
}
