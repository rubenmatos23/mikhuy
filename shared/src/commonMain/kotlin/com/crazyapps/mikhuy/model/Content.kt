package com.crazyapps.mikhuy.model

/** ISO 3166-1 alpha-3 style code, as used by Natural Earth's ADM0_A3 field (e.g. "PER"). */
typealias CountryCode = String

typealias DishId = String

enum class Difficulty(val label: String) {
    Easy("Easy"),
    Medium("Medium"),
    Hard("Hard"),
}

/** A country that has recipes. Countries without recipes are locked and have no [Country] entry. */
data class Country(
    val code: CountryCode,
    val name: String,
    val dishes: List<Dish>,
    /** From `countries.json`; null when the id is unknown to this app version. */
    val continent: ContinentId? = null,
)

data class Dish(
    val id: DishId,
    val countryCode: CountryCode,
    val name: String,
    /** Null when the backend sends a difficulty this app version does not know. */
    val difficulty: Difficulty?,
    val timeMinutes: Int,
    val servings: Int,
    val about: String,
    val history: String,
    val ingredients: List<Ingredient>,
    /**
     * Link to the dish photo: a path relative to the country's content folder (bundled content)
     * or a full URL (backend). Null while the photo does not exist; the UI shows a placeholder.
     */
    val image: String? = null,
)

data class Ingredient(
    /** Stable within its dish; cooking steps refer to ingredients by this id. */
    val id: String,
    val amount: Amount,
    val name: String,
)

sealed interface Amount {
    /** A quantity that scales with servings, e.g. 800 g. [unit] is empty for plain counts ("4"). */
    data class Measured(val value: Double, val unit: String = "") : Amount

    /** A fixed label that does not scale, e.g. "To taste". */
    data class Text(val label: String) : Amount
}
