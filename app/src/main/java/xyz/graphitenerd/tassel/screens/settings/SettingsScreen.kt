package xyz.graphitenerd.tassel.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import xyz.graphitenerd.tassel.data.appstate.ThemeChoice
import xyz.graphitenerd.tassel.screens.AuthViewModel
import xyz.graphitenerd.tassel.ui.NestedTopBar
import xyz.graphitenerd.tassel.ui.components.TasselListItem
import xyz.graphitenerd.tassel.ui.components.TasselSegmented
import xyz.graphitenerd.tassel.ui.components.tasselColors
import xyz.graphitenerd.tassel.ui.theme.DesignTokens

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    authViewModel: AuthViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    onSignInClick: () -> Unit = {},
    onBackClick: () -> Unit = {}
) {
    val user by authViewModel.user.collectAsState()
    val userDetails by authViewModel.userDetails.collectAsState()
    val context = LocalContext.current
    val version = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    val signedIn = user
    val state = SettingsUiState(
        themeChoice = settingsViewModel.themeChoice.value,
        account = if (signedIn != null) {
            SettingsAccount.SignedIn(
                userDetails?.displayName ?: signedIn.email ?: "Signed in with Google"
            )
        } else {
            SettingsAccount.SignedOut
        },
        version = version
    )
    SettingsContent(
        state = state,
        onThemeChosen = settingsViewModel::onThemeChosen,
        onSignIn = onSignInClick,
        onSignOut = authViewModel::signOut,
        onBack = onBackClick,
        modifier = modifier
    )
}

/** The Settings screen for a given [state]: Appearance, the account and About. */
@Composable
fun SettingsContent(
    state: SettingsUiState,
    onThemeChosen: (ThemeChoice) -> Unit,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = tasselColors()
    Column(modifier.fillMaxSize().background(colors.ground)) {
        NestedTopBar(title = "Settings", onBack = onBack)
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SectionLabel("Appearance")
            TasselSegmented(
                options = ThemeChoice.entries,
                selected = state.themeChoice,
                label = ::themeLabel,
                onSelect = onThemeChosen,
                contentDescription = "Appearance",
                modifier = Modifier.padding(horizontal = DesignTokens.Space.gutter)
            )
            SectionLabel("Account")
            when (state.account) {
                is SettingsAccount.SignedIn -> {
                    TasselListItem(
                        headline = "Signed in with Google",
                        supporting = "Bookmarks sync through your Google account",
                        leadingIcon = Icons.Outlined.Settings
                    )
                    TasselListItem(
                        headline = "Sign out",
                        supporting = "Bookmarks stay on this phone until you sign in again",
                        leadingIcon = Icons.AutoMirrored.Outlined.Logout,
                        onClick = onSignOut
                    )
                }

                SettingsAccount.SignedOut -> TasselListItem(
                    headline = "Sign in to sync",
                    supporting = "Your bookmarks are only on this phone",
                    leadingIcon = Icons.AutoMirrored.Outlined.Login,
                    onClick = onSignIn
                )
            }
            SectionLabel("About")
            TasselListItem(
                headline = "Tassel",
                supporting = "Version ${state.version}",
                leadingIcon = Icons.Outlined.BookmarkAdd
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = tasselColors().text,
        fontSize = DesignTokens.Type.textMd,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .padding(
                start = DesignTokens.Space.gutter,
                end = DesignTokens.Space.gutter,
                top = DesignTokens.Space.space5,
                bottom = DesignTokens.Space.space2
            )
            .semantics { heading() }
    )
}

private fun themeLabel(choice: ThemeChoice): String = when (choice) {
    ThemeChoice.SYSTEM -> "System"
    ThemeChoice.LIGHT -> "Light"
    ThemeChoice.DARK -> "Dark"
}
