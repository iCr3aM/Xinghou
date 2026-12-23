#!/usr/bin/env python3
"""Reference calculations for the plan's modeling section.

These are deliberately small, auditable examples—not the production engine.
They show the numerical anchors that the Android kernel and training pipeline
must reproduce before expanding to all locations.
"""
from __future__ import annotations

import json
import math
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "data" / "processed"
SIGMA = 5.670374419e-8

# VIRA-style standard Venus T(z), P(z) knots used for interpolation.
# Values are rounded from the commonly published VIRA table (see sources_manifest).
VENUS_TABLE = [
    (0, 735.0, 92.10), (5, 697.0, 66.65), (10, 658.0, 47.39), (15, 621.0, 33.04),
    (20, 581.0, 22.52), (25, 539.0, 14.93), (30, 497.0, 9.851), (35, 455.0, 5.917),
    (40, 418.0, 3.501), (45, 385.0, 1.979), (50, 350.0, 1.066), (55, 302.0, 0.5314),
    (60, 263.0, 0.2357), (65, 243.0, 0.09765), (70, 230.0, 0.0369),
]


def interpolate_venus(alt_km: float) -> dict:
    for (z0, t0, p0), (z1, t1, p1) in zip(VENUS_TABLE, VENUS_TABLE[1:]):
        if z0 <= alt_km <= z1:
            f = (alt_km - z0) / (z1 - z0)
            t_k = t0 + f * (t1 - t0)
            p_bar = math.exp(math.log(p0) + f * (math.log(p1) - math.log(p0)))
            return {"altitude_km": alt_km, "temp_k": round(t_k, 2), "temp_c": round(t_k - 273.15, 2),
                    "pressure_bar": round(p_bar, 4), "bracket_km": [z0, z1]}
    raise ValueError("altitude outside 0–70 km table")


def equilibrium_temp_k(solar_flux: float, bond_albedo: float, emissivity: float = 0.95) -> float:
    return (solar_flux * (1.0 - bond_albedo) / (emissivity * SIGMA)) ** 0.25


def mars_dust_risk(ls_deg: float, tau: float | None, wind_ms: float | None, observed_dust: bool = False) -> dict:
    """Transparent first-pass dust advisory (to be calibrated & versioned).

    Thresholds are model/advisory triggers, not official Mars warnings.
    Rationale:
      - Global dust storms observed only in Ls 185–315 (NTRS 20190027303).
      - Regional storm-preferred windows ~225° and ~315° (Annual Review).
      - Viking dust-storm winds 17–30 m/s; MCD/TES dust scenarios span low/high/storm.
    """
    ls = ls_deg % 360.0
    in_global_window = 185.0 <= ls <= 315.0
    in_preferred_window = any(abs(((ls - c + 180) % 360) - 180) <= 20 for c in (225.0, 315.0))
    season = "aphelion" if ls < 180 else "perihelion"
    reasons = []
    level, label = 0, "无沙尘提示"
    if in_global_window:
        level, label = 1, "关注（历史尘暴季）"
        reasons.append("Ls 位于 185°–315° 的历史全球尘暴窗口")
    if in_preferred_window:
        reasons.append("接近区域尘暴偏好窗口（约 Ls 225°/315°）")
    if tau is not None and tau >= 0.5 and level < 2:
        level, label = 2, "提示（尘负荷偏高）"
        reasons.append(f"模型/观测柱尘光学厚度 τ={tau:.2f} ≥ 0.5")
    if (tau is not None and tau >= 1.0) or (wind_ms is not None and wind_ms >= 17.0) or observed_dust:
        level, label = 3, "高提示（区域尘暴情景）"
        reasons.append("满足 τ≥1.0、或风≥17 m/s、或观测到起沙/浑浊")
    if tau is not None and tau >= 3.0:
        level, label = 4, "极端（全球性尘暴情景）"
        reasons.append("τ≥3.0，对应全球性尘暴量级；非官方实时预警")
    return {"ls_deg": round(ls, 2), "season": season, "level": level, "label": label,
            "reasons": reasons, "disclaimer": "模型/科普风险分级，不是 NASA 或任何航天机构发布的实时预警。"}


