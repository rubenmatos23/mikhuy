package com.crazyapps.mikhuy.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crazyapps.mikhuy.data.GameRepository
import com.crazyapps.mikhuy.data.Loaded
import com.crazyapps.mikhuy.data.device.DeviceStore
import com.crazyapps.mikhuy.data.repo.AttemptsRepository
import com.crazyapps.mikhuy.data.repo.HomeRepository
import com.crazyapps.mikhuy.data.repo.ReviewRepository
import com.crazyapps.mikhuy.game.CountryState
import com.crazyapps.mikhuy.game.ProgressRules
import com.crazyapps.mikhuy.game.Servings
import com.crazyapps.mikhuy.map.WorldMap
import com.crazyapps.mikhuy.model.AttemptResult
import com.crazyapps.mikhuy.model.ContinentId
import com.crazyapps.mikhuy.model.Country
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.DishId
import com.crazyapps.mikhuy.model.DishSteps
import com.crazyapps.mikhuy.model.Home
import com.crazyapps.mikhuy.model.PlayerProgress
import com.crazyapps.mikhuy.model.ReviewOutcome
import com.crazyapps.mikhuy.ui.shell.TopBarStats
import com.crazyapps.mikhuy.resources.Res
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Splash : Screen
    data object Map : Screen
    data class DishDetail(val dishId: DishId) : Screen

    /** Settings (v3), opened by the settings button on the map. */
    data object Settings : Screen

    /** Passport (v3): continent rail and the countries of [continent]. Opened from Settings. */
    data class Passport(val continent: ContinentId) : Screen

    /** Cooked dishes of one country; Back returns to the passport on [continent]. */
    data class PassportCountry(val code: CountryCode, val continent: ContinentId) : Screen

    /** Cooking mode, full screen. [page]: 0 = prep checklist, 1..N = step N, N + 1 = finish. */
    data class Cooking(val dishId: DishId, val page: Int) : Screen
}

/** "Request manual review" in the score popup. */
sealed interface ReviewRequestState {
    data object Idle : ReviewRequestState
    data object Sending : ReviewRequestState

    /** Sent; the confirmation is not designed yet (a short line). */
    data object Requested : ReviewRequestState

    /** HTTP 409: another review is already pending. */
    data object AlreadyPending : ReviewRequestState
    data object Failed : ReviewRequestState
}

