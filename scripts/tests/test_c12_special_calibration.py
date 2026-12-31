from __future__ import annotations

import csv
import json
import math
import pathlib
import subprocess
import sys
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "scripts"))

CATALOG = ROOT / "core/data/src/main/assets/offline/catalog_special_v11.json"
REPORT = ROOT / "data/processed/climate_backtest_report.json"
MANIFEST = ROOT / "data/sources_manifest.csv"

WATCH_IDS = {
    "bh_m87", "quasar_3c273", "sgr_1806_20", "sgr_j1935_2154", "nova_rs_ophiuchi",
    "nova_t_coronae_borealis", "sn1987a", "crab_nebula", "cas_a", "tycho_snr",
    "sn1006", "kepler_snr", "crab_pulsar", "milky_way", "vela_pulsar",
}
ZERO_SWING_IDS = WATCH_IDS | {"bh_sgr_a"}
EXPECTED_PERIODS = {
    "bh_ss433": (3897.6, 0.1, "PRECESSION"),
    "bh_v404_cyg": (155.35, 0.2, "ORBIT"),
    "bh_cyg_x1": (134.40, 0.05, "ORBIT"),
    "bh_grs1915": (812.4, 2.0, "ORBIT"),
    "titan": (382.69, 0.1, "SOLAR_DAY"),
    "io": (42.46, 0.05, "ORBIT"),
    "enceladus": (32.89, 0.05, "ORBIT"),
    "europa": (85.23, 0.05, "ORBIT"),
    "triton": (141.04, 0.05, "ORBIT"),
    "kelt_9b": (35.547, 0.05, "ORBIT"),
    "wasp_76b": (43.44, 0.05, "ORBIT"),
    "cancri_55_e": (17.68, 0.05, "ORBIT"),
    "k2_141b": (6.728, 0.02, "ORBIT"),
    "ceres": (9.07, 0.05, "SOLAR_DAY"),
}


def poisson_at_least_once(rate_per_day: float, window_hours: float) -> float | None:
    if not math.isfinite(rate_per_day) or not math.isfinite(window_hours):
        return None
    if rate_per_day < 0.0 or window_hours < 0.0:
        return None
    return 1.0 - math.exp(-rate_per_day * window_hours / 24.0)


def probability_window(spec: dict | None, hours: float) -> int | None:
    if not spec or not spec.get("calibrated") or spec.get("mode") != "POISSON":
        return None
    if not str(spec.get("referenceUrl") or "").startswith("https://"):
        return None
    if not math.isfinite(hours) or hours < 0.0:
        return None
    low, high = spec.get("ratePerDayMin"), spec.get("ratePerDayMax")
    if low is None or high is None or low < 0.0 or high < low:
        return None
    prob = poisson_at_least_once((low + high) / 2.0, hours)
    if prob is None:
        return None
    return max(0, min(100, int(round(prob * 100.0))))


