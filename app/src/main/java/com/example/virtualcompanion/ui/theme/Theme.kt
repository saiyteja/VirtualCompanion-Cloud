package com.example.virtualcompanion.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = BlueLight,
    onPrimary = Color(0xFF00264F),
    // chosen chips and round buttons
    secondaryContainer = Color(0xFF1F3B66),
    onSecondaryContainer = Color(0xFFDCE8FF),
    background = PageDark,
    onBackground = TextDark,
    surface = CardDark,
    onSurface = TextDark,
    onSurfaceVariant = HintDark,
    // switch while it is off
    surfaceContainerHighest = Color(0xFF39393D),
    outline = HintDark
)

private val LightColorScheme = lightColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    // chosen chips and round buttons
    secondaryContainer = Color(0xFFD6E4FF),
    onSecondaryContainer = Color(0xFF0C2A5E),
    background = PageLight,
    onBackground = TextLight,
    surface = CardLight,
    onSurface = TextLight,
    onSurfaceVariant = HintLight,
    // switch while it is off
    surfaceContainerHighest = Color(0xFFE5E5EA),
    outline = Color(0xFF8E8E93)
)

@Composable
fun VirtualCompanionTheme(
    darkTheme: Boolean = isSystemInDarkTheme(), typography: Typography = Typography, content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = typography,
        content = content
    )
}
