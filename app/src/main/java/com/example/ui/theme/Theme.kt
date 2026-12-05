package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ZoyaDarkColors = darkColorScheme(
    primary = ZoyaCyan,
    onPrimary = ZoyaBlackSpace,
    primaryContainer = ZoyaCobalt,
    onPrimaryContainer = ZoyaIceWhite,
    secondary = ZoyaElectricBlue,
    onSecondary = ZoyaIceWhite,
    secondaryContainer = ZoyaElevatedNavy,
    onSecondaryContainer = ZoyaCyanSoft,
    tertiary = ZoyaMintSignal,
    onTertiary = ZoyaBlackSpace,
    background = ZoyaBlackSpace,
    onBackground = ZoyaIceWhite,
    surface = ZoyaDeepNavy,
    onSurface = ZoyaIceWhite,
    surfaceVariant = ZoyaCardNavy,
    onSurfaceVariant = ZoyaSlateText,
    outline = ZoyaOutlineCyan,
    error = ZoyaCrimsonAlert,
    onError = ZoyaIceWhite
)

private val ZoyaLightColors = lightColorScheme(
    primary = ZoyaLightPrimary,
    onPrimary = ZoyaLightSurface,
    primaryContainer = ZoyaLightCard,
    onPrimaryContainer = ZoyaLightText,
    secondary = ZoyaLightSecondary,
    onSecondary = ZoyaLightSurface,
    secondaryContainer = ZoyaLightCard,
    onSecondaryContainer = ZoyaLightText,
    tertiary = ZoyaMintSignal,
    onTertiary = ZoyaBlackSpace,
    background = ZoyaLightBg,
    onBackground = ZoyaLightText,
    surface = ZoyaLightSurface,
    onSurface = ZoyaLightText,
    surfaceVariant = ZoyaLightCard,
    onSurfaceVariant = ZoyaLightSubtle,
    outline = ZoyaLightSecondary.copy(alpha = 0.35f),
    error = ZoyaCrimsonAlert,
    onError = ZoyaLightSurface
)

val ZoyaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ZoyaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) ZoyaDarkColors else ZoyaLightColors,
        typography = ZoyaTypography,
        shapes = ZoyaShapes,
        content = content
    )
}
