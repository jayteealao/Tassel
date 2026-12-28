package xyz.graphitenerd.tassel

import android.content.Context
import android.os.Build
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.screens.AccountViewModel
import xyz.graphitenerd.tassel.screens.login.LoginContent
import xyz.graphitenerd.tassel.screens.login.LoginCopy
import xyz.graphitenerd.tassel.screens.login.LoginPhase
import xyz.graphitenerd.tassel.screens.login.LoginScreen
import xyz.graphitenerd.tassel.screens.login.LoginUiState
import xyz.graphitenerd.tassel.service.AccountService
import xyz.graphitenerd.tassel.service.GoogleIdTokenResult
import xyz.graphitenerd.tassel.ui.theme.TasselTheme

/** The sign-in screen: one button, an honest consent line, and a reason when sign-in stops. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.S])
class LoginScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private var continues = 0
    private var addAccounts = 0

    private fun show(phase: LoginPhase, fontScale: Float = 1f) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                TasselTheme(darkTheme = false) {
                    LoginContent(
                        state = LoginUiState(phase),
                        onContinue = { continues++ },
                        onAddAccount = { addAccounts++ }
                    )
                }
            }
        }
    }

    private val buttons = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    @Test
    fun readyOffersOneButtonAndSaysWhatIsSynced() {
        show(LoginPhase.Ready)

        compose.onNode(isHeading()).assertTextEquals(LoginCopy.TITLE)
        compose.onNodeWithText(LoginCopy.BODY).assertIsDisplayed()
        compose.onAllNodes(buttons).assertCountEquals(1)
        compose.onNodeWithText("bookmarks and folders", substring = true).assertIsDisplayed()

        compose.onNodeWithText(LoginCopy.CONTINUE).performClick()
        assertEquals(1, continues)
    }

    @Test
    fun signingInDisablesTheButton() {
        show(LoginPhase.SigningIn)

        compose.onNodeWithText(LoginCopy.SIGNING_IN).assertIsNotEnabled().performClick()
        assertEquals(0, continues)
    }

    @Test
    fun noAccountOffersToAddOne() {
        show(LoginPhase.NoAccount)

        compose.onNodeWithText(LoginCopy.NO_ACCOUNT_BODY).assertIsDisplayed()
        compose.onNodeWithText(LoginCopy.ADD_ACCOUNT).performClick()
        assertEquals(1, addAccounts)
        assertEquals(0, continues)
    }

    @Test
    fun aClosedPickerSaysSoAndOffersTryAgain() {
        show(LoginPhase.Cancelled)

        compose.onNodeWithText(LoginCopy.NOT_FINISHED).assertIsDisplayed()
        compose.onNodeWithText(LoginCopy.PICKER_CLOSED).assertIsDisplayed()
        compose.onNodeWithText(LoginCopy.RETRY_BODY).assertIsDisplayed()
        compose.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive)
        ).assertExists()

        compose.onNodeWithText(LoginCopy.TRY_AGAIN).performClick()
        assertEquals(1, continues)
    }

    @Test
    fun aFailureNamesTheProblem() {
        show(LoginPhase.Failed)

        compose.onNodeWithText(LoginCopy.FAILED).assertIsDisplayed()
        compose.onNodeWithText(LoginCopy.TRY_AGAIN).assertIsDisplayed()
    }

    @Test
    fun theButtonIsATouchTargetAndTheConsentLineHoldsAtLargeText() {
        show(LoginPhase.Ready, fontScale = 2f)

        val button = compose.onNode(buttons).getUnclippedBoundsInRoot()
        assertTrue("button ${button.height}", button.height >= 48.dp)
        compose.onNodeWithText(LoginCopy.CONSENT).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aFinishedSignInLeavesTheScreenOnce() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val tokens = FakeTokenSource().apply { results += GoogleIdTokenResult.Token("t") }
        val vm = AccountViewModel(
            FakeAccountService(),
            tokens,
            FakeRepository()
        )
        var signedIn = 0
        compose.setContent {
            TasselTheme(darkTheme = false) {
                LoginScreen(account = vm, onSignedIn = { signedIn++ })
            }
        }

        compose.runOnIdle { vm.signIn(context) }
        compose.waitForIdle()

        assertEquals(LoginPhase.Done, vm.login.value.phase)
        assertEquals(1, signedIn)
    }

    /** Whether the sign-in screen is open; a finished sign-in closes it and counts in [returns]. */
    private var open by mutableStateOf(true)
    private var returns = 0

    private fun showWhileOpen(account: AccountViewModel): StateRestorationTester {
        val screen = StateRestorationTester(compose)
        screen.setContent {
            TasselTheme(darkTheme = false) {
                if (open) {
                    LoginScreen(
                        account = account,
                        onSignedIn = {
                            returns++
                            open = false
                        }
                    )
                }
            }
        }
        return screen
    }

    @Test
    fun afterASessionThatEndedByItselfThePersonCanSignInAgain() {
        val accounts = FakeAccountService()
        val tokens = FakeTokenSource().apply {
            repeat(2) { results += GoogleIdTokenResult.Token("t") }
        }
        showWhileOpen(AccountViewModel(accounts, tokens, FakeRepository()))
        compose.onNodeWithText(LoginCopy.CONTINUE).performClick()
        compose.waitForIdle()
        assertEquals("the first sign-in leads back", 1, returns)

        // Firebase reports no user, and nobody has signed out in the app.
        compose.runOnIdle { accounts.signedIn.value = false }
        compose.runOnIdle { open = true }

        compose.onNodeWithText(LoginCopy.CONTINUE).assertIsDisplayed()
        assertEquals("the screen stays open", 1, returns)

        compose.onNodeWithText(LoginCopy.CONTINUE).performClick()
        compose.waitForIdle()
        assertEquals(2, accounts.tokens.size)
        assertEquals("the second sign-in leads back once", 2, returns)
    }

    @Test
    fun aSignInLeadsBackOnceWhenThePhoneTurnsAndTheAuthStateComesLate() {
        val firebase = FakeAccountService()
        val reported = MutableStateFlow(false)
        val accounts = object : AccountService by firebase {
            override val signedIn = reported
        }
        val picked = CompletableDeferred<GoogleIdTokenResult>()
        val tokens = FakeTokenSource().apply { pending = picked }
        val account = AccountViewModel(accounts, tokens, FakeRepository())
        val screen = showWhileOpen(account)
        compose.onNodeWithText(LoginCopy.CONTINUE).performClick()

        screen.emulateSavedInstanceStateRestore()
        compose.onNodeWithText(LoginCopy.SIGNING_IN).assertIsNotEnabled()
        assertEquals(0, returns)

        compose.runOnIdle { picked.complete(GoogleIdTokenResult.Token("t")) }
        compose.waitForIdle()
        assertEquals("not reported yet", false, account.signedIn.value)
        assertEquals(1, returns)

        compose.runOnIdle { reported.value = true }
        compose.waitForIdle()
        assertEquals(true, account.signedIn.value)
        assertEquals(1, returns)
    }
}
