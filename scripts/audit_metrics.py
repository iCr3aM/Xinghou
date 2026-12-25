#!/usr/bin/env python3
"""星候视觉比例与真实几何审计（纯标准库，离线）。

职责：
1. 默认只校验 `LayoutTokens.kt` 与底部留白公式的 14 项真实 token/公式断言；
2. 传入 `--screenshot` 时对可读且尺寸非零的 PNG 做真实像素行扫描；
3. 传入 `--bounds` 时按 `--expect` 做 uiautomator 几何测量（底部间距、今日胶囊内边距、文本重叠）；
4. `--require-measurement` 要求至少一个可读取且格式有效的 `--bounds` 或 `--screenshot` 输入。

用法：
    python scripts/audit_metrics.py
    python scripts/audit_metrics.py --screenshot docs/screenshots/xxx/01_home.png --expect home
    python scripts/audit_metrics.py --require-measurement --bounds bounds.xml --density-dpi 440 --expect bottom-gap
"""
from __future__ import annotations

import argparse
import pathlib
import re
import struct
import sys
import xml.etree.ElementTree as ET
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


BOUNDS_EXPECTS = ("bottom-gap", "fifteen-today-padding", "non-overlap", "text-overlap")
BOUNDS_RE = re.compile(r"^\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]$")


def _parse_rect(raw: str) -> tuple[int, int, int, int] | None:
    m = BOUNDS_RE.match(raw.strip())
    if not m:
        return None
    left, top, right, bottom = (int(g) for g in m.groups())
    if right < left or bottom < top:
        return None
    return left, top, right, bottom


def parse_uiautomator_bounds(xml_text: str) -> dict[str, tuple[int, int, int, int]]:
    """返回 tag -> (left, top, right, bottom)，匹配 resource-id 等于 tag 或以 :id/tag 结尾。"""
    root = ET.fromstring(xml_text)
    out: dict[str, tuple[int, int, int, int]] = {}
    for node in root.iter("node"):
        rid = node.attrib.get("resource-id", "").strip()
        if not rid:
            continue
        tag = rid.split(":id/", 1)[1] if ":id/" in rid else rid
        rect = _parse_rect(node.attrib.get("bounds", ""))
        if tag and rect is not None:
            out[tag] = rect
    return out


def measure_bottom_gap_from_bounds(xml_text: str, density_dpi: int) -> dict[str, float | bool]:
    bounds = parse_uiautomator_bounds(xml_text)
    footer = bounds.get("footer_data_note")
    dock = bounds.get("dock_bounds_anchor")
    if footer is None or dock is None or density_dpi <= 0:
        return {"gapPx": 0.0, "gapDp": 0.0, "pass": False}
    gap_px = float(dock[1] - footer[3])
    gap_dp = gap_px * 160.0 / density_dpi
    return {"gapPx": gap_px, "gapDp": gap_dp, "pass": abs(gap_dp - 16.0) <= 4.0}


def measure_today_padding_from_bounds(xml_text: str, density_dpi: int) -> dict[str, float | bool]:
    bounds = parse_uiautomator_bounds(xml_text)
    capsule = bounds.get("today_fifteen_capsule")
    content = bounds.get("today_fifteen_content")
    if capsule is None or content is None or density_dpi <= 0:
        return {"leftDp": 0.0, "topDp": 0.0, "rightDp": 0.0, "bottomDp": 0.0, "pass": False}
    scale = 160.0 / density_dpi
    left_dp = (content[0] - capsule[0]) * scale
    top_dp = (content[1] - capsule[1]) * scale
    right_dp = (capsule[2] - content[2]) * scale
    bottom_dp = (capsule[3] - content[3]) * scale
    passed = all(v >= 11.5 for v in (left_dp, top_dp, right_dp, bottom_dp))
    return {
        "leftDp": left_dp,
        "topDp": top_dp,
        "rightDp": right_dp,
        "bottomDp": bottom_dp,
        "pass": passed,
    }


def measure_text_overlap_from_bounds(xml_text: str) -> dict[str, float | bool]:
    """比较叶子文本节点矩形：交集高 >2px 且宽 >4px 判重叠；同 bounds 子串合并节点去重。"""
    root = ET.fromstring(xml_text)
    candidates: list[tuple[str, tuple[int, int, int, int]]] = []
    for node in root.iter("node"):
        if any(True for descendant in node.iter("node") if descendant is not node):
            continue
        text = node.attrib.get("text", "").strip()
        rect = _parse_rect(node.attrib.get("bounds", ""))
        if text and rect is not None:
            candidates.append((text, rect))
    candidates.sort(key=lambda item: len(item[0]), reverse=True)
    leaves: list[tuple[str, tuple[int, int, int, int]]] = []
    for text, rect in candidates:
        if any(r == rect and text in kept_text for kept_text, r in leaves):
            continue
        leaves.append((text, rect))

    overlaps: list[tuple[str, str]] = []
    for i, (text_a, a) in enumerate(leaves):
        for text_b, b in leaves[i + 1:]:
            overlap_w = min(a[2], b[2]) - max(a[0], b[0])
            overlap_h = min(a[3], b[3]) - max(a[1], b[1])
            if overlap_h > 2 and overlap_w > 4:
                overlaps.append((text_a[:12], text_b[:12]))
    return {
        "overlapCount": float(len(overlaps)),
        "checkedNodes": float(len(leaves)),
        "pass": not overlaps,
    }


