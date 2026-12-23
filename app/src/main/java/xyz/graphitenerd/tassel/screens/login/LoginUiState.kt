package xyz.graphitenerd.tassel.screens.login

/** Where the one sign-in path stands. */
enum class LoginPhase {
    /** Waiting for the person to continue with Google. */
    Ready,

    /** The account picker is open, or Firebase is signing in. */
    SigningIn,

    /** The phone has no Google account to pick. */
    NoAccount,

    /** The person closed the account picker. */
    Cancelled,

    /** The sign-in did not complete for another reason. */
    Failed,

    /** Signed in; the screen hands over to Recents. */
    Done
}

data class LoginUiState(val phase: LoginPhase = LoginPhase.Ready)

/** The words of the sign-in screen, as approved. */
object LoginCopy {
    const val TITLE = "Tassel"
    const val BODY =
        "A quiet place to file links. Sign in so your bookmarks sync between your devices."
    const val NO_ACCOUNT_BODY =
        "This phone has no Google account yet. Add one, then sign in to sync your bookmarks."
    const val RETRY_BODY = "Your bookmarks are safe on this phone. Sign in to sync them."
    const val CONTINUE = "Continue with Google"
    const val SIGNING_IN = "Signing in…"
    const val ADD_ACCOUNT = "Add a Google account"
    const val TRY_AGAIN = "Try again"
    const val CONSENT =
        "Tassel keeps your bookmarks and folders in your account’s storage (Google Firebase). " +
            "Nothing else is shared."
    const val NOT_FINISHED = "Sign-in didn’t finish"
    const val PICKER_CLOSED = "The account picker closed before you chose an account."
    const val FAILED =
        "Google couldn’t complete the sign-in. Check your connection, then try again."
    const val PANE = "Sign in"
}
