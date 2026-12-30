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
import androidx.compose.ui.unit.dp

@Immutable
data class DualPadPalette(
    val voidBg: Color = VoidObsidian,
    val shellBase: Color = GraphiteSurface,
    val shellElevated: Color = GraphiteElevated,
    val shellWell: Color = GraphiteWell,
    val shellHighlight: Color = ShellHighlight,
    val shellOutline: Color = ShellOutline,
    val shellRimLight: Color = ShellRimLight,
    val lightbarCyan: Color = LightbarCyan,
    val lightbarBlue: Color = LightbarBlue,
    val lightbarConnected: Color = LightbarConnected,
    val statusConnected: Color = StatusConnected,
    val statusConnecting: Color = StatusConnecting,
    val statusError: Color = StatusError,
    val statusIdle: Color = StatusIdle,
    val symbolTriangle: Color = SymbolTriangle,
    val symbolCircle: Color = SymbolCircle,
    val symbolCross: Color = SymbolCross,
    val symbolSquare: Color = SymbolSquare,
    val stickCapTop: Color = StickCapTop,
    val stickCapBase: Color = StickCapBase,
    val textPrimary: Color = PearlWhite,
    val textSecondary: Color = SilverMuted,
    val textMuted: Color = SlateDim,
    val triggerStart: Color = TriggerActiveStart,
    val triggerEnd: Color = TriggerActiveEnd,
)

val LocalDualPadPalette = staticCompositionLocalOf { DualPadPalette() }

private val DualPadDarkColorScheme = darkColorScheme(
    primary = LightbarCyan,
    onPrimary = VoidObsidian,
    primaryContainer = Color(0xFF0E2A47),
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = LightbarBlue,
    onSecondary = PearlWhite,
    secondaryContainer = GraphiteElevated,
    onSecondaryContainer = PearlWhite,
    tertiary = StatusConnected,
    onTertiary = VoidObsidian,
    background = VoidObsidian,
    onBackground = PearlWhite,
    surface = GraphiteSurface,
    onSurface = PearlWhite,
    surfaceVariant = GraphiteElevated,
    onSurfaceVariant = SilverMuted,
    outline = ShellOutline,
    outlineVariant = Color(0xFF1B2432),
    error = StatusError,
    onError = VoidObsidian,
)

private val DualPadShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun DualPadTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalDualPadPalette provides DualPadPalette()) {
        MaterialTheme(
            colorScheme = DualPadDarkColorScheme,
            typography = DualPadTypography,
            shapes = DualPadShapes,
            content = content,
        )
    }
}

object DualPadThemeAccess {
    val palette: DualPadPalette
        @Composable get() = LocalDualPadPalette.current
}
