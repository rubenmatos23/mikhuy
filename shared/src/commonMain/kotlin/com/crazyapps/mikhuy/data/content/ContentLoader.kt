package com.crazyapps.mikhuy.data.content

import com.crazyapps.mikhuy.model.ContinentId
import com.crazyapps.mikhuy.model.Country
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.DishSteps
import com.crazyapps.mikhuy.resources.Res
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads recipe content laid out as `countries.json`, one `<CODE>/recipes.json` per country
 * and one `<CODE>/steps/<dishId>.json` per dish.
 * [read] fetches a file by its relative path; today it reads bundled resources
 * ([bundled]), later it can call the backend with the same paths.
 */
class ContentLoader(private val read: suspend (path: String) -> String) {

    suspend fun countries(): List<Country> = ContentJson.parseIndex(read(INDEX_FILE)).map { entry ->
        val code = entry.code
        val country = ContentJson.parseCountry(read("$code/$RECIPES_FILE"), ContinentId.fromId(entry.continent))
        check(country.code == code) { "$code/$RECIPES_FILE has code ${country.code}" }
        check(country.name == entry.name) { "$INDEX_FILE names $code \"${entry.name}\", $code/$RECIPES_FILE \"${country.name}\"" }
        country
    }

    /** Cooking-mode steps of [dish], from `<CODE>/steps/<dishId>.json`. */
    suspend fun steps(dish: Dish): DishSteps =
        ContentJson.parseSteps(read("${dish.countryCode}/$STEPS_FOLDER/${dish.id}.json"), dish)

    companion object {
        const val INDEX_FILE = "countries.json"
        const val RECIPES_FILE = "recipes.json"
        const val STEPS_FOLDER = "steps"

        /** Folder inside composeResources/files that holds the bundled content. */
        const val BUNDLED_ROOT = "files/content"

        /** Reads the sample content bundled in the app (shared/src/commonMain/composeResources/files/content). */
        val bundled = ContentLoader { path ->
            withContext(Dispatchers.Default) { Res.readBytes("$BUNDLED_ROOT/$path").decodeToString() }
        }
    }
}
