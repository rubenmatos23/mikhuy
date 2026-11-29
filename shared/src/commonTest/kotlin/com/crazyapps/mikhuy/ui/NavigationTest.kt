package com.crazyapps.mikhuy.ui

import com.crazyapps.mikhuy.model.Country
import com.crazyapps.mikhuy.model.Difficulty
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.DishSteps
import com.crazyapps.mikhuy.model.Step
import com.crazyapps.mikhuy.map.WorldMap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NavigationTest {

    private val world = WorldMap.parse("W 10 10\nC PER|Peru|South America\nR 0,0 1,0 1,1")

    private fun country(code: String) = Country(code, code, (1..5).map { n ->
        Dish("${code.lowercase()}-$n", code, "Dish $n", Difficulty.Easy, 10, 2, "", "", emptyList())
    })

    private val onMap = AppUiState(
        screen = Screen.Map,
        countries = listOf("PER", "MEX", "ITA", "CZE", "JPN").map(::country),
        contentLoaded = true,
        world = world,
        splashAnimationDone = true,
    )

    @Test
    fun splashWaitsForContentMapAndAnimation() {
        val splash = onMap.copy(screen = Screen.Splash)
        assertEquals(Screen.Map, splash.leaveSplashIfReady().screen)
        assertEquals(Screen.Splash, splash.copy(contentLoaded = false).leaveSplashIfReady().screen)
        assertEquals(Screen.Splash, splash.copy(world = null).leaveSplashIfReady().screen)
        assertEquals(Screen.Splash, splash.copy(splashAnimationDone = false).leaveSplashIfReady().screen)
    }

    @Test
    fun selectingACountryWithRecipes() {
        assertEquals("MEX", onMap.selecting("MEX")?.selectedCountry)
        // Switching directly to another country.
        assertEquals("PER", onMap.selecting("MEX")?.selecting("PER")?.selectedCountry)
    }

    @Test
    fun lockedCountriesCannotBeSelected() {
        assertNull(onMap.selecting("BRA"))
        assertNull(onMap.selecting("MEX")!!.selecting("BRA"), "a locked tap keeps the current selection")
    }

    @Test
    fun backFromDishDetailKeepsTheCountrySelected() {
        val detail = onMap.selecting("MEX")!!.openingDish("mex-4")
        assertEquals(Screen.DishDetail("mex-4"), detail.screen)
        val back = detail.back()
        assertEquals(Screen.Map, back.screen)
        assertEquals("MEX", back.selectedCountry)
    }

    @Test
    fun backOnTheMapClosesTheSelectionThenLeavesTheApp() {
        val selected = onMap.selecting("PER")!!
        assertTrue(selected.canGoBack())
        val closed = selected.back()
        assertNull(closed.selectedCountry)
        assertFalse(closed.canGoBack())
        assertFalse(onMap.copy(screen = Screen.Splash).canGoBack())
        assertTrue(selected.openingDish("per-1").canGoBack())
    }

    @Test
    fun openingAnUnknownDishDoesNothing() {
        assertEquals(onMap, onMap.openingDish("nope"))
    }

    @Test
    fun countryStatesCoverOnlyCountriesWithRecipes() {
        val states = onMap.countryStates()
        assertEquals(setOf("PER", "MEX", "ITA", "CZE", "JPN"), states.keys)
    }

    // --- Cooking mode ---

    private val mexSteps = DishSteps("mex-4", listOf("Pot"), "Serve it.", List(3) { Step("Step ${it + 1}") })

    private val onDetail = onMap.selecting("MEX")!!.openingDish("mex-4")

    private fun AppUiState.page() = (screen as Screen.Cooking).page

    @Test
    fun openingADishResetsServingsToTheDishDefault() {
        assertEquals(2, onDetail.servings)
        assertEquals(6, onDetail.withServings(6).servings)
        assertEquals(12, onDetail.withServings(40).servings)
        assertEquals(2, onDetail.withServings(6).back().openingDish("mex-4").servings)
    }

    @Test
    fun startCookingOpensThePrepChecklist() {
        val prep = onDetail.startingCooking(mexSteps)
        assertEquals(Screen.Cooking("mex-4", 0), prep.screen)
        assertEquals(4, prep.lastCookingPage)
        // Only from the dish detail of the same dish.
        assertEquals(onMap, onMap.startingCooking(mexSteps))
        assertEquals(Screen.DishDetail("per-1"), onMap.openingDish("per-1").startingCooking(mexSteps).screen)
    }

    @Test
    fun nextAndPreviousStopAtPrepAndFinish() {
        var s = onDetail.startingCooking(mexSteps)
        assertEquals(0, s.cookPrevious().page())
        assertFalse(s.leftPrep)
        repeat(4) { s = s.cookNext() }
        assertEquals(4, s.page())
        assertTrue(s.leftPrep)
        assertEquals(4, s.cookNext().page(), "finish is the last page")
        assertEquals(3, s.cookPrevious().page(), "Back to steps goes to the last step")
        // Back on step 1 returns to prep, and the pulse stays off.
        val prepAgain = onDetail.startingCooking(mexSteps).cookNext().cookPrevious()
        assertEquals(0, prepAgain.page())
        assertTrue(prepAgain.leftPrep)
    }

    @Test
    fun exitKeepsServingsAndSelection() {
        val cooking = onDetail.withServings(6).startingCooking(mexSteps).cookNext().cookNext()
        val exited = cooking.exitingCooking()
        assertEquals(Screen.DishDetail("mex-4"), exited.screen)
        assertEquals(6, exited.servings)
        assertEquals("MEX", exited.selectedCountry)
        assertNull(exited.cookingSteps)
    }

    @Test
    fun systemBackInCookingGoesToThePreviousPageThenExits() {
        val step2 = onDetail.startingCooking(mexSteps).cookNext().cookNext()
        assertTrue(step2.canGoBack())
        assertEquals(1, step2.back().page())
        assertEquals(0, step2.back().back().page())
        assertEquals(Screen.DishDetail("mex-4"), step2.back().back().back().screen)
    }
}
