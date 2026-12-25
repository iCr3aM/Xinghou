from __future__ import annotations

import os
import pathlib
import re
import struct
import subprocess
import sys
import tempfile
import unittest
import urllib.parse
import zlib

ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "scripts"))

import audit_metrics  # noqa: E402
import audit_v10  # noqa: E402

EXPECTED_MODULES = [
    ":app",
    ":core:model",
    ":core:domain",
    ":core:data",
    ":core:scene",
    ":core:designsystem",
    ":feature:weather",
    ":feature:locations",
    ":feature:settings",
]

SAMPLE_BOUNDS_OK = (
    '<hierarchy>'
    '<node resource-id="com.xinghou.weather:id/footer_data_note" bounds="[40,2080][1040,2136]" text="数据说明"/>'
    '<node resource-id="com.xinghou.weather:id/dock_bounds_anchor" bounds="[0,2180][1080,2340]"/>'
    '</hierarchy>'
)
SAMPLE_BOUNDS_BAD = SAMPLE_BOUNDS_OK.replace("2180", "2140")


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


def make_zero_size_png() -> bytes:
    def chunk(kind: bytes, payload: bytes) -> bytes:
        crc = zlib.crc32(kind + payload) & 0xFFFFFFFF
        return struct.pack(">I", len(payload)) + kind + payload + struct.pack(">I", crc)

    ihdr = struct.pack(">IIBBBBB", 0, 10, 8, 2, 0, 0, 0)
    return (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", ihdr)
        + chunk(b"IDAT", zlib.compress(b"\x00" * 10))
        + chunk(b"IEND", b"")
    )


