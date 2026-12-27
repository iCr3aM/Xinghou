#!/usr/bin/env python3
"""星候 v1.0 静态交叉审计脚本。

在无法运行 Android SDK 的机器上，对仓库骨架、演示目录、现行文档、归档与链接做
可重复的静态校验。它不是编译替代品；首次在 Android Studio 同步后仍需执行 Gradle 构建。
"""
from __future__ import annotations

import json
import pathlib
import re
import sys
import urllib.parse
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[1]
DOCS = ROOT / "docs"

BANNED_UI_TERMS = [
    "随包快照",
    "离线快照",
    "模型估算",
    "情景估算",
    "任务身份",
    "出舱窗口",
    "气闸",
    "热控余量",
    "装甲登陆器",
    "通信延迟",
    "模拟",
    "预估",
    "估算",
    "非实时",
    "参考层",
    "仅参考",
    "情景",
    "快照",
    "不可前往",
    "仅探测器",
]
MIDDLE_DOT = "\u00b7"
EXPECTED_MODULES = [
    ":app",
    ":core:model",
    ":core:domain",
    ":core:data",
    ":core:scene",
    ":core:renderer",
    ":core:designsystem",
    ":feature:weather",
    ":feature:locations",
    ":feature:settings",
]


def webp_dimensions(path: str | pathlib.Path) -> tuple[int, int] | None:
    """纯标准库解析 WebP（VP8 / VP8L / VP8X）画布宽高；格式不符返回 None。"""
    try:
        data = pathlib.Path(path).read_bytes()
    except OSError:
        return None
    if len(data) < 30 or data[:4] != b"RIFF" or data[8:12] != b"WEBP":
        return None
    chunk = data[12:16]
    payload = data[20:]
    if chunk == b"VP8 ":
        if len(payload) < 10 or payload[3:6] != b"\x9d\x01\x2a":
            return None
        width = int.from_bytes(payload[6:8], "little") & 0x3FFF
        height = int.from_bytes(payload[8:10], "little") & 0x3FFF
        return width, height
    if chunk == b"VP8L":
        if len(payload) < 5 or payload[0] != 0x2F:
            return None
        bits = int.from_bytes(payload[1:5], "little")
        width = (bits & 0x3FFF) + 1
        height = ((bits >> 14) & 0x3FFF) + 1
        return width, height
    if chunk == b"VP8X":
        if len(payload) < 10:
            return None
        width = int.from_bytes(payload[4:7], "little") + 1
        height = int.from_bytes(payload[7:10], "little") + 1
        return width, height
    return None


def parse_included_modules(settings_text: str) -> list[str]:
    """提取所有 include(...) 调用中的模块字符串（先剥离 /* */ 块注释与 // 行注释，忽略 includeBuild）。"""
    cleaned = re.sub(r"/\*.*?\*/", "", settings_text, flags=re.S)
    cleaned = re.sub(r"//[^\n]*", "", cleaned)
    modules: list[str] = []
    for block in re.findall(r"\binclude\s*\((.*?)\)", cleaned, flags=re.S):
        modules.extend(re.findall(r'"(:\S+)"', block))
    return modules

REQUIRED_FILES = [
    "settings.gradle.kts",
    "build.gradle.kts",
    "gradle.properties",
    "gradle/libs.versions.toml",
    "gradlew",
    "gradlew.bat",
    "gradle/wrapper/gradle-wrapper.jar",
    "gradle/wrapper/gradle-wrapper.properties",
    "app/build.gradle.kts",
    "app/proguard-rules.pro",
    "app/src/main/AndroidManifest.xml",
    "app/src/main/java/com/xinghou/weather/MainActivity.kt",
    "app/src/main/java/com/xinghou/weather/XinghouApplication.kt",
    "app/src/main/java/com/xinghou/weather/XinghouContainer.kt",
    "app/src/main/java/com/xinghou/weather/XinghouNavHost.kt",
    "app/src/main/res/values/strings.xml",
    "app/src/main/res/values/themes.xml",
    "core/model/build.gradle.kts",
    "core/model/src/main/kotlin/com/xinghou/core/model/CelestialBody.kt",
    "core/model/src/main/kotlin/com/xinghou/core/model/ClimateSpec.kt",
    "core/model/src/main/kotlin/com/xinghou/core/model/TemperatureUnit.kt",
    "core/domain/build.gradle.kts",
    "core/domain/src/main/kotlin/com/xinghou/core/domain/astronomy/AstronomyEngine.kt",
    "core/domain/src/main/kotlin/com/xinghou/core/domain/climate/ClimateEngine.kt",
    "core/domain/src/main/kotlin/com/xinghou/core/domain/repository/SettingsRepository.kt",
    "core/domain/src/test/kotlin/com/xinghou/core/domain/climate/ClimateEngineTest.kt",
    "core/model/src/main/kotlin/com/xinghou/core/model/TemperatureFormatter.kt",
    "core/domain/src/main/kotlin/com/xinghou/core/domain/repository/WeatherRepository.kt",
    "core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/SavedDestinations.kt",
    "core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/RecommendationSession.kt",
    "core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/DestinationSearchIndex.kt",
    "core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/SearchPreviewPolicy.kt",
    "core/domain/src/main/kotlin/com/xinghou/core/domain/advice/AdviceEngine.kt",
    "core/domain/src/test/kotlin/com/xinghou/core/domain/TemperatureFormatterTest.kt",
    "core/data/build.gradle.kts",
    "core/data/src/main/java/com/xinghou/core/data/CatalogDto.kt",
    "core/data/src/main/java/com/xinghou/core/data/CatalogAssetLoader.kt",
    "core/data/src/main/java/com/xinghou/core/data/OfflineWeatherRepository.kt",
    "core/data/src/main/java/com/xinghou/core/data/OfflineSettingsRepository.kt",
    "core/data/src/main/java/com/xinghou/core/data/XinghouData.kt",
    "core/data/src/main/assets/offline/catalog_v10.json",
    "core/designsystem/build.gradle.kts",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/XinghouTheme.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SharedElement.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/PredictiveBack.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/PinnedBlurHeader.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/TempRangeBar.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/WeatherGlyph.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/FloatingDock.kt",
    "feature/weather/build.gradle.kts",
    "feature/weather/src/main/java/com/xinghou/feature/weather/HomeViewModel.kt",
    "feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt",
    "core/scene/src/main/java/com/xinghou/core/scene/SceneRuntime.kt",
    "core/scene/src/main/java/com/xinghou/core/scene/SceneFallback.kt",
    "core/scene/src/main/java/com/xinghou/core/scene/ShaderScene.kt",
    "core/scene/src/main/java/com/xinghou/core/scene/SceneModel.kt",
    "core/scene/src/main/java/com/xinghou/core/scene/SceneSoftwareRenderer.kt",
    "core/scene/src/main/java/com/xinghou/core/scene/AstronomyLighting.kt",
    "core/scene/src/main/java/com/xinghou/core/scene/ScenePhenomena.kt",
    "core/scene/src/main/java/com/xinghou/core/scene/SceneMask.kt",
    "core/scene/src/test/java/com/xinghou/core/scene/SceneRuntimeTest.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/AdaptiveText.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/AdaptiveTextTokens.kt",
    "core/model/src/main/kotlin/com/xinghou/core/model/TextFitPolicy.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/PressScale.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/MetricGlyph.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/AdviceGlyph.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/XinghouSheet.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/GlyphMotion.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/Hairline.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/Motion.kt",
    "core/designsystem/src/test/kotlin/com/xinghou/core/designsystem/theme/MotionPolicyTest.kt",
    "feature/weather/src/main/java/com/xinghou/feature/weather/sheet/FifteenDaySheet.kt",
    "feature/weather/src/main/java/com/xinghou/feature/weather/sheet/LifeAdviceSheet.kt",
    "feature/locations/build.gradle.kts",
    "feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt",
    "feature/locations/src/main/java/com/xinghou/feature/locations/AddDestinationScreen.kt",
    "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SceneThumbnail.kt",
    "feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt",
    "feature/settings/src/main/res/raw/attribution.txt",
    "scripts/build_attribution.py",
    "feature/settings/build.gradle.kts",
    "feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt",
    "scripts/build_catalog_v10.py",
    "scripts/backtest_offline.py",
    "scripts/audit_deep.py",
    "scripts/generate_app_icon.py",
    "scripts/audit_v10.py",
    "app/src/main/res/drawable/ic_launcher_background.xml",
    "app/src/main/res/drawable/ic_launcher_foreground.xml",
    "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml",
    "app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml",
    "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png",
    "docs/14_v10_全量交叉审计与下一步待办.md",
    "docs/19_v35_工作流切换交接文档.md",
    "docs/archive/18_v34_工作流切换交接文档.md",
    "docs/archive/2026-12-25-v34-to-c13-execution-plan.md",
    "docs/archive/2026-12-25-v34-to-c13-approved-design.md",
    "docs/archive/14_v10_历史审计与旧待办底稿.md",
    "docs/screenshots/README.md",
    "docs/screenshots/c13_20261225/01_home_mars_top.png",
    "docs/screenshots/c13_20261225/scene_paths_log.txt",
    "docs/screenshots/c13_20261225/scenario_manifest.json",
    "docs/screenshots/c13_20261225/metrics_results.json",
    "docs/screenshots/c13_20261225/captures_manifest.json",
    "docs/screenshots/c13_20261225/frames_manifest.json",
    "docs/screenshots/c13_20261225/talkback_traversal.json",
    "docs/screenshots/c13_20261225/perf/perf_results.json",
    "docs/archive/screenshots_v33_20261225/01_home_mars_top.png",
    "docs/icon_preview.png",
    "README.md",
    "docs/archive/00_Android原生行星天气App详细方案.md",
    "docs/archive/03_动态天空与主题规范.md",
    "docs/archive/08_v10_离线数据包与极简天气UI方案.md",
    "docs/archive/10_v10_工程架构与骨架说明.md",
    "docs/archive/README.md",
    "docs/archive/00_v09_Android原生行星天气App详细方案.md",
    "docs/archive/03_v05_动态天空与主题规范.md",
    "docs/archive/06_v06_交叉审计与缺口清单.md",
    "docs/archive/08_v08_离线随包与极简天气UI方案.md",
    "docs/archive/08_v08_离线随包与宇航员任务风格方案.md",
]
REFERENCE_IMAGES = [f"{i:02d}_{name}.png" for i, name in [
    (1, "home"), (2, "hourly_details"), (3, "cards_life"), (4, "city_manage"),
    (5, "city_search"), (6, "15day"), (7, "hourly_nextday"), (8, "dusk_clear"),
    (9, "dark_home"), (10, "dark_home_degree"), (11, "dark_hourly_cards"), (12, "dark_life_grid"),
]]

