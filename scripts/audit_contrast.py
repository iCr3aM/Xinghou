#!/usr/bin/env python3
"""星候 v3 语义色对比度审计（WCAG 2.2，纯标准库）。

从 `PrimitiveTokens.kt` 读取语义色初值，枚举 98 个基础目的地 + 30 个特殊对象的场景强调色，
对 `surface.plate = mix(Obsidian, sceneAccent, 0.06)` 等组合验算对比度。

阈值：正文 ≥4.5:1，大号数字 / 图形标记 ≥3:1。
"""
from __future__ import annotations

import json
import math
import pathlib
import re
import struct
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
TOKENS_KT = ROOT / "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/PrimitiveTokens.kt"
CATALOG_BASE = ROOT / "core/data/src/main/assets/offline/catalog_v10.json"
CATALOG_SPECIAL = ROOT / "core/data/src/main/assets/offline/catalog_special_v11.json"

# 文本 / 图形对语义底色的最低对比度要求。
PAIR_RULES = [
    ("Ink1", "canvas", 4.5, "主文字对 canvas"),
    ("Ink1", "plate", 4.5, "主文字对 plate"),
    ("Ink2", "plate", 4.5, "次级文字对 plate"),
    ("Ink3", "plate", 4.5, "说明文字对 plate"),
    ("Aurora", "plate", 3.0, "功能强调色对 plate（图形 / 大号）"),
    ("OnAurora", "Aurora", 4.5, "Aurora 上的按钮文字"),
    ("SignalInfo", "plate", 3.0, "蓝色预警对 plate"),
    ("SignalNotice", "plate", 3.0, "黄色预警对 plate"),
    ("SignalWarn", "plate", 3.0, "橙色预警对 plate"),
    ("SignalSevere", "plate", 3.0, "红色预警对 plate"),
]

MIX_RULES = [
    ("Ink1", "plate", 4.5, "主文字对场景混色 plate"),
    ("Ink2", "plate", 4.5, "次级文字对场景混色 plate"),
    ("Ink3", "plate", 4.5, "说明文字对场景混色 plate"),
]


def hex_to_rgb(value: str) -> tuple[int, int, int]:
    value = value.strip().lstrip("#")
    return int(value[0:2], 16), int(value[2:4], 16), int(value[4:6], 16)


def mix(a: tuple[int, int, int], b: tuple[int, int, int], t: float) -> tuple[int, int, int]:
    return tuple(round(a[i] * (1 - t) + b[i] * t) for i in range(3))  # type: ignore[return-value]


def channel_lum(c: int) -> float:
    s = c / 255.0
    return s / 12.92 if s <= 0.04045 else ((s + 0.055) / 1.055) ** 2.4


def rel_lum(rgb: tuple[int, int, int]) -> float:
    r, g, b = rgb
    return 0.2126 * channel_lum(r) + 0.7152 * channel_lum(g) + 0.0722 * channel_lum(b)


def contrast(a: tuple[int, int, int], b: tuple[int, int, int]) -> float:
    la, lb = rel_lum(a), rel_lum(b)
    hi, lo = max(la, lb), min(la, lb)
    return (hi + 0.05) / (lo + 0.05)


# ---- AccentColorPolicy 镜像（与 core/model/AccentColorPolicy.kt 逐位一致）----
AURORA = 0xFF7FE3D2
ON_AURORA = 0xFF06231F
OBSIDIAN = 0xFF0E1117
BASALT = 0xFF141821
VOID = 0xFF080A0F
INK1 = 0xFFF5F7FA
WHITE = 0xFFFFFFFF


def f32(x: float) -> float:
    return struct.unpack("f", struct.pack("f", x))[0]


