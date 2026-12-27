#!/usr/bin/env python3
"""生成并校验环境折算字段：重力、太阳日/自转周期、通信时延单程范围。

事实数据全部来自本地已归档的 NASA NSSDC Fact Sheet 快照（data/raw/nasa_factsheets）、
data/processed/planets_reference.json 与公开卫星/系外行星页面 URL；结果写入
data/reference/environment_fields_v1.json，并由 apply_environment_fields() 合并进
catalog_v10.json 与 catalog_special_v11.json（两份生成脚本主流程也会调用）。

用法：
  python scripts/build_environment_fields.py          # 生成参考 JSON 并合并两份目录
  python scripts/build_environment_fields.py --check  # 仅校验参考 JSON 与两份目录一致
"""
from __future__ import annotations

import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
REFERENCE = ROOT / "data/reference/environment_fields_v1.json"
PLANETS_REF = ROOT / "data/processed/planets_reference.json"
FACTSHEETS = ROOT / "data/raw/nasa_factsheets"
CATALOGS = [
    ROOT / "core/data/src/main/assets/offline/catalog_v10.json",
    ROOT / "core/data/src/main/assets/offline/catalog_special_v11.json",
]

AU_KM = 149597870.7
C_KM_S = 299792.458
G0 = 9.80665
JULIAN_YEAR_SECONDS = 31557600.0
EARTH_A = 1.000001
EARTH_E = 0.0167
NASA_NA = "https://nssdc.gsfc.nasa.gov/planetary/factsheet"
JPL_SAT_PHYS = "https://ssd.jpl.nasa.gov/sats/phys_par/"
JPL_SAT_ELEM = "https://ssd.jpl.nasa.gov/sats/elem/"
EXO_ARCHIVE = "https://exoplanetarchive.ipac.caltech.edu/"
ENV_KEYS = (
    "surfaceGravityMps2", "solarDayHours", "siderealRotationHours", "distanceLy",
    "commDelayOneWaySecondsMin", "commDelayOneWaySecondsMax",
)


def _strip(text: str) -> str:
    return re.sub(r"\s+", " ", re.sub(r"<[^>]+>", " ", text)).strip()


def parse_factsheet(name: str) -> dict[str, float]:
    """解析本地 NASA Fact Sheet 表格：标签行下一行取第一个数字。"""
    path = FACTSHEETS / f"{name}fact.html"
    lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
    labels = {
        "surface gravity": "gravity",
        "gravity (mean, 1 bar)": "gravity",
        "orbit eccentricity": "eccentricity",
        "perigee": "perigee_mkm",
        "apogee": "apogee_mkm",
        "semimajor axis": "semimajor_axis_au",
    }
    out: dict[str, float] = {}
    for i, line in enumerate(lines):
        text = _strip(line)
        lowered = text.lower()
        for label, key in labels.items():
            if key in out or not lowered.startswith(label):
                continue
            # 去掉括号内单位后再找数值；同一行没有则读下一行
            remainder = re.sub(r"\([^)]*\)", " ", text[len(label):])
            nums = re.findall(r"[-+]?\d[\d,]*\.?\d*", remainder)
            if not nums and i + 1 < len(lines):
                nums = re.findall(r"[-+]?\d[\d,]*\.?\d*", _strip(lines[i + 1]))
            if nums:
                out[key] = float(nums[0].replace(",", ""))
    return out


def orbit_delay_seconds(target_a: float, target_e: float) -> tuple[float, float]:
    r_min = target_a * (1 - target_e)
    r_max = target_a * (1 + target_e)
    e_min = EARTH_A * (1 - EARTH_E)
    e_max = EARTH_A * (1 + EARTH_E)
    d_min = max(0.0, r_min - e_max, e_min - r_max)
    d_max = r_max + e_max
    return round(d_min * AU_KM / C_KM_S, 1), round(d_max * AU_KM / C_KM_S, 1)


def field(value: float, source_url: str) -> dict:
    return {"value": value, "sourceUrl": source_url}


