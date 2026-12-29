package com.focusnet.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

@Immutable
data class FocusNetStatusColors(
    val active: Color,
    val activeContainer: Color,
    val onActiveContainer: Color,
    val blocked: Color,
    val blockedContainer: Color,
    val onBlockedContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color
)

private val DarkFocusNetStatusColors = FocusNetStatusColors(
    active = EmeraldActiveDark,
    activeContainer = EmeraldContainerDark,
    onActiveContainer = OnEmeraldContainerDark,
    blocked = CrimsonBlockedDark,
    blockedContainer = CrimsonContainerDark,
    onBlockedContainer = OnCrimsonContainerDark,
    warning = AmberWarningDark,
    warningContainer = AmberContainerDark,
    onWarningContainer = OnAmberContainerDark
)

private val LightFocusNetStatusColors = FocusNetStatusColors(
    active = EmeraldActiveLight,
    activeContainer = EmeraldContainerLight,
    onActiveContainer = OnEmeraldContainerLight,
    blocked = CrimsonBlockedLight,
    blockedContainer = CrimsonContainerLight,
    onBlockedContainer = OnCrimsonContainerLight,
    warning = AmberWarningLight,
    warningContainer = AmberContainerLight,
    onWarningContainer = OnAmberContainerLight
)

val LocalFocusNetColors = staticCompositionLocalOf { LightFocusNetStatusColors }

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldActiveDark,
    onPrimary = Color(0xFF022C22),
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = OnEmeraldContainerDark,
    secondary = AmberWarningDark,
    onSecondary = Color(0xFF451A03),
    secondaryContainer = AmberContainerDark,
    onSecondaryContainer = OnAmberContainerDark,
    error = CrimsonBlockedDark,
    onError = Color(0xFFFFFFFF),
    errorContainer = CrimsonContainerDark,
    onErrorContainer = OnCrimsonContainerDark,
    background = SlateDarkBackground,
    onBackground = SlateDarkOnBackground,
    surface = SlateDarkSurface,
    onSurface = SlateDarkOnBackground,
    surfaceVariant = SlateDarkSurfaceVariant,
    onSurfaceVariant = SlateDarkOnSurfaceVariant,
    outline = SlateDarkOutline
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldActiveLight,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = OnEmeraldContainerLight,
    secondary = AmberWarningLight,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = AmberContainerLight,
    onSecondaryContainer = OnAmberContainerLight,
    error = CrimsonBlockedLight,
    onError = Color(0xFFFFFFFF),
    errorContainer = CrimsonContainerLight,
    onErrorContainer = OnCrimsonContainerLight,
    background = SlateLightBackground,
    onBackground = SlateLightOnBackground,
    surface = SlateLightSurface,
    onSurface = SlateLightOnBackground,
    surfaceVariant = SlateLightSurfaceVariant,
    onSurfaceVariant = SlateLightOnSurfaceVariant,
    outline = SlateLightOutline
)

@Composable
fun FocusNetTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val statusColors = if (darkTheme) DarkFocusNetStatusColors else LightFocusNetStatusColors

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalFocusNetColors provides statusColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
