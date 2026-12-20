package com.crazyapps.mikhuy.data.api.dto

import kotlinx.serialization.Serializable

/** Answer of `POST /auth/google`, `/auth/apple` and `/auth/refresh` (docs/api/auth-session.json). */
@Serializable
data class AuthSessionDto(
    val version: Int,
    val accessToken: String,
    val accessTokenExpiresAt: String,
    val refreshToken: String,
    val refreshTokenExpiresAt: String,
    val isNewPlayer: Boolean,
    val player: SessionPlayerDto,
) {
    /** Keeps the tokens out of logs. */
    override fun toString(): String = "AuthSessionDto(player=${player.id}, isNewPlayer=$isNewPlayer)"
}

@Serializable
data class SessionPlayerDto(
    val id: String,
    val displayName: String,
    val avatarUrl: String? = null,
    /** `google` or `apple`. */
    val signInProvider: String? = null,
)

@Serializable
class GoogleSignInRequest(val idToken: String)

@Serializable
class RefreshTokenRequest(val refreshToken: String)