def build_reference() -> dict:
    planets = {b["id"]: b for b in json.loads(PLANETS_REF.read_text(encoding="utf-8-sig"))["bodies"]}
    parent_records: dict[str, dict] = {}
    for body_id in ("mercury", "venus", "earth", "moon", "mars", "jupiter", "saturn", "uranus", "neptune", "pluto"):
        ref = planets[body_id]
        facts = parse_factsheet(body_id)
        page = f"{NASA_NA}/{body_id}fact.html"
        gravity = G0 if body_id == "earth" else facts["gravity"]
        fields = {
            "surfaceGravityMps2": field(gravity, page),
            "solarDayHours": field(ref["solar_day_hours"], page),
            "siderealRotationHours": field(abs(ref["sidereal_rotation_hours"]), page),
        }
        if body_id == "earth":
            fields["surfaceGravityMps2"]["note"] = "标准重力 g0=9.80665 m/s²（NASA 页面给出赤道 9.780 / 极点 9.832 / 平均 9.820）"
        if body_id == "moon":
            perigee_km = facts["perigee_mkm"] * 1_000_000.0
            apogee_km = facts["apogee_mkm"] * 1_000_000.0
            low, high = round(perigee_km / C_KM_S, 1), round(apogee_km / C_KM_S, 1)
            fields["commDelayOneWaySeconds"] = {
                "min": low,
                "max": high,
                "method": "lunar_distance",
                "params": {"perigeeKm": perigee_km, "apogeeKm": apogee_km, "speedOfLightKmS": C_KM_S},
                "sourceUrl": page,
            }
        elif body_id != "earth":
            low, high = orbit_delay_seconds(ref["semimajor_axis_au"], facts["eccentricity"])
            fields["commDelayOneWaySeconds"] = {
                "min": low,
                "max": high,
                "method": "orbit_geometry",
                "params": {
                    "targetSemimajorAxisAu": ref["semimajor_axis_au"],
                    "targetEccentricity": facts["eccentricity"],
                    "earthSemimajorAxisAu": EARTH_A,
                    "earthEccentricity": EARTH_E,
                    "auKm": AU_KM,
                    "speedOfLightKmS": C_KM_S,
                },
                "sourceUrl": page,
            }
        parent_records[body_id] = {"fields": fields}

    sun_low, sun_high = orbit_delay_seconds(0.0, 0.0)
    parent_records["sun"] = {
        "fields": {
            "surfaceGravityMps2": field(274.0, f"{NASA_NA}/sunfact.html"),
            "siderealRotationHours": field(round(25.38 * 24.0, 2), f"{NASA_NA}/sunfact.html"),
            "commDelayOneWaySeconds": {
                "min": sun_low,
                "max": sun_high,
                "method": "orbit_geometry",
                "params": {
                    "targetSemimajorAxisAu": 0.0,
                    "targetEccentricity": 0.0,
                    "earthSemimajorAxisAu": EARTH_A,
                    "earthEccentricity": EARTH_E,
                    "auKm": AU_KM,
                    "speedOfLightKmS": C_KM_S,
                },
                "sourceUrl": f"{NASA_NA}/sunfact.html",
            },
        }
    }

    body_records: dict[str, dict] = {}
    moons = {
        "titan": (15.945, 1.352),
        "io": (1.769, 1.796),
        "enceladus": (1.370, 0.113),
        "europa": (3.551, 1.315),
        "triton": (5.877, 0.779),
    }
    for bid, (period_days, gravity) in moons.items():
        hours = round(period_days * 24.0, 3)
        body_records[bid] = {
            "fields": {
                "solarDayHours": field(hours, JPL_SAT_ELEM),
                "siderealRotationHours": field(hours, JPL_SAT_ELEM),
                "surfaceGravityMps2": field(gravity, JPL_SAT_PHYS),
            }
        }
    exoplanets = {
        "wasp_76b": 1.81,
        "cancri_55_e": 0.7365,
        "kelt_9b": 1.481,
        "k2_141b": 0.2803244,
    }
    for bid, period_days in exoplanets.items():
        hours = round(period_days * 24.0, 3)
        body_records[bid] = {
            "fields": {
                "solarDayHours": field(hours, EXO_ARCHIVE),
                "siderealRotationHours": field(hours, EXO_ARCHIVE),
            }
        }
    return {
        "schema_version": "1.0",
        "notes": [
            "重力与轨道偏心率由 scripts/build_environment_fields.py 从本地 NASA NSSDC Fact Sheet 快照解析。",
            "太阳日为行星/卫星相对太阳的昼夜周期；潮汐锁定卫星的太阳日等于公转周期。",
            "通信时延单程范围按半长轴与偏心率给出几何上下界（AU=149597870.7 km，光速=299792.458 km/s），月球按近/远地点距离。",
            "特殊天体距离 distanceLy 在缺少已核验来源链接时保持 null（环境折算对应组隐藏）。",
        ],
        "constants": {
            "standardGravityMps2": G0,
            "auKm": AU_KM,
            "speedOfLightKmS": C_KM_S,
            "julianYearSeconds": JULIAN_YEAR_SECONDS,
            "earthSemimajorAxisAu": EARTH_A,
            "earthEccentricity": EARTH_E,
        },
        "parentRecords": parent_records,
        "bodyRecords": body_records,
    }


