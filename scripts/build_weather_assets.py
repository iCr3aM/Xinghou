#!/usr/bin/env python3
"""气候展示引擎资产生成脚本：烘焙雪花图集、雨丝、噪声 LUT 与静态整景叠加图。

三张体积云切片由 scripts/bake_volumetric_clouds.py 自研程序化烘焙（1440x810 RGBA：
R=深度、G=受光、B/A=密度）后写入 core/weatherscene/src/main/assets/weatherscene/，本脚本消费这些切片生成：
  - snow_atlas.png     256x256 四格雪花图集（六棱枝晶/细枝星晶/紧凑星形/柔化远点）
  - rain_streak.png    32x128 雨丝精灵
  - noise_lut.png      256x256 四通道可平铺噪声 LUT
  - overlay_*.png      10 张天气整景叠加图（透明底，叠在色板渐变上构成静态回退）
  - assets_manifest.json  尺寸、字节数、SHA-256、来源/许可与体积汇总

所有派生结果由固定种子离线烘焙，可复现、可哈希校验。
"""
from __future__ import annotations

import hashlib
import json
import math
import pathlib
import sys

from PIL import Image, ImageChops, ImageDraw, ImageFilter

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

OVERLAY_NAMES = [
    "clear", "partly", "cloudy", "overcast", "fog", "haze", "dust", "rain", "snow", "thunder",
    "ash", "so2", "exo_haze", "glass_rain", "iron_rain", "rock_rain", "methane_rain",
]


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


def _tint_bank(bank: Image.Image, color: tuple[int, int, int], alpha_mul: float) -> Image.Image:
    from PIL import ImageChops

    _r, light, _b, a = bank.split()
    size = bank.size
    # 体积云切片：G 通道为受光，A 通道为覆盖密度
    rr = ImageChops.multiply(light, Image.new("L", size, color[0]))
    gg = ImageChops.multiply(light, Image.new("L", size, color[1]))
    bb = ImageChops.multiply(light, Image.new("L", size, color[2]))
    aa = a.point(lambda v: int(max(0, min(255, v * alpha_mul))))
    return Image.merge("RGBA", (rr, gg, bb, aa))


SNOW_ATLAS_SIZE = 256
SNOW_CELL = 128


