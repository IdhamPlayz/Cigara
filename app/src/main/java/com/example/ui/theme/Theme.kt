package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = ForestGreen,
    onPrimary = PureWhite,
    primaryContainer = ForestGreenSoft,
    onPrimaryContainer = ForestGreenDark,
    secondary = RosePink,
    onSecondary = SlateDark,
    secondaryContainer = RosePinkSoft,
    onSecondaryContainer = ForestGreenDark,
    tertiary = RosePinkDark,
    onTertiary = PureWhite,
    background = CreamBackground,
    onBackground = SlateDark,
    surface = PureWhite,
    onSurface = SlateDark,
    surfaceVariant = SoftSurface,
    onSurfaceVariant = SlateMuted,
    outline = BorderOutline,
    error = DangerRed,
    onError = PureWhite,
    errorContainer = DangerRedSoft,
    onErrorContainer = DangerRed
)

private val DarkColorScheme = darkColorScheme(
    primary = RosePink,
    onPrimary = ForestGreenDark,
    primaryContainer = ForestGreen,
    onPrimaryContainer = PureWhite,
    secondary = ForestGreenLogo,
    onSecondary = PureWhite,
    secondaryContainer = DarkForestSurfaceVariant,
    onSecondaryContainer = RosePinkSoft,
    background = DarkForestBackground,
    onBackground = LightMintText,
    surface = DarkForestSurface,
    onSurface = LightMintText,
    surfaceVariant = DarkForestSurfaceVariant,
    onSurfaceVariant = BorderOutline,
    outline = ForestGreen,
    error = DangerRed,
    onError = PureWhite
)

val CigaraShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CigaraPosTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme && isSystemInDarkTheme()) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = CigaraTypography,
        shapes = CigaraShapes,
        content = content
    )
}
