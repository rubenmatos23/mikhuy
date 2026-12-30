package com.crazyapps.mikhuy.ui

import androidx.lifecycle.viewModelScope
import com.crazyapps.mikhuy.config.AppConfig
import com.crazyapps.mikhuy.config.AppPlatform
import com.crazyapps.mikhuy.config.DataMode
import com.crazyapps.mikhuy.contract.ContractFixtures
import com.crazyapps.mikhuy.data.DataError
import com.crazyapps.mikhuy.data.api.ApiJson
import com.crazyapps.mikhuy.data.api.dto.AttemptResultDto
import com.crazyapps.mikhuy.data.auth.FakeSecureStore
import com.crazyapps.mikhuy.di.AppContainer
import com.crazyapps.mikhuy.map.WorldMap
import com.crazyapps.mikhuy.model.RetakeReason
import com.crazyapps.mikhuy.ui.passport.LoadState
import com.crazyapps.mikhuy.ui.photo.DishPhoto
import com.crazyapps.mikhuy.ui.photo.PhotoStep
import com.russhwolf.settings.MapSettings
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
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
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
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
import kotlinx.io.IOException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemTemporaryDirectory

/** "Take photo" → camera → preview → `POST /attempts` → the result or what went wrong, through the real view model and data layer. */
@OptIn(ExperimentalCoroutinesApi::class)
class PhotoScoreTest {

    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val posts = mutableListOf<String>()

    /** What the backend answers to the photo. */
    private var answer: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = { score(82) }

    private fun MockRequestHandleScope.score(score: Int): HttpResponseData {
        val sample = ApiJson.decodeFromString<AttemptResultDto>(ContractFixtures.files.getValue("attempt-result.json"))
        return respond(ApiJson.encodeToString(sample.copy(dishId = "ita-carbonara", score = score, counts = score >= 50)), headers = json)
    }

    private fun refuse(status: HttpStatusCode, body: String) {
        answer = { respond(body, status, json) }
    }

    private val getFiles = mapOf(
        "home" to "home.json",
        "countries/ITA/dishes" to "country-dishes-ITA.json",
        "dishes/ita-carbonara" to "dish-ita-carbonara.json",
        "dishes/ita-carbonara/steps" to "dish-steps-ita-carbonara.json",
    )

    private val engine = MockEngine { request ->
        val path = request.url.encodedPath.removePrefix("/v1/")
        if (request.method == HttpMethod.Post) {
            posts += "$path\n" + request.body.toByteArray().decodeToString()
            answer(request)
        } else {
            respond(ContractFixtures.files.getValue(getFiles.getValue(path)), headers = json)
        }
    }

    private val viewModels = mutableListOf<AppViewModel>()

    private fun viewModel(): AppViewModel {
        val app = AppContainer(
            AppPlatform(
                AppConfig(DataMode.Remote, "https://api.example.test/v1/", apiToken = "0123456789abcdef"),
                MapSettings(),
                Path(SystemTemporaryDirectory, "mikhuy-photo-${Random.nextLong().toULong()}").toString(),
                FakeSecureStore(),
            ),
            engine = engine,
            apiLogger = null,
        )
        return AppViewModel(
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
    }

    /** Stops the view models at the end: a reload still running would use the main dispatcher after its reset. */
    private fun photoTest(block: suspend TestScope.() -> Unit) = runTest {
        try {
            block()
        } finally {
            withContext(NonCancellable) { viewModels.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } }
        }
    }

    /** A view model on the finish page of the carbonara. */
    private suspend fun finishPage(): AppViewModel = viewModel().apply {
        onSplashAnimationDone()
        state.first { it.screen == Screen.Map }
        assertTrue(selectCountry("ITA"))
        state.first { it.countryDishes is LoadState.Ready }
        openDish("ita-carbonara")
        state.first { it.dishDetail("ita-carbonara") != null }
        startCooking()
        val last = state.first { it.readySteps != null }.lastCookingPage
        repeat(last) { cookNext() }
    }

    private val photo = DishPhoto("JPEG".encodeToByteArray())

    private suspend fun AppViewModel.shootAndSend(): AppUiState {
        onTakePhoto()
        onPhotoTaken(photo)
        sendPhoto()
        return state.first { !it.scoring }
    }

    private fun AppUiState.assertOnFinishPage() {
        assertEquals(lastCookingPage, assertIs<Screen.Cooking>(screen).page)
        assertNull(scoreResult)
        assertNull(scoreMessage)
    }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun takePhotoOpensTheCameraOnTheFinishPageOnly() = photoTest {
        val vm = finishPage()
        vm.cookPrevious()
        vm.onTakePhoto()
        assertNull(vm.state.value.photo)
        vm.cookNext()
        val finish = vm.state.value
        vm.onTakePhoto()
        assertEquals(PhotoStep.Camera, vm.state.value.photo)
        vm.back()
        assertEquals(finish, vm.state.value, "Back closes only the camera")
        vm.onPhotoTaken(photo)
        assertEquals(finish, vm.state.value, "a photo that arrives after leaving is dropped")
    }

