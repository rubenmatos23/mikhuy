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

/**
 * A fixed API token from the debug app config, until sign-in exists. Sent as
 * `Authorization: Bearer <token>`. There is nothing to refresh: a 401 means the token is wrong.
 */
class StaticAuthTokens(token: String) : AuthTokens {
    private val tokens = BearerTokens(accessToken = token, refreshToken = null)
    override suspend fun current(): BearerTokens = tokens
    override suspend fun refresh(): BearerTokens? = null
}

/** No token configured: requests carry none. */
object NoAuthTokens : AuthTokens {
    override suspend fun current(): BearerTokens? = null
    override suspend fun refresh(): BearerTokens? = null
}

private val tokenKeyword = Regex("^(Bearer|Token)\\s+", RegexOption.IGNORE_CASE)
private val whitespace = Regex("\\s+")

/**
 * The bare token of a configured or pasted value. The backend prints and documents tokens as
 * `Token <token>`; with that keyword kept, the app would send `Bearer Token <token>`, which is refused.
 */
fun normalizeApiToken(text: String): String = text.trim().replace(tokenKeyword, "").replace(whitespace, "")

/** "****" and the last 4 characters; short values are hidden completely. */
fun maskedToken(token: String): String = "****" + if (token.length > 8) token.takeLast(4) else ""

private val authorizationHeader = Regex("(Authorization:[ \\t]*)([^\\r\\n]*)", RegexOption.IGNORE_CASE)

/** Replaces the value of any Authorization header line by its keyword and [maskedToken]. */
internal fun String.withMaskedAuthorization(): String = replace(authorizationHeader) { match ->
    val value = match.groupValues[2].trim()
    val keyword = value.substringBefore(' ', missingDelimiterValue = "")
    match.groupValues[1] + (if (keyword.isEmpty()) "" else "$keyword ") + maskedToken(value.substringAfterLast(' '))
}
