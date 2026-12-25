#!/usr/bin/env python3
"""为目的地管理 / 添加页生成离线场景缩略图（构建期脚本，依赖 Pillow，不进运行时）。

输出：core/data/src/main/assets/offline/thumbs/body_<bodyId>.webp（640x204）
渲染：1280x408 2 倍超采样（纵向渐变 + 高斯辉光 + 多倍频平滑山脊 / 纬向带 / 软星点），
      LANCZOS 降采样到 640x204 后保存 WebP（quality 84, method 6）。
约束：单张 ≤40KB，总量 ≤4MB；清理旧 PNG 与失效 WebP；超预算返回非零退出码。
"""
from __future__ import annotations

import hashlib
import io
import json
import math
import pathlib
import random

from PIL import Image, ImageChops, ImageDraw, ImageFilter

ROOT = pathlib.Path(__file__).resolve().parents[1]
OUT = ROOT / "core/data/src/main/assets/offline/thumbs"
CATALOGS = [
    ROOT / "core/data/src/main/assets/offline/catalog_v10.json",
    ROOT / "core/data/src/main/assets/offline/catalog_special_v11.json",
]
W, H = 640, 204
W_HI, H_HI = 1280, 408
MAX_SINGLE = 40 * 1024
MAX_TOTAL = 4 * 1024 * 1024
QUALITY = 84
MIN_QUALITY = 65

TERRAIN_KINDS = {
    "MOON_NIGHT", "MERCURY_SOLAR", "MARS_TWILIGHT", "PLUTO_ICE", "DEEP_SEA",
    "EARTH_NIGHT_CLOUD", "EXO_ROCKY", "TITAN", "IO", "LAVA_PLANET",
}
GAS_KINDS = {
    "JUPITER_BANDS", "SATURN_RINGS", "URANUS_BANDS", "NEPTUNE_BANDS",
    "EXO_HOT_JUPITER", "EXO_SUB_NEPTUNE", "HOT_JUPITER", "VENUS_CLOUD",
    "SUN_PHOTOSPHERE",
}
SPACE_KINDS = {
    "BLACK_HOLE", "SUPERNOVA_REMNANT", "SUPERNOVA_PROGENITOR", "MAGNETAR",
    "GALAXY", "ENCELADUS",
}


def hex_rgb(value: str, fallback: tuple[int, int, int]) -> tuple[int, int, int]:
    if not isinstance(value, str) or len(value) != 7 or not value.startswith("#"):
        return fallback
    try:
        return int(value[1:3], 16), int(value[3:5], 16), int(value[5:7], 16)
    except ValueError:
        return fallback


def mix(a: tuple[int, int, int], b: tuple[int, int, int], t: float) -> tuple[int, int, int]:
    return tuple(int(round(a[i] * (1 - t) + b[i] * t)) for i in range(3))


def clamp(v: float) -> int:
    return max(0, min(255, int(round(v))))


def vertical_gradient(top: tuple[int, int, int], mid: tuple[int, int, int], bottom: tuple[int, int, int]) -> Image.Image:
    column = Image.new("RGB", (1, H_HI))
    pixels = []
    for y in range(H_HI):
        fy = y / (H_HI - 1)
        pixels.append(mix(top, mid, fy * 2.0) if fy < 0.5 else mix(mid, bottom, (fy - 0.5) * 2.0))
    column.putdata(pixels)
    return column.resize((W_HI, H_HI), Image.Resampling.BILINEAR)


def radial_glow_mask(cx: float, cy: float, rx: float, ry: float, strength: float) -> Image.Image:
    small = Image.new("L", (64, 64))
    data = []
    for y in range(64):
        for x in range(64):
            dx = (x - 31.5) / 31.5
            dy = (y - 31.5) / 31.5
            window = max(0.0, 1.0 - dx * dx) * max(0.0, 1.0 - dy * dy)
            data.append(clamp(255.0 * strength * math.exp(-(dx * dx + dy * dy) * 2.4) * window))
    small.putdata(data)
    rw = max(8, int(rx))
    rh = max(8, int(ry))
    scaled = small.resize((rw, rh), Image.Resampling.BICUBIC)
    mask = Image.new("L", (W_HI, H_HI), 0)
    mask.paste(scaled, (int(cx - rw / 2), int(cy - rh / 2)))
    return mask


