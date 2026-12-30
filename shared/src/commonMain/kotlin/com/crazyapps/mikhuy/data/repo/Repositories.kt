package com.crazyapps.mikhuy.data.repo

import com.crazyapps.mikhuy.data.DataError
import com.crazyapps.mikhuy.data.Loaded
import com.crazyapps.mikhuy.data.api.ApiJson
import com.crazyapps.mikhuy.data.api.ApiLogger
import com.crazyapps.mikhuy.data.api.dto.CountryDishesDto
import com.crazyapps.mikhuy.data.api.dto.DishDto
import com.crazyapps.mikhuy.data.api.dto.DishStepsDto
import com.crazyapps.mikhuy.data.api.dto.HomeDto
import com.crazyapps.mikhuy.data.api.dto.PassportCountryDto
import com.crazyapps.mikhuy.data.api.dto.PassportDto
import com.crazyapps.mikhuy.data.api.dto.SettingsDto
import com.crazyapps.mikhuy.data.loading
import com.crazyapps.mikhuy.data.source.AttemptResponse
import com.crazyapps.mikhuy.data.source.AttemptsSource
import com.crazyapps.mikhuy.data.source.EndpointLoader
import com.crazyapps.mikhuy.data.source.ReviewResponse
import com.crazyapps.mikhuy.data.source.ReviewSource
import com.crazyapps.mikhuy.data.source.SimulatedAttemptsSource
import com.crazyapps.mikhuy.model.AttemptResult
import com.crazyapps.mikhuy.model.PhotoOutcome
import com.crazyapps.mikhuy.model.RetakeReason
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.model.CountryDishes
import com.crazyapps.mikhuy.model.DishDetail
import com.crazyapps.mikhuy.model.DishId
import com.crazyapps.mikhuy.model.DishSteps
import com.crazyapps.mikhuy.model.Home
import com.crazyapps.mikhuy.model.Passport
import com.crazyapps.mikhuy.model.PassportCountry
import com.crazyapps.mikhuy.model.ReviewOutcome
import com.crazyapps.mikhuy.model.SettingsData

// One repository per endpoint of docs/api (docs/architecture.md, section 1.4).

/** `GET /home`. */
class HomeRepository(private val loader: EndpointLoader) {
    suspend fun load(): Loaded<Home> = loader.load(PATH) { ApiJson.decodeFromString<HomeDto>(it).toDomain() }

    companion object {
        const val PATH = "home"
    }
}

/** `GET /settings`. */
class SettingsRepository(private val loader: EndpointLoader) {
    suspend fun load(): Loaded<SettingsData> = loader.load(PATH) { ApiJson.decodeFromString<SettingsDto>(it).toDomain() }

    companion object {
        const val PATH = "settings"
    }
}

/** `GET /passport`. */
class PassportRepository(private val loader: EndpointLoader) {
    suspend fun load(): Loaded<Passport> = loader.load(PATH) { ApiJson.decodeFromString<PassportDto>(it).toDomain() }

    companion object {
        const val PATH = "passport"
    }
}

/** `GET /passport/countries/{code}`. */
class PassportCountryRepository(private val loader: EndpointLoader) {
    suspend fun load(code: CountryCode): Loaded<PassportCountry> {
        // Codes are ISO 3166-1 alpha-3; anything else would change the request path.
        if (!CODE.matches(code)) return Loaded.Failed(DataError.Parse("invalid country code $code"))
        return loader.load(path(code)) { json ->
            ApiJson.decodeFromString<PassportCountryDto>(json).toDomain().also {
                check(it.code == code) { "asked for $code, got ${it.code}" }
            }
        }
    }

    companion object {
        private val CODE = Regex("[A-Z]{3}")
        fun path(code: CountryCode) = "passport/countries/$code"
    }
}

/** Codes and ids become part of the request path: anything else is refused before the request. */
private val COUNTRY_CODE = Regex("[A-Z]{3}")
private val DISH_ID = Regex("[A-Za-z0-9_-]+")

