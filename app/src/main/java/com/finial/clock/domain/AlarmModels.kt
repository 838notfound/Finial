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
    val ringtoneTitle: String? = null,
    val vibrate: Boolean,
    val snoozeMinutes: Int,
    val volumeRamp: Boolean,
    val skippedDates: List<String> = emptyList(),
    val skippedSummary: String = "",
    val nextTriggerMillis: Long?
) {
    val displayLabel: String
        get() = label.trim().ifEmpty { "Alarm" }

    val ringtoneDescription: String
        get() {
            val resolved = ringtoneTitle?.trim()
            if (!resolved.isNullOrEmpty()) return resolved
            return when {
                ringtoneUri == null -> "Default alarm sound"
                ringtoneUri.isEmpty() -> "Silent (on Plinth)"
                else -> "Custom Plinth ringtone"
            }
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
    val appVersion: String = "",
    val apiVersion: Int,
    val serverPort: Int,
    val deviceTimeMillis: Long,
    val syncedAtElapsedRealtimeMillis: Long,
    val timezone: String,
    val use24Hour: Boolean,
    val accentColor: String = "teal",
    val defaultSnoozeMinutes: Int,
    val defaultVolumeRamp: Boolean,
    val authRequired: Boolean,
    val allFilesGranted: Boolean = false,
    val soundsFolder: String = "",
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

// --- Device Settings (§8A) ---

@Immutable
data class PlinthClockSettings(
    val use24Hour: Boolean = false,
    val showSeconds: Boolean = false,
    val accentColor: String = "teal",
    val clockFont: String = "default",
    val applyFontToDate: Boolean = false,
    val fontAxes: Map<String, Map<String, Float>> = emptyMap(),
    val supportedFontAxes: Map<String, List<PlinthFontAxisSpec>> = emptyMap(),
    val burnInShift: Boolean = true,
    val autoBrightness: Boolean = false,
    val deskBrightness: Int = 50,
    val mediaPrioritizePage: Boolean = true,
    val roundedCorners: Boolean = true,
    val cornerRadiusDp: Int = 6
) {
    fun axesFor(fontKey: String): List<PlinthFontAxisSpec> {
        val normalized = fontKey.trim().lowercase(java.util.Locale.US).ifBlank { "default" }
        val serverSpecs = supportedFontAxes[normalized]
        return if (!serverSpecs.isNullOrEmpty()) {
            serverSpecs
        } else {
            ClockVariableFontSpec.axesFor(normalized)
        }
    }
}

@Immutable
data class PlinthCalendarSettings(
    val lookahead: String = "14",
    val syncBirthdays: Boolean = true,
    val syncTasks: Boolean = true,
    val includeUndatedTasks: Boolean = true,
    val weekStartMonday: Boolean = true,
    val syncIntervalMinutes: Int = 60,
    val hiddenCalendarIds: List<String> = emptyList(),
    val idleTimeoutEnabled: Boolean = true,
    val idleTimeoutSeconds: Int = 15
)

@Immutable
data class PlinthAmbientSettings(
    val enabled: Boolean = false,
    val startMinutes: Int = 1380,
    val endMinutes: Int = 390,
    val startTime: String = "23:00",
    val endTime: String = "06:30",
    val daysMask: Int = 127,
    val days: List<String> = emptyList(),
    val wakeSeconds: Int = 7,
    val wakeBrightness: Int = 15,
    val nonRootBehavior: String = "black_screen"
)

@Immutable
data class PlinthLightBlackoutSettings(
    val enabled: Boolean = false,
    val turnOffLux: Int = 5,
    val turnOnLux: Int = 15,
    val debounceSeconds: Int = 3,
    val sensorAvailable: Boolean = true
)

@Immutable
data class PlinthAmbientLightReading(
    val sensorAvailable: Boolean = false,
    val sensorName: String = "",
    val maxRange: Double = 0.0,
    val lux: Double? = null,
    val description: String = "",
    val timestampMillis: Long = 0L,
    val ageMillis: Long? = null,
    val lightBlackoutEnabled: Boolean = false,
    val turnOffLux: Int = 5,
    val turnOnLux: Int = 15,
    val debounceSeconds: Int = 3,
    val isDark: Boolean = false
)

@Immutable
data class PlinthRootSettings(
    val enabled: Boolean = false,
    val sysfsPathOverride: String = "",
    val detectedSysfsPath: String? = null,
    val maxBrightness: Int = 255
)

@Immutable
data class PlinthAlarmDefaultsSettings(
    val defaultSnoozeMinutes: Int = 9,
    val autoDismissMinutes: Int = 10,
    val defaultVolumeRamp: Boolean = true
)

@Immutable
data class PlinthWebServerSettings(
    val enabled: Boolean = true,
    val preferredPort: Int = 8420,
    val activePort: Int = 8420,
    val pinSet: Boolean = false
)

@Immutable
data class PlinthStorageStatus(
    val allFilesGranted: Boolean = false,
    val soundsFolder: String = ""
)

@Immutable
data class PlinthDeviceSettings(
    val clock: PlinthClockSettings = PlinthClockSettings(),
    val calendar: PlinthCalendarSettings = PlinthCalendarSettings(),
    val ambient: PlinthAmbientSettings = PlinthAmbientSettings(),
    val lightBlackout: PlinthLightBlackoutSettings = PlinthLightBlackoutSettings(),
    val root: PlinthRootSettings = PlinthRootSettings(),
    val alarms: PlinthAlarmDefaultsSettings = PlinthAlarmDefaultsSettings(),
    val webServer: PlinthWebServerSettings = PlinthWebServerSettings(),
    val storage: PlinthStorageStatus = PlinthStorageStatus()
)

@Immutable
data class PlinthRootProbeResult(
    val rootAvailable: Boolean,
    val detectedSysfsPath: String?,
    val maxBrightness: Int,
    val currentBrightness: Int?,
    val sysfsPathOverride: String
)

@Immutable
data class PlinthRootTestResult(
    val success: Boolean,
    val detail: String,
    val detectedSysfsPath: String?,
    val maxBrightness: Int
)

// --- Alarm Sounds (§8B) ---

@Immutable
data class PlinthSoundOption(
    val uri: String?,
    val title: String,
    val category: String,
    val sizeBytes: Long = 0L,
    val relativePath: String = ""
) {
    val isDeletableCustomUpload: Boolean
        get() = category.equals("uploaded", ignoreCase = true) ||
            relativePath.isNotBlank() && uri?.startsWith("file://") == true
}

@Immutable
data class PlinthSoundsResponse(
    val allFilesGranted: Boolean = false,
    val soundsFolder: String = "",
    val systemDefaults: List<PlinthSoundOption> = emptyList(),
    val systemTones: List<PlinthSoundOption> = emptyList(),
    val uploadedFiles: List<PlinthSoundOption> = emptyList(),
    val storageFiles: List<PlinthSoundOption> = emptyList()
)

// --- Calendar Sync (§8C) ---

@Immutable
data class PlinthCalendarInfo(
    val id: String,
    val summary: String,
    val colorHex: String,
    val isPrimary: Boolean,
    val visible: Boolean
)

@Immutable
data class PlinthCalendarStatus(
    val oauthConfigured: Boolean = false,
    val oauthClientIdPreview: String? = null,
    val signedIn: Boolean = false,
    val accountEmail: String? = null,
    val lastSyncMillis: Long = 0L,
    val lastSyncStatus: String = "",
    val itemCount: Int = 0,
    val calendars: List<PlinthCalendarInfo> = emptyList(),
    val hiddenCalendarIds: List<String> = emptyList()
)

@Immutable
data class PlinthCalendarAuthStart(
    val sessionId: String,
    val authUrl: String,
    val redirectUri: String
)

@Immutable
data class PlinthCalendarSyncResult(
    val success: Boolean,
    val itemCount: Int,
    val calendarCount: Int,
    val warningMessage: String? = null,
    val errorMessage: String? = null
)

@Immutable
data class PlinthCalendarAuthCompleteResponse(
    val accountEmail: String,
    val syncResult: PlinthCalendarSyncResult?,
    val status: PlinthCalendarStatus
)

@Immutable
data class PlinthCalendarSyncResponse(
    val result: PlinthCalendarSyncResult,
    val status: PlinthCalendarStatus
)

// --- Portable Config Backup (.plconf) (§8D) ---

@Immutable
data class PlinthConfigImportResult(
    val settingsRestored: Boolean = false,
    val alarmsImported: Int = 0,
    val alarmMode: String = "replace",
    val calendarOAuthRestored: Boolean = false,
    val calendarSessionRestored: Boolean = false,
    val calendarsRestored: Int = 0,
    val accountEmail: String? = null,
    val warnings: List<String> = emptyList()
)

// --- Countdown Timer & Pomodoro (§9) ---

@Immutable
data class PlinthPomodoroSegment(
    val id: String,
    val phase: String,
    val durationMinutes: Int,
    val label: String
)

@Immutable
data class PlinthPomodoroPlan(
    val totalMinutes: Int,
    val formula: String,
    val segments: List<PlinthPomodoroSegment>
)

@Immutable
data class PlinthTimerSettings(
    val timerSoundUri: String = "builtin:timer_chime",
    val pomodoroTransitionSoundUri: String = "builtin:pomodoro_transition",
    val pomodoroCompleteSoundUri: String = "builtin:pomodoro_complete",
    val timerVolumePercent: Int = 75,
    val pomodoroVolumePercent: Int = 35,
    val autoSwitchOnRemoteStart: Boolean = true,
    val pauseOnAlarm: Boolean = false,
    val autoStartPomodoroBreaks: Boolean = true
)

@Immutable
data class PlinthTimerSnapshot(
    val mode: String = "standard",
    val status: String = "idle",
    val isRinging: Boolean = false,
    val label: String = "",
    val totalDurationMillis: Long = 0L,
    val remainingMillis: Long = 0L,
    val remainingFormatted: String = "00:00",
    val progress: Float = 0f,
    val activeScheduleId: String = "",
    val activeSegmentIndex: Int = 0,
    val activeSegment: PlinthPomodoroSegment? = null,
    val activeTree: List<PlinthPomodoroSegment> = emptyList(),
    val activeFormula: String = "",
    val savedPomodoroTree: List<PlinthPomodoroSegment> = emptyList(),
    val savedPomodoroTotalMinutes: Int = 120,
    val savedFormula: String = "",
    val settings: PlinthTimerSettings = PlinthTimerSettings(),
    val lastCompletedLabel: String = "",
    val sessionCount: Int = 0,
    val currentPage: String = "clock",
    val syncedAtElapsedRealtimeMillis: Long = 0L
) {
    fun computeLiveRemainingMillis(nowElapsedRealtimeMillis: Long): Long {
        return when (status) {
            "running" -> {
                val delta = (nowElapsedRealtimeMillis - syncedAtElapsedRealtimeMillis).coerceAtLeast(0L)
                (remainingMillis - delta).coerceAtLeast(0L)
            }
            "completed" -> 0L
            else -> remainingMillis.coerceAtLeast(0L)
        }
    }

    fun computeLiveProgress(nowElapsedRealtimeMillis: Long): Float {
        if (totalDurationMillis <= 0L) return 0f
        val rem = computeLiveRemainingMillis(nowElapsedRealtimeMillis)
        return (1f - (rem.toFloat() / totalDurationMillis.toFloat())).coerceIn(0f, 1f)
    }
}

@Immutable
data class PlinthPauseInterval(
    val pausedAtMillis: Long = 0L,
    val resumedAtMillis: Long? = null,
    val durationSeconds: Int = 0
)

@Immutable
data class PlinthTimerSessionRecord(
    val id: String = "",
    val kind: String = "standard",
    val phase: String = "focus",
    val label: String = "",
    val plannedDurationSeconds: Int = 0,
    val actualDurationSeconds: Int = 0,
    val elapsedWallSeconds: Int = actualDurationSeconds,
    val startedAtMillis: Long = 0L,
    val endedAtMillis: Long = 0L,
    val outcome: String = "",
    val skipped: Boolean = false,
    val skippedAtSeconds: Int? = null,
    val remainingSecondsAtEnd: Int = 0,
    val pauseCount: Int = 0,
    val totalPausedSeconds: Int = 0,
    val pauses: List<PlinthPauseInterval> = emptyList(),
    val scheduleId: String = "",
    val segmentIndex: Int = 0,
    val totalSegments: Int = 1
)

@Immutable
data class PlinthTimerSessionsResponse(
    val schemaVersion: Int = 2,
    val count: Int = 0,
    val sessions: List<PlinthTimerSessionRecord> = emptyList()
)

fun formatCountdownMillis(millis: Long): String {
    val safeMs = millis.coerceAtLeast(0L)
    val totalSeconds = ((safeMs + 999L) / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
    }
}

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
