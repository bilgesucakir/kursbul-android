package com.kursbul.app.platform

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

/** What Credential Manager gave back. The ID token is a secret: it is never logged, and `toString` hides it. */
sealed interface GoogleResult {
    class Token(val idToken: String) : GoogleResult {
        override fun toString(): String = "Token(hidden)"
    }

    /** The person closed the Google sheet. Nothing to show. */
    data object Cancelled : GoogleResult

    /** No Google account on the phone to choose. Nothing to show. */
    data object NoCredential : GoogleResult

    /** Anything else, including the "developer error" of a missing Android OAuth client or SHA-1 (docs/setup.md section 2). */
    data object Failed : GoogleResult
}

/**
 * Sign in with Google through Credential Manager. [webClientId] is the WEB OAuth client id used as `serverClientId`, so the
 * ID token's audience is the web client, which the API accepts (`GOOGLE_CLIENT_IDS`). The API checks no Google nonce
 * (doc 13), so none is sent. [context] must be an activity: the Google sheet needs one.
 */
suspend fun requestGoogleIdToken(context: Context, webClientId: String): GoogleResult {
    val option = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(false)
        .setServerClientId(webClientId)
        .build()
    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
    return try {
        val credential = CredentialManager.create(context).getCredential(context, request).credential
        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            GoogleResult.Token(GoogleIdTokenCredential.createFrom(credential.data).idToken)
        } else {
            GoogleResult.Failed
        }
    } catch (e: GetCredentialCancellationException) {
        GoogleResult.Cancelled
    } catch (e: NoCredentialException) {
        GoogleResult.NoCredential
    } catch (e: GetCredentialException) {
        GoogleResult.Failed
    } catch (e: GoogleIdTokenParsingException) {
        GoogleResult.Failed
    }
}
