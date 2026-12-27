#!/usr/bin/env python3
"""气候展示引擎程序化资产生成脚本（自研、零第三方图片）。

生成并写入 core/weatherscene/src/main/assets/weatherscene/：
  - cloud_atlas.png    4x2 共 8 张云切片（RGB=内部明暗/灰度光照通道，A=覆盖密度）
  - noise_lut.png      256x256 四通道可平铺噪声 LUT
  - overlay_*.png      10 张天气整景叠加图（透明底，叠在色板渐变上构成静态回退）
  - assets_manifest.json  种子、尺寸、字节数、SHA-256 与脚本版本

所有图像均由固定种子的确定噪声函数离线烘焙，结果可复现、可哈希校验。
"""
from __future__ import annotations

import hashlib
import json
import math
import pathlib
import sys

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parents[1]
OUT_DIR = ROOT / "core/weatherscene/src/main/assets/weatherscene"
SCRIPT_VERSION = "1.0.0"
SEED = 20261227

ATLAS_WIDTH = 1024
ATLAS_HEIGHT = 512
SPRITE_COLUMNS = 4
SPRITE_ROWS = 2
SPRITE_SIZE = 256
NOISE_SIZE = 256
OVERLAY_WIDTH = 360
OVERLAY_HEIGHT = 640

OVERLAY_NAMES = ["clear", "partly", "cloudy", "overcast", "fog", "haze", "dust", "rain", "snow", "thunder"]


# ---------- 确定性噪声 ----------

def _hash2(ix: int, iy: int, seed: int) -> float:
    n = (ix * 374761393 + iy * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFFFF) / 16777216.0


def _smooth(t: float) -> float:
    return t * t * (3.0 - 2.0 * t)


def vnoise(x: float, y: float, seed: int, period: int = 0) -> float:
    ix = math.floor(x)
    iy = math.floor(y)
    fx = _smooth(x - ix)
    fy = _smooth(y - iy)
    if period > 0:
        x0 = ix % period
        x1 = (ix + 1) % period
        y0 = iy % period
        y1 = (iy + 1) % period
    else:
        x0, x1, y0, y1 = ix, ix + 1, iy, iy + 1
    a = _hash2(x0, y0, seed)
    b = _hash2(x1, y0, seed)
    c = _hash2(x0, y1, seed)
    d = _hash2(x1, y1, seed)
    return (a + (b - a) * fx) * (1.0 - fy) + (c + (d - c) * fx) * fy


def fbm(x: float, y: float, seed: int, octaves: int = 4, gain: float = 0.5, lacunarity: float = 2.03) -> float:
    total = 0.0
    amp = 0.5
    norm = 0.0
    px, py = x, y
    for i in range(octaves):
        total += vnoise(px, py, seed + i * 131) * amp
        norm += amp
        px = px * lacunarity + 17.3
        py = py * lacunarity + 5.7
        amp *= gain
    return total / max(norm, 1e-6)


def smoothstep(edge0: float, edge1: float, x: float) -> float:
    if edge0 == edge1:
        return 0.0 if x < edge0 else 1.0
    t = max(0.0, min(1.0, (x - edge0) / (edge1 - edge0)))
    return t * t * (3.0 - 2.0 * t)


# ---------- 云切片 ----------

_PUFF_CACHE: dict[tuple[int, int], list[tuple[float, float, float, float]]] = {}


