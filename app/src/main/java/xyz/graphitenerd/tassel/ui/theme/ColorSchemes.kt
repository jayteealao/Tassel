package xyz.graphitenerd.tassel.ui.theme

import androidx.compose.material.Colors
import androidx.compose.material3.ColorScheme
import xyz.graphitenerd.tassel.ui.components.DarkTasselColors
import xyz.graphitenerd.tassel.ui.components.LightTasselColors
import xyz.graphitenerd.tassel.ui.components.TasselColors

/**
 * The Material 3 scheme of one theme, every role taken from the approved tokens. There is no
 * tonal palette and no tint: surfaces stay flat, and the ink accent is the only fill colour.
 */
private fun tasselColorScheme(c: TasselColors): ColorScheme = ColorScheme(
    primary = c.accent,
    onPrimary = c.textOnAccent,
    primaryContainer = c.accentSoft,
    onPrimaryContainer = c.text,
    inversePrimary = c.ground,
    secondary = c.accent,
    onSecondary = c.textOnAccent,
    secondaryContainer = c.accentSoft,
    onSecondaryContainer = c.text,
    tertiary = c.accent,
    onTertiary = c.textOnAccent,
    tertiaryContainer = c.accentSoft,
    onTertiaryContainer = c.text,
    background = c.ground,
    onBackground = c.text,
    surface = c.surface,
    onSurface = c.text,
    surfaceVariant = c.surfaceSunken,
    onSurfaceVariant = c.textSecondary,
    // The tint is the surface itself, so no tonal overlay shows on raised surfaces.
    surfaceTint = c.surface,
    inverseSurface = c.text,
    inverseOnSurface = c.ground,
    error = c.error,
    onError = c.textOnAccent,
    errorContainer = c.surfaceSunken,
    onErrorContainer = c.error,
    outline = c.border,
    outlineVariant = c.hairline,
    scrim = c.scrim,
    surfaceBright = c.surfaceRaised,
    surfaceContainer = c.surfaceRaised,
    surfaceContainerHigh = c.surfaceRaised,
    surfaceContainerHighest = c.surfaceSunken,
    surfaceContainerLow = c.surface,
    surfaceContainerLowest = c.ground,
    surfaceDim = c.surfaceSunken,
    primaryFixed = c.accent,
    primaryFixedDim = c.accent,
    onPrimaryFixed = c.textOnAccent,
    onPrimaryFixedVariant = c.textOnAccent,
    secondaryFixed = c.accent,
    secondaryFixedDim = c.accent,
    onSecondaryFixed = c.textOnAccent,
    onSecondaryFixedVariant = c.textOnAccent,
    tertiaryFixed = c.accent,
    tertiaryFixedDim = c.accent,
    onTertiaryFixed = c.textOnAccent,
    onTertiaryFixedVariant = c.textOnAccent
)

/**
 * The Material 2 colours of one theme, from the same tokens, for the screens that still draw with
 * Material 2 components.
 */
private fun tasselM2Colors(c: TasselColors, isLight: Boolean): Colors = Colors(
    primary = c.accent,
    primaryVariant = c.accent,
    secondary = c.accent,
    secondaryVariant = c.accent,
    background = c.ground,
    surface = c.surface,
    error = c.error,
    onPrimary = c.textOnAccent,
    onSecondary = c.textOnAccent,
    onBackground = c.text,
    onSurface = c.text,
    onError = c.textOnAccent,
    isLight = isLight
)

val TasselLightColorScheme: ColorScheme = tasselColorScheme(LightTasselColors)
val TasselDarkColorScheme: ColorScheme = tasselColorScheme(DarkTasselColors)

val TasselLightColors: Colors = tasselM2Colors(LightTasselColors, isLight = true)
val TasselDarkColors: Colors = tasselM2Colors(DarkTasselColors, isLight = false)