private fun invalid(what: String) = Loaded.Failed(DataError.Parse("invalid $what"))

/** `GET /countries/{code}/dishes`: the country panel. */
class CountryDishesRepository(private val loader: EndpointLoader) {
    suspend fun load(code: CountryCode): Loaded<CountryDishes> {
        if (!COUNTRY_CODE.matches(code)) return invalid("country code $code")
        return loader.load(path(code)) { json ->
            ApiJson.decodeFromString<CountryDishesDto>(json).toDomain().also {
                check(it.code == code) { "asked for $code, got ${it.code}" }
            }
        }
    }

    companion object {
        fun path(code: CountryCode) = "countries/$code/dishes"
    }
}

/** `GET /dishes/{dishId}`: dish detail. [countryCode] is the country it was opened from. */
class DishRepository(private val loader: EndpointLoader) {
    suspend fun load(dishId: DishId, countryCode: CountryCode): Loaded<DishDetail> {
        if (!DISH_ID.matches(dishId)) return invalid("dish id $dishId")
        return loader.load(path(dishId)) { json ->
            ApiJson.decodeFromString<DishDto>(json).toDomain(countryCode).also {
                check(it.dish.id == dishId) { "asked for $dishId, got ${it.dish.id}" }
            }
        }
    }

    companion object {
        fun path(dishId: DishId) = "dishes/$dishId"
    }
}

/** `GET /dishes/{dishId}/steps`: cook mode, loaded once when cooking starts. */
class DishStepsRepository(private val loader: EndpointLoader) {
    suspend fun load(dishId: DishId): Loaded<DishSteps> {
        if (!DISH_ID.matches(dishId)) return invalid("dish id $dishId")
        return loader.load(path(dishId)) { json ->
            ApiJson.decodeFromString<DishStepsDto>(json).toDomain().also {
                check(it.dishId == dishId) { "asked for $dishId, got ${it.dishId}" }
            }
        }
    }

    companion object {
        fun path(dishId: DishId) = "dishes/$dishId/steps"
    }
}

/** `POST /attempts`. No cache fallback: a score cannot come from a cached copy. */
class AttemptsRepository(private val source: AttemptsSource, private val logger: ApiLogger? = null) {
    suspend fun submit(dishId: DishId, photo: ByteArray): Loaded<PhotoOutcome> = loading("POST attempts ($dishId)", logger) {
        when (val response = source.submit(dishId, photo)) {
            is AttemptResponse.Scored -> PhotoOutcome.Scored(response.body.toDomain())
            is AttemptResponse.RetakeNeeded -> PhotoOutcome.RetakeNeeded(RetakeReason.parse(response.reason))
            AttemptResponse.ScoringLimitReached -> PhotoOutcome.ScoringLimitReached
            AttemptResponse.RetakeLimitReached -> PhotoOutcome.RetakeLimitReached
        }
    }
}

/** `POST /attempts` with a score chosen by a tester. Exists in debug builds only (AppContainer). */
class SimulatedAttemptsRepository(private val source: SimulatedAttemptsSource, private val logger: ApiLogger? = null) {
    suspend fun submit(dishId: DishId, score: Int): Loaded<AttemptResult> =
        loading("POST attempts ($dishId, simulated score $score)", logger) { source.submitScore(dishId, score).toDomain() }
}

/** `POST /attempts/{attemptId}/review`. */
class ReviewRepository(private val source: ReviewSource, private val logger: ApiLogger? = null) {
    suspend fun request(attemptId: String): Loaded<ReviewOutcome> = loading("POST attempts/$attemptId/review", logger) {
        when (val response = source.request(attemptId)) {
            is ReviewResponse.Created -> ReviewOutcome.Requested(response.body.reviewId)
            ReviewResponse.Conflict -> ReviewOutcome.AlreadyPending
        }
    }
}
