package com.crazyapps.mikhuy.data.repo

import com.crazyapps.mikhuy.data.DataError
import com.crazyapps.mikhuy.data.Loaded
import com.crazyapps.mikhuy.data.api.ApiJson
import com.crazyapps.mikhuy.data.api.ApiLogger
import com.crazyapps.mikhuy.data.api.dto.HomeDto
import com.crazyapps.mikhuy.data.api.dto.PassportCountryDto
import com.crazyapps.mikhuy.data.api.dto.PassportDto
import com.crazyapps.mikhuy.data.api.dto.SettingsDto
import com.crazyapps.mikhuy.data.loading
import com.crazyapps.mikhuy.data.source.AttemptsSource
import com.crazyapps.mikhuy.data.source.EndpointLoader
import com.crazyapps.mikhuy.data.source.ReviewResponse
import com.crazyapps.mikhuy.data.source.ReviewSource
import com.crazyapps.mikhuy.model.AttemptResult
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.model.DishId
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

/** `POST /attempts`. No cache fallback: a score cannot come from a cached copy. */
class AttemptsRepository(private val source: AttemptsSource, private val logger: ApiLogger? = null) {
    suspend fun submit(dishId: DishId, photo: ByteArray): Loaded<AttemptResult> =
        loading("POST attempts ($dishId)", logger) { source.submit(dishId, photo).toDomain() }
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
