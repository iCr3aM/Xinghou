#!/usr/bin/env python3
"""本地生成星候应用图标（纯标准库，离线、零第三方素材）。

与 app/src/main/res/drawable/ic_launcher_*.xml 的矢量自适应图标保持同一视觉：
深蓝夜空渐变 + 暖金暮光行星（径向明暗、晨昏阴影、陨石坑、边缘高光）+ 浅绿分层轨道环 + 精致星点。
输出多密度 PNG 启动图标与一张 512px 预览图。
"""
from __future__ import annotations

import math
import struct
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"

BG_TOP = (0x1B, 0x24, 0x44)
BG_BOTTOM = (0x0B, 0x10, 0x22)
BG_GLOW = (0x28, 0x38, 0x62)
PLANET_LIGHT = (0xFF, 0xF1, 0xBD)
PLANET = (0xF1, 0xD7, 0x7D)
PLANET_DARK = (0xC9, 0x93, 0x42)
SHADOW = (0x2A, 0x1B, 0x1E)
CRATER_DARK = (0x6B, 0x45, 0x1E)
RIM = (0xFF, 0xF6, 0xD8)
ORBIT = (0xCD, 0xE3, 0xA6)
STAR_MAIN = (0xF8, 0xD6, 0x92)
STAR_SMALL = (0xB8, 0xD0, 0xF0)

ROT = math.radians(-26.0)
COS_R, SIN_R = math.cos(ROT), math.sin(ROT)

PLANET_CX, PLANET_CY = 54.0, 54.0
PLANET_R = 17.5
LIGHT_X, LIGHT_Y = 49.0, 48.4

CRATERS = [
    (48.4, 49.8, 2.7),
    (60.2, 55.4, 2.1),
    (51.9, 62.8, 1.9),
    (61.0, 45.4, 1.5),
    (43.9, 57.2, 1.4),
]


def clamp01(v: float) -> float:
    return max(0.0, min(1.0, v))


def smoothstep(edge0: float, edge1: float, x: float) -> float:
    if edge1 == edge0:
        return 0.0 if x < edge0 else 1.0
    t = clamp01((x - edge0) / (edge1 - edge0))
    return t * t * (3.0 - 2.0 * t)


def blend(base: tuple[int, int, int], color: tuple[int, int, int], alpha: float) -> tuple[int, int, int]:
    a = clamp01(alpha)
    return tuple(int(round(base[i] * (1 - a) + color[i] * a)) for i in range(3))


