#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""构建 v0.8 随包离线任务参考数据包（不联网，运行时零网络请求）"""
import json
import math
import shutil
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PROC = ROOT / "data" / "processed"
OUT = PROC / "offline_bundle_v08"
OUT.mkdir(parents=True, exist_ok=True)


def read_json(path):
    return json.loads(Path(path).read_text(encoding="utf-8"))


def write_json(path, obj):
    Path(path).write_text(json.dumps(obj, ensure_ascii=False, indent=2), encoding="utf-8")


# 1) 天体任务目录：可着陆写地表温度，无固体表面写探测器参考
bodies = [
    {
        "body_id": "sun",
        "name_zh": "太阳",
        "name_en": "Sun",
        "mission_mode": "probe_only",
        "mission_label_zh": "无固体表面 探测器参考",
        "temperature_mode": "probe_reference_layer",
        "primary_metric_zh": "光球有效温度",
        "reference_value": "5772 K（约 5499°C）",
        "reference_note": "光球参考面为 5772 K；核心约 1500 万 K，不是地表温度。",
        "probe_archive": [
            "帕克太阳探测器 近日点太阳风与日冕观测",
            "太阳轨道器 日面与极区成像",
            "太阳动力学天文台 SDO 极紫外成像与空间天气监测"
        ],
        "hard_sf_note": "无地表可登录。主读数显示光球参考层温度与空间天气辐射状态。",
    },
    {
        "body_id": "mercury",
        "name_zh": "水星",
        "name_en": "Mercury",
        "mission_mode": "surface_uncrewed",
        "mission_label_zh": "可着陆 无人任务",
        "temperature_mode": "surface_temperature",
        "primary_metric_zh": "模型地表温度",
        "reference_value": "热极约 705 K（约 432°C），夜侧可低至约 100 K 量级",
        "reference_note": "有固体表面但几乎无大气，昼夜温差极大；当前按无人着陆器任务显示。",
        "probe_archive": [
            "MESSENGER 轨道器 2011 2015 测绘地表与磁层",
            "贝皮科伦坡号 BepiColombo 水星探测任务"
        ],
        "hard_sf_note": "地表任务。头盔与设备需同时应对热极暴晒和夜侧深冷。",
    },
    {
        "body_id": "venus",
        "name_zh": "金星",
        "name_en": "Venus",
        "mission_mode": "surface_uncrewed",
        "mission_label_zh": "可着陆 装甲探测器",
        "temperature_mode": "surface_temperature",
        "primary_metric_zh": "地表温度",
        "reference_value": "约 737 K（约 464°C），约 92 bar",
        "reference_note": "地表恒温，无昼夜变化；普通电子设备会被高温高压摧毁，仅装甲登陆器可短暂存活。",
        "probe_archive": [
            "金星 7 号 1970 首次行星表面软着陆",
            "金星 9 号 1975 首次传回地表图像",
            "金星 13 号 1982 地表采样"
        ],
        "hard_sf_note": "可着陆但属于装甲登陆器级别。主读数显示地表温度，不显示普通天气。",
    },
    {
        "body_id": "earth",
        "name_zh": "地球",
        "name_en": "Earth",
        "mission_mode": "crewed_surface",
        "mission_label_zh": "载人地表任务",
        "temperature_mode": "surface_temperature",
        "primary_metric_zh": "地表 2m 气温",
        "reference_value": "随包 72 点冻结快照，见 earth_snapshot_pack_v08.json",
        "reference_note": "离线不请求 Open-Meteo；读数来自随包冻结快照，明确标注非实时。",
        "probe_archive": [
            "地面气象站 探空仪 气象卫星"
        ],
        "hard_sf_note": "地表任务。主读数显示地表 2m 气温，可看出舱窗口与防护建议。",
    },
    {
        "body_id": "moon",
        "name_zh": "月球",
        "name_en": "Moon",
        "mission_mode": "crewed_surface",
        "mission_label_zh": "载人地表任务",
        "temperature_mode": "surface_temperature",
        "primary_metric_zh": "月面地表温度",
        "reference_value": "赤道模型日均约 220 K，最高约 385 K，最低约 96 K",
        "reference_note": "无大气，月面昼夜交替约 29.5 地球日，辐射暴露高。",
        "probe_archive": [
            "阿波罗 11 号 1969 首次载人登月",
            "嫦娥三号 嫦娥四号 嫦娥五号 嫦娥六号 着陆与采样"
        ],
        "hard_sf_note": "月面任务。主读数显示月面地表温度，需关注昼夜切换和辐射。",
    },
    {
        "body_id": "mars",
        "name_zh": "火星",
        "name_en": "Mars",
        "mission_mode": "crewed_surface",
        "mission_label_zh": "载人地表任务",
        "temperature_mode": "surface_temperature",
        "primary_metric_zh": "火星 2m 气温与地表温度",
        "reference_value": "耶泽罗基准日均约 223 K，最高约 258 K，最低约 198 K",
        "reference_note": "模型为 1D 地表能量平衡加土壤导热；沙尘暴情景下日均约 201 K，昼夜温差被压缩。",
        "probe_archive": [
            "海盗 1 号 2 号 着陆器",
            "好奇号 毅力号 火星车",
            "祝融号 火星车",
            "洞察号 着陆器 2018 2022"
        ],
        "hard_sf_note": "火星地表任务。主读数显示地表温度，沙尘暴预报替代降水预报。",
    },
    {
        "body_id": "jupiter",
        "name_zh": "木星",
        "name_en": "Jupiter",
        "mission_mode": "probe_only",
        "mission_label_zh": "无固体表面 探测器参考",
        "temperature_mode": "probe_reference_layer",
        "primary_metric_zh": "1 bar 参考层温度",
        "reference_value": "约 165 K（约 -108°C）",
        "reference_note": "气态巨行星没有固体表面，主读数固定为 1 bar 参考层温度，不伪造地表天气。",
        "probe_archive": [
            "伽利略号 下降探测器 1995 进入木星大气",
            "朱诺号 轨道器 重力场 磁场 极区观测"
        ],
        "hard_sf_note": "不可着陆。显示 1 bar 参考层温度和探测器档案，任务建议面向轨道器与大气探测器。",
    },
    {
        "body_id": "saturn",
        "name_zh": "土星",
        "name_en": "Saturn",
        "mission_mode": "probe_only",
        "mission_label_zh": "无固体表面 探测器参考",
        "temperature_mode": "probe_reference_layer",
        "primary_metric_zh": "1 bar 参考层温度",
        "reference_value": "约 134 K（约 -139°C）",
        "reference_note": "土星本体没有固体表面；土卫六泰坦是独立固体天体，不在土星页伪造地表。",
        "probe_archive": [
            "卡西尼号 土星轨道器 2004 2017",
            "惠更斯号 2005 着陆土卫六"
        ],
        "hard_sf_note": "不可着陆。主读数为 1 bar 参考层温度，任务建议面向轨道器与土卫六探测。",
    },
    {
        "body_id": "uranus",
        "name_zh": "天王星",
        "name_en": "Uranus",
        "mission_mode": "probe_only",
        "mission_label_zh": "无固体表面 探测器参考",
        "temperature_mode": "probe_reference_layer",
        "primary_metric_zh": "1 bar 参考层温度",
        "reference_value": "约 76 K（约 -197°C）",
        "reference_note": "仅有旅行者 2 号飞掠数据；1 bar 参考层温度为模型外推。",
        "probe_archive": [
            "旅行者 2 号 1986 飞掠天王星"
        ],
        "hard_sf_note": "不可着陆。主读数为 1 bar 参考层温度，任务档案显示旅行者 2 号飞掠。",
    },
    {
        "body_id": "neptune",
        "name_zh": "海王星",
        "name_en": "Neptune",
        "mission_mode": "probe_only",
        "mission_label_zh": "无固体表面 探测器参考",
        "temperature_mode": "probe_reference_layer",
        "primary_metric_zh": "1 bar 参考层温度",
        "reference_value": "约 72 K（约 -201°C）",
        "reference_note": "仅有旅行者 2 号飞掠数据；1 bar 参考层温度为模型外推，风速极高。",
        "probe_archive": [
            "旅行者 2 号 1989 飞掠海王星"
        ],
        "hard_sf_note": "不可着陆。主读数为 1 bar 参考层温度，任务档案显示旅行者 2 号飞掠。",
    },
    {
        "body_id": "pluto",
        "name_zh": "冥王星",
        "name_en": "Pluto",
        "mission_mode": "surface_uncrewed",
        "mission_label_zh": "可着陆 无人深空任务",
        "temperature_mode": "surface_temperature",
        "primary_metric_zh": "表面温度",
        "reference_value": "约 40 K（约 -233°C）量级，不确定性高",
        "reference_note": "固体冰面，距离极远通信延迟大；可选扩展天体，不占主包。",
        "probe_archive": [
            "新视野号 2015 飞掠冥王星"
        ],
        "hard_sf_note": "可着陆但属于无人深空任务。主读数显示表面温度，不显示载人出舱建议。",
    },
]

