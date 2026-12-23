#!/usr/bin/env python3
"""Remove the isolated middle-dot glyphs from the four v0.5 concept images by
vertically interpolating the background inside small rectangles. The layout and
all other glyphs are untouched. Originals are archived in legacy_v05_dot/."""
from pathlib import Path
import shutil
import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
UI = ROOT / 'docs/ui_concept'
ARCHIVE = UI / 'legacy_v05_dot'
ARCHIVE.mkdir(exist_ok=True)
FILES = ['v05_mars_day_clear.png', 'v05_mars_day_dust.png', 'v05_mars_dusk_dust.png', 'v05_moon_night.png']
# (x0, y0, x1, y1) for the two dots; same layout across all four images.
BOXES = [(271, 551, 283, 563), (271, 1718, 283, 1729)]

for name in FILES:
    src = UI / name
    if not (ARCHIVE / name).exists():
        shutil.copy2(src, ARCHIVE / name)
    im = Image.open(ARCHIVE / name).convert('RGB')
    a = np.asarray(im).astype(np.float32)
    for (x0, y0, x1, y1) in BOXES:
        # sample clean background rows well above/below the small dot glyph
        top = a[y0 - 4:y0, x0:x1].mean(axis=0)
        bot = a[y1:y1 + 4, x0:x1].mean(axis=0)
        for y in range(y0, y1):
            t = (y - y0 + 1) / (y1 - y0 + 1)
            a[y, x0:x1] = top * (1 - t) + bot * t
    out = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8))
    out.save(src)
    print('cleaned', name)
print('archive:', ARCHIVE)