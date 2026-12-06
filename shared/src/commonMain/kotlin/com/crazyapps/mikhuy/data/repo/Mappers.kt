package com.crazyapps.mikhuy.data.repo

import com.crazyapps.mikhuy.data.api.dto.AttemptResultDto
import com.crazyapps.mikhuy.data.api.dto.HomeDto
import com.crazyapps.mikhuy.data.api.dto.PassportCountryDto
import com.crazyapps.mikhuy.data.api.dto.PassportDto
import com.crazyapps.mikhuy.data.api.dto.PassportSummaryDto
import com.crazyapps.mikhuy.data.api.dto.PendingReviewDto
import com.crazyapps.mikhuy.data.api.dto.SettingsDto
import com.crazyapps.mikhuy.game.ConquestStats
import com.crazyapps.mikhuy.game.CountryState
import com.crazyapps.mikhuy.game.ProgressRules
import com.crazyapps.mikhuy.model.Account
import com.crazyapps.mikhuy.model.AttemptResult
import com.crazyapps.mikhuy.model.ContinentId
import com.crazyapps.mikhuy.model.CookedDish
import com.crazyapps.mikhuy.model.CountryProgress
import com.crazyapps.mikhuy.model.CountryProgressEntry
import com.crazyapps.mikhuy.model.DishStatus
import com.crazyapps.mikhuy.model.Home
import com.crazyapps.mikhuy.model.ManualReviewState
import com.crazyapps.mikhuy.model.Passport
import com.crazyapps.mikhuy.model.PassportContinent
import com.crazyapps.mikhuy.model.PassportCountry
import com.crazyapps.mikhuy.model.PassportSummary
import com.crazyapps.mikhuy.model.PendingReview
import com.crazyapps.mikhuy.model.PlayerLevel
import com.crazyapps.mikhuy.model.PlayerStats
import com.crazyapps.mikhuy.model.Preferences
import com.crazyapps.mikhuy.model.Profile
import com.crazyapps.mikhuy.model.ProfileVisibility
import com.crazyapps.mikhuy.model.ScoreBreakdown
import com.crazyapps.mikhuy.model.SettingsData
import com.crazyapps.mikhuy.model.SignInProvider
import com.crazyapps.mikhuy.model.Units
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

// DTO → domain. Unknown enum texts from a newer backend never fail: they map to a safe value.

/**
 * The payload's state wins; an unknown state falls back to the game rules on the dish counts
 * (docs/architecture.md, section 1.4).
 */
internal fun countryState(state: String, dishesCooked: Int, dishesTotal: Int): CountryState = when (state) {
    "not_started" -> CountryState.NotStarted
    "in_progress" -> CountryState.InProgress
    "conquered" -> CountryState.Conquered
    else -> ProgressRules.stateFromCounts(dishesCooked, dishesTotal)
}

/** ISO 8601 date (`2026-11-14`) or date-time (`2026-11-14T19:32:00Z`, dated in the device's zone); null if absent or invalid. */
internal fun parseDate(text: String?, zone: TimeZone = TimeZone.currentSystemDefault()): LocalDate? {
    if (text == null) return null
    return runCatching { LocalDate.parse(text) }.getOrNull()
        ?: runCatching { Instant.parse(text).toLocalDateTime(zone).date }.getOrNull()
}

fun HomeDto.toDomain() = Home(
    player = PlayerLevel(xp = player.xp, level = player.level),
    conquest = ConquestStats(conquered = progress.conquered, total = progress.total),
    countries = countries.associate {
        it.code to CountryProgress(it.code, countryState(it.state, it.dishesCooked, it.dishesTotal), it.dishesCooked, it.dishesTotal)
    },
)

fun PassportSummaryDto.toDomain() = PassportSummary(conquered, total, dishesCooked)

fun SettingsDto.toDomain() = SettingsData(
    profile = Profile(
        id = profile.id,
        displayName = profile.displayName,
        email = profile.email,
        avatarUrl = profile.avatarUrl,
        signInProvider = when (profile.signInProvider) {
            "google" -> SignInProvider.Google
            "apple" -> SignInProvider.Apple
            else -> null
        },
        memberSince = parseDate(profile.memberSince),
        homeCountry = profile.homeCountry,
    ),
    stats = PlayerStats(
        level = stats.level,
        xp = stats.xp,
        dishesCooked = stats.dishesCooked,
        averageScore = stats.averageScore,
        bestScore = stats.bestScore,
        countriesStarted = stats.countriesStarted,
        streakWeeks = stats.streakWeeks,
    ),
    passport = passport.toDomain(),
    preferences = Preferences(
        language = preferences.language,
        units = when (preferences.units) {
            "metric" -> Units.Metric
            "imperial" -> Units.Imperial
            else -> null
        },
        defaultServings = preferences.defaultServings,
        diet = preferences.diet,
        cookingReminders = preferences.cookingReminders,
    ),
    account = Account(
        profileVisibility = when (account.profileVisibility) {
            "private" -> ProfileVisibility.Private
            "public" -> ProfileVisibility.Public
            else -> null
        },
        plan = account.plan,
    ),
)

/** Continents with an id this app version does not know are left out. */
fun PassportDto.toDomain() = Passport(
    summary = summary.toDomain(),
    continents = continents.mapNotNull { c ->
        val id = ContinentId.fromId(c.id) ?: return@mapNotNull null
        PassportContinent(
            id = id,
            name = c.name,
            conquered = c.conquered,
            total = c.total,
            dishesCooked = c.dishesCooked,
            countries = c.countries.map {
                CountryProgressEntry(it.code, it.name, countryState(it.state, it.dishesCooked, it.dishesTotal), it.dishesCooked, it.dishesTotal)
            },
        )
    },
)

fun PassportCountryDto.toDomain() = PassportCountry(
    code = code,
    name = name,
    continent = continent?.let(ContinentId::fromId),
    dishesCooked = dishesCooked,
    dishesTotal = dishesTotal,
    dishes = dishes.map {
        CookedDish(
            dishId = it.dishId,
            name = it.name,
            status = when (it.status) {
                "cooked" -> DishStatus.Cooked
                "tried" -> DishStatus.Tried
                "not_cooked" -> DishStatus.NotCooked
                // Unknown status: fall back to the passing score on the best score.
                else -> when {
                    it.bestScore == null -> DishStatus.NotCooked
                    ProgressRules.isPassing(it.bestScore) -> DishStatus.Cooked
                    else -> DishStatus.Tried
                }
            },
            bestScore = it.bestScore,
            photoUrl = it.photoUrl,
            cookedAt = parseDate(it.cookedAt),
        )
    },
)

fun PendingReviewDto.toDomain() = PendingReview(reviewId, attemptId, dishId, dishName, parseDate(requestedAt))

fun AttemptResultDto.toDomain() = AttemptResult(
    attemptId = attemptId,
    dishId = dishId,
    score = score,
    counts = counts,
    breakdown = ScoreBreakdown(breakdown.resemblance, breakdown.presentation, breakdown.doneness),
    compliment = compliment,
    tip = tip,
    photoUrl = photoUrl,
    streakWeeks = streakWeeks,
    manualReview = ManualReviewState(manualReview.canRequest, manualReview.pending?.toDomain()),
)
