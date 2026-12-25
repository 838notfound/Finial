package com.finial.clock.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId

data class AlarmEditorInitialData(
    val isEditing: Boolean,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean,
    val daysMask: Int,
    val label: String,
    val ringtoneUri: String?,
    val ringtoneTitle: String? = null,
    val vibrate: Boolean,
    val snoozeMinutes: Int,
    val volumeRamp: Boolean,
    val skippedDates: List<String> = emptyList(),
    val skippedSummary: String = ""
)

data class AlarmEditorResult(
    val hour: Int,
    val minute: Int,
    val enabled: Boolean,
    val daysMask: Int,
    val label: String,
    val ringtoneUri: String? = null,
    val vibrate: Boolean,
    val snoozeMinutes: Int,
    val volumeRamp: Boolean,
    val skippedDates: List<String> = emptyList()
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AlarmEditorSheet(
    initial: AlarmEditorInitialData,
    use24Hour: Boolean,
    plinthZone: ZoneId = ZoneId.systemDefault(),
    referenceNowMillis: Long = System.currentTimeMillis(),
    onDismissRequest: () -> Unit,
    onSave: (AlarmEditorResult) -> Unit,
    onOpenSoundPicker: ((AlarmEditorInitialData) -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    val timePickerState = rememberTimePickerState(
        initialHour = initial.hour.coerceIn(0, 23),
        initialMinute = initial.minute.coerceIn(0, 59),
        is24Hour = use24Hour
    )
    var showDialPicker by rememberSaveable { mutableStateOf(true) }
    var daysMask by rememberSaveable { mutableIntStateOf(initial.daysMask) }
    var label by rememberSaveable { mutableStateOf(initial.label) }
    var vibrate by rememberSaveable { mutableStateOf(initial.vibrate) }
    var snoozeMinutes by rememberSaveable { mutableIntStateOf(initial.snoozeMinutes.coerceIn(1, 60)) }
    var volumeRamp by rememberSaveable { mutableStateOf(initial.volumeRamp) }
    var skippedDates by rememberSaveable { mutableStateOf(ArrayList(initial.skippedDates)) }
    var showSkipDatesDialog by remember { mutableStateOf(false) }
    var splitMenuExpanded by remember { mutableStateOf(false) }

    fun buildDraft(): AlarmEditorInitialData = initial.copy(
        hour = timePickerState.hour,
        minute = timePickerState.minute,
        daysMask = daysMask,
        label = label.trim().take(80),
        vibrate = vibrate,
        snoozeMinutes = snoozeMinutes.coerceIn(1, 60),
        volumeRamp = volumeRamp,
        skippedDates = skippedDates.toList()
    )

    fun buildResult(enabledOverride: Boolean): AlarmEditorResult = AlarmEditorResult(
        hour = timePickerState.hour,
        minute = timePickerState.minute,
        enabled = enabledOverride,
        daysMask = daysMask,
        label = label.trim().take(80),
        ringtoneUri = initial.ringtoneUri,
        vibrate = vibrate,
        snoozeMinutes = snoozeMinutes.coerceIn(1, 60),
        volumeRamp = volumeRamp,
        skippedDates = skippedDates.toList()
    )

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (initial.isEditing) "Edit Plinth alarm" else "New Plinth alarm",
                        style = MaterialTheme.typography.headlineSmallEmphasized
                    )
                    Text(
                        text = "Scheduled directly on your Plinth desk clock",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { showDialPicker = !showDialPicker },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (showDialPicker) Icons.Rounded.Keyboard else Icons.Rounded.AccessTime,
                        contentDescription = if (showDialPicker) "Switch to keyboard time input" else "Switch to clock dial"
                    )
                }
            }

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (showDialPicker) {
                    TimePicker(state = timePickerState)
                } else {
                    TimeInput(state = timePickerState)
                }
            }

            OutlinedTextField(
                value = label,
                onValueChange = { if (it.length <= 80) label = it },
                label = { Text("Label") },
                placeholder = { Text("Alarm") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                supportingText = {
                    if (label.length >= 60) {
                        Text("${label.length}/80")
                    }
                }
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Repeat",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                WeekdaySelector(
                    daysMask = daysMask,
                    onDaysMaskChange = { daysMask = it }
                )
            }

            // Plinth alarm sound selector opening dedicated AlarmSoundsScreen (§8B)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (onOpenSoundPicker != null) {
                            Modifier.clickable { onOpenSoundPicker(buildDraft()) }
                        } else {
                            Modifier
                        }
                    ),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Alarm sound",
                            style = MaterialTheme.typography.titleSmall
                        )
                        val desc = initial.ringtoneTitle?.trim()?.ifEmpty { null } ?: when {
                            initial.ringtoneUri == null -> "Default alarm sound"
                            initial.ringtoneUri.isEmpty() -> "Silent"
                            else -> "Custom Plinth ringtone"
                        }
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (onOpenSoundPicker != null) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Choose or upload alarm sound",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Skip / delay dates override (Plinth v1.3.4)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showSkipDatesDialog = true },
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EventBusy,
                        contentDescription = null,
                        tint = if (skippedDates.isNotEmpty()) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Skip or delay dates",
                            style = MaterialTheme.typography.titleSmall
                        )
                        val skipDesc = when {
                            skippedDates.isEmpty() -> "No dates skipped"
                            skippedDates == initial.skippedDates && initial.skippedSummary.isNotBlank() ->
                                "Skipping: ${initial.skippedSummary}"
                            skippedDates.size == 1 -> "Skipping ${skippedDates.first()}"
                            else -> "Skipping ${skippedDates.size} dates"
                        }
                        Text(
                            text = skipDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (skippedDates.isNotEmpty()) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Choose dates to skip",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingSwitchRow(
                        icon = Icons.Rounded.Vibration,
                        title = "Vibrate on Plinth",
                        subtitle = "Enable haptics on the Plinth device",
                        checked = vibrate,
                        onCheckedChange = { vibrate = it }
                    )
                    SettingSwitchRow(
                        icon = Icons.Rounded.GraphicEq,
                        title = "Gradual volume ramp",
                        subtitle = "30-second fade-in on Plinth",
                        checked = volumeRamp,
                        onCheckedChange = { volumeRamp = it }
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Snooze,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Snooze duration · ${snoozeMinutes}m",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ConnectedOptionGroup(
                    options = listOf(5, 9, 10, 15, 20).map { it to "${it}m" },
                    selected = snoozeMinutes,
                    onSelect = { snoozeMinutes = it }
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterEnd
            ) {
                SplitButtonLayout(
                    leadingButton = {
                        SplitButtonDefaults.LeadingButton(
                            onClick = { onSave(buildResult(enabledOverride = true)) }
                        ) {
                            Text(
                                text = if (initial.isEditing) "Save & arm on Plinth" else "Create on Plinth",
                                style = MaterialTheme.typography.labelLargeEmphasized
                            )
                        }
                    },
                    trailingButton = {
                        SplitButtonDefaults.TrailingButton(
                            checked = splitMenuExpanded,
                            onCheckedChange = { splitMenuExpanded = it }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = "More save options"
                            )
                        }
                        DropdownMenu(
                            expanded = splitMenuExpanded,
                            onDismissRequest = { splitMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Save disabled") },
                                onClick = {
                                    splitMenuExpanded = false
                                    onSave(buildResult(enabledOverride = false))
                                }
                            )
                            if (onDelete != null && initial.isEditing) {
                                DropdownMenuItem(
                                    text = { Text("Delete from Plinth") },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                                    onClick = {
                                        splitMenuExpanded = false
                                        onDelete()
                                    }
                                )
                            }
                        }
                    }
                )
            }
        }
    }

    if (showSkipDatesDialog) {
        val nowZoned = Instant.ofEpochMilli(referenceNowMillis).atZone(plinthZone)
        val timeParts = formatHourMinuteParts(timePickerState.hour, timePickerState.minute, use24Hour)
        val timeText = "${timeParts.digits}${timeParts.amPm?.let { " $it" } ?: ""}"
        AlarmSkipDatesDialog(
            alarmLabel = label.trim().ifEmpty { "Alarm" },
            alarmTimeText = timeText,
            daysMask = daysMask,
            today = nowZoned.toLocalDate(),
            alarmHour = timePickerState.hour,
            alarmMinute = timePickerState.minute,
            currentTime = nowZoned.toLocalTime(),
            initialSkippedDates = skippedDates,
            onDismissRequest = { showSkipDatesDialog = false },
            onConfirm = { picked ->
                skippedDates = ArrayList(picked)
                showSkipDatesDialog = false
            }
        )
    }
}

@Composable
private fun SettingSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
