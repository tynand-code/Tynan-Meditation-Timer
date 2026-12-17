package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.data.ThemeMode

private val StillbellDarkColorScheme = darkColorScheme(
    primary = CandlelightAmber,
    onPrimary = DeepEspressoOnAmber,
    primaryContainer = AmberContainerDark,
    onPrimaryContainer = OnAmberContainerDark,
    secondary = BurnishedBronze,
    onSecondary = DeepEspressoOnAmber,
    secondaryContainer = BronzeContainerDark,
    onSecondaryContainer = OnBronzeContainerDark,
    tertiary = WarmSageAccent,
    onTertiary = Color(0xFF152010),
    background = ObsidianBackground,
    onBackground = WarmParchment,
    surface = ObsidianSurface,
    onSurface = WarmParchment,
    surfaceVariant = ObsidianSurfaceContainer,
    onSurfaceVariant = MutedStone,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFF302820),
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = SoftEmberError,
    onError = OnErrorDark
)

private val StillbellLightColorScheme = lightColorScheme(
    primary = BurnishedAmberLight,
    onPrimary = Color.White,
    primaryContainer = AmberContainerLight,
    onPrimaryContainer = OnAmberContainerLight,
    secondary = BronzeSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEADBC9),
    onSecondaryContainer = Color(0xFF2F1D0E),
    tertiary = Color(0xFF4F6644),
    onTertiary = Color.White,
    background = LinenBackground,
    onBackground = WarmInk,
    surface = LinenSurface,
    onSurface = WarmInk,
    surfaceVariant = LinenSurfaceContainer,
    onSurfaceVariant = WarmTaupe,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LinenSurface,
    surfaceContainer = LinenSurfaceContainer,
    surfaceContainerHigh = LinenSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFFDCD1C2),
    outline = LinenOutline,
    outlineVariant = LinenOutlineVariant,
    error = TerracottaErrorLight,
    onError = Color.White
)

private val StillbellShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

@Composable
fun StillbellTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDarkTheme) StillbellDarkColorScheme else StillbellLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDarkTheme
                controller.isAppearanceLightNavigationBars = !useDarkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = StillbellShapes,
        content = content
    )
}