# 2) 系外行星随包种子库：仅候选，需用户自行添加
seed = read_json(PROC / "exoplanet_seed_catalog_v07.json")
planets_out = []
for p in seed["planets"]:
    rs = p.get("st_rad")
    teff = p.get("st_teff")
    a = p.get("pl_orbsmax")
    by_a = {}
    if rs and teff and a:
        for A in (0.0, 0.3, 0.5):
            by_a[f"A_{A:.1f}"] = round(teff * math.sqrt(rs * 0.00465047 / (2 * a)) * (1 - A) ** 0.25, 1)
    caveat = ""
    if p["pl_name"] == "Kepler-22 b":
        caveat = "22°C 不是观测值；262 K 是发现论文的平衡温度假设，只有再加类地温室约 33 K 才接近 295 K。"
    elif p["pl_name"].lower().startswith("proxima"):
        caveat = "22°C 属类地温室情景假设，不是观测；红矮星耀斑环境需另评估。"
    elif p["pl_name"] in ("HD 189733 b", "HD 209458 b", "WASP-12 b", "51 Peg b"):
        caveat = "热木星，平衡温度高，非类地表面；仅作情景对比。"
    planets_out.append({
        "name": p["pl_name"],
        "host_star": p.get("hostname"),
        "pl_rade": p.get("pl_rade"),
        "pl_bmasse": p.get("pl_bmasse"),
        "pl_orbper_d": p.get("pl_orbper"),
        "pl_orbsmax_au": p.get("pl_orbsmax"),
        "st_teff_K": teff,
        "st_rad_rsun": rs,
        "pl_eqt_archive_K": p.get("pl_eqt"),
        "teq_K_by_albedo": by_a,
        "discovery_method": p.get("discoverymethod"),
        "discovery_year": p.get("disc_year"),
        "distance_pc": p.get("sy_dist"),
        "caveat": caveat,
    })

