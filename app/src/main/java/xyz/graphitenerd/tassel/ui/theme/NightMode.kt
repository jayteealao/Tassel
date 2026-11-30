package xyz.graphitenerd.tassel.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import xyz.graphitenerd.tassel.data.appstate.ThemeChoice

/** Whether the app draws dark for the person's [choice], when the system is [systemDark]. */
fun resolveDarkTheme(choice: ThemeChoice, systemDark: Boolean): Boolean = when (choice) {
    ThemeChoice.SYSTEM -> systemDark
    ThemeChoice.LIGHT -> false
    ThemeChoice.DARK -> true
}

/** Tells the platform which night mode the app uses, so windows the system draws follow it. */
fun interface NightModeApplier {
    fun apply(choice: ThemeChoice)
}

/**
 * The app's own night mode on Android 12 and later: the starting window and the window theme then
 * follow the choice. Earlier versions keep the system's mode; the app's colours still follow the
 * choice, because the theme reads it.
 */
class PlatformNightMode(private val context: Context) : NightModeApplier {
    override fun apply(choice: ThemeChoice) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val mode = when (choice) {
            ThemeChoice.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
            ThemeChoice.LIGHT -> UiModeManager.MODE_NIGHT_NO
            ThemeChoice.DARK -> UiModeManager.MODE_NIGHT_YES
        }
        context.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(mode)
    }
}
