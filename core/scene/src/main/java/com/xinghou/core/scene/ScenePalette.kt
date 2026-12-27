package com.xinghou.core.scene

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
            condition.contains("水冰云") || condition.contains("极冠云") -> HeroPalette(
                top = Color(0xFF2B2634),
                mid = Color(0xFF6A5E72),
                bottom = Color(0xFF1D1A26),
                accentStart = accentStart,
                accentMid = accentMid,
                accentEnd = accentEnd,
                dustLevel = 0.12f,
                contentTop = Color(0xFF2A2532),
                contentMid = Color(0xFF1E1A26),
                contentBottom = Color(0xFF13101A),
                cardTint = GlassCardTint,
                cardStroke = GlassCardStroke,
                divider = GlassDivider,
                textSecondary = Color(0xCCE9E4F2),
            )
            condition.contains("霜") -> HeroPalette(
                top = Color(0xFF232A38),
                mid = Color(0xFF4C5A70),
                bottom = Color(0xFF161C28),
                accentStart = accentStart,
                accentMid = accentMid,
                accentEnd = accentEnd,
                dustLevel = 0.06f,
                contentTop = Color(0xFF222836),
                contentMid = Color(0xFF181D29),
                contentBottom = Color(0xFF10141D),
                cardTint = GlassCardTint,
                cardStroke = GlassCardStroke,
                divider = GlassDivider,
                textSecondary = Color(0xCCE2E9F4),
            )
            else -> defaultPalette(scene.topColor, scene.midColor, scene.bottomColor,
                accentStart, accentMid, accentEnd, 0f)
        }
    }
    val elevation = body.solarElevationDeg
    val daylight = ((elevation + 6.0) / 12.0).coerceIn(0.0, 1.0).toFloat()
    val twilight = if (elevation in -12.0..8.0) (1.0 - kotlin.math.abs(elevation) / 12.0).coerceIn(0.0, 1.0).toFloat() else 0f
    if (body.parentBodyId == "earth" && body.condition.contains("晴") && !body.condition.contains("夜间")) {
        val day = HeroPalette(
            top = lerp(Color(0xFF131B38), Color(0xFF234C82), daylight),
            mid = lerp(Color(0xFF283A62), Color(0xFF5E8DB8), daylight),
            bottom = lerp(Color(0xFF18223E), Color(0xFF3A6289), daylight),
            accentStart = accentStart, accentMid = accentMid, accentEnd = accentEnd, dustLevel = 0f,
            contentTop = lerp(Color(0xFF10172C), Color(0xFF1B3354), daylight),
            contentMid = lerp(Color(0xFF0C1224), Color(0xFF12243D), daylight),
            contentBottom = Color(0xFF0A0E1C),
            cardTint = GlassCardTint, cardStroke = GlassCardStroke, divider = GlassDivider,
            textSecondary = Color(0xCCE6EEF8),
        )
        return day.copy(top = lerp(day.top, Color(0xFFB4643A), twilight * 0.55f), mid = lerp(day.mid, Color(0xFFC98252), twilight * 0.45f))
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
    val base = defaultPalette(
        scene.topColor, scene.midColor, scene.bottomColor,
        accentStart, accentMid, accentEnd, 0f,
    )
    if (body.parentBodyId == "mars" || body.parentBodyId == "moon" || body.parentBodyId == "mercury" || body.parentBodyId == "pluto") {
        val dim = 0.55f + 0.45f * daylight
        val dark = Color(0xFF080A14)
        val dimmed = base.copy(
            top = lerp(dark, base.top, dim),
            mid = lerp(dark, base.mid, dim),
            bottom = lerp(dark, base.bottom, dim),
            contentTop = lerp(Color(0xFF070810), base.contentTop, 0.72f + 0.28f * daylight),
        )
        return if (twilight > 0f && body.parentBodyId == "mars") {
            dimmed.copy(
                top = lerp(dimmed.top, Color(0xFF1E355C), twilight * 0.5f),
                mid = lerp(dimmed.mid, Color(0xFF6C4A58), twilight * 0.35f),
            )
        } else dimmed
    }
    return base.copy(top = lerp(base.top, Color(0xFF8A5A34), twilight * 0.25f))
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

