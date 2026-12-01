package app.myoza.phone.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myoza.designsystem.LocalMyozaPalette
import app.myoza.designsystem.MyozaFonts
import app.myoza.designsystem.MyozaPalette

fun MyozaPalette.toScheme(): ColorScheme = if (isDark) darkColorScheme(
    primary = accent, onPrimary = onAccent, primaryContainer = accentDim, onPrimaryContainer = accentBright,
    secondary = accentBright, onSecondary = onAccent, secondaryContainer = surfaceHigh, onSecondaryContainer = textPrimary,
    tertiary = info, background = background, onBackground = textPrimary, surface = background, onSurface = textPrimary,
    surfaceVariant = surfaceRaised, onSurfaceVariant = textSecondary, surfaceContainerLowest = background,
    surfaceContainerLow = surface, surfaceContainer = surfaceRaised, surfaceContainerHigh = surfaceHigh, surfaceContainerHighest = surfaceHigh,
    outline = outlineStrong, outlineVariant = outline, error = danger, onError = onAccent, inverseSurface = textPrimary, inverseOnSurface = background,
    scrim = background,
) else lightColorScheme(
    primary = accent, onPrimary = onAccent, primaryContainer = accentDim, onPrimaryContainer = accent,
    secondary = accent, onSecondary = onAccent, secondaryContainer = surfaceHigh, onSecondaryContainer = textPrimary,
    tertiary = info, background = background, onBackground = textPrimary, surface = background, onSurface = textPrimary,
    surfaceVariant = surfaceHigh, onSurfaceVariant = textSecondary, surfaceContainerLowest = surface,
    surfaceContainerLow = surface, surfaceContainer = surfaceRaised, surfaceContainerHigh = surfaceHigh, surfaceContainerHighest = surfaceHigh,
    outline = outlineStrong, outlineVariant = outline, error = danger, onError = onAccent,
)

private val base = Typography()
val MyozaTypography = Typography(
    displayLarge = TextStyle(fontFamily = MyozaFonts.Display, fontWeight = FontWeight.Bold, fontSize = 72.sp, lineHeight = 72.sp, letterSpacing = (-1).sp),
    displayMedium = TextStyle(fontFamily = MyozaFonts.Display, fontWeight = FontWeight.Bold, fontSize = 52.sp, lineHeight = 54.sp),
    displaySmall = TextStyle(fontFamily = MyozaFonts.Display, fontWeight = FontWeight.SemiBold, fontSize = 38.sp, lineHeight = 40.sp),
    headlineLarge = TextStyle(fontFamily = MyozaFonts.Inter, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = MyozaFonts.Inter, fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = 31.sp, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = MyozaFonts.Inter, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp),
    titleLarge = TextStyle(fontFamily = MyozaFonts.Inter, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 25.sp),
    titleMedium = TextStyle(fontFamily = MyozaFonts.Inter, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = MyozaFonts.Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp),
    bodyLarge = TextStyle(fontFamily = MyozaFonts.Inter, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = MyozaFonts.Inter, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = MyozaFonts.Inter, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = MyozaFonts.Inter, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontFamily = MyozaFonts.Inter, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontFamily = MyozaFonts.Inter, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.8.sp),
)

val MyozaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(32.dp),
)

/** Numerals used for weights, reps and timers. */
object Numerals {
    val huge = TextStyle(fontFamily = MyozaFonts.Display, fontWeight = FontWeight.Bold, fontSize = 96.sp, lineHeight = 96.sp, letterSpacing = (-2).sp)
    val big = TextStyle(fontFamily = MyozaFonts.Display, fontWeight = FontWeight.Bold, fontSize = 56.sp, lineHeight = 58.sp, letterSpacing = (-1).sp)
    val medium = TextStyle(fontFamily = MyozaFonts.Display, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 36.sp)
    val small = TextStyle(fontFamily = MyozaFonts.Display, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 24.sp)
}

@Composable
fun MyozaTheme(palette: MyozaPalette, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalMyozaPalette provides palette) {
        MaterialTheme(colorScheme = palette.toScheme(), typography = MyozaTypography, shapes = MyozaShapes, content = content)
    }
}

val rm: MyozaPalette @Composable get() = LocalMyozaPalette.current
