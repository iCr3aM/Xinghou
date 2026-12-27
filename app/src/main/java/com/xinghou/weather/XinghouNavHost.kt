package com.xinghou.weather

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.xinghou.core.designsystem.component.LocalNavAnimatedVisibilityScope
import com.xinghou.core.designsystem.component.LocalSharedTransitionScope
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.motionSpec
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.core.weatherscene.WeatherSceneSessionHolder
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

/** 选城/搜索添加返回：清掉管理/添加等中间页，直接落到首页（路由去重，不重复压栈）。 */
private fun NavHostController.navigateHomeClearingStack() {
    navigate(Routes.HOME) {
        popUpTo(Routes.HOME) { inclusive = false }
        launchSingleTop = true
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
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
    // 会话提升到导航层：进入管理/添加页时仅分离 Surface，返回首页续用同一 EGL 上下文与纹理。
    val sceneHolder = remember { WeatherSceneSessionHolder() }
    DisposableEffect(sceneHolder) {
        onDispose { sceneHolder.release() }
    }
    SharedTransitionLayout {
        val sharedScope = this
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
                val navVisibility = this
                CompositionLocalProvider(
                    LocalSharedTransitionScope provides sharedScope,
                    LocalNavAnimatedVisibilityScope provides navVisibility,
                ) {
                    HomeRoute(
                        weatherRepository = container.weatherRepository,
                        settingsRepository = container.settingsRepository,
                        onOpenManage = {
                            navController.navigate(Routes.MANAGE) { launchSingleTop = true }
                        },
                        onOpenAdd = {
                            navController.navigate(Routes.ADD) { launchSingleTop = true }
                        },
                        onOpenSettings = {
                            navController.navigate(Routes.SETTINGS) { launchSingleTop = true }
                        },
                        sceneHolder = sceneHolder,
                    )
                }
            }
            composable(Routes.MANAGE) {
                val navVisibility = this
                CompositionLocalProvider(
                    LocalSharedTransitionScope provides sharedScope,
                    LocalNavAnimatedVisibilityScope provides navVisibility,
                ) {
                    LocationsRoute(
                        weatherRepository = container.weatherRepository,
                        settingsRepository = container.settingsRepository,
                        onBack = { navController.popBackStack() },
                        onSelected = { navController.navigateHomeClearingStack() },
                        recommendationSession = container.recommendationSession,
                    )
                }
            }
            composable(Routes.ADD) {
                val navVisibility = this
                CompositionLocalProvider(
                    LocalSharedTransitionScope provides sharedScope,
                    LocalNavAnimatedVisibilityScope provides navVisibility,
                ) {
                    AddLocationsRoute(
                        weatherRepository = container.weatherRepository,
                        onBack = { navController.popBackStack() },
                        recommendationSession = container.recommendationSession,
                        onAdded = { navController.navigateHomeClearingStack() },
                    )
                }
            }
            composable(Routes.SETTINGS) {
                SettingsRoute(
                    onBack = { navController.popBackStack() },
                    settingsRepository = container.settingsRepository,
                )
            }
        }
    }
}
