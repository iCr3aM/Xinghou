package com.xinghou.weather

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.compose.animation.core.tween
import com.xinghou.core.designsystem.component.LocalSceneHeroTransition
import com.xinghou.core.designsystem.component.SceneHeroTransitionOverlay
import com.xinghou.core.designsystem.component.SceneHeroTransitionState
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.motionSpec
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.core.weatherscene.LocalWeatherSceneSnapshots
import com.xinghou.core.weatherscene.WeatherSceneSessionHolder
import com.xinghou.core.weatherscene.WeatherSceneSnapshotCache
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

@Composable
fun XinghouNavHost(container: XinghouContainer, sceneHolder: WeatherSceneSessionHolder) {
    val navController = rememberNavController()
    val motionEnabled = LocalMotionEnabled.current
    val pageFade = motionSpec(
        motionEnabled,
        tween<Float>(MotionTokens.Transition.pageFade.durationMillis, easing = MotionTokens.EasingEffects),
    )
    val pageEnter = motionSpec(
        motionEnabled,
        tween<Float>(MotionTokens.Transition.pageFade.durationMillis, easing = MotionTokens.EasingEmphasized),
    )
    val pageBackEnter = motionSpec(
        motionEnabled,
        tween<Float>(
            MotionTokens.Transition.pageFade.durationMillis,
            delayMillis = 70,
            easing = MotionTokens.EasingEmphasized,
        ),
    )
    val underCard = motionSpec(motionEnabled, MotionTokens.Transition.underCard)
    val retainSource = motionSpec(motionEnabled, MotionTokens.Transition.retainSource)
    val pageOut = motionSpec(
        motionEnabled,
        tween<Float>(MotionTokens.Transition.pageFade.durationMillis, easing = MotionTokens.EasingEffects),
    )
    // 会话提升到导航层：进入管理/添加页时仅分离 Surface，返回首页续用同一 EGL 上下文与纹理。
    val sceneTransition = remember { SceneHeroTransitionState() }
    val snapshotCache = remember { WeatherSceneSnapshotCache() }
    DisposableEffect(sceneHolder) {
        onDispose {
            sceneTransition.clear()
            snapshotCache.updateSession(null)
            sceneHolder.release()
        }
    }
    CompositionLocalProvider(
        LocalSceneHeroTransition provides sceneTransition,
        LocalWeatherSceneSnapshots provides snapshotCache,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = Routes.HOME,
                // 城市场景过渡统一由 SceneHeroTransitionOverlay 驱动：
                // 管理页→首页时首页直接作为目标底层出现，不再叠加整页淡入/缩放；
                // 管理页退场只做轻量淡出，避免与卡片放大形成双动画。
                enterTransition = {
                    if (initialState.destination.route == Routes.MANAGE &&
                        targetState.destination.route == Routes.HOME
                    ) {
                        EnterTransition.None
                    } else {
                        fadeIn(pageEnter)
                    }
                },
                exitTransition = {
                    // 给共享容器留出目标首轮布局的时间，不能在锚点生成前先撤下来源页。
                    when {
                        initialState.destination.route == Routes.HOME && targetState.destination.route == Routes.MANAGE -> fadeOut(underCard)
                        sceneTransition.active != null -> fadeOut(retainSource)
                        else -> fadeOut(pageOut)
                    }
                },
                popEnterTransition = {
                    if (initialState.destination.route == Routes.MANAGE &&
                        targetState.destination.route == Routes.HOME
                    ) {
                        EnterTransition.None
                    } else {
                        fadeIn(pageBackEnter)
                    }
                },
                popExitTransition = {
                    fadeOut(if (sceneTransition.active != null) retainSource else pageOut)
                },
            ) {
                composable(Routes.HOME) {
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
                composable(Routes.MANAGE) {
                    LocationsRoute(
                        weatherRepository = container.weatherRepository,
                        settingsRepository = container.settingsRepository,
                        onBack = { navController.popBackStack() },
                        onSelected = { navController.navigateHomeClearingStack() },
                        recommendationSession = container.recommendationSession,
                    )
                }
                composable(Routes.ADD) {
                    AddLocationsRoute(
                        weatherRepository = container.weatherRepository,
                        onBack = { navController.popBackStack() },
                        recommendationSession = container.recommendationSession,
                        onAdded = { navController.navigateHomeClearingStack() },
                    )
                }
                composable(Routes.SETTINGS) {
                    SettingsRoute(
                        onBack = { navController.popBackStack() },
                        settingsRepository = container.settingsRepository,
                    )
                }
            }
            SceneHeroTransitionOverlay(
                state = sceneTransition,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
