package xyz.graphitenerd.tassel.screens.settings

import androidx.compose.runtime.State
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import xyz.graphitenerd.tassel.data.appstate.NavigationSettings
import xyz.graphitenerd.tassel.data.appstate.ThemeChoice
import xyz.graphitenerd.tassel.data.appstate.ThemeSettings
import xyz.graphitenerd.tassel.data.appstate.WideNavForm

/**
 * Settings: the theme the person chose, applied at once when they change it, and how wide windows
 * show the main navigation.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val themeSettings: ThemeSettings,
    private val navigationSettings: NavigationSettings
) : ViewModel() {

    val themeChoice: State<ThemeChoice> = themeSettings.choice

    val wideNavForm: State<WideNavForm> = navigationSettings.wideNavForm

    fun onThemeChosen(choice: ThemeChoice) {
        themeSettings.choose(choice)
    }

    fun onWideNavFormChosen(form: WideNavForm) {
        navigationSettings.choose(form)
    }
}

/** What the Settings screen shows. Data only: the actions reach the screen as callbacks. */
data class SettingsUiState(
    val themeChoice: ThemeChoice,
    val account: SettingsAccount,
    val version: String,
    val wideNavForm: WideNavForm = WideNavForm.BOTTOM_BAR
)

/** The account rows of Settings. */
sealed interface SettingsAccount {
    data class SignedIn(val label: String) : SettingsAccount
    data object SignedOut : SettingsAccount
}
