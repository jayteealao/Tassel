package xyz.graphitenerd.tassel.screens.settings

import androidx.compose.runtime.State
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import xyz.graphitenerd.tassel.data.appstate.ThemeChoice
import xyz.graphitenerd.tassel.data.appstate.ThemeSettings

/** Settings → Appearance: the theme the person chose, applied at once when they change it. */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val themeSettings: ThemeSettings
) : ViewModel() {

    val themeChoice: State<ThemeChoice> = themeSettings.choice

    fun onThemeChosen(choice: ThemeChoice) {
        themeSettings.choose(choice)
    }
}

/** What the Settings screen shows. Data only: the actions reach the screen as callbacks. */
data class SettingsUiState(
    val themeChoice: ThemeChoice,
    val account: SettingsAccount,
    val version: String
)

/** The account rows of Settings. */
sealed interface SettingsAccount {
    data class SignedIn(val label: String) : SettingsAccount
    data object SignedOut : SettingsAccount
}
