# -*- coding: utf-8 -*-
"""SkyMood：非地球行星的动态天空/时段/天气主题 token 生成器（v0.5）。

输入：planet（行星键名）、sun_alt_deg（太阳高度角，单位度）、evening（是否傍晚）、
可选 dust_tau（火星 9 μm 柱尘光学厚度）。
输出：Hero 天空、内容页静态渐变、温度条强调色、卡片/悬浮按钮环境染色的
确定性 hex token，可作为 Compose 主题表与 golden screenshot 的基线。

本脚本不依赖第三方库；结果写到 data/processed/sky_theme_samples.json。
运行：python scripts/sky_theme_engine.py
"""
from __future__ import annotations

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "data" / "processed" / "sky_theme_samples.json"

# 每颗行星的三套基准相位色（day / dusk / night）：
# sky: Hero 天空 上→中→地平线；content: 内容页静态渐变 上→中→下；
# accent: 温度条 3 段；float: 底部悬浮按钮环境底色。
PLANET_THEMES = {
    "mars": {
        "name": "火星",
        "airless": False,
        "day": {
            "sky": ["#7F7A9C", "#A88C91", "#D8B096"],
            "content": ["#C39478", "#B58A70", "#A97C66"],
            "accent": ["#F0CFA8", "#EBB98C", "#D98F68"],
            "float": "#B98870",
        },
        "dusk": {
            "sky": ["#46406F", "#7A5A78", "#E9A276"],
            "content": ["#7A556C", "#A66C68", "#C7836A"],
            "accent": ["#F1C6A0", "#EFA678", "#D98A64"],
            "float": "#C98568",
        },
        "night": {
            "sky": ["#1B1B35", "#2E2A45", "#5A4355"],
            "content": ["#3A3147", "#322B42", "#282239"],
            "accent": ["#D8BCA3", "#C19A88", "#9D7880"],
            "float": "#463C58",
        },
    },
    "moon": {
        "name": "月球",
        "airless": True,
        "day": {
            "sky": ["#151A24", "#2B303A", "#4E5662"],
            "content": ["#5B6270", "#4A5361", "#3B4452"],
            "accent": ["#E8ECF2", "#C9D3DF", "#9FB0C2"],
            "float": "#4A5260",
        },
        "dusk": {
            "sky": ["#111827", "#283247", "#6A5F72"],
            "content": ["#434A60", "#363F54", "#2C3548"],
            "accent": ["#D9DFEB", "#BCC7DA", "#9AA8BF"],
            "float": "#3C465A",
        },
        "night": {
            "sky": ["#0E1730", "#1C2945", "#32425A"],
            "content": ["#263650", "#1D2A42", "#152035"],
            "accent": ["#A8C3DE", "#DCE5F0", "#E3EAF3"],
            "float": "#33445D",
        },
    },
    "mercury": {
        "name": "水星",
        "airless": True,
        "day": {
            "sky": ["#191714", "#332B24", "#6E5D4D"],
            "content": ["#5A4E42", "#4A4037", "#3B332C"],
            "accent": ["#E8D3BA", "#D0B08D", "#B38A67"],
            "float": "#4A4037",
        },
        "dusk": {
            "sky": ["#1F1A1D", "#403138", "#8C6258"],
            "content": ["#4B3B3D", "#3E3134", "#32282B"],
            "accent": ["#E3C3AD", "#C79B84", "#A87765"],
            "float": "#463639",
        },
        "night": {
            "sky": ["#0B0C12", "#171922", "#2A2A35"],
            "content": ["#282B37", "#1F222D", "#171923"],
            "accent": ["#BFC3D0", "#9FA6B8", "#7E879D"],
            "float": "#2A2D3B",
        },
    },
    "venus": {
        "name": "金星（地表恒定硫酸霾）",
        "airless": False,
        "constant_surface": True,
        "day": {
            "sky": ["#8A6F58", "#B08E6C", "#D2B28A"],
            "content": ["#A78666", "#947458", "#82644C"],
            "accent": ["#F1D8B4", "#E5C192", "#D09F6C"],
            "float": "#98785C",
        },
        # 地表被硫酸云层完全遮蔽，昼/昏/夜视觉基本不变；三套留作云顶层模式备用
        "dusk": {
            "sky": ["#896E58", "#AF8D6C", "#D0B089"],
            "content": ["#A68566", "#937358", "#81634C"],
            "accent": ["#F1D8B4", "#E5C192", "#D09F6C"],
            "float": "#97775C",
        },
        "night": {
            "sky": ["#866C57", "#AA8A6A", "#CAAA85"],
            "content": ["#9F8064", "#8D6F56", "#7C5F4A"],
            "accent": ["#EFD5B1", "#E2BE8F", "#CE9C6A"],
            "float": "#917259",
        },
    },
    "jupiter": {
        "name": "木星（1 bar 参考层）",
        "airless": False,
        "day": {
            "sky": ["#8C7B78", "#B79B87", "#DFC4A8"],
            "content": ["#B08B6F", "#9A7861", "#846552"],
            "accent": ["#F3D6B0", "#E9BC8B", "#D39A70"],
            "float": "#9C7B64",
        },
        "dusk": {
            "sky": ["#473F5C", "#80616F", "#D99B7A"],
            "content": ["#785A62", "#966C66", "#AE7B66"],
            "accent": ["#EBCBA9", "#E2AA84", "#C98766"],
            "float": "#A87662",
        },
        "night": {
            "sky": ["#151B32", "#292C46", "#4E465C"],
            "content": ["#383348", "#2D2B3F", "#232235"],
            "accent": ["#D6C0AE", "#BC9E92", "#9C7F83"],
            "float": "#3C3850",
        },
    },
    "saturn": {
        "name": "土星（1 bar 参考层）",
        "airless": False,
        "day": {
            "sky": ["#908878", "#B8A88C", "#DECBA7"],
            "content": ["#B39A75", "#9E8566", "#897158"],
            "accent": ["#F4E3BF", "#EACB94", "#D6AD74"],
            "float": "#A28B6C",
        },
        "dusk": {
            "sky": ["#494357", "#7E6C72", "#D4A783"],
            "content": ["#78645F", "#947667", "#A98769"],
            "accent": ["#ECD0AC", "#E0B389", "#C9926B"],
            "float": "#A08468",
        },
        "night": {
            "sky": ["#121A2F", "#282E41", "#4C4A55"],
            "content": ["#383645", "#2E2E3C", "#242532"],
            "accent": ["#D9CEB9", "#BFAF9B", "#9D8D85"],
            "float": "#3E3D4C",
        },
    },
    "uranus": {
        "name": "天王星（1 bar 参考层）",
        "airless": False,
        "day": {
            "sky": ["#8CA3AE", "#AEC4C8", "#CFE0DE"],
            "content": ["#7BA6A9", "#699194", "#587B7F"],
            "accent": ["#D9F0EC", "#B8E0DB", "#9AC9C7"],
            "float": "#6B9296",
        },
        "dusk": {
            "sky": ["#43566C", "#6C8590", "#A9BFC0"],
            "content": ["#5B7C84", "#4D6D75", "#405E66"],
            "accent": ["#D3E9E8", "#B0D2D3", "#8EB6BB"],
            "float": "#52757D",
        },
        "night": {
            "sky": ["#0F1C2D", "#1F3345", "#355061"],
            "content": ["#2A4450", "#213945", "#192F3A"],
            "accent": ["#B9DCE2", "#94C1CF", "#7CA9BC"],
            "float": "#2F4C59",
        },
    },
    "neptune": {
        "name": "海王星（1 bar 参考层）",
        "airless": False,
        "day": {
            "sky": ["#6F84B0", "#8FA3CE", "#B8C5E2"],
            "content": ["#5576B2", "#47679E", "#3B588A"],
            "accent": ["#CDE0FF", "#A9C4F2", "#86A6DC"],
            "float": "#4E6DA4",
        },
        "dusk": {
            "sky": ["#2E3B67", "#54609A", "#9B87B7"],
            "content": ["#435A8B", "#3A4F7E", "#31446F"],
            "accent": ["#C9D8F5", "#A8BDE8", "#889FD4"],
            "float": "#445B8C",
        },
        "night": {
            "sky": ["#0B1430", "#1A274B", "#2E3E66"],
            "content": ["#24355E", "#1C2B4D", "#152240"],
            "accent": ["#A7BEE6", "#849FCB", "#6C86B5"],
            "float": "#2C3F68",
        },
    },
    "pluto": {
        "name": "冥王星（v1.1 可选）",
        "airless": False,
        "day": {
            "sky": ["#7D6E73", "#A88C88", "#D2B5A2"],
            "content": ["#897272", "#766262", "#655254"],
            "accent": ["#EAD2BA", "#D6B298", "#C0927D"],
            "float": "#7D6767",
        },
        "dusk": {
            "sky": ["#3E3552", "#6F586C", "#C59680"],
            "content": ["#61505C", "#745A61", "#8A6764"],
            "accent": ["#E2C6B0", "#CDA48F", "#B58579"],
            "float": "#7B6165",
        },
        "night": {
            "sky": ["#10152A", "#22263F", "#403B55"],
            "content": ["#353246", "#2B2A3C", "#222234"],
            "accent": ["#CDBFC8", "#B09DAB", "#927F93"],
            "float": "#3A374D",
        },
    },
}

