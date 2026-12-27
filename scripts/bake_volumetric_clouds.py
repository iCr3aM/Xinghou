#!/usr/bin/env python3
"""离线烘焙体积云切片（自研程序化，无第三方图片）。

输出 3 张 1440×810 RGBA 周期平铺切片到 core/weatherscene/src/main/assets/weatherscene/：
  - cloud_overcast.png     层积云幕（高覆盖、柔和平缓的云顶层）
  - cloud_cumulonimbus.png 积云群（有间隙的团块、受光顶与背光底）
  - cloud_thin.png         卷云/薄云丝（拉伸纤维状高空云）
通道约定（与 SceneShaders 对齐）：
  R = 云顶相对深度（用于视差与云穿字）、G = Beer-Lambert 受光、B/A = 密度/覆盖
"""
from __future__ import annotations

import math
import pathlib
import sys

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parents[1]
OUT_DIR = ROOT / "core/weatherscene/src/main/assets/weatherscene"
PREVIEW_DIR = ROOT / "build"

OUT_W, OUT_H = 1440, 810
BASE_W, BASE_H = 360, 203


def _hash2(ix: int, iy: int, seed: int) -> float:
    n = (ix * 374761393 + iy * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFFFF) / 16777216.0


def _noise_tile(u: float, v: float, px: int, py: int, seed: int) -> float:
    x = u * px
    y = v * py
    ix = math.floor(x)
    iy = math.floor(y)
    fx = x - ix
    fy = y - iy
    ux = fx * fx * (3.0 - 2.0 * fx)
    uy = fy * fy * (3.0 - 2.0 * fy)
    x0 = ix % px
    x1 = (ix + 1) % px
    y0 = iy % py
    y1 = (iy + 1) % py
    a = _hash2(x0, y0, seed)
    b = _hash2(x1, y0, seed)
    c = _hash2(x0, y1, seed)
    d = _hash2(x1, y1, seed)
    return (a + (b - a) * ux) + ((c + (d - c) * ux) - (a + (b - a) * ux)) * uy


def _fbm_tile(u: float, v: float, px: int, py: int, seed: int, octaves: int = 5, gain: float = 0.5) -> float:
    total = 0.0
    amp = 1.0
    norm = 0.0
    for i in range(octaves):
        total += amp * _noise_tile(u, v, px * (1 << i), py * (1 << i), seed + i * 7919)
        norm += amp
        amp *= gain
    return total / norm


def _smoothstep(e0: float, e1: float, x: float) -> float:
    t = max(0.0, min(1.0, (x - e0) / (e1 - e0)))
    return t * t * (3.0 - 2.0 * t)


TYPES = {
    "cloud_overcast.png": ("stratus", 1001),
    "cloud_cumulonimbus.png": ("cumulus", 2002),
    "cloud_thin.png": ("cirrus", 3003),
}


def _density(kind: str, u: float, v: float, seed: int) -> tuple[float, float]:
    if kind == "cumulus":
        w1 = _fbm_tile(u, v, 2, 2, seed + 11, 3) - 0.5
        w2 = _fbm_tile(u, v, 3, 3, seed + 12, 3) - 0.5
        uu = u + w1 * 0.18
        vv = v + w2 * 0.13
        base = _fbm_tile(uu, vv, 2, 3, seed + 1, 5)
        fluff = _fbm_tile(uu, vv, 6, 7, seed + 2, 4)
        fine = _fbm_tile(u, v, 18, 22, seed + 3, 3)
        d = base * 0.54 + fluff * 0.34 + fine * 0.12
        dens = _smoothstep(0.45, 0.64, d) * 0.98
        height = _fbm_tile(uu, vv, 3, 4, seed + 4, 3)
        return dens, height
    if kind == "stratus":
        w1 = _fbm_tile(u, v, 2, 2, seed + 21, 3) - 0.5
        uu = u + w1 * 0.10
        base = _fbm_tile(uu, v, 2, 3, seed + 22, 5)
        billow = _fbm_tile(uu, v, 5, 7, seed + 23, 4)
        fine = _fbm_tile(u, v, 18, 22, seed + 24, 3)
        d = 0.56 + (base - 0.5) * 0.50 + (billow - 0.5) * 0.38 + (fine - 0.5) * 0.14
        dens = _smoothstep(0.20, 0.60, d) * 0.98
        height = _fbm_tile(uu, v, 4, 5, seed + 25, 3)
        return dens, height
    # cirrus
    warp = _fbm_tile(u, v, 3, 2, seed + 31, 3) - 0.5
    uu = u + warp * 0.16
    stretch = _fbm_tile(uu, v, 2, 7, seed + 32, 5)
    fine = _fbm_tile(uu, v, 7, 20, seed + 33, 4)
    d = stretch * 0.68 + fine * 0.32
    dens = _smoothstep(0.46, 0.72, d) * 0.86
    height = _fbm_tile(uu, v, 5, 9, seed + 34, 3)
    return dens, height


