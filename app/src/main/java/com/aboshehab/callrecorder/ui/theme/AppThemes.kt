package com.aboshehab.callrecorder.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

data class LuxuryThemeSpec(
    val id: Int,
    val nameAr: String,
    val background: Color,
    val surface: Color,
    val primary: Color,
    val secondary: Color,
    val onSurface: Color
)

val LuxuryThemes = listOf(
    LuxuryThemeSpec(0, "أسود وذهبي", Color(0xFF0A0C10), Color(0xFF151922), Color(0xFFD4AF37), Color(0xFFF5D76E), Color(0xFFF3F4F6)),
    LuxuryThemeSpec(1, "كحلي وأزرق كهربائي", Color(0xFF070D19), Color(0xFF111C33), Color(0xFF3B82F6), Color(0xFF60A5FA), Color(0xFFEFF6FF)),
    LuxuryThemeSpec(2, "أسود وأحمر قرمزي", Color(0xFF0C080A), Color(0xFF1B1115), Color(0xFFDC2626), Color(0xFFF87171), Color(0xFFFEF2F2)),
    LuxuryThemeSpec(3, "بنفسجي ملكي", Color(0xFF0D0814), Color(0xFF1A1128), Color(0xFF9333EA), Color(0xFFC084FC), Color(0xFFFAF5FF)),
    LuxuryThemeSpec(4, "أخضر زمردي داكن", Color(0xFF07110D), Color(0xFF10221A), Color(0xFF10B981), Color(0xFF34D399), Color(0xFFECFDF5))
)

data class AppFontSpec(
    val id: Int,
    val nameAr: String,
    val family: FontFamily
)

val AppFonts = listOf(
    AppFontSpec(0, "عصري (Sans-Serif)", FontFamily.SansSerif),
    AppFontSpec(1, "كلاسيكي (Serif)", FontFamily.Serif),
    AppFontSpec(2, "تقني (Monospace)", FontFamily.Monospace),
    AppFontSpec(3, "ناعم (Default)", FontFamily.Default)
)

@Composable
fun CallRecorderTheme(
    themeId: Int,
    fontId: Int,
    content: @Composable () -> Unit
) {
    val spec = LuxuryThemes.getOrElse(themeId) { LuxuryThemes.first() }
    val font = AppFonts.getOrElse(fontId) { AppFonts.first() }.family

    val colorScheme = darkColorScheme(
        primary = spec.primary,
        secondary = spec.secondary,
        background = spec.background,
        surface = spec.surface,
        surfaceVariant = spec.surface.copy(alpha = 0.85f),
        onPrimary = Color(0xFF0A0C10),
        onBackground = spec.onSurface,
        onSurface = spec.onSurface
    )

    val typography = Typography(
        headlineSmall = TextStyle(fontFamily = font, fontWeight = FontWeight.Bold, fontSize = 20.sp),
        titleMedium = TextStyle(fontFamily = font, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
        bodyMedium = TextStyle(fontFamily = font, fontWeight = FontWeight.Normal, fontSize = 14.sp),
        labelMedium = TextStyle(fontFamily = font, fontWeight = FontWeight.Medium, fontSize = 12.sp)
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        content = content
    )
}
