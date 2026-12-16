package com.finial.clock.ui.screens

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.finial.clock.FinialApplication
import com.finial.clock.domain.AppSettings
import com.finial.clock.domain.PlinthEndpoint
import com.finial.clock.domain.ThemeMode
import com.finial.clock.media.BackgroundPermissionHealth
import com.finial.clock.media.BackgroundPermissionHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val endpoint: PlinthEndpoint? = null,
    val backgroundPermissions: BackgroundPermissionHealth = BackgroundPermissionHealth(
        hasNotificationAccess = false,
        isIgnoringBatteryOptimizations = false,
        hasOemAutoStartScreen = false,
        oemLabel = null
    ),
    val statusBanner: String? = null
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as FinialApplication).container
    private val prefs = container.preferences
    private val plinthRepo = container.plinthRepository
    private val mediaBridge = container.mediaBridgeController
    private val statusBannerFlow = MutableStateFlow<String?>(null)
    private val bgPermFlow = MutableStateFlow(BackgroundPermissionHelper.checkHealth(application))

    val uiState: StateFlow<SettingsUiState> = combine(
        prefs.settingsFlow,
        plinthRepo.endpointFlow,
        bgPermFlow,
        statusBannerFlow
    ) { settings, endpoint, bgPerm, banner ->
        SettingsUiState(
            settings = settings,
            endpoint = endpoint,
            backgroundPermissions = bgPerm,
            statusBanner = banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState()
    )

    fun refreshPermissions() {
        bgPermFlow.value = BackgroundPermissionHelper.checkHealth(getApplication())
        mediaBridge.refreshSessionAttachment()
    }

    fun setThemeMode(mode: ThemeMode) {
        update { it.copy(themeMode = mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        update { it.copy(useDynamicColor = enabled) }
    }

    fun setPlinthPollingSeconds(seconds: Int) {
        update { it.copy(plinthPollingSeconds = seconds.coerceIn(10, 60)) }
    }

    fun setAutoConnectOnBootAndWifi(enabled: Boolean) {
        update { it.copy(autoConnectOnBootAndWifi = enabled) }
    }

    fun setMediaBridgeEnabled(enabled: Boolean) {
        update { it.copy(mediaBridgeEnabled = enabled) }
    }

    fun clearSavedPlinthPin() {
        viewModelScope.launch {
            plinthRepo.clearSavedPin()
            statusBannerFlow.value = "Saved Plinth PIN cleared"
        }
    }

    fun disconnectPlinth() {
        viewModelScope.launch {
            plinthRepo.disconnect()
            statusBannerFlow.value = "Disconnected from Plinth"
        }
    }

    fun clearStatusBanner() {
        statusBannerFlow.value = null
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            prefs.updateSettings(transform)
        }
    }
}
