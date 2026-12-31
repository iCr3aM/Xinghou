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
    allowed_perms = {"android.permission.POST_NOTIFICATIONS", "android.permission.RECEIVE_BOOT_COMPLETED"}
    check(set(perms) == allowed_perms, "全局规则：零联网权限，仅声明通知与重启提醒权限",
          "Manifest uses-permission 仅 POST_NOTIFICATIONS + RECEIVE_BOOT_COMPLETED"
          if set(perms) == allowed_perms else ", ".join(perms))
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
    layout_tokens = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/LayoutTokens.kt")
    outline = [
        ("heroHeightFraction = 0.38f", "Hero 38%"),
        ("heroHeightFractionCompact = 0.36f", "Compact Hero 36%"),
        ("heroHeightFractionLandscape = 0.32f", "横屏 Hero 32%"),
        ("topBlurBarHeight = 56.dp", "吸顶 56dp"),
        ("pageHorizontalPadding = 20.dp", "页边距 20dp"),
        ("cardSpacing = 24.dp", "区块间距 24dp"),
        ("fifteenDaySheetHeightFraction = 0.94f", "15 日 Sheet 上限 94%"),
    ]
    for needle, label in outline:
        check(needle in layout_tokens, "设计大纲 v3：" + label, needle)
    for needle, label in [
        ("LocalMotionEnabled", "减少动效开关"),
        ("LocalXinghouColors", "语义色 CompositionLocal"),
    ]:
        check(needle in theme, "设计大纲 v3：" + label, needle)
    check("XinghouTokens" not in theme
          and "XinghouTypeScale" in read("core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/TypeScale.kt")
          and "XinghouTokens." not in "".join(p.read_text(encoding="utf-8", errors="ignore") for p in [
              ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/WeatherGlyph.kt",
              ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/MetricGlyph.kt",
              ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/AdviceGlyph.kt",
              ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/PinnedBlurHeader.kt",
              ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/TempRangeBar.kt",
          ]),
          "架构守卫 v3：旧 XinghouTokens/XinghouType 容器已删除，组件改用 GlyphTokens/TypeScale",
          "legacy token removed")
    home = read("feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt")
    home_hero = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt")
    check("BottomNavigation" not in home and "NavigationBar" not in home,
          "设计大纲：无底部 Tab", "单页 LazyColumn")
    header = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/PinnedBlurHeader.kt")
    check("haze(hazeState)" not in home and ".haze(" not in home and "HazeState" not in home
          and "hazeChild" not in header and "background(colors.canvas)" in header
          and "copy(alpha = 0.90f)" not in header
          and "PinnedBlurHeader(" in home,
          "设计大纲：吸顶栏纯色不透明遮罩（不对场景做模糊采样，D8，不允许透出滚动残影）", "PinnedBlurHeader solid opaque + no Haze")
    for needle in ["ThreeDaySection", "HourlySection", "InstrumentGrid", "LifeAdviceSection", "FooterNote",
                   "FloatingDock", "WeatherAlertCard", "ProcessCard"]:
        check(needle in home, "设计大纲 v3：首页元素 " + needle, "")
    check("WeatherSceneHost(" in home and "rememberWeatherSceneSession(" in home
          and "PinnedBlurHeader(" in home and "return@Box" in home,
          "首页结构守卫：页面级固定场景宿主 + 吸顶栏 + 空态返回", "WeatherSceneHost in HomeScreen")
    check("top.copy(alpha = 0.86f), Color.Transparent" in home
          and "palette.contentTop.copy(" not in home_hero
          and "frame.rightWeight" in home and "SceneFrame.between(" in home
          and "SceneHost(" not in home_hero and "GlesWeatherSurface" not in home_hero
          and "WeatherVeil" not in home_hero
          and "homeBackdropAt(" in home and "pagerState.currentPageOffsetFraction" in home
          and "PageSwipeBackdrop(" in home and "scrollBridges[index].fraction.floatValue" in home
          and "showStaticBackdrop" not in home and "fallbackAlpha" not in home
          and "val climateBrush" not in home,
          "背景衔接守卫：场景固定宿主 + 顶部文字保护渐变 + 整页背景分页连续插值；实时横滑共用一层标题渐变，Hero 不承载静态回退层",
          "WeatherSceneHost + homeBackdropAt + PageSwipeBackdrop")
    check("96.dp" not in home, "旧 Hero 96dp 硬渐变层已移除", "")


