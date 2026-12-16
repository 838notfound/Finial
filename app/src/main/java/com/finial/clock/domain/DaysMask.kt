package com.finial.clock.domain

import java.time.DayOfWeek

/**
 * Monday-first weekday bitmask matching Plinth's `daysMask` and `days` contract.
 * Bit layout: MON=1, TUE=2, WED=4, THU=8, FRI=16, SAT=32, SUN=64.
 */
enum class Weekday(
    val code: String,
    val shortLabel: String,
    val bitIndex: Int,
    val javaDayOfWeek: DayOfWeek
) {
    MON("MON", "M", 0, DayOfWeek.MONDAY),
    TUE("TUE", "T", 1, DayOfWeek.TUESDAY),
    WED("WED", "W", 2, DayOfWeek.WEDNESDAY),
    THU("THU", "T", 3, DayOfWeek.THURSDAY),
    FRI("FRI", "F", 4, DayOfWeek.FRIDAY),
    SAT("SAT", "S", 5, DayOfWeek.SATURDAY),
    SUN("SUN", "S", 6, DayOfWeek.SUNDAY);

    val bit: Int get() = 1 shl bitIndex

    companion object {
        fun fromCode(code: String): Weekday? {
            val normalized = code.trim().uppercase()
            return entries.firstOrNull { it.code == normalized }
        }

        fun fromJavaDayOfWeek(dayOfWeek: DayOfWeek): Weekday {
            return entries.first { it.javaDayOfWeek == dayOfWeek }
        }
    }
}

object DaysMask {
    const val ONCE = 0
    const val WEEKDAYS = 31   // MON..FRI (1+2+4+8+16)
    const val WEEKENDS = 96   // SAT+SUN (32+64)
    const val EVERY_DAY = 127 // MON..SUN

    fun contains(mask: Int, day: Weekday): Boolean = (mask and day.bit) != 0

    fun toggle(mask: Int, day: Weekday): Int = (mask xor day.bit) and EVERY_DAY

    fun toDaysList(mask: Int): List<String> {
        val masked = mask and EVERY_DAY
        return Weekday.entries.filter { (masked and it.bit) != 0 }.map { it.code }
    }

    fun fromDaysList(days: List<String>): Int {
        var mask = 0
        for (raw in days) {
            val day = Weekday.fromCode(raw)
                ?: throw IllegalArgumentException("Invalid weekday code: '$raw'")
            mask = mask or day.bit
        }
        return mask
    }

    /**
     * Implements Plinth's write precedence: if `days` is non-null, it takes precedence over `daysMask`.
     */
    fun resolveMask(days: List<String>?, daysMask: Int?): Int {
        if (days != null) return fromDaysList(days)
        val raw = daysMask ?: ONCE
        require(raw in ONCE..EVERY_DAY) { "daysMask must be in 0..127, was $raw" }
        return raw
    }

    fun formatSummary(mask: Int): String {
        val normalized = mask and EVERY_DAY
        return when (normalized) {
            ONCE -> "Once"
            WEEKDAYS -> "Weekdays"
            WEEKENDS -> "Weekends"
            EVERY_DAY -> "Every day"
            else -> Weekday.entries
                .filter { (normalized and it.bit) != 0 }
                .joinToString(", ") {
                    it.code.lowercase().replaceFirstChar(Char::uppercase)
                }
        }
    }
}
