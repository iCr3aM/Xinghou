from __future__ import annotations

import hashlib
import json
import pathlib
import unittest

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parents[2]
ASSET_DIR = ROOT / "core/weatherscene/src/main/assets/weatherscene"
MANIFEST = ASSET_DIR / "assets_manifest.json"
SOURCES = ASSET_DIR / "sources_manifest.json"
LICENSE_DIR = ROOT / "core/weatherscene/src/main/assets/licenses"


class WeatherAssetTests(unittest.TestCase):
    def test_manifest_and_licenses(self) -> None:
        self.assertTrue(MANIFEST.is_file(), "assets_manifest.json 缺失")
        data = json.loads(MANIFEST.read_text(encoding="utf-8"))
        self.assertTrue(data.get("thirdParty"), "应标记包含公开许可第三方派生资产")
        self.assertFalse(data.get("procedural"), "云型主图不再是纯程序化资产")
        self.assertEqual(data.get("generator"), "scripts/build_weather_assets.py")
        self.assertEqual(data.get("seed"), 20261227)
        banks = data.get("cloudBanks", [])
        self.assertEqual(len(banks), 3, "阴天/积雨云/薄云三张独立主图")
        self.assertEqual({b["name"] for b in banks}, {"cloud_overcast.png", "cloud_cumulonimbus.png", "cloud_thin.png"})
        for b in banks:
            self.assertEqual((b["width"], b["height"]), (1440, 810))
        self.assertEqual(data.get("sprites", {}).get("snowAtlas"), [256, 256])
        self.assertEqual(data.get("sprites", {}).get("rain"), [32, 128])
        sources = data.get("sources", [])
        self.assertEqual(len(sources), 3)
        for item in sources:
            src = item["source"]
            self.assertEqual(src["license"], "CC0-1.0")
            self.assertIn("polyhaven.com/a/", src["sourcePage"])
            self.assertTrue(src["author"])
            self.assertEqual(len(src["sourceSha256"]), 64)
        licenses = data.get("licenses", [])
        self.assertGreaterEqual(len(licenses), 3)
        for rel in licenses:
            path = ROOT / "core/weatherscene/src/main/assets" / rel
            self.assertTrue(path.is_file(), f"缺少许可文件 {rel}")
            self.assertGreater(path.stat().st_size, 100)
        poly = (LICENSE_DIR / "polyhaven_CC0.txt").read_text(encoding="utf-8")
        self.assertIn("CC0 1.0", poly)
        self.assertIn("Greg Zaal", poly)
        self.assertIn("Sergej Majboroda", poly)
        skycons = (LICENSE_DIR / "skycons_PUBLIC_DOMAIN.txt").read_text(encoding="utf-8")
        self.assertIn("Public Domain", skycons)
        self.assertIn("Skycons", skycons)
        meteocons = (LICENSE_DIR / "meteocons_MIT.txt").read_text(encoding="utf-8")
        self.assertIn("MIT License", meteocons)
        self.assertIn("Bas Milius", meteocons)

    def test_manifest_hashes_and_budgets(self) -> None:
        data = json.loads(MANIFEST.read_text(encoding="utf-8"))
        files = data["files"]
        self.assertGreaterEqual(len(files), 16)
        total = 0
        names = set()
        for item in files:
            path = ASSET_DIR / item["name"]
            self.assertTrue(path.is_file(), f"缺少资产 {item['name']}")
            raw = path.read_bytes()
            self.assertEqual(len(raw), item["bytes"], f"字节数不一致: {item['name']}")
            self.assertEqual(hashlib.sha256(raw).hexdigest(), item["sha256"], f"SHA-256 不一致: {item['name']}")
            self.assertEqual(raw[:8], b"\x89PNG\r\n\x1a\n", f"非 PNG 资产: {item['name']}")
            self.assertEqual(item["width"], int.from_bytes(raw[16:20], "big"))
            self.assertEqual(item["height"], int.from_bytes(raw[20:24], "big"))
            total += len(raw)
            names.add(item["name"])
        self.assertEqual(data["totalBytes"], total)
        self.assertLessEqual(total, 5 * 1024 * 1024, "资产总体积超出 5MB 预算")
        for required in [
            "cloud_overcast.png", "cloud_cumulonimbus.png", "cloud_thin.png",
            "snow_atlas.png", "rain_streak.png", "noise_lut.png",
            "overlay_clear.png", "overlay_overcast.png", "overlay_snow.png", "overlay_thunder.png",
            "overlay_ash.png", "overlay_so2.png", "overlay_exo_haze.png",
            "overlay_glass_rain.png", "overlay_iron_rain.png", "overlay_rock_rain.png", "overlay_methane_rain.png",
        ]:
            self.assertIn(required, names)
        self.assertNotIn("cloud_atlas.png", names)
        self.assertNotIn("cloud_bank.png", names)
        # 来源清单中的派生云图哈希与文件一致
        self.assertTrue(SOURCES.is_file())
        src_manifest = json.loads(SOURCES.read_text(encoding="utf-8"))
        outputs = {o["name"]: o for o in src_manifest.get("outputs", [])}
        self.assertEqual(set(outputs.keys()), {"cloud_overcast.png", "cloud_cumulonimbus.png", "cloud_thin.png"})
        for name, out in outputs.items():
            raw = (ASSET_DIR / name).read_bytes()
            self.assertEqual(out["sha256"], hashlib.sha256(raw).hexdigest())
            self.assertEqual(out["bytes"], len(raw))

    def test_thunder_overlay_has_branched_bolt_glow_and_soft_edges(self) -> None:
        im = Image.open(ASSET_DIR / "overlay_thunder.png").convert("RGBA")
        w, h = im.size
        self.assertEqual((w, h), (540, 960))
        px = im.load()
        bright_core = 0
        glow = 0
        for y in range(int(h * 0.14), int(h * 0.56)):
            for x in range(w):
                r, g, b, a = px[x, y]
                if a > 180 and min(r, g, b) > 200:
                    bright_core += 1
                if a > 40 and b > 120 and r > 70 and a < 250:
                    glow += 1
        self.assertGreater(bright_core, 60, "缺少清晰的闪电主干/分支白芯")
        self.assertGreater(glow, 2000, "缺少云底散射与多级辉光")
        # 云层区相邻像素透明度不应出现矩形硬切式跳变
        max_jump = max(
            abs(px[x + 1, y][3] - px[x, y][3])
            for y in range(0, int(h * 0.15))
            for x in range(60, 480)
        )
        self.assertLess(max_jump, 80, "云层出现矩形硬切，需要软窗口羽化")

    def test_no_extra_images_in_module(self) -> None:
        data = json.loads(MANIFEST.read_text(encoding="utf-8"))
        listed = {item["name"] for item in data["files"]}
        actual = {p.name for p in ASSET_DIR.iterdir() if p.suffix.lower() in {".png", ".webp", ".jpg", ".jpeg"}}
        self.assertEqual(actual, listed, "资产目录只允许清单内的图片")
        module_images = [
            p for p in (ROOT / "core/weatherscene").rglob("*")
            if p.is_file() and "build" not in p.relative_to(ROOT / "core/weatherscene").parts
            and p.suffix.lower() in {".png", ".webp", ".jpg", ".jpeg"}
        ]
        allowed = {ASSET_DIR / name for name in listed}
        extra = [str(p) for p in module_images if p not in allowed]
        self.assertEqual(extra, [], f"模块内不得包含清单外图片: {extra}")


if __name__ == "__main__":
    unittest.main()