def bake(kind: str, seed: int) -> Image.Image:
    w, h = BASE_W, BASE_H
    dens = [[0.0] * w for _ in range(h)]
    height = [[0.0] * w for _ in range(h)]
    for y in range(h):
        v = y / h
        for x in range(w):
            u = x / w
            d, ht = _density(kind, u, v, seed)
            dens[y][x] = d
            height[y][x] = ht

    # 方向光 Beer-Lambert 自阴影：沿太阳方向（左上）累积光学厚度，得到云顶亮、云底暗、迎光边亮
    sun_dx, sun_dy = -0.55, -0.83
    steps = [0.014, 0.030, 0.050, 0.078, 0.112]
    light = [[0.0] * w for _ in range(h)]
    for y in range(h):
        v = y / h
        for x in range(w):
            u = x / w
            od = 0.0
            for k, s in enumerate(steps):
                sx = int((u + sun_dx * s) * w) % w
                sy = int((v + sun_dy * s) * h) % h
                od += dens[sy][sx] * (1.0 - k * 0.12)
            trans = math.exp(-1.18 * od)
            ambient = 0.24 + 0.20 * height[y][x]
            light[y][x] = max(0.0, min(1.0, ambient + trans * 0.78))

    depth_img = Image.new("L", (w, h))
    light_img = Image.new("L", (w, h))
    dens_img = Image.new("L", (w, h))
    dp, lp, np_ = depth_img.load(), light_img.load(), dens_img.load()
    for y in range(h):
        for x in range(w):
            dp[x, y] = int(max(0.0, min(1.0, height[y][x])) * 255)
            lp[x, y] = int(max(0.0, min(1.0, light[y][x])) * 255)
            np_[x, y] = int(max(0.0, min(1.0, dens[y][x])) * 255)
    big = (OUT_W, OUT_H)
    depth_r = depth_img.resize(big, Image.Resampling.BICUBIC)
    light_r = light_img.resize(big, Image.Resampling.BICUBIC)
    dens_r = dens_img.resize(big, Image.Resampling.BICUBIC)
    return Image.merge("RGBA", (depth_r, light_r, dens_r, dens_r))


def _preview(images: dict[str, Image.Image]) -> None:
    w, h = 480, 270
    sheet = Image.new("RGB", (w * 3, h), (16, 22, 34))
    for i, name in enumerate(["cloud_overcast.png", "cloud_cumulonimbus.png", "cloud_thin.png"]):
        im = images[name].resize((w, h), Image.Resampling.BILINEAR)
        px = im.load()
        bg = Image.new("RGB", (w, h), (18, 28, 48))
        bp = bg.load()
        for y in range(h):
            for x in range(w):
                r, g, b, a = px[x, y]
                dens = b / 255.0
                lit = g / 255.0
                cloud = (int(196 + 55 * lit), int(204 + 48 * lit), int(216 + 38 * lit))
                if name == "cloud_thin.png":
                    cloud = (int(226 + 25 * lit), int(234 + 20 * lit), int(246 + 8 * lit))
                elif name == "cloud_overcast.png":
                    cloud = (int(150 + 70 * lit), int(162 + 66 * lit), int(180 + 55 * lit))
                k = min(1.0, dens * 0.94)
                br, bgc, bb = bp[x, y]
                bp[x, y] = (
                    int(br + (cloud[0] - br) * k),
                    int(bgc + (cloud[1] - bgc) * k),
                    int(bb + (cloud[2] - bb) * k),
                )
        sheet.paste(bg, (i * w, 0))
    PREVIEW_DIR.mkdir(parents=True, exist_ok=True)
    sheet.save(PREVIEW_DIR / "volumetric_cloud_preview.png")


def main() -> int:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    images: dict[str, Image.Image] = {}
    for name, (kind, seed) in TYPES.items():
        img = bake(kind, seed)
        img.save(OUT_DIR / name, "PNG", optimize=True)
        images[name] = img
        print(f"{name}: {img.size} {(OUT_DIR / name).stat().st_size} bytes")
    _preview(images)
    return 0


if __name__ == "__main__":
    sys.exit(main())