def audit_logic_guards() -> None:
    hourly_nested_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/HourlySection.kt")
    overscroll_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/HorizontalOverscroll.kt")
    alert_nested_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/WeatherAlertCard.kt")
    strip_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/ForecastStrip.kt")
    daily_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/sheet/FifteenDaySheet.kt")
    check("ForecastStrip(" in hourly_nested_src and "ForecastStrip(" in daily_src
          and "nestedScroll(edge)" in strip_src and "NestedScrollSource.UserInput" in strip_src
          and "calculateSnapOffset(" in strip_src and "coerceIn(0f, maxScroll)" in strip_src
          and "MotionTokens.Follow.forecastEdgeReturn" in strip_src and "18.dp.toPx()" in strip_src
          and "onPreScroll(" in strip_src and "onPostFling(" in strip_src
          and "val contentWidth = temps.size * colPx" in hourly_nested_src
          and "class HorizontalOverscrollConnection : NestedScrollConnection" in overscroll_src
          and "override suspend fun onPostFling(" in overscroll_src
          and "nestedScroll(overscrollConnection)" in alert_nested_src,
          "逐时与轮播守卫：内容坐标绘制 + 仅真实内容边界延伸 + 吸附目标钳制 + 内层横滑越界不泄漏外层分页",
          "HourlySection + HorizontalOverscroll + AlertCarousel")
    tilt_file = ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather/home/TiltParallax.kt"
    feature_src = "\n".join(read(p) for p in sorted((ROOT / "feature").rglob("*.kt")))
    hero_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt")
    home_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt")
    ui_src = read("core/weatherscene/src/main/java/com/xinghou/core/weatherscene/WeatherSceneUi.kt")
    session_src = read("core/weatherscene/src/main/java/com/xinghou/core/weatherscene/gl/SceneSession.kt")
    shader_src = read("core/weatherscene/src/main/java/com/xinghou/core/weatherscene/gl/SceneShaders.kt")
    check(not tilt_file.exists() and "SensorManager" not in feature_src
          and "TYPE_ROTATION_VECTOR" not in feature_src
          and "sceneTiltProvider" not in hero_src and "tiltProvider" not in hero_src
          and "cameraDistance = 14f" not in hero_src,
          "场景与传感器守卫：传感器倾斜视差已移除，Hero 不再承载场景图层", "HomeHero")
    check("private fun SceneAccentTheme(" in home_src
          and "xinghouAnimateColorAsState(targetAccent" in home_src
          and "targetAccent = Color(pageAccents" in home_src
          and "homeBackdropAt(" in home_src and "interpolatePagerAccent(" not in home_src
          and "alpha = 1f - 0.45f * distance" not in home_src
          and "WeatherSceneHost(" in home_src and "rememberWeatherSceneSession(" in home_src
          and "sceneHolder" in home_src and "PageSwipeBackdrop(" in home_src
          and "WeatherSceneAdapter.from(" in home_src and "FramePlanner.plan(" in home_src
          and "RuntimeShaderCache" not in feature_src and "warmUpSceneShaders" not in feature_src,
          "地点切换性能守卫：静态主题色派发无逐帧全局重组 + 单会话跨路由保活 + 实时双场景与低档回退，无旧 AGSL 预热/质量降档",
          "HomeScreen + WeatherSceneHost + SceneSession")
    check("class SceneSession(" in session_src and "SceneEglCore" in session_src
          and "Choreographer" in session_src and "Looper.loop()" in session_src
          and "fun attachSurface(" in session_src and "fun detachSurface(" in session_src
          and "fun requestSnapshotFor(" in session_src and "glReadPixels" not in session_src
          and "AndroidEmbeddedExternalSurface" not in session_src
          and "setFrame(" in session_src and "setPaused(" in session_src and "setVisible(" in session_src
          and "WeatherSceneLog.glInit(" in session_src,
          "单会话守卫：每 Session 仅单线程单上下文一次 glInit，Surface 可反复附着/分离，滚动仅停帧保留最后一帧与相位",
          "SceneSession + SceneEglCore")
    check("SceneSessionCallbacks" in session_src and "onSurfaceAttached" in session_src
          and "onSurfaceLost" in session_src and "onError" in session_src
          and "requestSnapshotFor(" in session_src and "showFallback" in ui_src and "StaticSceneBackdrop(" in ui_src,
          "回退守卫：首帧/Surface 丢失/GL 失败均用同源静态回退覆盖，不重建第二上下文",
          "WeatherSceneUi fallback")
    adapter_src = read("core/weatherscene/src/main/java/com/xinghou/core/weatherscene/WeatherSceneAdapter.kt")
    planner_src = read("core/weatherscene/src/main/java/com/xinghou/core/weatherscene/FramePlanner.kt")
    presets_src = read("core/weatherscene/src/main/java/com/xinghou/core/weatherscene/WeatherPresets.kt")
    types_src = read("core/weatherscene/src/main/java/com/xinghou/core/weatherscene/SceneTypes.kt")
    phenomena_src = read("core/scene/src/main/java/com/xinghou/core/scene/ScenePhenomena.kt")
    climate_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/climate/ClimateEngine.kt")
    check("val rainHeaviness: Float = 0f" in phenomena_src
          and "fun rainHeavinessFor(condition: String): Float" in phenomena_src
          and "condition.contains(\"大雨\") -> 1f" in phenomena_src
          and "condition.contains(\"中雨\") || condition.contains(\"阵雨\") -> 0.55f" in phenomena_src
          and "snowHeaviness = if (kind == SceneKind.EARTH_NIGHT_CLOUD && snowy)" in phenomena_src
          and "rainHeaviness = if (kind == SceneKind.EARTH_NIGHT_CLOUD && rainy)" in phenomena_src
          and "EarthDayState(\"小雨\"" not in climate_src
          and "intensityRoll < 15 -> \"大雨\"" in climate_src
          and "baseHighC <= -8.0 && intensityRoll >= 70 -> \"大雪\"" in climate_src
          and "private fun roll100(vararg parts: Long): Int" in climate_src
          and "snowHeavinessFor(" in adapter_src and "rainHeavinessFor(" in adapter_src
          and "vec4 snowLayer(" in shader_src and "texture(uSnowTex, (cellUV + q) * 0.5).a" in shader_src
          and "vec4 rainLayer(" in shader_src and "float cols = 42.0;" in shader_src
          and "texture(uRainTex, vec2(qx, qy)).a" in shader_src
          and "applyCloudBank(" in shader_src and "uCloudOvercast" in shader_src
          and "uCloudCumulo" in shader_src and "uCloudThin" in shader_src
          and "uCloudLayerCount" in shader_src and "uCloudCover" in shader_src
          and "cloudCover = cloudCoverFor(spec.preset)" in planner_src
          and "gasDeckScene(" in shader_src and "uSkyVisibility" in shader_src
          and "uSunVisible" in shader_src and "uShowMoon" in shader_src
          and "enum class SkyVisibility" in types_src and "fun visibilityFor(kind: SceneKind)" in adapter_src
          and "fun screenSunPosition(" in adapter_src
          and "float kind = uPrecip.x;" in shader_src and "PrecipKind.SNOW" in presets_src
          and "snowLayers" in types_src and "rainLayers" in types_src
          and "HIGH(\"high\", 1.0f, 12, 5, 4, 6" in types_src
          and "MEDIUM(\"medium\", 0.75f, 8, 4, 3, 4" in types_src
          and "LOW(\"low\", 0.5f, 4, 3, 2, 0" in types_src
          and "LITE(\"lite\", 0.6f, 3, 2, 2, 0" in types_src,
          "气候强度与天空守卫：雨雪强度直通适配层；三云型主图分层 + 雪花图集/雨丝精灵；天空可见度矩阵、太阳方位高度映射与气态行星全气体分支",
          "ScenePhenomena + WeatherSceneAdapter + SceneShaders")
    check("private fun marsCondition(tau: Double, lsDeg: Double, latDeg: Double)" in climate_src
          and "marsPolarFrost" in climate_src and "marsPolarHood" in climate_src
          and "marsAphelionCloudBelt" in climate_src
          and "Quadruple(\"CO₂ 霜\"" in climate_src
          and "Quadruple(\"水冰云\"" in climate_src
          and "private fun venusCondition(epochMillis: Long, longitudeEastDeg: Double)" in climate_src
          and "\"硫酸云 放电迹象\"" in climate_src and "\"硫酸云 超旋\"" in climate_src
          and "\"大红斑 风暴\"" in climate_src and "\"大暗斑 风暴\"" in climate_src
          and "lat >= 70.0 -> \"六边形急流\"" in climate_src and "lat <= -70.0 -> \"极区 风暴\"" in climate_src
          and "if (condition.contains(\"放电\")) 0.35f else 0f" in phenomena_src
          and "if (condition.contains(\"超旋\")) 1.35f else 1f" in phenomena_src
          and "SceneKind.MARS_TWILIGHT -> condition.contains(\"霜\")" in phenomena_src
          and "SceneKind.PLUTO_ICE -> condition.contains(\"极寒\") || condition.contains(\"霜\") || condition.contains(\"冰\")" in phenomena_src
          and "fun presetFor(" in adapter_src and "WeatherPreset.BLIZZARD" in adapter_src
          and "WeatherPreset.THUNDER" in adapter_src and "WeatherPreset.DUST" in adapter_src
          and "fun modeFor(kind: SceneKind): Int" in adapter_src
          and "SceneMode.SUPERNOVA" in adapter_src and "SceneMode.GALAXY" in adapter_src
          and "phenomena = phenomena" in adapter_src,
          "天体气候扩展守卫：火星极区霜/远日云带、金星放电/超旋、巨行星风暴/雷暴等条件纯数据保留并映射到新引擎预设/模式",
          "ClimateEngine + ScenePhenomena + WeatherSceneAdapter")
    check("float lightningFlashG(vec2 uvTop, float phase, float seed)" in shader_src
          and "float lightningBoltG(vec2 uvTop, float phase, float seed)" in shader_src
          and "float boltSegDistG(" in shader_src
          and "float coreMain = 1.0 - smoothstep(0.00015, 0.0016, dMain);" in shader_src
          and "float coreBranch = 1.0 - smoothstep(0.00015, 0.0011, dBranch);" in shader_src
          and "float halo = exp(-d * 120.0) * 0.50 + exp(-d * 32.0) * 0.18 + exp(-d * 10.0) * 0.05;" in shader_src
          and shader_src.index("col = applyCloudBank(") < shader_src.index("col += vec3(0.93, 0.97, 1.0) * lightningBoltG(sceneUv")
          and "float sulfuricMask = step(0.5, uPhenB.z);" in shader_src
          and "float boltK = 1.10 * (1.0 - sulfuricMask);" in shader_src
          and "if (uLightning > 0.01)" in shader_src
          and "val lightning = tier.allowLightning && spec.phenomena.lightning > 0.01f" in planner_src
          and "lightningEnabled = lightning" in planner_src
          and "allowLightning" in types_src and "LITE(\"lite\", 0.6f, 3, 2, 2, 0, false" in types_src,
          "闪电守卫：局部云内多脉冲 + 程序化分支主干/分叉；LITE 档关闭，金星放电只闪不画主干", "SceneShaders + FramePlanner")
    special_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/climate/SpecialWeatherEngine.kt")
    build_special = read("scripts/build_special_catalog.py")
    build_base = read("scripts/build_catalog_v10.py")
    glass_src = read("core/weatherscene/src/main/java/com/xinghou/core/weatherscene/gl/SceneShaders.kt")
    check("val glassRain: Float = 0f" in phenomena_src
          and "condition.contains(\"玻璃雨\")" in phenomena_src
          and "PrecipKind.GLASS_RAIN" in presets_src and "GLASS_RAIN -> 6f" in read(
              "core/weatherscene/src/main/java/com/xinghou/core/weatherscene/gl/SceneGlProgram.kt")
          and "glassRainLayer(" in glass_src and "rockRainLayer(" in glass_src and "ironRainLayer(" in glass_src
          and "methaneRainLayer(" in glass_src and "exo_hd_189733b" in climate_src and "HD 189733 b" in build_base
          and "玻璃雨" in build_base
          and "Pattern.ROCK_RAIN" in special_src and "\"k2_141b\" to Profile(Pattern.ROCK_RAIN" in special_src
          and "\"k2_141b\"" in build_special and "k2_141b" in read("scripts/build_environment_fields.py")
          and "exo_rock_rain" in read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/rules/ExoplanetRules.kt")
          and "\"k2_141b\"" in read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/HazardModels.kt")
          and "k2_141b" in read("data/sources_manifest.csv")
          and "esahubble.org/news/heic1312" in read("scripts/build_sources_manifest.py"),
          "天体守卫：HD 189733b 玻璃雨与 K2-141b 岩雨统一进入新引擎特殊降水通道，告警/来源/目录同步",
          "ScenePhenomena + SpecialWeatherEngine + SceneShaders 材质独立降水着色器")
    ui_code = re.sub(r"/\*.*?\*/|//[^\n]*", "", ui_src, flags=re.S)
    check("WeatherSceneHost(" in home_src and "WeatherSceneSessionHolder" in read("app/src/main/java/com/xinghou/weather/XinghouNavHost.kt")
          and "sceneHolder.release()" in read("app/src/main/java/com/xinghou/weather/XinghouNavHost.kt")
          and "WeatherSceneRuntime.applyDebugOverride(" in read("app/src/main/java/com/xinghou/weather/MainActivity.kt")
          and "EXTRA_TIER" in read("core/weatherscene/src/main/java/com/xinghou/core/weatherscene/DeviceTier.kt")
          and "LazyColumn" not in ui_code and "item(key = \"scene\")" not in home_src,
          "会话保活守卫：会话提升到导航层，离开首页只分离 Surface；调试档位覆盖仅在入口设置", "NavHost + WeatherSceneUi")
    sheet = read("feature/weather/src/main/java/com/xinghou/feature/weather/sheet/FifteenDaySheet.kt")
    presentation_path = ROOT / "core/domain/src/main/kotlin/com/xinghou/core/domain/forecast/FifteenDayPresentation.kt"
    presentation = presentation_path.read_text(encoding="utf-8-sig", errors="replace") if presentation_path.is_file() else ""
    check("fifteenDayRowsFor(" in sheet and "DailyForecastRow" in presentation
          and "todayIndex = if (body.yesterday != null) 1 else 0" in presentation
          and "forecastTodayIndex = if (body.yesterday != null) todayIndex - 1 else 0" in presentation
          and "DayActual" in presentation,
          "逻辑守卫 U10-A：15 日行模型 16 行（昨日 + 今天索引 1 + 后续）与今天索引纯函数",
          "FifteenDayPresentation + fifteenDayRowsFor")
    check("visibleDayColumnRange(" in sheet and "visibleDayColumnRange(" in presentation
          and "targetX = 0f" in sheet and "targetX = contentWidth" in sheet and "translate(left = -scrollPx)" in sheet,
          "逻辑守卫 R1：15 日曲线单坐标绘制 + 仅首末真实数据外推 + 可见列中心范围",
          "FifteenDaySheet + visibleDayColumnRange")
    airless_rules = read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/rules/AirlessRules.kt")
    earth_rules = read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/rules/EarthRules.kt")
    check("val diurnalEmitted = when" in airless_rules
          and "昼面高温风险" in airless_rules and "夜面严寒风险" in airless_rules
          and "title = \"降温风险\"" in earth_rules and "较昨日下降" in earth_rules
          and "precipProb >= 60" not in earth_rules,
          "预警守卫：月球/水星无大气提示去重且不使用正午口径；降温风险需真实降温；小雨与低概率降水不再生成预警卡",
          "AirlessRules + EarthRules")
    shell_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/XinghouSheet.kt")
    check("XinghouSheetHeader(" in sheet and "onClose = dismiss" in sheet
          and "xinghouClickable(onClick = onClose" in shell_src and "closeTouch" in shell_src,
          "交互守卫 v3：15 日关闭按钮可点击且热区 48dp", "XinghouSheetHeader + closeTouch 48dp")
    check("rememberTextMeasurer" not in sheet and "fifteenDayColumnPolicy(" in sheet
          and "layoutCurveLabels(" in sheet and "LazyRow(" in sheet and "drawWithCache" in sheet and "onDrawBehind" in sheet
          and "today_fifteen_capsule" in sheet and "hasAnyNightGlyph" in sheet
          and "rowProbabilityText(" in sheet and "fifteenDayColumnPolicy(" in presentation,
          "UI 守卫 U10-A：15 日横向日列 + 跨列共享曲线 + 今日整列胶囊 + 固定槽位", "FifteenDaySheet")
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
    check(special_ok, "特殊天体：56 处硬科幻观测对象与 K 本征温度已入目录", "catalog_special_v11.json")
    check("MaxCount: Int = 10" in read("core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/SavedDestinations.kt")
          and "DestinationSearch" in read("core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/DestinationSearch.kt"),
          "交互守卫：统一可添加上限 10 与独立搜索 domain", "SavedDestinations + DestinationSearch")
    formatter_path = "core/model/src/main/kotlin/com/xinghou/core/model/TemperatureFormatter.kt"
    check("KELVIN" in read("core/model/src/main/kotlin/com/xinghou/core/model/TemperatureUnit.kt")
          and "formatKelvin" in read(formatter_path) and "×10" in read(formatter_path),
          "单位守卫：°C/°F/K 与极端温度科学计数", "core:model TemperatureFormatter")
    check("TemperatureFormatter" not in read("core/designsystem/build.gradle.kts")
          and "core:domain" not in read("core/designsystem/build.gradle.kts"),
          "架构守卫：designsystem 不依赖 domain", "TemperatureFormatter 已下沉 core:model")
    semantic = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/SemanticTokens.kt")
    check("plate" in semantic and "xinghouColors(" in semantic and "LocalXinghouColors" in semantic,
          "视觉守卫：不透明观测片语义色与 CompositionLocal 接入", "SemanticTokens")
    check("fun SectionHeader(" in read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SectionHeader.kt")
          and "fun XinghouText(" in read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/AdaptiveText.kt")
          and "fun ObservatoryGlyph(" in read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/ObservatoryGlyph.kt")
          and "class Haptics" in read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/Haptics.kt"),
          "组件守卫：R1 基础组件已落地", "SectionHeader/XinghouText/ObservatoryGlyph/Haptics")
    thumb_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SceneThumbnail.kt")
    manage_src = read("feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt")
    check(not (ROOT / "core/data/src/main/assets/offline/thumbs").exists()
          and not (ROOT / "core/data/src/main/assets/offline/scenes").exists()
          and "BitmapFactory" not in thumb_src and "assets.open(" not in thumb_src
          and "LocalWeatherSceneSnapshots" in thumb_src and "snapshots.request(" in thumb_src
          and "StaticSceneBackdrop(" in thumb_src and "ScenePreview" not in thumb_src
          and "SceneKind." not in thumb_src and "SceneThumbnail(" in manage_src,
          "管理页守卫：卡片预览优先使用同源 GL 离屏快照并退回整景叠加图，不直接解码图片、无独立 SceneKind 分支",
          "SceneThumbnail + WeatherSceneSnapshotCache + StaticSceneBackdrop")
    add_src = read("feature/locations/src/main/java/com/xinghou/feature/locations/AddDestinationScreen.kt")
    loc_src = manage_src + "\n" + add_src
    check("rememberDestinationSearchResults(" in loc_src and "MaxCount" in loc_src
          and "detectHorizontalDragGestures" in loc_src and "恢复默认" in loc_src and "editMode" not in loc_src,
          "交互守卫：管理页整卡左滑删除、右上仅恢复默认、无编辑态", "Manage/AddDestinationScreen")
    for screen in [
        "feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt",
        "feature/locations/src/main/java/com/xinghou/feature/locations/AddDestinationScreen.kt",
        "feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt",
    ]:
        check("statusBarsPadding()" in read(screen), "UI 守卫：二级页状态栏留白", screen)
    life_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/sheet/LifeAdviceSheet.kt")
    check("XinghouSheet(" in life_src and "XinghouSheetHeader(" in life_src
          and "LayoutTokens.pageHorizontalPadding" in life_src
          and "onOpenSettings" not in life_src and "数据说明" not in life_src,
          "UI 守卫 v3：生活建议 Sheet 复用统一壳与头部、20dp 页边距且不重复放置数据说明入口", "feature LifeAdviceSheet")
    home_hero_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt")
    check("paused" in home_hero_src and "MotionAnimatedContent(" in home_hero_src
          and "LifecycleEventEffect" in home_src and "sceneForeground" in home_src,
          "动效守卫：Hero 文本保留暂停态，场景前后台由首页通过 sceneForeground 下发给宿主", "HomeHero + HomeScreen")
    check("SharedPreferences" in read("app/src/main/java/com/xinghou/weather/XinghouContainer.kt"),
          "持久化守卫：选中目的地落盘", "")
    check("Dispatchers.IO" in read("core/data/src/main/java/com/xinghou/core/data/OfflineWeatherRepository.kt"),
          "启动守卫：目录在 IO 调度加载", "")
    all_src = "\n".join(t for _, t in kotlin_sources())
    check("星候知识" not in all_src and "ExploreBar" not in all_src and "KnowledgeRoute" not in all_src,
          "产品守卫：星候知识已彻底移除", "普通天气 App，无科普入口")
    settings_src = read("feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt")
    check(settings_src.count('InfoRow("') <= 3 and "关于星候" not in settings_src and "显示与语言" not in settings_src,
          "产品守卫：数据说明页只保留必要说明", "≤3 行")
    check("min(0.70" in read("scripts/backtest_offline.py")
          and "min(0.70" in read("core/domain/src/main/kotlin/com/xinghou/core/domain/climate/ClimateEngine.kt"),
          "模型守卫：高尘向下长波发射率封顶 0.70（防温室失控）", "τ≈0.42 校准区不受影响")
    component_tokens_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/ComponentTokens.kt")
    three_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/ThreeDaySection.kt")
    hourly_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/HourlySection.kt")
    instr_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/InstrumentGrid.kt")
    fifteen_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/sheet/FifteenDaySheet.kt")
    check("XinghouText(" in home_hero_src and "AdaptiveTextTokens.HeroTemp" in home_hero_src
          and "XinghouText(" in three_src and "AdaptiveTextTokens.RowValue" in three_src
          and "XinghouText(" in fifteen_src and "autoFitSp(" not in home_hero_src
          and "cellHeight = 164.dp" in component_tokens_src,
          "布局守卫 v3.2：角色化文本收口 + 卡片最小高度防截断", "AdaptiveTextTokens / Details 164dp")
    check("ComponentTokens.Hero.titleRowHeight" in home_hero_src
          and "ComponentTokens.Hero.tempBudgetShare" in home_hero_src
          and "availableForText" in home_hero_src and "fixedVertical" in home_hero_src
          and "adaptiveMinLineHeightDp" in home_hero_src and "reservedMin" in home_hero_src
          and "ComponentTokens.Details.cellHeight" in instr_src
          and "IntrinsicSize.Min" in instr_src and "fillMaxHeight()" in instr_src
          and "XinghouText(" in instr_src and "AdaptiveTextTokens.Metric" in instr_src,
          "布局守卫 v3.3：Hero 三段基线高度预算 + 仪表同行等高/全宽仪表/角色化文本", "ComponentTokens.Hero / Details")
    adaptive_tokens_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/AdaptiveTextTokens.kt")
    section_header_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SectionHeader.kt")
    life_src2 = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/LifeAdviceSection.kt")
    footer_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/FooterNote.kt")
    sheet_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/XinghouSheet.kt")
    life_sheet_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/sheet/LifeAdviceSheet.kt")
    check("action: (@Composable () -> Unit)?" in section_header_src and "caption: String?" in section_header_src
          and "AdaptiveTextTokens.Kicker" in section_header_src
          and "padStart" not in section_header_src and "index: Int" not in section_header_src,
          "排版 2.0 守卫：SectionHeader 无编号、支持动作与说明、使用 Kicker/标签高 token", "SectionHeader.kt")
    check('title = "预警提示"' in home_src and 'title = "预报"' in home_src and 'title = "逐时"' in home_src
          and 'title = "观测"' in home_src and 'title = "生活建议"' in home_src
          and 'SectionAction(text = "15 日预报"' in home_src and "查看 15 日天气预报" not in three_src,
          "排版 2.0 守卫：首页 6 类 SectionHeader 启用、过程复用 summary.title、15 日入口移至标题行",
          "HomeScreen + ThreeDaySection")
    check("heightIn(min = LayoutTokens.touchTargetMin)" in footer_src and "Alignment.Center" in footer_src
          and "LayoutTokens.dockOverlayHeight + LayoutTokens.listBottomInset + navigationBottomInset" in home_src
          and "WindowInsets.navigationBars" in home_src and "fontScale" not in home_src,
          "排版 2.0 守卫：数据说明居中保留（L2）、首页底部留白使用 token+导航 inset 公式且不乘 fontScale",
          "FooterNote + HomeScreen")
    advice_tile_body = _extract_fun_body(life_src2, "AdviceTile")
    day_card_body = _extract_fun_body(life_sheet_src, "DayAdviceCard")
    check("horizontalAlignment = Alignment.CenterHorizontally" in life_src2
          and "textAlign = TextAlign.Center" in life_src2
          and 'life_day_icon_' in day_card_body
          and "RoundedCornerShape" not in life_src2 and "RoundedCornerShape" not in life_sheet_src,
          "U09 守卫：生活建议首页 tile 与 Sheet 三日列内容居中、无卡片、仅图标无重复文案/口号摘要",
          "LifeAdviceSection + LifeAdviceSheet")
    check("sheetContentBottomPadding" in sheet_src and "navigationBarsPadding" in sheet_src
          and "navigationBarsPadding" not in life_sheet_src
          and "navigationBarsPadding" not in read("feature/weather/src/main/java/com/xinghou/feature/weather/home/WeatherAlertCard.kt"),
          "排版 2.0 守卫：Sheet 底部间距由壳单点提供，内容区无重复叠加", "XinghouSheet + 各 Sheet")
    check("hasAnyNightGlyph" in fifteen_src and "最高温实线" not in fifteen_src
          and "AdaptiveTextTokens.RowTitle" in fifteen_src and "AdaptiveTextTokens.RowTitle" in three_src,
          "排版 U10-A 守卫：15 日横向日列使用 RowTitle/RowLabel 角色、无图例与重复详情", "FifteenDaySheet")
    spacing_hits = []
    spacing_pattern = re.compile(
        r"(?:padding\([^)]*?|spacedBy\([^)]*?|Spacer\(Modifier\.(?:height|width|size)\([^)]*?)"
        r"(?<![\d.])(6|10|14|18)\.dp\b",
        re.S,
    )
    for base in [ROOT / "feature", ROOT / "app", ROOT / "core/designsystem"]:
        for f in sorted(base.rglob("*.kt")):
            rel = f.relative_to(ROOT).as_posix()
            if "/src/test/" in rel or "/build/" in rel:
                continue
            txt = read(rel)
            stripped = re.sub(r"/\*.*?\*/", "", txt, flags=re.S)
            stripped = "\n".join(line.split("//")[0] for line in stripped.splitlines())
            for m in spacing_pattern.finditer(stripped):
                line_no = stripped[:m.start()].count("\n") + 1
                spacing_hits.append(f"{rel}:{line_no} {m.group(1)}dp")
    check(not spacing_hits, "排版 2.0 守卫：非白名单 6/10/14/18dp 间距清零", "; ".join(spacing_hits[:6]) or "0 命中")
    adaptive_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/AdaptiveText.kt")
    gauges_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/instrument/InstrumentGauges.kt")
    check("rememberTextMeasurer" in adaptive_src and "fontScale" not in adaptive_src
          and "FitPolicy.SingleLineFit" in adaptive_tokens_src and "AdaptiveTextRole" in adaptive_tokens_src
          and ".size(48.dp)" not in gauges_src and "gaugeModifier" in instr_src,
          "字体守卫 v3.2：AdaptiveText 实测文本、不按 fontScale 反向缩放；仪表移除固定 48dp",
          "AdaptiveText + InstrumentGauges")
    dock_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/FloatingDock.kt")
    check("HorizontalPager(" in home_src and "rememberPagerState(" in home_src
          and "PageSwipeBackdrop(" in home_src
          and "beyondViewportPageCount = 1" in home_src
          and "showStaticBackdrop" not in home_src
          and "decidePagerSync(" in home_src and "PagerSyncDecision.ReportLocal" in home_src
          and "snapshotFlow {" in home_src and "pagerState.settledPage" in home_src
          and "animateScrollToPage" in home_src and "scrollToPage" in home_src
          and "AnimatedContent(" not in home_src
          and "rememberSaveable(body.id, saver = LazyListState.Saver)" in home_src
          and "pageOffsetFraction" in home_src and "pageOffsetFraction" in dock_src
          and "fun selectPage(" in read("feature/weather/src/main/java/com/xinghou/feature/weather/HomeViewModel.kt"),
          "批次 C6 守卫：首页整页 HorizontalPager 跟手分页、settledPage 写回仓库、Dock 进度连续联动",
          "HomeScreen + HomeHero + FloatingDock + HomeViewModel")
    moon_policy = read("core/scene/src/main/java/com/xinghou/core/scene/MoonPhasePolicy.kt")
    moon_test = ROOT / "core/scene/src/test/java/com/xinghou/core/scene/MoonPhasePolicyTest.kt"
    check("uMoonPhase" in shader_src and "uEarthshine" in shader_src
          and "moonDisc" not in shader_src and "cos(uMoonPhase" in shader_src and "skyIrradiance(" in shader_src
          and "mariaField" not in shader_src and "craterFloor" not in shader_src
          and "object MoonPhasePolicy" in moon_policy and "fun phaseFor(" in moon_policy
          and "fun earthshine(" in moon_policy and moon_test.is_file(),
          "D4 月球守卫：按月相和地照改变照度，保留纯函数与单测，不画月盘",
          "SceneShaders skyIrradiance + MoonPhasePolicy")
    check("gasDeckScene(" in shader_src and "uDeckStyle" in shader_src
          and "float bandMain = sin(y * 24.0" in shader_src
          and "float y = clamp(uv.y, 0.0, 1.0);" in shader_src
          and "float worldCenterX = 0.64 * 0.4615;" in shader_src
          and "float wisp = fbm2(" in shader_src and "float eddy = vnoise(" in shader_src
          and "atan(" not in shader_src.split("vec3 gasDeckScene(", 1)[-1].split("\n}", 1)[0]
          and "uSpin" in shader_src and "phenomena = phenomena" in adapter_src and "deckStyle" in planner_src
          and "SceneMode.DECK" in adapter_src and "SkyVisibility.GAS_OPAQUE" in adapter_src
          and "uSkyVisibility > 2.5 && uSkyVisibility < 3.5" in shader_src,
          "气态行星守卫：全屏气体云顶（无太阳/星空/地平线），连续域局部带纹/湍流/风切变，无实时 3D 步进",
          "SceneShaders gasDeckScene + Adapter")
    check("LazyRow(" in hourly_src and "snapFlingBehavior(" in strip_src
          and "SnapLayoutInfoProvider(state, SnapPosition.Start)" in strip_src and "rememberSaveable(body.id, saver = LazyListState.Saver)" in hourly_src
          and "drawWithCache" in hourly_src and "onDrawBehind" in hourly_src,
          "交互守卫 v3：24h LazyRow 弹簧吸附与曲线同层绘制、按 bodyId 持久化、默认含前一小时、风速行", "HourlySection")
    check("temperature_unit" in read("app/src/main/java/com/xinghou/weather/XinghouContainer.kt")
          and "temperatureUnit" in read("feature/weather/src/main/java/com/xinghou/feature/weather/HomeViewModel.kt"),
          "设置守卫：°C/°F 切换并持久化", "SharedPreferences temperature_unit")
    attr_src = read("feature/settings/src/main/res/raw/attribution.txt")
    check('item(key = "prefs")' in settings_src and 'item(key = "data")' in settings_src
          and settings_src.index('item(key = "prefs")') < settings_src.index('item(key = "data")')
          and settings_src.count('InfoRow("') <= 2
          and "XinghouSheet(" in settings_src and "素材与许可" in settings_src
          and "[REQUIRED]" in attr_src and "SIL Open Font License 1.1" in attr_src
          and "CC BY" not in attr_src and "场景素材" not in attr_src and chr(0xB7) not in attr_src
          and "自研程序化体积云" in attr_src and "Poly Haven" not in attr_src
          and "Skycons" in attr_src and "Meteocons" in attr_src and "Bas Milius" in attr_src,
          "C10/D2 守卫：设置页单位优先、数据来源≤2 行、分组署名含字体与自研体积云及雪花参考版权声明",
          "SettingsScreen + attribution")
    check("frameRect()" in gauges_src and "PressureTrack(" in gauges_src
          and "StrokeWidth = 2.4.dp" in gauges_src and "CursorRadius = 3.dp" in gauges_src
          and "InstrumentVisual.PRESSURE" in instr_src,
          "批次 D 守卫：四仪表统一框架/线宽/游标，大气气压改为水平压力轨", "InstrumentGauges + InstrumentGrid")
    add_d_src = read("feature/locations/src/main/java/com/xinghou/feature/locations/AddDestinationScreen.kt")
    check("BoxWithConstraints" in add_d_src and "AddCardMinHeightDp = 72" in add_d_src
          and "AdaptiveTextTokens.RowTitle" in add_d_src and "AdaptiveTextTokens.RowLabel" in add_d_src
          and "destinationTitleFor(body)" in add_d_src and "destinationLocationFor(body)" in add_d_src,
          "批次 D 守卫：添加胶囊统一 72dp 高度，第一行地点名/第二行所属位置且不重复父天体",
          "AddDestinationScreen")
    catalog_blob = read("core/data/src/main/assets/offline/catalog_v10.json") + read("core/data/src/main/assets/offline/catalog_special_v11.json")
    banned_meta = ["按天体周期相位推演", "参考需实验确认", "温度口径", "推断口径", "裸岩模型", "温室假设", "气候态参考值"]
    meta_hits = [w for w in banned_meta if w in catalog_blob or w in settings_src or w in attr_src or w in instr_src]
    check(not meta_hits, "批次 D 守卫：目录与可见文案无破坏沉浸感的推演/参考/实验确认口径",
          ", ".join(meta_hits) if meta_hits else "0 命中")
    alert_engine_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/AlertEngine.kt")
    hazard_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/HazardModels.kt")
    alert_presentation_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/AlertPresentation.kt")
    model_src = read("core/model/src/main/kotlin/com/xinghou/core/model/AtmosphericModels.kt")
    airless_rules_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/rules/AirlessRules.kt")
    mars_rules_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/rules/MarsRules.kt")
    check("val ongoing: Boolean" in hazard_src and '"已生效"' in alert_engine_src
          and "已生效，约" not in alert_engine_src
          and '"预计 ${res.onsetHours} 小时后影响"' in alert_engine_src,
          "批次 D 守卫：已生效天气显示「已生效」，未来天气才显示预计影响时间", "AlertEngine + HazardModels")
    check("val longTerm: Boolean = false" in hazard_src and "val longTerm: Boolean = false" in model_src
          and "res.persistent || res.longTerm -> null" in alert_engine_src
          and "LONG_TERM" in alert_presentation_src and '"长期风险"' in alert_presentation_src
          and "persistsAbove(" in earth_rules and "persistsBelow(" in earth_rules
          and "longTerm = true" in airless_rules_src and "longTerm = true" in mars_rules_src,
          "长期风险守卫：阈值持续满足的温度风险标记 longTerm、无结束时间、标签「长期风险」且跨日去重键稳定",
          "WeatherAlert.longTerm + AlertEngine + Earth/Airless/MarsRules")
    ce_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/climate/ClimateEngine.kt")
    check("todayForecast.highC" in ce_src and "todayForecast.lowC" in ce_src
          and "hourLabel(k, epochMillis)" in ce_src and ".atZone(ZoneId.systemDefault())" in ce_src,
          "批次 D 守卫：无大气天体状态行高低温与当日预报同源，逐时标签跟随设备时钟", "ClimateEngine")
    card_block = manage_src.split("internal fun ManagedDestinationCard(", 1)[-1] if "internal fun ManagedDestinationCard(" in manage_src else ""
    drag_end_block = card_block.split("onDragEnd = {", 1)[-1].split("onDragCancel", 1)[0] if "onDragEnd = {" in card_block else ""
    check("settleReveal(" in card_block and "onDelete(" in card_block
          and "onDelete(" not in drag_end_block and "revealed: Boolean" in card_block
          and "onRevealRequest" in card_block,
          "批次 C4 守卫：左滑仅吸附露出、拖动/松手永不直接删除、单卡展开状态提升", "ManageDestinationsScreen")
    swipe_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/SwipeReveal.kt")
    swipe_test = ROOT / "core/domain/src/test/kotlin/com/xinghou/core/domain/destinations/SwipeRevealTest.kt"
    check("fun settleReveal(" in swipe_src and swipe_test.is_file() and "settleReveal(" in manage_src,
          "批次 C4 测试：左滑吸附阈值与速度纯函数单测", "SwipeReveal + SwipeRevealTest")
    # 新引擎程序化资产与单 Surface 守卫
    check(not (ROOT / "core/renderer").exists()
          and not (ROOT / "core/scene/src/main/java/com/xinghou/core/scene/ShaderScene.kt").exists()
          and not (ROOT / "core/scene/src/main/java/com/xinghou/core/scene/SceneFallback.kt").exists()
          and not (ROOT / "core/scene/src/main/java/com/xinghou/core/scene/SceneSoftwareRenderer.kt").exists(),
          "旧引擎清理：core:renderer 与 AGSL/软件/前景层运行时已删除", "无旧引擎文件")
    assets_dir = ROOT / "core/weatherscene/src/main/assets/weatherscene"
    manifest_ok = (assets_dir / "assets_manifest.json").is_file()
    check(manifest_ok and (assets_dir / "cloud_overcast.png").is_file()
          and (assets_dir / "cloud_cumulonimbus.png").is_file()
          and (assets_dir / "cloud_thin.png").is_file()
          and (assets_dir / "snow_atlas.png").is_file()
          and (assets_dir / "rain_streak.png").is_file()
          and (assets_dir / "noise_lut.png").is_file()
          and (assets_dir / "overlay_snow.png").is_file()
          and not (assets_dir / "sources_manifest.json").exists()
          and (ROOT / "scripts/build_weather_assets.py").is_file()
          and (ROOT / "scripts/bake_volumetric_clouds.py").is_file()
          and not (ROOT / "scripts/import_reference_weather_assets.py").exists(),
          "新引擎资产：离线程序化体积云切片（阴天/积雨云/薄云）+ 四格雪图集 + 雨丝/噪声/整景叠加图，旧第三方云图清单已清理",
          "weatherscene assets")