exo_out = {
    "schema_version": "1.0",
    "pack_id": "exoplanet_seed_offline_v08",
    "source": "随包冻结候选库 12 颗，原始参数来自 NASA Exoplanet Archive pscomppars 构建期快照",
    "offline_notice": "运行时零网络请求；系外行星不默认加入主列表，需用户手动从候选库添加或手动输入参数。",
    "formula_teq": "Teq = Teff * sqrt(Rs * 0.00465047 / (2 * a)) * (1 - A)^0.25",
    "default_albedo": 0.3,
    "albedo_range": [0.0, 0.5],
    "greenhouse_option_C": 0.0,
    "note": "平衡温度不是表面温度；大气反照率、温室效应和热再分配未知会让真实表面温度偏差数十 K 以上。",
    "planets": planets_out,
}

# 3) 地球 72 点随包快照
earth = read_json(PROC / "earth_reference_live_sample_v07.json")
earth_points = []
for pid, entry in earth["points"].items():
    forecast = entry["forecast"]
    snap = {
        "timezone": forecast.get("timezone"),
        "elevation": forecast.get("elevation"),
        "current": forecast.get("current"),
        "daily": forecast.get("daily"),
        "air_quality": entry.get("air_quality"),
    }
    earth_points.append({"id": pid, "point": entry["point"], "snapshot": snap})

earth_out = {
    "schema_version": "1.0",
    "pack_id": "earth_snapshot_offline_v08",
    "snapshot_time_utc": earth["generated_at_utc"],
    "snapshot_date_local_note": "随包样例冻结于 2026-12-21，跨时区按各点本地时区展示，非实时预报。",
    "source": "Open-Meteo forecast + CAMS air quality 构建期快照，已随包冻结",
    "attribution": earth["attribution"],
    "license_note": "随包快照仅用于非商业演示与任务参考样例；正式商业发布前需复核数据许可或替换自采数据。",
    "offline_notice": "不联网 不自动更新 非实时预报",
    "point_count": len(earth_points),
    "hourly_curve_available": False,
    "hourly_note": "随包快照仅含当前观测与 3 日高低温 降水概率 UV 空气质量，不含逐小时序列；卡片 2 显示‘随包无逐小时序列’。",
    "points": earth_points,
}

