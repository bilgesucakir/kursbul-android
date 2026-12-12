package com.kursbul.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver

internal val LocalKursbulColors = staticCompositionLocalOf { LightKursbulColors }

/** Our tokens; read colours with `KursbulTheme.colors`, shapes with [KursbulShapes], spacing with [KursbulSpacing]. */
object KursbulTheme {
    val colors: KursbulColors
        @Composable
        @ReadOnlyComposable
        get() = LocalKursbulColors.current
}

/**
 * Our own colours, mapped onto a complete Material 3 colour scheme. **Every** role is set, so no Material default
 * (the baseline purple) can show anywhere. The soft tints are drawn over the surface so containers stay opaque.
 */
internal fun KursbulColors.toMaterial(): ColorScheme {
    val primaryContainer = primarySoft.compositeOver(surface)
    val errorContainer = errorSoft.compositeOver(surface)
    val secondaryContainer = neutralSoft.compositeOver(surface)
    return if (isDark) {
        darkColorScheme(
            primary = primary, onPrimary = onPrimary, primaryContainer = primaryContainer, onPrimaryContainer = primaryText,
            inversePrimary = primaryHover,
            secondary = muted, onSecondary = bg, secondaryContainer = secondaryContainer, onSecondaryContainer = ink,
            tertiary = muted, onTertiary = bg, tertiaryContainer = secondaryContainer, onTertiaryContainer = ink,
            background = bg, onBackground = ink,
            surface = surface, onSurface = ink, surfaceVariant = field, onSurfaceVariant = muted, surfaceTint = Color.Transparent,
            inverseSurface = ink, inverseOnSurface = bg,
            error = error, onError = bg, errorContainer = errorContainer, onErrorContainer = error,
            outline = control, outlineVariant = line, scrim = backdrop,
            surfaceBright = raised, surfaceDim = bg,
            surfaceContainerLowest = bg, surfaceContainerLow = sunk, surfaceContainer = surface,
            surfaceContainerHigh = raised, surfaceContainerHighest = field,
        )
    } else {
        lightColorScheme(
            primary = primary, onPrimary = onPrimary, primaryContainer = primaryContainer, onPrimaryContainer = primaryText,
            inversePrimary = primaryHover,
            secondary = muted, onSecondary = surface, secondaryContainer = secondaryContainer, onSecondaryContainer = ink,
            tertiary = muted, onTertiary = surface, tertiaryContainer = secondaryContainer, onTertiaryContainer = ink,
            background = bg, onBackground = ink,
            surface = surface, onSurface = ink, surfaceVariant = field, onSurfaceVariant = muted, surfaceTint = Color.Transparent,
            inverseSurface = ink, inverseOnSurface = surface,
            error = error, onError = surface, errorContainer = errorContainer, onErrorContainer = error,
            outline = control, outlineVariant = line, scrim = backdrop,
            surfaceBright = raised, surfaceDim = bg,
            surfaceContainerLowest = surface, surfaceContainerLow = sunk, surfaceContainer = surface,
            surfaceContainerHigh = raised, surfaceContainerHighest = field,
        )
    }
}

/** Follows the system dark mode (light is the default). */
@Composable
fun KursbulTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (darkTheme) DarkKursbulColors else LightKursbulColors
    CompositionLocalProvider(LocalKursbulColors provides colors) {
        MaterialTheme(
            colorScheme = colors.toMaterial(),
            typography = KursbulTypography,
            shapes = KursbulMaterialShapes,
            content = content,
        )
    }
}
