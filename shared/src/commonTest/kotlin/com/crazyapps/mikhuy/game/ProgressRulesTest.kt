package com.crazyapps.mikhuy.game

import com.crazyapps.mikhuy.data.SampleContent
import com.crazyapps.mikhuy.data.SampleProgress
import com.crazyapps.mikhuy.model.Amount
import com.crazyapps.mikhuy.model.Country
import com.crazyapps.mikhuy.model.Difficulty
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.PlayerProgress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProgressRulesTest {

    private fun dish(id: String) = Dish(
        id = id, countryCode = "TST", name = id, difficulty = Difficulty.Easy, timeMinutes = 10,
        servings = 2, about = "", history = "", ingredients = emptyList(),
    )

    private val country = Country("TST", "Testland", (1..5).map { dish("d$it") })

    private fun progressWith(vararg scores: Pair<String, Int>) = PlayerProgress(bestScores = mapOf(*scores))

    @Test
    fun scoreOf50OrMoreCounts() {
        assertTrue(ProgressRules.isPassing(50))
        assertTrue(ProgressRules.isPassing(100))
        assertFalse(ProgressRules.isPassing(49))
        assertFalse(ProgressRules.isPassing(0))
    }

    @Test
    fun dishBelowPassingScoreIsNotCooked() {
        val progress = progressWith("d1" to 49, "d2" to 50)
        assertFalse(ProgressRules.isCooked(country.dishes[0], progress))
        assertTrue(ProgressRules.isCooked(country.dishes[1], progress))
        assertNull(ProgressRules.cookedScore(country.dishes[0], progress))
        assertEquals(50, ProgressRules.cookedScore(country.dishes[1], progress))
    }

    @Test
    fun countryWithoutRecipesIsLocked() {
        assertEquals(CountryState.Locked, ProgressRules.countryState(null, PlayerProgress()))
        assertEquals(
            CountryState.Locked,
            ProgressRules.countryState(Country("XXX", "Empty", emptyList()), PlayerProgress()),
        )
    }

    @Test
    fun noDishCookedIsNotStarted() {
        assertEquals(CountryState.NotStarted, ProgressRules.countryState(country, PlayerProgress()))
        // A failed attempt does not start the country.
        assertEquals(CountryState.NotStarted, ProgressRules.countryState(country, progressWith("d1" to 30)))
    }

    @Test
    fun oneToFourDishesCookedIsInProgress() {
        for (cooked in 1..4) {
            val progress = PlayerProgress((1..cooked).associate { "d$it" to 70 })
            assertEquals(CountryState.InProgress, ProgressRules.countryState(country, progress), "cooked=$cooked")
            assertEquals(cooked, ProgressRules.cookedCount(country, progress))
        }
    }

    @Test
    fun allFiveDishesCookedIsConquered() {
        val progress = PlayerProgress((1..5).associate { "d$it" to 50 })
        assertEquals(CountryState.Conquered, ProgressRules.countryState(country, progress))
    }

    @Test
    fun fourPassingAndOneFailedIsStillInProgress() {
        val progress = PlayerProgress((1..4).associate { "d$it" to 90 } + ("d5" to 49))
        assertEquals(CountryState.InProgress, ProgressRules.countryState(country, progress))
    }

    @Test
    fun conquestStatsCountOnlyCountriesWithRecipes() {
        val other = Country("OTH", "Other", (1..5).map { dish("o$it") })
        val empty = Country("EMP", "Empty", emptyList())
        val progress = PlayerProgress((1..5).associate { "d$it" to 80 })
        val stats = ProgressRules.conquestStats(listOf(country, other, empty), progress)
        assertEquals(1, stats.conquered)
        assertEquals(2, stats.total)
        assertEquals(50, stats.percent)
    }

    @Test
    fun percentIsRoundedHalfUp() {
        assertEquals(0, ConquestStats(0, 0).percent)
        assertEquals(0, ConquestStats(0, 30).percent)
        assertEquals(3, ConquestStats(1, 30).percent)
        assertEquals(7, ConquestStats(2, 30).percent)
        assertEquals(20, ConquestStats(1, 5).percent)
        assertEquals(33, ConquestStats(1, 3).percent)
        assertEquals(67, ConquestStats(2, 3).percent)
        assertEquals(100, ConquestStats(5, 5).percent)
    }

    @Test
    fun sampleDataMatchesTheBrief() {
        val p = SampleProgress.progress
        fun state(code: String) = ProgressRules.countryState(SampleContent.country(code), p)
        fun cooked(code: String) = ProgressRules.cookedCount(SampleContent.country(code)!!, p)

        assertEquals(CountryState.Conquered, state("PER"))
        assertEquals(3, cooked("MEX"))
        assertEquals(2, cooked("ITA"))
        assertEquals(4, cooked("CZE"))
        assertEquals(1, cooked("JPN"))
        assertEquals(CountryState.Locked, state("BRA"))

        val stats = ProgressRules.conquestStats(SampleContent.countries, p)
        assertEquals(ConquestStats(conquered = 1, total = 5), stats)
        assertEquals(20, stats.percent)
    }

    @Test
    fun everySampleCountryHasFiveDishesWithUniqueIds() {
        for (c in SampleContent.countries) {
            assertEquals(ProgressRules.DISHES_PER_COUNTRY, c.dishes.size, c.name)
            assertTrue(c.dishes.all { it.countryCode == c.code }, c.name)
        }
        val ids = SampleContent.countries.flatMap { c -> c.dishes.map { it.id } }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(SampleProgress.progress.bestScores.keys.all { it in ids })
        assertTrue(
            SampleContent.countries.flatMap { it.dishes }.flatMap { it.ingredients }
                .all { it.amount !is Amount.Measured || (it.amount as Amount.Measured).value > 0 },
        )
    }
}
