package com.crazyapps.mikhuy.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crazyapps.mikhuy.data.DataError
import com.crazyapps.mikhuy.data.GameRepository
import com.crazyapps.mikhuy.data.Loaded
import com.crazyapps.mikhuy.data.auth.AuthRepository
import com.crazyapps.mikhuy.data.auth.GoogleSignIn
import com.crazyapps.mikhuy.data.auth.GoogleSignInResult
import com.crazyapps.mikhuy.data.device.DeviceStore
import com.crazyapps.mikhuy.data.repo.CountryDishesRepository
import com.crazyapps.mikhuy.data.repo.DishRepository
import com.crazyapps.mikhuy.data.repo.DishStepsRepository
import com.crazyapps.mikhuy.data.repo.HomeRepository
import com.crazyapps.mikhuy.data.repo.ReviewRepository
import com.crazyapps.mikhuy.data.repo.SimulatedAttemptsRepository
import com.crazyapps.mikhuy.game.CountryState
import com.crazyapps.mikhuy.game.ProgressRules
import com.crazyapps.mikhuy.game.Servings
import com.crazyapps.mikhuy.map.WorldMap
import com.crazyapps.mikhuy.model.AttemptResult
import com.crazyapps.mikhuy.model.PhotoOutcome
import com.crazyapps.mikhuy.data.repo.AttemptsRepository
import com.crazyapps.mikhuy.ui.photo.DishPhoto
import com.crazyapps.mikhuy.ui.photo.PhotoStep
import com.crazyapps.mikhuy.model.ContinentId
import com.crazyapps.mikhuy.model.Country
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.model.CountryDishes
import com.crazyapps.mikhuy.model.DishDetail
import com.crazyapps.mikhuy.model.DishId
import com.crazyapps.mikhuy.model.DishStatus
import com.crazyapps.mikhuy.model.DishSteps
import com.crazyapps.mikhuy.model.Home
import com.crazyapps.mikhuy.model.ReviewOutcome
import com.crazyapps.mikhuy.ui.passport.LoadState
import com.crazyapps.mikhuy.ui.shell.TopBarStats
import com.crazyapps.mikhuy.resources.Res
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Splash : Screen

    /** Login (v4); [AppUiState.session] says which version. */
    data object Login : Screen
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

/** Whether the player is signed in (docs/api/AUTH.md). */
enum class SessionState {
    /** Signed in, or no sign-in needed (local data, debug API token). */
    Active,

    /** Never signed in, or signed out in Settings. */
    SignedOut,

    /** The backend refused the refresh token: "Welcome back!". */
    Expired,
}

/** The sign-in buttons. */
enum class SignInStatus { Idle, InProgress, Failed }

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

/** Debug builds: the score wheel, to get a chosen score without a photo. */
data class ScorePicker(
    val score: Int = INITIAL_SCORE,
    /** Why the last try failed; the score is kept for Try again. */
    val error: DataError? = null,
) {
    companion object {
        const val INITIAL_SCORE = 75
        val SCORES = 0..100
    }
}

/** Shown once over the dish detail after an attempt that counts. */
data class ScoreMessageState(
    val score: Int,
    /** Higher than the best score before, or the first attempt. */
    val isNewBest: Boolean,
)