def _puffs_for(variant: int) -> list[tuple[float, float, float, float]]:
    """每个切片的云团簇：固定种子生成的多个椭圆云团（x, y, rx, ry），积云/层云/薄云同一模型不同分布。"""
    key = (variant, 0)
    cached = _PUFF_CACHE.get(key)
    if cached is not None:
        return cached
    seed = SEED + variant * 977
    puffs: list[tuple[float, float, float, float]] = []
    if variant <= 3:
        # 积云：宽底、顶部起伏的云塔，底部略平。
        count = 9 + variant
        for i in range(count):
            t = i / max(1, count - 1)
            cx = -0.62 + 1.24 * t + (_hash2(i, 1, seed) - 0.5) * 0.22
            arch = math.sin(t * math.pi)
            cy = 0.18 - 0.34 * arch + (_hash2(i, 2, seed) - 0.5) * 0.20
            r = (0.26 + 0.20 * _hash2(i, 3, seed)) * (0.72 + 0.42 * arch)
            puffs.append((cx, cy, r * 1.18, r * 0.92))
    elif variant <= 5:
        # 层云/雨云：横向铺展、较扁、覆盖更满。
        count = 14 + (variant - 4) * 2
        for i in range(count):
            t = i / max(1, count - 1)
            cx = -0.72 + 1.44 * t + (_hash2(i, 1, seed) - 0.5) * 0.16
            cy = 0.06 - 0.16 * math.sin(t * math.pi) + (_hash2(i, 2, seed) - 0.5) * 0.24
            r = 0.28 + 0.20 * _hash2(i, 3, seed)
            puffs.append((cx, cy, r * 1.35, r * 0.72))
    else:
        # 薄纱/卷云：细长、稀疏、低覆盖。
        count = 10
        for i in range(count):
            t = i / max(1, count - 1)
            cx = -0.68 + 1.36 * t + (_hash2(i, 1, seed) - 0.5) * 0.2
            cy = 0.05 * math.sin(t * 4.0 + variant) + (_hash2(i, 2, seed) - 0.5) * 0.2
            r = 0.20 + 0.14 * _hash2(i, 3, seed)
            puffs.append((cx, cy, r * 1.8, r * 0.48))
    _PUFF_CACHE[key] = puffs
    return puffs


def cloud_pixel(u: float, v: float, variant: int) -> tuple[int, int, int, int]:
    seed = SEED + variant * 977
    nx = (u - 0.5) * 2.0
    ny = (v - 0.5) * 2.0
    keep = 1.0
    for cx, cy, rx, ry in _puffs_for(variant):
        dx = (nx - cx) / rx
        dy = (ny - cy) / ry
        d = math.sqrt(dx * dx + dy * dy)
        if d < 1.0:
            bump = 1.0 - d
            keep *= 1.0 - bump * bump * (3.0 - 2.0 * bump) * 0.86
    union = 1.0 - keep
    if variant <= 3:
        # 积云底部压平
        union *= 1.0 - smoothstep(0.30, 0.66, ny)
    n = fbm(nx * 1.55 + variant * 1.7, ny * 1.55 - variant * 0.9, seed, 5)
    detail = fbm(nx * 3.4 + 3.3, ny * 3.4 + 1.9, seed + 61, 4)
    # 噪声侵蚀轮廓：边缘碎云与内部密度起伏，统一由同一噪声模型驱动。
    field = union * (0.66 + 0.64 * n) + (n - 0.5) * 0.34
    alpha = smoothstep(0.23, 0.54, field)
    if variant >= 6:
        alpha *= 0.62
    # 避免采样切片边界露出硬边
    edge = max(abs(nx), abs(ny))
    alpha *= 1.0 - smoothstep(0.80, 0.99, edge)
    if alpha <= 0.002:
        return (200, 200, 200, 0)
    # 内部明暗：上方受光、底部略暗，叠细噪声与边缘亮边（预烘方向光）。
    light = 0.62 + 0.18 * (1.0 - v) + 0.44 * (detail - 0.5) + 0.14 * (n - 0.5)
    rim = smoothstep(0.72, 0.98, field) * 0.16
    lum = max(0.0, min(1.0, light + rim))
    g = int(lum * 255.0 + 0.5)
    return (g, g, g, int(alpha * 255.0 + 0.5))


