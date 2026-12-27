package xyz.graphitenerd.tassel

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation3.runtime.NavKey
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import xyz.graphitenerd.tassel.model.Unsent
import xyz.graphitenerd.tassel.navigation.TasselRoute
import xyz.graphitenerd.tassel.navigation.showSignedOut
import xyz.graphitenerd.tassel.screens.AccountViewModel
import xyz.graphitenerd.tassel.screens.SignOutCopy
import xyz.graphitenerd.tassel.screens.SignOutDialog
import xyz.graphitenerd.tassel.screens.SignOutUiState
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** The question of a sign-out over the app, and where the app goes after it. */
@RunWith(AndroidJUnit4::class)
class SignOutDialogTest {

    @get:Rule
    val compose = createComposeRule()

    private val repo = FakeRepository().apply { unsent = Unsent(setOf(1, 2, 3)) }
    private val account = AccountViewModel(FakeAccountService(true), FakeTokenSource(), repo)
    private val stack = mutableStateListOf<NavKey>(TasselRoute.Recents, TasselRoute.Folders(4))

    private fun signOut() {
        compose.setContent {
            TasselTheme(darkTheme = false) {
                SignOutDialog(account, onSignedOut = stack::showSignedOut)
            }
        }
        compose.runOnIdle { account.signOut() }
        compose.waitForIdle()
    }

    @Test
    fun it_names_the_number_and_cancel_or_back_leaves_everything() {
        signOut()
        compose.onNodeWithText("3 bookmarks would be lost").assertIsDisplayed()
        compose.onNodeWithText(SignOutCopy.CANCEL).performClick()
        compose.waitForIdle()
        compose.onAllNodesWithText("3 bookmarks would be lost").assertCountEquals(0)

        compose.runOnIdle { account.signOut() }
        compose.onNodeWithText("3 bookmarks would be lost").assertIsDisplayed()
        pressBack()
        compose.waitForIdle()

        compose.onAllNodesWithText("3 bookmarks would be lost").assertCountEquals(0)
        assertEquals(0, repo.signOuts)
        assertEquals(listOf(TasselRoute.Recents, TasselRoute.Folders(4)), stack.toList())
    }

    @Test
    fun sign_out_anyway_ends_on_the_sign_in_screen_with_no_folder_below() {
        signOut()
        compose.onNodeWithText(SignOutCopy.ANYWAY).performClick()
        compose.waitForIdle()

        assertEquals(1, repo.signOuts)
        assertEquals(listOf(TasselRoute.Recents, TasselRoute.Login), stack.toList())
        assertEquals(null, account.signOutState.value)
    }

    @Test
    fun signed_out_from_settings_settings_stays() {
        stack += TasselRoute.Settings
        stack.showSignedOut()
        assertEquals(listOf(TasselRoute.Recents, TasselRoute.Settings), stack.toList())
    }

    @Test
    fun the_words_fit_what_waits() {
        fun title(unsent: Unsent) = SignOutCopy.title(SignOutUiState.Question(unsent))
        assertEquals("1 bookmark would be lost", title(Unsent(setOf(1))))
        val rest = SignOutUiState.Question(Unsent(folders = setOf(2), deletes = true))
        assertEquals("Not everything is in your account", SignOutCopy.title(rest))
        assertEquals(
            listOf(
                "New or moved folders didn’t reach the cloud and would be lost.",
                "Some deletes didn’t reach the cloud. They are kept until you sign in again.",
                "Cancel to stay signed in and keep everything as it is."
            ),
            SignOutCopy.body(rest)
        )
    }

    @Test
    fun what_only_an_older_version_marked_is_not_called_lost_for_certain() {
        fun question(unsent: Unsent) = SignOutUiState.Question(unsent, otherAccount = true)
        val old = question(Unsent(setOf(1, 2), unprovenBookmarks = setOf(1, 2)))
        assertEquals("2 bookmarks could be lost", SignOutCopy.title(old))
        assertEquals(
            "2 are from an older version of the app and may not be in the cloud.",
            SignOutCopy.body(old).first()
        )

        val mixed = question(
            Unsent(setOf(1, 2, 3), setOf(4, 5), false, setOf(1), unprovenFolders = setOf(4))
        )
        assertEquals("3 bookmarks could be lost", SignOutCopy.title(mixed))
        assertEquals(
            listOf(
                "2 are new or changed on this phone and didn’t reach the cloud.",
                "1 is from an older version of the app and may not be in the cloud.",
                "New or moved folders didn’t reach the cloud and would be lost.",
                "Older folders may not be in the cloud."
            ),
            SignOutCopy.body(mixed).dropLast(1)
        )

        val folders = question(Unsent(folders = setOf(4), unprovenFolders = setOf(4)))
        assertEquals("Folders could be lost", SignOutCopy.title(folders))
    }
}
