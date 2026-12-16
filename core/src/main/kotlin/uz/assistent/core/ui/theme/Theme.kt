package uz.assistent.core.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.assistent.core.R
import uz.assistent.domain.model.DarkMode
import uz.assistent.domain.model.ThemeStyle

val UzTeal = Color(0xFF22E3D9)
val UzTealDeep = Color(0xFF007A87)
val UzGold = Color(0xFFF4B942)
val UzGoldDeep = Color(0xFFA06400)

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

private val TealDark = darkColorScheme(
    primary = UzTeal,
    onPrimary = Color(0xFF022B2E),
    primaryContainer = Color(0xFF0C343A),
    onPrimaryContainer = Color(0xFFBDF9F5),
    secondary = Color(0xFF93CDD4),
    onSecondary = Color(0xFF062C30),
    secondaryContainer = Color(0xFF142028),
    onSecondaryContainer = Color(0xFFD2E9ED),
    tertiary = UzGold,
    onTertiary = Color(0xFF332000),
    tertiaryContainer = Color(0xFF2D220D),
    onTertiaryContainer = Color(0xFFFFDF9E),
    background = Color(0xFF07090D),
    onBackground = Color(0xFFF0F4F8),
    surface = Color(0xFF07090D),
    onSurface = Color(0xFFF0F4F8),
    surfaceVariant = Color(0xFF131820),
    onSurfaceVariant = Color(0xFF8C99A8),
    surfaceContainerLowest = Color(0xFF040608),
    surfaceContainerLow = Color(0xFF0D1117),
    surfaceContainer = Color(0xFF121720),
    surfaceContainerHigh = Color(0xFF181F2B),
    surfaceContainerHighest = Color(0xFF202938),
    outline = Color(0xFF2D3846),
    outlineVariant = Color(0xFF1E2631),
)

private val TealLight = lightColorScheme(
    primary = UzTealDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7F6F7),
    onPrimaryContainer = Color(0xFF002F35),
    secondary = Color(0xFF3A6269),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE7EFF1),
    onSecondaryContainer = Color(0xFF122C31),
    tertiary = UzGoldDeep,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFEFC8),
    onTertiaryContainer = Color(0xFF332000),
    background = Color(0xFFFAFBFD),
    onBackground = Color(0xFF0D1117),
    surface = Color(0xFFFAFBFD),
    onSurface = Color(0xFF0D1117),
    surfaceVariant = Color(0xFFECEFF4),
    onSurfaceVariant = Color(0xFF576475),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF3F6F9),
    surfaceContainer = Color(0xFFEDF1F5),
    surfaceContainerHigh = Color(0xFFE5EAF0),
    surfaceContainerHighest = Color(0xFFDCE2EA),
    outline = Color(0xFF8895A4),
    outlineVariant = Color(0xFFD9E0E8),
)

private val MonoDark = darkColorScheme(
    primary = Color(0xFFF7F9FC),
    onPrimary = Color(0xFF09090B),
    primaryContainer = Color(0xFF202227),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFB4BCC8),
    secondaryContainer = Color(0xFF17191D),
    onSecondaryContainer = Color(0xFFE9EDF4),
    tertiary = Color(0xFFD9DEE6),
    background = Color(0xFF060608),
    onBackground = Color(0xFFF3F4F6),
    surface = Color(0xFF060608),
    onSurface = Color(0xFFF3F4F6),
    surfaceVariant = Color(0xFF141519),
    onSurfaceVariant = Color(0xFF939AA5),
    surfaceContainerLowest = Color(0xFF030304),
    surfaceContainerLow = Color(0xFF0D0E11),
    surfaceContainer = Color(0xFF131519),
    surfaceContainerHigh = Color(0xFF1B1D22),
    surfaceContainerHighest = Color(0xFF23262C),
    outline = Color(0xFF33363E),
    outlineVariant = Color(0xFF202228),
)

private val MonoLight = lightColorScheme(
    primary = Color(0xFF101216),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E8ED),
    onPrimaryContainer = Color(0xFF101216),
    secondary = Color(0xFF525760),
    secondaryContainer = Color(0xFFEDEFF3),
    onSecondaryContainer = Color(0xFF181A1F),
    tertiary = Color(0xFF3A3E47),
    background = Color(0xFFFCFCFD),
    onBackground = Color(0xFF101216),
    surface = Color(0xFFFCFCFD),
    onSurface = Color(0xFF101216),
    surfaceVariant = Color(0xFFEDEFF3),
    onSurfaceVariant = Color(0xFF5A606B),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF5F6F8),
    surfaceContainer = Color(0xFFEEEFF3),
    surfaceContainerHigh = Color(0xFFE6E8ED),
    surfaceContainerHighest = Color(0xFFDDE0E6),
    outline = Color(0xFF8E939D),
    outlineVariant = Color(0xFFDADDE3),
)

val UzTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 23.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = JakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 21.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = JakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = JakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        lineHeight = 23.5.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = JakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = JakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = JakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = JakartaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = JakartaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
    ),
)

val UzShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun UzTheme(
    style: ThemeStyle = ThemeStyle.TEAL,
    darkMode: DarkMode = DarkMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = when (darkMode) {
        DarkMode.SYSTEM -> isSystemInDarkTheme()
        DarkMode.LIGHT -> false
        DarkMode.DARK -> true
    }
    val context = LocalContext.current
    val scheme = when {
        style == ThemeStyle.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        style == ThemeStyle.MONO -> if (dark) MonoDark else MonoLight
        else -> if (dark) TealDark else TealLight
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = UzTypography,
        shapes = UzShapes,
        content = content,
    )
}
