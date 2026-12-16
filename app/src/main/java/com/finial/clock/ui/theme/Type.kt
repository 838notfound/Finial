package com.finial.clock.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val DefaultTypography = Typography(fontFamily = FontFamily.SansSerif)

val FinialTypography = DefaultTypography.copy(
    displayLargeEmphasized = DefaultTypography.displayLargeEmphasized.copy(
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-1.5).sp
    ),
    displayMediumEmphasized = DefaultTypography.displayMediumEmphasized.copy(
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.75).sp
    ),
    displaySmallEmphasized = DefaultTypography.displaySmallEmphasized.copy(
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.4).sp
    ),
    headlineLargeEmphasized = DefaultTypography.headlineLargeEmphasized.copy(
        fontWeight = FontWeight.SemiBold
    ),
    headlineMediumEmphasized = DefaultTypography.headlineMediumEmphasized.copy(
        fontWeight = FontWeight.SemiBold
    ),
    titleLargeEmphasized = DefaultTypography.titleLargeEmphasized.copy(
        fontWeight = FontWeight.SemiBold
    ),
    titleMediumEmphasized = DefaultTypography.titleMediumEmphasized.copy(
        fontWeight = FontWeight.SemiBold
    ),
    labelLargeEmphasized = DefaultTypography.labelLargeEmphasized.copy(
        fontWeight = FontWeight.SemiBold
    )
)

fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")
