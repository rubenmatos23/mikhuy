package com.crazyapps.mikhuy.data.source

import com.crazyapps.mikhuy.data.api.ApiJson
import com.crazyapps.mikhuy.data.api.HttpClientFactory
import com.crazyapps.mikhuy.data.api.dto.AttemptResultDto
import com.crazyapps.mikhuy.data.api.dto.ReviewCreatedDto
import com.crazyapps.mikhuy.model.DishId
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.timeout
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode

/** `POST /attempts`: uploads a dish photo and returns the AI score. */
fun interface AttemptsSource {
    suspend fun submit(dishId: DishId, photo: ByteArray): AttemptResultDto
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
    override suspend fun submit(dishId: DishId, photo: ByteArray): AttemptResultDto {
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
            timeout { requestTimeoutMillis = HttpClientFactory.SCORING_TIMEOUT_MS }
        }
        return ApiJson.decodeFromString(response.bodyAsText())
    }
}

class RemoteReviewSource(private val client: HttpClient) : ReviewSource {
    override suspend fun request(attemptId: String): ReviewResponse = try {
        val response = client.post("attempts/$attemptId/review")
        ReviewResponse.Created(ApiJson.decodeFromString(response.bodyAsText()))
    } catch (e: ClientRequestException) {
        if (e.response.status == HttpStatusCode.Conflict) ReviewResponse.Conflict else throw e
    }
}
