package xyz.graphitenerd.tassel.service

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import xyz.graphitenerd.tassel.R

/** What came back when the person was asked to pick a Google account. */
sealed interface GoogleIdTokenResult {
    /** The person picked an account; [idToken] signs them in to Firebase. */
    data class Token(val idToken: String) : GoogleIdTokenResult

    /** The person closed the account picker before choosing. */
    data object Cancelled : GoogleIdTokenResult

    /** The phone has no Google account to offer. */
    data object NoCredential : GoogleIdTokenResult

    /** Anything else: no network, a provider fault, an answer that is not a Google ID token. */
    data object Failed : GoogleIdTokenResult
}

/** Asks for a Google ID token. Tests give a fake; the app asks Credential Manager. */
interface GoogleIdTokenSource {
    /** Shows the account picker over the Activity of [context] and waits for the answer. */
    suspend fun request(context: Context): GoogleIdTokenResult

    /** Forgets the chosen account, so the next sign-in shows the picker again. */
    suspend fun clear()
}

class CredentialManagerTokenSource @Inject constructor(
    @ApplicationContext private val app: Context
) : GoogleIdTokenSource {

    override suspend fun request(context: Context): GoogleIdTokenResult {
        // The web client id comes from google-services.json, through the generated resource.
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(app.getString(R.string.default_web_client_id))
            .setFilterByAuthorizedAccounts(false)
            .setAutoSelectEnabled(false)
            .build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        return try {
            toTokenResult(CredentialManager.create(app).getCredential(context, request).credential)
        } catch (e: GetCredentialException) {
            e.toTokenResult()
        }
    }

    override suspend fun clear() {
        try {
            CredentialManager.create(app).clearCredentialState(ClearCredentialStateRequest())
        } catch (_: ClearCredentialException) {
            // Nothing was stored to forget; the next picker shows every account anyway.
        }
    }
}

private val GOOGLE_ID_TYPES = setOf(
    GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL,
    GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL
)

internal fun GetCredentialException.toTokenResult(): GoogleIdTokenResult = when (this) {
    is GetCredentialCancellationException -> GoogleIdTokenResult.Cancelled
    is NoCredentialException -> GoogleIdTokenResult.NoCredential
    else -> GoogleIdTokenResult.Failed
}

internal fun toTokenResult(credential: Credential): GoogleIdTokenResult =
    if (credential is CustomCredential && credential.type in GOOGLE_ID_TYPES) {
        runCatching {
            GoogleIdTokenResult.Token(GoogleIdTokenCredential.createFrom(credential.data).idToken)
        }.getOrElse { GoogleIdTokenResult.Failed }
    } else {
        GoogleIdTokenResult.Failed
    }