data class AppUiState(
    val screen: Screen = Screen.Splash,
    val countries: List<Country> = emptyList(),
    val progress: PlayerProgress = PlayerProgress(),
    /** World map payload (`GET /home`). Null when it could not be loaded: the map shows the retry screen. */
    val home: Home? = null,
    /** True once loading home finished, whether it worked or not. */
    val homeLoaded: Boolean = false,
    /** Kept while the dish detail is open, so Back returns to the same selection. */
    val selectedCountry: CountryCode? = null,
    val contentLoaded: Boolean = false,
    /** Null until the bundled map has been parsed (during the splash). */
    val world: WorldMap? = null,
    val splashAnimationDone: Boolean = false,
    /** Servings chosen on dish detail; reset when a dish is opened, kept through cooking mode. */
    val servings: Int = Servings.MIN,
    /** Steps of the dish being cooked; set while [screen] is [Screen.Cooking]. */
    val cookingSteps: DishSteps? = null,
    /** Result of the last photo scored while cooking; the popup shows while it does not count. */
    val scoreResult: AttemptResult? = null,
    val reviewRequest: ReviewRequestState = ReviewRequestState.Idle,
    /** Where Back from dish detail goes; null means the map. Set when a dish is opened from the passport. */
    val dishReturn: Screen? = null,
    /** True once "Let's cook" was tapped, so its pulse does not start again on the prep page. */
    val leftPrep: Boolean = false,
) {
    private val countriesByCode: Map<CountryCode, Country> by lazy { countries.associateBy { it.code } }

    fun country(code: CountryCode?): Country? = code?.let { countriesByCode[it] }

    fun dish(id: DishId): Dish? = countries.firstNotNullOfOrNull { c -> c.dishes.firstOrNull { it.id == id } }

    /**
     * Map state per country; countries missing from the map are locked. Only from the home payload:
     * without it there are none (docs/architecture.md, section 1.5).
     */
    fun countryStates(): Map<CountryCode, CountryState> = home?.countries?.mapValues { it.value.state }.orEmpty()

    fun stateOf(code: CountryCode): CountryState = home?.stateOf(code) ?: CountryState.Locked

    /** Dishes of [country] that count, from the home payload. */
    fun cookedCount(country: Country): Int = home?.countries?.get(country.code)?.dishesCooked ?: 0

    // --- Navigation rules (pure, unit-tested) -------------------------------------------------

    /** Leaves the splash once content, home data, map and splash animation are all done. */
    fun leaveSplashIfReady(): AppUiState =
        if (screen == Screen.Splash && contentLoaded && homeLoaded && world != null && splashAnimationDone) copy(screen = Screen.Map) else this

    /**
     * New state with [code] selected, or null when the country is locked or has no recipes in the app
     * (a country the payload lists without bundled content shows "Coming soon", decided 2026-12-06).
     */
    fun selecting(code: CountryCode): AppUiState? {
        val country = country(code) ?: return null
        if (country.dishes.isEmpty() || stateOf(code) == CountryState.Locked) return null
        return copy(selectedCountry = code)
    }

    /** Opens a dish of the selected country; the selection is kept for Back. */
    fun openingDish(id: DishId): AppUiState {
        val dish = dish(id) ?: return this
        return copy(screen = Screen.DishDetail(id), selectedCountry = dish.countryCode, servings = dish.servings, dishReturn = null)
    }

    // --- Passport ---

    /** "Open passport" in Settings, on the continent remembered on the device. */
    fun openingPassport(continent: ContinentId): AppUiState =
        if (screen == Screen.Settings) copy(screen = Screen.Passport(continent)) else this

    fun choosingContinent(continent: ContinentId): AppUiState =
        if (screen is Screen.Passport) copy(screen = Screen.Passport(continent)) else this

    fun openingPassportCountry(code: CountryCode): AppUiState {
        val passport = screen as? Screen.Passport ?: return this
        return copy(screen = Screen.PassportCountry(code, passport.continent))
    }

    /** "Tap to cook it" on a dish not cooked yet: its dish detail; Back returns to this country. */
    fun openingDishFromPassport(id: DishId): AppUiState {
        val from = screen as? Screen.PassportCountry ?: return this
        val opened = openingDish(id)
        return if (opened.screen is Screen.DishDetail) opened.copy(dishReturn = from) else this
    }

    /** The settings button is only on the map (the stats top bar). */
    fun openingSettings(): AppUiState = if (screen == Screen.Map) copy(screen = Screen.Settings) else this

    fun withServings(servings: Int): AppUiState = copy(servings = Servings.clamp(servings))

    // --- Cooking mode ---

    /** Opens the prep checklist of the dish shown on dish detail; ignored anywhere else. */
    fun startingCooking(steps: DishSteps): AppUiState {
        val detail = screen as? Screen.DishDetail ?: return this
        if (detail.dishId != steps.dishId) return this
        return copy(screen = Screen.Cooking(detail.dishId, 0), cookingSteps = steps, leftPrep = false)
    }

    /** Last cooking page (finish), or -1 outside cooking mode. */
    val lastCookingPage: Int get() = cookingSteps?.let { it.steps.size + 1 } ?: -1

    /** Prep → step 1 → … → finish. */
    fun cookNext(): AppUiState {
        val cooking = screen as? Screen.Cooking ?: return this
        if (cooking.page >= lastCookingPage) return this
        return copy(screen = cooking.copy(page = cooking.page + 1), leftPrep = true)
    }

    /** Finish → last step → … → step 1 → prep. */
    fun cookPrevious(): AppUiState {
        val cooking = screen as? Screen.Cooking ?: return this
        if (cooking.page <= 0) return this
        return copy(screen = cooking.copy(page = cooking.page - 1))
    }

    /** × in the cooking header: back to dish detail, servings and country selection kept. */
    fun exitingCooking(): AppUiState {
        val cooking = screen as? Screen.Cooking ?: return this
        return copy(screen = Screen.DishDetail(cooking.dishId), cookingSteps = null, leftPrep = false)
    }

    // --- Score below 50 (ScoreLow / ScoreLowPending) ---

    /** The popup shows over the finish page while the last result does not count. */
    val showsLowScore: Boolean get() = scoreResult?.counts == false && screen is Screen.Cooking

    /**
     * A scored attempt of the dish being cooked. A dish that counts shows nothing yet (the success
     * screen is not designed).
     */
    fun showingScore(result: AttemptResult): AppUiState {
        val cooking = screen as? Screen.Cooking ?: return this
        if (result.dishId != cooking.dishId || result.counts) return this
        return copy(scoreResult = result, reviewRequest = ReviewRequestState.Idle)
    }

    fun withReviewRequest(request: ReviewRequestState): AppUiState =
        if (showsLowScore) copy(reviewRequest = request) else this

    /** OK (or Back): closes the popup and returns to dish detail. */
    fun closingScore(): AppUiState {
        if (scoreResult == null) return this
        return copy(scoreResult = null, reviewRequest = ReviewRequestState.Idle).exitingCooking()
    }

    /** True when the app handles Back itself; false means the system should (leave the app). */
    fun canGoBack(): Boolean = when (screen) {
        is Screen.Cooking -> true
        is Screen.DishDetail -> true
        Screen.Settings -> true
        is Screen.Passport -> true
        is Screen.PassportCountry -> true
        // Without home data the map shows the retry screen, not the selection.
        Screen.Map -> selectedCountry != null && home != null
        Screen.Splash -> false
    }

    /**
     * Cooking → previous page, prep → dish detail; dish detail → map with the same country
     * selected (or the passport country it was opened from); map with a selection → full map;
     * settings → map; passport → settings; passport country → passport on the same continent.
     */
    fun back(): AppUiState = if (showsLowScore) closingScore() else when (val s = screen) {
        is Screen.Cooking -> if (s.page == 0) exitingCooking() else cookPrevious()
        is Screen.DishDetail -> copy(screen = dishReturn ?: Screen.Map, dishReturn = null)
        Screen.Settings -> copy(screen = Screen.Map)
        is Screen.Passport -> copy(screen = Screen.Settings)
        is Screen.PassportCountry -> copy(screen = Screen.Passport(s.continent))
        Screen.Map -> copy(selectedCountry = null)
        Screen.Splash -> this
    }

    /** Null without home data: the top bar then shows no stats. */
    val topBarStats: TopBarStats?
        get() = home?.let { TopBarStats(conquest = it.conquest, chefXp = it.player.xp, chefLevel = it.player.level) }
}