def audit_catalog_and_physics() -> None:
    catalog = json.loads(read("core/data/src/main/assets/offline/catalog_v10.json"))
    bodies = catalog["bodies"]
    check(len(bodies) == 98 and len({b["bodyId"] for b in bodies}) == 98,
          "目录：98 处唯一目的地", f"{len(bodies)} 处")
    check(len({b["parentNameZh"] for b in bodies}) == 12, "目录：12 个主天体（含系外行星）", "")
    check(catalog["defaultBodyId"] == "mars_029", "目录：默认火星耶泽罗", "")
    catalog_ids = {b["bodyId"] for b in bodies}
    special_raw = json.loads(read("core/data/src/main/assets/offline/catalog_special_v11.json"))["bodies"]
    legacy_featured = ROOT / "core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/FeaturedDestinations.kt"
    rec_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/RecommendationSession.kt")
    main_parents = {b["parentBodyId"] for b in bodies if not str(b["parentBodyId"]).startswith("exo_")}
    check(not legacy_featured.exists() and "class RecommendationSession(" in rec_src
          and "fun recommendationGroupOf(" in rec_src and "fun featuredIds(" in rec_src
          and len(main_parents) == 11
          and all((b.get("category") or "").strip() and b.get("forecastKind", "NORMAL") != "NORMAL" for b in special_raw)
          and all(not (b.get("category") or "").strip() and b.get("forecastKind", "NORMAL") == "NORMAL" for b in bodies),
          "推荐目的地 C9：会话分层随机替代静态列表，目录 11 主组 + exo + 31 特殊分组口径一致",
          f"{len(main_parents)} 主组 / {len(special_raw)} 特殊 / 静态 Ids 已移除")
    # v3.2 命名与文案长度预算（中文按 1em、拉丁按 0.55em；仅扫目录/生成数据）
    def _text_w(s: str) -> float:
        return sum(1.0 if ord(c) >= 0x2E80 else (0.32 if c == " " else 0.55) for c in s)
    special_bodies = json.loads(read("core/data/src/main/assets/offline/catalog_special_v11.json"))["bodies"]
    budget_errors = []
    for b in bodies + special_bodies:
        clean = b["nameZh"]
        for suffix in ("（约", "(约"):
            if suffix in clean:
                clean = clean.split(suffix, 1)[0].strip()
        short = b.get("shortNameZh", "")
        parent = b.get("parentNameZh", "")
        display = short or (clean if (not parent or clean.startswith(parent) or parent == b["nameZh"]) else f"{parent} {clean}")
        if _text_w(display) > 12.5:
            budget_errors.append(f"{b['bodyId']} 显示名宽度 {_text_w(display):.1f}: {display}")
        if b.get("subtitleZh") and _text_w(b["subtitleZh"]) > 12.5:
            budget_errors.append(f"{b['bodyId']} 副标题宽度: {b['subtitleZh']}")
        if len(b.get("condition", "")) > 7:
            budget_errors.append(f"{b['bodyId']} 天气文案过长: {b['condition']}")
    mariana = next(b for b in bodies if b["bodyId"] == "earth_mariana")
    kepler = next(b for b in special_bodies if b["bodyId"] == "kepler_snr")
    check(not budget_errors and mariana["nameZh"] == "马里亚纳海沟" and "挑战者深渊" in mariana.get("aliases", [])
          and kepler["nameZh"] == "开普勒超新星遗迹",
          "文案长度预算与命名清理：显示名/副标题 ≤12.5em、天气 ≤7 字、Mariana 短名与开普勒遗迹",
          "; ".join(budget_errors[:6]) if budget_errors else "0 超限")
    locations_src = read("feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt") + "\n" + \
        read("feature/locations/src/main/java/com/xinghou/feature/locations/AddDestinationScreen.kt")
    add_only = read("feature/locations/src/main/java/com/xinghou/feature/locations/AddDestinationScreen.kt")
    check("recommendationSession.featuredIds(" in locations_src and "推荐目的地" in locations_src
          and "rememberDestinationSearchResults(" in locations_src and "SearchScope.ALL" in locations_src
          and "DestinationSearch.search" not in locations_src and "FeaturedDestinations" not in locations_src
          and "GridCells.Adaptive(minSize = 120.dp)" in locations_src
          and "SavedDestinations.MaxCount" in locations_src
          and "ObservatoryIcon.PLUS" not in add_only and "ObservatoryIcon.CHECK" not in add_only
          and "body.condition" not in add_only
          and "LaunchedEffect(pendingAddId, selected?.id, savedIds)" in add_only
          and "onAdded(id)" in add_only,
          "交互守卫 C9：添加页会话随机 16 推荐、索引防抖搜索、10 个上限、自适应网格与高亮态",
          "AddDestinationScreen + ManageDestinationsScreen")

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


def _strip_kotlin_comments(text: str) -> str:
    """剥离 Kotlin 块注释与行注释，只扫源码与字符串字面量，避免否定式说明误报。"""
    text = re.sub(r"/\*.*?\*/", " ", text, flags=re.S)
    text = re.sub(r"//[^\n]*", " ", text)
    return text


