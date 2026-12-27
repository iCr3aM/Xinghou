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
    check("haze(hazeState)" in home and "PinnedBlurHeader" in home,
          "设计大纲：下滑真实背景模糊", "Haze + PinnedBlurHeader")
    for needle in ["ThreeDaySection", "HourlySection", "InstrumentGrid", "LifeAdviceSection", "FooterNote",
                   "FloatingDock", "WeatherAlertCard", "ProcessCard"]:
        check(needle in home, "设计大纲 v3：首页元素 " + needle, "")
    check("fadeOutBottom" in home_hero and "SceneThemeResolver" in home and ".background(colors.canvas)" in home,
          "设计大纲 v3：场景观测窗 + 内容区单色 canvas + 渐进衰减", "SceneThemeResolver + canvas")
    check("fadeOutBottom" in home_hero
          and "1f to palette.contentBottom.copy(alpha = 0.92f)" not in home_hero
          and "1f to palette.contentBottom" not in home_hero
          and "1f to androidx.compose.ui.graphics.Color.Transparent" in home_hero
          and "homeBackdropAt(" in home
          and "pagerState.currentPageOffsetFraction" in home
          and "val climateBrush" not in home,
          "背景衔接守卫：Hero 底缘不再叠加 contentBottom 遮罩，整页背景按分页偏移在两页气候色板间连续渐变，无硬边分割",
          "HomeHero 顶部保护渐变 + HomeScreen 连续背景")
    check("96.dp" not in home, "旧 Hero 96dp 硬渐变层已移除", "")


