package com.finial.clock.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// Cohesive editorial sage-slate and warm terracotta tonal palette (inspired by Google Clock / Pixel)
private val SagePrimaryLight = Color(0xFF285E4F)
private val SageOnPrimaryLight = Color(0xFFFFFFFF)
private val SagePrimaryContainerLight = Color(0xFFAFE8D4)
private val SageOnPrimaryContainerLight = Color(0xFF002019)

private val SlateSecondaryLight = Color(0xFF4B635B)
private val SlateOnSecondaryLight = Color(0xFFFFFFFF)
private val SlateSecondaryContainerLight = Color(0xFFCDE8DE)
private val SlateOnSecondaryContainerLight = Color(0xFF082019)

private val TerracottaTertiaryLight = Color(0xFF835431)
private val TerracottaOnTertiaryLight = Color(0xFFFFFFFF)
private val TerracottaTertiaryContainerLight = Color(0xFFFFDCC4)
private val TerracottaOnTertiaryContainerLight = Color(0xFF2F1400)

private val ErrorLight = Color(0xFFBA1A1A)
private val OnErrorLight = Color(0xFFFFFFFF)
private val ErrorContainerLight = Color(0xFFFFDAD6)
private val OnErrorContainerLight = Color(0xFF410002)

private val SurfaceLight = Color(0xFFF6FAF7)
private val OnSurfaceLight = Color(0xFF171D1A)
private val SurfaceVariantLight = Color(0xFFDBE5DF)
private val OnSurfaceVariantLight = Color(0xFF3F4944)
private val OutlineLight = Color(0xFF707974)
private val OutlineVariantLight = Color(0xFFBFC9C3)
private val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
private val SurfaceContainerLowLight = Color(0xFFF0F5F1)
private val SurfaceContainerLight = Color(0xFFEAEFEC)
private val SurfaceContainerHighLight = Color(0xFFE4EAE6)
private val SurfaceContainerHighestLight = Color(0xFFDFE4E0)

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

val FinialBrandLightColorScheme = lightColorScheme(
    primary = SagePrimaryLight,
    onPrimary = SageOnPrimaryLight,
    primaryContainer = SagePrimaryContainerLight,
    onPrimaryContainer = SageOnPrimaryContainerLight,
    secondary = SlateSecondaryLight,
    onSecondary = SlateOnSecondaryLight,
    secondaryContainer = SlateSecondaryContainerLight,
    onSecondaryContainer = SlateOnSecondaryContainerLight,
    tertiary = TerracottaTertiaryLight,
    onTertiary = TerracottaOnTertiaryLight,
    tertiaryContainer = TerracottaTertiaryContainerLight,
    onTertiaryContainer = TerracottaOnTertiaryContainerLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = SurfaceLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight
)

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

val FinialLegacyLightFallback = expressiveLightColorScheme()
