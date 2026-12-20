package com.crazyapps.mikhuy.data.auth

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.crazyapps.mikhuy.data.api.ApiLogger
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

/** Credential Manager needs the activity, which is the context of the composition (MainActivity). */
@Composable
actual fun rememberGoogleSignIn(webClientId: String, logger: ApiLogger?): GoogleSignIn {
    val context = LocalContext.current
    return remember(context, webClientId) { CredentialManagerGoogleSignIn(context, webClientId, logger) }
}

private class CredentialManagerGoogleSignIn(
    private val activity: Context,
    private val webClientId: String,
    private val logger: ApiLogger?,
) : GoogleSignIn {

    override suspend fun requestIdToken(): GoogleSignInResult {
        if (webClientId.isBlank()) {
            logger?.log("Google sign-in: no client ID (mikhuy.googleWebClientId)")
            return GoogleSignInResult.Failed
        }
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(webClientId)
            // Also accounts that never signed in to Mikhuy.
            .setFilterByAuthorizedAccounts(false)
            .build()
        return try {
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            val credential = CredentialManager.create(activity).getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                GoogleSignInResult.Success(GoogleIdTokenCredential.createFrom(credential.data).idToken)
            } else {
                logger?.log("Google sign-in: unexpected credential ${credential.type}")
                GoogleSignInResult.Failed
            }
        } catch (e: GetCredentialCancellationException) {
            // Also how Google reports some setup mistakes, such as an unknown signing key.
            logger?.log("Google sign-in cancelled: ${e.errorMessage}")
            GoogleSignInResult.Cancelled
        } catch (e: GetCredentialException) {
            logger?.log("Google sign-in failed: ${e.type}: ${e.errorMessage}")
            GoogleSignInResult.Failed
        } catch (e: GoogleIdTokenParsingException) {
            logger?.log("Google sign-in failed: unreadable ID token")
            GoogleSignInResult.Failed
        }
    }
}
