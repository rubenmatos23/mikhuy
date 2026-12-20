package com.crazyapps.mikhuy.data.auth

import androidx.compose.runtime.Composable
import com.crazyapps.mikhuy.data.api.ApiLogger

sealed interface GoogleSignInResult {
    class Success(val idToken: String) : GoogleSignInResult

    /** The player closed Google's dialog: nothing happens. */
    data object Cancelled : GoogleSignInResult
    data object Failed : GoogleSignInResult
}

/** Shows the platform's "Sign in with Google" dialog. */
fun interface GoogleSignIn {
    suspend fun requestIdToken(): GoogleSignInResult
}

/**
 * Android: Credential Manager. iOS: a stub that always fails, until the Google Sign-In SDK is added.
 * [webClientId] is the backend's client ID (`GOOGLE_CLIENT_IDS`), the audience of the ID token.
 */
@Composable
expect fun rememberGoogleSignIn(webClientId: String, logger: ApiLogger?): GoogleSignIn
