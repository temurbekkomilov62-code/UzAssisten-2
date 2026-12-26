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

// Mini app (telegram-web) dagi dizayn ranglari bilan bir xil: --primary = --accent = #38D3D8
private val JarvisDark = darkColorScheme(
    primary = JarvisColors.Accent,
    onPrimary = Color(0xFF061317),
    primaryContainer = Color(0xFF103238),
    onPrimaryContainer = Color(0xFFCFFAFF),
    secondary = UzAccents.Violet,
    onSecondary = Color(0xFFFFFFFF),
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

// Web'dagi .theme-light ranglari
private val JarvisLight = lightColorScheme(
    primary = Color(0xFF0E7490),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6F4FF),
    onPrimaryContainer = Color(0xFF002430),
    secondary = Color(0xFF0891B2),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0ECF5),
    onSecondaryContainer = Color(0xFF0F2633),
    tertiary = Color(0xFFD97706),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE7C7),
    onTertiaryContainer = Color(0xFF3A1D00),
    background = Color(0xFFF5F7FB),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE5EBF5),
    onSurfaceVariant = Color(0xFF51607A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEEF2F9),
    surfaceContainer = Color(0xFFE5EBF5),
    surfaceContainerHigh = Color(0xFFD8E1EF),
    surfaceContainerHighest = Color(0xFFCBD6E7),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEF2F2),
    onErrorContainer = Color(0xFFB91C1C),
)

// Web'dagi .theme-teal (dark) to'liq palitrasi
private val JarvisDarkTeal = JarvisDark.copy(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF042F2E),
    primaryContainer = Color(0xFF0F3A36),
    onPrimaryContainer = Color(0xFFCFFAF5),
    secondary = Color(0xFF2DD4BF),
    onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF1E3843),
    onSecondaryContainer = Color(0xFFECFDFD),
    background = Color(0xFF071115),
    onBackground = Color(0xFFECFDFD),
    surface = Color(0xFF0D1B21),
    onSurface = Color(0xFFECFDFD),
    surfaceVariant = Color(0xFF162B34),
    onSurfaceVariant = Color(0xFF89B3BD),
    surfaceContainerLowest = Color(0xFF050D10),
    surfaceContainerLow = Color(0xFF102128),
    surfaceContainer = Color(0xFF162B34),
    surfaceContainerHigh = Color(0xFF1E3843),
    surfaceContainerHighest = Color(0xFF274754),
    outline = Color(0xFF234652),
    outlineVariant = Color(0xFF17313B),
)

// Web'dagi .theme-teal.theme-light palitrasi
private val JarvisLightTeal = JarvisLight.copy(
    primary = Color(0xFF0F766E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3ECE9),
    onPrimaryContainer = Color(0xFF042F2E),
    secondary = Color(0xFF0D9488),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD7EFEC),
    onSecondaryContainer = Color(0xFF0B2528),
    background = Color(0xFFF1FAF9),
    onBackground = Color(0xFF0B2528),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0B2528),
    surfaceVariant = Color(0xFFD7EFEC),
    onSurfaceVariant = Color(0xFF3E666B),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFE6F6F4),
    surfaceContainer = Color(0xFFD7EFEC),
    surfaceContainerHigh = Color(0xFFC5E6E2),
    surfaceContainerHighest = Color(0xFFB0DCD7),
    outline = Color(0xFFB7DCD7),
    outlineVariant = Color(0xFFD3ECE9),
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
        style == ThemeStyle.TEAL && dark -> JarvisDarkTeal
        style == ThemeStyle.TEAL -> JarvisLightTeal
        dark -> JarvisDark
        else -> JarvisLight
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = UzTypography,
        shapes = UzShapes,
        content = content,
    )
}
