#!/usr/bin/env python3
"""Mars24 solar-time audit.

Implements the equations published on NASA GISS Mars24 "Algorithm and Worked
Examples" (Allison & McEwen 2000, updated) and checks the two published worked
examples. Run: python scripts/verify_mars24.py
"""

from __future__ import annotations

import math
from datetime import datetime, timezone

PBS_TERMS = [  # (A_i deg, tau_i, phi_i deg)
    (0.0071, 2.2353, 49.409),
    (0.0057, 2.7543, 168.173),
    (0.0039, 1.1177, 191.837),
    (0.0037, 15.7866, 21.736),
    (0.0021, 2.1354, 15.704),
    (0.0020, 2.4694, 95.528),
    (0.0018, 32.8493, 49.095),
]


def mod(x: float, y: float) -> float:
    return x - y * math.floor(x / y)


def mars24(dt_utc: datetime, lat_deg: float = 0.0, lon_east_deg: float = 0.0,
           tt_minus_utc_s: float = 69.184) -> dict[str, float]:
    """Return Mars24 quantities for an aware UTC datetime.

    lat/lon are planetographic, longitude positive east. Equations C-3/C-4 in
    Mars24 use west longitude, so Lambda_W = 360 - lon_east.
    """
    if dt_utc.tzinfo is None:
        raise ValueError("dt_utc must be timezone-aware")
    jd_ut = 2440587.5 + dt_utc.timestamp() / 86400.0
    jd_tt = jd_ut + tt_minus_utc_s / 86400.0
    dt_j2000 = jd_tt - 2451545.0

    m = mod(19.3871 + 0.52402073 * dt_j2000, 360.0)
    alpha_fms = mod(270.3871 + 0.524038496 * dt_j2000, 360.0)
    pbs = sum(a * math.cos(math.radians(mod(0.985626 * dt_j2000 / tau + phi, 360.0)))
              for a, tau, phi in PBS_TERMS)
    nu_minus_m = ((10.691 + 3.0e-7 * dt_j2000) * math.sin(math.radians(m))
                  + 0.623 * math.sin(math.radians(2 * m))
                  + 0.050 * math.sin(math.radians(3 * m))
                  + 0.005 * math.sin(math.radians(4 * m))
                  + 0.0005 * math.sin(math.radians(5 * m))
                  + pbs)
    ls = mod(alpha_fms + nu_minus_m, 360.0)
    eot_deg = (2.861 * math.sin(math.radians(2 * ls))
               - 0.071 * math.sin(math.radians(4 * ls))
               + 0.002 * math.sin(math.radians(6 * ls))
               - nu_minus_m)
    mst_h = mod(24.0 * ((jd_tt - 2451549.5) / 1.0274912517 + 44796.0 - 0.0009626), 24.0)
    lon_west = mod(360.0 - lon_east_deg, 360.0)
    lmst_h = mod(mst_h - lon_west / 15.0, 24.0)
    ltst_h = mod(lmst_h + eot_deg / 15.0, 24.0)
    subsolar_lon_west = mod(mst_h * 15.0 + eot_deg + 180.0, 360.0)
    decl = math.degrees(math.asin(0.42565 * math.sin(math.radians(ls)))) + 0.25 * math.sin(math.radians(ls))
    r_au = 1.52367934 * (1.00436 - 0.09309 * math.cos(math.radians(m))
                         - 0.004336 * math.cos(math.radians(2 * m))
                         - 0.00031 * math.cos(math.radians(3 * m))
                         - 0.00003 * math.cos(math.radians(4 * m)))
    hour_angle = math.radians(mod(lon_west - subsolar_lon_west + 180.0, 360.0) - 180.0)
    phi, dec = math.radians(lat_deg), math.radians(decl)
    zenith = math.degrees(math.acos(max(-1.0, min(1.0,
        math.sin(dec) * math.sin(phi) + math.cos(dec) * math.cos(phi) * math.cos(hour_angle)))))
    azimuth = math.degrees(math.atan2(math.sin(hour_angle),
                          math.cos(phi) * math.tan(dec) - math.sin(phi) * math.cos(hour_angle))) % 360.0
    return {
        "jd_ut": jd_ut, "M_deg": m, "nu_minus_M_deg": nu_minus_m,
        "Ls_deg": ls, "EOT_deg": eot_deg, "MST_h": mst_h, "LMST_h": lmst_h,
        "LTST_h": ltst_h, "subsolar_lon_W_deg": subsolar_lon_west,
        "declination_deg": decl, "r_AU": r_au, "zenith_deg": zenith,
        "azimuth_deg": azimuth,
    }


def hms(h: float) -> str:
    h = mod(h, 24.0)
    hh = int(h)
    mm = int((h - hh) * 60)
    ss = (h - hh - mm / 60.0) * 3600
    return f"{hh:02d}:{mm:02d}:{ss:05.2f}"


def check_benchmark() -> None:
    # Worked example 1: 2000-01-06 00:00:00 UTC, lat 0, lon 0; TT-UTC=64.184 s.
    r = mars24(datetime(2000, 1, 6, 0, 0, 0, tzinfo=timezone.utc), 0.0, 0.0, 64.184)
    expect = {
        "M_deg": 21.74558, "nu_minus_M_deg": 4.44193, "Ls_deg": 277.18758,
        "EOT_deg": -5.18774, "MST_h": 23.99425, "LTST_h": 23.64840,
        "declination_deg": -25.22825, "zenith_deg": 154.26182, "azimuth_deg": 191.03905,
    }
    for key, want in expect.items():
        got = r[key]
        tol = 0.02 if key.endswith("_deg") else 0.001
        assert abs(got - want) <= tol, f"{key}: got {got}, want {want}"
    assert hms(r["MST_h"]).startswith("23:59:39"), hms(r["MST_h"])

    # Worked example 2: Spirit target, local true midnight 2004-01-03 13:46:31 UTC,
    # lat -14.640, lon 184.702 W. Expect LTST 00:00:00, azimuth ~180 deg.
    r2 = mars24(datetime(2004, 1, 3, 13, 46, 31, tzinfo=timezone.utc),
                -14.640, 360.0 - 184.702, 64.184)
    assert abs(r2["LTST_h"]) < 0.002 or abs(r2["LTST_h"] - 24.0) < 0.002, r2["LTST_h"]
    assert abs(r2["azimuth_deg"] - 180.0) < 0.2, r2["azimuth_deg"]
    print("Mars24 benchmark 1 PASS:", {k: round(r[k], 5) for k in expect})
    print("Mars24 benchmark 2 PASS: LTST", hms(r2["LTST_h"]), "azimuth", round(r2["azimuth_deg"], 3))


if __name__ == "__main__":
    check_benchmark()