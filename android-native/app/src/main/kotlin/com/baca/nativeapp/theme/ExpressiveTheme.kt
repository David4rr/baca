package com.baca.nativeapp.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val WarmLightColorScheme = lightColorScheme(
    primary = Color(0xFFB54E24),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDBD0),
    onPrimaryContainer = Color(0xFF3A0E00),
    secondary = Color(0xFF6B5B51),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF4E1D5),
    onSecondaryContainer = Color(0xFF251A12),
    tertiary = Color(0xFF556347),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD8E8C5),
    onTertiaryContainer = Color(0xFF141F09),
    background = Color(0xFFF9F6F0),
    onBackground = Color(0xFF1C1917),
    surface = Color(0xFFF9F6F0),
    onSurface = Color(0xFF1C1917),
    surfaceVariant = Color(0xFFEDE6DA),
    onSurfaceVariant = Color(0xFF5D564E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFDFBF7),
    surfaceContainer = Color(0xFFF3EEE5),
    surfaceContainerHigh = Color(0xFFECE5DA),
    surfaceContainerHighest = Color(0xFFE5DDD0),
    outline = Color(0xFF8C8277),
    outlineVariant = Color(0xFFDCD3C5),
)

private val WarmDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFB59A),
    onPrimary = Color(0xFF5F1F04),
    primaryContainer = Color(0xFF883714),
    onPrimaryContainer = Color(0xFFFFDBD0),
    secondary = Color(0xFFD9C3B6),
    onSecondary = Color(0xFF3B2E25),
    secondaryContainer = Color(0xFF53443A),
    onSecondaryContainer = Color(0xFFF4E1D5),
    tertiary = Color(0xFFBCCCA9),
    onTertiary = Color(0xFF28341C),
    tertiaryContainer = Color(0xFF3E4B31),
    onTertiaryContainer = Color(0xFFD8E8C5),
    background = Color(0xFF141210),
    onBackground = Color(0xFFF3ECE4),
    surface = Color(0xFF141210),
    onSurface = Color(0xFFF3ECE4),
    surfaceVariant = Color(0xFF2D2722),
    onSurfaceVariant = Color(0xFFC8BEB3),
    surfaceContainerLowest = Color(0xFF0E0C0B),
    surfaceContainerLow = Color(0xFF1C1916),
    surfaceContainer = Color(0xFF211D1A),
    surfaceContainerHigh = Color(0xFF2C2723),
    surfaceContainerHighest = Color(0xFF37312C),
    outline = Color(0xFF948A7F),
    outlineVariant = Color(0xFF473F38),
)

private val BacaExpressiveTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Normal,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.25).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

private val BacaExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BacaExpressiveTheme(
    useDynamicColor: Boolean,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> WarmDarkColorScheme
        else -> WarmLightColorScheme
    }

    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(),
        typography = BacaExpressiveTypography,
        shapes = BacaExpressiveShapes,
        content = content,
    )
}