def build_cloud_atlas() -> Image.Image:
    atlas = Image.new("RGBA", (ATLAS_WIDTH, ATLAS_HEIGHT), (150, 150, 150, 0))
    small = SPRITE_SIZE
    for variant in range(SPRITE_COLUMNS * SPRITE_ROWS):
        sprite = Image.new("RGBA", (small, small))
        pixels = []
        for y in range(small):
            v = (y + 0.5) / small
            for x in range(small):
                u = (x + 0.5) / small
                pixels.append(cloud_pixel(u, v, variant))
        sprite.putdata(pixels)
        sprite = sprite.resize((SPRITE_SIZE, SPRITE_SIZE), Image.Resampling.BICUBIC)
        # 放大后在透明边缘乘回 alpha，避免双线性把背景灰度带进来导致暗边。
        px = sprite.load()
        for y in range(SPRITE_SIZE):
            for x in range(SPRITE_SIZE):
                r, g, b, a = px[x, y]
                if a == 0:
                    px[x, y] = (200, 200, 200, 0)
                else:
                    px[x, y] = (r, g, b, a)
        col = variant % SPRITE_COLUMNS
        row = variant // SPRITE_COLUMNS
        atlas.paste(sprite, (col * SPRITE_SIZE, row * SPRITE_SIZE))
    return atlas


# ---------- 噪声 LUT ----------

def build_noise_lut() -> Image.Image:
    img = Image.new("RGBA", (NOISE_SIZE, NOISE_SIZE))
    data = []
    channels = [(4, SEED + 11), (8, SEED + 29), (16, SEED + 47), (32, SEED + 71)]
    for y in range(NOISE_SIZE):
        v = y / NOISE_SIZE
        for x in range(NOISE_SIZE):
            u = x / NOISE_SIZE
            vals = []
            for period, seed in channels:
                vals.append(int(max(0.0, min(1.0, vnoise(u * period, v * period, seed, period))) * 255.0 + 0.5))
            data.append((vals[0], vals[1], vals[2], vals[3]))
    img.putdata(data)
    return img


# ---------- 静态整景叠加图 ----------

def _overlay_cloud_layers(kind: str) -> list[tuple[int, float, float, float, float, int]]:
    # (variant, cx, cy, scale, alpha, seed)
    if kind == "clear":
        return [(4, 0.78, 0.20, 0.55, 110, 3), (6, 0.18, 0.30, 0.42, 70, 7)]
    if kind == "partly":
        return [(0, 0.28, 0.22, 0.72, 210, 1), (2, 0.76, 0.30, 0.62, 180, 2), (5, 0.52, 0.14, 0.50, 120, 4)]
    if kind == "cloudy":
        return [(0, 0.22, 0.20, 0.82, 220, 5), (1, 0.62, 0.26, 0.78, 210, 9), (4, 0.86, 0.16, 0.62, 170, 12), (5, 0.40, 0.10, 0.55, 140, 15)]
    if kind in ("overcast", "rain", "thunder"):
        base = [
            (4, 0.10, 0.16, 0.95, 220, 21), (5, 0.48, 0.12, 0.92, 215, 22),
            (4, 0.82, 0.20, 0.95, 225, 23), (1, 0.30, 0.26, 0.86, 200, 24),
            (0, 0.66, 0.30, 0.88, 205, 25), (5, 0.50, 0.05, 0.80, 180, 26),
        ]
        return base
    if kind == "snow":
        return [
            (4, 0.14, 0.18, 0.92, 205, 31), (5, 0.50, 0.13, 0.90, 200, 32),
            (4, 0.82, 0.22, 0.90, 210, 33), (1, 0.34, 0.28, 0.80, 180, 34),
            (0, 0.68, 0.30, 0.82, 185, 35),
        ]
    if kind == "fog":
        return [(4, 0.20, 0.22, 0.92, 120, 41), (5, 0.70, 0.28, 0.90, 120, 42), (5, 0.46, 0.12, 0.82, 90, 43)]
    if kind == "haze":
        return [(4, 0.22, 0.22, 0.90, 100, 51), (5, 0.72, 0.28, 0.88, 100, 52)]
    if kind == "dust":
        return [(4, 0.20, 0.22, 0.94, 110, 61), (4, 0.68, 0.26, 0.94, 120, 62), (5, 0.44, 0.10, 0.86, 90, 63)]
    return []


