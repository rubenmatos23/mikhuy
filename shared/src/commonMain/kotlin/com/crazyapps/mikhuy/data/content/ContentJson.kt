package com.crazyapps.mikhuy.data.content

import com.crazyapps.mikhuy.model.Amount
import com.crazyapps.mikhuy.model.Country
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.model.Difficulty
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.Ingredient
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * JSON format of recipe content. The bundled files use it today, and the backend API should
 * return the same shape, so only the loader changes when the content moves:
 *
 * - `countries.json`: [CountryIndexJson], the countries with recipes, in display order.
 * - `<CODE>/recipes.json`: [CountryJson], one country and its dishes.
 */
object ContentJson {

    private val json = Json { ignoreUnknownKeys = true }

    fun parseIndex(text: String): List<CountryCode> =
        json.decodeFromString<CountryIndexJson>(text).countries

    fun parseCountry(text: String): Country = json.decodeFromString<CountryJson>(text).toModel()

    fun encodeCountry(country: Country): String = pretty.encodeToString(CountryJson.from(country))

    private val pretty = Json { prettyPrint = true; prettyPrintIndent = "  "; explicitNulls = false }
}

@Serializable
data class CountryIndexJson(val countries: List<CountryCode>)

@Serializable
data class CountryJson(
    val code: CountryCode,
    val name: String,
    val dishes: List<DishJson>,
) {
    fun toModel() = Country(code, name, dishes.map { it.toModel(code) })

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
            d.id, d.name, d.difficulty, d.timeMinutes, d.servings, d.image, d.about, d.history,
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
        return Ingredient(a, name)
    }

    companion object {
        fun from(i: Ingredient) = when (val a = i.amount) {
            is Amount.Measured -> IngredientJson(i.name, a.value, a.unit.ifEmpty { null })
            is Amount.Text -> IngredientJson(i.name, label = a.label)
        }
    }
}
