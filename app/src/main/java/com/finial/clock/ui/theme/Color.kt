package com.finial.clock.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.ui.graphics.Color

// Cohesive editorial sage-slate and warm terracotta tonal dark fallback (Material3 1.5.0 provides expressiveLightColorScheme() only for light fallback)
private val SagePrimaryDark = Color(0xFF93CCB8)
private val SageOnPrimaryDark = Color(0xFF00382C)
private val SagePrimaryContainerDark = Color(0xFF064B3C)
private val SageOnPrimaryContainerDark = Color(0xFFAFE8D4)

private val SlateSecondaryDark = Color(0xFFB1CCC2)
private val SlateOnSecondaryDark = Color(0xFF1D352E)
private val SlateSecondaryContainerDark = Color(0xFF344B44)
private val SlateOnSecondaryContainerDark = Color(0xFFCDE8DE)

private val TerracottaTertiaryDark = Color(0xFFF8BA8F)
private val TerracottaOnTertiaryDark = Color(0xFF4D2707)
private val TerracottaTertiaryContainerDark = Color(0xFF673C1C)
private val TerracottaOnTertiaryContainerDark = Color(0xFFFFDCC4)

private val ErrorDark = Color(0xFFFFB4AB)
private val OnErrorDark = Color(0xFF690005)
private val ErrorContainerDark = Color(0xFF93000A)
private val OnErrorContainerDark = Color(0xFFFFDAD6)

private val SurfaceDark = Color(0xFF0F1512)
private val OnSurfaceDark = Color(0xFFDFE4E0)
private val SurfaceVariantDark = Color(0xFF3F4944)
private val OnSurfaceVariantDark = Color(0xFFBFC9C3)
private val OutlineDark = Color(0xFF89938E)
private val OutlineVariantDark = Color(0xFF3F4944)
private val SurfaceContainerLowestDark = Color(0xFF0A0F0D)
private val SurfaceContainerLowDark = Color(0xFF171D1A)
private val SurfaceContainerDark = Color(0xFF1B211E)
private val SurfaceContainerHighDark = Color(0xFF252B28)
private val SurfaceContainerHighestDark = Color(0xFF303633)

val FinialExpressiveLightFallback = expressiveLightColorScheme()

val FinialBrandDarkColorScheme = darkColorScheme(
    primary = SagePrimaryDark,
    onPrimary = SageOnPrimaryDark,
    primaryContainer = SagePrimaryContainerDark,
    onPrimaryContainer = SageOnPrimaryContainerDark,
    secondary = SlateSecondaryDark,
    onSecondary = SlateOnSecondaryDark,
    secondaryContainer = SlateSecondaryContainerDark,
    onSecondaryContainer = SlateOnSecondaryContainerDark,
    tertiary = TerracottaTertiaryDark,
    onTertiary = TerracottaOnTertiaryDark,
    tertiaryContainer = TerracottaTertiaryContainerDark,
    onTertiaryContainer = TerracottaOnTertiaryContainerDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = SurfaceDark,
    onBackground = OnSurfaceDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark
)
