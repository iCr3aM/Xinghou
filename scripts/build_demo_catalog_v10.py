#!/usr/bin/env python3
"""生成 Android 骨架使用的 v1.0 演示离线目录。

说明：这是用于跑通 UI/数据层的演示数据，不是完整 11 天体 + 12 系外行星正式包。
正式开发时需要由离线包构建脚本生成全量 catalog_v10，并保留同一 schema。
"""
from __future__ import annotations

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "core" / "data" / "src" / "main" / "assets" / "offline" / "catalog_v10.json"

CONTENT_TOP = "#1A213C"
CONTENT_BOTTOM = "#0D1226"
# 每颗天体独立的天气色板，供 Hero 场景动画、温度条与 15 日 Sheet 共用
ACCENTS = {
    "earth": ["#BFE3A8", "#F1D77D", "#F0B16E"],
    "mars": ["#E3B98C", "#E8955E", "#C96B45"],
    "moon": ["#B8D0F0", "#DCE7F8", "#96B0D8"],
    "mercury": ["#F3DCA8", "#F2B66B", "#E07A3E"],
    "venus": ["#F2D6A0", "#E8B368", "#C98245"],
    "jupiter": ["#E8C6A8", "#D9A17B", "#B87E62"],
    "saturn": ["#DFD3B0", "#C9B685", "#A7956A"],
    "pluto": ["#B9D8F0", "#8FB8DC", "#6F92BE"],
}


def body(
    *,
    body_id: str,
    name_zh: str,
    name_en: str,
    body_type: str,
    landable: bool,
    primary_metric_label: str,
    temperature_kind: str,
    location_name: str,
    condition: str,
    temperature_c: int,
    high_c: int,
    low_c: int,
    pill: tuple[str, str],
    scene: tuple[str, str, str, str],
    forecast: list[tuple[str, str, str, int, int]],
    hourly: list[tuple[str, int, str]],
    details: list[tuple[str, str, str, float]],
    advice: list[tuple[str, str]],
    knowledge_ids: list[str],
) -> dict:
    return {
        "bodyId": body_id,
        "nameZh": name_zh,
        "nameEn": name_en,
        "bodyType": body_type,
        "landable": landable,
        "primaryMetricLabel": primary_metric_label,
        "temperatureKind": temperature_kind,
        "locationName": location_name,
        "condition": condition,
        "temperatureC": temperature_c,
        "highC": high_c,
        "lowC": low_c,
        "environmentPill": {"text": pill[0], "kind": pill[1]},
        "scene": {
            "kind": scene[0],
            "topColor": scene[1],
            "midColor": scene[2],
            "bottomColor": scene[3],
            "contentTopColor": CONTENT_TOP,
            "contentBottomColor": CONTENT_BOTTOM,
            "accentStartColor": ACCENTS[body_id][0],
            "accentMidColor": ACCENTS[body_id][1],
            "accentEndColor": ACCENTS[body_id][2],
        },
        "forecast": [
            {"label": label, "condition": cond, "glyph": glyph, "lowC": low, "highC": high}
            for label, cond, glyph, low, high in forecast
        ],
        "hourly": [
            {"timeLabel": label, "temperatureC": temp, "glyph": glyph}
            for label, temp, glyph in hourly
        ],
        "details": [
            {"title": title, "value": value, "caption": caption, "meterFraction": fraction}
            for title, value, caption, fraction in details
        ],
        "advice": [{"label": label, "glyphKey": glyph} for label, glyph in advice],
        "knowledgeIds": knowledge_ids,
    }


