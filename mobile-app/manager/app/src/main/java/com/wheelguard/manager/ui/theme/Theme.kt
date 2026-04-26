package com.wheelguard.manager.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = ChairAidColors.Primary,
    secondary = ChairAidColors.Secondary,
    tertiary = ChairAidColors.Tertiary,
    background = ChairAidColors.Background,
    surface = ChairAidColors.Surface,
    onPrimary = ChairAidColors.OnPrimary,
    onSecondary = ChairAidColors.OnSecondary,
    onTertiary = ChairAidColors.OnTertiary,
    onBackground = ChairAidColors.OnBackground,
    onSurface = ChairAidColors.OnSurface,
    error = ChairAidColors.Error,
    onError = ChairAidColors.OnError,
    surfaceContainer = ChairAidColors.SurfaceContainer,
    surfaceContainerLow = ChairAidColors.SurfaceContainerLow,
    surfaceContainerLowest = ChairAidColors.SurfaceContainerLowest,
    surfaceContainerHigh = ChairAidColors.SurfaceContainerHigh,
    surfaceContainerHighest = ChairAidColors.SurfaceContainerHighest,
    onSurfaceVariant = ChairAidColors.OnSurfaceVariant,
    outline = ChairAidColors.Outline,
    outlineVariant = ChairAidColors.OutlineVariant
)

private val LightColorScheme = lightColorScheme(
    primary = ChairAidColors.LightPrimary,
    secondary = ChairAidColors.LightSecondary,
    tertiary = ChairAidColors.LightTertiary,
    background = ChairAidColors.LightBackground,
    surface = ChairAidColors.LightSurface,
    onPrimary = ChairAidColors.LightOnPrimary,
    onSecondary = ChairAidColors.LightOnSecondary,
    onTertiary = ChairAidColors.LightOnTertiary,
    onBackground = ChairAidColors.LightOnBackground,
    onSurface = ChairAidColors.LightOnSurface,
    error = ChairAidColors.LightError,
    onError = ChairAidColors.LightOnPrimary,
    surfaceContainer = ChairAidColors.LightSurfaceContainer,
    surfaceContainerLow = ChairAidColors.LightSurfaceContainerLow,
    surfaceContainerLowest = ChairAidColors.LightSurfaceContainerLowest,
    surfaceContainerHigh = ChairAidColors.LightSurfaceContainerHigh,
    surfaceContainerHighest = ChairAidColors.LightSurfaceContainerHighest,
    onSurfaceVariant = ChairAidColors.LightOnSurfaceVariant,
    outline = ChairAidColors.LightOutline,
    outlineVariant = ChairAidColors.LightOutlineVariant
)

@Composable
fun ChairAidTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = false, // Disabled for medical consistency
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ChairAidTypography,
        content = content
    )
}
