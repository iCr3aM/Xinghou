package com.xinghou.core.designsystem.component

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextRole
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.FitPolicy
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.model.fitSingleLineSp

/**
 * 角色最小可读字号对应的实际行高（dp），按当前系统字号换算；
 * 供 Hero 高度预算等布局收口使用，避免在 feature 内散落裸 sp。
 */
fun adaptiveMinLineHeightDp(role: AdaptiveTextRole, density: Density): Dp {
    val ratio = role.base.lineHeight.value / role.base.fontSize.value
    return with(density) { (role.minSp * ratio).sp.toDp() }
}

/**
 * 角色化文本：系统字号自然生效（sp 不做反向缩放）。
 * WrapFirst 先保留基准字号换行；SingleLineFit 用真实文本测量在 [minSp, base] 内找可放下的最大字号。
 * [maxSp] 可覆盖基准字号上限（如 Hero 按屏宽或横屏选择 64–104sp）。
 */
@Composable
fun XinghouText(
    text: String,
    role: AdaptiveTextRole,
    modifier: Modifier = Modifier,
    color: Color = LocalXinghouColors.current.inkPrimary,
    textAlign: TextAlign? = null,
    fontWeight: FontWeight? = null,
    maxWidth: Dp? = null,
    maxLines: Int = role.maxLines,
    minLines: Int = 1,
    maxSp: Float? = null,
    overflow: TextOverflow = TextOverflow.Clip,
    lineBreak: LineBreak? = null,
    shadow: Shadow? = null,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val resolvedSp: TextUnit = remember(text, role, maxLines, maxWidth, maxSp, fontWeight, density) {
        val baseSp = maxSp ?: role.base.fontSize.value
        if (role.policy != FitPolicy.SingleLineFit || maxWidth == null) {
            baseSp.sp
        } else {
            val maxPx = with(density) { maxWidth.toPx() }.toInt().coerceAtLeast(1)
            val lineHeightRatio = role.base.lineHeight.value / role.base.fontSize.value
            val measureStyle = role.base.copy(fontWeight = fontWeight ?: role.base.fontWeight)
            fitSingleLineSp(baseSp, role.minSp) { sp ->
                val layout = measurer.measure(
                    text = AnnotatedString(text),
                    style = measureStyle.copy(fontSize = sp.sp, lineHeight = (sp * lineHeightRatio).sp),
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    softWrap = false,
                    constraints = Constraints(maxWidth = maxPx),
                )
                !layout.hasVisualOverflow && layout.size.width <= maxPx
            }.sp
        }
    }
    val base = role.base
    val lineHeight = (base.lineHeight.value / base.fontSize.value * resolvedSp.value).sp
    val style = base.copy(
        color = color,
        fontSize = resolvedSp,
        lineHeight = lineHeight,
        fontWeight = fontWeight ?: base.fontWeight,
        textAlign = textAlign ?: base.textAlign,
        lineBreak = lineBreak ?: base.lineBreak,
        shadow = shadow ?: base.shadow,
    )
    Text(
        text = text,
        modifier = modifier,
        style = style,
        maxLines = maxLines,
        minLines = minLines,
        overflow = overflow,
    )
}

/**
 * 兼容旧调用：Caption 角色的默认便捷入口。
 */
@Composable
fun XinghouCaption(text: String, modifier: Modifier = Modifier, color: Color = LocalXinghouColors.current.inkSecondary) {
    XinghouText(text = text, role = AdaptiveTextTokens.Caption, modifier = modifier, color = color)
}