def _sample_variant_sprite(variant: int, size: int = 128) -> Image.Image:
    pixels = []
    for y in range(size):
        v = (y + 0.5) / size
        for x in range(size):
            u = (x + 0.5) / size
            pixels.append(cloud_pixel(u, v, variant))
    img = Image.new("RGBA", (size, size))
    img.putdata(pixels)
    return img


def build_overlay(kind: str) -> Image.Image:
    w, h = OVERLAY_WIDTH // 2, OVERLAY_HEIGHT // 2
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    sprites = {v: _sample_variant_sprite(v) for v in {layer[0] for layer in _overlay_cloud_layers(kind)}}

    def cloud_tint(kind: str) -> tuple[int, int, int]:
        if kind == "dust":
            return (214, 168, 116)
        if kind == "haze":
            return (196, 178, 150)
        if kind in ("rain", "thunder"):
            return (176, 186, 202)
        if kind == "fog":
            return (206, 214, 224)
        return (236, 242, 250)

    cr, cg, cb = cloud_tint(kind)
    for variant, cx, cy, scale, alpha, seed in _overlay_cloud_layers(kind):
        sprite = sprites[variant]
        sw = max(8, int(w * scale))
        sh = max(8, int(sw * 0.62))
        scaled = sprite.resize((sw, sh), Image.Resampling.BICUBIC)
        # 亮度通道 → 云色（暗部略压暗），alpha 按层透明度缩放。
        px = scaled.load()
        for y in range(sh):
            for x in range(sw):
                r, g, b, a = px[x, y]
                if a == 0:
                    continue
                lum = (r / 255.0)
                px[x, y] = (
                    int(cr * (0.62 + 0.38 * lum)),
                    int(cg * (0.62 + 0.38 * lum)),
                    int(cb * (0.62 + 0.38 * lum)),
                    int(a * alpha / 255.0),
                )
        # 允许云团越出画布边缘：用临时画布承接负坐标，再裁回目标尺寸。
        pad_x = sw
        pad_y = sh
        temp = Image.new("RGBA", (w + pad_x * 2, h + pad_y * 2), (0, 0, 0, 0))
        ox = int(cx * w + pad_x - sw / 2)
        oy = int(cy * h + pad_y - sh / 2)
        temp.alpha_composite(scaled, (max(0, ox), max(0, oy)))
        img = Image.alpha_composite(img, temp.crop((pad_x, pad_y, pad_x + w, pad_y + h)))

    # 氛围色层：雾/霾/尘为全屏渐变薄膜；雨雪叠加屏幕降水粒子。
    if kind in ("fog", "haze", "dust", "rain", "thunder"):
        veil = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        vp = veil.load()
        if kind == "fog":
            color = (206, 214, 224)
            strength = 120
        elif kind == "haze":
            color = (196, 178, 150)
            strength = 95
        elif kind == "dust":
            color = (196, 140, 84)
            strength = 120
        else:
            color = (128, 140, 158)
            strength = 80
        for y in range(h):
            yy = y / h
            # 中下部更浓，顶部略薄，避免完全盖住云形。
            a = int(strength * (0.35 + 0.65 * math.exp(-((yy - 0.42) ** 2) / 0.11)))
            for x in range(w):
                vp[x, y] = (color[0], color[1], color[2], max(0, min(255, a)))
        img = Image.alpha_composite(img, veil)

    if kind in ("rain", "thunder", "snow"):
        layer = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        draw = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        lp = layer.load()
        if kind == "snow":
            for i in range(260):
                hx = _hash2(i, 1, SEED + 301)
                hy = _hash2(i, 2, SEED + 302)
                hr = _hash2(i, 3, SEED + 303)
                x = int(hx * (w - 1))
                y = int(hy * (h - 1))
                r = 1 if hr < 0.72 else 2
                a = int(110 + 120 * hr)
                for dy in range(-r, r + 1):
                    for dx in range(-r, r + 1):
                        if dx * dx + dy * dy <= r * r:
                            px = min(w - 1, max(0, x + dx))
                            py = min(h - 1, max(0, y + dy))
                            if py < int(h * 0.74):
                                lp[px, py] = (244, 248, 255, a)
        else:
            for i in range(170):
                hx = _hash2(i, 4, SEED + 311)
                hy = _hash2(i, 5, SEED + 312)
                hl = _hash2(i, 6, SEED + 313)
                x = int(hx * (w - 1))
                y = int(hy * (h - 1))
                length = int(8 + hl * 16)
                for t in range(length):
                    yy = y + t
                    xx = x - int(t * 0.16)
                    if 0 <= xx < w and 0 <= yy < h:
                        lp[xx, yy] = (190, 208, 232, int(70 + 70 * (t / max(1, length))))
        if kind == "thunder":
            # 程序化分支闪电：单主枝 + 两条分叉。
            bolt = [(0.46, 0.20), (0.49, 0.28), (0.45, 0.34), (0.51, 0.42), (0.47, 0.50), (0.52, 0.58)]
            def draw_seg(a, b, alpha):
                steps = 26
                for i in range(steps + 1):
                    t = i / steps
                    xx = int((a[0] + (b[0] - a[0]) * t) * w)
                    yy = int((a[1] + (b[1] - a[1]) * t) * h)
                    for dyy in (-1, 0, 1):
                        for dxx in (-1, 0, 1):
                            px = min(w - 1, max(0, xx + dxx))
                            py = min(h - 1, max(0, yy + dyy))
                            lp[px, py] = (238, 246, 255, max(lp[px, py][3], alpha))
            for i in range(len(bolt) - 1):
                draw_seg(bolt[i], bolt[i + 1], 235)
            draw_seg(bolt[3], (0.57, 0.47), 190)
            draw_seg(bolt[4], (0.43, 0.55), 170)
        img = Image.alpha_composite(img, layer)

    img = img.resize((OVERLAY_WIDTH, OVERLAY_HEIGHT), Image.Resampling.BICUBIC)
    return img


