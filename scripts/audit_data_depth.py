#!/usr/bin/env python3
"""星候 v3 数据深度审计（纯标准库，离线）。

R0 先建立基线清单；R1.5 后启用 `--strict` 作为门禁：
- 统计基础目录与特殊目录字段覆盖率；
- 校验 AQI 不伪造：目录所有 `aqiText` 必须为 null / 空；
- 校验特殊对象不伪造太阳高度、不硬编码 UTC+8；
- 校验 `WindInfo` / `AtmosphericMetrics` 等模型与引擎字段存在。
"""
from __future__ import annotations

import argparse
import collections
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
BASE = ROOT / "core/data/src/main/assets/offline/catalog_v10.json"
SPECIAL = ROOT / "core/data/src/main/assets/offline/catalog_special_v11.json"
SPECIAL_ENGINE = ROOT / "core/domain/src/main/kotlin/com/xinghou/core/domain/climate/SpecialWeatherEngine.kt"
CLIMATE_ENGINE = ROOT / "core/domain/src/main/kotlin/com/xinghou/core/domain/climate/ClimateEngine.kt"
MODEL_FILE = ROOT / "core/model/src/main/kotlin/com/xinghou/core/model/AtmosphericModels.kt"


def read(path: pathlib.Path) -> str:
    return path.read_text(encoding="utf-8-sig", errors="replace")


def inventory() -> dict:
    base = json.loads(read(BASE))
    special = json.loads(read(SPECIAL))
    base_bodies = base["bodies"]
    special_bodies = special["bodies"]
    forecast_count = sum(len(b.get("forecast", [])) for b in base_bodies)
    aqi_non_null = sum(1 for b in base_bodies for d in b.get("forecast", []) if d.get("aqiText"))
    aqi_non_null += sum(1 for b in special_bodies for d in b.get("forecast", []) if d.get("aqiText"))
    wind_text = sum(1 for b in base_bodies for d in b.get("forecast", []) if d.get("windText"))
    hourly_points = sum(len(b.get("hourly", [])) for b in base_bodies)
    return {
        "base_count": len(base_bodies),
        "special_count": len(special_bodies),
        "base_forecast_rows": forecast_count,
        "hourly_points": hourly_points,
        "wind_text_rows": wind_text,
        "aqi_non_null": aqi_non_null,
        "special_forecast_in_json": sum(1 for b in special_bodies if b.get("forecast")),
        "special_details_count": sum(len(b.get("details", [])) for b in special_bodies),
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--strict", action="store_true", help="R1.5 之后的数据深度门禁")
    args = parser.parse_args()

    checks: list[tuple[bool, str, str]] = []
    inv = inventory()
    print("=" * 72)
    print("星候 v3 数据深度审计（离线）")
    print("基线清单：" + json.dumps(inv, ensure_ascii=False))
    checks.append((inv["base_count"] == 98, "基础目录 98 处", str(inv["base_count"])))
    checks.append((inv["special_count"] >= 30, "特殊目录 ≥30 个", str(inv["special_count"])))
    checks.append((inv["hourly_points"] == 98 * 25, "基础逐时 25 点/处", str(inv["hourly_points"])))
    checks.append((inv["aqi_non_null"] == 0, "目录 AQI 不伪造（全部 null）", str(inv["aqi_non_null"])))

    special_src = read(SPECIAL_ENGINE) if SPECIAL_ENGINE.is_file() else ""
    checks.append(("hours + 8" not in special_src, "特殊对象逐时标签不再硬编码 UTC+8",
                   "已移除" if "hours + 8" not in special_src else "仍存在 hours + 8"))
    checks.append(("90.0 * sin" not in special_src and "90.0*sin" not in special_src,
                   "特殊对象不伪造太阳高度", "已移除 90*sin(2πphase)" if "90.0 * sin" not in special_src else "仍存在"))
    checks.append(("specialDetails(" not in special_src or special_src.count("specialDetails(") >= 2,
                   "specialDetails 不再为死代码", "已接入或已删除"))

    depth_ok = MODEL_FILE.is_file() and "WindInfo" in read(MODEL_FILE) and "AtmosphericMetrics" in read(MODEL_FILE)
    checks.append((depth_ok, "WindInfo / AtmosphericMetrics 模型已落地", str(MODEL_FILE.relative_to(ROOT))))
    engine_ok = False
    if CLIMATE_ENGINE.is_file() and MODEL_FILE.is_file():
        src = read(CLIMATE_ENGINE)
        engine_ok = all(k in src for k in ("WindInfo", "AtmosphericMetrics", "DayActual", "AlertInput"))
    checks.append((engine_ok, "ClimateEngine 输出结构化风场 / 大气指标 / 昨日 / 预警输入", "R1.5 深化后应为 true"))

    failed = 0
    for ok, name, detail in checks:
        fatal = ok or (not args.strict and any(k in name for k in ("模型已落地", "ClimateEngine 输出")))
        print(f"[{'PASS' if ok else ('WARN' if not args.strict and not fatal else 'FAIL')}] {name} :: {detail}")
        if not ok and not (not args.strict and not fatal):
            failed += 1
    print("-" * 72)
    print(f"总计 {len(checks)} 项，失败 {failed}（strict={args.strict}）")
    return 0 if failed == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
