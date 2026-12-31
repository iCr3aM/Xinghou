#!/usr/bin/env python3
"""生成星候 v1.0 正式精选目的地目录（物理化离线基线）。

地球 22 处按自然地标与气候带精选的全球目的地（含珠穆朗玛峰与马里亚纳海沟
挑战者深渊最深处），其它天体 64 处目的地（59 个 IAU 命名点与大气纬度带 +
5 个太阳参考点），共 86 处。每个目的地附带 climateSpec 参数与物理一致的
离线基线；运行时由纯 Kotlin 天文与气候引擎按当前 UTC 叠加动态天气。
"""
from __future__ import annotations

import json
import math
import sys
from datetime import datetime, timedelta, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PROCESSED = ROOT / "data" / "processed"
sys.path.insert(0, str(ROOT / "scripts"))
import backtest_offline as climate
from verify_mars24 import mars24

OUT = ROOT / "core" / "data" / "src" / "main" / "assets" / "offline" / "catalog_v10.json"
REF_EPOCH = datetime(2026, 12, 23, 0, 0, 0, tzinfo=timezone.utc)
REF_MS = int(REF_EPOCH.timestamp() * 1000)
JD_UNIX_EPOCH = 2440587.5
JD_J2000 = 2451545.0

SHORT_LABELS = {
    "earth_in_salah": ("因萨拉赫", "撒哈拉腹地"),
    "earth_south_pole": ("南极点", "阿蒙森-斯科特站"),
    "earth_vostok": ("东方站", "南极寒极"),
    "earth_north_pole": ("北极点", "海冰"),
    "earth_longyearbyen": ("朗伊尔城", "斯瓦尔巴"),
    "earth_manaus": ("马瑙斯", "亚马逊雨林"),
    "earth_bengal": ("恒河三角洲", "孟加拉湾"),
    "earth_yakutsk": ("雅库茨克", "西伯利亚"),
    "earth_ushuaia": ("乌斯怀亚", "巴塔哥尼亚"),
}

CONTENT_TOP = "#1A213C"
CONTENT_BOTTOM = "#0D1226"

ACCENTS = {
    "earth": ["#BFE3A8", "#F1D77D", "#F0B16E"],
    "mars": ["#E3B98C", "#E8955E", "#C96B45"],
    "moon": ["#B8D0F0", "#DCE7F8", "#96B0D8"],
    "mercury": ["#F3DCA8", "#F2B66B", "#E07A3E"],
    "venus": ["#F2D6A0", "#E8B368", "#C98245"],
    "jupiter": ["#E8C6A8", "#D9A17B", "#B87E62"],
    "saturn": ["#DFD3B0", "#C9B685", "#A7956A"],
    "uranus": ["#B7E2DA", "#8FC9C4", "#6FA7A7"],
    "neptune": ["#A9C8F5", "#7EA6E2", "#5C82C4"],
    "pluto": ["#B9D8F0", "#8FB8DC", "#6F92BE"],
    "sun": ["#F8D692", "#F6B957", "#E8893B"],
    "deep_sea": ["#8FC4E8", "#5E9AC9", "#3C6E9E"],
    "exo_rocky": ["#9FE3D0", "#F1D77D", "#7FB8E6"],
    "exo_hot_jupiter": ["#F6C98A", "#D96B6B", "#7EA6E2"],
    "exo_sub_neptune": ["#8FC4E8", "#B8A8E8", "#6FA7A7"],
}

SCENES = {
    "earth": ("EARTH_NIGHT_CLOUD", "#1A1F39", "#263B63", "#18223F"),
    "mars": ("MARS_TWILIGHT", "#2A1B1E", "#4A2420", "#1B1115"),
    "moon": ("MOON_NIGHT", "#0D1730", "#1A2846", "#0B1020"),
    "mercury": ("MERCURY_SOLAR", "#0C0B0B", "#27221D", "#0D0C0A"),
    "venus": ("VENUS_CLOUD", "#2A1C0E", "#4A3216", "#1A1108"),
    "jupiter": ("JUPITER_BANDS", "#221C2C", "#3A2A36", "#171320"),
    "saturn": ("SATURN_RINGS", "#171D2B", "#2C3448", "#121724"),
    "uranus": ("URANUS_BANDS", "#0E1C24", "#1A313A", "#0B1620"),
    "neptune": ("NEPTUNE_BANDS", "#0E172C", "#1C2B4E", "#0A1124"),
    "pluto": ("PLUTO_ICE", "#0B111F", "#1A2538", "#0A0D17"),
    "sun": ("SUN_PHOTOSPHERE", "#2A1508", "#4A260C", "#1A0C05"),
    "deep_sea": ("DEEP_SEA", "#071426", "#0C2340", "#050C18"),
    "exo_rocky": ("EXO_ROCKY", "#101A2C", "#1C3347", "#0A1220"),
    "exo_hot_jupiter": ("EXO_HOT_JUPITER", "#1B1220", "#3A1B2E", "#120B14"),
    "exo_sub_neptune": ("EXO_SUB_NEPTUNE", "#0F1A2A", "#1A3048", "#0A101C"),
}

