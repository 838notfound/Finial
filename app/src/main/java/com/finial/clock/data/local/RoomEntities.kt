package com.finial.clock.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.finial.clock.domain.DaysMask
import com.finial.clock.domain.PlinthAlarm
import com.finial.clock.domain.PlinthNextAlarm
import com.finial.clock.domain.PlinthStatus

@Entity(tableName = "cached_plinth_alarms")
data class CachedPlinthAlarmEntity(
    @PrimaryKey
    val id: Int,
    val endpointKey: String,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean,
    val daysMask: Int,
    val daysSummary: String,
    val label: String,
    val ringtoneUri: String?,
    val ringtoneTitle: String? = null,
    val vibrate: Boolean,
    val snoozeMinutes: Int,
    val volumeRamp: Boolean,
    val skippedDatesCsv: String = "",
    val skippedSummary: String = "",
    val nextTriggerMillis: Long?
)

@Entity(tableName = "cached_plinth_status")
data class CachedPlinthStatusEntity(
    @PrimaryKey
    val endpointKey: String,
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
    val nextAlarmId: Int?,
    val nextAlarmTriggerMillis: Long?,
    val nextAlarmIsSnooze: Boolean?,
    val nextAlarmLabel: String?
)

fun CachedPlinthAlarmEntity.toDomain(): PlinthAlarm = PlinthAlarm(
    id = id,
    hour = hour,
    minute = minute,
    enabled = enabled,
    daysMask = daysMask,
    days = DaysMask.toDaysList(daysMask),
    daysSummary = daysSummary,
    label = label,
    ringtoneUri = ringtoneUri,
    ringtoneTitle = ringtoneTitle,
    vibrate = vibrate,
    snoozeMinutes = snoozeMinutes,
    volumeRamp = volumeRamp,
    skippedDates = skippedDatesCsv
        .split(',')
        .map { it.trim() }
        .filter { it.isNotEmpty() },
    skippedSummary = skippedSummary,
    nextTriggerMillis = nextTriggerMillis
)

fun PlinthAlarm.toCachedEntity(endpointKey: String): CachedPlinthAlarmEntity = CachedPlinthAlarmEntity(
    id = id,
    endpointKey = endpointKey,
    hour = hour,
    minute = minute,
    enabled = enabled,
    daysMask = daysMask,
    daysSummary = daysSummary,
    label = label,
    ringtoneUri = ringtoneUri,
    ringtoneTitle = ringtoneTitle,
    vibrate = vibrate,
    snoozeMinutes = snoozeMinutes,
    volumeRamp = volumeRamp,
    skippedDatesCsv = skippedDates.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(","),
    skippedSummary = skippedSummary,
    nextTriggerMillis = nextTriggerMillis
)

fun CachedPlinthStatusEntity.toDomain(): PlinthStatus = PlinthStatus(
    app = app,
    appVersion = appVersion,
    apiVersion = apiVersion,
    serverPort = serverPort,
    deviceTimeMillis = deviceTimeMillis,
    syncedAtElapsedRealtimeMillis = syncedAtElapsedRealtimeMillis,
    timezone = timezone,
    use24Hour = use24Hour,
    accentColor = accentColor,
    defaultSnoozeMinutes = defaultSnoozeMinutes,
    defaultVolumeRamp = defaultVolumeRamp,
    authRequired = authRequired,
    allFilesGranted = allFilesGranted,
    soundsFolder = soundsFolder,
    nextAlarm = if (nextAlarmId != null && nextAlarmTriggerMillis != null) {
        PlinthNextAlarm(
            id = nextAlarmId,
            triggerMillis = nextAlarmTriggerMillis,
            isSnooze = nextAlarmIsSnooze ?: false,
            label = nextAlarmLabel.orEmpty()
        )
    } else {
        null
    }
)

fun PlinthStatus.toCachedEntity(endpointKey: String): CachedPlinthStatusEntity = CachedPlinthStatusEntity(
    endpointKey = endpointKey,
    app = app,
    appVersion = appVersion,
    apiVersion = apiVersion,
    serverPort = serverPort,
    deviceTimeMillis = deviceTimeMillis,
    syncedAtElapsedRealtimeMillis = syncedAtElapsedRealtimeMillis,
    timezone = timezone,
    use24Hour = use24Hour,
    accentColor = accentColor,
    defaultSnoozeMinutes = defaultSnoozeMinutes,
    defaultVolumeRamp = defaultVolumeRamp,
    authRequired = authRequired,
    allFilesGranted = allFilesGranted,
    soundsFolder = soundsFolder,
    nextAlarmId = nextAlarm?.id,
    nextAlarmTriggerMillis = nextAlarm?.triggerMillis,
    nextAlarmIsSnooze = nextAlarm?.isSnooze,
    nextAlarmLabel = nextAlarm?.label
)
