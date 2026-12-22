package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class LirinExtraColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val cardElevated: Color,
    val isDark: Boolean
)

val LocalLirinColors = staticCompositionLocalOf {
    LirinExtraColors(
        success = EmeraldSave,
        successContainer = EmeraldDeepContainer,
        warning = AmberWarm,
        warningContainer = AmberDeepContainer,
        cardElevated = MidnightCard,
        isDark = true
    )
}

private val LirinDarkColorScheme = darkColorScheme(
    primary = CyanElectric,
    onPrimary = Color(0xFF031926),
    primaryContainer = CyanDeepContainer,
    onPrimaryContainer = CyanSoft,
    secondary = IndigoNeon,
    onSecondary = Color(0xFF0D1136),
    secondaryContainer = IndigoDeepContainer,
    onSecondaryContainer = Color(0xFFE0E7FF),
    tertiary = AmberWarm,
    onTertiary = Color(0xFF2B1C00),
    tertiaryContainer = AmberDeepContainer,
    onTertiaryContainer = Color(0xFFFDE68A),
    background = MidnightBg,
    onBackground = TextPrimaryDark,
    surface = MidnightSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = MidnightSurfaceVariant,
    onSurfaceVariant = TextSecondaryDark,
    outline = MidnightOutline,
    error = CoralError,
    onError = Color(0xFF330611),
    errorContainer = CoralDeepContainer,
    onErrorContainer = Color(0xFFFFD9E0)
)

private val LirinLightColorScheme = lightColorScheme(
    primary = CyanPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = CyanContainerLight,
    onPrimaryContainer = Color(0xFF082F49),
    secondary = IndigoSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = IndigoContainerLight,
    onSecondaryContainer = Color(0xFF1E1B4B),
    tertiary = AmberTertiaryLight,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = Color(0xFF451A03),
    background = LightBg,
    onBackground = TextPrimaryLight,
    surface = LightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = TextSecondaryLight,
    outline = LightOutline,
    error = ErrorLight,
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF4C0519)
)

private val LirinShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun LirinTheme(
    themeMode: String = "oscuro",
    largeText: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        "claro" -> false
        "oscuro" -> true
        else -> systemDark
    }
    val colorScheme = if (useDark) LirinDarkColorScheme else LirinLightColorScheme
    val extras = if (useDark) {
        LirinExtraColors(
            success = EmeraldSave,
            successContainer = EmeraldDeepContainer,
            warning = AmberWarm,
            warningContainer = AmberDeepContainer,
            cardElevated = MidnightCard,
            isDark = true
        )
    } else {
        LirinExtraColors(
            success = EmeraldLight,
            successContainer = Color(0xFFD1FAE5),
            warning = AmberTertiaryLight,
            warningContainer = AmberContainerLight,
            cardElevated = Color(0xFFF8FAFC),
            isDark = false
        )
    }

    CompositionLocalProvider(LocalLirinColors provides extras) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = createLirinTypography(largeText),
            shapes = LirinShapes,
            content = content
        )
    }
}
