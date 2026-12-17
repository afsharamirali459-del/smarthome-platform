package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

@Immutable
data class IndustrialColors(
    val panelBackground: Color = CharcoalPanel,
    val panelElevated: Color = CharcoalPanelElevated,
    val panelBorder: Color = CharcoalBorder,
    val panelBorderSubtle: Color = CharcoalBorderSubtle,
    val normalGreen: Color = StatusNormalGreen,
    val normalContainer: Color = StatusNormalContainer,
    val dangerRed: Color = StatusDangerRed,
    val dangerContainer: Color = StatusDangerContainer,
    val warningOrange: Color = StatusWarningOrange,
    val warningContainer: Color = StatusWarningContainer,
    val offlineSlate: Color = StatusOfflineSlate,
    val offlineContainer: Color = StatusOfflineContainer,
    val cyanAccent: Color = CyanIndustrial,
    val blueAccent: Color = BlueElectric,
    val textMuted: Color = TextMuted
)

val LocalIndustrialColors = staticCompositionLocalOf { IndustrialColors() }

private val SmartHomeDarkColorScheme = darkColorScheme(
    primary = CyanIndustrial,
    onPrimary = NavyDeep,
    primaryContainer = CyanContainer,
    onPrimaryContainer = CyanIndustrial,
    secondary = BlueElectric,
    onSecondary = TextPrimary,
    secondaryContainer = BlueContainer,
    onSecondaryContainer = TextPrimary,
    tertiary = StatusNormalGreen,
    onTertiary = NavyDeep,
    tertiaryContainer = StatusNormalContainer,
    onTertiaryContainer = StatusNormalGreen,
    error = StatusDangerRed,
    onError = TextPrimary,
    errorContainer = StatusDangerContainer,
    onErrorContainer = StatusDangerRed,
    background = NavyDeep,
    onBackground = TextPrimary,
    surface = NavySurface,
    onSurface = TextPrimary,
    surfaceVariant = CharcoalPanel,
    onSurfaceVariant = TextSecondary,
    outline = CharcoalBorder,
    outlineVariant = CharcoalBorderSubtle
)

val SmartHomeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun SmartHomeTheme(
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalIndustrialColors provides IndustrialColors()
    ) {
        MaterialTheme(
            colorScheme = SmartHomeDarkColorScheme,
            typography = SmartHomeTypography,
            shapes = SmartHomeShapes,
            content = content
        )
    }
}
