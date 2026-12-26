package com.xinghou.core.domain.advice

import com.xinghou.core.model.AdviceIcon
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.LifeAdvice
import com.xinghou.core.model.WindUnit
import kotlin.math.abs

data class DayAdviceContent(val label: String, val icon: AdviceIcon)

private enum class WeatherBucket { STORM, SNOW, RAIN, DUST, WIND, COLD, HOT, WARM, MILD, SPECIAL_SKY }

private enum class AdviceFamily {
    OUTFIT, SUN, WIND_RAIN, WATER, VIEW, PULSE, SLEEP, PRESSURE_LIKE, CARRY, CONTACT, OTHER,
}

private fun labelFor(family: AdviceFamily, bucket: WeatherBucket, selected: LifeAdvice, spreadK: Double): String =
    when (family) {
        AdviceFamily.OUTFIT -> when {
            bucket == WeatherBucket.COLD || bucket == WeatherBucket.SNOW -> "防寒"
            bucket == WeatherBucket.HOT -> "轻装"
            spreadK >= 12.0 -> "分层"
            else -> "穿搭"
        }
        AdviceFamily.SUN -> when (bucket) {
            WeatherBucket.SPECIAL_SKY -> "护目"
            WeatherBucket.DUST -> "遮阳"
            else -> "防晒"
        }
        AdviceFamily.WIND_RAIN -> when (bucket) {
            WeatherBucket.RAIN -> "防雨"
            WeatherBucket.SNOW -> "防雪"
            WeatherBucket.STORM -> "防雷"
            WeatherBucket.DUST -> "防尘"
            WeatherBucket.WIND -> "防风"
            WeatherBucket.SPECIAL_SKY -> "防护"
            WeatherBucket.HOT -> "遮阳"
            else -> "出行"
        }
        AdviceFamily.WATER -> when (bucket) {
            WeatherBucket.HOT -> "防暑"
            WeatherBucket.SPECIAL_SKY -> "润护"
            else -> "补水"
        }
        AdviceFamily.VIEW -> when (bucket) {
            WeatherBucket.SPECIAL_SKY -> "窗口"
            WeatherBucket.RAIN -> "雨歇"
            WeatherBucket.SNOW -> "赏雪"
            else -> "观景"
        }
        AdviceFamily.PULSE -> when (bucket) {
            WeatherBucket.RAIN, WeatherBucket.STORM -> "室内"
            WeatherBucket.HOT -> "早晚"
            WeatherBucket.COLD, WeatherBucket.SNOW -> "热身"
            else -> "活动"
        }
        AdviceFamily.SLEEP -> when (bucket) {
            WeatherBucket.HOT -> "午休"
            WeatherBucket.COLD, WeatherBucket.SNOW -> "早睡"
            else -> "作息"
        }
        AdviceFamily.PRESSURE_LIKE -> "舒缓"
        AdviceFamily.CARRY -> when (bucket) {
            WeatherBucket.RAIN, WeatherBucket.SNOW -> "防水"
            WeatherBucket.SPECIAL_SKY -> "收纳"
            else -> "随行"
        }
        AdviceFamily.CONTACT -> "联络"
        AdviceFamily.OTHER -> selected.label.take(4).ifBlank { "留意" }
    }

/** 三日生活建议：按所选主题族与当日天气/温度/风况映射短标签，不再生成口号式短句。 */
fun dailyAdviceFor(
    day: ForecastDay,
    selected: LifeAdvice,
    special: Boolean = false,
): DayAdviceContent {
    val cond = day.condition.trim().ifBlank { day.nightCondition.trim().ifBlank { "日常" } }
    val lowK = day.lowK
    val highK = day.highK
    val wind = day.wind
    val highCEff = highK?.let { it - 273.15 } ?: day.highC.toDouble()
    val lowCEff = lowK?.let { it - 273.15 } ?: day.lowC.toDouble()
    val spreadK = if (highK != null && lowK != null) abs(highK - lowK) else abs(highCEff - lowCEff)
    val specialLike = special || highK != null || lowK != null
    val windy = (wind?.unit == WindUnit.MPS && wind.speed >= 8.0) ||
        cond.contains("强风") || cond.contains("大风") || cond.contains("急流")
    val cold = lowCEff <= 2.0
    val hot = highCEff >= 30.0

    val bucket = when {
        specialLike -> WeatherBucket.SPECIAL_SKY
        cond.contains("雷") || cond.contains("雹") -> WeatherBucket.STORM
        cond.contains("雪") || cond.contains("霜") -> WeatherBucket.SNOW
        cond.contains("雨") -> WeatherBucket.RAIN
        cond.contains("尘") || cond.contains("沙") || cond.contains("霾") -> WeatherBucket.DUST
        windy || cond.contains("风") -> WeatherBucket.WIND
        cold -> WeatherBucket.COLD
        hot -> WeatherBucket.HOT
        highCEff >= 26.0 -> WeatherBucket.WARM
        else -> WeatherBucket.MILD
    }

    val family = when (selected.icon) {
        AdviceIcon.SUIT, AdviceIcon.THERMO -> AdviceFamily.OUTFIT
        AdviceIcon.SUN -> AdviceFamily.SUN
        AdviceIcon.WIND, AdviceIcon.DUST, AdviceIcon.STORM, AdviceIcon.SHIELD -> AdviceFamily.WIND_RAIN
        AdviceIcon.WATER -> AdviceFamily.WATER
        AdviceIcon.OBSERVE -> AdviceFamily.VIEW
        AdviceIcon.PULSE -> AdviceFamily.PULSE
        AdviceIcon.SLEEP -> AdviceFamily.SLEEP
        AdviceIcon.PRESSURE -> AdviceFamily.PRESSURE_LIKE
        AdviceIcon.EQUIPMENT -> AdviceFamily.CARRY
        AdviceIcon.SIGNAL -> AdviceFamily.CONTACT
        else -> AdviceFamily.OTHER
    }

    val label = labelFor(family, bucket, selected, spreadK).take(4).ifBlank { "留意" }
    return DayAdviceContent(label, selected.icon)
}
