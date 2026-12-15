package com.scorpy.app.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.scorpy.app.domain.model.AppSettings
import com.scorpy.app.ui.main.MainShell
import com.scorpy.app.ui.onboarding.OnboardingFlow

object ScorpyRoutes {
    const val ONBOARDING = "onboarding"
    const val MAIN = "main"
}

@Composable
fun ScorpyNavHost(
    initialSettings: AppSettings,
    onOnboardingCompleted: () -> Unit,
) {
    val navController = rememberNavController()
    val startDestination = if (initialSettings.onboardingCompleted) {
        ScorpyRoutes.MAIN
    } else {
        ScorpyRoutes.ONBOARDING
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = Modifier.fillMaxSize(),
        enterTransition = { fadeIn(tween(360)) },
        exitTransition = { fadeOut(tween(220)) },
        popEnterTransition = { fadeIn(tween(360)) },
        popExitTransition = { fadeOut(tween(220)) },
    ) {
        composable(ScorpyRoutes.ONBOARDING) {
            OnboardingFlow(
                onFinished = {
                    onOnboardingCompleted()
                    navController.navigate(ScorpyRoutes.MAIN) {
                        popUpTo(ScorpyRoutes.ONBOARDING) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(ScorpyRoutes.MAIN) {
            MainShell()
        }
    }
}
