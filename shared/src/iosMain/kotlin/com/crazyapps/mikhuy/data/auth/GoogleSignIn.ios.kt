package com.crazyapps.mikhuy.data.auth

import androidx.compose.runtime.Composable
import com.crazyapps.mikhuy.data.api.ApiLogger

/** TODO(iOS): Google Sign-In SDK with GIDClientID and GIDServerClientID. Until then sign-in fails. */
@Composable
actual fun rememberGoogleSignIn(webClientId: String, logger: ApiLogger?): GoogleSignIn = GoogleSignIn {
    logger?.log("Google sign-in does not exist on iOS yet")
    GoogleSignInResult.Failed
}