def build_snow_atlas() -> Image.Image:
    """四格雪花图集（2x2，每格 128px，4x 超采样）：六棱枝晶 / 细枝星晶 / 紧凑星形 / 柔化远点。"""
    from PIL import ImageDraw

    atlas = Image.new("RGBA", (SNOW_ATLAS_SIZE, SNOW_ATLAS_SIZE), (248, 250, 255, 0))
    ss = 4
    base = SNOW_CELL * ss
    c = base / 2.0

    def render_cell(kind: int) -> Image.Image:
        mask = Image.new("L", (base, base), 0)
        draw = ImageDraw.Draw(mask)

        def seg(p1, p2, width):
            draw.line((p1[0], p1[1], p2[0], p2[1]), fill=255, width=max(1, int(width)))
            r = width / 2.0
            for q in (p1, p2):
                draw.ellipse((q[0] - r, q[1] - r, q[0] + r, q[1] + r), fill=255)

        if kind == 0:
            # 六棱枝晶：主臂 + 双侧枝 + 中心六边形
            for k in range(6):
                ang = math.radians(k * 60.0 - 90.0)
                ux, uy = math.cos(ang), math.sin(ang)
                tip = (c + ux * base * 0.43, c + uy * base * 0.43)
                seg((c, c), tip, base * 0.045)
                for t in (0.32, 0.52, 0.72):
                    bx, by = c + ux * base * 0.43 * t, c + uy * base * 0.43 * t
                    blen = base * 0.15 * (1.0 - t * 0.55)
                    for sign in (-1, 1):
                        ba = ang + sign * math.radians(58.0)
                        seg((bx, by), (bx + math.cos(ba) * blen, by + math.sin(ba) * blen), base * 0.030)
                # 臂端小分叉
                for sign in (-1, 1):
                    ba = ang + sign * math.radians(45.0)
                    seg(tip, (tip[0] + math.cos(ba) * base * 0.055, tip[1] + math.sin(ba) * base * 0.055), base * 0.026)
            hexpts = [(c + math.cos(math.radians(k * 60.0)) * base * 0.075, c + math.sin(math.radians(k * 60.0)) * base * 0.075) for k in range(6)]
            draw.polygon(hexpts, fill=255)
        elif kind == 1:
            # 细枝星晶：三轴细线 + 臂尖小分叉
            for k in range(6):
                ang = math.radians(k * 60.0 - 90.0)
                ux, uy = math.cos(ang), math.sin(ang)
                tip = (c + ux * base * 0.44, c + uy * base * 0.44)
                seg((c, c), tip, base * 0.036)
                for sign in (-1, 1):
                    ba = ang + sign * math.radians(42.0)
                    blen = base * 0.095 * (0.55 if k % 2 else 0.75)
                    seg(tip, (tip[0] + math.cos(ba) * blen, tip[1] + math.sin(ba) * blen), base * 0.027)
            draw.ellipse((c - base * 0.045, c - base * 0.045, c + base * 0.045, c + base * 0.045), fill=255)
        elif kind == 2:
            # 紧凑星形：三轴 + 短尖
            for k in range(6):
                ang = math.radians(k * 60.0 - 90.0)
                ux, uy = math.cos(ang), math.sin(ang)
                tip = (c + ux * base * 0.36, c + uy * base * 0.36)
                seg((c, c), tip, base * 0.062)
                seg(tip, (c + ux * base * 0.44, c + uy * base * 0.44), base * 0.030)
            draw.ellipse((c - base * 0.06, c - base * 0.06, c + base * 0.06, c + base * 0.06), fill=255)
        else:
            # 柔化远景圆点/近景虚化
            px = mask.load()
            for y in range(base):
                dy = (y - c) / c
                for x in range(base):
                    dx = (x - c) / c
                    r = math.hypot(dx, dy)
                    if r >= 1.0:
                        continue
                    a = math.exp(-(r / 0.52) ** 2)
                    px[x, y] = int(max(0.0, min(1.0, a)) * 235)
        return mask.resize((SNOW_CELL, SNOW_CELL), Image.Resampling.LANCZOS)

    for idx in range(4):
        cell = render_cell(idx)
        tile = Image.new("RGBA", (SNOW_CELL, SNOW_CELL), (248, 250, 255, 0))
        tile.putalpha(cell)
        col = idx % 2
        row = idx // 2
        atlas.alpha_composite(tile, (col * SNOW_CELL, row * SNOW_CELL))
    return atlas


RAIN_SPRITE_WIDTH = 32
RAIN_SPRITE_HEIGHT = 128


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


def _atlas_cell(atlas: Image.Image, idx: int) -> Image.Image:
    col = idx % 2
    row = idx // 2
    return atlas.crop((col * SNOW_CELL, row * SNOW_CELL, (col + 1) * SNOW_CELL, (row + 1) * SNOW_CELL))


def _bolt_path(
    a: tuple[float, float],
    b: tuple[float, float],
    seed: int,
    displace: float,
    depth: int,
) -> list[tuple[float, float]]:
    """中点位移分形闪电：同种子可复现，折线带自然抖动而非机械折角。"""
    if depth <= 0:
        return [a, b]
    dx = b[0] - a[0]
    dy = b[1] - a[1]
    n = (_hash2(int(a[0] * 9173 + a[1] * 104729 + depth * 31), seed, seed + 17) - 0.5) * 2.0
    mx = (a[0] + b[0]) * 0.5 - dy * displace * n
    my = (a[1] + b[1]) * 0.5 + dx * displace * n
    left = _bolt_path(a, (mx, my), seed, displace * 0.62, depth - 1)
    right = _bolt_path((mx, my), b, seed, displace * 0.62, depth - 1)
    return left[:-1] + right


