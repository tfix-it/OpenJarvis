package io.openjarvis.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Matches OpenJarvis Savings Dashboard palette (`server/dashboard.py`). */
object JarvisColors {
    val Background = Color(0xFF0A0E17)
    val Surface = Color(0xFF131926)
    val SurfaceElevated = Color(0xFF1A2234)
    val Border = Color(0xFF1E2A3D)
    val TextPrimary = Color(0xFFE2E8F0)
    val TextMuted = Color(0xFF8892A4)
    val Accent = Color(0xFF38BDF8)
    val AccentDim = Color(0xFF0C4A6E)
    val Green = Color(0xFF22C55E)
    val GreenDim = Color(0xFF14532D)
    val Amber = Color(0xFFF59E0B)
    val AmberDim = Color(0xFF78350F)
    val Red = Color(0xFFEF4444)
    val RedDim = Color(0xFF7F1D1D)
    val Purple = Color(0xFFA78BFA)
}

private val OpenJarvisDarkScheme = darkColorScheme(
    primary = JarvisColors.Accent,
    onPrimary = JarvisColors.Background,
    primaryContainer = JarvisColors.AccentDim,
    onPrimaryContainer = JarvisColors.TextPrimary,
    secondary = JarvisColors.Purple,
    onSecondary = JarvisColors.Background,
    secondaryContainer = JarvisColors.SurfaceElevated,
    onSecondaryContainer = JarvisColors.TextPrimary,
    tertiary = JarvisColors.Green,
    onTertiary = JarvisColors.Background,
    background = JarvisColors.Background,
    onBackground = JarvisColors.TextPrimary,
    surface = JarvisColors.Surface,
    onSurface = JarvisColors.TextPrimary,
    surfaceVariant = JarvisColors.SurfaceElevated,
    onSurfaceVariant = JarvisColors.TextMuted,
    outline = JarvisColors.Border,
    outlineVariant = JarvisColors.Border,
    error = JarvisColors.Red,
    onError = Color.White,
    errorContainer = JarvisColors.RedDim,
    onErrorContainer = JarvisColors.TextPrimary,
)

private val OpenJarvisTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
        color = JarvisColors.TextPrimary,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = JarvisColors.TextPrimary,
    ),
    titleSmall = TextStyle(
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.4.sp,
        color = JarvisColors.TextPrimary,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = JarvisColors.TextPrimary,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 17.sp,
        color = JarvisColors.TextMuted,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = JarvisColors.TextMuted,
    ),
    labelSmall = TextStyle(
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        fontFamily = FontFamily.Monospace,
        letterSpacing = 0.5.sp,
        color = JarvisColors.TextMuted,
    ),
)

@Composable
fun OpenJarvisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OpenJarvisDarkScheme,
        typography = OpenJarvisTypography,
        content = content,
    )
}
