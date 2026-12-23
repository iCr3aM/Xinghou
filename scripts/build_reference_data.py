#!/usr/bin/env python3
"""Build curated reference datasets for the planetary weather app plan.

Outputs:
  data/processed/planets_reference.json
  data/processed/selected_places.json
Raw inputs stay untouched under data/raw/.
"""
from __future__ import annotations

import io
import json
import zipfile
from datetime import date
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RAW = ROOT / "data" / "raw"
OUT = ROOT / "data" / "processed"
AU_KM = 149_597_870.7
TODAY = date.today().isoformat()

# Values transcribed from NASA NSSDC Planetary Fact Sheets (see source_id per body).
BODIES = [
    {
        "id": "mercury", "name_zh": "水星", "name_en": "Mercury", "category": "planet",
        "order": 1, "parent": None,
        "radius_km": 2439.7, "semimajor_axis_mkm": 57.909,
        "solar_irradiance_w_m2": 9082.7, "bond_albedo": 0.068,
        "blackbody_temp_k": 439.6, "obliquity_deg": 0.034,
        "sidereal_rotation_hours": 1407.6, "solar_day_hours": 4222.6,
        "orbital_period_days": 87.969,
        "temperature_reference": {
            "basis": "surface_mean", "mean_k": 440, "mean_c": 167,
            "range_c": [-180, 430], "range_note": "NASA Science: 白昼约 430°C、夜间约 -180°C；极区永久阴影坑可低至约 100 K 以下（热模型）。",
            "diurnal_note": "无大气缓冲，昼夜温差极大；自转/公转 3:2 共振导致太阳日 175.94 地球日，且轨道偏心使‘热极’随近日点漂移。"
        },
        "surface_pressure_bar": 5e-15,
        "atmosphere_summary": "几乎无大气；极稀薄外逸层（Na、Mg、O、H 等）",
        "wind_note": "不适用（外逸层）",
        "model_tier": "airless_thermal_model",
        "source_ids": ["nasa_factsheet_mercury", "nasa_science_mercury"]
    },
    {
        "id": "venus", "name_zh": "金星", "name_en": "Venus", "category": "planet",
        "order": 2, "parent": None,
        "radius_km": 6051.8, "semimajor_axis_mkm": 108.210,
        "solar_irradiance_w_m2": 2601.3, "bond_albedo": 0.77,
        "blackbody_temp_k": 226.6, "obliquity_deg": 177.36,
        "sidereal_rotation_hours": -5832.6, "solar_day_hours": 2802.0,
        "orbital_period_days": 224.701,
        "temperature_reference": {
            "basis": "surface_mean_and_layers", "mean_k": 737, "mean_c": 464,
            "range_c": None, "range_note": "NASA NSSDC 表面平均 737 K (464°C)，日较差约 0；云顶/高空需按高度单独建模。Akatsuki 夜间表面反演约 698 K，说明绝对定标仍有 ~10 K 级不确定性；应用采用 NASA/VIRA 参考并展示不确定度。",
            "altitude_profile_note": "表面气压 92 bar；近表面气温直减率约 7.6–8 K/km；Maxwell Montes（约 11 km）估算约 380–390°C。云层约 48–70 km，顶部超旋转约 4 地球日一周。",
            "cloud_layer": {"altitude_km": [48, 70], "composition": "硫酸液滴 + 少量水", "note": "上层云 57–70 km，光化学产生硫酸；不按‘地面降雨’展示。"}
        },
        "surface_pressure_bar": 92.0,
        "atmosphere_summary": "CO2 96.5%、N2 3.5%；微量 SO2（约 150 ppm）、Ar、H2O、CO 等；硫酸云",
        "wind_note": "地表 0.3–1.0 m/s；云顶超旋转约 100 m/s（4 天绕行一周）",
        "model_tier": "surface_isothermal_plus_altitude_profile",
        "source_ids": ["nasa_factsheet_venus", "nasa_venus_lithograph", "venus_clouds_review", "akatsuki_venus_nightside_2019"]
    },
    {
        "id": "earth", "name_zh": "地球", "name_en": "Earth", "category": "planet",
        "order": 3, "parent": None,
        "radius_km": 6371.0, "semimajor_axis_mkm": 149.598,
        "solar_irradiance_w_m2": 1361.0, "bond_albedo": 0.294,
        "blackbody_temp_k": 254.0, "obliquity_deg": 23.44,
        "sidereal_rotation_hours": 23.9345, "solar_day_hours": 24.0,
        "orbital_period_days": 365.256,
        "temperature_reference": {
            "basis": "live_forecast", "mean_k": 288, "mean_c": 15,
            "range_c": None,
            "range_note": "NASA 全球平均 288 K (15°C) 仅作气候基线；App 中地球页使用 Open-Meteo 实时预报与 CAMS 空气质量。"
        },
        "surface_pressure_bar": 1.014,
        "atmosphere_summary": "N2 78.08%、O2 20.95%、Ar 0.93%、CO2 约 0.04%（干空气，体积比）",
        "wind_note": "0–100 m/s（NASA Fact Sheet 全球范围）",
        "model_tier": "live_forecast_api",
        "source_ids": ["nasa_factsheet_earth", "open_meteo_forecast_docs", "open_meteo_air_quality_docs"]
    },
    {
        "id": "moon", "name_zh": "月球", "name_en": "Moon", "category": "natural_satellite",
        "order": 4, "parent": "earth",
        "radius_km": 1737.4, "semimajor_axis_mkm": 0.3844,
        "solar_irradiance_w_m2": 1361.0, "bond_albedo": 0.11,
        "blackbody_temp_k": 270.4, "obliquity_deg": 6.68,
        "sidereal_rotation_hours": 655.720, "solar_day_hours": 708.73,
        "orbital_period_days": 27.322,
        "temperature_reference": {
            "basis": "diviner_climatology_lut", "mean_k": None, "mean_c": None,
            "range_c": [-178, 124], "range_note": "赤道：正午最高约 387–397 K，黎明前最低约 95 K（Diviner 2017）；换算为约 -178 至 +124°C。极区永久阴影区可低于 100 K，岩石丰富区夜间可高出 50 K 以上。",
            "diurnal_note": "一个太阳日 29.53 地球日；无大气热惯性缓冲（仅表土热惯性）。"
        },
        "surface_pressure_bar": 3e-15,
        "atmosphere_summary": "几乎无大气；极稀薄外逸层（He、Ne、Ar、Na、K 等）",
        "wind_note": "不适用（外逸层）",
        "model_tier": "diviner_gcp_lut",
        "source_ids": ["nasa_factsheet_moon", "diviner_williams_2017", "diviner_gcp_pds"]
    },
    {
        "id": "mars", "name_zh": "火星", "name_en": "Mars", "category": "planet",
        "order": 5, "parent": None,
        "radius_km": 3389.5, "semimajor_axis_mkm": 227.956,
        "solar_irradiance_w_m2": 586.2, "bond_albedo": 0.250,
        "blackbody_temp_k": 209.8, "obliquity_deg": 25.19,
        "sidereal_rotation_hours": 24.6229, "solar_day_hours": 24.6597,
        "orbital_period_days": 686.980,
        "temperature_reference": {
            "basis": "mcd_climatology_plus_landed_observations", "mean_k": 214, "mean_c": -59,
            "range_c": [-89, -31], "range_note": "NASA NSSDC 全球平均约 214 K (-59°C)；Viking 1 日较差 184–242 K (-89 至 -31°C)。现代着陆点：Jezero 日均 209–232 K（MEDA，MY36），Curiosity 最新样本 Sol 4995：-71 / -5°C。",
            "diurnal_note": "一个火星日（sol）= 24 h 39 min 35.244 s；大气 CO2 凝结-升华驱动全球气压季节变化 4.0–8.7 mbar。"
        },
        "surface_pressure_bar": 0.00636,
        "pressure_range_bar": [0.0040, 0.0087],
        "atmosphere_summary": "CO2 95.1%、N2 2.59%、Ar 1.94%、O2 0.16%、CO 0.06%、H2O 约 0.021%（可变）；悬浮尘埃",
        "wind_note": "2–7 m/s（夏）、5–10 m/s（秋）、17–30 m/s（尘暴，Viking 着陆点）",
        "model_tier": "mars_climate_database_plus_live_landers",
        "source_ids": ["nasa_factsheet_mars", "mars24_algorithm", "mcd_epsc2026", "msl_rems_api", "mars2020_meda_pds", "meda_munguira_2024"]
    },
    {
        "id": "jupiter", "name_zh": "木星", "name_en": "Jupiter", "category": "planet",
        "order": 6, "parent": None,
        "radius_km": 69911.0, "semimajor_axis_mkm": 778.479,
        "solar_irradiance_w_m2": 50.26, "bond_albedo": 0.343,
        "blackbody_temp_k": 109.9, "obliquity_deg": 3.13,
        "sidereal_rotation_hours": 9.925, "solar_day_hours": 9.9259,
        "orbital_period_days": 4332.589,
        "temperature_reference": {
            "basis": "reference_pressure_levels", "mean_k": None, "mean_c": None,
            "levels": [{"pressure_bar": 1.0, "temp_k": 165, "temp_c": -108}, {"pressure_bar": 0.1, "temp_k": 112, "temp_c": -161}],
            "range_note": "无固体表面；默认展示 1 bar 参考层（相当于深对流层），可切换 0.1 bar 层。云顶/风暴特征的温度受纬向环流与局地动力影响，需叠加纬向修正；不把单一数值包装成‘地表温度’。",
            "diurnal_note": "自转约 9.925 h；云带与风暴相对 System III 经度快速漂移。"
        },
        "surface_pressure_bar": None,
        "atmosphere_summary": "H2 89.8%、He 10.2%、CH4 约 3000 ppm、NH3 约 260 ppm；含 NH4SH、H2O、NH3 云",
        "wind_note": "<30° 纬度可达约 150 m/s；>30° 约 40 m/s（NASA Fact Sheet）",
        "model_tier": "giant_planet_reference_level_zonal_model",
        "source_ids": ["nasa_factsheet_jupiter", "giant_planet_meteorology", "jupiter_cirs_2012"]
    },
    {
        "id": "saturn", "name_zh": "土星", "name_en": "Saturn", "category": "planet",
        "order": 7, "parent": None,
        "radius_km": 58232.0, "semimajor_axis_mkm": 1432.041,
        "solar_irradiance_w_m2": 14.82, "bond_albedo": 0.342,
        "blackbody_temp_k": 81.0, "obliquity_deg": 26.73,
        "sidereal_rotation_hours": 10.656, "solar_day_hours": 10.656,
        "orbital_period_days": 10755.699,
        "temperature_reference": {
            "basis": "reference_pressure_levels", "mean_k": None, "mean_c": None,
            "levels": [{"pressure_bar": 1.0, "temp_k": 134, "temp_c": -139}, {"pressure_bar": 0.1, "temp_k": 84, "temp_c": -189}],
            "range_note": "无固体表面；默认 1 bar 参考层。土星季节热响应滞后显著，1 mbar 处夏极可比冬极暖约 40 K（Fletcher et al.）；需支持季节项。",
            "diurnal_note": "自转约 10.656 h；北极六边形等特征相对 System III 漂移。"
        },
        "surface_pressure_bar": None,
        "atmosphere_summary": "H2 96.3%、He 3.25%、CH4 约 4500 ppm、NH3 约 125 ppm；上部云 NH3 冰",
        "wind_note": "<30° 纬度可达约 400 m/s；>30° 约 150 m/s",
        "model_tier": "giant_planet_reference_level_zonal_model",
        "source_ids": ["nasa_factsheet_saturn", "saturn_seasonal_review"]
    },
    {
        "id": "uranus", "name_zh": "天王星", "name_en": "Uranus", "category": "planet",
        "order": 8, "parent": None,
        "radius_km": 25362.0, "semimajor_axis_mkm": 2867.043,
        "solar_irradiance_w_m2": 3.69, "bond_albedo": 0.300,
        "blackbody_temp_k": 58.1, "obliquity_deg": 97.77,
        "sidereal_rotation_hours": -17.24, "solar_day_hours": 17.24,
        "orbital_period_days": 30685.400,
        "temperature_reference": {
            "basis": "reference_pressure_levels", "mean_k": None, "mean_c": None,
            "levels": [{"pressure_bar": 1.0, "temp_k": 76, "temp_c": -197}, {"pressure_bar": 0.1, "temp_k": 53, "temp_c": -220}],
            "range_note": "无固体表面；默认 1 bar 参考层。自转轴倾角 97.77°，极区季节效应极端；不存在 IAU 命名的固体点位。",
            "diurnal_note": "自转约 17.24 h（逆行）。"
        },
        "surface_pressure_bar": None,
        "atmosphere_summary": "H2 82.5%、He 15.2%、CH4 2.3%（体积比，NASA Fact Sheet）",
        "wind_note": "0–250 m/s（NASA Fact Sheet 全球范围）",
        "model_tier": "giant_planet_reference_level_zonal_model",
        "source_ids": ["nasa_factsheet_uranus"]
    },
    {
        "id": "neptune", "name_zh": "海王星", "name_en": "Neptune", "category": "planet",
        "order": 9, "parent": None,
        "radius_km": 24622.0, "semimajor_axis_mkm": 4514.953,
        "solar_irradiance_w_m2": 1.508, "bond_albedo": 0.290,
        "blackbody_temp_k": 46.6, "obliquity_deg": 28.32,
        "sidereal_rotation_hours": 16.11, "solar_day_hours": 16.11,
        "orbital_period_days": 60189.018,
        "temperature_reference": {
            "basis": "reference_pressure_levels", "mean_k": None, "mean_c": None,
            "levels": [{"pressure_bar": 1.0, "temp_k": 72, "temp_c": -201}, {"pressure_bar": 0.1, "temp_k": 55, "temp_c": -218}],
            "range_note": "无固体表面；默认 1 bar 参考层。1989 年 Voyager 2 观测到的大暗斑已消失，不应作为永久固定点位展示。",
            "diurnal_note": "自转约 16.11 h。"
        },
        "surface_pressure_bar": None,
        "atmosphere_summary": "H2 80.0%、He 19.0%、CH4 1.5%（体积比，NASA Fact Sheet）",
        "wind_note": "0–580 m/s（NASA Fact Sheet 全球范围）",
        "model_tier": "giant_planet_reference_level_zonal_model",
        "source_ids": ["nasa_factsheet_neptune", "neptune_alma_2025"]
    },
    {
        "id": "pluto", "name_zh": "冥王星", "name_en": "Pluto", "category": "dwarf_planet",
        "order": 10, "parent": None,
        "radius_km": 1188.0, "semimajor_axis_mkm": 5869.656,
        "solar_irradiance_w_m2": 0.873, "bond_albedo": 0.72,
        "blackbody_temp_k": 37.5, "obliquity_deg": 119.51,
        "sidereal_rotation_hours": -153.2928, "solar_day_hours": 153.2820,
        "orbital_period_days": 90560.0,
        "temperature_reference": {
            "basis": "surface_mean_range", "mean_k": None, "mean_c": None,
            "range_c": [-247, -233], "range_note": "NASA NSSDC 表面温度 24–38 K (-247 至 -233°C)；表面气压约 13 μbar，N2 冰-气平衡主导。列为可选扩展天体，不进入 v1.0 主包。",
            "diurnal_note": "自转 153.29 h（逆行）；极端椭圆轨道，季节/距离效应显著。"
        },
        "surface_pressure_bar": 1.3e-5,
        "atmosphere_summary": "N2 约 99.97%（公开事实表常记为 99% N2）、CH4 约 0.5%、CO 约 0.05%（随季节升华/凝结变化）",
        "wind_note": "数据稀缺；不提供实时风场",
        "model_tier": "thin_atmosphere_energy_balance_optional",
        "source_ids": ["nasa_factsheet_pluto"]
    },
]

