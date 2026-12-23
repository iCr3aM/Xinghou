#!/usr/bin/env python3
"""Generate deterministic procedural relief maps with real topographic anchors.

IMPORTANT: These are visual/LUT placeholders, NOT measured DEMs. Anchor elevations
come from published mission summaries (MOLA, LOLA/Diviner, MESSENGER, Magellan);
the fractal detail is synthetic. Do not use them for science without replacing
with real NASA PDS DEMs.
"""
from __future__ import annotations
import json, math
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / 'data/processed/terrain_lut'
OUT.mkdir(parents=True, exist_ok=True)
PREVIEW = ROOT / 'docs/ui_concept/v06_procedural_terrain_preview.png'

H, W = 256, 512
LAT = np.linspace(90, -90, H)[:, None]
LON = np.linspace(-180, 180, W)[None, :]


def smoothstep(edge0, edge1, x):
    t = np.clip((x - edge0) / (edge1 - edge0), 0, 1)
    return t * t * (3 - 2 * t)


def bilinear_grid(grid, h, w):
    gh, gw = grid.shape
    yi = np.linspace(0, gh - 1, h)
    xi = np.linspace(0, gw - 1, w)
    y0 = np.floor(yi).astype(int); y1 = np.minimum(y0 + 1, gh - 1); fy = (yi - y0)[:, None]
    x0 = np.floor(xi).astype(int); x1 = np.minimum(x0 + 1, gw - 1); fx = (xi - x0)[None, :]
    a = grid[y0][:, x0]; b = grid[y0][:, x1]; c = grid[y1][:, x0]; d = grid[y1][:, x1]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def fbm(seed, beta=0.55):
    rng = np.random.default_rng(seed)
    out = np.zeros((H, W))
    amp = 1.0
    for k in range(5):
        cells_y = max(2, int(3 * (2 ** k)))
        cells_x = cells_y * 2
        grid = rng.normal(0, 1, (cells_y + 1, cells_x + 1))
        out += amp * bilinear_grid(grid, H, W)
        amp *= beta
    out -= out.mean()
    return out / (np.std(out) + 1e-9)


def gauss(lat0, lon0, slat, slon):
    dlat = LAT - lat0
    dlon = ((LON - lon0 + 180.0) % 360.0 - 180.0) * np.cos(np.radians(LAT))
    return np.exp(-0.5 * ((dlat / slat) ** 2 + (dlon / slon) ** 2))


def mars():
    z = np.zeros((H, W))
    z += -3.3 * smoothstep(15, 55, LAT)          # northern lowlands
    z += 1.2 * smoothstep(0, -35, LAT)            # southern highlands
    z += 6.0 * gauss(0, 250, 34, 46)              # Tharsis bulge
    z += 15.0 * gauss(18.65, 226.2, 4.0, 5.5)     # Olympus Mons
    z += 8.0 * gauss(25.0, 147.0, 4.5, 5.5)       # Elysium Mons
    z += -9.4 * gauss(-42.4, 70.5, 11.5, 14.0)    # Hellas
    z += -4.8 * gauss(-49.7, 316.0, 6.5, 8.0)     # Argyre
    z += -4.0 * gauss(47.0, 118.0, 12, 13)        # Utopia
    z += -4.2 * gauss(-10.0, 292.0, 2.2, 16.0)    # Valles Marineris
    z += -1.8 * gauss(-11.0, 318.0, 2.0, 10.0)
    z += 0.38 * fbm(42)
    z = np.clip(z, -9.0, 22.0)
    anchors = {'Hellas': -8.2, 'Olympus_Mons': 21.3, 'Valles_Marineris': -4.0, 'northern_lowlands': -3.0, 'southern_highlands': 1.5}
    return z, anchors, (-10, 22), 'mars'


def moon():
    far = 0.5 + 0.5 * np.cos(np.radians(LON - 180.0))
    z = np.zeros((H, W)) + 0.4 + 2.3 * far                # farside highlands
    z += -2.2 * smoothstep(0.55, 0.85, 0.5 + 0.5 * np.cos(np.radians(LON)))  # nearside low
    z += -10.2 * gauss(-53, 191, 13, 22)                  # South Pole-Aitken
    for lat0, lon0, slat, slon, amp in [
        (33, -15, 8, 10, -3.6),   # Imbrium
        (28, 17, 6, 7, -3.3),     # Serenitatis
        (8, 31, 6, 8, -2.8),      # Tranquillitatis
        (17, 59, 5, 6, -3.1),     # Crisium
        (18, -57, 10, 12, -3.0),  # Procellarum
        (-8, 52, 5, 6, -2.6),     # Fecunditatis
        (-15, 35, 4, 5, -2.0),    # Nectaris
    ]:
        z += amp * gauss(lat0, lon0, slat, slon)
    z += 0.42 * fbm(17)
    z = np.clip(z, -9.0, 6.0)
    anchors = {'South_Pole_Aitken': -9.0, 'Mare_Imbrium': -3.5, 'highlands': 2.0, 'Tranquillitatis': -2.5}
    return z, anchors, (-9, 6), 'moon'


def mercury():
    z = np.zeros((H, W)) + 0.3
    z += -4.2 * gauss(31.65, 161.98, 11.5, 14.0)  # Caloris
    z += -2.4 * gauss(27.66, 57.37, 4.0, 5.0)     # Rachmaninoff
    z += -2.0 * gauss(-33.0, 88.0, 5.5, 7.0)      # Rembrandt
    z += 0.55 * fbm(71)
    z = np.clip(z, -4.5, 3.5)
    anchors = {'Caloris_Planitia': -3.0, 'Rachmaninoff': -2.0, 'Rembrandt': -2.0}
    return z, anchors, (-4.5, 3.5), 'mercury'


