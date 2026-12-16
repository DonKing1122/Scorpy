package com.scorpy.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scorpy.app.domain.model.ThemeMode
import com.scorpy.app.ui.call.CallOverlay
import com.scorpy.app.ui.navigation.ScorpyNavHost
import com.scorpy.app.ui.theme.ScorpyTheme

@Composable
fun ScorpyRoot(viewModel: AppViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val themeMode = if (state.isLoading) ThemeMode.DARK else state.settings.themeMode

    ScorpyTheme(themeMode = themeMode) {
        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = state.isLoading,
                transitionSpec = {
                    fadeIn(tween(durationMillis = 460, delayMillis = 80)) togetherWith
                        fadeOut(tween(durationMillis = 240))
                },
                label = "root-loading",
            ) { isLoading ->
                if (isLoading) {
                    ScorpySplashScreen()
                } else {
                    ScorpyNavHost(
                        initialSettings = state.settings,
                        onOnboardingCompleted = viewModel::completeOnboarding,
                    )
                }
            }
            CallOverlay()
        }
    }
}