# Correct optical/order note: Earth is 3rd planet, Moon is shown after Earth as satellite.
PLACE_SPECS = {
    "mercury": {
        "dataset": "MERCURY", "feature_names": [
            ("Caloris Planitia", "卡洛里盆地", "impact_basin", "巨大撞击盆地，热环境受地形与反照率影响"),
            ("Rachmaninoff", "拉赫玛尼诺夫撞击坑", "crater", "年轻撞击坑，反照率与热惯性与周围平原差异明显"),
            ("Shakespeare", "莎士比亚撞击坑", "crater", "中高纬撞击坑，展示纬度/入射角效应"),
            ("Michelangelo", "米开朗基罗撞击坑", "crater", "南半球撞击坑，晨昏线附近温度梯度大"),
            ("Tolstoj", "托尔斯泰撞击坑", "crater", "大型撞击坑，适合与 MESSENGER 反照率图层叠加"),
            ("Eminescu", "埃米内斯库撞击坑", "crater", "年轻、明亮撞击坑，高反照率使白昼温度偏低"),
            ("Chao Meng Fu", "赵孟頫撞击坑", "crater", "近南极永久阴影候选区，需用 PSR/地形修正模型"),
            ("Prokofiev", "普罗科菲耶夫撞击坑", "crater", "北极附近，极区低温与低太阳高度角案例"),
        ],
    },
    "venus": {
        "dataset": "VENUS", "feature_names": [
            ("Maxwell Montes", "麦克斯韦山脉", "mountain_range", "金星最高点（约 11 km），表面温度约 380–390°C，比平原低约 80–90 K"),
            ("Maat Mons", "玛阿特山", "volcano", "大型盾状火山，潜在火山/地热活动区，展示表面温度不确定性"),
            ("Ishtar Terra", "伊师塔高地", "highland", "北部高海拔大陆，海拔订正显著"),
            ("Aphrodite Terra", "阿佛洛狄忒高地", "highland", "赤道附近大高地，与低地形成高度-温度对照"),
            ("Atalanta Planitia", "阿塔兰忒平原", "lowland", "低地平原，接近金星全球平均表面条件"),
            ("Lakshmi Planum", "拉克什米高原", "plateau", "伊师塔高地内高原，介于平原与麦克斯韦山脉之间"),
            ("Diana Chasma", "狄安娜峡谷", "chasma", "深裂谷/峡谷带，展示气压与高度剖面切换"),
            ("Beta Regio", "贝塔区", "region", "火山高地构造，适合讲解金星表面热反演约束"),
        ],
    },
    "moon": {
        "dataset": "MOON", "feature_names": [
            ("Tycho", "第谷撞击坑", "crater", "年轻撞击坑，岩石丰度高，夜间温度高于月海"),
            ("Copernicus", "哥白尼撞击坑", "crater", "月面典型复杂撞击坑，Diviner 热惯性与反照率案例"),
            ("Shackleton", "沙克尔顿撞击坑", "crater", "南极永久阴影区边缘，Artemis 候选着陆区附近"),
            ("Cabeus", "卡比厄斯撞击坑", "crater", "南极永久阴影冷阱（LCROSS 撞击点），温度远低于赤道夜间"),
            ("Peary", "皮里撞击坑", "crater", "北极附近，存在近永久光照山脊与阴影坑对比"),
            ("Haworth", "霍沃思撞击坑", "crater", "南极阴影区，水冰稳定区研究点"),
            ("Mare Tranquillitatis", "静海", "mare", "阿波罗 11 号着陆区域，月海玄武岩热惯性与夜间温度案例"),
            ("Oceanus Procellarum", "风暴洋", "mare", "广阔月海，展示低反照率/较高热惯性"),
            ("Mons Mouton", "穆顿山", "mountain", "月球南极附近高地，近永久光照区候选（Artemis III 关注区）"),
            ("Statio Tranquillitatis", "静海基地", "landing_site", "IAU 命名的阿波罗 11 号着陆点（静海），可作为地标与历史点位"),
        ],
    },
    "mars": {
        "dataset": "MARS", "feature_names": [
            ("Olympus Mons", "奥林匹斯山", "volcano", "太阳系最大火山，海拔约 21 km，气压订正与高海拔低温案例；无实测站"),
            ("Gale", "盖尔撞击坑", "crater", "Curiosity/REMS 实测站；NASA MSL 天气 API 提供逐 sol 观测"),
            ("Jezero", "耶泽罗撞击坑", "crater", "Perseverance/MEDA 实测站；PDS 校准数据 + 论文给出日均 209–232 K"),
            ("Elysium Planitia", "埃律西昂平原", "plain", "InSight 着陆区；任务 2022 年结束，历史数据归档，当前仅模型气候场"),
            ("Valles Marineris", "水手号峡谷", "canyon", "深峡谷系统，海拔/坡向/局地环流使温度偏离纬向平均"),
            ("Hellas Planitia", "希腊平原", "impact_basin", "大型深盆地，较高气压与更厚大气柱，温度/气压对照点"),
            ("Utopia Planitia", "乌托邦平原", "plain", "Viking 2 着陆区，高纬度平原，季节与 CO2 霜冻案例"),
            ("Chryse Planitia", "克律塞平原", "plain", "Viking 1 着陆区（NASA 4.0–8.7 mbar 气压变化来源地）"),
            ("Syrtis Major Planum", "大瑟提斯高原", "volcano_plain", "低反照率火山平原，白昼升温快，沙尘/反照率案例"),
            ("Arsia Mons", "阿尔西亚山", "volcano", "巨型火山，高海拔极低温，需 DEM 订正"),
            ("Planum Boreum", "北极高原", "polar_plateau", "北极冠，季节性 CO2/H2O 冰与极夜/极昼案例"),
        ],
    },
    "pluto": {
        "dataset": "PLUTO", "feature_names": [
            ("Tombaugh Regio", "汤博区", "region", "明亮心形区域，N2 冰反照率极高"),
            ("Sputnik Planitia", "斯普特尼克平原", "plain", "N2 冰平原，对流冰单元与高反照率，冷却/升华复杂"),
            ("Belton Regio", "贝尔顿区", "region", "赤道暗色区（IAU 当前名录名称；旧称 Cthulhu Macula），低反照率增温案例"),
            ("Lowell Regio", "洛厄尔区", "region", "北极高地区域，极端季节与极夜案例"),
            ("Tenzing Montes", "丹增山脉", "mountain_range", "水冰山脉，高海拔/低太阳高度角"),
            ("Hillary Montes", "希拉里山脉", "mountain_range", "水冰山脉，反照率与地形效应"),
        ],
    },
}
# Fix names in PLACE_SPECS: use IAU current clean_name exactly.
for tgt in ("mercury", "venus", "moon", "mars", "pluto"):
    pass

