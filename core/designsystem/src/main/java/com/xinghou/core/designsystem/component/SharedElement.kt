package com.xinghou.core.designsystem.component

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import com.xinghou.core.designsystem.theme.tokens.MotionTokens

/** 导航共享元素作用域（E1）：由 NavHost 在 SharedTransitionLayout 内提供，未提供时修饰符自动退化为普通跳转。 */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

val LocalNavAnimatedVisibilityScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** 首页城市入口与管理页对应卡片的共享元素 key。 */
fun sharedCityKey(bodyId: String): String = "shared_city_$bodyId"

/**
 * 首页↔目的地管理共享元素修饰符（E1）：
 * 作用域缺失（预览/单测/共享元素失效）时原样返回，页面走普通转场，保证直接跳转不崩。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedCityElement(bodyId: String): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val visibility = LocalNavAnimatedVisibilityScope.current ?: return this
    return with(shared) {
        this@sharedCityElement.sharedElement(
            state = rememberSharedContentState(key = sharedCityKey(bodyId)),
            animatedVisibilityScope = visibility,
            boundsTransform = { _, _ ->
                tween<Rect>(MotionTokens.Transition.pageIn.durationMillis, easing = MotionTokens.EasingEmphasized)
            },
        )
    }
}
