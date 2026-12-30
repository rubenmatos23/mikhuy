package com.crazyapps.mikhuy.data.source

import com.crazyapps.mikhuy.data.api.ApiJson
import com.crazyapps.mikhuy.data.api.dto.AttemptResultDto
import com.crazyapps.mikhuy.data.api.dto.BreakdownDto
import com.crazyapps.mikhuy.data.api.dto.ManualReviewDto
import com.crazyapps.mikhuy.data.api.dto.PendingReviewDto
import com.crazyapps.mikhuy.data.api.dto.ReviewCreatedDto
import com.crazyapps.mikhuy.data.device.DeviceStore
import com.crazyapps.mikhuy.game.ProgressRules
import com.crazyapps.mikhuy.model.DishId
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

/**
 * Local stand-in for `POST /attempts` and `POST /attempts/{id}/review` without a
 * backend. A photo gets the bundled sample result (`attempt-result.json`, a score
 * below 50) for the dish given; a chosen score replaces the sample's and is kept in [scores]. The one-pending-review rule is kept as the backend will:
 * a request while one is pending is a conflict. The pending review is stored on the device.
 */
class LocalAttemptSimulation(
    private val store: DeviceStore,
    private val sampleResult: suspend () -> String,
    private val dishName: suspend (DishId) -> String?,
    private val scores: LocalScores = LocalScores(),
    private val clock: Clock = Clock.System,
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : AttemptsSource, SimulatedAttemptsSource, ReviewSource {

    /** Attempts of this session, by id, so a review request knows its dish. */
    private val attempts = mutableMapOf<String, DishId>()

    override suspend fun submit(dishId: DishId, photo: ByteArray): AttemptResponse = AttemptResponse.Scored(sampleAttempt(dishId))

    private suspend fun sampleAttempt(dishId: DishId): AttemptResultDto {
        val sample = ApiJson.decodeFromString<AttemptResultDto>(sampleResult())
        val attemptId = "local_att_${store.nextLocalId()}"
        attempts[attemptId] = dishId
        val pending = store.localPendingReview
        return sample.copy(
            attemptId = attemptId,
            dishId = dishId,
            manualReview = ManualReviewDto(canRequest = pending == null, pending = pending),
        )
    }

    override suspend fun submitScore(dishId: DishId, score: Int): AttemptResultDto {
        val result = sampleAttempt(dishId)
        scores.record(dishId, score, clock.todayIn(timeZone()))
        return result.copy(
            score = score,
            counts = ProgressRules.isPassing(score),
            breakdown = BreakdownDto(score, score, score),
        )
    }

    override suspend fun request(attemptId: String): ReviewResponse {
        if (store.localPendingReview != null) return ReviewResponse.Conflict
        val dishId = requireNotNull(attempts[attemptId]) { "unknown attempt $attemptId" }
        val review = PendingReviewDto(
            reviewId = "local_rev_${store.nextLocalId()}",
            attemptId = attemptId,
            dishId = dishId,
            dishName = dishName(dishId) ?: dishId,
            requestedAt = clock.todayIn(timeZone()).toString(),
        )
        store.localPendingReview = review
        return ReviewResponse.Created(ReviewCreatedDto(review.reviewId, "pending"))
    }

    /** Debug: forget the pending review, so a new one can be requested. */
    fun clearPendingReview() {
        store.localPendingReview = null
    }
}