# Manual alias where published clean_name differs from common spelling.
NAME_ALIASES = {"Chao Meng Fu": "Chao Meng Fu"}

REFERENCE_BANDS = {
    "jupiter": [
        ("Equatorial Zone", "赤道带", 0.0, "纬向平均参考；纬向风与云带活动强"),
        ("Great Red Spot band", "大红斑纬度带（约 22°S）", -22.0, "大气特征而非固体地点；经度相对 System III 漂移，无法给固定点位温度"),
        ("North Polar Region", "北极区（约 75°N+）", 75.0, "高纬度极区参考；强极区涡旋"),
        ("South Polar Region", "南极区（约 75°S−）", -75.0, "高纬度极区参考；与北极对比"),
    ],
    "saturn": [
        ("Equatorial Zone", "赤道带", 0.0, "纬向平均参考；赤道急流风速可达约 400 m/s"),
        ("North Polar Hexagon", "北极六边形纬度带（约 78°N）", 78.0, "北极六边形特征纬度带；经度无固定意义"),
        ("North Mid-latitude", "北中纬带（约 45°N）", 45.0, "季节热响应显著，1 mbar 夏极可比冬极暖约 40 K"),
        ("South Polar Region", "南极区（约 75°S−）", -75.0, "南极涡旋/季节对比"),
    ],
    "uranus": [
        ("Equator", "赤道带", 0.0, "纬向平均参考；自转轴倾角 97.77°"),
        ("North Polar Region", "北极区（约 80°N）", 80.0, "极端极昼/极夜季节；热结构随季节变化"),
        ("South Polar Region", "南极区（约 80°S）", -80.0, "与北极对照"),
        ("Mid-latitude", "中纬带（约 45°N）", 45.0, "展示经向温度结构（中纬通常较冷）"),
    ],
    "neptune": [
        ("Equator", "赤道带", 0.0, "纬向平均参考；风速可达约 580 m/s"),
        ("North Mid-latitude", "北中纬带（约 45°N）", 45.0, "ALMA 观测显示 300–600 mbar 中纬/极区热结构差异"),
        ("South Polar Region", "南极区（约 80°S）", -80.0, "ALMA 发现南极 300–600 mbar 冷层（约 45 K 异常），需季节/高度项"),
        ("South Mid-latitude", "南中纬带（约 45°S）", -45.0, "与赤道/南极对比"),
    ],
}