def _radial_glow(
    w: int,
    h: int,
    cx: float,
    cy: float,
    rx: float,
    ry: float,
    color: tuple[int, int, int],
    peak: int,
) -> Image.Image:
    mask = Image.new("L", (w, h), 0)
    px = mask.load()
    for y in range(h):
        yy = (y / h - cy) / max(ry, 1e-4)
        yy2 = yy * yy
        if yy2 >= 1.0:
            continue
        for x in range(w):
            xx = (x / w - cx) / max(rx, 1e-4)
            d2 = xx * xx + yy2
            if d2 < 1.0:
                px[x, y] = int(peak * (1.0 - d2) ** 2)
    out = Image.new("RGBA", (w, h), (color[0], color[1], color[2], 0))
    out.putalpha(mask)
    return out


def _thunder_bolt_layers(w: int, h: int) -> tuple[Image.Image, Image.Image, Image.Image]:
    """3x 超采样绘制分形闪电：底层大范围蓝白光晕、中层柔光、细白核心，顶端隐入云底。"""
    s = 4
    sw, sh = w * s, h * s
    core = Image.new("L", (sw, sh), 0)
    draw = ImageDraw.Draw(core)

    def stroke(pts: list[tuple[float, float]], width: float, value: int) -> None:
        draw.line(
            [(int(x * w * s), int(y * h * s)) for x, y in pts],
            fill=value,
            width=max(1, int(round(width * s))),
            joint="curve",
        )

    main = _bolt_path((0.452, 0.165), (0.505, 0.475), SEED + 911, 0.20, 5)
    stroke(main, 1.9, 255)
    for idx, (frac, ex, ey, width) in enumerate([
        (0.34, 0.592, 0.355, 1.2),
        (0.50, 0.402, 0.405, 1.1),
        (0.66, 0.590, 0.452, 1.0),
        (0.80, 0.452, 0.520, 0.85),
    ]):
        anchor = main[min(len(main) - 1, int(len(main) * frac))]
        branch = _bolt_path(anchor, (ex, ey), SEED + 930 + idx, 0.18, 3)
        stroke(branch, width, 205)

    def down(mask: Image.Image, blur: float) -> Image.Image:
        if blur > 0:
            mask = mask.filter(ImageFilter.GaussianBlur(blur * s))
        return mask.resize((w, h), Image.Resampling.LANCZOS)

    def embed_top(mask: Image.Image) -> Image.Image:
        px = mask.load()
        for y in range(h):
            k = smoothstep(0.115, 0.205, y / h)
            if k >= 0.999:
                continue
            for x in range(w):
                px[x, y] = int(px[x, y] * k)
        return mask

    core_s = embed_top(down(core, 0.38))
    med_s = embed_top(down(core, 2.2))
    wide_s = embed_top(down(core, 7.5))
    wide = Image.new("RGBA", (w, h), (118, 164, 255, 0))
    wide.putalpha(wide_s.point(lambda v: int(v * 0.52)))
    med = Image.new("RGBA", (w, h), (180, 211, 255, 0))
    med.putalpha(med_s.point(lambda v: int(v * 0.66)))
    cr = Image.new("RGBA", (w, h), (247, 251, 255, 0))
    cr.putalpha(core_s.point(lambda v: int(v * 0.98)))
    return wide, med, cr


