from __future__ import annotations

import csv
import json
import pathlib
import subprocess
import sys
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "scripts"))

import build_environment_fields as env  # noqa: E402

REFERENCE = ROOT / "data/reference/environment_fields_v1.json"
CATALOGS = [
    ROOT / "core/data/src/main/assets/offline/catalog_v10.json",
    ROOT / "core/data/src/main/assets/offline/catalog_special_v11.json",
]
MANIFEST = ROOT / "data/sources_manifest.csv"


def load_reference() -> dict:
    return json.loads(REFERENCE.read_text(encoding="utf-8"))


def recompute_comm(comm: dict) -> tuple[float, float]:
    method = comm["method"]
    params = comm["params"]
    if method == "orbit_geometry":
        return env.orbit_delay_seconds(params["targetSemimajorAxisAu"], params["targetEccentricity"])
    if method == "lunar_distance":
        c = params["speedOfLightKmS"]
        return round(params["perigeeKm"] / c, 1), round(params["apogeeKm"] / c, 1)
    raise AssertionError(f"未知 method: {method}")


class EnvironmentFieldsTest(unittest.TestCase):
    def test_reference_records_have_https_sources_and_recompute(self):
        data = load_reference()
        self.assertEqual(data["schema_version"], "1.0")
        records = list(data["parentRecords"].values()) + list(data["bodyRecords"].values())
        self.assertGreaterEqual(len(data["parentRecords"]), 11)
        self.assertGreaterEqual(len(data["bodyRecords"]), 8)
        urls: set[str] = set()
        for record in records:
            fields = record["fields"]
            self.assertTrue(fields, "记录 fields 不能为空")
            for key, field in fields.items():
                url = field.get("sourceUrl", "")
                self.assertTrue(url.startswith("https://"), f"{key} 缺少 https 来源: {url!r}")
                urls.add(url)
                if key == "commDelayOneWaySeconds":
                    low, high = recompute_comm(field)
                    self.assertAlmostEqual(field["min"], low, places=3)
                    self.assertAlmostEqual(field["max"], high, places=3)
                    self.assertLessEqual(field["min"], field["max"])
                else:
                    self.assertIsInstance(field.get("value"), (int, float), f"{key} 缺少数值")

        manifest_urls = set()
        with MANIFEST.open(encoding="utf-8", newline="") as handle:
            for row in csv.DictReader(handle):
                manifest_urls.add(row["url"])
        missing = sorted(url for url in urls if url not in manifest_urls)
        self.assertEqual([], missing, f"来源未登记进 sources_manifest.csv: {missing}")

    def test_key_expected_values(self):
        data = load_reference()
        parents = data["parentRecords"]
        bodies = data["bodyRecords"]
        earth = env.expected_fields(parents["earth"])
        self.assertAlmostEqual(earth["surfaceGravityMps2"], 9.80665, places=5)
        self.assertAlmostEqual(earth["solarDayHours"], 24.0, places=3)
        mars = env.expected_fields(parents["mars"])
        self.assertAlmostEqual(mars["surfaceGravityMps2"], 3.73, places=2)
        self.assertAlmostEqual(mars["solarDayHours"], 24.6597, places=3)
        self.assertLessEqual(mars["commDelayOneWaySecondsMin"], 190.0)
        self.assertGreaterEqual(mars["commDelayOneWaySecondsMax"], 1300.0)
        titan = env.expected_fields(bodies["titan"])
        self.assertAlmostEqual(titan["solarDayHours"], 382.68, places=2)
        self.assertAlmostEqual(titan["siderealRotationHours"], 382.68, places=2)
        self.assertAlmostEqual(titan["surfaceGravityMps2"], 1.352, places=3)
        kelt = env.expected_fields(bodies["kelt_9b"])
        self.assertAlmostEqual(kelt["solarDayHours"], 35.544, places=3)
        moon = env.expected_fields(parents["moon"])
        self.assertTrue(1.0 <= moon["commDelayOneWaySecondsMin"] <= 1.5)
        self.assertTrue(1.0 <= moon["commDelayOneWaySecondsMax"] <= 1.5)

    def test_catalogs_match_reference_for_all_bodies(self):
        data = load_reference()
        for path in CATALOGS:
            catalog = json.loads(path.read_text(encoding="utf-8"))
            bodies = catalog["bodies"]
            self.assertGreaterEqual(len(bodies), 30, f"{path.name} bodies 数量异常")
            for body in bodies:
                record = data["bodyRecords"].get(body.get("bodyId")) or data["parentRecords"].get(body.get("parentBodyId"))
                expected = env.expected_fields(record)
                for key in env.ENV_KEYS:
                    self.assertIn(key, body, f"{path.name}:{body.get('bodyId')} 缺少 {key}")
                    self.assertEqual(expected[key], body[key], f"{path.name}:{body.get('bodyId')}.{key}")

        special = json.loads(CATALOGS[1].read_text(encoding="utf-8"))
        by_id = {body["bodyId"]: body for body in special["bodies"]}
        self.assertEqual(35.544, by_id["kelt_9b"]["solarDayHours"])
        self.assertEqual(382.68, by_id["titan"]["solarDayHours"])
        self.assertIsNone(by_id["bh_sgr_a"]["surfaceGravityMps2"])
        self.assertIsNone(by_id["bh_sgr_a"]["solarDayHours"])
        self.assertIsNone(by_id["bh_sgr_a"]["commDelayOneWaySecondsMin"])

        main = json.loads(CATALOGS[0].read_text(encoding="utf-8"))
        earth = [body for body in main["bodies"] if body["parentBodyId"] == "earth"]
        mars = [body for body in main["bodies"] if body["parentBodyId"] == "mars"]
        self.assertTrue(earth and mars)
        for body in earth:
            self.assertEqual(9.80665, body["surfaceGravityMps2"])
            self.assertEqual(24.0, body["solarDayHours"])
            self.assertIsNone(body["commDelayOneWaySecondsMin"])
        for body in mars:
            self.assertEqual(3.73, body["surfaceGravityMps2"])
            self.assertEqual(24.6597, body["solarDayHours"])
            self.assertAlmostEqual(181.9, body["commDelayOneWaySecondsMin"], places=1)
            self.assertAlmostEqual(1338.8, body["commDelayOneWaySecondsMax"], places=1)

    def test_generator_check_passes(self):
        proc = subprocess.run(
            [sys.executable, str(ROOT / "scripts/build_environment_fields.py"), "--check"],
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
        )
        self.assertEqual(0, proc.returncode, proc.stdout + proc.stderr)


if __name__ == "__main__":
    unittest.main()
