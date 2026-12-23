package xyz.graphitenerd.tassel.ui.theme

import android.graphics.Color.TRANSPARENT
import androidx.activity.SystemBarStyle
import androidx.compose.ui.graphics.toArgb

/** A clear status bar whose icons follow the app's theme ([isDark]), not the system's. */
fun tasselStatusBarStyle(isDark: () -> Boolean): SystemBarStyle =
    SystemBarStyle.auto(TRANSPARENT, TRANSPARENT) { isDark() }

/**
 * The navigation bar, with icons that follow the app's theme. The scrims show only on Android 9
 * and earlier, where the bar cannot be clear: the ground of each theme, lightly see-through.
 */
fun tasselNavigationBarStyle(isDark: () -> Boolean): SystemBarStyle = SystemBarStyle.auto(
    DesignTokens.ColorsLight.ground.copy(alpha = 0.9f).toArgb(),
    DesignTokens.ColorsDark.ground.copy(alpha = 0.5f).toArgb()
) { isDark() }