def rel_lum_argb(argb: int) -> float:
    return rel_lum(((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF))


def contrast_argb(a: int, b: int) -> float:
    la, lb = rel_lum_argb(a), rel_lum_argb(b)
    hi, lo = max(la, lb), min(la, lb)
    return (hi + 0.05) / (lo + 0.05)


def mix_double(first: int, second: int, fraction: float) -> int:
    f = max(0.0, min(1.0, fraction))
    out = 0xFF000000
    for shift in (16, 8, 0):
        a = (first >> shift) & 0xFF
        b = (second >> shift) & 0xFF
        v = math.floor(a * (1 - f) + b * f + 0.5)
        out |= max(0, min(255, v)) << shift
    return out


def mix_argb(first: int, second: int, fraction: float) -> int:
    return mix_double(first, second, f32(fraction))


def resolve_accent(scene_argb: int | None) -> tuple[int, int]:
    if scene_argb is None:
        return AURORA, ON_AURORA
    scene = scene_argb | 0xFF000000
    base = mix_double(AURORA, scene, f32(0.65))
    plate = mix_double(OBSIDIAN, scene, f32(0.06))
    backgrounds = (plate, BASALT, VOID)

    def min_contrast(candidate: int) -> float:
        return min(contrast_argb(candidate, bg) for bg in backgrounds)

    accent = base
    if min_contrast(base) < 4.6:
        lo, hi = 0.0, 0.85
        for _ in range(64):
            mid = (lo + hi) / 2.0
            if min_contrast(mix_double(base, WHITE, mid)) >= 4.6:
                hi = mid
            else:
                lo = mid
        accent = mix_double(base, WHITE, hi)
        if min_contrast(accent) < 4.6:
            accent = mix_double(base, WHITE, 0.95)
    on_accent = OBSIDIAN if contrast_argb(accent, OBSIDIAN) >= contrast_argb(accent, INK1) else INK1
    return accent, on_accent


ACCENT_FIXED_VECTORS = [
    (0xFF000000, 0xFF6F8783, 0xFF0E1117),
    (0xFFFFFFFF, 0xFFD2F5EF, 0xFF0E1117),
    (0xFFFF0000, 0xFFD55B56, 0xFF0E1117),
    (0xFF145A32, 0xFF429071, 0xFF0E1117),
    (0xFF8A6D00, 0xFF86964A, 0xFF0E1117),
    (0xFF7D3C98, 0xFF837CAF, 0xFF0E1117),
    (0xFF808080, 0xFF80A39D, 0xFF0E1117),
    (0xFF7FE3D2, 0xFF7FE3D2, 0xFF0E1117),
]


def load_scene_accent_colors() -> list[tuple[str, str, int]]:
    """枚举目录全部场景的 start/mid/end 三个强调色（128 处 × 3 = 384 色）。"""
    out: list[tuple[str, str, int]] = []
    for path in (CATALOG_BASE, CATALOG_SPECIAL):
        data = json.loads(path.read_text(encoding="utf-8-sig"))
        for b in data.get("bodies", []):
            scene = b.get("scene") or {}
            for key in ("accentStartColor", "accentMidColor", "accentEndColor"):
                raw = scene.get(key)
                if isinstance(raw, str) and re.match(r"^#[0-9A-Fa-f]{6}$", raw):
                    r, g, bl = hex_to_rgb(raw)
                    out.append((b.get("bodyId", "?"), key, 0xFF000000 | (r << 16) | (g << 8) | bl))
    return out


def parse_tokens(text: str) -> dict[str, tuple[int, int, int]]:
    out: dict[str, tuple[int, int, int]] = {}
    for m in re.finditer(r"val\s+(\w+)\s*=\s*Color\(0x[0-9A-Fa-f]{2}([0-9A-Fa-f]{6})\)", text):
        out[m.group(1)] = hex_to_rgb(m.group(2))
    return out


def load_scene_accents() -> list[tuple[str, tuple[int, int, int]]]:
    accents: list[tuple[str, tuple[int, int, int]]] = []
    for path, key in ((CATALOG_BASE, "scene"), (CATALOG_SPECIAL, "scene")):
        data = json.loads(path.read_text(encoding="utf-8-sig"))
        for b in data.get("bodies", []):
            scene = b.get(key) or {}
            raw = scene.get("accentMidColor") or scene.get("accentStartColor") or "#F2A05C"
            if isinstance(raw, str) and re.match(r"^#[0-9A-Fa-f]{6}$", raw):
                accents.append((b.get("bodyId", "?"), hex_to_rgb(raw)))
    return accents


def main() -> int:
    checks: list[tuple[bool, str, str]] = []

    # 1. 公式自检
    checks.append((abs(contrast((0, 0, 0), (255, 255, 255)) - 21.0) < 0.01, "WCAG 公式自检", "黑白 21:1"))

    if not TOKENS_KT.is_file():
        checks.append((True, "PrimitiveTokens.kt 尚未落地（R0 过渡）", "使用设计初值继续校验场景对比度"))
        tokens = {}
    else:
        tokens = parse_tokens(TOKENS_KT.read_text(encoding="utf-8-sig"))
    if True:
        aliases = {
            "canvas": hex_to_rgb("#080A0F"),
            "plate": hex_to_rgb("#0E1117"),
            "plateRaised": hex_to_rgb("#141821"),
            "plateInset": hex_to_rgb("#1C212C"),
            "sheet": hex_to_rgb("#141821"),
            "control": hex_to_rgb("#141821"),
            "OmAurora": hex_to_rgb("#06231F"),
            "OnAurora": hex_to_rgb("#06231F"),
        }
        for alias, fallback in aliases.items():
            tokens.setdefault(alias, fallback)
        # PrimitiveTokens 命名兼容：Void/Obsidian/Basalt/Slate/Ink1...
        for k, fallback in {
            "Void": hex_to_rgb("#080A0F"),
            "Obsidian": hex_to_rgb("#0E1117"),
            "Ink1": hex_to_rgb("#F5F7FA"),
            "Ink2": hex_to_rgb("#B0B8C6"),
            "Ink3": hex_to_rgb("#7F8898"),
            "Aurora": hex_to_rgb("#7FE3D2"),
            "OnAurora": hex_to_rgb("#06231F"),
            "SignalInfo": hex_to_rgb("#7FB8FF"),
            "SignalNotice": hex_to_rgb("#F4C76B"),
            "SignalWarn": hex_to_rgb("#F2A05C"),
            "SignalSevere": hex_to_rgb("#F27A7A"),
        }.items():
            tokens.setdefault(k, fallback)
        tokens["canvas"] = tokens.get("Void", tokens["canvas"])
        tokens["plate"] = tokens.get("Obsidian", tokens["plate"])
        for a, b, minimum, label in PAIR_RULES:
            if a not in tokens or b not in tokens:
                checks.append((False, f"对比度：{label}", f"缺 token {a}/{b}"))
                continue
            ratio = contrast(tokens[a], tokens[b])
            checks.append((ratio >= minimum, f"对比度：{label}", f"{ratio:.2f}:1 ≥ {minimum}"))

        # 2. 场景混色枚举
        accents = load_scene_accents()
        if not accents:
            checks.append((False, "场景强调色枚举", "目录未读到 accent"))
        for ink_key, target_key, minimum, label in MIX_RULES:
            worst = (999.0, "", (0, 0, 0))
            for bid, accent in accents:
                plate = mix(tokens["plate"], accent, 0.06)
                ratio = contrast(tokens[ink_key], plate)
                if ratio < worst[0]:
                    worst = (ratio, bid, plate)
            checks.append((worst[0] >= minimum, f"场景混色对比度：{label}",
                           f"最差 {worst[1]} {worst[0]:.2f}:1（plate={worst[2]}）≥ {minimum}"))

    # 3. AccentColorPolicy 镜像自检与全目录功能色对比度
    vector_mismatch = []
    for scene, expected_accent, expected_on in ACCENT_FIXED_VECTORS:
        accent, on_accent = resolve_accent(scene)
        if accent != expected_accent or on_accent != expected_on:
            vector_mismatch.append(f"{scene:#010X} -> {accent:#010X}/{on_accent:#010X}")
    checks.append((not vector_mismatch, "功能色固定向量自检（8 组）",
                   ", ".join(vector_mismatch[:3]) if vector_mismatch else "与 Kotlin 向量逐位一致"))
    checks.append((resolve_accent(None) == (AURORA, ON_AURORA), "功能色空输入回退 Aurora / OnAurora",
                   f"{resolve_accent(None)[0]:#010X}/{resolve_accent(None)[1]:#010X}"))

    scene_colors = load_scene_accent_colors()
    if not scene_colors:
        checks.append((False, "功能色对比度枚举（目录 384 色）", "目录未读到场景强调色"))
    else:
        worst_accent = (999.0, "", "")
        worst_on = (999.0, "", "")
        bad_count = 0
        for bid, key, color in scene_colors:
            accent, on_accent = resolve_accent(color)
            plate = mix_double(OBSIDIAN, color, f32(0.06))
            min_bg = min(contrast_argb(accent, plate), contrast_argb(accent, BASALT), contrast_argb(accent, VOID))
            on_ratio = contrast_argb(accent, on_accent)
            if min_bg < 4.5 or on_ratio < 4.5:
                bad_count += 1
            if min_bg < worst_accent[0]:
                worst_accent = (min_bg, bid, key)
            if on_ratio < worst_on[0]:
                worst_on = (on_ratio, bid, key)
        checks.append((bad_count == 0 and len(scene_colors) == 384,
                       "功能色对比度枚举：accentFunctional 对 plate/Basalt/Void 与 onAccent 对 accentFunctional ≥4.5",
                       f"{len(scene_colors)} 色，失败 {bad_count}，最差背景 {worst_accent[1]} {worst_accent[0]:.2f}:1，"
                       f"最差前景 {worst_on[1]} {worst_on[0]:.2f}:1"))

    passed = sum(1 for ok, _, _ in checks if ok)
    failed = len(checks) - passed
    print("=" * 72)
    print("星候 v3 对比度审计（WCAG 2.2，离线）")
    for ok, name, detail in checks:
        print(f"[{'PASS' if ok else 'FAIL'}] {name}" + (f" :: {detail}" if detail else ""))
    print("-" * 72)
    print(f"总计 {len(checks)} 项，通过 {passed}，失败 {failed}")
    return 0 if failed == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
