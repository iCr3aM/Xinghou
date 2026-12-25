package com.xinghou.core.designsystem.theme.tokens

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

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

    // C1：单行实测适配角色（不做反向字号缩放，系统字号放大时由真实测量在 [minSp, base] 内收口）
    val HeroTitle = AdaptiveTextRole(XinghouTypeScale.PageTitle, 12f, 1, FitPolicy.SingleLineFit)
    val HeroCaption = AdaptiveTextRole(XinghouTypeScale.Caption, 10f, 1, FitPolicy.SingleLineFit)
    val HeroStatus = AdaptiveTextRole(XinghouTypeScale.Condition, 8f, 1, FitPolicy.SingleLineFit)
    val PinnedTitle = AdaptiveTextRole(
        XinghouTypeScale.CardTitle.copy(fontSize = 17.sp, lineHeight = 22.sp),
        11f,
        1,
        FitPolicy.SingleLineFit,
    )
    val RowTitle = AdaptiveTextRole(XinghouTypeScale.CardTitle, 11f, 1, FitPolicy.SingleLineFit)
    val RowLabel = AdaptiveTextRole(XinghouTypeScale.Caption, 10f, 1, FitPolicy.SingleLineFit)
    val RowValue = AdaptiveTextRole(XinghouTypeScale.NumericS, 10f, 1, FitPolicy.SingleLineFit)
    val RowMeta = AdaptiveTextRole(XinghouTypeScale.Micro, 10f, 1, FitPolicy.SingleLineFit)
    val CardTemp = AdaptiveTextRole(
        XinghouTypeScale.Metric.copy(fontSize = 26.sp, lineHeight = 28.sp),
        10f,
        1,
        FitPolicy.SingleLineFit,
    )
}
