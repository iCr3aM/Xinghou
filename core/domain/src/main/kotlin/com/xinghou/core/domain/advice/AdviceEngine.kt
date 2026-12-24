package com.xinghou.core.domain.advice

import com.xinghou.core.domain.TemperatureFormatter
import com.xinghou.core.domain.climate.WeatherSnapshot
import com.xinghou.core.model.AdviceIcon
import com.xinghou.core.model.ClimateModelKind
import com.xinghou.core.model.ClimateSpec
import com.xinghou.core.model.LifeAdvice

/**
 * 按目的地、当前温度/风/尘/昼夜状态生成 6 条生活建议。
 * 文案面向未来普通天气 App 的生活与旅行场景：出行窗口、穿搭、观景、
 * 防晒、补水、休整、住宿与风雪雨注意；物理依据融入说法，
 * 不出现探测装备、平台作业或科考表述。
 */
object AdviceEngine {

    fun advise(
        spec: ClimateSpec?,
        snapshot: WeatherSnapshot,
        parentBodyId: String,
        bodyId: String,
        landable: Boolean,
    ): List<LifeAdvice> {
        val model = spec?.model
        return when {
            model == ClimateModelKind.DEEP_SEA -> deepSea(snapshot)
            model == ClimateModelKind.SUN -> sun(snapshot)
            model == ClimateModelKind.GIANT -> giant(bodyId, snapshot)
            model == ClimateModelKind.VENUS -> venus(snapshot)
            model == ClimateModelKind.EXOPLANET -> exoplanet(spec, snapshot)
            model == ClimateModelKind.EQUILIBRIUM -> equilibrium(snapshot)
            model == ClimateModelKind.MERCURY -> mercury(snapshot)
            model == ClimateModelKind.MOON -> moon(snapshot)
            model == ClimateModelKind.PLUTO -> pluto(snapshot)
            model == ClimateModelKind.MARS -> mars(snapshot)
            model == ClimateModelKind.EARTH -> earth(spec, snapshot, landable)
            parentBodyId == "mars" -> mars(snapshot)
            parentBodyId == "venus" -> venus(snapshot)
            parentBodyId == "jupiter" || parentBodyId == "saturn" ||
                parentBodyId == "uranus" || parentBodyId == "neptune" -> giant(bodyId, snapshot)
            parentBodyId == "sun" -> sun(snapshot)
            parentBodyId == "pluto" -> pluto(snapshot)
            parentBodyId == "moon" -> moon(snapshot)
            parentBodyId == "mercury" -> mercury(snapshot)
            else -> earth(spec, snapshot, landable)
        }
    }

    /** 温度占位符在 UI 层按当前单位渲染，避免切换 °C/°F/K 后正文残留旧单位。 */
    private fun temp(value: Int): String = "{{T:$value}}"

    private fun windOf(snapshot: WeatherSnapshot): String =
        snapshot.forecast15.firstOrNull()?.windText?.trim().orEmpty()

    private fun isNight(s: WeatherSnapshot): Boolean = !s.astronomy.isDay

