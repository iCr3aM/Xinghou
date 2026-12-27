#!/usr/bin/env python3
"""导入公开许可（CC0）真实天空素材并派生三张独立云型主图。

- 来源与许可见 scripts/weather_sources.lock.json（Poly Haven CC0，作者与来源页逐项登记）。
- 原始大图下载到 build/weather_sources/，不入库；派生图入库到 core/weatherscene/src/main/assets/weatherscene/。
- 输出 cloud_overcast.png / cloud_cumulonimbus.png / cloud_thin.png（1440x810 RGBA，RGB=受光灰度，A=覆盖）
  以及 sources_manifest.json，记录来源、作者、许可、原始与派生 SHA-256，供署名与守卫审计。
"""
from __future__ import annotations

import hashlib
import json
import pathlib
import sys
import time
import urllib.request

from PIL import Image, ImageFilter

ROOT = pathlib.Path(__file__).resolve().parents[1]
LOCK = ROOT / "scripts/weather_sources.lock.json"
RAW_DIR = ROOT / "build/weather_sources"
OUT_DIR = ROOT / "core/weatherscene/src/main/assets/weatherscene"
OW, OH = 1440, 810
TRANSFORM_VERSION = "1.0.0"


def sha256(path: pathlib.Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def smoothstep(e0: float, e1: float, x: float) -> float:
    if e0 == e1:
        return 0.0 if x < e0 else 1.0
    t = max(0.0, min(1.0, (x - e0) / (e1 - e0)))
    return t * t * (3.0 - 2.0 * t)


def ensure_source(src: dict) -> pathlib.Path:
    RAW_DIR.mkdir(parents=True, exist_ok=True)
    path = RAW_DIR / f"{src['id']}.jpg"
    if not path.is_file() or sha256(path) != src["sourceSha256"]:
        print(f"download {src['id']} ...")
        req = urllib.request.Request(src["downloadUrl"], headers={"User-Agent": "XinghouAssetImporter/1.0"})
        with urllib.request.urlopen(req, timeout=120) as resp, path.open("wb") as out:
            while True:
                chunk = resp.read(1 << 20)
                if not chunk:
                    break
                out.write(chunk)
    digest = sha256(path)
    if digest != src["sourceSha256"]:
        raise SystemExit(f"source hash mismatch for {src['id']}: {digest} != {src['sourceSha256']}")
    return path


def extract_cloud(src_path: pathlib.Path, src: dict) -> Image.Image:
    t0 = time.time()
    crop = tuple(src["crop"])
    im = Image.open(src_path).convert("RGB").crop(crop).resize((OW, OH), Image.Resampling.LANCZOS)
    px = im.load()
    mode = src["mode"]
    lums = []
    for y in range(0, OH, 4):
        for x in range(0, OW, 4):
            r, g, b = px[x, y]
            lums.append((0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0)
    lums.sort()
    p10 = lums[int(len(lums) * 0.10)]
    p50 = lums[int(len(lums) * 0.50)]
    p90 = lums[int(len(lums) * 0.90)]
    out = Image.new("RGBA", (OW, OH), (255, 255, 255, 0))
    op = out.load()
    edge = 0.055
    for y in range(OH):
        ny = y / OH
        vfade = smoothstep(0.0, 0.05, ny) * (1.0 - smoothstep(0.92, 1.0, ny))
        for x in range(OW):
            nx = x / OW
            efade = smoothstep(0.0, edge, nx) * (1.0 - smoothstep(1.0 - edge, 1.0, nx))
            r, g, b = px[x, y]
            r /= 255.0
            g /= 255.0
            b /= 255.0
            luma = 0.2126 * r + 0.7152 * g + 0.0722 * b
            mx = max(r, g, b)
            mn = min(r, g, b)
            sat = (mx - mn) / max(mx, 1e-4)
            blueness = max(0.0, b - r) / max(b, 1e-4)
            if mode == "overcast":
                score = luma * 0.85 + (1.0 - sat) * 0.34 - blueness * 0.20
                a = smoothstep(0.34, 0.76, score)
                a = min(1.0, 0.18 + 0.82 * a + 0.16 * smoothstep(p50, p90, luma))
            elif mode == "cumulo":
                score = luma * 0.78 + (1.0 - sat) * 0.40 - blueness * 0.95
                a = smoothstep(0.42, 0.72, score)
                a = smoothstep(0.18, 0.58, a * (0.72 + 0.42 * smoothstep(p50, p90, luma)))
            elif mode == "thin":
                score = luma * 0.72 + (1.0 - sat) * 0.46 - blueness * 0.80
                a = smoothstep(0.40, 0.68, score)
                a = min(1.0, a * (0.55 + 0.55 * smoothstep(p50, p90, luma)))
            else:
                a = 0.0
            if luma > 0.985 and sat < 0.12:
                a *= 0.35
            a *= efade * vfade
            if a <= 0.002:
                continue
            rel = (luma - p10) / max(p90 - p10, 0.05)
            rel = max(0.0, min(1.0, rel))
            lum_out = 0.56 + 0.44 * rel
            gv = int(lum_out * 255.0 + 0.5)
            op[x, y] = (gv, gv, gv, int(max(0.0, min(1.0, a)) * 255.0 + 0.5))
    out = out.filter(ImageFilter.GaussianBlur(0.5))
    print(f"extract {src['output']} mode={mode} p10/50/90={p10:.2f}/{p50:.2f}/{p90:.2f} {time.time()-t0:.1f}s")
    return out


def main() -> int:
    lock = json.loads(LOCK.read_text(encoding="utf-8"))
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    outputs = []
    for src in lock["sources"]:
        raw = ensure_source(src)
        bank = extract_cloud(raw, src)
        out_path = OUT_DIR / src["output"]
        bank.save(out_path, "PNG", optimize=True)
        outputs.append({
            "name": src["output"],
            "role": src["role"],
            "source": {
                "id": src["id"],
                "title": src["title"],
                "author": src["author"],
                "license": src["license"],
                "licenseUrl": src["licenseUrl"],
                "sourcePage": src["sourcePage"],
                "sourceSha256": src["sourceSha256"],
                "transformVersion": TRANSFORM_VERSION,
                "crop": src["crop"],
                "mode": src["mode"],
            },
            "bytes": out_path.stat().st_size,
            "sha256": sha256(out_path),
            "width": OW,
            "height": OH,
        })
        print(f"  saved {out_path.name} {out_path.stat().st_size} bytes sha256={outputs[-1]['sha256'][:12]}...")
    manifest = {
        "schemaVersion": 1,
        "generatedBy": "scripts/import_reference_weather_assets.py",
        "transformVersion": TRANSFORM_VERSION,
        "licenseFiles": [
            "licenses/polyhaven_CC0.txt",
            "licenses/skycons_PUBLIC_DOMAIN.txt",
            "licenses/meteocons_MIT.txt",
        ],
        "outputs": outputs,
    }
    (OUT_DIR / "sources_manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"import done: {len(outputs)} cloud banks")
    return 0


if __name__ == "__main__":
    sys.exit(main())
