package com.crazyapps.mikhuy.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.crazyapps.mikhuy.data.Loaded
import com.crazyapps.mikhuy.data.device.DeviceStore
import com.crazyapps.mikhuy.data.repo.SettingsRepository
import com.crazyapps.mikhuy.model.SettingsData
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SettingsUiState {
    data object Loading : SettingsUiState
    data class Ready(val data: SettingsData) : SettingsUiState

    /** Nothing to show (no cache either). Not designed: a plain retry. */
    data object Failed : SettingsUiState
}

/** Settings screen data (`GET /settings`) with the preference changes kept on this device. */
class SettingsViewModel(
    private val repository: SettingsRepository,
    private val store: DeviceStore,
) : ViewModel() {

    private val _state = MutableStateFlow<SettingsUiState>(SettingsUiState.Loading)
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    private var loading: Job? = null

    /** Called each time the screen opens, so it shows the latest stats. */
    fun load() {
        loading?.cancel()
        loading = viewModelScope.launch {
            _state.value = when (val loaded = repository.load()) {
                is Loaded.Failed -> SettingsUiState.Failed
                else -> SettingsUiState.Ready(withLocalChanges(loaded.valueOrNull!!))
            }
        }
    }

    fun setCookingReminders(on: Boolean) {
        store.cookingRemindersOverride = on
        val ready = _state.value as? SettingsUiState.Ready ?: return
        _state.value = SettingsUiState.Ready(withLocalChanges(ready.data))
    }

    /** Local changes win over the payload until `PATCH /settings/preferences` exists. */
    internal fun withLocalChanges(data: SettingsData): SettingsData {
        val reminders = store.cookingRemindersOverride ?: return data
        return data.copy(preferences = data.preferences.copy(cookingReminders = reminders))
    }
}