def _procedural_cloud_overlay(kind: str, w: int, h: int) -> Image.Image:
    """非地球天体专属云系静态图：火山灰 / 硫烟羽 / 系外薄霾，无地球云图矩形边界。"""
    gw, gh = w // 4, h // 4
    mask = Image.new("L", (gw, gh), 0)
    color = Image.new("RGB", (gw, gh), (0, 0, 0))
    mp, cp = mask.load(), color.load()
    for gy in range(gh):
        vy = gy / max(1, gh - 1)
        for gx in range(gw):
            ux = gx / max(1, gw - 1)
            if kind == "ash":
                n1 = fbm(ux * 2.2 + 1.3, vy * 3.8 + 0.4, SEED + 701, 4)
                n2 = fbm(ux * 4.8 - 0.7, vy * 7.6 + n1 * 1.4, SEED + 702, 3)
                d = smoothstep(0.42, 0.82, n1 * 0.66 + n2 * 0.34) * (1.0 - smoothstep(0.46, 0.76, vy))
                lit = max(0.0, min(1.0, 0.20 + 0.55 * smoothstep(0.10, 0.70, vy) + 0.25 * (n1 - 0.5)))
                r = int(20 + 190 * lit)
                g = int(14 + 86 * lit)
                b = int(12 + 34 * lit)
                cp[gx, gy] = (r, g, b)
                mp[gx, gy] = int(235 * d)
            elif kind == "so2":
                n1 = fbm(ux * 1.9 + 0.5, vy * 3.2 + 0.9, SEED + 711, 4)
                n2 = fbm(ux * 4.4 + 1.1, vy * 6.5 + n1 * 1.2, SEED + 712, 3)
                d = smoothstep(0.46, 0.84, n1 * 0.6 + n2 * 0.4)
                d *= smoothstep(0.08, 0.24, vy) * (1.0 - smoothstep(0.36, 0.58, vy))
                v = 150 + int(70 * n2)
                cp[gx, gy] = (min(255, v + 30), min(255, v + 8), min(255, v - 24))
                mp[gx, gy] = int(170 * d)
            else:
                n1 = fbm(ux * 1.5 + 2.1, vy * 3.6 + 0.2, SEED + 721, 4)
                n2 = fbm(ux * 3.6 - 0.4, vy * 6.0 + n1 * 1.1, SEED + 722, 3)
                d = smoothstep(0.48, 0.86, n1 * 0.68 + n2 * 0.32)
                d *= (1.0 - smoothstep(0.28, 0.58, vy))
                lit = smoothstep(0.15, 0.75, n2)
                cp[gx, gy] = (int(120 + 80 * lit), int(140 + 75 * lit), int(170 + 70 * lit))
                mp[gx, gy] = int(125 * d)
    mask = mask.resize((w, h), Image.Resampling.BICUBIC).filter(ImageFilter.GaussianBlur(5.0))
    color = color.resize((w, h), Image.Resampling.BICUBIC).filter(ImageFilter.GaussianBlur(3.0))
    out = color.convert("RGBA")
    out.putalpha(mask)
    return out


