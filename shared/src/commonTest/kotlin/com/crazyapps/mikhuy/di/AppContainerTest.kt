package com.crazyapps.mikhuy.di

import com.crazyapps.mikhuy.config.AppConfig
import com.crazyapps.mikhuy.config.AppPlatform
import com.crazyapps.mikhuy.config.DataMode
import com.crazyapps.mikhuy.contract.ContractFixtures
import com.crazyapps.mikhuy.data.DataError
import com.crazyapps.mikhuy.data.GameRepository
import com.crazyapps.mikhuy.data.Loaded
import com.crazyapps.mikhuy.data.auth.FakeSecureStore
import com.crazyapps.mikhuy.data.source.FileJsonCache
import com.crazyapps.mikhuy.game.CountryState
import com.crazyapps.mikhuy.model.Amount
import com.crazyapps.mikhuy.model.ContinentId
import com.crazyapps.mikhuy.model.Country
import com.crazyapps.mikhuy.model.Difficulty
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.DishStatus
import com.crazyapps.mikhuy.model.DishSteps
import com.crazyapps.mikhuy.model.Ingredient
import com.crazyapps.mikhuy.model.PlayerProgress
import com.crazyapps.mikhuy.model.Step
import com.crazyapps.mikhuy.ui.passport.LoadState
import com.crazyapps.mikhuy.ui.passport.PassportViewModel
import com.crazyapps.mikhuy.ui.settings.SettingsUiState
import com.crazyapps.mikhuy.ui.settings.SettingsViewModel
import com.russhwolf.settings.MapSettings
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.io.IOException
import kotlinx.io.files.Path
import kotlinx.io.files.SystemTemporaryDirectory

/** The whole data layer in remote mode: what a 401, a lost connection and a pasted token do. */
@OptIn(ExperimentalCoroutinesApi::class)
class AppContainerTest {

    private val cacheDir = Path(SystemTemporaryDirectory, "mikhuy-container-${Random.nextLong().toULong()}").toString()
    private val settings = MapSettings()
    private val requests = mutableListOf<HttpRequestData>()
    private val sampleReads = mutableListOf<String>()
    private val log = mutableListOf<String>()

    private enum class Backend { Ok, Unauthorized, ServerError, Offline }

    private var backend = Backend.Ok

    private val endpoints = mapOf(
        "/v1/home" to "home.json",
        "/v1/settings" to "settings.json",
        "/v1/passport" to "passport.json",
        "/v1/passport/countries/ITA" to "passport-country-ITA.json",
        "/v1/countries/ITA/dishes" to "country-dishes-ITA.json",
        "/v1/dishes/ita-carbonara" to "dish-ita-carbonara.json",
        "/v1/dishes/ita-carbonara/steps" to "dish-steps-ita-carbonara.json",
    )

    /** Bundled recipe content: one dish, cooked with 82. Records every read. */
    private val contentReads = mutableListOf<String>()
    private val bundled = object : GameRepository {
        val carbonara = Dish(
            "ita-carbonara", "ITA", "Spaghetti carbonara", Difficulty.Easy, 25, 4, "About", "History",
            listOf(Ingredient("spaghetti", Amount.Measured(400.0, "g"), "Spaghetti"), Ingredient("black-pepper", Amount.Text("To taste"), "Black pepper")),
        )
        override suspend fun countries() = listOf(Country("ITA", "Italy", listOf(carbonara))).also { contentReads += "countries" }
        override suspend fun progress() = PlayerProgress(bestScores = mapOf("ita-carbonara" to 82)).also { contentReads += "progress" }
        override suspend fun steps(dish: Dish) =
            DishSteps(dish.id, listOf("Pot"), "Serve.", listOf(Step("Boil.", listOf("spaghetti")), Step("Season.", listOf("black-pepper")))).also { contentReads += "steps" }
    }

