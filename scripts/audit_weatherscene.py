#!/usr/bin/env python3
"""气候展示引擎（core:weatherscene）静态守卫。

校验：
  1. 程序化资产清单、SHA-256、尺寸、体积预算与“无第三方图片”；
  2. 生成脚本不得联网下载/打包第三方素材；
  3. 引擎模型与渲染层关键约束（单 Surface/单线程会话、启动定档、运行期无降档开关、
     无 3D 体积步进/bloom/双引擎开关），旧引擎迁移后不得被新代码引用。
"""
from __future__ import annotations

import hashlib
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
MODULE = ROOT / "core/weatherscene"
ASSETS = MODULE / "src/main/assets/weatherscene"
MANIFEST = ASSETS / "assets_manifest.json"


def read(path: pathlib.Path) -> str:
    try:
        return path.read_text(encoding="utf-8")
    except OSError:
        return ""


def main() -> int:
    results: list[tuple[bool, str, str]] = []

    def check(ok: bool, name: str, detail: str = "") -> None:
        results.append((bool(ok), name, detail))

    settings = read(ROOT / "settings.gradle.kts")
    check('":core:weatherscene"' in settings, "settings 包含 core:weatherscene 模块")

    # ---------- 资产清单 ----------
    manifest_ok = MANIFEST.is_file()
    check(manifest_ok, "资产清单 assets_manifest.json 存在")
    data = json.loads(MANIFEST.read_text(encoding="utf-8")) if manifest_ok else {}
    files = data.get("files", [])
    sources = data.get("sources", [])
    licenses = data.get("licenses", [])
    licenses_ok = all((ROOT / "core/weatherscene/src/main/assets" / rel).is_file() for rel in licenses) and len(licenses) == 2
    check(data.get("thirdParty") is False and data.get("procedural") is True
          and sources == [] and licenses_ok,
          "资产清单标记自研程序化体积云，不再含第三方云图来源，保留雪花参考许可证",
          f"sources={len(sources)} licenses={licenses}")
    check(len(files) >= 16, "资产文件数量达到清单要求（三云型/雪图集/噪声/整景叠加）", f"count={len(files)}")

    total_bytes = 0
    hash_ok = True
    dims_ok = True
    for item in files:
        path = ASSETS / item.get("name", "")
        if not path.is_file():
            hash_ok = False
            continue
        raw = path.read_bytes()
        total_bytes += len(raw)
        if len(raw) != item.get("bytes") or hashlib.sha256(raw).hexdigest() != item.get("sha256"):
            hash_ok = False
        width = int.from_bytes(raw[16:20], "big")
        height = int.from_bytes(raw[20:24], "big")
        if (width, height) != (item.get("width"), item.get("height")):
            dims_ok = False
    check(hash_ok, "资产字节数与 SHA-256 与清单一致")
    check(dims_ok, "资产 PNG 尺寸与清单一致")
    check(total_bytes == data.get("totalBytes") and total_bytes > 0,
          "资产总体积与清单一致（体积云切片预算不设上限）", f"totalBytes={total_bytes}")

    listed = {item.get("name") for item in files}
    actual = {p.name for p in ASSETS.iterdir() if p.suffix.lower() in {".png", ".webp", ".jpg", ".jpeg"}}
    check(actual == listed, "资产目录仅包含清单内图片", f"extra={sorted(actual - listed)} missing={sorted(listed - actual)}")
    module_images = [
        p for p in MODULE.rglob("*")
        if p.is_file() and "build" not in p.relative_to(MODULE).parts
        and p.suffix.lower() in {".png", ".webp", ".jpg", ".jpeg"}
    ]
    check(all(p.parent == ASSETS and p.name in listed for p in module_images),
          "core/weatherscene 无清单外图片资产")

    banks = data.get("cloudBanks", [])
    check(len(banks) == 3 and {b.get("name") for b in banks} == {
        "cloud_overcast.png", "cloud_cumulonimbus.png", "cloud_thin.png"
    } and all(
        b.get("width") == 1440 and b.get("height") == 810
        and b.get("model") == "volumetric_rgba_sheet"
        and b.get("channels") == "R=depth,G=light,B=density,A=coverage"
        for b in banks
    ),
          "三张自研体积云切片：阴天/积雨云/薄云（1440x810，深度/受光/密度/覆盖通道）")
    snow = next((i for i in files if i.get("name") == "snow_atlas.png"), None)
    rain = next((i for i in files if i.get("name") == "rain_streak.png"), None)
    check(snow is not None and snow.get("width") == 256 and snow.get("height") == 256
          and data.get("sprites", {}).get("snowAtlas") == [256, 256]
          and rain is not None and rain.get("width") == 32 and rain.get("height") == 128,
          "降水粒子贴图：四格雪花图集 256x256 + 雨丝 32x128")
    lut = next((i for i in files if i.get("name") == "noise_lut.png"), None)
    check(lut is not None and lut.get("width") == 256 and lut.get("height") == 256,
          "噪声 LUT 为 256x256")
    for rel, must in [
        ("core/weatherscene/src/main/assets/licenses/skycons_PUBLIC_DOMAIN.txt", ["Public Domain", "Skycons"]),
        ("core/weatherscene/src/main/assets/licenses/meteocons_MIT.txt", ["MIT License", "Bas Milius"]),
    ]:
        text = read(ROOT / rel)
        check(all(m in text for m in must), f"许可证文件内容完整：{rel}", "")

    # ---------- 生成脚本 ----------
    script = read(ROOT / "scripts/build_weather_assets.py")
    check("urlopen" not in script and "requests" not in script and "http://" not in script and "https://" not in script,
          "资产生成脚本无联网下载逻辑")
    check("PIL" in script and "from PIL import Image" in script and "sha256" in script,
          "资产生成脚本使用离线 PIL 烘焙并输出 SHA-256")
    check('seed' in script and 'SEED = 20261227' in script, "资产生成使用固定种子")
    bake = read(ROOT / "scripts/bake_volumetric_clouds.py")
    check("from PIL import Image" in bake and "cloud_overcast.png" in bake
          and "cloud_cumulonimbus.png" in bake and "cloud_thin.png" in bake
          and "urlopen" not in bake and "http://" not in bake and "https://" not in bake,
          "体积云切片由离线程序化烘焙脚本生成（无联网下载）")
    check(not (ROOT / "scripts/import_reference_weather_assets.py").exists()
          and not (ROOT / "scripts/weather_sources.lock.json").exists()
          and not (ASSETS / "sources_manifest.json").exists()
          and not (ROOT / "core/weatherscene/src/main/assets/licenses/polyhaven_CC0.txt").exists(),
          "旧第三方云图导入脚本、锁定清单与来源清单已移除")
    attr = read(ROOT / "feature/settings/src/main/res/raw/attribution.txt")
    check("自研程序化体积云" in attr and "Skycons" in attr and "Meteocons" in attr and "Bas Milius" in attr
          and "Poly Haven" not in attr,
          "应用内署名声明自研体积云并保留雪花形态参考许可")

    # ---------- 新引擎模型约束 ----------
    src_dir = MODULE / "src/main/java/com/xinghou/core/weatherscene"
    sources = {p.name: read(p) for p in src_dir.glob("*.kt")}
    all_model = "\n".join(sources.values())
    check("WeatherSceneAdapter" in all_model and "FramePlanner" in all_model and "WeatherPresets" in all_model,
          "存在适配层、帧计划与预设表")
    check("QualityTier" in all_model and all(t in all_model for t in ["HIGH", "MEDIUM", "LOW", "LITE", "STATIC"]),
          "质量档包含 HIGH/MEDIUM/LOW/LITE/STATIC")
    check("DeviceTierSelector" in all_model and "WeatherSceneRuntime" in all_model,
          "启动时一次性定档入口存在")
    check("SceneSessionStateMachine" in all_model, "会话状态机纯模型存在")
    # 运行期禁止自动降档：不得出现按帧耗时降档的 selector / onFrame 降档逻辑
    check("SceneQualitySelector" not in all_model and "downgrade(" not in all_model and "onFrame(" not in all_model,
          "新引擎不存在运行期自动降档实现")
    check("GLES30" not in all_model and "sampler3D" not in all_model and "glTexImage3D" not in all_model,
          "新引擎模型不包含 3D 纹理步进依赖")

    gl_dir = src_dir / "gl"
    gl_sources = {p.name: read(p) for p in gl_dir.glob("*.kt")} if gl_dir.is_dir() else {}
    ui_source = read(src_dir / "WeatherSceneUi.kt")
    if gl_sources:
        gl_all = "\n".join(gl_sources.values())
        check("SceneSession" in gl_all and "class SceneSession(" in gl_all, "GL 渲染层存在单会话入口 SceneSession")
        check("sampler3D" not in gl_all and "glTexImage3D" not in gl_all,
              "GL 渲染层无 3D 纹理与采样器")
        shader_src = read(gl_dir / "SceneShaders.kt")
        check("sampler3D" not in shader_src and "gl_FragDepth" not in shader_src and "applyPrecip" in shader_src,
              "新着色器无 3D 步进与深度前景层，含统一屏幕降水")
        check("applyCloudBank(" in shader_src and "uCloudOvercast" in shader_src
              and "uCloudCumulo" in shader_src and "uCloudThin" in shader_src
              and "uCloudLayerA" in shader_src and "uSkyVisibility" in shader_src
              and "uSunVisible" in shader_src and "gasDeckScene(" in shader_src
              and "texture(uSnowTex, (cellUV + q) * 0.5).a" in shader_src
              and "texture(uRainTex, vec2(qx, qy)).a" in shader_src,
              "云层为三云型主图分层染色 + 雪花图集/雨丝精灵采样，含天空可见度与气态行星分支")
        adapter_src = read(src_dir / "WeatherSceneAdapter.kt")
        check("enum class SkyVisibility" in all_model and "GAS_OPAQUE" in all_model
              and "fun visibilityFor(kind: SceneKind)" in adapter_src
              and "fun screenSunPosition(" in adapter_src
              and "SkyVisibility.GAS_OPAQUE" in adapter_src and "SkyVisibility.HAZE_SKY" in adapter_src
              and "SkyVisibility.AIRLESS" in adapter_src and "SkyVisibility.EMISSIVE" in adapter_src
              and "uShowMoon" in shader_src and "uShowMoon > 0.5" in shader_src
              and "uStarIntensity" in shader_src,
              "天空光源守卫：开放天空/浓霾/真空/气态全气体/自发光五类规则，太阳方位高度映射与月亮单独开关")
        check("GlesCloudOverlay" not in gl_all and "SkyProgram" not in gl_all,
              "GL 渲染层不引用旧引擎")
        check(gl_all.count("AndroidEmbeddedExternalSurface") == 0 and ui_source.count("AndroidEmbeddedExternalSurface(") == 1,
              "整个新引擎仅一处外接 Surface 宿主（单 Surface）")
        check("GlesWeatherSurface" not in ui_source and "GlesCloudOverlay" not in ui_source and "WeatherVeil" not in ui_source,
              "Compose 宿主不引用旧引擎或前景层")
        check("rememberWeatherSceneSession" in ui_source and "WeatherSceneSessionHolder" in ui_source,
              "会话容器可跨路由保活（Holder）")
        ui_code = re.sub(r"/\*.*?\*/|//[^\n]*", "", ui_source, flags=re.S)
        check("LazyColumn" not in ui_code and "item(" not in ui_code and "WeatherSceneHost(" in ui_source,
              "场景宿主不放入列表条目")
        feature_home = "\n".join(
            read(p) for p in (ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather").rglob("*.kt")
        )
        check("WeatherSceneHost(" in feature_home and "GlesWeatherSurface" not in feature_home
              and "GlesCloudOverlay" not in feature_home and "WeatherVeil" not in feature_home,
              "首页仅通过新宿主接入场景，无旧前景层/旧表面")

    # 通用天体气候动画守卫（B1–B6）：发光体表、云型分流、材质降水、统一渐变与底部柔光
    star_src = read(src_dir / "StarCatalog.kt")
    planner_src = read(src_dir / "FramePlanner.kt")
    program_src = read(src_dir / "gl/SceneGlProgram.kt")
    shader_src2 = read(src_dir / "gl/SceneShaders.kt")
    home_src = read(ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt")
    dock_src = read(ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/FloatingDock.kt")
    check("fun illuminatorFor(" in star_src and "DISPLAY_CAP_DEG = 4.2f" in star_src
          and "fun displayAngularDeg(" in star_src and "exo_hd_189733b" in star_src
          and "wasp_76b" in star_src and "k2_141b" in star_src
          and "vec3 skyIrradiance(" in shader_src2 and "skyIrradiance(sceneUv, aspect)" in shader_src2
          and "TransitionMask.fadeRange(" in ui_source and "TransitionMask.fadeRange(" in program_src
          and "clamp(y / 0.5, 0.0, 1.0)" in shader_src2
          and "smoothstep(0.0, 0.5, y)" not in shader_src2
          and "uIllumHalo" in shader_src2 and "uIllumIntensity" in shader_src2,
          "通用发光体守卫：宿主恒星表/可读上限/气态行星漫射照度、统一渐变停靠点与过渡范围")
    check("fun cloudMorphFor(" in planner_src and "CloudMorph.ASH_PLUME" in planner_src
          and "CloudMorph.SO2_PLUME" in planner_src and "CloudMorph.EXO_HAZE" in planner_src
          and "fun overlayNameFor(" in planner_src and "PrecipKind.GLASS_RAIN -> \"glass_rain\"" in planner_src
          and "applyAshCloud(" in shader_src2 and "applySo2Plume(" in shader_src2 and "applyExoHaze(" in shader_src2
          and "uCloudMorph" in shader_src2 and "uCloudMorph" in program_src,
          "通用气候云系守卫：熔岩/木卫一/系外专属程序化云系，禁止非地球天体误用地球云图")
    check("glassRainLayer(" in shader_src2 and "ironRainLayer(" in shader_src2
          and "rockRainLayer(" in shader_src2 and "methaneRainLayer(" in shader_src2
          and "exoticPrecip(" not in shader_src2
          and "uPrecip.x" in shader_src2,
          "材质降水守卫：玻璃/铁/岩/甲烷雨独立着色器通道，不再共用粗条纹 exoticPrecip")
    check("dockScrimExtra" in home_src and "colorStops = arrayOf(" in home_src
          and "Brush.verticalGradient" in dock_src and "colors.control.copy(alpha = 0.66f)" in dock_src,
          "底部渐变守卫：底部暗角 scrim 扩展区与柔光 Dock 渐变底")
    foreground_src = read(ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather/home/ClimateForegroundOverlay.kt")
    after_hero = home_src.split("HomeHero(", 1)[1] if "HomeHero(" in home_src else ""
    check("ClimateForegroundOverlay(" in home_src
          and "fun ClimateForegroundOverlay(" in foreground_src
          and "drawTexturedCloudVeil(" in foreground_src and "drawRainForeground(" in foreground_src
          and "drawCloudVeils(" not in foreground_src and "drawOval(" not in foreground_src
          and "drawSnowForeground(" in foreground_src and "drawGlassForeground(" in foreground_src
          and "ClimateForegroundOverlay(" in after_hero,
          "气候前景遮挡守卫：英雄区文字之上叠加漂移云带与材质降水（小米式云穿文字效果），调用顺序位于 HomeHero 之后")
    check("bake_volumetric_clouds.py" in read(ROOT / "scripts/build_weather_assets.py")
          and "R=depth,G=light,B=density,A=coverage" in read(MANIFEST)
          and "tileH" in shader_src2 and "tex2" in shader_src2,
          "体积云切片守卫：离线烘焙四通道云片，着色器双采样深度视差与平铺")
    check("solarEnvelope(sceneUv, aspect, uTime)" in shader_src2
          and "float activity = uPhenD.z" in shader_src2
          and all(term not in shader_src2 for term in ("addSunDisc", "sunPhotosphere", "moonDisc",
                  "discPresence", "discR", "diskMask", "photonRing"))
          and "drawLocalAtmosphere(" in ui_source and "key(overlayName)" in ui_source,
          "第一人称守卫：活动度驱动局部喷发，静态图隔离，不允许日月盘或天体模型回流")
    check("if (air > 0.0)" in shader_src2 and "float fast = vnoise(" in shader_src2
          and "float slow = vnoise(" in shader_src2 and "uScintillation, low" in shader_src2
          and 'setFloat("uScintillation", plan.scintillation)' in program_src,
          "星闪守卫：逐星快慢噪声，由大气参数开启而非真空同步呼吸")
    check("TransitionMask.foregroundAlpha(y)" in read(src_dir / "SceneForegroundCloud.kt")
          and "anchorY = 1f" in foreground_src and "continuousPan = true" in foreground_src
          and foreground_src.count("TransitionMask.foregroundAlpha(") >= 6,
          "交接守卫：前景纹理底缘与各材质粒子提前羽化，浮点平移不丢底边")

    # R1–R5 交互、过渡与性能收口守卫
    home_src = read(ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt")
    manage_src = read(ROOT / "feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt")
    nav_src = read(ROOT / "app/src/main/java/com/xinghou/weather/XinghouNavHost.kt")
    hero_trans_src = read(ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SceneHeroTransition.kt")
    thumb_src = read(ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SceneThumbnail.kt")
    swipe_src = read(ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather/home/PageSwipeBackdrop.kt")
    snap_src = read(src_dir / "WeatherSceneSnapshots.kt")
    pred_src = read(ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/PredictiveBack.kt")
    ui_callbacks_src = read(src_dir / "WeatherSceneUi.kt")
    session_gl_src = read(src_dir / "gl/SceneSession.kt")
    program_gl_src = read(src_dir / "gl/SceneGlProgram.kt")
    egl_src = read(src_dir / "gl/SceneEglCore.kt")
    motion_src = read(ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/MotionTokens.kt")
    selection_src = read(ROOT / "core/domain/src/main/kotlin/com/xinghou/core/domain/selection/SelectionFeedbackPolicy.kt")

    check(not (ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SharedElement.kt").exists()
          and "SharedTransitionLayout" not in nav_src and "sharedCityElement" not in nav_src
          and "EnterTransition.None" in nav_src and "scaleIn(" not in nav_src
          and "selectionFeedbackDelayMillis" not in manage_src and "beginSelection(" in manage_src
          and "consumeInstantPagerSelect(" in home_src and "instantSelectBodyId" in hero_trans_src
          and "playExpand(" in manage_src and "playExpand(" in read(
              ROOT / "feature/locations/src/main/java/com/xinghou/feature/locations/AddDestinationScreen.kt"),
          "R1 单一城市过渡守卫：无共享元素/整页缩放并存、无 180ms 延迟，管理页选城返回直接对齐 Pager")

    check("Canvas(" in hero_trans_src and "val p = state.progress.coerceIn(0f, 1f)" in hero_trans_src
          and "val p = if (targetReady) state.progress" not in hero_trans_src
          and "withTimeoutOrNull(600)" in hero_trans_src
          and "heroExpand = spring<Float>(dampingRatio = 0.88f, stiffness = 174f)" in motion_src
          and "heroCollapse = spring<Float>(dampingRatio = 0.90f, stiffness = 156f)" in motion_src
          and "snapshots.request(" in hero_trans_src,
          "R1 转场绘制守卫：进度只在 Canvas 绘制阶段读取、弹簧 token、定格帧源，不逐帧重组/重排")

    check("fun onSurfaceDetached()" in session_gl_src and "callbacks.onSurfaceDetached()" in session_gl_src
          and "fun setFrame(frame: SceneFrame)" in session_gl_src
          and 0 <= ui_callbacks_src.find("session.setFrame(latestFrame())") < ui_callbacks_src.find("session.attachSurface(surface, width, height)")
          and "override fun onSurfaceDetached()" in ui_callbacks_src
          and "requestSnapshotFor(" in session_gl_src and "renderSnapshot(" in program_gl_src
          and "GL_FRAMEBUFFER_COMPLETE" in program_gl_src and "EGL_PBUFFER_BIT" in egl_src,
          "R1/R5 表面生命周期与定格帧引擎守卫：分离状态回调、首帧带计划、pbuffer/FBO 离屏渲染")

    check("class WeatherSceneSnapshotCache" in snap_src and "DEFAULT_CARD_BYTES = 3 * 1024 * 1024" in snap_src
          and "DEFAULT_PORTRAIT_BYTES = 5 * 1024 * 1024" in snap_src
          and "QualityTier.LOW || tier == QualityTier.LITE) 180 else 270" in snap_src
          and "sceneSnapshotSize(" in hero_trans_src and "cardSnapshotSize(" in hero_trans_src
          and "cardSnapshotSize(" in thumb_src
          and "LocalWeatherSceneSnapshots" in thumb_src and "snapshots.request(" in thumb_src
          and "LruCache<String, ImageBitmap>(6)" in ui_callbacks_src and "keepIds" in home_src,
          "R5 定格帧与内存预算守卫：缓存 6 张、低档位 180 宽、首页只保留相邻引用、静态回退缓存 6 张")

    # 卡片等比裁剪与宽幅不透明定格帧守卫（修复竖屏帧横向拉伸回归）
    draw_src = read(src_dir / "SceneImageDraw.kt")
    check("fun cropRectForAspect(" in draw_src and "fun DrawScope.drawImageCover(" in draw_src
          and "max(dstW.toFloat() / srcW.toFloat(), dstH.toFloat() / srcH.toFloat())" in draw_src
          and draw_src.count("drawImage(") == 3
          and "translate(left = -shift)" in draw_src and "IntSize(crop.width + 2, crop.height)" in draw_src
          and "fun panCoverCrop(" in draw_src
          and draw_src.count("srcOffset = IntOffset(crop.left, crop.top)") == 2
          and "drawImageCover(" in thumb_src and "opaque = true" in thumb_src
          and "drawImageCover(" in ui_callbacks_src
          and hero_trans_src.count("drawImageCover(") >= 2
          and "drawImagePanCover(" in swipe_src and "srcOffset = IntOffset.Zero" not in swipe_src
          and "srcOffset = IntOffset.Zero" not in thumb_src
          and "srcOffset = IntOffset.Zero" not in ui_callbacks_src
          and "srcOffset = IntOffset.Zero" not in hero_trans_src
          and "opaque: Boolean = false" in session_gl_src
          and "opaque = opaque" in program_gl_src
          and "if (opaque) 1f else fadeStart" in program_gl_src,
          "卡片宽高比守卫：统一 cover 等比裁剪、卡片宽幅不透明定格帧，禁止竖屏定格帧直接铺满卡片/转场矩形")

    # 冷启动分层与纹理延迟解码守卫
    main_src = read(ROOT / "app/src/main/java/com/xinghou/weather/MainActivity.kt")
    splash_src = read(ROOT / "app/src/main/java/com/xinghou/weather/SplashScreen.kt")
    foreground_src2 = read(src_dir / "SceneForegroundCloud.kt")
    repo_impl_src = read(ROOT / "core/data/src/main/java/com/xinghou/core/data/OfflineWeatherRepository.kt")
    repo_iface_src = read(ROOT / "core/domain/src/main/kotlin/com/xinghou/core/domain/repository/WeatherRepository.kt")
    app_gradle_src = read(ROOT / "app/build.gradle.kts")
    root_gradle_src = read(ROOT / "build.gradle.kts")
    check("if (navReady) XinghouNavHost(container = container, sceneHolder = sceneHolder)" in main_src
          and "status.surfaceReady || status.staticReady" in main_src
          and "handoffAlpha = xinghouAnimateFloatAsState(" in home_src
          and "status.staticReady = true" in ui_source
          and "withTimeoutOrNull(850L)" in main_src and "withTimeoutOrNull(2500L)" in main_src
          and main_src.index("navReady = true") < main_src.index("status.surfaceReady") < main_src.index("showSplash = false")
          and "kotlinx.coroutines.delay(480L)" in main_src
          and "observeReady().first { it }" in main_src
          and "observeSelectedBody()" in main_src and "filterNotNull()" in main_src
          and "tween(480, easing =" in splash_src
          and "fun ensureMipmaps()" in program_gl_src
          and "post { runCatching { program?.ensureMipmaps() } }" in session_gl_src
          and "if (src.width > 360)" in foreground_src2
          and "fun observeReady(): Flow<Boolean>" in repo_iface_src
          and "displayBodies" in repo_impl_src and "readyState.value = true" in repo_impl_src
          and "collectLatest { (ids, now) -> refreshSavedWeather(ids, now) }" in repo_impl_src,
          "冷启动守卫：开屏等首份数据就绪、两段式首屏（先选中后其余）、云片 mipmap 延后首帧、前景纹理 360 宽")

    # 管理点击预热与快速连点守卫
    manage_src = read(ROOT / "feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt")
    hero_state_src = read(ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SceneHeroTransition.kt")
    check("snapshotFlow { listState.layoutInfo.visibleItemsInfo.map { it.index } }" in manage_src
          and "snapshots.request(plan, w, h, heroFraction, opaque = true)" in manage_src
          and "withContext(Dispatchers.Default) { bodies.map { planFor(it) } }" in manage_src
          and "val contentReveal: () -> Float =" in home_src
          and ".graphicsLayer { alpha = contentReveal() }" in home_src
          and "val revealLayerActive =" in home_src
          and "RAPID_TAP_LOCK_NANOS" in hero_state_src,
          "管理点击守卫：可见卡片预热（后台规划）、正文后段 layer 淡入且仅过渡期挂层、快速连点同目标锁")

    # 启动速度对齐守卫：目录二进制缓存、Application 非关键初始化后置、configChanges、Baseline Profile
    loader_src = read(ROOT / "core/data/src/main/java/com/xinghou/core/data/CatalogAssetLoader.kt")
    codec_src = read(ROOT / "core/data/src/main/java/com/xinghou/core/data/CatalogCodec.kt")
    app_src = read(ROOT / "app/src/main/java/com/xinghou/weather/XinghouApplication.kt")
    manifest_src = read(ROOT / "app/src/main/AndroidManifest.xml")
    baseline_path = ROOT / "app/src/main/baseline-prof.txt"
    baseline_text = read(baseline_path) if baseline_path.is_file() else ""
    check("object CatalogCodec" in codec_src
          and "fun encode(catalog: CatalogDto): ByteArray" in codec_src
          and "fun decode(bytes: ByteArray): CatalogDto?" in codec_src
          and "CatalogCodec.decode(" in loader_src and "CatalogCodec.encode(" in loader_src
          and "catalog binary cache hit" in loader_src and "catalog_cache_" in loader_src,
          "目录缓存守卫：二进制编解码与升级失效缓存，冷启动跳过 1.28MB JSON 解析")
    check("delay(STARTUP_DEFERRED_WORK_MS)" in app_src
          and "STARTUP_DEFERRED_WORK_MS = 1200L" in app_src
          and "manager.getAppWidgetIds(" in app_src
          and "if (ids.isEmpty()) return@collect" in app_src,
          "启动后置守卫：Application 预警/小组件初始化延后且无小组件时不落盘")
    check('android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden|uiMode"' in manifest_src,
          "Activity 防重建守卫：旋转/尺寸变化不重建 MainActivity，不重放开屏与 GL 会话")
    check(baseline_path.is_file() and len(baseline_text.strip().splitlines()) >= 8
          and "Lcom/xinghou/weather/MainActivity;" in baseline_text
          and "Lcom/xinghou/core/data/CatalogAssetLoader;" in baseline_text
          and "Lcom/xinghou/core/domain/climate/ClimateEngine;" in baseline_text
          and "libs.androidx.profileinstaller" in app_gradle_src,
          "Baseline Profile 守卫：启动热路径基线配置与 profileinstaller 运行时安装依赖")

    # 用户点名问题回归守卫：温度整数/雪向下/吸顶栏不透明/横滑双向/展开叠层/回调校验
    temp_src = read(ROOT / "core/model/src/main/kotlin/com/xinghou/core/model/TemperatureFormatter.kt")
    header_src = read(ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/PinnedBlurHeader.kt")
    special_catalog = read(ROOT / "core/data/src/main/assets/offline/catalog_special_v11.json")
    check("abs(shown - rounded)" not in temp_src
          and "grouped(shown.roundToLong())" in temp_src
          and "地表 94 K" in read(ROOT / "scripts/build_special_catalog.py")
          and "地表 94 K" in special_catalog and "93.7 K" not in special_catalog,
          "温度守卫：formatKelvin 取整不出现小数点，特殊目录土卫六 94 K")
    check("p.y -= uTime * speed;" in shader_src2
          and "p.y += uTime * speed" not in shader_src2
          and "uv.x * aspect - uv.y * windSlope" in shader_src2,
          "降雪方向守卫：GL 背景雪随时间向下飘落（与雨/前景雪一致）")
    check("background(colors.canvas)" in header_src
          and "copy(alpha = 0.90f)" not in header_src
          and "slideInVertically" not in home_src and "slideOutVertically" not in home_src,
          "吸顶栏守卫：不透明画布底 + 仅淡入淡出，杜绝滚动透出残影")
    atmosphere_src = read(ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather/home/SwipeAtmosphereLayer.kt")
    check("swipeFrame(" in swipe_src and "swipeFrame(" in atmosphere_src
          and "frame.spatialT" in swipe_src
          and "pan = t.coerceIn(-1f, 1f)" in swipe_src
          and "pan = -(1f - t)" in swipe_src
          and "val zoom = 1f + (SWIPE_BACKDROP_ZOOM - 1f) * cover" in swipe_src
          and "alpha = sceneOverlayAlpha(" in hero_trans_src
          and "drawImageCover(image = wideCardImage, dstOffset = dstOffset, dstSize = dstSize)" in hero_trans_src
          and "alpha = if (wideCardImage != null) heroWeight(p, active.direction) else 1f" in hero_trans_src
          and "fullBleed = plan.tier.liveSwipe && !opaque" in program_gl_src,
          "双向横滑与展开叠层守卫：位置驱动 spatialT 契约（翻转点连续、位置视差双向同式）"
          "+ zoom 随 cover 渐变无固定过扫 + 展开卡帧/Hero 交叉淡化平滑汇入")
    check("if (activeToken === requestToken) snapshot = image" in thumb_src
          and "livePages.any { it.id == page.id }" in home_src
          and "if (layerPaused || !needsFrames) return@LaunchedEffect" in foreground_src
          and "drawImagePanCover(" in foreground_src
          and "drawImagePanCover(" in swipe_src and "SWIPE_BACKDROP_ZOOM" in swipe_src
          and "fun panCoverCrop(" in draw_src and "fun DrawScope.drawImagePanCover(" in draw_src
          and "dstOffset = IntOffset(baseX" not in foreground_src
          and "if (!drawFrame()) handleSurfaceLostDuringDraw()" in session_gl_src
          and "isPagerCovered(pagerState.currentPageOffsetFraction, pagerState.isScrollInProgress)" in home_src
          and "collectLatest { covered ->" in home_src,
          "回调与最终帧守卫：过期定格帧回调拦截、前景/横滑用源窗口平移避免负偏移亮线、GL 滚出后补画最终帧、覆盖层 collectLatest")
    host_ui_src = read(src_dir / "WeatherSceneUi.kt")
    frame_src = read(src_dir / "SceneFrame.kt")
    check("val covered = useSnapshots && isPagerCovered(" in home_src
          and "paused || !sceneForeground || covered" in home_src
          and home_src.count(".setPaused(") == 1 and ".setPaused(" not in host_ui_src
          and "swipeTime.floatValue" in atmosphere_src
          and "drawRainForeground(w, h, 2.4f" not in atmosphere_src
          and "sceneClock.advance(dt)" in session_gl_src
          and "phaseBaseSeconds" not in session_gl_src
          and "scheduleSurfaceRetry()" in session_gl_src and "lastSurface" in session_gl_src,
          "停稳收敛守卫：仅低档定格帧允许横滑暂停、开卡/前后台暂停单写者、共用 GL 时钟、Surface 有限次自愈")
    window_draw = program_gl_src.split("fun draw(", 1)[1].split("fun renderSnapshot(", 1)[0]
    check("SceneFrame.between(" in home_src and "swipe.spatialT" in home_src
          and "snapshotFlow { latestFrame() }" in host_ui_src
          and "prog.draw(currentFrame, width, height, sceneClock)" in session_gl_src
          and window_draw.count("drawInternal(") == 2 and "frame.right ?: return" in window_draw
          and "readPixels(" not in window_draw and "ensureFramebuffer(" not in window_draw
          and "GLES20.GL_CONSTANT_ALPHA, GLES20.GL_ONE_MINUS_CONSTANT_ALPHA" in program_gl_src
          and "mixWeight = frame.rightWeight" in window_draw
          and "leftOffset - 1f" in frame_src and "clock.time(right.plan.bodyId)" in window_draw,
          "实时横滑：位置与两页视口一次提交，窗口双绘制恒定权重混合，端点单绘制，无 FBO 读回")
    live_veil = atmosphere_src.split("fun SwipeAtmosphereLayer(", 1)[0]
    check('setFloat("uSwipeOffset", swipeOffset)' in program_gl_src
          and '"uSwipeOffset"' in program_gl_src.split("val UNIFORM_NAMES =", 1)[-1]
          and "abs(uSwipeOffset)" in shader_src2 and "density *= layerPresence(" in shader_src2
          and "s.a *= layerPresence(lf)" in shader_src2 and "weight * layerPresence(depth)" in shader_src2
          and "discPresence()" not in shader_src2 and "LiveCloudVeil(" in home_src
          and "session.sceneTime(" in live_veil and "drawRainForeground(" not in live_veil
          and re.search(r"if \(!pagePlan.tier.liveSwipe\) \{\s*ClimateForegroundOverlay\(", home_src),
          "气候层守卫：偏移 uniform 注册/下发、逐像素云深、雾层与粒子分层退场，日月不双曝、实时前景不重复降水")
    check("isMinifyEnabled = true" in app_gradle_src
          and "isMinifyEnabled = false" not in app_gradle_src
          and "gradle.startParameter.isOffline" in root_gradle_src
          and "androidx.activity:activity:1.9.2" in root_gradle_src,
          "release R8 守卫：release 启用 R8，离线构建跳过 lint/注解链路且统一依赖版本")

    # 跨视口统一投影与确定性相位守卫
    check("float refAspect = 0.4615;" in shader_src2
          and "float worldU = (uv.x - 0.5) * (aspect / refAspect) + 0.5;" in shader_src2
          and "float tileW = tileH * sheetAspect / refAspect;" in shader_src2
          and "float worldCenterX = 0.64 * 0.4615;" in shader_src2
          and "opaqueCard" not in shader_src2
          and "fun deterministicSceneTime(" in snap_src
          and "timeSeconds = currentTask.timeSeconds" in snap_src
          and "timeSeconds: Float? = null" in session_gl_src,
          "跨视口投影守卫：卡片/首页统一世界坐标与云纹密度、定格帧同源确定性相位")

    # T1 双源同语义守卫（可证伪旧实现：快照私有 scrim 曲线 / 预乘双乘变暗 / 10 分钟桶陈旧相位 / 2.4f 常量重启）
    gl_program_src = read(src_dir / "gl/SceneGlProgram.kt")
    climate_src = read(ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather/home/ClimateForegroundOverlay.kt")
    check("smoothstep(0.22, 1.0, dissolve)" not in shader_src2
          and shader_src2.count("col = mix(scrim, col, 1.0 - dissolve);") == 2
          and "((r * 255) / a)" in gl_program_src
          and "((g * 255) / a)" in gl_program_src
          and "((b * 255) / a)" in gl_program_src
          and "session?.snapshotTime(plan.bodyId)" in snap_src
          and "deterministicSceneTime(bodyId, epochMillis)" in frame_src
          and "liveBucketSceneTime(" not in snap_src
          and "kotlinx.coroutines.delay(20_000L)" in home_src
          and "deterministicSceneTime(activePlan.bodyId, System.currentTimeMillis())" in home_src
          and "initialPhaseSeconds" in atmosphere_src
          and "deterministicSceneTime(plan.bodyId, System.currentTimeMillis())" in climate_src,
          "双源同语义守卫：快照/live 共用 scrim 溶解曲线、readPixels unpremultiply 防二次预乘、"
          "透明帧按会话时间分桶、低档 20s 周期刷新（禁 2.4f 常量重启）")

    # 金星硫酸云幕与静态叠加图软边守卫（修复椭圆雾块与矩形硬边）
    asset_script = read(ROOT / "scripts/build_weather_assets.py")
    check('Image.new("L", (bw, bh), 0)' in asset_script
          and "CloudMorph.VENUS_DECK" in planner_src
          and "applyVenusDeck(" in shader_src2
          and "uPhenD.x" in shader_src2,
          "金星云幕与叠加图守卫：软边窗口从全透明起步，金星走纬向超自转硫酸云带而非低频椭圆雾块")

    # 横滑两段淡变与页面级前景层守卫（消除中间竖缝，对齐小米先淡出后淡入层次）
    atmosphere_src = read(ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather/home/SwipeAtmosphereLayer.kt")
    check("swipeLayers(" in swipe_src
          and "alpha = (cover * layers.leftFade).coerceIn(0f, 1f)" in swipe_src
          and "alpha = (cover * layers.rightFade).coerceIn(0f, 1f)" in swipe_src
          and "layers.bridgeBlur" in swipe_src
          and swipe_src.count("alpha = cover,") >= 2
          and "SwipeAtmosphereLayer(" in home_src
          and "coverAlpha = { swipeCover.value }" in home_src
          and "val ownAlpha = (1f - coverAlpha().coerceIn(0f, 1f))" in foreground_src
          and "fun SwipeAtmosphereLayer(" in atmosphere_src,
          "横滑层次守卫：位置驱动左右页淡出/淡入 + 全层（含底部渐变）统一乘 cover，禁止每页前景在页边界硬裁断")

    # 停稳偏移归零与过渡期同步守卫
    domain_settle_src = read(ROOT / "core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/PagerSettlementPolicy.kt")
    check("fun shouldSnapOffset(" in domain_settle_src
          and "fun allowAnimatedExternalScroll(" in domain_settle_src
          and "fun swipeLayers(" in domain_settle_src
          and "shouldSnapOffset(offset, pagerState.isScrollInProgress)" in home_src
          and "allowAnimatedExternalScroll(heroTransition?.active != null" in home_src,
          "Pager 归零守卫：停稳残留瞬时归零、过渡期禁止 animateScrollToPage、两段淡变纯函数")

    # 预警时间锚点守卫：按发生/预测生效时刻显示，不用入口生成时间冒充更新
    presentation_src = read(ROOT / "core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/AlertPresentation.kt")
    meta_body = presentation_src.split("fun alertMetaParts", 1)[1].split("return parts", 1)[0]
    check("alert.validFromMillis" in meta_body
          and "onset != null && onset > nowMillis + 60_000L" in meta_body
          and "预计生效" in meta_body
          and '"已生效"' in meta_body
          and '"持续生效"' in meta_body
          and '"常驻"' in meta_body
          and 'parts += "${timeFormatter.format(updated)} 更新"' not in meta_body.split("when {", 1)[0],
          "预警时间锚点守卫：元信息以预测生效/已发生时刻为起点，长期/常驻不显示入口生成时间更新")

    check("tier.usesGl && !tier.liveSwipe" in home_src and "if (!useSnapshots || sceneSession == null" in home_src
          and re.search(r"if \(useSnapshots\) \{\s*PageSwipeBackdrop\(", home_src)
          and "showStaticBackdrop" not in home_src
          and "fallbackAlpha" not in home_src and "beyondViewportPageCount = 1" in home_src
          and "scale = 1f - 0.04f * distance" not in home_src and "alpha = 1f - 0.35f * distance" not in home_src
          and "snapshots: Map<String, ImageBitmap>" in swipe_src and "drawImagePanCover(" in swipe_src
          and "animationPaused" not in swipe_src,
          "R2 低档横滑回退：全屏同源定格帧位移/视差/交叉淡化，无页内静态回退与整页缩放透明残留")

    check("private fun SceneAccentTheme(" in home_src
          and "xinghouAnimateColorAsState(targetAccent" in home_src
          and "targetAccent = Color(pageAccents" in home_src
          and "LocalGlyphMotionPaused provides paused" in home_src and "pagerScrolling" not in home_src
          and "pagerState.currentPage != pageIndex" not in home_src
          and "scrollBridges[index].fraction.floatValue" in home_src and "frame.visible" in session_gl_src
          and "graphicsLayer {\n            // 进度只在 layer 阶段读取" in pred_src
          and "scrolling: () -> Boolean" in foreground_src,
          "R3 重组隔离守卫：强调色连续过渡且重组作用域隔离于 SceneAccentTheme、Pager 状态不进 composition、预测返回在 layer 读取")

    check("listState.scrollToItem(rowIndex)" in manage_src and "entryScene = remember(" in manage_src
          and "planCache" in manage_src and "pendingSelectId ?: selected?.id" in manage_src
          and "alpha = 1f - 0.10f * distance" in dock_src and "translationY = -2.dp.toPx() * distance" in dock_src
          and "selectionFeedbackDelayMillis" not in selection_src,
          "R4 管理页与 Dock 守卫：目标卡片先定位、入场背景渐变固定、计划缓存、Dock 透明度/位移跟手、无阻塞延迟")

    failed = [r for r in results if not r[0]]
    for ok, name, detail in results:
        status = "PASS" if ok else "FAIL"
        suffix = f"（{detail}）" if detail and not ok else (f"（{detail}）" if detail else "")
        print(f"[{status}] {name}{suffix}")
    print(f"总计 {len(results)} 项，失败 {len(failed)} 项")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
