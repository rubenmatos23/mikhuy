package com.crazyapps.mikhuy.ui.passport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crazyapps.mikhuy.data.Loaded
import com.crazyapps.mikhuy.data.repo.PassportCountryRepository
import com.crazyapps.mikhuy.data.repo.PassportRepository
import com.crazyapps.mikhuy.model.ContinentId
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.model.Passport
import com.crazyapps.mikhuy.model.PassportCountry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Loading state of one payload. */
sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>
    data class Ready<T>(val value: T) : LoadState<T>
    data object Failed : LoadState<Nothing>
}

/**
 * Passport data: `GET /passport` (all continents at once, so switching continents is instant) and
 * `GET /passport/countries/{code}` per country.
 */
class PassportViewModel(
    private val passportRepository: PassportRepository,
    private val countryRepository: PassportCountryRepository,
) : ViewModel() {

    private val _passport = MutableStateFlow<LoadState<Passport>>(LoadState.Loading)
    val passport: StateFlow<LoadState<Passport>> = _passport.asStateFlow()

    private val _countries = MutableStateFlow<Map<CountryCode, LoadState<PassportCountry>>>(emptyMap())
    val countries: StateFlow<Map<CountryCode, LoadState<PassportCountry>>> = _countries.asStateFlow()

    /** Called when the passport opens; keeps what it has while reloading. */
    fun loadPassport() {
        viewModelScope.launch {
            val loaded = passportRepository.load()
            _passport.value = loaded.valueOrNull?.let { LoadState.Ready(it) }
                ?: (_passport.value as? LoadState.Ready) ?: LoadState.Failed
        }
    }

    fun loadCountry(code: CountryCode) {
        viewModelScope.launch {
            val loaded = countryRepository.load(code)
            _countries.value += code to (
                loaded.valueOrNull?.let { LoadState.Ready(it) }
                    ?: (_countries.value[code] as? LoadState.Ready) ?: LoadState.Failed
                )
            if (loaded is Loaded.Failed) println("Mikhuy: passport country $code not loaded (${loaded.error})")
        }
    }
}

/** English name of a continent, for when the passport payload is not at hand. */
fun ContinentId.fallbackName(): String = when (this) {
    ContinentId.Africa -> "Africa"
    ContinentId.Asia -> "Asia"
    ContinentId.Europe -> "Europe"
    ContinentId.NorthAmerica -> "North America"
    ContinentId.Oceania -> "Oceania"
    ContinentId.SouthAmerica -> "South America"
}
