package com.pixelfirm.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// Fallback palette (Google blue seed) for devices without dynamic colour.
private val LightFallback = lightColorScheme(
    primary = Color(0xFF0B57D0), onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E3FD), onPrimaryContainer = Color(0xFF041E49),
    secondary = Color(0xFF565E71), secondaryContainer = Color(0xFFDAE2F9), onSecondaryContainer = Color(0xFF131C2B),
    tertiary = Color(0xFF7D4E9F), tertiaryContainer = Color(0xFFF2DAFF), onTertiaryContainer = Color(0xFF30004F),
    surface = Color(0xFFF9F9FF), surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF3F3FA), surfaceContainer = Color(0xFFEDEDF4),
    surfaceContainerHigh = Color(0xFFE7E8EE), surfaceContainerHighest = Color(0xFFE2E2E9),
)
private val DarkFallback = darkColorScheme(
    primary = Color(0xFFA8C7FA), onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF0842A0), onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFFBEC6DC), secondaryContainer = Color(0xFF3E4759), onSecondaryContainer = Color(0xFFDAE2F9),
    tertiary = Color(0xFFE1B6FF), tertiaryContainer = Color(0xFF5E3680), onTertiaryContainer = Color(0xFFF2DAFF),
    surface = Color(0xFF111318), surfaceContainerLowest = Color(0xFF0C0E13),
    surfaceContainerLow = Color(0xFF191C20), surfaceContainer = Color(0xFF1D2024),
    surfaceContainerHigh = Color(0xFF282A2F), surfaceContainerHighest = Color(0xFF33353A),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PixelFirmTheme(dark: Boolean = isSystemInDarkTheme(), dynamic: Boolean = true, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val scheme: ColorScheme = when {
        dynamic && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> DarkFallback
        else -> LightFallback
    }
    MaterialExpressiveTheme(colorScheme = scheme, motionScheme = MotionScheme.expressive(), content = content)
}

/** Semantic status colours that sit well next to the dynamic scheme. */
data class StatusColors(val container: Color, val content: Color)

object Status {
    @Composable @ReadOnlyComposable
    fun ok(): StatusColors = if (MaterialTheme.colorScheme.isDark())
        StatusColors(Color(0xFF0F5223), Color(0xFFC4EED0)) else StatusColors(Color(0xFFC4EED0), Color(0xFF072711))

    @Composable @ReadOnlyComposable
    fun update(): StatusColors = StatusColors(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)

    @Composable @ReadOnlyComposable
    fun test(): StatusColors = StatusColors(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)

    @Composable @ReadOnlyComposable
    fun warn(): StatusColors = if (MaterialTheme.colorScheme.isDark())
        StatusColors(Color(0xFF5C4300), Color(0xFFFFDF99)) else StatusColors(Color(0xFFFFDF99), Color(0xFF261A00))

    @Composable @ReadOnlyComposable
    fun error(): StatusColors = StatusColors(MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)

    @Composable @ReadOnlyComposable
    fun neutral(): StatusColors = StatusColors(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
}

fun ColorScheme.isDark(): Boolean = (surface.red + surface.green + surface.blue) / 3f < 0.5f