BODY_PROFILE = {
    "mercury": dict(name_zh="水星", name_en="Mercury", parent="mercury", landable=True,
                    metric="地表温度", kind="SURFACE", condition="晴 酷热",
                    pill=("辐射 极强", "RADIATION"),
                    details=[("日照与周期", "太阳日 176 天", "昼夜温差极大", 0.72),
                             ("大气与气压", "0 Pa", "真空 无风", 0.0),
                             ("天气现象", "晴", "无云无降水", 0.10),
                             ("辐射与紫外线", "辐射 极强", "注意遮蔽", 0.98)],
                    advice=["注意遮蔽", "强辐射", "防热冲击", "昼夜温差", "真空环境", "留意日照"],
                    wind="无风"),
    "venus": dict(name_zh="金星", name_en="Venus", parent="venus", landable=True,
                  metric="地表温度", kind="SURFACE", condition="硫酸云",
                  pill=("能见度 2 km", "VISIBILITY"),
                  details=[("日照与周期", "太阳日 117 天", "云层遮蔽", 0.60),
                           ("大气与气压", "92 bar", "硫酸云 风速 0.4 m/s", 0.98),
                           ("天气现象", "硫酸云", "能见度 2 km", 0.35),
                           ("辐射与紫外线", "辐射 弱", "云层遮蔽", 0.20)],
                  advice=["防高温", "极端高温", "高压环境", "硫酸云", "云层观察", "注意防护"],
                  wind="东风 0.4 m/s"),
    "moon": dict(name_zh="月球", name_en="Moon", parent="moon", landable=True,
                 metric="月面地表温度", kind="SURFACE", condition="晴 无大气",
                 pill=("辐射 中等", "RADIATION"),
                 details=[("日照与周期", "昼夜 29.5 天", "无云无降水", 0.70),
                          ("大气与气压", "0 Pa", "真空 风速 0 m/s", 0.0),
                          ("天气现象", "晴", "无云无降水", 0.10),
                          ("辐射与紫外线", "辐射 中等", "注意遮蔽", 0.60)],
                 advice=["注意保暖", "防辐射", "昼夜温差", "留意月夜", "注意防尘", "留意日照"],
                 wind="无风"),
    "mars": dict(name_zh="火星", name_en="Mars", parent="mars", landable=True,
                 metric="地表温度", kind="SURFACE", condition="晴 扬尘",
                 pill=("扬尘 2 级", "DUST"),
                 details=[("日照与周期", "日落 18:42", "火星时", 0.70),
                          ("大气与气压", "7.4 hPa", "二氧化碳 风速 7.4 m/s", 0.18),
                          ("天气现象", "扬尘", "尘光学厚度 0.6", 0.45),
                          ("辐射与紫外线", "UV 强", "注意遮蔽", 0.78)],
                 advice=["注意保暖", "注意防尘", "昼夜温差", "减少外出", "加压环境", "关注沙尘"],
                 wind="西风 7.4 m/s"),
    "jupiter": dict(name_zh="木星", name_en="Jupiter", parent="jupiter", landable=False,
                    metric="1 bar", kind="REFERENCE_1BAR", condition="氨云",
                    pill=("风速 120 m/s", "WIND"),
                    details=[("日照与周期", "自转 9.9 小时", "1 bar", 0.50),
                             ("大气与气压", "1 bar", "纬向风 120 m/s", 0.50),
                             ("天气现象", "氨云", "云带活动活跃", 0.75),
                             ("辐射与紫外线", "辐射 强", "注意屏蔽", 0.70)],
                    advice=["云层观测", "风暴活跃", "强辐射", "高空风", "留意气压", "云带变化"],
                    wind="纬向风 120 m/s"),
    "saturn": dict(name_zh="土星", name_en="Saturn", parent="saturn", landable=False,
                   metric="1 bar", kind="REFERENCE_1BAR", condition="晴",
                   pill=("风速 150 m/s", "WIND"),
                   details=[("日照与周期", "自转 10.7 小时", "1 bar", 0.50),
                            ("大气与气压", "1 bar", "极区风 150 m/s", 0.50),
                            ("天气现象", "六边形急流", "极区长期稳定结构", 0.80),
                            ("辐射与紫外线", "辐射 中等", "注意屏蔽", 0.45)],
                   advice=["云层观测", "极寒", "强风", "辐射防护", "高空风", "留意气压"],
                   wind="极区风 150 m/s"),
    "uranus": dict(name_zh="天王星", name_en="Uranus", parent="uranus", landable=False,
                   metric="1 bar", kind="REFERENCE_1BAR", condition="甲烷云",
                   pill=("风速 90 m/s", "WIND"),
                   details=[("日照与周期", "自转 17.2 小时", "1 bar", 0.50),
                            ("大气与气压", "1 bar", "纬向风 90 m/s", 0.50),
                            ("天气现象", "甲烷云", "大气平静", 0.30),
                            ("辐射与紫外线", "辐射 中等", "磁层强", 0.55)],
                   advice=["云层观测", "极寒", "高空风", "辐射防护", "留意气压", "云带变化"],
                   wind="纬向风 90 m/s"),
    "neptune": dict(name_zh="海王星", name_en="Neptune", parent="neptune", landable=False,
                    metric="1 bar", kind="REFERENCE_1BAR", condition="强风",
                    pill=("风速 580 m/s", "WIND"),
                    details=[("日照与周期", "自转 16.1 小时", "1 bar", 0.50),
                             ("大气与气压", "1 bar", "风速 580 m/s", 0.92),
                             ("天气现象", "甲烷云", "超音速风与风暴", 0.85),
                             ("辐射与紫外线", "辐射 中等", "磁层强", 0.60)],
                    advice=["云层观测", "极寒", "强风", "辐射防护", "留意气压", "云带变化"],
                    wind="超音速风 580 m/s"),
    "pluto": dict(name_zh="冥王星", name_en="Pluto", parent="pluto", landable=True,
                  metric="地表温度", kind="SURFACE", condition="极寒 稀薄大气",
                  pill=("日照 极弱", "SUNLIGHT"),
                  details=[("日照与周期", "光照 暮光", "氮冰地表", 0.20),
                           ("大气与气压", "0.01 bar", "稀薄 风速 1.2 m/s", 0.01),
                           ("天气现象", "晴 极寒", "无降水", 0.10),
                           ("辐射与紫外线", "辐射 极弱", "日照极弱", 0.10)],
                  advice=["注意保暖", "防辐射", "极寒", "减少外出", "注意防尘", "留意日照"],
                  wind="微风 1.2 m/s"),
}