def comm_range(record: dict | None) -> tuple[float | None, float | None]:
    if not record:
        return None, None
    comm = record["fields"].get("commDelayOneWaySeconds")
    if not comm:
        return None, None
    return comm["min"], comm["max"]


def expected_fields(record: dict | None) -> dict[str, object]:
    out = {key: None for key in ENV_KEYS}
    if not record:
        return out
    fields = record["fields"]
    for key in ("surfaceGravityMps2", "solarDayHours", "siderealRotationHours", "distanceLy"):
        if key in fields:
            out[key] = fields[key]["value"]
    low, high = comm_range(record)
    out["commDelayOneWaySecondsMin"] = low
    out["commDelayOneWaySecondsMax"] = high
    return out


def apply_environment_fields(catalog: dict, reference: dict | None = None) -> dict:
    ref = reference or build_reference()
    parents = ref["parentRecords"]
    bodies_ref = ref["bodyRecords"]
    for body in catalog.get("bodies", []):
        record = bodies_ref.get(body.get("bodyId")) or parents.get(body.get("parentBodyId"))
        values = expected_fields(record)
        for key in ENV_KEYS:
            body[key] = values[key]
    return catalog


def dump_like(original_text: str, data: dict) -> str:
    indent = 1 if '\n "schemaVersion"' in original_text else 2
    text = json.dumps(data, ensure_ascii=False, indent=indent)
    return text + ("\n" if original_text.endswith("\n") else "")


def main() -> int:
    check_only = "--check" in sys.argv[1:]
    reference = build_reference()
    reference_text = json.dumps(reference, ensure_ascii=False, indent=2) + "\n"
    if check_only:
        problems: list[str] = []
        if not REFERENCE.is_file():
            problems.append("缺少 data/reference/environment_fields_v1.json")
        else:
            disk = json.loads(REFERENCE.read_text(encoding="utf-8"))
            if disk != reference:
                problems.append("environment_fields_v1.json 与重算结果不一致")
        for path in CATALOGS:
            original_text = path.read_text(encoding="utf-8")
            data = json.loads(original_text)
            for body in data.get("bodies", []):
                record = reference["bodyRecords"].get(body.get("bodyId")) or reference["parentRecords"].get(body.get("parentBodyId"))
                expected = expected_fields(record)
                for key in ENV_KEYS:
                    if body.get(key) != expected[key] or key not in body:
                        problems.append(f"{path.name}:{body.get('bodyId')}.{key}={body.get(key)!r} 期望 {expected[key]!r}")
                        break
        if problems:
            print("environment fields --check failed:")
            for problem in problems[:10]:
                print("  -", problem)
            return 1
        print("environment fields --check OK")
        return 0
    REFERENCE.parent.mkdir(parents=True, exist_ok=True)
    REFERENCE.write_text(reference_text, encoding="utf-8")
    for path in CATALOGS:
        original_text = path.read_text(encoding="utf-8")
        data = apply_environment_fields(json.loads(original_text), reference)
        path.write_text(dump_like(original_text, data), encoding="utf-8")
    print(f"wrote {REFERENCE.relative_to(ROOT)} and enriched {len(CATALOGS)} catalogs")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
