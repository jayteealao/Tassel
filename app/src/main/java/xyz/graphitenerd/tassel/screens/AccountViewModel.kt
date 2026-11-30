package xyz.graphitenerd.tassel.screens

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import xyz.graphitenerd.tassel.data.repository.IBookmarkRepository
import xyz.graphitenerd.tassel.data.repository.IFolderRepository
import xyz.graphitenerd.tassel.screens.login.LoginPhase
import xyz.graphitenerd.tassel.screens.login.LoginUiState
import xyz.graphitenerd.tassel.service.AccountService
import xyz.graphitenerd.tassel.service.GoogleIdTokenResult
import xyz.graphitenerd.tassel.service.GoogleIdTokenSource
import xyz.graphitenerd.tassel.service.StorageService

/**
 * The account for the whole activity: whether someone is signed in, and the one sign-in path
 * (pick a Google account, then sign in to Firebase and sync).
 */
@HiltViewModel
class AccountViewModel @Inject constructor(
    private val accounts: AccountService,
    private val tokens: GoogleIdTokenSource,
    private val storage: StorageService,
    private val bookmarks: IBookmarkRepository,
    private val folders: IFolderRepository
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
        val uid = accounts.signInWithGoogleIdToken(idToken)
        // Point the cloud store at this account before syncing, so a second account after a
        // sign-out reads its own bookmarks.
        storage.setUserId(uid)
        // Folders first: a bookmark refers to its folder, so it can only land once the folder has.
        folders.syncFoldersFromCloud(onComplete = { bookmarks.syncBookmarksFromCloud() })
        LoginPhase.Done
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        LoginPhase.Failed
    }

    /** Back from the system's Add account screen: offer "Continue with Google" again. */
    fun onAccountAdded() {
        if (_login.value.phase == LoginPhase.NoAccount) _login.value = LoginUiState()
    }

    fun signOut() {
        accounts.signOut()
        _login.value = LoginUiState()
        // Forget the picked account, so the next sign-in shows the picker.
        viewModelScope.launch { tokens.clear() }
    }
}
