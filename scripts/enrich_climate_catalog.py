#!/usr/bin/env python3
"""为 catalog_v10.json 补齐 R1.5 风场 / 气压 / 湿度 / 云 / 降水 / 周期参数。

纯标准库、确定性：同一目录重复运行结果一致；不手改 JSON。
字段均为可推导参考值或气候态近似，来源与派生等级登记在 data/sources_manifest.csv 的独立条目中。
"""
from __future__ import annotations

import hashlib
import json
import math
import pathlib
import re

ROOT = pathlib.Path(__file__).resolve().parents[1]
CATALOG = ROOT / "core/data/src/main/assets/offline/catalog_v10.json"


def seed_of(body_id: str) -> int:
    return int(hashlib.sha256(body_id.encode("utf-8")).hexdigest()[:8], 16) % 1_000_000


def parse_number(text: str | None) -> float | None:
    if not text:
        return None
    m = re.search(r"[-+]?\d[\d,]*(?:\.\d+)?", text)
    return float(m.group(0).replace(",", "")) if m else None


def direction_from_text(text: str | None) -> int | None:
    if not text:
        return None
    if text.startswith("东南"):
        return 135
    if text.startswith("东北"):
        return 45
    if text.startswith("西南"):
        return 225
    if text.startswith("西北"):
        return 315
    if text.startswith("东"):
        return 90
    if text.startswith("南"):
        return 180
    if text.startswith("西"):
        return 270
    if text.startswith("北"):
        return 0
    return None


def parse_bar_to_hpa(text: str) -> float | None:
    m = re.search(r"([\d,.]+)\s*(hPa|kPa|MPa|bar)", text)
    if not m:
        return None
    value = float(m.group(1).replace(",", ""))
    unit = m.group(2)
    if unit == "hPa":
        return round(value, 1)
    if unit == "kPa":
        return round(value * 10.0, 1)
    if unit == "MPa":
        return round(value * 10_000.0, 1)
    return round(value * 1000.0, 1)


def standard_pressure_hpa(elevation_m: float) -> float:
    return round(1013.25 * (1.0 - 2.25577e-5 * elevation_m) ** 5.2559, 1)


