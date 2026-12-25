#!/usr/bin/env python3
"""星候视觉比例与真实几何审计（纯标准库，离线）。

职责：
1. 默认只校验 `LayoutTokens.kt` 与底部留白公式的 14 项真实 token/公式断言；
2. 传入 `--screenshot` 时对可读且尺寸非零的非隔行 8-bit RGB/RGBA/灰度 PNG 做真实像素行扫描；
3. 传入 `--bounds` 时必须显式给出 bounds 类 `--expect`，做真实 uiautomator 几何测量（底部间距、今日胶囊内边距、文本重叠），禁止隐式默认；
4. bounds 类 `--expect` 必须有有效 `--bounds`，截图类 `--expect` 必须有 `--screenshot`，`--require-measurement` 不得豁免。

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
    """读取非隔行 8-bit RGB/RGBA/灰度 PNG，返回 (宽, 高, 行列表，每行 RGB 元组列表)。"""
    data = path.read_bytes()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("not a PNG")
    pos = 8
    width = height = bit_depth = color_type = interlace = 0
    idat = bytearray()
    while pos < len(data):
        if pos + 12 > len(data):
            raise ValueError("PNG chunk header 截断")
        length = struct.unpack(">I", data[pos:pos + 4])[0]
        kind = data[pos + 4:pos + 8]
        if pos + 12 + length > len(data):
            raise ValueError(f"PNG chunk {kind!r} 长度截断")
        chunk = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if kind == b"IHDR":
            if len(chunk) != 13:
                raise ValueError(f"IHDR 长度异常: {len(chunk)}")
            width, height, bit_depth, color_type, _, _, interlace = struct.unpack(">IIBBBBB", chunk)
        elif kind == b"IDAT":
            idat.extend(chunk)
        elif kind == b"IEND":
            break
    if width <= 0 or height <= 0:
        raise ValueError(f"PNG 尺寸必须为正: {width}x{height}")
    if bit_depth != 8 or interlace != 0 or color_type not in (0, 2, 6):
        raise ValueError(f"unsupported PNG: depth={bit_depth} type={color_type} interlace={interlace}（仅支持非隔行 8-bit 灰度/RGB/RGBA）")
    channels = {0: 1, 2: 3, 6: 4}[color_type]
    try:
        raw = zlib.decompress(bytes(idat))
    except zlib.error as exc:
        raise ValueError(f"PNG IDAT zlib 解压失败: {exc}") from exc
    stride = width * channels
    expected_len = height * (stride + 1)
    if len(raw) != expected_len:
        raise ValueError(f"PNG 解压长度不符: 实际 {len(raw)} 字节 != 期望 {expected_len} 字节")
    rows = []
    prev = bytearray(stride)
    p = 0
    for _ in range(height):
        ftype = raw[p]
        if ftype not in (0, 1, 2, 3, 4):
            raise ValueError(f"PNG 非法滤波器 ftype={ftype}（只允许 0..4）")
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
        if channels == 1:
            rgb_row = [(v, v, v) for v in line]
        else:
            rgb_row = [(line[x], line[x + 1], line[x + 2]) for x in range(0, stride, channels)]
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
SCREENSHOT_EXPECTS = ("home", "fifteen", "any")
MEASURE_ANCHOR_TAGS = frozenset({
    "footer_data_note",
    "dock_bounds_anchor",
    "today_fifteen_capsule",
    "today_fifteen_content",
})
BOUNDS_RE = re.compile(r"^\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]$")


def _parse_rect(raw: str) -> tuple[int, int, int, int] | None:
    m = BOUNDS_RE.match(raw.strip())
    if not m:
        return None
    left, top, right, bottom = (int(g) for g in m.groups())
    if right < left or bottom < top:
        return None
    return left, top, right, bottom


def _node_tag(node: ET.Element) -> str:
    rid = node.attrib.get("resource-id", "").strip()
    if not rid:
        return ""
    return rid.rsplit(":id/", 1)[1] if ":id/" in rid else rid


def _parse_uiautomator(
    xml_text: str,
) -> tuple[list[ET.Element], dict[str, tuple[int, int, int, int]], set[str]] | None:
    """公共 uiautomator 输入校验：根为 hierarchy、至少 1 个 <node>；同时返回重复 tag 集合。"""
    try:
        root = ET.fromstring(xml_text)
    except (ET.ParseError, TypeError, ValueError):
        return None
    if root.tag != "hierarchy":
        return None
    nodes = list(root.iter("node"))
    if not nodes:
        return None
    counts: dict[str, int] = {}
    out: dict[str, tuple[int, int, int, int]] = {}
    for node in nodes:
        tag = _node_tag(node)
        if not tag:
            continue
        counts[tag] = counts.get(tag, 0) + 1
        rect = _parse_rect(node.attrib.get("bounds", ""))
        if rect is not None:
            out[tag] = rect
    duplicates = {tag for tag, count in counts.items() if count > 1}
    return nodes, out, duplicates


def parse_uiautomator_bounds(xml_text: str) -> dict[str, tuple[int, int, int, int]]:
    """返回 tag -> (left, top, right, bottom)。

    tag 取 resource-id 最后一个 ":id/" 之后部分（无 ":id/" 时用原 rid），空 tag 跳过；
    非法 XML、根非 hierarchy 或无 <node> 时返回 {}。字典本身对重复 tag 保留最后有效 bounds，
    但 measure_* 纯函数检测到关键测量锚点重复时一律判 pass=False，不采信覆盖结果。
    """
    parsed = _parse_uiautomator(xml_text)
    return dict(parsed[1]) if parsed is not None else {}


def measure_bottom_gap_from_bounds(xml_text: str, density_dpi: int) -> dict[str, float | bool]:
    """测量底部间距；非 uiautomator XML、四个关键锚点任一重复或锚点缺失时返回 pass=False。"""
    parsed = _parse_uiautomator(xml_text)
    if parsed is None:
        return {"gapPx": 0.0, "gapDp": 0.0, "pass": False}
    _, bounds, duplicates = parsed
    if duplicates & MEASURE_ANCHOR_TAGS:
        return {"gapPx": 0.0, "gapDp": 0.0, "pass": False}
    footer = bounds.get("footer_data_note")
    dock = bounds.get("dock_bounds_anchor")
    if footer is None or dock is None or density_dpi <= 0:
        return {"gapPx": 0.0, "gapDp": 0.0, "pass": False}
    gap_px = float(dock[1] - footer[3])
    gap_dp = gap_px * 160.0 / density_dpi
    return {"gapPx": gap_px, "gapDp": gap_dp, "pass": abs(gap_dp - 16.0) <= 4.0}


def measure_today_padding_from_bounds(xml_text: str, density_dpi: int) -> dict[str, float | bool]:
    """测量今日胶囊四向内边距；非 uiautomator XML、四个关键锚点任一重复或尺寸退化时返回 pass=False。"""
    parsed = _parse_uiautomator(xml_text)
    if parsed is None:
        return {"leftDp": 0.0, "topDp": 0.0, "rightDp": 0.0, "bottomDp": 0.0, "pass": False}
    _, bounds, duplicates = parsed
    if duplicates & MEASURE_ANCHOR_TAGS:
        return {"leftDp": 0.0, "topDp": 0.0, "rightDp": 0.0, "bottomDp": 0.0, "pass": False}
    capsule = bounds.get("today_fifteen_capsule")
    content = bounds.get("today_fifteen_content")
    if capsule is None or content is None or density_dpi <= 0:
        return {"leftDp": 0.0, "topDp": 0.0, "rightDp": 0.0, "bottomDp": 0.0, "pass": False}
    scale = 160.0 / density_dpi
    left_dp = (content[0] - capsule[0]) * scale
    top_dp = (content[1] - capsule[1]) * scale
    right_dp = (capsule[2] - content[2]) * scale
    bottom_dp = (capsule[3] - content[3]) * scale
    capsule_positive = capsule[2] > capsule[0] and capsule[3] > capsule[1]
    content_positive = content[2] > content[0] and content[3] > content[1]
    passed = (
        capsule_positive and content_positive
        and all(v >= 11.5 for v in (left_dp, top_dp, right_dp, bottom_dp))
    )
    return {
        "leftDp": left_dp,
        "topDp": top_dp,
        "rightDp": right_dp,
        "bottomDp": bottom_dp,
        "pass": passed,
    }


def measure_text_overlap_from_bounds(xml_text: str) -> dict[str, float | bool]:
    """只比较 text 非空且无子 <node> 的叶子节点；交集高 >2px 且宽 >4px 判重叠。

    不做同 bounds/子串去重；关键测量锚点重复或叶子文本节点数为 0 时 pass=False。
    """
    parsed = _parse_uiautomator(xml_text)
    if parsed is None:
        return {"overlapCount": 0.0, "checkedNodes": 0.0, "pass": False}
    nodes, _, duplicates = parsed
    leaves: list[tuple[str, tuple[int, int, int, int]]] = []
    for node in nodes:
        if any(descendant is not node for descendant in node.iter("node")):
            continue
        text = node.attrib.get("text", "").strip()
        rect = _parse_rect(node.attrib.get("bounds", ""))
        if text and rect is not None:
            leaves.append((text, rect))

    overlaps: list[tuple[str, str]] = []
    for i, (text_a, a) in enumerate(leaves):
        for text_b, b in leaves[i + 1:]:
            overlap_w = min(a[2], b[2]) - max(a[0], b[0])
            overlap_h = min(a[3], b[3]) - max(a[1], b[1])
            if overlap_h > 2 and overlap_w > 4:
                overlaps.append((text_a[:12], text_b[:12]))
    has_dup_anchor = bool(duplicates & MEASURE_ANCHOR_TAGS)
    return {
        "overlapCount": float(len(overlaps)),
        "checkedNodes": float(len(leaves)),
        "pass": bool(leaves) and not overlaps and not has_dup_anchor,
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
            detail += "；请确认锚点存在且未重复、--density-dpi 有效"
        return bool(r["pass"]), label, detail
    if expect == "fifteen-today-padding":
        r = measure_today_padding_from_bounds(xml_text, density_dpi or 0)
        label = "uiautomator 今日胶囊四向内边距 ≥11.5dp"
        detail = (
            f"左 {r['leftDp']:.2f} / 上 {r['topDp']:.2f} / 右 {r['rightDp']:.2f} / 下 {r['bottomDp']:.2f}dp"
        )
        if not r["pass"]:
            detail += "（须尺寸非退化、内边距达标且锚点未重复）"
        return bool(r["pass"]), label, detail
    r = measure_text_overlap_from_bounds(xml_text)
    label = "uiautomator 叶子文本两两不重叠（交集高 ≤2px 或宽 ≤4px）"
    if int(r["checkedNodes"]) == 0:
        detail = "未找到可检查叶子文本节点（至少需 1 个 text 非空的叶子 <node>）"
    else:
        detail = f"重叠对 {int(r['overlapCount'])}，检查叶子文本 {int(r['checkedNodes'])} 个"
    return bool(r["pass"]), label, detail


def main() -> int:
    parser = argparse.ArgumentParser(
        description="支持非隔行 8-bit RGB/RGBA/灰度 PNG 截图检查与显式 --expect 的 uiautomator bounds 测量",
    )
    parser.add_argument("--screenshot", type=str, default="", help="8-bit RGB/RGBA/灰度非隔行 PNG 路径")
    parser.add_argument("--bounds", type=str, default="", help="uiautomator dump XML 路径（须配显式 bounds 类 --expect）")
    parser.add_argument("--density-dpi", type=int, default=None, help="设备密度 dpi，用于 px 转 dp")
    parser.add_argument(
        "--expect",
        type=str,
        default="",
        choices=[*SCREENSHOT_EXPECTS, *BOUNDS_EXPECTS],
        help=(
            "bounds 类 expect 只跑对应 bounds 检查且必须提供有效 --bounds；"
            "截图类 expect（home/fifteen/any）只跑截图检查且必须提供 --screenshot；"
            "传 --bounds 时禁止省略 --expect；单独传 --screenshot 省略 --expect 时沿用旧默认 home"
        ),
    )
    parser.add_argument("--require-measurement", action="store_true")
    args = parser.parse_args()

    checks: list[tuple[bool, str, str]] = []
    checks += check_layout_tokens()
    selected_input_ok = False

    if args.expect in BOUNDS_EXPECTS:
        if not args.bounds:
            checks.append((
                False,
                "bounds 测量缺少 --bounds 输入",
                f"--expect {args.expect} 必须显式提供有效 uiautomator --bounds XML，--screenshot 不能替代",
            ))
        else:
            b = pathlib.Path(args.bounds)
            xml_text: str | None = None
            if not b.is_file():
                checks.append((False, "bounds XML 文件存在且为 uiautomator", f"文件不存在: {b}"))
            else:
                try:
                    xml_text = b.read_text(encoding="utf-8-sig")
                except Exception as exc:  # noqa: BLE001
                    checks.append((False, "bounds XML 为有效 uiautomator（hierarchy 且含 node）", f"{b} 读取失败: {exc!r}"))
            if xml_text is not None:
                if _parse_uiautomator(xml_text) is None:
                    checks.append((
                        False,
                        "bounds XML 为有效 uiautomator（hierarchy 且含 node）",
                        f"{b}：根标签须为 hierarchy 且至少包含 1 个 <node>",
                    ))
                else:
                    selected_input_ok = True
                    checks.append(run_bounds_check(xml_text, args.expect, args.density_dpi))

    elif args.expect in SCREENSHOT_EXPECTS:
        if not args.screenshot:
            checks.append((
                False,
                "截图检查缺少 --screenshot 输入",
                f"--expect {args.expect} 属于截图类检查，必须提供有效的 --screenshot PNG",
            ))
        else:
            p = pathlib.Path(args.screenshot)
            if not p.is_file():
                checks.append((False, "截图文件存在", str(p)))
            else:
                screenshot_results = measure_screenshot(p, args.expect)
                selected_input_ok = bool(screenshot_results and screenshot_results[0][0])
                checks += screenshot_results

    else:
        if args.bounds:
            checks.append((
                False,
                "--bounds 必须显式指定 --expect",
                "--bounds 不可省略 --expect 或隐式默认 non-overlap；请显式指定 bottom-gap / fifteen-today-padding / non-overlap / text-overlap",
            ))
        elif args.screenshot:
            p = pathlib.Path(args.screenshot)
            if not p.is_file():
                checks.append((False, "截图文件存在", str(p)))
            else:
                screenshot_results = measure_screenshot(p, "home")
                selected_input_ok = bool(screenshot_results and screenshot_results[0][0])
                checks += screenshot_results

    if args.require_measurement and not selected_input_ok:
        checks.append((
            False,
            "真实测量输入（--bounds 或 --screenshot）有效",
            "所选 --expect 对应的 --bounds 或 --screenshot 缺失、不可读或格式无效",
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