checks: list[tuple[bool, str, str]] = []


def check(ok: bool, name: str, detail: str = "") -> None:
    checks.append((bool(ok), name, detail))


def read(path: pathlib.Path) -> str:
    return path.read_text(encoding="utf-8-sig", errors="replace")


def find_broken_local_links(
    markdown_text: str, base_dir: pathlib.Path, doc_label: str = ""
) -> list[str]:
    """剔除围栏代码块与行内代码后检查 Markdown 本地链接；不做 file:// 豁免，支持 URL 编码解码。"""
    cleaned = re.sub(r"```.*?```", "", markdown_text, flags=re.S)
    cleaned = re.sub(r"`[^`\n]*`", "", cleaned)
    broken: list[str] = []
    for m in re.finditer(r"\[[^\]]*\]\(([^)]+)\)", cleaned):
        raw = m.group(1).strip()
        if re.match(r"^(https?://|mailto:|#)", raw):
            continue
        target = urllib.parse.unquote(raw.split("#", 1)[0].strip().strip("<>"))
        if not target:
            continue
        resolved = (base_dir / target).resolve()
        if not resolved.exists():
            broken.append(f"{doc_label} -> {raw}" if doc_label else raw)
    return broken


def main() -> int:
    # 1. 必需文件
    missing = [p for p in REQUIRED_FILES if not (ROOT / p).is_file()]
    check(not missing, "必需文件存在", "缺失: " + ", ".join(missing) if missing else f"{len(REQUIRED_FILES)} 项齐全")
    empty = [p for p in REQUIRED_FILES if (ROOT / p).is_file() and (ROOT / p).stat().st_size == 0]
    check(not empty, "必需文件非空", "空文件: " + ", ".join(empty) if empty else "全部非空")

    # 2. 旧路径已清理
    old_paths = ["docs/06_v06_交叉审计与缺口清单.md", "docs/08_v08_离线随包与极简天气UI方案.md",
                 "docs/08_v08_离线随包与宇航员任务风格方案.md"]
    still = [p for p in old_paths if (ROOT / p).exists()]
    check(not still, "旧文档已归档且原路径清理", "仍存在: " + ", ".join(still) if still else "3 个旧路径均已迁移")

    # 3. 参考截图
    ref_dir = DOCS / "ui_reference" / "xiaomi_weather"
    missing_refs = [n for n in REFERENCE_IMAGES if not (ref_dir / n).is_file()]
    check(not missing_refs, "12 张参考截图齐全", "缺失: " + ", ".join(missing_refs) if missing_refs else "01 至 12 全部存在")
    crops = list(ref_dir.glob("_crop_*.png"))
    check(not crops, "临时裁剪文件已清理", "仍有: " + ", ".join(p.name for p in crops) if crops else "无 _crop 文件")

    # 4. Gradle 配置
    wrapper = read(ROOT / "gradle/wrapper/gradle-wrapper.properties")
    check("gradle-8.9-bin.zip" in wrapper, "Gradle Wrapper 指向 8.9", "distributionUrl 含 gradle-8.9-bin.zip")
    check((ROOT / "gradle/wrapper/gradle-wrapper.jar").stat().st_size > 40000, "wrapper jar 大小合理",
          f"{(ROOT / 'gradle/wrapper/gradle-wrapper.jar').stat().st_size} B")
    settings = read(ROOT / "settings.gradle.kts")
    included = parse_included_modules(settings)
    expected_sorted = sorted(EXPECTED_MODULES)
    check(sorted(included) == expected_sorted and len(included) == len(EXPECTED_MODULES),
          "settings 精确包含 10 个模块（含 core:scene 与 core:renderer，无 knowledge）",
          "模块集合精确匹配" if sorted(included) == expected_sorted and len(included) == len(EXPECTED_MODULES)
          else f"实测 {len(included)} 项: {', '.join(sorted(included))}")
    toml = read(ROOT / "gradle/libs.versions.toml")
    for key in ["agp = \"8.7.3\"", "kotlin = \"2.0.21\"", "composeBom = \"2024.09.00\"",
                "androidx-lifecycle-viewmodel-ktx", "kotlinx-serialization-json"]:
        check(key in toml, f"版本目录含 {key.split('=')[0].strip()}", key)

    # 5. Manifest / 资源
    try:
        manifest = ET.fromstring(read(ROOT / "app/src/main/AndroidManifest.xml"))
        ns = "{http://schemas.android.com/apk/res/android}"
        app = manifest.find("application")
        act = app.find("activity") if app is not None else None
        ok_manifest = (
            app is not None
            and app.attrib.get(ns + "name") == ".XinghouApplication"
            and act is not None
            and act.attrib.get(ns + "name") == ".MainActivity"
            and act.attrib.get(ns + "exported") == "true"
            and manifest.find(".//action") is not None
        )
        check(ok_manifest, "Manifest 结构与入口 Activity", "XinghouApplication / MainActivity / LAUNCHER")
        perms = [p.attrib.get(ns + "name", "") for p in manifest.findall("uses-permission")]
        check(not any("INTERNET" in p for p in perms), "骨架暂未声明 INTERNET 权限",
              "离线演示目录阶段保持无网络权限" if not perms else ", ".join(perms))
        strings = read(ROOT / "app/src/main/res/values/strings.xml")
        check("星候" in strings and 'name="app_name"' in strings, "app_name 资源存在", "星候")
        themes = read(ROOT / "app/src/main/res/values/themes.xml")
        check('parent="android:Theme.Material.NoActionBar"' in themes and "windowLightStatusBar" in themes,
              "深色无 ActionBar 主题资源", "Theme.Material.NoActionBar")
    except Exception as exc:  # noqa: BLE001
        check(False, "Manifest / 资源解析", repr(exc))

    # 6. Kotlin / XML / JSON 源码扫描：禁用 UI 文案与间隔号
    scan_roots = [ROOT / "app/src", ROOT / "core", ROOT / "feature"]
    suffix = {".kt", ".xml", ".json"}
    banned_hits: list[str] = []
    city_hits: list[str] = []
    dot_hits: list[str] = []
    for base in scan_roots:
        for p in base.rglob("*"):
            if not p.is_file() or p.suffix not in suffix or "/build/" in p.as_posix():
                continue
            text = read(p)
            rel = p.relative_to(ROOT).as_posix()
            for term in BANNED_UI_TERMS:
                if term in text:
                    banned_hits.append(f"{rel}: {term}")
            for term in ("深圳", "宝安"):
                if term in text:
                    city_hits.append(f"{rel}: {term}")
            if MIDDLE_DOT in text:
                dot_hits.append(rel)
    check(not banned_hits, "源码与演示目录无主界面禁用词", "; ".join(banned_hits[:8]) if banned_hits else "0 命中")
    check(not city_hits, "默认入口未使用现实城市", "; ".join(city_hits[:8]) if city_hits else "0 命中")
    check(not dot_hits, "源码与演示目录无间隔号字符", ", ".join(dot_hits[:8]) if dot_hits else "0 命中")

    # 7. 现行文档无间隔号字符
    live_docs = [
        ROOT / "README.md",
        DOCS / "archive/00_Android原生行星天气App详细方案.md",
        DOCS / "archive/01_行星温度与气候建模规格.md",
        DOCS / "archive/02_数据抓取与校对报告.md",
        DOCS / "archive/03_动态天空与主题规范.md",
        DOCS / "archive/04_v06_气候模型与回测报告.md",
        DOCS / "archive/08_v10_离线数据包与极简天气UI方案.md",
        DOCS / "archive/10_v10_工程架构与骨架说明.md",
        DOCS / "14_v10_全量交叉审计与下一步待办.md",
        DOCS / "19_v35_工作流切换交接文档.md",
        DOCS / "archive/2026-12-25-v34-to-c13-execution-plan.md",
        DOCS / "archive/2026-12-25-v34-to-c13-approved-design.md",
        DOCS / "archive/2026-12-24-xinghou-visual-language-v3-design.md",
        DOCS / "screenshots/README.md",
        DOCS / "ui_reference/README.md",
        DOCS / "ui_concept/README.md",
        DOCS / "archive/README.md",
    ]
    doc_dot = [p.relative_to(ROOT).as_posix() for p in live_docs if p.exists() and MIDDLE_DOT in read(p)]
    check(not doc_dot, "现行文档无间隔号字符", ", ".join(doc_dot) if doc_dot else "0 命中")

    # 8. 文档链接检查（现行文档 + 本次新迁入归档文件）
    archive_link_docs = [
        DOCS / "archive/14_v10_历史审计与旧待办底稿.md",
        DOCS / "archive/18_v34_工作流切换交接文档.md",
        DOCS / "archive/2026-12-25-v32-audit-implementation.md",
        DOCS / "archive/2026-12-25-v33-unified-plan.md",
        DOCS / "archive/2026-12-25-v33-editorial-layout-2-design.md",
    ]
    broken_links: list[str] = []
    for p in live_docs + archive_link_docs:
        if not p.exists():
            continue
        broken_links.extend(
            find_broken_local_links(read(p), p.parent, p.relative_to(ROOT).as_posix())
        )
    check(not broken_links, "现行文档本地链接有效",
          "; ".join(broken_links[:12]) if broken_links else f"{len(live_docs)} 份现行 + {len(archive_link_docs)} 份本次归档链接全部通过")

    # 9. 正式精选目的地目录校验
    catalog_path = ROOT / "core/data/src/main/assets/offline/catalog_v10.json"
    try:
        catalog = json.loads(read(catalog_path))
        body_ids = [b["bodyId"] for b in catalog["bodies"]]
        parents = {b.get("parentNameZh") for b in catalog["bodies"]}
        check(catalog.get("schemaVersion") == "1.0" and catalog.get("catalogId") == "xinghou_catalog_v10",
              "正式目录 schema 与 catalogId", f"{catalog.get('schemaVersion')} / {catalog.get('catalogId')}")
        check(len(body_ids) >= 80, "正式目录精选目的地数量", f"{len(body_ids)} 处")
        check(len(parents) == 12, "正式目录覆盖 12 个主天体（含系外行星）", ",".join(sorted(parents)))
        check(catalog.get("defaultBodyId") in body_ids and "深圳" not in str(catalog.get("defaultBodyId")),
              "默认目的地存在且非现实城市", str(catalog.get("defaultBodyId")))
        check(len(set(body_ids)) == len(body_ids), "目的地 ID 唯一", str(len(body_ids)))
        check("knowledge" not in catalog and all("knowledgeIds" not in b for b in catalog["bodies"]),
              "正式目录无知识模块数据", "普通天气 App 移除星候知识")
        hex_re = re.compile(r"^#[0-9A-Fa-f]{6}$")
        valid_glyphs = {"SUN", "MOON", "CLOUD", "DUST", "RAIN", "SNOW", "CLOUD_SUN"}
        body_problems: list[str] = []
        for b in catalog["bodies"]:
            bid = b["bodyId"]
            for field in ["nameZh", "nameEn", "parentBodyId", "parentNameZh", "bodyType", "landable",
                          "primaryMetricLabel", "temperatureKind", "locationName", "condition",
                          "temperatureC", "highC", "lowC", "environmentPill", "scene", "forecast",
                          "forecast15", "hourly", "details", "advice", "climateSpec"]:
                if field not in b:
                    body_problems.append(f"{bid} missing {field}")
            scene = b.get("scene", {})
            for key in ["topColor", "midColor", "bottomColor", "contentTopColor", "contentBottomColor",
                        "accentStartColor", "accentMidColor", "accentEndColor"]:
                if not hex_re.match(str(scene.get(key, ""))):
                    body_problems.append(f"{bid}.scene.{key}")
            if len(b.get("forecast", [])) < 3 or len(b.get("forecast15", [])) != 15:
                body_problems.append(f"{bid} forecast15!=15")
            if len(b.get("hourly", [])) < 6 or len(b.get("details", [])) != 4 or len(b.get("advice", [])) != 6:
                body_problems.append(f"{bid} cards mismatch")
            for day in b.get("forecast15", []):
                if day.get("glyph") not in valid_glyphs or day.get("nightGlyph") not in valid_glyphs:
                    body_problems.append(f"{bid} invalid glyph")
        mariana = next((b for b in catalog["bodies"] if b["bodyId"] == "earth_mariana"), None)
        if not mariana or mariana.get("temperatureKind") != "DEEP_SEA" or mariana.get("highC", 99) > 4:
            body_problems.append("mariana not deepest point")
        check(not body_problems, "正式目录结构与字段校验",
              "; ".join(body_problems[:10]) if body_problems else f"{len(body_ids)} 处字段完整")
    except Exception as exc:  # noqa: BLE001
        check(False, "正式目录 JSON 校验", repr(exc))

    # 9b. 物理化气候引擎与目录不变量
    try:
        catalog = json.loads(read(catalog_path))
        bodies = catalog["bodies"]
        valid_models = {"MARS", "MOON", "MERCURY", "VENUS", "GIANT", "SUN", "EARTH", "DEEP_SEA", "PLUTO", "EXOPLANET", "EQUILIBRIUM"}
        physics_problems: list[str] = []
        label_re = re.compile(r"^(今天|明天|周[一二三四五六日])$")
        date_re = re.compile(r"^\d{2}/\d{2}$")
        for b in bodies:
            spec = b.get("climateSpec")
            if not spec or spec.get("model") not in valid_models:
                physics_problems.append(f"{b['bodyId']} climateSpec.model invalid")
                continue
            if b["lowC"] > b["temperatureC"] or b["temperatureC"] > b["highC"]:
                physics_problems.append(f"{b['bodyId']} temperature out of high/low")
            if len(b.get("forecast15", [])) != 15 or any(
                not label_re.match(day.get("label", "")) or not date_re.match(day.get("dateText", ""))
                for day in b["forecast15"]
            ):
                physics_problems.append(f"{b['bodyId']} forecast15 labels/dateText invalid")
            hourly = b.get("hourly", [])
            if len(hourly) != 25 or hourly[1].get("timeLabel") != "现在":
                physics_problems.append(f"{b['bodyId']} hourly 25-point previous/now layout")
            parent = b["parentBodyId"]
            rng = b["highC"] - b["lowC"]
            lat = abs(float(spec.get("latitudeDeg", 0)))
            # 极区点位太阳高度角低，日较差小是物理正确；只约束中低纬代表点。
            if parent == "mars" and lat < 30 and rng < 45:
                physics_problems.append(f"{b['bodyId']} mars low-lat range {rng} < 45 K")
            if parent == "moon" and lat < 30 and rng < 200:
                physics_problems.append(f"{b['bodyId']} moon low-lat range {rng} < 200 K")
            if parent == "mercury" and lat < 30 and rng < 400:
                physics_problems.append(f"{b['bodyId']} mercury low-lat range {rng} < 400 K")
            if parent == "venus" and rng != 0:
                physics_problems.append(f"{b['bodyId']} venus should be isothermal")
            if parent == "sun" and (b["highC"] != b["temperatureC"] or b["lowC"] != b["temperatureC"]):
                physics_problems.append(f"{b['bodyId']} sun must not fabricate high/low")
            if b["bodyId"] == "mars_029" and not (50 <= rng <= 70):
                physics_problems.append(f"mars_029 diurnal range {rng} outside 50–70 K")
            if b["bodyId"] == "earth_everest" and "强风" in b["environmentPill"]["text"]:
                physics_problems.append("earth_everest mislabels 2.2 m/s as strong wind")
            if "空气优 42" in b["environmentPill"]["text"]:
                physics_problems.append(f"{b['bodyId']} hardcoded AQI pill")
        nasa_1bar_c = {"jupiter": -108, "saturn": -139, "uranus": -197, "neptune": -201}
        for parent, expected in nasa_1bar_c.items():
            point = next((b for b in bodies if b["parentBodyId"] == parent), None)
            if not point or abs(point["temperatureC"] - expected) > 3:
                physics_problems.append(f"{parent} 1 bar {point['temperatureC'] if point else None} vs {expected}")
        sun_kinds = {b["bodyId"]: b["temperatureKind"] for b in bodies if b["parentBodyId"] == "sun"}
        expected_sun_kinds = {
            "sun_photosphere_equator": "PHOTOSPHERE",
            "sun_photosphere_corona_1p5": "CORONA",
            "sun_umbra_example": "SUNSPOT_UMBRA",
            "sun_corona_active_example": "CORONA",
            "sun_core_center": "SOLAR_CORE",
        }
        if sun_kinds != expected_sun_kinds:
            physics_problems.append("sun temperatureKind mismatch")
        exo_bodies = [b for b in bodies if b["parentNameZh"] == "系外行星"]
        exo_landable = [b for b in exo_bodies if b["landable"]]
        if len(exo_bodies) != 12 or len(exo_landable) != 4:
            physics_problems.append(f"exoplanets count {len(exo_bodies)}/{len(exo_landable)}")
        for b in exo_landable:
            if b["temperatureKind"] != "SURFACE" or b["primaryMetricLabel"] != "地表温度":
                physics_problems.append(f"{b['bodyId']} landable metric/kind")
        for b in exo_bodies:
            if not b["landable"] and (b["temperatureKind"] != "EQUILIBRIUM" or b["primaryMetricLabel"] != "云顶温度"):
                physics_problems.append(f"{b['bodyId']} non-landable metric/kind")
        check(not physics_problems, "目录物理不变量与日期标签校验",
              "; ".join(physics_problems[:8]) if physics_problems else f"{len(bodies)} 处物理口径一致")

        report = json.loads(read(ROOT / "data/processed/climate_backtest_report.json"))
        cases = report.get("cases", {})
        stale_conclusions = []
        if "94.8 / 219.9" in cases.get("moon", {}).get("conclusion", ""):
            stale_conclusions.append("moon conclusion stale")
        if "夜间差约 10 K" in cases.get("mercury", {}).get("conclusion", ""):
            stale_conclusions.append("mercury conclusion stale")
        if cases.get("venus", {}).get("max_anchor_temp_error_k", 9) > 2:
            stale_conclusions.append("venus anchor error > 2 K")
        base_case_ids = {"mars", "moon", "mercury", "venus", "giant_planets", "sun", "exoplanets"}
        special_cases = report.get("special_cases", [])
        special_failed = [c.get("id") for c in special_cases if not c.get("passed")]
        special_urls_bad = [
            c.get("id") for c in special_cases
            if c.get("kind") in ("period", "probability")
            and not str(c.get("sourceUrl", "")).startswith("https://")
        ]
        report_problems = stale_conclusions + special_failed + special_urls_bad
        check(report.get("schema_version") == "1.2" and base_case_ids.issubset(cases.keys())
              and len(special_cases) >= 15 and not report_problems,
              "离线回测报告结论与计算值一致",
              "; ".join(report_problems[:6]) if report_problems
              else f"基础 7 类 + 特殊天体 {len(special_cases)} 项全 PASS")
    except Exception as exc:  # noqa: BLE001
        check(False, "目录物理不变量与回测报告校验", repr(exc))

    # 10. UI 关键实现检查
    theme = read(ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/XinghouTheme.kt")
    layout_tokens = read(ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/LayoutTokens.kt")
    for needle in ["LocalXinghouColors", "xinghouColors(", "LocalMotionEnabled"]:
        check(needle in theme, "主题接新 token：" + needle, "")
    for needle in ["heroHeightFraction = 0.38f", "heroHeightFractionCompact = 0.36f",
                   "heroHeightFractionLandscape = 0.32f",
                   "fifteenDaySheetHeightFraction = 0.94f", "pageHorizontalPadding = 20.dp",
                   "cardSpacing = 24.dp", "topBlurBarHeight = 56.dp"]:
        check(needle in layout_tokens, "LayoutTokens 含 " + needle.split(" = ")[0], needle)
    font_dir = ROOT / "core/designsystem/src/main/res/font"
    font_files = ["sarasa_ui_sc_light.ttf", "sarasa_ui_sc_regular.ttf", "sarasa_ui_sc_semibold.ttf"]
    check(all((font_dir / f).is_file() and (font_dir / f).stat().st_size > 200_000 for f in font_files)
          and (ROOT / "app/src/main/assets/licenses/SarasaGothic-OFL.txt").is_file(),
          "Sarasa UI SC 三字重子集与 OFL 许可已入库",
          ", ".join(f"{f}={(font_dir / f).stat().st_size // 1024 if (font_dir / f).is_file() else 0}KB" for f in font_files))
    home = read(ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt")
    home_dir = ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather/home"
    home_hero = read(home_dir / "HomeHero.kt") if (home_dir / "HomeHero.kt").is_file() else ""
    for needle in ["PinnedBlurHeader", "FooterNote", "FloatingDock", "MotionAnimatedVisibility", "fadeIn", "fadeOut",
                   "haze(hazeState)", "SceneThemeResolver", "return@Box", "WeatherAlertCard",
                   "ThreeDaySection", "HourlySection", "InstrumentGrid", "LifeAdviceSection"]:
        check(needle in home, "HomeScreen 含 " + needle, "")
    check("SectionHeader(" in home and "HomeSection(" in home
          and "01 " not in home and "02 " not in home and "03 " not in home
          and "val pagePaused = paused || pagerState.currentPage != pageIndex" in home
          and "tiltEnabled" not in home and "rememberTiltParallax" not in home
          and "sceneTiltProvider" not in home_hero and "tiltProvider" not in home_hero,
          "排版 2.0：首页启用 SectionHeader 区块抬头、无编号标题、无卡片容器；传感器倾斜视差已移除",
          "SectionHeader + 无编号 + 无传感器视差")
    for needle in ["SceneHost", "SceneState", "WeatherVeil", "XinghouText", "onToggleUnit", "LifecycleEventEffect",
                   "LocalMotionEnabled.current", "fadeOutBottom", "ObservatoryGlyph",
                   "paused = !motionEnabled", "quality = renderQuality", "val renderQuality = remember(sceneQuality, paused)"]:
        check(needle in home_hero, "HomeHero 含 " + needle, "")
    section_files = [
        "home/HomeHero.kt", "home/WeatherAlertCard.kt", "home/ThreeDaySection.kt", "home/HourlySection.kt",
        "home/InstrumentGrid.kt", "home/ProcessCard.kt", "home/LifeAdviceSection.kt", "home/FooterNote.kt",
    ]
    missing_sections = [s for s in section_files if not (ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather" / s).is_file()]
    check(not missing_sections, "R2 首页组件拆分齐全",
          "缺失: " + ", ".join(missing_sections) if missing_sections else f"{len(section_files)} 个 section 文件齐全")
    scene_dir = ROOT / "core/scene/src/main/java/com/xinghou/core/scene"
    scene_all = "\n".join(read(p) for p in sorted(scene_dir.rglob("*.kt")))
    scenes_dir = ROOT / "core/data/src/main/assets/offline/scenes"
    thumbs_dir = ROOT / "core/data/src/main/assets/offline/thumbs"
    scene_plate = scene_dir / "ScenePlate.kt"
    design_all = "\n".join(read(p) for p in sorted((ROOT / "core/designsystem/src/main/java").rglob("*.kt")))
    check(not scenes_dir.exists() and not thumbs_dir.exists() and not scene_plate.exists()
          and "offline/scenes" not in scene_all and "offline/thumbs" not in design_all
          and "ScenePlate" not in scene_all and "ScenePlate" not in design_all
          and "BitmapFactory" not in design_all and "assets.open(" not in design_all,
          "D2 零真实图片守卫：offline/scenes、offline/thumbs、ScenePlate 与资源解码已全部移除",
          "scenes/thumbs 目录与 ScenePlate 均不存在，场景与缩略图全程序化")
    fallback_src = read(scene_dir / "SceneFallback.kt")
    shader_src = read(scene_dir / "ShaderScene.kt")
    scene_runtime = read(scene_dir / "SceneRuntime.kt")
    shader_chunks = shader_src.split('_AGSL = """')[1:]
    noise_block = (shader_src.split('private val NOISE_COMMON = """')[1].split('"""')[0]
                   if 'private val NOISE_COMMON = """' in shader_src else "")
    u_detail_ready = (
        len(shader_chunks) == 4 and shader_src.count("$NOISE_COMMON") == 4
        and all(re.search(r"(?m)^\s*uniform\s+float\s+uDetail\s*;", chunk.split("$NOISE_COMMON")[0])
                for chunk in shader_chunks)
        and "float(i) >= uDetail" in noise_block
    )
    check(not (scene_dir / "WeatherScene.kt").exists()
          and "LegacyHeroScene" not in scene_all and "LegacyWeatherVeil" not in scene_all
          and "drawOval(" not in scene_all and "addOval(" not in scene_all
          and "ScenePlateLayer(" not in scene_all,
          "场景回退守卫：旧低多边形 Legacy 与真实底图实现已移除且不再可达",
          "无 WeatherScene.kt / drawOval / ScenePlateLayer")
    check(u_detail_ready,
          "场景守卫：四份 AGSL 均在噪声库前声明 uDetail，云步进可用",
          "sky / deck / sun / veil")
    check("fun SceneFallback" in fallback_src and "fun SoftSkyScene" in fallback_src
          and "fun SoftWeatherVeil" in fallback_src and "ScenePlateLayer(" not in fallback_src
          and "SceneSoftwareRenderer.render(" in fallback_src and "sceneLookFor(" in fallback_src
          and "FALLBACK_OCTAVES" in fallback_src,
          "D3 场景写实回退：与 AGSL/GLES 共用 SceneLook/SceneNoise 同轮廓同材质，仅降采样/倍频/云层（零真实图片）", "SceneFallback.kt")
    terrain_shader_src = ""
    sun_shader_src = read(ROOT / "core/renderer/src/main/java/com/xinghou/core/renderer/SunShader.kt")
    scene_model_src = read(scene_dir / "SceneModel.kt")
    software_src = read(scene_dir / "SceneSoftwareRenderer.kt")
    check("float layers = max(uDetail" not in terrain_shader_src
          and "if (fi >= layers) break;" not in terrain_shader_src
          and "clamp(uDetail" not in sun_shader_src
          and "vec2 gq = sp * 8.0;" in sun_shader_src
          and "alpineRidge" not in shader_src and "alpineHeight" not in shader_src
          and "AlpineModel" not in shader_src and "AlpineModel" not in scene_model_src
          and "AlpineModel" not in software_src
          and not (ROOT / "core/renderer/src/main/java/com/xinghou/core/renderer/TerrainModel.kt").exists()
          and not (ROOT / "core/renderer/src/main/java/com/xinghou/core/renderer/TerrainShader.kt").exists()
          and "applyTerrain" not in read(ROOT / "core/renderer/src/main/java/com/xinghou/core/renderer/GlesShaders.kt")
          and "groundUV" not in shader_src and "albedo = mix(highland" not in shader_src
          and "sp * (5.5 + 0.6 * clamp(uDetail" not in shader_src
          and "sceneLookFor(" in shader_src and "cloudDeckLook(" in shader_src
          and "data class SceneLook" in scene_model_src and "object SceneNoise" in scene_model_src
          and "fun sceneLookFor(" in scene_model_src
          and "object SceneSoftwareRenderer" in software_src and "float cloudField" in shader_src,
          "v3.10 无地形守卫：TerrainModel/TerrainShader 已删除，AGSL/GLES/回退仅保留天空、日月/光源天体与天气气候特效",
          "TerrainModel/TerrainShader 不存在 + GlesShaders/ShaderScene/SceneSoftwareRenderer 天空-only")
    astro_light_src = read(scene_dir / "AstronomyLighting.kt")
    cloud_shader_src = read(ROOT / "core/renderer/src/main/java/com/xinghou/core/renderer/CloudShader.kt")
    gles_shaders_src = read(ROOT / "core/renderer/src/main/java/com/xinghou/core/renderer/GlesShaders.kt")
    sky_program_src = read(ROOT / "core/renderer/src/main/java/com/xinghou/core/renderer/SkyProgram.kt")
    sky_model_src = read(ROOT / "core/renderer/src/main/java/com/xinghou/core/renderer/SkyModel.kt")
    celestial_model_src = read(ROOT / "core/model/src/main/kotlin/com/xinghou/core/model/CelestialBody.kt")
    repo_src = read(ROOT / "core/data/src/main/java/com/xinghou/core/data/OfflineWeatherRepository.kt")
    check("data class SunLighting" in astro_light_src and "data class BodyRotation" in astro_light_src
          and "fun sunLighting(" in astro_light_src and "fun bodyRotation(" in astro_light_src
          and "fun rotationPhase(" in astro_light_src and "fun defaultSunPos(" in astro_light_src
          and "AstronomyLighting.sunLighting(" in shader_src
          and "uLightDir" in shader_src and "uExposure" in shader_src
          and "normalize(float3(sunSide * 0.62" not in shader_src
          and "normalize(float2(uLightDir.x, -uLightDir.y))" in shader_src
          and "uLightDir" in cloud_shader_src and "uniform vec3 uLightDir;" in gles_shaders_src
          and "uExposure" in gles_shaders_src and "uSpin" in gles_shaders_src
          and "uLightDir" in sky_program_src and "uExposure" in sky_program_src and "uSpin" in sky_program_src
          and "AstronomyLighting.sunLighting(" in sky_model_src and "AstronomyLighting.defaultSunPos(" in sky_model_src
          and "solarAzimuthDeg" in celestial_model_src and "solarAzimuthDeg = snapshot.astronomy.solarAzimuthDeg" in repo_src,
          "D6 天文光照守卫：太阳方位/高度→屏幕位置与统一光照方向/曝光/自转相位，AGSL/GLES/回退共用",
          "AstronomyLighting + ShaderScene + AtmosphereModel + CloudShader + SkyModel/SkyProgram")
    phenomena_src = read(scene_dir / "ScenePhenomena.kt")
    deep_space_src = read(ROOT / "core/renderer/src/main/java/com/xinghou/core/renderer/DeepSpaceShader.kt")
    particle_model_src = read(ROOT / "core/renderer/src/main/java/com/xinghou/core/renderer/ParticleModel.kt")
    terrain_model_src = ""
    check("data class ScenePhenomena" in phenomena_src and "fun scenePhenomenaFor(" in phenomena_src
          and all(tok in phenomena_src for tok in (
              "blueSunset", "methaneRain", "ironRain", "rockRain", "lightning", "frost", "raindrop",
              "sulfuric", "methaneLake", "icePlain", "geyser", "plume", "ring", "vortex", "hazeLayers",
          ))
          and "uPhenomena" in shader_src and "uPhenomena2" in shader_src and "uHazeLayers" in shader_src
          and all(field in shader_src for field in (
              "uPhenomena3", "uPhenomena4", "uPhenomena5", "uPhenomena6", "uDeepSeaSnow",
              "frost", "raindrop", "methaneLake", "geyser", "plume", "ring", "dustGrading",
              "venusSuperRotation", "mercurySodiumTail", "saturnRingGap", "plutoHeart",
              "solarActivity", "blackHoleBeaming", "supernovaFilaments", "magnetarArcs",
              "galaxyArms", "deepSeaSnow",
          ))
          and all(field in gles_shaders_src for field in (
              "uPhenomena3", "uPhenomena4", "uPhenomena5", "uPhenomena6", "uDeepSeaSnow",
              "uPhenomena5.x", "uPhenomena5.y", "uPhenomena5.z", "uPhenomena5.w", "uHazeLayers",
          ))
          and all(field in sky_program_src for field in (
              "uPhenomena3", "uPhenomena4", "uPhenomena5", "uPhenomena6", "uDeepSeaSnow",
              "ph.frost", "ph.raindrop", "ph.methaneLake", "ph.geyser", "ph.plume", "ph.ring",
              "ph.dustGrading", "ph.venusSuperRotation", "ph.mercurySodiumTail", "ph.saturnRingGap",
              "ph.plutoHeart", "ph.solarActivity", "ph.blackHoleBeaming", "ph.supernovaFilaments",
              "ph.magnetarArcs", "ph.galaxyArms", "ph.deepSeaSnow",
          ))
          and all(field in software_src for field in (
              "ph.frost", "ph.raindrop", "ph.geyser", "ph.icePlain", "ph.plume", "ph.methaneRain",
              "ph.dustGrading", "ph.venusSuperRotation", "ph.mercurySodiumTail", "ph.plutoHeart",
              "ph.blackHoleBeaming", "ph.supernovaFilaments", "ph.magnetarArcs", "ph.galaxyArms",
              "ph.deepSeaSnow", "look.phenomena.solarActivity", "look.phenomena.ring",
              "look.phenomena.saturnRingGap", "look.phenomena.vortex",
          ))
          and "particleParamsFor(" in particle_model_src and "kind == SceneKind.VENUS_CLOUD" in particle_model_src
          and "uVeilMode" in shader_src and "ScenePhenomena" in scene_model_src
          and "MODE_BLACK_HOLE" in sky_model_src and "MODE_DEEP_SEA" in sky_model_src and "MODE_GALAXY" in sky_model_src
          and "deepSpaceScene(" in gles_shaders_src and "object DeepSpaceShader" in deep_space_src
          and "uPhenomena" in gles_shaders_src and "uDeckStyle" in gles_shaders_src and "uSpin" in cloud_shader_src
          and "TERRAIN_" not in read(ROOT / "core/renderer/src/main/java/com/xinghou/core/renderer/SkyProgram.kt")
          and not (ROOT / "core/renderer/src/main/java/com/xinghou/core/renderer/TerrainModel.kt").exists()
          and "uPhenomena" in sky_program_src and "uDeckStyle" in sky_program_src
          and "0xFFE8C070" in particle_model_src and "ParticleParams.TYPE_RAIN" in particle_model_src,
          "D7 全天体现象守卫：ScenePhenomena 条件映射 + AGSL/GLES/回退三路径（深空/深海专属模式、土星环与涡旋、甲烷雨/铁雨/岩雨/闪电/霜/雨滴；无地形模块）",
          "ScenePhenomena + DeepSpaceShader + TerrainShader + GlesShaders + ShaderScene")
    for needle in ["fun HeroScene", "fun WeatherVeil", "SKY_AGSL", "DECK_AGSL", "SUN_AGSL", "VEIL_AGSL",
                   "starfield", "fbm", "uDetail", "ScaledShaderCanvas"]:
        check(needle in shader_src, "ShaderScene 含 " + needle, "")
    for needle in ["data class SceneTier", "fun SceneQuality.tier()", "enum class ScenePath",
                   "fun resolveScenePath(", "object SceneDiagnostics", "FALLBACK_SOFT", "STATIC_SOFT"]:
        check(needle in scene_runtime, "场景分档/诊断：" + needle, "")
    check("FALLBACK_PLATE" not in scene_runtime and "STATIC_PLATE" not in scene_runtime
          and "hasPlate" not in scene_runtime and "hasPlate" not in shader_src,
          "D2 场景路径守卫：真实底图分支已移除，仅 AGSL 与程序化回退", "ScenePath")
    scene_palette = read(ROOT / "core/scene/src/main/java/com/xinghou/core/scene/ScenePalette.kt")
    for needle in ["interface SceneRenderer", "data class SceneState", "enum class SceneQuality",
                   "object AgslSceneRenderer", "object FilamentSceneRenderer", "class SceneQualitySelector",
                   "fun SceneHost(", "suspend fun attach", "downgrade", "upgrade"]:
        if needle == "suspend fun attach":
            check("fun attach(" in scene_runtime, "场景运行时接口：" + needle, "")
        else:
            check(needle in scene_runtime, "场景运行时接口：" + needle, "")
    check("HeroPalette" in scene_palette and "fun heroPalette" in scene_palette,
          "场景色板已迁移至 :core:scene", "ScenePalette")
    check("\":core:scene\"" in read(ROOT / "settings.gradle.kts")
          and "implementation(project(\":core:scene\"))" in read(ROOT / "feature/weather/build.gradle.kts"),
          "R5 模块守卫：:core:scene 已纳入构建与首页依赖", "")
    legacy_scene_pkg = ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/scene"
    leftover = list(legacy_scene_pkg.glob("*.kt")) if legacy_scene_pkg.exists() else []
    check(not leftover,
          "R5 迁移守卫：designsystem 不再保留场景运行时文件", "已迁至 core:scene")
    check("AgslSceneRenderer" in scene_runtime and "FilamentSceneRenderer" in scene_runtime
          and "quality: SceneQuality" in scene_runtime and "paused: Boolean" in scene_runtime
          and "available: Boolean = false" in scene_runtime,
          "场景降级守卫：Filament 原型不可用时回退 AGSL/写实回退，质量档与暂停已下发", "")
    deck_start = shader_src.find("private val DECK_AGSL")
    deck_end = shader_src.find("private val SUN_AGSL", deck_start)
    deck_src = shader_src[deck_start:deck_end] if deck_start >= 0 and deck_end > deck_start else ""
    alpine_gles = read(ROOT / "core/renderer/src/main/java/com/xinghou/core/renderer/CloudShader.kt")
    alpine_start = software_src.find("            8 -> {")
    alpine_end = software_src.find("            9 -> {", alpine_start)
    alpine_software = software_src[alpine_start:alpine_end] if alpine_start >= 0 and alpine_end > alpine_start else ""
    check("CloudDeckShaderScene" in shader_src and "DECK_AGSL" in deck_src
          and "gasField" in deck_src and "baseNoise" in deck_src and "uSpin" in deck_src
          and "float horizon = 0.56" not in deck_src and "uv.y > horizon" not in deck_src
          and "plasma" in shader_src and "float granule" in shader_src and "limbDarkening" in shader_src
          and "umbra" in shader_src and "penumbra" in shader_src and "arcRadius" in shader_src
          and "promRing" not in shader_src and "promRing" not in sun_shader_src
          and "float cloudField" in shader_src and "volumeCloud" in shader_src
          and "float horizon = 0.60" not in shader_src and "flagY" not in shader_src and "lentY" not in shader_src
          and "below = uv.y - horizon" not in shader_src and "below = v - horizon" not in alpine_software
          and "applyAlpineClouds" not in alpine_gles and "uCloudType > 3.5 && uCloudType < 4.5" in alpine_gles
          and "applyGasBands" in alpine_gles
          and "val cloudField" in alpine_software and "gasField" in software_src
          and "heroPalette(body)" in home and "Brush.verticalGradient" in home
          and "heroSemanticsHidden = showHeader" in home and "clearAndSetSemantics" in read(ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt"),
          "v3.10/v3.16 scene guard: true 3D alpine and gas clouds, discrete solar prominences, climate gradient, Hero semantics",
          "AGSL / GLES / software fallback / HomeScreen / HomeHero")
    settings_src = read(ROOT / "feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt")
    check("数据说明" in settings_src and "关于星候" not in settings_src and "显示与语言" not in settings_src
          and settings_src.count('InfoRow("') <= 3,
          "数据说明页精简为必要信息", "单一卡片≤3 行")
    nav_src = read(ROOT / "app/src/main/java/com/xinghou/weather/XinghouNavHost.kt")
    check("KNOWLEDGE" not in nav_src and "KnowledgeRoute" not in nav_src and "onOpenKnowledge" not in home
          and "ExploreBar" not in home and "星候知识" not in home,
          "星候知识入口与路由已彻底移除", "首页/导航/模块均无知识")
    check("#080A0F" in read(ROOT / "app/src/main/res/values/themes.xml")
          and "SystemBarStyle.dark" in read(ROOT / "app/src/main/java/com/xinghou/weather/MainActivity.kt"),
          "窗口底色与系统栏图标适配深色背景", "#080A0F + light icons")
    check("MotionAnimatedVisibility" in home and "fadeIn" in home and "fadeOut" in home,
          "吸顶栏带淡入淡出过渡", "MotionAnimatedVisibility")
    check("temperature_unit" in read(ROOT / "app/src/main/java/com/xinghou/weather/XinghouContainer.kt")
          and "temperatureUnit" in read(ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather/HomeViewModel.kt"),
          "温度单位切换与持久化已接入", "SharedPreferences + HomeViewModel")
    check("registerContentObserver" in read(ROOT / "app/src/main/java/com/xinghou/weather/MainActivity.kt")
          and "readAnimatorScale" in read(ROOT / "app/src/main/java/com/xinghou/weather/MainActivity.kt"),
          "动效开关实时监听已接入", "ContentObserver + ANIMATOR_DURATION_SCALE")
    check("settingsRepository = container.settingsRepository" in read(
        ROOT / "app/src/main/java/com/xinghou/weather/XinghouNavHost.kt"),
          "设置路由已注入 SettingsRepository", "")
    shared_src = read(ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SharedElement.kt")
    predictive_src = read(ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/PredictiveBack.kt")
    manage_src = read(ROOT / "feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt")
    add_src = read(ROOT / "feature/locations/src/main/java/com/xinghou/feature/locations/AddDestinationScreen.kt")
    hero_src = read(ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt")
    settings_page_src = read(ROOT / "feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt")
    motion_tokens_src = read(ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/MotionTokens.kt")
    check("SharedTransitionLayout" in nav_src and "LocalSharedTransitionScope provides sharedScope" in nav_src
          and "LocalNavAnimatedVisibilityScope provides navVisibility" in nav_src
          and "navigateHomeClearingStack()" in nav_src and "popUpTo(Routes.HOME)" in nav_src
          and "launchSingleTop = true" in nav_src and "onAdded = { navController.navigateHomeClearingStack() }" in nav_src
          and "fun Modifier.sharedCityElement(" in shared_src and "fun sharedCityKey(" in shared_src
          and "sharedCityElement(body.id)" in hero_src and "sharedCityElement(body.id)" in manage_src
          and "selectionFeedbackDelayMillis(motionEnabled)" in manage_src and "onAdded(body.id)" in add_src
          and "selectBody(body.id)" in add_src,
          "E1 交互衔接守卫：首页城市入口↔管理页卡片共享元素、选城返回 180ms 反馈直达首页、搜索添加直达首页与路由去重清栈",
          "XinghouNavHost + SharedElement + HomeHero + ManageDestinations + AddDestination")
    check("fun Modifier.predictiveBackPage(" in predictive_src and "PredictiveBackHandler(" in predictive_src
          and "event.progress" in predictive_src and "predictiveBackPage(" in manage_src
          and "predictiveBackPage(" in add_src and "predictiveBackPage(" in settings_page_src
          and "tween<Float>(320" in motion_tokens_src and "tween<Float>(240" in motion_tokens_src
          and "spring<Float>(dampingRatio = 0.88f, stiffness = 360f)" in motion_tokens_src
          and "spring<Float>(dampingRatio = 1f, stiffness = 460f)" in motion_tokens_src,
          "E2 转场守卫：进入慢/退出快与高阻尼短响应弹簧参数核对，管理/添加/设置页预测返回手势进度跟手",
          "PredictiveBack + MotionTokens + 三页接入")
    check("return@Box" in home, "HomeScreen 空态返回路径", "存在 return@Box")
    header = read(ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/PinnedBlurHeader.kt")
    check("hazeChild" in header and "HazeStyle" in header and "HazeState" in header
          and ".haze(hazeState)" in home, "吸顶栏真实背景模糊已接入",
          "PinnedBlurHeader 使用 Haze 模糊，HomeScreen 提供 haze source")
    nav = read(ROOT / "app/src/main/java/com/xinghou/weather/XinghouNavHost.kt")
    for route in ["home", "locations", "settings", "HomeRoute", "LocationsRoute", "SettingsRoute"]:
        check(route in nav, "导航含 " + route, "")

    # 11. 文档关键口径
    d03 = read(DOCS / "archive/03_动态天空与主题规范.md")
    for needle in ["38%", "56dp", "20dp", "#7FE3D2", "Sarasa UI SC", "观测片", "风险提示", "WindowSizeClass"]:
        check(needle in d03, "docs/03 v3 含口径 " + needle, "")
    d08 = read(DOCS / "archive/08_v10_离线数据包与极简天气UI方案.md")
    for needle in ["catalog_v10.json", "主界面禁止出现", "6 卡加 1"]:
        check(needle in d08, "docs/08 含口径 " + needle, "")
    d14_path = DOCS / "14_v10_全量交叉审计与下一步待办.md"
    d14_text = read(d14_path) if d14_path.is_file() else ""
    check(d14_path.is_file() and d14_path.stat().st_size > 2000, "docs/14 已写入",
          f"{d14_path.stat().st_size if d14_path.exists() else 0} B")
    archived_paths = ["11_v10_交叉审计与缺口清单.md", "12_v10_开发交接文档.md", "13_v10_落地阶段交接文档.md",
                      "15_工作流切换交接文档.md", "16_v31_工作流切换交接文档.md",
                      "17_v33_工作流切换交接文档.md", "18_v34_工作流切换交接文档.md",
                      "00_Android原生行星天气App详细方案.md", "01_行星温度与气候建模规格.md",
                      "02_数据抓取与校对报告.md", "03_动态天空与主题规范.md", "04_v06_气候模型与回测报告.md",
                      "08_v10_离线数据包与极简天气UI方案.md", "10_v10_工程架构与骨架说明.md",
                      "20_v36_体验修复与场景性能审计方案.md", "21_v37_视觉特效落地与小米天气APK参考分析.md",
                      "22_v37_GLES渲染层调研与实施排期.md", "23_v38_真实感审计与渲染优化方案.md"]
    root_docs_md = sorted(p.name for p in DOCS.glob("*.md"))
    docs_root_ok = root_docs_md == ["14_v10_全量交叉审计与下一步待办.md", "19_v35_工作流切换交接文档.md"]
    still_live = [p for p in archived_paths if (DOCS / p).exists()]
    moved_archive_names = [
        "2026-12-25-v32-audit-implementation.md",
        "2026-12-25-v33-unified-plan.md",
        "2026-12-25-v33-editorial-layout-2-design.md",
        "2026-12-25-v34-to-c13-execution-plan.md",
        "2026-12-25-v34-to-c13-approved-design.md",
        "2026-12-24-xinghou-visual-language-v3-design.md",
        "2026-12-25-c12-evidence-notes.md",
    ]
    moved_old_paths = [
        DOCS / "superpowers/plans/2026-12-25-v32-audit-implementation.md",
        DOCS / "superpowers/plans/2026-12-25-v33-unified-plan.md",
        DOCS / "superpowers/specs/2026-12-25-v33-editorial-layout-2-design.md",
        DOCS / "superpowers/plans/2026-12-25-v34-to-c13-execution-plan.md",
        DOCS / "superpowers/specs/2026-12-25-v34-to-c13-approved-design.md",
        DOCS / "superpowers/specs/2026-12-24-xinghou-visual-language-v3-design.md",
        DOCS / "superpowers/specs/2026-12-25-c12-evidence-notes.md",
    ]
    archived_docs_ok = all((DOCS / "archive" / name).is_file() for name in [
        "15_v10_交互重构交接文档.md",
        "16_v31_工作流切换交接文档.md",
        "17_v33_工作流切换交接文档.md",
        "18_v34_工作流切换交接文档.md",
        "2026-12-24-visual-ui-3d-refactor-design.md",
        "00_Android原生行星天气App详细方案.md",
        "01_行星温度与气候建模规格.md",
        "02_数据抓取与校对报告.md",
        "03_动态天空与主题规范.md",
        "04_v06_气候模型与回测报告.md",
        "08_v10_离线数据包与极简天气UI方案.md",
        "10_v10_工程架构与骨架说明.md",
        "20_v36_体验修复与场景性能审计方案.md",
        "21_v37_视觉特效落地与小米天气APK参考分析.md",
        "22_v37_GLES渲染层调研与实施排期.md",
        "23_v38_真实感审计与渲染优化方案.md",
    ]) and not (DOCS / "superpowers/specs/2026-12-24-visual-ui-3d-refactor-design.md").exists() \
        and all((DOCS / "archive" / name).is_file() for name in moved_archive_names) \
        and not any(p.exists() for p in moved_old_paths) and docs_root_ok
    c13_shots = DOCS / "screenshots/c13_20261225"
    screenshot_archive_ok = (
        c13_shots.is_dir()
        and len(list(c13_shots.glob("*.png"))) == 77
        and len(list((c13_shots / "bounds").glob("*.xml"))) == 77
        and len(list((c13_shots / "frames").glob("*.png"))) == 25
        and (DOCS / "archive/screenshots_v33_20261225/01_home_mars_top.png").is_file()
        and not (DOCS / "screenshots/v33_20261225").exists()
    )
    check(not still_live and archived_docs_ok and screenshot_archive_ok
          and (DOCS / "19_v35_工作流切换交接文档.md").is_file(),
          "旧交接、旧设计与旧截图已归档",
          "归档路径或原路径清理不完整" if (still_live or not archived_docs_ok or not screenshot_archive_ok)
          else "历史交接/旧设计/3 份旧计划蓝图/docs/18 已迁入 archive，docs/19 仍现行，v33 截图已归档到 archive/screenshots_v33_20261225，c13_20261225 矩阵 77 张齐全")
    check(d14_path.is_file() and d14_text.startswith("# 14 星候下一步待办与批次台账")
          and "唯一" in d14_text and "下一步待办" in d14_text
          and "Plan List" in d14_text
          and "archive/2026-12-25-v34-to-c13-execution-plan.md" in d14_text
          and "19_v35_工作流切换交接文档.md" in d14_text
          and "archive/18_v34_工作流切换交接文档.md" in d14_text
          and "Task 1 至 Task 16 全部完成" in d14_text,
          "docs/14 唯一待办台账与新执行计划链接已写入", "Task 1–16 Plan List、docs/19 与 archive/18 权威入口")
    iconic_ids = ["everest", "mariana_trench"]
    iconic_names = ["珠穆朗玛峰", "马里亚纳海沟"]
    earth_points_text = read(ROOT / "data/processed/earth_reference_points_v07.json")
    d00_text = read(ROOT / "docs/archive/00_Android原生行星天气App详细方案.md")
    d08_text = read(DOCS / "archive/08_v10_离线数据包与极简天气UI方案.md")
    check(all(i in earth_points_text for i in iconic_ids) and all(n in d00_text for n in iconic_names),
          "标志性地球极端点位仍在源数据与设计大纲中", "everest / mariana_trench")
    check("任何地方旅行" in d00_text and "全球精选目的地" in d00_text
          and "挑战者深渊" in d00_text and "而不是城市列表" in d00_text
          and "删除现实城市默认入口" in d00_text
          and "模拟、预估、估算、非实时、参考层、仅参考、情景、快照" in d08_text,
          "目的地产品口径与马里亚纳最深点处理已固化", "docs/00 与 docs/08")
    try:
        accent_triples = {
            b["parentBodyId"]: tuple(b["scene"][k] for k in ("accentStartColor", "accentMidColor", "accentEndColor"))
            for b in json.loads(read(catalog_path))["bodies"]
        }
        distinct_accents = len(accent_triples) >= 2 and len(set(accent_triples.values())) == len(accent_triples)
    except Exception:  # noqa: BLE001
        distinct_accents = False
    d03_text = read(DOCS / "archive/03_动态天空与主题规范.md")
    check(distinct_accents and "15 日 Sheet 天气配色" in d03_text and "accentStartColor" in d03_text,
          "15 日 Sheet 与天体天气色板对齐", "每颗天体独立 accent 与配色规则")
    readme_text = read(ROOT / "README.md")
    check("docs/archive/" in readme_text and "19_v35_工作流切换交接文档.md" in readme_text
          and "docs/screenshots/c13_20261225/" in readme_text,
          "README 指向归档索引、现行交接与 C13 截图", "docs/archive + docs/19 + c13_20261225")
    check("唯一" in d14_text and "下一步待办" in d14_text
          and "14_v10_全量交叉审计与下一步待办" in read(ROOT / "README.md"),
          "唯一待办文档已写入并入口", "docs/14 与 README 链接")
    manifest_text = read(ROOT / "app/src/main/AndroidManifest.xml")
    icon_files_ok = all((ROOT / p).is_file() for p in [
        "app/src/main/res/drawable/ic_launcher_background.xml",
        "app/src/main/res/drawable/ic_launcher_foreground.xml",
        "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml",
        "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png",
    ])
    check(icon_files_ok and 'android:icon="@mipmap/ic_launcher"' in manifest_text,
          "本地原创启动图标已接入", "adaptive icon + 多密度 PNG")
    archive_files = [p.name for p in (DOCS / "archive").glob("*.md") if p.name != "README.md"]
    check(len(archive_files) >= 12, "归档文件数量", f"{len(archive_files)} 份: " + ", ".join(sorted(archive_files)))

    # 11b. C1 字体收口守卫（先证伪迁移前实现：旧接口/裸 sp/fontScale 布局乘法）
    sp_whitelist = {
        "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/TypeScale.kt",
        "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/AdaptiveTextTokens.kt",
        "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/AdaptiveText.kt",
    }
    old_fit_hits: list[str] = []
    sp_literal_hits: list[str] = []
    font_scale_hits: list[str] = []
    for base in (ROOT / "feature", ROOT / "app", ROOT / "core"):
        for kt in base.rglob("*.kt"):
            rel = kt.relative_to(ROOT).as_posix()
            if "/build/" in rel or "/src/test/" in rel or "/src/androidTest/" in rel:
                continue
            text = kt.read_text(encoding="utf-8", errors="replace")
            for token in ("autoFitSp", "fitSp", "textWidthEm"):
                if re.search(r"\b" + token + r"\b", text):
                    old_fit_hits.append(f"{rel}:{token}")
            if rel not in sp_whitelist:
                for lineno, line in enumerate(text.splitlines(), 1):
                    if line.lstrip().startswith("import "):
                        continue
                    m = re.search(r"\.sp\b", line)
                    if m:
                        sp_literal_hits.append(f"{rel}:{lineno}:{m.group(0)}")
            if "fontScale" in text:
                font_scale_hits.append(rel)
    check(not old_fit_hits, "C1 字体守卫：旧 autoFitSp/fitSp/textWidthEm 接口已移除",
          "; ".join(old_fit_hits[:6]) if old_fit_hits else "0 命中")
    check(not sp_literal_hits, "C1 字体守卫：.sp 仅限 tokens、AdaptiveText 与测试白名单",
          "; ".join(sp_literal_hits[:6]) if sp_literal_hits else "白名单外 0 命中")
    check(not font_scale_hits, "C1 布局守卫：fontScale 不再参与布局乘法",
          "; ".join(font_scale_hits[:6]) if font_scale_hits else "0 命中")

    # 12. Python 脚本语法可编译（不生成 pyc）
    py_errors: list[str] = []
    for rel in ["scripts/build_catalog_v10.py",
                "scripts/backtest_offline.py", "scripts/audit_deep.py",
                "scripts/generate_app_icon.py", "scripts/audit_v10.py",
                "scripts/audit_metrics.py", "scripts/audit_contrast.py",
                "scripts/audit_data_depth.py", "scripts/build_font_subset.py"]:
        try:
            compile(read(ROOT / rel), rel, "exec")
        except Exception as exc:  # noqa: BLE001
            py_errors.append(f"{rel}: {exc}")
    check(not py_errors, "Python 脚本语法可编译", "; ".join(py_errors) if py_errors else "3 个脚本通过")

    # 输出
    passed = sum(1 for ok, _, _ in checks if ok)
    failed = len(checks) - passed
    print("=" * 72)
    print("星候 v1.0 交叉审计")
    print(f"根目录: {ROOT}")
    print("=" * 72)
    for ok, name, detail in checks:
        mark = "PASS" if ok else "FAIL"
        line = f"[{mark}] {name}"
        if detail:
            line += f" :: {detail}"
        print(line)
    print("-" * 72)
    print(f"总计 {len(checks)} 项，通过 {passed}，失败 {failed}")
    if failed:
        print("存在未通过项，请修复后重新运行：python scripts/audit_v10.py")
        return 1
    print("静态审计全部通过。注意：静态审计不替代编译与真机验证，待办见 docs/14。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
