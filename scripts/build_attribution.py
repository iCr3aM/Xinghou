#!/usr/bin/env python3
"""生成设置页署名资源（feature/settings/src/main/res/raw/attribution.txt）。

来源：场景 manifest、字体条目、派生数据条目与固定许可说明，避免手工维护两份。
"""
from __future__ import annotations

import csv
import json
import pathlib

ROOT = pathlib.Path(__file__).resolve().parents[1]
OUT = ROOT / "feature/settings/src/main/res/raw/attribution.txt"
SCENE_MANIFEST = ROOT / "core/data/src/main/assets/offline/scenes/manifest.json"
SOURCES = ROOT / "data/sources_manifest.csv"


def main() -> int:
    lines: list[str] = []
    if SCENE_MANIFEST.is_file():
        manifest = json.loads(SCENE_MANIFEST.read_text(encoding="utf-8-sig"))
        for plate in manifest.get("plates", []):
            source = plate.get("source", {})
            credit = source.get("credit", "").strip()
            license_name = source.get("license", "").strip()
            if credit:
                lines.append(f"场景参考 · {plate.get('id', '')}：{credit}（{license_name}）")
    with SOURCES.open(encoding="utf-8-sig", newline="") as f:
        rows = list(csv.DictReader(f))
    for row in rows:
        if row.get("category") == "font":
            lines.append("界面字体 · Sarasa UI SC（SIL OFL 1.1，Renzhi Li / Inter / Source Han Sans，子集随包分发）")
        if row.get("id") == "derived_climate_params_v3":
            lines.append("气候数据 · 星候离线气候数据 v2.0（风场、气压、湿度、可见度与降水为气候态参考值与确定性派生，非实测）")
    lines.append("基础资料 · NASA、JPL、USGS、IAU、PDS、ESA 公开资料，版权归原机构")
    lines.append("地球数据 · 内置离线气候引擎，无联网请求，不申请系统权限")
    # 去重保持顺序
    seen = set()
    uniq = [line for line in lines if not (line in seen or seen.add(line))]
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(uniq) + "\n", encoding="utf-8")
    print(f"attribution lines: {len(uniq)} -> {OUT.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
