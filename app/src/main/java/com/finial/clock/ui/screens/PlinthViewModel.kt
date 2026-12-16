package com.finial.clock.ui.screens

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.finial.clock.FinialApplication
import com.finial.clock.data.plinth.PlinthCreateAlarmRequest
import com.finial.clock.data.plinth.PlinthResult
import com.finial.clock.data.plinth.PlinthUpdateAlarmRequest
import com.finial.clock.domain.AppSettings
import com.finial.clock.domain.DaysMask
import com.finial.clock.domain.PlinthAlarm
import com.finial.clock.domain.PlinthEndpoint
import com.finial.clock.domain.PlinthMediaState
import com.finial.clock.domain.PlinthStatus
import com.finial.clock.media.BackgroundPermissionHealth
import com.finial.clock.media.BackgroundPermissionHelper
import com.finial.clock.media.MediaBridgeStatus
import com.finial.clock.ui.components.AlarmEditorInitialData
import com.finial.clock.ui.components.AlarmEditorResult
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Immutable
data class PlinthUiState(
    val endpoint: PlinthEndpoint? = null,
    val status: PlinthStatus? = null,
    val alarms: List<PlinthAlarm> = emptyList(),
    val media: PlinthMediaState? = null,
    val bridgeStatus: MediaBridgeStatus = MediaBridgeStatus(),
    val backgroundPermissions: BackgroundPermissionHealth = BackgroundPermissionHealth(
        hasNotificationAccess = false,
        isIgnoringBatteryOptimizations = false,
        hasOemAutoStartScreen = false,
        oemLabel = null
    ),
    val discoveredEndpoints: List<PlinthEndpoint> = emptyList(),
    val isDiscovering: Boolean = false,
    val isSyncing: Boolean = false,
    val isOfflineStale: Boolean = false,
    val connectionError: String? = null,
    val manualEntryError: String? = null,
    val showConnectionSheet: Boolean = false,
    val showPinDialog: Boolean = false,
    val pinError: String? = null,
    val elapsedRealtimeMillis: Long = SystemClock.elapsedRealtime(),
    val settings: AppSettings = AppSettings(),
    val editingPlinthAlarmId: Int? = null,
    val editorData: AlarmEditorInitialData? = null
)

class PlinthViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as FinialApplication).container
    private val plinthRepo = container.plinthRepository
    private val mediaBridge = container.mediaBridgeController
    private val prefs = container.preferences

    private data class TransientState(
        val isSyncing: Boolean = false,
        val isOfflineStale: Boolean = false,
        val connectionError: String? = null,
        val manualEntryError: String? = null,
        val showConnectionSheet: Boolean = false,
        val showPinDialog: Boolean = false,
        val pinError: String? = null,
        val discoveredEndpoints: List<PlinthEndpoint> = emptyList(),
        val isDiscovering: Boolean = false
    )

    private data class CoreSnapshot(
        val endpoint: PlinthEndpoint?,
        val status: PlinthStatus?,
        val alarms: List<PlinthAlarm>,
        val media: PlinthMediaState?,
        val settings: AppSettings
    )

    private val transientFlow = MutableStateFlow(TransientState())
    private val elapsedFlow = MutableStateFlow(SystemClock.elapsedRealtime())
    private val editorFlow = MutableStateFlow<Pair<Int?, AlarmEditorInitialData?>>(null to null)
    private val bgPermissionFlow = MutableStateFlow(BackgroundPermissionHelper.checkHealth(application))

    private var discoveryJob: Job? = null
    private var pollingJob: Job? = null
    private var pendingRetryAction: (suspend () -> PlinthResult<*>)? = null

    private val coreSnapshotFlow = combine(
        plinthRepo.endpointFlow,
        plinthRepo.cachedStatusFlow,
        plinthRepo.cachedAlarmsFlow,
        plinthRepo.mediaStateFlow,
        prefs.settingsFlow
    ) { endpoint, status, alarms, media, settings ->
        CoreSnapshot(endpoint, status, alarms, media, settings)
    }

    val uiState: StateFlow<PlinthUiState> = combine(
        coreSnapshotFlow,
        mediaBridge.bridgeStatus,
        bgPermissionFlow,
        transientFlow,
        combine(elapsedFlow, editorFlow) { e, ed -> e to ed }
    ) { core, bridge, bgPerm, transient, (elapsed, editor) ->
        PlinthUiState(
            endpoint = core.endpoint,
            status = core.status,
            alarms = core.alarms,
            media = core.media,
            bridgeStatus = bridge,
            backgroundPermissions = bgPerm,
            discoveredEndpoints = transient.discoveredEndpoints,
            isDiscovering = transient.isDiscovering,
            isSyncing = transient.isSyncing,
            isOfflineStale = if (core.endpoint == null) false else transient.isOfflineStale,
            connectionError = if (core.endpoint == null) null else transient.connectionError,
            manualEntryError = transient.manualEntryError,
            showConnectionSheet = transient.showConnectionSheet,
            showPinDialog = transient.showPinDialog,
            pinError = transient.pinError,
            elapsedRealtimeMillis = elapsed,
            settings = core.settings,
            editingPlinthAlarmId = editor.first,
            editorData = editor.second
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PlinthUiState()
    )

    init {
        viewModelScope.launch {
            while (isActive) {
                elapsedFlow.value = SystemClock.elapsedRealtime()
                delay(1_000L)
            }
        }
        startDiscovery()
    }

    fun onForegroundStarted() {
        refreshPermissions()
        refreshNow()
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                val intervalSec = prefs.getSettings().plinthPollingSeconds.coerceIn(10, 60)
                delay(intervalSec * 1_000L)
                if (!transientFlow.value.showPinDialog && uiState.value.endpoint != null) {
                    refreshNow(silent = true)
                }
            }
        }
    }

    fun onForegroundStopped() {
        pollingJob?.cancel()
        pollingJob = null
    }

    fun refreshPermissions() {
        bgPermissionFlow.value = BackgroundPermissionHelper.checkHealth(getApplication())
        mediaBridge.refreshSessionAttachment()
    }

    fun startDiscovery() {
        discoveryJob?.cancel()
        discoveryJob = viewModelScope.launch {
            transientFlow.value = transientFlow.value.copy(isDiscovering = true)
            plinthRepo.discoverEndpoints().collect { list ->
                transientFlow.value = transientFlow.value.copy(
                    discoveredEndpoints = list,
                    isDiscovering = true
                )
            }
        }
    }

    fun openConnectionSheet() {
        startDiscovery()
        transientFlow.value = transientFlow.value.copy(
            showConnectionSheet = true,
            manualEntryError = null
        )
    }

    fun dismissConnectionSheet() {
        transientFlow.value = transientFlow.value.copy(
            showConnectionSheet = false,
            manualEntryError = null
        )
    }

    fun selectDiscoveredEndpoint(endpoint: PlinthEndpoint) {
        viewModelScope.launch {
            transientFlow.value = transientFlow.value.copy(
                showConnectionSheet = false,
                manualEntryError = null
            )
            executeSync { plinthRepo.connectToEndpoint(endpoint) }
        }
    }

    fun connectManual(rawHostPort: String) {
        viewModelScope.launch {
            transientFlow.value = transientFlow.value.copy(
                isSyncing = true,
                manualEntryError = null
            )
            when (val res = plinthRepo.connectManual(rawHostPort)) {
                is PlinthResult.Success -> {
                    transientFlow.value = transientFlow.value.copy(
                        isSyncing = false,
                        isOfflineStale = false,
                        connectionError = null,
                        manualEntryError = null,
                        showConnectionSheet = false
                    )
                }
                is PlinthResult.AuthRequired -> {
                    pendingRetryAction = { plinthRepo.refreshAll() }
                    transientFlow.value = transientFlow.value.copy(
                        isSyncing = false,
                        showConnectionSheet = false,
                        showPinDialog = true,
                        pinError = null
                    )
                }
                is PlinthResult.ApiError -> {
                    transientFlow.value = transientFlow.value.copy(
                        isSyncing = false,
                        manualEntryError = res.message
                    )
                }
                is PlinthResult.NetworkError -> {
                    transientFlow.value = transientFlow.value.copy(
                        isSyncing = false,
                        manualEntryError = res.message
                    )
                }
            }
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            plinthRepo.disconnect()
            transientFlow.value = transientFlow.value.copy(
                isOfflineStale = false,
                connectionError = null,
                showPinDialog = false,
                pinError = null
            )
        }
    }

    fun clearSavedPin() {
        viewModelScope.launch {
            plinthRepo.clearSavedPin()
        }
    }

    fun refreshNow(silent: Boolean = false) {
        viewModelScope.launch {
            executeSync(silent = silent) { plinthRepo.refreshAll() }
        }
    }

    fun refreshMedia() {
        viewModelScope.launch {
            executeSync { plinthRepo.refreshMedia(includeArtwork = true) }
        }
    }

    fun sendMediaCommand(action: String, positionMillis: Long? = null) {
        viewModelScope.launch {
            executeSync(silent = true) {
                plinthRepo.sendMediaCommand(action, positionMillis)
            }
        }
    }

    fun clearPlinthMedia() {
        viewModelScope.launch {
            executeSync { plinthRepo.deleteMedia() }
        }
    }

    fun setMediaBridgeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.updateSettings { it.copy(mediaBridgeEnabled = enabled) }
        }
    }

    fun setAutoConnectOnBootAndWifi(enabled: Boolean) {
        viewModelScope.launch {
            prefs.updateSettings { it.copy(autoConnectOnBootAndWifi = enabled) }
        }
    }

    fun submitPin(pin: String) {
        viewModelScope.launch {
            transientFlow.value = transientFlow.value.copy(
                isSyncing = true,
                pinError = null
            )
            when (val unlockRes = plinthRepo.savePinAndRefresh(pin)) {
                is PlinthResult.Success -> {
                    val pending = pendingRetryAction
                    pendingRetryAction = null
                    if (pending != null) {
                        executeSync { pending() }
                    } else {
                        transientFlow.value = transientFlow.value.copy(
                            isSyncing = false,
                            isOfflineStale = false,
                            connectionError = null,
                            showPinDialog = false,
                            pinError = null
                        )
                    }
                }
                is PlinthResult.AuthRequired -> {
                    transientFlow.value = transientFlow.value.copy(
                        isSyncing = false,
                        showPinDialog = true,
                        pinError = "Incorrect PIN — try again"
                    )
                }
                is PlinthResult.ApiError -> {
                    transientFlow.value = transientFlow.value.copy(
                        isSyncing = false,
                        pinError = unlockRes.message
                    )
                }
                is PlinthResult.NetworkError -> {
                    transientFlow.value = transientFlow.value.copy(
                        isSyncing = false,
                        showPinDialog = false,
                        isOfflineStale = true,
                        connectionError = unlockRes.message
                    )
                }
            }
        }
    }

    fun dismissPinDialog() {
        pendingRetryAction = null
        transientFlow.value = transientFlow.value.copy(
            showPinDialog = false,
            pinError = null
        )
    }

    fun openNewPlinthAlarmEditor() {
        val status = uiState.value.status
        val zone = status?.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() }
            ?: ZoneId.systemDefault()
        val nowServer = status?.estimatedServerNowMillis(SystemClock.elapsedRealtime())
            ?: System.currentTimeMillis()
        val nextHour = Instant.ofEpochMilli(nowServer + 3_600_000L).atZone(zone)

        editorFlow.value = null to AlarmEditorInitialData(
            isEditing = false,
            hour = nextHour.hour,
            minute = 0,
            enabled = true,
            daysMask = DaysMask.ONCE,
            label = "",
            ringtoneUri = null,
            vibrate = true,
            snoozeMinutes = status?.defaultSnoozeMinutes ?: 9,
            volumeRamp = status?.defaultVolumeRamp ?: true
        )
    }

    fun openEditPlinthAlarmEditor(alarm: PlinthAlarm) {
        editorFlow.value = alarm.id to AlarmEditorInitialData(
            isEditing = true,
            hour = alarm.hour,
            minute = alarm.minute,
            enabled = alarm.enabled,
            daysMask = alarm.daysMask,
            label = alarm.label,
            ringtoneUri = alarm.ringtoneUri,
            vibrate = alarm.vibrate,
            snoozeMinutes = alarm.snoozeMinutes,
            volumeRamp = alarm.volumeRamp
        )
    }

    fun dismissEditor() {
        editorFlow.value = null to null
    }

    fun saveFromEditor(result: AlarmEditorResult) {
        val editId = editorFlow.value.first
        editorFlow.value = null to null
        val daysList = DaysMask.toDaysList(result.daysMask)
        viewModelScope.launch {
            if (editId == null) {
                executeSync {
                    plinthRepo.createAlarm(
                        PlinthCreateAlarmRequest(
                            hour = result.hour,
                            minute = result.minute,
                            days = daysList,
                            label = result.label,
                            enabled = result.enabled,
                            vibrate = result.vibrate,
                            snoozeMinutes = result.snoozeMinutes,
                            volumeRamp = result.volumeRamp
                        )
                    )
                }
            } else {
                executeSync {
                    plinthRepo.updateAlarm(
                        alarmId = editId,
                        request = PlinthUpdateAlarmRequest(
                            hour = result.hour,
                            minute = result.minute,
                            days = daysList,
                            label = result.label,
                            enabled = result.enabled,
                            vibrate = result.vibrate,
                            snoozeMinutes = result.snoozeMinutes,
                            volumeRamp = result.volumeRamp
                        )
                    )
                }
            }
        }
    }

    fun toggleAlarm(alarmId: Int, enabled: Boolean) {
        viewModelScope.launch {
            executeSync { plinthRepo.toggleAlarm(alarmId, explicitEnabled = enabled) }
        }
    }

    fun deleteAlarm(alarmId: Int) {
        if (editorFlow.value.first == alarmId) {
            editorFlow.value = null to null
        }
        viewModelScope.launch {
            executeSync { plinthRepo.deleteAlarm(alarmId) }
        }
    }

    private suspend fun executeSync(
        silent: Boolean = false,
        block: suspend () -> PlinthResult<*>
    ) {
        if (!silent) {
            transientFlow.value = transientFlow.value.copy(isSyncing = true)
        }
        when (val result = block()) {
            is PlinthResult.Success -> {
                transientFlow.value = transientFlow.value.copy(
                    isSyncing = false,
                    isOfflineStale = false,
                    connectionError = null,
                    showPinDialog = false,
                    pinError = null
                )
            }
            is PlinthResult.AuthRequired -> {
                pendingRetryAction = block
                transientFlow.value = transientFlow.value.copy(
                    isSyncing = false,
                    showPinDialog = true,
                    pinError = null
                )
            }
            is PlinthResult.ApiError -> {
                transientFlow.value = transientFlow.value.copy(
                    isSyncing = false,
                    connectionError = "${result.errorCode}: ${result.message}"
                )
            }
            is PlinthResult.NetworkError -> {
                transientFlow.value = transientFlow.value.copy(
                    isSyncing = false,
                    isOfflineStale = true,
                    connectionError = result.message
                )
            }
        }
    }
}
