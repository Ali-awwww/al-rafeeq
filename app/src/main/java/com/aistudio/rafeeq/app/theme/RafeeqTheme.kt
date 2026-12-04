package com.aistudio.rafeeq.app.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.aistudio.rafeeq.app.R

/**
 * One coherent Apple-dark theme (SPEC §5). Token values are knowledge
 * from the Muslim Assistant default theme (CYBER_HUD_BLUE): the teal is
 * 0xFF00F5D4 — the 0xFF14B8A6 seen in discussion is NOT a theme token.
 * No second theme, no theme switcher (lesson: one coherent theme).
 */
object RafeeqColors {
    val Background = Color(0xFF050816)
    val Surface = Color(0xFF0B1224)
    val SurfaceSecondary = Color(0xFF111C35)
    val Divider = Color(0xFF23406D)
    val Text = Color(0xFFF3F7FF)
    val TextSecondary = Color(0xFFA8B7D6)
    val Teal = Color(0xFF00F5D4)
    val Gold = Color(0xFFE8C547)
    val Error = Color(0xFFFF6B6B)
    val Success = Color(0xFF00E5A8)
}

/** KFGQPC Uthman Taha Naskh, bundled unmodified (see res/font/FONT-LICENSE.md).
 *  Fallback if the font is ever forbidden: Amiri Quran (SIL OFL 1.1). */
val QuranFontFamily: FontFamily = FontFamily(
    Font(R.font.kfgqpc_uthman_taha_naskh, FontWeight.Normal),
)

/** UI type uses the system font (no second bundled font to keep the APK small). */
val RafeeqTypography: Typography = Typography(
    headlineMedium = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = RafeeqColors.Text),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = RafeeqColors.Text),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = RafeeqColors.Text),
    bodyLarge = TextStyle(fontSize = 16.sp, color = RafeeqColors.Text),
    bodyMedium = TextStyle(fontSize = 14.sp, color = RafeeqColors.Text),
    bodySmall = TextStyle(fontSize = 13.sp, color = RafeeqColors.TextSecondary),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = RafeeqColors.Text),
)

/** Quran text style: bundled KFGQPC font, size adjustable in Settings. */
@Composable
fun quranTextStyle(fontSizeSp: Float): TextStyle = TextStyle(
    fontFamily = QuranFontFamily,
    fontSize = fontSizeSp.sp,
    color = RafeeqColors.Text,
)
