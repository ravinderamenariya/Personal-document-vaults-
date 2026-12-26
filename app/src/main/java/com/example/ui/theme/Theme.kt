package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val VaultLightColorScheme = lightColorScheme(
    primary = VaultCobalt,
    onPrimary = Color.White,
    primaryContainer = VaultCobaltSoft,
    onPrimaryContainer = VaultNavy,
    secondary = SyncTeal,
    onSecondary = Color.White,
    secondaryContainer = SyncTealContainer,
    onSecondaryContainer = Color(0xFF042F2E),
    tertiary = WarningAmber,
    onTertiary = Color.White,
    tertiaryContainer = WarningAmberContainer,
    onTertiaryContainer = Color(0xFF451A03),
    error = DangerCrimson,
    onError = Color.White,
    errorContainer = DangerCrimsonContainer,
    onErrorContainer = Color(0xFF7F1D1D),
    background = LightCanvas,
    onBackground = LightInk,
    surface = LightSurface,
    onSurface = LightInk,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightInkMuted,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF9FAFC),
    surfaceContainer = Color(0xFFF2F4F8),
    surfaceContainerHigh = Color(0xFFEBEEF4),
    surfaceContainerHighest = Color(0xFFE2E7F0),
)

private val VaultDarkColorScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0B1F4B),
    primaryContainer = VaultCobaltContainerDark,
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = SyncTealLight,
    onSecondary = Color(0xFF022C22),
    secondaryContainer = SyncTealContainerDark,
    onSecondaryContainer = Color(0xFF99F6E4),
    tertiary = WarningAmberDark,
    onTertiary = Color(0xFF3E2200),
    tertiaryContainer = WarningAmberContainerDark,
    onTertiaryContainer = Color(0xFFFDE68A),
    error = DangerCrimsonDark,
    onError = Color(0xFF4C0519),
    errorContainer = DangerCrimsonContainerDark,
    onErrorContainer = Color(0xFFFECACA),
    background = DarkCanvas,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkInkMuted,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    surfaceContainerLowest = Color(0xFF080D1A),
    surfaceContainerLow = Color(0xFF0F1629),
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = Color(0xFF19243D),
    surfaceContainerHighest = Color(0xFF212F4D),
)

val VaultShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun CareerVaultTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) VaultDarkColorScheme else VaultLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = VaultShapes,
        content = content,
    )
}
