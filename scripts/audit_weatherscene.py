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
    check(data.get("procedural") is True and data.get("thirdParty") is False,
          "资产清单标记为自研程序化且无第三方素材", f"procedural={data.get('procedural')} thirdParty={data.get('thirdParty')}")
    check(len(files) >= 12, "资产文件数量达到清单要求（云切片/噪声/整景叠加）", f"count={len(files)}")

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
    check(total_bytes == data.get("totalBytes") and total_bytes <= 3 * 1024 * 1024,
          "资产总体积符合 3MB 预算", f"totalBytes={total_bytes}")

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

    bank = next((i for i in files if i.get("name") == "cloud_bank.png"), None)
    check(bank is not None and bank.get("width") == 1080 and bank.get("height") == 631,
          "云层主图为 1080x631 单张手绘感自研云图")
    check(data.get("cloudBank", {}).get("width") == 1080 and data.get("cloudBank", {}).get("height") == 631,
          "清单记录云层主图尺寸")
    snow = next((i for i in files if i.get("name") == "snow_puff.png"), None)
    rain = next((i for i in files if i.get("name") == "rain_streak.png"), None)
    check(snow is not None and snow.get("width") == 64 and snow.get("height") == 64
          and rain is not None and rain.get("width") == 32 and rain.get("height") == 128,
          "降水粒子贴图：雪团 64x64 + 雨丝 32x128")
    lut = next((i for i in files if i.get("name") == "noise_lut.png"), None)
    check(lut is not None and lut.get("width") == 256 and lut.get("height") == 256,
          "噪声 LUT 为 256x256")

    # ---------- 生成脚本 ----------
    script = read(ROOT / "scripts/build_weather_assets.py")
    check("urlopen" not in script and "requests" not in script and "http://" not in script and "https://" not in script,
          "资产生成脚本无联网下载逻辑")
    check("PIL" in script and "from PIL import Image" in script and "sha256" in script,
          "资产生成脚本使用离线 PIL 烘焙并输出 SHA-256")
    check('seed' in script and 'SEED = 20261227' in script, "资产生成使用固定种子")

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
        check("applyCloudBank(" in shader_src and "uCloudBank" in shader_src
              and "uSnowTex" in shader_src and "uRainTex" in shader_src
              and "texture(uSnowTex, q).a" in shader_src and "texture(uRainTex, vec2(qx, qy)).a" in shader_src,
              "云层为单张云图分层染色 + 雪/雨精灵贴图采样")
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

    failed = [r for r in results if not r[0]]
    for ok, name, detail in results:
        status = "PASS" if ok else "FAIL"
        suffix = f"（{detail}）" if detail and not ok else (f"（{detail}）" if detail else "")
        print(f"[{status}] {name}{suffix}")
    print(f"总计 {len(results)} 项，失败 {len(failed)} 项")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
