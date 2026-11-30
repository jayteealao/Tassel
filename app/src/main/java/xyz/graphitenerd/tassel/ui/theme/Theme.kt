package xyz.graphitenerd.tassel.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import xyz.graphitenerd.tassel.ui.components.DarkTasselColors
import xyz.graphitenerd.tassel.ui.components.LightTasselColors
import xyz.graphitenerd.tassel.ui.components.LocalTasselColors

/** The one transparent value, for clear fills. UI code outside the theme uses no colour literal. */
val ClearColor = Color.Transparent

/**
 * The app theme: the colour roles and the Material 3 theme built from the same tokens. Raised
 * surfaces keep their token colour in dark, because the scheme's surface tint is the surface.
 */
@Composable
fun TasselTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalTasselColors provides if (darkTheme) DarkTasselColors else LightTasselColors
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) TasselDarkColorScheme else TasselLightColorScheme,
            typography = TasselTypography,
            shapes = TasselShapes,
            content = content
        )
    }
}
