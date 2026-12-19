package uz.assistent.core.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import uz.assistent.core.R
import uz.assistent.domain.model.DarkMode
import uz.assistent.domain.model.ThemeStyle

val OutfitFontFamily = FontFamily(
    Font(R.font.outfit, FontWeight.Normal),
    Font(R.font.outfit, FontWeight.Medium),
    Font(R.font.outfit, FontWeight.SemiBold),
    Font(R.font.outfit, FontWeight.Bold),
)

val JakartaFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold),
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
)

object JarvisColors {
    val Background = Color(0xFF0A0E1A)
    val Surface = Color(0xFF111827)
    val SurfaceLow = Color(0xFF141C2E)
    val SurfaceMid = Color(0xFF182238)
    val SurfaceHigh = Color(0xFF1F2B46)
    val SurfaceHighest = Color(0xFF263554)
    val CodeBlockBackground = Color(0xFF080C16)
    val Accent = Color(0xFF00D4FF)
    val OnAccent = Color(0xFF04131C)
    val Success = Color(0xFF00FF9F)
    val OnSuccess = Color(0xFF031A12)
    val Warning = Color(0xFFFFB020)
    val WarningContainer = Color(0xFF332409)
    val Error = Color(0xFFFF4D5E)
    val ErrorContainer = Color(0xFF38161C)
    val OnErrorContainer = Color(0xFFFFD6DC)
    val StopMuted = Color(0xFF5D373E)
    val StopMutedBorder = Color(0xFF965E68)
    val StopMutedText = Color(0xFFF6E0E4)
    val TextPrimary = Color(0xFFE6F1FF)
    val TextSecondary = Color(0xFF8BA3BF)
    val Outline = Color(0xFF2F405E)
    val OutlineVariant = Color(0xFF1F2D45)
    val OrbErrorMuted = Color(0xFF7B879B)
}

object JarvisDimens {
    val CardRadius = 18.dp
    val SheetRadius = 24.dp
    val InputRadius = 26.dp
    val BubbleRadius = 20.dp
    val MinTouchTarget = 48.dp
    val SoftGlowAlphaIdle = 0.12f
    val SoftGlowAlphaActive = 0.22f
}

private val JarvisDark = darkColorScheme(
    primary = JarvisColors.Accent,
    onPrimary = JarvisColors.OnAccent,
    primaryContainer = Color(0xFF0C2A3E),
    onPrimaryContainer = Color(0xFFB8F0FF),
    secondary = Color(0xFF7FC4DC),
    onSecondary = Color(0xFF061924),
    secondaryContainer = JarvisColors.SurfaceHigh,
    onSecondaryContainer = JarvisColors.TextPrimary,
    tertiary = JarvisColors.Success,
    onTertiary = JarvisColors.OnSuccess,
    tertiaryContainer = Color(0xFF0A2D20),
    onTertiaryContainer = Color(0xFFB8FFE2),
    background = JarvisColors.Background,
    onBackground = JarvisColors.TextPrimary,
    surface = JarvisColors.Surface,
    onSurface = JarvisColors.TextPrimary,
    surfaceVariant = JarvisColors.SurfaceMid,
    onSurfaceVariant = JarvisColors.TextSecondary,
    surfaceContainerLowest = JarvisColors.CodeBlockBackground,
    surfaceContainerLow = JarvisColors.SurfaceLow,
    surfaceContainer = JarvisColors.SurfaceMid,
    surfaceContainerHigh = JarvisColors.SurfaceHigh,
    surfaceContainerHighest = JarvisColors.SurfaceHighest,
    outline = JarvisColors.Outline,
    outlineVariant = JarvisColors.OutlineVariant,
    error = JarvisColors.Error,
    onError = Color(0xFF29070B),
    errorContainer = JarvisColors.ErrorContainer,
    onErrorContainer = JarvisColors.OnErrorContainer,
)

private val JarvisLight = lightColorScheme(
    primary = Color(0xFF007EA1),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6F4FF),
    onPrimaryContainer = Color(0xFF002430),
    secondary = Color(0xFF2D657A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0ECF5),
    onSecondaryContainer = Color(0xFF0F2633),
    tertiary = Color(0xFF008A56),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCFFFE8),
    onTertiaryContainer = Color(0xFF002616),
    background = Color(0xFFF3F6FA),
    onBackground = Color(0xFF0C1524),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0C1524),
    surfaceVariant = Color(0xFFE6ECF4),
    onSurfaceVariant = Color(0xFF475B75),
    surfaceContainerLowest = Color(0xFFEEF3F9),
    surfaceContainerLow = Color(0xFFF8FAFD),
    surfaceContainer = Color(0xFFEDF2F8),
    surfaceContainerHigh = Color(0xFFE3EAF3),
    surfaceContainerHighest = Color(0xFFD8E2EE),
    outline = Color(0xFFB5C5DA),
    outlineVariant = Color(0xFFD0DCEB),
    error = Color(0xFFC6283B),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDADE),
    onErrorContainer = Color(0xFF3F060D),
)

val UzTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 45.sp, // 1.41x
        letterSpacing = 0.08.em,
    ),
    headlineMedium = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 37.sp, // 1.42x
        letterSpacing = 0.08.em,
    ),
    headlineSmall = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 31.sp, // 1.41x
        letterSpacing = 0.08.em,
    ),
    titleLarge = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 26.sp, // 1.44x
        letterSpacing = 0.08.em,
    ),
    titleMedium = TextStyle(
        fontFamily = JakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 23.sp, // 1.48x
        letterSpacing = 0.02.em,
    ),
    titleSmall = TextStyle(
        fontFamily = JakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 20.sp, // 1.48x
    ),
    bodyLarge = TextStyle(
        fontFamily = JakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        lineHeight = 24.sp, // 1.55x
    ),
    bodyMedium = TextStyle(
        fontFamily = JakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp, // 1.50x
    ),
    bodySmall = TextStyle(
        fontFamily = JakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.5.sp, // 1.48x
    ),
    labelLarge = TextStyle(
        fontFamily = JakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 19.sp, // 1.46x
        letterSpacing = 0.03.em,
    ),
    labelMedium = TextStyle(
        fontFamily = JakartaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 17.5.sp, // 1.46x
    ),
    labelSmall = TextStyle(
        fontFamily = JakartaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp, // 1.45x
    ),
)

val UzShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun UzTheme(
    @Suppress("UNUSED_PARAMETER") style: ThemeStyle = ThemeStyle.MONO,
    darkMode: DarkMode = DarkMode.DARK,
    content: @Composable () -> Unit,
) {
    val scheme = when (darkMode) {
        DarkMode.LIGHT -> JarvisLight
        DarkMode.DARK, DarkMode.SYSTEM -> JarvisDark
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = UzTypography,
        shapes = UzShapes,
        content = content,
    )
}
