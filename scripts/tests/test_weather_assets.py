from __future__ import annotations

import hashlib
import json
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
ASSET_DIR = ROOT / "core/weatherscene/src/main/assets/weatherscene"
MANIFEST = ASSET_DIR / "assets_manifest.json"


class WeatherAssetTests(unittest.TestCase):
    def test_manifest_exists_and_procedural(self) -> None:
        self.assertTrue(MANIFEST.is_file(), "assets_manifest.json 缺失")
        data = json.loads(MANIFEST.read_text(encoding="utf-8"))
        self.assertTrue(data.get("procedural"), "资产必须标记为程序化生成")
        self.assertFalse(data.get("thirdParty"), "资产不得包含第三方素材")
        self.assertEqual(data.get("generator"), "scripts/build_weather_assets.py")
        self.assertEqual(data.get("seed"), 20261227)
        self.assertEqual(data.get("cloudBank", {}).get("width"), 1080)
        self.assertEqual(data.get("cloudBank", {}).get("height"), 631)
        self.assertEqual(data.get("sprites", {}).get("snow"), [64, 64])
        self.assertEqual(data.get("sprites", {}).get("rain"), [32, 128])

    def test_manifest_hashes_and_budgets(self) -> None:
        data = json.loads(MANIFEST.read_text(encoding="utf-8"))
        files = data["files"]
        self.assertGreaterEqual(len(files), 12)
        total = 0
        names = set()
        for item in files:
            path = ASSET_DIR / item["name"]
            self.assertTrue(path.is_file(), f"缺少资产 {item['name']}")
            raw = path.read_bytes()
            self.assertEqual(len(raw), item["bytes"], f"字节数不一致: {item['name']}")
            self.assertEqual(hashlib.sha256(raw).hexdigest(), item["sha256"], f"SHA-256 不一致: {item['name']}")
            self.assertEqual(item["width"], int.from_bytes(raw[16:20], "big"))
            self.assertEqual(item["height"], int.from_bytes(raw[20:24], "big"))
            total += len(raw)
            names.add(item["name"])
        self.assertEqual(data["totalBytes"], total)
        self.assertLessEqual(total, 3 * 1024 * 1024, "资产总体积超出 3MB 预算")
        for required in ["cloud_bank.png", "snow_puff.png", "rain_streak.png", "noise_lut.png", "overlay_clear.png", "overlay_overcast.png", "overlay_snow.png", "overlay_thunder.png"]:
            self.assertIn(required, names)
        bank = next(i for i in files if i["name"] == "cloud_bank.png")
        self.assertEqual((bank["width"], bank["height"]), (1080, 631))
        lut = next(i for i in files if i["name"] == "noise_lut.png")
        self.assertEqual((lut["width"], lut["height"]), (256, 256))

    def test_no_extra_images_in_module(self) -> None:
        data = json.loads(MANIFEST.read_text(encoding="utf-8"))
        listed = {item["name"] for item in data["files"]}
        actual = {p.name for p in ASSET_DIR.iterdir() if p.suffix.lower() in {".png", ".webp", ".jpg", ".jpeg"}}
        self.assertEqual(actual, listed, "资产目录只允许清单内的程序化图片")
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