WMO_GLYPH = {
    0: ("SUN", "晴"), 1: ("CLOUD_SUN", "晴间多云"), 2: ("CLOUD_SUN", "多云"),
    3: ("CLOUD", "阴"), 45: ("CLOUD", "雾"), 48: ("CLOUD", "雾凇"),
    51: ("RAIN", "毛毛雨"), 61: ("RAIN", "小雨"), 63: ("RAIN", "中雨"), 65: ("RAIN", "大雨"),
    71: ("SNOW", "小雪"), 73: ("SNOW", "中雪"), 75: ("SNOW", "大雪"),
    80: ("RAIN", "阵雨"), 81: ("RAIN", "阵雨"), 82: ("RAIN", "强阵雨"),
    95: ("RAIN", "雷阵雨"), 96: ("RAIN", "雷暴"), 99: ("RAIN", "强雷暴"),
}


def load_json(name: str) -> dict:
    return json.loads((PROCESSED / name).read_text(encoding="utf-8"))


WEEKDAY_NAMES = ["周一", "周二", "周三", "周四", "周五", "周六", "周日"]


def date_label(index: int) -> str:
    if index == 0:
        return "今天"
    if index == 1:
        return "明天"
    return WEEKDAY_NAMES[(REF_EPOCH + timedelta(days=index)).weekday()]


def date_text(index: int) -> str:
    return (REF_EPOCH + timedelta(days=index)).strftime("%m/%d")


def make_forecast15(
    temp_c: int,
    high_c: int,
    low_c: int,
    glyph: str,
    condition: str,
    night_glyph: str,
    night_condition: str,
    aqi_text: str | None,
    wind_text: str,
    spread: int = 3,
) -> list[dict]:
    """离线基线 15 日序列；运行时由 ClimateEngine 按物理曲线覆盖。"""
    result = []
    for index in range(15):
        shift = ((index * 3) % (spread * 2 + 1)) - spread
        result.append({
            "label": date_label(index),
            "dateText": date_text(index),
            "condition": condition,
            "glyph": glyph,
            "lowC": low_c + shift,
            "highC": high_c + shift,
            "nightCondition": night_condition,
            "nightGlyph": night_glyph,
            "aqiText": aqi_text,
            "windText": wind_text,
        })
    return result


def make_hourly(temp_c: int, glyph: str, spread: int = 2) -> list[dict]:
    """离线基线 25 个整点：前一小时 + 现在 + 后续 23 小时；运行时由 ClimateEngine 覆盖。"""
    base_hour = REF_EPOCH.hour
    result = []
    for offset in range(-1, 24):
        if offset == 0:
            label = "现在"
        else:
            label = f"{(base_hour + offset) % 24:02d}:00"
        i = offset + 1
        result.append({
            "timeLabel": label,
            "temperatureC": temp_c + ((i * 3) % (spread * 2 + 1)) - spread,
            "glyph": glyph,
        })
    return result


