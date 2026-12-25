package com.xinghou.core.designsystem.theme.tokens

import androidx.compose.ui.text.TextStyle

/** 文本适配策略：先换行后缩放 / 单行数值缩放 / 禁止压缩。 */
enum class FitPolicy { WrapFirst, SingleLineFit, NoShrink }

/** 角色化自适应文本契约：基准样式、最小可读字号、最大行数与策略统一在此收口。 */
data class AdaptiveTextRole(
    val base: TextStyle,
    val minSp: Float,
    val maxLines: Int,
    val policy: FitPolicy,
)

object AdaptiveTextTokens {
    val PageTitle = AdaptiveTextRole(XinghouTypeScale.PageTitle, 12f, 2, FitPolicy.WrapFirst)
    val SheetTitle = AdaptiveTextRole(XinghouTypeScale.SheetTitle, 12f, 2, FitPolicy.WrapFirst)
    val ItemTitle = AdaptiveTextRole(XinghouTypeScale.CardTitle, 11f, 2, FitPolicy.WrapFirst)
    val Body = AdaptiveTextRole(XinghouTypeScale.Body, 11f, 4, FitPolicy.WrapFirst)
    val Condition = AdaptiveTextRole(XinghouTypeScale.Condition, 10f, 3, FitPolicy.WrapFirst)
    val Caption = AdaptiveTextRole(XinghouTypeScale.Caption, 10f, 3, FitPolicy.WrapFirst)
    val Micro = AdaptiveTextRole(XinghouTypeScale.Micro, 10f, 2, FitPolicy.WrapFirst)
    val Numeric = AdaptiveTextRole(XinghouTypeScale.NumericS, 10f, 1, FitPolicy.SingleLineFit)
    val Metric = AdaptiveTextRole(XinghouTypeScale.Metric, 12f, 1, FitPolicy.SingleLineFit)
    val HeroTemp = AdaptiveTextRole(XinghouTypeScale.DisplayTemp, ComponentTokens.Hero.minTemp.toFloat(), 1, FitPolicy.SingleLineFit)
    val Kicker = AdaptiveTextRole(XinghouTypeScale.Kicker, 10f, 1, FitPolicy.SingleLineFit)
}
