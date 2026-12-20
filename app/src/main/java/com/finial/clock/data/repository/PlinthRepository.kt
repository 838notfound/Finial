package com.finial.clock.data.repository

import com.finial.clock.data.local.PlinthCacheDao
import com.finial.clock.data.local.toCachedEntity
import com.finial.clock.data.local.toDomain
import com.finial.clock.data.plinth.PlinthApiClient
import com.finial.clock.data.plinth.PlinthCalendarOAuthRequest
import com.finial.clock.data.plinth.PlinthCalendarVisibleRequest
import com.finial.clock.data.plinth.PlinthCreateAlarmRequest
import com.finial.clock.data.plinth.PlinthNsdDiscovery
import com.finial.clock.data.plinth.PlinthPatchMediaRequest
import com.finial.clock.data.plinth.PlinthPatchSettingsRequest
import com.finial.clock.data.plinth.PlinthPatchTimerSettingsRequest
import com.finial.clock.data.plinth.PlinthPostMediaRequest
import com.finial.clock.data.plinth.PlinthResult
import com.finial.clock.data.plinth.PlinthStartStandardTimerRequest
import com.finial.clock.data.plinth.PlinthUpdateAlarmRequest
import com.finial.clock.data.prefs.FinialPreferencesDataStore
import com.finial.clock.domain.PlinthAlarm
import com.finial.clock.domain.PlinthAmbientLightReading
import com.finial.clock.domain.PlinthCalendarAuthCompleteResponse
import com.finial.clock.domain.PlinthCalendarAuthStart
import com.finial.clock.domain.PlinthCalendarStatus
import com.finial.clock.domain.PlinthCalendarSyncResponse
import com.finial.clock.domain.PlinthConfigImportResult
import com.finial.clock.domain.PlinthDeviceSettings
import com.finial.clock.domain.PlinthEndpoint
import com.finial.clock.domain.PlinthMediaCommandsResponse
import com.finial.clock.domain.PlinthMediaState
import com.finial.clock.domain.PlinthPomodoroPlan
import com.finial.clock.domain.PlinthPomodoroSegment
import com.finial.clock.domain.PlinthRootProbeResult
import com.finial.clock.domain.PlinthRootTestResult
import com.finial.clock.domain.PlinthSoundOption
import com.finial.clock.domain.PlinthSoundsResponse
import com.finial.clock.domain.PlinthStatus
import com.finial.clock.domain.PlinthTimerSessionsResponse
import com.finial.clock.domain.PlinthTimerSettings
import com.finial.clock.domain.PlinthTimerSnapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class PlinthSyncSnapshot(
    val endpoint: PlinthEndpoint,
    val status: PlinthStatus,
    val alarms: List<PlinthAlarm>,
    val media: PlinthMediaState?
)

