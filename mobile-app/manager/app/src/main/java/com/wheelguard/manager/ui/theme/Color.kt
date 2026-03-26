package com.wheelguard.manager.ui.theme

import androidx.compose.ui.graphics.Color

// Clinical Obsidian Design System Colors
object WheelGuardColors {
    // Foundation
    val Background = Color(0xFF10141A)
    val Surface = Color(0xFF10141A)
    val SurfaceContainerLowest = Color(0xFF0A0E14)
    val SurfaceContainerLow = Color(0xFF181C22)
    val SurfaceContainer = Color(0xFF1C2026)
    val SurfaceContainerHigh = Color(0xFF262A31)
    val SurfaceContainerHighest = Color(0xFF31353C)
    val SurfaceBright = Color(0xFF353940)

    // Primary (Clinical Action Blue)
    val Primary = Color(0xFFADC7FF)
    val PrimaryContainer = Color(0xFF1A73E8)
    val OnPrimary = Color(0xFF002E68)
    val OnPrimaryContainer = Color.White

    // Secondary (SpO2 Teal)
    val Secondary = Color(0xFF44D8F1)
    val SecondaryContainer = Color(0xFF00BCD4)
    val OnSecondary = Color(0xFF00363E)
    val OnSecondaryContainer = Color(0xFF004650)

    // Tertiary (Heart Rate Red / Alerts)
    val Tertiary = Color(0xFFFFB4A9)
    val TertiaryContainer = Color(0xFFDF3429)
    val OnTertiary = Color(0xFF690002)
    val OnTertiaryContainer = Color.White

    // Text & Content
    val OnBackground = Color(0xFFDFE2EB)
    val OnSurface = Color(0xFFDFE2EB)
    val OnSurfaceVariant = Color(0xFFC1C6D6)
    val Outline = Color(0xFF8B909F)
    val OutlineVariant = Color(0xFF414754)

    // Semantic
    val Error = Color(0xFFFF3B30)
    val ErrorContainer = Color(0xFF93000A)
    val Success = Color(0xFF34C759)
    val Warning = Color(0xFFFF9500)

    // Alert specific
    val AlertBackground = Color(0xFF1A0000)
    val AlertRed = Color(0xFFFF3B30)
    val AlertRedDark = Color(0xFFCC2D26)

    // --- LIGHT MODE (Clinical Crisp Design System) ---
    val LightBackground = Color(0xFFF0F4F8) // Soft blue-grey background
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceContainerLowest = Color(0xFFFFFFFF)
    val LightSurfaceContainerLow = Color(0xFFFFFFFF)
    val LightSurfaceContainer = Color(0xFFFFFFFF) // Pure white cards to POP against background
    val LightSurfaceContainerHigh = Color(0xFFF0F4F8)
    val LightSurfaceContainerHighest = Color(0xFFE2E8F0)
    val LightSurfaceBright = Color(0xFFF8F9FB)

    val LightPrimary = Color(0xFF0A56D9) // Vibrant Material 3 blue to pop against white
    val LightPrimaryContainer = Color(0xFFD8E2FF)
    val LightOnPrimary = Color.White
    val LightOnPrimaryContainer = Color(0xFF001A41)

    val LightSecondary = Color(0xFF006874) // SpO2 Teal
    val LightSecondaryContainer = Color(0xFF97F0FF)
    val LightOnSecondary = Color.White
    val LightOnSecondaryContainer = Color(0xFF001F24)

    val LightTertiary = Color(0xFFBA1A1A) // Heart Rate Red
    val LightTertiaryContainer = Color(0xFFFFDAD6)
    val LightOnTertiary = Color.White
    val LightOnTertiaryContainer = Color(0xFF410002)

    // Text & Content
    val LightOnBackground = Color(0xFF000000) // Pure black for maximum legibility
    val LightOnSurface = Color(0xFF000000)
    val LightOnSurfaceVariant = Color(0xFF33363B) // Pitch darker grey
    val LightOutline = Color(0xFF74777F)
    val LightOutlineVariant = Color(0xFFC4C6D0)

    val LightError = Color(0xFFBA1A1A)
    val LightErrorContainer = Color(0xFFFFDAD6)
    val LightSuccess = Color(0xFF2E8B57)
    val LightWarning = Color(0xFFE68A00)

    val LightAlertBackground = Color(0xFFFFEAEA)
}
