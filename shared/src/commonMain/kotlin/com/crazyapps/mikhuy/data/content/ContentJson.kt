package com.crazyapps.mikhuy.data.content

import com.crazyapps.mikhuy.model.Amount
import com.crazyapps.mikhuy.model.ContinentId
import com.crazyapps.mikhuy.model.Country
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.model.Difficulty
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.DishSteps
import com.crazyapps.mikhuy.model.Ingredient
import com.crazyapps.mikhuy.model.Step
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * JSON format of recipe content. The bundled files use it today, and the backend API should
 * return the same shape, so only the loader changes when the content moves:
 *
 * - `countries.json`: [CountryIndexJson], the countries with recipes, in display order.
 * - `<CODE>/recipes.json`: [CountryJson], one country and its dishes.
 * - `<CODE>/steps/<dishId>.json`: [DishStepsJson], cooking mode of one dish.
 */
object ContentJson {

    private val json = Json { ignoreUnknownKeys = true }

    fun parseIndex(text: String): List<CountryIndexEntryJson> =
        json.decodeFromString<CountryIndexJson>(text).countries

    fun parseCountry(text: String, continent: ContinentId? = null): Country =
        json.decodeFromString<CountryJson>(text).toModel(continent)

    /** Steps of [dish]; fails if the file is for another dish or names an unknown ingredient. */
    fun parseSteps(text: String, dish: Dish): DishSteps = json.decodeFromString<DishStepsJson>(text).toModel(dish)

    fun encodeCountry(country: Country): String = pretty.encodeToString(CountryJson.from(country))

    private val pretty = Json { prettyPrint = true; prettyPrintIndent = "  "; explicitNulls = false }
}

@Serializable
data class CountryIndexJson(val countries: List<CountryIndexEntryJson>)

/** One country of `countries.json`. [continent] is a [ContinentId] id, e.g. "south-america". */
@Serializable
data class CountryIndexEntryJson(
    val code: CountryCode,
    val name: String,
    val continent: String,
)

@Serializable
data class CountryJson(
    val code: CountryCode,
    val name: String,
    val dishes: List<DishJson>,
) {
    fun toModel(continent: ContinentId? = null) = Country(code, name, dishes.map { it.toModel(code) }, continent).also { c ->
        for (d in c.dishes) {
            val ids = d.ingredients.map { it.id }
            require(ids.size == ids.toSet().size) { "${d.id}: duplicate ingredient ids" }
        }
    }

    companion object {
        fun from(c: Country) = CountryJson(c.code, c.name, c.dishes.map(DishJson::from))
    }
}

@Serializable
data class DishJson(
    val id: String,
    val name: String,
    val difficulty: Difficulty,
    val timeMinutes: Int,
    val servings: Int,
    /** See [Dish.image]. */
    val image: String? = null,
    val about: String,
    val history: String,
    val ingredients: List<IngredientJson>,
) {
    fun toModel(countryCode: CountryCode) = Dish(
        id = id,
        countryCode = countryCode,
        name = name,
        difficulty = difficulty,
        timeMinutes = timeMinutes,
        servings = servings,
        about = about,
        history = history,
        ingredients = ingredients.map { it.toModel(id) },
        image = image,
    )

    companion object {
        fun from(d: Dish) = DishJson(
            d.id, d.name, requireNotNull(d.difficulty) { "${d.id}: no difficulty" }, d.timeMinutes, d.servings, d.image, d.about, d.history,
            d.ingredients.map(IngredientJson::from),
        )
    }
}

/**
 * Either a scaling quantity (`amount`, optional `unit`, e.g. 600 g or 3 limes)
 * or a fixed `label` that does not scale (e.g. "To taste").
 */
@Serializable
data class IngredientJson(
    val id: String,
    val name: String,
    val amount: Double? = null,
    val unit: String? = null,
    val label: String? = null,
) {
    fun toModel(dishId: String): Ingredient {
        require((amount == null) != (label == null)) {
            "$dishId / $name: an ingredient needs either \"amount\" or \"label\", not both"
        }
        val a = if (amount != null) Amount.Measured(amount, unit.orEmpty()) else Amount.Text(label!!)
        return Ingredient(id, a, name)
    }

    companion object {
        fun from(i: Ingredient) = when (val a = i.amount) {
            is Amount.Measured -> IngredientJson(i.id, i.name, a.value, a.unit.ifEmpty { null })
            is Amount.Text -> IngredientJson(i.id, i.name, label = a.label)
        }
    }
}

/** `<CODE>/steps/<dishId>.json`: cooking-mode content of one dish. */
@Serializable
data class DishStepsJson(
    val dishId: String,
    val tools: List<String>,
    val serve: String,
    val steps: List<StepJson>,
) {
    /** Checks the file belongs to [dish] and that every step uses only the dish's ingredient ids. */
    fun toModel(dish: Dish): DishSteps {
        require(dishId == dish.id) { "steps file for $dishId loaded for ${dish.id}" }
        require(steps.isNotEmpty()) { "$dishId: no steps" }
        val ids = dish.ingredients.map { it.id }.toSet()
        steps.forEachIndexed { i, step ->
            val unknown = step.ingredients - ids
            require(unknown.isEmpty()) { "$dishId step ${i + 1}: unknown ingredient ids $unknown" }
        }
        return DishSteps(dishId, tools, serve, steps.map { Step(it.text, it.ingredients, it.tip, it.image, it.video) })
    }
}

@Serializable
data class StepJson(
    val text: String,
    val ingredients: List<String> = emptyList(),
    val tip: String? = null,
    val image: String? = null,
    val video: String? = null,
)
