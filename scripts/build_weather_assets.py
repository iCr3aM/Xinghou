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
OVERLAY_WIDTH = 540
OVERLAY_HEIGHT = 960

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
    # (variant, cx, cy, scale, alpha, seed) —— 极简真实：低对比少量柔和云层，不再堆叠大团白泡。
    if kind == "clear":
        return [(5, 0.80, 0.17, 0.36, 52, 3)]
    if kind == "partly":
        return [(0, 0.26, 0.18, 0.44, 108, 1), (5, 0.74, 0.27, 0.40, 92, 2), (6, 0.52, 0.09, 0.34, 62, 4)]
    if kind == "cloudy":
        return [(0, 0.22, 0.16, 0.54, 124, 5), (1, 0.62, 0.24, 0.50, 116, 9), (5, 0.86, 0.13, 0.40, 86, 12)]
    if kind in ("overcast", "rain", "thunder"):
        return [
            (5, 0.08, 0.13, 0.62, 138, 21), (4, 0.44, 0.09, 0.58, 134, 22),
            (5, 0.78, 0.17, 0.60, 138, 23), (1, 0.28, 0.23, 0.52, 108, 24),
            (0, 0.64, 0.27, 0.54, 112, 25),
        ]
    if kind == "snow":
        return [
            (5, 0.12, 0.15, 0.60, 130, 31), (4, 0.48, 0.10, 0.56, 124, 32),
            (5, 0.80, 0.19, 0.58, 130, 33), (1, 0.32, 0.25, 0.50, 104, 34),
        ]
    if kind == "fog":
        return [(5, 0.20, 0.20, 0.60, 62, 41), (4, 0.70, 0.26, 0.56, 58, 42)]
    if kind == "haze":
        return [(5, 0.24, 0.22, 0.58, 56, 51), (4, 0.72, 0.28, 0.55, 52, 52)]
    if kind == "dust":
        return [(5, 0.18, 0.20, 0.60, 74, 61), (4, 0.66, 0.26, 0.58, 78, 62)]
    return []


def _sample_variant_sprite(variant: int, size: int = 160) -> Image.Image:
    pixels = []
    for y in range(size):
        v = (y + 0.5) / size
        for x in range(size):
            u = (x + 0.5) / size
            pixels.append(cloud_pixel(u, v, variant))
    img = Image.new("RGBA", (size, size))
    img.putdata(pixels)
    return img


