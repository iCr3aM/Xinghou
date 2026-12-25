package com.xinghou.core.domain.advice

import com.xinghou.core.model.AdviceIcon
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.LifeAdvice
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit
import com.xinghou.core.model.WindUnit
import kotlin.math.abs

data class DayAdviceContent(val label: String, val summary: String, val icon: AdviceIcon)

private const val MAX_SUMMARY_EM = 15.5f
private const val MAX_SUMMARY_LEN = 18

private enum class WeatherBucket { STORM, SNOW, RAIN, DUST, WIND, COLD, HOT, WARM, MILD, SPECIAL_SKY }

private enum class AdviceFamily {
    OUTFIT, SUN, WIND_RAIN, WATER, VIEW, PULSE, SLEEP, PRESSURE_LIKE, CARRY, CONTACT, OTHER,
}

private fun emUnitsWidth(text: String): Float {
    var w = 0.0f
    for (ch in text) {
        w += when {
            ch.code >= 0x2E80 || ch == '，' || ch == '。' || ch == '；' -> 1.0f
            ch == ' ' -> 0.35f
            else -> 0.6f
        }
    }
    return w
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

private fun candidatesFor(
    family: AdviceFamily,
    bucket: WeatherBucket,
    cond: String,
    cold: Boolean,
    windy: Boolean,
    nightWet: Boolean,
    spreadK: Double,
): List<String> {
    val out = mutableListOf<String>()
    if (family == AdviceFamily.OUTFIT || family == AdviceFamily.WIND_RAIN) {
        if (windy) {
            out += if (family == AdviceFamily.OUTFIT) listOf("防风外套先穿好", "挡风外衣随身备")
            else listOf("风大带雨衣更稳", "收好轻物防风刮")
        }
        if (nightWet) {
            out += if (family == AdviceFamily.OUTFIT) listOf("入夜转凉备外套", "夜间添衣防受凉")
            else listOf("入夜有雨早备伞", "夜间路滑早回")
        }
        if (spreadK >= 12.0) {
            out += if (family == AdviceFamily.OUTFIT) listOf("早晚温差备外套", "分层穿衣好增减")
            else listOf("昼夜温差防着凉", "早晚凉添件薄衣")
        }
    }
    val base: List<String> = when (family) {
        AdviceFamily.OUTFIT -> when (bucket) {
            WeatherBucket.SPECIAL_SKY ->
                if (cold) listOf("厚外套随身备好", "分层穿衣保暖", "注意保暖", "保暖")
                else listOf("外穿长袖护皮肤", "遮蔽处多休息", "分层穿衣增减", "防护衣", "保暖")
            WeatherBucket.SNOW -> listOf("厚衣防滑鞋配齐", "穿防滑鞋防结冰", "厚外套护住颈手", "厚衣保暖", "保暖")
            WeatherBucket.COLD -> listOf("厚外套护住颈手", "手套围巾都戴齐", "分层保暖防受凉", "注意保暖", "保暖")
            WeatherBucket.HOT -> listOf("浅色薄衣更透气", "宽松短袖好散热", "轻薄透气着装", "穿薄衣", "轻装")
            WeatherBucket.RAIN -> listOf("选速干透气面料", "备件防水薄外套", "衣物速干更舒服", "备薄外套")
            WeatherBucket.STORM -> listOf("穿雨衣比伞稳妥", "速干外套随身备", "减少露天停留", "备外套")
            WeatherBucket.DUST -> listOf("长衣长裤防沾尘", "外出衣物勤换洗", "外套防沾尘", "长袖")
            WeatherBucket.WIND -> listOf("束口外套不易灌风", "防风外衣备好", "外套拉紧防风", "防风")
            else -> if (bucket == WeatherBucket.WARM || cond.contains("晴")) {
                listOf("薄衫加件薄外套", "单衣加薄衫刚好", "透气衣物更舒适", "轻便穿搭")
            } else {
                listOf("薄衫加件薄外套", "单衣加薄衫刚好", "分层穿衣好增减", "舒适穿搭", "穿搭")
            }
        }
        AdviceFamily.SUN -> when (bucket) {
            WeatherBucket.SPECIAL_SKY -> listOf("减光镜备好远观", "墨镜随身不直视", "强光时段少停留", "注意遮光", "护目")
            WeatherBucket.RAIN, WeatherBucket.STORM -> listOf("遮阳伞也能遮雨", "晴雨两用伞备好", "便携伞放包里", "备把伞")
            WeatherBucket.SNOW -> listOf("雪后反光戴墨镜", "护目墨镜随身备", "雪天防反光", "戴墨镜")
            WeatherBucket.HOT, WeatherBucket.WARM -> listOf("避开正午直射光", "宽檐帽墨镜配齐", "涂好防晒再出门", "遮阳防护", "防晒")
            else -> if (cond.contains("晴")) listOf("户外光线强护目", "宽檐帽随身带", "涂好防晒出门", "注意防晒", "防晒")
            else listOf("光线反射戴墨镜", "户外时段护目", "备副墨镜出门", "注意防晒", "防晒")
        }
        AdviceFamily.WIND_RAIN -> when (bucket) {
            WeatherBucket.RAIN -> listOf("外出带伞路滑慢行", "带伞出门鞋选防滑", "雨具随身早些回", "随身带伞", "带伞")
            WeatherBucket.SNOW -> listOf("防滑鞋备好再出门", "路面结冰少远行", "鞋底防滑慢些走", "防滑慢行", "防滑")
            WeatherBucket.STORM -> listOf("雷雨时少在户外", "远离大树与水面", "进屋避雨关门窗", "及时进屋", "防雷")
            WeatherBucket.DUST -> listOf("口罩防风镜戴好", "关好门窗少外出", "外出戴好口罩", "防尘护目", "防尘")
            WeatherBucket.WIND -> listOf("收好帽子与轻物", "避开风口慢些走", "远离围挡慢行", "防风慢行", "防风")
            WeatherBucket.SPECIAL_SKY -> listOf("避开活跃时段外出", "室内观景更稳妥", "远离强流选侧向", "减少外出", "防护")
            else -> if (bucket == WeatherBucket.WARM || cond.contains("晴")) listOf("午间短行雨具可免", "随身雨具可免", "好天出门少带伞", "轻装出行", "出行")
            else listOf("随身雨具备包里", "留意天色早出门", "折叠伞放包中", "备伞出行", "出行")
        }
        AdviceFamily.WATER -> when (bucket) {
            WeatherBucket.HOT -> listOf("少量多次喝温水", "淡盐水随身备", "及时补水防中暑", "勤喝温水", "补水")
            WeatherBucket.SPECIAL_SKY -> listOf("温水随身少量饮", "室内休整勤喝水", "润唇膏随身备好", "少量勤饮", "补水")
            WeatherBucket.RAIN -> listOf("温水随身放包里", "喝温水暖身驱寒", "热水小口慢饮")
            WeatherBucket.SNOW, WeatherBucket.COLD -> listOf("喝温热饮暖身", "温热水小口慢饮", "热饮暖身")
            WeatherBucket.DUST, WeatherBucket.WIND -> listOf("润喉水杯随身带", "多喝温水缓口干", "随身带水")
            else -> listOf("水杯装满随身带", "少量多次喝温水", "干燥时勤润喉", "随身带水", "补水")
        }
        AdviceFamily.VIEW -> when (bucket) {
            WeatherBucket.SPECIAL_SKY -> listOf("平和时段观景佳", "错开高峰再出发", "夜观提前备照明", "择机观景", "观景")
            WeatherBucket.RAIN -> listOf("等雨小再出门逛", "雨歇时段散步好", "室内观景也舒心", "雨歇出行", "慢行")
            WeatherBucket.SNOW -> listOf("雪后放晴好拍照", "午后光线柔和拍", "赏雪选背风处站", "背风赏雪", "赏雪")
            WeatherBucket.HOT -> listOf("清晨傍晚更适合", "午后改室内活动", "避开正午再出行", "早晚出行", "出行")
            WeatherBucket.STORM -> listOf("等雷雨过后出门", "推迟行程更稳妥", "屋内赏景也从容")
            WeatherBucket.DUST, WeatherBucket.WIND -> listOf("能见度差缓出行", "行程留出余量", "就近活动少远行", "行程留白", "慢行")
            WeatherBucket.COLD -> listOf("午后暖阳时散步", "午间短时户外走", "午间走走", "散步")
            else -> if (cond.contains("晴")) listOf("晴天拍照光线好", "天气平顺宜远足", "户外行程好安排") else listOf("天气平顺宜远足", "午后散步正合适", "户外行程好安排")
        }
        AdviceFamily.PULSE -> when (bucket) {
            WeatherBucket.RAIN, WeatherBucket.STORM -> listOf("改做室内拉伸", "居家锻炼等雨停", "室内舒展身体")
            WeatherBucket.HOT -> listOf("清晨傍晚再运动", "降低强度勤休息", "凉快时段活动")
            WeatherBucket.SNOW, WeatherBucket.COLD -> listOf("充分热身再出门", "热身后再活动", "热身再出门")
            WeatherBucket.DUST, WeatherBucket.WIND -> listOf("避开风口做运动", "缩短户外锻炼", "室内轻运动")
            WeatherBucket.SPECIAL_SKY -> listOf("观景与休息交替", "感到疲劳就停下", "放缓节奏多歇脚", "慢节奏")
            else -> listOf("适合慢跑与散步", "户外走走舒筋骨", "轻松走动一下")
        }
        AdviceFamily.SLEEP -> when (bucket) {
            WeatherBucket.HOT -> listOf("午后小憩解乏", "睡前先通风降温", "午间休息避高温", "午休解乏")
            WeatherBucket.SNOW, WeatherBucket.COLD -> listOf("早睡泡脚暖身", "睡前热饮助眠", "被褥加厚好入睡", "早睡暖身")
            WeatherBucket.RAIN, WeatherBucket.STORM -> listOf("雨声伴眠早休息", "睡前关好窗防风", "早些休息")
            WeatherBucket.SPECIAL_SKY -> listOf("按固定钟点休息", "观景后及时休整", "别排太满留睡眠", "按时休息")
            else -> listOf("规律作息精神好", "早睡早起精神足", "按时休息")
        }
        AdviceFamily.PRESSURE_LIKE -> when (bucket) {
            WeatherBucket.SPECIAL_SKY, WeatherBucket.COLD -> listOf("放缓步频多休息", "量力而行少快走", "疲劳时就近歇息", "放慢节奏")
            else -> listOf("放慢节奏不赶路", "量力而行缓步行", "匀速慢行少急促", "缓步慢行")
        }
        AdviceFamily.CARRY -> when (bucket) {
            WeatherBucket.RAIN -> listOf("手机证件装防水袋", "随身物做好防水", "包包拉链拉严实", "防水收纳", "防水")
            WeatherBucket.SNOW -> listOf("随身物防雪浸湿", "湿物及时晾干", "鞋袜多备一双", "防湿收纳")
            WeatherBucket.SPECIAL_SKY -> listOf("随身物件收进包", "小件物品别外露", "杂物收妥再起身", "收妥随身物")
            else -> listOf("随身物件收妥当", "背包扣件检查好", "轻物放包防刮碰", "收好随身物")
        }
        AdviceFamily.CONTACT -> when (bucket) {
            WeatherBucket.STORM, WeatherBucket.RAIN, WeatherBucket.DUST -> listOf("结伴同行互照应", "告知家人去向", "约定碰头地点", "结伴同行")
            WeatherBucket.SPECIAL_SKY -> listOf("结伴前往不独行", "保持同伴在视线", "约好汇合地点", "结伴而行")
            else -> listOf("结伴出行互照应", "保持联络报平安", "约好返程时间", "保持联络")
        }
        AdviceFamily.OTHER -> listOf("结合当日条件安排", "量力安排行程", "从容出行", "留意")
    }
    out += base
    return out
}

/** 三日生活建议：按所选主题族与当日条件、温度、风况与 K 温差生成短标签和差异化正文。 */
fun dailyAdviceFor(
    day: ForecastDay,
    selected: LifeAdvice,
    unit: TemperatureUnit,
    special: Boolean,
    dayIndex: Int = 0,
): DayAdviceContent {
    val cond = day.condition.trim().ifBlank { day.nightCondition.trim().ifBlank { "日常" } }
    val nightCond = day.nightCondition.trim()
    val highText = TemperatureFormatter.formatDayHigh(day, unit)
    val lowK = day.lowK
    val highK = day.highK
    val wind = day.wind
    val highCEff = highK?.let { it - 273.15 } ?: day.highC.toDouble()
    val lowCEff = lowK?.let { it - 273.15 } ?: day.lowC.toDouble()
    val spreadK = if (highK != null && lowK != null) abs(highK - lowK) else abs(highCEff - lowCEff)
    val specialLike = special || highK != null || lowK != null
    val windy = (wind?.unit == WindUnit.MPS && wind.speed >= 8.0) ||
        cond.contains("强风") || cond.contains("大风") || cond.contains("急流")
    val nightWet = nightCond != day.condition.trim() && (nightCond.contains("雨") || nightCond.contains("雪"))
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
    val prefix = "${cond}${highText}，"
    val candidates = candidatesFor(family, bucket, cond, cold, windy, nightWet, spreadK) + listOf("从容出行", "留意")
    val fitting = candidates.filter { c ->
        val full = "$prefix$c"
        full.length <= MAX_SUMMARY_LEN && emUnitsWidth(full) <= MAX_SUMMARY_EM
    }
    val chosen = if (fitting.isEmpty()) {
        "留意"
    } else {
        val slot = ((dayIndex % fitting.size) + fitting.size) % fitting.size
        fitting[slot]
    }
    return DayAdviceContent(label, "$prefix$chosen", selected.icon)
}
