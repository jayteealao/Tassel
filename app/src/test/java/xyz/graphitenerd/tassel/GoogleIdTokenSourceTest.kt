package xyz.graphitenerd.tassel

import android.os.Build
import android.os.Bundle
import androidx.credentials.CustomCredential
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.NoCredentialException
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import xyz.graphitenerd.tassel.service.GoogleIdTokenResult
import xyz.graphitenerd.tassel.service.toTokenResult

/** A token in the shape of a Google ID token: header, the claims {"sub":"42"}, signature. */
private const val TOKEN = "e30.eyJzdWIiOiI0MiJ9.sig"

/** What Credential Manager answers, read as the sign-in screen's outcomes. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [Build.VERSION_CODES.S])
class GoogleIdTokenSourceTest {

    /** The library reads the token's middle part as JSON and needs its "sub" claim. */
    private fun validData(): Bundle =
        GoogleIdTokenCredential("id", TOKEN, null, null, null, null, null).data

    @Test
    fun theCredentialErrorsMapToCancelNoAccountAndFailure() {
        assertEquals(
            GoogleIdTokenResult.Cancelled,
            GetCredentialCancellationException().toTokenResult()
        )
        assertEquals(GoogleIdTokenResult.NoCredential, NoCredentialException().toTokenResult())
        assertEquals(GoogleIdTokenResult.Failed, GetCredentialUnknownException().toTokenResult())
    }

    @Test
    fun aGoogleIdTokenCredentialGivesItsToken() {
        val credential = CustomCredential(
            GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL,
            validData()
        )

        assertEquals(GoogleIdTokenResult.Token(TOKEN), toTokenResult(credential))
    }

    @Test
    fun anyOtherCredentialFails() {
        assertEquals(
            GoogleIdTokenResult.Failed,
            toTokenResult(CustomCredential("other.type", validData()))
        )
        assertEquals(
            GoogleIdTokenResult.Failed,
            toTokenResult(
                CustomCredential(GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())
            )
        )
    }
}
