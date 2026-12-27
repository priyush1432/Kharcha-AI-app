package com.example.ui.theme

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

data class FintechColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val accentBlue: Color,
    val accentIndigo: Color,
    val cardBorder: Color,
    val mutedText: Color,
    val isDark: Boolean,
)

val LocalFintechColors = staticCompositionLocalOf {
    FintechColors(
        income = EmeraldPrimary,
        incomeContainer = EmeraldDarkContainer,
        expense = CrimsonDanger,
        expenseContainer = CrimsonContainerDark,
        warning = AmberWarning,
        warningContainer = AmberContainerDark,
        accentBlue = SkyAccent,
        accentIndigo = IndigoAccent,
        cardBorder = ObsidianOutlineSubtle,
        mutedText = ObsidianOnSurfaceMuted,
        isDark = true,
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color(0xFF042218),
    primaryContainer = EmeraldDarkContainer,
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = TealSecondary,
    onSecondary = Color(0xFF042220),
    secondaryContainer = Color(0xFF0F3838),
    onSecondaryContainer = Color(0xFF99F6E4),
    tertiary = AmberWarning,
    onTertiary = Color(0xFF2B1700),
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = Color(0xFFFDE68A),
    background = ObsidianBg,
    onBackground = ObsidianOnBg,
    surface = ObsidianSurface,
    onSurface = ObsidianOnBg,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianOnSurfaceMuted,
    surfaceContainerLowest = Color(0xFF080E1A),
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = Color(0xFF263B5C),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = CrimsonDanger,
    onError = Color(0xFFFFFFFF),
    errorContainer = CrimsonContainerDark,
    onErrorContainer = Color(0xFFFECACA),
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimaryDark,
    onPrimary = Color.White,
    primaryContainer = EmeraldLightContainer,
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = Color(0xFF0D9488),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1),
    onSecondaryContainer = Color(0xFF134E4A),
    tertiary = Color(0xFFD97706),
    onTertiary = Color.White,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = Color(0xFF78350F),
    background = MistBg,
    onBackground = MistOnBg,
    surface = MistSurface,
    onSurface = MistOnBg,
    surfaceVariant = MistSurfaceHigh,
    onSurfaceVariant = MistOnSurfaceMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = MistSurfaceHigh,
    surfaceContainerHigh = MistSurfaceHighest,
    surfaceContainerHighest = Color(0xFFD8E0EA),
    outline = MistOutline,
    outlineVariant = MistOutlineSubtle,
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = CrimsonContainerLight,
    onErrorContainer = Color(0xFF7F1D1D),
)

val KharchxShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun KharchxTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val fintechColors = if (darkTheme) {
        FintechColors(
            income = EmeraldPrimary,
            incomeContainer = EmeraldDarkContainer,
            expense = CrimsonDanger,
            expenseContainer = CrimsonContainerDark,
            warning = AmberWarning,
            warningContainer = AmberContainerDark,
            accentBlue = SkyAccent,
            accentIndigo = IndigoAccent,
            cardBorder = ObsidianOutlineSubtle,
            mutedText = ObsidianOnSurfaceMuted,
            isDark = true,
        )
    } else {
        FintechColors(
            income = EmeraldPrimaryDark,
            incomeContainer = EmeraldLightContainer,
            expense = Color(0xFFDC2626),
            expenseContainer = CrimsonContainerLight,
            warning = Color(0xFFD97706),
            warningContainer = AmberContainerLight,
            accentBlue = Color(0xFF0284C7),
            accentIndigo = Color(0xFF4F46E5),
            cardBorder = MistOutlineSubtle,
            mutedText = MistOnSurfaceMuted,
            isDark = false,
        )
    }

    CompositionLocalProvider(LocalFintechColors provides fintechColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = KharchxTypography,
            shapes = KharchxShapes,
            content = content,
        )
    }
}
