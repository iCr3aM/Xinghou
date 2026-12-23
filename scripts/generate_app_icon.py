#!/usr/bin/env python3
"""本地生成星候应用图标（纯标准库，离线、零第三方素材）。

与 app/src/main/res/drawable/ic_launcher_*.xml 的矢量自适应图标保持同一视觉：
深蓝夜空渐变 + 暮光行星 + 浅绿轨道 + 双星点。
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
PLANET = (0xF1, 0xD7, 0x7D)
SHADOW = (0x2A, 0x1B, 0x1E)
ORBIT = (0xCD, 0xE3, 0xA6)
STAR_MAIN = (0xF8, 0xD6, 0x92)
STAR_SMALL = (0xB8, 0xD0, 0xF0)

ROT = math.radians(-26.0)
COS_R, SIN_R = math.cos(ROT), math.sin(ROT)


def blend(base: tuple[int, int, int], color: tuple[int, int, int], alpha: float) -> tuple[int, int, int]:
    return tuple(int(round(base[i] * (1 - alpha) + color[i] * alpha)) for i in range(3))


def pixel(x: float, y: float) -> tuple[int, int, int]:
    # 背景垂直渐变（108 坐标系）
    t = max(0.0, min(1.0, y / 108.0))
    c = blend(BG_TOP, BG_BOTTOM, t)

    dx, dy = x - 54.0, y - 54.0
    u = dx * COS_R - dy * SIN_R
    v = dx * SIN_R + dy * COS_R
    ell = math.sqrt((u / 32.0) ** 2 + (v / 12.0) ** 2)
    # 后侧轨道（整圈）与前侧轨道（下半圈，覆盖在行星之上）
    back_alpha = 0.45 if abs(ell - 1.0) * 20.0 < 0.8 else 0.0
    if back_alpha:
        c = blend(c, ORBIT, back_alpha)

    r_planet = 17.5
    d_planet = math.hypot(dx, dy)
    if d_planet <= r_planet:
        c = blend(c, PLANET, 1.0)
        d_lit = math.hypot(x - 58.0, y - 50.0)
        if d_lit > r_planet:
            c = blend(c, SHADOW, 0.62)
        else:
            edge = min(1.0, (r_planet - d_planet) / 1.2)
            c = blend(c, SHADOW, 0.62 * (1 - edge) * 0.35)

    front_alpha = 0.90 if (v >= 0 and abs(ell - 1.0) * 20.0 < 1.05) else 0.0
    if front_alpha:
        c = blend(c, ORBIT, front_alpha)

    # 四角星（78, 28）
    sx, sy = abs(x - 78.0), abs(y - 28.0)
    star = (sx / 6.0 + sy / 1.4 <= 1.0) or (sy / 6.0 + sx / 1.4 <= 1.0)
    if star:
        c = blend(c, STAR_MAIN, 1.0)
    if math.hypot(x - 30.0, y - 77.8) <= 2.2:
        c = blend(c, STAR_SMALL, 1.0)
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
