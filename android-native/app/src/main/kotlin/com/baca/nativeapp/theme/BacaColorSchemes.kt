package com.baca.nativeapp.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

val WarmLightColorScheme = lightColorScheme(
    primary = Color(0xFFB54E24),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDBD0),
    onPrimaryContainer = Color(0xFF3A0E00),
    secondary = Color(0xFF6B5B51),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF4E1D5),
    onSecondaryContainer = Color(0xFF251A12),
    tertiary = Color(0xFF4F6445),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD2EBC2),
    onTertiaryContainer = Color(0xFF102009),
    background = Color(0xFFF9F5EE),
    onBackground = Color(0xFF1C1917),
    surface = Color(0xFFF9F5EE),
    onSurface = Color(0xFF1C1917),
    surfaceVariant = Color(0xFFEDE4D7),
    onSurfaceVariant = Color(0xFF5D554D),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFDFBF6),
    surfaceContainer = Color(0xFFF3ECE1),
    surfaceContainerHigh = Color(0xFFEBE2D5),
    surfaceContainerHighest = Color(0xFFE2D7C8),
    outline = Color(0xFF8C8277),
    outlineVariant = Color(0xFFDCD1C2),
)

val PureLightColorScheme = lightColorScheme(
    primary = Color(0xFF2558D4),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE4FF),
    onPrimaryContainer = Color(0xFF00174B),
    secondary = Color(0xFF565E71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDAE2F9),
    onSecondaryContainer = Color(0xFF131B2C),
    tertiary = Color(0xFF9C4246),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDAD9),
    onTertiaryContainer = Color(0xFF410008),
    background = Color(0xFFF8F9FC),
    onBackground = Color(0xFF111318),
    surface = Color(0xFFF8F9FC),
    onSurface = Color(0xFF111318),
    surfaceVariant = Color(0xFFE1E4EE),
    onSurfaceVariant = Color(0xFF44474F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F5FA),
    surfaceContainer = Color(0xFFECEFF6),
    surfaceContainerHigh = Color(0xFFE5E9F2),
    surfaceContainerHighest = Color(0xFFDDE2EC),
    outline = Color(0xFF74777F),
    outlineVariant = Color(0xFFC4C6D0),
)

val SlateDarkColorScheme = darkColorScheme(
    primary = Color(0xFF7AB8FF),
    onPrimary = Color(0xFF002D5A),
    primaryContainer = Color(0xFF11447C),
    onPrimaryContainer = Color(0xFFD4E6FF),
    secondary = Color(0xFFB5C7DE),
    onSecondary = Color(0xFF1F3145),
    secondaryContainer = Color(0xFF35475D),
    onSecondaryContainer = Color(0xFFD4E4FA),
    tertiary = Color(0xFF7DD8B8),
    onTertiary = Color(0xFF003829),
    tertiaryContainer = Color(0xFF00513D),
    onTertiaryContainer = Color(0xFF9BF5D4),
    background = Color(0xFF0C1322),
    onBackground = Color(0xFFE6ECF7),
    surface = Color(0xFF0C1322),
    onSurface = Color(0xFFE6ECF7),
    surfaceVariant = Color(0xFF1E293D),
    onSurfaceVariant = Color(0xFFA9B7CC),
    surfaceContainerLowest = Color(0xFF080E1A),
    surfaceContainerLow = Color(0xFF131C2E),
    surfaceContainer = Color(0xFF182338),
    surfaceContainerHigh = Color(0xFF202E46),
    surfaceContainerHighest = Color(0xFF2A3955),
    outline = Color(0xFF64748B),
    outlineVariant = Color(0xFF31415C),
)

val AmoledDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFBA42),
    onPrimary = Color(0xFF3E2600),
    primaryContainer = Color(0xFF5A3900),
    onPrimaryContainer = Color(0xFFFFDEAD),
    secondary = Color(0xFFD7C4A8),
    onSecondary = Color(0xFF392E1C),
    secondaryContainer = Color(0xFF514431),
    onSecondaryContainer = Color(0xFFF4E0C3),
    tertiary = Color(0xFFAAD29D),
    onTertiary = Color(0xFF173712),
    tertiaryContainer = Color(0xFF2E4F27),
    onTertiaryContainer = Color(0xFFC5EFB8),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF4F1EC),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFF4F1EC),
    surfaceVariant = Color(0xFF1C1C1E),
    onSurfaceVariant = Color(0xFFB4B0AA),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0D0D0E),
    surfaceContainer = Color(0xFF141416),
    surfaceContainerHigh = Color(0xFF1D1D20),
    surfaceContainerHighest = Color(0xFF27272B),
    outline = Color(0xFF6B6965),
    outlineVariant = Color(0xFF2A2A2E),
)

fun selectEditorialColorScheme(themeMode: String): ColorScheme = when (themeMode.lowercase()) {
    "light" -> PureLightColorScheme
    "amoled" -> AmoledDarkColorScheme
    "slate" -> SlateDarkColorScheme
    else -> WarmLightColorScheme
}
