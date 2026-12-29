package com.finial.clock.data.plinth

import com.finial.clock.domain.ClockVariableFontSpec
import com.finial.clock.domain.DaysMask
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
import java.io.IOException
import java.net.URLEncoder
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * HTTP/1.1 REST client implementing the Plinth LAN Alarm, Media, Settings, Sounds, and Calendar API specification.
 * Enforces HTTP/1.1 (`Connection: close`), UTF-8 JSON, `512 KB` JSON cap (`384 KB` raw artwork),
 * `15 MB` audio upload cap (`16 MB` body), `X-Plinth-Pin` authentication, and dedicated timeouts
 * for long-polling (`35s`), remote OAuth/root tests (`15s`–`35s`), and audio uploads (`60s`).
 */
class PlinthApiClient(
    private val elapsedRealtimeProvider: () -> Long = { android.os.SystemClock.elapsedRealtime() },
    clientBuilder: OkHttpClient.Builder = OkHttpClient.Builder()
) {

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = false
        isLenient = true
    }

    private val client: OkHttpClient = clientBuilder
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectionPool(ConnectionPool(0, 1, TimeUnit.MILLISECONDS))
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private val managementClient: OkHttpClient = client.newBuilder()
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val longPollClient: OkHttpClient = client.newBuilder()
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val uploadClient: OkHttpClient = client.newBuilder()
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    // --- Status & Alarms API (§6) ---

    suspend fun getStatus(
        endpoint: PlinthEndpoint,
        pin: String?
    ): PlinthResult<PlinthStatus> = executeJson(
        httpClient = client,
        endpoint = endpoint,
        path = "/api/v1/status",
        method = "GET",
        bodyJson = null,
        pin = pin
    ) { raw ->
        json.decodeFromString<PlinthStatusDto>(raw)
            .toDomain(syncedAtElapsedRealtimeMillis = elapsedRealtimeProvider())
    }

    suspend fun getAlarms(
        endpoint: PlinthEndpoint,
        pin: String?
    ): PlinthResult<List<PlinthAlarm>> = executeJson(
        httpClient = client,
        endpoint = endpoint,
        path = "/api/v1/alarms",
        method = "GET",
        bodyJson = null,
        pin = pin
    ) { raw ->
        json.decodeFromString<PlinthAlarmsResponseDto>(raw).alarms.map { it.toDomain() }
    }

    suspend fun getAlarm(
        endpoint: PlinthEndpoint,
        pin: String?,
        alarmId: Int
    ): PlinthResult<PlinthAlarm> {
        if (alarmId <= 0) {
            return PlinthResult.ApiError(400, "invalid_id", "Alarm ID must be > 0")
        }
        return executeJson(
            httpClient = client,
            endpoint = endpoint,
            path = "/api/v1/alarms/$alarmId",
            method = "GET",
            bodyJson = null,
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthAlarmDto>(raw).toDomain()
        }
    }

    suspend fun createAlarm(
        endpoint: PlinthEndpoint,
        pin: String?,
        request: PlinthCreateAlarmRequest
    ): PlinthResult<PlinthAlarm> {
        validateAlarmFields(
            hour = request.hour,
            minute = request.minute,
            days = request.days,
            daysMask = request.daysMask,
            snoozeMinutes = request.snoozeMinutes,
            ringtoneUri = if (request.includeRingtoneUri) request.ringtoneUri else null,
            skippedDates = request.skippedDates
        )?.let { return it }

        val sanitized = request.copy(
            label = request.label?.trim()?.take(MAX_LABEL_LENGTH),
            skippedDates = request.skippedDates?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct()?.sorted()
        )
        val payload = encodeWithExplicitNull(
            baseObj = json.encodeToJsonElement(sanitized).jsonObject,
            includeField = request.includeRingtoneUri,
            fieldName = "ringtoneUri",
            fieldValue = request.ringtoneUri
        )
        return executeJson(
            httpClient = client,
            endpoint = endpoint,
            path = "/api/v1/alarms",
            method = "POST",
            bodyJson = payload,
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthAlarmDto>(raw).toDomain()
        }
    }

    suspend fun updateAlarm(
        endpoint: PlinthEndpoint,
        pin: String?,
        alarmId: Int,
        request: PlinthUpdateAlarmRequest,
        usePut: Boolean = false
    ): PlinthResult<PlinthAlarm> {
        if (alarmId <= 0) {
            return PlinthResult.ApiError(400, "invalid_id", "Alarm ID must be > 0")
        }
        validateAlarmFields(
            hour = request.hour,
            minute = request.minute,
            days = request.days,
            daysMask = request.daysMask,
            snoozeMinutes = request.snoozeMinutes,
            ringtoneUri = if (request.includeRingtoneUri) request.ringtoneUri else null,
            skippedDates = request.skippedDates
        )?.let { return it }

        val sanitized = request.copy(
            label = request.label?.trim()?.take(MAX_LABEL_LENGTH),
            skippedDates = request.skippedDates?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct()?.sorted()
        )
        val payload = encodeWithExplicitNull(
            baseObj = json.encodeToJsonElement(sanitized).jsonObject,
            includeField = request.includeRingtoneUri,
            fieldName = "ringtoneUri",
            fieldValue = request.ringtoneUri
        )
        return executeJson(
            httpClient = client,
            endpoint = endpoint,
            path = "/api/v1/alarms/$alarmId",
            method = if (usePut) "PUT" else "PATCH",
            bodyJson = payload,
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthAlarmDto>(raw).toDomain()
        }
    }

    suspend fun toggleAlarm(
        endpoint: PlinthEndpoint,
        pin: String?,
        alarmId: Int,
        explicitEnabled: Boolean? = null
    ): PlinthResult<PlinthAlarm> {
        if (alarmId <= 0) {
            return PlinthResult.ApiError(400, "invalid_id", "Alarm ID must be > 0")
        }
        val payload = if (explicitEnabled != null) {
            json.encodeToString(PlinthToggleRequest(explicitEnabled))
        } else {
            "{}"
        }
        return executeJson(
            httpClient = client,
            endpoint = endpoint,
            path = "/api/v1/alarms/$alarmId/toggle",
            method = "POST",
            bodyJson = payload,
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthAlarmDto>(raw).toDomain()
        }
    }

    suspend fun deleteAlarm(
        endpoint: PlinthEndpoint,
        pin: String?,
        alarmId: Int
    ): PlinthResult<Int> {
        if (alarmId <= 0) {
            return PlinthResult.ApiError(400, "invalid_id", "Alarm ID must be > 0")
        }
        return executeJson(
            httpClient = client,
            endpoint = endpoint,
            path = "/api/v1/alarms/$alarmId",
            method = "DELETE",
            bodyJson = null,
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthDeleteResponseDto>(raw).deletedId
        }
    }

    // --- Media Control & Now Playing Sync API (§7) ---

    suspend fun getMedia(
        endpoint: PlinthEndpoint,
        pin: String?,
        includeArtwork: Boolean = false
    ): PlinthResult<PlinthMediaState> {
        val path = if (includeArtwork) "/api/v1/media?includeArtwork=1" else "/api/v1/media"
        return executeJson(
            httpClient = client,
            endpoint = endpoint,
            path = path,
            method = "GET",
            bodyJson = null,
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthMediaStateDto>(raw)
                .toDomain(syncedAtElapsedRealtimeMillis = elapsedRealtimeProvider())
        }
    }

    suspend fun postMedia(
        endpoint: PlinthEndpoint,
        pin: String?,
        request: PlinthPostMediaRequest,
        usePut: Boolean = false
    ): PlinthResult<PlinthMediaState> {
        val isStopping = request.state.equals("stopped", ignoreCase = true) || request.active == false
        if (!isStopping && request.title.isNullOrBlank()) {
            return PlinthResult.ApiError(400, "validation_error", "'title' is required when reporting media")
        }
        validateMediaFields(
            durationMillis = request.durationMillis,
            positionMillis = request.positionMillis,
            playbackSpeed = request.playbackSpeed,
            artworkBase64 = request.artworkBase64
        )?.let { return it }

        val payload = json.encodeToString(request)
        return executeJson(
            httpClient = client,
            endpoint = endpoint,
            path = "/api/v1/media",
            method = if (usePut) "PUT" else "POST",
            bodyJson = payload,
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthMediaStateDto>(raw)
                .toDomain(syncedAtElapsedRealtimeMillis = elapsedRealtimeProvider())
        }
    }

    suspend fun patchMedia(
        endpoint: PlinthEndpoint,
        pin: String?,
        request: PlinthPatchMediaRequest
    ): PlinthResult<PlinthMediaState> {
        validateMediaFields(
            durationMillis = request.durationMillis,
            positionMillis = request.positionMillis,
            playbackSpeed = request.playbackSpeed,
            artworkBase64 = null
        )?.let { return it }

        val payload = json.encodeToString(request)
        return executeJson(
            httpClient = client,
            endpoint = endpoint,
            path = "/api/v1/media",
            method = "PATCH",
            bodyJson = payload,
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthMediaStateDto>(raw)
                .toDomain(syncedAtElapsedRealtimeMillis = elapsedRealtimeProvider())
        }
    }

    suspend fun deleteMedia(
        endpoint: PlinthEndpoint,
        pin: String?
    ): PlinthResult<PlinthMediaState> = executeJson(
        httpClient = client,
        endpoint = endpoint,
        path = "/api/v1/media",
        method = "DELETE",
        bodyJson = null,
        pin = pin
    ) { raw ->
        json.decodeFromString<PlinthMediaStateDto>(raw)
            .toDomain(syncedAtElapsedRealtimeMillis = elapsedRealtimeProvider())
    }

    suspend fun pollMediaCommands(
        endpoint: PlinthEndpoint,
        pin: String?,
        afterSeq: Long = 0L,
        waitMs: Long = 25_000L
    ): PlinthResult<PlinthMediaCommandsResponse> {
        val clampedWait = waitMs.coerceIn(0L, 30_000L)
        val clampedSeq = afterSeq.coerceAtLeast(0L)
        val http = if (clampedWait > 5_000L) longPollClient else client
        return executeJson(
            httpClient = http,
            endpoint = endpoint,
            path = "/api/v1/media/commands?afterSeq=$clampedSeq&waitMs=$clampedWait",
            method = "GET",
            bodyJson = null,
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthMediaCommandsResponseDto>(raw).toDomain()
        }
    }

    suspend fun postMediaCommand(
        endpoint: PlinthEndpoint,
        pin: String?,
        action: String,
        positionMillis: Long? = null
    ): PlinthResult<PlinthMediaState?> {
        val normalizedAction = action.trim().lowercase(Locale.US)
        if (normalizedAction !in VALID_MEDIA_ACTIONS) {
            return PlinthResult.ApiError(400, "validation_error", "Unsupported media action '$action'")
        }
        if (normalizedAction == "seek" && (positionMillis == null || positionMillis < 0L)) {
            return PlinthResult.ApiError(400, "validation_error", "'positionMillis' must be >= 0 for seek")
        }
        val payload = json.encodeToString(
            PlinthPostMediaCommandRequest(
                action = normalizedAction,
                positionMillis = if (normalizedAction == "seek") positionMillis else null
            )
        )
        return executeJson(
            httpClient = client,
            endpoint = endpoint,
            path = "/api/v1/media/command",
            method = "POST",
            bodyJson = payload,
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthPostMediaCommandResponseDto>(raw)
                .media
                ?.toDomain(syncedAtElapsedRealtimeMillis = elapsedRealtimeProvider())
        }
    }

    // --- Device Settings API (§8A) ---

    suspend fun getSettings(
        endpoint: PlinthEndpoint,
        pin: String?
    ): PlinthResult<PlinthDeviceSettings> = executeJson(
        httpClient = client,
        endpoint = endpoint,
        path = "/api/v1/settings",
        method = "GET",
        bodyJson = null,
        pin = pin
    ) { raw ->
        json.decodeFromString<PlinthDeviceSettingsDto>(raw).toDomain()
    }

    suspend fun patchSettings(
        endpoint: PlinthEndpoint,
        pin: String?,
        request: PlinthPatchSettingsRequest,
        usePut: Boolean = false
    ): PlinthResult<PlinthDeviceSettings> {
        validateSettingsPatch(request)?.let { return it }

        val payloadObj = json.encodeToJsonElement(request).jsonObject
        val finalJson = if (request.webServer?.includePin == true) {
            val existingWeb = payloadObj["webServer"]?.jsonObject ?: JsonObject(emptyMap())
            val patchedWeb = JsonObject(
                existingWeb + ("pin" to JsonPrimitive(request.webServer.pin.orEmpty()))
            )
            JsonObject(payloadObj + ("webServer" to patchedWeb)).toString()
        } else {
            payloadObj.toString()
        }

        val http = if (request.root?.enabled == true) managementClient else client
        return executeJson(
            httpClient = http,
            endpoint = endpoint,
            path = "/api/v1/settings",
            method = if (usePut) "PUT" else "PATCH",
            bodyJson = finalJson,
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthDeviceSettingsDto>(raw).toDomain()
        }
    }

    suspend fun probeRoot(
        endpoint: PlinthEndpoint,
        pin: String?
    ): PlinthResult<PlinthRootProbeResult> = executeJson(
        httpClient = managementClient,
        endpoint = endpoint,
        path = "/api/v1/settings/root/probe",
        method = "POST",
        bodyJson = "{}",
        pin = pin
    ) { raw ->
        json.decodeFromString<PlinthRootProbeDto>(raw).toDomain()
    }

    suspend fun testRootBacklight(
        endpoint: PlinthEndpoint,
        pin: String?
    ): PlinthResult<PlinthRootTestResult> = executeJson(
        httpClient = managementClient,
        endpoint = endpoint,
        path = "/api/v1/settings/root/test",
        method = "POST",
        bodyJson = "{}",
        pin = pin
    ) { raw ->
        json.decodeFromString<PlinthRootTestDto>(raw).toDomain()
    }

    suspend fun getAmbientLight(
        endpoint: PlinthEndpoint,
        pin: String?
    ): PlinthResult<PlinthAmbientLightReading> = executeJson(
        httpClient = client,
        endpoint = endpoint,
        path = "/api/v1/ambient/light",
        method = "GET",
        bodyJson = null,
        pin = pin
    ) { raw ->
        json.decodeFromString<PlinthAmbientLightReadingDto>(raw).toDomain()
    }

    // --- Alarm Sounds & Storage Upload API (§8B) ---

    suspend fun getSounds(
        endpoint: PlinthEndpoint,
        pin: String?
    ): PlinthResult<PlinthSoundsResponse> = executeJson(
        httpClient = client,
        endpoint = endpoint,
        path = "/api/v1/sounds",
        method = "GET",
        bodyJson = null,
        pin = pin
    ) { raw ->
        json.decodeFromString<PlinthSoundsResponseDto>(raw).toDomain()
    }

    suspend fun uploadSound(
        endpoint: PlinthEndpoint,
        pin: String?,
        filename: String,
        audioBytes: ByteArray,
        mimeType: String = "audio/mpeg"
    ): PlinthResult<PlinthSoundOption> {
        val cleanName = filename.trim()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[\\r\\n\\t]"), "_")
            .ifEmpty { "alarm.mp3" }
            .take(120)
        val ext = cleanName.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext !in VALID_SOUND_EXTENSIONS) {
            return PlinthResult.ApiError(
                httpCode = 400,
                errorCode = "upload_error",
                message = "Unsupported audio extension '.$ext'"
            )
        }
        if (audioBytes.isEmpty()) {
            return PlinthResult.ApiError(
                httpCode = 400,
                errorCode = "upload_error",
                message = "Selected audio file is empty"
            )
        }
        if (audioBytes.size > MAX_SOUND_UPLOAD_BYTES) {
            return PlinthResult.ApiError(
                httpCode = 413,
                errorCode = "payload_too_large",
                message = "Audio file exceeds 15 MB Plinth upload limit"
            )
        }

        val encodedFilename = urlEncode(cleanName)
        val safeHeaderName = cleanName.map { ch ->
            if (ch.code in 0x20..0x7E) ch else '_'
        }.joinToString("")
        val mediaType = (mimeType.takeIf { it.startsWith("audio/", ignoreCase = true) }
            ?: "application/octet-stream").toMediaType()

        return executeRequest(
            httpClient = uploadClient,
            endpoint = endpoint,
            path = "/api/v1/sounds?filename=$encodedFilename",
            method = "POST",
            requestBody = audioBytes.toRequestBody(mediaType),
            pin = pin,
            extraHeaders = mapOf("X-Filename" to safeHeaderName)
        ) { raw ->
            json.decodeFromString<PlinthSoundOptionDto>(raw).toDomain()
        }
    }

    suspend fun deleteSound(
        endpoint: PlinthEndpoint,
        pin: String?,
        uriOrFilename: String,
        isUri: Boolean = true
    ): PlinthResult<String> {
        val trimmed = uriOrFilename.trim()
        if (trimmed.isEmpty()) {
            return PlinthResult.ApiError(400, "delete_error", "Target sound URI or filename required")
        }
        val paramName = if (isUri) "uri" else "filename"
        val encoded = urlEncode(trimmed)
        return executeJson(
            httpClient = client,
            endpoint = endpoint,
            path = "/api/v1/sounds?$paramName=$encoded",
            method = "DELETE",
            bodyJson = null,
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthSoundDeleteResponseDto>(raw).deletedFilename
        }
    }

    // --- Google Calendar Sync & Remote OAuth API (§8C) ---

    suspend fun getCalendarStatus(
        endpoint: PlinthEndpoint,
        pin: String?
    ): PlinthResult<PlinthCalendarStatus> = executeJson(
        httpClient = client,
        endpoint = endpoint,
        path = "/api/v1/calendar/status",
        method = "GET",
        bodyJson = null,
        pin = pin
    ) { raw ->
        json.decodeFromString<PlinthCalendarStatusDto>(raw).toDomain()
    }

    suspend fun saveCalendarOAuth(
        endpoint: PlinthEndpoint,
        pin: String?,
        request: PlinthCalendarOAuthRequest
    ): PlinthResult<PlinthCalendarStatus> {
        val hasJson = !request.credentialsJson.isNullOrBlank()
        val hasPair = !request.clientId.isNullOrBlank() && !request.clientSecret.isNullOrBlank()
        if (!hasJson && !hasPair) {
            return PlinthResult.ApiError(
                httpCode = 400,
                errorCode = "validation_error",
                message = "Provide credentialsJson or both clientId and clientSecret"
            )
        }
        val payload = json.encodeToString(request)
        return executeJson(
            httpClient = client,
            endpoint = endpoint,
            path = "/api/v1/calendar/oauth",
            method = "POST",
            bodyJson = payload,
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthCalendarStatusDto>(raw).toDomain()
        }
    }

    suspend fun startCalendarAuth(
        endpoint: PlinthEndpoint,
        pin: String?
    ): PlinthResult<PlinthCalendarAuthStart> = executeJson(
        httpClient = client,
        endpoint = endpoint,
        path = "/api/v1/calendar/auth/start",
        method = "POST",
        bodyJson = "{}",
        pin = pin
    ) { raw ->
        json.decodeFromString<PlinthCalendarAuthStartDto>(raw).toDomain()
    }

    suspend fun completeCalendarAuth(
        endpoint: PlinthEndpoint,
        pin: String?,
        sessionId: String,
        redirectInput: String,
        autoSync: Boolean = true
    ): PlinthResult<PlinthCalendarAuthCompleteResponse> {
        if (sessionId.isBlank() || redirectInput.isBlank()) {
            return PlinthResult.ApiError(
                httpCode = 400,
                errorCode = "validation_error",
                message = "'sessionId' and 'redirectInput' are required"
            )
        }
        val payload = json.encodeToString(
            PlinthCalendarAuthCompleteRequest(
                sessionId = sessionId.trim(),
                redirectInput = redirectInput.trim(),
                autoSync = autoSync
            )
        )
        return executeJson(
            httpClient = longPollClient,
            endpoint = endpoint,
            path = "/api/v1/calendar/auth/complete",
            method = "POST",
            bodyJson = payload,
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthCalendarAuthCompleteResponseDto>(raw).toDomain()
        }
    }

    suspend fun disconnectCalendar(
        endpoint: PlinthEndpoint,
        pin: String?
    ): PlinthResult<PlinthCalendarStatus> = executeJson(
        httpClient = client,
        endpoint = endpoint,
        path = "/api/v1/calendar/auth/disconnect",
        method = "POST",
        bodyJson = "{}",
        pin = pin
    ) { raw ->
        json.decodeFromString<PlinthCalendarStatusDto>(raw).toDomain()
    }

    suspend fun syncCalendarNow(
        endpoint: PlinthEndpoint,
        pin: String?
    ): PlinthResult<PlinthCalendarSyncResponse> = executeJson(
        httpClient = longPollClient,
        endpoint = endpoint,
        path = "/api/v1/calendar/sync",
        method = "POST",
        bodyJson = "{}",
        pin = pin
    ) { raw ->
        json.decodeFromString<PlinthCalendarSyncResponseDto>(raw).toDomain()
    }

    suspend fun updateVisibleCalendars(
        endpoint: PlinthEndpoint,
        pin: String?,
        request: PlinthCalendarVisibleRequest
    ): PlinthResult<PlinthCalendarStatus> {
        if (request.visibleCalendarIds == null && request.hiddenCalendarIds == null) {
            return PlinthResult.ApiError(
                httpCode = 400,
                errorCode = "validation_error",
                message = "Provide visibleCalendarIds or hiddenCalendarIds"
            )
        }
        val payload = json.encodeToString(request)
        return executeJson(
            httpClient = longPollClient,
            endpoint = endpoint,
            path = "/api/v1/calendar/visible",
            method = "PUT",
            bodyJson = payload,
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthCalendarStatusDto>(raw).toDomain()
        }
    }

    // --- Portable Config Backup & Restore (.plconf) (§8D) ---

    suspend fun exportConfigRaw(
        endpoint: PlinthEndpoint,
        pin: String?,
        includeSettings: Boolean = true,
        includeAlarms: Boolean = true,
        includeCalendarSession: Boolean = true,
        download: Boolean = true
    ): PlinthResult<String> {
        val query = buildString {
            append("?includeSettings=").append(if (includeSettings) "1" else "0")
            append("&includeAlarms=").append(if (includeAlarms) "1" else "0")
            append("&includeCalendarSession=").append(if (includeCalendarSession) "1" else "0")
            append("&download=").append(if (download) "1" else "0")
        }
        return executeRequest(
            httpClient = managementClient,
            endpoint = endpoint,
            path = "/api/v1/config$query",
            method = "GET",
            requestBody = null,
            pin = pin,
            extraHeaders = emptyMap()
        ) { raw -> raw }
    }

    suspend fun importConfig(
        endpoint: PlinthEndpoint,
        pin: String?,
        rawJson: String,
        mode: String = "replace",
        syncCalendar: Boolean = true
    ): PlinthResult<PlinthConfigImportResult> {
        val normalizedMode = mode.trim().lowercase(Locale.US)
        if (normalizedMode !in VALID_CONFIG_MODES) {
            return PlinthResult.ApiError(400, "validation_error", "'mode' must be 'replace' or 'merge'")
        }
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty() || !trimmed.startsWith("{")) {
            return PlinthResult.ApiError(400, "validation_error", "Selected file is not a valid .plconf JSON object")
        }
        val bytes = trimmed.toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_CONFIG_BYTES) {
            return PlinthResult.ApiError(413, "payload_too_large", ".plconf payload exceeds 4 MB limit")
        }
        val query = "?mode=$normalizedMode&syncCalendar=${if (syncCalendar) "1" else "0"}"
        return executeRequest(
            httpClient = managementClient,
            endpoint = endpoint,
            path = "/api/v1/config$query",
            method = "POST",
            requestBody = bytes.toRequestBody(JSON_MEDIA_TYPE),
            pin = pin,
            extraHeaders = emptyMap()
        ) { raw ->
            json.decodeFromString<PlinthConfigImportResultDto>(raw).toDomain()
        }
    }

    // --- Countdown Timer, Pomodoro & Display Page API (§9) ---

    suspend fun getTimer(
        endpoint: PlinthEndpoint,
        pin: String?
    ): PlinthResult<PlinthTimerSnapshot> = executeJson(
        httpClient = client,
        endpoint = endpoint,
        path = "/api/v1/timer",
        method = "GET",
        bodyJson = null,
        pin = pin
    ) { raw ->
        json.decodeFromString<PlinthTimerSnapshotDto>(raw)
            .toDomain(syncedAtElapsedRealtimeMillis = elapsedRealtimeProvider())
    }

    suspend fun startStandardTimer(
        endpoint: PlinthEndpoint,
        pin: String?,
        request: PlinthStartStandardTimerRequest
    ): PlinthResult<PlinthTimerSnapshot> {
        val totalSeconds = request.hours * 3600L + request.minutes * 60L + request.seconds
        if (request.hours < 0 || request.minutes < 0 || request.seconds < 0 ||
            request.hours > 99 || request.minutes > 5999 || request.seconds > 5999 ||
            totalSeconds !in 1L..(99L * 3600L + 59L * 60L + 59L)
        ) {
            return PlinthResult.ApiError(
                400,
                "validation_error",
                "Timer duration must be between 1 second and 99:59:59"
            )
        }
        val cleaned = request.copy(label = request.label.trim().take(MAX_LABEL_LENGTH))
        return executeJson(
            httpClient = client,
            endpoint = endpoint,
            path = "/api/v1/timer/standard/start",
            method = "POST",
            bodyJson = json.encodeToString(cleaned),
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthTimerSnapshotDto>(raw)
                .toDomain(syncedAtElapsedRealtimeMillis = elapsedRealtimeProvider())
        }
    }

    suspend fun planPomodoro(
        endpoint: PlinthEndpoint,
        pin: String?,
        totalMinutes: Int
    ): PlinthResult<PlinthPomodoroPlan> {
        if (totalMinutes !in MIN_POMODORO_MINUTES..MAX_POMODORO_MINUTES) {
            return PlinthResult.ApiError(
                400,
                "validation_error",
                "'totalMinutes' must be $MIN_POMODORO_MINUTES..$MAX_POMODORO_MINUTES"
            )
        }
        return executeJson(
            httpClient = client,
            endpoint = endpoint,
            path = "/api/v1/timer/pomodoro/plan",
            method = "POST",
            bodyJson = json.encodeToString(PlinthPlanPomodoroRequest(totalMinutes)),
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthPomodoroPlanDto>(raw).toDomain()
        }
    }

    suspend fun startPomodoro(
        endpoint: PlinthEndpoint,
        pin: String?,
        segments: List<PlinthPomodoroSegment>? = null,
        totalMinutes: Int? = null,
        label: String = "",
        autoSwitchPage: Boolean? = null
    ): PlinthResult<PlinthTimerSnapshot> {
        if (segments != null) {
            validatePomodoroSegments(segments)?.let { return it }
        }
        if (totalMinutes != null && totalMinutes !in MIN_POMODORO_MINUTES..MAX_POMODORO_MINUTES) {
            return PlinthResult.ApiError(
                400,
                "validation_error",
                "'totalMinutes' must be $MIN_POMODORO_MINUTES..$MAX_POMODORO_MINUTES"
            )
        }
        val body = PlinthStartPomodoroRequest(
            segments = segments?.map(PlinthPomodoroSegmentDto::fromDomain),
            totalMinutes = totalMinutes,
            label = label.trim().take(MAX_LABEL_LENGTH),
            autoSwitchPage = autoSwitchPage
        )
        return executeJson(
            httpClient = client,
            endpoint = endpoint,
            path = "/api/v1/timer/pomodoro/start",
            method = "POST",
            bodyJson = json.encodeToString(body),
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthTimerSnapshotDto>(raw)
                .toDomain(syncedAtElapsedRealtimeMillis = elapsedRealtimeProvider())
        }
    }

    suspend fun savePomodoroTree(
        endpoint: PlinthEndpoint,
        pin: String?,
        segments: List<PlinthPomodoroSegment>
    ): PlinthResult<PlinthTimerSnapshot> {
        validatePomodoroSegments(segments)?.let { return it }
        val body = PlinthSavePomodoroTreeRequest(
            segments = segments.map(PlinthPomodoroSegmentDto::fromDomain)
        )
        return executeJson(
            httpClient = client,
            endpoint = endpoint,
            path = "/api/v1/timer/pomodoro/tree",
            method = "PUT",
            bodyJson = json.encodeToString(body),
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthTimerSnapshotDto>(raw)
                .toDomain(syncedAtElapsedRealtimeMillis = elapsedRealtimeProvider())
        }
    }

    suspend fun pauseTimer(endpoint: PlinthEndpoint, pin: String?): PlinthResult<PlinthTimerSnapshot> =
        postTimerAction(endpoint, pin, "/api/v1/timer/pause")

    suspend fun resumeTimer(endpoint: PlinthEndpoint, pin: String?): PlinthResult<PlinthTimerSnapshot> =
        postTimerAction(endpoint, pin, "/api/v1/timer/resume")

    suspend fun skipTimer(endpoint: PlinthEndpoint, pin: String?): PlinthResult<PlinthTimerSnapshot> =
        postTimerAction(endpoint, pin, "/api/v1/timer/skip")

    suspend fun resetTimer(endpoint: PlinthEndpoint, pin: String?): PlinthResult<PlinthTimerSnapshot> =
        postTimerAction(endpoint, pin, "/api/v1/timer/reset")

    private suspend fun postTimerAction(
        endpoint: PlinthEndpoint,
        pin: String?,
        path: String
    ): PlinthResult<PlinthTimerSnapshot> = executeJson(
        httpClient = client,
        endpoint = endpoint,
        path = path,
        method = "POST",
        bodyJson = "{}",
        pin = pin
    ) { raw ->
        json.decodeFromString<PlinthTimerSnapshotDto>(raw)
            .toDomain(syncedAtElapsedRealtimeMillis = elapsedRealtimeProvider())
    }

    suspend fun getTimerSettings(
        endpoint: PlinthEndpoint,
        pin: String?
    ): PlinthResult<PlinthTimerSettings> = executeJson(
        httpClient = client,
        endpoint = endpoint,
        path = "/api/v1/timer/settings",
        method = "GET",
        bodyJson = null,
        pin = pin
    ) { raw ->
        json.decodeFromString<PlinthTimerSettingsDto>(raw).toDomain()
    }

    suspend fun patchTimerSettings(
        endpoint: PlinthEndpoint,
        pin: String?,
        request: PlinthPatchTimerSettingsRequest
    ): PlinthResult<PlinthTimerSettings> {
        if (request.timerVolumePercent != null && request.timerVolumePercent !in 5..100) {
            return PlinthResult.ApiError(400, "validation_error", "'timerVolumePercent' must be 5..100")
        }
        if (request.pomodoroVolumePercent != null && request.pomodoroVolumePercent !in 5..100) {
            return PlinthResult.ApiError(400, "validation_error", "'pomodoroVolumePercent' must be 5..100")
        }
        listOf(
            "timerSoundUri" to request.timerSoundUri,
            "pomodoroTransitionSoundUri" to request.pomodoroTransitionSoundUri,
            "pomodoroCompleteSoundUri" to request.pomodoroCompleteSoundUri
        ).forEach { (key, value) ->
            if (value != null && !isValidTimerSoundUri(value)) {
                return PlinthResult.ApiError(
                    400,
                    "validation_error",
                    "'$key' must be empty, builtin:*, content://, file://, or file path"
                )
            }
        }
        return executeJson(
            httpClient = client,
            endpoint = endpoint,
            path = "/api/v1/timer/settings",
            method = "PATCH",
            bodyJson = json.encodeToString(request),
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthTimerSettingsDto>(raw).toDomain()
        }
    }

    suspend fun getTimerSessions(
        endpoint: PlinthEndpoint,
        pin: String?
    ): PlinthResult<PlinthTimerSessionsResponse> = executeJson(
        httpClient = client,
        endpoint = endpoint,
        path = "/api/v1/timer/sessions",
        method = "GET",
        bodyJson = null,
        pin = pin
    ) { raw ->
        json.decodeFromString<PlinthTimerSessionsResponseDto>(raw).toDomain()
    }

    suspend fun exportTimerSessionsRaw(
        endpoint: PlinthEndpoint,
        pin: String?
    ): PlinthResult<String> = executeRequest(
        httpClient = managementClient,
        endpoint = endpoint,
        path = "/api/v1/timer/sessions/export",
        method = "GET",
        requestBody = null,
        pin = pin,
        extraHeaders = emptyMap()
    ) { raw -> raw }

    suspend fun clearTimerSessions(
        endpoint: PlinthEndpoint,
        pin: String?
    ): PlinthResult<Unit> = executeJson(
        httpClient = client,
        endpoint = endpoint,
        path = "/api/v1/timer/sessions",
        method = "DELETE",
        bodyJson = null,
        pin = pin
    ) { Unit }

    suspend fun getDisplayPage(
        endpoint: PlinthEndpoint,
        pin: String?
    ): PlinthResult<String> = executeJson(
        httpClient = client,
        endpoint = endpoint,
        path = "/api/v1/ui/page",
        method = "GET",
        bodyJson = null,
        pin = pin
    ) { raw ->
        json.decodeFromString<PlinthTimerPageDto>(raw).page
    }

    suspend fun setDisplayPage(
        endpoint: PlinthEndpoint,
        pin: String?,
        page: String,
        wake: Boolean = true
    ): PlinthResult<String> {
        val normalized = page.trim().lowercase(Locale.US)
        if (normalized !in VALID_PAGES) {
            return PlinthResult.ApiError(400, "validation_error", "'page' must be timer, clock, calendar, or media")
        }
        return executeJson(
            httpClient = client,
            endpoint = endpoint,
            path = "/api/v1/ui/page",
            method = "POST",
            bodyJson = json.encodeToString(PlinthSetPageRequest(page = normalized, wake = wake)),
            pin = pin
        ) { raw ->
            json.decodeFromString<PlinthTimerPageDto>(raw).page
        }
    }

    private fun validatePomodoroSegments(segments: List<PlinthPomodoroSegment>): PlinthResult.ApiError? {
        if (segments.isEmpty()) {
            return PlinthResult.ApiError(400, "validation_error", "'segments' must contain at least 1 entry")
        }
        if (segments.size > 48) {
            return PlinthResult.ApiError(400, "validation_error", "'segments' cannot exceed 48 entries")
        }
        for (seg in segments) {
            val phase = seg.phase.trim().lowercase(Locale.US)
            if (phase != "focus" && phase != "break") {
                return PlinthResult.ApiError(400, "validation_error", "Segment phase must be 'focus' or 'break'")
            }
            if (seg.durationMinutes !in 1..240) {
                return PlinthResult.ApiError(400, "validation_error", "Segment 'durationMinutes' must be 1..240")
            }
        }
        return null
    }

    private fun isValidTimerSoundUri(value: String): Boolean {
        val raw = value.trim()
        return raw.isEmpty() ||
            raw.startsWith("builtin:") ||
            raw.startsWith("content://") ||
            raw.startsWith("file://") ||
            raw.startsWith("/")
    }

    // --- Validation & Request Execution Helpers ---

    private fun validateAlarmFields(
        hour: Int?,
        minute: Int?,
        days: List<String>?,
        daysMask: Int?,
        snoozeMinutes: Int?,
        ringtoneUri: String?,
        skippedDates: List<String>?
    ): PlinthResult.ApiError? {
        if (hour != null && hour !in 0..23) {
            return PlinthResult.ApiError(400, "validation_error", "'hour' must be 0..23")
        }
        if (minute != null && minute !in 0..59) {
            return PlinthResult.ApiError(400, "validation_error", "'minute' must be 0..59")
        }
        if (snoozeMinutes != null && snoozeMinutes !in 1..60) {
            return PlinthResult.ApiError(400, "validation_error", "'snoozeMinutes' must be 1..60")
        }
        if (daysMask != null && daysMask !in DaysMask.ONCE..DaysMask.EVERY_DAY) {
            return PlinthResult.ApiError(400, "validation_error", "'daysMask' must be 0..127")
        }
        if (days != null) {
            try {
                DaysMask.fromDaysList(days)
            } catch (e: IllegalArgumentException) {
                return PlinthResult.ApiError(400, "validation_error", e.message ?: "Invalid day code")
            }
        }
        if (!ringtoneUri.isNullOrEmpty()) {
            val raw = ringtoneUri.trim()
            val allowed = raw.startsWith("content://") || raw.startsWith("file://") || raw.startsWith("/")
            if (!allowed || raw.length > 1024) {
                return PlinthResult.ApiError(
                    400,
                    "validation_error",
                    "'ringtoneUri' must be null, empty (silent), content://, file://, or file path"
                )
            }
        }
        if (skippedDates != null) {
            val cleaned = skippedDates.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            if (cleaned.size > MAX_SKIPPED_DATES) {
                return PlinthResult.ApiError(
                    400,
                    "validation_error",
                    "'skippedDates' cannot exceed $MAX_SKIPPED_DATES entries"
                )
            }
            for (rawDate in cleaned) {
                val validIso = ISO_DATE_REGEX.matches(rawDate) &&
                    runCatching { LocalDate.parse(rawDate) }.isSuccess
                if (!validIso) {
                    return PlinthResult.ApiError(
                        400,
                        "validation_error",
                        "Invalid skipped date '$rawDate'; expected YYYY-MM-DD"
                    )
                }
            }
        }
        return null
    }

    private fun validateMediaFields(
        durationMillis: Long?,
        positionMillis: Long?,
        playbackSpeed: Float?,
        artworkBase64: String?
    ): PlinthResult.ApiError? {
        if (durationMillis != null && durationMillis < 0L) {
            return PlinthResult.ApiError(400, "validation_error", "'durationMillis' must be >= 0")
        }
        if (positionMillis != null && positionMillis < 0L) {
            return PlinthResult.ApiError(400, "validation_error", "'positionMillis' must be >= 0")
        }
        if (playbackSpeed != null && playbackSpeed <= 0f) {
            return PlinthResult.ApiError(400, "validation_error", "'playbackSpeed' must be > 0")
        }
        if (!artworkBase64.isNullOrEmpty()) {
            val rawBase64 = artworkBase64.substringAfter("base64,", missingDelimiterValue = artworkBase64)
            val estimatedBytes = (rawBase64.length * 3L) / 4L
            if (estimatedBytes > MAX_ARTWORK_BYTES) {
                return PlinthResult.ApiError(400, "validation_error", "Artwork exceeds 384 KB Plinth limit")
            }
        }
        return null
    }

    private fun validateSettingsPatch(req: PlinthPatchSettingsRequest): PlinthResult.ApiError? {
        req.clock?.let { clock ->
            if (clock.accentColor != null && clock.accentColor.lowercase(Locale.US) !in VALID_ACCENTS) {
                return PlinthResult.ApiError(400, "validation_error", "'clock.accentColor' must be teal, amber, blue_grey, or red")
            }
            if (clock.clockFont != null && clock.clockFont.trim().lowercase(Locale.US) !in VALID_CLOCK_FONTS) {
                return PlinthResult.ApiError(
                    400,
                    "validation_error",
                    "'clock.clockFont' must be default, google_sans_flex, montserrat, barlow_condensed, roboto_mono, rubik, roboto_slab, space_grotesk, or inter"
                )
            }
            if (clock.fontAxes != null) {
                for ((rawFontKey, axisMap) in clock.fontAxes) {
                    val fontKey = rawFontKey.trim().lowercase(Locale.US)
                    val specs = ClockVariableFontSpec.axesFor(fontKey)
                    if (specs.isEmpty()) {
                        return PlinthResult.ApiError(
                            400,
                            "validation_error",
                            "'clock.fontAxes.$fontKey' does not support variable axes (supported: default, google_sans_flex, inter, montserrat)"
                        )
                    }
                    val specMap = specs.associateBy { it.tag }
                    for ((tag, value) in axisMap) {
                        val spec = specMap[tag]
                            ?: return PlinthResult.ApiError(
                                400,
                                "validation_error",
                                "Unsupported axis '$tag' for font '$fontKey'"
                            )
                        if (!value.isFinite()) {
                            return PlinthResult.ApiError(
                                400,
                                "validation_error",
                                "'clock.fontAxes.$fontKey.$tag' must be a finite number"
                            )
                        }
                        if (value < spec.min - 0.001f || value > spec.max + 0.001f) {
                            return PlinthResult.ApiError(
                                400,
                                "validation_error",
                                "'clock.fontAxes.$fontKey.$tag' must be ${spec.formatNumeric(spec.min)}..${spec.formatNumeric(spec.max)}"
                            )
                        }
                    }
                }
            }
            if (clock.deskBrightness != null && clock.deskBrightness !in 1..100) {
                return PlinthResult.ApiError(400, "validation_error", "'clock.deskBrightness' must be 1..100")
            }
            if (clock.cornerRadiusDp != null && clock.cornerRadiusDp !in 2..12) {
                return PlinthResult.ApiError(400, "validation_error", "'clock.cornerRadiusDp' must be 2..12")
            }
        }
        req.calendar?.let { cal ->
            if (cal.lookahead != null && cal.lookahead !in VALID_LOOKAHEADS) {
                return PlinthResult.ApiError(400, "validation_error", "'calendar.lookahead' must be 7, 14, 30, 60, or month_end")
            }
            if (cal.syncIntervalMinutes != null && cal.syncIntervalMinutes !in VALID_SYNC_INTERVALS) {
                return PlinthResult.ApiError(400, "validation_error", "'calendar.syncIntervalMinutes' must be 0, 30, 60, or 180")
            }
            if (cal.idleTimeoutSeconds != null && cal.idleTimeoutSeconds !in 5..120) {
                return PlinthResult.ApiError(400, "validation_error", "'calendar.idleTimeoutSeconds' must be 5..120")
            }
        }
        req.ambient?.let { amb ->
            if (amb.startMinutes != null && amb.startMinutes !in 0..1439) {
                return PlinthResult.ApiError(400, "validation_error", "'ambient.startMinutes' must be 0..1439")
            }
            if (amb.endMinutes != null && amb.endMinutes !in 0..1439) {
                return PlinthResult.ApiError(400, "validation_error", "'ambient.endMinutes' must be 0..1439")
            }
            if (amb.daysMask != null && amb.daysMask !in DaysMask.ONCE..DaysMask.EVERY_DAY) {
                return PlinthResult.ApiError(400, "validation_error", "'ambient.daysMask' must be 0..127")
            }
            if (amb.wakeSeconds != null && amb.wakeSeconds !in 3..30) {
                return PlinthResult.ApiError(400, "validation_error", "'ambient.wakeSeconds' must be 3..30")
            }
            if (amb.wakeBrightness != null && amb.wakeBrightness !in 1..50) {
                return PlinthResult.ApiError(400, "validation_error", "'ambient.wakeBrightness' must be 1..50")
            }
            if (amb.nonRootBehavior != null && amb.nonRootBehavior !in VALID_NON_ROOT) {
                return PlinthResult.ApiError(400, "validation_error", "'ambient.nonRootBehavior' must be black_screen or display_sleep")
            }
        }
        req.lightBlackout?.let { lb ->
            if (lb.turnOffLux != null && lb.turnOffLux !in 0..2000) {
                return PlinthResult.ApiError(400, "validation_error", "'lightBlackout.turnOffLux' must be 0..2000")
            }
            if (lb.turnOnLux != null && lb.turnOnLux !in 0..5000) {
                return PlinthResult.ApiError(400, "validation_error", "'lightBlackout.turnOnLux' must be 0..5000")
            }
            if (lb.turnOffLux != null && lb.turnOnLux != null && lb.turnOnLux < lb.turnOffLux) {
                return PlinthResult.ApiError(400, "validation_error", "'lightBlackout.turnOnLux' must be >= 'turnOffLux'")
            }
            if (lb.debounceSeconds != null && lb.debounceSeconds !in 1..30) {
                return PlinthResult.ApiError(400, "validation_error", "'lightBlackout.debounceSeconds' must be 1..30")
            }
        }
        req.alarms?.let { alarms ->
            if (alarms.defaultSnoozeMinutes != null && alarms.defaultSnoozeMinutes !in VALID_SNOOZE_MINUTES) {
                return PlinthResult.ApiError(400, "validation_error", "'alarms.defaultSnoozeMinutes' must be 5, 9, 10, 15, 20, or 30")
            }
            if (alarms.autoDismissMinutes != null && alarms.autoDismissMinutes !in VALID_AUTO_DISMISS_MINUTES) {
                return PlinthResult.ApiError(400, "validation_error", "'alarms.autoDismissMinutes' must be 0, 1, 2, 5, 10, 15, or 30")
            }
        }
        req.webServer?.let { web ->
            if (web.preferredPort != null && web.preferredPort != 0 && web.preferredPort !in 1024..65535) {
                return PlinthResult.ApiError(400, "validation_error", "'webServer.preferredPort' must be 0 or 1024..65535")
            }
        }
        return null
    }

    private fun encodeWithExplicitNull(
        baseObj: JsonObject,
        includeField: Boolean,
        fieldName: String,
        fieldValue: String?
    ): String {
        if (!includeField) return baseObj.toString()
        val element = fieldValue?.let(::JsonPrimitive) ?: JsonNull
        return JsonObject(baseObj + (fieldName to element)).toString()
    }

    private suspend fun <T> executeJson(
        httpClient: OkHttpClient,
        endpoint: PlinthEndpoint,
        path: String,
        method: String,
        bodyJson: String?,
        pin: String?,
        parser: (String) -> T
    ): PlinthResult<T> {
        val requestBody: RequestBody? = if (bodyJson != null) {
            val bytes = bodyJson.toByteArray(Charsets.UTF_8)
            if (bytes.size > MAX_BODY_BYTES) {
                return PlinthResult.ApiError(
                    400,
                    "validation_error",
                    "Request payload exceeds 512 KB Plinth limit"
                )
            }
            bytes.toRequestBody(JSON_MEDIA_TYPE)
        } else {
            null
        }
        return executeRequest(
            httpClient = httpClient,
            endpoint = endpoint,
            path = path,
            method = method,
            requestBody = requestBody,
            pin = pin,
            extraHeaders = emptyMap(),
            parser = parser
        )
    }

    private suspend fun <T> executeRequest(
        httpClient: OkHttpClient,
        endpoint: PlinthEndpoint,
        path: String,
        method: String,
        requestBody: RequestBody?,
        pin: String?,
        extraHeaders: Map<String, String>,
        parser: (String) -> T
    ): PlinthResult<T> = withContext(Dispatchers.IO) {
        val url = "${endpoint.baseUrl}$path"
        val requestBuilder = Request.Builder()
            .url(url)
            .header("Connection", "close")
            .header("Accept", "application/json")
            .method(method, requestBody)

        if (!pin.isNullOrBlank()) {
            requestBuilder.header("X-Plinth-Pin", pin.trim())
        }
        extraHeaders.forEach { (k, v) -> requestBuilder.header(k, v) }

        try {
            httpClient.newCall(requestBuilder.build()).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    return@withContext try {
                        PlinthResult.Success(parser(rawBody))
                    } catch (e: Exception) {
                        PlinthResult.ApiError(
                            httpCode = response.code,
                            errorCode = "invalid_response",
                            message = "Unexpected response format from Plinth: ${e.message}"
                        )
                    }
                }

                val parsedError = runCatching {
                    json.decodeFromString<PlinthErrorDto>(rawBody)
                }.getOrNull()

                if (response.code == 401 || parsedError?.error == "pin_required") {
                    return@withContext PlinthResult.AuthRequired(
                        parsedError?.message ?: "Valid X-Plinth-Pin header required"
                    )
                }

                PlinthResult.ApiError(
                    httpCode = response.code,
                    errorCode = parsedError?.error ?: "http_${response.code}",
                    message = parsedError?.message ?: "Plinth returned HTTP ${response.code}"
                )
            }
        } catch (e: IOException) {
            PlinthResult.NetworkError(
                message = e.message ?: "Unable to reach Plinth at ${endpoint.key}",
                cause = e
            )
        }
    }

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    companion object {
        private const val MAX_BODY_BYTES = 512 * 1024
        private const val MAX_CONFIG_BYTES = 4 * 1024 * 1024
        private const val MAX_ARTWORK_BYTES = 384 * 1024
        private const val MAX_SOUND_UPLOAD_BYTES = 15 * 1024 * 1024
        private const val MAX_LABEL_LENGTH = 80
        private const val MAX_SKIPPED_DATES = 365
        private val ISO_DATE_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")
        private const val MIN_POMODORO_MINUTES = 1
        private const val MAX_POMODORO_MINUTES = 720
        private val VALID_CONFIG_MODES = setOf("replace", "merge")
        private val VALID_PAGES = setOf("timer", "clock", "calendar", "media")
        private val VALID_MEDIA_ACTIONS = setOf("play", "pause", "toggle", "previous", "next", "seek")
        private val VALID_ACCENTS = setOf("teal", "amber", "blue_grey", "red")
        private val VALID_CLOCK_FONTS = setOf(
            "default",
            "google_sans_flex",
            "montserrat",
            "barlow_condensed",
            "roboto_mono",
            "rubik",
            "roboto_slab",
            "space_grotesk",
            "inter"
        )
        private val VALID_LOOKAHEADS = setOf("7", "14", "30", "60", "month_end")
        private val VALID_SYNC_INTERVALS = setOf(0, 30, 60, 180)
        private val VALID_NON_ROOT = setOf("black_screen", "display_sleep")
        private val VALID_SNOOZE_MINUTES = setOf(5, 9, 10, 15, 20, 30)
        private val VALID_AUTO_DISMISS_MINUTES = setOf(0, 1, 2, 5, 10, 15, 30)
        private val VALID_SOUND_EXTENSIONS = setOf(
            "mp3", "ogg", "wav", "m4a", "aac", "flac", "opus", "mid", "midi", "amr", "3gp"
        )
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /**
         * Parses manual user input like `192.168.1.42:8420`, `http://192.168.1.42:8420/`,
         * or `[::1]:8420` into a validated [PlinthEndpoint] requiring an explicit port.
         */
        fun parseManualEndpoint(rawInput: String): PlinthEndpoint? {
            val cleaned = rawInput.trim()
                .removePrefix("http://")
                .removePrefix("https://")
                .substringBefore("/")
                .trim()
            if (cleaned.isEmpty()) return null

            val host: String
            val portStr: String
            if (cleaned.startsWith("[")) {
                val closeIdx = cleaned.indexOf(']')
                if (closeIdx <= 1 || closeIdx + 1 >= cleaned.length || cleaned[closeIdx + 1] != ':') {
                    return null
                }
                host = cleaned.substring(1, closeIdx).trim()
                portStr = cleaned.substring(closeIdx + 2).trim()
            } else {
                val colonIdx = cleaned.lastIndexOf(':')
                if (colonIdx <= 0 || colonIdx == cleaned.lastIndex) return null
                host = cleaned.substring(0, colonIdx).trim()
                portStr = cleaned.substring(colonIdx + 1).trim()
            }

            if (host.isEmpty() || host.any { it.isWhitespace() }) return null
            val port = portStr.toIntOrNull() ?: return null
            if (port !in 1..65535) return null
            return PlinthEndpoint(
                host = host,
                port = port,
                serviceName = null,
                isManual = true
            )
        }
    }
}
