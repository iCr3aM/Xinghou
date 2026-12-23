#!/usr/bin/env python3
"""Render the three v0.6 UI concept sheets over generated sky backgrounds.

The UI is drawn with Pillow so that every Chinese glyph is crisp and the
hard constraint 'no middle-dot UI copy' is verifiably satisfied.
"""
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
BG = ROOT / 'data/raw/concept_bg'
OUT = ROOT / 'docs/ui_concept'
W, H = 1080, 2400

FONT_REG = r'C:\Windows\Fonts\msyh.ttc'
FONT_BOLD = r'C:\Windows\Fonts\msyhbd.ttc'
FONT_NUM = r'C:\Windows\Fonts\segoeuil.ttf'


def font(path, size):
    return ImageFont.truetype(path, size)


def fit_bg(name, brightness=1.0):
    im = Image.open(BG / name).convert('RGB')
    scale = max(W / im.width, H / im.height)
    nw, nh = int(im.width * scale + 0.5), int(im.height * scale + 0.5)
    im = im.resize((nw, nh), Image.LANCZOS)
    left = (nw - W) // 2
    top = (nh - H) // 2
    im = im.crop((left, top, left + W, top + H))
    if brightness != 1.0:
        a = np.asarray(im).astype(np.float32) * brightness
        im = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8))
    # bottom fade to ensure card readability while preserving the generated gradient
    grad = np.zeros((H, W, 4), dtype=np.uint8)
    for y in range(H):
        if y > int(H * 0.36):
            t = min(1.0, (y - H * 0.36) / (H * 0.18))
            grad[y, :, 3] = int(55 * t)
    ov = Image.fromarray(grad, 'RGBA')
    base = Image.new('RGBA', (W, H), (0, 0, 0, 0))
    base.alpha_composite(im.convert('RGBA'))
    base.alpha_composite(ov)
    return base


def rounded(draw, box, radius, fill=None, outline=None, width=2):
    draw.rounded_rectangle(box, radius=radius, fill=fill, outline=outline, width=width)


