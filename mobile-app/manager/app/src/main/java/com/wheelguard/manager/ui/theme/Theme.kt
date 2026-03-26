package com.wheelguard.manager.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val WheelGuardDarkColorScheme = darkColorScheme(
    primary = WheelGuardColors.Primary,
    onPrimary = WheelGuardColors.OnPrimary,
    primaryContainer = WheelGuardColors.PrimaryContainer,
    onPrimaryContainer = WheelGuardColors.OnPrimaryContainer,
    secondary = WheelGuardColors.Secondary,
    onSecondary = WheelGuardColors.OnSecondary,
    secondaryContainer = WheelGuardColors.SecondaryContainer,
    onSecondaryContainer = WheelGuardColors.OnSecondaryContainer,
    tertiary = WheelGuardColors.Tertiary,
    onTertiary = WheelGuardColors.OnTertiary,
    tertiaryContainer = WheelGuardColors.TertiaryContainer,
    onTertiaryContainer = WheelGuardColors.OnTertiaryContainer,
    error = WheelGuardColors.Error,
    errorContainer = WheelGuardColors.ErrorContainer,
    background = WheelGuardColors.Background,
    onBackground = WheelGuardColors.OnBackground,
    surface = WheelGuardColors.Surface,
    onSurface = WheelGuardColors.OnSurface,
    surfaceVariant = WheelGuardColors.SurfaceContainerHigh,
    onSurfaceVariant = WheelGuardColors.OnSurfaceVariant,
    outline = WheelGuardColors.Outline,
    outlineVariant = WheelGuardColors.OutlineVariant,
    surfaceContainerLowest = WheelGuardColors.SurfaceContainerLowest,
    surfaceContainerLow = WheelGuardColors.SurfaceContainerLow,
    surfaceContainer = WheelGuardColors.SurfaceContainer,
    surfaceContainerHigh = WheelGuardColors.SurfaceContainerHigh,
    surfaceContainerHighest = WheelGuardColors.SurfaceContainerHighest,
    surfaceBright = WheelGuardColors.SurfaceBright
)

private val WheelGuardLightColorScheme = lightColorScheme(
    primary = WheelGuardColors.LightPrimary,
    onPrimary = WheelGuardColors.LightOnPrimary,
    primaryContainer = WheelGuardColors.LightPrimaryContainer,
    onPrimaryContainer = WheelGuardColors.LightOnPrimaryContainer,
    secondary = WheelGuardColors.LightSecondary,
    onSecondary = WheelGuardColors.LightOnSecondary,
    secondaryContainer = WheelGuardColors.LightSecondaryContainer,
    onSecondaryContainer = WheelGuardColors.LightOnSecondaryContainer,
    tertiary = WheelGuardColors.LightTertiary,
    onTertiary = WheelGuardColors.LightOnTertiary,
    tertiaryContainer = WheelGuardColors.LightTertiaryContainer,
    onTertiaryContainer = WheelGuardColors.LightOnTertiaryContainer,
    error = WheelGuardColors.LightError,
    errorContainer = WheelGuardColors.LightErrorContainer,
    background = WheelGuardColors.LightBackground,
    onBackground = WheelGuardColors.LightOnBackground,
    surface = WheelGuardColors.LightSurface,
    onSurface = WheelGuardColors.LightOnSurface,
    surfaceVariant = WheelGuardColors.LightSurfaceContainerHigh,
    onSurfaceVariant = WheelGuardColors.LightOnSurfaceVariant,
    outline = WheelGuardColors.LightOutline,
    outlineVariant = WheelGuardColors.LightOutlineVariant,
    surfaceContainerLowest = WheelGuardColors.LightSurfaceContainerLowest,
    surfaceContainerLow = WheelGuardColors.LightSurfaceContainerLow,
    surfaceContainer = WheelGuardColors.LightSurfaceContainer,
    surfaceContainerHigh = WheelGuardColors.LightSurfaceContainerHigh,
    surfaceContainerHighest = WheelGuardColors.LightSurfaceContainerHighest,
    surfaceBright = WheelGuardColors.LightSurfaceBright
)

@Composable
fun WheelGuardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) WheelGuardDarkColorScheme else WheelGuardLightColorScheme
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            window.navigationBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = WheelGuardTypography,
        content = content
    )
}
