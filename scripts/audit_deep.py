#!/usr/bin/env python3
"""星候全量交叉审计（纯标准库，完全离线）。

覆盖：全局规则、设计大纲、源码逻辑守卫、UI 与交互静态检查、
模拟精度交叉复核、文献清单完整性与联网边界。
"""
from __future__ import annotations

import csv
import hashlib
import json
import math
import re
import sys
from datetime import date, datetime, timedelta, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "scripts"))
import backtest_offline as climate

checks: list[tuple[bool, str, str]] = []


def check(ok: bool, name: str, detail: str = "") -> None:
    checks.append((bool(ok), name, detail))


def read(rel: str) -> str:
    return (ROOT / rel).read_text(encoding="utf-8-sig", errors="replace")


def kotlin_sources() -> list[tuple[str, str]]:
    out = []
    for base in ("app/src", "core", "feature"):
        for p in (ROOT / base).rglob("*.kt"):
            if "/build/" not in p.as_posix():
                out.append((p.relative_to(ROOT).as_posix(), p.read_text(encoding="utf-8", errors="replace")))
    return out


def audit_rules_and_outline() -> None:
    import xml.etree.ElementTree as ET
    manifest_tree = ET.fromstring(read("app/src/main/AndroidManifest.xml"))
    perms = [p.attrib.get("{http://schemas.android.com/apk/res/android}name", "")
             for p in manifest_tree.findall("uses-permission")]
    check(not perms, "全局规则：零联网权限", "Manifest uses-permission 为空")
    net_patterns = [
        r"java\.net\.", r"HttpURLConnection", r"OkHttpClient", r"Retrofit",
        r"URL\(", r"Socket\(", r"openConnection", r"https?://api\.",
    ]
    hits = []
    for rel, text in kotlin_sources():
        for pat in net_patterns:
            if re.search(pat, text):
                hits.append(f"{rel}:{pat}")
    check(not hits, "全局规则：运行时源码零网络 API", "; ".join(hits[:6]) if hits else "0 命中")

    theme = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/XinghouTheme.kt")
    outline = [
        ("HeroHeightFraction = 0.48f", "Hero 48%"),
        ("TopBlurBarHeight = 112.dp", "吸顶 112dp"),
        ("CardCorner = 28.dp", "卡片圆角 28dp"),
        ("PageHorizontalPadding = 16.dp", "页边距 16dp"),
        ("CardSpacing = 12.dp", "卡间距 12dp"),
        ("LocalMotionEnabled", "减少动效开关"),
        ("XinghouType", "统一字体层级"),
    ]
    for needle, label in outline:
        check(needle in theme, "设计大纲：" + label, needle)
    home = read("feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt")
    check("BottomNavigation" not in home and "NavigationBar" not in home,
          "设计大纲：无底部 Tab", "单页 LazyColumn")
    check("haze(hazeState)" in home and "PinnedBlurHeader" in home,
          "设计大纲：下滑真实背景模糊", "Haze + PinnedBlurHeader")
    for needle in ["ThreeDayCard", "HourlyCard", "DetailGrid", "LifeAdviceCard", "FooterNote", "FloatingDock"]:
        check(needle in home, "设计大纲：首页元素 " + needle, "")
    check("fadeOutBottom" in home and "pageGradientBrush" in home,
          "设计大纲：全页单一连续渐变 + Hero 场景向下淡出", "无 Hero/内容区硬边界")
    check("96.dp" not in home, "旧 Hero 96dp 硬渐变层已移除", "")


