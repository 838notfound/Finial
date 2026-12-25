package com.finial.clock.ui.screens

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.finial.clock.FinialApplication
import com.finial.clock.data.plinth.PlinthCreateAlarmRequest
import com.finial.clock.data.plinth.PlinthPatchSettingsRequest
import com.finial.clock.data.plinth.PlinthPatchTimerSettingsRequest
import com.finial.clock.data.plinth.PlinthPatchWebServerSettings
import com.finial.clock.data.plinth.PlinthResult
import com.finial.clock.data.plinth.PlinthStartStandardTimerRequest
import com.finial.clock.data.plinth.PlinthUpdateAlarmRequest
import com.finial.clock.domain.AppSettings
import com.finial.clock.domain.DaysMask
import com.finial.clock.domain.PlinthAlarm
import com.finial.clock.domain.PlinthAmbientLightReading
import com.finial.clock.domain.PlinthCalendarAuthStart
import com.finial.clock.domain.PlinthCalendarStatus
import com.finial.clock.domain.PlinthConfigImportResult
import com.finial.clock.domain.PlinthDeviceSettings
import com.finial.clock.domain.PlinthEndpoint
import com.finial.clock.domain.PlinthMediaState
import com.finial.clock.domain.PlinthPomodoroPlan
import com.finial.clock.domain.PlinthPomodoroSegment
import com.finial.clock.domain.PlinthRootProbeResult
import com.finial.clock.domain.PlinthRootTestResult
import com.finial.clock.domain.PlinthSoundOption
import com.finial.clock.domain.PlinthSoundsResponse
import com.finial.clock.domain.PlinthStatus
import com.finial.clock.domain.PlinthTimerSessionsResponse
import com.finial.clock.domain.PlinthTimerSnapshot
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
    val deviceSettings: PlinthDeviceSettings? = null,
    val ambientLight: PlinthAmbientLightReading? = null,
    val isAmbientLightLoading: Boolean = false,
    val calendarStatus: PlinthCalendarStatus? = null,
    val sounds: PlinthSoundsResponse? = null,
    val calendarAuthSession: PlinthCalendarAuthStart? = null,
    val rootProbeResult: PlinthRootProbeResult? = null,
    val rootTestResult: PlinthRootTestResult? = null,
    val timerSnapshot: PlinthTimerSnapshot? = null,
    val timerSessions: PlinthTimerSessionsResponse? = null,
    val lastConfigImportResult: PlinthConfigImportResult? = null,
    val isConfigBusy: Boolean = false,
    val isTimerBusy: Boolean = false,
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
    val isUploadingSound: Boolean = false,
    val isCalendarBusy: Boolean = false,
    val isOfflineStale: Boolean = false,
    val connectionError: String? = null,
    val manualEntryError: String? = null,
    val feedbackMessage: String? = null,
    val showConnectionSheet: Boolean = false,
    val showPinDialog: Boolean = false,
    val pinError: String? = null,
    val elapsedRealtimeMillis: Long = SystemClock.elapsedRealtime(),
    val settings: AppSettings = AppSettings(),
    val editingPlinthAlarmId: Int? = null,
    val editorData: AlarmEditorInitialData? = null,
    val isEditorSuspendedForSoundPicker: Boolean = false
)

class PlinthViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as FinialApplication).container
    private val plinthRepo = container.plinthRepository
    private val mediaBridge = container.mediaBridgeController
    private val prefs = container.preferences

    private data class TransientState(
        val isSyncing: Boolean = false,
        val isUploadingSound: Boolean = false,
        val isCalendarBusy: Boolean = false,
        val isOfflineStale: Boolean = false,
        val connectionError: String? = null,
        val manualEntryError: String? = null,
        val feedbackMessage: String? = null,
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

    private data class RemoteExtrasSnapshot(
        val deviceSettings: PlinthDeviceSettings? = null,
        val ambientLight: PlinthAmbientLightReading? = null,
        val isAmbientLightLoading: Boolean = false,
        val calendarStatus: PlinthCalendarStatus? = null,
        val sounds: PlinthSoundsResponse? = null,
        val authSession: PlinthCalendarAuthStart? = null,
        val rootProbe: PlinthRootProbeResult? = null,
        val rootTest: PlinthRootTestResult? = null,
        val timerSnapshot: PlinthTimerSnapshot? = null,
        val timerSessions: PlinthTimerSessionsResponse? = null,
        val configImportResult: PlinthConfigImportResult? = null,
        val isConfigBusy: Boolean = false,
        val isTimerBusy: Boolean = false
    )

    private data class EditorHolder(
        val editId: Int? = null,
        val data: AlarmEditorInitialData? = null,
        val suspendedForSoundPicker: Boolean = false
    )

    private val transientFlow = MutableStateFlow(TransientState())
    private val elapsedFlow = MutableStateFlow(SystemClock.elapsedRealtime())
    private val editorFlow = MutableStateFlow(EditorHolder())
    private val bgPermissionFlow = MutableStateFlow(BackgroundPermissionHelper.checkHealth(application))
    private val authSessionFlow = MutableStateFlow<PlinthCalendarAuthStart?>(null)
    private val rootProbeFlow = MutableStateFlow<PlinthRootProbeResult?>(null)
    private val rootTestFlow = MutableStateFlow<PlinthRootTestResult?>(null)
    private val isAmbientLightLoadingFlow = MutableStateFlow(false)
    private val configImportResultFlow = MutableStateFlow<PlinthConfigImportResult?>(null)
    private val isConfigBusyFlow = MutableStateFlow(false)
    private val isTimerBusyFlow = MutableStateFlow(false)

    private var discoveryJob: Job? = null
    private var pollingJob: Job? = null
    private var ambientLightJob: Job? = null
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

    private val remoteExtrasFlow = combine(
        combine(
            plinthRepo.deviceSettingsFlow,
            plinthRepo.ambientLightFlow,
            isAmbientLightLoadingFlow
        ) { devSettings, light, lightLoading -> Triple(devSettings, light, lightLoading) },
        combine(
            plinthRepo.calendarStatusFlow,
            plinthRepo.soundsFlow,
            combine(authSessionFlow, rootProbeFlow, rootTestFlow) { a, p, t -> Triple(a, p, t) }
        ) { calStatus, sounds, apt -> Triple(calStatus, sounds, apt) },
        combine(
            plinthRepo.timerSnapshotFlow,
            plinthRepo.timerSessionsFlow
        ) { timer, sessions -> timer to sessions },
        combine(
            configImportResultFlow,
            isConfigBusyFlow,
            isTimerBusyFlow
        ) { importRes, cfgBusy, timerBusy -> Triple(importRes, cfgBusy, timerBusy) }
    ) { (devSettings, light, lightLoading), (calStatus, sounds, apt), (timer, sessions), (importRes, cfgBusy, timerBusy) ->
        RemoteExtrasSnapshot(
            deviceSettings = devSettings,
            ambientLight = light,
            isAmbientLightLoading = lightLoading,
            calendarStatus = calStatus,
            sounds = sounds,
            authSession = apt.first,
            rootProbe = apt.second,
            rootTest = apt.third,
            timerSnapshot = timer,
            timerSessions = sessions,
            configImportResult = importRes,
            isConfigBusy = cfgBusy,
            isTimerBusy = timerBusy
        )
    }

    val uiState: StateFlow<PlinthUiState> = combine(
        coreSnapshotFlow,
        remoteExtrasFlow,
        combine(mediaBridge.bridgeStatus, bgPermissionFlow) { b, p -> b to p },
        transientFlow,
        combine(elapsedFlow, editorFlow) { e, ed -> e to ed }
    ) { core, extras, (bridge, bgPerm), transient, (elapsed, editor) ->
        PlinthUiState(
            endpoint = core.endpoint,
            status = core.status,
            alarms = core.alarms,
            media = core.media,
            deviceSettings = extras.deviceSettings,
            ambientLight = extras.ambientLight,
            isAmbientLightLoading = extras.isAmbientLightLoading,
            calendarStatus = extras.calendarStatus,
            sounds = extras.sounds,
            calendarAuthSession = extras.authSession,
            rootProbeResult = extras.rootProbe,
            rootTestResult = extras.rootTest,
            timerSnapshot = extras.timerSnapshot,
            timerSessions = extras.timerSessions,
            lastConfigImportResult = extras.configImportResult,
            isConfigBusy = extras.isConfigBusy,
            isTimerBusy = extras.isTimerBusy,
            bridgeStatus = bridge,
            backgroundPermissions = bgPerm,
            discoveredEndpoints = transient.discoveredEndpoints,
            isDiscovering = transient.isDiscovering,
            isSyncing = transient.isSyncing,
            isUploadingSound = transient.isUploadingSound,
            isCalendarBusy = transient.isCalendarBusy,
            isOfflineStale = if (core.endpoint == null) false else transient.isOfflineStale,
            connectionError = if (core.endpoint == null) null else transient.connectionError,
            manualEntryError = transient.manualEntryError,
            feedbackMessage = transient.feedbackMessage,
            showConnectionSheet = transient.showConnectionSheet,
            showPinDialog = transient.showPinDialog,
            pinError = transient.pinError,
            elapsedRealtimeMillis = elapsed,
            settings = core.settings,
            editingPlinthAlarmId = editor.editId,
            editorData = editor.data,
            isEditorSuspendedForSoundPicker = editor.suspendedForSoundPicker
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

    fun clearFeedbackMessage() {
        transientFlow.value = transientFlow.value.copy(feedbackMessage = null)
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
            authSessionFlow.value = null
            rootProbeFlow.value = null
            rootTestFlow.value = null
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
                    authSessionFlow.value = null
                    rootProbeFlow.value = null
                    rootTestFlow.value = null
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
            authSessionFlow.value = null
            rootProbeFlow.value = null
            rootTestFlow.value = null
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

    // --- Alarm Editor & Sound Picker Handoff (§6 & §8B) ---

    fun openNewPlinthAlarmEditor() {
        val status = uiState.value.status
        val zone = status?.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() }
            ?: ZoneId.systemDefault()
        val nowServer = status?.estimatedServerNowMillis(SystemClock.elapsedRealtime())
            ?: System.currentTimeMillis()
        val nextHour = Instant.ofEpochMilli(nowServer + 3_600_000L).atZone(zone)

        editorFlow.value = EditorHolder(
            editId = null,
            data = AlarmEditorInitialData(
                isEditing = false,
                hour = nextHour.hour,
                minute = 0,
                enabled = true,
                daysMask = DaysMask.ONCE,
                label = "",
                ringtoneUri = null,
                ringtoneTitle = "Default alarm sound",
                vibrate = true,
                snoozeMinutes = status?.defaultSnoozeMinutes ?: 9,
                volumeRamp = status?.defaultVolumeRamp ?: true
            ),
            suspendedForSoundPicker = false
        )
    }

    fun openEditPlinthAlarmEditor(alarm: PlinthAlarm) {
        editorFlow.value = EditorHolder(
            editId = alarm.id,
            data = AlarmEditorInitialData(
                isEditing = true,
                hour = alarm.hour,
                minute = alarm.minute,
                enabled = alarm.enabled,
                daysMask = alarm.daysMask,
                label = alarm.label,
                ringtoneUri = alarm.ringtoneUri,
                ringtoneTitle = alarm.ringtoneDescription,
                vibrate = alarm.vibrate,
                snoozeMinutes = alarm.snoozeMinutes,
                volumeRamp = alarm.volumeRamp,
                skippedDates = alarm.skippedDates,
                skippedSummary = alarm.skippedSummary
            ),
            suspendedForSoundPicker = false
        )
    }

    fun suspendEditorForSoundPicker(draft: AlarmEditorInitialData) {
        editorFlow.value = editorFlow.value.copy(
            data = draft,
            suspendedForSoundPicker = true
        )
        refreshSounds()
    }

    fun selectSoundAndResumeEditor(option: PlinthSoundOption) {
        val current = editorFlow.value
        if (current.data != null) {
            editorFlow.value = current.copy(
                data = current.data.copy(
                    ringtoneUri = option.uri,
                    ringtoneTitle = option.title
                ),
                suspendedForSoundPicker = false
            )
        }
    }

    fun resumeEditorIfSuspended() {
        val current = editorFlow.value
        if (current.suspendedForSoundPicker) {
            editorFlow.value = current.copy(suspendedForSoundPicker = false)
        }
    }

    fun dismissEditor() {
        editorFlow.value = EditorHolder()
    }

    fun saveFromEditor(result: AlarmEditorResult) {
        val editId = editorFlow.value.editId
        editorFlow.value = EditorHolder()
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
                            ringtoneUri = result.ringtoneUri,
                            enabled = result.enabled,
                            vibrate = result.vibrate,
                            snoozeMinutes = result.snoozeMinutes,
                            volumeRamp = result.volumeRamp,
                            skippedDates = result.skippedDates
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                                .distinct()
                                .sorted()
                                .takeIf { it.isNotEmpty() },
                            includeRingtoneUri = true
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
                            ringtoneUri = result.ringtoneUri,
                            enabled = result.enabled,
                            vibrate = result.vibrate,
                            snoozeMinutes = result.snoozeMinutes,
                            volumeRamp = result.volumeRamp,
                            skippedDates = result.skippedDates
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                                .distinct()
                                .sorted(),
                            includeRingtoneUri = true
                        )
                    )
                }
            }
        }
    }

    fun updateAlarmSkippedDates(alarmId: Int, skippedDates: List<String>) {
        val normalized = skippedDates
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
        val msg = when {
            normalized.isEmpty() -> "Cleared skipped dates"
            normalized.size == 1 -> "Skipping 1 date on Plinth"
            else -> "Skipping ${normalized.size} dates on Plinth"
        }
        viewModelScope.launch {
            executeSync(successMessage = msg) {
                plinthRepo.updateAlarm(
                    alarmId = alarmId,
                    request = PlinthUpdateAlarmRequest(skippedDates = normalized)
                )
            }
        }
    }

    fun toggleAlarm(alarmId: Int, enabled: Boolean) {
        viewModelScope.launch {
            executeSync { plinthRepo.toggleAlarm(alarmId, explicitEnabled = enabled) }
        }
    }

    fun deleteAlarm(alarmId: Int) {
        if (editorFlow.value.editId == alarmId) {
            editorFlow.value = EditorHolder()
        }
        viewModelScope.launch {
            executeSync { plinthRepo.deleteAlarm(alarmId) }
        }
    }

    // --- Plinth Alarm Sounds (§8B) ---

    fun refreshSounds() {
        viewModelScope.launch {
            executeSync { plinthRepo.refreshSounds() }
        }
    }

    fun uploadAlarmSound(
        filename: String,
        audioBytes: ByteArray,
        mimeType: String,
        selectIntoDraft: Boolean = false
    ) {
        viewModelScope.launch {
            transientFlow.value = transientFlow.value.copy(isUploadingSound = true)
            when (val res = plinthRepo.uploadSound(filename, audioBytes, mimeType)) {
                is PlinthResult.Success -> {
                    transientFlow.value = transientFlow.value.copy(
                        isUploadingSound = false,
                        feedbackMessage = "Uploaded '${res.data.title}' to Plinth"
                    )
                    if (selectIntoDraft && editorFlow.value.data != null) {
                        editorFlow.value = editorFlow.value.copy(
                            data = editorFlow.value.data!!.copy(
                                ringtoneUri = res.data.uri,
                                ringtoneTitle = res.data.title
                            )
                        )
                    }
                }
                is PlinthResult.AuthRequired -> {
                    pendingRetryAction = { plinthRepo.uploadSound(filename, audioBytes, mimeType) }
                    transientFlow.value = transientFlow.value.copy(
                        isUploadingSound = false,
                        showPinDialog = true,
                        pinError = null
                    )
                }
                is PlinthResult.ApiError -> {
                    transientFlow.value = transientFlow.value.copy(
                        isUploadingSound = false,
                        feedbackMessage = res.message
                    )
                }
                is PlinthResult.NetworkError -> {
                    transientFlow.value = transientFlow.value.copy(
                        isUploadingSound = false,
                        feedbackMessage = res.message
                    )
                }
            }
        }
    }

    fun deleteAlarmSound(option: PlinthSoundOption) {
        viewModelScope.launch {
            executeSync(successMessage = "Deleted '${option.title}'") {
                plinthRepo.deleteSound(option)
            }
        }
    }

    // --- Plinth Device Settings (§8A) ---

    fun refreshDeviceSettings() {
        viewModelScope.launch {
            executeSync { plinthRepo.refreshDeviceSettings() }
        }
    }

    fun refreshAmbientLight(silent: Boolean = false) {
        if (ambientLightJob?.isActive == true) return
        ambientLightJob = viewModelScope.launch {
            if (!silent) {
                isAmbientLightLoadingFlow.value = true
            }
            try {
                when (val res = plinthRepo.refreshAmbientLight()) {
                    is PlinthResult.Success -> Unit
                    is PlinthResult.AuthRequired -> {
                        if (!silent) {
                            transientFlow.value = transientFlow.value.copy(
                                showPinDialog = true,
                                pinError = "Enter your Plinth PIN to read room light level"
                            )
                        }
                    }
                    is PlinthResult.ApiError -> {
                        if (!silent) {
                            transientFlow.value = transientFlow.value.copy(
                                feedbackMessage = res.message
                            )
                        }
                    }
                    is PlinthResult.NetworkError -> {
                        if (!silent) {
                            transientFlow.value = transientFlow.value.copy(
                                feedbackMessage = res.message
                            )
                        }
                    }
                }
            } finally {
                isAmbientLightLoadingFlow.value = false
            }
        }
    }

    fun patchDeviceSettings(
        request: PlinthPatchSettingsRequest,
        successMessage: String? = null
    ) {
        viewModelScope.launch {
            executeSync(successMessage = successMessage) {
                plinthRepo.updateDeviceSettings(request)
            }
        }
    }

    fun updateWebServerPin(pin: String) {
        val trimmed = pin.trim()
        val msg = if (trimmed.isEmpty()) "Plinth PIN cleared" else "Plinth PIN updated"
        patchDeviceSettings(
            request = PlinthPatchSettingsRequest(
                webServer = PlinthPatchWebServerSettings(
                    pin = trimmed,
                    includePin = true
                )
            ),
            successMessage = msg
        )
    }

    fun probeRootBacklight() {
        viewModelScope.launch {
            executeSync {
                val res = plinthRepo.probeRoot()
                if (res is PlinthResult.Success) {
                    rootProbeFlow.value = res.data
                    val msg = if (res.data.rootAvailable) {
                        "Root available (${res.data.detectedSysfsPath ?: "no sysfs match"})"
                    } else {
                        "su root unavailable on Plinth"
                    }
                    transientFlow.value = transientFlow.value.copy(feedbackMessage = msg)
                }
                res
            }
        }
    }

    fun testRootBacklight() {
        viewModelScope.launch {
            executeSync {
                val res = plinthRepo.testRootBacklight()
                if (res is PlinthResult.Success) {
                    rootTestFlow.value = res.data
                    transientFlow.value = transientFlow.value.copy(
                        feedbackMessage = res.data.detail.ifBlank { "Backlight test completed" }
                    )
                }
                res
            }
        }
    }

    // --- Plinth Google Calendar Sync & OAuth (§8C) ---

    fun refreshCalendarScreen() {
        viewModelScope.launch {
            executeSync {
                val calRes = plinthRepo.refreshCalendarStatus()
                if (uiState.value.deviceSettings == null) {
                    plinthRepo.refreshDeviceSettings()
                }
                calRes
            }
        }
    }

    fun refreshCalendarStatus() {
        viewModelScope.launch {
            executeSync { plinthRepo.refreshCalendarStatus() }
        }
    }

    fun saveCalendarOAuthCredentials(
        credentialsJson: String? = null,
        clientId: String? = null,
        clientSecret: String? = null
    ) {
        viewModelScope.launch {
            executeCalendarOp(successMessage = "Google OAuth credentials saved on Plinth") {
                plinthRepo.saveCalendarOAuth(credentialsJson, clientId, clientSecret)
            }
        }
    }

    fun startCalendarAuthFlow() {
        viewModelScope.launch {
            transientFlow.value = transientFlow.value.copy(isCalendarBusy = true)
            when (val res = plinthRepo.startCalendarAuth()) {
                is PlinthResult.Success -> {
                    authSessionFlow.value = res.data
                    transientFlow.value = transientFlow.value.copy(
                        isCalendarBusy = false,
                        feedbackMessage = "Open the sign-in URL, finish Google login, then paste the redirect URL"
                    )
                }
                is PlinthResult.AuthRequired -> {
                    pendingRetryAction = { plinthRepo.startCalendarAuth() }
                    transientFlow.value = transientFlow.value.copy(
                        isCalendarBusy = false,
                        showPinDialog = true
                    )
                }
                is PlinthResult.ApiError -> {
                    transientFlow.value = transientFlow.value.copy(
                        isCalendarBusy = false,
                        feedbackMessage = res.message
                    )
                }
                is PlinthResult.NetworkError -> {
                    transientFlow.value = transientFlow.value.copy(
                        isCalendarBusy = false,
                        feedbackMessage = res.message
                    )
                }
            }
        }
    }

    fun clearCalendarAuthSession() {
        authSessionFlow.value = null
    }

    fun completeCalendarAuthFlow(redirectInput: String, autoSync: Boolean = true) {
        val sessionId = authSessionFlow.value?.sessionId ?: return
        viewModelScope.launch {
            transientFlow.value = transientFlow.value.copy(isCalendarBusy = true)
            when (val res = plinthRepo.completeCalendarAuth(sessionId, redirectInput, autoSync)) {
                is PlinthResult.Success -> {
                    authSessionFlow.value = null
                    val syncedCount = res.data.syncResult?.itemCount
                    val msg = if (syncedCount != null) {
                        "Signed in as ${res.data.accountEmail} ($syncedCount items synced)"
                    } else {
                        "Signed in as ${res.data.accountEmail}"
                    }
                    transientFlow.value = transientFlow.value.copy(
                        isCalendarBusy = false,
                        feedbackMessage = msg
                    )
                }
                is PlinthResult.AuthRequired -> {
                    pendingRetryAction = { plinthRepo.completeCalendarAuth(sessionId, redirectInput, autoSync) }
                    transientFlow.value = transientFlow.value.copy(
                        isCalendarBusy = false,
                        showPinDialog = true
                    )
                }
                is PlinthResult.ApiError -> {
                    transientFlow.value = transientFlow.value.copy(
                        isCalendarBusy = false,
                        feedbackMessage = res.message
                    )
                }
                is PlinthResult.NetworkError -> {
                    transientFlow.value = transientFlow.value.copy(
                        isCalendarBusy = false,
                        feedbackMessage = res.message
                    )
                }
            }
        }
    }

    fun disconnectCalendar() {
        viewModelScope.launch {
            authSessionFlow.value = null
            executeCalendarOp(successMessage = "Google Calendar disconnected from Plinth") {
                plinthRepo.disconnectCalendar()
            }
        }
    }

    fun syncCalendarNow() {
        viewModelScope.launch {
            transientFlow.value = transientFlow.value.copy(isCalendarBusy = true)
            when (val res = plinthRepo.syncCalendarNow()) {
                is PlinthResult.Success -> {
                    val summary = buildString {
                        append("Synced ${res.data.result.itemCount} items across ${res.data.result.calendarCount} calendars")
                        res.data.result.warningMessage?.takeIf { it.isNotBlank() }?.let {
                            append(" · $it")
                        }
                    }
                    transientFlow.value = transientFlow.value.copy(
                        isCalendarBusy = false,
                        feedbackMessage = summary
                    )
                }
                is PlinthResult.AuthRequired -> {
                    pendingRetryAction = { plinthRepo.syncCalendarNow() }
                    transientFlow.value = transientFlow.value.copy(
                        isCalendarBusy = false,
                        showPinDialog = true
                    )
                }
                is PlinthResult.ApiError -> {
                    transientFlow.value = transientFlow.value.copy(
                        isCalendarBusy = false,
                        feedbackMessage = res.message
                    )
                }
                is PlinthResult.NetworkError -> {
                    transientFlow.value = transientFlow.value.copy(
                        isCalendarBusy = false,
                        feedbackMessage = res.message
                    )
                }
            }
        }
    }

    fun toggleCalendarVisibility(calendarId: String, visible: Boolean) {
        val status = uiState.value.calendarStatus ?: return
        val nextVisibleIds = status.calendars
            .filter { cal -> if (cal.id == calendarId) visible else cal.visible }
            .map { it.id }
        viewModelScope.launch {
            executeCalendarOp {
                plinthRepo.updateVisibleCalendars(visibleCalendarIds = nextVisibleIds, syncNow = true)
            }
        }
    }

    private suspend fun executeCalendarOp(
        successMessage: String? = null,
        block: suspend () -> PlinthResult<*>
    ) {
        transientFlow.value = transientFlow.value.copy(isCalendarBusy = true)
        when (val result = block()) {
            is PlinthResult.Success -> {
                transientFlow.value = transientFlow.value.copy(
                    isCalendarBusy = false,
                    isOfflineStale = false,
                    connectionError = null,
                    feedbackMessage = successMessage ?: transientFlow.value.feedbackMessage
                )
            }
            is PlinthResult.AuthRequired -> {
                pendingRetryAction = block
                transientFlow.value = transientFlow.value.copy(
                    isCalendarBusy = false,
                    showPinDialog = true,
                    pinError = null
                )
            }
            is PlinthResult.ApiError -> {
                transientFlow.value = transientFlow.value.copy(
                    isCalendarBusy = false,
                    feedbackMessage = result.message
                )
            }
            is PlinthResult.NetworkError -> {
                transientFlow.value = transientFlow.value.copy(
                    isCalendarBusy = false,
                    isOfflineStale = true,
                    feedbackMessage = result.message
                )
            }
        }
    }

    // --- Portable Config Backup & Restore (.plconf) (§8D) ---

    fun clearConfigImportResult() {
        configImportResultFlow.value = null
    }

    fun exportConfigBackup(
        includeSettings: Boolean,
        includeAlarms: Boolean,
        includeCalendarSession: Boolean,
        onReady: (String) -> Unit
    ) {
        viewModelScope.launch {
            isConfigBusyFlow.value = true
            try {
                when (val res = plinthRepo.exportConfigRaw(includeSettings, includeAlarms, includeCalendarSession)) {
                    is PlinthResult.Success -> onReady(res.data)
                    is PlinthResult.AuthRequired -> {
                        transientFlow.value = transientFlow.value.copy(
                            showPinDialog = true,
                            pinError = "Enter your Plinth PIN to export .plconf backup"
                        )
                    }
                    is PlinthResult.ApiError -> {
                        transientFlow.value = transientFlow.value.copy(feedbackMessage = res.message)
                    }
                    is PlinthResult.NetworkError -> {
                        transientFlow.value = transientFlow.value.copy(feedbackMessage = res.message)
                    }
                }
            } finally {
                isConfigBusyFlow.value = false
            }
        }
    }

    fun importConfigBackup(
        rawJson: String,
        mode: String,
        syncCalendar: Boolean
    ) {
        viewModelScope.launch {
            isConfigBusyFlow.value = true
            try {
                when (val res = plinthRepo.importConfig(rawJson, mode = mode, syncCalendar = syncCalendar)) {
                    is PlinthResult.Success -> {
                        configImportResultFlow.value = res.data
                        val msg = buildString {
                            append("Imported ")
                            append(res.data.alarmsImported)
                            append(if (res.data.alarmsImported == 1) " alarm" else " alarms")
                            if (res.data.settingsRestored) append(" · settings restored")
                            if (res.data.calendarSessionRestored) append(" · calendar restored")
                        }
                        transientFlow.value = transientFlow.value.copy(feedbackMessage = msg)
                    }
                    is PlinthResult.AuthRequired -> {
                        transientFlow.value = transientFlow.value.copy(
                            showPinDialog = true,
                            pinError = "Enter your Plinth PIN to import .plconf backup"
                        )
                    }
                    is PlinthResult.ApiError -> {
                        transientFlow.value = transientFlow.value.copy(feedbackMessage = res.message)
                    }
                    is PlinthResult.NetworkError -> {
                        transientFlow.value = transientFlow.value.copy(feedbackMessage = res.message)
                    }
                }
            } finally {
                isConfigBusyFlow.value = false
            }
        }
    }

    // --- Countdown Timer, Pomodoro & Display Page (§9) ---

    fun refreshTimerScreen() {
        viewModelScope.launch {
            executeTimerOp(silent = true) {
                val timerRes = plinthRepo.refreshTimer()
                plinthRepo.refreshTimerSessions()
                timerRes
            }
        }
    }

    fun refreshTimer(silent: Boolean = false) {
        viewModelScope.launch {
            executeTimerOp(silent = silent) { plinthRepo.refreshTimer() }
        }
    }

    fun startStandardTimer(
        hours: Int,
        minutes: Int,
        seconds: Int,
        label: String,
        autoSwitchPage: Boolean? = null
    ) {
        viewModelScope.launch {
            executeTimerOp(successMessage = "Timer started on Plinth") {
                plinthRepo.startStandardTimer(
                    PlinthStartStandardTimerRequest(
                        hours = hours,
                        minutes = minutes,
                        seconds = seconds,
                        label = label,
                        autoSwitchPage = autoSwitchPage
                    )
                )
            }
        }
    }

    fun planPomodoro(totalMinutes: Int, onPlanned: (PlinthPomodoroPlan) -> Unit) {
        viewModelScope.launch {
            isTimerBusyFlow.value = true
            try {
                when (val res = plinthRepo.planPomodoro(totalMinutes)) {
                    is PlinthResult.Success -> onPlanned(res.data)
                    is PlinthResult.AuthRequired -> {
                        transientFlow.value = transientFlow.value.copy(showPinDialog = true)
                    }
                    is PlinthResult.ApiError -> {
                        transientFlow.value = transientFlow.value.copy(feedbackMessage = res.message)
                    }
                    is PlinthResult.NetworkError -> {
                        transientFlow.value = transientFlow.value.copy(feedbackMessage = res.message)
                    }
                }
            } finally {
                isTimerBusyFlow.value = false
            }
        }
    }

    fun startPomodoro(
        segments: List<PlinthPomodoroSegment>? = null,
        totalMinutes: Int? = null,
        label: String = "",
        autoSwitchPage: Boolean? = null
    ) {
        viewModelScope.launch {
            executeTimerOp(successMessage = "Pomodoro started on Plinth") {
                plinthRepo.startPomodoro(segments, totalMinutes, label, autoSwitchPage)
            }
        }
    }

    fun savePomodoroTree(segments: List<PlinthPomodoroSegment>) {
        viewModelScope.launch {
            executeTimerOp(successMessage = "Pomodoro tree saved") {
                plinthRepo.savePomodoroTree(segments)
            }
        }
    }

    fun pauseTimer() {
        viewModelScope.launch {
            executeTimerOp { plinthRepo.pauseTimer() }
        }
    }

    fun resumeTimer() {
        viewModelScope.launch {
            executeTimerOp { plinthRepo.resumeTimer() }
        }
    }

    fun skipTimer() {
        viewModelScope.launch {
            executeTimerOp(successMessage = "Skipped to next segment") {
                plinthRepo.skipTimer().also { plinthRepo.refreshTimerSessions() }
            }
        }
    }

    fun resetTimer() {
        viewModelScope.launch {
            executeTimerOp(successMessage = "Timer reset") {
                plinthRepo.resetTimer().also { plinthRepo.refreshTimerSessions() }
            }
        }
    }

    fun dismissRingingTimer() {
        viewModelScope.launch {
            executeTimerOp(successMessage = "Timer dismissed") {
                plinthRepo.resetTimer().also { plinthRepo.refreshTimerSessions() }
            }
        }
    }

    fun patchTimerSettings(request: PlinthPatchTimerSettingsRequest, successMessage: String? = null) {
        viewModelScope.launch {
            executeTimerOp(successMessage = successMessage) {
                plinthRepo.patchTimerSettings(request)
            }
        }
    }

    fun refreshTimerSessions() {
        viewModelScope.launch {
            executeTimerOp(silent = true) { plinthRepo.refreshTimerSessions() }
        }
    }

    fun exportTimerSessions(onReady: (String) -> Unit) {
        viewModelScope.launch {
            isTimerBusyFlow.value = true
            try {
                when (val res = plinthRepo.exportTimerSessionsRaw()) {
                    is PlinthResult.Success -> onReady(res.data)
                    is PlinthResult.AuthRequired -> {
                        transientFlow.value = transientFlow.value.copy(showPinDialog = true)
                    }
                    is PlinthResult.ApiError -> {
                        transientFlow.value = transientFlow.value.copy(feedbackMessage = res.message)
                    }
                    is PlinthResult.NetworkError -> {
                        transientFlow.value = transientFlow.value.copy(feedbackMessage = res.message)
                    }
                }
            } finally {
                isTimerBusyFlow.value = false
            }
        }
    }

    fun clearTimerSessions() {
        viewModelScope.launch {
            executeTimerOp(successMessage = "Session history cleared") {
                plinthRepo.clearTimerSessions()
            }
        }
    }

    fun setPlinthDisplayPage(page: String, wake: Boolean = true) {
        viewModelScope.launch {
            executeTimerOp(successMessage = "Switched Plinth display to ${page.replaceFirstChar { it.uppercase() }}") {
                plinthRepo.setDisplayPage(page, wake)
            }
        }
    }

    private suspend fun executeTimerOp(
        silent: Boolean = false,
        successMessage: String? = null,
        block: suspend () -> PlinthResult<*>
    ) {
        if (!silent) {
            isTimerBusyFlow.value = true
        }
        try {
            when (val result = block()) {
                is PlinthResult.Success -> {
                    transientFlow.value = transientFlow.value.copy(
                        isOfflineStale = false,
                        connectionError = null,
                        feedbackMessage = successMessage ?: transientFlow.value.feedbackMessage
                    )
                }
                is PlinthResult.AuthRequired -> {
                    pendingRetryAction = block
                    transientFlow.value = transientFlow.value.copy(
                        showPinDialog = true,
                        pinError = null
                    )
                }
                is PlinthResult.ApiError -> {
                    if (!silent) {
                        transientFlow.value = transientFlow.value.copy(feedbackMessage = result.message)
                    }
                }
                is PlinthResult.NetworkError -> {
                    if (!silent) {
                        transientFlow.value = transientFlow.value.copy(
                            isOfflineStale = true,
                            feedbackMessage = result.message
                        )
                    }
                }
            }
        } finally {
            if (!silent) {
                isTimerBusyFlow.value = false
            }
        }
    }

    private suspend fun executeSync(
        silent: Boolean = false,
        successMessage: String? = null,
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
                    pinError = null,
                    feedbackMessage = successMessage ?: transientFlow.value.feedbackMessage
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
                    connectionError = if (result.httpCode in 400..499 && successMessage == null && !silent) {
                        transientFlow.value.connectionError
                    } else {
                        "${result.errorCode}: ${result.message}"
                    },
                    feedbackMessage = result.message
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