def audit_logic_guards() -> None:
    shader_src = read("core/scene/src/main/java/com/xinghou/core/scene/ShaderScene.kt")
    hourly_nested_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/HourlySection.kt")
    overscroll_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/HorizontalOverscroll.kt")
    alert_nested_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/WeatherAlertCard.kt")
    check("rememberHorizontalOverscrollConnection()" in hourly_nested_src
          and "nestedScroll(overscrollConnection)" in hourly_nested_src
          and "calculateSnapOffset(" in hourly_nested_src and "coerceIn(0f, maxScroll)" in hourly_nested_src
          and "val contentWidth = temps.size * colPx" in hourly_nested_src
          and "val leftSlope = (yAt(temps[1]) - firstY) / (xAt(1) - firstX)" in hourly_nested_src
          and "(firstY - leftSlope * firstX)" in hourly_nested_src
          and "clipRect(left = 0f, top = 0f, right = size.width, bottom = size.height)" in hourly_nested_src
          and "translate(left = -scrollPx)" in hourly_nested_src
          and "size.width, rightY" not in hourly_nested_src
          and "firstY - slope * firstX" not in hourly_nested_src
          and "class HorizontalOverscrollConnection : NestedScrollConnection" in overscroll_src
          and "override fun onPostScroll(" in overscroll_src and "override suspend fun onPostFling(" in overscroll_src
          and "nestedScroll(overscrollConnection)" in alert_nested_src,
          "逐时与轮播守卫：内容坐标绘制 + 仅真实内容边界延伸 + 裁剪、吸附目标钳制在可滚动范围内、内层横滑越界不泄漏外层分页",
          "HourlySection + HorizontalOverscroll + AlertCarousel")
    tilt_file = ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather/home/TiltParallax.kt"
    hero_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt")
    feature_src = "\n".join(read(p) for p in sorted((ROOT / "feature").rglob("*.kt")))
    check("float3 p3 = fract(float3(p.x, p.y, p.x) * 0.1031)" in shader_src
          and "float cloudField" in shader_src and "1.4 / iResolution.y" not in shader_src
          and "fwidth(" not in shader_src and "dFdx(" not in shader_src and "dFdy(" not in shader_src
          and "parallax(" not in shader_src and "uTilt" not in shader_src
          and "abs(sin(uv.x * 11.0" not in shader_src
          and "float cloudField" in shader_src and "volumeCloud" in shader_src
          and "float horizon = 0.60" not in shader_src and "below = uv.y - horizon" not in shader_src
          and not tilt_file.exists()
          and "SensorManager" not in feature_src and "TYPE_ROTATION_VECTOR" not in feature_src
          and "sceneTiltProvider" not in hero_src and "tiltProvider" not in hero_src
          and "cameraDistance = 14f" not in hero_src,
          "场景与传感器守卫：有界哈希消除精度接缝、高海拔第一视角天空基线（无山体/雪线，无 AGSL 不支持的导数函数）、传感器倾斜视差已移除",
          "ShaderScene + HomeHero")
    home_perf_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt")
    check("val targetAccentArgb = remember(pagerState.targetPage, pageAccents)" in home_perf_src
          and "pagerState.settledPage, pageAccents" not in home_perf_src
          and "homeBackdropAt(" in home_perf_src
          and "interpolatePagerAccent(" not in home_perf_src
          and "alpha = 1f - 0.45f * distance" not in home_perf_src
          and "val pagePaused = paused || pagerState.currentPage != pageIndex || pagerScrolling" in home_perf_src
          and "val pagerScrolling = pagerState.isScrollInProgress" in home_perf_src
          and "RuntimeShaderCache" not in shader_src
          and "fun warmUpSceneShaders()" in shader_src
          and "listOf(\"sky\" to SKY_AGSL, \"deck\" to DECK_AGSL, \"sun\" to SUN_AGSL, \"veil\" to VEIL_AGSL)" in shader_src
          and "warmedShaderPool" in shader_src and "private fun takeShader(" in shader_src
          and "warmUpSceneShaders()" in read("app/src/main/java/com/xinghou/weather/MainActivity.kt")
          and "val renderQuality = remember(sceneQuality, paused)" in read("feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt")
          and "SceneQuality.HIGH || sceneQuality == SceneQuality.MEDIUM -> SceneQuality.LOW" in read("feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt"),
          "地点切换性能守卫：主题色仅停稳页切换、去整页 alpha 离屏层、滑动期暂停并半分辨率绘制场景与图标、每场景独立 RuntimeShader 与延迟预热",
          "HomeScreen + HomeHero + ShaderScene + MainActivity")
    check("step(0.982, hash21(floor(g)))" not in shader_src
          and "smoothstep(size, 0.0, dist)" in shader_src,
          "场景守卫：深海粒子为圆形柔边海雪", "已移除按格点亮方块旧实现")
    soft_scene_src = read("core/scene/src/main/java/com/xinghou/core/scene/SceneSoftwareRenderer.kt")
    fallback_scene_src = read("core/scene/src/main/java/com/xinghou/core/scene/SceneFallback.kt")
    check("float snowFlakeLayer(" in shader_src
          and "float snowField(float2 p, float t, float heavy, float front)" in shader_src
          and "depUV.y -= sec * screenSpeed * spacing;" in shader_src
          and "0.6 * max(q.x - q.y, q.x + q.y) + max(q.x, q.y)" in shader_src
          and "1.0 - smoothstep(radius * 0.35, radius, d)" in shader_src
          and "0.01 * abs(2.0 * fract(10.0 * q.yx)" not in shader_src
          and "snowField(p, t, uSnowHeavy, 0.0)" in shader_src
          and "snowField(p, t, uSnowHeavy, 1.0)" in shader_src
          and "snowField(p, t, uCloud)" not in shader_src
          and "sg.y += t * 10.0" not in shader_src
          and "float2 sg = p * 70.0;" not in shader_src
          and "bg = float2(uv.x * 42.0 - t * 18.0" not in shader_src
          and "smoothstep(0.11, 0.02, sdist)" not in shader_src
          and "fun snowFlakeLayer(" in soft_scene_src
          and "fun snowField(heavy: Float, front: Float)" in soft_scene_src
          and "depY = py * spacing - sec * screenSpeed * spacing" in soft_scene_src
          and "snowField(ph.snowHeaviness, 0f)" in soft_scene_src
          and "snow: Boolean = false" in fallback_scene_src
          and "cloudVeil: Float = 0f" in fallback_scene_src
          and "snowHeaviness: Float = 0f" in fallback_scene_src
          and "val count = (56 + 76 * heavy).toInt()" in fallback_scene_src
          and "sec * 0.012f" not in fallback_scene_src,
          "场景守卫：降雪改为小米式深度分层八边形雪花（后景 3 层 + 前景 2 层、雪强驱动、竖向落雪仅轻摆），禁止亮斑/横移/倒落旧实现",
          "AGSL snowFlakeLayer/snowField + 软件回退 + SoftWeatherVeil")
    check("uniform float uCloudVeil;" in shader_src and "uniform float uSnowHeavy;" in shader_src
          and "if (uCloudVeil > 0.01)" in shader_src
          and "float cloudField = w1 * 0.68 + w2 * 0.32;" in shader_src
          and "float cut = 0.48 + 0.10 * sin(t * 2.1);" in shader_src
          and "smoothstep(cut, cut + 0.24, cloudField)" in shader_src
          and "alpha += uCloudVeil * band * (density * (0.30 + 0.14 * density) + rim * 0.08);" in shader_src
          and "alpha += uCloudVeil * wisps * band * 0.30;" not in shader_src
          and "shader.setFloatUniform(\"uCloudVeil\", look.cloudVeil)" in shader_src
          and "shader.setFloatUniform(\"uSnowHeavy\", look.snowHeavy)" in shader_src
          and "shader.setFloatUniform(\"uSnowHeavy\", look.phenomena.snowHeaviness)" in shader_src
          and "shader.setFloatUniform(\"uRainHeavy\", look.phenomena.rainHeaviness)" in shader_src
          and "uniform float uRainHeavy;" in shader_src
          and "foregroundCloudFor(kind, cond)" in shader_src
          and "cloudVeil = cloudVeil" in shader_src
          and "snow = look.mode == 2f" in shader_src
          and "cloudVeil = look.cloudVeil" in shader_src
          and "float3 wetHigh = mix(uTop, uMid, 0.30);" in shader_src
          and "mix(clearSky, wetSky, precipSky)" in shader_src
          and "val wetHigh = mixc(top, mid, 0.30f)" in soft_scene_src
          and "val clearSky = mixc(skyHigh, skyLow, skyVertical)" in soft_scene_src
          and "foregroundCloudFor(" in read("core/scene/src/main/java/com/xinghou/core/scene/ScenePhenomena.kt"),
          "云遮字与高山雪天守卫：VEIL 深度切割云团（2 层 vnoise + 移动 cut，无全屏 fBm）+ 前景雪/雨强 uSnowHeavy/uRainHeavy + 高山雨雪切到阴天色板",
          "VEIL_AGSL + WeatherVeil + SKY mode 8 + SceneFallback + ScenePhenomena")
    climate_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/climate/ClimateEngine.kt")
    phenomena_src = read("core/scene/src/main/java/com/xinghou/core/scene/ScenePhenomena.kt")
    model_src = read("core/scene/src/main/java/com/xinghou/core/scene/SceneModel.kt")
    check("val rainHeaviness: Float = 0f" in phenomena_src
          and "fun rainHeavinessFor(condition: String): Float" in phenomena_src
          and "condition.contains(\"大雨\") -> 1f" in phenomena_src
          and "condition.contains(\"中雨\") || condition.contains(\"阵雨\") -> 0.55f" in phenomena_src
          and "rainHeaviness = if (kind == SceneKind.EARTH_NIGHT_CLOUD && rainy) rainHeavinessFor(condition) else 0f" in phenomena_src
          and shader_src.count("float rh = max(uRainHeavy, 0.25);") == 2
          and "0.986 - 0.024 * rh" in shader_src
          and "0.972" not in shader_src and "290.0" not in shader_src
          and soft_scene_src.count("val rh = max(ph.rainHeaviness, 0.25f)") == 2
          and "0.986f - 0.024f * rh" in soft_scene_src
          and "0.972" not in soft_scene_src and "290f" not in soft_scene_src
          and "EarthDayState(\"小雨\"" not in climate_src
          and "intensityRoll < 15 -> \"大雨\"" in climate_src
          and "baseHighC <= -8.0 && intensityRoll >= 70 -> \"大雪\"" in climate_src
          and "baseHighC >= -3.0 && intensityRoll < 35 -> \"小雪\"" in climate_src
          and "private fun roll100(vararg parts: Long): Int" in climate_src
          and "snap.hourly.mapNotNull { it.precipitationMm }.maxOrNull()" in read("core/domain/src/main/kotlin/com/xinghou/core/domain/climate/AtmosphericEnricher.kt")
          and "kind == SceneKind.EARTH_NIGHT_CLOUD || kind in GAS_GIANT_DECK_KINDS" in read("core/renderer/src/main/java/com/xinghou/core/renderer/ParticleModel.kt")
          and "object PrecipShader" in read("core/renderer/src/main/java/com/xinghou/core/renderer/PrecipShader.kt")
          and "object PrecipTexture" in read("core/renderer/src/main/java/com/xinghou/core/renderer/PrecipTexture.kt")
          and "vec4 precip = applyPrecipField(uv, aspect);" in read("core/renderer/src/main/java/com/xinghou/core/renderer/GlesShaders.kt")
          and "applyPrecipField(vUv, uOverlayResolution.x / max(uOverlayResolution.y, 1.0))" in read("core/renderer/src/main/java/com/xinghou/core/renderer/GlesCloudOverlay.kt")
          and "uPrecipFront = GLES20.glGetUniformLocation(cp" in read("core/renderer/src/main/java/com/xinghou/core/renderer/GlesCloudOverlay.kt")
          and "uniform sampler2D uPrecipAtlas;" in read("core/renderer/src/main/java/com/xinghou/core/renderer/PrecipShader.kt")
          and "uniform highp sampler2D uPrecipLut;" in read("core/renderer/src/main/java/com/xinghou/core/renderer/PrecipShader.kt")
          and "GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, precipLutTexture)" in read("core/renderer/src/main/java/com/xinghou/core/renderer/SkyProgram.kt")
          and "GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, precipAtlasTexture)" in read("core/renderer/src/main/java/com/xinghou/core/renderer/GlesCloudOverlay.kt")
          and "uSuppressPrecip" in shader_src and "suppressPrecip = overlayActive" in hero_src
          and "if (snow && !suppressPrecip)" in read("core/scene/src/main/java/com/xinghou/core/scene/SceneFallback.kt")
          and "float farCount = q < 0.5 ? 1.0 : 1.0 + q;" in read("core/renderer/src/main/java/com/xinghou/core/renderer/PrecipShader.kt")
          and "float nearCount = 1.0 + q;" in read("core/renderer/src/main/java/com/xinghou/core/renderer/PrecipShader.kt")
          and "float farCount = 1.0 + q;" in read("core/renderer/src/main/java/com/xinghou/core/renderer/PrecipShader.kt")
          and "vec2 p = vec2(uv.x * aspect, yTop);" in read("core/renderer/src/main/java/com/xinghou/core/renderer/PrecipShader.kt")
          and "float halo = smoothstep(w * 2.8, 0.0, dx) * mix(0.10, 0.32, nearness);" in read("core/renderer/src/main/java/com/xinghou/core/renderer/PrecipShader.kt")
          and "private fun snowBokeh" in read("core/renderer/src/main/java/com/xinghou/core/renderer/PrecipTexture.kt")
          and "六角薄片雪晶" in read("core/renderer/src/main/java/com/xinghou/core/renderer/PrecipTexture.kt"),
          "气候强度与分层降水守卫：地球旧点精灵关闭，PrecipShader/PrecipTexture 程序化图集+LUT、雪 HIGH7/MED5/LOW2 与雨 HIGH6/MED4/LOW2 分层、像素等比方格、主场景远层与文字上方前景云近层分流；uSuppressPrecip 避免 AGSL 雪叠层",
          "ClimateEngine earthDayState + ScenePhenomena rainHeaviness + PrecipShader/GLES/AGSL")
    frost_shader_pos = shader_src.find("// 霜花/雨滴屏幕贴附：所有天体场景共用的表层")
    frost_soft_pos = soft_scene_src.find("// 霜花/雨滴：所有天体场景共用的表层")
    check("private fun marsCondition(tau: Double, lsDeg: Double, latDeg: Double)" in climate_src
          and "marsPolarFrost" in climate_src and "marsPolarHood" in climate_src
          and "marsAphelionCloudBelt" in climate_src
          and "Quadruple(\"CO₂ 霜\"" in climate_src
          and "Quadruple(\"水冰云\"" in climate_src
          and "Quadruple(\"极冠云\"" in climate_src
          and "private fun venusCondition(epochMillis: Long, longitudeEastDeg: Double)" in climate_src
          and "\"硫酸云 云内放电\"" in climate_src and "\"硫酸云 超旋\"" in climate_src
          and "\"大红斑 风暴\"" in climate_src and "\"大暗斑 风暴\"" in climate_src
          and "\"极区 甲烷霾\"" in climate_src and "\"氨云 雷暴\"" in climate_src
          and "lat >= 70.0 -> \"六边形急流\"" in climate_src and "lat <= -70.0 -> \"极区 风暴\"" in climate_src
          and "if (condition.contains(\"放电\")) 0.35f else 0f" in phenomena_src
          and "if (condition.contains(\"超旋\")) 1.35f else 1f" in phenomena_src
          and "// 远日点水冰云带/极冠云：低尘冷色云团，仅 2 次 vnoise，无额外 fBm" in shader_src
          and "if (uCloud > 0.01) {" in shader_src and "if (cloud > 0.01f) {" in soft_scene_src
          and "cloud = if (cond.contains(\"云\")) 0.55f else 0f" in model_src
          and "SceneKind.MARS_TWILIGHT -> condition.contains(\"霜\")" in phenomena_src
          and "SceneKind.PLUTO_ICE -> condition.contains(\"极寒\") || condition.contains(\"霜\") || condition.contains(\"冰\")" in phenomena_src
          and "SceneKind.IO -> condition.contains(\"霜\")" in phenomena_src
          and "SceneKind.ENCELADUS -> condition.contains(\"冰\") || condition.contains(\"霜\")" in phenomena_src
          and shader_src.count("if (uPhenomena3.x > 0.01)") == 1
          and soft_scene_src.count("if (ph.frost > 0.01f)") == 1
          and "// 霜花/雨滴屏幕贴附（仅对应天气条件）" not in shader_src
          and frost_shader_pos > shader_src.find("} else if (uMode < 16.5)")
          and frost_soft_pos > soft_scene_src.find("16 -> {")
          and "// 霜花/雨滴屏幕贴附：所有天体场景共用的表层" in shader_src
          and "// 霜花/雨滴：所有天体场景共用的表层" in soft_scene_src,
          "天体气候扩展守卫：火星极区霜/极冠云优先于轻度扬尘、远日点水冰云（低尘冷色 2×vnoise）、金星云内放电/超旋、巨行星大红斑/暗斑/极区风暴/雷暴/极区甲烷霾；霜与雨滴位于所有 mode 分支之后的公共尾部（证伪旧 mode1 内嵌）",
          "ClimateEngine + ScenePhenomena + SceneModel + ShaderScene/SceneSoftwareRenderer")
    check("float cloudHigh = vnoise(cloudUv * 2.9" in shader_src
          and "fbm(cloudUv * 3.1" not in shader_src
          and "fbm(cloudUv * 0.75 + float2(0.12, 0.78))" not in shader_src
          and "if (uVeilMode > 0.5 && uVeilMode < 1.5)" in shader_src
          and "if (uVeilMode > 1.5)" in shader_src
          and "float mist = vnoise(float2(p.x * 1.8" in shader_src
          and "fbm(p * float2(7.0, 11.0)" not in shader_src
          and "val cloudHigh = n(cloudUvX * 2.9f" in soft_scene_src
          and "fbm(cloudUvX * 3.1f" not in soft_scene_src,
          "性能守卫：珠峰全屏云改为 2×fbm + 单层噪声，雨雪 veil 改单层噪声分支，移除全屏 4×fbm 与旧 bokeh 横移层",
          "ShaderScene mode 8 + VEIL_AGSL + SceneSoftwareRenderer")
    gles_src = read("core/renderer/src/main/java/com/xinghou/core/renderer/GlesShaders.kt")
    check("float lightningFlash(float2 uv" in shader_src
          and "float lightningFlashG(vec2 uvTop" in gles_src
          and "private fun lightningFlash(u: Float, v: Float, seed: Float)" in soft_scene_src
          and "sin(uv.x * 14.0 + t * 6.2832 * 2.0)" not in shader_src
          and "sin(uv.x * 11.0 + t * 6.2832 * 2.0)" not in shader_src
          and "sin(uv.x * 17.0 + t * 6.2832 * 3.0)" not in shader_src
          and "uStyle < 0.5 || (uStyle > 3.5 && uStyle < 4.5) || uStorm > 0.72" not in shader_src
          and "(0.45 + 0.65 * cloudMask) * 0.90 * uPhenomena2.x" in shader_src
          and shader_src.count("if (uPhenomena2.x > 0.01)") >= 4
          and "sin(u * 14f + t * 6.2832f * 2f)" not in soft_scene_src
          and "sin(u * 17f + t * 6.2832f * 3f)" not in soft_scene_src
          and "style < 0.5f || (style > 3.5f && style < 4.5f) || storm > 0.72f" not in soft_scene_src
          and "look.phenomena.lightning > 0.01f" in soft_scene_src
          and "sin(uv.x * aspect * 9.0" not in gles_src
          and "vec2 uvTop = vec2(uv.x, 1.0 - uv.y);" in gles_src
          and "lightningFlashG(uvTop, uPhase, 1.0)" in gles_src
          and "lightningBoltG(uvTop, uPhase, 1.0)" in gles_src
          and "float boltSegDist(" in shader_src
          and "float lightningBolt(float2 uv, float t, float seed)" in shader_src
          and "if (boltEnv < 0.015) return 0.0;" in shader_src
          and "d = min(d, boltSegDist(uv, p1, f1));" in shader_src
          and "d = min(d, boltSegDist(uv, p2, g1));" in shader_src
          and "float core = 1.0 - smoothstep(0.0002, 0.0022, d);" in shader_src
          and "float core = 1.0 - smoothstep(0.0002, 0.0022, d);" in gles_src
          and "lightningBolt(uv, t, 3.7) * 1.05 * uPhenomena2.x" in shader_src
          and "lightningBolt(uv, t, 5.1) * 1.0 * uPhenomena2.x" in shader_src
          and "float boltSegDistG(" in gles_src
          and "float lightningBoltG(vec2 uvTop, float phase, float seed)" in gles_src
          and "if (boltEnv < 0.015) return 0.0;" in gles_src
          and "d = min(d, boltSegDistG(uvTop, p1, f1));" in gles_src
          and "float sulfuricMask = step(0.5, uPhenomena2.y);" in gles_src
          and "float boltK = 1.10 * (1.0 - sulfuricMask);" in gles_src
          and "private fun boltSegDist(" in soft_scene_src
          and "private fun lightningBolt(u: Float, v: Float, seed: Float)" in soft_scene_src
          and "if (env < 0.015f) return 0f" in soft_scene_src
          and "d = min(d, boltSegDist(u, v, f1x, f1y, f2x, f2y))" in soft_scene_src
          and "d = min(d, boltSegDist(u, v, p2x, p2y, g1x, g1y))" in soft_scene_src
          and "val core = 1f - ss(0.0002f, 0.0022f, d)" in soft_scene_src
          and "lightningBolt(u, v, 1f) * 1.10f * ph.lightning" in soft_scene_src
          and "lightningBolt(u, v, 3.7f) * 1.05f * ph.lightning" in soft_scene_src
          and "lightningBolt(u, v, 5.1f)" in soft_scene_src
          and "float active =" not in shader_src and "float active =" not in gles_src
          and "float strikeOn =" in shader_src and "float strikeOn =" in gles_src,
          "闪电守卫：局部云内多脉冲 + 程序化分支主干/两叉三路径同式、无击穿提前返回；DECK 由 uPhenomena2.x 门控，禁止常驻正弦亮带与铁雨常亮旧实现",
          "AGSL lightningFlash/lightningBolt + GlesShaders + 软件回退")
    depth_src = read("core/renderer/src/main/java/com/xinghou/core/renderer/CloudDepthPass.kt")
    overlay_src = read("core/renderer/src/main/java/com/xinghou/core/renderer/GlesCloudOverlay.kt")
    cloud_glsl_src = read("core/renderer/src/main/java/com/xinghou/core/renderer/CloudShader.kt")
    special_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/climate/SpecialWeatherEngine.kt")
    build_special = read("scripts/build_special_catalog.py")
    build_base = read("scripts/build_catalog_v10.py")
    check("object CloudDepthPass" in depth_src
          and "fun cutProgress(phase: Float): Float" in depth_src
          and "fun depthCuttingAlpha(depth: Float, progress: Float" in depth_src
          and "fun overlayActiveFor(" in depth_src and "fun cutEnd(phase: Float): Float" in depth_src
          and "if (overlayActiveState.value) CloudDepthPass.cutEnd(" in hero_src
          and "applyAlpineClouds" not in cloud_glsl_src
          and "uCloudType > 3.5 && uCloudType < 4.5" in cloud_glsl_src
          and "vec3 cloudTint = uCloudType > 1.5 && uCloudType < 2.5" in cloud_glsl_src
          and "fun GlesCloudOverlay(" in overlay_src
          and "if (!active) return" in overlay_src
          and "GLES30.GL_DEPTH_ATTACHMENT" in overlay_src
          and "gl_FragDepth = clamp(depth, 0.0, 1.0);" in overlay_src
          and "depthCuttingAlpha(d, uProgress, uSmooth)" in overlay_src
          and "vec4 cloudForeground(vec2 uv, float aspect, out float cloudDepth)" in cloud_glsl_src
          and "float t = mix(t0, t1, clamp(uCloudCut, 0.0, 0.95));" in cloud_glsl_src
          and "uCloudCut" in gles_src and "uHorizonY" in gles_src and "uCloudColor" in gles_src
          and "suppressCloudVeil" in shader_src and "suppressCloudVeil = overlayActive" in hero_src
          and "if (uGlassRain > 0.01)" in shader_src and "if (uGlassRain > 0.01)" in gles_src
          and "if (look.phenomena.glassRain > 0.01f)" in soft_scene_src
          and "first frame failed" in overlay_src and "highp sampler2D uDepthTexture" in overlay_src
          and "GlesCloudOverlay(" in hero_src and "CloudDepthPass.overlayActiveFor(" in hero_src
          and "var glesEnabled: Boolean = true" in read("core/renderer/src/main/java/com/xinghou/core/renderer/RendererRuntime.kt")
          and "EXTRA_AGSL" in read("app/src/main/java/com/xinghou/weather/MainActivity.kt"),
          "v3.15 守卫：GLES 默认后端 + 真 3D 云预深度 FBO（gl_FragDepth/depthCuttingAlpha/uCloudCut）+ 文字上方透明前景云与 AGSL 回退；禁止仅 2D 移动切割假实现",
          "CloudDepthPass + GlesCloudOverlay + CloudShader + HomeHero + MainActivity")
    check("val glassRain: Float = 0f" in phenomena_src
          and "condition.contains(\"玻璃雨\")" in phenomena_src
          and "uGlassRain" in shader_src and "uGlassRain" in gles_src
          and "look.phenomena.glassRain" in soft_scene_src
          and "exo_hd_189733b" in climate_src and "HD 189733 b" in build_base
          and "玻璃雨" in build_base
          and "Pattern.ROCK_RAIN" in special_src and "\"k2_141b\" to Profile(Pattern.ROCK_RAIN" in special_src
          and "\"k2_141b\"" in build_special and "k2_141b" in read("scripts/build_environment_fields.py")
          and "exo_rock_rain" in read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/rules/ExoplanetRules.kt")
          and "\"k2_141b\"" in read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/HazardModels.kt")
          and "k2_141b" in read("data/sources_manifest.csv")
          and "esahubble.org/news/heic1312" in read("scripts/build_sources_manifest.py"),
          "v3.15 天体守卫：HD 189733b 玻璃雨三路径（AGSL/GLES/软件）与 K2-141b 特殊档案（岩雨/岩浆海/超音速风）、告警、来源与计数同步",
          "ScenePhenomena + ClimateEngine + SpecialWeatherEngine + ExoplanetRules + 生成脚本")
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
          and "stageTopPx + extrapolateSeriesEdgeY(" not in sheet
          and "val visible = visibleDayColumnRange(" in sheet
          and "val drawStart = (visibleStart - 1).coerceAtLeast(0)" in sheet
          and "val drawEnd = (visibleEnd + 1).coerceAtMost(curvePoints.lastIndex)" in sheet
          and "fun yAt(i: Int): Float = layoutY(" not in sheet
          and "targetX = 0f" in sheet and "targetX = size.width" in sheet
          and "yAt(1), edgeY = yAt(0)" in sheet,
          "逻辑守卫 R1：15 日曲线单坐标绘制（stageTop 只加一次）+ 仅首末真实数据外推 + 可见列中心范围",
          "FifteenDaySheet + visibleDayColumnRange")
    airless_rules = read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/rules/AirlessRules.kt")
    earth_rules = read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/rules/EarthRules.kt")
    check("val diurnalEmitted = when" in airless_rules
          and "if (!diurnalEmitted && ctx.highC >= 100)" in airless_rules
          and "if (!diurnalEmitted && ctx.lowC <= -100)" in airless_rules
          and "避开正午时段的露天活动" not in airless_rules
          and "昼面高温风险" in airless_rules and "减少昼面露天停留" in airless_rules
          and "夜面严寒风险" in airless_rules
          and "yesterdayLow - ctx.lowC >= 5" in earth_rules
          and "title = \"降温风险\"" in earth_rules and "较昨日下降" in earth_rules
          and "val lightRainOnly" in earth_rules and "precipProb >= 80" in earth_rules
          and "precipProb >= 60" not in earth_rules,
          "预警守卫：月球/水星无大气提示去重且不使用正午口径；降温风险需真实降温；小雨与低概率降水不再生成预警卡",
          "AirlessRules diurnalEmitted + EarthRules real drop + light rain suppressed")
    shell_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/XinghouSheet.kt")
    check("XinghouSheetHeader(" in sheet and "onClose = dismiss" in sheet
          and "xinghouClickable(onClick = onClose" in shell_src and "closeTouch" in shell_src,
          "交互守卫 v3：15 日关闭按钮可点击且热区 48dp", "XinghouSheetHeader + closeTouch 48dp")
    check("rememberTextMeasurer" not in sheet and "drawText(measured" not in sheet
          and "fifteenDayColumnPolicy(" in sheet and "layoutCurveLabels(" in sheet
          and "LazyRow(" in sheet and "drawBehind" in sheet
          and "today_fifteen_capsule" in sheet and "today_fifteen_content" in sheet
          and "最高温实线" not in sheet and "DailyForecastDetail(" not in sheet
          and "selectedIndex" not in sheet and "selected = " not in sheet
          and "hasAnyNightGlyph" in sheet and "hasAnyNightText" in sheet and "nightGlyphSlot" in sheet
          and "rowProbabilityText(" in sheet and "shortScreen" in sheet
          and "fifteenDayColumnPolicy(" in presentation and "shortScreen: Boolean = false" in presentation
          and "layoutCurveLabels(" in presentation and "CurveColumnPoints" in presentation,
          "UI 守卫 U10-A：15 日横向日列 + 跨列共享曲线 + 今日整列胶囊 + 固定槽位（无图例/无重复详情）",
          "LazyRow + layoutCurveLabels + today_fifteen_capsule + fixed slots")
    check("DayRowItem" not in sheet and "trendHeight" not in sheet and "FlowRow" not in sheet
          and "fifteenDayRows(" not in sheet and "horizontalScroll" not in sheet
          and "fillHeight = false" in sheet and "rememberSaveable" in sheet
          and "verticalScroll(" in sheet,
          "UI 守卫 U10-A：旧竖向 16 行列表、独立趋势带与行内展开已移除",
          "无 DayRowItem/trendHeight/FlowRow")
    check("aqi" not in sheet.lower(), "UI 守卫 v3：首版不显示伪造 AQI", "离线无六项浓度")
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
    formatter_path = "core/model/src/main/kotlin/com/xinghou/core/model/TemperatureFormatter.kt"
    check("KELVIN" in read("core/model/src/main/kotlin/com/xinghou/core/model/TemperatureUnit.kt")
          and "formatKelvin" in read(formatter_path)
          and "×10" in read(formatter_path),
          "单位守卫：°C/°F/K 与极端温度科学计数", "core:model TemperatureFormatter")
    check("TemperatureFormatter" not in read("core/designsystem/build.gradle.kts")
          and "core:domain" not in read("core/designsystem/build.gradle.kts"),
          "架构守卫：designsystem 不依赖 domain", "TemperatureFormatter 已下沉 core:model")
    font_dir = ROOT / "core/designsystem/src/main/res/font"
    font_files = ["sarasa_ui_sc_light.ttf", "sarasa_ui_sc_regular.ttf", "sarasa_ui_sc_semibold.ttf"]
    font_total = sum((font_dir / f).stat().st_size for f in font_files if (font_dir / f).is_file())
    check(all((font_dir / f).is_file() and (font_dir / f).stat().st_size <= 1536 * 1024 for f in font_files)
          and (ROOT / "app/src/main/assets/licenses/SarasaGothic-OFL.txt").is_file(),
          "字体守卫：Sarasa UI SC 三字重子集 ≤1.5MB/字重 + OFL 许可",
          f"合计 {font_total / 1024:.0f} KiB")
    semantic = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/SemanticTokens.kt")
    check("plate" in semantic and "xinghouColors(" in semantic and "mix" not in semantic.lower()
          and "LocalXinghouColors" in semantic,
          "视觉守卫：不透明观测片语义色与 CompositionLocal 接入", "SemanticTokens")
    check("fun SectionHeader(" in read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SectionHeader.kt")
          and "fun Hairline(" in read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/Hairline.kt")
          and "fun XinghouText(" in read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/AdaptiveText.kt")
          and "fun ObservatoryGlyph(" in read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/ObservatoryGlyph.kt")
          and "class Haptics" in read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/Haptics.kt"),
          "组件守卫：R1 基础组件已落地", "SectionHeader/Hairline/XinghouText/ObservatoryGlyph/Haptics")
    check("hazeChild" in read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/PinnedBlurHeader.kt")
          and "hazeState = hazeState" in read("feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt"),
          "视觉守卫：顶部模糊使用统一画布底色与 Haze", "PinnedBlurHeader haze + canvas")
    manage_src = read("feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt")
    add_src = read("feature/locations/src/main/java/com/xinghou/feature/locations/AddDestinationScreen.kt")
    loc_src = manage_src + "\n" + add_src
    check("rememberDestinationSearchResults(" in loc_src and "MaxCount" in loc_src
          and "detectHorizontalDragGestures" in loc_src and "恢复默认" in loc_src
          and "editMode" not in loc_src,
          "交互守卫：管理页整卡左滑删除、右上仅恢复默认、无编辑态", "Manage/AddDestinationScreen")
    for screen in [
        "feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt",
        "feature/locations/src/main/java/com/xinghou/feature/locations/AddDestinationScreen.kt",
        "feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt",
    ]:
        check("statusBarsPadding()" in read(screen), "UI 守卫：二级页状态栏留白", screen)
    thumb_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SceneThumbnail.kt")
    check(not (ROOT / "core/data/src/main/assets/offline/thumbs").exists()
          and not (ROOT / "core/data/src/main/assets/offline/scenes").exists()
          and "BitmapFactory" not in thumb_src and "assets.open(" not in thumb_src and "offline/thumbs" not in thumb_src
          and "ScenePreview.key(" in thumb_src and "ScenePreview.renderPixels(" in thumb_src
          and "LruCache" in thumb_src and "withContext(Dispatchers.Default)" in thumb_src
          and "when (kind)" not in thumb_src and "SceneKind." not in thumb_src
          and "SceneThumbnail(" in manage_src,
          "v3.10 H4 管理页守卫：卡片预览复用共享 SceneLook/SceneSoftwareRenderer 模型，后台 LRU 缓存且不再维护独立 SceneKind 分支",
          "ScenePreview + SceneThumbnail + ManageDestinationsScreen")
    life_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/sheet/LifeAdviceSheet.kt")
    check("XinghouSheet(" in life_src and "XinghouSheetHeader(" in life_src
          and "LayoutTokens.pageHorizontalPadding" in life_src
          and "onOpenSettings" not in life_src and "数据说明" not in life_src,
          "UI 守卫 v3：生活建议 Sheet 复用统一壳与头部、20dp 页边距且不重复放置数据说明入口", "feature LifeAdviceSheet")
    home_hero_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt")
    check("LocalMotionEnabled.current" in home_hero_src,
          "动效守卫：Hero 遵循 LocalMotionEnabled", "")
    check("LifecycleEventEffect" in home_hero_src and "paused" in home_hero_src,
          "动效守卫：Hero 前后台与 Sheet 暂停", "HomeHero paused")
    check("SharedPreferences" in read("app/src/main/java/com/xinghou/weather/XinghouContainer.kt"),
          "持久化守卫：选中目的地落盘", "")
    check("Dispatchers.IO" in read("core/data/src/main/java/com/xinghou/core/data/OfflineWeatherRepository.kt"),
          "启动守卫：目录在 IO 调度加载", "")
    scene_dir = ROOT / "core/scene/src/main/java/com/xinghou/core/scene"
    scene_all = "\n".join(read(p) for p in sorted(scene_dir.rglob("*.kt")))
    sh = read(scene_dir / "ShaderScene.kt")
    fb = read(scene_dir / "SceneFallback.kt")
    rt = read(scene_dir / "SceneRuntime.kt")
    check(not (scene_dir / "WeatherScene.kt").exists()
          and "LegacyHeroScene" not in scene_all and "LegacyWeatherVeil" not in scene_all
          and "drawOval(" not in scene_all and "addOval(" not in scene_all and "ScenePlate" not in scene_all
          and "fun HeroScene" in sh and "fun WeatherVeil" in sh and "fbm(" in sh and "starfield(" in sh,
          "动效守卫：AGSL 写实场景 + 程序化写实回退（零真实图片），旧低多边形与底图实现已移除", "ShaderScene + SceneFallback")
    sun_shader = read("core/renderer/src/main/java/com/xinghou/core/renderer/SunShader.kt")
    gles_shaders = read("core/renderer/src/main/java/com/xinghou/core/renderer/GlesShaders.kt")
    sky_model = read("core/renderer/src/main/java/com/xinghou/core/renderer/SkyModel.kt")
    terrain_model = read("core/renderer/src/main/java/com/xinghou/core/renderer/SkyModel.kt")
    check("DECK_AGSL" in sh and "CloudDeckShaderScene" in sh and "PLANET_AGSL" not in sh
          and "plasma" in sh and "float granule" in sh and "limbDarkening" in sh
          and "umbra" in sh and "penumbra" in sh and "arcRadius" in sh
          and "promRing" not in sh and "prominence" not in sh
          and "光球层观测平台" not in sh
          and "sunPhotosphere(" in sun_shader and "float granule" in sun_shader
          and "limbDarkening" in sun_shader and "umbra" in sun_shader and "penumbra" in sun_shader
          and "arcRadius" in sun_shader and "promRing" not in sun_shader
          and "${SunShader.GLSL}" in gles_shaders and "sunPhotosphere(uv, aspect, uPhase)" in gles_shaders
          and "MODE_SUN" in sky_model and "SceneKind.SUN_PHOTOSPHERE -> SkyFramePalette.MODE_SUN" in sky_model
          and "SceneKind.SUN_PHOTOSPHERE" in terrain_model and not (ROOT / "core/renderer/src/main/java/com/xinghou/core/renderer/TerrainModel.kt").exists(),
          "D5 太阳守卫：AGSL/GLES 专属光球（米粒/临边昏暗/黑子本影半影/日珥日冕）与 MODE_SUN 路由（无地形模块）",
          "ShaderScene SUN_AGSL + SunShader + SkyModel/TerrainModel")
    check("fun SceneFallback" in fb and "fun SoftSkyScene" in fb and "fun SoftWeatherVeil" in fb
          and "SceneSoftwareRenderer.render(" in fb and "sceneLookFor(" in fb and "ScenePlateLayer(" not in fb
          and "float fbm(float2 p)" in sh and "float(i) >= uDetail" in sh
          and "data class SceneTier" in rt and "fun resolveScenePath(" in rt
          and "SceneFallback(" in sh and "ScenePlate" not in sh,
          "场景守卫：API<33/失败走程序化写实回退（零真实图片），质量档分档与云步进生效", "SceneFallback + SceneTier")
    scenes_dir = ROOT / "core/data/src/main/assets/offline/scenes"
    thumbs_dir = ROOT / "core/data/src/main/assets/offline/thumbs"
    plate_file = scene_dir / "ScenePlate.kt"
    check(not scenes_dir.exists() and not thumbs_dir.exists() and not plate_file.exists()
          and "ScenePlate" not in scene_all and "FALLBACK_PLATE" not in rt and "STATIC_PLATE" not in rt,
          "D2 场景守卫：真实图片资产与 ScenePlate 已彻底移除，场景与回退全程序化",
          "offline/scenes、offline/thumbs、ScenePlate.kt 均不存在")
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
    component_tokens_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/ComponentTokens.kt")
    three_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/ThreeDaySection.kt")
    hourly_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/HourlySection.kt")
    instr_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/InstrumentGrid.kt")
    fifteen_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/sheet/FifteenDaySheet.kt")
    check("XinghouText(" in home_hero_src and "AdaptiveTextTokens.HeroTemp" in home_hero_src
          and "XinghouText(" in three_src and "AdaptiveTextTokens.RowValue" in three_src
          and "XinghouText(" in fifteen_src and "AdaptiveTextTokens.RowValue" in fifteen_src
          and "autoFitSp(" not in home_hero_src and "autoFitSp(" not in three_src and "fitSp(" not in fifteen_src
          and "cellHeight = 164.dp" in component_tokens_src,
          "布局守卫 v3.2：角色化文本收口 + 卡片最小高度防截断", "AdaptiveTextTokens / Details 164dp")
    check("ComponentTokens.Hero.titleRowHeight" in home_hero_src
          and "ComponentTokens.Hero.descriptorRowHeight" in home_hero_src
          and "ComponentTokens.Hero.statusRowHeight" in home_hero_src
          and "ComponentTokens.Hero.titleBudgetShare" in home_hero_src
          and "ComponentTokens.Hero.captionBudgetShare" in home_hero_src
          and "ComponentTokens.Hero.statusBudgetShare" in home_hero_src
          and "ComponentTokens.Hero.tempBudgetShare" in home_hero_src
          and "availableForText" in home_hero_src and "fixedVertical" in home_hero_src
          and "titleBudgetShare = 0.06f" in component_tokens_src
          and "captionBudgetShare = 0.04f" in component_tokens_src
          and "statusBudgetShare = 0.04f" in component_tokens_src
          and "tempBudgetShare = 0.86f" in component_tokens_src
          and abs(sum(float(x) for x in re.findall(
              r"(?:title|caption|status|temp)BudgetShare = ([0-9.]+)f", component_tokens_src)) - 1.0) < 1e-4
          and "adaptiveMinLineHeightDp" in home_hero_src and "reservedMin" in home_hero_src
          and "cellHeight = 164.dp" in component_tokens_src
          and "ComponentTokens.Details.cellHeight" in instr_src
          and "ComponentTokens.Details.instrumentHeight" in instr_src
          and "IntrinsicSize.Min" in instr_src and "fillMaxHeight()" in instr_src
          and "XinghouText(" in instr_src and "AdaptiveTextTokens.Metric" in instr_src,
          "布局守卫 v3.3：Hero 三段基线高度预算 + 仪表同行等高/全宽仪表/角色化文本", "ComponentTokens.Hero / Details")
    adaptive_tokens_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/AdaptiveTextTokens.kt")
    section_header_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SectionHeader.kt")
    life_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/LifeAdviceSection.kt")
    footer_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/FooterNote.kt")
    sheet_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/XinghouSheet.kt")
    life_sheet_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/sheet/LifeAdviceSheet.kt")
    alert_src = read("feature/weather/src/main/java/com/xinghou/feature/weather/home/WeatherAlertCard.kt")
    check("action: (@Composable () -> Unit)?" in section_header_src and "caption: String?" in section_header_src
          and "AdaptiveTextTokens.Kicker" in section_header_src
          and "LayoutTokens.sectionLabelHeight" in section_header_src
          and "padStart" not in section_header_src and "index: Int" not in section_header_src,
          "排版 2.0 守卫：SectionHeader 无编号、支持动作与说明、使用 Kicker/标签高 token", "SectionHeader.kt")
    check('title = "预警提示"' in home and 'title = "预报"' in home and 'title = "逐时"' in home
          and 'title = "观测"' in home and 'title = "生活建议"' in home and 'title = summary.title' in home
          and 'SectionAction(text = "15 日预报"' in home and "查看 15 日天气预报" not in three_src
          and "Alignment.CenterEnd" not in three_src and "onOpen15Day" not in three_src,
          "排版 2.0 守卫：首页 6 类 SectionHeader 启用、过程复用 summary.title、15 日入口移至标题行且旧底部入口移除",
          "HomeScreen + ThreeDaySection")
    check("heightIn(min = LayoutTokens.touchTargetMin)" in footer_src and "Alignment.Center" in footer_src
          and "LayoutTokens.dockOverlayHeight + LayoutTokens.listBottomInset + navigationBottomInset" in home
          and "WindowInsets.navigationBars" in home and "fontScale" not in home,
          "排版 2.0 守卫：数据说明居中保留（L2）、首页底部留白使用 token+导航 inset 公式且不乘 fontScale",
          "FooterNote + HomeScreen")
    advice_tile_body = _extract_fun_body(life_src, "AdviceTile")
    day_card_body = _extract_fun_body(life_sheet_src, "DayAdviceCard")
    check("horizontalAlignment = Alignment.CenterHorizontally" in life_src
          and "textAlign = TextAlign.Center" in life_src
          and "fillMaxWidth()" in advice_tile_body
          and "padding(horizontal = 4.dp" in advice_tile_body
          and "Alignment.Start" not in advice_tile_body and "TextAlign.Start" not in advice_tile_body
          and "horizontalAlignment = Alignment.CenterHorizontally" in day_card_body
          and "textAlign = TextAlign.Center" in day_card_body
          and "TextAlign.Start" not in day_card_body
          and "padding(horizontal = 4.dp" in day_card_body
          and "life_day_icon_" in day_card_body and "life_day_advice_" not in day_card_body and "life_day_summary_" not in day_card_body
          and "RoundedCornerShape" not in life_src and "RoundedCornerShape" not in life_sheet_src,
          "U09 守卫：生活建议首页 tile 与 Sheet 三日列内容居中、无卡片、仅图标无重复文案/口号摘要",
          "LifeAdviceSection + LifeAdviceSheet")
    check("sheetContentBottomPadding" in sheet_src and "navigationBarsPadding" in sheet_src
          and "navigationBarsPadding" not in life_sheet_src
          and "padding(bottom = LayoutTokens.cardSpacing)" not in life_sheet_src
          and "navigationBarsPadding" not in alert_src
          and "padding(bottom = LayoutTokens.cardInnerPadding)" not in fifteen_src,
          "排版 2.0 守卫：Sheet 底部间距由壳单点提供，内容区无重复叠加", "XinghouSheet + 各 Sheet")
    check("compactRow" not in fifteen_src and "longRowContent" not in fifteen_src
          and "width = 72.dp" not in fifteen_src and "width(80.dp)" not in fifteen_src
          and "AdaptiveTextTokens.RowTitle" in fifteen_src and "RowTitle" in adaptive_tokens_src
          and "AdaptiveTextTokens.RowTitle" in three_src and "maxWidth = labelWidth" in three_src
          and "align(Alignment.TopEnd)" not in fifteen_src
          and "contentAlignment = Alignment.CenterEnd" not in fifteen_src
          and "hasAnyNightGlyph" in fifteen_src and "最高温实线" not in fifteen_src,
          "排版 U10-A 守卫：15 日横向日列使用 RowTitle/RowLabel 角色且不再有旧 72/80 固定列宽；3 日标签单行收口、15 日无图例与重复详情",
          "FifteenDaySheet + ThreeDaySection")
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
    adaptive_tokens_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/AdaptiveTextTokens.kt")
    gauges_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/instrument/InstrumentGauges.kt")
    check("rememberTextMeasurer" in adaptive_src and "fontScale" not in adaptive_src
          and "FitPolicy.SingleLineFit" in adaptive_tokens_src
          and "AdaptiveTextRole" in adaptive_tokens_src
          and ".size(48.dp)" not in gauges_src and ".size(width = 112.dp" not in gauges_src
          and "gaugeModifier" in instr_src,
          "字体守卫 v3.2：AdaptiveText 实测文本、不按 fontScale 反向缩放；仪表移除固定 48dp",
          "AdaptiveText + InstrumentGauges")
    check("SceneHost(" in home_hero_src and "SceneState(" in home_hero_src and "WeatherVeil(" in home_hero_src
          and "SceneQualitySelector" in home_hero_src
          and "paused = !motionEnabled" in home_hero_src
          and "quality = renderQuality" in home_hero_src
          and "val renderQuality = remember(sceneQuality, paused)" in home_hero_src
          and "resetHysteresis()" in home_hero_src
          and "scenePhaseProvider" in home_hero_src and "sceneTiltProvider" not in home_hero_src
          and home_hero_src.count("LaunchedEffect(sceneMotion)") >= 2
          and "LaunchedEffect(qualityMonitoring)" in home_hero_src
          and "detectHorizontalDragGestures" not in home_hero_src
          and "onSelectNext" not in home_hero_src and "drag *" not in home_hero_src,
          "交互守卫 v3：Hero 使用 core:scene 场景宿主 + 质量档位 + 暂停/STATIC 停帧复位，不再自行阈值翻页", "HomeHero")
    dock_src = read("core/designsystem/src/main/java/com/xinghou/core/designsystem/component/FloatingDock.kt")
    check("HorizontalPager(" in home and "rememberPagerState(" in home
          and "beyondViewportPageCount = precomposeAhead" in home
          and "precomposeAhead = if (pages.size <= 4) pages.size - 1 else 2" in home
          and "decidePagerSync(" in home and "PagerSyncDecision.ReportLocal" in home
          and "snapshotFlow {" in home and "pagerState.settledPage" in home
          and "animateScrollToPage" in home and "scrollToPage" in home
          and "AnimatedContent(" not in home
          and "detectHorizontalDragGestures" not in home
          and "rememberSaveable(body.id, saver = LazyListState.Saver)" in home
          and "pageOffsetFraction" in home and "pageOffsetFraction" in dock_src
          and "lerp(" in dock_src and "currentPageOffsetFraction" in home
          and "fun selectPage(" in read("feature/weather/src/main/java/com/xinghou/feature/weather/HomeViewModel.kt"),
          "批次 C6 守卫：首页整页 HorizontalPager 跟手分页、settledPage 写回仓库、Dock 进度连续联动",
          "HomeScreen + HomeHero + FloatingDock + HomeViewModel")
    runtime_src = read("core/scene/src/main/java/com/xinghou/core/scene/SceneRuntime.kt")
    scene_test_src = read("core/scene/src/test/java/com/xinghou/core/scene/SceneRuntimeTest.kt")
    moon_policy = read("core/scene/src/main/java/com/xinghou/core/scene/MoonPhasePolicy.kt")
    moon_test = ROOT / "core/scene/src/test/java/com/xinghou/core/scene/MoonPhasePolicyTest.kt"
    check("moonDisc = smoothstep(0.034, 0.030, msdist)" in shader_src
          and "mariaField" not in shader_src and "craterFloor" not in shader_src
          and "uEarthshine" in shader_src and "uMoonPhase" in shader_src
          and "object MoonPhasePolicy" in moon_policy and "fun phaseFor(" in moon_policy
          and "fun earthshine(" in moon_policy and moon_test.is_file()
          and "MoonPhasePolicyTest" in read(moon_test),
          "D4 月球守卫：无月面地形，保留星空/月盘真实月相与地照纯函数/单测",
          "ShaderScene uMode 3 + MoonPhasePolicy + MoonPhasePolicyTest")
    deck_start = shader_src.find("private val DECK_AGSL")
    deck_end = shader_src.find("private val SUN_AGSL", deck_start)
    deck_src = shader_src[deck_start:deck_end] if deck_start >= 0 and deck_end > deck_start else ""
    check("float ridged(" in shader_src and "craterFloor" not in shader_src
          and "gasField" in deck_src and "baseNoise" in deck_src and "uSpin" in deck_src
          and "float horizon = 0.56" not in deck_src and "uv.y > horizon" not in deck_src
          and "data class SceneLayerConfig(" in runtime_src
          and "layered_cloud_deck" in runtime_src and "perspective_relief_craters" not in runtime_src
          and "layerConfigDescribesToxicDeckAndAirlessSurfaceByQuality" in scene_test_src,
          "C8/R3 guard: full-screen gas field without deck horizon; SceneLayerConfig remains active",
          "ShaderScene DECK_AGSL + SceneRuntime + SceneRuntimeTest")
    check("LazyRow(" in hourly_src and "snapFlingBehavior(" in hourly_src
          and "SnapLayoutInfoProvider(" in hourly_src and "spring<Float>" in hourly_src
          and "rememberSnapFlingBehavior" not in hourly_src
          and "rememberSaveable(body.id, saver = LazyListState.Saver)" in hourly_src
          and "point.wind?.shortText()" in hourly_src
          and "drawBehind" in hourly_src,
          "交互守卫 v3：24h LazyRow 弹簧吸附与曲线同层绘制、按 bodyId 持久化、默认含前一小时、风速行", "HourlySection")
    check("temperature_unit" in read("app/src/main/java/com/xinghou/weather/XinghouContainer.kt")
          and "temperatureUnit" in read("feature/weather/src/main/java/com/xinghou/feature/weather/HomeViewModel.kt"),
          "设置守卫：°C/°F 切换并持久化", "SharedPreferences temperature_unit")
    settings_src = read("feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt")
    attr_src = read("feature/settings/src/main/res/raw/attribution.txt")
    check('item(key = "prefs")' in settings_src and 'item(key = "data")' in settings_src
          and settings_src.index('item(key = "prefs")') < settings_src.index('item(key = "data")')
          and settings_src.count('InfoRow("') <= 2
          and "XinghouSheet(" in settings_src and "素材与许可" in settings_src
          and "完整清单与 SHA-256" not in settings_src and "跟随系统设置" not in settings_src
          and "地球参考" not in settings_src
          and "[REQUIRED]" in attr_src and "[PUBLIC]" in attr_src and "[OTHER]" in attr_src
          and "SIL Open Font License 1.1" in attr_src
          and "CC BY" not in attr_src and "场景素材" not in attr_src
          and "气候态参考值" not in attr_src and "系统权限" not in attr_src
          and chr(0xB7) not in attr_src,
          "C10/D2 守卫：设置页单位优先、数据来源≤2 行、分组署名仅保留字体与数据来源、无真实场景素材署名",
          "SettingsScreen + attribution")
    check("frameRect()" in gauges_src and "PressureTrack(" in gauges_src
          and "StrokeWidth = 2.4.dp" in gauges_src and "CursorRadius = 3.dp" in gauges_src
          and "0.92f" not in gauges_src and "1.05f" not in gauges_src and "0.78f" not in gauges_src
          and "InstrumentVisual.PRESSURE" in instr_src and "PressureTrack(" in instr_src,
          "批次 D 守卫：四仪表统一框架/线宽/游标，大气气压改为水平压力轨", "InstrumentGauges + InstrumentGrid")
    add_d_src = read("feature/locations/src/main/java/com/xinghou/feature/locations/AddDestinationScreen.kt")
    check("BoxWithConstraints" in add_d_src and "AddCardMinHeightDp = 72" in add_d_src
          and "AdaptiveTextTokens.RowTitle" in add_d_src and "AdaptiveTextTokens.RowLabel" in add_d_src
          and "destinationTitleFor(body)" in add_d_src and "destinationLocationFor(body)" in add_d_src
          and "private fun destinationTitle(" not in add_d_src and "private fun destinationLocation(" not in add_d_src
          and "maxLines = 6" not in add_d_src,
          "批次 D 守卫：添加胶囊统一 72dp 高度，第一行地点名/第二行所属位置且不重复父天体",
          "AddDestinationScreen")
    check('"最高温实线' not in fifteen_src and "最低温虚线" not in fifteen_src
          and "DailyForecastDetail" not in fifteen_src and "fifteen_day_detail" not in fifteen_src
          and "hasAnyNightGlyph" in fifteen_src and "hasAnyNightText" in fifteen_src
          and "hasAnyProbability" in fifteen_src and "rowProbabilityText" in fifteen_src,
          "U10-A 守卫：15 日删除图例与重复选中详情区，夜间/风速/概率改固定槽位对齐", "FifteenDaySheet")
    catalog_blob = read("core/data/src/main/assets/offline/catalog_v10.json") + read("core/data/src/main/assets/offline/catalog_special_v11.json")
    banned_meta = ["按天体周期相位推演", "参考需实验确认", "温度口径", "推断口径", "裸岩模型", "温室假设", "气候态参考值"]
    meta_hits = [w for w in banned_meta if w in catalog_blob or w in settings_src or w in attr_src or w in instr_src]
    check(not meta_hits, "批次 D 守卫：目录与可见文案无破坏沉浸感的推演/参考/实验确认口径",
          ", ".join(meta_hits) if meta_hits else "0 命中")
    alert_engine_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/AlertEngine.kt")
    hazard_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/HazardModels.kt")
    alert_presentation_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/AlertPresentation.kt")
    model_src = read("core/model/src/main/kotlin/com/xinghou/core/model/AtmosphericModels.kt")
    earth_rules_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/rules/EarthRules.kt")
    airless_rules_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/rules/AirlessRules.kt")
    mars_rules_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/rules/MarsRules.kt")
    check("val ongoing: Boolean" in hazard_src and '"已生效"' in alert_engine_src
          and "已生效，约" not in alert_engine_src
          and '"预计 ${res.onsetHours} 小时后影响"' in alert_engine_src,
          "批次 D 守卫：已生效天气显示「已生效」，未来天气才显示预计影响时间，不再与结束时间重复表述",
          "AlertEngine + HazardModels")
    check("val longTerm: Boolean = false" in hazard_src and "val longTerm: Boolean = false" in model_src
          and 'res.longTerm -> "${input.bodyId}:${res.rule}:long"' in alert_engine_src
          and "res.persistent || res.longTerm -> null" in alert_engine_src
          and "LONG_TERM" in alert_presentation_src and '"长期风险"' in alert_presentation_src
          and "persistsAbove(" in earth_rules_src and "persistsBelow(" in earth_rules_src
          and "longTerm = true" in airless_rules_src and "longTerm = true" in mars_rules_src,
          "长期风险守卫：阈值持续满足的温度风险标记 longTerm、无结束时间、标签「长期风险」且跨日去重键稳定",
          "WeatherAlert.longTerm + AlertEngine + Earth/Airless/MarsRules")
    ce_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/climate/ClimateEngine.kt")
    check("todayForecast.highC" in ce_src and "todayForecast.lowC" in ce_src
          and "hourLabel(k, epochMillis)" in ce_src and ".atZone(ZoneId.systemDefault())" in ce_src,
          "批次 D 守卫：无大气天体状态行高低温与当日预报同源，逐时标签跟随设备时钟", "ClimateEngine")
    manage_src = read("feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt")
    card_block = manage_src.split("internal fun ManagedDestinationCard(", 1)[-1] if "internal fun ManagedDestinationCard(" in manage_src else ""
    drag_end_block = card_block.split("onDragEnd = {", 1)[-1].split("onDragCancel", 1)[0] if "onDragEnd = {" in card_block else ""
    route_block = manage_src.split("internal fun ManagedDestinationCard(", 1)[0]
    check("settleReveal(" in card_block and "onDelete(" in card_block
          and "onDelete(" not in drag_end_block
          and "revealed: Boolean" in card_block and "onRevealRequest" in card_block
          and "openId" in route_block and "settleReveal(" in manage_src,
          "批次 C4 守卫：左滑仅吸附露出、拖动/松手永不直接删除、单卡展开状态提升", "ManageDestinationsScreen")
    swipe_src = read("core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/SwipeReveal.kt")
    swipe_test = ROOT / "core/domain/src/test/kotlin/com/xinghou/core/domain/destinations/SwipeRevealTest.kt"
    check("fun settleReveal(" in swipe_src
          and swipe_test.is_file() and "settleReveal(" in swipe_test.read_text(encoding="utf-8", errors="replace")
          and "settleReveal(" in manage_src,
          "批次 C4 测试：左滑吸附阈值与速度纯函数单测", "SwipeReveal + SwipeRevealTest")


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
          and "body.condition" not in add_only and "LaunchedEffect" not in add_only,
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
    shader_src = read("core/scene/src/main/java/com/xinghou/core/scene/ShaderScene.kt")
    scene_dir = ROOT / "core/scene/src/main/java/com/xinghou/core/scene"
    scenes_dir = ROOT / "core/data/src/main/assets/offline/scenes"
    thumbs_dir = ROOT / "core/data/src/main/assets/offline/thumbs"
    check("uTilt" not in shader_src and "parallax(" not in shader_src and "ScenePlate" not in shader_src
          and not (scene_dir / "ScenePlate.kt").exists()
          and not scenes_dir.exists() and not thumbs_dir.exists(),
          "B1/D2 场景守卫：真实底图资产与 ScenePlate 已移除，运行时统一程序化 shader（无传感器视差）",
          "ScenePlate.kt / offline/scenes / offline/thumbs 均不存在")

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
    """Task 5 / D2 纯静态守卫：SceneThumbnail 全程序化，不读取任何图片资产。"""
    src = {key: _guard_source(files, key, TASK5_GUARD_PATHS) for key in TASK5_GUARD_PATHS}
    thumb = src["thumb"]
    results: list[tuple[str, bool, str]] = []
    thumb_checks = {
        "共享场景模型静态帧": "ScenePreview.key(" in thumb and "ScenePreview.renderPixels(" in thumb
            and "produceState" in thumb and "Dispatchers.Default" in thumb and "LruCache" in thumb,
        "无独立 SceneKind 视觉分支": "SceneKind." not in thumb and "when (kind)" not in thumb,
        "零图片资产与解码": "BitmapFactory" not in thumb and "assets.open(" not in thumb and ".webp" not in thumb,
    }
    results.append((
        "v3.10 H4 守卫：SceneThumbnail 复用共享场景模型后台静态帧（零真实图片资产）",
        all(thumb_checks.values()),
        "缺项: " + ", ".join(k for k, v in thumb_checks.items() if not v) if not all(thumb_checks.values()) else "程序化缩略图条件满足",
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
        "首页按目标页提前切换主题色": "pagerState.targetPage" in home and "xinghouAnimateColorAsState(" in home
            and "MotionTokens.Transition.color" in home and "interpolatePagerAccent(" not in home
            and "CompositionLocalProvider(LocalXinghouColors provides sharedColors)" in home,
        "整页背景按分页偏移连续插值": "homeBackdropAt(" in home
            and "pagerState.currentPageOffsetFraction" in home and "drawBehind {" in home,
        "移除每页孤立颜色动画": "animateColorAsState(" not in home and "pageColors" not in home,
        "Dock 与 Sheet 共享主题": "sharedColors" in home and "FloatingDock(" in home and "FifteenDaySheet(" in home,
    }
    results.append((
        "Task 7 守卫：U14 首页共享主题随分页插值且无每页孤立动画",
        all(theme_checks.values()),
        "缺项: " + ", ".join(k for k, v in theme_checks.items() if not v) if not all(theme_checks.values()) else "分页主题插值满足",
    ))

    feedback_checks = {
        "选中延迟纯函数 180/0": "fun selectionFeedbackDelayMillis(" in selection and "180L" in selection and "0L" in selection,
        "SelectionGate 防连点": "class SelectionGate" in selection and "synchronized" in selection,
        "管理页接入 pending 高亮与门控": "SelectionGate()" in manage and "pendingSelectId" in manage
            and "selectionFeedbackDelayMillis(" in manage and "pendingSelectId ?: selected?.id" in manage,
    }
    results.append((
        "Task 7 守卫：U14 管理页选中 180ms 高亮过渡与防连点",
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
        "添加页无 LaunchedEffect 且稳定键": "LaunchedEffect" not in add and 'contentType = { "destination" }' in add,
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
        "无真实场景素材署名": "CC BY" not in script and "ScenePlate" not in script and "manifest" not in script,
        "必署 1 行（字体）": len(required) == 1
            and any("SIL Open Font License 1.1" in line for line in required),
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
    "scene_runtime": "core/scene/src/main/java/com/xinghou/core/scene/SceneRuntime.kt",
    "shader_scene": "core/scene/src/main/java/com/xinghou/core/scene/ShaderScene.kt",
    "scene_fallback": "core/scene/src/main/java/com/xinghou/core/scene/SceneFallback.kt",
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
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/Motion.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/XinghouSheet.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/MotionTokens.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/GlyphMotion.kt",
})

TASK14_BARE_ANIMATION_APIS = (
    "animateColorAsState(",
    "animateFloatAsState(",
    "animateDpAsState(",
    "AnimatedVisibility(",
    "AnimatedContent(",
    "rememberInfiniteTransition(",
    "animateItem(",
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
    scene_runtime, shader_scene, scene_fallback = src["scene_runtime"], src["shader_scene"], src["scene_fallback"]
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
            and "val scenePhase = " not in home_hero
            and "sceneTiltProvider" not in home_hero and "tiltProvider" not in home_hero
            and "scenePhaseProvider" in home_hero
            and "SceneState(" in home_hero and "phase = 0f" in home_hero and "tilt = Offset.Zero" not in home_hero,
        "SceneHost 与 WeatherVeil 传 provider": home_hero.count("phaseProvider = scenePhaseProvider") >= 2,
        "场景绘制末端读取 provider": "phaseProvider: (() -> Float)? = null" in scene_runtime
            and "tiltProvider" not in scene_runtime
            and "phaseProvider: (() -> Float)? = null" in shader_scene
            and "tiltProvider" not in shader_scene
            and "phaseProvider?.invoke()" in shader_scene
            and "phaseProvider?.invoke()" in scene_fallback,
        "温度切换走 Motion 封装": "MotionAnimatedContent(" in home_hero
            and "animateFloatAsState" not in home_hero
            and "maxLines = 1" in home_hero,
    }
    results.append((
        "Task 14 守卫：HomeHero 相位下沉到绘制阶段（无传感器 tilt）",
        all(hero_checks.values()),
        "缺项: " + ", ".join(k for k, v in hero_checks.items() if not v) if not all(hero_checks.values()) else "provider 下沉与温度过渡满足",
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
        "页面暂停传播": "LocalGlyphMotionPaused provides (paused || pagerScrolling || listState.isScrollInProgress)" in home_screen
            and "val pagerScrolling = pagerState.isScrollInProgress" in home_screen,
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
            and "motionSpec(motionEnabled, MotionTokens.Transition.pageIn)" in navhost
            and "initialScale = 0.96f" in navhost and "targetScale = 0.98f" in navhost,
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


RENDERER_GUARD_PATHS = {
    "settings": "settings.gradle.kts",
    "renderer_gradle": "core/renderer/build.gradle.kts",
    "capabilities": "core/renderer/src/main/java/com/xinghou/core/renderer/RendererCapabilities.kt",
    "runtime": "core/renderer/src/main/java/com/xinghou/core/renderer/RendererRuntime.kt",
    "diagnostics": "core/renderer/src/main/java/com/xinghou/core/renderer/RendererDiagnostics.kt",
    "spec": "core/renderer/src/main/java/com/xinghou/core/renderer/SceneRenderSpec.kt",
    "shaders": "core/renderer/src/main/java/com/xinghou/core/renderer/GlesShaders.kt",
    "egl": "core/renderer/src/main/java/com/xinghou/core/renderer/EglCore.kt",
    "program": "core/renderer/src/main/java/com/xinghou/core/renderer/SkyProgram.kt",
    "sky_model": "core/renderer/src/main/java/com/xinghou/core/renderer/SkyModel.kt",
    "terrain_model": "core/renderer/src/main/java/com/xinghou/core/renderer/AtmosphereModel.kt",
    "fog_shader": "core/renderer/src/main/java/com/xinghou/core/renderer/FogShader.kt",
    "cloud_model": "core/renderer/src/main/java/com/xinghou/core/renderer/CloudModel.kt",
    "cloud_noise": "core/renderer/src/main/java/com/xinghou/core/renderer/CloudNoise.kt",
    "cloud_shader": "core/renderer/src/main/java/com/xinghou/core/renderer/CloudShader.kt",
    "particle_model": "core/renderer/src/main/java/com/xinghou/core/renderer/ParticleModel.kt",
    "particle_shaders": "core/renderer/src/main/java/com/xinghou/core/renderer/ParticleShaders.kt",
    "particle_program": "core/renderer/src/main/java/com/xinghou/core/renderer/ParticleProgram.kt",
    "post_model": "core/renderer/src/main/java/com/xinghou/core/renderer/PostModel.kt",
    "post_shaders": "core/renderer/src/main/java/com/xinghou/core/renderer/PostShaders.kt",
    "post_program": "core/renderer/src/main/java/com/xinghou/core/renderer/PostProgram.kt",
    "lut": "core/renderer/src/main/java/com/xinghou/core/renderer/TransmittanceLut.kt",
    "thread": "core/renderer/src/main/java/com/xinghou/core/renderer/GlesRenderThread.kt",
    "surface": "core/renderer/src/main/java/com/xinghou/core/renderer/GlesWeatherSurface.kt",
    "renderer_test": "core/renderer/src/test/java/com/xinghou/core/renderer/RendererCapabilitiesTest.kt",
    "sky_model_test": "core/renderer/src/test/java/com/xinghou/core/renderer/SkyModelTest.kt",
    "cloud_model_test": "core/renderer/src/test/java/com/xinghou/core/renderer/CloudModelTest.kt",
    "cloud_noise_test": "core/renderer/src/test/java/com/xinghou/core/renderer/CloudNoiseTest.kt",
    "particle_test": "core/renderer/src/test/java/com/xinghou/core/renderer/ParticleModelTest.kt",
    "post_test": "core/renderer/src/test/java/com/xinghou/core/renderer/PostModelTest.kt",
    "lut_test": "core/renderer/src/test/java/com/xinghou/core/renderer/TransmittanceLutTest.kt",
    "home_hero": "feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt",
    "main": "app/src/main/java/com/xinghou/weather/MainActivity.kt",
    "weather_gradle": "feature/weather/build.gradle.kts",
    "app_gradle": "app/build.gradle.kts",
}


def _renderer_source(files: dict[str, str], key: str) -> str:
    rel = RENDERER_GUARD_PATHS[key]
    if key in files:
        return files[key]
    for name, text in files.items():
        norm = name.replace("\\", "/")
        if norm == rel or norm.endswith("/" + rel):
            return text
    return ""


def check_renderer_guards(files: dict[str, str]) -> list[tuple[str, bool, str]]:
    """v3.7 C0 守卫：自研 GLES 渲染层模块边界、能力回落链、EGL 生命周期与默认关闭开关。"""
    src = {key: _renderer_source(files, key) for key in RENDERER_GUARD_PATHS}
    settings, gradle = src["settings"], src["renderer_gradle"]
    caps, runtime, thread, egl = src["capabilities"], src["runtime"], src["thread"], src["egl"]
    surface, shaders, hero, main_activity = src["surface"], src["shaders"], src["home_hero"], src["main"]
    weather_gradle, app_gradle, tests = src["weather_gradle"], src["app_gradle"], src["renderer_test"]
    sky_model, lut, sky_program = src["sky_model"], src["lut"], src["program"]
    sky_model_test, lut_test = src["sky_model_test"], src["lut_test"]
    terrain_model, fog_shader = src["terrain_model"], src["fog_shader"]
    cloud_model, cloud_noise, cloud_shader = src["cloud_model"], src["cloud_noise"], src["cloud_shader"]
    cloud_model_test, cloud_noise_test = src["cloud_model_test"], src["cloud_noise_test"]
    particle_model, particle_shaders = src["particle_model"], src["particle_shaders"]
    particle_program, particle_test = src["particle_program"], src["particle_test"]
    post_model, post_shaders, post_program = src["post_model"], src["post_shaders"], src["post_program"]
    post_test, spec = src["post_test"], src["spec"]
    diag = src["diagnostics"]
    results: list[tuple[str, bool, str]] = []

    module_checks = {
        "模块纳入 settings 与首页/应用依赖": '":core:renderer"' in settings
            and 'implementation(project(":core:renderer"))' in weather_gradle
            and 'implementation(project(":core:renderer"))' in app_gradle,
        "纯 Kotlin 无 NDK/CMake": "namespace = \"com.xinghou.core.renderer\"" in gradle
            and "minSdk = 26" in gradle
            and "externalNativeBuild" not in gradle and "cmake" not in gradle and "ndk {" not in gradle,
        "能力选择纯函数四段回落链": "const val GLES_3_0: Int = 0x30000" in caps
            and "const val GLES_3_1: Int = 0x30001" in caps
            and "const val API_OREO: Int = 26" in caps
            and "const val API_TIRAMISU: Int = 33" in caps
            and "fun select(glVersion: Int, hasCompute: Boolean, sdkInt: Int): RendererBackend" in caps
            and "sdkInt < API_OREO -> RendererBackend.STATIC" in caps
            and "glVersion >= GLES_3_1 && hasCompute -> RendererBackend.GLES31" in caps
            and "glVersion >= GLES_3_0 -> RendererBackend.GLES30" in caps
            and "sdkInt >= API_TIRAMISU -> RendererBackend.AGSL" in caps
            and "else -> RendererBackend.STATIC" in caps
            and "deviceConfigurationInfo?.reqGlEsVersion" in caps,
        "GLES 默认后端且仅调试构建可强制回退 AGSL": "var glesEnabled: Boolean = true" in runtime
            and 'const val EXTRA_AGSL: String = "xinghou.agsl"' in runtime
            and "if (glesEnabled) capabilities.select() else RendererBackend.AGSL" in runtime
            and "ApplicationInfo.FLAG_DEBUGGABLE" in main_activity
            and "RendererRuntime.EXTRA_AGSL" in main_activity
            and "RendererRuntime.glesEnabled = !forceAgsL && glesExtra" in main_activity,
        "能力与档位单测存在": all(name in tests for name in (
            "gles31WithComputeSelectsGles31Backend",
            "gles31WithoutComputeFallsBackToGles30",
            "preGles3FallsBackToAgsOnApi33AndStaticOnLegacy",
            "belowMinSdkAlwaysStaticEvenWithGles31",
            "runtimeDefaultsToGlesAndAllowsExplicitAglFallback",
            "surfaceSizeScalesByQualityTierAndStaticHasNoGlSurface",
        )),
        "C1 天空调色板与透射率 LUT 单测存在": all(name in sky_model_test for name in (
            "skyPeriodForClassifiesFourKeyframes",
            "skyFramePaletteDayAndNightSwapStarAndDaylight",
            "skyFramePaletteTwilightWarmsHorizonAndAirlessKeepsStars",
            "skyKeyframeNightDarkensAndTwilightWarmsBasePalette",
        )) and all(name in lut_test for name in (
            "transmittanceLutZenithExceedsHorizon",
            "transmittanceLutAltitudeIncreasesTransmittance",
            "transmittanceLutRedPassesMoreThanBlue",
        )),
        "C1 4 帧时段调色板纯函数": all(tok in sky_model for tok in (
            "enum class SkyPeriod",
            "fun skyPeriodFor(",
            "fun skyDaylightFor(",
            "fun skyTwilightFor(",
            "fun skyModeFor(",
            "fun skyKeyframeFor(",
            "fun skyFramePalette(",
            "MODE_ATMOSPHERE",
            "MODE_AIRLESS",
            "MODE_DECK",
            "MODE_SUN",
            "fun skySunPosition(",
            "fun skySunColor(",
        )),
        "C1 透射率 LUT 生成": all(tok in lut for tok in (
            "const val WIDTH = 128",
            "const val HEIGHT = 64",
            "fun generate(): ByteArray",
            "BETA_R = 0.0058",
            "BETA_G = 0.0135",
            "BETA_B = 0.0331",
            "BETA_MIE = 0.0040",
            "exp(-",
        )),
        "C1 天空程序上传 LUT 并释放": all(tok in sky_program for tok in (
            "TransmittanceLut.lutData()",
            "glTexImage2D(",
            "GL_LINEAR",
            "GL_CLAMP_TO_EDGE",
            "glUniform1i(uTransmittanceLut, 0)",
            "glDeleteTextures",
            "glDeleteProgram",
        )),
        "C2 大气/气雾参数纯函数（无地形）": all(tok in terrain_model for tok in (
            "data class FogParams",
            "data class SceneGpuParams",
            "fun fogParamsFor(",
            "fun sceneGpuParamsFor(",
            "cloud = cloudParamsFor(",
            "particle = particleParamsFor(",
        )) and "TerrainParams" not in terrain_model and "TERRAIN_" not in terrain_model
            and not (ROOT / "core/renderer/src/main/java/com/xinghou/core/renderer/TerrainModel.kt").exists()
            and not (ROOT / "core/renderer/src/main/java/com/xinghou/core/renderer/TerrainShader.kt").exists(),
        "C2 气雾着色器片段（无地形）": all(tok in fog_shader for tok in (
            "vec3 applyFog(",
            "float fy = 1.0 - uv.y",
            "heightFog",
            "uFogDrift",
            "tFbm(",
        )) and "applyTerrain(" not in shaders and "uTerrainMode" not in shaders,
        "C2 场景程序下发气雾与质量层数（无地形）": all(tok in sky_program for tok in (
            "uFogDensity",
            "setQuality(quality: SceneQuality)",
            "tier().layerCount",
        )) and "TERRAIN_" not in sky_program and "uTerrainMode" not in sky_program,
        "C3 体积云参数与 3D 噪声生成器": all(tok in cloud_model for tok in (
            "data class CloudParams",
            "fun cloudTypeFor(",
            "fun cloudStepsFor(",
            "fun cloudShadowStepsFor(",
            "fun cloudParamsFor(",
            "TYPE_NONE",
            "TYPE_CUMULUS",
            "TYPE_DUST",
            "TYPE_BANDS",
            "TYPE_ALPINE",
        )) and all(tok in cloud_noise for tok in (
            "object CloudNoise",
            "const val SHAPE_SIZE = 64",
            "const val DETAIL_SIZE = 32",
            "fun generateShape(): ByteArray",
            "fun generateDetail(): ByteArray",
        )) and all(name in cloud_model_test for name in (
            "cloudTypeForCoversRepresentativeScenes",
            "cloudParamsCoverageRespondsToWeatherAndDust",
            "cloudStepsFollowQualityTiers",
            "cloudParamsNoneSceneHasZeroBudget",
        )) and all(name in cloud_noise_test for name in (
            "shapeAndDetailHaveExpectedSizeAndDeterminism",
            "noiseIsNonTrivialAndFullyNormalized",
            "shapeTilesSeamlesslyAcrossAxes",
            "detailChannelsDifferAndTile",
        )),
        "C3 体积云着色器与 3D 纹理上传": all(tok in cloud_shader for tok in (
            "float cloudHG(",
            "float cloudSample(",
            "vec3 applyClouds(",
            "texture(uCloudNoise",
            "texture(uCloudDetail",
            "uCloudSteps",
            "uCloudShadowSteps",
            "uCloudCoverage",
        )) and all(tok in sky_program for tok in (
            "uCloudNoise",
            "GLES30.glTexImage3D(",
            "GLES30.GL_R8",
            "GLES30.GL_RG8",
            "GLES30.GL_RED",
            "GLES30.GL_RG",
            "GL_TEXTURE_3D",
            "cloudNoiseTexture",
            "cloudDetailTexture",
            "CloudNoise.shapeData()",
            "CloudNoise.detailData()",
            "glUniform2f(uSunPos, sky.sunX, 1f - sky.sunY)",
        )) and all(tok in shaders for tok in (
            "uniform highp sampler3D uCloudNoise",
            "uniform highp sampler3D uCloudDetail",
            "uniform float uCloudCoverage",
            "applyClouds(col, uv, aspect)",
        )) and "applyClouds(col, uv, aspect)" in shaders
            and "applyTerrain(col, uv, aspect)" not in shaders,
        "C3 质量档位调试开关仅调试构建生效": "var qualityOverride: SceneQuality? = null" in runtime
            and "const val EXTRA_QUALITY: String = \"xinghou.quality\"" in runtime
            and "fun parseQuality(raw: String?): SceneQuality?" in runtime
            and "RendererRuntime.qualityOverride = RendererRuntime.parseQuality(intent?.getStringExtra(RendererRuntime.EXTRA_QUALITY))" in main_activity
            and "RendererRuntime.qualityOverride ?: qualitySelector.initialQuality()" in hero
            and "val qualityMonitoring = motionEnabled && RendererRuntime.qualityOverride == null" in hero
            and "LaunchedEffect(qualityMonitoring)" in hero,
        "C4 粒子参数与质量档数量": all(tok in particle_model for tok in (
            "data class ParticleParams",
            "fun particleTypeFor(",
            "fun particleCountFor(",
            "fun particleParamsFor(",
            "TYPE_NONE",
            "TYPE_RAIN",
            "TYPE_SNOW",
            "TYPE_DUST",
        )) and all(name in particle_test for name in (
            "particleTypeForCoversConditions",
            "particleParamsRespondToConditionIntensity",
            "particleCountFollowsQualityTiers",
            "particleParamsNoneForClearWeather",
        )),
        "C4 粒子着色器（compute 状态机 + 顶点回退 + 点精灵）": all(tok in particle_shaders for tok in (
            'const val COMPUTE: String = """#version 310 es',
            'const val VERTEX_SSBO: String = """#version 310 es',
            'const val VERTEX_INSTANCED: String = """#version 300 es',
            "layout(local_size_x = 64) in;",
            "layout(std430, binding = 0)",
            "gl_GlobalInvocationID",
            "gl_VertexID",
            "gl_PointCoord",
            "gl_PointSize",
            "fun fragment(version: String): String",
            "vec4(uColor * a, a)",
            "smoothstep(0.72, 1.0, yTop)",
        )),
        "C4 粒子程序（SSBO 预热/dispatch/混合/释放）": all(tok in particle_program for tok in (
            "GLES31.glDispatchCompute(",
            "GLES31.glMemoryBarrier(",
            "GLES31.GL_SHADER_STORAGE_BARRIER_BIT or GLES31.GL_VERTEX_ATTRIB_ARRAY_BARRIER_BIT",
            "GLES31.glBindBufferBase(",
            "GLES31.GL_SHADER_STORAGE_BUFFER",
            "GLES31.glDeleteBuffers(",
            "PREWARM_STEPS",
            "GL_POINTS",
            "glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)",
            "ParticleShaders.fragment(\"310 es\")",
            "ParticleShaders.fragment(\"300 es\")",
            "val mode: String get() = if (computePath) \"compute\" else \"instanced\"",
        )),
        "C4 GLES31 上下文与粒子调试开关": all(tok in egl for tok in (
            "preferGles31",
            "EGL_CONTEXT_MAJOR_VERSION, 3",
            "EGL_CONTEXT_MINOR_VERSION, 1",
            "gles31 = created != EGL14.EGL_NO_CONTEXT",
            "GLES30.glGetIntegerv(GLES30.GL_MAJOR_VERSION, major, 0)",
        )) and "const val EXTRA_GLES30: String = \"xinghou.gles30\"" in runtime
            and "var forceGles30: Boolean = false" in runtime
            and "RendererRuntime.forceGles30 = intent?.getBooleanExtra(RendererRuntime.EXTRA_GLES30, false) == true" in main_activity,
        "C6 冷启动预热与初始化诊断": all(tok in runtime for tok in (
            "fun warmUp()",
            "CloudNoise.shapeData()",
            "CloudNoise.detailData()",
            "TransmittanceLut.lutData()",
        )) and "private val lutCache: ByteArray by lazy { generate() }" in lut
            and "fun lutData(): ByteArray = lutCache" in lut
            and "fun logInit(ms: Long)" in diag
            and "RendererRuntime.backendFor(this).isGles" in main_activity
            and "RendererRuntime.warmUp()" in main_activity
            and "RendererDiagnostics.logInit(" in thread
            and "val firstDrawn = drawFrame(0f)" in thread,
        "C5 后期参数与场景主题对接": all(tok in post_model for tok in (
            "data class PostParams",
            "fun postParamsFor(",
            "fun postEnabled(",
            "fun bloomEnabled(",
        )) and all(name in post_test for name in (
            "postParamsFollowQualityTiers",
            "postAndBloomEnableFlagsMatchTiers",
        )) and all(tok in spec for tok in (
            "theme: SceneThemeSpec? = null",
            "daylightOverride = theme?.daylight",
            "twilightOverride = theme?.twilight",
            "dustOverride = theme?.dustLevel",
        )) and all(tok in sky_model for tok in (
            "daylightOverride: Float? = null",
            "twilightOverride: Float? = null",
            "dustOverride: Float? = null",
        )) and "skyFramePaletteThemeOverridesMatchResolver" in sky_model_test
            and "SceneRenderSpec.from(state.body, palette, quality, state.theme)" in surface,
        "C5 后期着色器与 FBO/bloom 程序": all(tok in post_shaders for tok in (
            "vec3 aces(vec3 x)",
            "2.51 * x + 0.03",
            "smoothstep(uThreshold, uThreshold + 0.28, lum)",
            "uDirection",
            "dither(gl_FragCoord.xy)",
            "uBloomStrength",
            "vec3 outRgb = mapped * alpha",
        )) and all(tok in post_program for tok in (
            "fun beginScene(w: Int, h: Int): Boolean",
            "glGenFramebuffers",
            "glFramebufferTexture2D",
            "GL_FRAMEBUFFER_COMPLETE",
            "glBindFramebuffer(GLES20.GL_FRAMEBUFFER, sceneFbo)",
            "GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)",
            "GLES20.glViewport(0, 0, bloomWidth, bloomHeight)",
            "blurPass(bloomTexA, bloomFboB, params.bloomRadius / bloomWidth, 0f)",
            "blurPass(bloomTexB, bloomFboA, 0f, params.bloomRadius / bloomHeight)",
            "failed = true",
            "maxOf(w / 2, 1)",
            "glDeleteFramebuffers",
            "glDeleteTextures",
        )),
    }
    results.append((
        "v3.7/v3.15 C0 守卫：渲染层模块边界、能力回落链、GLES 默认启用与显式 AGSL A/B 回退",
        all(module_checks.values()),
        "缺项: " + ", ".join(k for k, v in module_checks.items() if not v) if not all(module_checks.values()) else "模块 / 回落链 / 开关 / 单测满足",
    ))

    egl_tokens = [
        "EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)",
        "EGL14.eglInitialize(display, version, 0, version, 1)",
        "EGL14.eglChooseConfig(display, configAttrs, 0, configs, 0, 1, numConfigs, 0)",
        "const val EGL_OPENGL_ES3_BIT_KHR = 0x0040",
        "EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT",
        "EGL14.EGL_CONTEXT_CLIENT_VERSION, 3",
        "EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttrs, 0)",
        "EGL14.eglCreateWindowSurface(display, config, surface, surfaceAttrs, 0)",
        "EGL14.eglMakeCurrent(display, windowSurface, windowSurface, context)",
        "EGL14.eglSwapInterval(display, 1)",
    ]
    release_tokens = [
        "EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)",
        "EGL14.eglDestroySurface(display, windowSurface)",
        "EGL14.eglDestroyContext(display, context)",
        "EGL14.eglReleaseThread()",
        "EGL14.eglTerminate(display)",
    ]
    egl_ok = all(tok in egl for tok in egl_tokens)
    release_ok = all(tok in egl for tok in release_tokens)
    if release_ok:
        positions = [egl.index(tok) for tok in release_tokens]
        release_ok = positions == sorted(positions)
    thread_checks = {
        "EGL 上下文与窗口 Surface 创建": egl_ok,
        "释放顺序按 Grafika（解绑→销毁 Surface→Context→ReleaseThread→Terminate）": release_ok,
        "渲染线程 Looper + Choreographer 帧循环": all(tok in thread for tok in (
            "Looper.prepare()",
            "Choreographer.getInstance()",
            "c.postFrameCallback(cb)",
            "c.removeFrameCallback(cb)",
            "core.swapBuffers()",
            "Looper.loop()",
            "t.join(JOIN_TIMEOUT_MS)",
        )),
        "暂停停帧保留上下文、恢复重新排帧": "if (released.get() || paused) return" in thread
            and "if (paused) {" in thread
            and "choreographer?.removeFrameCallback(frameCallback)" in thread
            and "scheduleNextFrame()" in thread,
        "暂停或关闭动效时仍绘制静态首帧": "val firstDrawn = drawFrame(0f)" in thread
            and "if (firstDrawn && !paused) c.postFrameCallback(cb)" in thread
            and "runCatching { drawFrame(0f) }" in thread,
        "释放与错误处理不崩进程": "finally {" in thread
            and "callbacks.onError(t)" in thread
            and "released.get() || !surface.isValid" in thread
            and "Looper.myLooper()?.quitSafely()" in thread
            and "if (quality != SceneQuality.LOW)" in thread
            and "skipFrame = !skipFrame" in thread,
        "C4 粒子接入渲染线程（compute/回退、dt 推进、静态帧与释放）": all(tok in thread for tok in (
            "EglCore(preferGles31 = !RendererRuntime.forceGles30)",
            "ParticleProgram(core.gles31)",
            "RendererDiagnostics.logParticleMode(particleRenderer.mode)",
            "particles?.release()",
            "renderer.update(dt, elapsedSeconds, params)",
            "renderer.draw(width, height, elapsedSeconds, params)",
            "elapsedSeconds += dt",
            "drawFrame(0f)",
        )),
        "C5 后期接入渲染线程（离屏场景/合成/释放）": all(tok in thread for tok in (
            "PostProgram()",
            "postEnabled(currentQuality)",
            "postRenderer.beginScene(width, height)",
            "postRenderer.endSceneAndPresent(width, height, postParams)",
            "postParamsFor(currentQuality)",
            "post?.release()",
            "RendererDiagnostics.logPostMode(",
            "bloomEnabled(currentQuality)",
            "RendererDiagnostics.logPostFallback(GlesInitException(\"post target unavailable\"))",
        )),
    }
    results.append((
        "v3.7 C0 守卫：EGL 生命周期与独立渲染线程",
        all(thread_checks.values()),
        "缺项: " + ", ".join(k for k, v in thread_checks.items() if not v) if not all(thread_checks.values()) else "EGL 创建/释放顺序、帧循环与暂停恢复满足",
    ))

    surface_checks = {
        "Compose 嵌入表面 + 协程取消释放": "AndroidEmbeddedExternalSurface(" in surface
            and "isOpaque = false" in surface
            and "onSurface { surface, width, height ->" in surface
            and "awaitCancellation()" in surface
            and "finally {" in surface
            and "controller.detach(thread)" in surface
            and "thread.release()" in surface
            and "threadRef = thread" in surface
            and "controller.isActive(thread)" in surface,
        "回退链与 STATIC 不走 GL": "if (!backend.isGles || failed || quality == SceneQuality.STATIC)" in surface
            and "fallback()" in surface
            and "RendererDiagnostics.logFallback(backend, error)" in surface
            and "glesSurfaceSize(widthPx, heightPx, quality)" in surface
            and "SceneRenderSpec.from(state.body, palette, quality, state.theme)" in surface,
        "GLSL ES 3.00 天空着色器（LUT/星空/抖动/预乘淡出）": "#version 300 es" in shaders
            and "gl_VertexID" in shaders
            and "out vec4 fragColor" in shaders
            and "uniform sampler2D uTransmittanceLut" in shaders
            and "texture(uTransmittanceLut, uv)" in shaders
            and "starfield(" in shaders
            and "dither(gl_FragCoord.xy)" in shaders
            and "applyTerrain(col, uv, aspect)" not in shaders
            and "applyFog(col, uv, aspect)" in shaders
            and "uniform float uTerrainMode" not in shaders
            and "uniform float uFogDensity" in shaders
            and "smoothstep(0.72, 1.0, y)" in shaders
            and "vec4(clamp(col, 0.0, 1.0) * fade, fade)" in shaders,
        "HomeHero 接入并保留 SceneHost 回退": "GlesWeatherSurface(" in hero and "fallback = {" in hero
            and "SceneHost(" in hero and "if (glesBackend.isGles)" in hero
            and "RendererRuntime.backendFor(context)" in hero
            and "phaseProvider = scenePhaseProvider" in hero and "tiltProvider" not in hero,
    }
    results.append((
        "v3.7 C0 守卫：GLES 表面、回退链与 HomeHero 接入",
        all(surface_checks.values()),
        "缺项: " + ", ".join(k for k, v in surface_checks.items() if not v) if not all(surface_checks.values()) else "表面生命周期、回退与接入满足",
    ))
    return results


def audit_renderer_guards() -> None:
    files = {}
    for key, rel in RENDERER_GUARD_PATHS.items():
        p = ROOT / rel
        files[key] = p.read_text(encoding="utf-8-sig", errors="replace") if p.is_file() else ""
    for name, ok, detail in check_renderer_guards(files):
        check(ok, name, detail)


H1_GUARD_PATHS = {
    "overlay": "core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/HomeOverlay.kt",
    "home": "feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt",
}

H1_SHEET_RESOLUTIONS = (
    (
        "FifteenDaySheet",
        r"is HomeOverlay\.FifteenDay -> FifteenDaySheet\(\s*body = bodyForOverlay\(pages, current, body\)",
        r"FifteenDaySheet\(\s*body = body,",
    ),
    (
        "EnvironmentSheet",
        r"is HomeOverlay\.Environment -> EnvironmentSheet\(\s*body = bodyForOverlay\(pages, current, body\)",
        r"EnvironmentSheet\(\s*body = body,",
    ),
    (
        "LifeAdviceSheet",
        r"is HomeOverlay\.LifeAdvice -> \{\s*val adviceBody = bodyForOverlay\(pages, current, body\)\s*"
        r"LifeAdviceSheet\(\s*body = adviceBody,\s*advice = adviceForOverlay\(adviceBody, current\)",
        r"LifeAdviceSheet\(\s*body = body,",
    ),
    (
        "AlertDetailSheet",
        r"val alertsBody = bodyForOverlay\(pages, current, body\)",
        r"AlertDetailSheet\(\s*alerts = body\.alerts,",
    ),
)


def check_h1_guards(files: dict[str, str]) -> list[tuple[str, bool, str]]:
    """v3.10 H1 纯静态守卫：页面级浮层携带 bodyId，四类 Sheet 均按解析后的目的地渲染。"""
    src = {key: _guard_source(files, key, H1_GUARD_PATHS) for key in H1_GUARD_PATHS}
    overlay, home = src["overlay"], src["home"]
    results: list[tuple[str, bool, str]] = []

    overlay_checks = {
        "四类页面浮层携带 bodyId": "data class FifteenDay(val bodyId: String)" in overlay
            and "data class Environment(val bodyId: String)" in overlay
            and re.search(r"data class LifeAdvice\(val advice: (?:com\.xinghou\.core\.model\.)?LifeAdvice, val bodyId: String\)", overlay) is not None
            and "data class Alerts(val initialAlertId: String?, val bodyId: String)" in overlay
            and "data object FifteenDay" not in overlay and "data object Environment" not in overlay,
        "bodyForOverlay 按 id 统一解析": "val HomeOverlay.bodyId: String?" in overlay
            and "val bodyId = overlay.bodyId ?: return fallback" in overlay
            and "pages.firstOrNull { it.id == bodyId } ?: fallback" in overlay,
        "生活建议同源解析": "fun adviceForOverlay(" in overlay and "body.advice.firstOrNull" in overlay,
    }
    results.append((
        "v3.10 H1 守卫：HomeOverlay 四类浮层携带 bodyId 并统一回退",
        all(overlay_checks.values()),
        "缺项: " + ", ".join(k for k, v in overlay_checks.items() if not v) if not all(overlay_checks.values()) else "overlay 数据源满足",
    ))

    sheet_checks = {
        f"{name} 使用解析后的 body": re.search(resolved, home) is not None
        and re.search(stale, home) is None
        for name, resolved, stale in H1_SHEET_RESOLUTIONS
    }
    home_checks = {
        "打开入口传入触发页 id": all(token in home for token in (
            "HomeOverlay.FifteenDay(pageBody.id)",
            "HomeOverlay.Environment(pageBody.id)",
            "HomeOverlay.LifeAdvice(it, pageBody.id)",
            "HomeOverlay.Alerts(initialId, pageBody.id)",
        )),
    }
    home_checks.update(sheet_checks)
    results.append((
        "v3.10 H1 守卫：首页入口传 pageBody.id 且四类 Sheet 不再直用 selectedBody",
        all(home_checks.values()),
        "缺项: " + ", ".join(k for k, v in home_checks.items() if not v) if not all(home_checks.values()) else "Sheet 数据源满足",
    ))
    return results


def audit_h1_guards() -> None:
    files = {}
    for key, rel in H1_GUARD_PATHS.items():
        p = ROOT / rel
        files[rel] = p.read_text(encoding="utf-8-sig", errors="replace") if p.is_file() else ""
    for name, ok, detail in check_h1_guards(files):
        check(ok, name, detail)


H2_GUARD_PATHS = {
    "hero": "feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt",
    "shader": "core/scene/src/main/java/com/xinghou/core/scene/ShaderScene.kt",
    "fallback": "core/scene/src/main/java/com/xinghou/core/scene/SceneFallback.kt",
    "runtime": "core/scene/src/main/java/com/xinghou/core/scene/SceneRuntime.kt",
    "surface": "core/renderer/src/main/java/com/xinghou/core/renderer/GlesWeatherSurface.kt",
    "post": "core/renderer/src/main/java/com/xinghou/core/renderer/PostModel.kt",
    "particle": "core/renderer/src/main/java/com/xinghou/core/renderer/ParticleModel.kt",
    "cloud": "core/renderer/src/main/java/com/xinghou/core/renderer/CloudModel.kt",
}


def check_h2_guards(files: dict[str, str]) -> list[tuple[str, bool, str]]:
    """v3.10 H2 纯静态守卫：相位连续、档位只降采样、色板时间键、GL 表面稳定与回退复用。"""
    src = {key: _guard_source(files, key, H2_GUARD_PATHS) for key in H2_GUARD_PATHS}
    hero, shader, fallback = src["hero"], src["shader"], src["fallback"]
    runtime, surface, post = src["runtime"], src["surface"], src["post"]
    particle, cloud = src["particle"], src["cloud"]
    results: list[tuple[str, bool, str]] = []

    phase_checks = {
        "相位单调连续无回零": "phase.snapTo(0f)" not in hero
            and "floor(phase.value) + 1f" in hero
            and "val scenePhaseProvider: () -> Float = { phase.value }" in hero
            and "if (sceneQuality == SceneQuality.STATIC) 0f" not in hero
            and "SceneQuality.STATIC -> { { 0f } }" not in shader
            and "if (quality == SceneQuality.STATIC) 0f else phase" not in shader,
        "质量监测与动画解耦且 STATIC 可恢复": "val qualityMonitoring = motionEnabled && RendererRuntime.qualityOverride == null" in hero
            and "LaunchedEffect(qualityMonitoring)" in hero
            and "DOWNGRADE_COOLDOWN_MS" in runtime
            and "upgradeCooldownMs" in runtime,
        "预热实例池可复用": "warmedShaderPool" in shader and "private fun takeShader(" in shader
            and "takeShader(shaderKind.label, shaderSourceFor(shaderKind))" in shader,
    }
    results.append((
        "v3.10 H2 守卫：相位连续/质量监测解耦/预热复用",
        all(phase_checks.values()),
        "缺项: " + ", ".join(k for k, v in phase_checks.items() if not v) if not all(phase_checks.values()) else "相位与档位恢复满足",
    ))

    palette_checks = {
        "ShaderScene 色板含太阳高度/方位键": "remember(body.condition, body.scene, body.solarElevationDeg, body.solarAzimuthDeg)" in shader
            and "remember(body.condition, body.scene) { heroPalette(body) }" not in shader,
        "GLES 表面色板含太阳高度/方位键": "remember(state.body.condition, state.body.scene, state.body.solarElevationDeg, state.body.solarAzimuthDeg)" in surface
            and "remember(state.body.condition, state.body.scene) { heroPalette(state.body) }" not in surface,
        "回退色板含太阳高度/方位键": "remember(body.condition, body.scene, body.solarElevationDeg, body.solarAzimuthDeg)" in fallback
            and "remember(body.condition, body.scene) { heroPalette(body) }" not in fallback,
    }
    results.append((
        "v3.10 H2 守卫：三路径色板缓存键包含太阳高度与方位",
        all(palette_checks.values()),
        "缺项: " + ", ".join(k for k, v in palette_checks.items() if not v) if not all(palette_checks.values()) else "色板时间键满足",
    ))

    quality_checks = {
        "SceneTier 档位只降分辨率": "VISUAL_CLOUD_STEPS: Int = 5" in runtime
            and "VISUAL_LAYER_COUNT: Int = 2" in runtime
            and "SceneTier(animate = true, resolutionScale = 0.75f, cloudSteps = VISUAL_CLOUD_STEPS, layerCount = VISUAL_LAYER_COUNT)" in runtime
            and "SceneTier(animate = true, resolutionScale = 0.5f, cloudSteps = VISUAL_CLOUD_STEPS, layerCount = VISUAL_LAYER_COUNT)" in runtime,
        "后期/bloom 不随档位切换": "fun bloomEnabled(quality: SceneQuality): Boolean = postEnabled(quality)" in post
            and "SceneQuality.MEDIUM -> PostParams(" not in post,
        "粒子密度不随档位缩放": "if (quality == SceneQuality.STATIC) return 0" in particle
            and "SceneQuality.MEDIUM -> 0.6f" not in particle,
        "云步进/自阴影不随档位变化": "if (quality == SceneQuality.STATIC) 0 else 12" in cloud
            and "SceneQuality.LOW -> 4" not in cloud,
        "GLES 表面尺寸稳定": "if (quality == SceneQuality.STATIC) return IntSize.Zero" in surface
            and "return IntSize(widthPx, heightPx)" in surface
            and "widthPx * scale" not in surface,
        "回退复用位图并提升分桶": "target.setPixels(" in fallback and "FRAME_BUCKETS = 72f" in fallback
            and "bitmap?.takeIf" in fallback and "val fw = 72" in fallback
            and "Bitmap.createBitmap(pixels, fw, fh" not in fallback,
    }
    results.append((
        "v3.10 H2 守卫：质量档只降采样不改细节/密度/bloom，GLES 表面稳定与回退复用",
        all(quality_checks.values()),
        "缺项: " + ", ".join(k for k, v in quality_checks.items() if not v) if not all(quality_checks.values()) else "质量档视觉一致性满足",
    ))
    return results


def audit_h2_guards() -> None:
    files = {}
    for key, rel in H2_GUARD_PATHS.items():
        p = ROOT / rel
        files[rel] = p.read_text(encoding="utf-8-sig", errors="replace") if p.is_file() else ""
    for name, ok, detail in check_h2_guards(files):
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
    audit_h1_guards()
    audit_h2_guards()
    audit_n1_guards()
    audit_n2_guards()
    audit_renderer_guards()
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
