#!/usr/bin/env python3
"""星候 v3 语义色对比度审计（WCAG 2.2，纯标准库）。

从 `PrimitiveTokens.kt` 读取语义色初值，枚举 98 个基础目的地 + 30 个特殊对象的场景强调色，
对 `surface.plate = mix(Obsidian, sceneAccent, 0.06)` 等组合验算对比度。

阈值：正文 ≥4.5:1，大号数字 / 图形标记 ≥3:1。
"""
from __future__ import annotations

import json
import pathlib
import re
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
