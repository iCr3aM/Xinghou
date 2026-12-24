package com.xinghou.core.designsystem.theme

import androidx.compose.ui.graphics.Brush

/** 兼容入口：色板与推导已迁入 :core:scene；设计系统通过类型别名继续引用。 */
typealias HeroPalette = com.xinghou.core.scene.HeroPalette

fun heroPalette(body: com.xinghou.core.model.CelestialBody): HeroPalette =
    com.xinghou.core.scene.heroPalette(body)

fun pageGradientBrush(palette: HeroPalette, heroFraction: Float): Brush {
    val heroEnd = heroFraction.coerceIn(0.35f, 0.68f) * 0.94f
    val contentMidStop = heroEnd + (1f - heroEnd) * 0.26f
    return Brush.verticalGradient(
        colorStops = arrayOf(
            0f to palette.top,
            (heroFraction.coerceIn(0.35f, 0.68f) * 0.5f) to palette.mid,
            heroEnd to palette.bottom,
            contentMidStop to palette.contentMid,
            1f to palette.contentBottom,
        ),
    )
}
