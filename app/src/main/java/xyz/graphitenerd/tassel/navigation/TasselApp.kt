package xyz.graphitenerd.tassel.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.window.core.layout.WindowSizeClass
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.data.appstate.WideNavForm
import xyz.graphitenerd.tassel.ui.BottomNavButton
import xyz.graphitenerd.tassel.ui.NavDrawerContent
import xyz.graphitenerd.tassel.ui.NavRail
import xyz.graphitenerd.tassel.ui.ToggleButtonState
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/**
 * The app frame: the drawer, the ground behind the system bars, and the navigation chrome (the
 * bottom bar, the folder pane's bar or the rail) around [TasselNavDisplay]. It takes its state as
 * parameters, so tests and previews draw the same frame that ships.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasselApp(
    backStack: NavBackStack<NavKey>,
    form: WideNavForm,
    signedIn: Boolean,
    onSignOut: () -> Unit,
    wide: Boolean = currentWindowAdaptiveInfoV2().windowSizeClass
        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val colors = tasselColors()
    TasselDrawer(
        drawerState = drawerState,
        signedIn = signedIn,
        onSettingsClick = backStack::showSettings,
        onSignOutClick = {
            onSignOut()
            backStack.add(TasselRoute.Login)
        }
    ) {
        // The frame paints the ground behind the system bars and keeps the content
        // clear of them, of the display cutout and of the keyboard. The bottom bar
        // sits below the screen, so no screen pads for it, and sheets and the drawer
        // draw their scrims over it. From 600 dp the folder levels show as two panes,
        // and the navigation is the bar (under Recents, at the foot of the folder
        // list) or the rail at the start edge, as the person chose in Settings.
        val top = backStack.lastOrNull()
        val chrome = navChrome(wide, form, top)
        val current = when (top) {
            is TasselRoute.Folders -> ToggleButtonState.FOLDERS
            TasselRoute.Settings -> ToggleButtonState.SETTINGS
            else -> ToggleButtonState.RECENTS
        }
        // The folder list pane carries the bar only when the bar is the navigation.
        val paneFooter: @Composable () -> Unit = remember(backStack, form) {
            if (form == WideNavForm.BOTTOM_BAR) {
                {
                    BottomNavButton(
                        current = ToggleButtonState.FOLDERS,
                        onRecents = backStack::showRecents,
                        onFolders = backStack::showFolders
                    )
                }
            } else {
                {}
            }
        }
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.ground)
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            if (chrome == NavChrome.RAIL) {
                NavRail(
                    current = current,
                    onRecents = backStack::showRecents,
                    onFolders = backStack::showFolders,
                    onSettings = backStack::showSettings
                )
            }
            Column(Modifier.weight(1f)) {
                TasselNavDisplay(
                    backStack = backStack,
                    modifier = Modifier.weight(1f),
                    onOpenDrawer = {
                        scope.launch { drawerState.open() }
                    },
                    wide = wide,
                    paneFooter = paneFooter
                )

                // The bar steps aside for the keyboard rather than riding on top of it.
                val barShown = chrome == NavChrome.BAR && !WindowInsets.isImeVisible
                AnimatedVisibility(visible = barShown) {
                    BottomNavButton(
                        current = current,
                        onRecents = backStack::showRecents,
                        onFolders = backStack::showFolders
                    )
                }
            }
        }
    }
}

/** The menu of the app in its drawer, over [content]. */
@Composable
internal fun TasselDrawer(
    drawerState: DrawerState,
    signedIn: Boolean,
    onSettingsClick: () -> Unit,
    onSignOutClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    val colors = tasselColors()
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        scrimColor = colors.scrim,
        drawerContent = {
            // The whole sheet, under the system bars too, is one flat raised surface.
            ModalDrawerSheet(
                drawerState = drawerState,
                drawerShape = RoundedCornerShape(
                    topEnd = DesignTokens.Radius.radiusLg,
                    bottomEnd = DesignTokens.Radius.radiusLg
                ),
                drawerContainerColor = colors.surfaceRaised,
                drawerContentColor = colors.text,
                drawerTonalElevation = 0.dp,
                windowInsets = WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Vertical + WindowInsetsSides.Start
                )
            ) {
                NavDrawerContent(
                    signedIn = signedIn,
                    onSettingsClick = onSettingsClick,
                    onSignOutClick = onSignOutClick,
                    onCloseDrawer = {
                        scope.launch { drawerState.close() }
                    }
                )
            }
        },
        content = content
    )
}
