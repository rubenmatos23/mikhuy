package com.crazyapps.mikhuy.data.auth

import com.crazyapps.mikhuy.data.api.dto.AuthSessionDto
import com.crazyapps.mikhuy.data.api.dto.GoogleSignInRequest
import com.crazyapps.mikhuy.data.api.dto.RefreshTokenRequest
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

/**
 * The `/auth` endpoints (docs/api/AUTH.md). [client] must be one without bearer auth
 * (`HttpClientFactory.create(tokens = null)`): a 401 here must never start a token refresh.
 */
class AuthApi(private val client: HttpClient) {
    suspend fun google(idToken: String): AuthSessionDto = post("auth/google", GoogleSignInRequest(idToken)).body()

    suspend fun refresh(refreshToken: String): AuthSessionDto =
        post("auth/refresh", RefreshTokenRequest(refreshToken)).body()

    suspend fun logout(refreshToken: String) {
        post("auth/logout", RefreshTokenRequest(refreshToken))
    }

    private suspend inline fun <reified T> post(path: String, body: T) = client.post(path) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }
}