METHOD_BY_BODY = {
    "mercury": "1D 月壤热传导模型 + MESSENGER 反照率/热惯量/地形与极区 PSR 修正；无实时实测，显示‘模型估算’",
    "venus": "表面等温基准 737 K + 高度直减率 7.6–8 K/km；云层/云顶按 VIRA 类似高度剖面；无地面实时预报",
    "moon": "Diviner GCP 0.5°×0.5°×0.25 当地太阳时查找表；极区 PSR 用高分辨率温度图/模型覆盖；显示‘Diviner 气候态’",
    "mars": "MCD v6.2（回退 v6.1）2 m 气温/地表温度/气压/风/尘光学厚度 + Mars24 时间；Gale 用 REMS 实测、Jezero 用 MEDA 校准数据、Elysium 用 InSight 归档；其余点显示气候模型/融合值",
    "jupiter": "1 bar / 0.1 bar 参考层 + 纬向平均与季节/纬度修正；大红斑等大气特征不提供固定点精确温度",
    "saturn": "1 bar / 0.1 bar 参考层 + 纬向/季节热结构修正；北极六边形为纬度带，不是固定经度点位",
    "uranus": "1 bar / 0.1 bar 参考层 + 极端倾角季节项；无 IAU 命名表面点位，仅参考纬度带",
    "neptune": "1 bar / 0.1 bar 参考层 + 纬向/季节/高度项；大暗斑为历史瞬态特征，不设为固定点",
    "pluto": "表面 N2 冰反照率 + 稀薄大气能量平衡/季节模型；v1.1 扩展，非 v1.0 必须",
}


