package xyz.graphitenerd.tassel.navigation

import androidx.navigation3.runtime.NavKey
import xyz.graphitenerd.tassel.data.appstate.WideNavForm

/** Recents is the root of the stack: goes back to it. */
fun MutableList<NavKey>.showRecents() {
    while (size > 1) removeAt(lastIndex)
}

/** Goes back to the first folder level when one is open, else opens Home. */
fun MutableList<NavKey>.showFolders() {
    val first = indexOfFirst { it is TasselRoute.Folders }
    if (first < 0) {
        add(TasselRoute.Folders())
    } else {
        while (size > first + 1) removeAt(lastIndex)
    }
}

/** Opens Settings, unless it is already on screen. */
fun MutableList<NavKey>.showSettings() {
    if (lastOrNull() != TasselRoute.Settings) add(TasselRoute.Settings)
}

/** After a sign-out no screen of a folder or a bookmark is left: Settings stays, else sign-in shows. */
fun MutableList<NavKey>.showSignedOut() {
    val top = if (lastOrNull() == TasselRoute.Settings) TasselRoute.Settings else TasselRoute.Login
    showRecents()
    add(top)
}

/** Which main navigation the frame draws around the screen on top. */
enum class NavChrome {
    /** No navigation: a form, a collection, sign-in. */
    NONE,

    /** The two-button bar under the whole screen. */
    BAR,

    /** The two-button bar at the foot of the folder list pane, drawn by the panes. */
    PANE_BAR,

    /** The rail at the start edge, with Settings at its foot. */
    RAIL
}

/**
 * The navigation for a window that is [wide] (600 dp or more) or not, the [form] chosen in Settings,
 * and the [top] entry of the back stack.
 *
 * A compact window keeps the phone's bar under Recents and Folders. A wide window with the rail
 * shows it on Recents, Folders and Settings. A wide window with the bar floats it at the foot of the
 * folder list pane on Folders, and keeps it under Recents.
 */
fun navChrome(wide: Boolean, form: WideNavForm, top: NavKey?): NavChrome {
    val home = top is TasselRoute.Recents || top is TasselRoute.Folders
    return when {
        !wide -> if (home) NavChrome.BAR else NavChrome.NONE
        form == WideNavForm.RAIL ->
            if (home || top == TasselRoute.Settings) NavChrome.RAIL else NavChrome.NONE
        top is TasselRoute.Folders -> NavChrome.PANE_BAR
        top is TasselRoute.Recents -> NavChrome.BAR
        else -> NavChrome.NONE
    }
}
