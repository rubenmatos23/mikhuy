package com.crazyapps.mikhuy.data.api.dto

import kotlinx.serialization.Serializable

/** Body of a refused `POST /attempts` (docs/api/README.md); every field is optional. */
@Serializable
data class AttemptErrorDto(
    val error: String? = null,
    val reason: String? = null,
    /** HTTP 400: what is wrong with the photo. */
    val photo: List<String>? = null,
)

/** Answer of `POST /attempts` (docs/api/attempt-result.json). */
@Serializable
data class AttemptResultDto(
    val version: Int,
    val attemptId: String,
    val dishId: String,
    val score: Int,
    val counts: Boolean,
    val breakdown: BreakdownDto,
    val compliment: String,
    val tip: String,
    val photoUrl: String? = null,
    val streakWeeks: Int,
    val manualReview: ManualReviewDto,
)

@Serializable
data class BreakdownDto(val resemblance: Int, val presentation: Int, val doneness: Int)

@Serializable
data class ManualReviewDto(
    val canRequest: Boolean,
    val pending: PendingReviewDto? = null,
)

@Serializable
data class PendingReviewDto(
    val reviewId: String,
    val attemptId: String,
    val dishId: String,
    val dishName: String,
    val requestedAt: String? = null,
)

/** `201` answer of `POST /attempts/{attemptId}/review`. */
@Serializable
data class ReviewCreatedDto(
    val reviewId: String,
    val status: String,
)
