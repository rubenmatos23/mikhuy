package com.crazyapps.mikhuy.data.repo

import com.crazyapps.mikhuy.data.api.dto.AttemptResultDto
import com.crazyapps.mikhuy.data.api.dto.CountryDishesDto
import com.crazyapps.mikhuy.data.api.dto.DishDto
import com.crazyapps.mikhuy.data.api.dto.DishStepsDto
import com.crazyapps.mikhuy.data.api.dto.IngredientDto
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
import com.crazyapps.mikhuy.model.Amount
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.model.CountryDishes
import com.crazyapps.mikhuy.model.Difficulty
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.DishDetail
import com.crazyapps.mikhuy.model.DishSteps
import com.crazyapps.mikhuy.model.DishSummary
import com.crazyapps.mikhuy.model.Ingredient
import com.crazyapps.mikhuy.model.Step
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
        streakWeeks = stats.streakWeeks ?: 0,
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
            status = dishStatus(it.status, it.bestScore),
            bestScore = it.bestScore,
            photoUrl = it.photoUrl,
            cookedAt = parseDate(it.cookedAt),
        )
    },
)

/** Unknown status: derived from the best score and the passing score. */
internal fun dishStatus(status: String, bestScore: Int?): DishStatus = when (status) {
    "cooked" -> DishStatus.Cooked
    "tried" -> DishStatus.Tried
    "not_cooked" -> DishStatus.NotCooked
    else -> when {
        bestScore == null -> DishStatus.NotCooked
        ProgressRules.isPassing(bestScore) -> DishStatus.Cooked
        else -> DishStatus.Tried
    }
}

/** `Easy`, `Medium`, `Hard` in any case; null when unknown. */
internal fun difficulty(text: String): Difficulty? = Difficulty.entries.firstOrNull { it.label.equals(text, ignoreCase = true) }

fun CountryDishesDto.toDomain() = CountryDishes(
    code = code,
    name = name,
    state = countryState(state, dishesCooked, dishesTotal),
    dishesCooked = dishesCooked,
    dishesTotal = dishesTotal,
    dishes = dishes.map {
        DishSummary(it.id, it.name, difficulty(it.difficulty), it.timeMinutes, it.servings, it.image, dishStatus(it.status, it.bestScore), it.bestScore)
    },
)

/** An amount scales with the servings; otherwise the label is shown as it is. */
fun IngredientDto.toDomain() = Ingredient(
    id = id,
    amount = if (amount != null) Amount.Measured(amount, unit.orEmpty()) else Amount.Text(label.orEmpty()),
    name = name,
)

/** The payload has no country: [countryCode] is the one the dish was opened from. */
fun DishDto.toDomain(countryCode: CountryCode) = DishDetail(
    dish = Dish(
        id = id,
        countryCode = countryCode,
        name = name,
        difficulty = difficulty(difficulty),
        timeMinutes = timeMinutes,
        servings = servings,
        about = about,
        history = history,
        ingredients = ingredients.map { it.toDomain() },
        image = image,
    ),
    status = dishStatus(status, bestScore),
    bestScore = bestScore,
)

fun DishStepsDto.toDomain() = DishSteps(
    dishId = dishId,
    tools = tools,
    serve = serve,
    steps = steps.map { Step(it.text, it.ingredients, it.tip, it.image, it.video) },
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
