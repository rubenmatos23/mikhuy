package com.crazyapps.mikhuy.model

import com.crazyapps.mikhuy.game.CountryState

/** The country panel on the map (`GET /countries/{code}/dishes`). */
data class CountryDishes(
    val code: CountryCode,
    val name: String,
    val state: CountryState,
    val dishesCooked: Int,
    val dishesTotal: Int,
    /** In recipe order, not sorted by progress. */
    val dishes: List<DishSummary>,
)

data class DishSummary(
    val id: DishId,
    val name: String,
    /** Null for a difficulty this app version does not know: the row leaves it out. */
    val difficulty: Difficulty?,
    val timeMinutes: Int,
    val servings: Int,
    /** The recipe photo (full URL), not the player's own. */
    val image: String?,
    val status: DishStatus,
    /** Best score of any attempt, also below 50; null when not cooked. */
    val bestScore: Int?,
)

/** Dish detail (`GET /dishes/{dishId}`): the recipe and the player's result for it. */
data class DishDetail(
    val dish: Dish,
    val status: DishStatus,
    val bestScore: Int?,
) {
    /** The best score when the dish counts; null when it does not count yet. */
    val cookedScore: Int? get() = bestScore.takeIf { status == DishStatus.Cooked }
}
