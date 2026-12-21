package uz.assistent.core.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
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

object UzAccents {
    val Amber = Color(0xFFE09153)
    val Copper = Color(0xFFC87B46)
    val Violet = Color(0xFF8B7CFF)
    val Cyan = Color(0xFF38D3D8)
    val ObsidianCard = Color(0xFF141923)
    val ObsidianDeep = Color(0xFF0E121B)
    val DangerSurface = Color(0xFF281318)
    val DangerBorder = Color(0xFF7A2D36)
    val DangerText = Color(0xFFFF7A85)

    fun triBorderBrush(alpha: Float = 0.75f): Brush = Brush.linearGradient(
        colors = listOf(
            Amber.copy(alpha = alpha),
            Violet.copy(alpha = alpha),
            Cyan.copy(alpha = alpha),
        ),
    )

    fun amberVioletBrush(alpha: Float = 0.9f): Brush = Brush.horizontalGradient(
        colors = listOf(
            Copper.copy(alpha = alpha),
            Violet.copy(alpha = alpha),
        ),
    )

    fun softCardBorderBrush(): Brush = Brush.linearGradient(
        colors = listOf(
            Amber.copy(alpha = 0.35f),
            Violet.copy(alpha = 0.35f),
            Cyan.copy(alpha = 0.30f),
        ),
    )
}

object JarvisColors {
    val Background = Color(0xFF0B0E14)
    val Surface = Color(0xFF121722)
    val SurfaceLow = Color(0xFF141923)
    val SurfaceMid = Color(0xFF19202E)
    val SurfaceHigh = Color(0xFF212A3C)
    val SurfaceHighest = Color(0xFF2A354B)
    val CodeBlockBackground = Color(0xFF080B10)
    val Accent = Color(0xFF38D3D8)
    val OnAccent = Color(0xFF04131C)
    val Success = Color(0xFF2DD4BF)
    val OnSuccess = Color(0xFF031A16)
    val Warning = Color(0xFFE09153)
    val WarningContainer = Color(0xFF2E1E12)
    val Error = Color(0xFFFF5A67)
    val ErrorContainer = Color(0xFF32141A)
    val OnErrorContainer = Color(0xFFFFD6DC)
    val StopMuted = Color(0xFF4A232B)
    val StopMutedBorder = Color(0xFF8C4652)
    val StopMutedText = Color(0xFFF6DFE3)
    val TextPrimary = Color(0xFFF1F5FF)
    val TextSecondary = Color(0xFF8E9BB5)
    val Outline = Color(0xFF2C364A)
    val OutlineVariant = Color(0xFF1E2636)
    val OrbErrorMuted = Color(0xFF7B879B)
}

object JarvisDimens {
    val CardRadius = 18.dp
    val SheetRadius = 24.dp
    val InputRadius = 26.dp
    val BubbleRadius = 20.dp
    val MinTouchTarget = 48.dp
    val SoftGlowAlphaIdle = 0.14f
    val SoftGlowAlphaActive = 0.24f
}

private val JarvisDark = darkColorScheme(
    primary = UzAccents.Violet,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF242040),
    onPrimaryContainer = Color(0xFFE3DFFF),
    secondary = UzAccents.Cyan,
    onSecondary = Color(0xFF04191C),
    secondaryContainer = JarvisColors.SurfaceHigh,
    onSecondaryContainer = JarvisColors.TextPrimary,
    tertiary = UzAccents.Amber,
    onTertiary = Color(0xFF1F1106),
    tertiaryContainer = Color(0xFF312014),
    onTertiaryContainer = Color(0xFFFFDFC7),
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

private val JarvisDarkTeal = JarvisDark.copy(
    primary = UzAccents.Cyan,
    onPrimary = JarvisColors.OnAccent,
    primaryContainer = Color(0xFF103238),
    onPrimaryContainer = Color(0xFFCFFAFF),
)

@Composable
fun UzTheme(
    style: ThemeStyle = ThemeStyle.MONO,
    darkMode: DarkMode = DarkMode.DARK,
    content: @Composable () -> Unit,
) {
    val dark = when (darkMode) {
        DarkMode.LIGHT -> false
        DarkMode.DARK -> true
        DarkMode.SYSTEM -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val scheme = when {
        style == ThemeStyle.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        !dark -> JarvisLight
        style == ThemeStyle.TEAL -> JarvisDarkTeal
        else -> JarvisDark
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = UzTypography,
        shapes = UzShapes,
        content = content,
    )
}