data class AppUiState(
    val screen: Screen = Screen.Splash,
    val session: SessionState = SessionState.Active,
    val signIn: SignInStatus = SignInStatus.Idle,
    /** Counts sign-ins, so screens do not show the data of the player before. */
    val signIns: Int = 0,
    /** Bundled recipes; local data mode only. */
    val countries: List<Country> = emptyList(),
    /**
     * Local data mode: only countries with bundled recipes can be opened (a country the payload lists
     * without them shows "Coming soon", decided 2026-12-06). Remote mode: every country of `/home`.
     */
    val requiresBundledRecipes: Boolean = true,
    /** World map payload (`GET /home`). Null when it could not be loaded: the map shows the retry screen. */
    val home: Home? = null,
    /** True once loading home finished, whether it worked or not. */
    val homeLoaded: Boolean = false,
    /** `GET /home` is on its way (Try again on the map shows a loading circle meanwhile). */
    val homeLoading: Boolean = false,
    /** An attempt is being scored (`POST /attempts`). */
    val scoring: Boolean = false,
    /** Camera, preview, judging or a problem; open over the cooking finish page. */
    val photo: PhotoStep? = null,
    /** Open over the cooking finish page; debug builds only. */
    val scorePicker: ScorePicker? = null,
    /** Kept while the dish detail is open, so Back returns to the same selection. */
    val selectedCountry: CountryCode? = null,
    /** The panel of [selectedCountry] (`GET /countries/{code}/dishes`). */
    val countryDishes: LoadState<CountryDishes>? = null,
    /** The dish of [Screen.DishDetail] (`GET /dishes/{dishId}`), kept through cooking mode. */
    val dishDetail: LoadState<DishDetail> = LoadState.Loading,
    val contentLoaded: Boolean = false,
    /** Null until the bundled map has been parsed (during the splash). */
    val world: WorldMap? = null,
    val splashAnimationDone: Boolean = false,
    /** Servings chosen on dish detail; reset when a dish is opened, kept through cooking mode. */
    val servings: Int = Servings.MIN,
    /**
     * Steps of the dish being cooked (`GET /dishes/{dishId}/steps`), loaded once when cooking starts;
     * set while [screen] is [Screen.Cooking].
     */
    val cookingSteps: LoadState<DishSteps>? = null,
    /** Result of the last photo scored while cooking; the popup shows while it does not count. */
    val scoreResult: AttemptResult? = null,
    val reviewRequest: ReviewRequestState = ReviewRequestState.Idle,
    /** On arrival at the dish detail after a passing score; gone after a moment or on leaving the screen. */
    val scoreMessage: ScoreMessageState? = null,
    /** Where Back from dish detail goes; null means the map. Set when a dish is opened from the passport. */
    val dishReturn: Screen? = null,
    /** True once "Let's cook" was tapped, so its pulse does not start again on the prep page. */
    val leftPrep: Boolean = false,
) {
    private val countriesByCode: Map<CountryCode, Country> by lazy { countries.associateBy { it.code } }

    fun country(code: CountryCode?): Country? = code?.let { countriesByCode[it] }

    /** The loaded dish detail of [id]; null while loading, failed or for another dish. */
    fun dishDetail(id: DishId): DishDetail? = (dishDetail as? LoadState.Ready)?.value?.takeIf { it.dish.id == id }

    /** Steps of the dish being cooked, once loaded. */
    val readySteps: DishSteps? get() = (cookingSteps as? LoadState.Ready)?.value

    /** Name of [code]: from its panel payload, else the map. */
    fun countryName(code: CountryCode): String =
        (countryDishes as? LoadState.Ready)?.value?.takeIf { it.code == code }?.name
            ?: world?.country(code)?.name
            ?: country(code)?.name
            ?: code

    /**
     * Map state per country; countries missing from the map are locked. Only from the home payload:
     * without it there are none (docs/architecture.md, section 1.5).
     */
    fun countryStates(): Map<CountryCode, CountryState> = home?.countries?.mapValues { it.value.state }.orEmpty()

    fun stateOf(code: CountryCode): CountryState = home?.stateOf(code) ?: CountryState.Locked

    /** Dishes of [code] that count, from the home payload. */
    fun cookedCount(code: CountryCode): Int = home?.countries?.get(code)?.dishesCooked ?: 0

    /** Dishes of [code], from the home payload. */
    fun dishesTotal(code: CountryCode): Int = home?.countries?.get(code)?.dishesTotal ?: ProgressRules.DISHES_PER_COUNTRY

    // --- Navigation rules (pure, unit-tested) -------------------------------------------------

    /**
     * Leaves the splash once content, map and splash animation are done: to the map when the home data
     * is there too, or to the login screen when nobody is signed in.
     */
    fun leaveSplashIfReady(): AppUiState {
        if (screen != Screen.Splash || !contentLoaded || world == null || !splashAnimationDone) return this
        if (session != SessionState.Active) return copy(screen = Screen.Login)
        return if (homeLoaded) copy(screen = Screen.Map) else this
    }

    // --- Session ---

    /** Signed out or expired ([session]): the login screen, or still the splash while it runs. */
    fun endingSession(session: SessionState): AppUiState = AppUiState(
        screen = if (screen == Screen.Splash) Screen.Splash else Screen.Login,
        session = session,
        signIns = signIns,
        countries = countries,
        requiresBundledRecipes = requiresBundledRecipes,
        contentLoaded = contentLoaded,
        world = world,
        splashAnimationDone = splashAnimationDone,
    )

    /** After signing in, always the world map. */
    fun enteringAfterSignIn(): AppUiState = if (screen == Screen.Login && session == SessionState.Active) {
        copy(screen = Screen.Map, signIn = SignInStatus.Idle)
    } else {
        this
    }

    /**
     * New state with [code] selected and its panel loading, or null when the country is locked, or in
     * local data mode has no bundled recipes ([requiresBundledRecipes]).
     */
    fun selecting(code: CountryCode): AppUiState? {
        if (stateOf(code) == CountryState.Locked) return null
        if (requiresBundledRecipes && country(code)?.dishes.isNullOrEmpty()) return null
        val panel = countryDishes?.takeIf { code == selectedCountry } ?: LoadState.Loading
        return copy(selectedCountry = code, countryDishes = panel)
    }

    /** The panel payload of [code]; ignored when another country is selected by now. */
    fun withCountryDishes(code: CountryCode, loaded: LoadState<CountryDishes>): AppUiState =
        if (selectedCountry == code) copy(countryDishes = loaded) else this

    /** Opens a dish of the selected country; the selection is kept for Back. */
    fun openingDish(id: DishId): AppUiState {
        if (selectedCountry == null) return this
        return copy(screen = Screen.DishDetail(id), dishDetail = LoadState.Loading, dishReturn = null)
    }

    /**
     * The dish payload of [id], while its detail or cooking mode is open. The first time it arrives,
     * the servings start at the dish's own.
     */
    fun withDishDetail(id: DishId, loaded: LoadState<DishDetail>): AppUiState {
        val open = when (val s = screen) {
            is Screen.DishDetail -> s.dishId
            is Screen.Cooking -> s.dishId
            else -> null
        }
        if (open != id) return this
        // Cooking goes on with the dish it has when a reload fails.
        if (loaded is LoadState.Failed && screen is Screen.Cooking && dishDetail(id) != null) return this
        val first = loaded is LoadState.Ready && dishDetail(id) == null
        val servings = if (first) Servings.clamp((loaded as LoadState.Ready).value.dish.servings) else servings
        return copy(dishDetail = loaded, servings = servings)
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
        val panel = countryDishes?.takeIf { from.code == selectedCountry }
        return copy(selectedCountry = from.code, countryDishes = panel).openingDish(id).copy(dishReturn = from)
    }

    /** The settings button is only on the map (the stats top bar). */
    fun openingSettings(): AppUiState = if (screen == Screen.Map) copy(screen = Screen.Settings) else this

    fun withServings(servings: Int): AppUiState = copy(servings = Servings.clamp(servings))

    // --- Cooking mode ---

    /** "Start cooking" on a loaded dish detail: cooking mode, its steps loading. Ignored anywhere else. */
    fun startingCooking(): AppUiState {
        val detail = screen as? Screen.DishDetail ?: return this
        if (dishDetail(detail.dishId) == null) return this
        return copy(screen = Screen.Cooking(detail.dishId, 0), cookingSteps = LoadState.Loading, leftPrep = false, scoreMessage = null)
    }

    /** The steps of [id], while its cooking mode is open. */
    fun withCookingSteps(id: DishId, loaded: LoadState<DishSteps>): AppUiState {
        val cooking = screen as? Screen.Cooking ?: return this
        return if (cooking.dishId == id) copy(cookingSteps = loaded) else this
    }

    /** Last cooking page (finish), or -1 outside cooking mode and while the steps load. */
    val lastCookingPage: Int get() = readySteps?.let { it.steps.size + 1 } ?: -1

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
        return copy(screen = Screen.DishDetail(cooking.dishId), cookingSteps = null, leftPrep = false, photo = null)
    }

    // --- Photo of the dish ---

    /** "Take photo" on the finish page. */
    fun openingCamera(): AppUiState {
        val cooking = screen as? Screen.Cooking ?: return this
        if (cooking.page != lastCookingPage || photo != null || scorePicker != null || scoring || showsLowScore) return this
        return copy(photo = PhotoStep.Camera)
    }

    /** Ignored when the player closed the camera before the photo was ready. */
    fun photoTaken(taken: DishPhoto): AppUiState =
        if (photo == PhotoStep.Camera) copy(photo = PhotoStep.Preview(taken)) else this

    /** "Retake" or "Back to camera": the photo so far is dropped. */
    fun retakingPhoto(): AppUiState = when (photo) {
        is PhotoStep.Preview, is PhotoStep.NotSent, is PhotoStep.Retake -> copy(photo = PhotoStep.Camera)
        else -> this
    }

    /** "Use photo" or Try again; returns this same state when there is nothing to send, or it is already on its way. */
    fun sendingPhoto(): AppUiState {
        if (scoring) return this
        val ready = when (val step = photo) {
            is PhotoStep.Preview -> step.photo
            is PhotoStep.NotSent -> step.photo
            else -> return this
        }
        return copy(scoring = true, photo = PhotoStep.Judging(ready))
    }

    /** The answer to the photo was not a score; [step] says what now. */
    fun photoNotScored(step: PhotoStep): AppUiState =
        if (photo is PhotoStep.Judging) copy(scoring = false, photo = step) else this

    /** × or Back: to the finish page, without the photo. Not while judging: the attempt may already be saved, so its result has to show. */
    fun closingPhoto(): AppUiState = if (photo is PhotoStep.Judging) this else copy(photo = null)

    // --- Score picker (debug builds) ---

    /** "Test score" on the finish page. */
    fun openingScorePicker(): AppUiState {
        val cooking = screen as? Screen.Cooking ?: return this
        if (cooking.page != lastCookingPage || photo != null || scorePicker != null || scoring) return this
        return copy(scorePicker = ScorePicker())
    }

    /** Ignored while sending: the score on its way stays the one shown. */
    fun choosingScore(score: Int): AppUiState {
        if (scorePicker == null || scoring) return this
        return copy(scorePicker = scorePicker.copy(score = score.coerceIn(ScorePicker.SCORES)))
    }

    /** "Send score" or Try again; returns this same state when there is nothing to send, or it is already on its way. */
    fun sendingScore(): AppUiState {
        if (scorePicker == null || scoring) return this
        return copy(scoring = true, scorePicker = scorePicker.copy(error = null))
    }

    fun scoreNotSent(error: DataError): AppUiState = copy(scoring = false, scorePicker = scorePicker?.copy(error = error))

    /** Cancel or Back. Not while sending: the attempt may already be saved, so its result has to show. */
    fun closingScorePicker(): AppUiState = if (scoring) this else copy(scorePicker = null)

    // --- Score below 50 (ScoreLow / ScoreLowPending) ---

    /** The popup shows over the finish page while the last result does not count. */
    val showsLowScore: Boolean get() = scoreResult?.counts == false && screen is Screen.Cooking

    /**
     * A scored attempt of the dish being cooked. When it counts, cooking ends: back to the dish detail
     * with the score message. Otherwise the popup shows over the finish page.
     */
    fun showingScore(result: AttemptResult): AppUiState {
        val cooking = screen as? Screen.Cooking ?: return this
        if (result.dishId != cooking.dishId) return this
        if (result.counts) return passing(result)
        return copy(scoreResult = result, reviewRequest = ReviewRequestState.Idle)
    }

    /** The dish shows its new status and best score at once, before the reload answers. */
    private fun passing(result: AttemptResult): AppUiState {
        val detail = dishDetail(result.dishId)
        val best = detail?.bestScore
        val updated = detail?.copy(status = DishStatus.Cooked, bestScore = maxOf(result.score, best ?: result.score))
        return copy(
            dishDetail = updated?.let { LoadState.Ready(it) } ?: dishDetail,
            scoreMessage = ScoreMessageState(result.score, isNewBest = best == null || result.score > best),
        ).exitingCooking()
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
        Screen.Splash, Screen.Login -> false
    }

    /**
     * Cooking → previous page, prep → dish detail; dish detail → map with the same country
     * selected (or the passport country it was opened from); map with a selection → full map;
     * settings → map; passport → settings; passport country → passport on the same continent.
     */
    fun back(): AppUiState = when {
        photo != null -> closingPhoto()
        scorePicker != null -> closingScorePicker()
        showsLowScore -> closingScore()
        else -> previousScreen()
    }

    private fun previousScreen(): AppUiState = when (val s = screen) {
        is Screen.Cooking -> if (s.page == 0) exitingCooking() else cookPrevious()
        is Screen.DishDetail -> copy(screen = dishReturn ?: Screen.Map, dishReturn = null, scoreMessage = null)
        Screen.Settings -> copy(screen = Screen.Map)
        is Screen.Passport -> copy(screen = Screen.Settings)
        is Screen.PassportCountry -> copy(screen = Screen.Passport(s.continent))
        Screen.Map -> copy(selectedCountry = null, countryDishes = null)
        Screen.Splash, Screen.Login -> this
    }

    /** Null without home data: the top bar then shows no stats. */
    val topBarStats: TopBarStats?
        get() = home?.let { TopBarStats(conquest = it.conquest, chefXp = it.player.xp, chefLevel = it.player.level) }
}

