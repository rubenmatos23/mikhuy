package com.crazyapps.mikhuy.ui

import com.crazyapps.mikhuy.data.SampleContent
import com.crazyapps.mikhuy.data.SampleProgress
import com.crazyapps.mikhuy.map.WorldMap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NavigationTest {

    private val world = WorldMap.parse("W 10 10\nC PER|Peru|South America\nR 0,0 1,0 1,1")

    private val onMap = AppUiState(
        screen = Screen.Map,
        countries = SampleContent.countries,
        progress = SampleProgress.progress,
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
        val detail = onMap.selecting("MEX")!!.openingDish("mex-pozole-rojo")
        assertEquals(Screen.DishDetail("mex-pozole-rojo"), detail.screen)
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
        assertTrue(selected.openingDish("per-ceviche").canGoBack())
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
}
