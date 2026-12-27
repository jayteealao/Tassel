package xyz.graphitenerd.tassel

import kotlinx.coroutines.flow.MutableStateFlow
import xyz.graphitenerd.tassel.service.AccountService

/** An account service with no Firebase: it records each token and signs in as [uid]. */
class FakeAccountService(startSignedIn: Boolean = false) : AccountService {
    override val signedIn = MutableStateFlow(startSignedIn)

    /** The ID tokens that reached Firebase sign-in, in order. */
    val tokens = mutableListOf<String>()

    /** When set, Firebase sign-in throws it. */
    var failWith: Exception? = null

    /** The account that signs in. */
    var uid = "uid-1"

    var signOuts = 0
        private set

    override suspend fun signInWithGoogleIdToken(idToken: String): String {
        tokens += idToken
        failWith?.let { throw it }
        signedIn.value = true
        return uid
    }

    override fun hasUser(): Boolean = signedIn.value

    override fun getUserId(): String = if (signedIn.value) uid else ""

    /** When set, the app is closed before the session has ended: it throws, and nothing changes. */
    var signOutFailure: Exception? = null

    override fun signOut() {
        signOutFailure?.let { throw it }
        signOuts++
        signedIn.value = false
    }
}