class StaticAuditTruthTest(unittest.TestCase):
    def require_function(self, module: object, name: str):
        fn = getattr(module, name, None)
        if not callable(fn):
            self.fail(f"缺少纯函数接口 {module.__name__}.{name}")
        return fn

    def test_metrics_default_has_no_fake_screenshot_pass(self):
        p = run_python(["scripts/audit_metrics.py"])
        self.assertEqual(p.returncode, 0, p.stdout + p.stderr)
        self.assertNotIn("截图测量", p.stdout)
        self.assertIn("总计 14 项，通过 14，失败 0", p.stdout)

    def test_require_measurement_without_input_fails(self):
        p = run_python(["scripts/audit_metrics.py", "--require-measurement"])
        self.assertNotEqual(p.returncode, 0, p.stdout + p.stderr)
        self.assertIn("[FAIL]", p.stdout)
        self.assertIn("真实测量输入", p.stdout)

    def test_bottom_gap_real_bounds_math(self):
        fn = self.require_function(audit_metrics, "measure_bottom_gap_from_bounds")
        r = fn(SAMPLE_BOUNDS_OK, 440)
        self.assertTrue(r["pass"], r)
        self.assertAlmostEqual(r["gapDp"], 16.0, places=2)
        bad = fn(SAMPLE_BOUNDS_BAD, 440)
        self.assertFalse(bad["pass"])
        missing = fn("<hierarchy/>", 440)
        self.assertFalse(missing["pass"])

    def test_bottom_gap_cli_bounds(self):
        with tempfile.TemporaryDirectory() as td:
            ok_xml = pathlib.Path(td) / "ok.xml"
            bad_xml = pathlib.Path(td) / "bad.xml"
            ok_xml.write_text(SAMPLE_BOUNDS_OK, encoding="utf-8")
            bad_xml.write_text(SAMPLE_BOUNDS_BAD, encoding="utf-8")
            ok = run_python([
                "scripts/audit_metrics.py",
                "--bounds", str(ok_xml),
                "--density-dpi", "440",
                "--expect", "bottom-gap",
                "--require-measurement",
            ])
            self.assertEqual(ok.returncode, 0, ok.stdout + ok.stderr)
            self.assertIn("16.00", ok.stdout)
            bad = run_python([
                "scripts/audit_metrics.py",
                "--bounds", str(bad_xml),
                "--density-dpi", "440",
                "--expect", "bottom-gap",
                "--require-measurement",
            ])
            self.assertNotEqual(bad.returncode, 0, bad.stdout)

    def test_today_padding_real_bounds_math(self):
        fn = self.require_function(audit_metrics, "measure_today_padding_from_bounds")

        def xml_with_inset(px: int) -> str:
            right = 264 + 2 * px
            bottom = 120 + 2 * px
            return (
                '<hierarchy>'
                f'<node resource-id="today_fifteen_capsule" bounds="[100,200][{100 + right},{200 + bottom}]"/>'
                f'<node resource-id="today_fifteen_content" bounds="[{100 + px},{200 + px}][{100 + right - px},{200 + bottom - px}]"/>'
                '</hierarchy>'
            )

        ok = fn(xml_with_inset(33), 440)  # 33px @440dpi = 12dp
        self.assertTrue(ok["pass"], ok)
        for key in ("leftDp", "topDp", "rightDp", "bottomDp"):
            self.assertAlmostEqual(ok[key], 12.0, places=2)
        bad = fn(xml_with_inset(11), 440)  # 11px @440dpi = 4dp
        self.assertFalse(bad["pass"], bad)
        self.assertFalse(fn("<hierarchy/>", 440)["pass"])

    def test_today_padding_cli_bounds(self):
        xml_text = (
            '<hierarchy>'
            '<node resource-id="com.xinghou.weather:id/today_fifteen_capsule" bounds="[100,200][282,382]"/>'
            '<node resource-id="com.xinghou.weather:id/today_fifteen_content" bounds="[133,233][249,349]"/>'
            '</hierarchy>'
        )
        with tempfile.TemporaryDirectory() as td:
            path = pathlib.Path(td) / "padding.xml"
            path.write_text(xml_text, encoding="utf-8")
            p = run_python([
                "scripts/audit_metrics.py",
                "--bounds", str(path),
                "--density-dpi", "440",
                "--expect", "fifteen-today-padding",
            ])
            self.assertEqual(p.returncode, 0, p.stdout + p.stderr)

    def test_parse_uiautomator_bounds_resource_ids(self):
        fn = self.require_function(audit_metrics, "parse_uiautomator_bounds")
        xml_text = (
            '<hierarchy>'
            '<node resource-id="footer_data_note" bounds="[1,2][30,40]" text="bare"/>'
            '<node resource-id="com.xinghou.weather:id/dock_bounds_anchor" bounds="[0,50][1080,230]"/>'
            '<node resource-id="com.xinghou.weather:id/other" bounds="bad"/>'
            '<node text="no id" bounds="[0,0][10,10]"/>'
            '</hierarchy>'
        )
        parsed = fn(xml_text)
        self.assertEqual(parsed["footer_data_note"], (1, 2, 30, 40))
        self.assertEqual(parsed["dock_bounds_anchor"], (0, 50, 1080, 230))
        self.assertNotIn("other", parsed)
        self.assertEqual(len(parsed), 2)

    def test_non_overlap_leaf_text_math_and_cli(self):
        fn = self.require_function(audit_metrics, "measure_text_overlap_from_bounds")
        overlap_xml = (
            '<hierarchy>'
            '<node resource-id="box" bounds="[0,0][300,300]" text="父容器">'
            '<node text="高温" bounds="[0,0][100,40]"/>'
            '<node text="低温" bounds="[10,10][110,50]"/>'
            '</node>'
            '</hierarchy>'
        )
        adjacent_xml = overlap_xml.replace("[10,10][110,50]", "[10,42][110,82]")
        merged_xml = (
            '<hierarchy>'
            '<node text="高温 20" bounds="[0,0][100,40]"/>'
            '<node text="高温" bounds="[0,0][100,40]"/>'
            '</hierarchy>'
        )
        self.assertFalse(fn(overlap_xml)["pass"])
        self.assertTrue(fn(adjacent_xml)["pass"])
        self.assertTrue(fn(merged_xml)["pass"])
        with tempfile.TemporaryDirectory() as td:
            path = pathlib.Path(td) / "text.xml"
            path.write_text(adjacent_xml, encoding="utf-8")
            for expect in ("non-overlap", "text-overlap"):
                p = run_python(["scripts/audit_metrics.py", "--bounds", str(path), "--expect", expect])
                self.assertEqual(p.returncode, 0, p.stdout + p.stderr)
            path.write_text(overlap_xml, encoding="utf-8")
            bad = run_python(["scripts/audit_metrics.py", "--bounds", str(path), "--expect", "non-overlap"])
            self.assertNotEqual(bad.returncode, 0, bad.stdout)

    def test_screenshot_zero_dimensions_not_fake_pass(self):
        with tempfile.TemporaryDirectory() as td:
            png = pathlib.Path(td) / "zero.png"
            png.write_bytes(make_zero_size_png())
            p = run_python(["scripts/audit_metrics.py", "--screenshot", str(png), "--expect", "any"])
            self.assertNotEqual(p.returncode, 0, p.stdout)

    def test_parse_included_modules_extracts_include_blocks(self):
        fn = self.require_function(audit_v10, "parse_included_modules")
        settings_text = (
            'includeBuild(":build-logic")\n'
            '// include(":feature:commented")\n'
            'include(":app", ":core:model")\n'
            'include(\n    ":core:scene",\n    ":feature:weather",\n)\n'
        )
        self.assertEqual(fn(settings_text), [":app", ":core:model", ":core:scene", ":feature:weather"])
        real = fn((ROOT / "settings.gradle.kts").read_text(encoding="utf-8"))
        self.assertEqual(sorted(real), sorted(EXPECTED_MODULES))

    def test_audit_v10_module_guard_rejects_extra_include(self):
        settings_path = ROOT / "settings.gradle.kts"
        original = settings_path.read_bytes()
        try:
            modified = original.replace(
                b'":core:scene",',
                b'":core:scene",\n    ":feature:extra",',
                1,
            )
            self.assertNotEqual(modified, original)
            settings_path.write_bytes(modified)
            p = run_python(["scripts/audit_v10.py"])
        finally:
            settings_path.write_bytes(original)
        self.assertNotEqual(p.returncode, 0, p.stdout[-2000:])
        self.assertIn("[FAIL] settings 精确包含 9 个模块（含 core:scene，无 knowledge）", p.stdout)

    def test_audit_v10_c1_skips_android_test_sources(self):
        base = ROOT / "core/model/src/androidTest"
        probe_dir = base / "kotlin"
        probe = probe_dir / "C1AndroidTestFontProbe.kt"
        self.assertFalse(probe.exists())
        created_dirs: list[pathlib.Path] = []
        cursor = probe_dir
        while not cursor.exists():
            created_dirs.append(cursor)
            cursor = cursor.parent
        probe_dir.mkdir(parents=True, exist_ok=True)
        try:
            probe.write_text("val probeSp = 12.sp\nval probeScale = fontScale\n", encoding="utf-8")
            p = run_python(["scripts/audit_v10.py"])
        finally:
            probe.unlink(missing_ok=True)
            for directory in created_dirs:
                try:
                    directory.rmdir()
                except OSError:
                    pass
        self.assertEqual(p.returncode, 0, p.stdout[-2500:] + p.stderr)


