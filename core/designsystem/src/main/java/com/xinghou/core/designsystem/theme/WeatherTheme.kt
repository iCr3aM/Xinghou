package com.xinghou.core.designsystem.theme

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
                contentMid = Color(0xFF25150E),
                contentBottom = Color(0xFF150C09),
                cardTint = Color(0xB3472B1C),
                cardStroke = Color(0x1FFFE6CC),
                divider = Color(0x14FFE6CC),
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
                contentMid = Color(0xFF20140F),
                contentBottom = Color(0xFF120C0A),
                cardTint = Color(0xB3452B22),
                cardStroke = Color(0x1FFFE1CC),
                divider = Color(0x14FFE1CC),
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
                contentMid = Color(0xFF1C1314),
                contentBottom = Color(0xFF110C0D),
                cardTint = Color(0xB33B2A2A),
                cardStroke = Color(0x1FFFE2D2),
                divider = Color(0x14FFE2D2),
                textSecondary = Color(0xCCF3E6D8),
            )
            else -> defaultPalette(scene.topColor, scene.midColor, scene.bottomColor,
                scene.contentTopColor, scene.contentBottomColor, accentStart, accentMid, accentEnd, 0f)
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
            contentMid = if (snow) Color(0xFF151D30) else Color(0xFF101728),
            contentBottom = if (snow) Color(0xFF0C1222) else Color(0xFF0A0F1E),
            cardTint = if (snow) Color(0xB32E3A54) else Color(0xB3233350),
            cardStroke = if (snow) Color(0x1FDFEAFF) else Color(0x1FD7E4FF),
            divider = if (snow) Color(0x14DFEAFF) else Color(0x14D7E4FF),
            textSecondary = if (snow) Color(0xCCE4ECFF) else Color(0xCCDCE6FF),
        )
    }
    return defaultPalette(
        scene.topColor, scene.midColor, scene.bottomColor,
        scene.contentTopColor, scene.contentBottomColor,
        accentStart, accentMid, accentEnd, 0f,
    )
}

private fun defaultPalette(
    topColor: Long,
    midColor: Long,
    bottomColor: Long,
    contentTopColor: Long,
    contentBottomColor: Long,
    accentStart: Color,
    accentMid: Color,
    accentEnd: Color,
    dustLevel: Float,
): HeroPalette {
    val contentTop = Color(contentTopColor)
    val contentBottom = Color(contentBottomColor)
    return HeroPalette(
        top = Color(topColor),
        mid = Color(midColor),
        bottom = Color(bottomColor),
        accentStart = accentStart,
        accentMid = accentMid,
        accentEnd = accentEnd,
        dustLevel = dustLevel,
        contentTop = contentTop,
        contentMid = lerp(contentTop, contentBottom, 0.5f),
        contentBottom = contentBottom,
        cardTint = XinghouTokens.CardTint,
        cardStroke = XinghouTokens.CardStroke,
        divider = Color.White.copy(alpha = 0.08f),
        textSecondary = XinghouTokens.TextSecondary,
    )
}