    private fun container(
        token: String = "0123456789abcdef",
        debug: Boolean = true,
        mode: DataMode? = null,
        baseUrl: String = "https://api.example.test/v1/",
    ) = AppContainer(
        AppPlatform(AppConfig(mode, baseUrl, token, debugTools = debug), settings, cacheDir, FakeSecureStore()),
        engine = MockEngine { request ->
            requests += request
            when (backend) {
                Backend.Ok -> respond(
                    ContractFixtures.files.getValue(endpoints.getValue(request.url.encodedPath)),
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
                Backend.Unauthorized -> respondError(HttpStatusCode.Unauthorized)
                Backend.ServerError -> respondError(HttpStatusCode.InternalServerError)
                Backend.Offline -> throw IOException("no network")
            }
        },
        localRead = { sampleReads += it; error("the bundled sample must not be read") },
        game = bundled,
        apiLogger = { log += it },
    )

    private suspend fun AppContainer.loadAll(): List<Loaded<*>> =
        listOf(home.load(), settings.load(), passport.load(), passportCountry.load("ITA"))

    private suspend fun cached() = listOf("home", "settings", "passport", "passport/countries/ITA")
        .filter { FileJsonCache(cacheDir).read(it) != null }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun a401DeletesTheCacheOfEveryEndpointAndFails() = runTest {
        val app = container()
        app.loadAll().forEach { assertIs<Loaded.Fresh<*>>(it) }
        assertEquals(4, cached().size)
        app.deviceStore.cookingRemindersOverride = false
        app.deviceStore.lastContinent = ContinentId.Europe

        backend = Backend.Unauthorized
        assertEquals(Loaded.Failed(DataError.Unauthorized), app.home.load())
        assertEquals(emptyList(), cached())
        // Offline afterwards: nothing old comes back.
        backend = Backend.Offline
        app.loadAll().forEach { assertEquals(Loaded.Failed(DataError.Offline), it) }
        // Device-only state is kept.
        assertEquals(false, app.deviceStore.cookingRemindersOverride)
        assertEquals(ContinentId.Europe, app.deviceStore.lastContinent)
    }

    @Test
    fun a401OnAPostDeletesTheCacheToo() = runTest {
        val app = container()
        app.loadAll()
        backend = Backend.Unauthorized
        assertEquals(Loaded.Failed(DataError.Unauthorized), app.review.request("att_0001"))
        assertEquals(emptyList(), cached())
    }

    @Test
    fun remoteModeNeverReadsTheBundledSample() = runTest {
        val app = container()
        for (state in listOf(Backend.Offline, Backend.ServerError, Backend.Unauthorized)) {
            backend = state
            app.loadAll().forEach { assertIs<Loaded.Failed>(it) }
            assertIs<Loaded.Failed>(app.attempts.submit("ita-carbonara", ByteArray(1)))
        }
        assertNull(app.localSimulation)
        assertEquals(DataMode.Remote, container(baseUrl = "", mode = DataMode.Remote).dataMode)
        assertEquals(emptyList(), sampleReads)
    }

    private suspend fun AppContainer.loadRecipes(): List<Loaded<*>> =
        listOf(countryDishes.load("ITA"), dishes.load("ita-carbonara", "ITA"), dishSteps.load("ita-carbonara"))

    @Test
    fun recipeEndpointsLoadRemotelyAndFallBackToTheirCache() = runTest {
        val app = container()
        app.loadRecipes().forEach { assertIs<Loaded.Fresh<*>>(it) }
        assertEquals(CountryState.InProgress, app.countryDishes.load("ITA").valueOrNull!!.state)
        assertEquals(
            listOf("/v1/countries/ITA/dishes", "/v1/dishes/ita-carbonara", "/v1/dishes/ita-carbonara/steps"),
            requests.take(3).map { it.url.encodedPath },
        )
        // The connection drops: the cached copies, never the bundled content.
        backend = Backend.Offline
        app.loadRecipes().forEach {
            assertIs<Loaded.Stale<*>>(it)
            assertEquals(DataError.Offline, it.error)
        }
        backend = Backend.ServerError
        app.loadRecipes().forEach { assertIs<Loaded.Stale<*>>(it) }
        assertEquals(emptyList(), contentReads)
    }

    @Test
    fun recipeEndpointsFailWithoutACacheAndNeverReadTheBundledContent() = runTest {
        val app = container()
        assertNull(app.localContent, "the view model gets no bundled recipes in remote mode")
        for (state in listOf(Backend.Offline, Backend.ServerError, Backend.Unauthorized)) {
            backend = state
            app.loadRecipes().forEach { assertIs<Loaded.Failed>(it) }
        }
        assertEquals(Loaded.Failed(DataError.Offline), container().also { backend = Backend.Offline }.dishSteps.load("ita-carbonara"))
        assertEquals(emptyList(), contentReads)
        assertEquals(emptyList(), sampleReads)
    }

    @Test
    fun aDishIdOrCodeThatWouldChangeThePathIsRefused() = runTest {
        val app = container()
        assertIs<Loaded.Failed>(app.countryDishes.load("../home"))
        assertIs<Loaded.Failed>(app.dishes.load("a/b", "ITA"))
        assertIs<Loaded.Failed>(app.dishSteps.load("x?y=1"))
        assertEquals(emptyList(), requests)
    }

    @Test
    fun localModeBuildsTheRecipePayloadsFromTheBundledContent() = runTest {
        val app = container(token = "")
        assertEquals(DataMode.Local, app.dataMode)
        assertNotNull(app.localContent)

        val italy = assertIs<Loaded.Fresh<*>>(app.countryDishes.load("ITA")).value as com.crazyapps.mikhuy.model.CountryDishes
        assertEquals(CountryState.Conquered, italy.state, "its only dish is cooked")
        assertEquals(DishStatus.Cooked, italy.dishes.single().status)
        assertEquals(82, italy.dishes.single().bestScore)

        val detail = app.dishes.load("ita-carbonara", "ITA").valueOrNull!!
        assertEquals(listOf(Amount.Measured(400.0, "g"), Amount.Text("To taste")), detail.dish.ingredients.map { it.amount })
        assertEquals(82, detail.cookedScore)
        assertEquals(listOf("spaghetti"), app.dishSteps.load("ita-carbonara").valueOrNull!!.steps.first().ingredientIds)

        assertIs<Loaded.Failed>(app.countryDishes.load("PER"), "no bundled content for it")
        assertEquals(emptyList(), requests, "no network in local mode")
    }

    @Test
    fun offlineWithACachedCopyIsStale() = runTest {
        val app = container()
        app.loadAll()
        backend = Backend.Offline
        app.loadAll().forEach {
            assertIs<Loaded.Stale<*>>(it)
            assertEquals(DataError.Offline, it.error)
        }
    }

    @Test
    fun screensWithDataShowRetryAfterA401AndRecover() = runTest {
        val app = container()
        val settingsScreen = SettingsViewModel(app.settings, app.deviceStore)
        val passport = PassportViewModel(app.passport, app.passportCountry)
        settingsScreen.load()
        passport.loadPassport()
        passport.loadCountry("ITA")
        settingsScreen.state.first { it is SettingsUiState.Ready }
        passport.passport.first { it is LoadState.Ready }
        passport.countries.first { it["ITA"] is LoadState.Ready }

        backend = Backend.Unauthorized
        settingsScreen.load()
        settingsScreen.state.first { it == SettingsUiState.Failed }
        passport.loadPassport()
        passport.passport.first { it == LoadState.Failed }
        passport.countries.first { it["ITA"] == LoadState.Failed }

        backend = Backend.Ok
        settingsScreen.load()
        settingsScreen.state.first { it is SettingsUiState.Ready }
        passport.loadCountry("ITA")
        passport.countries.first { it["ITA"] is LoadState.Ready }
    }

    @Test
    fun aPastedTokenWinsUntilItIsCleared() = runTest {
        val build = container()
        build.loadAll()
        build.changeDebugToken("Token fedcba9876543210")
        assertEquals(emptyList(), cached(), "they may belong to another player")

        val pasted = container()
        assertTrue(pasted.hasPastedToken)
        pasted.home.load()
        assertEquals("Bearer fedcba9876543210", requests.last().headers[HttpHeaders.Authorization])

        pasted.changeDebugToken(null)
        val cleared = container()
        assertFalse(cleared.hasPastedToken)
        cleared.home.load()
        assertEquals("Bearer 0123456789abcdef", requests.last().headers[HttpHeaders.Authorization])
    }

    @Test
    fun aPastedTokenTurnsOnRemoteModeWhenTheBuildHasNone() {
        assertEquals(DataMode.Local, container(token = "").dataMode)
        settings.putString("debug.apiToken", "fedcba9876543210")
        assertEquals(DataMode.Remote, container(token = "").dataMode)
    }

    @Test
    fun releaseBuildsIgnoreAPastedToken() = runTest {
        settings.putString("debug.apiToken", "fedcba9876543210")
        val release = container(token = "", debug = false)
        assertNull(release.authTokens.current())
        assertEquals(DataMode.Local, release.dataMode)
        release.changeDebugToken("other")
        assertEquals("fedcba9876543210", settings.getStringOrNull("debug.apiToken"))
    }

    @Test
    fun startUpLogsOnlyTheEndOfTheToken() {
        container()
        val line = assertNotNull(log.singleOrNull())
        assertTrue("****cdef" in line, line)
        assertFalse("0123456789abcdef" in line, line)
        log.clear()
        container(token = "")
        assertTrue("API token: none" in log.single(), log.single())
    }
}
