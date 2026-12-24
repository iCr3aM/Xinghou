#!/usr/bin/env python3
"""构建 Sarasa UI SC 字体子集（构建期工具，运行时不依赖 fontTools）。

源字体：Sarasa UI SC（SIL OFL 1.1，上游 https://github.com/be5invis/Sarasa-Gothic ，
当前 release v1.0.44）。由于上游 SarasaUi-TTF 压缩包约 713 MiB，仓库不入库完整字体，
只入库子集后的 3 个字重（Light / Regular / SemiBold）到 core/designsystem 的 res/font。

用法（本机已安装 fonttools）：
    python scripts/build_font_subset.py --src C:\\path\\to\\SarasaUiSC-*.ttf

字符集 = 仓库源码 / 资源 / 目录 JSON 中出现的全部字符 + ASCII 可打印 + 常用符号 + GB2312 一级字（3755）。
"""
from __future__ import annotations

import argparse
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
OUT_DIR = ROOT / "core/designsystem/src/main/res/font"

WEIGHTS = [
    ("Light", "sarasa_ui_sc_light.ttf"),
    ("Regular", "sarasa_ui_sc_regular.ttf"),
    ("SemiBold", "sarasa_ui_sc_semibold.ttf"),
]

SCAN_DIRS = [
    ROOT / "app/src",
    ROOT / "core/model/src",
    ROOT / "core/domain/src/main",
    ROOT / "core/data/src",
    ROOT / "core/designsystem/src",
    ROOT / "feature/weather/src",
    ROOT / "feature/locations/src",
    ROOT / "feature/settings/src",
]

EXTRA_SYMBOLS = (
    "".join(chr(c) for c in range(0x20, 0x7F))
    + "°℃℉±×÷⁰¹²³⁴⁵⁶⁷⁸⁹⁻₀₁₂₃₄₅₆₇₈₉"
    + "≤≥≠≈∞µμΩ°′″→←↑↓↗↘↙↖•·—–…“”‘’「」『』《》〈〉、。，；：？！（）【】〔〕￥$€£%‰"
)


def gb2312_level1() -> str:
    chars = []
    for hi in range(0xB0, 0xD8):
        for lo in range(0xA1, 0xFF):
            try:
                ch = bytes([hi, lo]).decode("gb2312")
            except UnicodeDecodeError:
                continue
            chars.append(ch)
    return "".join(chars)


def collect_chars() -> set[str]:
    chars: set[str] = set(EXTRA_SYMBOLS)
    chars.update(chr(c) for c in range(0x20, 0x7F))
    chars.update(gb2312_level1())
    for base in SCAN_DIRS:
        if not base.exists():
            continue
        for p in base.rglob("*"):
            if not p.is_file():
                continue
            if "/build/" in p.as_posix():
                continue
            if p.suffix.lower() not in {".kt", ".xml", ".json"}:
                continue
            if p.stat().st_size > 2_500_000:
                continue
            try:
                chars.update(p.read_text(encoding="utf-8-sig", errors="ignore"))
            except OSError:
                continue
    return {ch for ch in chars if ord(ch) >= 0x20}


def has_feature(font_path: pathlib.Path, feature_tags: set[str]) -> dict[str, bool]:
    from fontTools.ttLib import TTFont

    result = {tag: False for tag in feature_tags}
    font = TTFont(font_path)
    try:
        if "GSUB" in font and font["GSUB"].table.FeatureList:
            tags = {fr.FeatureTag for fr in font["GSUB"].table.FeatureList.FeatureRecord}
            for tag in feature_tags:
                result[tag] = tag in tags
    finally:
        font.close()
    return result


def subset_one(src: pathlib.Path, dst: pathlib.Path, codepoints: list[int]) -> tuple[int, int]:
    from fontTools import subset

    options = subset.Options()
    options.layout_features = ["*"]
    options.name_IDs = ["*"]
    options.name_legacy = True
    options.name_languages = ["*"]
    options.notdef_outline = True
    options.recommended_glyphs = True
    options.hinting = False
    options.drop_tables += ["DSIG"]
    font = subset.load_font(str(src), options)
    try:
        subsetter = subset.Subsetter(options=options)
        subsetter.populate(unicodes=codepoints)
        subsetter.subset(font)
        subset.save_font(font, str(dst), options)
    finally:
        font.close()
    return dst.stat().st_size, len(codepoints)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--src", required=True, help="解压后的 SarasaUiSC-*.ttf 所在目录")
    args = parser.parse_args()
    src_dir = pathlib.Path(args.src)
    chars = collect_chars()
    codepoints = sorted(ord(c) for c in chars)
    OUT_DIR.mkdir(parents=True, exist_ok=True)

    total = 0
    for weight, out_name in WEIGHTS:
        src = src_dir / f"SarasaUiSC-{weight}.ttf"
        if not src.is_file():
            print(f"[FAIL] 缺少源字体 {src}", file=sys.stderr)
            return 1
        dst = OUT_DIR / out_name
        size, count = subset_one(src, dst, codepoints)
        total += size
        feats = has_feature(dst, {"tnum", "lnum"})
        print(f"[OK] {out_name}: {size / 1024:.1f} KiB, {count} codepoints, features={feats}")
    print(f"total subset size: {total / 1024:.1f} KiB ({total / (1024 * 1024):.2f} MiB)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