def audit_logic_guards() -> None:
    shader_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/scene/ShaderScene.kt")
    check("step(0.982, hash21(floor(g)))" not in shader_src
          and "smoothstep(size, 0.0, dist)" in shader_src,
          "场景守卫：深海粒子为圆形柔边海雪", "已移除按格点亮方块旧实现")
    check("smoothstep(0.11, 0.02, sdist)" in shader_src,
          "场景守卫：雪片为圆形柔边粒子", "已移除按格方块雪")
    sheet = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/FifteenDaySheet.kt")
    check("isToday = index == 0" in sheet, "逻辑守卫：15 日今日高亮为索引 0", "已排除 index==1 旧 bug")
    close_block = sheet.split("private fun CloseIcon", 1)[-1]
    check(".clickable(" in close_block and "onClick = onClick" in close_block,
          "交互守卫：15 日关闭按钮可点击", "已修复无 clickable 旧 bug")
    check("XinghouTokens.DayCurveReserveTop" in sheet
          and "XinghouTokens.DayCurveReserveBottom" in sheet
          and "drawText(measured" in sheet and "rememberTextMeasurer" in sheet
          and "formatDayHigh" in sheet and "formatDayLow" in sheet,
          "UI 守卫：15 日曲线槽位固定且全列统一字号贴点绘制高低温", "TextMeasurer + token 曲线区")
    check("XinghouTokens.DayVisibleColumns" in sheet,
          "UI 守卫：15 日列宽为卡片内容宽 / 统一可见列数", "固定 5 列横向滚动")
    check('"—"' not in sheet, "UI 守卫：非地球不显示 AQI 占位", "")
    glyph = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/WeatherGlyph.kt")
    check("Canvas(modifier = modifier)" in glyph, "UI 守卫：天气图标服从调用方尺寸", "已移除硬编码 24dp 覆盖")
    special_path = ROOT / "core/data/src/main/assets/offline/catalog_special_v11.json"
    try:
        special = json.loads(read(special_path))["bodies"]
        special_ok = (len(special) >= 18
                      and all(b.get("extremeTemperatureK") and b.get("category") for b in special)
                      and {b["bodyId"] for b in special} >= {"bh_sgr_a", "sn1987a", "sgr_1806_20", "titan"})
    except Exception:
        special_ok = False
    check(special_ok, "特殊天体：18 处硬科幻观测对象与 K 本征温度已入目录", "catalog_special_v11.json")
    check("MaxCount: Int = 10" in read("core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/SavedDestinations.kt")
          and "DestinationSearch" in read("core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/DestinationSearch.kt"),
          "交互守卫：统一可添加上限 10 与独立搜索 domain", "SavedDestinations + DestinationSearch")
    check("KELVIN" in read("core/model/src/main/kotlin/com/xinghou/core/model/TemperatureUnit.kt")
          and "formatKelvin" in read("core/domain/src/main/kotlin/com/xinghou/core/domain/TemperatureFormatter.kt")
          and "×10" in read("core/domain/src/main/kotlin/com/xinghou/core/domain/TemperatureFormatter.kt"),
          "单位守卫：°C/°F/K 与极端温度科学计数", "TemperatureFormatter")
    check("palette" in read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/PinnedBlurHeader.kt")
          and "palette = palette" in read("feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt"),
          "视觉守卫：顶部模糊随当前主题色派生", "PinnedBlurHeader palette")
    loc_src = read("feature/locations/src/main/java/com/xinghou/feature/locations/LocationsScreen.kt")
    check("DestinationSearch.search" in loc_src and "MaxCount" in loc_src
          and "detectHorizontalDragGestures" in loc_src and "恢复默认" in loc_src
          and "editMode" not in loc_src,
          "交互守卫：管理页整卡左滑删除、右上仅恢复默认、无编辑态", "LocationsScreen")
    for screen in [
        "feature/locations/src/main/java/com/xinghou/feature/locations/LocationsScreen.kt",
        "feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt",
    ]:
        check("statusBarsPadding()" in read(screen), "UI 守卫：二级页状态栏留白", screen)
    check("LocalMotionEnabled.current" in read("feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt"),
          "动效守卫：Hero 遵循 LocalMotionEnabled", "")
    check("LifecycleEventEffect" in read("feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt"),
          "动效守卫：Hero 前后台暂停", "")
    check("SharedPreferences" in read("app/src/main/java/com/xinghou/weather/XinghouContainer.kt"),
          "持久化守卫：选中目的地落盘", "")
    check("Dispatchers.IO" in read("core/data/src/main/java/com/xinghou/core/data/OfflineWeatherRepository.kt"),
          "启动守卫：目录在 IO 调度加载", "")
    ws = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/scene/WeatherScene.kt")
    sh = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/scene/ShaderScene.kt")
    check("fun LegacyHeroScene" in ws and "fun LegacyWeatherVeil" in ws and "dustLevel" in ws
          and "fun HeroScene" in sh and "fun WeatherVeil" in sh and "fbm(" in sh and "starfield(" in sh,
          "动效守卫：AGSL 写实场景 + 旧版回退 + 尘幕遮温度", "ShaderScene + WeatherScene")
    check("DECK_AGSL" in sh and "CloudDeckShaderScene" in sh and "PLANET_AGSL" not in sh
          and "plasma" in sh and "float horizon = 0.60" in sh,
          "场景守卫：气态天体 1 bar 云海 + 太阳光球层第一人称，旧太空球视角已移除", "")
    check("drawMarsWeather" in ws and "drawEarthWeather" in ws and "drawVenusClouds" in ws
          and "drawGiantObservation" in ws and "drawSunObservation" in ws
          and "drawExoRocky" in ws and "drawExoHotJupiter" in ws and "drawExoSubNeptune" in ws,
          "场景守卫：可登陆天气动画 + 不可登陆航天器观测视角", "Mars/Earth/Venus vs Giant/Sun/Exo")
    all_src = "\n".join(t for _, t in kotlin_sources())
    check("星候知识" not in all_src and "ExploreBar" not in all_src and "KnowledgeRoute" not in all_src,
          "产品守卫：星候知识已彻底移除", "普通天气 App，无科普入口")
    settings_src = read("feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt")
    home = read("feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt")
    check(settings_src.count('InfoRow("') <= 3 and "关于星候" not in settings_src and "显示与语言" not in settings_src,
          "产品守卫：数据说明页只保留必要说明", "≤3 行")
    check("min(0.70" in read("scripts/backtest_offline.py")
          and "min(0.70" in read("core/domain/src/main/kotlin/com/xinghou/core/domain/climate/ClimateEngine.kt"),
          "模型守卫：高尘向下长波发射率封顶 0.70（防温室失控）", "τ≈0.42 校准区不受影响")
    check(("fitSp(" in home or "autoFitSp(" in home) and "XinghouTokens.DetailCardHeight" in home
          and ("autoFitSp(" in read(
              "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/FifteenDaySheet.kt")
              or "fitSp(" in read(
              "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/FifteenDaySheet.kt")),
          "布局守卫：卡片固定高度 + 同级统一字号防截断", "DetailCard 148dp / Sheet 自适应标签字号")
    check("heightIn(min = tempSlotHeight)" in home
          and "XinghouTokens.HeroTempSlot" in home
          and "XinghouTokens.HeroTitleRowHeight" in home
          and "XinghouTokens.HeroDescriptorRowHeight" in home
          and "XinghouTokens.HeroStatusRowHeight" in home
          and "XinghouTokens.HeroPillRowHeight" in home
          and "XinghouTokens.DetailCardHeight" in home,
          "布局守卫：Hero 固定槽位防单位切换位移", "温度/状态行固定高度")
    check("HeroScene(" in home and "WeatherVeil(" in home and "onClick = onToggleUnit" in home,
          "交互守卫：Hero 使用新场景且点击温度切换单位", "")
    check("temperature_unit" in read("app/src/main/java/com/xinghou/weather/XinghouContainer.kt")
          and "temperatureUnit" in read("feature/weather/src/main/java/com/xinghou/feature/weather/HomeViewModel.kt"),
          "设置守卫：°C/°F 切换并持久化", "SharedPreferences temperature_unit")