class PlinthRepository(
    private val apiClient: PlinthApiClient,
    private val nsdDiscovery: PlinthNsdDiscovery,
    private val cacheDao: PlinthCacheDao,
    private val prefs: FinialPreferencesDataStore
) {
    private val syncMutex = Mutex()
    private val mediaMutationMutex = Mutex()

    private val _mediaStateFlow = MutableStateFlow<PlinthMediaState?>(null)
    val mediaStateFlow: StateFlow<PlinthMediaState?> = _mediaStateFlow.asStateFlow()

    private val _deviceSettingsFlow = MutableStateFlow<PlinthDeviceSettings?>(null)
    val deviceSettingsFlow: StateFlow<PlinthDeviceSettings?> = _deviceSettingsFlow.asStateFlow()

    private val _ambientLightFlow = MutableStateFlow<PlinthAmbientLightReading?>(null)
    val ambientLightFlow: StateFlow<PlinthAmbientLightReading?> = _ambientLightFlow.asStateFlow()

    private val _calendarStatusFlow = MutableStateFlow<PlinthCalendarStatus?>(null)
    val calendarStatusFlow: StateFlow<PlinthCalendarStatus?> = _calendarStatusFlow.asStateFlow()

    private val _soundsFlow = MutableStateFlow<PlinthSoundsResponse?>(null)
    val soundsFlow: StateFlow<PlinthSoundsResponse?> = _soundsFlow.asStateFlow()

    private val _timerSnapshotFlow = MutableStateFlow<PlinthTimerSnapshot?>(null)
    val timerSnapshotFlow: StateFlow<PlinthTimerSnapshot?> = _timerSnapshotFlow.asStateFlow()

    private val _timerSessionsFlow = MutableStateFlow<PlinthTimerSessionsResponse?>(null)
    val timerSessionsFlow: StateFlow<PlinthTimerSessionsResponse?> = _timerSessionsFlow.asStateFlow()

    val endpointFlow: Flow<PlinthEndpoint?> = prefs.lastEndpointFlow

    @OptIn(ExperimentalCoroutinesApi::class)
    val cachedStatusFlow: Flow<PlinthStatus?> = endpointFlow.flatMapLatest { endpoint ->
        if (endpoint == null) flowOf(null)
        else cacheDao.observeStatus(endpoint.key).map { it?.toDomain() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val cachedAlarmsFlow: Flow<List<PlinthAlarm>> = endpointFlow.flatMapLatest { endpoint ->
        if (endpoint == null) flowOf(emptyList())
        else cacheDao.observeAlarms(endpoint.key).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    fun discoverEndpoints(): Flow<List<PlinthEndpoint>> = nsdDiscovery.discoverEndpoints()

    suspend fun ensureEndpointReady(): PlinthEndpoint? {
        return endpointFlow.first()
            ?: nsdDiscovery.resolveFirstOrMatch(preferredServiceName = null)?.also {
                prefs.saveEndpoint(it)
            }
    }

    suspend fun connectToEndpoint(endpoint: PlinthEndpoint): PlinthResult<PlinthSyncSnapshot> {
        prefs.saveEndpoint(endpoint)
        return refreshAll(allowNsdFallback = !endpoint.isManual)
    }

    suspend fun connectManual(rawHostPort: String): PlinthResult<PlinthSyncSnapshot> {
        val parsed = PlinthApiClient.parseManualEndpoint(rawHostPort)
            ?: return PlinthResult.ApiError(
                httpCode = 400,
                errorCode = "invalid_endpoint",
                message = "Enter a valid host:port (for example, 192.168.1.42:8420)"
            )
        prefs.saveEndpoint(parsed)
        return refreshAll(allowNsdFallback = false)
    }

    suspend fun savePinAndRefresh(pin: String): PlinthResult<PlinthSyncSnapshot> {
        val endpoint = endpointFlow.first()
            ?: return PlinthResult.NetworkError("No Plinth server selected")
        prefs.savePin(endpoint.key, pin)
        return refreshAll(allowNsdFallback = true)
    }

    suspend fun clearSavedPin() {
        val endpoint = endpointFlow.first() ?: return
        prefs.savePin(endpoint.key, null)
    }

    suspend fun disconnect() {
        prefs.clearEndpoint()
        _mediaStateFlow.value = null
        _deviceSettingsFlow.value = null
        _ambientLightFlow.value = null
        _calendarStatusFlow.value = null
        _soundsFlow.value = null
        _timerSnapshotFlow.value = null
        _timerSessionsFlow.value = null
    }

    /**
     * Fetches `/api/v1/status`, `/api/v1/alarms`, `/api/v1/media`, and (best-effort) `/api/v1/settings`
     * + `/api/v1/calendar/status` per PLINTH_CLIENT_GUIDELINES.md §10.1.
     */
    suspend fun refreshAll(allowNsdFallback: Boolean = true): PlinthResult<PlinthSyncSnapshot> {
        return syncMutex.withLock {
            val initialEndpoint = ensureEndpointReady()
                ?: return@withLock PlinthResult.NetworkError("No Plinth clock discovered on LAN")

            refreshInternal(initialEndpoint, allowNsdFallback)
        }
    }

    suspend fun createAlarm(request: PlinthCreateAlarmRequest): PlinthResult<PlinthSyncSnapshot> {
        return mutateAndRefetch { endpoint, pin ->
            apiClient.createAlarm(endpoint, pin, request)
        }
    }

    suspend fun updateAlarm(
        alarmId: Int,
        request: PlinthUpdateAlarmRequest
    ): PlinthResult<PlinthSyncSnapshot> {
        return mutateAndRefetch { endpoint, pin ->
            apiClient.updateAlarm(endpoint, pin, alarmId, request, usePut = false)
        }
    }

    suspend fun toggleAlarm(
        alarmId: Int,
        explicitEnabled: Boolean? = null
    ): PlinthResult<PlinthSyncSnapshot> {
        return mutateAndRefetch { endpoint, pin ->
            apiClient.toggleAlarm(endpoint, pin, alarmId, explicitEnabled)
        }
    }

    suspend fun deleteAlarm(alarmId: Int): PlinthResult<PlinthSyncSnapshot> {
        return mutateAndRefetch { endpoint, pin ->
            apiClient.deleteAlarm(endpoint, pin, alarmId)
        }
    }

    // --- Media Operations (§7) ---

    suspend fun refreshMedia(includeArtwork: Boolean = true): PlinthResult<PlinthMediaState> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.getMedia(endpoint, pin, includeArtwork = includeArtwork)
        }.also { result ->
            if (result is PlinthResult.Success) {
                updateMediaCachePreservingArtwork(result.data, fetchedIncludeArtwork = includeArtwork)
            }
        }
    }

    suspend fun postMedia(request: PlinthPostMediaRequest): PlinthResult<PlinthMediaState> {
        return mediaMutationMutex.withLock {
            executeWithEndpointFallback { endpoint, pin ->
                apiClient.postMedia(endpoint, pin, request)
            }.also { result ->
                if (result is PlinthResult.Success) {
                    val sentArt = request.artworkBase64?.takeIf { it.isNotEmpty() }
                    val updated = if (sentArt != null && result.data.artworkBase64 == null) {
                        result.data.copy(artworkBase64 = sentArt)
                    } else {
                        result.data
                    }
                    updateMediaCachePreservingArtwork(updated, fetchedIncludeArtwork = sentArt != null)
                }
            }
        }
    }

    suspend fun patchMedia(request: PlinthPatchMediaRequest): PlinthResult<PlinthMediaState> {
        return mediaMutationMutex.withLock {
            executeWithEndpointFallback { endpoint, pin ->
                apiClient.patchMedia(endpoint, pin, request)
            }.also { result ->
                if (result is PlinthResult.Success) {
                    updateMediaCachePreservingArtwork(result.data, fetchedIncludeArtwork = false)
                }
            }
        }
    }

    suspend fun deleteMedia(): PlinthResult<PlinthMediaState> {
        return mediaMutationMutex.withLock {
            executeWithEndpointFallback { endpoint, pin ->
                apiClient.deleteMedia(endpoint, pin)
            }.also { result ->
                if (result is PlinthResult.Success) {
                    _mediaStateFlow.value = result.data.copy(artworkBase64 = null)
                }
            }
        }
    }

    suspend fun sendMediaCommand(
        action: String,
        positionMillis: Long? = null
    ): PlinthResult<PlinthMediaState?> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.postMediaCommand(endpoint, pin, action, positionMillis)
        }.also { result ->
            if (result is PlinthResult.Success && result.data != null) {
                updateMediaCachePreservingArtwork(result.data, fetchedIncludeArtwork = false)
            }
        }
    }

    /**
     * Long-poll endpoint (`GET /api/v1/media/commands`). Intentionally runs outside [syncMutex]
     * so 25s waiting never blocks alarm, settings, or media state mutations.
     */
    suspend fun pollMediaCommands(
        afterSeq: Long,
        waitMs: Long = 25_000L
    ): PlinthResult<PlinthMediaCommandsResponse> {
        val endpoint = endpointFlow.first()
            ?: return PlinthResult.NetworkError("No Plinth clock connected")
        val pin = prefs.getPin(endpoint.key)
        return apiClient.pollMediaCommands(endpoint, pin, afterSeq = afterSeq, waitMs = waitMs)
    }

    // --- Device Settings Operations (§8A) ---

    suspend fun refreshDeviceSettings(): PlinthResult<PlinthDeviceSettings> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.getSettings(endpoint, pin)
        }.also { res ->
            if (res is PlinthResult.Success) {
                _deviceSettingsFlow.value = res.data
            }
        }
    }

    suspend fun updateDeviceSettings(
        request: PlinthPatchSettingsRequest
    ): PlinthResult<PlinthDeviceSettings> {
        val before = endpointFlow.first()
        val prevPin = before?.let { prefs.getPin(it.key) }
        val res = executeWithEndpointFallback { endpoint, pin ->
            apiClient.patchSettings(endpoint, pin, request)
        }
        if (res is PlinthResult.Success) {
            _deviceSettingsFlow.value = res.data
            val activeEndpoint = endpointFlow.first()
            if (request.webServer?.includePin == true && activeEndpoint != null) {
                val updatedPin = request.webServer.pin?.takeIf { it.isNotEmpty() }
                prefs.savePin(activeEndpoint.key, updatedPin)
            }
            val newPreferredPort = request.webServer?.preferredPort
            val webEnabled = request.webServer?.enabled
            if ((newPreferredPort != null || webEnabled != null) && activeEndpoint != null) {
                delay(350L)
                if (webEnabled != false) {
                    val targetPort = when {
                        newPreferredPort != null && newPreferredPort in 1024..65535 -> newPreferredPort
                        else -> activeEndpoint.port
                    }
                    val targetEndpoint = if (targetPort != activeEndpoint.port) {
                        val moved = activeEndpoint.copy(port = targetPort)
                        prefs.saveEndpoint(moved)
                        if (!prevPin.isNullOrBlank()) {
                            val pinToKeep = if (request.webServer?.includePin == true) {
                                request.webServer.pin?.takeIf { it.isNotEmpty() }
                            } else {
                                prevPin
                            }
                            prefs.savePin(moved.key, pinToKeep)
                        }
                        moved
                    } else {
                        reResolveEndpointAfterFailure(activeEndpoint) ?: activeEndpoint
                    }
                    refreshStatusAndAlarmsOnly(targetEndpoint)
                }
            } else if (activeEndpoint != null) {
                refreshStatusAndAlarmsOnly(activeEndpoint)
            }
        }
        return res
    }

    suspend fun probeRoot(): PlinthResult<PlinthRootProbeResult> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.probeRoot(endpoint, pin)
        }
    }

    suspend fun testRootBacklight(): PlinthResult<PlinthRootTestResult> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.testRootBacklight(endpoint, pin)
        }
    }

    suspend fun refreshAmbientLight(): PlinthResult<PlinthAmbientLightReading> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.getAmbientLight(endpoint, pin)
        }.also { res ->
            if (res is PlinthResult.Success) {
                _ambientLightFlow.value = res.data
            }
        }
    }

    // --- Portable Config Backup & Restore (.plconf) (§8D) ---

    suspend fun exportConfigRaw(
        includeSettings: Boolean,
        includeAlarms: Boolean,
        includeCalendarSession: Boolean
    ): PlinthResult<String> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.exportConfigRaw(
                endpoint = endpoint,
                pin = pin,
                includeSettings = includeSettings,
                includeAlarms = includeAlarms,
                includeCalendarSession = includeCalendarSession,
                download = true
            )
        }
    }

    suspend fun importConfig(
        rawJson: String,
        mode: String = "replace",
        syncCalendar: Boolean = true
    ): PlinthResult<PlinthConfigImportResult> {
        val res = executeWithEndpointFallback { endpoint, pin ->
            apiClient.importConfig(
                endpoint = endpoint,
                pin = pin,
                rawJson = rawJson,
                mode = mode,
                syncCalendar = syncCalendar
            )
        }
        if (res is PlinthResult.Success) {
            delay(350L)
            refreshAll(allowNsdFallback = true)
        }
        return res
    }

    // --- Countdown Timer, Pomodoro & Display Page (§9) ---

    suspend fun refreshTimer(): PlinthResult<PlinthTimerSnapshot> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.getTimer(endpoint, pin)
        }.also { res ->
            if (res is PlinthResult.Success) {
                _timerSnapshotFlow.value = res.data
            }
        }
    }

    suspend fun startStandardTimer(
        request: PlinthStartStandardTimerRequest
    ): PlinthResult<PlinthTimerSnapshot> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.startStandardTimer(endpoint, pin, request)
        }.also { res ->
            if (res is PlinthResult.Success) {
                _timerSnapshotFlow.value = res.data
            }
        }
    }

    suspend fun planPomodoro(totalMinutes: Int): PlinthResult<PlinthPomodoroPlan> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.planPomodoro(endpoint, pin, totalMinutes)
        }
    }

    suspend fun startPomodoro(
        segments: List<PlinthPomodoroSegment>? = null,
        totalMinutes: Int? = null,
        label: String = "",
        autoSwitchPage: Boolean? = null
    ): PlinthResult<PlinthTimerSnapshot> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.startPomodoro(endpoint, pin, segments, totalMinutes, label, autoSwitchPage)
        }.also { res ->
            if (res is PlinthResult.Success) {
                _timerSnapshotFlow.value = res.data
            }
        }
    }

    suspend fun savePomodoroTree(
        segments: List<PlinthPomodoroSegment>
    ): PlinthResult<PlinthTimerSnapshot> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.savePomodoroTree(endpoint, pin, segments)
        }.also { res ->
            if (res is PlinthResult.Success) {
                _timerSnapshotFlow.value = res.data
            }
        }
    }

    suspend fun pauseTimer(): PlinthResult<PlinthTimerSnapshot> =
        executeWithEndpointFallback { endpoint, pin -> apiClient.pauseTimer(endpoint, pin) }
            .also { if (it is PlinthResult.Success) _timerSnapshotFlow.value = it.data }

    suspend fun resumeTimer(): PlinthResult<PlinthTimerSnapshot> =
        executeWithEndpointFallback { endpoint, pin -> apiClient.resumeTimer(endpoint, pin) }
            .also { if (it is PlinthResult.Success) _timerSnapshotFlow.value = it.data }

    suspend fun skipTimer(): PlinthResult<PlinthTimerSnapshot> =
        executeWithEndpointFallback { endpoint, pin -> apiClient.skipTimer(endpoint, pin) }
            .also { if (it is PlinthResult.Success) _timerSnapshotFlow.value = it.data }

    suspend fun resetTimer(): PlinthResult<PlinthTimerSnapshot> =
        executeWithEndpointFallback { endpoint, pin -> apiClient.resetTimer(endpoint, pin) }
            .also { if (it is PlinthResult.Success) _timerSnapshotFlow.value = it.data }

    suspend fun patchTimerSettings(
        request: PlinthPatchTimerSettingsRequest
    ): PlinthResult<PlinthTimerSettings> {
        val res = executeWithEndpointFallback { endpoint, pin ->
            apiClient.patchTimerSettings(endpoint, pin, request)
        }
        if (res is PlinthResult.Success) {
            _timerSnapshotFlow.value = _timerSnapshotFlow.value?.copy(settings = res.data)
        }
        return res
    }

    suspend fun refreshTimerSessions(): PlinthResult<PlinthTimerSessionsResponse> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.getTimerSessions(endpoint, pin)
        }.also { res ->
            if (res is PlinthResult.Success) {
                _timerSessionsFlow.value = res.data
            }
        }
    }

    suspend fun exportTimerSessionsRaw(): PlinthResult<String> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.exportTimerSessionsRaw(endpoint, pin)
        }
    }

    suspend fun clearTimerSessions(): PlinthResult<Unit> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.clearTimerSessions(endpoint, pin)
        }.also { res ->
            if (res is PlinthResult.Success) {
                _timerSessionsFlow.value = PlinthTimerSessionsResponse(count = 0, sessions = emptyList())
                _timerSnapshotFlow.value = _timerSnapshotFlow.value?.copy(sessionCount = 0)
            }
        }
    }

    suspend fun setDisplayPage(page: String, wake: Boolean = true): PlinthResult<String> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.setDisplayPage(endpoint, pin, page, wake)
        }.also { res ->
            if (res is PlinthResult.Success) {
                _timerSnapshotFlow.value = _timerSnapshotFlow.value?.copy(currentPage = res.data)
            }
        }
    }

    // --- Alarm Sounds Operations (§8B) ---

    suspend fun refreshSounds(): PlinthResult<PlinthSoundsResponse> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.getSounds(endpoint, pin)
        }.also { res ->
            if (res is PlinthResult.Success) {
                _soundsFlow.value = res.data
            }
        }
    }

    suspend fun uploadSound(
        filename: String,
        audioBytes: ByteArray,
        mimeType: String = "audio/mpeg"
    ): PlinthResult<PlinthSoundOption> {
        val uploadRes = executeWithEndpointFallback { endpoint, pin ->
            apiClient.uploadSound(endpoint, pin, filename, audioBytes, mimeType)
        }
        if (uploadRes is PlinthResult.Success) {
            refreshSounds()
            endpointFlow.first()?.let { refreshStatusAndAlarmsOnly(it) }
        }
        return uploadRes
    }

    suspend fun deleteSound(sound: PlinthSoundOption): PlinthResult<String> {
        val target = sound.uri?.takeIf { it.isNotBlank() } ?: sound.relativePath
        val isUri = !sound.uri.isNullOrBlank()
        val delRes = executeWithEndpointFallback { endpoint, pin ->
            apiClient.deleteSound(endpoint, pin, target, isUri = isUri)
        }
        if (delRes is PlinthResult.Success) {
            refreshSounds()
            endpointFlow.first()?.let { refreshStatusAndAlarmsOnly(it) }
        }
        return delRes
    }

    // --- Calendar Sync Operations (§8C) ---

    suspend fun refreshCalendarStatus(): PlinthResult<PlinthCalendarStatus> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.getCalendarStatus(endpoint, pin)
        }.also { res ->
            if (res is PlinthResult.Success) {
                _calendarStatusFlow.value = res.data
            }
        }
    }

    suspend fun saveCalendarOAuth(
        credentialsJson: String? = null,
        clientId: String? = null,
        clientSecret: String? = null
    ): PlinthResult<PlinthCalendarStatus> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.saveCalendarOAuth(
                endpoint = endpoint,
                pin = pin,
                request = PlinthCalendarOAuthRequest(
                    clientId = clientId?.trim()?.takeIf { it.isNotEmpty() },
                    clientSecret = clientSecret?.trim()?.takeIf { it.isNotEmpty() },
                    credentialsJson = credentialsJson?.trim()?.takeIf { it.isNotEmpty() }
                )
            )
        }.also { res ->
            if (res is PlinthResult.Success) {
                _calendarStatusFlow.value = res.data
            }
        }
    }

    suspend fun startCalendarAuth(): PlinthResult<PlinthCalendarAuthStart> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.startCalendarAuth(endpoint, pin)
        }
    }

    suspend fun completeCalendarAuth(
        sessionId: String,
        redirectInput: String,
        autoSync: Boolean = true
    ): PlinthResult<PlinthCalendarAuthCompleteResponse> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.completeCalendarAuth(endpoint, pin, sessionId, redirectInput, autoSync)
        }.also { res ->
            if (res is PlinthResult.Success) {
                _calendarStatusFlow.value = res.data.status
            }
        }
    }

    suspend fun disconnectCalendar(): PlinthResult<PlinthCalendarStatus> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.disconnectCalendar(endpoint, pin)
        }.also { res ->
            if (res is PlinthResult.Success) {
                _calendarStatusFlow.value = res.data
            }
        }
    }

    suspend fun syncCalendarNow(): PlinthResult<PlinthCalendarSyncResponse> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.syncCalendarNow(endpoint, pin)
        }.also { res ->
            if (res is PlinthResult.Success) {
                _calendarStatusFlow.value = res.data.status
            }
        }
    }

    suspend fun updateVisibleCalendars(
        visibleCalendarIds: List<String>,
        syncNow: Boolean = true
    ): PlinthResult<PlinthCalendarStatus> {
        return executeWithEndpointFallback { endpoint, pin ->
            apiClient.updateVisibleCalendars(
                endpoint = endpoint,
                pin = pin,
                request = PlinthCalendarVisibleRequest(
                    visibleCalendarIds = visibleCalendarIds,
                    syncNow = syncNow
                )
            )
        }.also { res ->
            if (res is PlinthResult.Success) {
                _calendarStatusFlow.value = res.data
                refreshDeviceSettings()
            }
        }
    }

    suspend fun reResolveEndpointAfterFailure(current: PlinthEndpoint): PlinthEndpoint? {
        val resolved = nsdDiscovery.resolveFirstOrMatch(current.serviceName) ?: return null
        if (resolved != current) {
            prefs.saveEndpoint(resolved)
        }
        return resolved
    }

    private suspend fun refreshStatusAndAlarmsOnly(endpoint: PlinthEndpoint) {
        val pin = prefs.getPin(endpoint.key)
        val statusRes = apiClient.getStatus(endpoint, pin)
        val alarmsRes = apiClient.getAlarms(endpoint, pin)
        if (statusRes is PlinthResult.Success) {
            cacheDao.upsertStatus(statusRes.data.toCachedEntity(endpoint.key))
        }
        if (alarmsRes is PlinthResult.Success) {
            cacheDao.replaceAlarms(endpoint.key, alarmsRes.data.map { it.toCachedEntity(endpoint.key) })
        }
    }

    private fun updateMediaCachePreservingArtwork(
        incoming: PlinthMediaState,
        fetchedIncludeArtwork: Boolean
    ) {
        val prev = _mediaStateFlow.value
        val preservedBase64 = when {
            !incoming.active || !incoming.hasArtwork -> null
            incoming.artworkBase64 != null -> incoming.artworkBase64
            !fetchedIncludeArtwork && prev != null && prev.artworkRevision == incoming.artworkRevision ->
                prev.artworkBase64
            else -> null
        }
        _mediaStateFlow.value = incoming.copy(artworkBase64 = preservedBase64)
    }

    private suspend fun <T> executeWithEndpointFallback(
        block: suspend (PlinthEndpoint, String?) -> PlinthResult<T>
    ): PlinthResult<T> {
        val endpoint = ensureEndpointReady()
            ?: return PlinthResult.NetworkError("No Plinth clock connected")
        val pin = prefs.getPin(endpoint.key)
        val first = block(endpoint, pin)
        if (first is PlinthResult.NetworkError) {
            val resolved = reResolveEndpointAfterFailure(endpoint)
            if (resolved != null && resolved != endpoint) {
                val resolvedPin = prefs.getPin(resolved.key) ?: pin
                return block(resolved, resolvedPin)
            }
        }
        return first
    }

    private suspend fun <T> mutateAndRefetch(
        block: suspend (PlinthEndpoint, String?) -> PlinthResult<T>
    ): PlinthResult<PlinthSyncSnapshot> = syncMutex.withLock {
        val endpoint = endpointFlow.first()
            ?: return@withLock PlinthResult.NetworkError("Not connected to a Plinth device")
        val pin = prefs.getPin(endpoint.key)

        var activeEndpoint = endpoint
        var mutationResult = block(activeEndpoint, pin)
        if (mutationResult is PlinthResult.NetworkError) {
            val resolved = nsdDiscovery.resolveFirstOrMatch(activeEndpoint.serviceName)
            if (resolved != null && resolved != activeEndpoint) {
                activeEndpoint = resolved
                prefs.saveEndpoint(resolved)
                val resolvedPin = prefs.getPin(resolved.key) ?: pin
                mutationResult = block(resolved, resolvedPin)
            }
        }

        when (mutationResult) {
            is PlinthResult.Success -> refreshInternal(activeEndpoint, allowNsdFallback = false)
            is PlinthResult.AuthRequired -> mutationResult
            is PlinthResult.ApiError -> mutationResult
            is PlinthResult.NetworkError -> mutationResult
        }
    }

    private suspend fun refreshInternal(
        initialEndpoint: PlinthEndpoint,
        allowNsdFallback: Boolean
    ): PlinthResult<PlinthSyncSnapshot> {
        var endpoint = initialEndpoint
        var pin = prefs.getPin(endpoint.key)

        var statusResult = apiClient.getStatus(endpoint, pin)
        if (statusResult is PlinthResult.NetworkError && allowNsdFallback) {
            val reResolved = nsdDiscovery.resolveFirstOrMatch(endpoint.serviceName)
            if (reResolved != null && reResolved != endpoint) {
                endpoint = reResolved
                prefs.saveEndpoint(reResolved)
                pin = prefs.getPin(reResolved.key) ?: pin
                statusResult = apiClient.getStatus(reResolved, pin)
            }
        }

        val status = when (statusResult) {
            is PlinthResult.Success -> statusResult.data
            is PlinthResult.AuthRequired -> return statusResult
            is PlinthResult.ApiError -> return statusResult
            is PlinthResult.NetworkError -> return statusResult
        }

        val alarmsResult = apiClient.getAlarms(endpoint, pin)
        val alarms = when (alarmsResult) {
            is PlinthResult.Success -> alarmsResult.data
            is PlinthResult.AuthRequired -> return alarmsResult
            is PlinthResult.ApiError -> return alarmsResult
            is PlinthResult.NetworkError -> return alarmsResult
        }

        cacheDao.upsertStatus(status.toCachedEntity(endpoint.key))
        cacheDao.replaceAlarms(endpoint.key, alarms.map { it.toCachedEntity(endpoint.key) })

        val currentMedia = _mediaStateFlow.value
        val statusMedia = status.media
        if (statusMedia != null && !statusMedia.active && currentMedia?.active == true) {
            _mediaStateFlow.value = currentMedia.copy(active = false, isPlaying = false, state = "stopped")
        } else {
            val needFullMedia = statusMedia?.active == true || currentMedia == null
            val mediaRes = apiClient.getMedia(
                endpoint = endpoint,
                pin = pin,
                includeArtwork = needFullMedia && (
                    currentMedia == null ||
                        currentMedia.title != statusMedia?.title ||
                        currentMedia.artist != statusMedia?.artist ||
                        currentMedia.artworkBase64 == null
                    )
            )
            if (mediaRes is PlinthResult.Success) {
                updateMediaCachePreservingArtwork(
                    mediaRes.data,
                    fetchedIncludeArtwork = mediaRes.data.artworkBase64 != null
                )
            }
        }

        // Best-effort sync of Plinth device settings and Google Calendar status (§10.1)
        when (val settingsRes = apiClient.getSettings(endpoint, pin)) {
            is PlinthResult.Success -> _deviceSettingsFlow.value = settingsRes.data
            else -> Unit
        }
        when (val calRes = apiClient.getCalendarStatus(endpoint, pin)) {
            is PlinthResult.Success -> _calendarStatusFlow.value = calRes.data
            else -> Unit
        }
        when (val timerRes = apiClient.getTimer(endpoint, pin)) {
            is PlinthResult.Success -> _timerSnapshotFlow.value = timerRes.data
            else -> Unit
        }

        return PlinthResult.Success(
            PlinthSyncSnapshot(
                endpoint = endpoint,
                status = status,
                alarms = alarms,
                media = _mediaStateFlow.value
            )
        )
    }
}