BODIES = [
    body(
        body_id="earth",
        name_zh="地球",
        name_en="Earth",
        body_type="PLANET",
        landable=True,
        primary_metric_label="地表温度",
        temperature_kind="SURFACE",
        location_name="珠穆朗玛峰",
        condition="晴 强风",
        temperature_c=-33,
        high_c=-26,
        low_c=-41,
        pill=("强风 18 m/s", "WIND"),
        scene=("EARTH_NIGHT_CLOUD", "#1A1F39", "#263B63", "#18223F"),
        forecast=[
            ("今天", "晴", "SUN", -41, -26),
            ("明天", "晴 强风", "SUN", -43, -28),
            ("后天", "多云", "CLOUD_SUN", -40, -25),
        ],
        hourly=[
            ("现在", -33, "SUN"),
            ("15:00", -31, "SUN"),
            ("16:00", -30, "SUN"),
            ("17:00", -33, "CLOUD_SUN"),
            ("18:00", -36, "CLOUD"),
            ("19:00", -39, "MOON"),
        ],
        details=[
            ("日照与周期", "日落 17:12", "海拔 8849 m", 0.70),
            ("大气与气压", "331 hPa", "强风 18 m/s 空气稀薄", 0.22),
            ("天气现象", "晴", "未来 24 小时无明显降水", 0.45),
            ("辐射与紫外线", "UV 极强", "高海拔强日照", 0.92),
        ],
        advice=[
            ("适宜短袖", "shirt"),
            ("注意防晒", "sun"),
            ("宜户外运动", "run"),
            ("适宜洗车", "car"),
            ("不用带伞", "umbrella"),
            ("注意补水", "drop"),
        ],
        knowledge_ids=["earth_night_clouds"],
    ),
    body(
        body_id="mars",
        name_zh="火星",
        name_en="Mars",
        body_type="PLANET",
        landable=True,
        primary_metric_label="地表温度",
        temperature_kind="SURFACE",
        location_name="耶泽罗撞击坑",
        condition="晴 扬尘",
        temperature_c=-63,
        high_c=-58,
        low_c=-78,
        pill=("扬尘 2 级", "DUST"),
        scene=("MARS_TWILIGHT", "#2A1B1E", "#4A2420", "#1B1115"),
        forecast=[
            ("今天", "扬尘", "DUST", -78, -58),
            ("明天", "晴", "SUN", -72, -54),
            ("后天", "晴", "SUN", -74, -56),
        ],
        hourly=[
            ("现在", -63, "DUST"),
            ("15:00", -61, "DUST"),
            ("16:00", -60, "DUST"),
            ("17:00", -63, "SUN"),
            ("18:00", -67, "SUN"),
            ("19:00", -70, "SUN"),
        ],
        details=[
            ("日照与周期", "日落 18:51", "约 3 小时后", 0.65),
            ("大气与气压", "6.1 mbar", "水汽 8% 东北风 3.6 m/s", 0.06),
            ("天气现象", "扬尘", "能见度尚可 尘暴风险低", 0.35),
            ("辐射与紫外线", "UV 3", "中等 扬尘 2 级", 0.30),
        ],
        advice=[
            ("注意保暖", "coat"),
            ("注意防尘", "mask"),
            ("昼夜温差", "thermo"),
            ("减少外出", "home"),
            ("加压环境", "gauge"),
            ("关注沙尘", "wind"),
        ],
        knowledge_ids=["mars_rust_sky"],
    ),
    body(
        body_id="moon",
        name_zh="月球",
        name_en="Moon",
        body_type="MOON",
        landable=True,
        primary_metric_label="月面地表温度",
        temperature_kind="SURFACE",
        location_name="静海",
        condition="月夜 无大气",
        temperature_c=-23,
        high_c=-18,
        low_c=-28,
        pill=("辐射 中等", "RADIATION"),
        scene=("MOON_NIGHT", "#0D1730", "#1A2846", "#0B1020"),
        forecast=[
            ("月夜", "无大气", "MOON", -28, -18),
            ("后夜", "无大气", "MOON", -29, -23),
            ("月昼", "无大气", "SUN", -25, -15),
        ],
        hourly=[
            ("现在", -23, "MOON"),
            ("21:00", -25, "MOON"),
            ("22:00", -26, "MOON"),
            ("23:00", -27, "MOON"),
            ("00:00", -28, "MOON"),
            ("01:00", -28, "MOON"),
        ],
        details=[
            ("日照与周期", "月夜", "约 7 天后日出", 0.25),
            ("大气与气压", "0 Pa", "真空 无大气", 0.0),
            ("天气现象", "无大气", "无云无降水", 0.0),
            ("辐射与紫外线", "辐射 中等", "注意屏蔽", 0.45),
        ],
        advice=[
            ("注意保暖", "coat"),
            ("防辐射", "shield"),
            ("昼夜温差", "thermo"),
            ("减少外出", "home"),
            ("注意防尘", "mask"),
            ("留意月夜", "moon"),
        ],
        knowledge_ids=["moon_long_day"],
    ),
    body(
        body_id="mercury",
        name_zh="水星",
        name_en="Mercury",
        body_type="PLANET",
        landable=True,
        primary_metric_label="地表温度",
        temperature_kind="SURFACE",
        location_name="卡洛里盆地",
        condition="酷热 无大气",
        temperature_c=167,
        high_c=172,
        low_c=158,
        pill=("辐射 极强", "RADIATION"),
        scene=("MERCURY_SOLAR", "#0C0B0B", "#27221D", "#0D0C0A"),
        forecast=[
            ("当前", "无大气", "SUN", 158, 172),
            ("日照", "无大气", "SUN", 160, 170),
            ("阴影", "无大气", "SUN", 157, 173),
        ],
        hourly=[
            ("现在", 167, "SUN"),
            ("15:00", 170, "SUN"),
            ("16:00", 172, "SUN"),
            ("17:00", 168, "SUN"),
            ("18:00", 160, "SUN"),
            ("19:00", 152, "SUN"),
        ],
        details=[
            ("日照与周期", "日落 16:40", "即将日落", 0.70),
            ("大气与气压", "0 Pa", "真空 风速 0 m/s", 0.0),
            ("天气现象", "晴", "无云无降水", 0.10),
            ("辐射与紫外线", "辐射 极强", "注意遮蔽", 0.95),
        ],
        advice=[
            ("注意遮蔽", "home"),
            ("强辐射", "shield"),
            ("防热冲击", "sun"),
            ("昼夜温差", "thermo"),
            ("真空环境", "wind"),
            ("留意日照", "book"),
        ],
        knowledge_ids=["mercury_extreme_swing"],
    ),
    body(
        body_id="venus",
        name_zh="金星",
        name_en="Venus",
        body_type="PLANET",
        landable=True,
        primary_metric_label="地表温度",
        temperature_kind="SURFACE",
        location_name="阿佛洛狄忒高地",
        condition="硫酸云",
        temperature_c=464,
        high_c=465,
        low_c=462,
        pill=("能见度 2 km", "VISIBILITY"),
        scene=("VENUS_CLOUD", "#2A1C0E", "#4A3216", "#1A1108"),
        forecast=[
            ("今天", "硫酸云", "CLOUD", 462, 465),
            ("明天", "硫酸云", "CLOUD", 463, 466),
            ("后天", "硫酸云", "CLOUD", 461, 465),
        ],
        hourly=[
            ("现在", 464, "CLOUD"),
            ("15:00", 464, "CLOUD"),
            ("16:00", 463, "CLOUD"),
            ("17:00", 464, "CLOUD"),
            ("18:00", 463, "CLOUD"),
            ("19:00", 462, "CLOUD"),
        ],
        details=[
            ("日照与周期", "日落 18:20", "约 2 小时后", 0.60),
            ("大气与气压", "92 bar", "硫酸云 风速 0.4 m/s", 0.98),
            ("天气现象", "硫酸云", "能见度 2 km", 0.35),
            ("辐射与紫外线", "辐射 弱", "云层遮蔽", 0.20),
        ],
        advice=[
            ("防高温", "home"),
            ("极端高温", "sun"),
            ("高压环境", "gauge"),
            ("硫酸云", "cloud"),
            ("云层观察", "probe"),
            ("注意防护", "shield"),
        ],
        knowledge_ids=["venus_runaway_greenhouse"],
    ),
    body(
        body_id="jupiter",
        name_zh="木星",
        name_en="Jupiter",
        body_type="PLANET",
        landable=False,
        primary_metric_label="1 bar",
        temperature_kind="REFERENCE_1BAR",
        location_name="大红斑",
        condition="氨云",
        temperature_c=-108,
        high_c=-104,
        low_c=-112,
        pill=("风速 120 m/s", "WIND"),
        scene=("JUPITER_BANDS", "#221C2C", "#3A2A36", "#171320"),
        forecast=[
            ("今天", "氨云", "CLOUD", -112, -104),
            ("明天", "氨云", "CLOUD", -110, -103),
            ("后天", "氨云", "CLOUD", -113, -105),
        ],
        hourly=[
            ("现在", -108, "CLOUD"),
            ("15:00", -107, "CLOUD"),
            ("16:00", -106, "CLOUD"),
            ("17:00", -107, "CLOUD"),
            ("18:00", -108, "CLOUD"),
            ("19:00", -108, "CLOUD"),
        ],
        details=[
            ("日照与周期", "自转 9.9 小时", "1 bar", 0.50),
            ("大气与气压", "1 bar", "氢氦大气 纬向风 120 m/s", 0.50),
            ("天气现象", "氨云", "大红斑涡流活跃", 0.75),
            ("辐射与紫外线", "辐射 强", "注意屏蔽", 0.70),
        ],
        advice=[
            ("云层观测", "probe"),
            ("风暴活跃", "wind"),
            ("强辐射", "shield"),
            ("高空风", "book"),
            ("留意气压", "home"),
            ("云带变化", "gauge"),
        ],
        knowledge_ids=["jupiter_no_surface"],
    ),
    body(
        body_id="saturn",
        name_zh="土星",
        name_en="Saturn",
        body_type="PLANET",
        landable=False,
        primary_metric_label="1 bar",
        temperature_kind="REFERENCE_1BAR",
        location_name="北极六边形",
        condition="晴",
        temperature_c=-185,
        high_c=-181,
        low_c=-189,
        pill=("风速 160 m/s", "WIND"),
        scene=("SATURN_RINGS", "#171D2B", "#2C3448", "#121724"),
        forecast=[
            ("今天", "晴", "SUN", -189, -181),
            ("明天", "晴", "SUN", -187, -180),
            ("后天", "晴", "SUN", -190, -182),
        ],
        hourly=[
            ("现在", -185, "SUN"),
            ("15:00", -184, "SUN"),
            ("16:00", -183, "SUN"),
            ("17:00", -184, "SUN"),
            ("18:00", -186, "SUN"),
            ("19:00", -187, "SUN"),
        ],
        details=[
            ("日照与周期", "自转 10.7 小时", "1 bar", 0.50),
            ("大气与气压", "1 bar", "氢氦大气 极区风 160 m/s", 0.50),
            ("天气现象", "六边形急流", "极区长期稳定结构", 0.80),
            ("辐射与紫外线", "辐射 中等", "注意屏蔽", 0.45),
        ],
        advice=[
            ("云层观测", "probe"),
            ("极寒", "thermo"),
            ("强风", "wind"),
            ("辐射防护", "shield"),
            ("高空风", "book"),
            ("留意气压", "home"),
        ],
        knowledge_ids=["saturn_hexagon"],
    ),
    body(
        body_id="pluto",
        name_zh="冥王星",
        name_en="Pluto",
        body_type="DWARF_PLANET",
        landable=True,
        primary_metric_label="地表温度",
        temperature_kind="SURFACE",
        location_name="汤博区",
        condition="极寒 稀薄大气",
        temperature_c=-229,
        high_c=-227,
        low_c=-233,
        pill=("日照 极弱", "SUNLIGHT"),
        scene=("PLUTO_ICE", "#0B111F", "#1A2538", "#0A0D17"),
        forecast=[
            ("当前", "极寒", "SUN", -233, -227),
            ("周期 2", "极寒", "SUN", -232, -226),
            ("周期 3", "极寒", "SUN", -235, -229),
        ],
        hourly=[
            ("现在", -229, "SUN"),
            ("15:00", -228, "SUN"),
            ("16:00", -228, "SUN"),
            ("17:00", -230, "SUN"),
            ("18:00", -232, "SUN"),
            ("19:00", -233, "SUN"),
        ],
        details=[
            ("日照与周期", "光照 暮光", "氮冰地表", 0.20),
            ("大气与气压", "0.01 bar", "稀薄 风速 1.2 m/s", 0.01),
            ("天气现象", "晴 极寒", "无降水", 0.10),
            ("辐射与紫外线", "辐射 极弱", "日照极弱", 0.10),
        ],
        advice=[
            ("注意保暖", "coat"),
            ("防辐射", "shield"),
            ("极寒", "thermo"),
            ("减少外出", "home"),
            ("注意防尘", "mask"),
            ("留意日照", "book"),
        ],
        knowledge_ids=[],
    ),
]