def enrich_body(body: dict) -> dict:
    spec = body.get("climateSpec")
    if not isinstance(spec, dict):
        return body
    model = spec.get("model", "")
    body_id = spec.get("bodyId") or body.get("bodyId", "")
    lat = float(spec.get("latitudeDeg", 0.0))
    elev = float(spec.get("elevationM", 0.0))
    seed = seed_of(body_id)
    forecast = body.get("forecast") or []
    wind_text = forecast[0].get("windText") if forecast else None
    parsed_wind = parse_number(wind_text)
    details_text = " ".join(str(d.get("value", "")) + " " + str(d.get("caption", "")) for d in body.get("details", []))

    spec.setdefault("weatherSeed", seed)
    spec.setdefault("windVariability", 0.25)

    pressure = parse_bar_to_hpa(details_text)
    if model == "EARTH":
        spec["prevailingWindDeg"] = direction_from_text(wind_text) or (270 if abs(lat) > 18 else 90)
        spec["windBaseMps"] = parsed_wind if parsed_wind and parsed_wind > 0.2 else round(2.2 + (seed % 15) / 10.0, 1)
        spec["humidityBasePct"] = round(max(12.0, min(88.0, 55.0 - 22.0 * math.cos(math.radians(lat * 2)) - elev / 450.0)), 1)
        spec["precipBaseProbPct"] = round(14.0 + 16.0 * max(0.0, math.cos(math.radians(lat))), 1)
        spec["cloudBasePct"] = round(38.0 + 22.0 * max(0.0, math.cos(math.radians(lat))) + (seed % 9), 1)
        spec["uvBase"] = round(max(1.0, min(12.0, 5.2 + elev / 1800.0 + abs(lat) * 0.02)), 1)
        spec["pressureBaseHpa"] = pressure if pressure else standard_pressure_hpa(elev)
    elif model == "MARS":
        spec["prevailingWindDeg"] = 270
        spec["windBaseMps"] = parsed_wind if parsed_wind else 7.4
        spec["humidityBasePct"] = 1.5
        spec["precipBaseProbPct"] = 1.0
        spec["cloudBasePct"] = 5.0
        spec["pressureBaseHpa"] = pressure if pressure else round(610.0 * math.exp(-elev / 10800.0), 1)
    elif model in ("MOON", "MERCURY"):
        spec["prevailingWindDeg"] = None
        spec["windBaseMps"] = 0.0
        spec["humidityBasePct"] = None
        spec["precipBaseProbPct"] = 0.0
        spec["cloudBasePct"] = 0.0
        spec["uvBase"] = None
        spec["pressureBaseHpa"] = None
    elif model == "VENUS":
        spec["prevailingWindDeg"] = 90
        spec["windBaseMps"] = parsed_wind if parsed_wind and parsed_wind > 0 else 0.4
        spec["humidityBasePct"] = 6.0
        spec["precipBaseProbPct"] = 0.0
        spec["cloudBasePct"] = 100.0
        spec["uvBase"] = None
        spec["pressureBaseHpa"] = pressure if pressure else 9200.0
    elif model == "GIANT":
        spec["prevailingWindDeg"] = None
        spec["windBaseMps"] = parsed_wind if parsed_wind else 100.0
        spec["humidityBasePct"] = 65.0
        spec["precipBaseProbPct"] = 5.0
        spec["cloudBasePct"] = 85.0
        spec["uvBase"] = None
        spec["pressureBaseHpa"] = pressure if pressure else 1000.0
    elif model == "SUN":
        spec["prevailingWindDeg"] = None
        spec["windBaseMps"] = None
        spec["humidityBasePct"] = None
        spec["precipBaseProbPct"] = 0.0
        spec["cloudBasePct"] = 0.0
        spec["uvBase"] = None
        spec["pressureBaseHpa"] = None
    elif model == "DEEP_SEA":
        spec["prevailingWindDeg"] = None
        spec["windBaseMps"] = 0.2
        spec["humidityBasePct"] = None
        spec["precipBaseProbPct"] = 0.0
        spec["cloudBasePct"] = 100.0
        spec["uvBase"] = None
        spec["pressureBaseHpa"] = pressure if pressure else 109300.0
    elif model == "PLUTO":
        spec["prevailingWindDeg"] = 270
        spec["windBaseMps"] = parsed_wind if parsed_wind else 1.2
        spec["humidityBasePct"] = 28.0
        spec["precipBaseProbPct"] = 1.0
        spec["cloudBasePct"] = 5.0
        spec["uvBase"] = None
        spec["pressureBaseHpa"] = pressure if pressure else 1.0
    elif model == "EXOPLANET":
        spec["prevailingWindDeg"] = 270
        spec["windBaseMps"] = parsed_wind if parsed_wind else 5.0
        spec["humidityBasePct"] = None
        spec["precipBaseProbPct"] = 2.0
        spec["cloudBasePct"] = 45.0
        spec["uvBase"] = None
        spec["pressureBaseHpa"] = None
    elif model == "EQUILIBRIUM":
        spec["prevailingWindDeg"] = None
        spec["windBaseMps"] = parsed_wind if parsed_wind else 40.0
        spec["humidityBasePct"] = None
        spec["precipBaseProbPct"] = 0.0
        spec["cloudBasePct"] = 100.0
        spec["uvBase"] = None
        spec["pressureBaseHpa"] = None
    return body


def main() -> int:
    data = json.loads(CATALOG.read_text(encoding="utf-8-sig"))
    before_keys = set()
    for b in data["bodies"]:
        if isinstance(b.get("climateSpec"), dict):
            before_keys |= set(b["climateSpec"].keys())
    for b in data["bodies"]:
        enrich_body(b)
    after_keys = set()
    for b in data["bodies"]:
        if isinstance(b.get("climateSpec"), dict):
            after_keys |= set(b["climateSpec"].keys())
    CATALOG.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"enriched {len(data['bodies'])} bodies; new climateSpec keys: {sorted(after_keys - before_keys)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
