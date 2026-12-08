package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SilverScreenColorScheme = darkColorScheme(
    primary = PrimaryGold,
    onPrimary = PrimaryBackground,
    primaryContainer = GoldContainer,
    onPrimaryContainer = PrimaryText,
    secondary = SecondaryGold,
    onSecondary = PrimaryBackground,
    secondaryContainer = ElevatedSurface,
    onSecondaryContainer = PrimaryText,
    tertiary = LiveGreen,
    onTertiary = PrimaryText,
    tertiaryContainer = LiveGreenContainer,
    onTertiaryContainer = LiveGreenText,
    background = PrimaryBackground,
    onBackground = PrimaryText,
    surface = SecondaryBackground,
    onSurface = PrimaryText,
    surfaceVariant = CardSurface,
    onSurfaceVariant = SecondaryText,
    surfaceContainerLowest = PrimaryBackground,
    surfaceContainerLow = SecondaryBackground,
    surfaceContainer = CardSurface,
    surfaceContainerHigh = ElevatedSurface,
    surfaceContainerHighest = CharcoalBorder,
    outline = CharcoalBorder,
    outlineVariant = ElevatedSurface,
    error = ErrorRed,
    onError = PrimaryText,
    errorContainer = ErrorContainer,
    onErrorContainer = ErrorOnContainer
)

private val SilverScreenShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun SilverScreenTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SilverScreenColorScheme,
        typography = SilverScreenTypography,
        shapes = SilverScreenShapes,
        content = content
    )
}
