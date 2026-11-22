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

    val topBarStats: TopBarStats
        get() = TopBarStats(
            conquest = ProgressRules.conquestStats(countries, progress),
            chefXp = progress.chefXp,
            chefLevel = progress.chefLevel,
        )
}

class AppViewModel(
    private val repository: GameRepository = SampleGameRepository,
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

    private fun AppUiState.leaveSplashIfReady(): AppUiState =
        if (screen == Screen.Splash && contentLoaded && world != null && splashAnimationDone) copy(screen = Screen.Map) else this

    /** Selects a country with recipes. Returns false for locked countries (nothing is selected). */
    fun selectCountry(code: CountryCode): Boolean {
        val current = _state.value
        val country = current.country(code) ?: return false
        if (country.dishes.isEmpty()) return false
        _state.update { it.copy(selectedCountry = code) }
        return true
    }

    fun clearSelection() {
        _state.update { it.copy(selectedCountry = null) }
    }

    fun openDish(id: DishId) {
        _state.update { it.copy(screen = Screen.DishDetail(id)) }
    }

    /** Back from dish detail keeps the country selected. */
    fun closeDish() {
        _state.update { if (it.screen is Screen.DishDetail) it.copy(screen = Screen.Map) else it }
    }

    /** True when the app handled Back itself; false means the system should handle it. */
    fun canGoBack(state: AppUiState = _state.value): Boolean = when (state.screen) {
        is Screen.DishDetail -> true
        Screen.Map -> state.selectedCountry != null
        Screen.Splash -> false
    }

    fun back() {
        val s = _state.value
        when (s.screen) {
            is Screen.DishDetail -> closeDish()
            Screen.Map -> clearSelection()
            Screen.Splash -> Unit
        }
    }

    /** Stub: the settings / account screen is not designed yet. */
    fun onSettingsClick() = Unit

    private companion object {
        const val WORLD_MAP_FILE = "files/world_110m.txt"
    }
}
