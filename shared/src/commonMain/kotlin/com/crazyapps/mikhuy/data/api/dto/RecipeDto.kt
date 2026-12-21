package com.crazyapps.mikhuy.data.api.dto

import kotlinx.serialization.Serializable

// The three recipe endpoints. Field names are those of the content files, plus version and progress.

/** `GET /countries/{code}/dishes` (docs/api/country-dishes-ITA.json). */
@Serializable
data class CountryDishesDto(
    val version: Int,
    val code: String,
    val name: String,
    /** `not_started`, `in_progress` or `conquered`. */
    val state: String,
    val dishesCooked: Int,
    val dishesTotal: Int,
    val dishes: List<DishSummaryDto>,
)

@Serializable
data class DishSummaryDto(
    val id: String,
    val name: String,
    /** `Easy`, `Medium` or `Hard`; kept as text so a new value never fails parsing. */
    val difficulty: String,
    val timeMinutes: Int,
    val servings: Int,
    val image: String? = null,
    /** `cooked`, `tried` or `not_cooked`. */
    val status: String,
    val bestScore: Int? = null,
)

/** `GET /dishes/{dishId}` (docs/api/dish-ita-carbonara.json). */
@Serializable
data class DishDto(
    val version: Int,
    val id: String,
    val name: String,
    val difficulty: String,
    val timeMinutes: Int,
    val servings: Int,
    val image: String? = null,
    val about: String,
    val history: String,
    val status: String,
    val bestScore: Int? = null,
    val ingredients: List<IngredientDto>,
)

/** Either an [amount] (with a [unit], or none for a count) or a [label] that does not scale. */
@Serializable
data class IngredientDto(
    val id: String,
    val name: String,
    val amount: Double? = null,
    val unit: String? = null,
    val label: String? = null,
)

/** `GET /dishes/{dishId}/steps` (docs/api/dish-steps-ita-carbonara.json). */
@Serializable
data class DishStepsDto(
    val version: Int,
    val dishId: String,
    val tools: List<String>,
    val serve: String,
    val steps: List<StepDto>,
)

@Serializable
data class StepDto(
    val text: String,
    /** Ingredient ids of the same dish. */
    val ingredients: List<String> = emptyList(),
    val tip: String? = null,
    val image: String? = null,
    val video: String? = null,
)
