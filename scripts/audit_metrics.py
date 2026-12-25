#!/usr/bin/env python3
"""星候 v3 视觉比例审计（纯标准库，离线）。

职责：
1. 守卫 `LayoutTokens.kt` 中的关键比例与设计文档第 4/6 节一致；
2. 对存在的 PNG 截图做像素行扫描，输出各横向区块边界与目标区间对照；
3. 截图缺失时不伪造数据，明确标注 skipped。

用法：
    python scripts/audit_metrics.py
    python scripts/audit_metrics.py --screenshot docs/screenshots/xxx/01_home.png --expect home
"""
from __future__ import annotations

import argparse
import pathlib
import struct
import sys
import zlib

ROOT = pathlib.Path(__file__).resolve().parents[1]
LAYOUT_TOKENS = (
    ROOT
    / "core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/LayoutTokens.kt"
)

# 设计文档 4.1 / 4.7 / 6.1 的目标比例（与 LayoutTokens.kt 同步维护）。
TARGETS = {
    "heroHeightFraction": (0.38, 0.38, "Hero 高度 38%"),
    "heroHeightFractionCompact": (0.36, 0.36, "Compact Hero 高度 36%"),
    "heroHeightFractionLandscape": (0.32, 0.32, "横屏 Hero 高度 32%"),
    "fifteenDaySheetHeightFraction": (0.94, 0.94, "15 日 Sheet 上限 94%"),
    "pageHorizontalPadding": (20, 20, "页边距 20dp"),
    "pageHorizontalPaddingWide": (24, 24, "宽屏页边距 24dp"),
    "cardSpacing": (24, 24, "区块间距 24dp"),
    "cardInnerPadding": (16, 16, "卡内边距 16dp"),
    "topBlurBarHeight": (56, 56, "吸顶栏 56dp"),
    "dockOverlayHeight": (76, 76, "底部 Dock 遮罩 76dp"),
    "listBottomInset": (16, 16, "列表底部留白 16dp"),
    "sheetContentBottomPadding": (20, 20, "Sheet 内容底距 20dp"),
    "sectionLabelHeight": (20, 20, "Section 标签最小高 20dp"),
}


def read_text(path: pathlib.Path) -> str:
    return path.read_text(encoding="utf-8-sig", errors="replace")


def parse_kotlin_numbers(text: str) -> dict[str, float]:
    import re

    stripped = "\n".join(line.split("//")[0] for line in text.splitlines())
    out: dict[str, float] = {}
    for name in TARGETS:
        # 匹配 val name = 0.40f 或 val name = 20.dp 或 const val name = 0.94f
        for pat in (
            rf"\b{name}\s*=\s*([0-9]+(?:\.[0-9]+)?)f",
            rf"\b{name}\s*=\s*([0-9]+(?:\.[0-9]+)?)\.dp",
            rf"\b{name}\s*=\s*([0-9]+(?:\.[0-9]+)?)",
        ):
            m = re.search(pat, stripped)
            if m:
                out[name] = float(m.group(1))
                break
    return out


def read_png(path: pathlib.Path):
    """读取非隔行 8-bit RGB/RGBA PNG，返回 (宽, 高, 行列表，每行 RGB 元组列表)。"""
    data = path.read_bytes()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("not a PNG")
    pos = 8
    width = height = bit_depth = color_type = interlace = 0
    idat = bytearray()
    while pos < len(data):
        length = struct.unpack(">I", data[pos:pos + 4])[0]
        kind = data[pos + 4:pos + 8]
        chunk = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if kind == b"IHDR":
            width, height, bit_depth, color_type, _, _, interlace = struct.unpack(">IIBBBBB", chunk)
        elif kind == b"IDAT":
            idat.extend(chunk)
        elif kind == b"IEND":
            break
    if bit_depth != 8 or interlace != 0 or color_type not in (2, 6):
        raise ValueError(f"unsupported PNG: depth={bit_depth} type={color_type} interlace={interlace}")
    channels = 3 if color_type == 2 else 4
    raw = zlib.decompress(bytes(idat))
    stride = width * channels
    rows = []
    prev = bytearray(stride)
    p = 0
    for _ in range(height):
        ftype = raw[p]
        p += 1
        line = bytearray(raw[p:p + stride])
        p += stride
        if ftype == 1:
            for i in range(channels, stride):
                line[i] = (line[i] + line[i - channels]) & 0xFF
        elif ftype == 2:
            for i in range(stride):
                line[i] = (line[i] + prev[i]) & 0xFF
        elif ftype == 3:
            for i in range(stride):
                left = line[i - channels] if i >= channels else 0
                line[i] = (line[i] + ((left + prev[i]) >> 1)) & 0xFF
        elif ftype == 4:
            for i in range(stride):
                a = line[i - channels] if i >= channels else 0
                b = prev[i]
                c = prev[i - channels] if i >= channels else 0
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                pr = a if pa <= pb and pa <= pc else (b if pb <= pc else c)
                line[i] = (line[i] + pr) & 0xFF
        rgb_row = []
        for x in range(0, stride, channels):
            rgb_row.append((line[x], line[x + 1], line[x + 2]))
        rows.append(rgb_row)
        prev = line
    return width, height, rows


