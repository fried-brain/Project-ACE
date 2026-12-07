package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AceDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = Color(0xFF063642),
    onPrimaryContainer = ElectricCyan,
    secondary = StudioViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF231B45),
    onSecondaryContainer = Color(0xFFD5CCFF),
    tertiary = SignalEmerald,
    onTertiary = ObsidianVoid,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = ConsoleSlate,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedModule,
    onSurfaceVariant = TextSecondary,
    outline = HairlineBorder,
    error = BroadcastCrimson,
    onError = Color.White
)

@Composable
fun ProjectAceTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AceDarkColorScheme,
        typography = Typography,
        content = content
    )
}
