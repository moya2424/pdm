package pt.traillink.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

private val Forest = Color(0xFF2E5D46)
private val Cream = Color(0xFFF7F4EC)
private val Paper = Color(0xFFFFFDF7)
private val Charcoal = Color(0xFF20251F)
private val Terracotta = Color(0xFFB45F3F)
private val Moss = Color(0xFF5A735C)
private val Gold = Color(0xFFA17A2A)

private val LightColors = lightColorScheme(
    primary = Forest,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCEBDD),
    onPrimaryContainer = Color(0xFF102719),
    secondary = Terracotta,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF6DED1),
    onSecondaryContainer = Color(0xFF3D190B),
    tertiary = Gold,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF5E6BD),
    onTertiaryContainer = Color(0xFF322506),
    background = Cream,
    onBackground = Charcoal,
    surface = Paper,
    onSurface = Charcoal,
    surfaceVariant = Color(0xFFE9E4D8),
    onSurfaceVariant = Color(0xFF4D554C),
    surfaceContainerLowest = Color(0xFFFFFEFA),
    surfaceContainerLow = Color(0xFFFBF8F1),
    surfaceContainer = Color(0xFFF3EFE6),
    surfaceContainerHigh = Color(0xFFEDE8DD),
    surfaceContainerHighest = Color(0xFFE6E1D5),
    outline = Color(0xFF778073),
    outlineVariant = Color(0xFFC9C3B5),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFF2F352E),
    inverseOnSurface = Color(0xFFF1F1E9),
    inversePrimary = Color(0xFFA9D2B5),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA1D1B3),
    onPrimary = Color(0xFF0D2818),
    primaryContainer = Color(0xFF274B37),
    onPrimaryContainer = Color(0xFFC4EBD0),
    secondary = Color(0xFFE9A88C),
    onSecondary = Color(0xFF431F11),
    secondaryContainer = Color(0xFF5C3020),
    onSecondaryContainer = Color(0xFFFFDCCB),
    tertiary = Color(0xFFE5C57E),
    onTertiary = Color(0xFF3F2F05),
    tertiaryContainer = Color(0xFF5B4613),
    onTertiaryContainer = Color(0xFFFFE6A6),
    background = Color(0xFF0E1511),
    onBackground = Color(0xFFE4E9E0),
    surface = Color(0xFF141C17),
    onSurface = Color(0xFFE4E9E0),
    surfaceVariant = Color(0xFF2A342D),
    onSurfaceVariant = Color(0xFFC3CCC1),
    surfaceContainerLowest = Color(0xFF0A100C),
    surfaceContainerLow = Color(0xFF121A15),
    surfaceContainer = Color(0xFF18211B),
    surfaceContainerHigh = Color(0xFF1F2922),
    surfaceContainerHighest = Color(0xFF27322A),
    outline = Color(0xFF8D978B),
    outlineVariant = Color(0xFF3E4A40),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFFE4E9E0),
    inverseOnSurface = Color(0xFF29322B),
    inversePrimary = Forest,
)

private val TrailTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 52.sp,
        lineHeight = 56.sp,
        letterSpacing = (-1.2).sp,
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 42.sp,
        lineHeight = 46.sp,
        letterSpacing = (-0.8).sp,
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 35.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 31.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 27.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.1.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.2.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.2.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.4.sp,
    ),
)

@Composable
fun TrailLinkTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colors,
        typography = TrailTypography,
        shapes = TrailShapes,
        content = content,
    )
}