# ---------- 清单与主入口 ----------

def _sha256(path: pathlib.Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def generate() -> dict:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    files: list[dict] = []

    def save(name: str, img: Image.Image) -> None:
        path = OUT_DIR / name
        img.save(path, "PNG", optimize=True)
        files.append({
            "name": name,
            "width": img.width,
            "height": img.height,
            "bytes": path.stat().st_size,
            "sha256": _sha256(path),
        })

    save("cloud_atlas.png", build_cloud_atlas())
    save("noise_lut.png", build_noise_lut())
    for name in OVERLAY_NAMES:
        save(f"overlay_{name}.png", build_overlay(name))

    manifest = {
        "version": SCRIPT_VERSION,
        "seed": SEED,
        "generator": "scripts/build_weather_assets.py",
        "procedural": True,
        "thirdParty": False,
        "atlas": {
            "columns": SPRITE_COLUMNS,
            "rows": SPRITE_ROWS,
            "spriteSize": SPRITE_SIZE,
        },
        "files": files,
        "totalBytes": sum(item["bytes"] for item in files),
    }
    manifest_path = OUT_DIR / "assets_manifest.json"
    manifest_path.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return manifest


def main() -> int:
    manifest = generate()
    print(f"weatherscene assets generated: {len(manifest['files'])} files, total={manifest['totalBytes']} bytes")
    for item in manifest["files"]:
        print(f"  {item['name']:22s} {item['width']}x{item['height']} {item['bytes']} bytes")
    return 0


if __name__ == "__main__":
    sys.exit(main())
