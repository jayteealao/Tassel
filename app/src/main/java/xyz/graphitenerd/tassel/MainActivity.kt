package xyz.graphitenerd.tassel

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.rememberNavBackStack
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import xyz.graphitenerd.tassel.data.appstate.NavigationSettings
import xyz.graphitenerd.tassel.data.appstate.ThemeSettings
import xyz.graphitenerd.tassel.navigation.TasselApp
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.navigation.showSignedOut
import xyz.graphitenerd.tassel.navigation.tasselSavedStateConfiguration
import xyz.graphitenerd.tassel.screens.AccountViewModel
import xyz.graphitenerd.tassel.screens.SignOutDialog
import xyz.graphitenerd.tassel.ui.theme.TasselTheme
import xyz.graphitenerd.tassel.ui.theme.resolveDarkTheme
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

            // The bar icons follow the app's theme, which the person may set apart from the system.
            LaunchedEffect(dark) {
                appDark = dark
                drawEdgeToEdge()
            }
            TasselTheme(darkTheme = dark) {
                // The same activity-wide account the screens read; it follows the auth state.
                val account = hiltViewModel<AccountViewModel>()
                val signedIn by account.signedIn.collectAsStateWithLifecycle()
                TasselApp(
                    backStack = backStack,
                    form = navigationSettings.wideNavForm.value,
                    signedIn = signedIn,
                    onSignOut = account::signOut
                )
                SignOutDialog(account, onSignedOut = backStack::showSignedOut)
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
