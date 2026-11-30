package xyz.graphitenerd.tassel.ui.components

import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.ElevationTokens

/** The colour roles of the design system, as the shared components read them. */
@Immutable
data class TasselColors(
    val ground: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceSunken: Color,
    val text: Color,
    val textSecondary: Color,
    val textOnAccent: Color,
    val accent: Color,
    val accentSoft: Color,
    val border: Color,
    val hairline: Color,
    val focus: Color,
    val error: Color,
    val info: Color,
    /** The status line of a completed save. */
    val success: Color,
    val scrim: Color,
    /** The hard offset shadow under raised buttons. */
    val shadow: Color
)

val LightTasselColors = TasselColors(
    ground = DesignTokens.ColorsLight.ground,
    surface = DesignTokens.ColorsLight.surface,
    surfaceRaised = DesignTokens.ColorsLight.surfaceRaised,
    surfaceSunken = DesignTokens.ColorsLight.surfaceSunken,
    text = DesignTokens.ColorsLight.text,
    textSecondary = DesignTokens.ColorsLight.textSecondary,
    textOnAccent = DesignTokens.ColorsLight.textOnAccent,
    accent = DesignTokens.ColorsLight.accent,
    accentSoft = DesignTokens.ColorsLight.accentSoft,
    border = DesignTokens.ColorsLight.border,
    hairline = DesignTokens.ColorsLight.hairline,
    focus = DesignTokens.ColorsLight.focus,
    error = DesignTokens.ColorsLight.error,
    info = DesignTokens.ColorsLight.info,
    success = DesignTokens.ColorsLight.success,
    scrim = DesignTokens.ColorsLight.scrim,
    shadow = ElevationTokens.shadowRaisedLight
)

val DarkTasselColors = TasselColors(
    ground = DesignTokens.ColorsDark.ground,
    surface = DesignTokens.ColorsDark.surface,
    surfaceRaised = DesignTokens.ColorsDark.surfaceRaised,
    surfaceSunken = DesignTokens.ColorsDark.surfaceSunken,
    text = DesignTokens.ColorsDark.text,
    textSecondary = DesignTokens.ColorsDark.textSecondary,
    textOnAccent = DesignTokens.ColorsDark.textOnAccent,
    accent = DesignTokens.ColorsDark.accent,
    accentSoft = DesignTokens.ColorsDark.accentSoft,
    border = DesignTokens.ColorsDark.border,
    hairline = DesignTokens.ColorsDark.hairline,
    focus = DesignTokens.ColorsDark.focus,
    error = DesignTokens.ColorsDark.error,
    info = DesignTokens.ColorsDark.info,
    success = DesignTokens.ColorsDark.success,
    scrim = DesignTokens.ColorsDark.scrim,
    shadow = ElevationTokens.shadowRaisedDark
)

/**
 * The colour roles in use. `TasselTheme` provides the light or the dark set, from the theme the
 * person chose; the light set is only the fallback outside the theme.
 */
val LocalTasselColors = staticCompositionLocalOf { LightTasselColors }

@Composable
@ReadOnlyComposable
fun tasselColors(): TasselColors = LocalTasselColors.current

/** A 2 dp ink outline while the element after it in the chain has keyboard focus. */
@Composable
fun Modifier.focusOutline(shape: Shape = RectangleShape): Modifier {
    var focused by remember { mutableStateOf(false) }
    val color = tasselColors().focus
    return this
        .then(
            if (focused) {
                Modifier.border(
                    DesignTokens.Radius.borderWidth,
                    color,
                    shape
                )
            } else {
                Modifier
            }
        )
        .onFocusChanged { focused = it.isFocused }
}
