#!/usr/bin/env python3
"""本地生成星候应用图标（纯标准库，离线、零第三方素材）。

保留上一版构图与比例（深蓝夜空 + 暮光行星 + 双层轨道 + 四角星 + 小星点），
仅做质感精致化：柔和径向明暗、晨昏阴影、少量低对比陨石坑、边缘高光与轨道柔光。
输出多密度 PNG 启动图标与 512px 预览图。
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
PLANET_LIGHT = (0xFF, 0xF1, 0xBD)
PLANET = (0xF1, 0xD7, 0x7D)
PLANET_DARK = (0xD8, 0xB0, 0x5E)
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
LIGHT_X, LIGHT_Y = 58.0, 50.0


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
    t = clamp01(y / 108.0)
    c = blend(BG_TOP, BG_BOTTOM, t)

    dx, dy = x - PLANET_CX, y - PLANET_CY
    u = dx * COS_R - dy * SIN_R
    v = dx * SIN_R + dy * COS_R
    ell = math.sqrt((u / 32.0) ** 2 + (v / 12.0) ** 2)
    ring = abs(ell - 1.0) * 20.0

    # 后侧轨道：柔光 + 主线
    back_band = smoothstep(0.95, 0.25, ring)
    if back_band > 0.0:
        c = blend(c, ORBIT, 0.14 * smoothstep(1.9, 0.6, ring) + 0.50 * back_band)

    d_planet = math.hypot(dx, dy)
    if d_planet <= PLANET_R:
        edge_fade = smoothstep(PLANET_R, PLANET_R - 0.9, d_planet)
        d_light = math.hypot(x - LIGHT_X, y - LIGHT_Y)
        f = clamp01(d_light / (PLANET_R * 2.1))
        base = blend(PLANET_LIGHT, PLANET, clamp01(f * 1.7))
        base = blend(base, PLANET_DARK, clamp01((f - 0.55) * 1.8) * 0.55)
        # 低对比陨石坑（48dp 下不糊成脏点）
        for cx, cy, cr in [
            (56.2, 45.2, 1.8),
            (62.6, 51.4, 1.3),
            (54.0, 60.2, 1.2),
        ]:
            dc = math.hypot(x - cx, y - cy)
            if dc <= cr:
                base = blend(base, CRATER_DARK, 0.10 * (1.0 - dc / cr * 0.45))
                dh = math.hypot(x - (cx + cr * 0.34), y - (cy + cr * 0.34))
                if dh <= cr * 0.42:
                    base = blend(base, RIM, 0.12 * (1.0 - dh / (cr * 0.42)))
        # 晨昏阴影：与原图同侧（左下方夜面）
        night = smoothstep(PLANET_R - 1.5, PLANET_R + 1.1, d_light)
        base = blend(base, SHADOW, 0.55 * night)
        # 迎光边缘高光（柔化收敛，不糊出圆角安全区）
        limb = smoothstep(PLANET_R - 2.4, PLANET_R - 0.7, d_planet)
        lit_side = 1.0 - night
        base = blend(base, RIM, 0.32 * limb * lit_side)
        c = blend(c, base, edge_fade)

    # 前侧轨道：柔光 + 主线（覆盖在行星之上）
    if v >= 0.0:
        front_band = smoothstep(0.98, 0.30, ring)
        if front_band > 0.0:
            c = blend(c, ORBIT, 0.20 * smoothstep(2.1, 0.7, ring) + 0.95 * front_band)

    # 主四角星：原位置原形状 + 极淡光晕
    sx, sy = abs(x - 78.0), abs(y - 28.0)
    star = (sx / 6.0 + sy / 1.4 <= 1.0) or (sy / 6.0 + sx / 1.4 <= 1.0)
    halo = clamp01(1.0 - math.hypot(sx, sy) / 8.4)
    c = blend(c, STAR_MAIN, 0.10 * halo * halo)
    if star:
        c = blend(c, STAR_MAIN, 1.0)

    # 低存在感小星点（远离圆角边缘）
    if math.hypot(x - 30.0, y - 75.8) <= 1.9:
        c = blend(c, STAR_SMALL, 0.85)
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
