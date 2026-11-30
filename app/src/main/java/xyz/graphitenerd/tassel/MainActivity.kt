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
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation3.runtime.rememberNavBackStack
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.data.appstate.ThemeSettings
import xyz.graphitenerd.tassel.navigation.TasselNavDisplay
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.navigation.tasselSavedStateConfiguration
import xyz.graphitenerd.tassel.screens.AuthViewModel
import xyz.graphitenerd.tassel.ui.BottomNavButton
import xyz.graphitenerd.tassel.ui.NavDrawerContent
import xyz.graphitenerd.tassel.ui.ToggleButtonState
import xyz.graphitenerd.tassel.ui.components.tasselColors
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.TasselTheme
import xyz.graphitenerd.tassel.ui.theme.resolveDarkTheme
import xyz.graphitenerd.tassel.ui.theme.tasselNavigationBarStyle
import xyz.graphitenerd.tassel.ui.theme.tasselStatusBarStyle

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var themeSettings: ThemeSettings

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
                val authViewModel = hiltViewModel<AuthViewModel>()
                val user by authViewModel.user.collectAsState()
                // The account flow starts empty after a cold start, so also ask the account
                // service; Sign out clears it at once.
                var signedIn by remember { mutableStateOf(authViewModel.hasUser()) }
                LaunchedEffect(user) { signedIn = user != null || authViewModel.hasUser() }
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
                                    authViewModel.signOut()
                                    signedIn = false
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
                    // draw their scrims over it.
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.ground)
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                    ) {
                        TasselNavDisplay(
                            backStack = backStack,
                            modifier = Modifier.weight(1f),
                            onOpenDrawer = {
                                scope.launch { drawerState.open() }
                            }
                        )

                        val top = backStack.lastOrNull()
                        val showBottomNav = top is TasselRoute.Recents || top is TasselRoute.Folders

                        AnimatedVisibility(visible = showBottomNav) {
                            BottomNavButton(
                                current = if (top is TasselRoute.Folders) {
                                    ToggleButtonState.FOLDERS
                                } else {
                                    ToggleButtonState.RECENTS
                                },
                                // Recents is the root of the stack.
                                onRecents = {
                                    while (backStack.size > 1) backStack.removeLastOrNull()
                                },
                                // Back to the first folder level when one is open, else open Home.
                                onFolders = {
                                    val first = backStack.indexOfFirst {
                                        it is TasselRoute.Folders
                                    }
                                    if (first < 0) {
                                        backStack.add(TasselRoute.Folders())
                                    } else {
                                        while (backStack.size > first + 1) {
                                            backStack.removeLastOrNull()
                                        }
                                    }
                                }
                            )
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
