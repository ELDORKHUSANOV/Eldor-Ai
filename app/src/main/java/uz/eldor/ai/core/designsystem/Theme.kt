package uz.eldor.ai.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import uz.eldor.ai.domain.models.ThemeMode

object EldorColors {
    val Navy = Color(0xFF060B1A)
    val NavyLight = Color(0xFF0B1530)
    val Surface = Color(0xFF0F1B3A)
    val SurfaceHigh = Color(0xFF16264D)
    val Cyan = Color(0xFF00E5FF)
    val Turquoise = Color(0xFF1DE9B6)
    val Gold = Color(0xFFD4AF37)
    val GoldSoft = Color(0x66D4AF37)
    val TextPrimary = Color(0xFFE6F7FF)
    val TextSecondary = Color(0xFF8FA6C4)
    val Error = Color(0xFFFF5370)
    val Success = Color(0xFF3DDC97)
    val Outline = Color(0x3300E5FF)
}

private val DarkScheme = darkColorScheme(
    primary = EldorColors.Cyan,
    onPrimary = EldorColors.Navy,
    primaryContainer = Color(0xFF003B47),
    onPrimaryContainer = EldorColors.Cyan,
    secondary = EldorColors.Turquoise,
    onSecondary = EldorColors.Navy,
    tertiary = EldorColors.Gold,
    onTertiary = EldorColors.Navy,
    background = EldorColors.Navy,
    onBackground = EldorColors.TextPrimary,
    surface = EldorColors.Surface,
    onSurface = EldorColors.TextPrimary,
    surfaceVariant = EldorColors.SurfaceHigh,
    onSurfaceVariant = EldorColors.TextSecondary,
    surfaceContainer = EldorColors.Surface,
    surfaceContainerHigh = EldorColors.SurfaceHigh,
    surfaceContainerHighest = Color(0xFF1C2E5A),
    surfaceContainerLow = EldorColors.NavyLight,
    outline = EldorColors.Outline,
    outlineVariant = Color(0x2200E5FF),
    error = EldorColors.Error,
    onError = Color.White,
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF006E80),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB8F2FF),
    onPrimaryContainer = Color(0xFF001F26),
    secondary = Color(0xFF00897B),
    tertiary = Color(0xFF9C7A12),
    background = Color(0xFFF3F7FB),
    onBackground = Color(0xFF0B1530),
    surface = Color.White,
    onSurface = Color(0xFF0B1530),
    surfaceVariant = Color(0xFFE3EBF3),
    onSurfaceVariant = Color(0xFF4A5D78),
    surfaceContainer = Color(0xFFEDF3F9),
    surfaceContainerHigh = Color(0xFFE3EBF3),
    outline = Color(0x55006E80),
    error = Color(0xFFC62828),
)

private val EldorTypography = Typography(
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Light, fontSize = 32.sp, letterSpacing = 2.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Light, fontSize = 26.sp, letterSpacing = 1.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 16.sp, letterSpacing = 0.2.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 14.sp, letterSpacing = 0.5.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 1.2.sp),
)

@Composable
fun EldorTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = EldorTypography,
        content = content,
    )
}

@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}