KNOWLEDGE = [
    {
        "id": "earth_night_clouds",
        "title": "厚重云层为什么让夜空发暗蓝光",
        "subtitle": "地球 云与夜间大气",
        "body": "夜间厚云会散射城市灯光与微弱天光，因此呈现深蓝到灰蓝的层次。云层越厚，地面长波辐射被云顶吸收得越多，早晚温差通常会缩小。",
        "relatedBodyId": "earth",
    },
    {
        "id": "mars_rust_sky",
        "title": "火星天空为什么是暗橙色",
        "subtitle": "火星 尘埃与散射",
        "body": "火星大气稀薄，悬浮的细尘会吸收蓝光并散射红橙光。尘暴时尘粒增大，天空更低饱和、日轮也变得更模糊。",
        "relatedBodyId": "mars",
    },
    {
        "id": "moon_long_day",
        "title": "月球的一天为什么长达 29.5 个地球日",
        "subtitle": "月球 潮汐锁定与昼夜",
        "body": "月球被地球潮汐锁定，自转周期与公转周期相同，所以一个太阳日约 29.5 个地球日。没有大气保温，月昼与月夜的温差可达两百多摄氏度。",
        "relatedBodyId": "moon",
    },
    {
        "id": "mercury_extreme_swing",
        "title": "水星为什么昼夜温差超过 600 K",
        "subtitle": "水星 无大气与 3:2 自转共振",
        "body": "水星几乎没有大气来储存和传递热量，加上 3:2 的自转共振，一个太阳日长达 176 个地球日，白天与夜间的温度落差极端。",
        "relatedBodyId": "mercury",
    },
    {
        "id": "venus_runaway_greenhouse",
        "title": "金星的硫酸云下为什么恒温 464°C",
        "subtitle": "金星 失控温室效应",
        "body": "金星浓密的二氧化碳大气造成强烈温室效应，热量难以散逸，使地表几乎不分昼夜地维持在约 464°C，气压接近地球的 92 倍。",
        "relatedBodyId": "venus",
    },
    {
        "id": "jupiter_no_surface",
        "title": "木星为什么没有可以落脚的“地表天气”",
        "subtitle": "木星 1 bar 气压层",
        "body": "木星没有固体表面，天气卡片中的温度取 1 bar 气压层，约等于地球海平面气压所在高度。",
        "relatedBodyId": "jupiter",
    },
    {
        "id": "saturn_hexagon",
        "title": "土星北极的六边形是怎么形成的",
        "subtitle": "土星 极区急流与六边形",
        "body": "土星北极六边形是一道长期存在的急流结构，尺度远大于地球上的风暴。它位于极区高层大气，不是固体地表上的地形。",
        "relatedBodyId": "saturn",
    },
]