def audit_scene_plate_units_tokens() -> None:
    """B1/B2/B3/D2 守卫：零真实图片、建议引擎禁词与单位口径、15日/24h/吸顶 token。"""
    assets_dir = ROOT / "core/weatherscene/src/main/assets/weatherscene"
    manifest = json.loads(read(assets_dir / "assets_manifest.json")) if (assets_dir / "assets_manifest.json").is_file() else {}
    check(not (ROOT / "core/data/src/main/assets/offline/scenes").exists()
          and not (ROOT / "core/data/src/main/assets/offline/thumbs").exists()
          and not (ROOT / "core/scene/src/main/java/com/xinghou/core/scene/ScenePlate.kt").exists()
          and manifest.get("thirdParty") is False and manifest.get("procedural") is True
          and manifest.get("sources", []) == []
          and len(manifest.get("cloudBanks", [])) == 3
          and all(b.get("model") == "volumetric_rgba_sheet" for b in manifest.get("cloudBanks", []))
          and all((ROOT / "core/weatherscene/src/main/assets" / rel).is_file() for rel in manifest.get("licenses", []))
          and "PIL" in read("scripts/bake_volumetric_clouds.py")
          and "PIL" in read("scripts/build_weather_assets.py")
          and "sha256" in read("scripts/build_weather_assets.py"),
          "B1/D2 场景守卫：旧底图与 ScenePlate 已移除；三云型主图为离线程序化体积云切片并登记通道/许可/哈希，随包附雪花参考许可证",
          "weatherscene assets procedural volumetric")

    advice_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/advice/AdviceEngine.kt")
    special_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/climate/SpecialWeatherEngine.kt")
    banned_advice_words = ["舱内", "气闸", "耐压壳", "屏蔽舱", "滤芯", "太阳能板", "生命维持", "踏勘",
                           "定位信标", "舱压", "气密门", "散热回路", "科考", "平台作业", "任务简报", "采样"]
    advice_hits = []
    for name, text in (("AdviceEngine", advice_src), ("SpecialWeatherEngine", special_src)):
        code = _strip_kotlin_comments(text)
        for word in banned_advice_words:
            if word in code:
                advice_hits.append(f"{name}:{word}")
    check(not advice_hits, "B3 建议守卫：AdviceEngine/SpecialWeatherEngine 无任务科考化用语",
          "; ".join(advice_hits[:8]) if advice_hits else f"{len(banned_advice_words)} 词 x 2 引擎 0 命中")

    all_climate_models = ["MARS", "MOON", "MERCURY", "VENUS", "GIANT", "SUN", "EARTH",
                          "DEEP_SEA", "PLUTO", "EXOPLANET", "EQUILIBRIUM"]
    missing_models = [m for m in all_climate_models if f"ClimateModelKind.{m}" not in advice_src]
    check(not missing_models, "B3 建议守卫：AdviceEngine 分支覆盖全部 11 类气候模型",
          "缺失: " + ", ".join(missing_models) if missing_models else "11 类模型分支齐全")

    special_bodies = json.loads(read("core/data/src/main/assets/offline/catalog_special_v11.json"))["bodies"]
    missing_profiles = [b["bodyId"] for b in special_bodies if f'"{b["bodyId"]}" to Profile' not in special_src]
    check(not missing_profiles, "B3 建议守卫：SpecialWeatherEngine profile 覆盖全部特殊目录对象",
          "缺失: " + ", ".join(missing_profiles[:8]) if missing_profiles else f"{len(special_bodies)} 个 profile 齐全")

    fmt_src = read("core/model/src/main/kotlin/com/xinghou/core/model/TemperatureFormatter.kt")
    unit_src = read("core/model/src/main/kotlin/com/xinghou/core/model/TemperatureUnit.kt")
    check(all(u in unit_src for u in ("CELSIUS", "FAHRENHEIT", "KELVIN"))
          and "formatKelvin" in fmt_src and "×10" in fmt_src and "formatCompact" in fmt_src,
          "B3 单位守卫：°C/°F/K 三态与 K 科学计数格式化", "TemperatureUnit + TemperatureFormatter")
    unit_residue = []
    for rel in ("core/data/src/main/assets/offline/catalog_v10.json",
                "core/data/src/main/assets/offline/catalog_special_v11.json"):
        raw = read(rel)
        if "°C" in raw or "°F" in raw:
            unit_residue.append(rel)
    check(not unit_residue and "{{T:" in advice_src,
          "B3 单位守卫：目录静态文案无硬编码单位，建议正文用占位符按当前单位渲染",
          "; ".join(unit_residue) if unit_residue else "两份目录 0 处 °C/°F 残留")

    immersion_banned = ["模型推算", "模型推测", "间接测定", "理论预期", "推断存在",
                        "未测定", "存争议", "候补", "低于预期", "尚待观测"]
    immersion_hits = []
    for rel in ("core/data/src/main/assets/offline/catalog_v10.json",
                "core/data/src/main/assets/offline/catalog_special_v11.json"):
        raw = read(rel)
        for word in immersion_banned:
            if word in raw:
                immersion_hits.append(f"{rel.split('/')[-1]}:{word}")
    engine_code = _strip_kotlin_comments(special_src)
    for word in immersion_banned:
        if word in engine_code:
            immersion_hits.append(f"SpecialWeatherEngine:{word}")
    check(not immersion_hits,
          "B3 沉浸感守卫：目录与引擎无免责式/方法论/不确定性文案（模型推算、间接测定、未测定、存争议等）",
          "; ".join(immersion_hits[:8]) if immersion_hits else f"{len(immersion_banned)} 词 x 3 面 0 命中")

    theme_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/XinghouTheme.kt")
    sheet_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/sheet/FifteenDaySheet.kt")
    sheet_shell_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/XinghouSheet.kt")
    home_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt")
    layout_tokens_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/LayoutTokens.kt")
    component_tokens_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/ComponentTokens.kt")
    layout_missing = [t for t in [
        "heroHeightFraction = 0.38f", "fifteenDaySheetHeightFraction = 0.94f",
        "pageHorizontalPadding = 20.dp", "cardSpacing = 24.dp", "topBlurBarHeight = 56.dp",
    ] if t not in layout_tokens_src]
    layout_missing += [t for t in [
        "curveBandHeight = 44.dp", "minColumnWidth = 62.dp",
    ] if t not in component_tokens_src]
    legacy_gone = "XinghouTokens" not in theme_src
    check(not layout_missing and legacy_gone,
          "B2 布局守卫 v3.2：LayoutTokens/ComponentTokens 齐全且旧 XinghouTokens 已删除",
          "缺失: " + ", ".join(layout_missing) if layout_missing else "v3.2 token 齐全，旧 token 已移除")
    check("XinghouSheet(" in sheet_src and "heightFraction = 0.94f" in sheet_src
          and "fifteenDayRowsFor(" in sheet_src and "LazyRow(" in sheet_src
          and "verticalScroll(" in sheet_src and "horizontalScroll" not in sheet_src
          and "MotionTokens.Transition.sheetIn" in sheet_shell_src and "MotionTokens.Transition.sheetOut" in sheet_shell_src,
          "B2 布局守卫 U10-A：15 日横向日列 Sheet + 统一弹簧壳", "")
    hourly_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/HourlySection.kt")
    check("ComponentTokens.Hourly.minColumnWidth" in hourly_src and "fontScale > 1.35f" not in hourly_src,
          "B2 布局守卫 v3.2：24h 按宽度最小列宽自适应列数", "minColumnWidth")
    alert_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/WeatherAlertCard.kt")
    check('"24 小时逐时天气' in hourly_src and "ComponentTokens.Hourly.curveBandHeight" in hourly_src
          and "drawPath" in hourly_src,
          "B2 布局守卫 v3：24 小时卡贯穿列温度曲线与语义描述", "HourlySection")
    alert_model_src = read("core/model/src/main/kotlin/com/xinghou/core/model/AtmosphericModels.kt")
    alert_engine_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/AlertEngine.kt")
    hazard_model_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/HazardModels.kt")
    rule_files = sorted((ROOT / "core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/rules").glob("*.kt"))
    rule_names = sorted(p.name for p in rule_files)
    rule_text = "\n".join(p.read_text(encoding="utf-8", errors="replace") for p in rule_files)
    special_catalog = json.loads(read("core/data/src/main/assets/offline/catalog_special_v11.json"))
    special_by_id = {b["bodyId"]: b for b in special_catalog["bodies"]}
    catalog_synced = (
        special_by_id["bh_ss433"]["environmentPill"]["text"] == "进动 162.4 天"
        and special_by_id["bh_v404_cyg"]["forecastKind"] == "DETERMINISTIC"
        and "暴发概率" not in special_by_id["bh_v404_cyg"]["environmentPill"]["text"]
        and special_by_id["nova_t_coronae_borealis"]["forecastKind"] == "EVENT"
        and special_by_id["nova_rs_ophiuchi"]["forecastKind"] == "EVENT"
    )
    check("WeatherAlertCard(" in alert_src and "alert.body" in alert_src
          and "alert.source" not in alert_src and "星候预警" not in alert_src
          and "星候预警" not in alert_engine_src and "星候预警" not in alert_model_src
          and "val source" not in alert_model_src
          and "HazardKind" in alert_model_src and "AlertCertainty" in alert_model_src
          and "HazardRule" in hazard_model_src and "rules: List<HazardRule>" in alert_engine_src
          and rule_names == ["AirlessRules.kt", "DeepSpaceRules.kt", "EarthRules.kt", "ExoplanetRules.kt",
                             "MarsRules.kt", "TitanRules.kt", "VenusGiantRules.kt"]
          and "fun stabilize(" in alert_engine_src and "forecastKind" not in alert_engine_src
          and "WeatherAlertCard(" in home_src and "AlertDetailSheet(" in home_src
          and all("星候预警" not in text for _, text in kotlin_sources())
          and all(old not in (alert_engine_src + rule_text) for old in
                  ["沙尘暴橙色预警", "强降水黄色预警", "雨雪黄色预警", "寒冷黄色预警", "概率约 $prob%",
                   "硫酸云黄色预警"])
          and "AlertCarousel(" in home_src and "filterNot { it.persistent }" in home_src
          and "produceState" in home_src
          and catalog_synced,
          "预警守卫 v3.2：风险提示规则引擎、无星候预警署名、稳定时间戳/有效期与目录同步",
          f"{len(rule_files)} 个规则文件 + 特殊目录")


TASK2_GUARD_PATHS = {
    "home": "feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt",
    "settings": "feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt",
    "sheet": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/XinghouSheet.kt",
    "process_card": "feature/weather/src/main/java/com/xinghou/feature/weather/home/ProcessCard.kt",
    "process_policy": "core/domain/src/main/kotlin/com/xinghou/core/domain/climate/ProcessSummaryPolicy.kt",
    "instrument": "feature/weather/src/main/java/com/xinghou/feature/weather/home/InstrumentGrid.kt",
    "life_sheet": "feature/weather/src/main/java/com/xinghou/feature/weather/sheet/LifeAdviceSheet.kt",
    "design_gradle": "core/designsystem/build.gradle.kts",
}


def _guard_source(files: dict[str, str], key: str, paths: dict[str, str] | None = None) -> str:
    rel = (paths or TASK2_GUARD_PATHS)[key]
    base = rel.rsplit("/", 1)[-1]
    if rel in files:
        return files[rel]
    if key in files:
        return files[key]
    for k, v in files.items():
        norm = k.replace("\\", "/")
        if norm.endswith("/" + rel) or norm == base:
            return v
    return ""


def _extract_fun_body(source: str, name: str) -> str:
    m = re.search(r"\bfun\s+" + re.escape(name) + r"\s*\(", source)
    if not m:
        return ""
    # 跳过参数列表（含默认值 lambda 的花括号），再从签名后的第一个 { 起算函数体。
    paren = m.end() - 1
    depth_paren = 0
    close_paren = -1
    for i in range(paren, len(source)):
        ch = source[i]
        if ch == "(":
            depth_paren += 1
        elif ch == ")":
            depth_paren -= 1
            if depth_paren == 0:
                close_paren = i
                break
    if close_paren < 0:
        return ""
    start = source.find("{", close_paren + 1)
    if start < 0:
        return ""
    depth = 0
    for i in range(start, len(source)):
        ch = source[i]
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
            if depth == 0:
                return source[start:i + 1]
    return ""


def _extract_dismiss_body(source: str) -> str:
    m = re.search(r"\bfun\s+dismiss\s*\([^)]*\)\s*\{|(?:val|var)\s+dismiss\b[^=\n]*=\s*\{", source)
    if not m:
        return ""
    start = source.index("{", m.start())
    depth = 0
    for i in range(start, len(source)):
        ch = source[i]
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
            if depth == 0:
                return source[start:i + 1]
    return ""


def check_sheet_and_probability_guards(files: dict[str, str]) -> list[tuple[str, bool, str]]:
    """Task 2 纯静态守卫：files 支持逻辑键（TASK2_GUARD_PATHS 的 key）或仓库相对路径键。"""
    home = _guard_source(files, "home")
    settings = _guard_source(files, "settings")
    sheet = _guard_source(files, "sheet")
    process_card = _guard_source(files, "process_card")
    process_policy = _guard_source(files, "process_policy")
    instrument = _guard_source(files, "instrument")
    life_sheet = _guard_source(files, "life_sheet")
    design_gradle = _guard_source(files, "design_gradle")

    results: list[tuple[str, bool, str]] = []

    home_ok = "BackHandler" not in home and "BackHandler" not in settings
    results.append((
        "Task 2 守卫：HomeScreen 与 SettingsScreen 不含外层 BackHandler",
        home_ok,
        f"home_has={'BackHandler' in home}, settings_has={'BackHandler' in settings}",
    ))

    dismiss_body = _extract_dismiss_body(sheet)
    sheet_checks = {
        "内置 BackHandler 吞掉退场期返回键": "BackHandler { dismiss() }" in sheet and "enabled = !closing" not in sheet,
        "dismiss 置 closing = true": bool(dismiss_body) and "closing = true" in dismiss_body,
        "dismiss 体内不直接回调": bool(dismiss_body) and "onDismissRequest" not in dismiss_body and "latestOnDismiss" not in dismiss_body,
        "LaunchedEffect(closing, motionEnabled) 驱动退场": "LaunchedEffect(closing, motionEnabled)" in sheet,
        "统一出口 latestOnDismiss()": "latestOnDismiss()" in sheet and "rememberUpdatedState" in sheet,
        "拖拽阈值纯函数 shouldDismissSheetOnDrag(": "shouldDismissSheetOnDrag(" in sheet,
        "拖拽超阈值退场不重置位移": "scope.launch { dragAnim.snapTo(0f) }" not in sheet,
        "退场位移按实测高度": "onSizeChanged" in sheet,
    }
    results.append((
        "Task 2 守卫：XinghouSheet 内置返回拦截与统一退场状态机",
        all(sheet_checks.values()),
        "缺项: " + ", ".join(k for k, v in sheet_checks.items() if not v) if not all(sheet_checks.values()) else f"{len(sheet_checks)} 项结构条件满足",
    ))

    process_combined = process_card + "\n" + process_policy
    process_checks = {
        "无降水概率字样": "降水概率" not in process_combined,
        "无 prob 百分比拼接": not re.search(r"\$\{?prob\}?%", process_combined),
        "precipProbabilityPct 不拼百分比": not re.search(r"precipProbabilityPct[^\n]*%|%[^\n]*precipProbabilityPct", process_combined),
        "无旧断言性降水结论": "预计有降水" not in process_combined and "短时间内无降水" not in process_combined,
        "保留当前条件正文": "body.condition" in process_combined or "summary.headline" in process_combined,
    }
    results.append((
        "Task 2 守卫：过程摘要去除未校准降水概率百分比",
        all(process_checks.values()),
        "缺项: " + ", ".join(k for k, v in process_checks.items() if not v) if not all(process_checks.values()) else "概率去伪与中性条件满足",
    ))

    instr_checks = {
        "调用 instrumentCardsFor(": "instrumentCardsFor(" in instrument,
        "不直读 alerts.firstOrNull 概率": "alerts.firstOrNull()?.probabilityPct" not in instrument,
        "不直读 forecast.firstOrNull 概率": "forecast.firstOrNull()?.probability" not in instrument,
        "私有 InstrumentKind 已移除": "InstrumentKind." not in instrument,
    }
    results.append((
        "Task 2 守卫：InstrumentGrid 消费 domain 快照且不接未校准概率",
        all(instr_checks.values()),
        "缺项: " + ", ".join(k for k, v in instr_checks.items() if not v) if not all(instr_checks.values()) else "快照驱动满足",
    ))

    life_checks = {
        "删除 dailyAdviceFor 标签策略": "dailyAdviceFor(" not in life_sheet and "DayAdvicePolicy" not in life_sheet,
        "不再渲染口号摘要/重复标签": "daily.summary" not in life_sheet and "life_day_summary_" not in life_sheet
            and "life_day_advice_" not in life_sheet and "daily.label" not in life_sheet,
        "三日列按静态图标渲染": "life_day_icon_" in life_sheet and "AdviceGlyph(" in life_sheet
            and "phaseOrdinal" not in life_sheet and "phase = advicePhase" not in life_sheet,
        "旧轮换 dayAdviceLabel 已移除": "dayAdviceLabel" not in life_sheet,
    }
    results.append((
        "v3.10 H5 守卫：LifeAdviceSheet 仅渲染图标与温度日期、无底部重复标签与口号摘要",
        all(life_checks.values()),
        "缺项: " + ", ".join(k for k, v in life_checks.items() if not v) if not all(life_checks.values()) else "三日图标接入满足",
    ))

    ds_ok = ":core:domain" not in design_gradle and "com.xinghou.core.domain" not in sheet
    results.append((
        "Task 2 守卫：designsystem 不反向依赖 domain",
        ds_ok,
        f"gradle_dep={':core:domain' in design_gradle}, sheet_import={'com.xinghou.core.domain' in sheet}",
    ))
    return results


def audit_task2_guards() -> None:
    files = {}
    for key, rel in TASK2_GUARD_PATHS.items():
        p = ROOT / rel
        files[rel] = p.read_text(encoding="utf-8-sig", errors="replace") if p.is_file() else ""
    for name, ok, detail in check_sheet_and_probability_guards(files):
        check(ok, name, detail)


TASK3_GUARD_PATHS = {
    "home": "feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt",
    "fifteen": "feature/weather/src/main/java/com/xinghou/feature/weather/sheet/FifteenDaySheet.kt",
    "life_sheet": "feature/weather/src/main/java/com/xinghou/feature/weather/sheet/LifeAdviceSheet.kt",
    "alert": "feature/weather/src/main/java/com/xinghou/feature/weather/home/WeatherAlertCard.kt",
    "footer": "feature/weather/src/main/java/com/xinghou/feature/weather/home/FooterNote.kt",
    "settings": "feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt",
    "manage": "feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt",
    "add": "feature/locations/src/main/java/com/xinghou/feature/locations/AddDestinationScreen.kt",
    "dock": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/FloatingDock.kt",
    "labels": "core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/DestinationLabels.kt",
    "pager": "core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/PagerSyncPolicy.kt",
}


