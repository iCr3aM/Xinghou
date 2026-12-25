package com.xinghou.weather

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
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
    val duration = if (motionEnabled) 300 else 0
    val pageEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        enterTransition = {
            slideInHorizontally(tween(duration, easing = pageEasing)) { it } +
                fadeIn(tween(duration))
        },
        exitTransition = {
            slideOutHorizontally(tween(duration, easing = pageEasing)) { -it / 4 } +
                fadeOut(tween(duration))
        },
        popEnterTransition = {
            androidx.compose.animation.scaleIn(
                tween(duration, easing = pageEasing),
                initialScale = 0.90f,
            ) + fadeIn(tween(duration))
        },
        popExitTransition = {
            androidx.compose.animation.scaleOut(
                tween(duration, easing = pageEasing),
                targetScale = 0.92f,
            ) + fadeOut(tween(duration))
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