WEEKDAY_LABELS = ["周三", "周四", "周五", "周六", "周日", "周一", "周二"]
WIND_TEXT = {
    "earth": "东南风 3.2 m/s",
    "mars": "西风 7.4 m/s",
    "moon": "无风",
    "mercury": "无风",
    "venus": "东风 0.4 m/s",
    "jupiter": "纬向风 120 m/s",
    "saturn": "极区风 160 m/s",
    "pluto": "微风 1.2 m/s",
}


def build_forecast15(body: dict) -> list[dict]:
    """由 3 日种子生成 15 日演示序列，供 15 日 Sheet 使用。"""
    seed = body["forecast"]
    labels = ["昨天", "今天", "明天"] + [WEEKDAY_LABELS[i % 7] for i in range(12)]
    result = []
    for index, label in enumerate(labels[:15]):
        base = seed[index % len(seed)]
        high_shift = ((index * 3) % 5) - 2
        low_shift = ((index * 2) % 5) - 2
        is_earth = body["bodyId"] == "earth"
        result.append({
            "label": label,
            "condition": base["condition"],
            "glyph": base["glyph"],
            "lowC": base["lowC"] + low_shift,
            "highC": base["highC"] + high_shift,
            "nightCondition": "晴" if index % 3 == 0 else base["condition"],
            "nightGlyph": "MOON" if index % 3 == 0 else base["glyph"],
            "aqiText": ("优 42" if index % 3 == 0 else "良 68") if is_earth else None,
            "windText": WIND_TEXT.get(body["bodyId"], "微风 1.0 m/s"),
        })
    return result


def main() -> None:
    for body in BODIES:
        body["forecast15"] = build_forecast15(body)
    catalog = {
        "schemaVersion": "1.0",
        "catalogId": "xinghou_demo_catalog_v10",
        "defaultBodyId": "mars",
        "bodies": BODIES,
        "knowledge": KNOWLEDGE,
    }
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(catalog, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {OUT} ({len(BODIES)} bodies, {len(KNOWLEDGE)} knowledge entries)")


if __name__ == "__main__":
    main()