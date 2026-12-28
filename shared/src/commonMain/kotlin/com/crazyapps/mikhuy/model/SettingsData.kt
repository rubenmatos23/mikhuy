package com.crazyapps.mikhuy.model

import kotlinx.datetime.LocalDate

/** Settings screen (`GET /settings`). Named to avoid a clash with multiplatform-settings' `Settings`. */
data class SettingsData(
    val profile: Profile,
    val stats: PlayerStats,
    val passport: PassportSummary,
    val preferences: Preferences,
    val account: Account,
)

enum class SignInProvider { Google, Apple }

data class Profile(
    val id: String,
    val displayName: String,
    val email: String?,
    /** Null: show initials. */
    val avatarUrl: String?,
    /** Null when unknown to this app version. */
    val signInProvider: SignInProvider?,
    val memberSince: LocalDate?,
    val homeCountry: CountryCode?,
)

data class PlayerStats(
    val level: Int,
    val xp: Int,
    val dishesCooked: Int,
    /** Null until a dish counts. */
    val averageScore: Int?,
    val bestScore: Int?,
    val countriesStarted: Int,
    /** Consecutive Sunday–Saturday weeks with a dish cooked; the flame is uncolored at 0. */
    val streakWeeks: Int,
)

/** "x / y countries conquered · n dishes cooked". */
data class PassportSummary(val conquered: Int, val total: Int, val dishesCooked: Int)

enum class Units { Metric, Imperial }

data class Preferences(
    val language: String,
    /** Null when unknown to this app version. */
    val units: Units?,
    val defaultServings: Int,
    val diet: List<String>,
    val cookingReminders: Boolean,
)

enum class ProfileVisibility { Private, Public }

data class Account(
    val profileVisibility: ProfileVisibility?,
    /** "free" in the MVP. Kept as text: plans will be added on the backend. */
    val plan: String,
)