def make_destination(
    *,
    dest_id: str,
    parent_body_id: str,
    parent_name_zh: str,
    name_zh: str,
    name_en: str,
    metric: str,
    kind: str,
    condition: str,
    temperature_c: int,
    high_c: int,
    low_c: int,
    pill: tuple[str, str],
    scene_key: str,
    details: list[tuple[str, str, str, float]],
    advice: list[str],
    wind_text: str,
    climate_spec: dict,
    aqi_text: str | None = None,
    glyph: str = "SUN",
    night_glyph: str = "MOON",
    night_condition: str = "晴",
    spread: int = 3,
    short_name_zh: str = "",
    subtitle_zh: str = "",
) -> dict:
    scene = SCENES[scene_key]
    accent = ACCENTS[scene_key]
    advice_glyphs = ["home", "shield", "sun", "thermo", "wind", "book"]
    return {
        "bodyId": dest_id,
        "parentBodyId": parent_body_id,
        "parentNameZh": parent_name_zh,
        "nameZh": name_zh,
        "nameEn": name_en,
        "shortNameZh": short_name_zh,
        "subtitleZh": subtitle_zh,
        "bodyType": "PLANET",
        "landable": scene_key not in ("jupiter", "saturn", "uranus", "neptune", "sun", "exo_hot_jupiter", "exo_sub_neptune"),
        "primaryMetricLabel": metric,
        "temperatureKind": kind,
        "locationName": name_zh,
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
            "accentStartColor": accent[0],
            "accentMidColor": accent[1],
            "accentEndColor": accent[2],
        },
        "forecast": make_forecast15(temperature_c, high_c, low_c, glyph, condition,
                                    night_glyph, night_condition, aqi_text, wind_text, spread)[:3],
        "forecast15": make_forecast15(temperature_c, high_c, low_c, glyph, condition,
                                      night_glyph, night_condition, aqi_text, wind_text, spread),
        "hourly": make_hourly(temperature_c, glyph, max(1, spread // 2)),
        "details": [
            {"title": t, "value": v, "caption": c, "meterFraction": f}
            for t, v, c, f in details
        ],
        "advice": [{"label": label, "glyphKey": advice_glyphs[i % len(advice_glyphs)]}
                   for i, label in enumerate(advice)],
        "climateSpec": climate_spec,
    }


def wind_phrase(ms: float) -> str:
    if ms < 3:
        return "微风"
    if ms < 8:
        return "和风"
    if ms < 17:
        return "强风"
    return "大风"


def build_earth() -> list[dict]:
    points = {p["id"]: p for p in load_json("earth_reference_points_v07.json")["points"]}
    samples = load_json("earth_reference_live_sample_v07.json")["points"]

    landmarks = [
        ("earth_everest", "珠穆朗玛峰", "Mount Everest", "everest", None, "earth", None, None),
        ("earth_mariana", "马里亚纳海沟", "Challenger Deep", "mariana_trench", None, "deep_sea", None, None),
        ("earth_dead_sea", "死海", "Dead Sea", "dead_sea", None, "earth", None, None),
        ("earth_in_salah", "撒哈拉腹地 因萨拉赫", "In Salah", "in_salah", None, "earth", None, None),
        ("earth_death_valley", "死亡谷", "Death Valley", "death_valley", None, "earth", None, None),
        ("earth_atacama", "阿塔卡马沙漠", "Atacama Desert", None, (-23.5, -68.2, 2400), "earth", "晴 极干", None),
        ("earth_south_pole", "南极点 阿蒙森-斯科特站", "South Pole Station", "south_pole", None, "earth", None, None),
        ("earth_vostok", "东方站 南极寒极", "Vostok Station", "vostok_station", None, "earth", None, None),
        ("earth_north_pole", "北极点 海冰", "North Pole", "north_pole", None, "earth", None, None),
        ("earth_summit", "格陵兰冰盖顶点", "Summit Greenland", "summit_greenland", None, "earth", None, None),
        ("earth_longyearbyen", "朗伊尔城 斯瓦尔巴", "Longyearbyen", "longyearbyen", None, "earth", None, None),
        ("earth_kilimanjaro", "乞力马扎罗山", "Mount Kilimanjaro", None, (-3.07, 37.36, 5895), "earth", "晴 高海拔", None),
        ("earth_tibet", "青藏高原", "Tibetan Plateau", None, (32.5, 88.0, 4800), "earth", "晴 高原风", None),
        ("earth_manaus", "亚马逊雨林 马瑙斯", "Manaus", "manaus", None, "earth", None, None),
        ("earth_congo", "刚果盆地", "Congo Basin", "kinshasa", None, "earth", "多云 湿热", None),
        ("earth_bengal", "孟加拉湾 恒河三角洲", "Ganges Delta", None, (22.0, 90.0, 5), "earth", "多云 季风", None),
        ("earth_typhoon", "西北太平洋台风带", "Western Pacific Typhoon Belt", None, (17.0, 132.0, 0), "earth", "阵雨 季风", None),
        ("earth_yakutsk", "西伯利亚 雅库茨克", "Yakutsk", "yakutsk", None, "earth", None, None),
        ("earth_ushuaia", "巴塔哥尼亚 乌斯怀亚", "Ushuaia", "ushuaia", None, "earth", None, None),
        ("earth_mediterranean", "地中海沿岸", "Mediterranean Coast", "rome", None, "earth", None, None),
        ("earth_gbr", "大堡礁", "Great Barrier Reef", None, (-18.3, 147.7, 0), "earth", "晴 湿润", None),
        ("earth_south_island", "新西兰南岛", "South Island", None, (-43.7, 170.1, 760), "earth", "多云 温带", None),
    ]

    result = []
    for dest_id, name_zh, name_en, seed_id, explicit, scene_key, cond_override, pill_override in landmarks:
        if dest_id == "earth_mariana":
            result.append(make_destination(
                dest_id=dest_id, parent_body_id="earth", parent_name_zh="地球",
                name_zh=name_zh, name_en=name_en, metric="深海 10,935 m", kind="DEEP_SEA",
                condition="深海 无光", temperature_c=3, high_c=4, low_c=1,
                pill=("水压 1,093 bar", "WATER_PRESSURE"), scene_key="deep_sea",
                details=[("日照与周期", "无日照", "水深 10,935 m", 0.05),
                         ("大气与气压", "1,093 bar", "海底低温海水，盐度稳定", 1.0),
                         ("天气现象", "深海 无光", "无降水", 0.10),
                         ("辐射与紫外线", "无紫外线", "完全遮蔽", 0.0)],
                advice=["留意水温", "高压环境", "无光环境", "深海静稳", "密闭通行", "气压适应"],
                wind_text="洋流 0.2 m/s", glyph="CLOUD", night_glyph="CLOUD",
                night_condition="深海 无光", aqi_text=None, spread=0,
                climate_spec={"model": "DEEP_SEA", "bodyId": "earth",
                              "latitudeDeg": 11.3733, "longitudeEastDeg": 142.5917,
                              "elevationM": -10935.0, "referenceTempK": 276.15},
            ))
            continue

        sample = samples.get(seed_id) if seed_id else None
        lat = explicit[0] if explicit else (points[seed_id]["lat"] if seed_id in points else 0.0)
        lon = explicit[1] if explicit else (points[seed_id]["lon"] if seed_id in points else 0.0)
        elev = explicit[2] if explicit else (points[seed_id]["elevation_m"] if seed_id in points else 0)
        if sample:
            cur = sample["forecast"]["current"]
            daily = sample["forecast"]["daily"]
            temp_c = round(cur["temperature_2m"])
            high_c = round(daily["temperature_2m_max"][0])
            low_c = round(daily["temperature_2m_min"][0])
            pressure = round(cur["surface_pressure"])
            wind_ms = round(cur["wind_speed_10m"] / 3.6, 1)
            humidity = round(cur["relative_humidity_2m"])
            glyph, wmo_cond = WMO_GLYPH.get(cur["weather_code"], ("CLOUD_SUN", "多云"))
            condition = cond_override or wmo_cond
            pill_text = pill_override or f"风速 {wind_ms} m/s"
            pill_override_final = (pill_text, "WIND")
            pressure_text = f"{pressure} hPa"
            wind_text = f"风 {wind_ms} m/s"
            sunrise = daily["sunrise"][0].split("T")[-1][:5]
            sunset = daily["sunset"][0].split("T")[-1][:5]
            uv_max = daily.get("uv_index_max", [5.0])[0]
        else:
            temp_c = round(28 - abs(lat) * 0.55 - elev / 180)
            high_c, low_c = temp_c + 4, temp_c - 6
            condition = cond_override or "晴"
            glyph, _ = WMO_GLYPH[0]
            pressure = round(1013 * (1 - elev / 44300) ** 5.255)
            pressure_text = f"{pressure} hPa"
            wind_ms = 3.2
            wind_text = f"东南风 {wind_ms} m/s"
            humidity = 45 if abs(lat) < 55 else 62
            sunrise, sunset = "06:30", "18:10"
            uv_max = 7.0 if abs(lat) < 30 or elev > 2500 else 4.0
            pill_override_final = (f"风速 {wind_ms} m/s", "WIND")

        uv_text = "UV 强" if uv_max >= 6 else ("UV 中等" if uv_max >= 3 else "UV 弱")
        short_zh, subtitle_zh = SHORT_LABELS.get(dest_id, ("", ""))
        result.append(make_destination(
            dest_id=dest_id, parent_body_id="earth", parent_name_zh="地球",
            name_zh=name_zh, name_en=name_en, short_name_zh=short_zh, subtitle_zh=subtitle_zh,
            metric="地表温度", kind="SURFACE",
            condition=condition, temperature_c=temp_c, high_c=high_c, low_c=low_c,
            pill=pill_override_final, scene_key="earth",
            details=[("日照与周期", f"{sunrise} / {sunset}", f"日出日落  海拔 {elev} m", 0.70),
                     ("大气与气压", pressure_text, f"湿度 {humidity}%  {wind_text}", 0.52),
                     ("天气现象", condition, "未来 24 小时变化平缓", 0.45),
                     ("辐射与紫外线", uv_text, "注意防晒" if uv_max >= 6 else "适宜外出", 0.62)],
            advice=["注意防晒", "留意温差", "适宜出行", "注意补水", "关注风力", "舒适度高"],
            wind_text=wind_text, aqi_text=None, glyph=glyph,
            night_glyph="MOON", night_condition="晴", spread=3,
            climate_spec={
                "model": "EARTH", "bodyId": "earth",
                "latitudeDeg": lat, "longitudeEastDeg": lon, "elevationM": float(elev),
                "earthBaseTempC": float(temp_c), "earthBaseHighC": float(high_c),
                "earthBaseLowC": float(low_c),
            },
        ))
    return result


def venus_elevation_m(name_en: str) -> float:
    anchors = load_json("terrain_lut/terrain_anchors.json")["bodies"]["venus"]["real_anchor_km"]
    for key, km in anchors.items():
        if key.lower().replace("_", " ") in name_en.lower():
            return km * 1000.0
    return 0.0


def baseline_mars(lat: float, lon: float) -> tuple[int, int, int]:
    astro = mars24(REF_EPOCH, lat, lon)
    tau = climate.mars_tau(astro["Ls_deg"], climate.mars_year(REF_MS), 0.42)
    curve = climate.simulate_mars(astro["Ls_deg"], astro["r_AU"], lat_deg=lat,
                                  tau_override=tau, nstep=48, spinup=7)["curve_k"]
    idx = int(astro["LTST_h"] / 24.0 * 48) % 48
    cur = round(curve[idx] - 273.15)
    return cur, round(max(curve) - 273.15), round(min(curve) - 273.15)


def baseline_moon(lat: float, lon: float) -> tuple[int, int, int]:
    curve = climate.simulate_airless("moon", lat, nstep=120, cycles=4)["curve_k"]
    jd = JD_UNIX_EPOCH + REF_MS / 86_400_000.0
    phase = ((jd - 2451550.09765) / 29.530588 - lon / 360.0) % 1.0
    idx = int(phase * 120) % 120
    return round(curve[idx] - 273.15), round(max(curve) - 273.15), round(min(curve) - 273.15)


def baseline_mercury(lat: float, lon: float) -> tuple[int, int, int]:
    curve = climate.simulate_airless("mercury", lat, lon, nstep=360, cycles=4)["curve_k"]
    d = JD_UNIX_EPOCH + 69.184 / 86400.0 - JD_J2000
    m_deg = (174.796 + 360.0 * d / 87.9691) % 360.0
    phase = ((m_deg + lon / 1.5) / 360.0) % 1.0
    idx = int(phase * 360) % 360
    return round(curve[idx] - 273.15), round(max(curve) - 273.15), round(min(curve) - 273.15)


def build_non_earth() -> list[dict]:
    places = load_json("selected_places.json")["places"]
    solar = load_json("solar_reference_points.json")["reference_points"]
    result = []
    for place in places:
        body_id = place["body_id"]
        profile = BODY_PROFILE[body_id]
        lat = place.get("center_lat_deg") or 0.0
        lon = place.get("center_lon_deg_east") or 0.0
        elev = venus_elevation_m(place["name_en"]) if body_id == "venus" else 0.0

        spec = {"model": body_id.upper(), "bodyId": body_id,
                "latitudeDeg": lat, "longitudeEastDeg": lon, "elevationM": elev}
        details = list(profile["details"])
        details[0] = (details[0][0], details[0][1], f"纬度 {abs(lat):.1f}°  {details[0][2]}", details[0][3])

        if body_id == "mars":
            temp_c, high_c, low_c = baseline_mars(lat, lon)
            spec["tau"] = 0.42
        elif body_id == "moon":
            temp_c, high_c, low_c = baseline_moon(lat, lon)
        elif body_id == "mercury":
            temp_c, high_c, low_c = baseline_mercury(lat, lon)
        elif body_id == "venus":
            prof = climate.venus_profile(elev / 1000.0)
            temp_c = high_c = low_c = round(prof["temp_k"] - 273.15)
            details[1] = ("大气与气压", f"{prof['pressure_bar']:.1f} bar",
                          f"海拔 {elev / 1000.0:.1f} km  硫酸云 风速 0.4 m/s", 0.98)
        elif body_id in climate.GIANT_ANCHORS:
            a = climate.GIANT_ANCHORS[body_id]
            prof = climate.giant_planet_ref(body_id, lat, 1.0)
            temp_c = high_c = low_c = round(prof["temp_k"] - 273.15)
            spec["model"] = "GIANT"
            spec.update(referenceTempK=a["t_1bar"], reference01BarK=a["t_0p1bar"],
                        latitudeAmpK=a["lat_amp"], referencePressureBar=1.0)
        else:  # pluto：有效反照率能量平衡，定标到 NASA fact sheet 24–38 K
            prof = climate.pluto_profile(REF_MS, lat, lon)
            temp_c = round(prof["temp_k"] - 273.15)
            high_c = round(prof["t_max_k"] - 273.15)
            low_c = round(prof["t_min_k"] - 273.15)
            spec["model"] = "PLUTO"

        result.append(make_destination(
            dest_id=place["id"], parent_body_id=body_id, parent_name_zh=profile["name_zh"],
            name_zh=place["name_zh"], name_en=place["name_en"],
            metric=profile["metric"], kind=profile["kind"], condition=profile["condition"],
            temperature_c=temp_c, high_c=high_c, low_c=low_c, pill=profile["pill"],
            scene_key=body_id, details=details, advice=profile["advice"],
            wind_text=profile["wind"], glyph="CLOUD" if body_id in ("jupiter", "saturn", "uranus", "neptune", "venus") else "SUN",
            night_glyph="MOON" if body_id in ("moon", "mars", "pluto", "mercury") else "CLOUD",
            night_condition=profile["condition"],
            spread=0 if body_id in ("venus", "jupiter", "saturn", "uranus", "neptune", "pluto") else 2,
            climate_spec=spec,
        ))

    solar_names = {
        "sun_photosphere_equator": ("光球 赤道", "光球", "PHOTOSPHERE", "光球 活跃"),
        "sun_photosphere_corona_1p5": ("日冕 1.5 太阳半径", "日冕", "CORONA", "日冕 宁静"),
        "sun_umbra_example": ("太阳黑子 本影", "黑子本影", "SUNSPOT_UMBRA", "黑子 本影"),
        "sun_corona_active_example": ("活动区 日冕", "日冕", "CORONA", "活动区 日冕"),
        "sun_core_center": ("太阳核心", "太阳核心", "SOLAR_CORE", "核心 高能"),
    }
    for point in solar[:5]:
        name_zh, metric, kind, condition = solar_names.get(point["id"], (point["name_zh"], "光球", "PHOTOSPHERE", "光球 活跃"))
        temp_c = round(point["temp_k"] - 273.15)
        result.append(make_destination(
            dest_id=point["id"], parent_body_id="sun", parent_name_zh="太阳",
            name_zh=name_zh, name_en=point["id"], metric=metric, kind=kind,
            condition=condition, temperature_c=temp_c, high_c=temp_c, low_c=temp_c,
            pill=("辐射 极强", "RADIATION"), scene_key="sun",
            details=[("日照与周期", "自转 25.4 天", "太阳赤道", 0.70),
                     ("大气与气压", "无固体表面", "等离子体", 0.0),
                     ("天气现象", "光球活动", "活动区变化", 0.80),
                     ("辐射与紫外线", "辐射 极强", "注意屏蔽", 1.0)],
            advice=["留意辐射", "强光防护", "活动区观测", "注意遮蔽", "高温环境", "光照极强"],
            wind_text="太阳风 450 km/s", glyph="SUN", night_glyph="SUN",
            night_condition=condition, spread=0,
            climate_spec={"model": "SUN", "bodyId": "sun", "referenceTempK": float(point["temp_k"])},
        ))
    return result


EXO_SPEC = {
    "Kepler-22 b": ("exo_kepler_22b", "开普勒-22b", "Kepler-22b", None),
    "TRAPPIST-1 e": ("exo_trappist_1e", "TRAPPIST-1e", "TRAPPIST-1e", 0.0),
    "Proxima Cen b": ("exo_proxima_b", "比邻星 b", "Proxima Centauri b", 0.0),
    "HD 189733 b": ("exo_hd_189733b", "HD 189733b", "HD 189733b", None),
    "HD 209458 b": ("exo_hd_209458b", "HD 209458b", "HD 209458b", None),
    "WASP-12 b": ("exo_wasp_12b", "WASP-12b", "WASP-12b", None),
    "K2-18 b": ("exo_k2_18b", "K2-18b", "K2-18b", None),
    "51 Peg b": ("exo_51_peg_b", "飞马座 51b", "51 Pegasi b", None),
    "Kepler-452 b": ("exo_kepler_452b", "开普勒-452b", "Kepler-452b", None),
    "LHS 1140 b": ("exo_lhs_1140b", "LHS 1140b", "LHS 1140b", 20.0),
    "Kepler-186 f": ("exo_kepler_186f", "开普勒-186f", "Kepler-186f", 20.0),
    "GJ 1214 b": ("exo_gj_1214b", "GJ 1214b", "GJ 1214b", None),
}


def build_exoplanets() -> list[dict]:
    seed = load_json("exoplanet_seed_catalog_v07.json")["planets"]
    result = []
    for pl in seed:
        name_en_raw = pl["pl_name"]
        dest_id, name_zh, name_en, lat_override = EXO_SPEC[name_en_raw]
        period = pl["pl_orbper"]
        a_au = pl["pl_orbsmax"]
        teq_archive = pl["pl_eqt"]
        teq_calc = pl["teq_calc_A030_K"]
        landable = name_en_raw in climate.EXOPLANET_LANDABLE
        locked = name_en_raw in climate.EXOPLANET_TIDALLY_LOCKED
        if landable:
            mean_k = teq_calc + climate.EXOPLANET_GREENHOUSE_K
            lat = lat_override if lat_override is not None else 0.0
            lon = 90.0 if locked else 0.0
            ltsh = 12.0
            temp_k = climate.exoplanet_surface_temp_k(pl, ltsh, lat, lon)
            temp_c = round(temp_k - 273.15)
            if locked:
                high_c, low_c = temp_c + 1, temp_c - 1
            else:
                amp_c = round(8.0 * math.cos(math.radians(lat)))
                high_c, low_c = temp_c + amp_c, temp_c - amp_c
            condition = "晴 温和" if mean_k >= 273 else ("晴 微寒" if mean_k >= 255 else "晴 寒冷")
            scene_key = "exo_rocky"
            kind = "SURFACE"
            metric = "地表温度"
            details = [
                ("日照与轨道", f"公转 {period:.2f} 天", "潮汐锁定" if locked else "自转约 24 小时", 0.60),
                ("大气与气压", "尚在描绘", "含自然温室增温", 0.40),
                ("天气现象", condition, "无降水观测", 0.35),
                ("辐射与紫外线", "恒星耀斑" if locked else "恒星辐射", "注意防护", 0.72),
            ]
            advice = ["注意保暖", "防辐射", "留意温差", "适宜观测", "注意补水", "关注风暴"]
            glyph, night_glyph, night_cond = "SUN", "MOON", "晴 寒夜" if mean_k < 273 else "晴 夜"
            spec = {"model": "EXOPLANET", "bodyId": "exoplanet", "latitudeDeg": lat,
                    "longitudeEastDeg": lon, "referenceTempK": mean_k,
                    "dayNightAmpK": 1.5 if locked else 8.0,
                    "tidallyLocked": locked, "orbitalPeriodDays": period}
        else:
            temp_k = teq_archive
            temp_c = round(temp_k - 273.15)
            high_c = low_c = temp_c
            if temp_k >= 1500:
                condition = "炽热 云层"
            elif temp_k >= 800:
                condition = "高温 云层"
            elif temp_k >= 400:
                condition = "高温 霾"
            else:
                condition = "云层 反射"
            # HD 189733b 原地升级为专属玻璃雨天气（保留主目录条目与云顶温度口径）。
            glass_planet = name_en_raw == "HD 189733 b"
            if glass_planet:
                condition = "玻璃雨"
            hot_jupiter = pl["pl_rade"] > 10 and pl["pl_bmasse"] > 100
            scene_key = "exo_hot_jupiter" if hot_jupiter else "exo_sub_neptune"
            kind = "EQUILIBRIUM"
            metric = "云顶温度"
            details = [
                ("日照与轨道", f"公转 {period:.2f} 天", f"距恒星 {a_au:.3f} AU", 0.50),
                ("大气与气压", "无固体表面", "云顶观测", 0.50),
                ("天气现象", condition, "硅酸盐云与玻璃雨（推断）" if glass_planet else "云层主导", 0.65),
                ("辐射与紫外线", "恒星辐射", "远距观测", 0.70),
            ]
            advice = ["云顶观测", "高温防护", "强辐射", "关注风暴", "远距观测", "留意轨道"]
            glyph, night_glyph, night_cond = ("RAIN", "RAIN", condition) if glass_planet else ("CLOUD", "CLOUD", condition)
            spec = {"model": "EQUILIBRIUM", "bodyId": dest_id if glass_planet else "exoplanet", "referenceTempK": temp_k}
        result.append(make_destination(
            dest_id=dest_id, parent_body_id=scene_key, parent_name_zh="系外行星",
            name_zh=name_zh, name_en=name_en,
            metric=metric, kind=kind, condition=condition,
            temperature_c=temp_c, high_c=high_c, low_c=low_c,
            pill=("恒星辐射", "RADIATION"), scene_key=scene_key,
            details=details, advice=advice,
            wind_text="恒星风" if landable else (
                "超音速风 2 km/s" if (not landable and name_en_raw == "HD 189733 b")
                else ("高空风" if scene_key == "exo_hot_jupiter" else "云层环流")
            ),
            glyph=glyph, night_glyph=night_glyph, night_condition=night_cond,
            spread=1 if landable and not locked else 0,
            climate_spec=spec,
        ))
    return result


def main() -> None:
    from build_environment_fields import apply_environment_fields

    bodies = build_earth() + build_non_earth() + build_exoplanets()
    catalog = {
        "schemaVersion": "1.0",
        "catalogId": "xinghou_catalog_v10",
        "defaultBodyId": "mars_029",
        "bodies": bodies,
    }
    catalog = apply_environment_fields(catalog)
    OUT.write_text(json.dumps(catalog, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {OUT} ({len(bodies)} destinations)")


if __name__ == "__main__":
    main()