def pixel(x: float, y: float) -> tuple[int, int, int]:
    # 背景垂直渐变 + 左上深蓝辉光
    t = clamp01(y / 108.0)
    c = blend(BG_TOP, BG_BOTTOM, t)
    glow = clamp01(1.0 - math.hypot(x - 42.0, y - 34.0) / 52.0)
    c = blend(c, BG_GLOW, 0.35 * glow * glow)

    dx, dy = x - PLANET_CX, y - PLANET_CY
    u = dx * COS_R - dy * SIN_R
    v = dx * SIN_R + dy * COS_R
    ell = math.sqrt((u / 32.0) ** 2 + (v / 12.0) ** 2)
    ring = abs(ell - 1.0) * 20.0

    # 后侧轨道（整圈，较淡）
    back_band = smoothstep(0.72, 0.18, ring)
    if back_band > 0.0:
        c = blend(c, ORBIT, 0.42 * back_band)

    # 暮光行星
    d_planet = math.hypot(dx, dy)
    if d_planet <= PLANET_R:
        edge_fade = smoothstep(PLANET_R, PLANET_R - 0.9, d_planet)
        d_light = math.hypot(x - LIGHT_X, y - LIGHT_Y)
        f = clamp01(d_light / (PLANET_R * 2.1))
        base = blend(PLANET_LIGHT, PLANET, clamp01(f * 2.0))
        base = blend(base, PLANET_DARK, clamp01((f - 0.5) * 2.0) * 0.8)
        # 陨石坑：暗面 + 内缘高光
        for cx, cy, cr in CRATERS:
            dc = math.hypot(x - cx, y - cy)
            if dc <= cr:
                depth = 1.0 - (dc / cr) * 0.45
                base = blend(base, CRATER_DARK, 0.36 * depth)
                dh = math.hypot(x - (cx + cr * 0.30), y - (cy + cr * 0.32))
                if dh <= cr * 0.46:
                    base = blend(base, RIM, 0.34 * (1.0 - dh / (cr * 0.46)))
        # 晨昏阴影（光来自左上，右下进入夜面）
        night = smoothstep(PLANET_R - 1.6, PLANET_R + 1.1, d_light)
        base = blend(base, SHADOW, 0.64 * night)
        # 迎光边缘高光
        limb = smoothstep(PLANET_R - 2.4, PLANET_R - 0.5, d_planet)
        base = blend(base, RIM, 0.42 * limb * (1.0 - night))
        c = blend(c, base, edge_fade)

    # 行星外柔光
    if PLANET_R < d_planet < PLANET_R + 1.4:
        halo = 1.0 - (d_planet - PLANET_R) / 1.4
        c = blend(c, PLANET, 0.12 * halo)

    # 前侧轨道（下半圈，覆盖在行星之上，带轻微明暗渐变）
    if v >= 0.0:
        front_band = smoothstep(0.98, 0.30, ring)
        if front_band > 0.0:
            shade = 0.78 + 0.14 * math.cos(clamp01((u + 32.0) / 64.0) * math.pi)
            c = blend(c, ORBIT, shade * front_band)

    # 主四角星与柔光
    sx, sy = abs(x - 77.6), abs(y - 27.8)
    star = (sx / 6.2 + sy / 1.35 <= 1.0) or (sy / 6.2 + sx / 1.35 <= 1.0)
    star_halo = clamp01(1.0 - math.hypot(sx * 0.7, sy * 0.7) / 10.0)
    c = blend(c, STAR_MAIN, 0.16 * star_halo * star_halo)
    if star:
        c = blend(c, STAR_MAIN, 1.0)

    # 小星点
    if math.hypot(x - 30.0, y - 77.8) <= 2.2:
        c = blend(c, STAR_SMALL, 1.0)
    if math.hypot(x - 23.4, y - 41.5) <= 1.25:
        c = blend(c, STAR_SMALL, 0.85)
    if math.hypot(x - 84.2, y - 79.0) <= 1.05:
        c = blend(c, STAR_SMALL, 0.75)
    return c


def render(size: int, ss: int = 3) -> bytes:
    raw = bytearray()
    for py in range(size):
        raw.append(0)
        for px in range(size):
            r = g = b = 0
            for oy in range(ss):
                for ox in range(ss):
                    x = (px + (ox + 0.5) / ss) / size * 108.0
                    y = (py + (oy + 0.5) / ss) / size * 108.0
                    cr, cg, cb = pixel(x, y)
                    r += cr; g += cg; b += cb
            n = ss * ss
            raw.extend((r // n, g // n, b // n))
    return png_bytes(size, size, bytes(raw))


def png_bytes(width: int, height: int, raw: bytes) -> bytes:
    def chunk(tag: bytes, data: bytes) -> bytes:
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    ihdr = struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)
    return (b"\x89PNG\r\n\x1a\n"
            + chunk(b"IHDR", ihdr)
            + chunk(b"IDAT", zlib.compress(raw, 9))
            + chunk(b"IEND", b""))


def main() -> None:
    densities = {
        "mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192,
    }
    for folder, size in densities.items():
        out = RES / f"mipmap-{folder}" / "ic_launcher.png"
        out.parent.mkdir(parents=True, exist_ok=True)
        out.write_bytes(render(size))
        print("wrote", out.relative_to(ROOT), size)
    preview = ROOT / "docs/icon_preview.png"
    preview.write_bytes(render(512, ss=2))
    print("wrote", preview.relative_to(ROOT), 512)


if __name__ == "__main__":
    main()
