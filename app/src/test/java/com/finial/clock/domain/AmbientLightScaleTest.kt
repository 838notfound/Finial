package com.finial.clock.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientLightScaleTest {

    @Test
    fun `lux steps are strictly increasing from 0 to 2000`() {
        assertEquals(0, AmbientLightScale.LUX_STEPS.first())
        assertEquals(2000, AmbientLightScale.LUX_STEPS.last())
        assertEquals(88, AmbientLightScale.LUX_STEPS.size)
        for (i in 1 until AmbientLightScale.LUX_STEPS.size) {
            assertTrue(AmbientLightScale.LUX_STEPS[i] > AmbientLightScale.LUX_STEPS[i - 1])
        }
    }

    @Test
    fun `slider index mapping clamps and snaps to nearest perceptual step`() {
        assertEquals(0, AmbientLightScale.luxToSliderIndex(-5.0))
        assertEquals(5, AmbientLightScale.sliderIndexToLux(AmbientLightScale.luxToSliderIndex(5)))
        assertEquals(15, AmbientLightScale.sliderIndexToLux(AmbientLightScale.luxToSliderIndex(15)))
        assertEquals(22, AmbientLightScale.sliderIndexToLux(AmbientLightScale.luxToSliderIndex(22.4)))
        assertEquals(2000, AmbientLightScale.sliderIndexToLux(AmbientLightScale.luxToSliderIndex(4000)))
    }

    @Test
    fun `luxToFraction is monotonic and bounded to 0 to 1`() {
        assertEquals(0f, AmbientLightScale.luxToFraction(0.0), 0.0001f)
        assertEquals(1f, AmbientLightScale.luxToFraction(2000.0), 0.0001f)
        assertEquals(1f, AmbientLightScale.luxToFraction(5000.0), 0.0001f)
        val low = AmbientLightScale.luxToFraction(5.0)
        val mid = AmbientLightScale.luxToFraction(15.0)
        val high = AmbientLightScale.luxToFraction(500.0)
        assertTrue(low > 0f && low < mid && mid < high && high < 1f)
    }

    @Test
    fun `formatLux formats null, low decimal, and integer readings`() {
        assertEquals("-- lx", AmbientLightScale.formatLux(null))
        assertEquals("0 lx", AmbientLightScale.formatLux(0.0))
        assertEquals("4.3 lx", AmbientLightScale.formatLux(4.3))
        assertEquals("12 lx", AmbientLightScale.formatLux(12.4))
        assertEquals("1500 lx", AmbientLightScale.formatLux(1500.0))
    }
}