def load_iau(target: str) -> list[dict]:
    zpath = RAW / "iau_nomenclature" / f"{target}_nomenclature_center_pts.zip"
    with zipfile.ZipFile(zpath) as zf:
        def rd(ext: str) -> bytes:
            return zf.read(next(n for n in zf.namelist() if n.endswith(ext)))
        reader = __import__("shapefile").Reader(
            shp=io.BytesIO(rd(".shp")), shx=io.BytesIO(rd(".shx")), dbf=io.BytesIO(rd(".dbf")), encoding="utf-8"
        )
        return [r.as_dict() for r in reader.records()]


def build_places() -> dict:
    places, by_body = [], {}
    pid = 0
    for body, spec in PLACE_SPECS.items():
        recs = load_iau(spec["dataset"])
        # Dedupe by link/id because source shapefiles can contain repeated representations.
        seen = set()
        for raw_name, zh, ptype, note in spec["feature_names"]:
            q = raw_name.lower()
            hit = next((r for r in recs if (r["clean_name"] or "").lower() == q), None)
            if hit is None:
                raise KeyError(f"IAU feature not found: {spec['dataset']} / {raw_name}")
            link = hit["link"]
            if link in seen:
                continue
            seen.add(link)
            pid += 1
            places.append({
                "id": f"{body}_{pid:03d}",
                "body_id": body,
                "name_en": hit["clean_name"],
                "name_zh": zh,
                "category": "iau_named_feature",
                "feature_type": hit["type"],
                "center_lat_deg": round(float(hit["center_lat"]), 5),
                "center_lon_deg_east": round(float(hit["center_lon"]) % 360.0, 5),
                "diameter_km": round(float(hit["diameter"]), 3),
                "coordinate_system": "Planetocentric, +East, 0–360°（IAU Gazetteer 当前发布值）",
                "iau_link": link.replace("http://", "https://"),
                "coordinates_source": "IAU/USGS Gazetteer of Planetary Nomenclature (local CSV/Shapefile snapshot, downloaded 2026-12-21)",
                "temperature_method": METHOD_BY_BODY[body],
                "temperature_evidence": {
                    "mercury": "model_only",
                    "venus": "surface_reference_plus_altitude_model",
                    "moon": "diviner_gcp_climatology",
                    "mars": {"Gale": "rems_live_api", "Jezero": "meda_pds_calibrated", "Elysium Planitia": "insight_archived_plus_mcd"}.get(hit["clean_name"], "mcd_climatology"),
                    "pluto": "energy_balance_model_optional",
                }[body],
                "display_note": note,
            })
        by_body[body] = len(seen)
    for body, bands in REFERENCE_BANDS.items():
        for name_en, name_zh, lat, note in bands:
            pid += 1
            places.append({
                "id": f"{body}_{pid:03d}",
                "body_id": body,
                "name_en": name_en,
                "name_zh": name_zh,
                "category": "reference_latitude_band",
                "feature_type": "atmospheric_reference_band (not an IAU solid-surface feature)",
                "center_lat_deg": lat,
                "center_lon_deg_east": None,
                "diameter_km": None,
                "coordinate_system": "Planetographic latitude; longitude not fixed (System III / cloud-relative drift)",
                "iau_link": None,
                "coordinates_source": "Derived reference band for zonal-mean model; not an official IAU toponym",
                "temperature_method": METHOD_BY_BODY[body],
                "temperature_evidence": "zonal_reference_model",
                "display_note": note,
            })
        by_body[body] = len(bands)
    return {
        "schema_version": "1.0",
        "generated_at": TODAY,
        "purpose": "Curated places for the app: exact IAU named features for rocky bodies + derived atmospheric reference bands for gas giants.",
        "counts_by_body": by_body,
        "total": len(places),
        "places": places,
    }


