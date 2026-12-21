package com.crazyapps.mikhuy.data.source

import com.crazyapps.mikhuy.data.GameRepository
import com.crazyapps.mikhuy.data.api.ApiJson
import com.crazyapps.mikhuy.data.api.dto.CountryDishesDto
import com.crazyapps.mikhuy.data.api.dto.DishDto
import com.crazyapps.mikhuy.data.api.dto.DishStepsDto
import com.crazyapps.mikhuy.data.api.dto.DishSummaryDto
import com.crazyapps.mikhuy.data.api.dto.IngredientDto
import com.crazyapps.mikhuy.data.api.dto.StepDto
import com.crazyapps.mikhuy.game.CountryState
import com.crazyapps.mikhuy.game.ProgressRules
import com.crazyapps.mikhuy.model.Amount
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.PlayerProgress

/**
 * Local data mode: answers the three recipe endpoints from the bundled content files and the
 * sample progress, in the shape of the contract, so the repositories work the same in both modes.
 * Every other path goes to [files]. Never used in remote mode.
 */
class LocalRecipeSource(private val content: GameRepository, private val files: JsonSource) : JsonSource {

    override suspend fun get(path: String): String {
        COUNTRY_DISHES.matchEntire(path)?.let { return ApiJson.encodeToString(countryDishes(it.groupValues[1])) }
        DISH_STEPS.matchEntire(path)?.let { return ApiJson.encodeToString(steps(it.groupValues[1])) }
        DISH.matchEntire(path)?.let { return ApiJson.encodeToString(dish(it.groupValues[1])) }
        return files.get(path)
    }

    private suspend fun countryDishes(code: String): CountryDishesDto {
        val country = content.countries().firstOrNull { it.code == code } ?: throw NoSuchElementException("no bundled country $code")
        val progress = content.progress()
        val cooked = ProgressRules.cookedCount(country, progress)
        return CountryDishesDto(
            version = 1,
            code = country.code,
            name = country.name,
            state = stateName(ProgressRules.countryState(country, progress)),
            dishesCooked = cooked,
            dishesTotal = country.dishes.size,
            dishes = country.dishes.map { dish ->
                DishSummaryDto(dish.id, dish.name, dish.difficulty?.label.orEmpty(), dish.timeMinutes, dish.servings, dish.image, status(dish, progress), progress.bestScores[dish.id])
            },
        )
    }

    private suspend fun dish(id: String): DishDto {
        val dish = find(id)
        val progress = content.progress()
        return DishDto(
            version = 1,
            id = dish.id,
            name = dish.name,
            difficulty = dish.difficulty?.label.orEmpty(),
            timeMinutes = dish.timeMinutes,
            servings = dish.servings,
            image = dish.image,
            about = dish.about,
            history = dish.history,
            status = status(dish, progress),
            bestScore = progress.bestScores[dish.id],
            ingredients = dish.ingredients.map {
                when (val amount = it.amount) {
                    is Amount.Measured -> IngredientDto(it.id, it.name, amount.value, amount.unit.ifEmpty { null })
                    is Amount.Text -> IngredientDto(it.id, it.name, label = amount.label)
                }
            },
        )
    }

    private suspend fun steps(id: String): DishStepsDto {
        val steps = content.steps(find(id))
        return DishStepsDto(1, steps.dishId, steps.tools, steps.serve, steps.steps.map { StepDto(it.text, it.ingredientIds, it.tip, it.image, it.video) })
    }

    private suspend fun find(id: String): Dish =
        content.countries().firstNotNullOfOrNull { c -> c.dishes.firstOrNull { it.id == id } } ?: throw NoSuchElementException("no bundled dish $id")

    private fun status(dish: Dish, progress: PlayerProgress): String {
        val best = progress.bestScores[dish.id] ?: return "not_cooked"
        return if (ProgressRules.isPassing(best)) "cooked" else "tried"
    }

    private fun stateName(state: CountryState) = when (state) {
        CountryState.Conquered -> "conquered"
        CountryState.InProgress -> "in_progress"
        CountryState.NotStarted, CountryState.Locked -> "not_started"
    }

    private companion object {
        val COUNTRY_DISHES = Regex("countries/([^/]+)/dishes")
        val DISH_STEPS = Regex("dishes/([^/]+)/steps")
        val DISH = Regex("dishes/([^/]+)")
    }
}
