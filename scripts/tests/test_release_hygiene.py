from __future__ import annotations

import os
import pathlib
import subprocess
import sys
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]


def run_python(args: list[str]) -> subprocess.CompletedProcess[str]:
    env = dict(os.environ, PYTHONIOENCODING="utf-8")
    return subprocess.run(
        [sys.executable, *args],
        cwd=ROOT,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        env=env,
        timeout=120,
    )


class ReleaseHygieneTests(unittest.TestCase):
    def test_build_auto_increments_version(self) -> None:
        props = (ROOT / "version.properties").read_text(encoding="utf-8")
        self.assertRegex(props, r"VERSION_CODE=\d+")
        self.assertRegex(props, r"VERSION_NAME=\d+\.\d+\.\d+")
        gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
        self.assertIn('rootProject.file("version.properties")', gradle)
        self.assertIn("gradle.startParameter.taskNames", gradle)
        self.assertIn('task.startsWith("assemble")', gradle)
        self.assertIn('task.startsWith("bundle")', gradle)
        self.assertIn('versionCode = versionProps.getProperty("VERSION_CODE")', gradle)
        self.assertIn('versionName = versionProps.getProperty("VERSION_NAME")', gradle)
        self.assertIn("Auto-incremented on build", gradle)

    def test_coverage_report_covers_all_catalog_scene_kinds(self) -> None:
        p = run_python(["scripts/weather_coverage_report.py"])
        self.assertEqual(p.returncode, 0, p.stdout + p.stderr)
        doc = (ROOT / "docs/superpowers/specs/2026-12-27-weather-asset-coverage.md").read_text(encoding="utf-8")
        self.assertIn("地点总数：154", doc)
        self.assertIn("天体/天体组：70", doc)
        self.assertIn("场景类型：25 类", doc)
        self.assertIn("缺失映射：无", doc)
        self.assertIn("33 / 154（21.4%）", doc)
        self.assertIn("154/154 地点有场景映射", doc)
        self.assertIn("`VENUS_CLOUD`（金星浓霾天空） | 8 |", doc)
        self.assertNotIn("日盘", doc)
        for kind in (
            "EARTH_NIGHT_CLOUD", "VENUS_CLOUD", "MARS_TWILIGHT", "TITAN", "JUPITER_BANDS",
            "SATURN_RINGS", "URANUS_BANDS", "NEPTUNE_BANDS", "EXO_HOT_JUPITER", "HOT_JUPITER",
            "EXO_SUB_NEPTUNE", "EXO_ROCKY", "LAVA_PLANET", "MOON_NIGHT", "MERCURY_SOLAR",
            "PLUTO_ICE", "ENCELADUS", "IO", "SUN_PHOTOSPHERE", "BLACK_HOLE",
            "SUPERNOVA_REMNANT", "SUPERNOVA_PROGENITOR", "MAGNETAR", "GALAXY", "DEEP_SEA",
        ):
            self.assertIn(f"`{kind}`", doc)


if __name__ == "__main__":
    unittest.main()
