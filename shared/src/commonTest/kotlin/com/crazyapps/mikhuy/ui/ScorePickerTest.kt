package com.crazyapps.mikhuy.ui

import androidx.lifecycle.viewModelScope
import com.crazyapps.mikhuy.config.AppConfig
import com.crazyapps.mikhuy.config.AppPlatform
import com.crazyapps.mikhuy.config.DataMode
import com.crazyapps.mikhuy.contract.ContractFixtures
import com.crazyapps.mikhuy.data.DataError
import com.crazyapps.mikhuy.data.GameRepository
import com.crazyapps.mikhuy.data.api.ApiJson
import com.crazyapps.mikhuy.data.api.dto.AttemptResultDto
import com.crazyapps.mikhuy.data.auth.FakeSecureStore
import com.crazyapps.mikhuy.di.AppContainer
import com.crazyapps.mikhuy.game.CountryState
import com.crazyapps.mikhuy.map.WorldMap
import com.crazyapps.mikhuy.model.Country
import com.crazyapps.mikhuy.model.Difficulty
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.DishStatus
import com.crazyapps.mikhuy.model.DishSteps
import com.crazyapps.mikhuy.model.PlayerProgress
import com.crazyapps.mikhuy.model.Step
import com.crazyapps.mikhuy.ui.passport.LoadState
import com.russhwolf.settings.MapSettings
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.io.files.Path
import kotlinx.io.files.SystemTemporaryDirectory

/** Debug builds: "Test score" → score wheel → `POST /attempts` → the result, through the real view model and data layer. */
@OptIn(ExperimentalCoroutinesApi::class)
class ScorePickerTest {

    private val dishIds = listOf("ita-carbonara", "ita-tiramisu", "ita-risotto-milanese", "ita-pizza-margherita", "ita-lasagne")

    /** Italy with 2 of 5 cooked, as in the example files. */
    private val bundled = object : GameRepository {
        val italy = Country("ITA", "Italy", dishIds.map { Dish(it, "ITA", it, Difficulty.Easy, 25, 4, "", "", emptyList()) })
        override suspend fun countries() = listOf(italy)
        override suspend fun progress() =
            PlayerProgress(bestScores = mapOf("ita-carbonara" to 82, "ita-tiramisu" to 76, "ita-risotto-milanese" to 42))
        override suspend fun steps(dish: Dish) = DishSteps(dish.id, listOf("Pot"), "Serve.", listOf(Step("Boil.")))
    }

    private val gets = mutableListOf<String>()
    private val posts = mutableListOf<String>()
    private var status = HttpStatusCode.OK
    private var getStatus = HttpStatusCode.OK

    /** Set to hold the answer of `POST /attempts` back. */
    private var gate: CompletableDeferred<Unit>? = null

    private val getFiles = mapOf(
        "home" to "home.json",
        "countries/ITA/dishes" to "country-dishes-ITA.json",
        "dishes/ita-carbonara" to "dish-ita-carbonara.json",
        "dishes/ita-carbonara/steps" to "dish-steps-ita-carbonara.json",
    )

    private val engine = MockEngine { request ->
        val path = request.url.encodedPath.removePrefix("/v1/")
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        if (request.method == HttpMethod.Post) {
            val body = request.body.toByteArray().decodeToString()
            posts += "$path ${request.body.contentType}\n$body"
            gate?.await()
            if (status != HttpStatusCode.OK) return@MockEngine respondError(status)
            // Answers like the backend: the score that was sent.
            val score = body.substringAfter("simulatedScore").substringAfter("\r\n\r\n").substringBefore("\r\n").toInt()
            val sample = ApiJson.decodeFromString<AttemptResultDto>(ContractFixtures.files.getValue("attempt-result.json"))
            respond(ApiJson.encodeToString(sample.copy(dishId = "ita-carbonara", score = score, counts = score >= 50)), headers = json)
        } else {
            gets += path
            if (getStatus != HttpStatusCode.OK) return@MockEngine respondError(getStatus)
            respond(ContractFixtures.files.getValue(getFiles.getValue(path)), headers = json)
        }
    }

    private fun container(mode: DataMode, debug: Boolean = true) = AppContainer(
        AppPlatform(
            AppConfig(mode, "https://api.example.test/v1/", apiToken = "0123456789abcdef", debugTools = debug),
            MapSettings(),
            Path(SystemTemporaryDirectory, "mikhuy-picker-${Random.nextLong().toULong()}").toString(),
            FakeSecureStore(),
        ),
        engine = engine,
        localRead = { file ->
            ContractFixtures.files.getValue(if (file == "passport/countries/ITA.json") "passport-country-ITA.json" else file)
        },
        game = bundled,
        apiLogger = null,
    )

    private val viewModels = mutableListOf<AppViewModel>()

