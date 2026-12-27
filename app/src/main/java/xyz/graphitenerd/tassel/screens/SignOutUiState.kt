package xyz.graphitenerd.tassel.screens

import xyz.graphitenerd.tassel.model.Unsent

/** Where a sign-out stands, or a sign-in that has to remove the bookmarks of another account. */
sealed interface SignOutUiState {
    /** What waits is being sent, then the phone is emptied. */
    data object Working : SignOutUiState

    /**
     * Something could not be sent, and nothing is removed before the answer. With [otherAccount] it
     * belongs to an account that was signed in before the one that signs in now.
     */
    data class Question(val unsent: Unsent, val otherAccount: Boolean = false) : SignOutUiState

    /** It broke off; the person can try again. */
    data object Failed : SignOutUiState

    /** Signed out, and the phone is empty. */
    data object Done : SignOutUiState
}