# 4) 随包复制的参考文件
copy_map = {
    PROC / "earth_reference_points_v07.json": OUT / "earth_reference_points_v08.json",
    PROC / "solar_reference_points.json": OUT / "solar_reference_points_v08.json",
    PROC / "all_bodies_points_v06.json": OUT / "solar_system_points_v08.json",
    PROC / "meda_hourly_curves.json": OUT / "mars_meda_hourly_reference_v08.json",
    PROC / "mars_model_params.json": OUT / "mars_model_params_v08.json",
    PROC / "climate_backtest_report.json": OUT / "climate_backtest_report_v08.json",
}
for src, dst in copy_map.items():
    shutil.copy2(src, dst)

terrain_src = PROC / "terrain_lut"
terrain_dst = OUT / "terrain_lut"
if terrain_dst.exists():
    shutil.rmtree(terrain_dst)
terrain_dst.mkdir()
for f in terrain_src.iterdir():
    if f.is_file():
        shutil.copy2(f, terrain_dst / f.name)

write_json(OUT / "bodies_mission_catalog_v08.json", {
    "schema_version": "1.0",
    "pack_id": "bodies_mission_catalog_v08",
    "offline_notice": "随包任务参考 不联网 非实时",
    "mission_mode_legend": {
        "crewed_surface": "有固体表面，按载人地表任务展示，主读数为地表温度",
        "surface_uncrewed": "有固体表面，按无人或装甲着陆器任务展示，主读数为地表温度",
        "probe_only": "无固体表面，主读数为光球或 1 bar 参考层温度，展示探测器档案",
        "scenario_only": "系外行星，仅情景平衡温度，需用户自行添加"
    },
    "bodies": bodies,
    "exoplanet_rule": {
        "mission_mode": "scenario_only",
        "mission_label_zh": "系外行星 情景卡",
        "temperature_mode": "scenario_equilibrium",
        "primary_metric_zh": "平衡温度 Teq",
        "note": "不默认进入主列表，用户从 12 颗随包候选添加或手动输入；不生成日常出舱建议。"
    }
})
write_json(OUT / "earth_snapshot_pack_v08.json", earth_out)
write_json(OUT / "exoplanet_seed_offline_v08.json", exo_out)

manifest = {
    "schema_version": "1.0",
    "bundle_id": "skylore_offline_v08_2026-12-21",
    "bundle_name_zh": "星候 随包任务参考包 v0.8",
    "built_at": "2026-12-21",
    "network_required": False,
    "runtime_network_calls": [],
    "android_permissions": {"INTERNET": False, "ACCESS_NETWORK_STATE": False},
    "uniform_cards": [
        "3日/3周期预报",
        "24小时/24周期曲线",
        "日照与周期",
        "大气与气压",
        "天气现象",
        "辐射与紫外线",
        "生活与作业建议"
    ],
    "ui_separator_policy": "只用空格分隔 不使用间隔号",
    "snapshot_notice": "所有动态读数均为随包冻结快照或模型参考，不是实时预报；界面必须标注数据日期。",
    "files": {
        "bodies_mission_catalog_v08.json": {"count": len(bodies) + 1, "note": "11 个太阳系天体加 1 条系外行星规则"},
        "earth_snapshot_pack_v08.json": {"count": len(earth_points), "note": "地球 72 点冻结快照"},
        "exoplanet_seed_offline_v08.json": {"count": len(planets_out), "note": "系外行星随包候选 需用户添加"},
        "earth_reference_points_v08.json": {"count": 72, "note": "地球点位元数据"},
        "solar_reference_points_v08.json": {"note": "太阳参考层与固定点"},
        "solar_system_points_v08.json": {"note": "太阳系固定点位目录"},
        "terrain_lut": {"note": "程序化地貌高度图与锚点"},
        "mars_meda_hourly_reference_v08.json": {"note": "火星 MEDA 校准参考曲线"},
        "mars_model_params_v08.json": {"note": "火星模型参数"},
        "climate_backtest_report_v08.json": {"note": "回测报告"}
    }
}
write_json(OUT / "bundle_manifest.json", manifest)
print("offline bundle built at", OUT)
for f in sorted(OUT.rglob("*")):
    if f.is_file():
        print(f.relative_to(OUT), f.stat().st_size)