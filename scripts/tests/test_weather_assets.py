from __future__ import annotations

import hashlib
import json
import pathlib
import unittest

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parents[2]
ASSET_DIR = ROOT / "core/weatherscene/src/main/assets/weatherscene"
MANIFEST = ASSET_DIR / "assets_manifest.json"
LICENSE_DIR = ROOT / "core/weatherscene/src/main/assets/licenses"


class WeatherAssetTests(unittest.TestCase):
    def test_manifest_and_licenses(self) -> None:
        self.assertTrue(MANIFEST.is_file(), "assets_manifest.json 缺失")
        data = json.loads(MANIFEST.read_text(encoding="utf-8"))
        self.assertFalse(data.get("thirdParty"), "云层改为自研程序化烘焙，不再依赖第三方图片")
        self.assertTrue(data.get("procedural"), "应标记为程序化资产")
        self.assertEqual(data.get("sources"), [], "不应再登记第三方云图来源")
        self.assertEqual(data.get("generator"), "scripts/build_weather_assets.py")
        self.assertEqual(data.get("seed"), 20261227)
        banks = data.get("cloudBanks", [])
        self.assertEqual(len(banks), 3, "阴天/积雨云/薄云三张独立主图")
        self.assertEqual({b["name"] for b in banks}, {"cloud_overcast.png", "cloud_cumulonimbus.png", "cloud_thin.png"})
        for b in banks:
            self.assertEqual((b["width"], b["height"]), (1440, 810))
            self.assertEqual(b.get("model"), "volumetric_rgba_sheet")
            self.assertIn("R=depth", b.get("channels", ""))
            self.assertIn("G=light", b.get("channels", ""))
            self.assertIn("B=density", b.get("channels", ""))
            self.assertIn("A=coverage", b.get("channels", ""))
        self.assertEqual(data.get("sprites", {}).get("snowAtlas"), [256, 256])
        self.assertEqual(data.get("sprites", {}).get("rain"), [32, 128])
        licenses = data.get("licenses", [])
        self.assertEqual(len(licenses), 2)
        for rel in licenses:
            path = ROOT / "core/weatherscene/src/main/assets" / rel
            self.assertTrue(path.is_file(), f"缺少许可文件 {rel}")
            self.assertGreater(path.stat().st_size, 100)
        self.assertFalse((LICENSE_DIR / "polyhaven_CC0.txt").exists(), "旧第三方云图许可应已移除")
        self.assertFalse((ASSET_DIR / "sources_manifest.json").exists(), "旧来源清单应已移除")
        skycons = (LICENSE_DIR / "skycons_PUBLIC_DOMAIN.txt").read_text(encoding="utf-8")
        self.assertIn("Public Domain", skycons)
        self.assertIn("Skycons", skycons)
        meteocons = (LICENSE_DIR / "meteocons_MIT.txt").read_text(encoding="utf-8")
        self.assertIn("MIT License", meteocons)
        self.assertIn("Bas Milius", meteocons)

    def test_bake_scripts_are_offline_and_volumetric(self) -> None:
        bake = (ROOT / "scripts/bake_volumetric_clouds.py").read_text(encoding="utf-8")
        self.assertIn("from PIL import Image", bake)
        self.assertIn("cloud_overcast.png", bake)
        self.assertIn("cloud_cumulonimbus.png", bake)
        self.assertIn("cloud_thin.png", bake)
        build = (ROOT / "scripts/build_weather_assets.py").read_text(encoding="utf-8")
        self.assertIn("bake_volumetric_clouds.py", build)
        for script in (bake, build):
            self.assertNotIn("urlopen", script)
            self.assertNotIn("requests", script)
            self.assertNotIn("http://", script)
            self.assertNotIn("https://", script)
        self.assertFalse((ROOT / "scripts/import_reference_weather_assets.py").exists(), "旧第三方云图导入脚本应已移除")
        self.assertFalse((ROOT / "scripts/weather_sources.lock.json").exists(), "旧第三方云图锁定清单应已移除")

    def test_volumetric_cloud_channels_are_populated(self) -> None:
        for name in ("cloud_overcast.png", "cloud_cumulonimbus.png", "cloud_thin.png"):
            im = Image.open(ASSET_DIR / name).convert("RGBA")
            self.assertEqual(im.size, (1440, 810))
            r, g, b, a = im.split()
            depth_lo, depth_hi = r.getextrema()
            light_lo, light_hi = g.getextrema()
            dens_lo, dens_hi = b.getextrema()
            cov_lo, cov_hi = a.getextrema()
            self.assertLess(depth_lo, 100, f"{name} 深度通道缺少近处云顶")
            self.assertGreater(depth_hi - depth_lo, 40, f"{name} 深度通道缺少纵深变化")
            self.assertGreater(light_hi - light_lo, 12, f"{name} 受光通道缺少明暗变化")
            self.assertGreater(dens_hi - dens_lo, 20, f"{name} 密度通道缺少对比")
            self.assertGreater(cov_hi, 200, f"{name} 覆盖通道缺少云体")
            if name == "cloud_overcast.png":
                self.assertGreater(cov_lo, 120, "阴天云幕应为连续满覆盖")
            else:
                self.assertLess(cov_lo, 40, f"{name} 应保留可见晴空缝隙")

    def test_manifest_hashes(self) -> None:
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
        # 体积云切片资产预算不设上限，仅要求清单与实际字节严格一致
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
        # 云层区相邻像素透明度不应出现矩形硬切式跳变；窄闪电主干本身的单列跳变不计入
        jumps = sorted(
            abs(px[x + 1, y][3] - px[x, y][3])
            for y in range(0, int(h * 0.15))
            for x in range(60, 480)
        )
        p99 = jumps[int(len(jumps) * 0.99)]
        self.assertLess(p99, 40, f"云层出现矩形硬切，需要软窗口羽化（p99={p99}）")
        self.assertLess(sum(1 for j in jumps if j > 100) / len(jumps), 0.01, "云层大面积硬跳变")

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
