package xyz.graphitenerd.tassel.service

import kotlinx.coroutines.flow.Flow

interface AccountService {
    /** Whether someone is signed in; it emits the current answer first, then each change. */
    val signedIn: Flow<Boolean>

    /** Signs in to Firebase with a Google ID token and returns the user id. */
    suspend fun signInWithGoogleIdToken(idToken: String): String

    fun hasUser(): Boolean
    fun getUserId(): String
    fun signOut()
}
