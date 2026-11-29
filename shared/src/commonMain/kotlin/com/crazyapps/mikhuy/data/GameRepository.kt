package com.crazyapps.mikhuy.data

import com.crazyapps.mikhuy.data.content.ContentLoader
import com.crazyapps.mikhuy.model.Country
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.DishSteps
import com.crazyapps.mikhuy.model.PlayerProgress

/**
 * Source of recipe content and player progress.
 * The backend implementation replaces [SampleGameRepository] once the backend contract exists.
 */
interface GameRepository {
    suspend fun countries(): List<Country>
    suspend fun progress(): PlayerProgress

    /** Cooking-mode content of [dish], loaded when the player starts cooking it. */
    suspend fun steps(dish: Dish): DishSteps
}

/** Recipes from the JSON files bundled in the app; progress from [SampleProgress]. */
class SampleGameRepository(
    private val content: ContentLoader = ContentLoader.bundled,
) : GameRepository {
    override suspend fun countries(): List<Country> = content.countries()
    override suspend fun progress(): PlayerProgress = SampleProgress.progress
    override suspend fun steps(dish: Dish): DishSteps = content.steps(dish)
}
