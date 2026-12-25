package com.xinghou.weather

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.motionSpec
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.feature.locations.AddLocationsRoute
import com.xinghou.feature.locations.LocationsRoute
import com.xinghou.feature.settings.SettingsRoute
import com.xinghou.feature.weather.HomeRoute

private object Routes {
    const val HOME = "home"
    const val MANAGE = "locations_manage"
    const val ADD = "locations_add"
    const val SETTINGS = "settings"
}

@Composable
fun XinghouNavHost(container: XinghouContainer) {
    val navController = rememberNavController()
    val motionEnabled = LocalMotionEnabled.current
    val pageIn = motionSpec(motionEnabled, MotionTokens.Transition.pageIn)
    val pageOut = motionSpec(motionEnabled, MotionTokens.Transition.pageOut)
    val slideInSpec = motionSpec(
        motionEnabled,
        tween<IntOffset>(MotionTokens.Transition.pageIn.durationMillis, easing = MotionTokens.EasingEmphasized),
    )
    val slideOutSpec = motionSpec(
        motionEnabled,
        tween<IntOffset>(MotionTokens.Transition.pageOut.durationMillis, easing = MotionTokens.EasingEmphasized),
    )
    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        enterTransition = {
            slideInHorizontally(slideInSpec) { it } + fadeIn(pageIn)
        },
        exitTransition = {
            slideOutHorizontally(slideOutSpec) { -it / 4 } + fadeOut(pageOut)
        },
        popEnterTransition = {
            scaleIn(pageIn, initialScale = 0.96f) + fadeIn(pageIn)
        },
        popExitTransition = {
            scaleOut(pageOut, targetScale = 0.98f) + fadeOut(pageOut)
        },
    ) {
        composable(Routes.HOME) {
            HomeRoute(
                weatherRepository = container.weatherRepository,
                settingsRepository = container.settingsRepository,
                onOpenManage = { navController.navigate(Routes.MANAGE) },
                onOpenAdd = { navController.navigate(Routes.ADD) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.MANAGE) {
            LocationsRoute(
                weatherRepository = container.weatherRepository,
                settingsRepository = container.settingsRepository,
                onBack = { navController.popBackStack() },
                onSelected = { navController.popBackStack() },
                recommendationSession = container.recommendationSession,
            )
        }
        composable(Routes.ADD) {
            AddLocationsRoute(
                weatherRepository = container.weatherRepository,
                onBack = { navController.popBackStack() },
                recommendationSession = container.recommendationSession,
            )
        }
        composable(Routes.SETTINGS) {
            SettingsRoute(
                onBack = { navController.popBackStack() },
                settingsRepository = container.settingsRepository,
            )
        }
    }
}
