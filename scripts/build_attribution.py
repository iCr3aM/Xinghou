#!/usr/bin/env python3
"""生成设置页分组署名资源（feature/settings/src/main/res/raw/attribution.txt）。

三段头：
[REQUIRED] 9 条 CC BY 场景素材（含作者、版本、许可 URL 与修改说明）+ 1 条字体许可
[PUBLIC]   17 条公有领域素材明细
[OTHER]    气候与天体基础资料汇总（≤2 行）

支持 --check：重新生成并与磁盘文件逐字节比较，同时执行分组数量与格式自检。
"""
from __future__ import annotations

import csv
import json
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
OUT = ROOT / "feature/settings/src/main/res/raw/attribution.txt"
SCENE_MANIFEST = ROOT / "core/data/src/main/assets/offline/scenes/manifest.json"
SOURCES = ROOT / "data/sources_manifest.csv"
OFL_FILE = ROOT / "app/src/main/assets/licenses/SarasaGothic-OFL.txt"
MODIFICATION_NOTE = "已裁切、调色与压缩"
FONT_LINE = "界面字体 Sarasa UI SC（SIL Open Font License 1.1）：字体文件经子集化处理，随包附许可证。"
OTHER_LINES = [
    "气候数据：星候离线气候数据 v2.0",
    "基础资料：NASA、JPL、USGS、IAU、PDS、ESA 公开资料，版权归原机构",
]


def classify(license_name: str) -> str:
    lowered = license_name.lower()
    if license_name.upper().startswith("CC BY"):
        return "required"
    if "public domain" in lowered or "cc0" in lowered or "nasa" in lowered or "esa" in lowered:
        return "public"
    return "other"


def build_text() -> tuple[str, list[str]]:
    problems: list[str] = []
    if not SCENE_MANIFEST.is_file():
        problems.append("缺少场景 manifest")
        return "", problems
    manifest = json.loads(SCENE_MANIFEST.read_text(encoding="utf-8-sig"))
    plates = manifest.get("plates", [])
    required: list[str] = []
    public: list[str] = []
    other: list[str] = []
    for plate in plates:
        pid = plate.get("id", "")
        source = plate.get("source", {})
        credit = str(source.get("credit", "")).strip()
        license_name = str(source.get("license", "")).strip()
        license_url = str(source.get("licenseUrl", "")).strip()
        source_url = str(source.get("url", "")).strip()
        bucket = classify(license_name)
        if bucket == "required":
            version = license_name.replace("CC BY", "").strip()
            expected_prefix = f"https://creativecommons.org/licenses/by/{version}/"
            if not license_url.startswith(expected_prefix):
                problems.append(f"{pid} 许可 URL 与版本不一致: {license_name} / {license_url}")
            required.append(f"{pid}（{credit}，{license_name}）：{MODIFICATION_NOTE}；许可 {license_url}")
        elif bucket == "public":
            suffix = f"：来源 {source_url}" if source_url else ""
            public.append(f"{pid}（{credit}，{license_name}）{suffix}")
        else:
            other.append(f"{pid}（{credit}，{license_name}）")
    if not OFL_FILE.is_file():
        problems.append("缺少字体 OFL 许可文件")
    required.append(FONT_LINE)
    lines = ["[REQUIRED]", *required, "[PUBLIC]", *public, "[OTHER]", *OTHER_LINES, *other]
    if len(required) != 10:
        problems.append(f"REQUIRED 应为 10 行（9 CC BY + 字体），实际 {len(required)}")
    if len(public) != 17:
        problems.append(f"PUBLIC 应为 17 行，实际 {len(public)}")
    if len(other) != 0:
        problems.append(f"OTHER 场景分类异常：{other}")
    if len(OTHER_LINES) > 2:
        problems.append("OTHER 汇总行应 ≤2")
    cc_by = [line for line in required if "CC BY" in line]
    if len(cc_by) != 9:
        problems.append(f"CC BY 行应为 9，实际 {len(cc_by)}")
    for line in cc_by:
        if "http" not in line or "已" not in line:
            problems.append(f"CC BY 行缺少许可 URL 或修改说明: {line[:30]}")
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
