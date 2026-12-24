#!/usr/bin/env python3
"""场景底图资产管线。

从 data/raw/scenes/ 读取已归档的真实天体图像（可选用 --download 经 curl 重新拉取），
按目标分辨率裁切、可选生成 day/dusk/night 调色变体、剥离 EXIF/ICC，
输出 WebP 到 core/data/src/main/assets/offline/scenes/，并写 manifest.json
（含来源 URL、license、credit、modified、sha256、bytes、尺寸与裁切焦点）。

原始大图不入 APK：仅 data/raw/scenes/ 内归档；APK 内只放处理后的 WebP。

用法：
    python scripts/build_scene_assets.py            # 读取本地原图并生成资产
    python scripts/build_scene_assets.py --download # 先用 curl 补拉来源图再生成
"""
from __future__ import annotations

import argparse
import hashlib
import json
import subprocess
import sys
from datetime import date
from pathlib import Path

from PIL import Image, ImageEnhance

ROOT = Path(__file__).resolve().parent.parent
RAW_DIR = ROOT / "data" / "raw" / "scenes"
OUT_DIR = ROOT / "core" / "data" / "src" / "main" / "assets" / "offline" / "scenes"
MANIFEST_PATH = OUT_DIR / "manifest.json"

TARGET_LANDSCAPE = (1080, 1120)
TARGET_SQUARE = (1024, 1060)
WEBP_QUALITY = 80
WEBP_METHOD = 6

# 原始归档来源登记：均为可核验的 Wikimedia Commons / NASA 公开授权图。
RAW_SOURCES = {
    "everest_himalayas_cc_by4.jpg": {
        "url": "https://commons.wikimedia.org/wiki/File:Everest,_Himalayas.jpg",
        "license": "CC BY 4.0",
        "licenseUrl": "https://creativecommons.org/licenses/by/4.0/",
        "credit": "Vyacheslav Argenberg",
        "attributionRequired": True,
    },
    "sgr_a_polarised_cc_by4.jpg": {
        "url": "https://commons.wikimedia.org/wiki/File:A_view_of_the_Milky_Way_supermassive_black_hole_Sagittarius_A*_in_polarised_light_(eso2406a).jpg",
        "license": "CC BY 4.0",
        "licenseUrl": "https://creativecommons.org/licenses/by/4.0/",
        "credit": "EHT Collaboration / ESO",
        "attributionRequired": True,
    },
    "m87_eht_ccby3.jpg": {
        "url": "https://commons.wikimedia.org/wiki/File:Black_hole_-_Messier_87_crop_max_res.jpg",
        "license": "CC BY 3.0",
        "licenseUrl": "https://creativecommons.org/licenses/by/3.0/",
        "credit": "EHT Collaboration / ESO (eso1907a)",
        "attributionRequired": True,
    },
    "titan_cassini_pd.jpg": {
        "url": "https://commons.wikimedia.org/wiki/File:Titan_globe.jpg",
        "license": "Public domain",
        "licenseUrl": "https://www.jpl.nasa.gov/images/policy/index.cfm",
        "credit": "NASA/JPL/Space Science Institute",
        "attributionRequired": False,
    },
}

# 已发布底图配置：id 为 manifest 与运行时 ScenePlate 共用的主键。
# titan 原图为太空球体照，不适用于第一人称天幕，仅作归档参考，不发布。
PLATES = [
    {
        "id": "earth_everest",
        "bodyIds": ["earth_everest"],
        "sceneKind": "EARTH_NIGHT_CLOUD",
        "raw": "everest_himalayas_cc_by4.jpg",
        "target": TARGET_LANDSCAPE,
        "variants": {
            "day": {"brightness": 1.02, "saturation": 1.0, "tint": None},
            "dusk": {"brightness": 0.88, "saturation": 0.94, "tint": ((255, 142, 64), 0.22)},
            "night": {"brightness": 0.44, "saturation": 0.82, "tint": ((14, 26, 64), 0.30)},
        },
        "cropFocus": {"x": 0.5, "y": 0.30},
    },
    {
        "id": "bh_sgr_a",
        "bodyIds": ["bh_sgr_a"],
        "sceneKind": "BLACK_HOLE",
        "raw": "sgr_a_polarised_cc_by4.jpg",
        "target": TARGET_SQUARE,
        "variants": {"plate": {"brightness": 1.0, "saturation": 1.0, "tint": None}},
        "cropFocus": {"x": 0.5, "y": 0.5},
    },
    {
        "id": "bh_m87",
        "bodyIds": ["bh_m87"],
        "sceneKind": "BLACK_HOLE",
        "raw": "m87_eht_ccby3.jpg",
        "target": TARGET_SQUARE,
        "variants": {"plate": {"brightness": 1.0, "saturation": 1.0, "tint": None}},
        "cropFocus": {"x": 0.5, "y": 0.5},
    },
]


