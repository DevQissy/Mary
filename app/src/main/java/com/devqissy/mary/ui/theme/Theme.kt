package com.devqissy.mary.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = MaryBlueDark,
    onPrimary = MaryOnBlueDark,
    primaryContainer = MaryBlueContainerDark,
    onPrimaryContainer = MaryOnBlueContainerDark,
    secondary = MarySlateDark,
    secondaryContainer = MarySlateContainerDark,
    onSecondaryContainer = MaryOnSlateContainerDark,
    tertiary = MaryTealDark,
    tertiaryContainer = MaryTealContainerDark,
    background = MarySurfaceDark,
    surface = MarySurfaceDark,
    surfaceContainerLow = MarySurfaceContainerLowDark,
    surfaceContainer = MarySurfaceContainerDark,
    surfaceContainerHigh = MarySurfaceContainerHighDark,
    surfaceVariant = MarySurfaceContainerDark,
    onBackground = Color(0xFFF1F5F9),
    onSurface = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF94A3B8)
)

private val LightColorScheme = lightColorScheme(
    primary = MaryBlueLight,
    onPrimary = MaryOnBlueLight,
    primaryContainer = MaryBlueContainerLight,
    onPrimaryContainer = MaryOnBlueContainerLight,
    secondary = MarySlateLight,
    secondaryContainer = MarySlateContainerLight,
    onSecondaryContainer = MaryOnSlateContainerLight,
    tertiary = MaryTealLight,
    tertiaryContainer = MaryTealContainerLight,
    background = MarySurfaceLight,
    surface = MarySurfaceLight,
    surfaceContainerLow = MarySurfaceContainerLowLight,
    surfaceContainer = MarySurfaceContainerLight,
    surfaceContainerHigh = MarySurfaceContainerHighLight,
    surfaceVariant = MarySurfaceContainerLight,
    onBackground = Color(0xFF0F172A),
    onSurface = Color(0xFF0F172A),
    onSurfaceVariant = Color(0xFF475569)
)

@Composable
fun MaryTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
