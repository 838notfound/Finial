package com.finial.clock.data.plinth

import com.finial.clock.domain.PlinthAlarm
import com.finial.clock.domain.PlinthAlarmDefaultsSettings
import com.finial.clock.domain.PlinthAmbientLightReading
import com.finial.clock.domain.PlinthAmbientSettings
import com.finial.clock.domain.PlinthLightBlackoutSettings
import com.finial.clock.domain.PlinthCalendarAuthCompleteResponse
import com.finial.clock.domain.PlinthCalendarAuthStart
import com.finial.clock.domain.PlinthCalendarInfo
import com.finial.clock.domain.PlinthCalendarSettings
import com.finial.clock.domain.PlinthCalendarStatus
import com.finial.clock.domain.PlinthCalendarSyncResponse
import com.finial.clock.domain.PlinthCalendarSyncResult
import com.finial.clock.domain.PlinthClockSettings
import com.finial.clock.domain.PlinthConfigImportResult
import com.finial.clock.domain.PlinthDeviceSettings
import com.finial.clock.domain.PlinthFontAxisSpec
import com.finial.clock.domain.PlinthMediaCommand
import com.finial.clock.domain.PlinthMediaCommandsResponse
import com.finial.clock.domain.PlinthMediaState
import com.finial.clock.domain.PlinthNextAlarm
import com.finial.clock.domain.PlinthPauseInterval
import com.finial.clock.domain.PlinthPomodoroPlan
import com.finial.clock.domain.PlinthPomodoroSegment
import com.finial.clock.domain.PlinthRootProbeResult
import com.finial.clock.domain.PlinthRootSettings
import com.finial.clock.domain.PlinthRootTestResult
import com.finial.clock.domain.PlinthSoundOption
import com.finial.clock.domain.PlinthSoundsResponse
import com.finial.clock.domain.PlinthStatus
import com.finial.clock.domain.PlinthStatusMedia
import com.finial.clock.domain.PlinthTimerSessionRecord
import com.finial.clock.domain.PlinthTimerSessionsResponse
import com.finial.clock.domain.PlinthTimerSettings
import com.finial.clock.domain.PlinthTimerSnapshot
import java.util.Locale
import com.finial.clock.domain.PlinthStorageStatus
import com.finial.clock.domain.PlinthWebServerSettings
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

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
    val appVersion: String = "",
    val apiVersion: Int,
    val serverPort: Int,
    val deviceTimeMillis: Long,
    val timezone: String,
    val use24Hour: Boolean,
    val accentColor: String = "teal",
    val defaultSnoozeMinutes: Int,
    val defaultVolumeRamp: Boolean,
    val authRequired: Boolean = false,
    val allFilesGranted: Boolean = false,
    val soundsFolder: String = "",
    val nextAlarm: PlinthNextAlarmDto? = null,
    val media: PlinthStatusMediaDto? = null
) {
    fun toDomain(syncedAtElapsedRealtimeMillis: Long): PlinthStatus = PlinthStatus(
        app = app,
        appVersion = appVersion,
        apiVersion = apiVersion,
        serverPort = serverPort,
        deviceTimeMillis = deviceTimeMillis,
        syncedAtElapsedRealtimeMillis = syncedAtElapsedRealtimeMillis,
        timezone = timezone,
        use24Hour = use24Hour,
        accentColor = accentColor,
        defaultSnoozeMinutes = defaultSnoozeMinutes.coerceIn(1, 60),
        defaultVolumeRamp = defaultVolumeRamp,
        authRequired = authRequired,
        allFilesGranted = allFilesGranted,
        soundsFolder = soundsFolder,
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
    val ringtoneTitle: String? = null,
    val vibrate: Boolean = true,
    val snoozeMinutes: Int = 9,
    val volumeRamp: Boolean = true,
    val skippedDates: List<String> = emptyList(),
    val skippedSummary: String = "",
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
        ringtoneTitle = ringtoneTitle,
        vibrate = vibrate,
        snoozeMinutes = snoozeMinutes.coerceIn(1, 60),
        volumeRamp = volumeRamp,
        skippedDates = skippedDates.map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted(),
        skippedSummary = skippedSummary.trim(),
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
    val ringtoneUri: String? = null,
    val enabled: Boolean? = null,
    val vibrate: Boolean? = null,
    val snoozeMinutes: Int? = null,
    val volumeRamp: Boolean? = null,
    val skippedDates: List<String>? = null,
    @Transient
    val includeRingtoneUri: Boolean = false
)

@Serializable
data class PlinthUpdateAlarmRequest(
    val hour: Int? = null,
    val minute: Int? = null,
    val days: List<String>? = null,
    val daysMask: Int? = null,
    val label: String? = null,
    val ringtoneUri: String? = null,
    val enabled: Boolean? = null,
    val vibrate: Boolean? = null,
    val snoozeMinutes: Int? = null,
    val volumeRamp: Boolean? = null,
    val skippedDates: List<String>? = null,
    @Transient
    val includeRingtoneUri: Boolean = false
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

// --- Device Settings DTOs (§8A) ---

@Serializable
data class PlinthFontAxisSpecDto(
    val tag: String = "",
    val label: String = "",
    val min: Float = 0f,
    val max: Float = 1f,
    val default: Float = 0f,
    val step: Float = 1f,
    val isToggle: Boolean = false
) {
    fun toDomain(): PlinthFontAxisSpec? {
        val cleanTag = tag.trim()
        if (cleanTag.isEmpty() || !min.isFinite() || !max.isFinite() || max < min) return null
        val safeDefault = if (default.isFinite()) default.coerceIn(min, max) else min
        val safeStep = if (step.isFinite() && step > 0f) step else 1f
        return PlinthFontAxisSpec(
            tag = cleanTag,
            label = label.trim().ifEmpty { cleanTag },
            min = min,
            max = max,
            defaultValue = safeDefault,
            step = safeStep,
            isToggle = isToggle
        )
    }
}

@Serializable
data class PlinthClockSettingsDto(
    val use24Hour: Boolean = false,
    val showSeconds: Boolean = false,
    val accentColor: String = "teal",
    val clockFont: String = "default",
    val applyFontToDate: Boolean = false,
    val fontAxes: Map<String, Map<String, Float>> = emptyMap(),
    val supportedFontAxes: Map<String, List<PlinthFontAxisSpecDto>> = emptyMap(),
    val burnInShift: Boolean = true,
    val autoBrightness: Boolean = false,
    val deskBrightness: Int = 50,
    val mediaPrioritizePage: Boolean = true,
    val roundedCorners: Boolean = true,
    val cornerRadiusDp: Int = 6
) {
    fun toDomain(): PlinthClockSettings {
        val normalizedSupported = supportedFontAxes.entries.associate { (fontKey, list) ->
            fontKey.trim().lowercase(Locale.US) to list.mapNotNull { it.toDomain() }
        }.filterValues { it.isNotEmpty() }

        val normalizedAxes = fontAxes.entries.mapNotNull { (fontKey, axisMap) ->
            val key = fontKey.trim().lowercase(Locale.US)
            val cleaned = axisMap.entries.mapNotNull { (tag, value) ->
                if (!value.isFinite()) null else tag.trim() to value
            }.toMap()
            if (key.isEmpty() || cleaned.isEmpty()) null else key to cleaned
        }.toMap()

        return PlinthClockSettings(
            use24Hour = use24Hour,
            showSeconds = showSeconds,
            accentColor = accentColor,
            clockFont = clockFont.trim().lowercase(Locale.US).ifBlank { "default" },
            applyFontToDate = applyFontToDate,
            fontAxes = normalizedAxes,
            supportedFontAxes = normalizedSupported,
            burnInShift = burnInShift,
            autoBrightness = autoBrightness,
            deskBrightness = deskBrightness.coerceIn(1, 100),
            mediaPrioritizePage = mediaPrioritizePage,
            roundedCorners = roundedCorners,
            cornerRadiusDp = cornerRadiusDp.coerceIn(2, 12)
        )
    }
}

@Serializable
data class PlinthCalendarSettingsDto(
    val lookahead: String = "14",
    val syncBirthdays: Boolean = true,
    val syncTasks: Boolean = true,
    val includeUndatedTasks: Boolean = true,
    val weekStartMonday: Boolean = true,
    val syncIntervalMinutes: Int = 60,
    val hiddenCalendarIds: List<String> = emptyList(),
    val idleTimeoutEnabled: Boolean = true,
    val idleTimeoutSeconds: Int = 15
) {
    fun toDomain() = PlinthCalendarSettings(
        lookahead = lookahead,
        syncBirthdays = syncBirthdays,
        syncTasks = syncTasks,
        includeUndatedTasks = includeUndatedTasks,
        weekStartMonday = weekStartMonday,
        syncIntervalMinutes = syncIntervalMinutes,
        hiddenCalendarIds = hiddenCalendarIds,
        idleTimeoutEnabled = idleTimeoutEnabled,
        idleTimeoutSeconds = idleTimeoutSeconds.coerceIn(5, 120)
    )
}

@Serializable
data class PlinthAmbientSettingsDto(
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
) {
    fun toDomain() = PlinthAmbientSettings(
        enabled = enabled,
        startMinutes = startMinutes.coerceIn(0, 1439),
        endMinutes = endMinutes.coerceIn(0, 1439),
        startTime = startTime,
        endTime = endTime,
        daysMask = daysMask.coerceIn(0, 127),
        days = days,
        wakeSeconds = wakeSeconds.coerceIn(3, 30),
        wakeBrightness = wakeBrightness.coerceIn(1, 50),
        nonRootBehavior = nonRootBehavior
    )
}

@Serializable
data class PlinthRootSettingsDto(
    val enabled: Boolean = false,
    val sysfsPathOverride: String = "",
    val detectedSysfsPath: String? = null,
    val maxBrightness: Int = 255
) {
    fun toDomain() = PlinthRootSettings(
        enabled = enabled,
        sysfsPathOverride = sysfsPathOverride,
        detectedSysfsPath = detectedSysfsPath,
        maxBrightness = maxBrightness
    )
}

@Serializable
data class PlinthAlarmDefaultsSettingsDto(
    val defaultSnoozeMinutes: Int = 9,
    val autoDismissMinutes: Int = 10,
    val defaultVolumeRamp: Boolean = true
) {
    fun toDomain() = PlinthAlarmDefaultsSettings(
        defaultSnoozeMinutes = defaultSnoozeMinutes,
        autoDismissMinutes = autoDismissMinutes,
        defaultVolumeRamp = defaultVolumeRamp
    )
}

@Serializable
data class PlinthWebServerSettingsDto(
    val enabled: Boolean = true,
    val preferredPort: Int = 8420,
    val activePort: Int = 8420,
    val pinSet: Boolean = false
) {
    fun toDomain() = PlinthWebServerSettings(
        enabled = enabled,
        preferredPort = preferredPort,
        activePort = activePort,
        pinSet = pinSet
    )
}

@Serializable
data class PlinthStorageStatusDto(
    val allFilesGranted: Boolean = false,
    val soundsFolder: String = ""
) {
    fun toDomain() = PlinthStorageStatus(
        allFilesGranted = allFilesGranted,
        soundsFolder = soundsFolder
    )
}

@Serializable
data class PlinthLightBlackoutSettingsDto(
    val enabled: Boolean = false,
    val turnOffLux: Int = 5,
    val turnOnLux: Int = 15,
    val debounceSeconds: Int = 3,
    val sensorAvailable: Boolean = true
) {
    fun toDomain(): PlinthLightBlackoutSettings {
        val safeOff = turnOffLux.coerceIn(0, 2000)
        val safeOn = turnOnLux.coerceIn(safeOff, 5000)
        return PlinthLightBlackoutSettings(
            enabled = enabled,
            turnOffLux = safeOff,
            turnOnLux = safeOn,
            debounceSeconds = debounceSeconds.coerceIn(1, 30),
            sensorAvailable = sensorAvailable
        )
    }
}

@Serializable
data class PlinthAmbientLightReadingDto(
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
) {
    fun toDomain(): PlinthAmbientLightReading {
        val safeOff = turnOffLux.coerceIn(0, 2000)
        val safeOn = turnOnLux.coerceIn(safeOff, 5000)
        return PlinthAmbientLightReading(
            sensorAvailable = sensorAvailable,
            sensorName = sensorName,
            maxRange = maxRange.coerceAtLeast(0.0),
            lux = lux?.coerceAtLeast(0.0),
            description = description,
            timestampMillis = timestampMillis,
            ageMillis = ageMillis?.coerceAtLeast(0L),
            lightBlackoutEnabled = lightBlackoutEnabled,
            turnOffLux = safeOff,
            turnOnLux = safeOn,
            debounceSeconds = debounceSeconds.coerceIn(1, 30),
            isDark = isDark
        )
    }
}

@Serializable
data class PlinthDeviceSettingsDto(
    val clock: PlinthClockSettingsDto = PlinthClockSettingsDto(),
    val calendar: PlinthCalendarSettingsDto = PlinthCalendarSettingsDto(),
    val ambient: PlinthAmbientSettingsDto = PlinthAmbientSettingsDto(),
    val lightBlackout: PlinthLightBlackoutSettingsDto = PlinthLightBlackoutSettingsDto(),
    val root: PlinthRootSettingsDto = PlinthRootSettingsDto(),
    val alarms: PlinthAlarmDefaultsSettingsDto = PlinthAlarmDefaultsSettingsDto(),
    val webServer: PlinthWebServerSettingsDto = PlinthWebServerSettingsDto(),
    val storage: PlinthStorageStatusDto = PlinthStorageStatusDto()
) {
    fun toDomain() = PlinthDeviceSettings(
        clock = clock.toDomain(),
        calendar = calendar.toDomain(),
        ambient = ambient.toDomain(),
        lightBlackout = lightBlackout.toDomain(),
        root = root.toDomain(),
        alarms = alarms.toDomain(),
        webServer = webServer.toDomain(),
        storage = storage.toDomain()
    )
}

@Serializable
data class PlinthPatchClockSettings(
    val use24Hour: Boolean? = null,
    val showSeconds: Boolean? = null,
    val accentColor: String? = null,
    val clockFont: String? = null,
    val applyFontToDate: Boolean? = null,
    val fontAxes: Map<String, Map<String, Float>>? = null,
    val burnInShift: Boolean? = null,
    val autoBrightness: Boolean? = null,
    val deskBrightness: Int? = null,
    val mediaPrioritizePage: Boolean? = null,
    val roundedCorners: Boolean? = null,
    val cornerRadiusDp: Int? = null
)

@Serializable
data class PlinthPatchCalendarSettings(
    val lookahead: String? = null,
    val syncBirthdays: Boolean? = null,
    val syncTasks: Boolean? = null,
    val includeUndatedTasks: Boolean? = null,
    val weekStartMonday: Boolean? = null,
    val syncIntervalMinutes: Int? = null,
    val hiddenCalendarIds: List<String>? = null,
    val idleTimeoutEnabled: Boolean? = null,
    val idleTimeoutSeconds: Int? = null
)

@Serializable
data class PlinthPatchAmbientSettings(
    val enabled: Boolean? = null,
    val startMinutes: Int? = null,
    val endMinutes: Int? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val daysMask: Int? = null,
    val days: List<String>? = null,
    val wakeSeconds: Int? = null,
    val wakeBrightness: Int? = null,
    val nonRootBehavior: String? = null
)

@Serializable
data class PlinthPatchRootSettings(
    val enabled: Boolean? = null,
    val sysfsPathOverride: String? = null
)

@Serializable
data class PlinthPatchAlarmDefaultsSettings(
    val defaultSnoozeMinutes: Int? = null,
    val autoDismissMinutes: Int? = null,
    val defaultVolumeRamp: Boolean? = null
)

@Serializable
data class PlinthPatchWebServerSettings(
    val enabled: Boolean? = null,
    val preferredPort: Int? = null,
    val pin: String? = null,
    @Transient
    val includePin: Boolean = false
)

@Serializable
data class PlinthPatchLightBlackoutSettings(
    val enabled: Boolean? = null,
    val turnOffLux: Int? = null,
    val turnOnLux: Int? = null,
    val debounceSeconds: Int? = null
)

@Serializable
data class PlinthPatchSettingsRequest(
    val clock: PlinthPatchClockSettings? = null,
    val calendar: PlinthPatchCalendarSettings? = null,
    val ambient: PlinthPatchAmbientSettings? = null,
    val lightBlackout: PlinthPatchLightBlackoutSettings? = null,
    val root: PlinthPatchRootSettings? = null,
    val alarms: PlinthPatchAlarmDefaultsSettings? = null,
    val webServer: PlinthPatchWebServerSettings? = null
)

@Serializable
data class PlinthRootProbeDto(
    val rootAvailable: Boolean = false,
    val detectedSysfsPath: String? = null,
    val maxBrightness: Int = 255,
    val currentBrightness: Int? = null,
    val sysfsPathOverride: String = ""
) {
    fun toDomain() = PlinthRootProbeResult(
        rootAvailable = rootAvailable,
        detectedSysfsPath = detectedSysfsPath,
        maxBrightness = maxBrightness,
        currentBrightness = currentBrightness,
        sysfsPathOverride = sysfsPathOverride
    )
}

@Serializable
data class PlinthRootTestDto(
    val success: Boolean = false,
    val detail: String = "",
    val detectedSysfsPath: String? = null,
    val maxBrightness: Int = 255
) {
    fun toDomain() = PlinthRootTestResult(
        success = success,
        detail = detail,
        detectedSysfsPath = detectedSysfsPath,
        maxBrightness = maxBrightness
    )
}

// --- Alarm Sounds DTOs (§8B) ---

@Serializable
data class PlinthSoundOptionDto(
    val uri: String? = null,
    val title: String = "",
    val category: String = "",
    val sizeBytes: Long = 0L,
    val relativePath: String = ""
) {
    fun toDomain() = PlinthSoundOption(
        uri = uri,
        title = title,
        category = category,
        sizeBytes = sizeBytes,
        relativePath = relativePath
    )
}

@Serializable
data class PlinthSoundsResponseDto(
    val allFilesGranted: Boolean = false,
    val soundsFolder: String = "",
    val systemDefaults: List<PlinthSoundOptionDto> = emptyList(),
    val systemTones: List<PlinthSoundOptionDto> = emptyList(),
    val uploadedFiles: List<PlinthSoundOptionDto> = emptyList(),
    val storageFiles: List<PlinthSoundOptionDto> = emptyList()
) {
    fun toDomain() = PlinthSoundsResponse(
        allFilesGranted = allFilesGranted,
        soundsFolder = soundsFolder,
        systemDefaults = systemDefaults.map { it.toDomain() },
        systemTones = systemTones.map { it.toDomain() },
        uploadedFiles = uploadedFiles.map { it.toDomain() },
        storageFiles = storageFiles.map { it.toDomain() }
    )
}

@Serializable
data class PlinthSoundDeleteResponseDto(
    val deletedFilename: String = ""
)

// --- Calendar Sync DTOs (§8C) ---

@Serializable
data class PlinthCalendarInfoDto(
    val id: String,
    val summary: String = "",
    val colorHex: String = "",
    val isPrimary: Boolean = false,
    val visible: Boolean = true
) {
    fun toDomain() = PlinthCalendarInfo(
        id = id,
        summary = summary,
        colorHex = colorHex,
        isPrimary = isPrimary,
        visible = visible
    )
}

@Serializable
data class PlinthCalendarStatusDto(
    val oauthConfigured: Boolean = false,
    val oauthClientIdPreview: String? = null,
    val signedIn: Boolean = false,
    val accountEmail: String? = null,
    val lastSyncMillis: Long = 0L,
    val lastSyncStatus: String = "",
    val itemCount: Int = 0,
    val calendars: List<PlinthCalendarInfoDto> = emptyList(),
    val hiddenCalendarIds: List<String> = emptyList()
) {
    fun toDomain() = PlinthCalendarStatus(
        oauthConfigured = oauthConfigured,
        oauthClientIdPreview = oauthClientIdPreview,
        signedIn = signedIn,
        accountEmail = accountEmail,
        lastSyncMillis = lastSyncMillis,
        lastSyncStatus = lastSyncStatus,
        itemCount = itemCount,
        calendars = calendars.map { it.toDomain() },
        hiddenCalendarIds = hiddenCalendarIds
    )
}

@Serializable
data class PlinthCalendarOAuthRequest(
    val clientId: String? = null,
    val clientSecret: String? = null,
    val credentialsJson: String? = null
)

@Serializable
data class PlinthCalendarAuthStartDto(
    val sessionId: String,
    val authUrl: String,
    val redirectUri: String = ""
) {
    fun toDomain() = PlinthCalendarAuthStart(
        sessionId = sessionId,
        authUrl = authUrl,
        redirectUri = redirectUri
    )
}

@Serializable
data class PlinthCalendarAuthCompleteRequest(
    val sessionId: String,
    val redirectInput: String,
    val autoSync: Boolean = true
)

@Serializable
data class PlinthCalendarSyncResultDto(
    val success: Boolean = false,
    val itemCount: Int = 0,
    val calendarCount: Int = 0,
    val warningMessage: String? = null,
    val errorMessage: String? = null
) {
    fun toDomain() = PlinthCalendarSyncResult(
        success = success,
        itemCount = itemCount,
        calendarCount = calendarCount,
        warningMessage = warningMessage,
        errorMessage = errorMessage
    )
}

@Serializable
data class PlinthCalendarAuthCompleteResponseDto(
    val accountEmail: String = "",
    val syncResult: PlinthCalendarSyncResultDto? = null,
    val status: PlinthCalendarStatusDto = PlinthCalendarStatusDto()
) {
    fun toDomain() = PlinthCalendarAuthCompleteResponse(
        accountEmail = accountEmail,
        syncResult = syncResult?.toDomain(),
        status = status.toDomain()
    )
}

@Serializable
data class PlinthCalendarSyncResponseDto(
    val result: PlinthCalendarSyncResultDto = PlinthCalendarSyncResultDto(),
    val status: PlinthCalendarStatusDto = PlinthCalendarStatusDto()
) {
    fun toDomain() = PlinthCalendarSyncResponse(
        result = result.toDomain(),
        status = status.toDomain()
    )
}

@Serializable
data class PlinthCalendarVisibleRequest(
    val visibleCalendarIds: List<String>? = null,
    val hiddenCalendarIds: List<String>? = null,
    val syncNow: Boolean? = null
)

// --- Portable Config Backup DTOs (§8D) ---

@Serializable
data class PlinthConfigImportResultDto(
    val settingsRestored: Boolean = false,
    val alarmsImported: Int = 0,
    val alarmMode: String = "replace",
    val calendarOAuthRestored: Boolean = false,
    val calendarSessionRestored: Boolean = false,
    val calendarsRestored: Int = 0,
    val accountEmail: String? = null,
    val warnings: List<String> = emptyList()
) {
    fun toDomain() = PlinthConfigImportResult(
        settingsRestored = settingsRestored,
        alarmsImported = alarmsImported,
        alarmMode = alarmMode,
        calendarOAuthRestored = calendarOAuthRestored,
        calendarSessionRestored = calendarSessionRestored,
        calendarsRestored = calendarsRestored,
        accountEmail = accountEmail,
        warnings = warnings
    )
}

// --- Countdown Timer & Pomodoro DTOs (§9) ---

@Serializable
data class PlinthPomodoroSegmentDto(
    val id: String = "",
    val phase: String = "focus",
    val durationMinutes: Int = 25,
    val label: String = "Focus"
) {
    fun toDomain() = PlinthPomodoroSegment(
        id = id,
        phase = phase.trim().lowercase(Locale.US).ifBlank { "focus" },
        durationMinutes = durationMinutes.coerceIn(1, 240),
        label = label
    )

    companion object {
        fun fromDomain(segment: PlinthPomodoroSegment) = PlinthPomodoroSegmentDto(
            id = segment.id,
            phase = segment.phase,
            durationMinutes = segment.durationMinutes,
            label = segment.label
        )
    }
}

@Serializable
data class PlinthPomodoroPlanDto(
    val totalMinutes: Int = 0,
    val formula: String = "",
    val segments: List<PlinthPomodoroSegmentDto> = emptyList()
) {
    fun toDomain() = PlinthPomodoroPlan(
        totalMinutes = totalMinutes,
        formula = formula,
        segments = segments.map { it.toDomain() }
    )
}

@Serializable
data class PlinthTimerSettingsDto(
    val timerSoundUri: String = "builtin:timer_chime",
    val pomodoroTransitionSoundUri: String = "builtin:pomodoro_transition",
    val pomodoroCompleteSoundUri: String = "builtin:pomodoro_complete",
    val timerVolumePercent: Int = 75,
    val pomodoroVolumePercent: Int = 35,
    val autoSwitchOnRemoteStart: Boolean = true,
    val pauseOnAlarm: Boolean = false,
    val autoStartPomodoroBreaks: Boolean = true
) {
    fun toDomain() = PlinthTimerSettings(
        timerSoundUri = timerSoundUri,
        pomodoroTransitionSoundUri = pomodoroTransitionSoundUri,
        pomodoroCompleteSoundUri = pomodoroCompleteSoundUri,
        timerVolumePercent = timerVolumePercent.coerceIn(5, 100),
        pomodoroVolumePercent = pomodoroVolumePercent.coerceIn(5, 100),
        autoSwitchOnRemoteStart = autoSwitchOnRemoteStart,
        pauseOnAlarm = pauseOnAlarm,
        autoStartPomodoroBreaks = autoStartPomodoroBreaks
    )
}

@Serializable
data class PlinthTimerSnapshotDto(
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
    val activeSegment: PlinthPomodoroSegmentDto? = null,
    val activeTree: List<PlinthPomodoroSegmentDto> = emptyList(),
    val activeFormula: String = "",
    val savedPomodoroTree: List<PlinthPomodoroSegmentDto> = emptyList(),
    val savedPomodoroTotalMinutes: Int = 120,
    val savedFormula: String = "",
    val settings: PlinthTimerSettingsDto = PlinthTimerSettingsDto(),
    val lastCompletedLabel: String = "",
    val sessionCount: Int = 0,
    val currentPage: String = "clock"
) {
    fun toDomain(syncedAtElapsedRealtimeMillis: Long) = PlinthTimerSnapshot(
        mode = mode.trim().lowercase(Locale.US).ifBlank { "standard" },
        status = status.trim().lowercase(Locale.US).ifBlank { "idle" },
        isRinging = isRinging,
        label = label,
        totalDurationMillis = totalDurationMillis.coerceAtLeast(0L),
        remainingMillis = remainingMillis.coerceAtLeast(0L),
        remainingFormatted = remainingFormatted,
        progress = progress.coerceIn(0f, 1f),
        activeScheduleId = activeScheduleId,
        activeSegmentIndex = activeSegmentIndex.coerceAtLeast(0),
        activeSegment = activeSegment?.toDomain(),
        activeTree = activeTree.map { it.toDomain() },
        activeFormula = activeFormula,
        savedPomodoroTree = savedPomodoroTree.map { it.toDomain() },
        savedPomodoroTotalMinutes = savedPomodoroTotalMinutes.coerceIn(1, 720),
        savedFormula = savedFormula,
        settings = settings.toDomain(),
        lastCompletedLabel = lastCompletedLabel,
        sessionCount = sessionCount.coerceAtLeast(0),
        currentPage = currentPage.trim().lowercase(Locale.US).ifBlank { "clock" },
        syncedAtElapsedRealtimeMillis = syncedAtElapsedRealtimeMillis
    )
}

@Serializable
data class PlinthPauseIntervalDto(
    val pausedAtMillis: Long = 0L,
    val resumedAtMillis: Long? = null,
    val durationSeconds: Int = 0
) {
    fun toDomain() = PlinthPauseInterval(
        pausedAtMillis = pausedAtMillis,
        resumedAtMillis = resumedAtMillis,
        durationSeconds = durationSeconds.coerceAtLeast(0)
    )
}

@Serializable
data class PlinthTimerSessionRecordDto(
    val id: String = "",
    val kind: String = "standard",
    val phase: String = "focus",
    val label: String = "",
    val plannedDurationSeconds: Int = 0,
    val actualDurationSeconds: Int = 0,
    val elapsedWallSeconds: Int? = null,
    val startedAtMillis: Long = 0L,
    val endedAtMillis: Long = 0L,
    val outcome: String = "",
    val skipped: Boolean? = null,
    val skippedAtSeconds: Int? = null,
    val remainingSecondsAtEnd: Int? = null,
    val pauseCount: Int? = null,
    val totalPausedSeconds: Int? = null,
    val pauses: List<PlinthPauseIntervalDto> = emptyList(),
    val scheduleId: String = "",
    val segmentIndex: Int = 0,
    val totalSegments: Int = 1
) {
    fun toDomain(): PlinthTimerSessionRecord {
        val domainPauses = pauses.map { it.toDomain() }
        val resolvedSkipped = skipped ?: (outcome == "skipped")
        val resolvedSkippedAt = when {
            skippedAtSeconds != null -> skippedAtSeconds
            resolvedSkipped -> actualDurationSeconds
            else -> null
        }
        val resolvedTotalPaused = totalPausedSeconds ?: domainPauses.sumOf { it.durationSeconds }
        val resolvedPauseCount = pauseCount ?: domainPauses.size
        val resolvedRemaining = remainingSecondsAtEnd ?: if (outcome == "completed") {
            0
        } else {
            (plannedDurationSeconds - actualDurationSeconds).coerceAtLeast(0)
        }
        val resolvedWall = elapsedWallSeconds ?: (actualDurationSeconds + resolvedTotalPaused)
        return PlinthTimerSessionRecord(
            id = id,
            kind = kind,
            phase = phase,
            label = label,
            plannedDurationSeconds = plannedDurationSeconds,
            actualDurationSeconds = actualDurationSeconds,
            elapsedWallSeconds = resolvedWall,
            startedAtMillis = startedAtMillis,
            endedAtMillis = endedAtMillis,
            outcome = outcome,
            skipped = resolvedSkipped,
            skippedAtSeconds = resolvedSkippedAt,
            remainingSecondsAtEnd = resolvedRemaining,
            pauseCount = resolvedPauseCount,
            totalPausedSeconds = resolvedTotalPaused,
            pauses = domainPauses,
            scheduleId = scheduleId,
            segmentIndex = segmentIndex,
            totalSegments = totalSegments
        )
    }
}

@Serializable
data class PlinthTimerSessionsResponseDto(
    val schemaVersion: Int = 2,
    val count: Int = 0,
    val sessions: List<PlinthTimerSessionRecordDto> = emptyList()
) {
    fun toDomain() = PlinthTimerSessionsResponse(
        schemaVersion = schemaVersion,
        count = count,
        sessions = sessions.map { it.toDomain() }
    )
}

@Serializable
data class PlinthTimerPageDto(
    val page: String = "clock",
    val wake: Boolean? = null
)

@Serializable
data class PlinthStartStandardTimerRequest(
    val hours: Int = 0,
    val minutes: Int = 0,
    val seconds: Int = 0,
    val label: String = "",
    val autoSwitchPage: Boolean? = null
)

@Serializable
data class PlinthPlanPomodoroRequest(
    val totalMinutes: Int
)

@Serializable
data class PlinthStartPomodoroRequest(
    val segments: List<PlinthPomodoroSegmentDto>? = null,
    val totalMinutes: Int? = null,
    val label: String = "",
    val autoSwitchPage: Boolean? = null
)

@Serializable
data class PlinthSavePomodoroTreeRequest(
    val segments: List<PlinthPomodoroSegmentDto>
)

@Serializable
data class PlinthPatchTimerSettingsRequest(
    val timerSoundUri: String? = null,
    val pomodoroTransitionSoundUri: String? = null,
    val pomodoroCompleteSoundUri: String? = null,
    val timerVolumePercent: Int? = null,
    val pomodoroVolumePercent: Int? = null,
    val autoSwitchOnRemoteStart: Boolean? = null,
    val pauseOnAlarm: Boolean? = null,
    val autoStartPomodoroBreaks: Boolean? = null
)

@Serializable
data class PlinthSetPageRequest(
    val page: String,
    val wake: Boolean = true
)

@Serializable
data class PlinthErrorDto(
    val error: String = "unknown_error",
    val message: String = "Request failed"
)
