package com.finial.clock.ui.components

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class FormattedTimeParts(
    val digits: String,
    val amPm: String?
)

fun formatHourMinuteParts(hour: Int, minute: Int, use24Hour: Boolean): FormattedTimeParts {
    val localTime = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    return if (use24Hour) {
        FormattedTimeParts(
            digits = localTime.format(DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())),
            amPm = null
        )
    } else {
        FormattedTimeParts(
            digits = localTime.format(DateTimeFormatter.ofPattern("h:mm", Locale.getDefault())),
            amPm = localTime.format(DateTimeFormatter.ofPattern("a", Locale.getDefault()))
        )
    }
}

fun formatEpochParts(
    epochMillis: Long,
    zoneId: ZoneId,
    use24Hour: Boolean,
    includeSeconds: Boolean = false
): FormattedTimeParts {
    val zdt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
    val digitsPattern = when {
        use24Hour && includeSeconds -> "HH:mm:ss"
        use24Hour -> "HH:mm"
        includeSeconds -> "h:mm:ss"
        else -> "h:mm"
    }
    return FormattedTimeParts(
        digits = zdt.format(DateTimeFormatter.ofPattern(digitsPattern, Locale.getDefault())),
        amPm = if (use24Hour) null else zdt.format(DateTimeFormatter.ofPattern("a", Locale.getDefault()))
    )
}