DUST_VEIL = "#B58E70"
DUST_ACCENT = "#D6A379"
DAWN_COOL = "#5C6E94"
WHITE = "#FFFFFF"


def hex_to_rgb(h: str) -> tuple[int, int, int]:
    h = h.strip().lstrip("#")
    if len(h) == 3:
        h = "".join(c * 2 for c in h)
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def rgb_to_hex(rgb: tuple[float, float, float]) -> str:
    return "#" + "".join(f"{max(0, min(255, round(v))):02X}" for v in rgb)


def mix(a: str, b: str, t: float) -> str:
    ra, ga, ba = hex_to_rgb(a)
    rb, gb, bb = hex_to_rgb(b)
    t = max(0.0, min(1.0, t))
    return rgb_to_hex((ra + (rb - ra) * t, ga + (gb - ga) * t, ba + (bb - ba) * t))


def _desaturate(hex_color: str, amount: float) -> str:
    """向同亮度灰靠拢，amount=0 不变，1 完全灰阶。"""
    r, g, b = hex_to_rgb(hex_color)
    lum = 0.2126 * r + 0.7152 * g + 0.0722 * b
    a = max(0.0, min(1.0, amount))
    return rgb_to_hex((r + (lum - r) * a, g + (lum - g) * a, b + (lum - b) * a))


