package xyz.graphitenerd.tassel.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.LocalElevationOverlay
import androidx.compose.material.MaterialTheme as M2MaterialTheme
import androidx.compose.material3.MaterialTheme as M3MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import xyz.graphitenerd.tassel.ui.components.DarkTasselColors
import xyz.graphitenerd.tassel.ui.components.LightTasselColors
import xyz.graphitenerd.tassel.ui.components.LocalTasselColors

/** The one transparent value, for clear fills. UI code outside the theme uses no colour literal. */
val ClearColor = Color.Transparent

/**
 * The app theme: the colour roles, the Material 3 theme and, for the screens that still draw with
 * Material 2 components, a Material 2 theme from the same tokens.
 */
@Composable
fun TasselTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalTasselColors provides if (darkTheme) DarkTasselColors else LightTasselColors
    ) {
        M3MaterialTheme(
            colorScheme = if (darkTheme) TasselDarkColorScheme else TasselLightColorScheme,
            typography = TasselTypography,
            shapes = TasselShapes
        ) {
            M2MaterialTheme(
                colors = if (darkTheme) TasselDarkColors else TasselLightColors,
                typography = TasselM2Typography,
                shapes = TasselM2Shapes
            ) {
                // Raised surfaces keep their token colour in dark: no lighter overlay by elevation.
                CompositionLocalProvider(LocalElevationOverlay provides null, content = content)
            }
        }
    }
}
