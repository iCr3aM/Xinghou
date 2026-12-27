#!/usr/bin/env python3
"""生成设置页分组署名资源（feature/settings/src/main/res/raw/attribution.txt）。

三段头：
[REQUIRED] 字体许可 + 天气视觉素材署名（Poly Haven CC0、Skycons 公有领域、Meteocons MIT）
[PUBLIC]   0 条（保留空段以兼容解析器）
[OTHER]    气候与天体基础资料汇总（2 行）

支持 --check：重新生成并与磁盘文件逐字节比较，同时执行分组数量与格式自检。
"""
from __future__ import annotations

import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
OUT = ROOT / "feature/settings/src/main/res/raw/attribution.txt"
OFL_FILE = ROOT / "app/src/main/assets/licenses/SarasaGothic-OFL.txt"
FONT_LINE = "界面字体 Sarasa UI SC（SIL Open Font License 1.1）：字体文件经子集化处理，随包附许可证。"
WEATHER_LINES = [
    "天气云型素材：Poly Haven CC0 1.0（Greg Zaal、Jarod Guest、Sergej Majboroda），随包附许可证文本。",
    "雪花形态与运动参考：Skycons（公有领域，Dark Sky Company）、Meteocons（MIT，Copyright 2020-present Bas Milius）。",
]
OTHER_LINES = [
    "气候数据：星候离线气候数据 v2.0",
    "基础资料：NASA、JPL、USGS、IAU、PDS、ESA 公开资料，版权归原机构",
]


def build_text() -> tuple[str, list[str]]:
    problems: list[str] = []
    if not OFL_FILE.is_file():
        problems.append("缺少字体 OFL 许可文件")
    required = [FONT_LINE, *WEATHER_LINES]
    public: list[str] = []
    other = list(OTHER_LINES)
    lines = ["[REQUIRED]", *required, "[PUBLIC]", *public, "[OTHER]", *other]
    if len(required) != 3:
        problems.append(f"REQUIRED 应为 3 行（字体 + 天气视觉素材），实际 {len(required)}")
    if public:
        problems.append(f"PUBLIC 应为空，实际 {len(public)}")
    if len(other) != 2:
        problems.append(f"OTHER 应为 2 行，实际 {len(other)}")
    joined = "\n".join(lines)
    if "\u00b7" in joined:
        problems.append("输出包含禁用间隔号 U+00B7")
    return joined + "\n", problems


def main() -> int:
    args = sys.argv[1:]
    check_only = "--check" in args
    text, problems = build_text()
    if problems:
        print("attribution self-check failed:")
        for problem in problems:
            print("  -", problem)
        return 1
    if check_only:
        if not OUT.is_file():
            print("attribution.txt 不存在")
            return 1
        existing = OUT.read_text(encoding="utf-8")
        if existing != text:
            print("attribution.txt 与生成结果不一致，请运行 scripts/build_attribution.py")
            old_lines = existing.splitlines()
            new_lines = text.splitlines()
            for i in range(max(len(old_lines), len(new_lines))):
                old = old_lines[i] if i < len(old_lines) else "<缺失>"
                new = new_lines[i] if i < len(new_lines) else "<缺失>"
                if old != new:
                    print(f"  第 {i + 1} 行: 磁盘={old[:50]} / 生成={new[:50]}")
                    break
            return 1
        print("attribution --check OK")
        return 0
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(text, encoding="utf-8")
    print(f"attribution written: {len(text.splitlines())} lines -> {OUT.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
