package com.scorpy.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp

/** Warm branded background used on onboarding and settings screens. */
@Composable
fun rememberScorpyBackgroundBrush(): Brush {
    val scheme = MaterialTheme.colorScheme
    return remember(scheme) {
        Brush.verticalGradient(
            0.0f to scheme.background,
            0.55f to scheme.surfaceContainerLow,
            1.0f to lerp(scheme.background, scheme.primaryContainer, 0.26f),
        )
    }
}

@Composable
fun ScorpyBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val brush = rememberScorpyBackgroundBrush()
    Box(modifier = modifier.fillMaxSize().background(brush)) {
        content()
    }
}
