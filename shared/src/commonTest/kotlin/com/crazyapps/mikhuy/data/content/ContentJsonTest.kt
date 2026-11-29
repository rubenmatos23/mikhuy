package com.crazyapps.mikhuy.data.content

import com.crazyapps.mikhuy.model.Amount
import com.crazyapps.mikhuy.model.Difficulty
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ContentJsonTest {

    private fun recipes(code: String = "TST", ingredient: String = """{"name": "Salt", "label": "To taste"}""") = """
        {
          "code": "$code",
          "name": "Testland",
          "dishes": [
            {
              "id": "tst-soup", "name": "Soup", "difficulty": "Hard", "timeMinutes": 30, "servings": 2,
              "image": "images/soup.jpg", "about": "A", "history": "H",
              "ingredients": [
                {"name": "Water", "amount": 1.5, "unit": "l"},
                {"name": "Eggs", "amount": 2},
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
            ContentJson.parseCountry(recipes(ingredient = """{"name": "Salt"}"""))
        }
        assertFailsWith<IllegalArgumentException> {
            ContentJson.parseCountry(recipes(ingredient = """{"name": "Salt", "amount": 1, "label": "To taste"}"""))
        }
    }

    @Test
    fun encodeThenParseGivesTheSameCountry() {
        val country = ContentJson.parseCountry(recipes())
        assertEquals(country, ContentJson.parseCountry(ContentJson.encodeCountry(country)))
    }

    @Test
    fun loaderReadsTheIndexThenEachCountryFolder() = runTest {
        val files = mapOf(
            "countries.json" to """{"countries": ["TST"]}""",
            "TST/recipes.json" to recipes(),
        )
        val read = mutableListOf<String>()
        val countries = ContentLoader { read += it; files.getValue(it) }.countries()
        assertEquals(listOf("TST"), countries.map { it.code })
        assertEquals(listOf("countries.json", "TST/recipes.json"), read)
    }

    @Test
    fun loaderRejectsAFolderWhoseFileHasAnotherCode() = runTest {
        val files = mapOf("countries.json" to """{"countries": ["TST"]}""", "TST/recipes.json" to recipes("XYZ"))
        assertFailsWith<IllegalStateException> { ContentLoader { files.getValue(it) }.countries() }
    }
}
