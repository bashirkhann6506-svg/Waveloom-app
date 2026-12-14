package com.waveloom.studio.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object WaveLoomColors {
    val CanvasBg = Color(0xFF0B0D12)
    val Surface = Color(0xFF141821)
    val SurfaceElevated = Color(0xFF1B212E)
    val Border = Color(0xFF262E40)
    val TextPrimary = Color(0xFFF3F6FC)
    val TextSecondary = Color(0xFF94A0B8)
    val CyanAccent = Color(0xFF00E5FF)
    val VioletAccent = Color(0xFF7B61FF)
    val CoralBeat = Color(0xFFFF4D79)
}

private val StudioColorScheme = darkColorScheme(
    primary = WaveLoomColors.CyanAccent,
    onPrimary = Color(0xFF041318),
    secondary = WaveLoomColors.VioletAccent,
    onSecondary = Color.White,
    tertiary = WaveLoomColors.CoralBeat,
    background = WaveLoomColors.CanvasBg,
    onBackground = WaveLoomColors.TextPrimary,
    surface = WaveLoomColors.Surface,
    onSurface = WaveLoomColors.TextPrimary,
    surfaceVariant = WaveLoomColors.SurfaceElevated,
    onSurfaceVariant = WaveLoomColors.TextSecondary,
    outline = WaveLoomColors.Border
)

private val StudioTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp
    )
)

@Composable
fun WaveLoomTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioColorScheme,
        typography = StudioTypography,
        content = content
    )
}