class AppViewModel(
    /** Bundled recipes: local data mode only. Null in remote mode, which never reads them. */
    private val localContent: GameRepository?,
    private val homeRepository: HomeRepository,
    private val countryDishesRepository: CountryDishesRepository,
    private val dishRepository: DishRepository,
    private val stepsRepository: DishStepsRepository,
    private val deviceStore: DeviceStore,
    private val reviews: ReviewRepository,
    private val attempts: AttemptsRepository,
    /** Debug builds: "Test score" opens the score picker. Null in release builds, which have neither. */
    private val simulatedAttempts: SimulatedAttemptsRepository? = null,
    /** Emits when any request is answered with a 401: the home data on screen is dropped. */
    unauthorized: Flow<Unit> = emptyFlow(),
    /** Null when nobody has to sign in (local data, debug API token). */
    private val auth: AuthRepository? = null,
    private val loadWorld: suspend () -> WorldMap = ::bundledWorld,
) : ViewModel() {

    private val _state = MutableStateFlow(
        AppUiState(
            session = if (auth?.isSignedIn == false) SessionState.SignedOut else SessionState.Active,
            requiresBundledRecipes = localContent != null,
            contentLoaded = localContent == null,
        ),
    )
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    // Before init, which starts the first load.
    private var loadingHome: Job? = null
    private var loadingPanel: Job? = null
    private var loadingDish: Job? = null
    private var loadingSteps: Job? = null
    private var sendingScore: Job? = null
    private var showingMessage: Job? = null

    init {
        localContent?.let { content ->
            viewModelScope.launch {
                val countries = content.countries()
                _state.update { it.copy(countries = countries, contentLoaded = true).leaveSplashIfReady() }
            }
        }
        // The payloads in memory are old data too, like the deleted cache. The dish and steps being
        // cooked stay: cooking goes on.
        viewModelScope.launch {
            unauthorized.collect {
                _state.update { s ->
                    s.copy(
                        home = null,
                        countryDishes = s.countryDishes?.let { LoadState.Failed },
                        dishDetail = if (s.screen is Screen.Cooking) s.dishDetail else LoadState.Failed,
                    )
                }
            }
        }
        auth?.let { auth ->
            viewModelScope.launch { auth.sessionExpired.collect { endSession(SessionState.Expired) } }
        }
        if (_state.value.session == SessionState.Active) refreshHome()
        viewModelScope.launch {
            val world = loadWorld()
            _state.update { it.copy(world = world).leaveSplashIfReady() }
        }
    }

    /** Shows Google's dialog, then signs in and opens the map. Closing the dialog changes nothing. */
    fun signInWithGoogle(google: GoogleSignIn) {
        val auth = auth ?: return
        if (_state.value.signIn == SignInStatus.InProgress) return
        _state.update { it.copy(signIn = SignInStatus.InProgress) }
        viewModelScope.launch {
            val status = when (val result = google.requestIdToken()) {
                GoogleSignInResult.Cancelled -> SignInStatus.Idle
                GoogleSignInResult.Failed -> SignInStatus.Failed
                is GoogleSignInResult.Success ->
                    if (auth.signInWithGoogle(result.idToken)) SignInStatus.InProgress else SignInStatus.Failed
            }
            if (status != SignInStatus.InProgress) {
                _state.update { it.copy(signIn = status) }
                return@launch
            }
            // The login screen keeps its spinner until the map has its data (or the retry screen).
            _state.update { it.copy(session = SessionState.Active, signIns = it.signIns + 1) }
            refreshHome()
            loadingHome?.join()
            _state.update { it.enteringAfterSignIn() }
        }
    }

    /** Settings → Sign out. The login screen does not wait for the backend. */
    fun signOut() {
        val auth = auth ?: return
        endSession(SessionState.SignedOut)
        viewModelScope.launch { auth.logout() }
    }

    private fun endSession(session: SessionState) {
        listOf(loadingHome, loadingPanel, loadingDish, loadingSteps, sendingScore).forEach { it?.cancel() }
        _state.update { it.endingSession(session) }
    }

    /** Loads the home payload; on failure (nothing cached) the map shows the retry screen. */
    fun refreshHome() {
        loadingHome?.cancel()
        _state.update { it.copy(homeLoading = true) }
        loadingHome = viewModelScope.launch {
            val loaded = homeRepository.load()
            if (loaded is Loaded.Failed) println("Mikhuy: home not loaded (${loaded.error})")
            _state.update { it.copy(home = loaded.valueOrNull, homeLoaded = true, homeLoading = false).leaveSplashIfReady() }
        }
    }

    fun onSplashAnimationDone() {
        _state.update { it.copy(splashAnimationDone = true).leaveSplashIfReady() }
    }

    /** Selects a country with recipes and loads its panel. Returns false for locked countries (nothing changes). */
    fun selectCountry(code: CountryCode): Boolean {
        val next = _state.value.selecting(code) ?: return false
        _state.value = next
        loadCountryDishes()
        return true
    }

    /** Loads the panel of the selected country: when it opens, on Try again and after a scored photo. */
    fun loadCountryDishes() {
        val code = _state.value.selectedCountry ?: return
        loadingPanel?.cancel()
        loadingPanel = viewModelScope.launch {
            val loaded = countryDishesRepository.load(code)
            if (loaded is Loaded.Failed) println("Mikhuy: dishes of $code not loaded (${loaded.error})")
            _state.update { it.withCountryDishes(code, loaded.toLoadState()) }
        }
    }

    fun clearSelection() = _state.update { it.copy(selectedCountry = null, countryDishes = null) }

    fun openDish(id: DishId) {
        _state.update { it.openingDish(id) }
        loadDish()
    }

    /** Loads the dish of the open dish detail (or cooking mode): when it opens, on Try again and after a scored photo. */
    fun loadDish() = loadDish(onlyFresh = false)

    /** [onlyFresh]: a cached copy or a failure does not replace the dish on screen, which is newer. */
    private fun loadDish(onlyFresh: Boolean) {
        val state = _state.value
        val id = when (val s = state.screen) {
            is Screen.DishDetail -> s.dishId
            is Screen.Cooking -> s.dishId
            else -> return
        }
        val code = state.selectedCountry ?: return
        loadingDish?.cancel()
        loadingDish = viewModelScope.launch {
            val loaded = dishRepository.load(id, code)
            if (loaded is Loaded.Failed) println("Mikhuy: dish $id not loaded (${loaded.error})")
            if (onlyFresh && loaded !is Loaded.Fresh) return@launch
            _state.update { it.withDishDetail(id, loaded.toLoadState()) }
        }
    }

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

    fun openDishFromPassport(id: DishId) {
        _state.update { it.openingDishFromPassport(id) }
        loadDish()
    }

    /** Stub: open decision (in-app camera only, or gallery allowed?). Does nothing until decided. */
    fun onUploadImage() = Unit

    fun setServings(servings: Int) = _state.update { it.withServings(servings) }

    /** Opens cooking mode and loads all its steps at once, so cooking goes on without a connection. */
    fun startCooking() {
        val before = _state.value
        val after = before.startingCooking()
        if (after === before) return
        _state.value = after
        loadSteps()
    }

    /** Loads the steps of the dish being cooked; Try again calls it after a failure. */
    fun loadSteps() {
        val cooking = _state.value.screen as? Screen.Cooking ?: return
        loadingSteps?.cancel()
        _state.update { it.withCookingSteps(cooking.dishId, LoadState.Loading) }
        loadingSteps = viewModelScope.launch {
            val loaded = stepsRepository.load(cooking.dishId)
            if (loaded is Loaded.Failed) println("Mikhuy: steps of ${cooking.dishId} not loaded (${loaded.error})")
            _state.update { it.withCookingSteps(cooking.dishId, loaded.toLoadState()) }
        }
    }

    fun cookNext() = _state.update { it.cookNext() }

    fun cookPrevious() = _state.update { it.cookPrevious() }

    fun exitCooking() = _state.update { it.exitingCooking() }

    fun onTakePhoto() = _state.update { it.openingCamera() }

    fun onPhotoTaken(photo: DishPhoto) = _state.update { it.photoTaken(photo) }

    fun retakePhoto() = _state.update { it.retakingPhoto() }

    fun closePhoto() = _state.update { it.closingPhoto() }

    /** "Use photo" and Try again: one request, however often it is tapped. It is never sent again by itself. */
    fun sendPhoto() {
        val before = _state.value
        val cooking = before.screen as? Screen.Cooking ?: return
        val after = before.sendingPhoto()
        val photo = (after.photo as? PhotoStep.Judging)?.photo
        if (after === before || photo == null) return
        _state.value = after
        sendingScore = viewModelScope.launch {
            val answer = attempts.submit(cooking.dishId, photo.jpeg)
            val next = when (val outcome = answer.valueOrNull) {
                is PhotoOutcome.Scored -> return@launch showScore(outcome.result)
                is PhotoOutcome.RetakeNeeded -> PhotoStep.Retake(outcome.reason)
                PhotoOutcome.ScoringLimitReached -> PhotoStep.ScoringLimit
                PhotoOutcome.RetakeLimitReached -> PhotoStep.RetakeLimit
                null -> {
                    val error = (answer as Loaded.Failed).error
                    println("Mikhuy: scoring failed ($error)")
                    PhotoStep.NotSent(photo, error)
                }
            }
            _state.update { it.photoNotScored(next) }
        }
    }

    /** Debug builds have the score picker. */
    val canChooseScore: Boolean get() = simulatedAttempts != null

    fun openScorePicker() {
        if (canChooseScore) _state.update { it.openingScorePicker() }
    }

    fun chooseScore(score: Int) = _state.update { it.choosingScore(score) }

    fun closeScorePicker() = _state.update { it.closingScorePicker() }

    /** "Send score" and Try again: one attempt with the chosen score, however often it is tapped. */
    fun sendScore() {
        val attempts = simulatedAttempts ?: return
        val before = _state.value
        val cooking = before.screen as? Screen.Cooking ?: return
        val after = before.sendingScore()
        val score = after.scorePicker?.score
        if (after === before || score == null) return
        _state.value = after
        sendingScore = viewModelScope.launch {
            when (val result = attempts.submit(cooking.dishId, score)) {
                is Loaded.Failed -> {
                    println("Mikhuy: scoring failed (${result.error})")
                    _state.update { it.scoreNotSent(result.error) }
                }
                else -> showScore(result.valueOrNull!!)
            }
        }
    }

    /**
     * The result of a scored attempt, and everything it changes. Settings and the passport are not
     * loaded here: they load on every visit.
     */
    private fun showScore(result: AttemptResult) {
        _state.update { it.copy(scoring = false, scorePicker = null, photo = null).showingScore(result) }
        loadDish(onlyFresh = result.counts)
        loadCountryDishes()
        refreshHome()
        if (_state.value.scoreMessage != null) hideMessageLater()
    }

    /** Timed here and not in the UI, so rotating the device does not show the message again. */
    private fun hideMessageLater() {
        showingMessage?.cancel()
        showingMessage = viewModelScope.launch {
            delay(SCORE_MESSAGE_MILLIS)
            _state.update { it.copy(scoreMessage = null) }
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

    private fun <T : Any> Loaded<T>.toLoadState(): LoadState<T> = valueOrNull?.let { LoadState.Ready(it) } ?: LoadState.Failed
}

private const val SCORE_MESSAGE_MILLIS = 4_000L

private const val WORLD_MAP_FILE = "files/world_110m.txt"

private suspend fun bundledWorld(): WorldMap = withContext(Dispatchers.Default) {
    WorldMap.parse(Res.readBytes(WORLD_MAP_FILE).decodeToString())
}
