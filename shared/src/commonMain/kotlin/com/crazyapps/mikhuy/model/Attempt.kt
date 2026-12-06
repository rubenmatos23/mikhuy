package com.crazyapps.mikhuy.model

import kotlinx.datetime.LocalDate

/** Answer of `POST /attempts`: the AI score of a dish photo. */
data class AttemptResult(
    val attemptId: String,
    val dishId: DishId,
    /** 0–100. */
    val score: Int,
    /** The dish counts (score 50+). Stated by the backend. */
    val counts: Boolean,
    val breakdown: ScoreBreakdown,
    val compliment: String,
    val tip: String,
    val photoUrl: String?,
    val streakWeeks: Int,
    val manualReview: ManualReviewState,
)

data class ScoreBreakdown(val resemblance: Int, val presentation: Int, val doneness: Int)

/** Whether "Request manual review" is enabled. Only one review per player can be pending. */
data class ManualReviewState(
    val canRequest: Boolean,
    /** The review waiting for its verdict; shown in the popup while [canRequest] is false. */
    val pending: PendingReview?,
)

data class PendingReview(
    val reviewId: String,
    val attemptId: String,
    val dishId: DishId,
    val dishName: String,
    val requestedAt: LocalDate?,
)

/** Answer of `POST /attempts/{attemptId}/review`. */
sealed interface ReviewOutcome {
    data class Requested(val reviewId: String) : ReviewOutcome

    /** HTTP 409: the player already has a pending review. */
    data object AlreadyPending : ReviewOutcome
}
