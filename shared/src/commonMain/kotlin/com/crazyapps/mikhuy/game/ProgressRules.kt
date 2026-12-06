package com.crazyapps.mikhuy.game

import com.crazyapps.mikhuy.model.Country
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.PlayerProgress

/** Map state of a country, derived from the player's progress (see docs/design/README.md). */
enum class CountryState {
    /** The country has no recipes yet. */
    Locked,

    /** Has recipes, no dish cooked. */
    NotStarted,

    /** Some but not all dishes cooked. */
    InProgress,

    /** All dishes cooked. */
    Conquered,
}

/** Overall progress shown in the top bar, e.g. "1 / 5 · 20%". */
data class ConquestStats(
    val conquered: Int,
    val total: Int,
) {
    /** Whole percent, rounded half up; 0 when there are no countries. */
    val percent: Int get() = if (total == 0) 0 else (conquered * 200 + total) / (total * 2)
}

object ProgressRules {
    /** Every country with recipes has exactly this many dishes. */
    const val DISHES_PER_COUNTRY = 5

    /**
     * Minimum AI score for a dish to count as cooked.
     * Open question in the spec ("is 50 right?"); change it here only.
     */
    const val PASSING_SCORE = 50

    fun isPassing(score: Int): Boolean = score >= PASSING_SCORE

    fun isCooked(dish: Dish, progress: PlayerProgress): Boolean =
        progress.bestScores[dish.id]?.let(::isPassing) ?: false

    /** Best score for a dish that counts as cooked, or null if it is not cooked yet. */
    fun cookedScore(dish: Dish, progress: PlayerProgress): Int? =
        progress.bestScores[dish.id]?.takeIf(::isPassing)

    /** Best score of any attempt at [dish], including one below the passing score; null if never attempted. */
    fun bestScore(dish: Dish, progress: PlayerProgress): Int? = progress.bestScores[dish.id]

    fun cookedCount(country: Country, progress: PlayerProgress): Int =
        country.dishes.count { isCooked(it, progress) }

    /** [country] is null when the country has no recipes. */
    fun countryState(country: Country?, progress: PlayerProgress): CountryState {
        if (country == null) return CountryState.Locked
        return stateFromCounts(cookedCount(country, progress), country.dishes.size)
    }

    /**
     * State from the number of dishes cooked out of [total]. Also the fallback when a payload
     * gives a state this app version does not know (docs/architecture.md, section 1.4).
     */
    fun stateFromCounts(cooked: Int, total: Int): CountryState = when {
        total <= 0 -> CountryState.Locked
        cooked <= 0 -> CountryState.NotStarted
        cooked < total -> CountryState.InProgress
        else -> CountryState.Conquered
    }

    /** The denominator is the number of countries that have recipes. */
    fun conquestStats(countries: Collection<Country>, progress: PlayerProgress): ConquestStats {
        val available = countries.filter { it.dishes.isNotEmpty() }
        return ConquestStats(
            conquered = available.count { countryState(it, progress) == CountryState.Conquered },
            total = available.size,
        )
    }
}