class C12SpecialCalibrationTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.catalog = json.loads(CATALOG.read_text(encoding="utf-8"))
        cls.specs = {b["bodyId"]: b.get("specialSpec") or {} for b in cls.catalog["bodies"]}

    def test_catalog_has_41_bodies_with_special_spec(self):
        self.assertEqual(53, len(self.specs))
        required = {
            "pattern", "baseTempK", "swingK", "periodHours", "phaseOffset", "forecastKind",
            "windText", "pillText", "pillKind", "periodKind", "orbitPeriodHours",
            "precessionPeriodHours", "eventRate",
        }
        for bid, spec in self.specs.items():
            self.assertTrue(required.issubset(spec.keys()), f"{bid} 缺字段: {required - set(spec.keys())}")
            self.assertIn(spec["periodKind"], {"ORBIT", "SOLAR_DAY", "PRECESSION", "NONE"})
            self.assertGreater(spec["periodHours"], 0.0)

    def test_periods_match_verified_evidence(self):
        for bid, (expected, tol, kind) in EXPECTED_PERIODS.items():
            spec = self.specs[bid]
            self.assertAlmostEqual(expected, spec["periodHours"], delta=tol, msg=bid)
            self.assertEqual(kind, spec["periodKind"], bid)
        ss = self.specs["bh_ss433"]
        self.assertAlmostEqual(313.92, ss["orbitPeriodHours"], delta=0.1)
        self.assertAlmostEqual(3897.6, ss["precessionPeriodHours"], delta=0.1)
        self.assertTrue(11.5 <= ss["periodHours"] / ss["orbitPeriodHours"] <= 13.5)
        for bid in ("sn1987a", "cas_a", "tycho_snr", "sn1006", "kepler_snr", "milky_way", "quasar_3c273"):
            self.assertEqual("NONE", self.specs[bid]["periodKind"], bid)
            self.assertAlmostEqual(24.0, self.specs[bid]["periodHours"], places=3)

    def test_swing_removed_for_unsubstantiated_cycles(self):
        for bid in ZERO_SWING_IDS:
            self.assertEqual(0.0, self.specs[bid]["swingK"], bid)
        for bid in ("titan", "io", "kelt_9b", "wasp_76b", "cancri_55_e", "k2_141b", "bh_ss433", "bh_v404_cyg"):
            self.assertGreater(self.specs[bid]["swingK"], 0.0, bid)

    def test_event_rates_only_sgr_a_calibrated(self):
        calibrated = [bid for bid, spec in self.specs.items() if (spec.get("eventRate") or {}).get("calibrated")]
        self.assertEqual(["bh_sgr_a"], calibrated)
        sgr = self.specs["bh_sgr_a"]["eventRate"]
        self.assertEqual("POISSON", sgr["mode"])
        self.assertEqual(1.0, sgr["ratePerDayMin"])
        self.assertEqual(2.0, sgr["ratePerDayMax"])
        self.assertEqual("https://arxiv.org/abs/2307.11821", sgr["referenceUrl"])
        self.assertEqual(78, probability_window(sgr, 24.0))
        self.assertEqual(6, probability_window(sgr, 1.0))
        p1, p24, p168 = (probability_window(sgr, h) for h in (1.0, 24.0, 168.0))
        self.assertTrue(0 <= p1 <= p24 <= p168 <= 100)
        watch = {bid for bid, spec in self.specs.items() if (spec.get("eventRate") or {}).get("mode") == "WATCH"}
        self.assertEqual(WATCH_IDS, watch)
        for bid in watch:
            rate = self.specs[bid]["eventRate"]
            self.assertFalse(rate["calibrated"], bid)
            self.assertIsNone(rate["ratePerDayMin"], bid)
            self.assertIsNone(rate["ratePerDayMax"], bid)
            for hours in (1.0, 24.0, 168.0):
                self.assertIsNone(probability_window(rate, hours), f"{bid}@{hours}h")
        for bid, spec in self.specs.items():
            if bid in WATCH_IDS or bid == "bh_sgr_a":
                continue
            self.assertIsNone(spec.get("eventRate"), bid)

    def test_reference_urls_registered_in_manifest(self):
        urls = set()
        with MANIFEST.open(encoding="utf-8-sig", newline="") as handle:
            for row in csv.DictReader(handle):
                if row.get("url"):
                    urls.add(row["url"])
        for bid, spec in self.specs.items():
            url = (spec.get("eventRate") or {}).get("referenceUrl") or ""
            if url:
                self.assertTrue(url.startswith("https://"), bid)
                self.assertIn(url, urls, f"{bid} 来源未登记: {url}")
        for url in (
            "https://arxiv.org/abs/2307.11821",
            "https://arxiv.org/abs/astro-ph/0512190",
            "https://doi.org/10.1038/355614a0",
            "https://nssdc.gsfc.nasa.gov/planetary/factsheet/saturniansatfact.html",
            "https://www.nasa.gov/solar-system/the-fact-and-fiction-of-martian-dust-storms/",
        ):
            self.assertIn(url, urls)

    def test_backtest_report_schema_1_2_special_cases_all_pass(self):
        report = json.loads(REPORT.read_text(encoding="utf-8"))
        self.assertEqual("1.2", report["schema_version"])
        self.assertTrue({"mars", "moon", "mercury", "venus", "giant_planets", "sun", "exoplanets"}.issubset(report["cases"].keys()))
        cases = report["special_cases"]
        self.assertGreaterEqual(len(cases), 15)
        failed = [c["id"] for c in cases if not c["passed"]]
        self.assertEqual([], failed)
        for case in cases:
            if case["kind"] in ("period", "probability"):
                self.assertTrue(case["sourceUrl"].startswith("https://"), case["id"])
        ids = {c["id"] for c in cases}
        self.assertIn("bh_ss433:precession_orbit_separation", ids)
        self.assertIn("bh_sgr_a:poisson_24h", ids)

    def test_generator_check_is_idempotent(self):
        proc = subprocess.run(
            [sys.executable, str(ROOT / "scripts/build_special_catalog.py"), "--check"],
            capture_output=True, text=True, encoding="utf-8", errors="replace",
        )
        self.assertEqual(0, proc.returncode, proc.stdout + proc.stderr)


if __name__ == "__main__":
    unittest.main()
