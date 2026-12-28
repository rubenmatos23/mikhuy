package com.crazyapps.mikhuy.ui

import com.crazyapps.mikhuy.game.ConquestStats
import com.crazyapps.mikhuy.game.CountryState
import com.crazyapps.mikhuy.model.AttemptResult
import com.crazyapps.mikhuy.model.ContinentId
import com.crazyapps.mikhuy.model.ManualReviewState
import com.crazyapps.mikhuy.model.PendingReview
import com.crazyapps.mikhuy.model.ScoreBreakdown
import com.crazyapps.mikhuy.model.Country
import com.crazyapps.mikhuy.model.CountryProgress
import com.crazyapps.mikhuy.model.Home
import com.crazyapps.mikhuy.model.PlayerLevel
import com.crazyapps.mikhuy.model.CountryDishes
import com.crazyapps.mikhuy.model.DishDetail
import com.crazyapps.mikhuy.model.DishStatus
import com.crazyapps.mikhuy.ui.passport.LoadState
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

    private fun detail(id: String, servings: Int = 2) = DishDetail(
        Dish(id, id.take(3).uppercase(), "Dish $id", Difficulty.Easy, 10, servings, "", "", emptyList()),
        DishStatus.NotCooked,
        null,
    )

    private fun AppUiState.loaded(id: String, servings: Int = 2) = withDishDetail(id, LoadState.Ready(detail(id, servings)))

    /** "Start cooking", then the steps arrive. */
    private fun AppUiState.cooking(steps: DishSteps) = startingCooking().withCookingSteps(steps.dishId, LoadState.Ready(steps))

    private val onMap = AppUiState(
        screen = Screen.Map,
        countries = listOf("PER", "MEX", "ITA", "CZE", "JPN").map(::country),
        contentLoaded = true,
        homeLoaded = true,
        world = world,
        splashAnimationDone = true,
        home = Home(
            player = PlayerLevel(xp = 0, level = 1),
            conquest = ConquestStats(conquered = 0, total = 5),
            countries = listOf("PER", "MEX", "ITA", "CZE", "JPN")
                .associateWith { CountryProgress(it, CountryState.NotStarted, 0, 5) },
        ),
    )

    @Test
    fun splashWaitsForContentMapAndAnimation() {
        val splash = onMap.copy(screen = Screen.Splash)
        assertEquals(Screen.Map, splash.leaveSplashIfReady().screen)
        assertEquals(Screen.Splash, splash.copy(contentLoaded = false).leaveSplashIfReady().screen)
        assertEquals(Screen.Splash, splash.copy(homeLoaded = false).leaveSplashIfReady().screen)
        assertEquals(Screen.Splash, splash.copy(world = null).leaveSplashIfReady().screen)
        assertEquals(Screen.Splash, splash.copy(splashAnimationDone = false).leaveSplashIfReady().screen)
    }

    @Test
    fun withoutASessionTheSplashOpensTheLogin() {
        val splash = onMap.copy(screen = Screen.Splash, session = SessionState.SignedOut, homeLoaded = false)
        assertEquals(Screen.Login, splash.leaveSplashIfReady().screen)
        assertEquals(Screen.Splash, splash.copy(splashAnimationDone = false).leaveSplashIfReady().screen)
        assertEquals(Screen.Splash, splash.copy(world = null).leaveSplashIfReady().screen)
    }

    @Test
    fun anEndedSessionOpensTheLoginFromAnyScreenWithoutThePlayersData() {
        for (screen in listOf(Screen.Map, Screen.Settings, Screen.DishDetail("mex-1"), Screen.Cooking("mex-1", 1))) {
            val ended = onMap.copy(screen = screen, selectedCountry = "MEX").endingSession(SessionState.Expired)
            assertEquals(Screen.Login, ended.screen)
            assertEquals(SessionState.Expired, ended.session)
            assertNull(ended.home)
            assertNull(ended.selectedCountry)
            assertFalse(ended.canGoBack(), "Back leaves the app")
            assertEquals(ended, ended.back())
        }
        val splash = onMap.copy(screen = Screen.Splash, splashAnimationDone = false).endingSession(SessionState.Expired)
        assertEquals(Screen.Splash, splash.screen)
        assertEquals(Screen.Login, splash.copy(splashAnimationDone = true).leaveSplashIfReady().screen)
    }

    @Test
    fun signingInOpensTheMapUnlessTheSessionEndedAgain() {
        val login = onMap.endingSession(SessionState.Expired).copy(signIn = SignInStatus.InProgress)
        assertEquals(Screen.Login, login.enteringAfterSignIn().screen)
        val map = login.copy(session = SessionState.Active).enteringAfterSignIn()
        assertEquals(Screen.Map, map.screen)
        assertEquals(SignInStatus.Idle, map.signIn)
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

    // --- Settings ---

    @Test
    fun settingsOpensFromTheMapAndBackReturnsToIt() {
        val selected = onMap.selecting("MEX")!!
        val settings = selected.openingSettings()
        assertEquals(Screen.Settings, settings.screen)
        assertTrue(settings.canGoBack())
        val back = settings.back()
        assertEquals(Screen.Map, back.screen)
        assertEquals("MEX", back.selectedCountry, "the map keeps its selection")
        // Only from the map: dish detail has no settings button.
        val detail = selected.openingDish("mex-1")
        assertEquals(detail, detail.openingSettings())
    }

    // --- Score below 50 ---

    private fun result(dishId: String, score: Int, pending: PendingReview? = null) = AttemptResult(
        attemptId = "att_1", dishId = dishId, score = score, counts = score >= 50,
        breakdown = ScoreBreakdown(score, score, score), compliment = "", tip = "Tip", photoUrl = null, streakWeeks = 1,
        manualReview = ManualReviewState(canRequest = pending == null, pending = pending),
    )

    private val onFinish get() = onDetail.cooking(mexSteps).let { s -> (1..4).fold(s) { acc, _ -> acc.cookNext() } }

    @Test
    fun aScoreBelowFiftyShowsThePopupOverTheFinishPage() {
        val shown = onFinish.showingScore(result("mex-4", 42))
        assertTrue(shown.showsLowScore)
        assertEquals(ReviewRequestState.Idle, shown.reviewRequest)
        // 50 or more counts: no popup.
        assertFalse(onFinish.showingScore(result("mex-4", 50)).showsLowScore)
        // Only for the dish being cooked.
        assertFalse(onFinish.showingScore(result("per-1", 42)).showsLowScore)
        assertEquals(onMap, onMap.showingScore(result("mex-4", 42)))
    }

    @Test
    fun aScoreThatCountsReturnsToTheDishDetailAndEndsCooking() {
        for (score in listOf(50, 82)) {
            val passed = onFinish.showingScore(result("mex-4", score))
            assertEquals(Screen.DishDetail("mex-4"), passed.screen)
            assertEquals(ScoreMessageState(score, isNewBest = true), passed.scoreMessage)
            assertEquals(score, passed.dishDetail("mex-4")?.bestScore)
            assertEquals(DishStatus.Cooked, passed.dishDetail("mex-4")?.status)
            assertNull(passed.cookingSteps)
            assertNull(passed.scoreResult)
            // One Back leaves the dish: no cooking screen or second dish detail is left behind.
            assertEquals(Screen.Map, passed.back().screen)
            assertEquals("MEX", passed.back().selectedCountry)
            assertEquals(Screen.Cooking("mex-4", 0), passed.startingCooking().screen, "cooking starts again from the beginning")
            assertFalse(passed.startingCooking().leftPrep)
        }
    }

    @Test
    fun theResponseDecidesWhetherItCounts() {
        assertEquals(Screen.DishDetail("mex-4"), onFinish.showingScore(result("mex-4", 40).copy(counts = true)).screen)
        assertTrue(onFinish.showingScore(result("mex-4", 60).copy(counts = false)).showsLowScore)
    }

    @Test
    fun aLowerScoreKeepsTheBestAndIsNotANewBest() {
        val before = LoadState.Ready(detail("mex-4").copy(status = DishStatus.Cooked, bestScore = 82))
        for ((score, best) in listOf(60 to 82, 82 to 82, 90 to 90)) {
            val passed = onFinish.copy(dishDetail = before).showingScore(result("mex-4", score))
            assertEquals(best, passed.dishDetail("mex-4")?.bestScore)
            assertEquals(ScoreMessageState(score, isNewBest = score > 82), passed.scoreMessage)
        }
    }

    @Test
    fun afterAPassBackStillGoesToThePassportItCameFrom() {
        val from = Screen.PassportCountry("MEX", ContinentId.NorthAmerica)
        val passed = onFinish.copy(dishReturn = from).showingScore(result("mex-4", 82))
        assertEquals(from, passed.back().screen)
    }

    @Test
    fun leavingTheDishDetailDropsTheScoreMessage() {
        val passed = onFinish.showingScore(result("mex-4", 82))
        assertNull(passed.back().scoreMessage)
        assertNull(passed.startingCooking().scoreMessage)
    }

    @Test
    fun okOrBackClosesThePopupAndReturnsToDishDetail() {
        val shown = onFinish.showingScore(result("mex-4", 42)).withReviewRequest(ReviewRequestState.Requested)
        for (closed in listOf(shown.closingScore(), shown.back())) {
            assertEquals(Screen.DishDetail("mex-4"), closed.screen)
            assertNull(closed.scoreResult)
            assertEquals(ReviewRequestState.Idle, closed.reviewRequest)
            assertEquals("MEX", closed.selectedCountry)
        }
    }

    @Test
    fun reviewStateChangesOnlyWhileThePopupShows() {
        assertEquals(onFinish, onFinish.withReviewRequest(ReviewRequestState.Sending))
        val shown = onFinish.showingScore(result("mex-4", 42))
        assertEquals(ReviewRequestState.AlreadyPending, shown.withReviewRequest(ReviewRequestState.AlreadyPending).reviewRequest)
    }

    // --- Passport ---

    private val onPassport = onMap.openingSettings().openingPassport(ContinentId.SouthAmerica)

    @Test
    fun passportOpensFromSettingsOnTheGivenContinent() {
        assertEquals(Screen.Passport(ContinentId.SouthAmerica), onPassport.screen)
        assertEquals(onMap, onMap.openingPassport(ContinentId.Europe), "only from settings")
        assertEquals(Screen.Settings, onPassport.back().screen)
    }

    @Test
    fun backFromACountryKeepsTheContinent() {
        val country = onPassport.choosingContinent(ContinentId.Europe).openingPassportCountry("ITA")
        assertEquals(Screen.PassportCountry("ITA", ContinentId.Europe), country.screen)
        assertTrue(country.canGoBack())
        assertEquals(Screen.Passport(ContinentId.Europe), country.back().screen)
    }

    @Test
    fun aDishOpenedFromThePassportReturnsToItsCountry() {
        val country = onPassport.choosingContinent(ContinentId.Europe).openingPassportCountry("ITA")
        val detail = country.openingDishFromPassport("ita-4").loaded("ita-4")
        assertEquals(Screen.DishDetail("ita-4"), detail.screen)
        assertEquals("ITA", detail.selectedCountry, "the dish's country")
        // Through cooking mode and back out, Back still returns to the passport country.
        val afterCooking = detail.cooking(DishSteps("ita-4", emptyList(), "", List(1) { Step("s") })).exitingCooking()
        val back = afterCooking.back()
        assertEquals(Screen.PassportCountry("ITA", ContinentId.Europe), back.screen)
        assertNull(back.dishReturn)
        // Opened from the map, Back goes to the map.
        assertEquals(Screen.Map, back.back().back().back().openingDish("ita-4").back().screen)
    }

    // --- Home payload (GET /home) ---

    private fun progress(code: String, state: CountryState, cooked: Int) = CountryProgress(code, state, cooked, 5)

    /** PER conquered, MEX 3 of 5, FRA listed without bundled recipes; ITA, CZE and JPN missing (locked). */
    private val withHome = onMap.copy(
        home = Home(
            player = PlayerLevel(xp = 95, level = 2),
            conquest = ConquestStats(conquered = 1, total = 30),
            countries = listOf(
                progress("PER", CountryState.Conquered, 5),
                progress("MEX", CountryState.InProgress, 3),
                progress("FRA", CountryState.NotStarted, 0),
            ).associateBy { it.code },
        ),
    )

    @Test
    fun thePayloadDecidesTheMapStates() {
        val states = withHome.countryStates()
        assertEquals(CountryState.Conquered, states["PER"])
        assertEquals(CountryState.InProgress, states["MEX"])
        assertEquals(CountryState.NotStarted, states["FRA"])
        assertNull(states["ITA"], "missing from the payload: drawn locked")
        assertEquals(CountryState.Locked, withHome.stateOf("ITA"))
    }

    @Test
    fun withoutThePayloadNothingIsDrawnFromAnotherSource() {
        // Progress on the device (the sample) must not stand in for the missing payload.
        val failed = onMap.selecting("PER")!!.copy(home = null)
        assertTrue(failed.countryStates().isEmpty())
        assertEquals(CountryState.Locked, failed.stateOf("PER"))
        assertEquals(0, failed.cookedCount("PER"))
        assertNull(failed.topBarStats)
        assertFalse(failed.canGoBack(), "the retry screen hides the selection")
        assertEquals(Screen.Settings, failed.openingSettings().screen, "settings stays reachable")
    }

    @Test
    fun cookedCountsAndTopBarComeFromThePayload() {
        assertEquals(3, withHome.cookedCount("MEX"))
        assertEquals(0, withHome.cookedCount("ITA"))
        val stats = withHome.topBarStats!!
        assertEquals(ConquestStats(1, 30), stats.conquest)
        assertEquals(95, stats.chefXp)
        assertEquals(2, stats.chefLevel)
    }

    @Test
    fun lockedOrContentlessCountriesShowComingSoon() {
        assertNull(withHome.selecting("ITA"), "missing from the payload")
        assertNull(withHome.selecting("FRA"), "in the payload, but no recipes in the app")
        assertEquals("MEX", withHome.selecting("MEX")?.selectedCountry)
    }

    @Test
    fun remoteModeOpensEveryCountryOfTheHomePayload() {
        val remote = withHome.copy(countries = emptyList(), requiresBundledRecipes = false)
        assertEquals("FRA", remote.selecting("FRA")?.selectedCountry, "its recipes come from the backend")
        assertNull(remote.selecting("ITA"), "still locked")
    }

    // --- Country panel (GET /countries/{code}/dishes) ---

    private fun panel(code: String) = LoadState.Ready(CountryDishes(code, "Name $code", CountryState.InProgress, 3, 5, emptyList()))

    @Test
    fun thePanelLoadsForTheSelectedCountryOnly() {
        val mex = onMap.selecting("MEX")!!
        assertEquals(LoadState.Loading, mex.countryDishes)
        val loaded = mex.withCountryDishes("MEX", panel("MEX"))
        assertEquals("Name MEX", loaded.countryName("MEX"))
        assertEquals(loaded, loaded.withCountryDishes("PER", panel("PER")), "an answer for a country no longer selected")
        // Selecting it again keeps what is on screen while it reloads; another country starts empty.
        assertEquals(panel("MEX"), loaded.selecting("MEX")!!.countryDishes)
        assertEquals(LoadState.Loading, loaded.selecting("PER")!!.countryDishes)
        assertNull(loaded.back().countryDishes)
        // Through dish detail and back, the panel is still there.
        assertEquals(panel("MEX"), loaded.openingDish("mex-1").back().countryDishes)
    }

    // --- Cooking mode ---

    private val mexSteps = DishSteps("mex-4", listOf("Pot"), "Serve it.", List(3) { Step("Step ${it + 1}") })

    private val onDetail = onMap.selecting("MEX")!!.openingDish("mex-4").loaded("mex-4")

    private fun AppUiState.page() = (screen as Screen.Cooking).page

    @Test
    fun openingADishResetsServingsToTheDishDefault() {
        assertEquals(2, onDetail.servings)
        assertEquals(6, onDetail.withServings(6).servings)
        assertEquals(12, onDetail.withServings(40).servings)
        assertEquals(2, onDetail.withServings(6).back().openingDish("mex-4").loaded("mex-4").servings)
        // A reload (after a scored photo) keeps the servings the player chose.
        assertEquals(6, onDetail.withServings(6).loaded("mex-4").servings)
    }

    @Test
    fun theDishDetailLoadsAfterOpening() {
        val opened = onMap.selecting("MEX")!!.openingDish("mex-4")
        assertEquals(LoadState.Loading, opened.dishDetail)
        assertNull(opened.dishDetail("mex-4"))
        assertEquals(opened, opened.cooking(mexSteps), "nothing to cook before the dish is there")
        // An answer for another dish, or after leaving, is ignored.
        assertEquals(opened, opened.loaded("mex-1"))
        assertEquals(LoadState.Failed, opened.withDishDetail("mex-4", LoadState.Failed).dishDetail)
        assertEquals(opened.back(), opened.back().loaded("mex-4"))
    }

    @Test
    fun startCookingOpensThePrepChecklist() {
        val prep = onDetail.cooking(mexSteps)
        assertEquals(Screen.Cooking("mex-4", 0), prep.screen)
        assertEquals(4, prep.lastCookingPage)
        // Only from a loaded dish detail.
        assertEquals(onMap, onMap.cooking(mexSteps))
        val loading = onDetail.startingCooking()
        assertEquals(Screen.Cooking("mex-4", 0), loading.screen)
        assertEquals(LoadState.Loading, loading.cookingSteps)
        assertEquals(-1, loading.lastCookingPage)
        assertEquals(loading, loading.withCookingSteps("per-1", LoadState.Ready(mexSteps)), "steps of another dish")
        assertEquals(LoadState.Failed, loading.withCookingSteps("mex-4", LoadState.Failed).cookingSteps)
        assertEquals(Screen.DishDetail("mex-4"), loading.back().screen, "Back while loading leaves cooking")
    }

    @Test
    fun nextAndPreviousStopAtPrepAndFinish() {
        var s = onDetail.cooking(mexSteps)
        assertEquals(0, s.cookPrevious().page())
        assertFalse(s.leftPrep)
        repeat(4) { s = s.cookNext() }
        assertEquals(4, s.page())
        assertTrue(s.leftPrep)
        assertEquals(4, s.cookNext().page(), "finish is the last page")
        assertEquals(3, s.cookPrevious().page(), "Back to steps goes to the last step")
        // Back on step 1 returns to prep, and the pulse stays off.
        val prepAgain = onDetail.cooking(mexSteps).cookNext().cookPrevious()
        assertEquals(0, prepAgain.page())
        assertTrue(prepAgain.leftPrep)
    }

    @Test
    fun exitKeepsServingsAndSelection() {
        val cooking = onDetail.withServings(6).cooking(mexSteps).cookNext().cookNext()
        val exited = cooking.exitingCooking()
        assertEquals(Screen.DishDetail("mex-4"), exited.screen)
        assertEquals(6, exited.servings)
        assertEquals("MEX", exited.selectedCountry)
        assertNull(exited.cookingSteps)
    }

    @Test
    fun systemBackInCookingGoesToThePreviousPageThenExits() {
        val step2 = onDetail.cooking(mexSteps).cookNext().cookNext()
        assertTrue(step2.canGoBack())
        assertEquals(1, step2.back().page())
        assertEquals(0, step2.back().back().page())
        assertEquals(Screen.DishDetail("mex-4"), step2.back().back().back().screen)
    }
}
