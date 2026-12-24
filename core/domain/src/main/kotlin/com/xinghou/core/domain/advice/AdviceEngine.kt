package com.xinghou.core.domain.advice

import com.xinghou.core.domain.TemperatureFormatter
import com.xinghou.core.domain.climate.WeatherSnapshot
import com.xinghou.core.model.AdviceIcon
import com.xinghou.core.model.ClimateModelKind
import com.xinghou.core.model.ClimateSpec
import com.xinghou.core.model.LifeAdvice

/**
 * 按目的地、当前温度/风/尘/辐射与昼夜状态生成 6 条生活建议。
 * 文案保持中性、贴近日内操作，不含科普与数据来源说明。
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

    private fun mars(s: WeatherSnapshot): List<LifeAdvice> {
        val dusty = s.condition.contains("尘暴") || s.condition.contains("高尘") || s.condition.contains("扬尘")
        return if (dusty) {
            listOf(
                LifeAdvice(
                    "防尘护具", "dust", AdviceIcon.DUST,
                    reason = "${s.condition}，能见度下降",
                    detail = "外出佩戴密封护目与呼吸模块，归来后清理衣物体表沉积的细尘。",
                ),
                LifeAdvice(
                    "减少外出", "shield", AdviceIcon.SHIELD,
                    reason = "悬浮尘浓度高，体感温度 ${temp(s.temperatureC)}",
                    detail = "尽量留在室内，必须外出时结伴并携带地图或定位设备，缩短暴露时间。",
                ),
                LifeAdvice(
                    "室内通风", "equipment", AdviceIcon.EQUIPMENT,
                    reason = "细尘易堵塞进气通道",
                    detail = "关闭外窗并定期清理空气净化设备，避免细尘进入室内。",
                ),
                LifeAdvice(
                    "减少日晒", "sun", AdviceIcon.SUN,
                    reason = "尘幕遮蔽日照，发电效率下降",
                    detail = "将户外活动集中到能见度较好的时段，携带充足水和备用电源。",
                ),
                LifeAdvice(
                    "路线留意", "observe", AdviceIcon.OBSERVE,
                    reason = s.pillText ?: "能见度偏低",
                    detail = "行进时放慢速度并优先选择熟悉路线，避开低洼积尘区。",
                ),
                LifeAdvice(
                    "室内活动", "pulse", AdviceIcon.PULSE,
                    reason = "户外暴露风险偏高",
                    detail = "改在室内休息或轻度活动，等待尘幕减弱后再安排出行。",
                ),
            )
        } else {
            listOf(
                LifeAdvice(
                    "防紫外", "sun", AdviceIcon.SUN,
                    reason = "大气稀薄，日照辐射偏强",
                    detail = "外出使用全波段防护面罩与护目，减少皮肤直接暴露。",
                ),
                LifeAdvice(
                    "保暖出行", "thermo", AdviceIcon.THERMO,
                    reason = "当前 ${temp(s.temperatureC)}，日落后降温快",
                    detail = "穿着分体温控服，检查手套与靴口密封。",
                ),
                LifeAdvice(
                    "出行窗口", "observe", AdviceIcon.OBSERVE,
                    reason = s.pillText ?: "能见度良好",
                    detail = "适合安排徒步、观景或摄影，出发前确认携带的水和保暖物资。",
                ),
                LifeAdvice(
                    "室内清洁", "equipment", AdviceIcon.EQUIPMENT,
                    reason = "细尘持续沉积",
                    detail = "定期清理门窗和空气净化设备，减少室内细尘积聚。",
                ),
                LifeAdvice(
                    "补水节律", "health", AdviceIcon.PULSE,
                    reason = "空气干燥",
                    detail = "少量多次补水，注意电解质与鼻腔保湿。",
                ),
                LifeAdvice(
                    "风况留意", "wind", AdviceIcon.WIND,
                    reason = windOf(s),
                    detail = "阵风加大时暂停户外拍摄或徒步，避免靠近陡坡。",
                ),
            )
        }
    }

    private fun earth(spec: ClimateSpec?, s: WeatherSnapshot, landable: Boolean): List<LifeAdvice> {
        val elevation = spec?.elevationM ?: 0.0
        if (elevation >= 3500.0) {
            return listOf(
                LifeAdvice(
                    "高原慢行", "health", AdviceIcon.PULSE,
                    reason = "高海拔空气稀薄，当前 ${temp(s.temperatureC)}",
                    detail = "控制活动强度，携带补氧装备并缩短连续户外停留时间。",
                ),
                LifeAdvice(
                    "防晒护肤", "sun", AdviceIcon.SUN,
                    reason = "高海拔紫外线增强",
                    detail = "使用高倍防晒、雪镜与覆盖式面罩，避免长时间裸露皮肤。",
                ),
                LifeAdvice(
                    "防寒穿搭", "thermo", AdviceIcon.THERMO,
                    reason = "最低 ${temp(s.lowC)}",
                    detail = "分层保暖并检查指尖与面部防冻，避免潮湿衣物贴身。",
                ),
                LifeAdvice(
                    "防风出行", "wind", AdviceIcon.WIND,
                    reason = windOf(s),
                    detail = "沿背风路线行进，固定轻质装备，避开垭口强风区。",
                ),
                LifeAdvice(
                    "行程留意", "pulse", AdviceIcon.SUIT,
                    reason = "含氧量低",
                    detail = "放缓步频，安排适应日，出现头痛与恶心时立即下撤。",
                ),
                LifeAdvice(
                    "作息规律", "sleep", AdviceIcon.SLEEP,
                    reason = "高海拔睡眠质量下降",
                    detail = "睡前补氧并保持固定作息，避免剧烈活动后立即入睡。",
                ),
            )
        }
        val rainy = s.condition.contains("雨") || s.condition.contains("雷")
        val snowy = s.condition.contains("雪")
        val hot = s.highC >= 28
        val cold = s.lowC <= 2
        return when {
            snowy -> listOf(
                LifeAdvice("防滑保暖", "thermo", AdviceIcon.THERMO, "最低 ${temp(s.lowC)}", "穿着防滑鞋底与保暖外层，注意背阴路面结冰。"),
                LifeAdvice("减少露天", "shield", AdviceIcon.SHIELD, "降雪持续", "缩短长时间户外停留，驾车保持车距并开启雾灯。"),
                LifeAdvice("防水装备", "water", AdviceIcon.WATER, "融雪易浸湿", "检查鞋靴与电子设备防水，及时更换潮湿手套。"),
                LifeAdvice("路面留意", "observe", AdviceIcon.OBSERVE, "能见度下降", "行走避开屋檐与树枝积雪，选择已清雪的主路。"),
                LifeAdvice("居家通风", "wind", AdviceIcon.WIND, "室内外温差大", "短时开窗换气，取暖设备远离可燃物。"),
                LifeAdvice("作息保暖", "sleep", AdviceIcon.SLEEP, "夜间体感更低", "睡前补充温水，保持室内温度稳定。"),
            )
            rainy -> listOf(
                LifeAdvice("携带雨具", "water", AdviceIcon.WATER, "当前 ${s.condition}，${temp(s.temperatureC)}", "外出携带雨具，穿防滑鞋并避开积水路段。"),
                LifeAdvice("设备防水", "equipment", AdviceIcon.EQUIPMENT, "降水持续", "为随身电子设备加装防水袋，回家后及时干燥。"),
                LifeAdvice("路面留意", "observe", AdviceIcon.OBSERVE, "路面湿滑", "驾车减速并开启近光灯，步行注意井盖与低洼积水。"),
                LifeAdvice("减少露天", "shield", AdviceIcon.SHIELD, "短时强降水可能", "雷雨时段远离树下、水边与金属栏杆。"),
                LifeAdvice("衣物速干", "thermo", AdviceIcon.THERMO, "湿度偏高", "选择速干透气面料，避免长时间穿着湿衣。"),
                LifeAdvice("通风除湿", "wind", AdviceIcon.WIND, "室内湿度上升", "适时通风或开启除湿，保持地面干燥。"),
            )
            hot -> listOf(
                LifeAdvice("防晒补水", "sun", AdviceIcon.SUN, "最高 ${temp(s.highC)}", "避开正午暴晒，及时补充水分与电解质。"),
                LifeAdvice("轻薄着装", "suit", AdviceIcon.SUIT, "体感偏热", "选择浅色透气衣物与宽檐帽，减少闷热聚集。"),
                LifeAdvice("温和活动", "pulse", AdviceIcon.PULSE, "高温时段", "把户外运动安排在清晨或傍晚，降低强度。"),
                LifeAdvice("室内降温", "sleep", AdviceIcon.SLEEP, "夜间降温慢", "睡前先通风再降温，睡眠时避免风口直吹。"),
                LifeAdvice("设备散热", "equipment", AdviceIcon.EQUIPMENT, "高温环境", "保持设备散热孔畅通，避免长时间阳光直射。"),
                LifeAdvice("饮食清爽", "health", AdviceIcon.WATER, "高温易食欲下降", "选择清淡易消化食物，注意食材保鲜。"),
            )
            cold -> listOf(
                LifeAdvice("防寒保暖", "thermo", AdviceIcon.THERMO, "最低 ${temp(s.lowC)}", "增加防风外层，保护颈部、手部与脚踝。"),
                LifeAdvice("路面留意", "observe", AdviceIcon.OBSERVE, "清晨可能有霜", "步行与骑行放慢速度，注意桥面与背阴路段。"),
                LifeAdvice("适度活动", "pulse", AdviceIcon.PULSE, "体感偏冷", "充分热身后再进行户外运动，保持身体产热。"),
                LifeAdvice("紫外线留意", "sun", AdviceIcon.SUN, "晴天仍需要防护", "冬季晴日紫外线不弱，长时间户外仍需防护。"),
                LifeAdvice("通风换气", "wind", AdviceIcon.WIND, "门窗关闭时间较长", "每日短时通风，保持室内空气新鲜。"),
                LifeAdvice("作息规律", "sleep", AdviceIcon.SLEEP, "日照时间缩短", "保持固定作息，白天适当接触自然光。"),
            )
            else -> listOf(
                LifeAdvice("适宜出行", "sun", AdviceIcon.SUN, "当前 ${s.condition}，${temp(s.temperatureC)}", "天气平稳，适合安排通勤与户外活动。"),
                LifeAdvice("分层着装", "suit", AdviceIcon.SUIT, "最高 ${temp(s.highC)}，最低 ${temp(s.lowC)}", "采用易增减的分层穿法，早晚注意温差。"),
                LifeAdvice("户外活动", "pulse", AdviceIcon.PULSE, "风况 ${windOf(s)}", "适合慢跑、骑行与散步，运动后及时补水。"),
                LifeAdvice("开窗通风", "wind", AdviceIcon.WIND, "空气流动良好", "早晚开窗换气，保持室内空气清新。"),
                LifeAdvice("设备维护", "equipment", AdviceIcon.EQUIPMENT, "天气稳定", "检查过滤网与常用设备，保持清洁运转。"),
                LifeAdvice("规律作息", "sleep", AdviceIcon.SLEEP, "日间光照充足", "白天多接触自然光，保持稳定作息。"),
            )
        }
    }

    private fun deepSea(s: WeatherSnapshot): List<LifeAdvice> = listOf(
        LifeAdvice("水压留意", "pressure", AdviceIcon.PRESSURE, "外部水压极高", "深潜活动应由专业团队监督，严禁超出装备与人员承受范围。"),
        LifeAdvice("室内环境", "water", AdviceIcon.WATER, "深海环境 ${temp(s.temperatureC)}", "在密闭观察室内保持稳定温度与氧气，出现异常立即结束停留。"),
        LifeAdvice("低温防护", "thermo", AdviceIcon.THERMO, "水温 ${temp(s.temperatureC)}", "穿着保温衣物并减少长时间浸泡，注意体温变化。"),
        LifeAdvice("低光导航", "observe", AdviceIcon.OBSERVE, "完全无自然光", "使用专业导航灯和声纳辅助，保持低速并避开陡坡与障碍。"),
        LifeAdvice("夜间观景", "wave", AdviceIcon.SUN, "黑暗环境易见微弱生物光", "关闭多余强光，使用低亮度照明观察生物发光。"),
        LifeAdvice("作息节律", "sleep", AdviceIcon.SLEEP, "无昼夜信号", "使用固定休息与活动时间，避免长时间连续工作。"),
    )

    private fun moon(s: WeatherSnapshot): List<LifeAdvice> = listOf(
        LifeAdvice("辐射防护", "shield", AdviceIcon.SHIELD, "无全球磁场与大气屏蔽", "户外活动尽量安排在太阳辐射较弱时段，关注粒子活动预警。"),
        LifeAdvice("保温穿搭", "thermo", AdviceIcon.THERMO, "当前 ${temp(s.temperatureC)}，最低 ${temp(s.lowC)}", "穿戴保温防护装备，避免长时间停留在阴影区。"),
        LifeAdvice("尘土防护", "dust", AdviceIcon.DUST, "月面细尘锐利易附着", "返回室内前清洁外层服装和装备，减少细尘带入。"),
        LifeAdvice("月面观景", "observe", AdviceIcon.OBSERVE, "当前 ${s.condition}", "光照良好时适合在室外平台观景或短时漫步。"),
        LifeAdvice("密闭环境", "pressure", AdviceIcon.PRESSURE, "室外接近真空", "室外停留前检查密封和供氧装备，不擅自延长暴露时间。"),
        LifeAdvice("作息管理", "sleep", AdviceIcon.SLEEP, "月昼月夜周期长", "用固定灯光维持作息，避免连续熬夜。"),
    )

    private fun mercury(s: WeatherSnapshot): List<LifeAdvice> = listOf(
        LifeAdvice("热控防护", "thermo", AdviceIcon.THERMO, "当前 ${temp(s.temperatureC)}，最高 ${temp(s.highC)}", "穿着高反射外层，缩短向阳面连续停留时间。"),
        LifeAdvice("晨昏活动", "observe", AdviceIcon.OBSERVE, "昼夜温差极大", "优先在晨昏带安排徒步或观景，避开正午与深夜极端时段。"),
        LifeAdvice("强光防护", "sun", AdviceIcon.SUN, "日照强烈", "使用高遮光护目，避免直视日面与高反照地表。"),
        LifeAdvice("散热维护", "equipment", AdviceIcon.EQUIPMENT, "向阳面温度高", "检查散热板与设备温度，必要时切换至背阳侧待机。"),
        LifeAdvice("静默休眠", "sleep", AdviceIcon.SLEEP, "自转周期长，夜间极寒", "极夜期间减少非必要活动，维持设备保温功耗。"),
        LifeAdvice("辐射屏蔽", "shield", AdviceIcon.SHIELD, "无大气与磁场保护", "利用地形阴影降低暴露，检查屏蔽层完整性。"),
    )

    private fun venus(s: WeatherSnapshot): List<LifeAdvice> = listOf(
        LifeAdvice("耐酸防腐", "shield", AdviceIcon.SHIELD, "云层含硫酸气溶胶", "为外露结构做防腐涂层检查，避免长时间暴露于酸性云层。"),
        LifeAdvice("浮空稳定", "wind", AdviceIcon.WIND, "风速 ${windOf(s)}", "确认浮空平台姿态与配平，预留高度调整余量。"),
        LifeAdvice("高温降温", "thermo", AdviceIcon.THERMO, "当前 ${temp(s.temperatureC)}", "检查房间隔热与降温设备，电子设备避免连续高负荷运行。"),
        LifeAdvice("气压监测", "pressure", AdviceIcon.PRESSURE, "外部气压高", "持续关注居住区气压与密封接口，避免突然的压力变化。"),
        LifeAdvice("云层查看", "observe", AdviceIcon.OBSERVE, "当前 ${s.condition}", "云层条件稳定，适合记录云带结构与闪电活动。"),
        LifeAdvice("减少外出", "suit", AdviceIcon.SUIT, "外部环境严苛", "非必要不进行户外活动，必须外出时使用全封闭防护。"),
    )

    private fun giant(bodyId: String, s: WeatherSnapshot): List<LifeAdvice> {
        val wind = windOf(s)
        val bodyHint = when (bodyId) {
            "jupiter" -> "氨云对流活跃"
            "saturn" -> "极区急流明显"
            "uranus" -> "甲烷霾层稳定"
            "neptune" -> "高空急流强劲"
            else -> "云层流动明显"
        }
        return listOf(
            LifeAdvice("浮空稳定", "wind", AdviceIcon.WIND, "风速 $wind", "确认浮空平台姿态与压载，保持与云顶的安全高度差。"),
            LifeAdvice("闪电避让", "storm", AdviceIcon.STORM, "强对流区伴随闪电", "远离高亮对流云团，设备外壳保持良好接地。"),
            LifeAdvice("云海观景", "observe", AdviceIcon.OBSERVE, bodyHint, "选择稳定云带时段观景，留意高度与风向变化。"),
            LifeAdvice("辐射留意", "shield", AdviceIcon.SHIELD, "高能粒子通量变化", "缩短高纬暴露时间，必要时进入室内隔离区域。"),
            LifeAdvice("气压留意", "pressure", AdviceIcon.PRESSURE, "外部气压 1 bar", "留意居住区压差与排气状况，避免快速升降造成不适。"),
            LifeAdvice("云海查看", "sun", AdviceIcon.SUN, "当前 ${temp(s.temperatureC)}", "记录云顶纹理与风暴移动，避免直视强反照云层。"),
        )
    }

    private fun sun(s: WeatherSnapshot): List<LifeAdvice> = listOf(
        LifeAdvice("隔离防护", "shield", AdviceIcon.SHIELD, "高能带电粒子密集", "进入室内隔离区域，检查防护层与接地设备。"),
        LifeAdvice("热控冷却", "thermo", AdviceIcon.THERMO, "当前 ${temp(s.temperatureC)}", "维持主动冷却回路，避免任何结构长时间暴露于直射。"),
        LifeAdvice("耀斑监测", "sun", AdviceIcon.SUN, "日面活动起伏", "关注耀斑与日珥爆发，剧烈活动时推迟外部查看。"),
        LifeAdvice("查看平台", "observe", AdviceIcon.OBSERVE, "当前 ${s.condition}", "在屏蔽窗口内记录米粒组织与等离子流动。"),
        LifeAdvice("通信窗口", "signal", AdviceIcon.SIGNAL, "等离子环境扰动强", "在活动低谷期安排数据回传，错开扰动峰值。"),
        LifeAdvice("设备耐热", "equipment", AdviceIcon.EQUIPMENT, "环境热流高", "检查隔热瓦与传感器温漂，按温度限值降载运行。"),
    )

    private fun pluto(s: WeatherSnapshot): List<LifeAdvice> = listOf(
        LifeAdvice("极寒防护", "thermo", AdviceIcon.THERMO, "当前 ${temp(s.temperatureC)}，最低 ${temp(s.lowC)}", "使用多层保温与主动加热，避免皮肤与金属直接接触。"),
        LifeAdvice("长夜作息", "sleep", AdviceIcon.SLEEP, "自转周期长，光照稀弱", "用固定照明维持作息，休息时段降低室内能耗。"),
        LifeAdvice("冰面留意", "observe", AdviceIcon.OBSERVE, "氮冰地表起伏", "行走使用牵引装备，避开裂隙与松软冰层。"),
        LifeAdvice("稀薄大气", "pressure", AdviceIcon.PRESSURE, "外部气压极低", "外出必须使用全封闭供氧装备，检查密封接口。"),
        LifeAdvice("设备保温", "equipment", AdviceIcon.EQUIPMENT, "低温影响电池效率", "为电池与镜头加装保温层，缩短设备露天停放时间。"),
        LifeAdvice("通信中继", "signal", AdviceIcon.SIGNAL, "距离远，回传窗口有限", "在预定窗口集中回传数据，保持中继天线对准。"),
    )

    private fun exoplanet(spec: ClimateSpec?, s: WeatherSnapshot): List<LifeAdvice> {
        val locked = spec?.tidallyLocked == true
        return if (locked) {
            listOf(
                LifeAdvice("恒星风暴", "shield", AdviceIcon.SHIELD, "恒星耀斑可能增强", "关注高能辐射变化，在晨昏带活动时携带屏蔽装备。"),
                LifeAdvice("永昼作息", "sleep", AdviceIcon.SLEEP, "向阳面常年白昼", "用遮光与固定作息维持昼夜节律，避免节律紊乱。"),
                LifeAdvice("晨昏带活动", "pulse", AdviceIcon.PULSE, "晨昏带温度较温和", "优先在晨昏带安排徒步与观景，减少极端区停留。"),
                LifeAdvice("未知大气", "suit", AdviceIcon.SUIT, "大气成分尚未明确", "使用专业全封闭防护装具，结束活动后清洁外层。"),
                LifeAdvice("热控保暖", "thermo", AdviceIcon.THERMO, "背阳面 ${temp(s.lowC)}", "检查温控服与保温层，避免进入永久阴影区过久。"),
                LifeAdvice("地表观景", "observe", AdviceIcon.OBSERVE, "当前 ${s.condition}", "留意地表反照与风向变化，避开松软或不稳定区域。"),
            )
        } else {
            listOf(
                LifeAdvice("恒星辐射", "shield", AdviceIcon.SHIELD, "宿主恒星活动变化", "户外活动佩戴日照防护与防护层，关注耀斑峰值。"),
                LifeAdvice("大气防护", "suit", AdviceIcon.SUIT, "成分待确认", "使用全封闭防护装具，避免直接吸入未知气体。"),
                LifeAdvice("温差保暖", "thermo", AdviceIcon.THERMO, "当前 ${temp(s.temperatureC)}，最低 ${temp(s.lowC)}", "采用分层温控服，注意昼夜温差。"),
                LifeAdvice("地表出行", "observe", AdviceIcon.OBSERVE, "当前 ${s.condition}", "沿低坡路线出行，并避开松软地面与裂隙。"),
                LifeAdvice("装备清洁", "equipment", AdviceIcon.EQUIPMENT, "外部环境成分可能具有活性", "活动后清洁并密封随身装备，避免带入室内。"),
                LifeAdvice("作息节律", "sleep", AdviceIcon.SLEEP, "日照周期与地球不同", "用固定照明与休息时间维持作息。"),
            )
        }
    }

    private fun equilibrium(s: WeatherSnapshot): List<LifeAdvice> = listOf(
        LifeAdvice("高温屏蔽", "shield", AdviceIcon.SHIELD, "当前 ${temp(s.temperatureC)}", "远离高温云层，使用隔热与辐射屏蔽。"),
        LifeAdvice("云层查看", "observe", AdviceIcon.OBSERVE, "当前 ${s.condition}", "在安全距离记录云顶温度与风暴结构。"),
        LifeAdvice("高空风留意", "wind", AdviceIcon.WIND, "风速 ${windOf(s)}", "调整平台姿态以减小切变冲击，固定外露设备。"),
        LifeAdvice("设备耐热", "equipment", AdviceIcon.EQUIPMENT, "高温环境影响电子设备", "启用主动散热并降低非关键负载。"),
        LifeAdvice("能量管理", "sun", AdviceIcon.SUN, "强辐射可作为能源", "监测能量输入，避免散热不足导致功率受限。"),
        LifeAdvice("静默待机", "sleep", AdviceIcon.SLEEP, "环境波动时段", "非查看时段进入低功耗待机，保留应急功率。"),
    )
}