def smoothstep(edge0: float, edge1: float, x: float) -> float:
    if edge0 == edge1:
        return 0.0 if x < edge0 else 1.0
    t = max(0.0, min(1.0, (x - edge0) / (edge1 - edge0)))
    return t * t * (3 - 2 * t)


def stage_weights(sun_alt_deg: float) -> tuple[float, float, float]:
    """返回 (twilight_weight, day_weight, night_weight)，三者平滑相加为 1。"""
    t_day = smoothstep(0.0, 12.0, sun_alt_deg)
    t_night = 1.0 - smoothstep(-14.0, -2.0, sun_alt_deg)
    t_twi = max(0.0, 1.0 - t_day - t_night)
    total = t_day + t_night + t_twi
    return t_twi / total, t_day / total, t_night / total


def _cool_palette(palette: dict, amount: float = 0.25) -> dict:
    """由黄昏色温派生出略冷的黎明色。"""
    out = {}
    for key, val in palette.items():
        if isinstance(val, list):
            out[key] = [mix(c, DAWN_COOL, amount) for c in val]
        else:
            out[key] = mix(val, DAWN_COOL, amount)
    return out


def _blend_three(key_values: list[str], weights: tuple[float, float, float]) -> str:
    wa, wb, wc = weights
    ca, cb, cc = (hex_to_rgb(v) for v in key_values)
    return rgb_to_hex(tuple(ca[k] * wa + cb[k] * wb + cc[k] * wc for k in range(3)))