def sha256_of(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def curl_download(raw_name: str, url: str) -> bool:
    """用 curl 把来源图补拉进 data/raw/scenes/（仅在原图缺失时）。"""
    dest = RAW_DIR / raw_name
    if dest.is_file() and dest.stat().st_size > 0:
        return True
    cmd = [
        "curl", "-sL", "--max-time", "120",
        "-A", "xinghou-scene-assets/1.0 (offline weather app asset pipeline)",
        "-o", str(dest), url,
    ]
    print(f"[download] {raw_name} <- {url}")
    result = subprocess.run(cmd, capture_output=True, text=True)
    if result.returncode != 0 or not dest.is_file() or dest.stat().st_size == 0:
        print(f"[download] FAILED for {raw_name}: rc={result.returncode}")
        return False
    return True


def crop_focus(img: Image.Image, target_w: int, target_h: int, fx: float, fy: float) -> Image.Image:
    """按焦点裁切并缩放到目标分辨率：焦点决定裁切窗口的中心（如 0.5/0.30 取上部山脊）。"""
    src_w, src_h = img.size
    src_ratio = src_w / src_h
    tgt_ratio = target_w / target_h
    if src_ratio > tgt_ratio:
        # 原图更宽：按高度裁宽度
        crop_h = src_h
        crop_w = int(round(crop_h * tgt_ratio))
        if crop_w > src_w:
            crop_w = src_w
    else:
        crop_w = src_w
        crop_h = int(round(crop_w / tgt_ratio))
        if crop_h > src_h:
            crop_h = src_h
    cx = min(max(fx, 0.0), 1.0) * (src_w - crop_w)
    cy = min(max(fy, 0.0), 1.0) * (src_h - crop_h)
    box = (int(round(cx)), int(round(cy)), int(round(cx)) + crop_w, int(round(cy)) + crop_h)
    cropped = img.crop(box)
    return cropped.resize((target_w, target_h), Image.LANCZOS)


def apply_grade(img: Image.Image, spec: dict) -> Image.Image:
    """调色层：亮度 / 饱和度 / 可选整色 tint（用于 day/dusk/night 变体）。"""
    out = img
    brightness = spec.get("brightness", 1.0)
    if abs(brightness - 1.0) > 1e-3:
        out = ImageEnhance.Brightness(out).enhance(brightness)
    saturation = spec.get("saturation", 1.0)
    if abs(saturation - 1.0) > 1e-3:
        out = ImageEnhance.Color(out).enhance(saturation)
    tint = spec.get("tint")
    if tint:
        rgb, strength = tint
        solid = Image.new("RGB", out.size, tuple(rgb))
        out = Image.blend(out, solid, float(strength))
    return out


def save_webp(img: Image.Image, dest: Path) -> int:
    """剥离 EXIF/ICC 后写 WebP：用全新图像对象，仅携带像素数据。"""
    clean = Image.new("RGB", img.size)
    clean.putdata(list(img.convert("RGB").getdata()))
    clean.save(dest, format="WEBP", quality=WEBP_QUALITY, method=WEBP_METHOD)
    return dest.stat().st_size


def build_all(download: bool) -> int:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    RAW_DIR.mkdir(parents=True, exist_ok=True)

    manifest = {
        "schemaVersion": "1.0",
        "catalogId": "xinghou_scene_plates_v1",
        "generatedOn": date.today().isoformat(),
        "webpQuality": WEBP_QUALITY,
        "targetSizes": {"landscape": list(TARGET_LANDSCAPE), "square": list(TARGET_SQUARE)},
        "plates": [],
        "archivedOnly": [
            {
                "raw": "titan_cassini_pd.jpg",
                "sceneKind": "TITAN",
                "reason": "orbiter globe photo, unsuitable for first-person sky dome; retained as archive only",
                "sourceUrl": RAW_SOURCES["titan_cassini_pd.jpg"]["url"],
                "license": "Public domain",
                "credit": RAW_SOURCES["titan_cassini_pd.jpg"]["credit"],
            }
        ],
    }
    total_bytes = 0
    for plate in PLATES:
        raw_name = plate["raw"]
        meta = RAW_SOURCES[raw_name]
        if download and not curl_download(raw_name, meta["url"]):
            continue
        raw_path = RAW_DIR / raw_name
        if not raw_path.is_file():
            print(f"[skip] missing raw: {raw_name}")
            continue
        raw_bytes = raw_path.stat().st_size
        with Image.open(raw_path) as img:
            raw_size = img.size
            focused = crop_focus(img, plate["target"][0], plate["target"][1],
                                 plate["cropFocus"]["x"], plate["cropFocus"]["y"])
        variants_out = []
        for vname, grade in plate["variants"].items():
            fname = f"{plate['id']}_{'base' if vname == 'plate' else vname}.webp"
            dest = OUT_DIR / fname
            graded = apply_grade(focused, grade)
            nbytes = save_webp(graded, dest)
            total_bytes += nbytes
            with Image.open(dest) as check:
                width, height = check.size
            variants_out.append({
                "variant": vname,
                "file": fname,
                "width": width,
                "height": height,
                "bytes": nbytes,
                "sha256": sha256_of(dest),
            })
            print(f"[ok] {fname}: {nbytes / 1024:.0f} KB ({width}x{height})")
        manifest["plates"].append({
            "id": plate["id"],
            "bodyIds": plate["bodyIds"],
            "sceneKind": plate["sceneKind"],
            "source": {
                "url": meta["url"],
                "license": meta["license"],
                "licenseUrl": meta["licenseUrl"],
                "credit": meta["credit"],
                "attributionRequired": meta["attributionRequired"],
            },
            "rawFile": f"data/raw/scenes/{raw_name}",
            "rawBytes": raw_bytes,
            "rawSha256": sha256_of(raw_path),
            "rawSize": list(raw_size),
            "modified": date.today().isoformat(),
            "cropFocus": plate["cropFocus"],
            "variants": variants_out,
        })

    MANIFEST_PATH.write_text(
        json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8",
    )
    print("-" * 60)
    print(f"manifest -> {MANIFEST_PATH.relative_to(ROOT)}")
    print(f"APK 内底图总量: {total_bytes / 1024:.0f} KB")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--download", action="store_true",
                        help="用 curl 补拉缺失的来源原图到 data/raw/scenes/")
    args = parser.parse_args()
    return build_all(args.download)


if __name__ == "__main__":
    sys.exit(main())