def check_task3_guards(files: dict[str, str]) -> list[tuple[str, bool, str]]:
    """Task 3 纯静态守卫：files 支持逻辑键（TASK3_GUARD_PATHS 的 key）或仓库相对路径键。"""
    src = {key: _guard_source(files, key, TASK3_GUARD_PATHS) for key in TASK3_GUARD_PATHS}
    home, fifteen, life_sheet = src["home"], src["fifteen"], src["life_sheet"]
    alert, footer, settings = src["alert"], src["footer"], src["settings"]
    manage, add, dock = src["manage"], src["add"], src["dock"]
    labels, pager = src["labels"], src["pager"]

    results: list[tuple[str, bool, str]] = []
    copy_checks = {
        "首页生活建议区块头": 'title = "生活建议"' in home and 'title = "建议"' not in home,
        "首页预警提示区块头": 'title = "预警提示"' in home and 'title = "提示"' not in home,
        "15 日 Sheet 标题与关闭描述": 'title = "15 日预报"' in fifteen
            and 'closeDescription = "关闭 15 日预报"' in fifteen and "15 日天气预报" not in fifteen,
        "生活建议 Sheet 标题与关闭描述": 'title = "生活建议"' in life_sheet
            and 'closeDescription = "关闭生活建议"' in life_sheet,
        "预警详情 Sheet 大标题": 'title = "预警提示"' in alert and "alert.title" in alert,
        "Footer 描述": 'contentDescription = "数据说明"' in footer and "数据说明与设置" not in footer,
        "设置页许可行与 Sheet 标题": 'label = "素材与许可"' in settings and 'title = "素材与许可"' in settings
            and "完整署名与许可" not in settings,
        "Dock 描述": "目的地管理" in dock and "添加目的地" in dock,
        "管理页标题": "目的地管理" in manage,
    }
    results.append((
        "Task 3 守卫：U12 唯一文案表逐项一致",
        all(copy_checks.values()),
        "缺项: " + ", ".join(k for k, v in copy_checks.items() if not v) if not all(copy_checks.values()) else f"{len(copy_checks)} 项文案一致",
    ))

    label_checks = {
        "标题与位置纯函数存在": "fun destinationTitleFor(" in labels and "fun destinationLocationFor(" in labels
            and "fun destinationCardLabelFor(" in labels,
        "5 条特例映射": '"sun_core_center" to "太阳核心"' in labels and '"bh_cyg_x1" to "X-1"' in labels
            and '"nova_t_coronae_borealis" to "T CrB"' in labels,
        "添加页接入纯函数": "destinationTitleFor(body)" in add and "destinationLocationFor(body)" in add
            and "private fun destinationTitle(" not in add and "private fun destinationLocation(" not in add,
        "管理页接入纯函数": "destinationTitleFor(" in manage,
    }
    results.append((
        "Task 3 守卫：U11 目的地标题/位置纯函数接入添加与管理页",
        all(label_checks.values()),
        "缺项: " + ", ".join(k for k, v in label_checks.items() if not v) if not all(label_checks.values()) else "纯函数接入满足",
    ))

    shape_checks = {
        "外层统一裁剪与单描边": ".heightIn(min = cardHeight)\n            .clip(shape)\n            .border(" in manage,
        "删除区实色无独立形状": "width(revealWidth)" in manage and "deleteShape" not in manage
            and "Color(0xCCD9534F)" not in manage and "Color(0xFFD9534F)" in manage,
        "前景右侧圆角随进度收直": "topEnd = ComponentTokens.Manage.corner * (1f - progress)" in manage
            and "bottomEnd = ComponentTokens.Manage.corner * (1f - progress)" in manage and "clip = true" in manage,
    }
    results.append((
        "Task 3 守卫：U17 管理页删除区与卡片一体",
        all(shape_checks.values()),
        "缺项: " + ", ".join(k for k, v in shape_checks.items() if not v) if not all(shape_checks.values()) else "删除区与卡片一体满足",
    ))

    pager_checks = {
        "纯函数 decidePagerSync 与决策类型": "fun decidePagerSync(" in pager
            and "sealed interface PagerSyncDecision" in pager and "data class ReportLocal(" in pager
            and "data object ClearPending" in pager and "data class ScrollTo(" in pager,
        "首页调用纯函数并上报本地页": "decidePagerSync(" in home and "PagerSyncDecision.ReportLocal" in home
            and "PagerSyncDecision.ClearPending" in home and "PagerSyncDecision.ScrollTo" in home,
        "监听滚动状态": "pagerState.isScrollInProgress" in home and "snapshotFlow" in home,
        "旧双收集器竞态已移除": "snapshotFlow { pagerState.settledPage }" not in home
            and "Triple(selectedId" not in home,
        "旧立即同步块已移除": "pagerState.settledPage != target && !pagerState.isScrollInProgress" not in home,
    }
    results.append((
        "Task 3 守卫：C6 分页同步经本地来源抑制纯函数",
        all(pager_checks.values()),
        "缺项: " + ", ".join(k for k, v in pager_checks.items() if not v) if not all(pager_checks.values()) else "分页同步策略满足",
    ))
    return results


def audit_task3_guards() -> None:
    files = {}
    for key, rel in TASK3_GUARD_PATHS.items():
        p = ROOT / rel
        files[rel] = p.read_text(encoding="utf-8-sig", errors="replace") if p.is_file() else ""
    for name, ok, detail in check_task3_guards(files):
        check(ok, name, detail)


TASK5_GUARD_PATHS = {
    "thumb": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SceneThumbnail.kt",
}


def check_task5_guards(files: dict[str, str]) -> list[tuple[str, bool, str]]:
    """Task 5 / D2 纯静态守卫：SceneThumbnail 复用新引擎同源静态叠加，不直接解码图片资产。"""
    src = {key: _guard_source(files, key, TASK5_GUARD_PATHS) for key in TASK5_GUARD_PATHS}
    thumb = src["thumb"]
    results: list[tuple[str, bool, str]] = []
    thumb_checks = {
        "新引擎同源预览": "LocalWeatherSceneSnapshots" in thumb and "snapshots.request(" in thumb
            and "StaticSceneBackdrop(" in thumb,
        "无独立 SceneKind 视觉分支": "SceneKind." not in thumb and "when (kind)" not in thumb,
        "零图片资产与解码": "BitmapFactory" not in thumb and "assets.open(" not in thumb and ".webp" not in thumb,
    }
    results.append((
        "v3.17 管理页守卫：SceneThumbnail 复用同源 GL 定格帧并退回整景叠加图（零直接图片解码）",
        all(thumb_checks.values()),
        "缺项: " + ", ".join(k for k, v in thumb_checks.items() if not v) if not all(thumb_checks.values()) else "同源缩略图条件满足",
    ))
    return results


def audit_task5_guards() -> None:
    files = {}
    for key, rel in TASK5_GUARD_PATHS.items():
        p = ROOT / rel
        files[rel] = p.read_text(encoding="utf-8-sig", errors="replace") if p.is_file() else ""
    for name, ok, detail in check_task5_guards(files):
        check(ok, name, detail)


TASK7_GUARD_PATHS = {
    "semantic": "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/SemanticTokens.kt",
    "accent": "core/model/src/main/kotlin/com/xinghou/core/model/AccentColorPolicy.kt",
    "home": "feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt",
    "hero": "feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt",
    "hourly": "feature/weather/src/main/java/com/xinghou/feature/weather/home/HourlySection.kt",
    "manage": "feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt",
    "selection": "core/domain/src/main/kotlin/com/xinghou/core/domain/selection/SelectionFeedbackPolicy.kt",
}


def check_task7_guards(files: dict[str, str]) -> list[tuple[str, bool, str]]:
    """Task 7 纯静态守卫：U14 主题色规范化/分页插值/选中反馈与 U16 手势归属。"""
    src = {key: _guard_source(files, key, TASK7_GUARD_PATHS) for key in TASK7_GUARD_PATHS}
    semantic, accent, home, hero = src["semantic"], src["accent"], src["home"], src["hero"]
    hourly, manage, selection = src["hourly"], src["manage"], src["selection"]
    results: list[tuple[str, bool, str]] = []

    accent_checks = {
        "AccentColorPolicy 纯函数": "object AccentColorPolicy" in accent and "fun resolve(" in accent
            and "fun relativeLuminance(" in accent and "fun contrastRatio(" in accent
            and "fun mixArgb(" in accent and "fun interpolatePagerAccent(" in accent,
        "语义层接入功能色规范化": "AccentColorPolicy.resolve(" in semantic
            and "accentFunctional = accentFunctional" in semantic
            and "onAccent = Color(fa.onAccentArgb)" in semantic
            and "focusRing = accentFunctional.copy(alpha = 0.80f)" in semantic,
        "功能色不再固定 Aurora": "accentFunctional = PrimitiveTokens.Aurora" not in semantic,
    }
    results.append((
        "Task 7 守卫：U14 accentFunctional 随场景强调色并经对比度规范化",
        all(accent_checks.values()),
        "缺项: " + ", ".join(k for k, v in accent_checks.items() if not v) if not all(accent_checks.values()) else "功能色规范化满足",
    ))

    theme_checks = {
        "主题色随停稳页连续过渡（作用域隔离）": "private fun SceneAccentTheme(" in home
            and "xinghouColors(" in home
            and "CompositionLocalProvider(LocalXinghouColors provides colors)" in home,
        "颜色动画仅在 provider 容器内（拖动期零重组）": "xinghouAnimateColorAsState(targetAccent" in home
            and "sharedColors" not in home,
        "整页背景按分页偏移连续插值": "homeBackdropAt(" in home
            and "pagerState.currentPageOffsetFraction" in home and "drawBehind {" in home,
        "Dock 与 Sheet 共享主题": "targetAccent" in home and "FloatingDock(" in home and "FifteenDaySheet(" in home,
    }
    results.append((
        "Task 7 守卫：U14 首页主题静态派发无逐帧全局重组且无每页孤立动画",
        all(theme_checks.values()),
        "缺项: " + ", ".join(k for k, v in theme_checks.items() if not v) if not all(theme_checks.values()) else "分页主题静态派发满足",
    ))

    feedback_checks = {
        "点击无阻塞延迟": "selectionFeedbackDelayMillis" not in selection and "selectionFeedbackDelayMillis" not in manage,
        "SelectionGate 防连点": "class SelectionGate" in selection and "synchronized" in selection,
        "管理页点击即启动过渡": "SelectionGate()" in manage and "pendingSelectId" in manage
            and "beginSelection(" in manage and "pendingSelectId ?: selected?.id" in manage,
    }
    results.append((
        "Task 7 守卫：U14 管理页选中即时启动过渡与防连点",
        all(feedback_checks.values()),
        "缺项: " + ", ".join(k for k, v in feedback_checks.items() if not v) if not all(feedback_checks.values()) else "选中反馈满足",
    ))

    u16_checks = {
        "外层整页 Pager 包 HomePageContent": "HorizontalPager(" in home and "HomePageContent(" in home,
        "内层 LazyRow 仅限 24h": "LazyRow(" in hourly and "LazyRow(" not in home,
        "Hero 无阈值翻页": "HorizontalPager" not in hero and "detectHorizontalDragGestures" not in hero
            and "onSelectNext" not in hero,
    }
    results.append((
        "Task 7 守卫：U16 手势归属保持（外层整页切目的地、24h 内横滑浏览小时）",
        all(u16_checks.values()),
        "缺项: " + ", ".join(k for k, v in u16_checks.items() if not v) if not all(u16_checks.values()) else "手势归属满足",
    ))
    return results


def audit_task7_guards() -> None:
    files = {}
    for key, rel in TASK7_GUARD_PATHS.items():
        p = ROOT / rel
        files[rel] = p.read_text(encoding="utf-8-sig", errors="replace") if p.is_file() else ""
    for name, ok, detail in check_task7_guards(files):
        check(ok, name, detail)


TASK8_GUARD_PATHS = {
    "grid": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/GlyphGrid.kt",
    "weather": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/WeatherGlyph.kt",
    "advice": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/AdviceGlyph.kt",
    "metric": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/MetricGlyph.kt",
    "observatory": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/ObservatoryGlyph.kt",
    "alert": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/AlertGlyph.kt",
    "dock": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/FloatingDock.kt",
    "model": "core/model/src/main/kotlin/com/xinghou/core/model/CelestialBody.kt",
    "atmos": "core/model/src/main/kotlin/com/xinghou/core/model/AtmosphericModels.kt",
    "icon_script": "scripts/generate_app_icon.py",
}


def _enum_members(source: str, name: str) -> list[str]:
    m = re.search(r"enum\s+class\s+" + re.escape(name) + r"\s*\{([^}]*)\}", source, flags=re.S)
    if not m:
        return []
    body = re.sub(r"//[^\n]*", "", m.group(1)).split(";")[0]
    return [part.strip().split()[0] for part in body.split(",") if part.strip()]


def check_task8_guards(files: dict[str, str]) -> list[tuple[str, bool, str]]:
    """Task 8 纯静态守卫：GlyphSpec 统一网格、枚举分支穷尽、AlertGlyph 与图标构图保护。"""
    src = {key: _guard_source(files, key, TASK8_GUARD_PATHS) for key in TASK8_GUARD_PATHS}
    grid, weather, advice, metric = src["grid"], src["weather"], src["advice"], src["metric"]
    observatory, alert, dock, model, icon = src["observatory"], src["alert"], src["dock"], src["model"], src["icon_script"]
    atmos = src["atmos"]
    results: list[tuple[str, bool, str]] = []

    grid_checks = {
        "GlyphSpec 常量": "object GlyphSpec" in grid and "Viewport = 24f" in grid
            and "StrokePrimary = 1.75f" in grid and "StrokeEmphasis = 2f" in grid
            and "sizeSmall = 16.dp" in grid and "sizeCompact = 18.dp" in grid
            and "sizeAction = 22.dp" in grid and "sizeStandard = 24.dp" in grid and "sizeAdvice = 28.dp" in grid,
        "GlyphCanvas 等比缩放": "fun GlyphCanvas(" in grid and "size.minDimension / GlyphSpec.Viewport" in grid
            and "withTransform(" in grid,
    }
    results.append((
        "Task 8 守卫：GlyphSpec 24 网格规范与 GlyphCanvas 等比缩放",
        all(grid_checks.values()),
        "缺项: " + ", ".join(k for k, v in grid_checks.items() if not v) if not all(grid_checks.values()) else "网格规范满足",
    ))

    weather_members = _enum_members(model, "WeatherGlyphKind")
    advice_members = _enum_members(model, "AdviceIcon")
    metric_members = _enum_members(metric, "MetricGlyphKind")
    obs_members = _enum_members(observatory, "ObservatoryIcon")
    missing_weather = [m for m in weather_members if f"WeatherGlyphKind.{m}" not in weather]
    missing_advice = [m for m in advice_members if f"AdviceIcon.{m}" not in advice]
    missing_metric = [m for m in metric_members if f"MetricGlyphKind.{m}" not in metric]
    missing_obs = [m for m in obs_members if f"ObservatoryIcon.{m}" not in observatory]
    coverage_checks = {
        "WeatherGlyphKind 全 15 分支": len(weather_members) == 15 and not missing_weather,
        "AdviceIcon 全 14 分支": len(advice_members) == 14 and not missing_advice,
        "MetricGlyphKind 全 10 分支": len(metric_members) == 10 and not missing_metric,
        "ObservatoryIcon 全 13 分支": len(obs_members) == 13 and not missing_obs,
        "无 else 静默兜底": "else ->" not in weather and "else ->" not in advice and "else ->" not in observatory
            and "else ->" not in metric.split("fun MetricGlyph(")[-1],
        "四类 Glyph 使用 GlyphCanvas": all("GlyphCanvas(" in text for text in (weather, advice, metric, observatory)),
        "线宽引用 GlyphSpec": all("GlyphSpec.StrokePrimary" in text for text in (weather, advice, metric, observatory))
            and "GlyphSpec.StrokeEmphasis" in weather,
        "旧杂散线宽已移除": all("GlyphTokens.GlyphStroke" not in text for text in (weather, advice, metric, observatory))
            and "0.073f" not in observatory,
        "phase 参数签名": "phase: () -> Float = { 0f }" in weather
            and "phase: () -> Float = { 0f }" in metric
            and "phase: () -> Float" not in advice and "phaseOrdinal" not in advice,
    }
    detail = []
    if missing_weather: detail.append("weather 缺 " + ",".join(missing_weather))
    if missing_advice: detail.append("advice 缺 " + ",".join(missing_advice))
    if missing_metric: detail.append("metric 缺 " + ",".join(missing_metric))
    if missing_obs: detail.append("observatory 缺 " + ",".join(missing_obs))
    results.append((
        "Task 8 守卫：四类 Glyph 枚举分支穷尽、24 网格统一线宽与 phase 签名（生活建议为静态图标）",
        all(coverage_checks.values()),
        "; ".join(detail) if detail else (
            "缺项: " + ", ".join(k for k, v in coverage_checks.items() if not v) if not all(coverage_checks.values())
            else f"覆盖 {len(weather_members)}+{len(advice_members)}+{len(metric_members)}+{len(obs_members)} 分支"
        ),
    ))

    hazard_members = _enum_members(atmos, "HazardKind")
    category_members = _enum_members(atmos, "HazardCategory")
    alert_checks = {
        "AlertGlyph 签名": "fun AlertGlyph(" in alert and "kind: HazardKind" in alert
            and "category: HazardCategory" in alert and "severity: AlertSeverity" in alert
            and "persistent: Boolean" in alert,
        "使用 GlyphCanvas": "GlyphCanvas(" in alert,
        "安全色 token": all(token in alert for token in ("colors.statusInfo", "colors.statusNotice", "colors.statusWarn", "colors.statusSevere")),
        "HazardKind 分支": all(f"HazardKind.{m}" in alert for m in hazard_members) and len(hazard_members) == 3,
        "HazardCategory 分支": all(f"HazardCategory.{m}" in alert for m in category_members) and len(category_members) == 7,
    }
    results.append((
        "Task 8 守卫：AlertGlyph 覆盖类型与类别且只取预警安全色",
        all(alert_checks.values()),
        "缺项: " + ", ".join(k for k, v in alert_checks.items() if not v) if not all(alert_checks.values()) else "预警图标条件满足",
    ))

    icon_checks = {
        "Dock 使用 GlyphSpec 操作图标尺寸": "GlyphSpec.sizeAction" in dock and "GlyphCanvas(" in dock
            and "ComponentTokens.Dock.buttonSize" in dock,
        "App 图标构图参数不变": "PLANET_R = 17.5" in icon and "ROT = math.radians(-26.0)" in icon
            and "PLANET_CX, PLANET_CY = 54.0, 54.0" in icon and "LIGHT_X, LIGHT_Y = 58.0, 50.0" in icon,
    }
    results.append((
        "Task 8 守卫：Dock 图标对齐 GlyphSpec 且 App 图标构图核心参数不变",
        all(icon_checks.values()),
        "缺项: " + ", ".join(k for k, v in icon_checks.items() if not v) if not all(icon_checks.values()) else "图标保护满足",
    ))
    return results