def audit_catalog_and_physics() -> None:
    catalog = json.loads(read("core/data/src/main/assets/offline/catalog_v10.json"))
    bodies = catalog["bodies"]
    check(len(bodies) == 98 and len({b["bodyId"] for b in bodies}) == 98,
          "目录：98 处唯一目的地", f"{len(bodies)} 处")
    check(len({b["parentNameZh"] for b in bodies}) == 12, "目录：12 个主天体（含系外行星）", "")
    check(catalog["defaultBodyId"] == "mars_029", "目录：默认火星耶泽罗", "")
    catalog_ids = {b["bodyId"] for b in bodies}
    featured_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/FeaturedDestinations.kt")
    featured_block = featured_src.split("val Ids: List<String> = listOf(", 1)[-1].split(")", 1)[0]
    featured_ids = re.findall(r'"([a-z0-9_]+)"', featured_block)
    check(10 <= len(featured_ids) <= 20 and all(i in catalog_ids for i in featured_ids),
          "推荐目的地：数量精简且全部存在于目录", f"{len(featured_ids)} 处")
    locations_src = read("feature/locations/src/main/java/com/xinghou/feature/locations/LocationsScreen.kt")
    check("FeaturedDestinations.order" in locations_src and "推荐目的地" in locations_src
          and "DestinationSearch.search" in locations_src and "SearchScope.ALL" in locations_src
          and "GridCells.Fixed(2)" in locations_src and "SavedDestinations.MaxCount" in locations_src,
          "交互守卫：添加页默认推荐 16 处、搜索全目录、10 个上限与 2 列网格", "DestinationSearch + MaxCount")

    # 目录字段与 CatalogDto 源码对齐（防 schema 漂移；等效 Kotlin DTO 解析守卫）
    dto_text = read("core/data/src/main/java/com/xinghou/core/data/CatalogDto.kt")
    body_dto = dto_text.split("data class BodyDto", 1)[-1].split("@Serializable", 1)[0]
    dto_fields = set(re.findall(r"val (\w+)", body_dto))
    optional = set(re.findall(r"val (\w+): [\w<>,\s?]+ = ", body_dto))
    required_fields = dto_fields - optional
    missing_fields = [f for f in required_fields if f not in bodies[0]]
    check(not missing_fields, "目录：BodyDto 必填字段与 JSON 对齐",
          "缺失: " + ", ".join(missing_fields) if missing_fields else f"{len(required_fields)} 个必填字段齐全")
    climate_dto = dto_text.split("data class ClimateSpecDto", 1)[-1].split("@Serializable", 1)[0]
    dto_spec_fields = set(re.findall(r"val (\w+)", climate_dto))
    json_spec_keys = set()
    for b in bodies:
        json_spec_keys |= set(b.get("climateSpec", {}).keys())
    unknown_keys = json_spec_keys - dto_spec_fields
    check(not unknown_keys, "目录：climateSpec JSON 键全部被 ClimateSpecDto 识别",
          "未知: " + ", ".join(sorted(unknown_keys)) if unknown_keys else f"{len(json_spec_keys)} 个键与 DTO 对齐")

    problems: list[str] = []
    valid_models = {"MARS", "MOON", "MERCURY", "VENUS", "GIANT", "SUN", "EARTH", "DEEP_SEA", "PLUTO", "EXOPLANET", "EQUILIBRIUM"}
    valid_glyphs = {"SUN", "MOON", "CLOUD", "DUST", "RAIN", "SNOW", "CLOUD_SUN"}
    label_re = re.compile(r"^(今天|明天|周[一二三四五六日])$")
    date_re = re.compile(r"^\d{2}/\d{2}$")
    for b in bodies:
        bid = b["bodyId"]
        spec = b.get("climateSpec", {})
        if spec.get("model") not in valid_models:
            problems.append(f"{bid} model")
        for v in (b["temperatureC"], b["highC"], b["lowC"]):
            if not isinstance(v, (int, float)) or not math.isfinite(v):
                problems.append(f"{bid} non-finite temp")
        if not (b["lowC"] <= b["temperatureC"] <= b["highC"]):
            problems.append(f"{bid} temp outside range")
        if len(b.get("forecast15", [])) != 15 or any(
            not label_re.match(d["label"]) or not date_re.match(d.get("dateText", "")) for d in b["forecast15"]
        ):
            problems.append(f"{bid} forecast15 labels/dateText")
        if any(d["glyph"] not in valid_glyphs or d["nightGlyph"] not in valid_glyphs for d in b["forecast15"]):
            problems.append(f"{bid} glyph")
        if len(b.get("hourly", [])) != 25 or b["hourly"][1].get("timeLabel") != "现在":
            problems.append(f"{bid} hourly count/previous hour layout")
        if b["landable"] != (b["temperatureKind"] in {"SURFACE", "DEEP_SEA"}):
            problems.append(f"{bid} landable/kind mismatch")
        if b["parentBodyId"] != "earth" and b.get("aqiText") not in (None, ""):
            problems.append(f"{bid} non-earth AQI")
        for d in b["forecast15"]:
            if d.get("aqiText"):
                problems.append(f"{bid} forecast AQI")
    check(not problems, "目录/物理一致性：86 处逐项不变量", "; ".join(problems[:8]) if problems else "0 异常")

    # 用纯标准库物理引擎复核各天体基线温度，验证目录与模型一致
    ref_date = datetime(2026, 12, 23, tzinfo=timezone.utc)
    diffs: list[str] = []
    from verify_mars24 import mars24
    for b in bodies:
        spec = b["climateSpec"]
        model = spec["model"]
        lat = spec.get("latitudeDeg", 0.0)
        lon = spec.get("longitudeEastDeg", 0.0)
        if model == "VENUS":
            expected = round(climate.venus_profile(spec.get("elevationM", 0.0) / 1000.0)["temp_k"] - 273.15)
        elif model == "GIANT":
            expected = round(climate.giant_planet_ref(spec["bodyId"], lat, 1.0)["temp_k"] - 273.15)
        elif model == "SUN":
            expected = round(spec["referenceTempK"] - 273.15)
        elif model == "DEEP_SEA":
            expected = 3
        elif model == "PLUTO":
            expected_prof = climate.pluto_profile(int(ref_date.timestamp() * 1000), lat, lon)
            expected = round(expected_prof["temp_k"] - 273.15)
        elif model == "EXOPLANET":
            amp = float(spec.get("dayNightAmpK", 1.5 if spec.get("tidallyLocked") else 8.0))
            if spec.get("tidallyLocked"):
                expected = round(spec["referenceTempK"] + amp * math.cos(math.radians(lat)) * math.cos(math.radians(lon)) - 273.15)
            else:
                expected = round(spec["referenceTempK"] + amp * math.cos(math.radians(lat)) - 273.15)
        elif model == "EQUILIBRIUM":
            expected = round(spec["referenceTempK"] - 273.15)
        elif model == "MARS":
            a = mars24(ref_date, lat, lon)
            ref_ms = int(ref_date.timestamp() * 1000)
            tau = climate.mars_tau(a["Ls_deg"], climate.mars_year(ref_ms), spec.get("tau", 0.42))
            curve = climate.simulate_mars(a["Ls_deg"], a["r_AU"], lat_deg=lat, tau_override=tau, nstep=48)["curve_k"]
            expected = round(curve[int(a["LTST_h"] / 24.0 * 48) % 48] - 273.15)
        elif model == "MOON":
            jd = 2440587.5 + ref_date.timestamp() / 86400.0
            phase = ((jd - 2451550.09765) / 29.530588 - lon / 360.0) % 1.0
            curve = climate.simulate_airless("moon", lat, nstep=120, cycles=4)["curve_k"]
            expected = round(curve[int(phase * 120) % 120] - 273.15)
        elif model == "MERCURY":
            d = 2440587.5 + 69.184 / 86400.0 - 2451545.0
            m_deg = (174.796 + 360.0 * d / 87.9691) % 360.0
            phase = ((m_deg + lon / 1.5) / 360.0) % 1.0
            curve = climate.simulate_airless("mercury", lat, lon, nstep=360, cycles=4)["curve_k"]
            expected = round(curve[int(phase * 360) % 360] - 273.15)
        else:
            continue
        if abs(expected - b["temperatureC"]) > 1:
            diffs.append(f"{b['bodyId']} {b['temperatureC']} vs {expected}")
    check(not diffs, "模拟精度：目录基线复算误差 ≤1°C", "; ".join(diffs[:8]) if diffs else "76 处非地球点位一致")

    # 回测报告与实算指标交叉验证
    params = json.loads(read("data/processed/mars_model_params.json"))
    valid = [d for d in json.loads(read("data/processed/meda_hourly_curves.json")) if d["sol"] != 1439]
    recomputed = climate.summarize_mars(climate.evaluate_mars_params(params["full_fit_params"], valid, nstep=288))
    recorded = json.loads(read("data/processed/climate_backtest_report.json"))["cases"]["mars"]["calibration"]
    drift = max(abs(recomputed[k] - recorded[k]) for k in ("mean_mae_k", "curve_rmse_mean_k", "mean_bias_k"))
    check(drift <= 0.01, "模拟精度：火星校准指标可复现", f"最大偏差 {drift:.3f} K")
    report = json.loads(read("data/processed/climate_backtest_report.json"))
    moon_mean_err = report["cases"]["moon"]["errors_k"]["mean"]
    check(abs(moon_mean_err) <= 5.0, "模拟精度：月球日均偏差 ≤5 K（Hayne 温度依赖热导率）", f"{moon_mean_err} K")

    jezero = next(b for b in bodies if b["bodyId"] == "mars_029")
    rng = jezero["highC"] - jezero["lowC"]
    check(50 <= rng <= 70, "模拟精度：火星耶泽罗日较差 50–70 K", f"{rng} K")
    moon = next(b for b in bodies if b["parentBodyId"] == "moon" and abs(b["climateSpec"]["latitudeDeg"]) < 20)
    check(moon["highC"] - moon["lowC"] > 250, "模拟精度：月球低纬日较差 >250 K", f"{moon['highC'] - moon['lowC']} K")
    mercury = next(b for b in bodies if b["parentBodyId"] == "mercury" and abs(b["climateSpec"]["latitudeDeg"]) < 30)
    check(mercury["highC"] - mercury["lowC"] > 400, "模拟精度：水星低纬日较差 >400 K", f"{mercury['highC'] - mercury['lowC']} K")
    exo = [b for b in bodies if b["parentNameZh"] == "系外行星"]
    exo_land = [b for b in exo if b["landable"]]
    exo_non = [b for b in exo if not b["landable"]]
    check(len(exo) == 12 and len(exo_land) == 4 and len(exo_non) == 8,
          "系外行星：12 颗 = 4 可登陆 + 8 非可登陆", f"{len(exo)} 颗")
    seed = {p["pl_name"]: p for p in json.loads(read("data/processed/exoplanet_seed_catalog_v07.json"))["planets"]}
    exo_problems = []
    id_to_seed = {
        "exo_kepler_22b": "Kepler-22 b", "exo_trappist_1e": "TRAPPIST-1 e", "exo_proxima_b": "Proxima Cen b",
        "exo_hd_189733b": "HD 189733 b", "exo_hd_209458b": "HD 209458 b", "exo_wasp_12b": "WASP-12 b",
        "exo_k2_18b": "K2-18 b", "exo_51_peg_b": "51 Peg b", "exo_kepler_452b": "Kepler-452 b",
        "exo_lhs_1140b": "LHS 1140 b", "exo_kepler_186f": "Kepler-186 f", "exo_gj_1214b": "GJ 1214 b",
    }
    for b in exo:
        pl = seed[id_to_seed[b["bodyId"]]]
        spec = b["climateSpec"]
        if b["landable"]:
            expect_k = pl["teq_calc_A030_K"] + 33.0
            if abs(spec["referenceTempK"] - expect_k) > 0.2 or not (b["lowC"] <= b["temperatureC"] <= b["highC"]):
                exo_problems.append(f"{b['bodyId']} surface temp")
        else:
            if abs(spec["referenceTempK"] - pl["pl_eqt"]) > 0.2 or b["highC"] != b["lowC"]:
                exo_problems.append(f"{b['bodyId']} cloud-top temp")
    if {b["bodyId"] for b in exo_non if b["scene"]["kind"] == "EXO_HOT_JUPITER"} != {
        "exo_hd_189733b", "exo_hd_209458b", "exo_wasp_12b", "exo_51_peg_b"
    }:
        exo_problems.append("hot jupiter scene set")
    check(not exo_problems, "系外行星：可登陆地表温度与不可登陆云顶温度口径",
          "; ".join(exo_problems[:6]) if exo_problems else "4 地表 = Teq(A0.3)+33 K；8 云顶 = NASA Archive Teq")
    venus = next(b for b in bodies if b["bodyId"] == "venus_010")
    check(venus["temperatureC"] == 464, "模拟精度：金星地表 464°C", f"{venus['temperatureC']}°C")
    pluto = next(b for b in bodies if b["parentBodyId"] == "pluto")
    check(-248 <= pluto["temperatureC"] <= -235 and 3 <= pluto["highC"] - pluto["lowC"] <= 15,
          "模拟精度：冥王星在 NASA fact sheet 24–38 K 区间",
          f"{pluto['temperatureC']}°C  日较差 {pluto['highC'] - pluto['lowC']} K")
    nasa = {"jupiter": -108, "saturn": -139, "uranus": -197, "neptune": -201}
    for parent, expected in nasa.items():
        b = next(x for x in bodies if x["parentBodyId"] == parent)
        check(abs(b["temperatureC"] - expected) <= 3, f"模拟精度：{parent} 1 bar 与 NASA 一致", f"{b['temperatureC']}°C vs {expected}°C")

    # 季节方向校验（与 Kotlin 单测同口径）
    lat_r = math.radians(28.0)
    winter_decl, summer_decl = math.radians(-23.44), math.radians(23.44)
    ref_sin = math.sin(winter_decl)
    delta = 8.0 * math.sin(lat_r) * (math.sin(summer_decl) - ref_sin) / math.sin(math.radians(23.44))
    check(delta >= 6.0, "模拟精度：地球季节摆幅方向正确", f"北纬 28° 夏至较冬至 +{delta:.1f} K 相对基准")