    /** Stops the view models at the end: a reload still running would use the main dispatcher after its reset. */
    private fun pickerTest(block: suspend TestScope.() -> Unit) = runTest {
        try {
            block()
        } finally {
            withContext(NonCancellable) {
                viewModels.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() }
            }
        }
    }

    private fun viewModel(app: AppContainer) = AppViewModel(
        localContent = app.localContent,
        homeRepository = app.home,
        countryDishesRepository = app.countryDishes,
        dishRepository = app.dishes,
        stepsRepository = app.dishSteps,
        deviceStore = app.deviceStore,
        reviews = app.review,
        attempts = app.attempts,
        simulatedAttempts = app.simulatedAttempts,
        unauthorized = app.unauthorized,
        loadWorld = { WorldMap.parse("W 10 10\nC ITA|Italy|Europe\nR 0,0 1,0 1,1") },
    ).also { viewModels += it }

    /** Opens [dishId] and cooks it up to the finish page. */
    private suspend fun AppViewModel.finishCooking(dishId: String = "ita-carbonara") {
        onSplashAnimationDone()
        state.first { it.screen == Screen.Map }
        assertTrue(selectCountry("ITA"))
        state.first { it.countryDishes is LoadState.Ready }
        openDish(dishId)
        state.first { it.dishDetail(dishId) != null }
        startCooking()
        val last = state.first { it.readySteps != null }.lastCookingPage
        repeat(last) { cookNext() }
    }

    private suspend fun AppViewModel.send(score: Int): AppUiState {
        openScorePicker()
        chooseScore(score)
        sendScore()
        return state.first { !it.scoring }
    }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun testScoreOpensThePickerAt75AndCancelOrBackClosesIt() = pickerTest {
        val vm = viewModel(container(DataMode.Remote))
        vm.finishCooking()
        val finish = vm.state.value
        vm.openScorePicker()
        assertEquals(ScorePicker(score = 75), vm.state.value.scorePicker)
        vm.closeScorePicker()
        assertEquals(finish, vm.state.value)
        vm.openScorePicker()
        vm.back()
        assertEquals(finish, vm.state.value, "Back closes only the picker")
        assertEquals(emptyList(), posts)
    }

    @Test
    fun theRequestIsTheMultipartFormWithTheChosenScoreAndNoPhoto() = pickerTest {
        val vm = viewModel(container(DataMode.Remote))
        vm.finishCooking()
        vm.send(63)

        val request = posts.single()
        assertTrue(request.startsWith("attempts multipart/form-data"), request)
        fun field(name: String) = Regex("name=\"?$name\"?\r\n(?:[^\r\n]+\r\n)*\r\n([^\r\n]*)\r\n").find(request)?.groupValues?.get(1)
        assertEquals("ita-carbonara", field("dishId"), request)
        assertEquals("63", field("simulatedScore"), request)
        assertFalse("photo" in request, request)
    }

    @Test
    fun a49ShowsThePopupAndAPassReturnsToTheDish() = pickerTest {
        for (mode in DataMode.entries) {
            val low = viewModel(container(mode)).apply { finishCooking() }.send(49)
            assertTrue(low.showsLowScore, "$mode")
            assertEquals(49, low.scoreResult?.score)
            assertNull(low.scorePicker)
            assertTrue(low.screen is Screen.Cooking, "$mode")
            assertNull(low.scoreMessage)

            for (score in listOf(50, 82)) {
                val passed = viewModel(container(mode)).apply { finishCooking("ita-carbonara") }.send(score)
                assertFalse(passed.showsLowScore, "$mode")
                assertNull(passed.scorePicker)
                assertEquals(Screen.DishDetail("ita-carbonara"), passed.screen, "$mode")
                assertEquals(score, passed.scoreMessage?.score)
                assertNull(passed.cookingSteps)
                assertEquals(Screen.Map, passed.back().screen)
            }
        }
    }

    @Test
    fun theScoreMessageShowsOnce() = pickerTest {
        val vm = viewModel(container(DataMode.Remote))
        vm.finishCooking()
        assertEquals(82, vm.send(82).scoreMessage?.score)
        // It goes away by itself, on the same screen.
        assertEquals(Screen.DishDetail("ita-carbonara"), vm.state.first { it.scoreMessage == null }.screen)
        // Coming back to the dish later does not bring it back.
        vm.back()
        vm.openDish("ita-carbonara")
        assertNull(vm.state.first { it.dishDetail("ita-carbonara") != null }.scoreMessage)
    }

    @Test
    fun aFailedReloadAfterAPassKeepsTheNewBestScore() = pickerTest {
        val vm = viewModel(container(DataMode.Remote))
        vm.finishCooking()
        gets.clear()
        getStatus = HttpStatusCode.InternalServerError
        assertEquals(97, vm.send(97).dishDetail("ita-carbonara")?.bestScore)
        // The cached copy still has the old best score; it must not replace the new one.
        vm.state.first { !it.homeLoading && it.scoreMessage == null && "dishes/ita-carbonara" in gets }
        assertEquals(97, vm.state.value.dishDetail("ita-carbonara")?.bestScore)
    }

    @Test
    fun aSecondTapWhileSendingDoesNotCreateAnotherAttempt() = pickerTest {
        val vm = viewModel(container(DataMode.Remote))
        vm.finishCooking()
        val held = CompletableDeferred<Unit>().also { gate = it }
        vm.openScorePicker()
        vm.chooseScore(80)
        vm.sendScore()
        assertTrue(vm.state.value.scoring)
        vm.sendScore()
        vm.chooseScore(10)
        vm.closeScorePicker()
        vm.back()
        assertEquals(80, vm.state.value.scorePicker?.score, "the picker waits for the answer")
        held.complete(Unit)
        vm.state.first { !it.scoring }
        assertEquals(1, posts.size)
    }

    @Test
    fun anErrorKeepsTheScoreForTryAgain() = pickerTest {
        val vm = viewModel(container(DataMode.Remote))
        vm.finishCooking()
        for ((answer, error) in listOf(
            HttpStatusCode.InternalServerError to DataError.Http(500),
            HttpStatusCode.BadRequest to DataError.Http(400),
            HttpStatusCode.Unauthorized to DataError.Unauthorized,
        )) {
            status = answer
            val failed = vm.send(88)
            assertEquals(ScorePicker(88, error), failed.scorePicker)
            assertEquals(failed.lastCookingPage, (failed.screen as Screen.Cooking).page, "stays on the finish page")
            assertNull(failed.scoreMessage)
            assertNotNull(failed.dishDetail("ita-carbonara"), "the finish page and the picker stay on screen")
        }
        status = HttpStatusCode.OK
        vm.sendScore()
        assertNull(vm.state.first { !it.scoring }.scorePicker)
        assertEquals(4, posts.size)
    }

    @Test
    fun aSuccessReloadsTheMapThePanelAndTheDish() = pickerTest {
        val vm = viewModel(container(DataMode.Remote))
        vm.finishCooking()
        gets.clear()
        vm.send(80)
        vm.state.first { !it.homeLoading && gets.size >= 3 }
        assertEquals(setOf("home", "countries/ITA/dishes", "dishes/ita-carbonara"), gets.toSet())
    }

    @Test
    fun inLocalModeTheScoreShowsOnEveryScreen() = pickerTest {
        val app = container(DataMode.Local)
        val vm = viewModel(app)
        val before = app.settings.load().valueOrNull!!
        assertEquals(2, app.passportCountry.load("ITA").valueOrNull!!.dishesCooked)
        for (id in dishIds.drop(2)) {
            // The first one also gets a lower second score, which must not replace the best.
            vm.finishCooking(id)
            vm.send(95)
            vm.startCooking()
            val last = vm.state.first { it.readySteps != null }.lastCookingPage
            repeat(last) { vm.cookNext() }
            vm.send(60)
            assertEquals(95, vm.state.first { it.dishDetail(id)?.bestScore != null && !it.homeLoading }.dishDetail(id)?.bestScore)
            vm.back()
        }
        assertEquals(emptyList(), posts, "no network in local mode")
        assertEquals(CountryState.Conquered, vm.state.value.stateOf("ITA"))
        assertEquals(CountryState.Conquered, app.countryDishes.load("ITA").valueOrNull!!.state)

        val passport = app.passport.load().valueOrNull!!
        val italy = passport.continents.flatMap { it.countries }.first { it.code == "ITA" }
        assertEquals(CountryState.Conquered, italy.state)
        val dishes = app.passportCountry.load("ITA").valueOrNull!!
        assertEquals(5, dishes.dishesCooked)
        assertTrue(dishes.dishes.all { it.status == DishStatus.Cooked && it.cookedAt != null })

        val stats = app.settings.load().valueOrNull!!.stats
        assertEquals(5, stats.dishesCooked)
        assertEquals(95, stats.bestScore)
        assertEquals(before.stats.streakWeeks, stats.streakWeeks, "not simulated")
    }

    @Test
    fun releaseBuildsHaveNoPickerAndSendNothing() = pickerTest {
        for (mode in DataMode.entries) {
            val release = container(mode, debug = false)
            assertNull(release.simulatedAttempts)
            val vm = viewModel(release)
            assertFalse(vm.canChooseScore)
            vm.finishCooking()
            val finish = vm.state.value
            vm.openScorePicker()
            vm.sendScore()
            assertEquals(finish, vm.state.value)
        }
        assertFalse(AppConfig().debugTools, "off unless the app shell turns it on")
        assertEquals(emptyList(), posts)
    }
}