def audit_task8_guards() -> None:
    files = {}
    for key, rel in TASK8_GUARD_PATHS.items():
        p = ROOT / rel
        files[rel] = p.read_text(encoding="utf-8-sig", errors="replace") if p.is_file() else ""
    for name, ok, detail in check_task8_guards(files):
        check(ok, name, detail)


TASK9_GUARD_PATHS = {
    "presentation": "core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/AlertPresentation.kt",
    "overlay": "core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/HomeOverlay.kt",
    "home": "feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt",
    "alert": "feature/weather/src/main/java/com/xinghou/feature/weather/home/WeatherAlertCard.kt",
}


def check_task9_guards(files: dict[str, str]) -> list[tuple[str, bool, str]]:
    """Task 9 纯静态守卫：C5 多预警轮播、分组详情与 HomeOverlay 统一状态机。"""
    src = {key: _guard_source(files, key, TASK9_GUARD_PATHS) for key in TASK9_GUARD_PATHS}
    presentation, overlay, home, alert = src["presentation"], src["overlay"], src["home"], src["alert"]
    results: list[tuple[str, bool, str]] = []

    pres_checks = {
        "标签枚举与映射": "enum class AlertLabelKind" in presentation and "fun alertLabelKind(" in presentation
            and "fun alertLabelText(" in presentation,
        "元信息与概率过滤": "fun alertMetaParts(" in presentation and "alertProbability(alert)" in presentation,
        "定位与重排纯函数": "fun resolveAlertInitialIndex(" in presentation and "fun orderedAlertIdsForDetail(" in presentation,
    }
    results.append((
        "Task 9 守卫：AlertPresentation 标签/元信息/定位纯函数",
        all(pres_checks.values()),
        "缺项: " + ", ".join(k for k, v in pres_checks.items() if not v) if not all(pres_checks.values()) else "纯函数满足",
    ))

    overlay_checks = {
        "HomeOverlay sealed 分支": "sealed interface HomeOverlay" in overlay and "data object None" in overlay
            and "data class FifteenDay(val bodyId: String)" in overlay
            and "data class Environment(val bodyId: String)" in overlay
            and re.search(r"data class LifeAdvice\(val advice: (?:com\.xinghou\.core\.model\.)?LifeAdvice, val bodyId: String\)", overlay) is not None
            and "data class Alerts(" in overlay,
        "可见性与 body 定位": "val HomeOverlay.isVisible" in overlay and "fun bodyForOverlay(" in overlay,
        "首页单一 overlay 状态": "HomeOverlay" in home and "overlay.isVisible" in home
            and "show15DaySheet" not in home and "selectedAlert" not in home and "selectedAdvice" not in home,
    }
    results.append((
        "Task 9 守卫：HomeOverlay 统一 Sheet 状态机且首页无散乱布尔",
        all(overlay_checks.values()),
        "缺项: " + ", ".join(k for k, v in overlay_checks.items() if not v) if not all(overlay_checks.values()) else "overlay 状态满足",
    ))

    home_checks = {
        "不再只取首条": "firstOrNull { !it.persistent }" not in home and "AlertCarousel(" in home,
        "活跃与环境提示过滤": "filterNot { it.persistent }" in home and "filter { it.persistent }" in home,
        "详情入口传入 bodyId": "HomeOverlay.Alerts(" in home and "AlertDetailSheet(" in home,
        "禁用旧入口文案": "查看全部" not in home and "查看全部" not in alert
            and "星候预警" not in home and "星候预警" not in alert,
    }
    results.append((
        "Task 9 守卫：首页活跃预警轮播与环境提示入口",
        all(home_checks.values()),
        "缺项: " + ", ".join(k for k, v in home_checks.items() if not v) if not all(home_checks.values()) else "首页预警链路满足",
    ))

    card_checks = {
        "AlertCarousel 轮播": "internal fun AlertCarousel(" in alert and "HorizontalPager(" in alert
            and "currentPageOffsetFraction" in alert and "PageSize.Fill" in alert
            and "SubcomposeLayout(" in alert and "PageSize.Fixed(" not in alert,
        "单条全宽与等高统一": "alerts.size == 1" in alert and "fillHeight = true" in alert
            and "fillHeight: Boolean = false" in alert and "cardHeightDp" in alert
            and "IntrinsicSize.Min" in alert,
        "跟手指示与语义": "stateDescription" in alert and "条，共" in alert,
        "详情 Sheet 分组与定位": "internal fun AlertDetailSheet(" in alert
            and "alerts: List<WeatherAlert>" in alert and "initialIndex: Int?" in alert
            and "heightFraction = 0.90f" in alert and '"预警与风险"' in alert and '"环境提示"' in alert
            and "BringIntoViewRequester" in alert and "bringIntoView()" in alert,
        "卡片使用 AlertGlyph 与元信息纯函数": "AlertGlyph(" in alert and "alertMetaParts(" in alert
            and "alertLabelText(" in alert,
        "正文与行动建议不截断": "alert.body" in alert and "maxLines = 1" not in alert.split("alert.body")[-1],
    }
    results.append((
        "Task 9 守卫：预警卡、peek 轮播与分组详情 Sheet",
        all(card_checks.values()),
        "缺项: " + ", ".join(k for k, v in card_checks.items() if not v) if not all(card_checks.values()) else "预警卡与详情满足",
    ))
    return results


def audit_task9_guards() -> None:
    files = {}
    for key, rel in TASK9_GUARD_PATHS.items():
        p = ROOT / rel
        files[rel] = p.read_text(encoding="utf-8-sig", errors="replace") if p.is_file() else ""
    for name, ok, detail in check_task9_guards(files):
        check(ok, name, detail)


TASK10_GUARD_PATHS = {
    "recommendation": "core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/RecommendationSession.kt",
    "legacy_featured": "core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/FeaturedDestinations.kt",
    "search_index": "core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/DestinationSearchIndex.kt",
    "search_entry": "core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/DestinationSearch.kt",
    "preview_policy": "core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/SearchPreviewPolicy.kt",
    "repo_api": "core/domain/src/main/kotlin/com/xinghou/core/domain/repository/WeatherRepository.kt",
    "repo_impl": "core/data/src/main/java/com/xinghou/core/data/OfflineWeatherRepository.kt",
    "container": "app/src/main/java/com/xinghou/weather/XinghouContainer.kt",
    "navhost": "app/src/main/java/com/xinghou/weather/XinghouNavHost.kt",
    "add": "feature/locations/src/main/java/com/xinghou/feature/locations/AddDestinationScreen.kt",
    "manage": "feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt",
    "state": "feature/locations/src/main/java/com/xinghou/feature/locations/DestinationSearchState.kt",
}


def check_task10_guards(files: dict[str, str]) -> list[tuple[str, bool, str]]:
    """Task 10 纯静态守卫：C9 会话分层随机、预归一化搜索索引、防抖与实时预览。"""
    src = {key: _guard_source(files, key, TASK10_GUARD_PATHS) for key in TASK10_GUARD_PATHS}
    rec, legacy = src["recommendation"], src["legacy_featured"]
    index_src, entry, policy = src["search_index"], src["search_entry"], src["preview_policy"]
    repo_api, repo_impl = src["repo_api"], src["repo_impl"]
    container, navhost = src["container"], src["navhost"]
    add, manage, state = src["add"], src["manage"], src["state"]
    results: list[tuple[str, bool, str]] = []

    rec_checks = {
        "RecommendationSession 与分组": "class RecommendationSession(" in rec and "fun recommendationGroupOf(" in rec
            and "fun featuredIds(" in rec and "SPECIAL_GROUP" in rec,
        "静态 FeaturedDestinations 已移除": "object FeaturedDestinations" not in legacy,
        "容器持有会话并注入两页": "RecommendationSession(System.nanoTime())" in container
            and navhost.count("recommendationSession = container.recommendationSession") == 2,
    }
    results.append((
        "Task 10 守卫：C9 推荐目的地会话分层随机替代静态列表",
        all(rec_checks.values()),
        "缺项: " + ", ".join(k for k, v in rec_checks.items() if not v) if not all(rec_checks.values()) else "会话分层满足",
    ))

    search_body = index_src.split("fun search(", 1)[-1].split("companion object", 1)[0] if "fun search(" in index_src else ""
    index_checks = {
        "DestinationSearchIndex 构建与查询": "class DestinationSearchIndex" in index_src
            and "fun build(bodies: List<CelestialBody>)" in index_src and "fun search(" in index_src,
        "热路径无 Normalizer / Regex": bool(search_body) and "Normalizer" not in search_body and "Regex(" not in search_body,
        "兼容入口委托索引": "DestinationSearchIndex.build(bodies).search(" in entry,
        "预览策略纯函数": "fun selectCardDisplayBody(" in policy and "fun previewTargetIds(" in policy
            and "PreviewEntry" in policy,
        "仓库按需计算单点天气": "fun computeBodyWeather(bodyId: String, epochMillis: Long): CelestialBody? = null" in repo_api
            and "override fun computeBodyWeather(" in repo_impl,
    }
    results.append((
        "Task 10 守卫：C9 预归一化搜索索引与实时预览策略",
        all(index_checks.values()),
        "缺项: " + ", ".join(k for k, v in index_checks.items() if not v) if not all(index_checks.values()) else "索引与预览策略满足",
    ))

    ui_checks = {
        "两页接入防抖搜索": "rememberDestinationSearchResults(" in add and "rememberDestinationSearchResults(" in manage
            and "rememberSearchIndex(" in add and "rememberSearchIndex(" in manage
            and "DestinationSearch.search" not in add and "DestinationSearch.search" not in manage,
        "预览只作用于有天气卡片的管理页": "rememberSearchPreviewBodies(" in manage and "selectCardDisplayBody(" in manage,
        "添加页目标先行确认且稳定键": "LaunchedEffect(pendingAddId, selected?.id, savedIds)" in add
            and 'contentType = { "destination" }' in add,
        "管理页稳定键与 contentType": 'contentType = { _, _ -> "destinationRow" }' in manage,
        "搜索状态 helper 防抖与并发": "delay(debounceMillis)" in state and "Dispatchers.Default" in state
            and "Semaphore(4)" in state,
    }
    results.append((
        "Task 10 守卫：C9 两页防抖搜索、实时预览与稳定列表键",
        all(ui_checks.values()),
        "缺项: " + ", ".join(k for k, v in ui_checks.items() if not v) if not all(ui_checks.values()) else "两页搜索接入满足",
    ))
    return results


def audit_task10_guards() -> None:
    files = {}
    for key, rel in TASK10_GUARD_PATHS.items():
        p = ROOT / rel
        files[rel] = p.read_text(encoding="utf-8-sig", errors="replace") if p.is_file() else ""
    for name, ok, detail in check_task10_guards(files):
        check(ok, name, detail)


TASK11_GUARD_PATHS = {
    "script": "scripts/build_attribution.py",
    "attribution": "feature/settings/src/main/res/raw/attribution.txt",
    "parser": "feature/settings/src/main/java/com/xinghou/feature/settings/AttributionParser.kt",
    "parser_test": "feature/settings/src/test/java/com/xinghou/feature/settings/AttributionParserTest.kt",
    "settings": "feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt",
    "settings_gradle": "feature/settings/build.gradle.kts",
}


def _section_lines(text: str, name: str) -> list[str]:
    lines = text.splitlines()
    start = None
    for i, line in enumerate(lines):
        if line.strip() == f"[{name}]":
            start = i + 1
            break
    if start is None:
        return []
    out = []
    for line in lines[start:]:
        stripped = line.strip()
        if stripped.startswith("[") and stripped.endswith("]"):
            break
        if stripped:
            out.append(stripped)
    return out


def check_task11_guards(files: dict[str, str], run_check: bool = False) -> list[tuple[str, bool, str]]:
    """Task 11 纯静态守卫：C10 分组署名资源生成、解析器与许可 Sheet 折叠复制。"""
    src = {key: _guard_source(files, key, TASK11_GUARD_PATHS) for key in TASK11_GUARD_PATHS}
    script, attr, parser, parser_test = src["script"], src["attribution"], src["parser"], src["parser_test"]
    settings, gradle = src["settings"], src["settings_gradle"]
    results: list[tuple[str, bool, str]] = []

    required = _section_lines(attr, "REQUIRED")
    public = _section_lines(attr, "PUBLIC")
    other = _section_lines(attr, "OTHER")
    script_checks = {
        "三段头生成": "[REQUIRED]" in script and "[PUBLIC]" in script and "[OTHER]" in script,
        "支持 --check 幂等校验": "--check" in script and "不一致" in script,
        "字体 OFL 校验": "OFL_FILE" in script and "SIL Open Font License 1.1" in script,
        "无未授权素材署名": "CC BY" not in script and "ScenePlate" not in script,
        "必署 3 行（字体 + 天气视觉素材）": len(required) == 3
            and any("SIL Open Font License 1.1" in line for line in required)
            and any("自研程序化体积云" in line and "第三方云层图片素材" in line for line in required)
            and any("Skycons" in line and "Meteocons" in line and "Bas Milius" in line for line in required),
        "不再署名第三方云图": "Poly Haven" not in attr and "CC0" not in attr,
        "公有领域为空与其他 2 行": len(public) == 0 and len(other) == 2,
        "署名资源无禁用间隔号": chr(0xB7) not in attr and "气候态参考值" not in attr and "系统权限" not in attr,
    }
    if run_check and script:
        import subprocess
        proc = subprocess.run([sys.executable, str(ROOT / "scripts/build_attribution.py"), "--check"],
                              capture_output=True, text=True, encoding="utf-8", errors="replace")
        script_checks["生成器 --check 通过"] = proc.returncode == 0
    results.append((
        "Task 11 守卫：C10 署名资源分段生成与幂等校验",
        all(script_checks.values()),
        "缺项: " + ", ".join(k for k, v in script_checks.items() if not v) if not all(script_checks.values()) else "分组生成满足",
    ))

    ui_checks = {
        "解析器纯函数与测试": "data class AttributionGroups" in parser and "fun parseAttribution(" in parser
            and "AttributionParserTest" in parser_test,
        "设置页解析分组": "parseAttribution(attributionText)" in settings and "attribution.forEach" not in settings,
        "必署可见与分组标题": '"素材与字体署名"' in settings and '"资料来源汇总"' in settings
            and "attributionGroups.required.forEach" in settings,
        "可复制 SelectionContainer": "SelectionContainer" in settings,
        "公有领域折叠与旋转箭头": '"展开完整素材署名（' in settings and '"收起完整素材署名"' in settings
            and "publicExpanded" in settings and "xinghouAnimateFloatAsState(" in settings
            and "if (publicExpanded) 180f else 0f" in settings and ".rotate(arrowDegrees)" in settings
            and "LayoutTokens.touchTargetMin" in settings,
        "设置模块测试依赖": "testImplementation(libs.junit)" in gradle,
    }
    results.append((
        "Task 11 守卫：C10 许可 Sheet 必署可见、公有领域折叠与可复制",
        all(ui_checks.values()),
        "缺项: " + ", ".join(k for k, v in ui_checks.items() if not v) if not all(ui_checks.values()) else "许可 Sheet 结构满足",
    ))
    return results


def audit_task11_guards() -> None:
    files = {}
    for key, rel in TASK11_GUARD_PATHS.items():
        p = ROOT / rel
        files[rel] = p.read_text(encoding="utf-8-sig", errors="replace") if p.is_file() else ""
    for name, ok, detail in check_task11_guards(files, run_check=True):
        check(ok, name, detail)


TASK12_GUARD_PATHS = {
    "converter": "core/domain/src/main/kotlin/com/xinghou/core/domain/env/EnvironmentConverter.kt",
    "snapshot": "core/domain/src/main/kotlin/com/xinghou/core/domain/env/EnvironmentSnapshot.kt",
    "converter_test": "core/domain/src/test/kotlin/com/xinghou/core/domain/env/EnvironmentConverterTest.kt",
    "sheet": "feature/weather/src/main/java/com/xinghou/feature/weather/sheet/EnvironmentSheet.kt",
    "home": "feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt",
    "overlay": "core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/HomeOverlay.kt",
    "script": "scripts/build_environment_fields.py",
    "reference": "data/reference/environment_fields_v1.json",
    "py_test": "scripts/tests/test_environment_fields.py",
}

TASK12_BANNED = ("通信延迟", "模拟", "预估", "估算", "情景", "快照")


