package com.crazyapps.mikhuy.data.api

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.bearer
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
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
     */
    fun create(
        baseUrl: String,
        userAgent: String,
        tokens: AuthTokens = NoAuthTokens,
        engine: HttpClientEngine? = null,
        timeZone: () -> String = { TimeZone.currentSystemDefault().id },
    ): HttpClient {
        val root = baseUrl.trimEnd('/') + "/"
        val config: HttpClientConfig<*>.() -> Unit = {
            // Non-2xx answers throw, and the sources map them to DataError.
            expectSuccess = true
            install(ContentNegotiation) { json(ApiJson) }
            install(HttpTimeout) {
                connectTimeoutMillis = CONNECT_TIMEOUT_MS
                requestTimeoutMillis = REQUEST_TIMEOUT_MS
            }
            install(Auth) {
                bearer {
                    loadTokens { tokens.current() }
                    refreshTokens { tokens.refresh() }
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
