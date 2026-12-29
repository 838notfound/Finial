package com.finial.clock.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockVariableFontSpecTest {

    @Test
    fun `axesFor exposes exact Plinth v2 variable font definitions`() {
        assertEquals(
            listOf("wght", "wdth", "opsz", "ROND", "slnt"),
            ClockVariableFontSpec.axesFor("google_sans_flex").map { it.tag }
        )
        assertEquals(
            listOf("wght", "wdth", "ital"),
            ClockVariableFontSpec.axesFor("default").map { it.tag }
        )
        assertEquals(
            listOf("wght", "opsz", "ital"),
            ClockVariableFontSpec.axesFor("inter").map { it.tag }
        )
        assertEquals(
            listOf("wght", "ital"),
            ClockVariableFontSpec.axesFor("montserrat").map { it.tag }
        )
        assertTrue(ClockVariableFontSpec.axesFor("rubik").isEmpty())
    }

    @Test
    fun `clamp snaps to step, bounds range, and handles toggles and NaN`() {
        val gsf = ClockVariableFontSpec.axesFor("google_sans_flex").associateBy { it.tag }
        assertEquals(305f, gsf.getValue("wght").clamp(304f), 0.001f)
        assertEquals(1000f, gsf.getValue("wght").clamp(1500f), 0.001f)
        assertEquals(-2.5f, gsf.getValue("slnt").clamp(-2.3f), 0.001f)
        assertEquals("-2.5", gsf.getValue("slnt").formatNumeric(-2.5f))
        assertEquals("300", gsf.getValue("wght").formatNumeric(Float.NaN))

        val ital = ClockVariableFontSpec.axesFor("montserrat").first { it.tag == "ital" }
        assertEquals(1f, ital.clamp(0.8f), 0.001f)
        assertEquals(0f, ital.clamp(0.2f), 0.001f)
    }

    @Test
    fun `hasCustomValues ignores defaults and detects overrides`() {
        val axes = ClockVariableFontSpec.axesFor("google_sans_flex")
        val defaults = ClockVariableFontSpec.defaultValuesFor(axes)
        assertFalse(ClockVariableFontSpec.hasCustomValues(axes, emptyMap()))
        assertFalse(ClockVariableFontSpec.hasCustomValues(axes, defaults))
        assertTrue(ClockVariableFontSpec.hasCustomValues(axes, defaults + ("ROND" to 50f)))
    }
}
