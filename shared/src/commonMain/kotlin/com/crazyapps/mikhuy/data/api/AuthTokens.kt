package com.crazyapps.mikhuy.data.api

import io.ktor.client.plugins.auth.providers.BearerTokens

/**
 * Login tokens for API requests. [HttpClientFactory] is the only place that uses it, so
 * repositories do not change when Google / Apple sign-in arrives (docs/architecture.md, section 1.7).
 */
interface AuthTokens {
    suspend fun current(): BearerTokens?

    /** Null means signed out. */
    suspend fun refresh(): BearerTokens?
}

/** Until login exists: requests carry no token. */
object NoAuthTokens : AuthTokens {
    override suspend fun current(): BearerTokens? = null
    override suspend fun refresh(): BearerTokens? = null
}
