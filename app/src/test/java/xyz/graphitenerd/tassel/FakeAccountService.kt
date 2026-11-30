package xyz.graphitenerd.tassel

import kotlinx.coroutines.flow.MutableStateFlow
import xyz.graphitenerd.tassel.service.AccountService

/** An account service with no Firebase: it records each token and signs in as "uid-1". */
class FakeAccountService(startSignedIn: Boolean = false) : AccountService {
    override val signedIn = MutableStateFlow(startSignedIn)

    /** The ID tokens that reached Firebase sign-in, in order. */
    val tokens = mutableListOf<String>()

    /** When set, Firebase sign-in throws it. */
    var failWith: Exception? = null

    var signOuts = 0
        private set

    override suspend fun signInWithGoogleIdToken(idToken: String): String {
        tokens += idToken
        failWith?.let { throw it }
        signedIn.value = true
        return "uid-1"
    }

    override fun hasUser(): Boolean = signedIn.value

    override fun getUserId(): String = if (signedIn.value) "uid-1" else ""

    override fun signOut() {
        signOuts++
        signedIn.value = false
    }

    override fun isAnonymousUser(): Boolean = false

    override fun getUserDetails() = throw UnsupportedOperationException()

    override fun authenticate(email: String, password: String, onResult: (Throwable?) -> Unit) =
        throw UnsupportedOperationException()

    override fun createAccount(email: String, password: String, onResult: (Throwable?) -> Unit) =
        throw UnsupportedOperationException()

    override fun sendRecoveryEmail(email: String, onResult: (Throwable?) -> Unit) =
        throw UnsupportedOperationException()

    override fun createAnonymousAccount(onResult: (Throwable?) -> Unit) =
        throw UnsupportedOperationException()

    override fun linkAccount(email: String, password: String, onResult: (Throwable?) -> Unit) =
        throw UnsupportedOperationException()

    override fun deleteAccount(onResult: (Throwable?) -> Unit) =
        throw UnsupportedOperationException()
}
