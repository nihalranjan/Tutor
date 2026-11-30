package app.tutor.app.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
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

/**
 * Design tokens from the UI/UX Pro Max design system for an education product:
 * indigo for trust and focus, orange for calls to action, soft indigo-tinted surfaces.
 * Text pairs are chosen for at least 4.5:1 contrast.
 */
object Palette {
    val Indigo600 = Color(0xFF4F46E5)
    val Indigo400 = Color(0xFF818CF8)
    val Indigo950 = Color(0xFF1E1B4B)
    val Indigo50 = Color(0xFFEEF2FF)
    val Indigo100 = Color(0xFFE0E7FF)
    val Indigo200 = Color(0xFFC7D2FE)
    val Orange600 = Color(0xFFEA580C)
    /** Accent used behind white text: 5.2:1 contrast. */
    val Orange700 = Color(0xFFC2410C)
    val Orange400 = Color(0xFFFB923C)
    val Slate600 = Color(0xFF475569)
    val Slate400 = Color(0xFF94A3B8)
    val Green600 = Color(0xFF16A34A)
    val Green400 = Color(0xFF4ADE80)
    val Red600 = Color(0xFFDC2626)
    val Red400 = Color(0xFFF87171)
    val Ink = Color(0xFF0F1029)
    val InkSurface = Color(0xFF181A3A)
    val InkSurfaceHigh = Color(0xFF232651)
}

/** Colours that Material's scheme has no slot for. */
@Immutable
data class TutorColors(
    val good: Color,
    val bad: Color,
    val accent: Color,
    val onAccent: Color,
    val muted: Color,
    val board: Color,
    val boardInk: Color,
)

val LocalTutorColors = staticCompositionLocalOf {
    TutorColors(Palette.Green600, Palette.Red600, Palette.Orange700, Color.White, Palette.Slate600, Color.White, Palette.Indigo950)
}

private val Light: ColorScheme = lightColorScheme(
    primary = Palette.Indigo600,
    onPrimary = Color.White,
    primaryContainer = Palette.Indigo100,
    onPrimaryContainer = Palette.Indigo950,
    secondary = Palette.Indigo400,
    onSecondary = Palette.Indigo950,
    tertiary = Palette.Orange700,
    onTertiary = Color.White,
    background = Palette.Indigo50,
    onBackground = Palette.Indigo950,
    surface = Color.White,
    onSurface = Palette.Indigo950,
    surfaceVariant = Color(0xFFEBEEF8),
    onSurfaceVariant = Palette.Slate600,
    outline = Palette.Indigo200,
    outlineVariant = Palette.Indigo100,
    error = Palette.Red600,
)

private val Dark: ColorScheme = darkColorScheme(
    primary = Palette.Indigo400,
    onPrimary = Palette.Indigo950,
    primaryContainer = Color(0xFF312E81),
    onPrimaryContainer = Palette.Indigo100,
    secondary = Palette.Indigo200,
    onSecondary = Palette.Indigo950,
    tertiary = Palette.Orange400,
    onTertiary = Palette.Indigo950,
    background = Palette.Ink,
    onBackground = Palette.Indigo50,
    surface = Palette.InkSurface,
    onSurface = Palette.Indigo50,
    surfaceVariant = Palette.InkSurfaceHigh,
    onSurfaceVariant = Palette.Slate400,
    outline = Color(0xFF3B3F7A),
    outlineVariant = Color(0xFF2A2D5E),
    error = Palette.Red400,
)

private fun tutorTypography(f: FontFamily?) = Typography(
    displaySmall = TextStyle(fontFamily = f, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = f, fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontFamily = f, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontFamily = f, fontSize = 19.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontFamily = f, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontFamily = f, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = f, fontSize = 14.sp, lineHeight = 21.sp),
    labelLarge = TextStyle(fontFamily = f, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontFamily = f, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontFamily = f, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp),
)

private val TutorShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Motion tokens: springs for things the student touches, short tweens for state changes. */
object Motion {
    fun <T> press() = spring<T>(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
    fun <T> settle() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
    const val STAGGER_MS = 60
    const val ENTER_MS = 320
}

@Composable
/** A font with Devanagari glyphs, bundled on desktop where the OS may not have one. Null = system font. */
val LocalHindiCapableFont = staticCompositionLocalOf<FontFamily?> { null }

@Composable
fun TutorTheme(dark: Boolean = isSystemInDarkTheme(), fontFamily: FontFamily? = null, content: @Composable () -> Unit) {
    val extra = if (dark) {
        TutorColors(Palette.Green400, Palette.Red400, Palette.Orange400, Palette.Indigo950, Palette.Slate400, Palette.InkSurface, Palette.Indigo50)
    } else {
        TutorColors(Palette.Green600, Palette.Red600, Palette.Orange700, Color.White, Palette.Slate600, Color.White, Palette.Indigo950)
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalTutorColors provides extra) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = tutorTypography(fontFamily), shapes = TutorShapes, content = content)
    }
}
