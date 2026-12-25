package com.finial.clock.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.finial.clock.domain.DaysMask
import com.finial.clock.domain.Weekday
import com.finial.clock.ui.theme.tabular
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val MAX_SKIPPED_DATES = 365
private val DAY_HEADERS = listOf("M", "T", "W", "T", "F", "S", "S")

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AlarmSkipDatesDialog(
    alarmLabel: String,
    alarmTimeText: String,
    daysMask: Int,
    today: LocalDate,
    alarmHour: Int,
    alarmMinute: Int,
    currentTime: LocalTime,
    initialSkippedDates: List<String>,
    onDismissRequest: () -> Unit,
    onConfirm: (List<String>) -> Unit
) {
    val locale = LocalLocale.current.platformLocale
    val monthFormatter = remember(locale) { DateTimeFormatter.ofPattern("MMMM yyyy", locale) }
    val shortDateFormatter = remember(locale) { DateTimeFormatter.ofPattern("MMM d", locale) }

    val initialSet = remember(initialSkippedDates, today) {
        initialSkippedDates
            .mapNotNull { raw -> runCatching { LocalDate.parse(raw.trim()) }.getOrNull() }
            .filter { !it.isBefore(today) }
            .toSet()
    }
    var selectedDates by remember { mutableStateOf(initialSet) }
    val minMonth = remember(today) { YearMonth.from(today) }
    val maxMonth = remember(minMonth) { minMonth.plusMonths(12) }
    var visibleMonth by remember(initialSet, minMonth) {
        val earliest = initialSet.minOrNull()?.let { YearMonth.from(it) }
        mutableStateOf(
            if (earliest != null && !earliest.isBefore(minMonth) && !earliest.isAfter(maxMonth)) {
                earliest
            } else {
                minMonth
            }
        )
    }

    val errorContainerColor = MaterialTheme.colorScheme.errorContainer
    val onErrorContainerColor = MaterialTheme.colorScheme.onErrorContainer
    val primaryColor = MaterialTheme.colorScheme.primary
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariantColor = MaterialTheme.colorScheme.onSurfaceVariant

    val startDateForPresets = remember(today, alarmHour, alarmMinute, currentTime) {
        val alarmMinuteOfDay = alarmHour.coerceIn(0, 23) * 60 + alarmMinute.coerceIn(0, 59)
        val nowMinuteOfDay = currentTime.hour * 60 + currentTime.minute
        if (alarmMinuteOfDay > nowMinuteOfDay) today else today.plusDays(1)
    }

    fun applyNextOccurrencesPreset(count: Int) {
        val picked = collectNextScheduledDates(
            startDate = startDateForPresets,
            daysMask = daysMask,
            targetCount = count
        )
        selectedDates = picked.take(MAX_SKIPPED_DATES).toSet()
        picked.firstOrNull()?.let { first ->
            val ym = YearMonth.from(first)
            if (!ym.isBefore(minMonth) && !ym.isAfter(maxMonth)) visibleMonth = ym
        }
    }

    fun applyNextDaysPreset(daysSpan: Int) {
        val picked = linkedSetOf<LocalDate>()
        var cursor = startDateForPresets
        repeat(daysSpan) {
            if (daysMask == DaysMask.ONCE || isDateScheduledForMask(cursor, daysMask)) {
                picked.add(cursor)
            }
            cursor = cursor.plusDays(1)
        }
        selectedDates = picked.take(MAX_SKIPPED_DATES).toSet()
        picked.firstOrNull()?.let { first ->
            val ym = YearMonth.from(first)
            if (!ym.isBefore(minMonth) && !ym.isAfter(maxMonth)) visibleMonth = ym
        }
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        icon = {
            Icon(
                imageVector = Icons.Rounded.EventBusy,
                contentDescription = null
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Skip or delay dates",
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "$alarmTimeText · ${alarmLabel.ifBlank { "Alarm" }}",
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Select dates when Plinth should skip this alarm without turning it off.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Quick preset actions
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    AssistChip(
                        onClick = { applyNextOccurrencesPreset(1) },
                        label = { Text("Next 1") }
                    )
                    AssistChip(
                        onClick = { applyNextOccurrencesPreset(2) },
                        label = { Text("Next 2") }
                    )
                    AssistChip(
                        onClick = { applyNextOccurrencesPreset(3) },
                        label = { Text("Next 3") }
                    )
                    AssistChip(
                        onClick = { applyNextDaysPreset(7) },
                        label = { Text("Next 7d") }
                    )
                    if (selectedDates.isNotEmpty()) {
                        AssistChip(
                            onClick = { selectedDates = emptySet() },
                            label = { Text("Clear") }
                        )
                    }
                }

                // Month navigation bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { visibleMonth = visibleMonth.minusMonths(1) },
                        enabled = visibleMonth.isAfter(minMonth),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronLeft,
                            contentDescription = "Previous month"
                        )
                    }
                    Text(
                        text = visibleMonth.format(monthFormatter),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(
                        onClick = { visibleMonth = visibleMonth.plusMonths(1) },
                        enabled = visibleMonth.isBefore(maxMonth),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Next month"
                        )
                    }
                }

                // Monday-first weekday labels
                Row(modifier = Modifier.fillMaxWidth()) {
                    DAY_HEADERS.forEach { letter ->
                        Text(
                            text = letter,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Month day grid
                val firstDayOfMonth = visibleMonth.atDay(1)
                val leadingEmpty = firstDayOfMonth.dayOfWeek.value - 1 // Monday = 1 -> 0
                val daysInMonth = visibleMonth.lengthOfMonth()
                val totalCells = leadingEmpty + daysInMonth
                val rowCount = (totalCells + 6) / 7

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    for (row in 0 until rowCount) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (col in 0 until 7) {
                                val cellIndex = row * 7 + col
                                val dayNum = cellIndex - leadingEmpty + 1
                                if (dayNum !in 1..daysInMonth) {
                                    Spacer(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                    )
                                } else {
                                    val date = visibleMonth.atDay(dayNum)
                                    val isPast = date.isBefore(today)
                                    val isToday = date == today
                                    val isSelected = date in selectedDates
                                    val isScheduled = daysMask != DaysMask.ONCE &&
                                        isDateScheduledForMask(date, daysMask)
                                    val canAdd = isSelected || selectedDates.size < MAX_SKIPPED_DATES

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .padding(2.dp)
                                            .graphicsLayer {
                                                shape = CircleShape
                                                clip = true
                                                alpha = if (isPast) 0.35f else 1f
                                            }
                                            .drawBehind {
                                                val radius = size.minDimension / 2f
                                                if (isSelected) {
                                                    drawCircle(
                                                        color = errorContainerColor,
                                                        radius = radius
                                                    )
                                                } else if (isToday) {
                                                    drawCircle(
                                                        color = primaryColor,
                                                        radius = radius - 1.dp.toPx(),
                                                        style = Stroke(width = 1.5.dp.toPx())
                                                    )
                                                }
                                                if (isScheduled && !isPast) {
                                                    drawCircle(
                                                        color = if (isSelected) {
                                                            onErrorContainerColor
                                                        } else {
                                                            primaryColor
                                                        },
                                                        radius = 2.dp.toPx(),
                                                        center = Offset(
                                                            x = size.width / 2f,
                                                            y = size.height - 5.dp.toPx()
                                                        )
                                                    )
                                                }
                                            }
                                            .clickable(enabled = !isPast && canAdd) {
                                                selectedDates = if (isSelected) {
                                                    selectedDates - date
                                                } else {
                                                    selectedDates + date
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = dayNum.toString(),
                                            style = MaterialTheme.typography.labelMedium.tabular().copy(
                                                fontWeight = if (isSelected || isToday) {
                                                    FontWeight.SemiBold
                                                } else {
                                                    FontWeight.Normal
                                                }
                                            ),
                                            color = when {
                                                isSelected -> onErrorContainerColor
                                                isToday -> primaryColor
                                                isScheduled || daysMask == DaysMask.ONCE -> onSurfaceColor
                                                else -> onSurfaceVariantColor
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Selection summary pill
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (selectedDates.isEmpty()) {
                                "No dates skipped"
                            } else {
                                "Skipping ${formatSkippedDatesPreview(selectedDates, shortDateFormatter)}"
                            },
                            style = MaterialTheme.typography.labelLargeEmphasized.tabular(),
                            color = if (selectedDates.isEmpty()) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                        Text(
                            text = "${selectedDates.size}/$MAX_SKIPPED_DATES dates selected · past dates auto-prune on Plinth",
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text("Cancel")
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val isoDates = selectedDates
                        .filter { !it.isBefore(today) }
                        .sorted()
                        .map { it.toString() }
                    onConfirm(isoDates)
                }
            ) {
                Text("Apply")
            }
        }
    )
}

private fun isDateScheduledForMask(date: LocalDate, daysMask: Int): Boolean {
    return DaysMask.contains(daysMask, Weekday.fromJavaDayOfWeek(date.dayOfWeek))
}

private fun collectNextScheduledDates(
    startDate: LocalDate,
    daysMask: Int,
    targetCount: Int
): List<LocalDate> {
    if (targetCount <= 0) return emptyList()
    val results = mutableListOf<LocalDate>()
    var cursor = startDate
    var scanned = 0
    while (results.size < targetCount && scanned < 400) {
        if (daysMask == DaysMask.ONCE || isDateScheduledForMask(cursor, daysMask)) {
            results.add(cursor)
        }
        cursor = cursor.plusDays(1)
        scanned++
    }
    return results
}

private fun formatSkippedDatesPreview(
    dates: Set<LocalDate>,
    formatter: DateTimeFormatter
): String {
    val sorted = dates.sorted()
    if (sorted.isEmpty()) return ""
    if (sorted.size == 1) return sorted.first().format(formatter)

    // Compress contiguous spans into compact ranges (matching Plinth summary format)
    val ranges = mutableListOf<String>()
    var rangeStart = sorted.first()
    var rangeEnd = sorted.first()
    for (idx in 1 until sorted.size) {
        val current = sorted[idx]
        if (current == rangeEnd.plusDays(1)) {
            rangeEnd = current
        } else {
            ranges.add(formatSpan(rangeStart, rangeEnd, formatter))
            rangeStart = current
            rangeEnd = current
        }
    }
    ranges.add(formatSpan(rangeStart, rangeEnd, formatter))

    return if (ranges.size <= 3) {
        ranges.joinToString(", ")
    } else {
        ranges.take(2).joinToString(", ") + ", +${ranges.size - 2} more"
    }
}

private fun formatSpan(
    start: LocalDate,
    end: LocalDate,
    formatter: DateTimeFormatter
): String {
    return if (start == end) {
        start.format(formatter)
    } else {
        "${start.format(formatter)}\u2013${end.format(formatter)}"
    }
}
