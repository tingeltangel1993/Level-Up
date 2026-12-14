package de.levelup.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Accent = Color(0xFF1DE9B6)
val AccentSoft = Color(0xFF7CF5D6)
val AccentDeep = Color(0xFF00A884)

private val DarkColors = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF00382B),
    primaryContainer = Color(0xFF0F3D32),
    onPrimaryContainer = AccentSoft,
    secondary = AccentSoft,
    onSecondary = Color(0xFF00382B),
    secondaryContainer = Color(0xFF16302A),
    onSecondaryContainer = AccentSoft,
    tertiary = Color(0xFF8AB4FF),
    background = Color(0xFF0A0F0E),
    onBackground = Color(0xFFE8F0ED),
    surface = Color(0xFF0A0F0E),
    onSurface = Color(0xFFE8F0ED),
    surfaceVariant = Color(0xFF1A2421),
    onSurfaceVariant = Color(0xFF94A8A1),
    surfaceContainerLowest = Color(0xFF070B0A),
    surfaceContainerLow = Color(0xFF0F1513),
    surfaceContainer = Color(0xFF131B18),
    surfaceContainerHigh = Color(0xFF19231F),
    surfaceContainerHighest = Color(0xFF202C28),
    outline = Color(0xFF2E3D38),
    outlineVariant = Color(0xFF1E2925),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF3B0A0A),
    errorContainer = Color(0xFF3A1414),
    onErrorContainer = Color(0xFFFFB4AB),
)

private val LightColors = lightColorScheme(
    primary = AccentDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC9F7EA),
    onPrimaryContainer = Color(0xFF00382B),
    secondary = Color(0xFF00897B),
    secondaryContainer = Color(0xFFD7F3EC),
    onSecondaryContainer = Color(0xFF00382B),
    background = Color(0xFFF5F9F7),
    onBackground = Color(0xFF0E1714),
    surface = Color(0xFFF5F9F7),
    onSurface = Color(0xFF0E1714),
    surfaceVariant = Color(0xFFE3ECE8),
    onSurfaceVariant = Color(0xFF51625C),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F5F3),
    surfaceContainer = Color(0xFFEAF1EE),
    surfaceContainerHigh = Color(0xFFE3ECE8),
    surfaceContainerHighest = Color(0xFFDCE6E2),
    outline = Color(0xFFB8C7C1),
    outlineVariant = Color(0xFFD5E0DB),
    error = Color(0xFFC62828),
)

private val base = Typography()

private val LevelUpTypography = Typography(
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.8).sp),
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.6).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.Medium),
    bodyLarge = base.bodyLarge.copy(letterSpacing = 0.1.sp),
    bodyMedium = base.bodyMedium.copy(letterSpacing = 0.1.sp),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp),
    labelMedium = base.labelMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
    labelSmall = base.labelSmall.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp),
)

/** Markenschriftzug „LEVEL UP“ – bewusst gesperrt gesetzt. */
val BrandTextStyle = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Bold,
    fontSize = 13.sp,
    letterSpacing = 3.sp,
)

private val LevelUpShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Immutable
data class ExtraColors(val pastContent: Color, val success: Color)

val LocalExtraColors = staticCompositionLocalOf { ExtraColors(Color.Gray, Accent) }

@Composable
fun LevelUpTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    val extra = if (dark) ExtraColors(pastContent = Color(0xFF5C6E68), success = Accent)
    else ExtraColors(pastContent = Color(0xFF8FA39C), success = AccentDeep)
    androidx.compose.runtime.CompositionLocalProvider(LocalExtraColors provides extra) {
        MaterialTheme(
            colorScheme = colors,
            typography = LevelUpTypography,
            shapes = LevelUpShapes,
            content = content,
        )
    }
}