def add_tinted(base: Image.Image, color: tuple[int, int, int], mask: Image.Image) -> Image.Image:
    layer = Image.new("RGB", (W_HI, H_HI), color)
    mask_rgb = Image.merge("RGB", (mask, mask, mask))
    return ImageChops.add(base, ImageChops.multiply(layer, mask_rgb))


def _hash_signed(n: int, seed: int) -> float:
    h = (n * 374761393 + seed * 668265263) & 0xFFFFFFFF
    h = ((h ^ (h >> 13)) * 1274126177) & 0xFFFFFFFF
    h ^= h >> 16
    return (h & 0xFFFFFF) / 0xFFFFFF * 2.0 - 1.0


def value_noise_1d(t: float, seed: int, freq: int) -> float:
    x = t * freq
    i = math.floor(x)
    f = x - i
    s = f * f * (3.0 - 2.0 * f)
    return _hash_signed(i, seed) * (1.0 - s) + _hash_signed(i + 1, seed) * s


def ridge_profile(seed: int) -> list[float]:
    freqs = (3, 7, 15, 31, 63)
    amps = (0.50, 0.25, 0.13, 0.08, 0.04)
    out = []
    for x in range(W_HI):
        fx = x / (W_HI - 1)
        n = sum(a * value_noise_1d(fx, seed + k * 101, f) for k, (f, a) in enumerate(zip(freqs, amps)))
        out.append(min(0.90, max(0.34, 0.62 + 0.14 * n)))
    return out


def composite_terrain(base: Image.Image, bottom: tuple[int, int, int], accent: tuple[int, int, int], seed: int) -> Image.Image:
    ridge = ridge_profile(seed)
    mask = Image.new("L", (W_HI, H_HI), 0)
    points = [(x, int(ridge[x] * H_HI)) for x in range(W_HI)]
    points.append((W_HI - 1, H_HI))
    points.append((0, H_HI))
    ImageDraw.Draw(mask).polygon(points, fill=255)
    mask = mask.filter(ImageFilter.GaussianBlur(1.2))
    mountain_top = mix(bottom, accent, 0.10)
    mountain_bottom = mix(bottom, (6, 8, 14), 0.35)
    mountain = vertical_gradient(mountain_top, mix(mountain_top, mountain_bottom, 0.6), mountain_bottom)
    rng = random.Random(seed ^ 0x5EED)
    texture = Image.new("L", (96, 32))
    texture.putdata([rng.randint(0, 255) for _ in range(96 * 32)])
    texture = texture.resize((W_HI, H_HI), Image.Resampling.BICUBIC)
    tex_rgb = Image.merge("RGB", (texture, texture, texture))
    mountain = ImageChops.add(mountain, ImageChops.multiply(tex_rgb, Image.new("RGB", (W_HI, H_HI), (10, 10, 10))))
    return Image.composite(mountain, base, mask)


def composite_bands(base: Image.Image, accent: tuple[int, int, int], seed: int) -> Image.Image:
    small_w, small_h = 64, 96
    phase = (seed % 628) / 100.0
    small = Image.new("L", (small_w, small_h))
    data = []
    for y in range(small_h):
        fy = y / (small_h - 1)
        for x in range(small_w):
            fx = x / (small_w - 1)
            warp = math.sin(fx * 5.0 + phase) * 0.8 + math.sin(fx * 11.0 + phase * 2.3) * 0.35
            band = math.sin(fy * 21.0 + warp * 1.6 + phase) * 0.5 + 0.5
            band = band ** 1.6
            data.append(clamp(band * 150.0))
    small.putdata(data)
    mask = small.resize((W_HI, H_HI), Image.Resampling.BICUBIC)
    return add_tinted(base, accent, mask)


def composite_stars(base: Image.Image, seed: int) -> Image.Image:
    rng = random.Random(seed ^ 0xA11CE)
    mask = Image.new("L", (W_HI, H_HI), 0)
    draw = ImageDraw.Draw(mask)
    for _ in range(26):
        cx = rng.uniform(10, W_HI - 10)
        cy = rng.uniform(10, H_HI * 0.8)
        r = rng.uniform(1.6, 3.4)
        draw.ellipse((cx - r, cy - r, cx + r, cy + r), fill=rng.randint(150, 245))
    mask = mask.filter(ImageFilter.GaussianBlur(1.5))
    return add_tinted(base, (228, 234, 246), mask)


