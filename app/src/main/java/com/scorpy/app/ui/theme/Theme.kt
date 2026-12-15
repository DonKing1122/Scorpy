package com.scorpy.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.scorpy.app.domain.model.ThemeMode

private val ScorpyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun ScorpyTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val target = if (darkTheme) ScorpyDarkColors else ScorpyLightColors
    val colorScheme = animateColorScheme(target)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ScorpyTypography,
        shapes = ScorpyShapes,
        content = content,
    )
}

/**
 * Animates the key brand roles so switching between light and dark feels like a soft fade,
 * not an abrupt repaint. Secondary tonal roles switch together with the base roles.
 */
@Composable
private fun animateColorScheme(target: ColorScheme): ColorScheme {
    val spec = tween<Color>(durationMillis = 420, easing = FastOutSlowInEasing)
    val primary by animateColorAsState(target.primary, spec, label = "scheme-primary")
    val onPrimary by animateColorAsState(target.onPrimary, spec, label = "scheme-onPrimary")
    val primaryContainer by animateColorAsState(target.primaryContainer, spec, label = "scheme-primaryContainer")
    val onPrimaryContainer by animateColorAsState(target.onPrimaryContainer, spec, label = "scheme-onPrimaryContainer")
    val secondaryContainer by animateColorAsState(target.secondaryContainer, spec, label = "scheme-secondaryContainer")
    val onSecondaryContainer by animateColorAsState(target.onSecondaryContainer, spec, label = "scheme-onSecondaryContainer")
    val tertiary by animateColorAsState(target.tertiary, spec, label = "scheme-tertiary")
    val tertiaryContainer by animateColorAsState(target.tertiaryContainer, spec, label = "scheme-tertiaryContainer")
    val background by animateColorAsState(target.background, spec, label = "scheme-background")
    val onBackground by animateColorAsState(target.onBackground, spec, label = "scheme-onBackground")
    val surface by animateColorAsState(target.surface, spec, label = "scheme-surface")
    val onSurface by animateColorAsState(target.onSurface, spec, label = "scheme-onSurface")
    val surfaceVariant by animateColorAsState(target.surfaceVariant, spec, label = "scheme-surfaceVariant")
    val onSurfaceVariant by animateColorAsState(target.onSurfaceVariant, spec, label = "scheme-onSurfaceVariant")
    val surfaceContainerLowest by animateColorAsState(target.surfaceContainerLowest, spec, label = "scheme-lowest")
    val surfaceContainerLow by animateColorAsState(target.surfaceContainerLow, spec, label = "scheme-low")
    val surfaceContainer by animateColorAsState(target.surfaceContainer, spec, label = "scheme-container")
    val surfaceContainerHigh by animateColorAsState(target.surfaceContainerHigh, spec, label = "scheme-high")
    val surfaceContainerHighest by animateColorAsState(target.surfaceContainerHighest, spec, label = "scheme-highest")
    val outline by animateColorAsState(target.outline, spec, label = "scheme-outline")
    val outlineVariant by animateColorAsState(target.outlineVariant, spec, label = "scheme-outlineVariant")

    return target.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary,
        tertiaryContainer = tertiaryContainer,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = onSurfaceVariant,
        surfaceContainerLowest = surfaceContainerLowest,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
        outline = outline,
        outlineVariant = outlineVariant,
    )
}

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
