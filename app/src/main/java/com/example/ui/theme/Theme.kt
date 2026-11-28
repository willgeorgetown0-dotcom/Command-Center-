package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val CommandDarkColorScheme = darkColorScheme(
    primary = CommandGold,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF332700),
    onPrimaryContainer = CommandGold,
    secondary = RadarCyan,
    onSecondary = Color(0xFF001F29),
    secondaryContainer = Color(0xFF0B2A3D),
    onSecondaryContainer = RadarCyan,
    tertiary = LiveGreen,
    onTertiary = Color(0xFF00210B),
    tertiaryContainer = Color(0xFF062E19),
    onTertiaryContainer = LiveGreen,
    error = EmergencyRed,
    onError = Color.White,
    errorContainer = Color(0xFF3B0914),
    onErrorContainer = EmergencyRedSoft,
    background = VoidBackground,
    onBackground = TextPrimary,
    surface = HeaderSurface,
    onSurface = TextPrimary,
    surfaceVariant = CardSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = InputBackground,
    surfaceContainerLow = HeaderSurface,
    surfaceContainer = CardSurface,
    surfaceContainerHigh = CardSurfaceElevated,
    outline = BorderSubtle,
    outlineVariant = DividerSubtle,
)

private val CommandShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun CommandCenterTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = CommandDarkColorScheme,
        typography = CommandTypography,
        shapes = CommandShapes,
        content = content,
    )
}
