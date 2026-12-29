package com.finial.clock.domain

import androidx.compose.runtime.Immutable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Immutable
data class PlinthFontAxisSpec(
    val tag: String,
    val label: String,
    val min: Float,
    val max: Float,
    val defaultValue: Float,
    val step: Float,
    val isToggle: Boolean = false
) {
    fun clamp(raw: Float): Float {
        if (raw.isNaN() || raw.isInfinite()) return defaultValue
        val bounded = raw.coerceIn(min, max)
        if (isToggle) return if (bounded >= 0.5f) 1f else 0f
        if (step <= 0f) return bounded
        val snapped = (bounded / step).roundToInt() * step
        return snapped.coerceIn(min, max)
    }

    fun formatNumeric(value: Float): String {
        val v = clamp(value)
        val rounded = v.roundToInt().toFloat()
        return if (abs(v - rounded) < 0.01f) {
            rounded.toInt().toString()
        } else {
            String.format(Locale.US, "%.1f", v)
        }
    }
}

/**
 * OpenType variable font axis definitions matching Plinth v2.0.0's `ClockVariableFontSpec`.
 * Used as fallback descriptors when older servers omit `clock.supportedFontAxes` and for
 * client-side PATCH validation.
 */
object ClockVariableFontSpec {

    val GOOGLE_SANS_FLEX_AXES: List<PlinthFontAxisSpec> = listOf(
        PlinthFontAxisSpec("wght", "Weight", 1f, 1000f, 300f, 5f),
        PlinthFontAxisSpec("wdth", "Width", 25f, 151f, 100f, 1f),
        PlinthFontAxisSpec("opsz", "Optical size", 1f, 144f, 144f, 1f),
        PlinthFontAxisSpec("ROND", "Roundness", 0f, 100f, 0f, 1f),
        PlinthFontAxisSpec("slnt", "Slant", -10f, 0f, 0f, 0.5f)
    )

    val ROBOTO_AXES: List<PlinthFontAxisSpec> = listOf(
        PlinthFontAxisSpec("wght", "Weight", 100f, 900f, 100f, 10f),
        PlinthFontAxisSpec("wdth", "Width", 75f, 100f, 100f, 1f),
        PlinthFontAxisSpec("ital", "Italic", 0f, 1f, 0f, 1f, isToggle = true)
    )

    val INTER_AXES: List<PlinthFontAxisSpec> = listOf(
        PlinthFontAxisSpec("wght", "Weight", 100f, 900f, 300f, 10f),
        PlinthFontAxisSpec("opsz", "Optical size", 14f, 32f, 32f, 1f),
        PlinthFontAxisSpec("ital", "Italic", 0f, 1f, 0f, 1f, isToggle = true)
    )

    val MONTSERRAT_AXES: List<PlinthFontAxisSpec> = listOf(
        PlinthFontAxisSpec("wght", "Weight", 100f, 900f, 300f, 10f),
        PlinthFontAxisSpec("ital", "Italic", 0f, 1f, 0f, 1f, isToggle = true)
    )

    val VARIABLE_FONT_KEYS: List<String> = listOf("default", "google_sans_flex", "inter", "montserrat")

    fun axesFor(fontKey: String): List<PlinthFontAxisSpec> = when (fontKey.trim().lowercase(Locale.US)) {
        "default" -> ROBOTO_AXES
        "google_sans_flex" -> GOOGLE_SANS_FLEX_AXES
        "inter" -> INTER_AXES
        "montserrat" -> MONTSERRAT_AXES
        else -> emptyList()
    }

    fun defaultValuesFor(axes: List<PlinthFontAxisSpec>): Map<String, Float> {
        if (axes.isEmpty()) return emptyMap()
        val out = LinkedHashMap<String, Float>(axes.size)
        for (axis in axes) {
            out[axis.tag] = axis.defaultValue
        }
        return out
    }

    fun hasCustomValues(axes: List<PlinthFontAxisSpec>, overrides: Map<String, Float>?): Boolean {
        if (axes.isEmpty() || overrides.isNullOrEmpty()) return false
        for (axis in axes) {
            val raw = overrides[axis.tag] ?: continue
            if (abs(axis.clamp(raw) - axis.defaultValue) >= 0.01f) return true
        }
        return false
    }
}