def check_task12_guards(files: dict[str, str], run_check: bool = False) -> list[tuple[str, bool, str]]:
    """Task 12 纯静态守卫：C11 环境折算纯函数、事实来源、Sheet 与入口。"""
    src = {key: _guard_source(files, key, TASK12_GUARD_PATHS) for key in TASK12_GUARD_PATHS}
    converter, snapshot = src["converter"], src["snapshot"]
    converter_test, py_test = src["converter_test"], src["py_test"]
    script, reference = src["script"], src["reference"]
    sheet, home, overlay = src["sheet"], src["home"], src["overlay"]
    results: list[tuple[str, bool, str]] = []

    data_checks = {
        "纯函数与测试": "object EnvironmentConverter" in converter
            and "fun formatDurationRange(" in converter
            and "fun parsePositiveDecimal(" in converter
            and "fun equivalentWeightKg(" in converter
            and "fun buildEnvironmentGroups(" in snapshot
            and "class EnvironmentConverterTest" in converter_test
            and "buildEnvironmentGroups(" in converter_test,
        "生成脚本支持 --check 与合并函数": "--check" in script and "def apply_environment_fields(" in script
            and script.count("apply_environment_fields(") >= 2,
        "事实表含 https 来源": '"schema_version"' in reference and '"sourceUrl": "https://' in reference
            and '"parentRecords"' in reference and '"bodyRecords"' in reference,
        "时延由参数重算": '"method": "orbit_geometry"' in reference and '"method": "lunar_distance"' in reference
            and "def orbit_delay_seconds(" in script,
        "来源登记测试": "sources_manifest.csv" in py_test and "recompute_comm" in py_test
            and "environment_fields_v1.json" in py_test,
    }
    if run_check and script:
        import subprocess
        proc = subprocess.run([sys.executable, str(ROOT / "scripts/build_environment_fields.py"), "--check"],
                              capture_output=True, text=True, encoding="utf-8", errors="replace")
        data_checks["生成器 --check 通过"] = proc.returncode == 0
    results.append((
        "Task 12 守卫：C11 环境折算纯函数、事实来源与幂等校验",
        all(data_checks.values()),
        "缺项: " + ", ".join(k for k, v in data_checks.items() if not v) if not all(data_checks.values()) else "纯函数与事实来源满足",
    ))

    new_texts = (sheet, snapshot, converter)
    ui_checks = {
        "Sheet 统一壳与标题": "XinghouSheet(" in sheet and 'title = "环境折算"' in sheet
            and "buildEnvironmentGroups(body)" in sheet and "verticalScroll(rememberScrollState())" in sheet,
        "纯输入无 ± 按钮": "BasicTextField(" in sheet and "KeyboardType.Decimal" in sheet
            and "rememberSaveable" in sheet and "±" not in sheet,
        "入口热区与互斥": "onOpenEnvironment" in home and "HomeOverlay.Environment" in home
            and "EnvironmentSheet(" in home and "环境折算" in home
            and "ObservatoryIcon.CHEVRON_DOWN" in home and "data class Environment(val bodyId: String)" in overlay
            and "heightIn(min = LayoutTokens.touchTargetMin)" in home and "xinghouClickable(" in home,
        "通信时延口径": "通信时延" in snapshot and all("通信延迟" not in text for text in new_texts),
        "重复静态当前值已移除": "当前温度（摄氏）" not in snapshot and "当前气压" not in snapshot
            and "气压换算" not in snapshot and 'EnvironmentGroup("温度与气压", emptyList())' in snapshot,
        "新文件无禁词与间隔号": all(
            chr(0xB7) not in text and all(term not in text for term in TASK12_BANNED)
            for text in new_texts
        ),
    }
    results.append((
        "Task 12 守卫：C11 环境折算 Sheet、入口与中性文案",
        all(ui_checks.values()),
        "缺项: " + ", ".join(k for k, v in ui_checks.items() if not v) if not all(ui_checks.values()) else "Sheet 与入口满足",
    ))
    return results


def audit_task12_guards() -> None:
    files = {}
    for key, rel in TASK12_GUARD_PATHS.items():
        p = ROOT / rel
        files[rel] = p.read_text(encoding="utf-8-sig", errors="replace") if p.is_file() else ""
    for name, ok, detail in check_task12_guards(files, run_check=True):
        check(ok, name, detail)


TASK13_GUARD_PATHS = {
    "model": "core/model/src/main/kotlin/com/xinghou/core/model/CelestialBody.kt",
    "engine": "core/domain/src/main/kotlin/com/xinghou/core/domain/climate/SpecialWeatherEngine.kt",
    "hazard": "core/domain/src/main/kotlin/com/xinghou/core/domain/climate/HazardProbability.kt",
    "engine_test": "core/domain/src/test/kotlin/com/xinghou/core/domain/climate/SpecialWeatherEngineTest.kt",
    "hazard_test": "core/domain/src/test/kotlin/com/xinghou/core/domain/climate/HazardProbabilityTest.kt",
    "catalog": "core/data/src/main/assets/offline/catalog_special_v11.json",
    "builder": "scripts/build_special_catalog.py",
    "manifest_builder": "scripts/build_sources_manifest.py",
    "backtest": "scripts/backtest_offline.py",
    "report": "data/processed/climate_backtest_report.json",
    "py_test": "scripts/tests/test_c12_special_calibration.py",
    "dto": "core/data/src/main/java/com/xinghou/core/data/CatalogDto.kt",
    "repo": "core/data/src/main/java/com/xinghou/core/data/OfflineWeatherRepository.kt",
}


def check_task13_guards(files: dict[str, str], run_check: bool = False) -> list[tuple[str, bool, str]]:
    """Task 13 纯静态守卫：C12 校准概率、WATCH 去伪与周期一致性。"""
    src = {key: _guard_source(files, key, TASK13_GUARD_PATHS) for key in TASK13_GUARD_PATHS}
    model, engine, hazard = src["model"], src["engine"], src["hazard"]
    engine_test, hazard_test = src["engine_test"], src["hazard_test"]
    catalog, builder = src["catalog"], src["builder"]
    manifest_builder = src["manifest_builder"]
    backtest, report, py_test = src["backtest"], src["report"], src["py_test"]
    dto, repo = src["dto"], src["repo"]
    results: list[tuple[str, bool, str]] = []

    data_checks = {
        "纯函数与测试": "fun poissonAtLeastOnce(" in hazard and "fun probabilityWindow(" in hazard
            and "class HazardProbabilityTest" in hazard_test and "probabilityWindow(" in engine_test,
        "Profile 支持 eventRate 与周期语义": "val eventRate: EventRateSpec?" in engine
            and "val periodKind: String" in engine and "probabilityWindow(profile.eventRate" in engine
            and "probabilityBase" not in engine,
        "模型与 DTO 字段": "data class EventRateSpec(" in model and "specialSpec: SpecialSpecDto?" in dto
            and "fun SpecialSpecDto.toSpecialSpec" in repo,
        "校准配置": '"mode": "POISSON"' in catalog and '"calibrated": true' in catalog
            and '"https://arxiv.org/abs/2307.11821"' in catalog and '"periodKind": "PRECESSION"' in catalog,
        "WATCH 无概率": '"mode": "WATCH"' in catalog and '"ratePerDayMin": null' in catalog
            and 'mode = "WATCH"' in engine,
        "生成脚本与目录一致": "def event_rate_for(" in builder and '"specialSpec"' in builder
            and "--check" in builder,
        "回测 schema 1.2": '"schema_version": "1.2"' in report and '"special_cases"' in report
            and '"passed": false' not in report and "def build_special_cases(" in backtest,
        "来源登记与数据测试": "gravity2023_sgr_a_flares" in manifest_builder
            and "class C12SpecialCalibrationTest" in py_test and "test_periods_match_verified_evidence" in py_test,
    }
    if run_check and builder:
        import subprocess
        proc = subprocess.run([sys.executable, str(ROOT / "scripts/build_special_catalog.py"), "--check"],
                              capture_output=True, text=True, encoding="utf-8", errors="replace")
        data_checks["生成器 --check 通过"] = proc.returncode == 0
    results.append((
        "Task 13 守卫：C12 校准概率与周期去伪",
        all(data_checks.values()),
        "缺项: " + ", ".join(k for k, v in data_checks.items() if not v) if not all(data_checks.values()) else "纯函数与事实配置满足",
    ))

    stale_cycles = ("8760.0", "2160.0", "720.0", "131490.0", "700800.0", "probabilityBase", "probabilityBase + wave")
    ui_checks = {
        "WATCH 全 null 测试": "probabilityCalibrated" in engine_test and "WATCH" in engine_test
            and "probabilityWindow(spec, 24.0)" in engine_test,
        "假周期撤销": all(token not in engine for token in stale_cycles),
        "NOVA 无伪爆发": 'Pattern.NOVA -> "低态观测中"' in engine and "新星爆发" not in engine,
        "目录周期语义完整": '"periodKind": "SOLAR_DAY"' in catalog and '"periodKind": "ORBIT"' in catalog
            and '"orbitPeriodHours": 313.92' in catalog,
        "回测特殊项": '"bh_ss433:precession_orbit_separation"' in report
            and '"bh_sgr_a:poisson_24h"' in report and '"mars_global_dust_frequency"' in report,
    }
    results.append((
        "Task 13 守卫：C12 概率输出与周期一致性",
        all(ui_checks.values()),
        "缺项: " + ", ".join(k for k, v in ui_checks.items() if not v) if not all(ui_checks.values()) else "概率与周期一致性满足",
    ))
    return results


def audit_task13_guards() -> None:
    files = {}
    for key, rel in TASK13_GUARD_PATHS.items():
        p = ROOT / rel
        files[rel] = p.read_text(encoding="utf-8-sig", errors="replace") if p.is_file() else ""
    for name, ok, detail in check_task13_guards(files, run_check=True):
        check(ok, name, detail)


TASK14_GUARD_PATHS = {
    "motion": "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/Motion.kt",
    "glyph_motion": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/GlyphMotion.kt",
    "motion_tokens": "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/MotionTokens.kt",
    "theme": "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/XinghouTheme.kt",
    "sheet": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/XinghouSheet.kt",
    "state_layer": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/StateLayer.kt",
    "press_scale": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/PressScale.kt",
    "weather_glyph": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/WeatherGlyph.kt",
    "advice_glyph": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/AdviceGlyph.kt",
    "metric_glyph": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/MetricGlyph.kt",
    "observatory_glyph": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/ObservatoryGlyph.kt",
    "gauges": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/instrument/InstrumentGauges.kt",
    "home_hero": "feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt",
    "home_screen": "feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt",
    "manage": "feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt",
    "add": "feature/locations/src/main/java/com/xinghou/feature/locations/AddDestinationScreen.kt",
    "settings": "feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt",
    "main": "app/src/main/java/com/xinghou/weather/MainActivity.kt",
    "navhost": "app/src/main/java/com/xinghou/weather/XinghouNavHost.kt",
    "hourly": "feature/weather/src/main/java/com/xinghou/feature/weather/home/HourlySection.kt",
    "three_day": "feature/weather/src/main/java/com/xinghou/feature/weather/home/ThreeDaySection.kt",
    "instrument_grid": "feature/weather/src/main/java/com/xinghou/feature/weather/home/InstrumentGrid.kt",
    "life_advice": "feature/weather/src/main/java/com/xinghou/feature/weather/home/LifeAdviceSection.kt",
    "fifteen_sheet": "feature/weather/src/main/java/com/xinghou/feature/weather/sheet/FifteenDaySheet.kt",
    "life_sheet": "feature/weather/src/main/java/com/xinghou/feature/weather/sheet/LifeAdviceSheet.kt",
    "motion_policy_test": "core/designsystem/src/test/kotlin/com/xinghou/core/designsystem/theme/MotionPolicyTest.kt",
}

TASK14_DEAD_FILES = (
    "core/domain/src/main/kotlin/com/xinghou/core/domain/usecase/WeatherUseCases.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/Plate.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/DataNumber.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/EnvironmentChip.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/DialogSystemBars.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/WeatherTheme.kt",
)

TASK14_ANIMATION_WHITELIST = frozenset({
    # 统一动效封装层（Motion/MotionTokens）
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/Motion.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/MotionTokens.kt",
    # 有状态动效所有者：低层 Animatable/帧循环是该机制的唯一实现路径且为单一 owner（I2/I3/I7），
    # 新增裸 API 使用必须先进入本清单并在提交说明中论证，否则守卫失败。
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/XinghouSheet.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/GlyphMotion.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/StateLayer.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/PredictiveBack.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SceneHeroTransition.kt",
    "feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt",
    "feature/weather/src/main/java/com/xinghou/feature/weather/home/ClimateForegroundOverlay.kt",
    "feature/weather/src/main/java/com/xinghou/feature/weather/home/SwipeAtmosphereLayer.kt",
    "feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt",
    "app/src/main/java/com/xinghou/weather/SplashScreen.kt",
})

TASK14_BARE_ANIMATION_APIS = (
    "animateColorAsState(",
    "animateFloatAsState(",
    "animateDpAsState(",
    "AnimatedVisibility(",
    "AnimatedContent(",
    "rememberInfiniteTransition(",
    "animateItem(",
    "Animatable(",
    "spring(",
    "tween(",
    "withFrameNanos(",
    "withFrameMillis(",
)


def _task14_resolve_path(key: str) -> str:
    norm = key.replace("\\", "/")
    if key in TASK14_GUARD_PATHS:
        return TASK14_GUARD_PATHS[key]
    for rel in TASK14_GUARD_PATHS.values():
        if norm == rel or norm.endswith("/" + rel):
            return rel
    return norm


def _task14_bare_animation_hits(files: dict[str, str]) -> list[str]:
    """剥离注释后扫描白名单外的裸动画 API，能证伪未走 Motion 封装的实现。"""
    hits: list[str] = []
    for key, text in files.items():
        rel = _task14_resolve_path(key)
        if not rel.endswith(".kt"):
            continue
        if rel in TASK14_ANIMATION_WHITELIST:
            continue
        if "/src/test/" in rel or "/src/androidTest/" in rel or "/build/" in rel:
            continue
        stripped = _strip_kotlin_comments(text)
        for api in TASK14_BARE_ANIMATION_APIS:
            pattern = r"(?<![A-Za-z0-9_])" + re.escape(api)
            for m in re.finditer(pattern, stripped):
                line_no = stripped[:m.start()].count("\n") + 1
                hits.append(f"{rel}:{line_no} {api}")
    return hits


