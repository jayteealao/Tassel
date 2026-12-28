package xyz.graphitenerd.tassel.screens

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.model.Unsent
import xyz.graphitenerd.tassel.screens.login.LoginPhase
import xyz.graphitenerd.tassel.screens.login.LoginUiState
import xyz.graphitenerd.tassel.service.AccountService
import xyz.graphitenerd.tassel.service.GoogleIdTokenResult
import xyz.graphitenerd.tassel.service.GoogleIdTokenSource

/**
 * The account for the whole activity: whether someone is signed in, the one sign-in path
 * (pick a Google account, then sign in to Firebase and load what the account has), and the one
 * sign-out path.
 */
@HiltViewModel
class AccountViewModel @Inject constructor(
    private val accounts: AccountService,
    private val tokens: GoogleIdTokenSource,
    private val bookmarks: IBookmarkRepository
) : ViewModel() {

    /** Follows Firebase's auth state, so a cold start while signed in reads true at once. */
    val signedIn: StateFlow<Boolean> =
        accounts.signedIn.stateIn(viewModelScope, SharingStarted.Eagerly, accounts.hasUser())

    private val _login = MutableStateFlow(LoginUiState())
    val login: StateFlow<LoginUiState> = _login.asStateFlow()

    private var signInJob: Job? = null

    /**
     * Shows the account picker over the Activity of [context] and signs in with the account the
     * person picks. A second call while one runs does nothing.
     */
    fun signIn(context: Context) {
        if (signInJob?.isActive == true) return
        _login.value = LoginUiState(LoginPhase.SigningIn)
        signInJob = viewModelScope.launch {
            val phase = when (val result = tokens.request(context)) {
                is GoogleIdTokenResult.Token -> signInToFirebase(result.idToken)
                GoogleIdTokenResult.Cancelled -> LoginPhase.Cancelled
                GoogleIdTokenResult.NoCredential -> LoginPhase.NoAccount
                GoogleIdTokenResult.Failed -> LoginPhase.Failed
            }
            _login.value = LoginUiState(phase)
        }
    }

    private suspend fun signInToFirebase(idToken: String): LoginPhase = try {
        var cancelled = false
        // Done only once the bookmarks are here.
        val loaded = bookmarks.loadFromCloud(
            mayLose = { unsent -> ask(unsent, otherAccount = true).also { cancelled = !it } }
        ) { accounts.signInWithGoogleIdToken(idToken) }
        when {
            loaded -> LoginPhase.Done
            cancelled -> LoginPhase.Ready
            else -> LoginPhase.Failed
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        LoginPhase.Failed
    }

    /**
     * Whether the person of a finished sign-in is still signed in. If that session has ended since,
     * the sign-in is over and the screen starts afresh. It asks the account itself, because
     * [signedIn] can lag behind.
     */
    fun stillSignedIn(): Boolean {
        if (accounts.hasUser()) return true
        _login.compareAndSet(LoginUiState(LoginPhase.Done), LoginUiState())
        return false
    }

    /** Back from the system's Add account screen: offer "Continue with Google" again. */
    fun onAccountAdded() {
        if (_login.value.phase == LoginPhase.NoAccount) _login.value = LoginUiState()
    }

    private val _signOutState = MutableStateFlow<SignOutUiState?>(null)

    /** What to show about a sign-out, or about removing another account's bookmarks; null: nothing. */
    val signOutState: StateFlow<SignOutUiState?> = _signOutState.asStateFlow()

    private var signOutJob: Job? = null
    private var answer: CompletableDeferred<Boolean>? = null

    /**
     * Sends what waits, empties the phone and signs out. It asks first when something would be
     * lost. A second call while one runs does nothing.
     */
    fun signOut() {
        if (signOutJob?.isActive == true) return
        _signOutState.value = SignOutUiState.Working
        signOutJob = viewModelScope.launch {
            try {
                if (!bookmarks.signOut { ask(it, otherAccount = false) }) {
                    _signOutState.value = null
                    return@launch
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The kind alone: the message can hold private text.
                Log.w("Tassel", "A sign-out failed: ${e.javaClass.simpleName}")
                _signOutState.value = SignOutUiState.Failed
                return@launch
            }
            _login.value = LoginUiState()
            _signOutState.value = SignOutUiState.Done
            // Forget the picked account, so the next sign-in shows the picker.
            tokens.clear()
        }
    }

    /** The answer to the question of [signOutState]: whether what was not sent may be lost. */
    fun answer(lose: Boolean) {
        answer?.complete(lose)
    }

    /** The person or the screen has taken note that the sign-out is done or failed. */
    fun signOutSeen() {
        _signOutState.value = null
    }

    /** Shows the question and waits for the answer; no, when the app's screen is gone meanwhile. */
    private suspend fun ask(unsent: Unsent, otherAccount: Boolean): Boolean {
        val asked = viewModelScope.async {
            val reply = CompletableDeferred<Boolean>().also { answer = it }
            _signOutState.value = SignOutUiState.Question(unsent, otherAccount)
            val lose = reply.await()
            _signOutState.value = if (lose && !otherAccount) SignOutUiState.Working else null
            lose
        }
        // The sync waits here, so this must end also when the scope of this ViewModel is over.
        asked.join()
        return !asked.isCancelled && asked.await()
    }
}
