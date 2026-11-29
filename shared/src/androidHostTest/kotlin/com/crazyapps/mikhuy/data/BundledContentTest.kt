package com.crazyapps.mikhuy.data

import com.crazyapps.mikhuy.data.content.ContentLoader
import com.crazyapps.mikhuy.game.ConquestStats
import com.crazyapps.mikhuy.game.CountryState
import com.crazyapps.mikhuy.game.ProgressRules
import com.crazyapps.mikhuy.model.Amount
import com.crazyapps.mikhuy.model.Country
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The recipe JSON bundled in the app, read straight from the source folder. */
object BundledContent {
    val root = File("src/commonMain/composeResources/files/content")
    val countries: List<Country> by lazy {
        runBlocking { ContentLoader { File(root, it).readText() }.countries() }
    }
}

class BundledContentTest {

    private val countries = BundledContent.countries
    private fun country(code: String) = countries.firstOrNull { it.code == code }

    @Test
    fun sampleDataMatchesTheBrief() {
        val p = SampleProgress.progress
        fun state(code: String) = ProgressRules.countryState(country(code), p)
        fun cooked(code: String) = ProgressRules.cookedCount(country(code)!!, p)

        assertEquals(CountryState.Conquered, state("PER"))
        assertEquals(3, cooked("MEX"))
        assertEquals(2, cooked("ITA"))
        assertEquals(4, cooked("CZE"))
        assertEquals(1, cooked("JPN"))
        assertEquals(CountryState.Locked, state("BRA"))

        val stats = ProgressRules.conquestStats(countries, p)
        assertEquals(ConquestStats(conquered = 1, total = 5), stats)
        assertEquals(20, stats.percent)
    }

    @Test
    fun everyCountryHasFiveDishesWithUniqueIds() {
        for (c in countries) {
            assertEquals(ProgressRules.DISHES_PER_COUNTRY, c.dishes.size, c.name)
        }
        val ids = countries.flatMap { c -> c.dishes.map { it.id } }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(SampleProgress.progress.bestScores.keys.all { it in ids })
        assertTrue(
            countries.flatMap { it.dishes }.flatMap { it.ingredients }
                .all { it.amount !is Amount.Measured || (it.amount as Amount.Measured).value > 0 },
        )
    }

    @Test
    fun everyCountryFolderIsListedInTheIndex() {
        val folders = BundledContent.root.listFiles()!!.filter { it.isDirectory }.map { it.name }.toSet()
        assertEquals(folders, countries.map { it.code }.toSet())
    }

    @Test
    fun bundledImagesExist() {
        for (dish in countries.flatMap { it.dishes }) {
            val image = dish.image ?: continue
            assertTrue(File(BundledContent.root, "${dish.countryCode}/$image").isFile, "${dish.id}: $image missing")
        }
    }

    @Test
    fun everyDishHasValidSteps() {
        val loader = ContentLoader { File(BundledContent.root, it).readText() }
        for (dish in countries.flatMap { it.dishes }) {
            // parseSteps checks the dish id and that every step uses known ingredient ids.
            val steps = runBlocking { loader.steps(dish) }
            assertTrue(steps.tools.isNotEmpty(), "${dish.id}: no tools")
            assertTrue(steps.serve.isNotBlank(), "${dish.id}: no serve line")
            assertTrue(steps.steps.all { it.text.isNotBlank() }, "${dish.id}: empty step")
        }
    }

    @Test
    fun everyStepFileBelongsToADish() {
        for (country in countries) {
            val files = File(BundledContent.root, "${country.code}/steps").listFiles()!!.map { it.name }.toSet()
            assertEquals(country.dishes.map { "${it.id}.json" }.toSet(), files, country.code)
        }
    }
}
