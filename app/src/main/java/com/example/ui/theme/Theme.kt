package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ThemeMode { AUTO, LIGHT, DARK }

@Immutable
data class WangiColors(
    val isDark: Boolean,
    val bg: Color,
    val card: Color,
    val surfaceAlt: Color,
    val text: Color,
    val muted: Color,
    val border: Color,
    val accent: Color,
    val onAccent: Color,
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val heroExpense: Color,
)

private val LightWangiColors = WangiColors(
    isDark = false,
    bg = WangiLightBg,
    card = WangiLightCard,
    surfaceAlt = WangiLightSurfaceAlt,
    text = WangiLightText,
    muted = WangiLightMuted,
    border = WangiLightBorder,
    accent = WangiLightAccent,
    onAccent = WangiLightOnAccent,
    income = WangiLightIncome,
    incomeContainer = WangiLightIncomeContainer,
    expense = WangiLightExpense,
    expenseContainer = WangiLightExpenseContainer,
    warning = WangiLightWarning,
    warningContainer = WangiLightWarningContainer,
    heroExpense = WangiLightHeroExpense,
)

private val DarkWangiColors = WangiColors(
    isDark = true,
    bg = WangiDarkBg,
    card = WangiDarkCard,
    surfaceAlt = WangiDarkSurfaceAlt,
    text = WangiDarkText,
    muted = WangiDarkMuted,
    border = WangiDarkBorder,
    accent = WangiDarkAccent,
    onAccent = WangiDarkOnAccent,
    income = WangiDarkIncome,
    incomeContainer = WangiDarkIncomeContainer,
    expense = WangiDarkExpense,
    expenseContainer = WangiDarkExpenseContainer,
    warning = WangiDarkWarning,
    warningContainer = WangiDarkWarningContainer,
    heroExpense = WangiDarkHeroExpense,
)

private val LightColorScheme = lightColorScheme(
    primary = WangiLightAccent,
    onPrimary = WangiLightOnAccent,
    primaryContainer = WangiLightIncomeContainer,
    onPrimaryContainer = WangiLightText,
    secondary = WangiLightIncome,
    onSecondary = WangiLightOnAccent,
    secondaryContainer = WangiLightSurfaceAlt,
    onSecondaryContainer = WangiLightText,
    tertiary = WangiLightWarning,
    onTertiary = WangiLightOnAccent,
    tertiaryContainer = WangiLightWarningContainer,
    onTertiaryContainer = WangiLightText,
    error = WangiLightExpense,
    onError = WangiLightOnAccent,
    errorContainer = WangiLightExpenseContainer,
    onErrorContainer = WangiLightExpense,
    background = WangiLightBg,
    onBackground = WangiLightText,
    surface = WangiLightCard,
    onSurface = WangiLightText,
    surfaceVariant = WangiLightSurfaceAlt,
    onSurfaceVariant = WangiLightMuted,
    outline = WangiLightBorder,
    outlineVariant = WangiLightBorder,
)

private val DarkColorScheme = darkColorScheme(
    primary = WangiDarkAccent,
    onPrimary = WangiDarkOnAccent,
    primaryContainer = WangiDarkIncomeContainer,
    onPrimaryContainer = WangiDarkText,
    secondary = WangiDarkIncome,
    onSecondary = WangiDarkOnAccent,
    secondaryContainer = WangiDarkSurfaceAlt,
    onSecondaryContainer = WangiDarkText,
    tertiary = WangiDarkWarning,
    onTertiary = WangiDarkOnAccent,
    tertiaryContainer = WangiDarkWarningContainer,
    onTertiaryContainer = WangiDarkText,
    error = WangiDarkExpense,
    onError = WangiDarkOnAccent,
    errorContainer = WangiDarkExpenseContainer,
    onErrorContainer = WangiDarkExpense,
    background = WangiDarkBg,
    onBackground = WangiDarkText,
    surface = WangiDarkCard,
    onSurface = WangiDarkText,
    surfaceVariant = WangiDarkSurfaceAlt,
    onSurfaceVariant = WangiDarkMuted,
    outline = WangiDarkBorder,
    outlineVariant = WangiDarkBorder,
)

private val WangiShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

val LocalWangiColors = staticCompositionLocalOf { LightWangiColors }

object WangiTheme {
    val colors: WangiColors
        @Composable get() = LocalWangiColors.current
}

@Composable
fun DompetWangiTheme(
    themeMode: ThemeMode = ThemeMode.AUTO,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.AUTO -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val wangiColors = if (darkTheme) DarkWangiColors else LightWangiColors
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    CompositionLocalProvider(LocalWangiColors provides wangiColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = WangiShapes,
            content = content,
        )
    }
}