    private fun mars(s: WeatherSnapshot): List<LifeAdvice> {
        val dusty = s.condition.contains("尘暴") || s.condition.contains("高尘") || s.condition.contains("扬尘")
        return if (dusty && isNight(s)) listOf(
            LifeAdvice("防尘护具", "dust", AdviceIcon.DUST, "${s.condition}，能见度下降",
                "风沙天佩戴防风镜与头巾，归来后抖净外衣上的细沙。"),
            LifeAdvice("减少外出", "shield", AdviceIcon.SHIELD, "夜间能见度更低",
                "天黑后不安排户外行程，确需外出时结伴并携带照明。"),
            LifeAdvice("关好门窗", "wind", AdviceIcon.WIND, "细沙无孔不入",
                "睡前检查门窗缝隙，门口铺一块湿布减少落沙。"),
            LifeAdvice("储备物资", "suit", AdviceIcon.SUIT, "风沙可能连绵数日",
                "提前备足饮用水与食物，减少风沙天的外出采购。"),
            LifeAdvice("路线留意", "observe", AdviceIcon.OBSERVE, s.pillText ?: "能见度偏低",
                "熟悉的路段也放慢脚步，避开低洼积沙与松软地面。"),
            LifeAdvice("室内活动", "pulse", AdviceIcon.PULSE, "夜间户外体感 ${temp(s.temperatureC)}",
                "改做室内拉伸或居家锻炼，等风沙减弱再出门。"),
        ) else if (dusty) listOf(
            LifeAdvice("防尘护具", "dust", AdviceIcon.DUST, "${s.condition}，能见度下降",
                "风沙天佩戴防风镜与头巾，归来后抖净外衣上的细沙。"),
            LifeAdvice("减少外出", "shield", AdviceIcon.SHIELD, "悬浮沙浓度高，体感 ${temp(s.temperatureC)}",
                "尽量留在室内，必须外出时结伴并告知家人行程。"),
            LifeAdvice("关好门窗", "wind", AdviceIcon.WIND, "细沙无孔不入",
                "关闭外窗并随手擦拭窗台，避免细沙积进屋内。"),
            LifeAdvice("减少日晒", "sun", AdviceIcon.SUN, "沙幕滤光但紫外线仍强",
                "户外活动集中到能见度较好的时段，出行前涂好防晒。"),
            LifeAdvice("路线留意", "observe", AdviceIcon.OBSERVE, s.pillText ?: "能见度偏低",
                "放慢脚步优先走熟悉路线，避开低洼积沙区。"),
            LifeAdvice("室内活动", "pulse", AdviceIcon.PULSE, "户外暴露不宜过长",
                "改在室内休息或轻度锻炼，等沙幕减弱再安排出行。"),
        ) else if (isNight(s)) listOf(
            LifeAdvice("夜间保暖", "thermo", AdviceIcon.THERMO, "夜间降至 ${temp(s.lowC)} 附近",
                "厚外套、手套与围巾全套穿好，减少皮肤外露。"),
            LifeAdvice("观星好夜", "observe", AdviceIcon.OBSERVE, "晴夜大气通透",
                "光污染极低，适合观星与夜拍，行走时注意脚下安全。"),
            LifeAdvice("夜行照明", "shield", AdviceIcon.SHIELD, "天黑后地标难辨",
                "结伴出行并携带手电，沿白天踩过的路线返回住处。"),
            LifeAdvice("补水节律", "pulse", AdviceIcon.PULSE, "空气非常干燥",
                "少量多次喝水，睡前备一杯水缓解夜间口干。"),
            LifeAdvice("风况留意", "wind", AdviceIcon.WIND, windOf(s),
                "夜间阵风加大时暂停徒步或夜拍，远离陡坡。"),
            LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "日出前后最冷",
                "早睡晚起避开最冷时段，睡前热水泡脚有助入睡。"),
        ) else listOf(
            LifeAdvice("防晒护体", "sun", AdviceIcon.SUN, "大气稀薄，阳光直射强",
                "长袖轻薄衣物加宽檐帽，裸露皮肤涂高倍防晒。"),
            LifeAdvice("保暖出行", "thermo", AdviceIcon.THERMO, "当前 ${temp(s.temperatureC)}，日落后降温快",
                "早晚温差极大，随身带一件厚外套和手套围巾。"),
            LifeAdvice("出行窗口", "observe", AdviceIcon.OBSERVE, s.pillText ?: "能见度良好",
                "适合徒步、观景与拍照，出发前带足饮水和零食。"),
            LifeAdvice("补水节律", "pulse", AdviceIcon.PULSE, "空气非常干燥",
                "少量多次喝水，备一支润唇膏防止口鼻干裂。"),
            LifeAdvice("风况留意", "wind", AdviceIcon.WIND, windOf(s),
                "阵风加大时暂停徒步或拍摄，远离陡坡与松软沙地。"),
            LifeAdvice("着装分层", "suit", AdviceIcon.SUIT, "昼夜温差大",
                "洋葱式穿搭方便增减，鞋子选高帮防沙款。"),
        )
    }

    private fun earth(spec: ClimateSpec?, s: WeatherSnapshot, landable: Boolean): List<LifeAdvice> {
        val elevation = spec?.elevationM ?: 0.0
        if (elevation >= 3500.0) {
            val night = isNight(s)
            return listOf(
                LifeAdvice("高原慢行", "health", AdviceIcon.PULSE, "高海拔空气稀薄，当前 ${temp(s.temperatureC)}",
                    "控制活动强度，随身携带便携氧气瓶，缩短连续户外停留时间。"),
                LifeAdvice("防晒护肤", "sun", AdviceIcon.SUN, "高海拔紫外线增强",
                    "使用高倍防晒、雪镜与遮阳帽，避免长时间裸露皮肤。"),
                LifeAdvice("防寒穿搭", "thermo", AdviceIcon.THERMO, "最低 ${temp(s.lowC)}",
                    "分层保暖并护住指尖与面部，避免潮湿衣物贴身。"),
                LifeAdvice("防风出行", "wind", AdviceIcon.WIND, windOf(s),
                    "沿背风路线行进，固定好随身物品，避开垭口强风区。"),
                LifeAdvice("行程留意", "pulse", AdviceIcon.SUIT, "含氧量低",
                    "放缓步频并安排适应日，出现头痛与恶心时立即下撤。"),
                LifeAdvice(
                    if (night) "夜间休整" else "作息规律", "sleep", AdviceIcon.SLEEP,
                    if (night) "高原夜间更冷" else "高海拔睡眠质量下降",
                    if (night) "睡前用热水泡脚回暖，被褥加厚并关好门窗。"
                    else "保持固定作息，避免剧烈活动后立即入睡。",
                ),
            )
        }
        val rainy = s.condition.contains("雨") || s.condition.contains("雷")
        val snowy = s.condition.contains("雪")
        val hot = s.highC >= 28
        val cold = s.lowC <= 2
        val night = isNight(s)
        return when {
            snowy -> listOf(
                LifeAdvice("防滑保暖", "thermo", AdviceIcon.THERMO, "最低 ${temp(s.lowC)}",
                    "穿防滑鞋底与保暖外层，注意背阴路面结冰。"),
                LifeAdvice("减少露天", "shield", AdviceIcon.SHIELD, "降雪持续",
                    "缩短长时间户外停留，驾车保持车距并开启雾灯。"),
                LifeAdvice(
                    "防水防湿", "water", AdviceIcon.WATER, "融雪易浸湿",
                    "护好鞋靴与随身物品，及时更换潮湿手套与袜子。"),
                LifeAdvice("路面留意", "observe", AdviceIcon.OBSERVE, "能见度下降",
                    "避开屋檐与树枝积雪，选择已清扫的主路行走。"),
                LifeAdvice("居家通风", "wind", AdviceIcon.WIND, "室内外温差大",
                    "短时开窗换气，取暖器远离窗帘与被褥。"),
                LifeAdvice(
                    if (night) "雪夜居家" else "作息保暖", "sleep", AdviceIcon.SLEEP,
                    if (night) "夜间降雪路面更滑" else "夜间体感更低",
                    if (night) "雪夜尽量不安排驾车出行，早些回家热汤热饭。"
                    else "睡前补充温水，保持室内温度稳定。",
                ),
            )
            rainy -> listOf(
                LifeAdvice("携带雨具", "water", AdviceIcon.WATER, "当前 ${s.condition}，${temp(s.temperatureC)}",
                    "外出携带雨具，穿防滑鞋并避开积水路段。"),
                LifeAdvice(
                    "随身防水", "equipment", AdviceIcon.EQUIPMENT, "降水持续",
                    "手机证件装进防水袋，回家后及时擦干晾晒。"),
                LifeAdvice(
                    "路面留意", "observe", AdviceIcon.OBSERVE, if (night) "夜间视线更差" else "路面湿滑",
                    if (night) "夜雨中驾车减速开近光，步行多留意井盖与低洼积水。"
                    else "驾车减速并开启近光灯，步行注意井盖与低洼积水。"),
                LifeAdvice("减少露天", "shield", AdviceIcon.SHIELD, "短时强降水可能",
                    "雷雨时段远离大树、水边与金属栏杆。"),
                LifeAdvice("衣物速干", "thermo", AdviceIcon.THERMO, "湿度偏高",
                    "选择速干透气面料，避免长时间穿着湿衣。"),
                LifeAdvice(
                    if (night) "雷雨早归" else "通风除湿", "wind", AdviceIcon.WIND,
                    if (night) "夜间雷雨风险更高" else "室内湿度上升",
                    if (night) "傍晚雷雨频发，行程尽量安排在白天并提早回家。"
                    else "适时通风或开启除湿，保持地面干燥。",
                ),
            )
            hot -> listOf(
                LifeAdvice("防晒补水", "sun", AdviceIcon.SUN, "最高 ${temp(s.highC)}",
                    "避开正午暴晒，及时补充水分与电解质。"),
                LifeAdvice("轻薄着装", "suit", AdviceIcon.SUIT, "体感偏热",
                    "选浅色透气衣物与宽檐帽，减少闷热感。"),
                LifeAdvice(
                    if (night) "夜间散步" else "温和活动", "pulse", AdviceIcon.PULSE,
                    if (night) "夜间气温回落" else "高温时段",
                    if (night) "晚饭后凉爽宜人，适合散步纳凉，注意蚊虫叮咬。"
                    else "把户外运动安排在清晨或傍晚，降低运动强度。"),
                LifeAdvice(
                    "室内降温", "sleep", AdviceIcon.SLEEP, if (night) "夜间降温慢" else "夜间入睡偏难",
                    "睡前先通风再降温，睡眠时避免风口直吹。"),
                LifeAdvice(
                    "居家检查", "equipment", AdviceIcon.EQUIPMENT, "持续高温",
                    "检查空调滤网与电路负荷，雷雨前拔掉闲置插头。"),
                LifeAdvice("饮食清爽", "health", AdviceIcon.WATER, "高温易食欲下降",
                    "选清淡易消化的食物，注意食材保鲜。"),
            )
            cold -> listOf(
                LifeAdvice("防寒保暖", "thermo", AdviceIcon.THERMO, "最低 ${temp(s.lowC)}",
                    "增加防风外层，护住颈部、手部与脚踝。"),
                LifeAdvice(
                    "路面留意", "observe", AdviceIcon.OBSERVE, if (night) "入夜后霜冻更重" else "清晨可能有霜",
                    if (night) "夜间桥面最易结冰，驾车绕行或减速慢行。"
                    else "步行与骑行放慢速度，注意桥面与背阴路段。"),
                LifeAdvice("适度活动", "pulse", AdviceIcon.PULSE, "体感偏冷",
                    "充分热身后再进行户外运动，保持身体产热。"),
                LifeAdvice("紫外线留意", "sun", AdviceIcon.SUN, "晴天仍需防护",
                    "冬季晴日紫外线不弱，长时间户外记得涂防晒。"),
                LifeAdvice("通风换气", "wind", AdviceIcon.WIND, "门窗关闭时间较长",
                    "每日短时通风，保持室内空气新鲜。"),
                LifeAdvice(
                    if (night) "睡前回暖" else "作息规律", "sleep", AdviceIcon.SLEEP,
                    if (night) "深夜气温最低" else "日照时间缩短",
                    if (night) "睡前泡脚暖身，被褥加厚，暖水袋别整夜贴身。"
                    else "保持固定作息，白天多晒太阳补充光照。",
                ),
            )
            else -> if (night) listOf(
                LifeAdvice("夜行安全", "shield", AdviceIcon.SHIELD, "夜间 ${temp(s.temperatureC)}，光线暗",
                    "走灯光明亮的主路，结伴出行并告知家人行程。"),
                LifeAdvice("夜间着装", "suit", AdviceIcon.SUIT, "夜间 ${temp(s.temperatureC)}",
                    "加一件薄外套，傍晚到夜间温差明显。"),
                LifeAdvice("观星散步", "observe", AdviceIcon.OBSERVE, "夜间天空通透",
                    "远离车流选开阔处赏月观星，注意脚下安全。"),
                LifeAdvice("通风换气", "wind", AdviceIcon.WIND, "空气流动良好",
                    "睡前短时开窗换气，入睡后再关好窗户。"),
                LifeAdvice("居家检查", "equipment", AdviceIcon.EQUIPMENT, "天气平稳",
                    "睡前检查门窗与燃气，明火和充电设备睡前断电。"),
                LifeAdvice("规律作息", "sleep", AdviceIcon.SLEEP, "日间光照充足",
                    "白天多接触自然光，有助于夜间入睡。"),
            ) else listOf(
                LifeAdvice("适宜出行", "sun", AdviceIcon.SUN, "当前 ${s.condition}，${temp(s.temperatureC)}",
                    "天气平稳，适合安排通勤与户外活动。"),
                LifeAdvice("分层着装", "suit", AdviceIcon.SUIT, "最高 ${temp(s.highC)}，最低 ${temp(s.lowC)}",
                    "采用易增减的分层穿法，早晚注意温差。"),
                LifeAdvice("户外活动", "pulse", AdviceIcon.PULSE, "风况 ${windOf(s)}",
                    "适合慢跑、骑行与散步，运动后及时补水。"),
                LifeAdvice("开窗通风", "wind", AdviceIcon.WIND, "空气流动良好",
                    "早晚开窗换气，保持室内空气清新。"),
                LifeAdvice("居家检查", "equipment", AdviceIcon.EQUIPMENT, "天气稳定",
                    "趁好天气检查门窗密封与排水口，雨季前完成清理。"),
                LifeAdvice("规律作息", "sleep", AdviceIcon.SLEEP, "日间光照充足",
                    "白天多接触自然光，保持稳定作息。"),
            )
        }
    }

    private fun deepSea(s: WeatherSnapshot): List<LifeAdvice> = listOf(
        LifeAdvice("水压留意", "pressure", AdviceIcon.PRESSURE, "外部水压极高",
            "深潜活动跟随专业向导，严格按计划深度与时长执行。"),
        LifeAdvice("室内环境", "water", AdviceIcon.WATER, "深海环境 ${temp(s.temperatureC)}",
            "居住区保持恒温恒湿，感到闷胀或耳鸣时立即上报休整。"),
        LifeAdvice("低温防护", "thermo", AdviceIcon.THERMO, "水温 ${temp(s.temperatureC)}",
            "下水前充分热身，穿保温泳装并控制单次浸泡时长。"),
        LifeAdvice("低光导航", "observe", AdviceIcon.OBSERVE, "完全无自然光",
            "全程跟随照明与引导绳，保持低速并避开陡坡与障碍。"),
        LifeAdvice("夜间观景", "wave", AdviceIcon.SUN, "黑暗环境易见微弱生物光",
            "调暗灯光静静等待，微弱的生物发光在黑暗中最清晰。"),
        LifeAdvice("作息节律", "sleep", AdviceIcon.SLEEP, "无昼夜信号",
            "按固定钟点休息与轮换，避免长时间连续值守。"),
    )

    private fun moon(s: WeatherSnapshot): List<LifeAdvice> {
        return if (isNight(s)) listOf(
            LifeAdvice("夜间保暖", "thermo", AdviceIcon.THERMO, "夜面骤降至 ${temp(s.lowC)}",
                "全套防寒衣物穿好，鞋底选保暖厚底款。"),
            LifeAdvice("赏地观景", "observe", AdviceIcon.OBSERVE, "夜空无散射，地平线上的地球清晰夺目",
                "背光站立观景，夜拍时关闭多余补光。"),
            LifeAdvice("夜行照明", "shield", AdviceIcon.SHIELD, "夜面漆黑，地标难辨",
                "头灯与备用电池都要带齐，沿标记路线行走。"),
            LifeAdvice("尘土清理", "dust", AdviceIcon.DUST, "地表细尘易附着",
                "回住处先在门厅清理外衣与鞋底，再进休息区。"),
            LifeAdvice("结伴短时", "pressure", AdviceIcon.PRESSURE, "地表接近真空",
                "夜间户外以短时段活动为主，全程结伴并携带应急包。"),
            LifeAdvice("作息管理", "sleep", AdviceIcon.SLEEP, "月夜同样漫长",
                "保持固定睡眠节律，睡前避免剧烈活动。"),
        ) else listOf(
            LifeAdvice("防晒护体", "sun", AdviceIcon.SUN, "无大气遮拦，阳光直射",
                "高倍防晒与防风镜一样不少，阴凉处与向阳处温差极大。"),
            LifeAdvice("保暖穿搭", "thermo", AdviceIcon.THERMO, "当前 ${temp(s.temperatureC)}，最低 ${temp(s.lowC)}",
                "内外分层穿，进入阴影区前先加一件外套。"),
            LifeAdvice("尘土清理", "dust", AdviceIcon.DUST, "地表细尘易附着",
                "外衣准备替换件，回到住处先清理再休息。"),
            LifeAdvice("月面观景", "observe", AdviceIcon.OBSERVE, "当前 ${s.condition}",
                "光照稳定，适合漫步与拍摄地球升起，避开陡坎与环形山。"),
            LifeAdvice("结伴短时", "pressure", AdviceIcon.PRESSURE, "地表接近真空",
                "户外活动控制在短时段，全程结伴并随身携带应急包。"),
            LifeAdvice("作息管理", "sleep", AdviceIcon.SLEEP, "月昼长达约两个地球周",
                "按固定钟点作息，休息时段拉好遮光帘。"),
        )
    }

    private fun mercury(s: WeatherSnapshot): List<LifeAdvice> {
        return if (isNight(s)) listOf(
            LifeAdvice("御寒保暖", "thermo", AdviceIcon.THERMO, "夜面降至 ${temp(s.lowC)}",
                "全套厚衣物穿好，手套与围巾不可少。"),
            LifeAdvice("观星好夜", "observe", AdviceIcon.OBSERVE, "夜空漆黑且稳定",
                "恒星不闪烁，适合长曝光夜拍，注意间歇回屋取暖。"),
            LifeAdvice("夜行照明", "shield", AdviceIcon.SHIELD, "背阳面无光",
                "照明与备用灯都带上，避开阴影区边缘的温差骤变。"),
            LifeAdvice("防冻伤", "pulse", AdviceIcon.PULSE, "极端低温",
                "感到手指脚趾发麻立即回到室内缓慢复温。"),
            LifeAdvice("随身物件", "equipment", AdviceIcon.EQUIPMENT, "低温下物件变脆",
                "电子物件贴身保暖存放，屏幕低温下反应变慢属正常。"),
            LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "极夜漫长",
                "按钟点作息并安排小睡，避免昼夜节律紊乱。"),
        ) else listOf(
            LifeAdvice("避开正午", "shield", AdviceIcon.SHIELD, "向阳面可达 ${temp(s.highC)}",
                "正午前后留在阴凉处，出行安排在清晨或傍晚。"),
            LifeAdvice("浅色着装", "thermo", AdviceIcon.THERMO, "地表反照强烈",
                "浅色长袖加宽檐帽，护住后颈与手臂。"),
            LifeAdvice("强光护目", "sun", AdviceIcon.SUN, "日照远强于地球",
                "戴高遮光墨镜，避免直视地平线上的太阳。"),
            LifeAdvice("晨昏活动", "observe", AdviceIcon.OBSERVE, "昼夜温差极大",
                "晨昏线附近徒步观景最舒适，注意脚下起伏。"),
            LifeAdvice("补水节律", "pulse", AdviceIcon.PULSE, "高温干燥",
                "少量多次补水，随身水壶避免暴晒。"),
            LifeAdvice("行程留白", "sleep", AdviceIcon.SLEEP, "一昼夜极长",
                "白天时段跨越数周，行程别排太满，按当地晨昏安排休整。"),
        )
    }

    private fun venus(s: WeatherSnapshot): List<LifeAdvice> = listOf(
        LifeAdvice("减少外出", "shield", AdviceIcon.SHIELD, "地表高温高压",
            "白天的活动尽量安排在室内，外出全程有人陪同。"),
        LifeAdvice("高温降温", "thermo", AdviceIcon.THERMO, "当前 ${temp(s.temperatureC)}",
            "室内保持凉爽通风，外出选轻薄浅色衣物并缩短停留。"),
        LifeAdvice("防酸防腐", "suit", AdviceIcon.SUIT, "云层含硫酸气溶胶",
            "外衣选耐酸材质并勤冲洗，避免长时间暴露在云雾中。"),
        LifeAdvice("气压变化", "pressure", AdviceIcon.PRESSURE, "外部气压远高于地球",
            "避免快速升降与剧烈温差，身体不适立即休息。"),
        LifeAdvice("云层观景", "observe", AdviceIcon.OBSERVE, "当前 ${s.condition}",
            "在遮蔽处赏云最安全，留意云层翻涌与闪电频次变化。"),
        LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "一昼夜长达百余天",
            "按钟点作息，白天遮光、夜间补足照明来维持节律。"),
    )

    private fun giant(bodyId: String, s: WeatherSnapshot): List<LifeAdvice> {
        val wind = windOf(s)
        val bodyHint = when (bodyId) {
            "jupiter" -> "氨云对流活跃，大红斑方向最壮观"
            "saturn" -> "极区急流明显，环影投在云顶"
            "uranus" -> "甲烷霾层稳定，色调青蓝"
            "neptune" -> "高空急流强劲，暗斑偶现"
            else -> "云层流动明显"
        }
        val nightReason = if (isNight(s)) "夜间云顶降温更快" else "云顶昼夜温差明显"
        return listOf(
            LifeAdvice("云海观景", "observe", AdviceIcon.OBSERVE, bodyHint,
                "选择稳定的云带时段观景，留意风向与云层抬升。"),
            LifeAdvice("闪电避让", "storm", AdviceIcon.STORM, "强对流区闪电频繁",
                "看到远处云内闪光即改变路线，远离对流云团。"),
            LifeAdvice("固定随身", "wind", AdviceIcon.WIND, "风速 $wind",
                "大风天收好帽子与轻质物品，观景选背风位置。"),
            LifeAdvice("温差着装", "thermo", AdviceIcon.THERMO, "云顶 ${temp(s.temperatureC)}，$nightReason",
                "高空体感偏凉，随身带一件薄外套。"),
            LifeAdvice("高纬留意", "shield", AdviceIcon.SHIELD, "高纬光带绚烂但天气多变",
                "极光好看，但高纬风速骤变，观赏保持距离并留意预警。"),
            LifeAdvice("安静休整", "sleep", AdviceIcon.SLEEP, "高空风声不断",
                "住宿选避风安静处，睡前确认门窗关好。"),
        )
    }

    private fun sun(s: WeatherSnapshot): List<LifeAdvice> = listOf(
        LifeAdvice("强光防护", "sun", AdviceIcon.SUN, "光球层约 ${temp(s.temperatureC)}",
            "任何时候都不要直视日面，观赏务必使用专业减光镜。"),
        LifeAdvice("缩短停留", "shield", AdviceIcon.SHIELD, "环境温度 ${temp(s.temperatureC)}",
            "户外停留以分钟计，感到不适立即回到阴凉处休整。"),
        LifeAdvice("耀发留意", "storm", AdviceIcon.STORM, "日面活动起伏",
            "耀发增强时段避免观景与拍摄，等活动回落后再出门。"),
        LifeAdvice("观景窗口", "observe", AdviceIcon.OBSERVE, "黑子与米粒组织清晰可见",
            "选择日面活动平静的时段远观，拍完及时收工。"),
        LifeAdvice("补水降温", "pulse", AdviceIcon.PULSE, "热浪持续",
            "少量多次补水，随身携带降温湿巾。"),
        LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "当地无昼夜之分",
            "按固定钟点休息，保证睡眠环境凉爽安静。"),
    )

    private fun pluto(s: WeatherSnapshot): List<LifeAdvice> = listOf(
        LifeAdvice("极寒保暖", "thermo", AdviceIcon.THERMO, "当前 ${temp(s.temperatureC)}，最低 ${temp(s.lowC)}",
            "多层衣物加防风外层，皮肤不直接接触金属扶手。"),
        LifeAdvice("冰面防滑", "observe", AdviceIcon.OBSERVE, "氮冰地表起伏",
            "穿防滑冰爪鞋，避开裂隙与松软冰层。"),
        LifeAdvice("慢节奏活动", "pulse", AdviceIcon.PULSE, "极寒环境下体力消耗快",
            "户外以短时段慢活动为主，感到气短立即休息。"),
        LifeAdvice("日光观景", "sun", AdviceIcon.SUN, "阳光强度只有地球的千分之一",
            "白天也能看到星点，太阳在夜空中只是最亮的一颗星。"),
        LifeAdvice("稀薄空气", "shield", AdviceIcon.SHIELD, "大气极稀薄",
            "外出以缓步行走为主，避免剧烈奔跑与攀爬。"),
        LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "自转一周约 6 个地球日",
            "光照变化慢，按钟点作息并保证照明充足。"),
    )

    private fun exoplanet(spec: ClimateSpec?, s: WeatherSnapshot): List<LifeAdvice> {
        val locked = spec?.tidallyLocked == true
        return if (locked) listOf(
            LifeAdvice("晨昏带活动", "pulse", AdviceIcon.PULSE, "晨昏带温度较温和",
                "住宿与行程都安排在晨昏带附近，避开昼侧与夜侧极端区。"),
            LifeAdvice("耀发预警", "shield", AdviceIcon.SHIELD, "恒星耀发可能增强",
                "收到预警就取消户外安排，等窗口恢复再出行。"),
            LifeAdvice("遮光作息", "sleep", AdviceIcon.SLEEP, "向阳面常年白昼",
                "卧室遮光帘拉严，按固定钟点睡觉与起床。"),
            LifeAdvice("分层着装", "thermo", AdviceIcon.THERMO, "夜侧低至 ${temp(s.lowC)}",
                "去夜侧观景前穿足分层衣物，护住耳朵与手指。"),
            LifeAdvice("地表留意", "observe", AdviceIcon.OBSERVE, "当前 ${s.condition}",
                "松软地面与裂隙难辨，沿既定步道行走。"),
            LifeAdvice("户外着装", "suit", AdviceIcon.SUIT, "大气成分仍在研究中",
                "外出穿长袖长裤全包裹，回住处及时换洗衣物。"),
        ) else if (isNight(s)) listOf(
            LifeAdvice("夜空观景", "observe", AdviceIcon.OBSERVE, "夜空 ${s.condition}",
                "陌生的星座与行星亮度远超地球，夜拍注意保暖间歇回屋。"),
            LifeAdvice("夜间保暖", "thermo", AdviceIcon.THERMO, "夜间降至 ${temp(s.lowC)} 附近",
                "加厚外层与手套围巾全套穿好，减少皮肤外露。"),
            LifeAdvice("夜行安全", "shield", AdviceIcon.SHIELD, "异星夜晚地标难辨",
                "沿白天踩过的路线返回，结伴出行并携带照明。"),
            LifeAdvice("补水节律", "pulse", AdviceIcon.PULSE, "昼间干燥",
                "白天晒得多，夜里也要持续补水。"),
            LifeAdvice("户外着装", "suit", AdviceIcon.SUIT, "大气成分仍在研究中",
                "夜间外出同样全包裹着装，回住处换洗衣物。"),
            LifeAdvice("作息节律", "sleep", AdviceIcon.SLEEP, "昼长与地球不同",
                "按当地日出日落重排作息，头几天别排太满。"),
        ) else listOf(
            LifeAdvice("昼夜温差", "thermo", AdviceIcon.THERMO, "当前 ${temp(s.temperatureC)}，最低 ${temp(s.lowC)}",
                "白天轻薄、夜间加厚，背包里常备一件外套。"),
            LifeAdvice("恒星活动留意", "shield", AdviceIcon.SHIELD, "宿主恒星耀发波动",
                "耀发预警时段减少户外停留，出行前先看今日提示。"),
            LifeAdvice("出行窗口", "observe", AdviceIcon.OBSERVE, "当前 ${s.condition}",
                "沿低坡路线行走，避开松软地面与裂隙。"),
            LifeAdvice("补水防晒", "pulse", AdviceIcon.PULSE, "昼间干燥",
                "防晒与补水并重，正午时段安排室内行程。"),
            LifeAdvice("户外着装", "suit", AdviceIcon.SUIT, "大气成分仍在研究中",
                "外出穿长袖长裤全包裹，回住处及时换洗衣物。"),
            LifeAdvice("作息节律", "sleep", AdviceIcon.SLEEP, "昼长与地球不同",
                "按当地日出日落重排作息，头几天别排太满。"),
        )
    }

    private fun equilibrium(s: WeatherSnapshot): List<LifeAdvice> = listOf(
        LifeAdvice("远观云层", "observe", AdviceIcon.OBSERVE, "当前 ${s.condition}",
            "云顶翻涌剧烈，在远距离安全处观赏风暴与亮带。"),
        LifeAdvice("高温防暑", "thermo", AdviceIcon.THERMO, "云顶 ${temp(s.temperatureC)}",
            "高温环境停留宜短，随身补水并避开直晒时段。"),
        LifeAdvice("强风固定", "wind", AdviceIcon.WIND, "风速 ${windOf(s)}",
            "大风时段收好随身轻物，观景选背风处。"),
        LifeAdvice("天气多变", "shield", AdviceIcon.SHIELD, "云层切变强",
            "行程预留弹性，天气突变时优先返回住处。"),
        LifeAdvice("劳逸结合", "pulse", AdviceIcon.PULSE, "活动强度变化明显",
            "观景与休息交替安排，感到疲劳就停下。"),
        LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "昼夜交替快",
            "昼夜周期短，按钟点休息避免节律紊乱。"),
    )
}
