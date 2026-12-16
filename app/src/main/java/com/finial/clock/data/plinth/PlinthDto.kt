package com.finial.clock.data.plinth

import com.finial.clock.domain.PlinthAlarm
import com.finial.clock.domain.PlinthMediaCommand
import com.finial.clock.domain.PlinthMediaCommandsResponse
import com.finial.clock.domain.PlinthMediaState
import com.finial.clock.domain.PlinthNextAlarm
import com.finial.clock.domain.PlinthStatus
import com.finial.clock.domain.PlinthStatusMedia
import kotlinx.serialization.Serializable

@Serializable
data class PlinthStatusMediaDto(
    val active: Boolean = false,
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = ""
) {
    fun toDomain(): PlinthStatusMedia = PlinthStatusMedia(
        active = active,
        isPlaying = isPlaying,
        title = title,
        artist = artist
    )
}

@Serializable
data class PlinthStatusDto(
    val app: String,
    val apiVersion: Int,
    val serverPort: Int,
    val deviceTimeMillis: Long,
    val timezone: String,
    val use24Hour: Boolean,
    val defaultSnoozeMinutes: Int,
    val defaultVolumeRamp: Boolean,
    val authRequired: Boolean = false,
    val nextAlarm: PlinthNextAlarmDto? = null,
    val media: PlinthStatusMediaDto? = null
) {
    fun toDomain(syncedAtElapsedRealtimeMillis: Long): PlinthStatus = PlinthStatus(
        app = app,
        apiVersion = apiVersion,
        serverPort = serverPort,
        deviceTimeMillis = deviceTimeMillis,
        syncedAtElapsedRealtimeMillis = syncedAtElapsedRealtimeMillis,
        timezone = timezone,
        use24Hour = use24Hour,
        defaultSnoozeMinutes = defaultSnoozeMinutes.coerceIn(1, 60),
        defaultVolumeRamp = defaultVolumeRamp,
        authRequired = authRequired,
        nextAlarm = nextAlarm?.toDomain(),
        media = media?.toDomain()
    )
}

@Serializable
data class PlinthNextAlarmDto(
    val id: Int,
    val triggerMillis: Long,
    val isSnooze: Boolean = false,
    val label: String = ""
) {
    fun toDomain(): PlinthNextAlarm = PlinthNextAlarm(
        id = id,
        triggerMillis = triggerMillis,
        isSnooze = isSnooze,
        label = label
    )
}

@Serializable
data class PlinthAlarmsResponseDto(
    val alarms: List<PlinthAlarmDto> = emptyList()
)

@Serializable
data class PlinthAlarmDto(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean,
    val daysMask: Int,
    val days: List<String> = emptyList(),
    val daysSummary: String = "",
    val label: String = "",
    val ringtoneUri: String? = null,
    val vibrate: Boolean = true,
    val snoozeMinutes: Int = 9,
    val volumeRamp: Boolean = true,
    val nextTriggerMillis: Long? = null
) {
    fun toDomain(): PlinthAlarm = PlinthAlarm(
        id = id,
        hour = hour,
        minute = minute,
        enabled = enabled,
        daysMask = daysMask,
        days = days,
        daysSummary = daysSummary,
        label = label,
        ringtoneUri = ringtoneUri,
        vibrate = vibrate,
        snoozeMinutes = snoozeMinutes.coerceIn(1, 60),
        volumeRamp = volumeRamp,
        nextTriggerMillis = nextTriggerMillis
    )
}

@Serializable
data class PlinthCreateAlarmRequest(
    val hour: Int,
    val minute: Int,
    val days: List<String>? = null,
    val daysMask: Int? = null,
    val label: String? = null,
    val enabled: Boolean? = null,
    val vibrate: Boolean? = null,
    val snoozeMinutes: Int? = null,
    val volumeRamp: Boolean? = null
)

@Serializable
data class PlinthUpdateAlarmRequest(
    val hour: Int? = null,
    val minute: Int? = null,
    val days: List<String>? = null,
    val daysMask: Int? = null,
    val label: String? = null,
    val enabled: Boolean? = null,
    val vibrate: Boolean? = null,
    val snoozeMinutes: Int? = null,
    val volumeRamp: Boolean? = null
)

@Serializable
data class PlinthToggleRequest(
    val enabled: Boolean
)

@Serializable
data class PlinthDeleteResponseDto(
    val deletedId: Int
)

@Serializable
data class PlinthMediaStateDto(
    val active: Boolean = false,
    val isPlaying: Boolean = false,
    val state: String = "stopped",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val sourceApp: String = "",
    val durationMillis: Long = 0L,
    val positionMillis: Long = 0L,
    val reportedPositionMillis: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val hasArtwork: Boolean = false,
    val artworkUrl: String? = null,
    val artworkRevision: Int = 0,
    val artworkBase64: String? = null,
    val updatedAtMillis: Long = 0L
) {
    fun toDomain(syncedAtElapsedRealtimeMillis: Long): PlinthMediaState = PlinthMediaState(
        active = active,
        isPlaying = isPlaying,
        state = state,
        title = title,
        artist = artist,
        album = album,
        sourceApp = sourceApp,
        durationMillis = durationMillis.coerceAtLeast(0L),
        positionMillis = positionMillis.coerceAtLeast(0L),
        reportedPositionMillis = reportedPositionMillis.coerceAtLeast(0L),
        playbackSpeed = if (playbackSpeed > 0f) playbackSpeed else 1.0f,
        hasArtwork = hasArtwork,
        artworkUrl = artworkUrl,
        artworkRevision = artworkRevision,
        artworkBase64 = artworkBase64,
        updatedAtMillis = updatedAtMillis,
        syncedAtElapsedRealtimeMillis = syncedAtElapsedRealtimeMillis
    )
}

@Serializable
data class PlinthPostMediaRequest(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val sourceApp: String? = null,
    val isPlaying: Boolean? = null,
    val state: String? = null,
    val active: Boolean? = null,
    val durationMillis: Long? = null,
    val positionMillis: Long? = null,
    val playbackSpeed: Float? = null,
    val artworkBase64: String? = null,
    val artworkUrl: String? = null
)

@Serializable
data class PlinthPatchMediaRequest(
    val isPlaying: Boolean? = null,
    val state: String? = null,
    val positionMillis: Long? = null,
    val durationMillis: Long? = null,
    val playbackSpeed: Float? = null,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val sourceApp: String? = null
)

@Serializable
data class PlinthMediaCommandDto(
    val seq: Long,
    val action: String,
    val positionMillis: Long? = null,
    val createdAtMillis: Long = 0L
) {
    fun toDomain(): PlinthMediaCommand = PlinthMediaCommand(
        seq = seq,
        action = action,
        positionMillis = positionMillis,
        createdAtMillis = createdAtMillis
    )
}

@Serializable
data class PlinthMediaCommandsResponseDto(
    val latestSeq: Long = 0L,
    val commands: List<PlinthMediaCommandDto> = emptyList()
) {
    fun toDomain(): PlinthMediaCommandsResponse = PlinthMediaCommandsResponse(
        latestSeq = latestSeq,
        commands = commands.map { it.toDomain() }
    )
}

@Serializable
data class PlinthPostMediaCommandRequest(
    val action: String,
    val positionMillis: Long? = null
)

@Serializable
data class PlinthPostMediaCommandResponseDto(
    val command: PlinthMediaCommandDto? = null,
    val media: PlinthMediaStateDto? = null
)

@Serializable
data class PlinthErrorDto(
    val error: String = "unknown_error",
    val message: String = "Request failed"
)
