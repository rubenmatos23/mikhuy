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

/** What `POST /attempts` answered to a dish photo. */
sealed interface PhotoOutcome {
    data class Scored(val result: AttemptResult) : PhotoOutcome

    /** The photo was not scored; the player takes another one. */
    data class RetakeNeeded(val reason: RetakeReason) : PhotoOutcome

    /** Today's scored photos are used. */
    data object ScoringLimitReached : PhotoOutcome

    /** Today's retakes are used. */
    data object RetakeLimitReached : PhotoOutcome
}

/** Why a photo was not scored. */
enum class RetakeReason {
    NotFood,
    WrongDish,
    NotARealDish,
    DuplicatePhoto,

    /** A reason this app version does not know, or a photo the backend could not read. */
    Other,
    ;

    companion object {
        fun parse(reason: String?): RetakeReason = when (reason) {
            "not_food" -> NotFood
            "wrong_dish" -> WrongDish
            "not_a_real_dish" -> NotARealDish
            "duplicate_photo" -> DuplicatePhoto
            else -> Other
        }
    }
}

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