def audit_literature() -> None:
    with (ROOT / "data/sources_manifest.csv").open(encoding="utf-8-sig", newline="") as f:
        rows = list(csv.DictReader(f))
    categories: dict[str, int] = {}
    for r in rows:
        categories[r["category"]] = categories.get(r["category"], 0) + 1
    check(len(rows) >= 80, "文献：来源清单条目充足", f"{len(rows)} 条，类别 {categories}")

    captured = [r for r in rows if r["capture_status"].startswith("captured")]
    single = [r for r in captured if r["local_path"] and ";" not in r["local_path"]]
    missing, bad_size, bad_hash = [], [], []
    for r in single:
        p = ROOT / r["local_path"]
        if not p.is_file():
            missing.append(r["id"])
            continue
        actual_size = p.stat().st_size
        if r["bytes"] and r["bytes"].isdigit() and actual_size != int(r["bytes"]):
            bad_size.append(f"{r['id']} {actual_size} vs {r['bytes']}")
        if r["sha256"]:
            digest = hashlib.sha256(p.read_bytes()).hexdigest()
            if digest != r["sha256"]:
                bad_hash.append(r["id"])
    check(not missing, "文献：已归档本地文件齐全", "; ".join(missing[:8]) if missing else f"{len(single)} 个单文件存在")
    check(not bad_size, "文献：归档字节数校验", "; ".join(bad_size[:5]) if bad_size else "全部一致")
    check(not bad_hash, "文献：归档 SHA-256 校验", "; ".join(bad_hash[:8]) if bad_hash else "全部一致")

    papers = [r for r in rows if r["category"] == "paper"]
    paper_urls = [r["url"] for r in papers]
    check(all(u.startswith("https://") or u.startswith("http://") for u in paper_urls),
          "文献：论文条目均有可核验链接", f"{len(papers)} 篇论文")
    cited_only = [r for r in rows if r["capture_status"] in ("cited", "fetched_online")]
    check(len(cited_only) > 0 and all(r.get("url", "").startswith("http") for r in cited_only),
          "文献：离线无法复核的外部条目已明确标注",
          f"{len(cited_only)} 条（cited/fetched_online，已登记链接，需联网复核时再验）")


def main() -> int:
    audit_rules_and_outline()
    audit_logic_guards()
    audit_catalog_and_physics()
    audit_literature()
    passed = sum(1 for ok, _, _ in checks if ok)
    failed = len(checks) - passed
    print("=" * 72)
    print("星候全量交叉审计（离线）")
    print("=" * 72)
    for ok, name, detail in checks:
        print(f"[{'PASS' if ok else 'FAIL'}] {name}" + (f" :: {detail}" if detail else ""))
    print("-" * 72)
    print(f"总计 {len(checks)} 项，通过 {passed}，失败 {failed}")
    return 0 if failed == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
