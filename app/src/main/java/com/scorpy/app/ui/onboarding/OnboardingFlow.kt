package com.scorpy.app.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scorpy.app.ui.components.PulseHalo
import com.scorpy.app.ui.components.ScorpyBackground
import com.scorpy.app.ui.components.ScorpyMark

@Composable
fun OnboardingFlow(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // The permissions page owns its own back handling (it has four inner pages).
    BackHandler(
        enabled = !state.isRestoring && state.step != OnboardingStep.PERMISSIONS,
        onBack = viewModel::back,
    )

    if (state.isRestoring) {
        OnboardingRestoringScreen()
        return
    }

    AnimatedContent(
        targetState = state.step,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            val forward = targetState.ordinal > initialState.ordinal
            val enter = slideInHorizontally(
                animationSpec = tween(durationMillis = 430, easing = FastOutSlowInEasing),
                initialOffsetX = { fullWidth -> if (forward) fullWidth / 3 else -fullWidth / 3 },
            ) + fadeIn(animationSpec = tween(durationMillis = 320, delayMillis = 70))
            val exit = slideOutHorizontally(
                animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
                targetOffsetX = { fullWidth -> if (forward) -fullWidth / 4 else fullWidth / 4 },
            ) + fadeOut(animationSpec = tween(durationMillis = 220))
            (enter togetherWith exit).using(SizeTransform(clip = false))
        },
        label = "onboarding-steps",
    ) { step ->
        when (step) {
            OnboardingStep.WELCOME -> WelcomeScreen(onStart = viewModel::goToProfile)
            OnboardingStep.PROFILE -> ProfileSetupScreen(
                state = state,
                onNicknameChange = viewModel::onNicknameChanged,
                onAvatarColorSelected = viewModel::onAvatarColorSelected,
                onBack = viewModel::back,
                onContinue = viewModel::submitProfile,
            )
            OnboardingStep.PERMISSIONS -> PermissionsScreen(
                onBackToProfile = viewModel::back,
                onFinish = { viewModel.completeOnboarding(onSuccess = onFinished) },
                isSaving = state.isSaving,
                saveFailed = state.saveFailed,
            )
        }
    }
}

@Composable
private fun OnboardingRestoringScreen() {
    ScorpyBackground {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(modifier = Modifier.size(132.dp), contentAlignment = Alignment.Center) {
                    PulseHalo(modifier = Modifier.fillMaxSize())
                    ScorpyMark(modifier = Modifier.size(58.dp))
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
