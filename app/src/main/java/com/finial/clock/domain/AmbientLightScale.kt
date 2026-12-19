package com.finial.clock.domain

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Non-linear perceptual lux scale matching Plinth's Web UI and native calibration sliders.
 * Provides fine 1 lx steps in dark bedrooms (0..20 lx) and coarser steps up to 2000 lx.
 */
object AmbientLightScale {
    val LUX_STEPS: List<Int> = buildList {
        for (v in 0..20) add(v)
        for (v in 22..50 step 2) add(v)
        for (v in 55..100 step 5) add(v)
        for (v in 110..200 step 10) add(v)
        for (v in 225..500 step 25) add(v)
        for (v in 550..1000 step 50) add(v)
        for (v in 1100..2000 step 100) add(v)
    }

    val maxSliderIndex: Int = LUX_STEPS.lastIndex

    fun luxToSliderIndex(lux: Double): Int {
        val safe = lux.coerceAtLeast(0.0)
        var bestIdx = 0
        var bestDiff = abs(LUX_STEPS[0] - safe)
        for (i in 1..LUX_STEPS.lastIndex) {
            val diff = abs(LUX_STEPS[i] - safe)
            if (diff < bestDiff) {
                bestDiff = diff
                bestIdx = i
            }
        }
        return bestIdx
    }

    fun luxToSliderIndex(lux: Int): Int = luxToSliderIndex(lux.toDouble())

    fun sliderIndexToLux(index: Int): Int = LUX_STEPS[index.coerceIn(0, LUX_STEPS.lastIndex)]

    fun luxToFraction(lux: Double): Float {
        val safe = lux.coerceAtLeast(0.0)
        if (safe <= 0.0) return 0f
        val maxLux = LUX_STEPS.last().toDouble()
        if (safe >= maxLux) return 1f
        val last = LUX_STEPS.lastIndex.toFloat()
        for (i in 0 until LUX_STEPS.lastIndex) {
            val lo = LUX_STEPS[i].toDouble()
            val hi = LUX_STEPS[i + 1].toDouble()
            if (safe in lo..hi) {
                val seg = if (hi > lo) (safe - lo) / (hi - lo) else 0.0
                return ((i + seg) / last).toFloat().coerceIn(0f, 1f)
            }
        }
        return 1f
    }

    fun formatLux(lux: Double?): String {
        if (lux == null) return "-- lx"
        val safe = lux.coerceAtLeast(0.0)
        return if (safe < 10.0 && abs(safe - safe.roundToInt()) >= 0.05) {
            String.format(Locale.US, "%.1f lx", safe)
        } else {
            "${safe.roundToInt()} lx"
        }
    }
}
