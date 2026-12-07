package com.andrewmetry.newsprompter.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** News Prompter palette: deep "studio black", broadcast gold, on-air red. */
object NP {
    val Background = Color(0xFF0A0B0F)
    val Surface = Color(0xFF14161D)
    val SurfaceHigh = Color(0xFF1D2029)
    val SurfaceHigher = Color(0xFF262A35)
    val Outline = Color(0xFF2B2F3B)
    val Gold = Color(0xFFF2B544)
    val GoldDeep = Color(0xFFD99A1E)
    val OnGold = Color(0xFF1B1405)
    val Red = Color(0xFFFF3D4A)
    val RedDeep = Color(0xFFB3202B)
    val Green = Color(0xFF34D399)
    val Blue = Color(0xFF6CA8FF)
    val Text = Color(0xFFF4F5F8)
    val Muted = Color(0xFF9AA0AE)
    val Faint = Color(0xFF6B7180)
    val PromptBlack = Color(0xFF000000)
}

private val colors = darkColorScheme(
    primary = NP.Gold,
    onPrimary = NP.OnGold,
    primaryContainer = NP.GoldDeep,
    onPrimaryContainer = NP.OnGold,
    secondary = NP.Blue,
    onSecondary = NP.Background,
    tertiary = NP.Red,
    background = NP.Background,
    onBackground = NP.Text,
    surface = NP.Surface,
    onSurface = NP.Text,
    surfaceVariant = NP.SurfaceHigh,
    onSurfaceVariant = NP.Muted,
    surfaceContainerLowest = NP.Background,
    surfaceContainerLow = NP.Surface,
    surfaceContainer = NP.Surface,
    surfaceContainerHigh = NP.SurfaceHigh,
    surfaceContainerHighest = NP.SurfaceHigher,
    outline = NP.Outline,
    outlineVariant = NP.Outline,
    error = NP.Red,
    onError = Color.White,
)

private val Masthead = FontFamily.Serif

private val typography = Typography(
    displaySmall = TextStyle(fontFamily = Masthead, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = Masthead, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = Masthead, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 23.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = 0.2.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 1.2.sp),
)

@Composable
fun NewsPrompterTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
