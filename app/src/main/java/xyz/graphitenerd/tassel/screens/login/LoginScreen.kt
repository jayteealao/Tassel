package xyz.graphitenerd.tassel.screens.login

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import xyz.graphitenerd.tassel.screens.AccountViewModel
import xyz.graphitenerd.tassel.ui.components.ButtonTone
import xyz.graphitenerd.tassel.ui.components.Notice
import xyz.graphitenerd.tassel.ui.components.NoticeTone
import xyz.graphitenerd.tassel.ui.components.TasselButton
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/** The one way in: continue with a Google account. [onSignedIn] runs once the sign-in is done. */
@Composable
fun LoginScreen(
    account: AccountViewModel,
    onSignedIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by account.login.collectAsStateWithLifecycle()
    // The Activity: Credential Manager shows its account picker over it.
    val context = LocalContext.current
    val signedIn by rememberUpdatedState(onSignedIn)
    LaunchedEffect(state.phase) {
        if (state.phase == LoginPhase.Done && account.stillSignedIn()) signedIn()
    }
    val addAccount = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { account.onAccountAdded() }

    LoginContent(
        state = state,
        onContinue = { account.signIn(context) },
        onAddAccount = {
            val intent = Intent(AndroidSettings.ACTION_ADD_ACCOUNT)
                .putExtra(AndroidSettings.EXTRA_ACCOUNT_TYPES, arrayOf(GOOGLE_ACCOUNT_TYPE))
            try {
                addAccount.launch(intent)
            } catch (_: ActivityNotFoundException) {
                account.onAccountAdded()
            }
        },
        modifier = modifier
    )
}

/**
 * The sign-in screen for a given [state]: the mark, the name, one button and the line that says
 * what is kept in the account. A closed picker or a failure shows a notice above it.
 */
@Composable
fun LoginContent(
    state: LoginUiState,
    onContinue: () -> Unit,
    onAddAccount: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = tasselColors()
    val phase = state.phase
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(colors.ground)
            .semantics { paneTitle = LoginCopy.PANE }
    ) {
        // Centred in the window, and scrollable when large text makes it taller than the window.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight),
            verticalArrangement = Arrangement.Center
        ) {
            val notice = when (phase) {
                LoginPhase.Cancelled -> LoginCopy.PICKER_CLOSED
                LoginPhase.Failed -> LoginCopy.FAILED
                else -> null
            }
            if (notice != null) {
                Notice(title = LoginCopy.NOT_FINISHED, body = notice, tone = NoticeTone.Error)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = DesignTokens.Space.space5,
                        vertical = DesignTokens.Space.space6
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space3)
            ) {
                Icon(
                    imageVector = Icons.Outlined.BookmarkAdd,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(DesignTokens.Size.sizeIcon)
                )
                Text(
                    text = LoginCopy.TITLE,
                    color = colors.text,
                    fontSize = DesignTokens.Type.textLg,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = when (phase) {
                        LoginPhase.NoAccount -> LoginCopy.NO_ACCOUNT_BODY
                        LoginPhase.Cancelled, LoginPhase.Failed -> LoginCopy.RETRY_BODY
                        else -> LoginCopy.BODY
                    },
                    color = colors.textSecondary,
                    fontSize = DesignTokens.Type.textSm,
                    textAlign = TextAlign.Center
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space2)
                ) {
                    TasselButton(
                        text = when (phase) {
                            LoginPhase.SigningIn -> LoginCopy.SIGNING_IN
                            LoginPhase.NoAccount -> LoginCopy.ADD_ACCOUNT
                            LoginPhase.Cancelled, LoginPhase.Failed -> LoginCopy.TRY_AGAIN
                            else -> LoginCopy.CONTINUE
                        },
                        onClick = if (phase == LoginPhase.NoAccount) onAddAccount else onContinue,
                        modifier = Modifier.fillMaxWidth(),
                        tone = ButtonTone.Filled,
                        enabled = phase != LoginPhase.SigningIn
                    )
                    Text(
                        text = LoginCopy.CONSENT,
                        color = colors.textSecondary,
                        fontSize = DesignTokens.Type.textSm,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

/** The account type of Google accounts, for the system's Add account screen. */
private const val GOOGLE_ACCOUNT_TYPE = "com.google"