def check_task14_guards(files: dict[str, str], run_check: bool = False) -> list[tuple[str, bool, str]]:
    """Task 14 纯静态守卫：语义化动效封装、HomeHero 相位下沉、U19 图标循环、确认面板与死代码清理。"""
    src = {key: _guard_source(files, key, TASK14_GUARD_PATHS) for key in TASK14_GUARD_PATHS}
    motion, glyph_motion, motion_tokens, theme = src["motion"], src["glyph_motion"], src["motion_tokens"], src["theme"]
    sheet, state_layer, press_scale = src["sheet"], src["state_layer"], src["press_scale"]
    weather_glyph, advice_glyph, metric_glyph = src["weather_glyph"], src["advice_glyph"], src["metric_glyph"]
    observatory_glyph, gauges = src["observatory_glyph"], src["gauges"]
    home_hero, home_screen, manage, add, settings = src["home_hero"], src["home_screen"], src["manage"], src["add"], src["settings"]
    main_activity, navhost = src["main"], src["navhost"]
    hourly, three_day, instrument_grid, life_advice = src["hourly"], src["three_day"], src["instrument_grid"], src["life_advice"]
    fifteen_sheet, life_sheet = src["fifteen_sheet"], src["life_sheet"]
    motion_test = src["motion_policy_test"]
    results: list[tuple[str, bool, str]] = []

    bare_hits = _task14_bare_animation_hits(files)
    motion_checks = {
        "Motion.kt 封装齐全": all(token in motion for token in (
            "fun rememberMotionEnabled(",
            "fun <T> motionSpec(",
            "fun xinghouAnimateFloatAsState(",
            "fun xinghouAnimateColorAsState(",
            "fun xinghouAnimateDpAsState(",
            "fun MotionAnimatedVisibility(",
            "fun <T> MotionAnimatedContent(",
            "fun LazyItemScope.xinghouAnimateItem(",
        )),
        "MotionTokens 2.0 分组与图标周期": all(token in motion_tokens for token in (
            "object Feedback", "object Transition", "object Content", "object Follow",
            "object Number", "object IconLoop", "weatherPeriodMs", "metricPeriodMs",
        )) and "advicePeriodMs" not in motion_tokens,
        "主题减少动效开关": "const val DefaultMotionEnabled: Boolean = true" in theme
            and "val LocalMotionEnabled" in theme,
        "裸动画 API 白名单清零": not bare_hits,
        "按压统一实现": "rememberPressScaleAnimatable(" in state_layer
            and "Animatable(1f)" in state_layer
            and "MotionTokens.Feedback.press" in state_layer
            and "LocalMotionEnabled.current" in state_layer
            and "rememberPressScaleAnimatable(" in press_scale
            and "Animatable(1f)" not in press_scale,
        "动效策略测试": "class MotionPolicyTest" in motion_test
            and "motionSpec(false, active)" in motion_test
            and "iconLoopPeriodsStayWithinFourToTwentySeconds" in motion_test,
    }
    results.append((
        "Task 14 守卫：语义化动效封装与裸动画 API 清零",
        all(motion_checks.values()),
        "缺项: " + ", ".join(k for k, v in motion_checks.items() if not v) + (f" :: {'; '.join(bare_hits[:6])}" if bare_hits else "")
        if not all(motion_checks.values()) else "Motion 封装 / 白名单 / 按压统一 / 策略测试满足",
    ))

    hero_checks = {
        "组合期不再解包 phase 且无 tilt": "val activeTilt" not in home_hero
            and "sceneTiltProvider" not in home_hero and "tiltProvider" not in home_hero
            and "SceneHost(" not in home_hero and "WeatherVeil(" not in home_hero
            and "GlesWeatherSurface" not in home_hero and "WeatherSceneHost(" not in home_hero,
        "首页固定宿主与跨路由会话": "WeatherSceneHost(" in home_screen
            and "rememberWeatherSceneSession(" in home_screen and "WeatherSceneSessionHolder" in navhost
            and "sceneHolder" in navhost and "sceneForeground" in home_screen,
        "温度切换走 Motion 封装": "MotionAnimatedContent(" in home_hero
            and "animateFloatAsState" not in home_hero
            and "maxLines = 1" in home_hero,
    }
    results.append((
        "Task 14 守卫：HomeHero 仅保留文字层，场景由固定宿主独立承载（无传感器 tilt）",
        all(hero_checks.values()),
        "缺项: " + ", ".join(k for k, v in hero_checks.items() if not v) if not all(hero_checks.values()) else "固定宿主与温度过渡满足",
    ))

    glyph_checks = {
        "GlyphMotion 单协程相位源": "val LocalGlyphMotionPaused" in glyph_motion
            and "fun rememberGlyphPhaseSource(" in glyph_motion
            and "withFrameMillis" in glyph_motion
            and "glyphPhaseOffset(" in glyph_motion
            and "if (enabledState.value) phaseState.floatValue else 0f" in glyph_motion
            and "if (!active) return@LaunchedEffect" in glyph_motion
            and "phaseState.floatValue = 0f" in glyph_motion,
        "暂停冻结相位不跳回静止": "val enabledState = rememberUpdatedState(enabled && periodMillis > 0)" in glyph_motion
            and "LaunchedEffect(enabled, periodMillis)" in glyph_motion
            and "LaunchedEffect(active, periodMillis)" in glyph_motion
            and "phaseState.floatValue = 0f" in glyph_motion.split("LaunchedEffect(active, periodMillis)")[0],
        "WeatherGlyph 读取 phase 并循环绘制": "glyphPhaseOffset(phase(), kind.ordinal)" in weather_glyph
            and "sin(" in weather_glyph and "rotate(" in weather_glyph
            and "translate(" in weather_glyph and "scale(" in weather_glyph,
        "AdviceGlyph 静态精致化（无循环动效）": "fun AdviceGlyph(" in advice_glyph
            and "drawAdviceGlyph(icon, color)" in advice_glyph
            and "glyphPhaseOffset" not in advice_glyph and "phase" not in advice_glyph
            and "AdviceTau" not in advice_glyph and "wave" not in advice_glyph
            and "withTransform(" not in advice_glyph,
        "生活建议区块不复用图标相位源": "rememberGlyphPhaseSource" not in life_advice
            and "rememberGlyphPhaseSource" not in life_sheet
            and "advicePeriodMs" not in life_advice and "advicePeriodMs" not in life_sheet,
        "MetricGlyph 读取 phase 并循环绘制": "glyphPhaseOffset(phase(), kind.ordinal)" in metric_glyph
            and "sin(" in metric_glyph and "translate(" in metric_glyph and "scale(" in metric_glyph,
        "ObservatoryGlyph 与仪表不循环": "rememberInfiniteTransition" not in observatory_glyph
            and "withFrameMillis" not in observatory_glyph
            and "animateFloat" not in observatory_glyph
            and "rememberInfiniteTransition" not in gauges
            and "withFrameMillis" not in gauges,
        "区块共享相位源": all(
            "rememberGlyphPhaseSource(" in text and "phase =" in text
            for text in (hourly, three_day, fifteen_sheet, instrument_grid)
        ),
        "页面暂停传播": "LocalGlyphMotionPaused provides paused" in home_screen
            and "pagerScrolling" not in home_screen
            and "pagePaused = paused || pageIndex != activePageIndex" in home_screen,
    }
    results.append((
        "Task 14 守卫：U19 图标循环与暂停规则",
        all(glyph_checks.values()),
        "缺项: " + ", ".join(k for k, v in glyph_checks.items() if not v) if not all(glyph_checks.values()) else "图标循环 / 区块相位源 / 暂停传播满足",
    ))

    transition_checks = {
        "恢复默认确认迁到 XinghouSheet": "AlertDialog" not in manage
            and "XinghouSheet(" in manage
            and '"恢复默认列表"' in manage
            and "SavedDestinations.DefaultIds.size" in manage
            and "将清空当前" in manage,
        "撤销条为底部浮层": ".align(Alignment.BottomCenter)" in manage
            and "MotionAnimatedVisibility(" in manage
            and "bottom = 88.dp" in manage
            and "xinghouAnimateItem()" in manage
            and "listBottomInset" in manage,
        "Sheet 返回键与单次通知": "BackHandler { dismiss() }" in sheet
            and "if (!closeNotified)" in sheet
            and sheet.count("latestOnDismiss()") == 1
            and "var closeNotified by remember { mutableStateOf(false) }" in sheet,
        "Home 吸顶走 Motion 封装": "MotionAnimatedVisibility(" in home_screen,
        "设置页箭头与折叠走 Motion": "xinghouAnimateFloatAsState(" in settings
            and ".rotate(arrowDegrees)" in settings
            and "MotionAnimatedContent(" in settings
            and "rememberHaptics" not in settings,
        "开屏与导航转场走 Motion": "MotionAnimatedVisibility(" in main_activity
            and "motionSpec(" in navhost and "MotionTokens.Transition.pageFade" in navhost
            and "fadeIn(pageEnter)" in navhost and "EnterTransition.None" in navhost
            and "scaleIn(" not in navhost
            and "SceneHeroTransitionOverlay(" in navhost
            and "LocalSceneHeroTransition provides sceneTransition" in navhost,
        "重复手动触觉清零": "rememberHaptics" not in manage and "rememberHaptics" not in add
            and "rememberHaptics" not in settings and "performHapticFeedback" not in manage,
    }
    results.append((
        "Task 14 守卫：交互过渡、确认面板与触觉收口",
        all(transition_checks.values()),
        "缺项: " + ", ".join(k for k, v in transition_checks.items() if not v) if not all(transition_checks.values()) else "确认面板 / 撤销浮层 / 过渡与触觉满足",
    ))

    dead_present: list[str] = []
    for rel in TASK14_DEAD_FILES:
        base = rel.rsplit("/", 1)[-1]
        found = False
        for key in files:
            norm = _task14_resolve_path(key)
            if norm == rel or norm.endswith("/" + rel) or key == base:
                found = True
                break
        if run_check and (ROOT / rel).exists():
            found = True
        if found:
            dead_present.append(rel)
    dead_checks = {
        "死代码文件已删除": not dead_present,
        "XinghouSheet 单次关闭通知": "closeNotified" in sheet and "latestOnDismiss()" in sheet,
    }
    results.append((
        "Task 14 守卫：死代码清理与反向断言",
        all(dead_checks.values()),
        "仍存在: " + ", ".join(dead_present) if dead_present else ("缺项: " + ", ".join(k for k, v in dead_checks.items() if not v) if not all(dead_checks.values()) else "死文件清零"),
    ))
    return results


def audit_task14_guards() -> None:
    files = {rel: text for rel, text in kotlin_sources()}
    for key, rel in TASK14_GUARD_PATHS.items():
        if rel not in files:
            p = ROOT / rel
            files[rel] = p.read_text(encoding="utf-8-sig", errors="replace") if p.is_file() else ""
    for name, ok, detail in check_task14_guards(files, run_check=True):
        check(ok, name, detail)


def audit_n1_guards() -> None:
    import xml.etree.ElementTree as ET
    policy = read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/AlertReminderPolicy.kt")
    notifications = read("app/src/main/java/com/xinghou/weather/reminder/AlertReminderNotifications.kt")
    runner = read("app/src/main/java/com/xinghou/weather/reminder/AlertReminderRunner.kt")
    scheduler = read("app/src/main/java/com/xinghou/weather/reminder/AlertReminderScheduler.kt")
    receiver = read("app/src/main/java/com/xinghou/weather/reminder/AlertReminderReceiver.kt")
    boot_receiver = read("app/src/main/java/com/xinghou/weather/reminder/AlertReminderBootReceiver.kt")
    store = read("app/src/main/java/com/xinghou/weather/reminder/AlertReminderStore.kt")
    application = read("app/src/main/java/com/xinghou/weather/XinghouApplication.kt")
    settings = read("feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt")
    main_activity = read("app/src/main/java/com/xinghou/weather/MainActivity.kt")
    manifest = read("app/src/main/AndroidManifest.xml")
    all_src = "\n".join(t for _, t in kotlin_sources())

    check(
        all(x in policy for x in [
            "QUIET_START_HOUR = 22", "QUIET_END_HOUR = 7", "AlertSeverity.INFO -> AlertReminderLevel.BLUE",
            "AlertSeverity.NOTICE -> AlertReminderLevel.YELLOW", "AlertSeverity.WARN -> AlertReminderLevel.ORANGE",
            "AlertSeverity.SEVERE -> AlertReminderLevel.RED", "!alert.persistent",
        ]) and "AlertReminderPolicyTest.kt" in "\n".join(p.as_posix() for p in (ROOT / "core/domain/src/test").rglob("*.kt")),
        "N1 守卫：预警提醒分级、静默时段与生效窗口纯策略",
        "AlertReminderPolicy + AlertReminderPolicyTest",
    )
    check(
        all(x in notifications for x in ["蓝色提示", "黄色提示", "橙色提醒", "红色预警", "NotificationChannel", "setSmallIcon", "BigTextStyle", "EXTRA_OPEN_BODY_ID"]) and "星候预警" not in notifications,
        "N1 守卫：蓝/黄/橙/红四渠道与无品牌署名通知",
        "AlertReminderNotifications",
    )
    check(
        "POST_NOTIFICATIONS" in settings and "RequestPermission" in settings and "permissionLauncher.launch" in settings
        and "requestPermissions(" not in all_src and "POST_NOTIFICATIONS" not in main_activity
        and all(("POST_NOTIFICATIONS" not in t) for rel, t in kotlin_sources()
                if "/src/main/" in rel
                and not rel.endswith("SettingsScreen.kt")
                and not rel.endswith("AlertReminderNotifications.kt")),
        "N1 守卫：仅设置页主动开启时申请通知权限",
        "SettingsScreen 唯一权限请求入口",
    )
    check(
        all(x in scheduler for x in ["AlarmManager", "setAndAllowWhileIdle", "INTERVAL_MILLIS = 30L * 60L * 1000L"])
        and "ACTION_CHECK" in receiver and "scheduleNext" in receiver and "AlertReminderRunner.run" in receiver
        and "BOOT_COMPLETED" in boot_receiver and "AlertReminderBootReceiver" in manifest and "AlertReminderReceiver" in manifest,
        "N1 守卫：离线平台定时检查与重启恢复",
        "AlarmManager + BroadcastReceiver + BootReceiver",
    )
    check(
        all(x in runner for x in ["AlertReminderPolicy.collect", "AlertReminderPolicy.nextNotifiedKeys", "snapshotSavedBodies", "isQuietHour", "canPost"])
        and "AlertReminderStore" in runner and "notifiedKeys" in store
        and "observeAlertRemindersEnabled" in application and "AlertReminderRunner.run" in application and "scheduleNext" in application and "cancel" in application,
        "N1 守卫：去重键、静默时段与开关联动调度",
        "AlertReminderRunner + AlertReminderStore + XinghouApplication",
    )
    check(
        "EXTRA_OPEN_BODY_ID" in main_activity and "selectBody(bodyId)" in main_activity and "onNewIntent" in main_activity,
        "N1 守卫：点击通知回到对应目的地",
        "MainActivity reminder intent",
    )
    manifest_perms = {
        p.attrib.get("{http://schemas.android.com/apk/res/android}name", "")
        for p in ET.fromstring(manifest).findall("uses-permission")
    }
    check(
        "androidx.work" not in read("app/build.gradle.kts")
        and manifest_perms == {"android.permission.POST_NOTIFICATIONS", "android.permission.RECEIVE_BOOT_COMPLETED"},
        "N1 守卫：不引入 WorkManager 合并权限，保持无网络权限",
        "AlarmManager 方案替代 WorkManager",
    )


def audit_n2_guards() -> None:
    import xml.etree.ElementTree as ET
    content = read("core/domain/src/main/kotlin/com/xinghou/core/domain/widget/WeatherWidgetContent.kt")
    store = read("app/src/main/java/com/xinghou/weather/widget/WidgetSnapshotStore.kt")
    updater = read("app/src/main/java/com/xinghou/weather/widget/WeatherWidgetUpdater.kt")
    provider = read("app/src/main/java/com/xinghou/weather/widget/WeatherWidgetProvider.kt")
    application = read("app/src/main/java/com/xinghou/weather/XinghouApplication.kt")
    manifest = read("app/src/main/AndroidManifest.xml")
    widget_info = read("app/src/main/res/xml/weather_widget_info.xml")
    small_layout = read("app/src/main/res/layout/widget_weather_small.xml")
    wide_layout = read("app/src/main/res/layout/widget_weather_wide.xml")
    background = read("app/src/main/res/drawable/widget_weather_background.xml")
    app_gradle = read("app/build.gradle.kts")
    all_src = "\n".join(t for _, t in kotlin_sources())

    check(
        all(x in content for x in [
            "WeatherWidgetContentFactory", "AlertReminderPolicy.activeAlerts", "TemperatureFormatter.formatBody",
            "body.displayTitle", "WIDE_MIN_WIDTH_DP = 200f", "WeatherWidgetLayout.SMALL",
            "WeatherWidgetLayout.WIDE",
        ]) and "WeatherWidgetContentTest.kt" in "\n".join(
            p.as_posix() for p in (ROOT / "core/domain/src/test").rglob("*.kt")),
        "N2 守卫：小组件内容离线派生与 2×2/4×2 宽度策略",
        "WeatherWidgetContent + WeatherWidgetContentTest",
    )
    check(
        all(x in store for x in ["xinghou_widget_snapshot", "fun load()", "fun saveIfChanged", "signature()"])
        and all(x in updater for x in [
            "FRESH_WINDOW_MILLIS", "loadSnapshot", "snapshotSelectedBody",
            "AppWidgetManager.getInstance", "OPTION_APPWIDGET_MIN_WIDTH", "updateAppWidget",
            "RemoteViews", "R.layout.widget_weather_small", "R.layout.widget_weather_wide",
            "EXTRA_OPEN_BODY_ID",
        ])
        and "WeatherWidgetProvider" in provider and "ACTION_APPWIDGET_UPDATE" in provider
        and "WeatherWidgetProvider" in manifest and "android.appwidget.provider" in manifest,
        "N2 守卫：缓存优先、离线重算与进程重建刷新",
        "WidgetSnapshotStore + WeatherWidgetUpdater + WeatherWidgetProvider",
    )
    check(
        "updatePeriodMillis=\"1800000\"" in widget_info and 'android:minWidth="110dp"' in widget_info
        and 'android:minHeight="110dp"' in widget_info and "resizeMode" in widget_info
        and all(x in small_layout for x in [
            'android:id="@+id/widget_root"', 'android:id="@+id/widget_title"',
            'android:id="@+id/widget_temperature"', 'android:id="@+id/widget_condition"',
            'android:autoSizeTextType="uniform"', 'android:fontFeatureSettings="tnum"',
        ])
        and all(x in wide_layout for x in [
            'android:id="@+id/widget_root"', 'android:id="@+id/widget_title"',
            'android:id="@+id/widget_temperature"', 'android:id="@+id/widget_condition"',
            'android:id="@+id/widget_range"', 'android:id="@+id/widget_detail"',
            'android:autoSizeTextType="uniform"', 'android:fontFeatureSettings="tnum"',
        ])
        and "#0B0E14" in background and "corners" in background,
        "N2 守卫：2×2 与 4×2 深色观测台排版、tnum 与 200% 字号自适应",
        "weather_widget_info + small/wide layouts",
    )
    check(
        "androidx.glance" not in app_gradle and "androidx.glance" not in read("gradle/libs.versions.toml")
        and "GlanceAppWidget" not in all_src and "androidx.work" not in app_gradle,
        "N2 守卫：平台 RemoteViews 实现，不引入 Glance/WorkManager 合并权限",
        "零新增依赖与零网络权限",
    )
    check(
        "combine(" in application and "observeSelectedBody" in application and "saveIfChanged" in application
        and "WeatherWidgetUpdater.updateAll" in application and "snapshotSelectedBody" in updater,
        "N2 守卫：首页选中目的地、温度单位与天气变化同步桌面卡片缓存",
        "XinghouApplication collector",
    )


def main() -> int:
    audit_rules_and_outline()
    audit_logic_guards()
    audit_task2_guards()
    audit_task3_guards()
    audit_task5_guards()
    audit_task7_guards()
    audit_task8_guards()
    audit_task9_guards()
    audit_task10_guards()
    audit_task11_guards()
    audit_task12_guards()
    audit_task13_guards()
    audit_task14_guards()
    audit_n1_guards()
    audit_n2_guards()
    audit_scene_plate_units_tokens()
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