def venus():
    z = np.zeros((H, W)) - 1.0 + 0.5 * gauss(-10, 100, 25, 60)
    z += 4.2 * gauss(68, 350, 12, 22)             # Ishtar Terra
    z += 7.0 * gauss(65.5, 3.3, 2.8, 4.0)         # Maxwell Montes
    z += 3.6 * gauss(-5, 100, 12, 28)             # Aphrodite Terra
    z += -2.2 * gauss(63, 199, 7, 10)             # Atalanta Planitia
    z += 4.3 * gauss(68, 339, 5, 8)               # Lakshmi Planum
    z += 0.35 * fbm(33)
    z = np.clip(z, -3.0, 11.2)
    anchors = {'Maxwell_Montes': 11.0, 'Ishtar_Terra': 4.0, 'Atalanta_Planitia': -2.0, 'Lakshmi_Planum': 3.0}
    return z, anchors, (-3, 11), 'venus'


COLORS = {
    'mars': ((26, 18, 28), (88, 42, 32), (190, 104, 54), (244, 205, 140)),
    'moon': ((12, 16, 26), (54, 60, 72), (140, 148, 156), (238, 240, 240)),
    'mercury': ((20, 18, 18), (78, 70, 64), (150, 138, 122), (236, 226, 206)),
    'venus': ((34, 20, 8), (116, 58, 26), (212, 142, 66), (255, 234, 176)),
}
TITLES = {'mars': '火星 程序化高程示意', 'moon': '月球 程序化高程示意', 'mercury': '水星 程序化高程示意', 'venus': '金星 程序化高程示意'}
NOTE = {'mars': '真实锚点: Hellas -8.2 km / Olympus +21.3 km', 'moon': '真实锚点: SPA -9 km / 月海 -2 至 -4 km',
        'mercury': '真实锚点: Caloris / Rachmaninoff', 'venus': '真实锚点: Maxwell +11 km / Atalanta -2 km'}


def colorize(z, vmin, vmax, body):
    x = np.clip((z - vmin) / (vmax - vmin), 0, 1)
    stops = COLORS[body]
    pos = [0.0, 0.35, 0.7, 1.0]
    out = np.zeros((H, W, 3))
    for i in range(3):
        out[..., i] = np.interp(x, pos, [c[i] for c in stops])
    # simple hillshade
    dzdy, dzdx = np.gradient(z)
    shade = np.clip(1.0 + 0.55 * (-dzdx * 0.75 - dzdy * 0.55), 0.55, 1.35)
    return np.clip(out * shade[..., None], 0, 255).astype(np.uint8)


def font(size):
    for p in [r'C:\Windows\Fonts\msyh.ttc', r'C:\Windows\Fonts\simhei.ttf', r'C:\Windows\Fonts\arial.ttf']:
        if Path(p).exists():
            try:
                return ImageFont.truetype(p, size)
            except Exception:
                pass
    return ImageFont.load_default()


def main():
    bodies = [mars(), moon(), mercury(), venus()]
    meta = {'schema_version': '1.0', 'generated_at': '2026-12-21', 'disclaimer': '程序化地貌示意，非实测 DEM；仅用于视觉/分区占位，不可用于科学计算。', 'grid': [W, H], 'projection': 'equirectangular lat 90..-90 lon -180..180', 'bodies': {}}
    preview = Image.new('RGB', (W * 2 + 30, H * 2 + 90), (18, 22, 30))
    draw_bg = ImageDraw.Draw(preview)
    draw_bg.text((14, 10), '程序化地貌示意 非实测 DEM', fill=(255, 255, 255), font=font(24))
    draw_bg.text((14, 42), '仅作视觉/分区占位；生产环境请替换为 NASA PDS 低分辨率真实高度图', fill=(190, 200, 215), font=font(14))

    for idx, (z, anchors, (vmin, vmax), body) in enumerate(bodies):
        arr8 = np.clip((z - vmin) / (vmax - vmin) * 255, 0, 255).astype(np.uint8)
        Image.fromarray(arr8, mode='L').save(OUT / f'{body}_procedural_height_8bit.png')
        arr16 = np.clip((z - vmin) / (vmax - vmin) * 65535, 0, 65535).astype(np.uint16)
        Image.fromarray(arr16).save(OUT / f'{body}_procedural_height_16bit.png')
        meta['bodies'][body] = {'file_8bit': f'{body}_procedural_height_8bit.png', 'file_16bit': f'{body}_procedural_height_16bit.png', 'height_min_km': round(float(z.min()), 2), 'height_max_km': round(float(z.max()), 2), 'color_scale_km': [vmin, vmax], 'real_anchor_km': anchors, 'synthetic_noise_std_km': {'mars': 0.38, 'moon': 0.42, 'mercury': 0.55, 'venus': 0.35}[body]}
        rgb = colorize(z, vmin, vmax, body)
        panel = Image.fromarray(rgb)
        px = 10 + (idx % 2) * (W + 10); py = 70 + (idx // 2) * (H + 6)
        preview.paste(panel, (px, py))
        d = ImageDraw.Draw(preview)
        d.text((px + 12, py + 10), TITLES[body], fill=(255, 255, 255), font=font(20))
        d.text((px + 12, py + H - 24), NOTE[body], fill=(255, 255, 255), font=font(12))
    (OUT / 'terrain_anchors.json').write_text(json.dumps(meta, ensure_ascii=False, indent=2), encoding='utf-8')
    preview.save(PREVIEW)
    print('Wrote terrain LUTs to', OUT)
    print('Preview:', PREVIEW, preview.size)


if __name__ == '__main__':
    main()