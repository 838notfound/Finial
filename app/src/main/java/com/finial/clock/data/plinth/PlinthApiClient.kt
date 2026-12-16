package com.finial.clock.data.plinth

import com.finial.clock.domain.DaysMask
import com.finial.clock.domain.PlinthAlarm
import com.finial.clock.domain.PlinthEndpoint
import com.finial.clock.domain.PlinthMediaCommandsResponse
import com.finial.clock.domain.PlinthMediaState
import com.finial.clock.domain.PlinthStatus
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * HTTP/1.1 REST client implementing the Plinth LAN Alarm & Media Control API specification.
 * Enforces HTTP/1.1 (`Connection: close`), UTF-8 JSON, 512 KB request body cap (384 KB raw
 * artwork limit), `X-Plinth-Pin` authentication, and dedicated 35s long-poll read timeout.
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

    private val longPollClient: OkHttpClient = client.newBuilder()
        .readTimeout(35, TimeUnit.SECONDS)
        .build()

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
        val dto = json.decodeFromString<PlinthStatusDto>(raw)
        dto.toDomain(syncedAtElapsedRealtimeMillis = elapsedRealtimeProvider())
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
        val dto = json.decodeFromString<PlinthAlarmsResponseDto>(raw)
        dto.alarms.map { it.toDomain() }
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
            snoozeMinutes = request.snoozeMinutes
        )?.let { return it }

        val sanitized = request.copy(
            label = request.label?.trim()?.take(MAX_LABEL_LENGTH)
        )
        val payload = json.encodeToString(sanitized)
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
            snoozeMinutes = request.snoozeMinutes
        )?.let { return it }

        val sanitized = request.copy(
            label = request.label?.trim()?.take(MAX_LABEL_LENGTH)
        )
        val payload = json.encodeToString(sanitized)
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
        val normalizedAction = action.trim().lowercase()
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

    private fun validateAlarmFields(
        hour: Int?,
        minute: Int?,
        days: List<String>?,
        daysMask: Int?,
        snoozeMinutes: Int?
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

    private suspend fun <T> executeJson(
        httpClient: OkHttpClient,
        endpoint: PlinthEndpoint,
        path: String,
        method: String,
        bodyJson: String?,
        pin: String?,
        parser: (String) -> T
    ): PlinthResult<T> = withContext(Dispatchers.IO) {
        val url = "${endpoint.baseUrl}$path"
        val requestBody: RequestBody? = if (bodyJson != null) {
            val bytes = bodyJson.toByteArray(Charsets.UTF_8)
            if (bytes.size > MAX_BODY_BYTES) {
                return@withContext PlinthResult.ApiError(
                    400,
                    "validation_error",
                    "Request payload exceeds 512 KB Plinth limit"
                )
            }
            bytes.toRequestBody(JSON_MEDIA_TYPE)
        } else {
            null
        }

        val requestBuilder = Request.Builder()
            .url(url)
            .header("Connection", "close")
            .header("Accept", "application/json")
            .method(method, requestBody)

        if (!pin.isNullOrBlank()) {
            requestBuilder.header("X-Plinth-Pin", pin.trim())
        }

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

    companion object {
        private const val MAX_BODY_BYTES = 512 * 1024
        private const val MAX_ARTWORK_BYTES = 384 * 1024
        private const val MAX_LABEL_LENGTH = 80
        private val VALID_MEDIA_ACTIONS = setOf("play", "pause", "toggle", "previous", "next", "seek")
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
