package com.crazyapps.mikhuy.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crazyapps.mikhuy.data.GameRepository
import com.crazyapps.mikhuy.data.SampleGameRepository
import com.crazyapps.mikhuy.game.CountryState
import com.crazyapps.mikhuy.game.ProgressRules
import com.crazyapps.mikhuy.map.WorldMap
import com.crazyapps.mikhuy.model.Country
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.model.Dish
import com.crazyapps.mikhuy.model.DishId
import com.crazyapps.mikhuy.model.PlayerProgress
import com.crazyapps.mikhuy.ui.shell.TopBarStats
import com.crazyapps.mikhuy.resources.Res
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Splash : Screen
    data object Map : Screen
    data class DishDetail(val dishId: DishId) : Screen
}

data class AppUiState(
    val screen: Screen = Screen.Splash,
    val countries: List<Country> = emptyList(),
    val progress: PlayerProgress = PlayerProgress(),
    /** Kept while the dish detail is open, so Back returns to the same selection. */
    val selectedCountry: CountryCode? = null,
    val contentLoaded: Boolean = false,
    /** Null until the bundled map has been parsed (during the splash). */
    val world: WorldMap? = null,
    val splashAnimationDone: Boolean = false,
) {
    private val countriesByCode: Map<CountryCode, Country> by lazy { countries.associateBy { it.code } }

    fun country(code: CountryCode?): Country? = code?.let { countriesByCode[it] }

    fun dish(id: DishId): Dish? = countries.firstNotNullOfOrNull { c -> c.dishes.firstOrNull { it.id == id } }

    /** Map state of every country with recipes; countries not in the map are locked. */
    fun countryStates(): Map<CountryCode, CountryState> =
        countries.associate { it.code to ProgressRules.countryState(it, progress) }

    // --- Navigation rules (pure, unit-tested) -------------------------------------------------

    /** Leaves the splash once content, map and splash animation are all done. */
    fun leaveSplashIfReady(): AppUiState =
        if (screen == Screen.Splash && contentLoaded && world != null && splashAnimationDone) copy(screen = Screen.Map) else this

    /** New state with [code] selected, or null when the country has no recipes (locked). */
    fun selecting(code: CountryCode): AppUiState? {
        val country = country(code) ?: return null
        if (country.dishes.isEmpty()) return null
        return copy(selectedCountry = code)
    }

    /** Opens a dish of the selected country; the selection is kept for Back. */
    fun openingDish(id: DishId): AppUiState {
        val dish = dish(id) ?: return this
        return copy(screen = Screen.DishDetail(id), selectedCountry = dish.countryCode)
    }

    /** True when the app handles Back itself; false means the system should (leave the app). */
    fun canGoBack(): Boolean = when (screen) {
        is Screen.DishDetail -> true
        Screen.Map -> selectedCountry != null
        Screen.Splash -> false
    }

    /** Dish detail → map with the same country selected; map with a selection → full map. */
    fun back(): AppUiState = when (screen) {
        is Screen.DishDetail -> copy(screen = Screen.Map)
        Screen.Map -> copy(selectedCountry = null)
        Screen.Splash -> this
    }

    val topBarStats: TopBarStats
        get() = TopBarStats(
            conquest = ProgressRules.conquestStats(countries, progress),
            chefXp = progress.chefXp,
            chefLevel = progress.chefLevel,
        )
}

class AppViewModel(
    private val repository: GameRepository = SampleGameRepository(),
) : ViewModel() {

    private val _state = MutableStateFlow(AppUiState())
    val state: StateFlow<AppUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val countries = repository.countries()
            val progress = repository.progress()
            _state.update { it.copy(countries = countries, progress = progress, contentLoaded = true).leaveSplashIfReady() }
        }
        viewModelScope.launch {
            val world = withContext(Dispatchers.Default) {
                WorldMap.parse(Res.readBytes(WORLD_MAP_FILE).decodeToString())
            }
            _state.update { it.copy(world = world).leaveSplashIfReady() }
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

    /** Stub: the settings / account screen is not designed yet. */
    fun onSettingsClick() = Unit

    /** Stub: open decision (in-app camera only, or gallery allowed?). Does nothing until decided. */
    fun onUploadImage() = Unit

    /** Stub: cook mode is not built yet. */
    fun onStartCooking() = Unit

    private companion object {
        const val WORLD_MAP_FILE = "files/world_110m.txt"
    }
}
