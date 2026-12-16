package com.finial.clock.media

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import com.finial.clock.data.plinth.PlinthPatchMediaRequest
import com.finial.clock.data.plinth.PlinthPostMediaRequest
import com.finial.clock.data.plinth.PlinthResult
import com.finial.clock.data.prefs.FinialPreferencesDataStore
import com.finial.clock.data.repository.PlinthRepository
import com.finial.clock.domain.PlinthEndpoint
import com.finial.clock.domain.PlinthMediaCommand
import com.finial.clock.domain.PlinthMediaCommandsResponse
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Immutable
data class MediaBridgeStatus(
    val listenerConnected: Boolean = false,
    val isMirroringEnabled: Boolean = true,
    val isCommandLoopRunning: Boolean = false,
    val activeLocalSourceApp: String? = null,
    val activeLocalTrackTitle: String? = null,
    val activeLocalIsPlaying: Boolean = false,
    val lastSyncError: String? = null
)

/**
 * Event-driven MediaSession bridge and background Wi-Fi / boot auto-connect coordinator.
 *
 * Implements PLINTH_CLIENT_GUIDELINES.md §7 & §9:
 * - Observes active sessions via [MediaSessionManager] + [PlinthMediaListenerService]
 * - Pushes `POST /api/v1/media` with downscaled JPEG artwork only on track/cover change
 * - Pushes `PATCH /api/v1/media` with elapsed-time-adjusted position on state/seek/speed changes
 * - Pushes `DELETE /api/v1/media` when playback sessions end
 * - Runs a single quiet long-poll loop (`GET /api/v1/media/commands?afterSeq=...&waitMs=25000`)
 *   with exponential backoff (`1s -> 2s -> 5s -> 15s`) and mDNS re-resolution
 */
