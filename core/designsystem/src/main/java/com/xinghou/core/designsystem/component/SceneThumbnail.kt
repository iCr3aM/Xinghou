package com.xinghou.core.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.scene.heroPalette
import com.xinghou.core.weatherscene.FramePlanner
import com.xinghou.core.weatherscene.QualityTier
import com.xinghou.core.weatherscene.StaticSceneBackdrop
import com.xinghou.core.weatherscene.WeatherSceneAdapter

/**
 * 管理页卡片场景预览：复用新引擎同源配置与预烘焙整景叠加图，后台缓存位图；
 * 不起 GL 会话、不读取第三方图片，与首页场景保持同一美术语言。
 */
@Composable
fun SceneThumbnail(
    body: CelestialBody,
    modifier: Modifier = Modifier,
    fallbackColors: (() -> List<Color>)? = null,
) {
    val plan = remember(body.id, body.condition, body.scene, body.solarElevationDeg, body.solarAzimuthDeg) {
        val spec = WeatherSceneAdapter.from(body, heroPalette(body))
        FramePlanner.plan(spec, QualityTier.LITE, body.id)
    }
    Box(modifier = modifier) {
        StaticSceneBackdrop(
            plan = plan,
            modifier = Modifier.matchParentSize(),
            overlayAlpha = 1f,
        )
    }
}