def build_overlay(kind: str, bank: Image.Image, snow_sprite: Image.Image, rain_sprite: Image.Image) -> Image.Image:
    """静态整景叠加图：同一张自研云层主图按天气染色分层 + 细雨/小雪贴图，不再堆叠独立云团。"""
    w, h = OVERLAY_WIDTH, OVERLAY_HEIGHT
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    white = (238, 244, 252)
    specs: dict[str, list[tuple[float, float, float, tuple[int, int, int], float, bool]]] = {
        "clear": [(0.62, 0.02, 0.38, (244, 248, 255), 0.18, False)],
        "partly": [
            (0.82, 0.02, 0.72, white, 0.16, False),
            (0.60, 0.10, 0.52, (224, 232, 244), 0.72, True),
        ],
        "cloudy": [
            (1.02, -0.01, 0.86, (230, 238, 248), 0.14, False),
            (0.78, 0.10, 0.66, (198, 210, 226), 0.62, True),
        ],
        "overcast": [
            (1.28, -0.04, 0.92, (190, 202, 220), 0.10, False),
            (1.05, 0.10, 0.76, (156, 170, 192), 0.58, True),
            (0.86, 0.22, 0.54, (132, 146, 168), 0.34, False),
        ],
        "rain": [
            (1.26, -0.03, 0.92, (178, 192, 212), 0.10, False),
            (1.04, 0.10, 0.78, (142, 158, 182), 0.58, True),
            (0.86, 0.22, 0.56, (114, 130, 154), 0.34, False),
        ],
        "thunder": [
            (1.30, -0.04, 0.94, (160, 174, 194), 0.10, False),
            (1.08, 0.10, 0.82, (124, 140, 164), 0.58, True),
            (0.88, 0.22, 0.60, (96, 112, 136), 0.34, False),
        ],
        "snow": [
            (1.18, -0.02, 0.88, (212, 222, 236), 0.12, False),
            (0.95, 0.11, 0.70, (180, 194, 214), 0.60, True),
            (0.78, 0.22, 0.48, (154, 168, 188), 0.36, False),
        ],
        "fog": [(1.10, 0.02, 0.42, (216, 224, 234), 0.15, False), (0.90, 0.16, 0.32, (190, 200, 214), 0.65, True)],
        "haze": [(1.02, 0.03, 0.34, (206, 194, 168), 0.18, False), (0.82, 0.16, 0.26, (178, 164, 136), 0.66, True)],
        "dust": [(1.06, 0.02, 0.42, (214, 170, 112), 0.16, False), (0.86, 0.15, 0.34, (182, 132, 80), 0.64, True)],
    }
    for scale_w, y_frac, alpha_mul, color, phase, mirror in specs.get(kind, []):
        bw = max(8, int(w * scale_w))
        bh = max(8, int(bw * bank.height / bank.width))
        b = bank.resize((bw, bh), Image.Resampling.LANCZOS)
        if mirror:
            b = b.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
        b = _tint_bank(b, color, alpha_mul)
        padw = w + bw * 2
        padh = h + bh * 2
        tmp = Image.new("RGBA", (padw, padh), (0, 0, 0, 0))
        ox = int(padw / 2 - bw / 2 + phase * w)
        oy = int(padh / 2 - bh / 2 + y_frac * h)
        tmp.alpha_composite(b, (ox, oy))
        img = Image.alpha_composite(img, tmp.crop((padw // 2, padh // 2, padw // 2 + w, padh // 2 + h)))

    if kind in ("fog", "haze", "dust", "rain", "thunder"):
        veil = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        vp = veil.load()
        if kind == "fog":
            color, strength = (206, 214, 224), 64
        elif kind == "haze":
            color, strength = (196, 178, 150), 50
        elif kind == "dust":
            color, strength = (196, 140, 84), 72
        elif kind == "thunder":
            color, strength = (110, 122, 140), 56
        else:
            color, strength = (128, 140, 158), 40
        for y in range(h):
            yy = y / h
            a = int(strength * (0.30 + 0.70 * math.exp(-((yy - 0.44) ** 2) / 0.12)))
            for x in range(w):
                vp[x, y] = (color[0], color[1], color[2], max(0, min(255, a)))
        img = Image.alpha_composite(img, veil)

    if kind in ("snow", "rain", "thunder"):
        layer = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        if kind == "snow":
            for i in range(150):
                hx = _hash2(i, 1, SEED + 301)
                hy = _hash2(i, 2, SEED + 302)
                hr = _hash2(i, 3, SEED + 303)
                sz = int(5 + 11 * hr)
                sp = snow_sprite.resize((sz, sz), Image.Resampling.LANCZOS)
                am = 0.30 + 0.55 * hr
                sp = sp.copy()
                sp.putalpha(sp.getchannel("A").point(lambda v: int(max(0, min(255, v * am)))))
                px = max(0, min(w - sz, int(hx * w)))
                py = max(0, min(int(h * 0.74) - sz, int(hy * (h - sz))))
                layer.alpha_composite(sp, (px, py))
        else:
            count = 110 if kind == "thunder" else 85
            for i in range(count):
                hx = _hash2(i, 4, SEED + 311)
                hy = _hash2(i, 5, SEED + 312)
                hl = _hash2(i, 6, SEED + 313)
                hr = _hash2(i, 7, SEED + 314)
                dh = int(24 + 34 * hl)
                dw = int(3 + 3 * hr)
                sp = rain_sprite.resize((dw, dh), Image.Resampling.LANCZOS)
                am = 0.32 + 0.42 * hr
                sp = sp.copy()
                sp.putalpha(sp.getchannel("A").point(lambda v: int(max(0, min(255, v * am)))))
                px = max(0, min(w - dw, int(hx * w)))
                py = max(0, min(int(h * 0.82) - dh, int(hy * (h - dh))))
                layer.alpha_composite(sp, (px, py))
        if kind == "thunder":
            def draw_seg(a, b, alpha):
                steps = 26
                for i in range(steps + 1):
                    t = i / steps
                    xx = int((a[0] + (b[0] - a[0]) * t) * w)
                    yy = int((a[1] + (b[1] - a[1]) * t) * h)
                    for dyy in (-2, -1, 0, 1, 2):
                        for dxx in (-1, 0, 1):
                            px = min(w - 1, max(0, xx + dxx))
                            py = min(h - 1, max(0, yy + dyy))
                            layer.putpixel((px, py), (238, 246, 255, max(layer.getpixel((px, py))[3], alpha)))
            bolt = [(0.46, 0.20), (0.49, 0.28), (0.45, 0.34), (0.51, 0.42), (0.47, 0.50), (0.52, 0.58)]
            for i in range(len(bolt) - 1):
                draw_seg(bolt[i], bolt[i + 1], 225)
            draw_seg(bolt[3], (0.57, 0.47), 180)
            draw_seg(bolt[4], (0.43, 0.55), 160)
        img = Image.alpha_composite(img, layer)
    return img


# ---------- 极简真实云层主图（参考业界成熟做法：单张手绘感整云 + 染色平铺） ----------

CLOUD_BANK_WIDTH = 1080
CLOUD_BANK_HEIGHT = 631
SNOW_SPRITE_SIZE = 64
RAIN_SPRITE_WIDTH = 32
RAIN_SPRITE_HEIGHT = 128


def _bnoise_layer(w, h, seed, octaves=3, base=6.0, contrast=1.7, div=4):
    import random as _rand  # noqa: F401
    sw = max(8, w // div)
    sh = max(8, h // div)
    img = Image.new("L", (sw, sh))
    px = img.load()
    for y in range(sh):
        v = (y + 0.5) / sh
        for x in range(sw):
            u = (x + 0.5) / sw
            total = 0.0
            amp = 0.5
            norm = 0.0
            fx = u * base
            fy = v * base
            for o in range(octaves):
                total += vnoise(fx, fy, seed + o * 131) * amp
                norm += amp
                fx = fx * 2.03 + 11.3
                fy = fy * 2.03 + 5.7
                amp *= 0.5
            val = total / norm
            val = max(0.0, min(1.0, (val - 0.5) * contrast + 0.5))
            px[x, y] = int(val * 255)
    return img.resize((w, h), Image.Resampling.BICUBIC)


def _radial_puff_py(size=128, power=1.75):
    img = Image.new("L", (size, size), 0)
    px = img.load()
    c = (size - 1) / 2.0
    for y in range(size):
        for x in range(size):
            dx = (x - c) / c
            dy = (y - c) / c
            d = min(1.0, math.sqrt(dx * dx + dy * dy))
            s = 1.0 - d
            v = (s * s * (3.0 - 2.0 * s)) ** power
            px[x, y] = int(max(0.0, min(1.0, v)) * 255)
    return img


def build_cloud_bank():
    """离线烘焙一张 1080x631 自研积云主图：RGB=受光灰度，A=覆盖；着色器染色并分层平铺。"""
    import random
    from PIL import ImageChops, ImageDraw, ImageFilter

    W, H = CLOUD_BANK_WIDTH, CLOUD_BANK_HEIGHT
    rnd = random.Random(SEED + 2311)
    humps = [(125, 112, 68), (255, 118, 122), (392, 120, 148), (540, 132, 208),
             (690, 126, 172), (838, 128, 162), (978, 112, 96)]

    def ss(e0, e1, x):
        if e0 == e1:
            return 0.0 if x < e0 else 1.0
        t = max(0.0, min(1.0, (x - e0) / (e1 - e0)))
        return t * t * (3.0 - 2.0 * t)

    def top_y(x):
        base = 342.0
        best = base
        for cx, r, h in humps:
            q = 1.0 - ((x - cx) / r) ** 2
            if q > 0:
                best = min(best, base - h * (q ** 0.50))
        taper = ss(28.0, 150.0, x) * (1.0 - ss(W - 150.0, W - 28.0, x))
        return base - (base - best) * taper

    def bottom_y(x):
        nx = (x - 540.0) / 540.0
        taper = ss(28.0, 140.0, x) * (1.0 - ss(W - 140.0, W - 28.0, x))
        y = 455.0 + 9.0 * math.sin(x / 76.0) + 5.0 * math.sin(x / 29.0 + 1.3) - 34.0 * (nx ** 4)
        return 342.0 + (y - 342.0) * (0.25 + 0.75 * taper)

    core = Image.new("L", (W, H), 0)
    dcore = ImageDraw.Draw(core)
    pts_top = [(x, top_y(x)) for x in range(W)]
    pts_bot = [(x, bottom_y(x)) for x in range(W - 1, -1, -1)]
    dcore.polygon(pts_top + pts_bot, fill=196)
    core = core.filter(ImageFilter.GaussianBlur(8.0))

    acc = core
    base_sprite = _radial_puff_py(128, 1.75)
    sprites: dict[tuple[int, int, float], Image.Image] = {}

    def get_sp(rx, ry, strength):
        key = (int(rx), int(ry), round(strength, 2))
        if key in sprites:
            return sprites[key]
        sp = base_sprite.resize((max(2, int(rx * 2)), max(2, int(ry * 2))), Image.Resampling.BICUBIC)
        if strength != 1.0:
            sp = sp.point(lambda v: int(v * strength))
        sprites[key] = sp
        return sp

    def puff(cx, cy, rx, ry, strength):
        nonlocal acc
        sp = get_sp(rx, ry, strength)
        layer = Image.new("L", (W, H), 0)
        layer.paste(sp, (int(cx - rx), int(cy - ry)))
        acc = ImageChops.add(acc, layer)

    for x in range(90, 1000, 34):
        cy = (top_y(x) + bottom_y(x)) * 0.5 + rnd.uniform(-18, 18)
        r = 38 + 24 * rnd.random()
        puff(x + rnd.uniform(-12, 12), cy, r * 1.25, r * 0.88, 0.28)

    for hcx, hr, hh in humps:
        tower_span = hr * 0.92
        steps = max(3, int(tower_span / 24))
        for k in range(steps):
            t = (k + 0.5) / steps
            x = hcx - tower_span + 2.0 * tower_span * t + rnd.uniform(-5, 5)
            ty = top_y(x)
            peak = (ty - (342.0 - hh)) / max(hh, 1.0)
            r_main = (15 + 22 * rnd.random()) * (0.62 + 0.55 * max(0.0, peak))
            cy = ty + r_main * 0.52 + rnd.uniform(-4, 8)
            puff(x, cy, r_main * 1.26, r_main * 0.95, 0.46)
            for _ in range(4):
                ox = rnd.uniform(-1.25, 1.25) * r_main
                oy = -rnd.uniform(0.20, 0.85) * r_main
                r2 = rnd.uniform(0.42, 0.72) * r_main
                puff(x + ox, cy + oy, r2 * 1.25, r2, 0.42)
            for _ in range(2):
                ox = rnd.uniform(-1.55, 1.55) * r_main
                oy = -rnd.uniform(0.65, 1.15) * r_main
                r3 = rnd.uniform(0.20, 0.38) * r_main
                puff(x + ox, cy + oy, r3 * 1.30, r3, 0.36)
        for _ in range(2):
            x = hcx + rnd.uniform(-hr * 1.15, hr * 1.15)
            if 60 < x < 1020:
                r = rnd.uniform(10, 20)
                puff(x, top_y(x) + r * 0.4 + 16, r * 1.4, r * 0.9, 0.38)

    for x in range(84, 1000, 30):
        cy = bottom_y(x) + rnd.uniform(-14, 14)
        r = 20 + 18 * rnd.random()
        puff(x + rnd.uniform(-12, 12), cy, r * 1.35, r * 0.66, 0.30)
    for k in range(14):
        side = -1 if k % 2 == 0 else 1
        cx = 540 + side * rnd.uniform(430, 512)
        cy = (top_y(cx) + bottom_y(cx)) * 0.5 + rnd.uniform(-18, 22)
        r = rnd.uniform(12, 30)
        puff(cx, cy, r * 1.5, r * 0.85, 0.38)

    shape = acc.filter(ImageFilter.GaussianBlur(2.4))
    ms = shape.load()
    ns = _bnoise_layer(W, H, SEED + 901, octaves=3, base=4.6, contrast=1.7, div=4)
    nm = _bnoise_layer(W, H, SEED + 977, octaves=3, base=10.0, contrast=1.9, div=2)
    nf = _bnoise_layer(W, H, SEED + 1031, octaves=3, base=24.0, contrast=2.2, div=1)
    nv = _bnoise_layer(W, H, SEED + 1097, octaves=3, base=13.0, contrast=2.3, div=1)
    nss, nms, nfs, nvs = ns.load(), nm.load(), nf.load(), nv.load()
    out = Image.new("RGBA", (W, H), (255, 255, 255, 0))
    op = out.load()
    for y in range(H):
        bf = 1.0 - ss(486.0, 566.0, y)
        if bf <= 0.001:
            continue
        for x in range(W):
            m = ms[x, y] / 255.0
            if m <= 0.004:
                continue
            edge = ss(6.0, 64.0, x) * (1.0 - ss(W - 64.0, W - 6.0, x))
            if edge <= 0.002:
                continue
            n_s = nss[x, y] / 255.0
            n_m = nms[x, y] / 255.0
            n_f = nfs[x, y] / 255.0
            n_v = nvs[x, y] / 255.0
            edge_weight = 1.0 - ss(0.66, 0.94, m)
            d = m + ((n_s - 0.5) * 0.48 + (n_m - 0.5) * 0.38 + (n_f - 0.5) * 0.24) * edge_weight
            alpha = ss(0.32, 0.62, d) * bf * edge
            if alpha <= 0.004:
                continue
            volume = 0.86 + 0.14 * n_m + 0.08 * (n_f - 0.5)
            alpha = min(1.0, alpha * volume)
            ny = max(0.0, min(1.0, (y - 120.0) / 350.0))
            lum = (
                0.98 - 0.24 * ny + 0.08 * (1.0 - x / W)
                + 0.27 * (n_v - 0.5) + 0.24 * (n_f - 0.5) + 0.12 * (n_m - 0.5)
                - 0.08 * edge_weight
            )
            lum = max(0.50, min(1.0, lum))
            g = min(255, int(lum * 258.0))
            op[x, y] = (g, g, g, int(alpha * 255.0 + 0.5))
    return out.filter(ImageFilter.GaussianBlur(0.3))


def build_snow_sprite() -> Image.Image:
    size = SNOW_SPRITE_SIZE
    img = Image.new("RGBA", (size, size), (255, 255, 255, 0))
    px = img.load()
    c = (size - 1) / 2.0
    for y in range(size):
        for x in range(size):
            dx = (x - c) / c
            dy = (y - c) / c
            ang = math.atan2(dy, dx)
            r = math.hypot(dx, dy)
            # 轻微不规则柔边雪团：比硬圆更像真实近景雪片
            r *= 0.90 + 0.10 * math.sin(ang * 3.0 + 0.7) + 0.05 * math.sin(ang * 5.0 + 2.1)
            if r >= 1.0:
                continue
            core = math.exp(-(r / 0.46) ** 2)
            halo = max(0.0, 1.0 - r) ** 2 * 0.35
            a = max(0.0, min(1.0, core * 0.86 + halo)) * 0.88
            if a < 0.01:
                continue
            lum = int(232 + 23 * min(1.0, core))
            px[x, y] = (lum, lum, 255, int(a * 255.0 + 0.5))
    return img


def build_rain_sprite() -> Image.Image:
    w, h = RAIN_SPRITE_WIDTH, RAIN_SPRITE_HEIGHT
    img = Image.new("RGBA", (w, h), (255, 255, 255, 0))
    px = img.load()
    cx = (w - 1) / 2.0
    for y in range(h):
        t = y / (h - 1)
        env_y = (t ** 1.35) * (1.0 - smoothstep(0.93, 1.0, t))
        for x in range(w):
            u = (x - cx) / cx
            half = 0.26 + 0.30 * t
            g = math.exp(-(u / max(half, 0.01)) ** 2)
            a = env_y * g * 0.62
            if a < 0.01:
                continue
            px[x, y] = (224, 236, 250, int(max(0.0, min(1.0, a)) * 255.0 + 0.5))
    return img


def _tint_bank(bank: Image.Image, color: tuple[int, int, int], alpha_mul: float) -> Image.Image:
    from PIL import ImageChops

    r, _g, _b, a = bank.split()
    size = bank.size
    rr = ImageChops.multiply(r, Image.new("L", size, color[0]))
    gg = ImageChops.multiply(r, Image.new("L", size, color[1]))
    bb = ImageChops.multiply(r, Image.new("L", size, color[2]))
    aa = a.point(lambda v: int(max(0, min(255, v * alpha_mul))))
    return Image.merge("RGBA", (rr, gg, bb, aa))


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

    bank = build_cloud_bank()
    snow_sprite = build_snow_sprite()
    rain_sprite = build_rain_sprite()
    save("cloud_bank.png", bank)
    save("snow_puff.png", snow_sprite)
    save("rain_streak.png", rain_sprite)
    save("noise_lut.png", build_noise_lut())
    for name in OVERLAY_NAMES:
        save(f"overlay_{name}.png", build_overlay(name, bank, snow_sprite, rain_sprite))

    manifest = {
        "version": SCRIPT_VERSION,
        "seed": SEED,
        "generator": "scripts/build_weather_assets.py",
        "procedural": True,
        "thirdParty": False,
        "cloudBank": {
            "width": CLOUD_BANK_WIDTH,
            "height": CLOUD_BANK_HEIGHT,
            "aspect": round(CLOUD_BANK_WIDTH / CLOUD_BANK_HEIGHT, 4),
        },
        "sprites": {
            "snow": [SNOW_SPRITE_SIZE, SNOW_SPRITE_SIZE],
            "rain": [RAIN_SPRITE_WIDTH, RAIN_SPRITE_HEIGHT],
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