def build_bodies() -> dict:
    bodies = []
    for b in BODIES:
        nb = json.loads(json.dumps(b, ensure_ascii=False))
        nb["semimajor_axis_au"] = round(nb["semimajor_axis_mkm"] / (AU_KM / 1e6), 6)
        nb["solar_day_earth_days"] = round(nb["solar_day_hours"] / 24.0, 4)
        bodies.append(nb)
    return {
        "schema_version": "1.0",
        "generated_at": TODAY,
        "notes": [
            "温度/压力基准值转录自 NASA NSSDC Planetary Fact Sheets；细节以各 source URL 与 raw 快照为准。",
            "地球的 mean 值仅作气候基线；应用中的地球天气来自 Open-Meteo/CAMS 实时数据。",
            "气态巨行星没有固体表面：温度是给定参考气压层（默认 1 bar）的纬向平均参考值，不是地面气温。",
            "所有非地球‘当前温度’默认是模型估算/气候态，必须与实测值在 UI 上明确区分。"
        ],
        "bodies": bodies,
    }


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    ref = build_bodies()
    (OUT / "planets_reference.json").write_text(json.dumps(ref, ensure_ascii=False, indent=2), encoding="utf-8")
    places = build_places()
    (OUT / "selected_places.json").write_text(json.dumps(places, ensure_ascii=False, indent=2), encoding="utf-8")
    print("bodies:", len(ref["bodies"]), "| places:", places["total"], "| counts:", places["counts_by_body"])


if __name__ == "__main__":
    main()