def card_layer(base, box, alpha=34, outline=(255, 255, 255, 46), radius=46):
    lay = Image.new('RGBA', base.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(lay)
    rounded(d, box, radius, fill=(255, 255, 255, alpha), outline=outline, width=2)
    base.alpha_composite(lay)
    return ImageDraw.Draw(base)


def pill(base, x, y, w, h, text, f_size=27, fill=(255, 255, 255, 32), outline=(255, 255, 255, 46)):
    lay = Image.new('RGBA', base.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(lay)
    rounded(d, (x, y, x + w, y + h), h // 2, fill=fill, outline=outline, width=2)
    base.alpha_composite(lay)
    d2 = ImageDraw.Draw(base)
    d2.text((x + w // 2, y + h // 2 - 1), text, font=font(FONT_REG, f_size), fill=(255, 255, 255, 232), anchor='mm')


def text(base, xy, s, size, alpha=255, bold=False, num=False, anchor='la'):
    d = ImageDraw.Draw(base)
    fpath = FONT_NUM if num else (FONT_BOLD if bold else FONT_REG)
    d.text(xy, s, font=font(fpath, size), fill=(255, 255, 255, alpha), anchor=anchor)


def hero_header(base, place, badge, big, status, capsule, big_size=188, big_num=False):
    text(base, (64, 120), place, 50, 245, bold=True)
    # small down chevron
    d = ImageDraw.Draw(base)
    px = 64 + int(d.textlength(place, font=font(FONT_BOLD, 50))) + 22
    d.line([(px, 140), (px + 15, 156), (px + 30, 140)], fill=(255, 255, 255, 220), width=4, joint='curve')
    bw = int(d.textlength(badge, font=font(FONT_REG, 27))) + 44
    pill(base, W - 64 - bw, 108, bw, 56, badge, 27)
    text(base, (58, 232), big, big_size, 250, num=big_num)
    d = ImageDraw.Draw(base)
    dy = 232 + int(big_size * 1.02) + 16
    text(base, (64, dy), status, 40, 225)
    cw = int(d.textlength(capsule, font=font(FONT_REG, 30))) + 58
    pill(base, 60, dy + 108, cw, 64, capsule, 30)


def temp_bar(base, x, y, w, lo, hi, frac_lo, frac_hi):
    lay = Image.new('RGBA', base.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(lay)
    rounded(d, (x, y, x + w, y + 10), 5, fill=(255, 255, 255, 42))
    x1 = x + int(w * frac_lo); x2 = x + int(w * frac_hi)
    for xx in range(x1, x2):
        t = (xx - x1) / max(1, x2 - x1 - 1)
        col = (int(255 - 24 * t), int(226 - 46 * t), int(188 - 72 * t), 235)
        d.line([(xx, y), (xx, y + 10)], fill=col, width=1)
    for xx in (x1, x2):
        d.ellipse((xx - 7, y - 2, xx + 7, y + 12), fill=(255, 255, 255, 245))
    base.alpha_composite(lay)


def footer(base, s):
    text(base, (W // 2, H - 48), s, 24, 150, anchor='mm')


# ----------------------------- SUN -----------------------------
def render_sun():
    base = fit_bg('sun_bg.png', 0.96)
    hero_header(base, '活动区 4593', '参考层 E3', '4240 K', '黑子本影 光球 5772 K', '空间天气 R0 G0 S0', big_size=170)
    y = 700
    d = card_layer(base, (56, y, W - 56, y + 500))
    text(base, (104, y + 40), '太阳参考层', 34, 235, bold=True)
    rows = [('光球', '5772 K', 'IAU 标称有效温度'), ('色球', '约 10^4 K', '低层大气 粗略量级'), ('日冕', '1–2 MK', '活动区可达 3–5 MK')]
    for i, (a, b, c) in enumerate(rows):
        ry = y + 118 + i * 112
        text(base, (104, ry), a, 32, 225)
        text(base, (344, ry), b, 36, 250, bold=True)
        text(base, (650, ry + 4), c, 26, 165)
        if i < 2:
            ImageDraw.Draw(base).line([(104, ry + 78), (W - 104, ry + 78)], fill=(255, 255, 255, 28), width=2)
    text(base, (104, y + 430), '没有固体表面 温度按参考层与活动区给出', 25, 160)

    y = 1230
    card_layer(base, (56, y, W - 56, y + 470))
    text(base, (104, y + 40), '太阳风 24 小时', 34, 235, bold=True)
    text(base, (W - 104, y + 46), 'SWPC 样例 非预报', 25, 165, anchor='ra')
    pts = [(104, 300), (240, 265), (380, 280), (520, 225), (660, 250), (800, 205), (976, 232)]
    d = ImageDraw.Draw(base)
    d.line([(x, y + py) for x, py in pts], fill=(255, 240, 220, 235), width=5, joint='curve')
    for x, py in pts:
        d.ellipse((x - 8, y + py - 8, x + 8, y + py + 8), fill=(255, 255, 255, 245))
    for i, lab in enumerate(['现在', '12h', '24h']):
        text(base, (104 + i * 420, y + 390), lab, 26, 165)
    text(base, (104, y + 432), '仅示意 非实时太阳风数据', 24, 150)

    y = 1730
    card_layer(base, (56, y, W - 56, y + 400))
    text(base, (104, y + 40), '空间天气与作业建议', 34, 235, bold=True)
    for i, (t1, t2) in enumerate([('卫星', '关注 X 射线耀斑 必要时进入安全模式'), ('宇航员', '减少非必要出舱 检查辐射剂量'), ('极区航空', '关注 HF 通信中断与导航误差')]):
        ry = y + 120 + i * 84
        text(base, (104, ry), t1, 29, 245, bold=True)
        text(base, (248, ry), t2, 27, 195)
    footer(base, '参考层示意 非固体表面 不是地面生活建议')
    out = OUT / 'v06_sun_reference.png'
    base.convert('RGB').save(out)
    print('wrote', out)


# ----------------------------- EARTH -----------------------------
def render_earth():
    base = fit_bg('earth_bg.png', 0.98)
    hero_header(base, '广州 天河', 'Open-Meteo', '11°', '晴 最高 13° 最低 4°', '空气良 AQI 89', big_size=196, big_num=True)
    y = 684
    card_layer(base, (56, y, W - 56, y + 520))
    rows = [('今天', '晴', '4°', '13°', 0.18, 0.50), ('明天', '多云', '7°', '17°', 0.28, 0.66), ('周三', '多云', '14°', '21°', 0.48, 0.86)]
    for i, (day, cond, lo, hi, f1, f2) in enumerate(rows):
        ry = y + 40 + i * 112
        text(base, (104, ry + 4), day, 34, 240)
        text(base, (244, ry + 4), cond, 34, 225)
        text(base, (570, ry + 4), lo, 34, 225, num=True)
        temp_bar(base, 668, ry + 24, 200, lo, hi, f1, f2)
        text(base, (922, ry + 4), hi, 34, 235, num=True)
        if i < 2:
            ImageDraw.Draw(base).line([(104, ry + 84), (W - 104, ry + 84)], fill=(255, 255, 255, 30), width=2)
    pill(base, 280, y + 408, W - 560, 74, '查看未来 15 日天气', 30)

    y = 1250
    card_layer(base, (56, y, W - 56, y + 440))
    text(base, (104, y + 40), '未来 24 小时', 34, 235, bold=True)
    text(base, (W - 104, y + 46), 'Open-Meteo', 25, 160, anchor='ra')
    pts = [(104, y + 270), (250, y + 262), (400, y + 230), (560, y + 195), (720, y + 210), (880, y + 242), (976, y + 255)]
    d = ImageDraw.Draw(base)
    d.line(pts, fill=(255, 242, 220, 235), width=5, joint='curve')
    for x, py in pts:
        d.ellipse((x - 8, py - 8, x + 8, py + 8), fill=(255, 255, 255, 245))
    for i, (t, v) in enumerate([('现在', '11°'), ('21:00', '10°'), ('00:00', '9°'), ('03:00', '8°'), ('06:00', '9°')]):
        xx = 104 + i * 218
        text(base, (xx, y + 320), t, 25, 165)
        text(base, (xx, y + 360), v, 30, 230, num=True)

    y = 1735
    # 2 x 2 small cards
    items = [('降水预报', '0%', '未来 2 小时无降水'), ('紫外线', '0 弱', '午间最大 5.4'), ('日出日落', '07:03 / 17:46', '今日 昼长 10h43m'), ('气压', '1022 hPa', '海平面气压')]
    cw = (W - 112 - 28) // 2
    for i, (t, v, s) in enumerate(items):
        cx = 56 + (i % 2) * (cw + 28)
        cy = y + (i // 2) * 190
        card_layer(base, (cx, cy, cx + cw, cy + 170), radius=40)
        text(base, (cx + 36, cy + 28), t, 27, 175)
        text(base, (cx + 36, cy + 68), v, 42, 245, bold=True)
        text(base, (cx + 36, cy + 126), s, 23, 155)

    y = 2112
    card_layer(base, (56, y, W - 56, y + 224), radius=42)
    text(base, (104, y + 24), '生活建议', 30, 235, bold=True)
    text(base, (104, y + 70), '晚间体感 9°C 薄羽绒或防风外套', 26, 205)
    text(base, (104, y + 106), 'PM2.5 偏高 敏感人群减少夜跑', 26, 205)
    text(base, (104, y + 142), '22 日降水概率 24% 外出带折叠伞', 26, 205)
    footer(base, '数据 Open-Meteo 实时样例 2026-12-21')
    out = OUT / 'v06_earth_guangzhou_oms.png'
    base.convert('RGB').save(out)
    print('wrote', out)


# ----------------------------- EXOPLANETS -----------------------------
def render_exo():
    base = fit_bg('exoplanet_bg.png', 0.98)
    hero_header(base, '系外行星情景卡', '情景参考 E3', '229–1208 K', '平衡温度 Teq 不是天气预报', '四颗代表天体', big_size=104)
    y = 640
    items = [
        ('Kepler-22b', '261 K', '−12°C', 'Teq 262 K 误差 −1 K', '半径约 2.4 地球 需大气约束'),
        ('TRAPPIST-1e', '250 K', '−23°C', 'Teq 246 K 误差 +4 K', '岩石候选 红矮星潮汐锁定'),
        ('Proxima b', '229 K', '−44°C', 'Teq 234 K 误差 −5 K', '质量约 1.1 地球 耀斑环境'),
        ('HD 189733b', '1208 K', '935°C', 'Teq 1200 K 误差 +8 K', '热木星 非类地 不可居住'),
    ]
    for i, (name, teq, c, note, sub) in enumerate(items):
        cy = y + i * 238
        card_layer(base, (56, cy, W - 56, cy + 214), radius=42)
        text(base, (104, cy + 32), name, 38, 248, bold=True)
        text(base, (W - 104, cy + 26), teq, 46, 248, bold=True, anchor='ra')
        text(base, (104, cy + 100), note, 28, 205)
        text(base, (104, cy + 148), sub, 25, 160)
        pill(base, W - 104 - 180, cy + 96, 180, 52, c, 25)

    y = 1630
    card_layer(base, (56, y, W - 56, y + 470))
    text(base, (104, y + 42), '为什么只做情景卡', 36, 238, bold=True)
    for i, s in enumerate(['只有平衡温度 Teq 缺少大气 云层 风场观测', '不作可居住判定 不生成日常穿衣或出行建议', 'Kepler-22b 半径仍有争议 需后续观测约束', '黑洞与超新星只做极端温度科普 不做天气点位']):
        ry = y + 126 + i * 76
        ImageDraw.Draw(base).ellipse((104, ry + 14, 118, ry + 28), fill=(255, 255, 255, 190))
        text(base, (140, ry), s, 27, 200)
    footer(base, '数值为 Teq 情景估算 非拟合 非预报')
    out = OUT / 'v06_exoplanet_scenarios.png'
    base.convert('RGB').save(out)
    print('wrote', out)


if __name__ == '__main__':
    render_sun()
    render_earth()
    render_exo()