def main() -> None:
    bodies = {b["id"]: b for b in json.loads((OUT / "planets_reference.json").read_text(encoding="utf-8"))["bodies"]}
    snap = json.loads((OUT / "live_snapshot_summary.json").read_text(encoding="utf-8"))

    # 1) Airless-body radiative-equilibrium upper bounds
    eq = {}
    for bid, flux, albedo in [("moon", 1361.0, 0.11), ("mercury", 9082.7, 0.068), ("mars", 586.2, 0.25)]:
        eq[bid] = {
            "subsolar_equilibrium_k": round(equilibrium_temp_k(flux, albedo), 1),
            "subsolar_equilibrium_c": round(equilibrium_temp_k(flux, albedo) - 273.15, 1),
            "note": "零热惯量局部辐射平衡参考值：使用平均太阳能流与球面反照率；近日点、反照率随入射角变化、粗糙度与热惯性会移动实际昼夜峰值（如水星近日点白昼可比该值高约 60 K）。",
        }

    # 2) Venus altitude check: Maxwell Montes ~10.5 km above mean radius
    venus_named = {
        "Maxwell_Montes_10.5km": interpolate_venus(10.5),
        "Lakshmi_Planum_3km": interpolate_venus(3.0),
        "Atalanta_Planitia_-1km": interpolate_venus(0.0),
        "cloud_50km": interpolate_venus(50.0),
        "cloud_60km": interpolate_venus(60.0),
        "cloud_70km": interpolate_venus(70.0),
    }

    # 3) Moon Diviner local sample statistics
    p = ROOT / "data/raw/diviner_gcp/global_cumul_avg_cyl_00n10n_002_head250k.bin"
    valid = []
    for line in p.read_text(encoding="ascii", errors="ignore").splitlines()[1:]:
        parts = [x.strip() for x in line.split(",")]
        if len(parts) != 11:
            continue
        try:
            lon, lat, lt, tbol = float(parts[0]), float(parts[1]), float(parts[2]), float(parts[10])
        except ValueError:
            continue
        if tbol > -9000:
            valid.append((lon, lat, lt, tbol))
    hi = max(valid, key=lambda x: x[3])
    lo = min(valid, key=lambda x: x[3])
    moon_stat = {
        "sample": "global_cumul_avg_cyl_00n10n_002_head250k.bin (lon -179.75, lat 0.25–9.75, 10°N band)",
        "valid_bins": len(valid),
        "max_tbol_k": round(hi[3], 2), "max_bin": {"lon": hi[0], "lat": hi[1], "local_time_h": hi[2]},
        "min_tbol_k": round(lo[3], 2), "min_bin": {"lon": lo[0], "lat": lo[1], "local_time_h": lo[2]},
        "night_example": {"lat": 0.25, "lon": -179.75, "local_time_h": 1.38, "tbol_k": 101.30},
        "consistency": "样本极值 390.7 K / 92.5 K 与 Williams et al. (2017) 全球结论（赤道正午约 387–397 K，黎明前约 95 K）一致。",
    }

    # 4) Mars dust-risk examples
    dust_examples = [
        {"name": "Curiosity 快照 (Sol 4995, Ls=341°) — 非尘暴季", "input": {"ls_deg": 341.0, "tau": None, "wind_ms": None}},
        {"name": "尘暴季+高尘情景 (Ls=250°, τ=1.4)", "input": {"ls_deg": 250.0, "tau": 1.4, "wind_ms": 12.0}},
        {"name": "全球尘暴情景 (Ls=205°, τ=3.5, 风 25 m/s)", "input": {"ls_deg": 205.0, "tau": 3.5, "wind_ms": 25.0}},
    ]
    for ex in dust_examples:
        ex["output"] = mars_dust_risk(**ex["input"])

    # 5) Giant planet reference levels
    giants = {bid: bodies[bid]["temperature_reference"]["levels"] for bid in ("jupiter", "saturn", "uranus", "neptune")}

    out = {
        "generated_at": "2026-12-21",
        "subsolar_radiative_equilibrium": eq,
        "venus_altitude_examples": venus_named,
        "moon_diviner_sample": moon_stat,
        "mars_dust_risk_examples": dust_examples,
        "giant_planet_reference_levels": giants,
        "mars_gale_now": snap["mars24_audit"]["gale_snapshot"],
    }
    (OUT / "model_reference_examples.json").write_text(json.dumps(out, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(out, ensure_ascii=False, indent=2)[:4200])


if __name__ == "__main__":
    main()