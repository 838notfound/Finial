package com.finial.clock.domain

import androidx.compose.runtime.Immutable

@Immutable
data class PlinthAlarm(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean,
    val daysMask: Int,
    val days: List<String>,
    val daysSummary: String,
    val label: String,
    val ringtoneUri: String?,
    val vibrate: Boolean,
    val snoozeMinutes: Int,
    val volumeRamp: Boolean,
    val nextTriggerMillis: Long?
) {
    val displayLabel: String
        get() = label.trim().ifEmpty { "Alarm" }

    val ringtoneDescription: String
        get() = when {
            ringtoneUri == null -> "Default alarm sound"
            ringtoneUri.isEmpty() -> "Silent (on Plinth)"
            else -> "Custom Plinth ringtone"
        }
}

@Immutable
data class PlinthNextAlarm(
    val id: Int,
    val triggerMillis: Long,
    val isSnooze: Boolean,
    val label: String
) {
    val displayLabel: String
        get() = label.trim().ifEmpty { "Alarm" }
}

@Immutable
data class PlinthStatusMedia(
    val active: Boolean,
    val isPlaying: Boolean,
    val title: String,
    val artist: String
)

@Immutable
data class PlinthStatus(
    val app: String,
    val apiVersion: Int,
    val serverPort: Int,
    val deviceTimeMillis: Long,
    val syncedAtElapsedRealtimeMillis: Long,
    val timezone: String,
    val use24Hour: Boolean,
    val defaultSnoozeMinutes: Int,
    val defaultVolumeRamp: Boolean,
    val authRequired: Boolean,
    val nextAlarm: PlinthNextAlarm?,
    val media: PlinthStatusMedia? = null
) {
    /**
     * Computes live Plinth clock milliseconds using monotonic elapsed time since status fetch
     * so countdowns stay synchronized without jumping when device clocks differ slightly.
     */
    fun estimatedServerNowMillis(currentElapsedRealtimeMillis: Long): Long {
        val delta = (currentElapsedRealtimeMillis - syncedAtElapsedRealtimeMillis).coerceAtLeast(0L)
        return deviceTimeMillis + delta
    }
}

@Immutable
data class PlinthMediaState(
    val active: Boolean,
    val isPlaying: Boolean,
    val state: String,
    val title: String,
    val artist: String,
    val album: String,
    val sourceApp: String,
    val durationMillis: Long,
    val positionMillis: Long,
    val reportedPositionMillis: Long,
    val playbackSpeed: Float,
    val hasArtwork: Boolean,
    val artworkUrl: String?,
    val artworkRevision: Int,
    val artworkBase64: String? = null,
    val updatedAtMillis: Long = 0L,
    val syncedAtElapsedRealtimeMillis: Long = 0L
) {
    /**
     * Advances position locally using monotonic elapsed time while playing, clamped to duration
     * if durationMillis > 0, matching Plinth's own client/server time progression contract.
     */
    fun estimatedPositionMillis(currentElapsedRealtimeMillis: Long): Long {
        if (!active) return 0L
        if (!isPlaying) return positionMillis.coerceAtLeast(0L)
        val elapsedDelta = (currentElapsedRealtimeMillis - syncedAtElapsedRealtimeMillis).coerceAtLeast(0L)
        val rawPos = positionMillis + (elapsedDelta * playbackSpeed.coerceAtLeast(0.1f)).toLong()
        return if (durationMillis > 0L) rawPos.coerceIn(0L, durationMillis) else rawPos.coerceAtLeast(0L)
    }
}

@Immutable
data class PlinthMediaCommand(
    val seq: Long,
    val action: String,
    val positionMillis: Long?,
    val createdAtMillis: Long
)

@Immutable
data class PlinthMediaCommandsResponse(
    val latestSeq: Long,
    val commands: List<PlinthMediaCommand>
)

@Immutable
data class PlinthEndpoint(
    val host: String,
    val port: Int,
    val serviceName: String? = null,
    val isManual: Boolean = false
) {
    val baseUrl: String get() = "http://$host:$port"
    val key: String get() = "$host:$port"
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Immutable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = true,
    val plinthPollingSeconds: Int = 15,
    val autoConnectOnBootAndWifi: Boolean = true,
    val mediaBridgeEnabled: Boolean = true
)
