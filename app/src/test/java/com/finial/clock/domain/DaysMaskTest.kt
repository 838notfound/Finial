package com.finial.clock.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DaysMaskTest {

    @Test
    fun `monday first bit values match specification`() {
        assertEquals(1, Weekday.MON.bit)
        assertEquals(2, Weekday.TUE.bit)
        assertEquals(4, Weekday.WED.bit)
        assertEquals(8, Weekday.THU.bit)
        assertEquals(16, Weekday.FRI.bit)
        assertEquals(32, Weekday.SAT.bit)
        assertEquals(64, Weekday.SUN.bit)
        assertEquals(31, DaysMask.WEEKDAYS)
        assertEquals(96, DaysMask.WEEKENDS)
        assertEquals(127, DaysMask.EVERY_DAY)
    }

    @Test
    fun `days list takes precedence over daysMask on resolve`() {
        val resolved = DaysMask.resolveMask(
            days = listOf("mon", "Fri"),
            daysMask = DaysMask.WEEKENDS
        )
        assertEquals(Weekday.MON.bit or Weekday.FRI.bit, resolved)
        assertEquals(listOf("MON", "FRI"), DaysMask.toDaysList(resolved))
    }

    @Test
    fun `toggle and formatSummary cover presets and custom masks`() {
        assertEquals("Once", DaysMask.formatSummary(0))
        assertEquals("Weekdays", DaysMask.formatSummary(31))
        assertEquals("Weekends", DaysMask.formatSummary(96))
        assertEquals("Every day", DaysMask.formatSummary(127))

        val toggled = DaysMask.toggle(DaysMask.ONCE, Weekday.WED)
        assertTrue(DaysMask.contains(toggled, Weekday.WED))
        assertFalse(DaysMask.contains(toggled, Weekday.MON))
        assertEquals("Wed", DaysMask.formatSummary(toggled))
    }
}
