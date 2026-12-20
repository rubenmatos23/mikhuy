package com.crazyapps.mikhuy.data.api

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpResponseValidator
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.plugins.logging.LoggingFormat
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.datetime.TimeZone

/** Builds the one HTTP client of the app (docs/architecture.md, section 1.6). */
object HttpClientFactory {
    const val TIME_ZONE_HEADER = "X-Time-Zone"
    const val CONNECT_TIMEOUT_MS = 10_000L
    const val REQUEST_TIMEOUT_MS = 20_000L

    /** `POST /attempts` waits for the AI score. */
    const val SCORING_TIMEOUT_MS = 60_000L

    /**
     * [baseUrl] is the API root, e.g. `https://api.example.com/v1`; request paths are relative to it.
     * [engine] is for tests (Ktor MockEngine); null picks the platform engine (OkHttp, Darwin).
     * [tokens] null gives a client without bearer auth, for the `/auth` endpoints.
     * [logger] is set in debug builds only: every request and answer is logged; tokens show only their last 4 characters.
     * [onUnauthorized] runs on every 401 answer (GET or POST), before the caller sees the failure.
     */
    fun create(
        baseUrl: String,
        userAgent: String,
        tokens: AuthTokens? = NoAuthTokens,
        engine: HttpClientEngine? = null,
        timeZone: () -> String = { TimeZone.currentSystemDefault().id },
        logger: ApiLogger? = null,
        onUnauthorized: suspend () -> Unit = {},
    ): HttpClient {
        val root = baseUrl.trimEnd('/') + "/"
        val config: HttpClientConfig<*>.() -> Unit = {
            // Non-2xx answers throw, and the sources map them to DataError.
            expectSuccess = true
            HttpResponseValidator {
                handleResponseExceptionWithRequest { cause, _ ->
                    if (cause is ResponseException && cause.response.status == HttpStatusCode.Unauthorized) onUnauthorized()
                }
            }
            install(ContentNegotiation) { json(ApiJson) }
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MS
                requestTimeoutMillis = REQUEST_TIMEOUT_MS
            }
            if (tokens != null) install(Auth) {
                bearer {
                    // AuthTokens keeps them, so signing in or out counts from the next request on.
                    cacheTokens = false
                    // Send the token up front on every request: Ktor otherwise waits for a 401
                    // challenge, and then only asks refreshTokens. Use this client for the API only.
                    sendWithoutRequest { true }
                    loadTokens { tokens.current() }
                    refreshTokens { tokens.refresh(oldTokens) }
                }
            }
            if (logger != null) {
                install(Logging) {
                    // "--> GET <url>", headers and body; "<-- 200 OK <url> (123ms)", headers and body.
                    format = LoggingFormat.OkHttp
                    level = LogLevel.ALL
                    this.logger = object : Logger {
                        override fun log(message: String) =
                            logger.log(message.withMaskedAuthorization().withMaskedTokenFields().truncatedForLog())
                    }
                }
            }
            defaultRequest {
                url(root)
                // Read on every request: the streak is dated in the player's current time zone.
                header(TIME_ZONE_HEADER, timeZone())
                header(HttpHeaders.UserAgent, userAgent)
            }
        }
        return if (engine != null) HttpClient(engine, config) else HttpClient(config)
    }
}