def measure_screenshot(path: pathlib.Path, expect: str) -> list[tuple[bool, str, str]]:
    results: list[tuple[bool, str, str]] = []
    try:
        width, height, rows = read_png(path)
    except Exception as exc:  # noqa: BLE001
        return [(False, f"截图文件可读且尺寸非零：{path.name}", repr(exc))]
    readable = (
        width > 0 and height > 0 and len(rows) == height
        and all(len(row) == width for row in rows)
    )
    results.append((
        readable,
        f"截图文件可读且尺寸非零：{path.name}",
        f"{width}x{height}，行数 {len(rows)}",
    ))
    if not readable:
        return results

    bands = find_bands(rows, height)
    ratios = [(a / height, b / height) for a, b in bands if (b - a) / height >= 0.02]
    results.append((bool(ratios), f"截图横向色带候选非空：{path.name}", f"候选横向区块 {len(ratios)} 个"))
    if expect == "home":
        candidates = [r[0] for r in ratios if 0.30 <= r[0] <= 0.55]
        results.append((bool(candidates), "首页 3 日卡候选边界存在", f"候选 {['%.3f' % c for c in candidates]}; 目标 0.42–0.45"))
        if candidates:
            ok = any(0.38 <= c <= 0.49 for c in candidates)
            results.append((ok, "首页 3 日卡起始比例在容差内", f"最近候选 {min(candidates, key=lambda c: abs(c - 0.435)):.3f}"))
    elif expect == "fifteen":
        top = ratios[0][0] if ratios else 0.0
        results.append((0.03 <= top <= 0.10, "15 日 Sheet 顶部比例（94% 高）", f"首个区块起点 {top:.3f} 期望 ≤0.10"))
    return results


def run_bounds_check(
    xml_text: str, expect: str, density_dpi: int | None
) -> tuple[bool, str, str]:
    if expect == "bottom-gap":
        r = measure_bottom_gap_from_bounds(xml_text, density_dpi or 0)
        label = "uiautomator 底部间距：footer 到 Dock 底衬上沿 16±4dp"
        detail = f"gapPx={r['gapPx']:.2f}, gapDp={r['gapDp']:.2f}（目标 16.00±4.00dp）"
        if r["gapPx"] == 0.0 and r["gapDp"] == 0.0:
            detail += "；请确认 footer_data_note/dock_bounds_anchor 存在且 --density-dpi 有效"
        return bool(r["pass"]), label, detail
    if expect == "fifteen-today-padding":
        r = measure_today_padding_from_bounds(xml_text, density_dpi or 0)
        label = "uiautomator 今日胶囊四向内边距 ≥11.5dp"
        detail = (
            f"左 {r['leftDp']:.2f} / 上 {r['topDp']:.2f} / 右 {r['rightDp']:.2f} / 下 {r['bottomDp']:.2f}dp"
        )
        return bool(r["pass"]), label, detail
    r = measure_text_overlap_from_bounds(xml_text)
    label = "uiautomator 叶子文本两两不重叠（交集高 ≤2px 或宽 ≤4px）"
    return bool(r["pass"]), label, f"重叠对 {int(r['overlapCount'])}，检查叶子文本 {int(r['checkedNodes'])} 个"


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--screenshot", type=str, default="")
    parser.add_argument("--bounds", type=str, default="", help="uiautomator dump XML 路径")
    parser.add_argument("--density-dpi", type=int, default=None, help="设备密度 dpi，用于 px 转 dp")
    parser.add_argument(
        "--expect",
        type=str,
        default="",
        choices=["home", "fifteen", "any", *BOUNDS_EXPECTS],
        help="截图模式默认 home；单独 --bounds 未指定时默认 non-overlap",
    )
    parser.add_argument("--require-measurement", action="store_true")
    args = parser.parse_args()

    checks: list[tuple[bool, str, str]] = []
    checks += check_layout_tokens()
    screenshot_ok = False
    bounds_ok = False

    if args.screenshot:
        p = pathlib.Path(args.screenshot)
        if not p.is_file():
            checks.append((False, "截图文件存在", str(p)))
        else:
            screenshot_expect = args.expect if args.expect in ("home", "fifteen", "any") else "any"
            screenshot_results = measure_screenshot(p, screenshot_expect)
            screenshot_ok = bool(screenshot_results and screenshot_results[0][0])
            checks += screenshot_results

    if args.bounds:
        b = pathlib.Path(args.bounds)
        if not b.is_file():
            checks.append((False, "bounds XML 文件存在", str(b)))
        else:
            xml_text = ""
            try:
                xml_text = b.read_text(encoding="utf-8-sig")
                ET.fromstring(xml_text)
                bounds_ok = True
            except Exception as exc:  # noqa: BLE001
                checks.append((False, "bounds XML 可读取且可解析", f"{b}: {exc!r}"))
            if bounds_ok:
                if args.expect in BOUNDS_EXPECTS:
                    bounds_targets = [args.expect]
                elif args.expect in ("", "any") or args.screenshot:
                    bounds_targets = ["non-overlap"]
                else:
                    bounds_targets = []
                    checks.append((False, "bounds --expect 参数匹配", f"--expect {args.expect} 不适用于单独 bounds 检查"))
                for target in bounds_targets:
                    checks.append(run_bounds_check(xml_text, target, args.density_dpi))

    if args.require_measurement and not (bounds_ok or screenshot_ok):
        checks.append((
            False,
            "真实测量输入（--bounds 或 --screenshot）有效",
            "未提供可读取且格式有效的 --bounds XML 或 --screenshot PNG",
        ))

    passed = sum(1 for ok, _, _ in checks if ok)
    failed = len(checks) - passed
    print("=" * 72)
    print("星候视觉比例与几何审计（离线）")
    for ok, name, detail in checks:
        print(f"[{'PASS' if ok else 'FAIL'}] {name}" + (f" :: {detail}" if detail else ""))
    print("-" * 72)
    print(f"总计 {len(checks)} 项，通过 {passed}，失败 {failed}")
    return 0 if failed == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
