package com.crazyapps.mikhuy.data.auth

import com.crazyapps.mikhuy.data.api.ApiJson
import com.crazyapps.mikhuy.data.api.ApiLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable

/**
 * One secret text in the platform's secure storage: encrypted with an Android Keystore key
 * (KeystoreSecureStore), or in the iOS Keychain (KeychainSecureStore). Not part of backups.
 */
interface SecureStore {
    /** Null when nothing is stored or it can no longer be decrypted. */
    fun read(): String?

    /** Null deletes it. */
    fun write(value: String?)
}

@Serializable
data class SessionTokens(val accessToken: String, val refreshToken: String) {
    /** Keeps the tokens out of logs. */
    override fun toString(): String = "SessionTokens(****)"
}

/** The tokens of the signed-in player, kept in memory after the first read of [store]. */
internal class TokenStorage(private val store: SecureStore, private val logger: ApiLogger?) {
    private val memory by lazy { MutableStateFlow(load()) }

    var tokens: SessionTokens?
        get() = memory.value
        set(value) {
            memory.value = value
            try {
                store.write(value?.let { ApiJson.encodeToString(it) })
            } catch (e: Exception) {
                // The session still works until the app is closed.
                logger?.log("Could not save the session: ${e::class.simpleName}")
            }
        }

    private fun load(): SessionTokens? = try {
        store.read()?.let { ApiJson.decodeFromString<SessionTokens>(it) }
    } catch (e: Exception) {
        // Only the kind of error: the message could repeat the stored text.
        logger?.log("Could not read the saved session: ${e::class.simpleName}")
        null
    }
}