def build_theme(planet: str, sun_alt_deg: float, evening: bool = False,
                dust_tau: float | None = None) -> dict:
    if planet not in PLANET_THEMES:
        raise ValueError(f"unknown planet: {planet}")
    meta = PLANET_THEMES[planet]
    twi_w, day_w, night_w = stage_weights(sun_alt_deg)

    # 金星地表恒定：任何时刻都使用同一套地表色，只有数据层时段变化
    if meta.get("constant_surface"):
        phases = (meta["day"], meta["day"], meta["day"])
        weights = (1.0, 0.0, 0.0)
        phase_note = "地表硫酸霾恒定，时段不改变地面天色"
    else:
        twilight_phase = meta["dusk"] if evening else _cool_palette(meta["dusk"])
        phases = (twilight_phase, meta["day"], meta["night"])
        weights = (twi_w, day_w, night_w)
        phase_note = "按太阳高度角平滑混合（黄昏/黎明由 evening 选择）"

    out = {}
    for key in ("sky", "content", "accent"):
        out[key] = [
            _blend_three([p[key][i] for p in phases], weights)
            for i in range(3)
        ]
    out["float"] = _blend_three([p["float"] for p in phases], weights)

    dust_strength = 0.0
    if planet == "mars" and dust_tau is not None:
        dust_strength = max(0.0, min(1.0, (dust_tau - 0.20) / 2.30))
        out["sky"] = [_desaturate(mix(c, DUST_VEIL, 0.55 * dust_strength), 0.35 * dust_strength)
                      for c in out["sky"]]
        out["content"] = [_desaturate(mix(c, DUST_VEIL, 0.32 * dust_strength), 0.25 * dust_strength)
                          for c in out["content"]]
        out["accent"] = [mix(c, DUST_ACCENT, 0.25 * dust_strength) for c in out["accent"]]
        out["float"] = mix(out["float"], DUST_VEIL, 0.28 * dust_strength)
    elif meta.get("airless"):
        dust_strength = 0.0

    card_tint = mix(out["content"][1], WHITE, 0.14)
    button_tint = mix(out["float"], WHITE, 0.18)
    sky_mid_to_white = mix(out["sky"][1], "#3A3F52", 0.12)  # 仅文档提示用

    return {
        "planet": planet,
        "planet_name": meta["name"],
        "phase_note": phase_note,
        "inputs": {
            "sun_alt_deg": sun_alt_deg,
            "evening": evening,
            "dust_tau": dust_tau if planet == "mars" else None,
            "dust_strength": round(dust_strength, 3),
            "stage_weights": {
                "twilight": round(twi_w, 3),
                "day": round(day_w, 3),
                "night": round(night_w, 3),
            },
        },
        "tokens": {
            "hero_sky_top": out["sky"][0],
            "hero_sky_mid": out["sky"][1],
            "hero_sky_bottom": out["sky"][2],
            "content_top": out["content"][0],
            "content_mid": out["content"][1],
            "content_bottom": out["content"][2],
            "accent_start": out["accent"][0],
            "accent_mid": out["accent"][1],
            "accent_end": out["accent"][2],
            "card_tint": card_tint,
            "card_alpha": 0.62,
            "card_stroke": "#24FFFFFF",
            "button_tint": button_tint,
            "button_alpha": 0.56,
            "text_primary": "#EBFFFFFF",
            "text_secondary": "#ADFFFFFF",
            "text_tertiary": "#80FFFFFF",
            "ink_candidate": sky_mid_to_white,
        },
    }


def main() -> None:
    scenarios = {
        "mars_day_clear": ("mars", 48.0, False, 0.30),
        "mars_day_dust": ("mars", 35.0, False, 2.50),
        "mars_dusk_dust": ("mars", -1.0, True, 0.80),
        "mars_night_clear": ("mars", -30.0, False, 0.25),
        "mars_dawn_clear": ("mars", 2.0, False, 0.30),
        "moon_day": ("moon", 50.0, False, None),
        "moon_night": ("moon", -35.0, False, None),
        "mercury_day": ("mercury", 40.0, False, None),
        "mercury_night": ("mercury", -30.0, False, None),
        "venus_surface": ("venus", 30.0, False, None),
        "jupiter_day": ("jupiter", 40.0, False, None),
        "jupiter_night": ("jupiter", -30.0, False, None),
        "saturn_day": ("saturn", 35.0, False, None),
        "uranus_day": ("uranus", 40.0, False, None),
        "neptune_day": ("neptune", 35.0, False, None),
    }
    samples = {
        name: build_theme(planet, alt, evening, tau)
        for name, (planet, alt, evening, tau) in scenarios.items()
    }
    base = {
        "version": "v0.5",
        "engine": "SkyMood",
        "description": "非地球行星动态天空/时段/天气主题 token 基线；所有颜色为设计 token，不是实测辐射色度。",
        "shared": {
            "card_fill_rule": "card_tint 以 card_alpha 叠在 content_mid 同调背景上",
            "card_stroke": "#24FFFFFF (白色 14%)",
            "icon_stroke": "1.5dp，白色 90%，天气现象图标可加 #FFD98A",
            "text_primary": "#EBFFFFFF (92%)",
            "text_secondary": "#ADFFFFFF (68%)",
            "text_tertiary": "#80FFFFFF (50%)",
            "transition_ms": 1200,
            "dust_thresholds_tau": {"clear": "<0.3", "haze": "0.3-0.6", "blowing": "0.6-1.0", "storm": ">=1.0"},
        },
        "scenarios": samples,
    }
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(base, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"wrote {OUT.relative_to(ROOT)} ({OUT.stat().st_size} bytes)")
    for name in ("mars_day_clear", "mars_day_dust", "mars_dusk_dust", "moon_night", "venus_surface"):
        t = samples[name]["tokens"]
        print(name, t["hero_sky_top"], t["hero_sky_mid"], t["hero_sky_bottom"],
              "| content", t["content_top"], t["content_mid"], t["content_bottom"],
              "| accent", t["accent_start"], t["accent_mid"], t["accent_end"])


if __name__ == "__main__":
    main()