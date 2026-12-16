package com.finial.clock.data.repository

import com.finial.clock.data.local.PlinthCacheDao
import com.finial.clock.data.local.toCachedEntity
import com.finial.clock.data.local.toDomain
import com.finial.clock.data.plinth.PlinthApiClient
import com.finial.clock.data.plinth.PlinthCreateAlarmRequest
import com.finial.clock.data.plinth.PlinthNsdDiscovery
import com.finial.clock.data.plinth.PlinthPatchMediaRequest
import com.finial.clock.data.plinth.PlinthPostMediaRequest
import com.finial.clock.data.plinth.PlinthResult
import com.finial.clock.data.plinth.PlinthUpdateAlarmRequest
import com.finial.clock.data.prefs.FinialPreferencesDataStore
import com.finial.clock.domain.PlinthAlarm
import com.finial.clock.domain.PlinthEndpoint
import com.finial.clock.domain.PlinthMediaCommandsResponse
import com.finial.clock.domain.PlinthMediaState
import com.finial.clock.domain.PlinthStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
    }

    /**
     * Fetches `/api/v1/status`, `/api/v1/alarms`, and `/api/v1/media` together per
     * PLINTH_CLIENT_GUIDELINES.md §8/§9 and caches alarms + status in Room.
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
        return executeMediaWithFallback { endpoint, pin ->
            apiClient.getMedia(endpoint, pin, includeArtwork = includeArtwork)
        }.also { result ->
            if (result is PlinthResult.Success) {
                updateMediaCachePreservingArtwork(result.data, fetchedIncludeArtwork = includeArtwork)
            }
        }
    }

    suspend fun postMedia(request: PlinthPostMediaRequest): PlinthResult<PlinthMediaState> {
        return mediaMutationMutex.withLock {
            executeMediaWithFallback { endpoint, pin ->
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
            executeMediaWithFallback { endpoint, pin ->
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
            executeMediaWithFallback { endpoint, pin ->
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
        return executeMediaWithFallback { endpoint, pin ->
            apiClient.postMediaCommand(endpoint, pin, action, positionMillis)
        }.also { result ->
            if (result is PlinthResult.Success && result.data != null) {
                updateMediaCachePreservingArtwork(result.data, fetchedIncludeArtwork = false)
            }
        }
    }

    /**
     * Long-poll endpoint (`GET /api/v1/media/commands`). Intentionally runs outside [syncMutex]
     * so 25s waiting never blocks alarm or media state mutations.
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

    suspend fun reResolveEndpointAfterFailure(current: PlinthEndpoint): PlinthEndpoint? {
        val resolved = nsdDiscovery.resolveFirstOrMatch(current.serviceName) ?: return null
        if (resolved != current) {
            prefs.saveEndpoint(resolved)
        }
        return resolved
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

    private suspend fun <T> executeMediaWithFallback(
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
