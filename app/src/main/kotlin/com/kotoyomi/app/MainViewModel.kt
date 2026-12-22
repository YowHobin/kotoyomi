package com.kotoyomi.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kotoyomi.app.data.settings.AppearanceSettings
import com.kotoyomi.app.data.settings.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(private val settingsRepository: SettingsRepository) : ViewModel() {
  /** Null until the saved settings are read, so the app never flashes the wrong theme. */
  val appearance: StateFlow<AppearanceSettings?> =
    settingsRepository.appearance.stateIn(viewModelScope, SharingStarted.Eagerly, null)

  fun updateAppearance(transform: (AppearanceSettings) -> AppearanceSettings) {
    viewModelScope.launch { settingsRepository.updateAppearance(transform) }
  }
}
