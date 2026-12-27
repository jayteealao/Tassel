package xyz.graphitenerd.tassel.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import xyz.graphitenerd.tassel.model.Unsent
import xyz.graphitenerd.tassel.ui.components.ButtonTone
import xyz.graphitenerd.tassel.ui.components.TasselButton
import xyz.graphitenerd.tassel.ui.theme.DesignTokens
import xyz.graphitenerd.tassel.ui.theme.TasselTheme
import xyz.graphitenerd.tassel.ui.theme.tasselColors

/**
 * What a sign-out of [account] shows over any screen: that it works, and what would be lost.
 * [onSignedOut] runs once it is done. It also asks before the bookmarks of another account go.
 */
@Composable
fun SignOutDialog(account: AccountViewModel, onSignedOut: () -> Unit) {
    val state by account.signOutState.collectAsStateWithLifecycle()
    val signedOut by rememberUpdatedState(onSignedOut)
    LaunchedEffect(state) {
        if (state == SignOutUiState.Done) {
            signedOut()
            account.signOutSeen()
        }
    }
    val shown = state?.takeUnless { it == SignOutUiState.Done } ?: return
    // Back and a tap beside the dialog cancel the question; the work itself cannot be left.
    val leave = {
        when (shown) {
            is SignOutUiState.Question -> account.answer(lose = false)
            SignOutUiState.Failed -> account.signOutSeen()
            else -> Unit
        }
    }
    Dialog(onDismissRequest = leave, properties = DialogProperties()) {
        SignOutCard(shown, onLose = { account.answer(lose = true) }, onLeave = leave)
    }
}

/** The card of the dialog for a given [state]. Without a button while the sign-out works. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SignOutCard(
    state: SignOutUiState,
    onLose: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = tasselColors()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceRaised, RoundedCornerShape(DesignTokens.Radius.radiusLg))
            .verticalScroll(rememberScrollState())
            .padding(DesignTokens.Space.space5),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space3)
    ) {
        Text(
            text = SignOutCopy.title(state),
            color = colors.text,
            fontSize = DesignTokens.Type.textLg,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            }
        )
        SignOutCopy.body(state).forEach {
            Text(text = it, color = colors.textSecondary, fontSize = DesignTokens.Type.textMd)
        }
        if (state == SignOutUiState.Working) return@Column
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = DesignTokens.Space.space2),
            horizontalArrangement = Arrangement.spacedBy(
                DesignTokens.Space.space2,
                Alignment.End
            ),
            verticalArrangement = Arrangement.spacedBy(DesignTokens.Space.space2)
        ) {
            if (state is SignOutUiState.Question) {
                TasselButton(SignOutCopy.CANCEL, onLeave, tone = ButtonTone.Text)
                TasselButton(SignOutCopy.lose(state), onLose)
            } else {
                TasselButton(SignOutCopy.CLOSE, onLeave)
            }
        }
    }
}

/** The words of a sign-out: its row in Settings and the drawer, and its dialog. */
object SignOutCopy {
    const val ROW = "Removes your bookmarks from this phone. They stay in your account."
    const val CANCEL = "Cancel"
    const val CLOSE = "Close"
    const val ANYWAY = "Sign out anyway"
    const val REMOVE = "Remove and sign in"
    const val WORKING = "Signing out…"

    fun title(state: SignOutUiState): String = when (state) {
        is SignOutUiState.Question -> title(state.unsent)

        SignOutUiState.Failed -> "Couldn’t sign out"

        else -> WORKING
    }

    /** Says "could" as soon as the cloud may have some of it. */
    private fun title(unsent: Unsent): String {
        val lost = if (unsent.unprovenBookmarks.isEmpty()) "would be lost" else "could be lost"
        val onlyOldFolders = unsent.folders.isNotEmpty() && !unsent.deletes &&
            unsent.unprovenFolders.containsAll(unsent.folders)
        return when (val count = unsent.bookmarks.size) {
            0 -> if (onlyOldFolders) "Folders could be lost" else "Not everything is in your account"
            1 -> "1 bookmark $lost"
            else -> "$count bookmarks $lost"
        }
    }

    fun body(state: SignOutUiState): List<String> = when (state) {
        is SignOutUiState.Question -> question(state)
        SignOutUiState.Failed -> listOf("Something went wrong on this phone. Try again.")
        else -> listOf("Sending your latest changes to your account.")
    }

    private fun question(state: SignOutUiState.Question): List<String> = buildList {
        val unsent = state.unsent
        val old = unsent.unprovenBookmarks.size
        val new = unsent.bookmarks.size - old
        if (new > 0) {
            val which = when {
                old > 0 -> "$new"
                new == 1 -> "It"
                else -> "They"
            }
            val verb = if (new == 1) "is" else "are"
            add("$which $verb new or changed on this phone and didn’t reach the cloud.")
        }
        if (old > 0) {
            val verb = if (old == 1) "is" else "are"
            add("$old $verb from an older version of the app and may not be in the cloud.")
        }
        if (!unsent.unprovenFolders.containsAll(unsent.folders)) {
            add("New or moved folders didn’t reach the cloud and would be lost.")
        }
        if (unsent.unprovenFolders.isNotEmpty()) {
            add("Older folders may not be in the cloud.")
        }
        if (unsent.deletes) {
            add("Some deletes didn’t reach the cloud. They are kept until you sign in again.")
        }
        add(
            if (state.otherAccount) {
                "This phone still holds the bookmarks of another account. Cancel to keep them, " +
                    "then sign in with that account to send them."
            } else {
                "Cancel to stay signed in and keep everything as it is."
            }
        )
    }

    fun lose(state: SignOutUiState.Question): String = if (state.otherAccount) REMOVE else ANYWAY
}

@Preview
@Composable
private fun SignOutQuestionPreview() = TasselTheme(darkTheme = false) {
    SignOutCard(SignOutUiState.Question(Unsent(setOf(1, 2, 3))), {}, {})
}

@Preview
@Composable
private fun SignOutQuestionDarkPreview() = TasselTheme(darkTheme = true) {
    SignOutCard(SignOutUiState.Question(Unsent(setOf(1), setOf(2), deletes = true)), {}, {})
}

@Preview(fontScale = 2f)
@Composable
private fun OtherAccountLargeTextPreview() = TasselTheme(darkTheme = false) {
    SignOutCard(SignOutUiState.Question(Unsent(setOf(1, 2)), otherAccount = true), {}, {})
}

@Preview
@Composable
private fun OtherAccountAfterUpdatePreview() = TasselTheme(darkTheme = false) {
    val unsent = Unsent(setOf(1, 2, 3), setOf(4), false, setOf(1, 2), setOf(4))
    SignOutCard(SignOutUiState.Question(unsent, otherAccount = true), {}, {})
}

@Preview
@Composable
private fun SigningOutPreview() = TasselTheme(darkTheme = false) {
    SignOutCard(SignOutUiState.Working, {}, {})
}