def _exotic_precip_overlay(kind: str, w: int, h: int) -> Image.Image:
    """特殊材质降水静态图：玻璃碎片 / 金属液滴 / 熔岩滴 / 甲烷雨滴。"""
    s = 2
    core = Image.new("RGBA", (w * s, h * s), (0, 0, 0, 0))
    draw = ImageDraw.Draw(core)
    n = {"glass_rain": 86, "iron_rain": 70, "rock_rain": 76, "methane_rain": 52}[kind]
    for i in range(n):
        hx = _hash2(i, 21, SEED + 811)
        hy = _hash2(i, 22, SEED + 812)
        hr = _hash2(i, 23, SEED + 813)
        hl = _hash2(i, 24, SEED + 814)
        x = hx * w * s
        y = hy * h * 0.84 * s
        if kind == "glass_rain":
            ln = (10 + 24 * hl) * s
            ang = math.radians(-16 + 10 * hr)
            x2, y2 = x + math.cos(ang) * ln, y + math.sin(ang) * ln
            col = (198 + int(40 * hl), 232, 255, 80 + int(90 * hr))
            draw.line([(x, y), (x2, y2)], fill=col, width=max(1, int((0.8 + 0.7 * hr) * s)))
            rr = (1.0 + 1.4 * hl) * s
            draw.ellipse([(x2 - rr, y2 - rr), (x2 + rr, y2 + rr)], fill=(245, 252, 255, 200))
        elif kind == "iron_rain":
            ln = (12 + 24 * hl) * s
            ang = math.radians(78 + 16 * hr)
            x2, y2 = x + math.cos(ang) * ln, y + math.sin(ang) * ln
            col = (230 + int(20 * hl), 208 + int(26 * hr), 168 + int(30 * hl), 70 + int(90 * hr))
            draw.line([(x, y), (x2, y2)], fill=col, width=max(1, int((0.9 + 0.9 * hr) * s)))
            rr = (1.3 + 1.6 * hl) * s
            draw.ellipse([(x - rr, y - rr), (x + rr, y + rr)], fill=(255, 242, 214, 215))
        elif kind == "rock_rain":
            ln = (16 + 36 * hl) * s
            for k in range(6):
                t0 = k / 6.0
                t1 = (k + 1) / 6.0
                px0, py0 = x - math.sin(0.22) * ln * t0, y - math.cos(0.22) * ln * t0
                px1, py1 = x - math.sin(0.22) * ln * t1, y - math.cos(0.22) * ln * t1
                aa = int((145 - 105 * t0) * (0.7 + 0.3 * hr))
                ww = max(1, int((1.7 - 1.2 * t0) * s))
                draw.line([(px0, py0), (px1, py1)], fill=(255, 140 + int(60 * t0), 52, aa), width=ww)
            rr = (2.0 + 1.9 * hl) * s
            draw.ellipse([(x - rr, y - rr), (x + rr * 0.8, y + rr * 1.2)], fill=(255, 232, 176, 235))
            draw.ellipse([(x - rr * 0.45, y - rr * 0.45), (x + rr * 0.15, y + rr * 0.15)], fill=(255, 250, 232, 245))
        else:
            rx = (4.0 + 3.0 * hr) * s
            ry = rx * (1.3 + 0.5 * hl)
            draw.ellipse([(x - rx, y - ry), (x + rx, y + ry)], fill=(216, 178, 106, 110 + int(70 * hl)))
            gr = rx * 0.32
            draw.ellipse([(x - rx * 0.45 - gr, y - ry * 0.45 - gr), (x - rx * 0.45 + gr, y - ry * 0.45 + gr)], fill=(255, 240, 196, 230))
    core = core.filter(ImageFilter.GaussianBlur(0.7 * s)).resize((w, h), Image.Resampling.LANCZOS)
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    glow = core.filter(ImageFilter.GaussianBlur(5.0))
    out = Image.alpha_composite(out, glow)
    out = Image.alpha_composite(out, core)
    if kind == "rock_rain":
        out = Image.alpha_composite(Image.new("RGBA", (w, h), (0, 0, 0, 0)), _radial_glow(w, h, 0.5, 0.62, 0.42, 0.22, (255, 118, 38), 46))
        out = Image.alpha_composite(out, core)
    return out


