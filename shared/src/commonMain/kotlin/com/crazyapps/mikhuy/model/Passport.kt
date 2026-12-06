package com.crazyapps.mikhuy.model

import com.crazyapps.mikhuy.game.CountryState
import kotlinx.datetime.LocalDate

/** Passport screen (`GET /passport`). */
data class Passport(
    val summary: PassportSummary,
    /** In display order, Antarctica left out. Continents unknown to this app version are skipped. */
    val continents: List<PassportContinent>,
) {
    fun continent(id: ContinentId): PassportContinent? = continents.firstOrNull { it.id == id }
}

data class PassportContinent(
    val id: ContinentId,
    val name: String,
    val conquered: Int,
    val total: Int,
    val dishesCooked: Int,
    /** Only countries with recipes; already sorted (progress first, then A–Z). */
    val countries: List<CountryProgressEntry>,
)

data class CountryProgressEntry(
    val code: CountryCode,
    val name: String,
    val state: CountryState,
    val dishesCooked: Int,
    val dishesTotal: Int,
)

/** Cooked dishes of one country (`GET /passport/countries/{code}`). */
data class PassportCountry(
    val code: CountryCode,
    val name: String,
    val continent: ContinentId?,
    val dishesCooked: Int,
    val dishesTotal: Int,
    /** All dishes of the country: cooked, then tried, then not cooked. */
    val dishes: List<CookedDish>,
)

enum class DishStatus {
    /** Best score 50 or more. */
    Cooked,

    /** Cooked, best score below 50. */
    Tried,
    NotCooked,
}

data class CookedDish(
    val dishId: DishId,
    val name: String,
    val status: DishStatus,
    val bestScore: Int?,
    /** The player's photo of the best attempt; null until the camera exists (placeholder). */
    val photoUrl: String?,
    val cookedAt: LocalDate?,
)
