package com.xinghou.weather

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.xinghou.feature.knowledge.KnowledgeRoute
import com.xinghou.feature.locations.LocationsRoute
import com.xinghou.feature.settings.SettingsRoute
import com.xinghou.feature.weather.HomeRoute

private object Routes {
    const val HOME = "home"
    const val LOCATIONS = "locations"
    const val KNOWLEDGE = "knowledge"
    const val SETTINGS = "settings"
}

@Composable
fun XinghouNavHost(container: XinghouContainer) {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
    ) {
        composable(Routes.HOME) {
            HomeRoute(
                weatherRepository = container.weatherRepository,
                settingsRepository = container.settingsRepository,
                onOpenLocations = { navController.navigate(Routes.LOCATIONS) },
                onOpenKnowledge = { navController.navigate(Routes.KNOWLEDGE) },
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
        composable(Routes.KNOWLEDGE) {
            KnowledgeRoute(
                knowledgeRepository = container.knowledgeRepository,
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsRoute(
                settingsRepository = container.settingsRepository,
                onBack = { navController.popBackStack() },
            )
        }
    }
}