def local_link_errors(path: pathlib.Path, text: str | None = None) -> list[str]:
    body = path.read_text(encoding="utf-8-sig") if text is None else text
    errors: list[str] = []
    for m in re.finditer(r"\[[^\]]*\]\(([^)]+)\)", body):
        raw = m.group(1).strip()
        if re.match(r"^(https?://|file://|mailto:|#)", raw):
            continue
        target = urllib.parse.unquote(raw.split("#", 1)[0].strip().strip("<>"))
        if target and not (path.parent / target).resolve().exists():
            errors.append(f"{path.as_posix()} -> {raw}")
    return errors


class DocsAndMeasurementTagTest(unittest.TestCase):
    def test_docs_14_single_ledger_contract(self):
        path = ROOT / "docs/14_v10_全量交叉审计与下一步待办.md"
        text = path.read_text(encoding="utf-8-sig")
        self.assertTrue(text.startswith("# 14 星候下一步待办与批次台账（唯一待办文档）\n"))
        for needle in [
            "Plan List",
            "superpowers/specs/2026-12-25-v34-to-c13-approved-design.md",
            "superpowers/plans/2026-12-25-v34-to-c13-execution-plan.md",
            "18_v34_工作流切换交接文档.md",
            "archive/14_v10_历史审计与旧待办底稿.md",
            "## 已拍板覆盖记录",
            "## 延期登记",
            "## 验证基线与命令",
            "hash 见 git log",
        ]:
            self.assertIn(needle, text)
        for forbidden in ("## 0A.", "## 0B.", "\u00b7", "8 个模块", "## 0. "):
            self.assertNotIn(forbidden, text)
        self.assertGreater(path.stat().st_size, 2000)
        rows = []
        for line in text.splitlines():
            m = re.match(r"^\|\s*(\d+)\s*\|\s*([^|]+)\|\s*([^|]+)\|", line)
            if m:
                rows.append((int(m.group(1)), m.group(2).strip(), m.group(3).strip()))
        self.assertEqual([r[0] for r in rows], list(range(1, 17)), rows)
        self.assertIn("已完成", rows[0][2])
        self.assertIn("hash 见 git log", rows[0][2])
        for row in rows[1:]:
            self.assertEqual(row[2], "待开工", row)
        self.assertEqual(local_link_errors(path), [])

    def test_archive_moves_and_historical_bottom_links(self):
        moved = [
            ("docs/superpowers/plans/2026-12-25-v32-audit-implementation.md", "2026-12-25-v32-audit-implementation.md"),
            ("docs/superpowers/plans/2026-12-25-v33-unified-plan.md", "2026-12-25-v33-unified-plan.md"),
            ("docs/superpowers/specs/2026-12-25-v33-editorial-layout-2-design.md", "2026-12-25-v33-editorial-layout-2-design.md"),
        ]
        for old_rel, name in moved:
            self.assertFalse((ROOT / old_rel).exists(), old_rel)
            archive_path = ROOT / "docs/archive" / name
            self.assertTrue(archive_path.is_file(), str(archive_path))
            self.assertEqual(local_link_errors(archive_path), [])

        hist = ROOT / "docs/archive/14_v10_历史审计与旧待办底稿.md"
        self.assertTrue(hist.is_file(), str(hist))
        hist_text = hist.read_text(encoding="utf-8-sig")
        self.assertTrue(hist_text.startswith("# 历史审计与旧待办底稿（非执行依据）\n"))
        self.assertIn("](../14_v10_全量交叉审计与下一步待办.md)", hist_text)
        for heading in ("## 0A.", "## 0B.", "## 13."):
            self.assertIn(heading, hist_text)
        self.assertEqual(local_link_errors(hist), [])

    def test_live_doc_references_and_module_counts(self):
        rel_docs = [
            "README.md",
            "docs/00_Android原生行星天气App详细方案.md",
            "docs/03_动态天空与主题规范.md",
            "docs/08_v10_离线数据包与极简天气UI方案.md",
            "docs/10_v10_工程架构与骨架说明.md",
            "docs/18_v34_工作流切换交接文档.md",
            "docs/superpowers/specs/2026-12-24-xinghou-visual-language-v3-design.md",
            "docs/archive/README.md",
            "docs/screenshots/README.md",
        ]
        old_paths = [
            "superpowers/plans/2026-12-25-v33-unified-plan.md",
            "superpowers/plans/2026-12-25-v32-audit-implementation.md",
            "superpowers/specs/2026-12-25-v33-editorial-layout-2-design.md",
            "../plans/2026-12-25-v33-unified-plan.md",
        ]
        for rel in rel_docs:
            path = ROOT / rel
            text = path.read_text(encoding="utf-8-sig")
            self.assertNotIn("\u00b7", text, rel)
            self.assertEqual(local_link_errors(path), [], rel)
            for old in old_paths:
                self.assertNotIn(old, text, f"{rel} 仍引用 {old}")

        for rel in ("README.md", "docs/03_动态天空与主题规范.md", "docs/08_v10_离线数据包与极简天气UI方案.md", "docs/18_v34_工作流切换交接文档.md", "docs/superpowers/specs/2026-12-24-xinghou-visual-language-v3-design.md"):
            text = (ROOT / rel).read_text(encoding="utf-8-sig")
            self.assertNotIn("docs/14 0A", text, rel)
            self.assertNotIn("docs/14 0B", text, rel)
            self.assertNotIn("第 0 节](14_v10", text, rel)
            self.assertNotIn("](14_v10_全量交叉审计与下一步待办.md) 第", text, rel)

        v3 = (ROOT / "docs/superpowers/specs/2026-12-24-xinghou-visual-language-v3-design.md").read_text(encoding="utf-8-sig")
        self.assertIn("现行视觉裁决以 v3.4 至 C13 批准规格为准，本文仅保留未被覆盖的设计史", v3)
        self.assertIn("](2026-12-25-v34-to-c13-approved-design.md)", v3)

        d18 = (ROOT / "docs/18_v34_工作流切换交接文档.md").read_text(encoding="utf-8-sig")
        self.assertIn("](superpowers/plans/2026-12-25-v34-to-c13-execution-plan.md)", d18)
        self.assertIn("docs/19", d18)
        self.assertIn("取代", d18)
        self.assertIn("9 个 Gradle 模块", d18)

        archive_readme = (ROOT / "docs/archive/README.md").read_text(encoding="utf-8-sig")
        for name in [
            "14_v10_历史审计与旧待办底稿.md",
            "2026-12-25-v32-audit-implementation.md",
            "2026-12-25-v33-unified-plan.md",
            "2026-12-25-v33-editorial-layout-2-design.md",
        ]:
            self.assertIn(name, archive_readme)
        self.assertIn("](../superpowers/plans/2026-12-25-v34-to-c13-execution-plan.md)", archive_readme)
        self.assertIn("C13", archive_readme)

        readme = (ROOT / "README.md").read_text(encoding="utf-8-sig")
        self.assertIn("9 个模块", readme)
        metrics_line = next((l for l in readme.splitlines() if "audit_metrics.py" in l), "")
        self.assertIn("audit_metrics.py", metrics_line)
        self.assertIn("14 项", metrics_line)

        d10 = (ROOT / "docs/10_v10_工程架构与骨架说明.md").read_text(encoding="utf-8-sig")
        self.assertIn("9 个 Gradle 模块", d10)
        self.assertIn("82 项", d10)
        self.assertIn("11 项", d10)
        self.assertNotIn("`:core:domain` 77 项", d10)

    def test_compose_measurement_tags_present(self):
        main_kt = (ROOT / "app/src/main/java/com/xinghou/weather/MainActivity.kt").read_text(encoding="utf-8")
        self.assertIn("androidx.compose.ui.semantics.semantics", main_kt)
        self.assertIn("androidx.compose.ui.semantics.testTagsAsResourceId", main_kt)
        self.assertIn("testTagsAsResourceId = true", main_kt)
        self.assertIn(".semantics {", main_kt)
        self.assertIn("@OptIn(ExperimentalComposeUiApi::class)", main_kt)
        self.assertIn("androidx.compose.ui.ExperimentalComposeUiApi", main_kt)

        home_kt = (ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt").read_text(encoding="utf-8")
        self.assertIn("import androidx.compose.ui.platform.testTag", home_kt)
        dock_section = home_kt.split("val currentPage =", 1)[-1].split("FloatingDock(", 1)[0]
        self.assertIn('testTag("dock_bounds_anchor")', dock_section)
        self.assertIn("height(LayoutTokens.dockOverlayHeight)", dock_section)
        self.assertIn(".navigationBarsPadding()", dock_section)

        footer_kt = (ROOT / "feature/weather/src/main/java/com/xinghou/feature/weather/home/FooterNote.kt").read_text(encoding="utf-8")
        self.assertIn("import androidx.compose.ui.platform.testTag", footer_kt)
        self.assertIn('testTag("footer_data_note")', footer_kt)
        self.assertIn("heightIn(min = LayoutTokens.touchTargetMin)", footer_kt)
        self.assertIn("contentAlignment = Alignment.Center", footer_kt)

    def test_audit_v10_assertions_and_live_docs_updated(self):
        required = audit_v10.REQUIRED_FILES
        for rel in [
            "docs/superpowers/plans/2026-12-25-v34-to-c13-execution-plan.md",
            "docs/superpowers/specs/2026-12-25-v34-to-c13-approved-design.md",
            "docs/archive/14_v10_历史审计与旧待办底稿.md",
        ]:
            self.assertIn(rel, required)
        for rel in [
            "docs/superpowers/plans/2026-12-25-v33-unified-plan.md",
            "docs/superpowers/specs/2026-12-25-v33-editorial-layout-2-design.md",
            "docs/superpowers/plans/2026-12-25-v32-audit-implementation.md",
        ]:
            self.assertNotIn(rel, required)

        src = (ROOT / "scripts/audit_v10.py").read_text(encoding="utf-8-sig")
        self.assertNotIn('"0A." in d14_path', src)
        self.assertIn('"Plan List" in d14_text', src)
        self.assertIn("DOCS / \"archive\" / name", src)

        p = run_python(["scripts/audit_v10.py"])
        self.assertEqual(p.returncode, 0, p.stdout[-3000:] + p.stderr)


if __name__ == "__main__":
    unittest.main()