    @Test
    fun aPhotoIsSentOnlyAfterUsePhoto() = photoTest {
        val vm = finishPage()
        vm.onTakePhoto()
        vm.onPhotoTaken(photo)
        assertEquals(PhotoStep.Preview(photo), vm.state.value.photo)
        vm.retakePhoto()
        assertEquals(PhotoStep.Camera, vm.state.value.photo)
        vm.sendPhoto()
        assertEquals(emptyList(), posts)
        vm.onPhotoTaken(photo)
        vm.closePhoto()
        assertNull(vm.state.value.photo, "leaving drops the photo")
        vm.sendPhoto()
        assertEquals(emptyList(), posts)
    }

    @Test
    fun theRequestHasTheDishAndThePhoto() = photoTest {
        finishPage().shootAndSend()
        val request = posts.single()
        assertTrue(request.startsWith("attempts\n"), request)
        assertTrue("ita-carbonara" in request && "JPEG" in request && "image/jpeg" in request, request)
        assertFalse("simulatedScore" in request, request)
    }

    @Test
    fun from50TheDishCountsAndCookingEnds() = photoTest {
        for (score in listOf(50, 97)) {
            answer = { score(score) }
            val passed = finishPage().shootAndSend()
            assertEquals(Screen.DishDetail("ita-carbonara"), passed.screen)
            assertEquals(score, passed.scoreMessage?.score)
            assertNull(passed.photo, "the photo is dropped")
        }
    }

    @Test
    fun below50ThePopupShows() = photoTest {
        answer = { score(49) }
        val low = finishPage().shootAndSend()
        assertTrue(low.showsLowScore)
        assertEquals(49, low.scoreResult?.score)
        assertNull(low.photo, "the photo is dropped")
    }

    @Test
    fun everyRetakeReasonGoesBackToTheCameraWithoutAScore() = photoTest {
        val vm = finishPage()
        for ((reason, expected) in listOf(
            "not_food" to RetakeReason.NotFood,
            "wrong_dish" to RetakeReason.WrongDish,
            "not_a_real_dish" to RetakeReason.NotARealDish,
            "duplicate_photo" to RetakeReason.DuplicatePhoto,
            "something_new" to RetakeReason.Other,
        )) {
            refuse(HttpStatusCode.UnprocessableEntity, """{"version": 1, "error": "retake_needed", "reason": "$reason"}""")
            val refused = vm.shootAndSend()
            assertEquals(PhotoStep.Retake(expected), refused.photo)
            refused.assertOnFinishPage()
            vm.retakePhoto()
            assertEquals(PhotoStep.Camera, vm.state.value.photo)
            vm.closePhoto()
        }
    }

    @Test
    fun usedUpLimitsKeepTheCookingProgress() = photoTest {
        val vm = finishPage()
        val finish = vm.state.value
        for ((error, step) in listOf("scoring_limit_reached" to PhotoStep.ScoringLimit, "retake_limit_reached" to PhotoStep.RetakeLimit)) {
            refuse(HttpStatusCode.TooManyRequests, """{"version": 1, "error": "$error"}""")
            val refused = vm.shootAndSend()
            assertEquals(step, refused.photo)
            refused.assertOnFinishPage()
            vm.sendPhoto()
            vm.closePhoto()
            assertEquals(finish, vm.state.value)
        }
        assertEquals(2, posts.size)
    }

    @Test
    fun withoutAnAnswerThePhotoIsKeptForTryAgain() = photoTest {
        val vm = finishPage()
        val failures: List<Pair<DataError, suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData>> = listOf(
            DataError.Http(503) to { respond("""{"version": 1, "error": "scoring_unavailable"}""", HttpStatusCode.ServiceUnavailable, json) },
            DataError.Timeout to { throw HttpRequestTimeoutException(it) },
            DataError.Offline to { throw IOException("no network") },
        )
        for ((index, failure) in failures.withIndex()) {
            answer = failure.second
            if (index == 0) vm.shootAndSend() else vm.sendPhoto()
            val failed = vm.state.first { !it.scoring }
            val step = assertIs<PhotoStep.NotSent>(failed.photo)
            assertEquals(failure.first, step.error)
            assertSame(photo, step.photo)
            failed.assertOnFinishPage()
            assertEquals(index + 1, posts.size, "never sent again by itself")
        }
        answer = { score(82) }
        vm.sendPhoto()
        assertEquals(82, vm.state.first { !it.scoring }.scoreMessage?.score)
        assertEquals(4, posts.size)
    }

    @Test
    fun oneTapSendsOneRequest() = photoTest {
        val held = CompletableDeferred<Unit>()
        answer = { held.await(); score(82) }
        val vm = finishPage()
        vm.onTakePhoto()
        vm.onPhotoTaken(photo)
        vm.sendPhoto()
        vm.sendPhoto()
        // Nothing gets the player out while the attempt may already be saved.
        vm.retakePhoto()
        vm.closePhoto()
        vm.back()
        vm.onTakePhoto()
        vm.sendPhoto()
        assertEquals(PhotoStep.Judging(photo), vm.state.value.photo)
        held.complete(Unit)
        assertEquals(82, vm.state.first { !it.scoring }.scoreMessage?.score)
        assertEquals(1, posts.size)
    }

    @Test
    fun photosAreUploadedAtMost1600PixelsLong() {
        assertEquals(1600 to 1200, DishPhoto.uploadSize(4000, 3000))
        assertEquals(1200 to 1600, DishPhoto.uploadSize(3000, 4000))
        assertEquals(1600 to 1200, DishPhoto.uploadSize(1600, 1200))
        assertEquals(640 to 480, DishPhoto.uploadSize(640, 480), "never enlarged")
    }
}
