package com.omnioutdoors.trail.ui.theme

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

/**
 * A palette that survives direct sunlight.
 *
 * Deep greens and a high-contrast amber for alerts, rather than the pastels a
 * default Material palette produces — a wrong-turn banner has to be readable
 * on a phone held at arm's length on a bright ridge, which is the worst
 * viewing condition any screen in this app will face.
 *
 * Dynamic colour is honoured for the general chrome, but never for the alert
 * and off-route colours: those must not become whatever hue the user's
 * wallpaper suggests.
 */
private val LightColours = lightColorScheme(
    primary = Color(0xFF2F6B3C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB4F0BE),
    secondary = Color(0xFF4F6354),
    error = Color(0xFF9F3A0B),
    errorContainer = Color(0xFFFFD9C7),
    background = Color(0xFFFBFDF7),
    surface = Color(0xFFFBFDF7),
)

private val DarkColours = darkColorScheme(
    primary = Color(0xFF99D4A3),
    onPrimary = Color(0xFF00390F),
    primaryContainer = Color(0xFF165226),
    secondary = Color(0xFFB6CCBA),
    error = Color(0xFFFFB59A),
    errorContainer = Color(0xFF7C2B00),
    background = Color(0xFF0F1511),
    surface = Color(0xFF0F1511),
)

@Composable
fun TrailTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colours = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkColours
        else -> LightColours
    }
    MaterialTheme(colorScheme = colours, content = content)
}
