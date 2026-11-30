package xyz.graphitenerd.tassel.service

import kotlinx.coroutines.flow.Flow

interface AccountService {
    /** Whether someone is signed in; it emits the current answer first, then each change. */
    val signedIn: Flow<Boolean>

    /** Signs in to Firebase with a Google ID token and returns the user id. */
    suspend fun signInWithGoogleIdToken(idToken: String): String

    fun hasUser(): Boolean
    fun isAnonymousUser(): Boolean
    fun getUserId(): String
    fun getUserDetails(): UserDetails
    fun authenticate(email: String, password: String, onResult: (Throwable?) -> Unit)
    fun createAccount(email: String, password: String, onResult: (Throwable?) -> Unit)
    fun sendRecoveryEmail(email: String, onResult: (Throwable?) -> Unit)
    fun createAnonymousAccount(onResult: (Throwable?) -> Unit)
    fun linkAccount(email: String, password: String, onResult: (Throwable?) -> Unit)
    fun deleteAccount(onResult: (Throwable?) -> Unit)
    fun signOut()
}

data class UserDetails(
    val userId: String,
    val email: String,
    val displayName: String,
    val photoUrl: String?,
)