class AppViewModel(
    private val repository: GameRepository,
    private val homeRepository: HomeRepository,
    private val deviceStore: DeviceStore,
    private val attempts: AttemptsRepository,
    private val reviews: ReviewRepository,
    /**
     * Debug builds with local data: "Take photo" scores a sample attempt, since the camera and the AI
     * do not exist yet. Otherwise it stays a stub.
     */
    private val sampleScoring: Boolean = false,
    /** Emits when any request is answered with a 401: the home data on screen is dropped. */
    unauthorized: Flow<Unit> = emptyFlow(),
) : ViewModel() {

    private val _state = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val countries = repository.countries()
            val progress = repository.progress()
            _state.update { it.copy(countries = countries, progress = progress, contentLoaded = true).leaveSplashIfReady() }
        }
        viewModelScope.launch { unauthorized.collect { _state.update { it.copy(home = null) } } }
        refreshHome()
        viewModelScope.launch {
            val world = withContext(Dispatchers.Default) {
                WorldMap.parse(Res.readBytes(WORLD_MAP_FILE).decodeToString())
            }
            _state.update { it.copy(world = world).leaveSplashIfReady() }
        }
    }

    private var loadingHome: Job? = null

    /** Loads the home payload; on failure (nothing cached) the map shows the retry screen. */
    fun refreshHome() {
        loadingHome?.cancel()
        loadingHome = viewModelScope.launch {
            val loaded = homeRepository.load()
            if (loaded is Loaded.Failed) println("Mikhuy: home not loaded (${loaded.error})")
            _state.update { it.copy(home = loaded.valueOrNull, homeLoaded = true).leaveSplashIfReady() }
        }
    }

    fun onSplashAnimationDone() {
        _state.update { it.copy(splashAnimationDone = true).leaveSplashIfReady() }
    }

    /** Selects a country with recipes. Returns false for locked countries (nothing changes). */
    fun selectCountry(code: CountryCode): Boolean {
        val next = _state.value.selecting(code) ?: return false
        _state.value = next
        return true
    }

    fun clearSelection() = _state.update { it.copy(selectedCountry = null) }

    fun openDish(id: DishId) = _state.update { it.openingDish(id) }

    fun canGoBack(state: AppUiState = _state.value): Boolean = state.canGoBack()

    fun back() = _state.update { it.back() }

    fun onSettingsClick() = _state.update { it.openingSettings() }

    fun openPassport() = _state.update { it.openingPassport(deviceStore.lastContinent) }

    /** Selects a continent in the rail and remembers it on the device. */
    fun chooseContinent(continent: ContinentId) {
        deviceStore.lastContinent = continent
        _state.update { it.choosingContinent(continent) }
    }

    fun openPassportCountry(code: CountryCode) = _state.update { it.openingPassportCountry(code) }

    fun openDishFromPassport(id: DishId) = _state.update { it.openingDishFromPassport(id) }

    /** Stub: open decision (in-app camera only, or gallery allowed?). Does nothing until decided. */
    fun onUploadImage() = Unit

    fun setServings(servings: Int) = _state.update { it.withServings(servings) }

    private var loadingSteps = false

    /** Loads the dish's steps, then opens the prep checklist. On a load error it stays on dish detail. */
    fun startCooking() {
        val detail = _state.value.screen as? Screen.DishDetail ?: return
        val dish = _state.value.dish(detail.dishId) ?: return
        if (loadingSteps) return
        loadingSteps = true
        viewModelScope.launch {
            try {
                val steps = repository.steps(dish)
                _state.update { it.startingCooking(steps) }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                println("Mikhuy: could not load steps of ${dish.id}: $e")
            } finally {
                loadingSteps = false
            }
        }
    }

    fun cookNext() = _state.update { it.cookNext() }

    fun cookPrevious() = _state.update { it.cookPrevious() }

    fun exitCooking() = _state.update { it.exitingCooking() }

    /**
     * The in-app camera and AI scoring are not built yet (camera screen not designed): a stub, except
     * in debug builds with local data, where it submits a sample attempt (no photo) for the dish.
     */
    fun onTakePhoto() {
        if (!sampleScoring) return
        val cooking = _state.value.screen as? Screen.Cooking ?: return
        viewModelScope.launch {
            when (val result = attempts.submit(cooking.dishId, ByteArray(0))) {
                is Loaded.Failed -> println("Mikhuy: scoring failed (${result.error})")
                else -> _state.update { it.showingScore(result.valueOrNull!!) }
            }
            // Every attempt can change the map, the streak and the stats.
            refreshHome()
        }
    }

    fun requestReview() {
        val result = _state.value.scoreResult ?: return
        if (!result.manualReview.canRequest || _state.value.reviewRequest != ReviewRequestState.Idle) return
        _state.update { it.withReviewRequest(ReviewRequestState.Sending) }
        viewModelScope.launch {
            val next = when (val outcome = reviews.request(result.attemptId).valueOrNull) {
                is ReviewOutcome.Requested -> ReviewRequestState.Requested
                ReviewOutcome.AlreadyPending -> ReviewRequestState.AlreadyPending
                null -> ReviewRequestState.Failed
            }
            _state.update { it.withReviewRequest(next) }
        }
    }

    fun closeScore() = _state.update { it.closingScore() }

    private companion object {
        const val WORLD_MAP_FILE = "files/world_110m.txt"
    }
}