def composite_haze(base: Image.Image, accent: tuple[int, int, int], seed: int) -> Image.Image:
    small = Image.new("L", (32, 64))
    phase = (seed % 628) / 100.0
    data = []
    for y in range(64):
        fy = y / 63.0
        for x in range(32):
            fx = x / 31.0
            haze = math.sin(fy * 11.0 + fx * 4.0 + phase) * 0.5 + 0.5
            data.append(clamp(haze * 34.0))
    small.putdata(data)
    mask = small.resize((W_HI, H_HI), Image.Resampling.BICUBIC)
    return add_tinted(base, mix(accent, (150, 160, 175), 0.5), mask)


def render(body: dict) -> Image.Image:
    scene = body.get("scene") or {}
    top = hex_rgb(scene.get("topColor"), (24, 30, 52))
    mid = hex_rgb(scene.get("midColor"), (40, 54, 82))
    bottom = hex_rgb(scene.get("bottomColor"), (14, 17, 24))
    accent = hex_rgb(scene.get("accentMidColor"), (127, 227, 210))
    kind = scene.get("kind", "EARTH_NIGHT_CLOUD")
    seed = int(hashlib.sha256(body.get("bodyId", "x").encode()).hexdigest()[:8], 16)
    glow_x = W_HI * (0.25 + (seed % 50) / 100.0)
    glow_y = H_HI * (0.22 + ((seed >> 4) % 30) / 100.0)

    img = vertical_gradient(top, mid, bottom)
    glow = radial_glow_mask(glow_x, glow_y, W_HI * 0.72, H_HI * 1.1, 0.85)
    img = add_tinted(img, accent, glow)

    if kind in TERRAIN_KINDS:
        img = composite_terrain(img, bottom, accent, seed)
    elif kind in GAS_KINDS:
        img = composite_bands(img, accent, seed)
    elif kind in SPACE_KINDS:
        img = composite_stars(img, seed)
    else:
        img = composite_haze(img, accent, seed)

    return img.resize((W, H), Image.Resampling.LANCZOS)


def encode_webp(img: Image.Image) -> tuple[bytes, int]:
    best = b""
    best_quality = QUALITY
    for quality in range(QUALITY, MIN_QUALITY - 1, -3):
        buffer = io.BytesIO()
        img.save(buffer, format="WEBP", quality=quality, method=6)
        data = buffer.getvalue()
        best = data
        best_quality = quality
        if len(data) <= MAX_SINGLE:
            return data, quality
    return best, best_quality


def main() -> int:
    OUT.mkdir(parents=True, exist_ok=True)
    all_bodies: list[dict] = []
    for path in CATALOGS:
        data = json.loads(path.read_text(encoding="utf-8-sig"))
        all_bodies.extend(data.get("bodies", []))
    expected = {f"body_{b['bodyId']}.webp" for b in all_bodies if b.get("bodyId")}

    for old_png in OUT.glob("body_*.png"):
        old_png.unlink()
    for old_webp in OUT.glob("body_*.webp"):
        if old_webp.name not in expected:
            old_webp.unlink()

    problems: list[str] = []
    written = 0
    for body in all_bodies:
        bid = body.get("bodyId")
        if not bid:
            continue
        img = render(body)
        data, quality = encode_webp(img)
        if len(data) > MAX_SINGLE:
            problems.append(f"{bid} {len(data)}B > {MAX_SINGLE}")
        target = OUT / f"body_{bid}.webp"
        target.write_bytes(data)
        with Image.open(target) as check:
            if check.size != (W, H):
                problems.append(f"{bid} size {check.size}")
        written += 1

    files = sorted(OUT.glob("body_*.webp"))
    total = sum(f.stat().st_size for f in files)
    max_single = max((f.stat().st_size for f in files), default=0)
    print(f"thumbs written: {written}, total {total / 1024:.1f} KiB, max single {max_single / 1024:.1f} KiB")
    if problems:
        print("problems:", problems[:5])
        return 1
    if len(files) != 128 or total > MAX_TOTAL:
        print(f"unexpected count or total: {len(files)} / {total}")
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