class MediaBridgeController(
    context: Context,
    private val repository: PlinthRepository,
    private val preferences: FinialPreferencesDataStore
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mediaSessionManager =
        appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _bridgeStatus = MutableStateFlow(MediaBridgeStatus())
    val bridgeStatus: StateFlow<MediaBridgeStatus> = _bridgeStatus.asStateFlow()

    private val listenerComponent = ComponentName(appContext, PlinthMediaListenerService::class.java)
    private var sessionsListenerRegistered = false
    private var activeController: MediaController? = null
    private var controllerCallback: MediaController.Callback? = null

    private var lastSyncedTrack: TrackIdentity? = null
    private var lastSyncedPlayback: PlaybackSnapshot? = null
    private var plinthHasSyncedSession = false
    private val syncStateMutex = Mutex()

    private val commandCursor = MediaCommandCursor()
    private var activeLoopEndpointKey: String? = null
    private var commandLoopJob: Job? = null
    private var networkCallbackRegistered = false
    private var started = false

    private data class TrackIdentity(
        val title: String,
        val artist: String,
        val album: String,
        val sourceApp: String,
        val artworkHash: String
    )

    private data class PlaybackSnapshot(
        val isPlaying: Boolean,
        val state: String,
        val durationMillis: Long,
        val positionMillis: Long,
        val playbackSpeed: Float,
        val sentAtElapsedMillis: Long
    )

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            selectAndAttachController(controllers.orEmpty())
        }

    private val wifiCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onLost(network: Network) {
            commandCursor.markNeedsResync()
        }

        override fun onAvailable(network: Network) {
            commandCursor.markNeedsResync()
            scope.launch {
                val settings = preferences.getSettings()
                if (settings.autoConnectOnBootAndWifi) {
                    repository.refreshAll(allowNsdFallback = true)
                    syncStateMutex.withLock {
                        plinthHasSyncedSession = false
                    }
                    syncCurrentControllerToPlinth()
                }
                val endpoint = repository.ensureEndpointReady()
                if (endpoint != null && preferences.getSettings().mediaBridgeEnabled) {
                    startCommandLongPoll(endpoint, forceRestart = true)
                }
            }
        }
    }

    fun start() {
        if (started) return
        started = true
        registerWifiAutoConnectCallback()
        attachMediaSessionObserverIfPermitted()
        observeConnectionAndSettings()
    }

    fun onBootOrPackageReplaced() {
        start()
        commandCursor.markReset()
        scope.launch {
            val settings = preferences.getSettings()
            if (settings.autoConnectOnBootAndWifi) {
                repository.refreshAll(allowNsdFallback = true)
            }
            attachMediaSessionObserverIfPermitted()
            syncCurrentControllerToPlinth()
        }
    }

    fun onNotificationListenerConnected() {
        _bridgeStatus.value = _bridgeStatus.value.copy(listenerConnected = true)
        attachMediaSessionObserverIfPermitted()
    }

    fun onNotificationListenerDisconnected() {
        _bridgeStatus.value = _bridgeStatus.value.copy(
            listenerConnected = false,
            activeLocalSourceApp = null,
            activeLocalTrackTitle = null,
            activeLocalIsPlaying = false
        )
        detachController()
        sessionsListenerRegistered = false
    }

    fun refreshSessionAttachment() {
        attachMediaSessionObserverIfPermitted()
    }

    private fun observeConnectionAndSettings() {
        scope.launch {
            combine(
                repository.endpointFlow,
                preferences.settingsFlow
            ) { endpoint, settings ->
                endpoint to settings
            }.collect { (endpoint, settings) ->
                _bridgeStatus.value = _bridgeStatus.value.copy(
                    isMirroringEnabled = settings.mediaBridgeEnabled
                )
                if (endpoint != null && settings.mediaBridgeEnabled) {
                    if (activeLoopEndpointKey != endpoint.key || commandLoopJob?.isActive != true) {
                        startCommandLongPoll(endpoint, forceRestart = true)
                    }
                    syncCurrentControllerToPlinth()
                } else {
                    stopCommandLongPoll()
                }
            }
        }
    }

    private fun registerWifiAutoConnectCallback() {
        if (networkCallbackRegistered) return
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        runCatching {
            connectivityManager.registerNetworkCallback(request, wifiCallback)
            networkCallbackRegistered = true
        }
    }

    private fun attachMediaSessionObserverIfPermitted() {
        if (!BackgroundPermissionHelper.hasNotificationAccess(appContext)) return
        runCatching {
            if (!sessionsListenerRegistered) {
                mediaSessionManager.addOnActiveSessionsChangedListener(
                    sessionsChangedListener,
                    listenerComponent
                )
                sessionsListenerRegistered = true
            }
            val current = mediaSessionManager.getActiveSessions(listenerComponent)
            _bridgeStatus.value = _bridgeStatus.value.copy(listenerConnected = true)
            selectAndAttachController(current)
        }.onFailure {
            sessionsListenerRegistered = false
        }
    }

    private fun selectAndAttachController(controllers: List<MediaController>) {
        val candidates = controllers.filter { it.packageName != appContext.packageName }
        val chosen = candidates.firstOrNull { isActivelyPlaying(it.playbackState) }
            ?: candidates.firstOrNull { !extractTitle(it.metadata).isNullOrBlank() }
            ?: candidates.firstOrNull()

        if (chosen == null) {
            detachController()
            _bridgeStatus.value = _bridgeStatus.value.copy(
                activeLocalSourceApp = null,
                activeLocalTrackTitle = null,
                activeLocalIsPlaying = false
            )
            scope.launch {
                if (plinthHasSyncedSession && preferences.getSettings().mediaBridgeEnabled) {
                    plinthHasSyncedSession = false
                    lastSyncedTrack = null
                    lastSyncedPlayback = null
                    repository.deleteMedia()
                }
            }
            return
        }

        if (activeController?.sessionToken == chosen.sessionToken) {
            scope.launch { syncCurrentControllerToPlinth() }
            return
        }

        detachController()
        activeController = chosen
        val callback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) {
                scope.launch { syncCurrentControllerToPlinth() }
            }

            override fun onPlaybackStateChanged(state: PlaybackState?) {
                scope.launch { syncCurrentControllerToPlinth() }
            }

            override fun onSessionDestroyed() {
                scope.launch {
                    val destroyedToken = chosen.sessionToken
                    if (activeController?.sessionToken == destroyedToken) {
                        detachController()
                        _bridgeStatus.value = _bridgeStatus.value.copy(
                            activeLocalSourceApp = null,
                            activeLocalTrackTitle = null,
                            activeLocalIsPlaying = false
                        )
                        if (plinthHasSyncedSession && preferences.getSettings().mediaBridgeEnabled) {
                            plinthHasSyncedSession = false
                            lastSyncedTrack = null
                            lastSyncedPlayback = null
                            repository.deleteMedia()
                        }
                        attachMediaSessionObserverIfPermitted()
                    }
                }
            }
        }
        controllerCallback = callback
        chosen.registerCallback(callback)
        scope.launch { syncCurrentControllerToPlinth() }
    }

    private fun detachController() {
        val current = activeController
        val cb = controllerCallback
        if (current != null && cb != null) {
            runCatching { current.unregisterCallback(cb) }
        }
        activeController = null
        controllerCallback = null
    }

    private suspend fun syncCurrentControllerToPlinth() = syncStateMutex.withLock {
        val settings = preferences.getSettings()
        val controller = activeController ?: return@withLock
        val metadata = controller.metadata
        val pbState = controller.playbackState

        val title = extractTitle(metadata)?.trim().orEmpty()
        val artist = extractArtist(metadata)?.trim().orEmpty()
        val album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM)?.trim().orEmpty()
        val sourceApp = resolveAppLabel(controller.packageName)
        val isPlaying = isActivelyPlaying(pbState)
        val stateName = mapPlaybackStateName(pbState)

        _bridgeStatus.value = _bridgeStatus.value.copy(
            activeLocalSourceApp = sourceApp,
            activeLocalTrackTitle = title.ifBlank { null },
            activeLocalIsPlaying = isPlaying
        )

        if (!settings.mediaBridgeEnabled) return@withLock
        if (repository.ensureEndpointReady() == null) return@withLock

        if (stateName == "stopped" || title.isBlank()) {
            if (plinthHasSyncedSession) {
                plinthHasSyncedSession = false
                lastSyncedTrack = null
                lastSyncedPlayback = null
                repository.deleteMedia()
            }
            return@withLock
        }

        val durationMillis = (metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L).coerceAtLeast(0L)
        val exactPos = computeExactPositionMillis(pbState, durationMillis)
        val speed = pbState?.playbackSpeed?.takeIf { it > 0f } ?: 1.0f
        val nowElapsed = SystemClock.elapsedRealtime()

        val artwork = ArtworkEncoder.encodeFromMetadata(appContext, metadata)
        val track = TrackIdentity(
            title = title,
            artist = artist,
            album = album,
            sourceApp = sourceApp,
            artworkHash = artwork.hashKey
        )

        val prevTrack = lastSyncedTrack
        val prevPlayback = lastSyncedPlayback

        if (!plinthHasSyncedSession || prevTrack == null || prevTrack != track) {
            val sameTitleArtist = prevTrack != null &&
                prevTrack.title == track.title &&
                prevTrack.artist == track.artist
            val artworkField = when {
                artwork.artworkBase64 != null -> artwork.artworkBase64
                sameTitleArtist && prevTrack?.artworkHash == track.artworkHash -> null
                else -> ""
            }
            val result = repository.postMedia(
                PlinthPostMediaRequest(
                    title = title,
                    artist = artist,
                    album = album,
                    sourceApp = sourceApp,
                    isPlaying = isPlaying,
                    state = stateName,
                    durationMillis = durationMillis,
                    positionMillis = exactPos,
                    playbackSpeed = speed,
                    artworkBase64 = artworkField,
                    artworkUrl = artwork.artworkUrl
                )
            )
            handleSyncResult(result, track, PlaybackSnapshot(isPlaying, stateName, durationMillis, exactPos, speed, nowElapsed))
        } else if (shouldSendPatch(prevPlayback, isPlaying, stateName, durationMillis, exactPos, speed, nowElapsed)) {
            val result = repository.patchMedia(
                PlinthPatchMediaRequest(
                    isPlaying = isPlaying,
                    state = stateName,
                    positionMillis = exactPos,
                    durationMillis = durationMillis,
                    playbackSpeed = speed
                )
            )
            handleSyncResult(result, track, PlaybackSnapshot(isPlaying, stateName, durationMillis, exactPos, speed, nowElapsed))
        }
    }

    private fun handleSyncResult(
        result: PlinthResult<*>,
        track: TrackIdentity,
        snapshot: PlaybackSnapshot
    ) {
        when (result) {
            is PlinthResult.Success -> {
                plinthHasSyncedSession = true
                lastSyncedTrack = track
                lastSyncedPlayback = snapshot
                _bridgeStatus.value = _bridgeStatus.value.copy(lastSyncError = null)
            }
            is PlinthResult.AuthRequired -> {
                _bridgeStatus.value = _bridgeStatus.value.copy(lastSyncError = "PIN required on Plinth")
            }
            is PlinthResult.ApiError -> {
                _bridgeStatus.value = _bridgeStatus.value.copy(lastSyncError = result.message)
            }
            is PlinthResult.NetworkError -> {
                _bridgeStatus.value = _bridgeStatus.value.copy(lastSyncError = result.message)
            }
        }
    }

    private fun shouldSendPatch(
        prev: PlaybackSnapshot?,
        isPlaying: Boolean,
        state: String,
        durationMillis: Long,
        exactPos: Long,
        speed: Float,
        nowElapsed: Long
    ): Boolean {
        if (prev == null) return true
        if (prev.isPlaying != isPlaying || prev.state != state) return true
        if (prev.durationMillis != durationMillis) return true
        if (abs(prev.playbackSpeed - speed) > 0.05f) return true

        val predictedPos = if (prev.isPlaying) {
            prev.positionMillis + ((nowElapsed - prev.sentAtElapsedMillis) * prev.playbackSpeed).toLong()
        } else {
            prev.positionMillis
        }
        return abs(exactPos - predictedPos) > SEEK_DRIFT_THRESHOLD_MS
    }

    @Synchronized
    private fun startCommandLongPoll(
        initialEndpoint: PlinthEndpoint,
        forceRestart: Boolean = false
    ) {
        if (!forceRestart && activeLoopEndpointKey == initialEndpoint.key && commandLoopJob?.isActive == true) {
            return
        }
        commandLoopJob?.cancel()
        activeLoopEndpointKey = initialEndpoint.key
        commandCursor.markReset()
        commandLoopJob = scope.launch {
            _bridgeStatus.value = _bridgeStatus.value.copy(isCommandLoopRunning = true)
            var currentEndpoint = initialEndpoint
            var backoffMs = 1_000L

            while (isActive) {
                val cursorSeq = commandCursor.syncedSeq
                if (commandCursor.needsResync || cursorSeq == null) {
                    // Always resync cursor via non-blocking waitMs=0 before dispatching commands (§9.3)
                    when (val syncRes = repository.pollMediaCommands(afterSeq = 0L, waitMs = 0L)) {
                        is PlinthResult.Success -> {
                            commandCursor.onCursorSynced(syncRes.data.latestSeq)
                            backoffMs = 1_000L
                            _bridgeStatus.value = _bridgeStatus.value.copy(lastSyncError = null)
                        }

                        is PlinthResult.AuthRequired -> {
                            _bridgeStatus.value = _bridgeStatus.value.copy(
                                isCommandLoopRunning = false,
                                lastSyncError = "PIN required on Plinth"
                            )
                            break
                        }

                        is PlinthResult.ApiError -> {
                            _bridgeStatus.value = _bridgeStatus.value.copy(lastSyncError = syncRes.message)
                            delay(backoffMs)
                            backoffMs = nextBackoff(backoffMs)
                        }

                        is PlinthResult.NetworkError -> {
                            _bridgeStatus.value = _bridgeStatus.value.copy(lastSyncError = syncRes.message)
                            val resolved = repository.reResolveEndpointAfterFailure(currentEndpoint)
                            if (resolved != null) {
                                currentEndpoint = resolved
                            }
                            delay(backoffMs)
                            backoffMs = nextBackoff(backoffMs)
                        }
                    }
                    continue
                }

                when (val res = repository.pollMediaCommands(afterSeq = cursorSeq, waitMs = 25_000L)) {
                    is PlinthResult.Success -> {
                        backoffMs = 1_000L
                        _bridgeStatus.value = _bridgeStatus.value.copy(lastSyncError = null)
                        val commands = commandCursor.onPollResponse(res.data)
                        if (isActive) {
                            for (cmd in commands) {
                                dispatchRemoteCommand(cmd.action, cmd.positionMillis)
                            }
                        }
                    }

                    is PlinthResult.AuthRequired -> {
                        _bridgeStatus.value = _bridgeStatus.value.copy(
                            isCommandLoopRunning = false,
                            lastSyncError = "PIN required on Plinth"
                        )
                        break
                    }

                    is PlinthResult.ApiError -> {
                        commandCursor.markNeedsResync()
                        _bridgeStatus.value = _bridgeStatus.value.copy(lastSyncError = res.message)
                        delay(backoffMs)
                        backoffMs = nextBackoff(backoffMs)
                    }

                    is PlinthResult.NetworkError -> {
                        commandCursor.markNeedsResync()
                        _bridgeStatus.value = _bridgeStatus.value.copy(lastSyncError = res.message)
                        val resolved = repository.reResolveEndpointAfterFailure(currentEndpoint)
                        if (resolved != null) {
                            currentEndpoint = resolved
                        }
                        delay(backoffMs)
                        backoffMs = nextBackoff(backoffMs)
                    }
                }
            }
            _bridgeStatus.value = _bridgeStatus.value.copy(isCommandLoopRunning = false)
        }
    }

    @Synchronized
    private fun stopCommandLongPoll() {
        commandLoopJob?.cancel()
        commandLoopJob = null
        activeLoopEndpointKey = null
        commandCursor.markReset()
        _bridgeStatus.value = _bridgeStatus.value.copy(isCommandLoopRunning = false)
    }

    private fun dispatchRemoteCommand(action: String, positionMillis: Long?) {
        val controller = activeController ?: return
        val controls = controller.transportControls
        when (action.trim().lowercase()) {
            "play" -> controls.play()
            "pause" -> controls.pause()
            "toggle" -> {
                if (isActivelyPlaying(controller.playbackState)) controls.pause()
                else controls.play()
            }
            "previous" -> controls.skipToPrevious()
            "next" -> controls.skipToNext()
            "seek" -> {
                val target = positionMillis ?: return
                if (target >= 0L) controls.seekTo(target)
            }
        }
    }

    private fun computeExactPositionMillis(pbState: PlaybackState?, durationMillis: Long): Long {
        if (pbState == null) return 0L
        val raw = if (pbState.state == PlaybackState.STATE_PLAYING) {
            val elapsed = (SystemClock.elapsedRealtime() - pbState.lastPositionUpdateTime).coerceAtLeast(0L)
            pbState.position + (elapsed * pbState.playbackSpeed.coerceAtLeast(0.1f)).toLong()
        } else {
            pbState.position
        }.coerceAtLeast(0L)
        return if (durationMillis > 0L) raw.coerceAtMost(durationMillis) else raw
    }

    private fun isActivelyPlaying(state: PlaybackState?): Boolean {
        if (state == null) return false
        return when (state.state) {
            PlaybackState.STATE_PLAYING,
            PlaybackState.STATE_BUFFERING,
            PlaybackState.STATE_FAST_FORWARDING,
            PlaybackState.STATE_REWINDING -> true
            else -> false
        }
    }

    private fun mapPlaybackStateName(state: PlaybackState?): String {
        if (state == null) return "stopped"
        return when (state.state) {
            PlaybackState.STATE_PLAYING,
            PlaybackState.STATE_BUFFERING,
            PlaybackState.STATE_FAST_FORWARDING,
            PlaybackState.STATE_REWINDING -> "playing"
            PlaybackState.STATE_PAUSED -> "paused"
            PlaybackState.STATE_NONE,
            PlaybackState.STATE_STOPPED,
            PlaybackState.STATE_ERROR -> "stopped"
            else -> "paused"
        }
    }

    private fun extractTitle(metadata: MediaMetadata?): String? {
        return metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
    }

    private fun extractArtist(metadata: MediaMetadata?): String? {
        return metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
    }

    private fun resolveAppLabel(packageName: String): String {
        return runCatching {
            val pm = appContext.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }

    private fun nextBackoff(current: Long): Long = when {
        current < 2_000L -> 2_000L
        current < 5_000L -> 5_000L
        else -> 15_000L
    }

    companion object {
        private const val SEEK_DRIFT_THRESHOLD_MS = 1_500L
    }
}

/**
 * Tracks the Plinth remote command sequence cursor (`afterSeq`) cleanly across reconnects,
 * initial network outages, and Plinth server restarts so stale `play` / `toggle` commands queued
 * while offline or before connection can never replay unprompted.
 */
internal class MediaCommandCursor {
    @Volatile
    var syncedSeq: Long? = null
        private set

    @Volatile
    var needsResync: Boolean = true
        private set

    fun markNeedsResync() {
        needsResync = true
    }

    fun markReset() {
        syncedSeq = null
        needsResync = true
    }

    fun onCursorSynced(latestSeq: Long) {
        syncedSeq = latestSeq.coerceAtLeast(0L)
        needsResync = false
    }

    fun onPollResponse(response: PlinthMediaCommandsResponse): List<PlinthMediaCommand> {
        val cursor = syncedSeq
        val latest = response.latestSeq.coerceAtLeast(0L)
        if (cursor == null || needsResync) {
            syncedSeq = latest
            needsResync = false
            return emptyList()
        }
        if (latest < cursor) {
            syncedSeq = latest
            return emptyList()
        }
        val liveCommands = response.commands.filter { it.seq > cursor }
        if (latest > cursor) {
            syncedSeq = latest
        }
        return liveCommands
    }
}
