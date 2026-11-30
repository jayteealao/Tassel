package xyz.graphitenerd.tassel

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.window.core.layout.WindowSizeClass
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.data.appstate.NavigationSettings
import xyz.graphitenerd.tassel.data.appstate.ThemeSettings
import xyz.graphitenerd.tassel.data.appstate.WideNavForm
import xyz.graphitenerd.tassel.navigation.NavChrome
import xyz.graphitenerd.tassel.navigation.TasselNavDisplay
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.navigation.navChrome
import xyz.graphitenerd.tassel.navigation.showFolders
import xyz.graphitenerd.tassel.navigation.showRecents
import xyz.graphitenerd.tassel.navigation.showSettings
import xyz.graphitenerd.tassel.navigation.tasselSavedStateConfiguration
import xyz.graphitenerd.tassel.screens.AccountViewModel
import xyz.graphitenerd.tassel.ui.BottomNavButton
import xyz.graphitenerd.tassel.ui.NavDrawerContent
import xyz.graphitenerd.tassel.ui.NavRail
import xyz.graphitenerd.tassel.ui.ToggleButtonState
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.TasselTheme
import xyz.graphitenerd.tassel.ui.theme.resolveDarkTheme
import xyz.graphitenerd.tassel.ui.theme.tasselColors
import xyz.graphitenerd.tassel.ui.theme.tasselNavigationBarStyle
import xyz.graphitenerd.tassel.ui.theme.tasselStatusBarStyle

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var themeSettings: ThemeSettings

    @Inject
    lateinit var navigationSettings: NavigationSettings

    /** Whether the app draws dark now; the system bar styles read it for their icon colour. */
    private var appDark = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val systemDark = resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        appDark = resolveDarkTheme(themeSettings.choice.value, systemDark)
        drawEdgeToEdge()

        setContent {
            val dark = resolveDarkTheme(themeSettings.choice.value, isSystemInDarkTheme())
            val backStack = rememberNavBackStack(tasselSavedStateConfiguration, TasselRoute.Recents)
            val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
            val scope = rememberCoroutineScope()

            // The bar icons follow the app's theme, which the person may set apart from the system.
            LaunchedEffect(dark) {
                appDark = dark
                drawEdgeToEdge()
            }
            TasselTheme(darkTheme = dark) {
                // The same activity-wide account the screens read; it follows the auth state.
                val account = hiltViewModel<AccountViewModel>()
                val signedIn by account.signedIn.collectAsStateWithLifecycle()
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
                                onSettingsClick = {
                                    if (backStack.lastOrNull() != TasselRoute.Settings) {
                                        backStack.add(TasselRoute.Settings)
                                    }
                                },
                                onSignOutClick = {
                                    account.signOut()
                                    backStack.add(TasselRoute.Login)
                                },
                                onCloseDrawer = {
                                    scope.launch { drawerState.close() }
                                }
                            )
                        }
                    }
                ) {
                    // The frame paints the ground behind the system bars and keeps the content
                    // clear of them, of the display cutout and of the keyboard. The bottom bar
                    // sits below the screen, so no screen pads for it, and sheets and the drawer
                    // draw their scrims over it. From 600 dp the folder levels show as two panes,
                    // and the navigation is the bar (under Recents, at the foot of the folder
                    // list) or the rail at the start edge, as the person chose in Settings.
                    val wide = currentWindowAdaptiveInfoV2().windowSizeClass
                        .isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
                    val form = navigationSettings.wideNavForm.value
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
                                // With the rail, Settings (and Sign out inside it) sits on the rail,
                                // so the list panes show no menu button.
                                onOpenDrawer = if (wide && form == WideNavForm.RAIL) {
                                    null
                                } else {
                                    { scope.launch { drawerState.open() } }
                                },
                                wide = wide,
                                paneFooter = paneFooter
                            )

                            AnimatedVisibility(visible = chrome == NavChrome.BAR) {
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
        }
    }

    private fun drawEdgeToEdge() {
        enableEdgeToEdge(
            statusBarStyle = tasselStatusBarStyle { appDark },
            navigationBarStyle = tasselNavigationBarStyle { appDark }
        )
    }
}
