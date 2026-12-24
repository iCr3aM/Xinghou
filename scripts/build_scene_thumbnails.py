#!/usr/bin/env python3
"""为目的地管理 / 添加页生成离线场景缩略图（纯标准库 PNG 编码，构建期脚本）。

输出：core/data/src/main/assets/offline/thumbs/body_<bodyId>.png（320x220 以内）
约束：单张 ≤40KB，总量 ≤2MB；缺图时客户端回退为场景色渐变。
"""
from __future__ import annotations

import hashlib
import json
import math
import pathlib
import struct
import zlib

ROOT = pathlib.Path(__file__).resolve().parents[1]
OUT = ROOT / "core/data/src/main/assets/offline/thumbs"
CATALOGS = [
    ROOT / "core/data/src/main/assets/offline/catalog_v10.json",
    ROOT / "core/data/src/main/assets/offline/catalog_special_v11.json",
]
W, H = 192, 128
MAX_SINGLE = 40 * 1024
MAX_TOTAL = 2 * 1024 * 1024


def hex_rgb(value: str, fallback: tuple[int, int, int]) -> tuple[int, int, int]:
    if not isinstance(value, str) or len(value) != 7 or not value.startswith("#"):
        return fallback
    try:
        return int(value[1:3], 16), int(value[3:5], 16), int(value[5:7], 16)
    except ValueError:
        return fallback


def mix(a, b, t: float):
    return tuple(int(a[i] * (1 - t) + b[i] * t) for i in range(3))


def clamp(v: float) -> int:
    # 4 级量化让渐变 PNG 大幅压缩，单张缩略图控制在数 KiB。
    return max(0, min(255, int(v))) & 0xFC


def png_bytes(width: int, height: int, pixels: list[list[tuple[int, int, int]]]) -> bytes:
    def chunk(kind: bytes, data: bytes) -> bytes:
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xFFFFFFFF)

    raw = bytearray()
    for row in pixels:
        raw.append(0)
        for r, g, b in row:
            raw.extend((clamp(r), clamp(g), clamp(b)))
    ihdr = struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)
    return (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", ihdr)
        + chunk(b"IDAT", zlib.compress(bytes(raw), 9))
        + chunk(b"IEND", b"")
    )


def render(body: dict) -> bytes:
    scene = body.get("scene") or {}
    top = hex_rgb(scene.get("topColor"), (24, 30, 52))
    mid = hex_rgb(scene.get("midColor"), (40, 54, 82))
    bottom = hex_rgb(scene.get("bottomColor"), (14, 17, 24))
    accent = hex_rgb(scene.get("accentMidColor"), (127, 227, 210))
    kind = scene.get("kind", "EARTH_NIGHT_CLOUD")
    seed = int(hashlib.sha256(body.get("bodyId", "x").encode()).hexdigest()[:8], 16)
    glow_x = 0.25 + (seed % 50) / 100.0
    glow_y = 0.22 + ((seed >> 4) % 30) / 100.0
    rows = []
    for y in range(H):
        fy = y / (H - 1)
        base = mix(top, mid, fy * 2.0) if fy < 0.5 else mix(mid, bottom, (fy - 0.5) * 2.0)
        row = []
        for x in range(W):
            fx = x / (W - 1)
            r, g, b = base
            dx = fx - glow_x
            dy = fy - glow_y
            d2 = dx * dx + dy * dy
            glow = math.exp(-d2 * 18.0) * 0.85
            r += accent[0] * glow
            g += accent[1] * glow
            b += accent[2] * glow
            # 类型化纹理：气态带 / 地形山形 / 星点 / 云层
            if kind in ("JUPITER_BANDS", "SATURN_RINGS", "URANUS_BANDS", "NEPTUNE_BANDS"):
                band = math.sin((fy * 26.0 + math.sin(fx * 5.0 + seed) * 0.8)) * 0.10
                r += (accent[0] - 130) * band
                g += (accent[1] - 130) * band
                b += (accent[2] - 130) * band
            elif kind in ("MOON_NIGHT", "MERCURY_SOLAR", "MARS_TWILIGHT", "PLUTO_ICE", "DEEP_SEA"):
                ridge = 0.62 + 0.08 * math.sin(fx * 9.0 + seed * 0.01) + 0.04 * math.sin(fx * 23.0)
                if fy > ridge:
                    shade = 0.75 + 0.35 * (fy - ridge)
                    r *= shade * 0.82
                    g *= shade * 0.80
                    b *= shade * 0.78
            else:
                haze = 0.05 * math.sin(fy * 11.0 + fx * 4.0 + seed)
                r += 140 * haze * 0.25
                g += 150 * haze * 0.25
                b += 160 * haze * 0.25
            if kind in ("BLACK_HOLE", "SUPERNOVA_REMNANT", "MAGNETAR", "GALAXY", "SUPERNOVA_PROGENITOR"):
                star = (x * 73856093 ^ y * 19349663 ^ seed) & 0xFFFF
                if star < 60:
                    r += 120
                    g += 120
                    b += 130
            row.append((r, g, b))
        rows.append(row)
    return png_bytes(W, H, rows)


def main() -> int:
    OUT.mkdir(parents=True, exist_ok=True)
    all_bodies: list[dict] = []
    for path in CATALOGS:
        data = json.loads(path.read_text(encoding="utf-8-sig"))
        all_bodies.extend(data.get("bodies", []))
    written = 0
    problems: list[str] = []
    for body in all_bodies:
        bid = body.get("bodyId")
        if not bid:
            continue
        data = render(body)
        if len(data) > MAX_SINGLE:
            problems.append(f"{bid} {len(data)}B > {MAX_SINGLE}")
        (OUT / f"body_{bid}.png").write_bytes(data)
        written += 1
    total = sum(f.stat().st_size for f in OUT.glob("*.png"))
    print(f"thumbs written: {written}, total {total / 1024:.1f} KiB, max single "
          f"{max((f.stat().st_size for f in OUT.glob('*.png')), default=0) / 1024:.1f} KiB")
    if problems:
        print("oversize:", problems[:5])
        return 1
    if total > MAX_TOTAL:
        print("total exceeds limit")
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