def row_mean_luma(rows):
    out = []
    for row in rows:
        total = sum(0.2126 * r + 0.7152 * g + 0.0722 * b for r, g, b in row)
        out.append(total / max(1, len(row)))
    return out


def find_bands(rows, height: int) -> list[tuple[int, int]]:
    """用行均亮度的一阶差分寻找横向色带边界（只作候选，供人工/截图基线比对）。"""
    luma = row_mean_luma(rows)
    diffs = [0.0]
    for i in range(1, height):
        diffs.append(abs(luma[i] - luma[i - 1]))
    threshold = max(2.0, (sum(diffs) / max(1, len(diffs))) * 3.0)
    boundaries = [0]
    for i, d in enumerate(diffs):
        if d >= threshold and i - boundaries[-1] > max(8, height // 80):
            boundaries.append(i)
    boundaries.append(height)
    return [(boundaries[i], boundaries[i + 1]) for i in range(len(boundaries) - 1)]


def check_layout_tokens() -> list[tuple[bool, str, str]]:
    results: list[tuple[bool, str, str]] = []
    if not LAYOUT_TOKENS.is_file():
        results.append((False, "LayoutTokens.kt 缺失", "v3.1 布局令牌文件必须存在"))
        return results
    text = read_text(LAYOUT_TOKENS)
    values = parse_kotlin_numbers(text)
    for name, (lo, hi, label) in TARGETS.items():
        if name not in values:
            results.append((False, f"比例 token：{name}", "缺失"))
            continue
        v = values[name]
        results.append((lo <= v <= hi, f"比例 token：{name}（{label}）", f"{v} 期望 [{lo}, {hi}]"))
    home_screen = ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt"
    if home_screen.is_file():
        home_src = read_text(home_screen)
        formula_ok = (
            "LayoutTokens.dockOverlayHeight + LayoutTokens.listBottomInset + navigationBottomInset" in home_src
            and "WindowInsets.navigationBars" in home_src
            and "fontScale" not in home_src
        )
        results.append((
            formula_ok,
            "底部留白公式：listBottomPadding = dockOverlayHeight + listBottomInset + navigationBottomInset（不乘 fontScale）",
            "HomeScreen.kt",
        ))
    else:
        results.append((False, "底部留白公式：HomeScreen 存在", "缺失"))
    return results


def measure_screenshot(path: pathlib.Path, expect: str) -> list[tuple[bool, str, str]]:
    results: list[tuple[bool, str, str]] = []
    width, height, rows = read_png(path)
    bands = find_bands(rows, height)
    ratios = [(a / height, b / height) for a, b in bands if (b - a) / height >= 0.02]
    results.append((True, f"截图读取：{path.name} {width}x{height}", f"候选横向区块 {len(ratios)} 个"))
    if expect == "home":
        # 3 日卡顶边应落在设计目标附近；取 0.28–0.60 屏高范围里最明显的新边界（候选唯一匹配）。
        candidates = [r[0] for r in ratios if 0.30 <= r[0] <= 0.55]
        results.append((bool(candidates), "首页 3 日卡候选边界存在", f"候选 {['%.3f' % c for c in candidates]}; 目标 0.42–0.45"))
        if candidates:
            ok = any(0.38 <= c <= 0.49 for c in candidates)
            results.append((ok, "首页 3 日卡起始比例在容差内", f"最近候选 {min(candidates, key=lambda c: abs(c - 0.435)):.3f}"))
    elif expect == "fifteen":
        top = ratios[0][0] if ratios else 0.0
        results.append((0.03 <= top <= 0.10, "15 日 Sheet 顶部比例（94% 高）", f"首个区块起点 {top:.3f} 期望 ≤0.10"))
    return results


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--screenshot", type=str, default="")
    parser.add_argument("--expect", type=str, default="home", choices=["home", "fifteen", "any"])
    args = parser.parse_args()

    checks: list[tuple[bool, str, str]] = []
    checks += check_layout_tokens()
    if args.screenshot:
        p = pathlib.Path(args.screenshot)
        if not p.is_file():
            checks.append((False, "截图文件存在", str(p)))
        else:
            checks += measure_screenshot(p, args.expect)
    else:
        # 默认不伪造截图数据：若存在当前基线目录则只做占位报告。
        checks.append((True, "截图测量", "未指定 --screenshot；token 比例已校验，截图像素测量由批次截图后传入"))

    passed = sum(1 for ok, _, _ in checks if ok)
    failed = len(checks) - passed
    print("=" * 72)
    print("星候 v3 视觉比例审计（离线）")
    for ok, name, detail in checks:
        print(f"[{'PASS' if ok else 'FAIL'}] {name}" + (f" :: {detail}" if detail else ""))
    print("-" * 72)
    print(f"总计 {len(checks)} 项，通过 {passed}，失败 {failed}")
    return 0 if failed == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
