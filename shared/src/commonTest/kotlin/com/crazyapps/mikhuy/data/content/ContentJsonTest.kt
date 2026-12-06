package com.crazyapps.mikhuy.data.content

import com.crazyapps.mikhuy.model.Amount
import com.crazyapps.mikhuy.model.ContinentId
import com.crazyapps.mikhuy.model.Difficulty
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ContentJsonTest {

    private fun recipes(code: String = "TST", ingredient: String = """{"id": "salt", "name": "Salt", "label": "To taste"}""") = """
        {
          "code": "$code",
          "name": "Testland",
          "dishes": [
            {
              "id": "tst-soup", "name": "Soup", "difficulty": "Hard", "timeMinutes": 30, "servings": 2,
              "image": "images/soup.jpg", "about": "A", "history": "H",
              "ingredients": [
                {"id": "water", "name": "Water", "amount": 1.5, "unit": "l"},
                {"id": "eggs", "name": "Eggs", "amount": 2},
                $ingredient
              ]
            }
          ]
        }
    """

    @Test
    fun parsesACountryWithItsDishes() {
        val country = ContentJson.parseCountry(recipes())
        assertEquals("TST", country.code)
        val dish = country.dishes.single()
        assertEquals("TST", dish.countryCode)
        assertEquals(Difficulty.Hard, dish.difficulty)
        assertEquals("images/soup.jpg", dish.image)
        assertEquals(
            listOf(Amount.Measured(1.5, "l"), Amount.Measured(2.0), Amount.Text("To taste")),
            dish.ingredients.map { it.amount },
        )
    }

    @Test
    fun imageIsOptional() {
        val country = ContentJson.parseCountry(recipes().replace("\"image\": \"images/soup.jpg\",", ""))
        assertNull(country.dishes.single().image)
    }

    @Test
    fun ingredientNeedsExactlyOneOfAmountOrLabel() {
        assertFailsWith<IllegalArgumentException> {
            ContentJson.parseCountry(recipes(ingredient = """{"id": "salt", "name": "Salt"}"""))
        }
        assertFailsWith<IllegalArgumentException> {
            ContentJson.parseCountry(recipes(ingredient = """{"id": "salt", "name": "Salt", "amount": 1, "label": "To taste"}"""))
        }
    }

    @Test
    fun encodeThenParseGivesTheSameCountry() {
        val country = ContentJson.parseCountry(recipes())
        assertEquals(country, ContentJson.parseCountry(ContentJson.encodeCountry(country)))
    }

    private fun index(name: String = "Testland", continent: String = "europe") =
        """{"countries": [{"code": "TST", "name": "$name", "continent": "$continent"}]}"""

    @Test
    fun loaderReadsTheIndexThenEachCountryFolder() = runTest {
        val files = mapOf(
            "countries.json" to index(),
            "TST/recipes.json" to recipes(),
        )
        val read = mutableListOf<String>()
        val countries = ContentLoader { read += it; files.getValue(it) }.countries()
        assertEquals(listOf("TST"), countries.map { it.code })
        assertEquals(ContinentId.Europe, countries.single().continent)
        assertEquals(listOf("countries.json", "TST/recipes.json"), read)
    }

    @Test
    fun anUnknownContinentIdGivesNoContinent() = runTest {
        val files = mapOf("countries.json" to index(continent = "atlantis"), "TST/recipes.json" to recipes())
        assertNull(ContentLoader { files.getValue(it) }.countries().single().continent)
    }

    @Test
    fun loaderRejectsAFolderWhoseFileHasAnotherCode() = runTest {
        val files = mapOf("countries.json" to index(), "TST/recipes.json" to recipes("XYZ"))
        assertFailsWith<IllegalStateException> { ContentLoader { files.getValue(it) }.countries() }
    }

    @Test
    fun loaderRejectsAnIndexNameThatDiffersFromTheRecipes() = runTest {
        val files = mapOf("countries.json" to index(name = "Otherland"), "TST/recipes.json" to recipes())
        assertFailsWith<IllegalStateException> { ContentLoader { files.getValue(it) }.countries() }
    }

    @Test
    fun duplicateIngredientIdsAreRejected() {
        assertFailsWith<IllegalArgumentException> {
            ContentJson.parseCountry(recipes(ingredient = """{"id": "eggs", "name": "More eggs", "amount": 1}"""))
        }
    }

    private val soup get() = ContentJson.parseCountry(recipes()).dishes.single()

    private fun steps(dishId: String = "tst-soup", ingredients: String = """["water", "salt"]""") = """
        {
          "dishId": "$dishId",
          "tools": ["Pot"],
          "serve": "Serve it hot.",
          "steps": [
            {"text": "Boil the water.", "ingredients": $ingredients, "tip": "Lid on.", "image": null, "video": null},
            {"text": "Serve."}
          ]
        }
    """

    @Test
    fun parsesSteps() {
        val s = ContentJson.parseSteps(steps(), soup)
        assertEquals(listOf("Pot"), s.tools)
        assertEquals("Serve it hot.", s.serve)
        assertEquals(2, s.steps.size)
        assertEquals(listOf("water", "salt"), s.steps[0].ingredientIds)
        assertEquals("Lid on.", s.steps[0].tip)
        assertEquals(emptyList(), s.steps[1].ingredientIds)
        assertNull(s.steps[1].tip)
    }

    @Test
    fun stepsRejectUnknownIngredientsAndOtherDishes() {
        assertFailsWith<IllegalArgumentException> { ContentJson.parseSteps(steps(ingredients = """["pepper"]"""), soup) }
        assertFailsWith<IllegalArgumentException> { ContentJson.parseSteps(steps(dishId = "tst-other"), soup) }
    }

    @Test
    fun loaderReadsStepsFromTheCountryFolder() = runTest {
        val read = mutableListOf<String>()
        val s = ContentLoader { read += it; steps() }.steps(soup)
        assertEquals(listOf("TST/steps/tst-soup.json"), read)
        assertEquals(2, s.steps.size)
    }
}
