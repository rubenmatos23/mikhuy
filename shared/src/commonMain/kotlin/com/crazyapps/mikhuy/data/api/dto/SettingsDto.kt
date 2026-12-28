package com.crazyapps.mikhuy.data.api.dto

import kotlinx.serialization.Serializable

/** `GET /settings` (docs/api/settings.json). */
@Serializable
data class SettingsDto(
    val version: Int,
    val profile: ProfileDto,
    val stats: StatsDto,
    val passport: PassportSummaryDto,
    val preferences: PreferencesDto,
    val account: AccountDto,
)

@Serializable
data class ProfileDto(
    val id: String,
    val displayName: String,
    val email: String? = null,
    val avatarUrl: String? = null,
    /** `google` or `apple`. */
    val signInProvider: String? = null,
    val memberSince: String? = null,
    val homeCountry: String? = null,
)

@Serializable
data class StatsDto(
    val level: Int,
    val xp: Int,
    val dishesCooked: Int,
    val averageScore: Int? = null,
    val bestScore: Int? = null,
    val countriesStarted: Int,
    /** Null or missing means no streak: [toDomain][com.crazyapps.mikhuy.data.repo.toDomain] maps it to 0. */
    val streakWeeks: Int? = null,
)

@Serializable
data class PassportSummaryDto(val conquered: Int, val total: Int, val dishesCooked: Int)

@Serializable
data class PreferencesDto(
    val language: String,
    /** `metric` or `imperial`. */
    val units: String,
    val defaultServings: Int,
    val diet: List<String> = emptyList(),
    val cookingReminders: Boolean,
)

@Serializable
data class AccountDto(
    /** `private` or `public`. */
    val profileVisibility: String,
    val plan: String,
)
