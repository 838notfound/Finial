package com.finial.clock.domain

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

object NextAlarmCalculator {

    /**
     * Computes the next occurrence in [zoneId] strictly after [nowMillis] for previewing
     * when a Plinth alarm schedule will trigger across DST transitions.
     */
    fun computeNextBaseOccurrenceMillis(
        hour: Int,
        minute: Int,
        daysMask: Int,
        nowMillis: Long,
        zoneId: ZoneId
    ): Long {
        require(hour in 0..23) { "hour must be 0..23, was $hour" }
        require(minute in 0..59) { "minute must be 0..59, was $minute" }
        val normalizedMask = daysMask and DaysMask.EVERY_DAY

        val nowZdt = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val targetTime = LocalTime.of(hour, minute)
        val startDate = nowZdt.toLocalDate()

        if (normalizedMask == DaysMask.ONCE) {
            val todayCandidate = ZonedDateTime.of(startDate, targetTime, zoneId)
                .toInstant()
                .toEpochMilli()
            if (todayCandidate > nowMillis) return todayCandidate
            return ZonedDateTime.of(startDate.plusDays(1), targetTime, zoneId)
                .toInstant()
                .toEpochMilli()
        }

        for (offset in 0L..7L) {
            val candidateDate = startDate.plusDays(offset)
            val weekday = Weekday.fromJavaDayOfWeek(candidateDate.dayOfWeek)
            if (DaysMask.contains(normalizedMask, weekday)) {
                val candidateMillis = ZonedDateTime.of(candidateDate, targetTime, zoneId)
                    .toInstant()
                    .toEpochMilli()
                if (candidateMillis > nowMillis) {
                    return candidateMillis
                }
            }
        }
        error("Unreachable: non-zero daysMask=$normalizedMask must match within 8 days")
    }

    fun formatCountdown(targetMillis: Long, nowMillis: Long): String {
        val diff = targetMillis - nowMillis
        if (diff <= 0L) return "Ringing now"
        val totalSeconds = (diff + 999L) / 1000L
        if (totalSeconds < 60L) {
            return "in ${totalSeconds}s"
        }
        val totalMinutes = (diff + 59_999L) / 60_000L
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val minutes = totalMinutes % 60
        return buildString {
            append("in ")
            if (days > 0) {
                append(days).append(if (days == 1L) " day" else " days")
                if (hours > 0) append(' ').append(hours).append(" hr")
            } else if (hours > 0) {
                append(hours).append(" hr")
                if (minutes > 0) append(' ').append(minutes).append(" min")
            } else {
                append(minutes).append(" min")
            }
        }
    }
}
