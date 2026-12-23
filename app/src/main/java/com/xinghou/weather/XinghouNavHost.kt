package com.xinghou.weather

import androidx.compose.runtime.Composable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.xinghou.feature.locations.LocationsRoute
import com.xinghou.feature.settings.SettingsRoute
import com.xinghou.feature.weather.HomeRoute

private object Routes {
    const val HOME = "home"
    const val LOCATIONS = "locations"
    const val SETTINGS = "settings"
}

@Composable
fun XinghouNavHost(container: XinghouContainer) {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        enterTransition = { fadeIn(tween(200)) },
        exitTransition = { fadeOut(tween(160)) },
        popEnterTransition = { fadeIn(tween(200)) },
        popExitTransition = { fadeOut(tween(160)) },
    ) {
        composable(Routes.HOME) {
            HomeRoute(
                weatherRepository = container.weatherRepository,
                settingsRepository = container.settingsRepository,
                onOpenLocations = { navController.navigate(Routes.LOCATIONS) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.LOCATIONS) {
            LocationsRoute(
                weatherRepository = container.weatherRepository,
                settingsRepository = container.settingsRepository,
                onBack = { navController.popBackStack() },
                onSelected = { navController.popBackStack() },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsRoute(onBack = { navController.popBackStack() })
        }
    }
}