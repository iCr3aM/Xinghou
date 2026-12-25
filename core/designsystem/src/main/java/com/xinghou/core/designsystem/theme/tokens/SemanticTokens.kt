package com.xinghou.core.designsystem.theme.tokens

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.xinghou.core.model.AccentColorPolicy

/** 第 2 层语义色：按用途命名，深色唯一主题。 */
data class XinghouColors(
    val canvas: Color,
    val plate: Color,
    val plateRaised: Color,
    val plateInset: Color,
    val sheet: Color,
    val control: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkTertiary: Color,
    val accent: Color,
    val accentFunctional: Color,
    val onAccent: Color,
    val scrimStrong: Color,
    val scrimSoft: Color,
    val statusInfo: Color,
    val statusNotice: Color,
    val statusWarn: Color,
    val statusSevere: Color,
    val statusContainerInfo: Color,
    val statusContainerNotice: Color,
    val statusContainerWarn: Color,
    val statusContainerSevere: Color,
    val focusRing: Color,
    val dataRangeTrack: Color,
    val dataRangeCold: Color,
    val dataRangeHot: Color,
    val divider: Color,
)

val LocalXinghouColors = staticCompositionLocalOf { defaultXinghouColors() }

/** 由场景强调色派生语义色：卡片保持不透明，仅做 ≤6% 微调。 */
fun xinghouColors(sceneAccent: Color? = null): XinghouColors = defaultXinghouColors(sceneAccent)

fun defaultXinghouColors(sceneAccent: Color? = null): XinghouColors {
    val accent = sceneAccent ?: PrimitiveTokens.Aurora
    val fa = AccentColorPolicy.resolve(sceneAccent?.toArgb()?.toLong())
    val accentFunctional = Color(fa.accentArgb)
    val plate = if (sceneAccent == null) {
        PrimitiveTokens.Obsidian
    } else {
        lerp(PrimitiveTokens.Obsidian, sceneAccent, 0.06f)
    }
    val plateRaised = if (sceneAccent == null) {
        PrimitiveTokens.Basalt
    } else {
        lerp(PrimitiveTokens.Basalt, sceneAccent, 0.06f)
    }
    return XinghouColors(
        canvas = PrimitiveTokens.Void,
        plate = plate,
        plateRaised = plateRaised,
        plateInset = PrimitiveTokens.Slate,
        sheet = PrimitiveTokens.Basalt,
        control = PrimitiveTokens.Basalt,
        hairline = PrimitiveTokens.White.copy(alpha = 0.08f),
        hairlineStrong = PrimitiveTokens.White.copy(alpha = 0.14f),
        inkPrimary = PrimitiveTokens.Ink1,
        inkSecondary = PrimitiveTokens.Ink2,
        inkTertiary = PrimitiveTokens.Ink3,
        accent = accent,
        accentFunctional = accentFunctional,
        onAccent = Color(fa.onAccentArgb),
        scrimStrong = PrimitiveTokens.Black.copy(alpha = 0.55f),
        scrimSoft = PrimitiveTokens.Black.copy(alpha = 0.30f),
        statusInfo = PrimitiveTokens.SignalInfo,
        statusNotice = PrimitiveTokens.SignalNotice,
        statusWarn = PrimitiveTokens.SignalWarn,
        statusSevere = PrimitiveTokens.SignalSevere,
        statusContainerInfo = PrimitiveTokens.SignalInfo.copy(alpha = 0.14f),
        statusContainerNotice = PrimitiveTokens.SignalNotice.copy(alpha = 0.14f),
        statusContainerWarn = PrimitiveTokens.SignalWarn.copy(alpha = 0.14f),
        statusContainerSevere = PrimitiveTokens.SignalSevere.copy(alpha = 0.14f),
        focusRing = accentFunctional.copy(alpha = 0.80f),
        dataRangeTrack = PrimitiveTokens.Slate,
        dataRangeCold = PrimitiveTokens.TempCold,
        dataRangeHot = PrimitiveTokens.TempHot,
        divider = PrimitiveTokens.White.copy(alpha = 0.08f),
    )
}
