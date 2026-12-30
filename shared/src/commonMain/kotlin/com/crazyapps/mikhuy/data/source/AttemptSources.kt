package com.crazyapps.mikhuy.data.source

import com.crazyapps.mikhuy.data.api.ApiJson
import com.crazyapps.mikhuy.data.api.HttpClientFactory
import com.crazyapps.mikhuy.data.api.dto.AttemptErrorDto
import com.crazyapps.mikhuy.data.api.dto.AttemptResultDto
import com.crazyapps.mikhuy.data.api.dto.ReviewCreatedDto
import com.crazyapps.mikhuy.model.DishId
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.SerializationException

/** `POST /attempts`: uploads a dish photo and returns the AI score, or why there is none. */
fun interface AttemptsSource {
    suspend fun submit(dishId: DishId, photo: ByteArray): AttemptResponse
}

sealed interface AttemptResponse {
    data class Scored(val body: AttemptResultDto) : AttemptResponse

    /** HTTP 422 `retake_needed`, or 400: the backend cannot read the photo ([reason] is null). */
    data class RetakeNeeded(val reason: String?) : AttemptResponse

    /** HTTP 429 `scoring_limit_reached`. */
    data object ScoringLimitReached : AttemptResponse

    /** HTTP 429 `retake_limit_reached`. */
    data object RetakeLimitReached : AttemptResponse
}

/** `POST /attempts` with a chosen score instead of a photo. Debug builds only. */
fun interface SimulatedAttemptsSource {
    suspend fun submitScore(dishId: DishId, score: Int): AttemptResultDto
}

/** `POST /attempts/{attemptId}/review`. */
fun interface ReviewSource {
    suspend fun request(attemptId: String): ReviewResponse
}

sealed interface ReviewResponse {
    data class Created(val body: ReviewCreatedDto) : ReviewResponse

    /** HTTP 409: the player already has a pending review. */
    data object Conflict : ReviewResponse
}

class RemoteAttemptsSource(private val client: HttpClient) : AttemptsSource {
    override suspend fun submit(dishId: DishId, photo: ByteArray): AttemptResponse = try {
        AttemptResponse.Scored(upload(dishId, photo))
    } catch (e: ClientRequestException) {
        refusal(e.response.status, e.response.bodyAsText()) ?: throw e
    }

    /** Null when the answer is not one the contract describes, such as another kind of 429. */
    private fun refusal(status: HttpStatusCode, body: String): AttemptResponse? {
        val error = try {
            ApiJson.decodeFromString<AttemptErrorDto>(body)
        } catch (_: SerializationException) {
            AttemptErrorDto()
        }
        return when (status) {
            HttpStatusCode.UnprocessableEntity -> AttemptResponse.RetakeNeeded(error.reason)
            HttpStatusCode.BadRequest -> if (error.photo != null) AttemptResponse.RetakeNeeded(null) else null
            HttpStatusCode.TooManyRequests -> when (error.error) {
                "scoring_limit_reached" -> AttemptResponse.ScoringLimitReached
                "retake_limit_reached" -> AttemptResponse.RetakeLimitReached
                else -> null
            }
            else -> null
        }
    }

    private suspend fun upload(dishId: DishId, photo: ByteArray): AttemptResultDto {
        val response = client.submitFormWithBinaryData(
            url = "attempts",
            formData = formData {
                append("dishId", dishId)
                append(
                    "photo",
                    photo,
                    Headers.build {
                        append(HttpHeaders.ContentType, "image/jpeg")
                        append(HttpHeaders.ContentDisposition, "filename=\"photo.jpg\"")
                    },
                )
            },
        ) {
            waitForTheScore()
        }
        return ApiJson.decodeFromString(response.bodyAsText())
    }
}

/** Needs ALLOW_SIMULATED_SCORE on the backend, which otherwise answers 400. */
class RemoteSimulatedAttemptsSource(private val client: HttpClient) : SimulatedAttemptsSource {
    override suspend fun submitScore(dishId: DishId, score: Int): AttemptResultDto {
        val response = client.submitFormWithBinaryData(
            url = "attempts",
            formData = formData {
                append("dishId", dishId)
                append("simulatedScore", score)
            },
        ) {
            waitForTheScore()
        }
        return ApiJson.decodeFromString(response.bodyAsText())
    }
}

/** The backend is silent while the AI looks at the photo, so the socket has to wait as long as the request. */
private fun HttpRequestBuilder.waitForTheScore() = timeout {
    requestTimeoutMillis = HttpClientFactory.SCORING_TIMEOUT_MS
    // Without it OkHttp gives up after 10 seconds without data.
    socketTimeoutMillis = HttpClientFactory.SCORING_TIMEOUT_MS
}

class RemoteReviewSource(private val client: HttpClient) : ReviewSource {
    override suspend fun request(attemptId: String): ReviewResponse = try {
        val response = client.post("attempts/$attemptId/review")
        ReviewResponse.Created(ApiJson.decodeFromString(response.bodyAsText()))
    } catch (e: ClientRequestException) {
        if (e.response.status == HttpStatusCode.Conflict) ReviewResponse.Conflict else throw e
    }
}
