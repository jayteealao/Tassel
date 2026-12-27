package xyz.graphitenerd.tassel

import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.model.Unsent
import xyz.graphitenerd.tassel.screens.AccountViewModel
import xyz.graphitenerd.tassel.screens.SignOutUiState
import xyz.graphitenerd.tassel.screens.login.LoginPhase
import xyz.graphitenerd.tassel.service.GoogleIdTokenResult
import xyz.graphitenerd.tassel.service.GoogleIdTokenSource

/** A token source that answers from a queue, or waits on [pending] when it is set. */
class FakeTokenSource : GoogleIdTokenSource {
    val results = ArrayDeque<GoogleIdTokenResult>()
    var pending: CompletableDeferred<GoogleIdTokenResult>? = null
    var requests = 0
        private set
    var clears = 0
        private set

    override suspend fun request(context: Context): GoogleIdTokenResult {
        requests++
        return pending?.await() ?: results.removeFirst()
    }

    override suspend fun clear() {
        clears++
    }
}

/**
 * The one sign-in path: a picked account signs in to Firebase (CloudSyncTest has what follows);
 * a closed picker, no account or a failure leave the person on the screen with a reason.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.S])
class AccountViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val accounts = FakeAccountService()
    private val tokens = FakeTokenSource()
    private val repo = FakeRepository()

    private fun model(service: FakeAccountService = accounts) =
        AccountViewModel(service, tokens, repo)

    @Test
    fun aPickedAccountSignsInToFirebase() {
        tokens.results += GoogleIdTokenResult.Token("t")
        val vm = model()

        vm.signIn(context)

        assertEquals(listOf("t"), accounts.tokens)
        assertEquals(LoginPhase.Done, vm.login.value.phase)
        assertTrue(vm.signedIn.value)
    }

    @Test
    fun aClosedPickerStaysOnTheScreenSignedOut() {
        tokens.results += GoogleIdTokenResult.Cancelled
        val vm = model()

        vm.signIn(context)

        assertEquals(LoginPhase.Cancelled, vm.login.value.phase)
        assertTrue(accounts.tokens.isEmpty())
        assertFalse(vm.signedIn.value)
    }

    @Test
    fun noAccountAsksToAddOneThenOffersContinueAgain() {
        tokens.results += GoogleIdTokenResult.NoCredential
        val vm = model()

        vm.signIn(context)
        assertEquals(LoginPhase.NoAccount, vm.login.value.phase)

        vm.onAccountAdded()
        assertEquals(LoginPhase.Ready, vm.login.value.phase)
    }

    @Test
    fun aFailedPickerOrFirebaseSignInFailsWithoutSigningIn() {
        tokens.results += GoogleIdTokenResult.Failed
        val vm = model()

        vm.signIn(context)
        assertEquals(LoginPhase.Failed, vm.login.value.phase)

        accounts.failWith = IllegalStateException("network")
        tokens.results += GoogleIdTokenResult.Token("t")
        vm.signIn(context)

        assertEquals(LoginPhase.Failed, vm.login.value.phase)
        assertFalse(vm.signedIn.value)
    }

    @Test
    fun oneRequestRunsAtATime() {
        val answer = CompletableDeferred<GoogleIdTokenResult>()
        tokens.pending = answer
        val vm = model()

        vm.signIn(context)
        assertEquals(LoginPhase.SigningIn, vm.login.value.phase)
        vm.signIn(context)
        assertEquals(1, tokens.requests)

        answer.complete(GoogleIdTokenResult.Cancelled)
        assertEquals(LoginPhase.Cancelled, vm.login.value.phase)
    }

    @Test
    fun signOutForgetsThePickedAccount() {
        tokens.results += GoogleIdTokenResult.Token("t")
        val vm = model()
        vm.signIn(context)

        vm.signOut()

        assertEquals(LoginPhase.Ready, vm.login.value.phase)
        assertEquals(SignOutUiState.Done, vm.signOutState.value)
        assertEquals(1, repo.signOuts)
        assertEquals(1, tokens.clears)
    }

    @Test
    fun aSignOutAsksOnceAndASecondTapDoesNothing() {
        repo.unsent = Unsent(setOf(1, 2))
        val vm = model()

        vm.signOut()
        vm.signOut()
        assertEquals(SignOutUiState.Question(repo.unsent!!), vm.signOutState.value)
        assertEquals(0, repo.signOuts)

        vm.answer(lose = false)
        assertEquals(null, vm.signOutState.value)
        assertEquals(0, repo.signOuts)

        vm.signOut()
        vm.answer(lose = true)
        assertEquals(SignOutUiState.Done, vm.signOutState.value)
        assertEquals(1, repo.signOuts)
    }

    @Test
    fun aSignOutThatFailsSaysSo() {
        repo.signOutFailure = IllegalStateException("disk")
        val vm = model()

        vm.signOut()

        assertEquals(SignOutUiState.Failed, vm.signOutState.value)
        assertEquals(0, tokens.clears)
    }

    @Test
    fun aColdStartWhileSignedInReadsSignedIn() {
        val vm = model(FakeAccountService(startSignedIn = true))

        assertTrue(vm.signedIn.value)
    }
}