def build_overlay(kind: str, banks: dict[str, Image.Image], snow_atlas: Image.Image, rain_sprite: Image.Image) -> Image.Image:
    """静态整景叠加图：三张真实云型主图按天气染色分层 + 四类雪/细雨精灵，与主路径同源。"""
    w, h = OVERLAY_WIDTH, OVERLAY_HEIGHT
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    white = (238, 244, 252)
    specs: dict[str, list[tuple[str, float, float, float, tuple[int, int, int], float, bool]]] = {
        "clear": [("thin", 0.86, -0.02, 0.34, (244, 248, 255), 0.20, False)],
        "partly": [
            ("thin", 1.04, -0.03, 0.62, white, 0.15, False),
            ("cumulonimbus", 0.74, 0.03, 0.50, white, 0.68, True),
        ],
        "cloudy": [
            ("thin", 1.08, -0.03, 0.56, (230, 238, 248), 0.15, False),
            ("cumulonimbus", 0.96, 0.00, 0.72, (208, 220, 236), 0.62, True),
        ],
        "overcast": [
            ("overcast", 1.26, -0.04, 0.95, (196, 208, 224), 0.50, False),
            ("overcast", 1.00, 0.12, 0.58, (160, 174, 196), 0.25, True),
        ],
        "rain": [
            ("overcast", 1.26, -0.04, 0.95, (180, 194, 214), 0.50, False),
            ("cumulonimbus", 0.96, 0.06, 0.60, (140, 156, 180), 0.22, True),
        ],
        "thunder": [
            ("cumulonimbus", 1.32, -0.05, 0.96, (150, 164, 186), 0.50, False),
            ("overcast", 1.16, 0.08, 0.80, (116, 132, 156), 0.22, True),
        ],
        "snow": [
            ("overcast", 1.20, -0.03, 0.90, (210, 220, 236), 0.50, False),
            ("thin", 1.00, 0.10, 0.38, (180, 194, 214), 0.20, True),
        ],
        "fog": [
            ("overcast", 1.12, 0.02, 0.46, (216, 224, 234), 0.50, False),
            ("thin", 1.02, 0.16, 0.28, (190, 200, 214), 0.20, True),
        ],
        "haze": [
            ("overcast", 1.08, 0.03, 0.36, (206, 194, 168), 0.50, False),
            ("thin", 1.00, 0.16, 0.26, (178, 164, 136), 0.20, True),
        ],
        "dust": [
            ("overcast", 1.10, 0.02, 0.44, (214, 170, 112), 0.50, False),
            ("thin", 0.98, 0.15, 0.26, (182, 132, 80), 0.20, True),
        ],
    }
    for bank_name, scale_w, y_frac, alpha_mul, color, phase, mirror in specs.get(kind, []):
        bank = banks[bank_name]
        bw = max(8, int(w * scale_w))
        bh = max(8, int(bw * bank.height / bank.width))
        b = bank.resize((bw, bh), Image.Resampling.LANCZOS)
        if mirror:
            b = b.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
        b = _tint_bank(b, color, alpha_mul)
        # 轻微柔焦：与主路径的 mip 模糊体积云观感一致，弱化剪影硬边
        b = b.filter(ImageFilter.GaussianBlur(1.6))
        # 四周与底部软窗口：从全透明起步，避免边缘未赋值残留不透明像素形成矩形硬切线
        edge = Image.new("L", (bw, bh), 0)
        ep = edge.load()
        for ey in range(bh):
            vy = ey / max(1, bh - 1)
            ky = smoothstep(0.0, 0.14, vy) * smoothstep(1.0, 0.70, vy)
            if ky <= 0.001:
                continue
            for ex in range(bw):
                ux = ex / max(1, bw - 1)
                kx = smoothstep(0.0, 0.14, ux) * smoothstep(1.0, 0.86, ux)
                if kx > 0.001:
                    ep[ex, ey] = int(255 * kx * ky)
        b.putalpha(ImageChops.multiply(b.getchannel("A"), edge))
        padw = w + bw * 2
        padh = h + bh * 2
        tmp = Image.new("RGBA", (padw, padh), (0, 0, 0, 0))
        # 只在图像宽于屏幕时做有限水平偏移，保证左右边缘不出现在画面内形成硬切线
        margin = 24
        room = max(0.0, bw - w - margin * 2)
        shift = (phase - 0.5) * room
        ox = int(padw / 2 - bw / 2 + shift)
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
            crystals = [_atlas_cell(snow_atlas, i) for i in range(3)]
            soft = _atlas_cell(snow_atlas, 3)
            for i in range(120):
                hx = _hash2(i, 1, SEED + 301)
                hy = _hash2(i, 2, SEED + 302)
                hr = _hash2(i, 3, SEED + 303)
                is_soft = hr < 0.58
                sp = (soft if is_soft else crystals[i % 3]).resize(
                    (max(3, int(6 + 8 * hr)), max(3, int(6 + 8 * hr))), Image.Resampling.LANCZOS
                )
                am = (0.28 + 0.42 * hr) if is_soft else (0.42 + 0.42 * hr)
                sp.putalpha(sp.getchannel("A").point(lambda v: int(max(0, min(255, v * am)))))
                px = max(0, min(w - sp.width, int(hx * w)))
                py = max(0, min(int(h * 0.74) - sp.height, int(hy * (h - sp.height))))
                layer.alpha_composite(sp, (px, py))
        else:
            count = 140 if kind == "thunder" else 118
            for i in range(count):
                hx = _hash2(i, 4, SEED + 311)
                hy = _hash2(i, 5, SEED + 312)
                hl = _hash2(i, 6, SEED + 313)
                hr = _hash2(i, 7, SEED + 314)
                dh = int(14 + 20 * hl)
                dw = max(1, int(1 + 1.2 * hr))
                sp = rain_sprite.resize((dw, dh), Image.Resampling.LANCZOS)
                am = 0.26 + 0.32 * hr
                sp.putalpha(sp.getchannel("A").point(lambda v: int(max(0, min(255, v * am)))))
                px = max(0, min(w - dw, int(hx * w)))
                py = max(0, min(int(h * 0.82) - dh, int(hy * (h - dh))))
                layer.alpha_composite(sp, (px, py))
        if kind == "thunder":
            # 云底被闪电照亮的柔和散射 + 主闪电分形辉光 + 远处云间片状微闪（先于雨丝绘制）
            img = Image.alpha_composite(img, _radial_glow(w, h, 0.455, 0.185, 0.34, 0.19, (176, 202, 238), 58))
            img = Image.alpha_composite(img, _radial_glow(w, h, 0.76, 0.16, 0.20, 0.11, (164, 190, 230), 38))
            wide, med, core_layer = _thunder_bolt_layers(w, h)
            img = Image.alpha_composite(img, wide)
            img = Image.alpha_composite(img, med)
            img = Image.alpha_composite(img, core_layer)
        img = Image.alpha_composite(img, layer)
    if kind in ("ash", "so2", "exo_haze"):
        img = Image.alpha_composite(img, _procedural_cloud_overlay(kind, w, h))
    if kind in ("glass_rain", "iron_rain", "rock_rain", "methane_rain"):
        img = _exotic_precip_overlay(kind, w, h)
    return img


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

    bank_names = ["overcast", "cumulonimbus", "thin"]
    banks: dict[str, Image.Image] = {}
    for bn in bank_names:
        path = OUT_DIR / f"cloud_{bn}.png"
        if not path.is_file():
            raise SystemExit(f"missing cloud bank {path.name}; run scripts/bake_volumetric_clouds.py first")
        img = Image.open(path).convert("RGBA")
        banks[bn] = img
        files.append({
            "name": path.name,
            "width": img.width,
            "height": img.height,
            "bytes": path.stat().st_size,
            "sha256": _sha256(path),
        })

    snow_atlas = build_snow_atlas()
    rain_sprite = build_rain_sprite()
    save("snow_atlas.png", snow_atlas)
    save("rain_streak.png", rain_sprite)
    save("noise_lut.png", build_noise_lut())
    for name in OVERLAY_NAMES:
        save(f"overlay_{name}.png", build_overlay(name, banks, snow_atlas, rain_sprite))

    manifest = {
        "version": SCRIPT_VERSION,
        "seed": SEED,
        "generator": "scripts/build_weather_assets.py",
        "procedural": True,
        "thirdParty": False,
        "cloudBanks": [
            {
                "name": f"cloud_{bn}.png",
                "width": banks[bn].width,
                "height": banks[bn].height,
                "model": "volumetric_rgba_sheet",
                "channels": "R=depth,G=light,B=density,A=coverage",
            }
            for bn in bank_names
        ],
        "sprites": {
            "snowAtlas": [SNOW_ATLAS_SIZE, SNOW_ATLAS_SIZE],
            "rain": [RAIN_SPRITE_WIDTH, RAIN_SPRITE_HEIGHT],
        },
        "sources": [],
        "licenses": [
            "licenses/skycons_PUBLIC_DOMAIN.txt",
            "licenses/meteocons_MIT.txt",
        ],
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
