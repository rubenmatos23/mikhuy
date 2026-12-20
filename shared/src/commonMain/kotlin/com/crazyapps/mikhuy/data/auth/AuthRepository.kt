package com.crazyapps.mikhuy.data.auth

import com.crazyapps.mikhuy.data.api.ApiLogger
import com.crazyapps.mikhuy.data.api.AuthTokens
import com.crazyapps.mikhuy.data.api.dto.AuthSessionDto
import com.crazyapps.mikhuy.data.device.DeviceStore
import com.crazyapps.mikhuy.model.SignInProvider
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.http.HttpStatusCode
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The player's session (docs/api/AUTH.md, "How the app handles tokens"): signing in and out, and the
 * tokens of every API request. Only a refused refresh token ends a session; a lost connection never does.
 */
class AuthRepository(
    private val api: AuthApi,
    store: SecureStore,
    private val deviceStore: DeviceStore,
    /** Deletes the cached API answers: they belong to one player. */
    private val clearCache: suspend () -> Unit,
    private val logger: ApiLogger? = null,
) : AuthTokens {

    private val storage = TokenStorage(store, logger)
    private val refreshing = Mutex()

    private val _sessionExpired = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits when the backend refused the refresh token; the tokens and the cache are deleted by then. */
    val sessionExpired: SharedFlow<Unit> = _sessionExpired.asSharedFlow()

    val isSignedIn: Boolean get() = storage.tokens != null

    /** The provider used last on this device, for the "Last used" tag. */
    val lastProvider: SignInProvider? get() = deviceStore.lastSignInProvider

    /** Exchanges Google's ID token for our own session. False when that did not work, for any reason. */
    suspend fun signInWithGoogle(idToken: String): Boolean {
        val session = try {
            api.google(idToken)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFailure("Sign-in", e)
            return false
        }
        clearCache()
        storage.tokens = session.toTokens()
        deviceStore.lastSignInProvider = SignInProvider.Google
        return true
    }

    override suspend fun current(): BearerTokens? = storage.tokens?.toBearer()

    /**
     * New tokens after a 401 for [rejected]; null when the session is over. Simultaneous calls wait for
     * one request and share its answer. Throws when the backend cannot be reached or fails: the player
     * stays signed in and the original call fails like any other.
     *
     * Not cancellable: the old refresh token stops working as soon as the server answers, so a screen
     * that closes meanwhile must not lose the new one.
     */
    override suspend fun refresh(rejected: BearerTokens?): BearerTokens? = withContext(NonCancellable) {
        refreshing.withLock {
            val old = storage.tokens ?: return@withLock null
            if (rejected != null && rejected.accessToken != old.accessToken) return@withLock old.toBearer()
            val session = try {
                api.refresh(old.refreshToken)
            } catch (e: ResponseException) {
                logFailure("Token refresh", e)
                if (e.response.status != HttpStatusCode.Unauthorized) throw e
                if (storage.tokens == old) {
                    storage.tokens = null
                    clearCache()
                    _sessionExpired.tryEmit(Unit)
                }
                return@withLock null
            }
            if (storage.tokens != old) {
                // Signed out while waiting: this new session must not come back.
                revoke(session.refreshToken)
                return@withLock null
            }
            session.toTokens().also { storage.tokens = it }.toBearer()
        }
    }

    /**
     * Signs out on this device first, so it also works offline, then revokes the refresh token.
     * Device-only data stays.
     */
    suspend fun logout() {
        val tokens = storage.tokens ?: return
        storage.tokens = null
        clearCache()
        revoke(tokens.refreshToken)
    }

    private suspend fun revoke(refreshToken: String) {
        try {
            api.logout(refreshToken)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFailure("Sign-out", e)
        }
    }

    /** Without the message: a parse error repeats part of the answer, which holds tokens. */
    private fun logFailure(what: String, e: Exception) {
        val status = (e as? ResponseException)?.response?.status
        logger?.log("$what failed: ${status ?: e::class.simpleName}")
    }

    private fun AuthSessionDto.toTokens() = SessionTokens(accessToken, refreshToken)
    private fun SessionTokens.toBearer() = BearerTokens(accessToken, refreshToken)
}
