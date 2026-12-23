package com.xinghou.core.designsystem.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.xinghou.core.model.CelestialBody

/**
 * 整页天气主题：Hero 场景色板与下方内容背景、卡片 tint、描边、分隔线、次级文字
 * 由同一套 {当日天气} 状态推导，保证上下自然衔接、随天气联动。
 */
data class HeroPalette(
    val top: Color,
    val mid: Color,
    val bottom: Color,
    val accentStart: Color,
    val accentMid: Color,
    val accentEnd: Color,
    val dustLevel: Float,
    val contentTop: Color,
    val contentMid: Color,
    val contentBottom: Color,
    val cardTint: Color,
    val cardStroke: Color,
    val divider: Color,
    val textSecondary: Color,
)

/** 按当前天气状态推导整页色板：火星沙尘分级改色，地球雨雪降温，其余天体沿用场景色板。 */
fun heroPalette(body: CelestialBody): HeroPalette {
    val scene = body.scene
    val accentStart = Color(scene.accentStartColor)
    val accentMid = Color(scene.accentMidColor)
    val accentEnd = Color(scene.accentEndColor)
    if (body.parentBodyId == "mars") {
        val condition = body.condition
        return when {
            condition.contains("尘暴") -> HeroPalette(
                top = Color(0xFF3B2410),
                mid = Color(0xFF7A4A1E),
                bottom = Color(0xFF241208),
                accentStart = accentStart,
                accentMid = accentMid,
                accentEnd = accentEnd,
                dustLevel = 1.0f,
                contentTop = Color(0xFF3A2314),
                contentMid = Color(0xFF2A170E),
                contentBottom = Color(0xFF1A0F0A),
                cardTint = GlassCardTint,
                cardStroke = GlassCardStroke,
                divider = GlassDivider,
                textSecondary = Color(0xCCF6E7D6),
            )
            condition.contains("高尘") -> HeroPalette(
                top = Color(0xFF33201A),
                mid = Color(0xFF6B3B1B),
                bottom = Color(0xFF1F110F),
                accentStart = accentStart,
                accentMid = accentMid,
                accentEnd = accentEnd,
                dustLevel = 0.68f,
                contentTop = Color(0xFF33201A),
                contentMid = Color(0xFF23140F),
                contentBottom = Color(0xFF150C0A),
                cardTint = GlassCardTint,
                cardStroke = GlassCardStroke,
                divider = GlassDivider,
                textSecondary = Color(0xCCF3E4D4),
            )
            condition.contains("扬尘") -> HeroPalette(
                top = Color(0xFF2E1E1C),
                mid = Color(0xFF5C3220),
                bottom = Color(0xFF1C1212),
                accentStart = accentStart,
                accentMid = accentMid,
                accentEnd = accentEnd,
                dustLevel = 0.35f,
                contentTop = Color(0xFF2E1E1C),
                contentMid = Color(0xFF1F1414),
                contentBottom = Color(0xFF120D0D),
                cardTint = GlassCardTint,
                cardStroke = GlassCardStroke,
                divider = GlassDivider,
                textSecondary = Color(0xCCF3E6D8),
            )
            else -> defaultPalette(scene.topColor, scene.midColor, scene.bottomColor,
                accentStart, accentMid, accentEnd, 0f)
        }
    }
    if (body.parentBodyId == "earth" && (body.condition.contains("雨") || body.condition.contains("雪"))) {
        val snow = body.condition.contains("雪")
        val top = if (snow) Color(0xFF232B3E) else Color(0xFF141C30)
        val mid = if (snow) Color(0xFF39445C) else Color(0xFF1F2E4C)
        return HeroPalette(
            top = top,
            mid = mid,
            bottom = Color(scene.bottomColor),
            accentStart = accentStart,
            accentMid = accentMid,
            accentEnd = accentEnd,
            dustLevel = 0f,
            contentTop = if (snow) Color(0xFF232B3E) else Color(0xFF141C30),
            contentMid = if (snow) Color(0xFF1A2338) else Color(0xFF101828),
            contentBottom = if (snow) Color(0xFF101726) else Color(0xFF0B101E),
            cardTint = GlassCardTint,
            cardStroke = GlassCardStroke,
            divider = GlassDivider,
            textSecondary = if (snow) Color(0xCCE4ECFF) else Color(0xCCDCE6FF),
        )
    }
    return defaultPalette(
        scene.topColor, scene.midColor, scene.bottomColor,
        accentStart, accentMid, accentEnd, 0f,
    )
}

private val GlassCardTint = Color.White.copy(alpha = 0.075f)
private val GlassCardStroke = Color.White.copy(alpha = 0.12f)
private val GlassDivider = Color.White.copy(alpha = 0.08f)

private fun defaultPalette(
    topColor: Long,
    midColor: Long,
    bottomColor: Long,
    accentStart: Color,
    accentMid: Color,
    accentEnd: Color,
    dustLevel: Float,
): HeroPalette {
    val sceneMid = Color(midColor)
    val sceneBottom = Color(bottomColor)
    val contentTop = lerp(sceneBottom, sceneMid, 0.20f)
    val contentBottom = lerp(contentTop, Color(0xFF0A0A0D), 0.56f)
    return HeroPalette(
        top = Color(topColor),
        mid = sceneMid,
        bottom = sceneBottom,
        accentStart = accentStart,
        accentMid = accentMid,
        accentEnd = accentEnd,
        dustLevel = dustLevel,
        contentTop = contentTop,
        contentMid = lerp(contentTop, contentBottom, 0.48f),
        contentBottom = contentBottom,
        cardTint = GlassCardTint,
        cardStroke = GlassCardStroke,
        divider = GlassDivider,
        textSecondary = Color.White.copy(alpha = 0.72f),
    )
}

/**
 * 整页单一连续渐变：Hero 场景只负责顶部绘制并向下淡出，内容区不是第二张背景，
 * 而是同一张渐变自然延续，从根上消除 Hero 与内容区的硬边界。
 */
fun pageGradientBrush(palette: HeroPalette, heroFraction: Float): Brush {
    val heroEnd = heroFraction.coerceIn(0.35f, 0.68f) * 0.94f
    val contentMidStop = heroEnd + (1f - heroEnd) * 0.18f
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
