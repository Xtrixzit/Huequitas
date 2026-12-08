package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val UrbanDarkColorScheme = darkColorScheme(
    primary = StreetTangerine,
    onPrimary = Color(0xFF180802),
    primaryContainer = StreetTangerineContainer,
    onPrimaryContainer = Color(0xFFFFD8C8),
    secondary = NeonGold,
    onSecondary = Color(0xFF211800),
    secondaryContainer = NeonGoldContainer,
    onSecondaryContainer = Color(0xFFFFE599),
    tertiary = UrbanMint,
    onTertiary = Color(0xFF002114),
    tertiaryContainer = UrbanMintContainer,
    onTertiaryContainer = Color(0xFF9BF7CF),
    background = UrbanAsphalt,
    onBackground = InkWhite,
    surface = UrbanConcrete,
    onSurface = InkWhite,
    surfaceVariant = UrbanElevated,
    onSurfaceVariant = StoneMuted,
    outline = UrbanOutline,
    outlineVariant = Color(0xFF2B2638),
    error = UrbanCoralError,
    onError = Color(0xFF2A040C)
)

private val UrbanLightColorScheme = lightColorScheme(
    primary = DayTangerine,
    onPrimary = Color.White,
    primaryContainer = DayTangerineContainer,
    onPrimaryContainer = Color(0xFF451200),
    secondary = DayGold,
    onSecondary = Color.White,
    secondaryContainer = DayGoldContainer,
    onSecondaryContainer = Color(0xFF332000),
    tertiary = DayMint,
    onTertiary = Color.White,
    tertiaryContainer = DayMintContainer,
    onTertiaryContainer = Color(0xFF043020),
    background = DayPaper,
    onBackground = DayInk,
    surface = DayCard,
    onSurface = DayInk,
    surfaceVariant = DaySurfaceVariant,
    onSurfaceVariant = DayMuted,
    outline = DayOutline,
    outlineVariant = Color(0xFFE7DFD3),
    error = Color(0xFFD92D4A),
    onError = Color.White
)

private val HuequitasShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun HuequitasTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) UrbanDarkColorScheme else UrbanLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = HuequitasTypography,
        shapes = HuequitasShapes,
        content = content
    )
}
