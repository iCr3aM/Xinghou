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

import audit_contrast  # noqa: E402
import audit_deep  # noqa: E402
import audit_metrics  # noqa: E402
import audit_v10  # noqa: E402

EXPECTED_MODULES = [
    ":app",
    ":core:model",
    ":core:domain",
    ":core:data",
    ":core:scene",
    ":core:renderer",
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


def make_png(width: int, height: int, color_type: int, raw: bytes) -> bytes:
    def chunk(kind: bytes, payload: bytes) -> bytes:
        crc = zlib.crc32(kind + payload) & 0xFFFFFFFF
        return struct.pack(">I", len(payload)) + kind + payload + struct.pack(">I", crc)

    ihdr = struct.pack(">IIBBBBB", width, height, 8, color_type, 0, 0, 0)
    return (
        b"\x89PNG\r\n\x1a\n"
        + chunk(b"IHDR", ihdr)
        + chunk(b"IDAT", zlib.compress(raw))
        + chunk(b"IEND", b"")
    )


def make_zero_size_png() -> bytes:
    return make_png(0, 10, 2, b"\x00" * 10)


def make_home_like_png() -> bytes:
    raw = bytearray()
    for y in range(100):
        value = 20 if (y < 42 or y >= 70) else 200
        raw.append(0)
        raw.extend(bytes((value, value, value)) * 4)
    return make_png(4, 100, 2, bytes(raw))


def call_safely(fn, *args):
    try:
        return None, fn(*args)
    except Exception as exc:  # noqa: BLE001
        return type(exc).__name__, None


class StaticAuditTruthTest(unittest.TestCase):
    def require_function(self, module: object, name: str):
        fn = getattr(module, name, None)
        if not callable(fn):
            self.fail(f"缺少纯函数接口 {module.__name__}.{name}")
        return fn

    def assert_no_problems(self, problems: list[str], label: str = "") -> None:
        if problems:
            self.fail((label + ":\n" if label else "") + "\n".join(problems))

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
            '<node text="高温 20" bounds="[0,0][100,40]">'
            '<node text="高温" bounds="[0,0][100,40]"/>'
            '</node>'
            '</hierarchy>'
        )
        sibling_substring_xml = (
            '<hierarchy>'
            '<node text="高温 20" bounds="[0,0][100,40]"/>'
            '<node text="高温" bounds="[0,0][100,40]"/>'
            '</hierarchy>'
        )
        sibling_diff_xml = (
            '<hierarchy>'
            '<node text="甲" bounds="[0,0][100,40]"/>'
            '<node text="乙" bounds="[0,0][100,40]"/>'
            '</hierarchy>'
        )
        r_overlap = fn(overlap_xml)
        r_adjacent = fn(adjacent_xml)
        r_merged = fn(merged_xml)
        r_sibling_sub = fn(sibling_substring_xml)
        r_sibling_diff = fn(sibling_diff_xml)
        problems: list[str] = []
        for label, cond, detail in [
            ("overlap 纯函数", r_overlap["pass"] is False and r_overlap["checkedNodes"] == 2.0, r_overlap),
            ("adjacent 纯函数", r_adjacent["pass"] is True and r_adjacent["checkedNodes"] == 2.0, r_adjacent),
            ("真合并父子纯函数", r_merged["pass"] is True and r_merged["checkedNodes"] == 1.0, r_merged),
            ("子串兄弟叶子重叠", r_sibling_sub["pass"] is False and r_sibling_sub["overlapCount"] == 1.0 and r_sibling_sub["checkedNodes"] == 2.0, r_sibling_sub),
            ("不同文字同 bounds 兄弟叶子", r_sibling_diff["pass"] is False and r_sibling_diff["checkedNodes"] == 2.0, r_sibling_diff),
        ]:
            if not cond:
                problems.append(f"{label}: {detail}")

        with tempfile.TemporaryDirectory() as td:
            path = pathlib.Path(td) / "text.xml"
            path.write_text(adjacent_xml, encoding="utf-8")
            for expect in ("non-overlap", "text-overlap"):
                p = run_python(["scripts/audit_metrics.py", "--bounds", str(path), "--expect", expect])
                if p.returncode != 0:
                    problems.append(f"相邻文本 CLI {expect} 应 PASS: {p.stdout[-200:]}")
            for tag_name, bad_xml in (("普通重叠", overlap_xml), ("子串兄弟", sibling_substring_xml)):
                path.write_text(bad_xml, encoding="utf-8")
                for expect in ("non-overlap", "text-overlap"):
                    bad = run_python(["scripts/audit_metrics.py", "--bounds", str(path), "--expect", expect, "--require-measurement"])
                    if bad.returncode == 0 or "[FAIL]" not in bad.stdout:
                        problems.append(f"{tag_name} CLI {expect} 应 FAIL 实得 rc={bad.returncode}")
        self.assert_no_problems(problems, "I3 重叠纯函数与 CLI 失败明细")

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
        self.assertIn("[FAIL] settings 精确包含 10 个模块（含 core:scene 与 core:renderer，无 knowledge）", p.stdout)

    def test_audit_v10_c1_skips_android_test_sources(self):
        probes = [
            ROOT / "core/model/src/androidTest/kotlin/C1AndroidTestFontProbe.kt",
            ROOT / "core/model/src/main/kotlin/C1MainSourceFontProbe.kt",
        ]
        for probe in probes:
            self.assertFalse(probe.exists(), str(probe))
        created_dirs: list[pathlib.Path] = []
        for probe in probes:
            cursor = probe.parent
            while not cursor.exists():
                if cursor not in created_dirs:
                    created_dirs.append(cursor)
                cursor = cursor.parent
        android_result = None
        main_result = None
        try:
            probes[0].parent.mkdir(parents=True, exist_ok=True)
            probes[0].write_text("val probeSp = 12.sp\nval probeScale = fontScale\n", encoding="utf-8")
            android_result = run_python(["scripts/audit_v10.py"])
            probes[1].parent.mkdir(parents=True, exist_ok=True)
            probes[1].write_text("val probeSp = 12.sp\nval probeScale = fontScale\n", encoding="utf-8")
            main_result = run_python(["scripts/audit_v10.py"])
        finally:
            for probe in probes:
                probe.unlink(missing_ok=True)
            for directory in created_dirs:
                try:
                    directory.rmdir()
                except OSError:
                    pass
        self.assertIsNotNone(android_result)
        self.assertIsNotNone(main_result)
        self.assertEqual(android_result.returncode, 0, android_result.stdout[-2500:] + android_result.stderr)
        self.assertNotEqual(main_result.returncode, 0, main_result.stdout[-2500:])
        self.assertIn("[FAIL] C1", main_result.stdout)

    def test_bounds_expect_without_bounds_cli_fails(self):
        with tempfile.TemporaryDirectory() as td:
            shot = pathlib.Path(td) / "ok.png"
            shot.write_bytes(make_home_like_png())
            cases = [
                ["--expect", "bottom-gap"],
                ["--require-measurement", "--expect", "bottom-gap", "--screenshot", str(shot)],
                ["--require-measurement", "--expect", "fifteen-today-padding", "--screenshot", str(shot)],
                ["--expect", "non-overlap", "--screenshot", str(shot)],
                ["--expect", "text-overlap"],
            ]
            problems: list[str] = []
            for extra in cases:
                p = run_python(["scripts/audit_metrics.py", *extra])
                if p.returncode == 0 or "[FAIL]" not in p.stdout or "--bounds" not in p.stdout:
                    problems.append(f"{extra} -> rc={p.returncode}")
            self.assert_no_problems(problems, "bounds 类 expect 缺少 --bounds 必须全部 FAIL")

    def test_bounds_missing_expect_and_mixed_expect_cli(self):
        today_xml = (
            '<hierarchy>'
            '<node resource-id="today_fifteen_capsule" bounds="[100,200][282,382]"/>'
            '<node resource-id="today_fifteen_content" bounds="[133,233][249,349]"/>'
            '</hierarchy>'
        )
        text_ok_xml = (
            '<hierarchy>'
            '<node text="第一行" bounds="[0,0][100,40]"/>'
            '<node text="第二行" bounds="[0,50][100,90]"/>'
            '</hierarchy>'
        )
        with tempfile.TemporaryDirectory() as td:
            b_ok = pathlib.Path(td) / "ok.xml"
            b_today = pathlib.Path(td) / "today.xml"
            b_text = pathlib.Path(td) / "text.xml"
            shot = pathlib.Path(td) / "home.png"
            b_ok.write_text(SAMPLE_BOUNDS_OK, encoding="utf-8")
            b_today.write_text(today_xml, encoding="utf-8")
            b_text.write_text(text_ok_xml, encoding="utf-8")
            shot.write_bytes(make_home_like_png())

            problems: list[str] = []
            no_expect = run_python(["scripts/audit_metrics.py", "--bounds", str(b_ok), "--density-dpi", "440"])
            if no_expect.returncode == 0 or "[FAIL]" not in no_expect.stdout or "--expect" not in no_expect.stdout:
                problems.append(f"--bounds 未传 --expect 未拒绝: rc={no_expect.returncode}")

            for screenshot_expect in ("home", "fifteen"):
                p = run_python(["scripts/audit_metrics.py", "--bounds", str(b_ok), "--expect", screenshot_expect])
                if p.returncode == 0 or "[FAIL]" not in p.stdout or "--screenshot" not in p.stdout:
                    problems.append(f"--expect {screenshot_expect} 无 --screenshot 未拒绝: rc={p.returncode}")
            mixed_shot = run_python([
                "scripts/audit_metrics.py",
                "--bounds", str(b_ok), "--expect", "home", "--screenshot", str(shot),
            ])
            if (
                mixed_shot.returncode != 0
                or "首页 3 日卡起始比例在容差内" not in mixed_shot.stdout
                or "uiautomator" in mixed_shot.stdout
            ):
                problems.append(f"--bounds + --screenshot + --expect home 未只跑截图: rc={mixed_shot.returncode}, 含uiautomator={'uiautomator' in mixed_shot.stdout}")

            mixed_bounds = run_python([
                "scripts/audit_metrics.py",
                "--bounds", str(b_ok), "--screenshot", str(shot),
                "--density-dpi", "440", "--expect", "bottom-gap",
            ])
            if (
                mixed_bounds.returncode != 0
                or "uiautomator 底部间距" not in mixed_bounds.stdout
                or "截图文件" in mixed_bounds.stdout
            ):
                problems.append(f"--bounds + --screenshot + bounds expect 未只跑 bounds: rc={mixed_bounds.returncode}, stdout={mixed_bounds.stdout[-300:]!r}")

            for extra in [
                ["--bounds", str(b_ok), "--density-dpi", "440", "--expect", "bottom-gap", "--require-measurement"],
                ["--bounds", str(b_today), "--density-dpi", "440", "--expect", "fifteen-today-padding", "--require-measurement"],
                ["--bounds", str(b_text), "--expect", "text-overlap", "--require-measurement"],
                ["--bounds", str(b_text), "--expect", "non-overlap", "--require-measurement"],
            ]:
                ok = run_python(["scripts/audit_metrics.py", *extra])
                if ok.returncode != 0:
                    problems.append(f"Task 16 正对照失败 {extra}: {ok.stdout[-200:]}")
            self.assert_no_problems(problems, "I1 混合参数与 Task 16 兼容检查明细")

    def test_non_uiautomator_and_malformed_xml_rejected(self):
        invalid_xmls = [
            "<hierarchy/>",
            "<root><child/></root>",
            "<hierarchy><child/></hierarchy>",
            "<hierarchy><node",
            "",
        ]
        pure_fns = [
            ("bottom", lambda s: audit_metrics.measure_bottom_gap_from_bounds(s, 440)),
            ("today", lambda s: audit_metrics.measure_today_padding_from_bounds(s, 440)),
            ("overlap", audit_metrics.measure_text_overlap_from_bounds),
        ]
        pure_problems: list[str] = []
        for label, fn in pure_fns:
            for xml_text in invalid_xmls:
                err, r = call_safely(fn, xml_text)
                if err is not None or not isinstance(r, dict) or r.get("pass") is not False:
                    problems_item = f"{label} on {xml_text!r} -> err={err}, r={r}"
                    pure_problems.append(problems_item)

        parse_err, parse_r = call_safely(audit_metrics.parse_uiautomator_bounds, "<hierarchy><node")
        if parse_err is not None or parse_r != {}:
            pure_problems.append(f"parse_uiautomator_bounds 畸形 XML 未返回空 dict: err={parse_err}, r={parse_r}")
        cli_problems = pure_problems
        with tempfile.TemporaryDirectory() as td:
            path = pathlib.Path(td) / "invalid.xml"
            for xml_text in invalid_xmls[:4]:
                path.write_text(xml_text, encoding="utf-8")
                p = run_python([
                    "scripts/audit_metrics.py", "--bounds", str(path), "--density-dpi", "440",
                    "--expect", "non-overlap", "--require-measurement",
                ])
                if p.returncode == 0 or "[FAIL]" not in p.stdout or "hierarchy" not in p.stdout or "uiautomator" not in p.stdout:
                    cli_problems.append(f"{xml_text!r} -> rc={p.returncode}, tail={p.stdout[-180:]!r}")
        self.assert_no_problems(cli_problems, "非 uiautomator 纯函数与 CLI 失败明细")

    def test_non_overlap_requires_leaf_text_nodes(self):
        cases = [
            '<hierarchy><node resource-id="pkg:id/box" bounds="[0,0][200,200]"><node resource-id="pkg:id/inner" bounds="[0,0][50,50]"/></node></hierarchy>',
            '<hierarchy><node resource-id="pkg:id/empty" bounds="[0,0][100,40]" text=""/></hierarchy>',
            '<hierarchy><node bounds="[0,0][100,40]"/></hierarchy>',
        ]
        pure_problems = []
        for xml_text in cases:
            r = audit_metrics.measure_text_overlap_from_bounds(xml_text)
            if r["pass"] is not False or r["checkedNodes"] != 0.0:
                pure_problems.append(f"{xml_text} -> {r}")
        cli_problems = pure_problems
        with tempfile.TemporaryDirectory() as td:
            path = pathlib.Path(td) / "no_leaf.xml"
            for xml_text in cases:
                path.write_text(xml_text, encoding="utf-8")
                p = run_python([
                    "scripts/audit_metrics.py", "--bounds", str(path),
                    "--expect", "non-overlap", "--require-measurement",
                ])
                if p.returncode == 0 or "[FAIL]" not in p.stdout or "未找到可检查叶子文本节点" not in p.stdout:
                    cli_problems.append(f"rc={p.returncode}, stdout_tail={p.stdout[-200:]!r}")
        self.assert_no_problems(cli_problems, "0 叶子文本节点纯函数与 CLI 失败明细")

    def test_today_padding_size_and_duplicate_anchors(self):
        base = (
            '<hierarchy>'
            '<node resource-id="today_fifteen_capsule" bounds="[100,200][282,382]"/>'
            '<node resource-id="today_fifteen_content" bounds="[133,233][249,349]"/>'
            '</hierarchy>'
        )
        zero_w = base.replace("[133,233][249,349]", "[133,233][133,349]")
        zero_h = base.replace("[133,233][249,349]", "[133,233][249,233]")
        fn = audit_metrics.measure_today_padding_from_bounds
        problems: list[str] = []
        if not fn(base, 440)["pass"]:
            problems.append("12dp 正对照未通过")
        for label, xml_text in (("0 宽 content", zero_w), ("0 高 content", zero_h)):
            r = fn(xml_text, 440)
            if r["pass"]:
                problems.append(f"{label} 不得通过: {r}")

        dup_bottom_cases = [
            ("重复 footer", SAMPLE_BOUNDS_OK.replace("</hierarchy>", '<node resource-id="pkg:id/footer_data_note" bounds="[50,2080][1050,2136]"/></hierarchy>')),
            ("重复 dock", SAMPLE_BOUNDS_OK.replace("</hierarchy>", '<node resource-id="pkg:id/dock_bounds_anchor" bounds="[0,2180][1080,2400]"/></hierarchy>')),
        ]
        for label, xml_text in dup_bottom_cases:
            r = audit_metrics.measure_bottom_gap_from_bounds(xml_text, 440)
            if r["pass"]:
                problems.append(f"{label} 被静默覆盖后 PASS: {r}")
        dup_today_cases = [
            ("重复 capsule", base.replace("</hierarchy>", '<node resource-id="today_fifteen_capsule" bounds="[100,200][282,382]"/></hierarchy>')),
            ("重复 content", base.replace("</hierarchy>", '<node resource-id="today_fifteen_content" bounds="[133,233][249,349]"/></hierarchy>')),
        ]
        for label, xml_text in dup_today_cases:
            r = fn(xml_text, 440)
            if r["pass"]:
                problems.append(f"{label} 被静默覆盖后 PASS: {r}")
        overlap_dup = SAMPLE_BOUNDS_OK.replace(
            "</hierarchy>",
            '<node resource-id="pkg:id/footer_data_note" bounds="[2000,3000][2100,3100]" text="副说明"/></hierarchy>',
        )
        ro = audit_metrics.measure_text_overlap_from_bounds(overlap_dup)
        if ro["pass"] or ro["checkedNodes"] != 2.0:
            problems.append(f"non-overlap 遇到重复关键锚点未 FAIL 或叶子计数错: {ro}")
        self.assert_no_problems(problems, "M1/M2 尺寸与重复锚点失败明细")

    def test_parse_uiautomator_bounds_rsplit_and_empty_tag(self):
        fn = audit_metrics.parse_uiautomator_bounds
        xml_text = (
            '<hierarchy>'
            '<node resource-id="pkg:id/a:id/dock_bounds_anchor" bounds="[1,2][30,40]"/>'
            '<node resource-id="pkg:id/" bounds="[0,0][10,10]"/>'
            '<node resource-id="  " bounds="[0,0][10,10]"/>'
            '</hierarchy>'
        )
        parsed = fn(xml_text)
        problems: list[str] = []
        if "dock_bounds_anchor" not in parsed or parsed.get("dock_bounds_anchor") != (1, 2, 30, 40):
            problems.append(f"rsplit 未取到最后一个 :id/ 后段，实测 {parsed}")
        if len(parsed) != 1:
            problems.append(f"空 tag 不应入库: {parsed}")
        self.assert_no_problems(problems, "parse_uiautomator_bounds tag 解析失败明细")

    def test_png_grayscale_valid(self):
        raw = (
            bytes([0, 10, 20, 30, 40])
            + bytes([0, 50, 60, 70, 80])
            + bytes([0, 90, 100, 110, 120])
            + bytes([0, 130, 140, 150, 160])
        )
        with tempfile.TemporaryDirectory() as td:
            png = pathlib.Path(td) / "gray.png"
            png.write_bytes(make_png(4, 4, 0, raw))
            err, decoded = call_safely(audit_metrics.read_png, png)
            self.assertIsNone(err, f"合法 8-bit 灰度 PNG 不应拒绝: {err}")
            w, h, rows = decoded
            self.assertEqual((w, h), (4, 4))
            self.assertEqual(rows[0][0], (10, 10, 10))
            self.assertEqual(rows[0][3], (40, 40, 40))
            p = run_python(["scripts/audit_metrics.py", "--screenshot", str(png), "--expect", "any"])
            self.assertEqual(p.returncode, 0, p.stdout + p.stderr)

    def test_png_filter_type_and_raw_length_validation(self):
        cases = [
            ("bad_ftype", 2, 1, bytes([5, 1, 2, 3, 4, 5, 6]), False),
            ("extra_raw", 2, 1, b"\x00" + bytes(range(12)), True),
            ("short_raw", 2, 2, b"\x00" + b"\x01" * 6 + b"\x00", True),
        ]
        problems: list[str] = []
        with tempfile.TemporaryDirectory() as td:
            for name, w, h, raw, check_len_msg in cases:
                png = pathlib.Path(td) / f"{name}.png"
                png.write_bytes(make_png(w, h, 2, raw))
                err, _ = call_safely(audit_metrics.read_png, png)
                p = run_python(["scripts/audit_metrics.py", "--screenshot", str(png), "--expect", "any"])
                if err != "ValueError":
                    problems.append(f"{name} 纯函数异常类型应为 ValueError，实测 {err}")
                if p.returncode == 0 or "[FAIL]" not in p.stdout:
                    problems.append(f"{name} CLI 应 FAIL，实测 rc={p.returncode}")
                if check_len_msg and "解压长度" not in p.stdout:
                    problems.append(f"{name} CLI 输出应说明解压长度不符，实测尾段={p.stdout[-160:]!r}")
        self.assert_no_problems(problems, "PNG 严格解码失败明细")

    def test_parse_included_modules_ignores_block_comments(self):
        fn = audit_v10.parse_included_modules
        settings_text = (
            '/*\n include(":feature:extra")\n */\n'
            'include(":app", /* ":core:fake" */ ":core:model")\n'
            '// include(":feature:commented")\n'
            'include(\n    ":core:scene",\n)\n'
        )
        self.assertEqual(fn(settings_text), [":app", ":core:model", ":core:scene"])

    def test_audit_v10_link_scanner_ignores_code_and_checks_file_urls(self):
        fn = getattr(audit_v10, "find_broken_local_links", None)
        if not callable(fn):
            self.fail("缺少纯函数接口 audit_v10.find_broken_local_links")
        with tempfile.TemporaryDirectory() as td:
            base = pathlib.Path(td)
            (base / "真实 文件.md").write_text("ok", encoding="utf-8")
            ok_enc = urllib.parse.quote("真实 文件.md")
            bad_enc = urllib.parse.quote("不存在 文件.md")
            text = (
                f"[正常链接]({ok_enc})\n"
                "[坏 file 链接](file:///definitely_missing_xinghou_999.md)\n"
                f"[坏编码链接]({bad_enc})\n"
                "`[行内代码示例](file:///inside_inline_code)`\n"
                "```markdown\n[围栏代码示例](file:///inside_fenced_code)\n```\n"
            )
            errors = fn(text, base, "unit.md")
            self.assertEqual(len(errors), 2, f"只应抓 2 个正文坏链接，实测 {errors}")
            joined = "\n".join(errors)
            self.assertIn("file:///definitely_missing_xinghou_999.md", joined)
            self.assertIn(bad_enc, joined)
            self.assertNotIn("inside_inline_code", joined)
            self.assertNotIn("inside_fenced_code", joined)


def local_link_errors(path: pathlib.Path, text: str | None = None) -> list[str]:
    body = path.read_text(encoding="utf-8-sig") if text is None else text
    body = re.sub(r"```.*?```", "", body, flags=re.S)
    body = re.sub(r"`[^`\n]*`", "", body)
    errors: list[str] = []
    for m in re.finditer(r"\[[^\]]*\]\(([^)]+)\)", body):
        raw = m.group(1).strip()
        if re.match(r"^(https?://|mailto:|#)", raw):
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
            "19_v35_工作流切换交接文档.md",
            "archive/18_v34_工作流切换交接文档.md",
            "archive/14_v10_历史审计与旧待办底稿.md",
            "Task 1 至 Task 16 全部完成",
            "fast-forward 合并到本分支最终提交",
            "## 已拍板覆盖记录",
            "## 延期登记",
            "## 验证基线与命令",
            "hash 见 git log",
            "c13_20261225",
        ]:
            self.assertIn(needle, text)
        for forbidden in ("## 0A.", "## 0B.", "\u00b7", "8 个模块", "## 0. "):
            self.assertNotIn(forbidden, text)
        self.assertGreater(path.stat().st_size, 2000)
        rows = []
        in_plan_list = False
        for line in text.splitlines():
            if line.startswith("## "):
                in_plan_list = line.startswith("## 现行批次 Plan List")
                continue
            if not in_plan_list:
                continue
            m = re.match(r"^\|\s*(\d+)\s*\|\s*([^|]+)\|\s*([^|]+)\|", line)
            if m:
                rows.append((int(m.group(1)), m.group(2).strip(), m.group(3).strip()))
        self.assertEqual([r[0] for r in rows], list(range(1, 17)), rows)
        for idx in range(16):
            self.assertIn("已完成", rows[idx][2])
            self.assertIn("hash 见 git log", rows[idx][2])
        row16 = rows[15][2]
        for evidence in ("64/64", "212/212", "c13_20261225", "77 张 PNG", "85 项全 PASS",
                         "TalkBack", "118.57s", "失败 0"):
            self.assertIn(evidence, row16)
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

        # docs/18 与 v3.3 截图已归档；docs/19 与 c13 矩阵为现行基线
        self.assertFalse((ROOT / "docs/18_v34_工作流切换交接文档.md").exists())
        archived_18 = ROOT / "docs/archive/18_v34_工作流切换交接文档.md"
        self.assertTrue(archived_18.is_file(), str(archived_18))
        self.assertEqual(local_link_errors(archived_18), [])
        self.assertIn("仅历史参考", archived_18.read_text(encoding="utf-8-sig"))
        self.assertTrue((ROOT / "docs/19_v35_工作流切换交接文档.md").is_file())
        self.assertFalse((ROOT / "docs/screenshots/v33_20261225").exists())
        self.assertTrue((ROOT / "docs/archive/screenshots_v33_20261225/01_home_mars_top.png").is_file())
        c13_dir = ROOT / "docs/screenshots/c13_20261225"
        self.assertEqual(len(list(c13_dir.glob("*.png"))), 77)
        self.assertEqual(len(list((c13_dir / "bounds").glob("*.xml"))), 77)
        self.assertEqual(len(list((c13_dir / "frames").glob("*.png"))), 25)
        for name in ("metrics_results.json", "scenario_manifest.json", "captures_manifest.json",
                     "frames_manifest.json", "talkback_traversal.json", "talkback_probe_output.txt",
                     "scene_paths_log.txt", "perf/perf_results.json", "perf/lowend.json", "perf/monkey.json"):
            self.assertTrue((c13_dir / name).is_file(), name)

    def test_docs_root_only_handover_and_todo(self):
        root_md = sorted(p.name for p in (ROOT / "docs").glob("*.md"))
        self.assertEqual(root_md, [
            "14_v10_全量交叉审计与下一步待办.md",
            "19_v35_工作流切换交接文档.md",
        ])
        for name in (
            "00_Android原生行星天气App详细方案.md",
            "01_行星温度与气候建模规格.md",
            "02_数据抓取与校对报告.md",
            "03_动态天空与主题规范.md",
            "04_v06_气候模型与回测报告.md",
            "08_v10_离线数据包与极简天气UI方案.md",
            "10_v10_工程架构与骨架说明.md",
            "20_v36_体验修复与场景性能审计方案.md",
            "21_v37_视觉特效落地与小米天气APK参考分析.md",
            "22_v37_GLES渲染层调研与实施排期.md",
            "23_v38_真实感审计与渲染优化方案.md",
        ):
            self.assertTrue((ROOT / "docs/archive" / name).is_file(), name)
        d21 = (ROOT / "docs/archive/21_v37_视觉特效落地与小米天气APK参考分析.md").read_text(encoding="utf-8-sig")
        for needle in ("## 10. 交互、过渡与页面切换动画专项审计", "HomeToCityListAnimationInfo", "alpha_enter", "spring_phy_default", "视觉样式清单"):
            self.assertIn(needle, d21)
        d14 = (ROOT / "docs/14_v10_全量交叉审计与下一步待办.md").read_text(encoding="utf-8-sig")
        for needle in ("| E1 |", "| E2 |", "共享元素", "预测返回", "archive/21_v37_视觉特效落地与小米天气APK参考分析.md"):
            self.assertIn(needle, d14)

    def test_live_doc_references_and_module_counts(self):
        rel_docs = [
            "README.md",
            "docs/archive/00_Android原生行星天气App详细方案.md",
            "docs/archive/01_行星温度与气候建模规格.md",
            "docs/archive/03_动态天空与主题规范.md",
            "docs/archive/04_v06_气候模型与回测报告.md",
            "docs/archive/08_v10_离线数据包与极简天气UI方案.md",
            "docs/archive/10_v10_工程架构与骨架说明.md",
            "docs/19_v35_工作流切换交接文档.md",
            "docs/archive/18_v34_工作流切换交接文档.md",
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

        for rel in ("README.md", "docs/archive/03_动态天空与主题规范.md", "docs/archive/08_v10_离线数据包与极简天气UI方案.md", "docs/19_v35_工作流切换交接文档.md", "docs/archive/18_v34_工作流切换交接文档.md", "docs/superpowers/specs/2026-12-24-xinghou-visual-language-v3-design.md"):
            text = (ROOT / rel).read_text(encoding="utf-8-sig")
            self.assertNotIn("docs/14 0A", text, rel)
            self.assertNotIn("docs/14 0B", text, rel)
            self.assertNotIn("第 0 节](14_v10", text, rel)
            self.assertNotIn("](14_v10_全量交叉审计与下一步待办.md) 第", text, rel)

        v3 = (ROOT / "docs/superpowers/specs/2026-12-24-xinghou-visual-language-v3-design.md").read_text(encoding="utf-8-sig")
        v3_head = "\n".join(v3.splitlines()[:8])
        self.assertIn("[v3.4 至 C13 批准规格](2026-12-25-v34-to-c13-approved-design.md)", v3_head)
        self.assertIn("批准规格", v3_head)
        self.assertIn("为准", v3_head)
        self.assertIn("本文仅保留未被覆盖的设计史", v3_head)
        v3_dup_count = v3.count("本文仅保留未被覆盖的设计史")

        d18 = (ROOT / "docs/archive/18_v34_工作流切换交接文档.md").read_text(encoding="utf-8-sig")
        self.assertIn("](../superpowers/plans/2026-12-25-v34-to-c13-execution-plan.md)", d18)
        self.assertIn("docs/19", d18)
        self.assertIn("取代", d18)
        self.assertIn("9 个 Gradle 模块", d18)

        d19 = (ROOT / "docs/19_v35_工作流切换交接文档.md").read_text(encoding="utf-8-sig")
        for needle in (
            "本交接文档所在提交",
            "10 个 Gradle 模块",
            "](superpowers/plans/2026-12-25-v34-to-c13-execution-plan.md)",
            "docs/screenshots/c13_20261225",
            "145/145",
            "166/166",
            "212/212",
            "118.57s",
            "TalkBack",
            "N1 系统通知",
            "N2 桌面小组件",
            "特殊天体伪太阳高度",
            "不 push",
            "docs/14",
        ):
            self.assertIn(needle, d19)

        archive_readme = (ROOT / "docs/archive/README.md").read_text(encoding="utf-8-sig")
        for name in [
            "14_v10_历史审计与旧待办底稿.md",
            "18_v34_工作流切换交接文档.md",
            "19_v35_工作流切换交接文档.md",
            "screenshots_v33_20261225",
            "c13_20261225",
            "2026-12-25-v32-audit-implementation.md",
            "2026-12-25-v33-unified-plan.md",
            "2026-12-25-v33-editorial-layout-2-design.md",
        ]:
            self.assertIn(name, archive_readme)
        self.assertIn("](../superpowers/plans/2026-12-25-v34-to-c13-execution-plan.md)", archive_readme)
        self.assertIn("C13", archive_readme)

        readme = (ROOT / "README.md").read_text(encoding="utf-8-sig")
        self.assertIn("10 个模块", readme)
        self.assertIn("19_v35_工作流切换交接文档.md", readme)
        self.assertIn("docs/screenshots/c13_20261225/", readme)
        metrics_line = next((l for l in readme.splitlines() if "audit_metrics.py" in l), "")
        self.assertIn("audit_metrics.py", metrics_line)
        self.assertIn("14 项", metrics_line)

        shots_readme = (ROOT / "docs/screenshots/README.md").read_text(encoding="utf-8-sig")
        for needle in ("c13_20261225", "archive/screenshots_v33_20261225", "77 张 PNG",
                       "metrics_results.json", "85 项", "frames_manifest.json",
                       "perf/perf_results.json", "talkback_traversal.json",
                       "capture_c13_acceptance.py", "不向 UI 填充假数据"):
            self.assertIn(needle, shots_readme)

        d10 = (ROOT / "docs/archive/10_v10_工程架构与骨架说明.md").read_text(encoding="utf-8-sig")
        self.assertIn("10 个 Gradle 模块", d10)
        self.assertIn("161 项", d10)
        self.assertIn("11 项", d10)
        self.assertIn("17 项", d10)
        self.assertIn("共 258 项", d10)
        self.assertIn("docs/screenshots/c13_20261225", d10)
        self.assertIn("19_v35_工作流切换交接文档.md", d10)
        self.assertNotIn("`:core:domain` 77 项", d10)
        tail_problems: list[str] = []
        if v3_dup_count != 1:
            tail_problems.append(f"M7 顶部优先级说明重复 {v3_dup_count} 次")
        scene_lines = [l for l in d10.splitlines() if "SceneRuntimeTest.kt" in l and "项" in l]
        if not scene_lines:
            tail_problems.append("未找到 SceneRuntimeTest 项数说明行")
        for line in scene_lines:
            if "10 项" in line or "11 项" not in line or "SceneRuntimeTest.kt`（10 项）" in line:
                tail_problems.append(f"M7 SceneRuntimeTest 项数残留错误: {line}")
        if tail_problems:
            self.fail("\n".join(tail_problems))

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

        self.assertIn("docs/14_v10_全量交叉审计与下一步待办.md", required)
        self.assertIn("docs/19_v35_工作流切换交接文档.md", required)
        self.assertIn("docs/archive/18_v34_工作流切换交接文档.md", required)
        self.assertNotIn("docs/18_v34_工作流切换交接文档.md", required)
        self.assertIn("docs/screenshots/c13_20261225/metrics_results.json", required)
        self.assertIn("docs/screenshots/c13_20261225/scenario_manifest.json", required)
        self.assertIn("docs/archive/screenshots_v33_20261225/01_home_mars_top.png", required)

        p = run_python(["scripts/audit_v10.py"])
        self.assertEqual(p.returncode, 0, p.stdout[-3000:] + p.stderr)


def _good_task2_guard_files() -> dict[str, str]:
    return {
        "home": (
            "val paused = show15DaySheet || selectedAdvice != null\n"
            "if (show15DaySheet) { FifteenDaySheet(body = body, onDismiss = { show15DaySheet = false }) }\n"
        ),
        "settings": (
            "var showCredits by remember { mutableStateOf(false) }\n"
            "if (showCredits) { XinghouSheet(onDismissRequest = { showCredits = false }) { dismiss ->\n"
            "    XinghouSheetHeader(title = \"素材与许可\", onClose = dismiss)\n"
            "} }\n"
        ),
        "sheet": (
            "val latestOnDismiss by rememberUpdatedState(onDismissRequest)\n"
            "fun dismiss() {\n"
            "    if (!closing) closing = true\n"
            "}\n"
            "BackHandler { dismiss() }\n"
            "LaunchedEffect(closing, motionEnabled) {\n"
            "    if (closing) latestOnDismiss()\n"
            "}\n"
            ".onSizeChanged { measuredHeightPx = it.height }\n"
            "if (shouldDismissSheetOnDrag(dragAnim.value, 90.dp.toPx())) dismiss()\n"
        ),
        "process_card": (
            "import com.xinghou.core.domain.climate.ProcessSummary\n"
            "internal fun ProcessCard(summary: ProcessSummary) {\n"
            "    Text(summary.headline)\n"
            "    Text(summary.caption)\n"
            "}\n"
        ),
        "process_policy": (
            "fun processSummary(body: CelestialBody): ProcessSummary? {\n"
            "    val m = body.metrics\n"
            "    return if (body.parentBodyId == \"earth\" && m.precipProbabilityPct != null) {\n"
            "        ProcessSummary(\"降水过程\", body.condition, \"云量 ${m.cloudCoverPct}%\")\n"
            "    } else null\n"
            "}\n"
        ),
        "instrument": (
            "internal fun InstrumentGrid(body: CelestialBody, unit: TemperatureUnit) {\n"
            "    val cards = instrumentCardsFor(body, unit)\n"
            "    when (cards[0].visual) { InstrumentVisual.PRESSURE -> Unit; else -> Unit }\n"
            "}\n"
        ),
        "life_sheet": (
            "AdviceGlyph(\n"
            '    modifier = Modifier.size(ComponentTokens.Advice.iconSize).testTag("life_day_icon_$index"),\n'
            "    phaseOrdinal = advice.icon.ordinal + index * 5,\n"
            ")\n"
        ),
        "design_gradle": 'implementation(project(":core:model"))\n',
    }


def _old_task2_guard_files() -> dict[str, str]:
    return {
        "home": (
            "import androidx.activity.compose.BackHandler\n"
            "val paused = show15DaySheet || selectedAdvice != null || selectedAlert != null\n"
            "BackHandler(enabled = paused) {\n"
            "    when {\n"
            "        selectedAlert != null -> selectedAlert = null\n"
            "        selectedAdvice != null -> selectedAdvice = null\n"
            "        show15DaySheet -> show15DaySheet = false\n"
            "    }\n"
            "}\n"
        ),
        "settings": (
            "import androidx.activity.compose.BackHandler\n"
            "BackHandler(enabled = showCredits) { showCredits = false }\n"
        ),
        "sheet": (
            "var dragPx by remember { mutableFloatStateOf(0f) }\n"
            "fun dismiss() {\n"
            "    if (closing) return\n"
            "    closing = true\n"
            "    if (!motionEnabled) {\n"
            "        onDismissRequest()\n"
            "    } else {\n"
            "        scope.launch {\n"
            "            progress.animateTo(0f, MotionTokens.SheetOut)\n"
            "            onDismissRequest()\n"
            "        }\n"
            "    }\n"
            "}\n"
            "onDragEnd = { if (dragPx > 90.dp.toPx()) dismiss() else dragPx = 0f }\n"
        ),
        "process_card": (
            "internal fun processSummary(body: CelestialBody): ProcessSummary? {\n"
            "    val m = body.metrics\n"
            "    val cond = body.condition\n"
            "    val isEarth = body.parentBodyId == \"earth\" || body.id.startsWith(\"earth_\")\n"
            "    return when {\n"
            "        isEarth && m.precipProbabilityPct != null -> {\n"
            "            val prob = m.precipProbabilityPct!!\n"
            "            if (prob >= 35) ProcessSummary(\"降水过程\", \"预计有降水\", \"降水概率 $prob%  云量 ${m.cloudCoverPct}%\")\n"
            "            else ProcessSummary(\"降水过程\", \"短时间内无降水\", \"降水概率 $prob%\")\n"
            "        }\n"
            "        else -> null\n"
            "    }\n"
            "}\n"
        ),
        "process_policy": "",
        "instrument": (
            "val prob = body.alerts.firstOrNull()?.probabilityPct ?: body.forecast.firstOrNull()?.probability\n"
            "InstrumentCardData(\"活动与概率\", body.condition, probCaption, InstrumentKind.SCALE, 0.5f)\n"
        ),
        "life_sheet": (
            "val adviceText = dayAdviceLabel(day, advice, index, special)\n"
            "XinghouText(text = adviceText, maxLines = 2)\n"
            "private fun dayAdviceLabel(day: ForecastDay, advice: LifeAdvice, index: Int, special: Boolean): String = advice.label\n"
        ),
        "design_gradle": 'implementation(project(":core:model"))\n',
    }


class Task2StaticGuardTest(unittest.TestCase):
    def require_guard_fn(self):
        fn = getattr(audit_deep, "check_sheet_and_probability_guards", None)
        if not callable(fn):
            self.fail("缺少纯函数接口 audit_deep.check_sheet_and_probability_guards")
        return fn

    @staticmethod
    def find_ok(results: list[tuple[str, bool, str]], keyword: str) -> bool:
        matched = [row for row in results if keyword in row[0]]
        if len(matched) != 1:
            raise AssertionError(f"关键字 {keyword!r} 匹配到 {len(matched)} 条守卫: {results}")
        return matched[0][1]

    def test_new_guards_pass_good_fixture_and_reject_old_and_mutated(self):
        fn = self.require_guard_fn()
        good = _good_task2_guard_files()
        good_results = fn(good)
        bad_in_good = [(n, d) for n, ok, d in good_results if not ok]
        self.assertEqual(bad_in_good, [], f"正对照应全部 PASS: {bad_in_good}")
        self.assertGreaterEqual(len(good_results), 6)

        old_results = fn(_old_task2_guard_files())
        for keyword in ("HomeScreen", "XinghouSheet", "过程摘要", "InstrumentGrid", "LifeAdviceSheet"):
            self.assertFalse(
                self.find_ok(old_results, keyword),
                f"迁移前旧源码快照应使 {keyword} 守卫 FAIL: {old_results}",
            )

        lambda_dismiss_variants = [
            "val dismiss: () -> Unit = { closing = true; onDismissRequest() }",
            "val dismiss: () -> Unit = { if (!closing) { closing = true; scope.launch { onDismissRequest() } } }",
            "fun dismiss() { closing = true; latestOnDismiss() }",
        ]
        for variant in lambda_dismiss_variants:
            mutated = dict(good)
            mutated["sheet"] = good["sheet"].replace(
                "fun dismiss() {\n    if (!closing) closing = true\n}", variant
            )
            self.assertNotEqual(mutated["sheet"], good["sheet"])
            self.assertFalse(self.find_ok(fn(mutated), "XinghouSheet"), variant)

        other_mutations = [
            ("sheet", good["sheet"].replace("BackHandler { dismiss() }", "BackHandler(enabled = !closing) { dismiss() }"), "XinghouSheet"),
            ("sheet", good["sheet"] + "scope.launch { dragAnim.snapTo(0f) }\n", "XinghouSheet"),
            ("sheet", good["sheet"].replace(".onSizeChanged { measuredHeightPx = it.height }\n", ""), "XinghouSheet"),
            ("home", good["home"] + "// BackHandler\n", "HomeScreen"),
            ("settings", good["settings"] + "BackHandler(enabled = true) {}\n", "HomeScreen"),
            ("process_policy", good["process_policy"] + 'val s = "降水概率 $prob%"\n', "过程摘要"),
            ("process_policy", 'val c = "云量 ${m.precipProbabilityPct}%"', "过程摘要"),
            ("instrument", 'val p = body.forecast.firstOrNull()?.probability\ninstrumentCardsFor(body, unit)', "InstrumentGrid"),
            ("life_sheet", "val daily = dailyAdviceFor(day, advice, special)\nText(text = daily.label)\n", "LifeAdviceSheet"),
            ("life_sheet", good["life_sheet"] + 'modifier = Modifier.fillMaxWidth().testTag("life_day_advice_$index")\n', "LifeAdviceSheet"),
            ("design_gradle", good["design_gradle"] + 'implementation(project(":core:domain"))\n', "designsystem"),
        ]
        for key, value, keyword in other_mutations:
            mutated = dict(good)
            mutated[key] = value
            self.assertFalse(self.find_ok(fn(mutated), keyword), f"{key} -> {keyword} 应 FAIL")

        lambda_good = dict(good)
        lambda_good["sheet"] = good["sheet"].replace(
            "fun dismiss() {\n    if (!closing) closing = true\n}",
            "val dismiss: () -> Unit = { if (!closing) closing = true }",
        )
        self.assertTrue(self.find_ok(fn(lambda_good), "XinghouSheet"), "合法 lambda 形式 dismiss 应 PASS")

        domain_import_sheet = dict(good)
        domain_import_sheet["sheet"] = good["sheet"] + "import com.xinghou.core.domain.motion.foo\n"
        self.assertFalse(self.find_ok(fn(domain_import_sheet), "designsystem"))

    def test_repository_sources_pass_task2_guards(self):
        fn = self.require_guard_fn()
        rel_files = {
            "home": "feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt",
            "settings": "feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt",
            "sheet": "core/designsystem/src/main/java/com/xinghou/core/designsystem/component/XinghouSheet.kt",
            "process_card": "feature/weather/src/main/java/com/xinghou/feature/weather/home/ProcessCard.kt",
            "process_policy": "core/domain/src/main/kotlin/com/xinghou/core/domain/climate/ProcessSummaryPolicy.kt",
            "instrument": "feature/weather/src/main/java/com/xinghou/feature/weather/home/InstrumentGrid.kt",
            "life_sheet": "feature/weather/src/main/java/com/xinghou/feature/weather/sheet/LifeAdviceSheet.kt",
            "design_gradle": "core/designsystem/build.gradle.kts",
        }
        files: dict[str, str] = {}
        for key, rel in rel_files.items():
            p = ROOT / rel
            files[rel] = p.read_text(encoding="utf-8-sig") if p.is_file() else ""
        results = fn(files)
        failures = [f"{name} :: {detail}" for name, ok, detail in results if not ok]
        self.assertEqual(failures, [], "仓库现行源码 Task 2 静态守卫未全过:\n" + "\n".join(failures))


def _good_task3_guard_files() -> dict[str, str]:
    return {
        "home": (
            'HomeSection(title = "生活建议")\n'
            'HomeSection(title = "预警提示")\n'
            "val pageIds = remember(pages) { pages.map { it.id } }\n"
            "snapshotFlow { PagerSyncSnapshot(ids = pageIds, selectedId = selectedId, settledPage = pagerState.settledPage, scrolling = pagerState.isScrollInProgress) }\n"
            "val decision = decidePagerSync(ids = snap.ids, selectedId = snap.selectedId, settledPage = snap.settledPage, isScrollInProgress = snap.scrolling)\n"
            "is PagerSyncDecision.ReportLocal -> onSelectBody(decision.pageId)\n"
            "PagerSyncDecision.ClearPending -> pendingLocalId = null\n"
            "is PagerSyncDecision.ScrollTo -> pagerState.animateScrollToPage(decision.pageIndex)\n"
        ),
        "fifteen": 'title = "15 日预报"\ncloseDescription = "关闭 15 日预报"\n',
        "life_sheet": 'title = "生活建议"\ncloseDescription = "关闭生活建议"\n',
        "alert": 'XinghouSheetHeader(title = "预警提示")\nXinghouText(text = alert.title)\n',
        "footer": 'contentDescription = "数据说明"\n',
        "settings": 'SettingRow(label = "素材与许可")\nXinghouSheetHeader(title = "素材与许可")\n',
        "manage": (
            'text = "目的地管理"\n'
            ".heightIn(min = cardHeight)\n            .clip(shape)\n            .border(\n"
            ".width(revealWidth)\n.background(Color(0xFFD9534F))\n"
            "topEnd = ComponentTokens.Manage.corner * (1f - progress)\n"
            "bottomEnd = ComponentTokens.Manage.corner * (1f - progress)\nclip = true\n"
            "destinationTitleFor(body)\n"
        ),
        "add": (
            "title = destinationTitleFor(body)\nlocation = destinationLocationFor(body)\n"
        ),
        "dock": 'label = "目的地管理"\nlabel = "添加目的地"\n',
        "labels": (
            "fun destinationTitleFor(body: CelestialBody): String\n"
            "fun destinationLocationFor(body: CelestialBody): String\n"
            "fun destinationCardLabelFor(body: CelestialBody): Pair<String, String>\n"
            '"sun_core_center" to "太阳核心"\n"bh_cyg_x1" to "X-1"\n"nova_t_coronae_borealis" to "T CrB"\n'
        ),
        "pager": (
            "sealed interface PagerSyncDecision\n"
            "data class ReportLocal(val pageId: String) : PagerSyncDecision\n"
            "data object ClearPending : PagerSyncDecision\n"
            "data class ScrollTo(val pageIndex: Int) : PagerSyncDecision\n"
            "fun decidePagerSync(ids: List<String>, selectedId: String, settledPage: Int, isScrollInProgress: Boolean): PagerSyncDecision\n"
        ),
    }


def _old_task3_guard_files() -> dict[str, str]:
    old = _good_task3_guard_files()
    old["home"] = (
        'HomeSection(title = "建议")\n'
        'HomeSection(title = "提示")\n'
        "LaunchedEffect(body.id, pages.size, motionEnabled) {\n"
        "    val target = pages.indexOfFirst { it.id == body.id }\n"
        "    if (target >= 0 && pagerState.settledPage != target && !pagerState.isScrollInProgress) {\n"
        "        if (motionEnabled) pagerState.animateScrollToPage(target) else pagerState.scrollToPage(target)\n"
        "    }\n}\n"
    )
    old["fifteen"] = 'title = "15 日天气预报"\ncloseDescription = "关闭 15 日天气预报"\n'
    old["alert"] = 'XinghouSheetHeader(title = alert.title)\n'
    old["footer"] = 'contentDescription = "数据说明与设置"\n'
    old["settings"] = 'SettingRow(label = "完整署名与许可")\nXinghouSheetHeader(title = "素材与许可")\n'
    old["manage"] = (
        'text = "目的地"\n'
        "val shape = RoundedCornerShape(ComponentTokens.Manage.corner)\n"
        ".width(revealWidth)\n.clip(shape)\n"
    )
    old["add"] = (
        "title = destinationTitle(body)\nlocation = destinationLocation(body)\n"
        "private fun destinationTitle(body: CelestialBody): String = body.cleanNameZh\n"
        "private fun destinationLocation(body: CelestialBody): String = body.nameEn\n"
    )
    old["labels"] = ""
    old["pager"] = ""
    return old


class Task3StaticGuardTest(unittest.TestCase):
    def require_guard_fn(self):
        fn = getattr(audit_deep, "check_task3_guards", None)
        if not callable(fn):
            self.fail("缺少纯函数接口 audit_deep.check_task3_guards")
        return fn

    @staticmethod
    def find_ok(results: list[tuple[str, bool, str]], keyword: str) -> bool:
        matched = [row for row in results if keyword in row[0]]
        if len(matched) != 1:
            raise AssertionError(f"关键字 {keyword!r} 匹配到 {len(matched)} 条守卫: {results}")
        return matched[0][1]

    def test_guards_pass_good_and_reject_old_and_mutated(self):
        fn = self.require_guard_fn()
        good = _good_task3_guard_files()
        good_results = fn(good)
        bad = [(n, d) for n, ok, d in good_results if not ok]
        self.assertEqual(bad, [], f"正对照应全部 PASS: {bad}")
        self.assertEqual(len(good_results), 4)

        old_results = fn(_old_task3_guard_files())
        for keyword in ("U12", "U11", "U17", "C6"):
            self.assertFalse(self.find_ok(old_results, keyword), f"旧实现快照应使 {keyword} 守卫 FAIL")

        mutations = [
            ("home", good["home"].replace('title = "生活建议"', 'title = "建议"'), "U12"),
            ("fifteen", good["fifteen"].replace('"15 日预报"', '"15 日天气预报"'), "U12"),
            ("alert", good["alert"].replace('title = "预警提示"', "title = alert.title"), "U12"),
            ("footer", good["footer"].replace('"数据说明"', '"数据说明与设置"'), "U12"),
            ("settings", good["settings"].replace("素材与许可", "完整署名与许可"), "U12"),
            ("manage", good["manage"].replace("            .clip(shape)\n", ""), "U17"),
            ("manage", good["manage"].replace("Color(0xFFD9534F)", "Color(0xCCD9534F)"), "U17"),
            ("manage", good["manage"] + "val deleteShape = RoundedCornerShape(0)\n", "U17"),
            ("manage", good["manage"].replace("topEnd = ComponentTokens.Manage.corner * (1f - progress)", "topEnd = ComponentTokens.Manage.corner"), "U17"),
            ("add", good["add"] + "private fun destinationTitle(body: CelestialBody) = \"\"\n", "U11"),
            ("labels", good["labels"].replace('"bh_cyg_x1" to "X-1"', '"bh_cyg_x1" to "X"'), "U11"),
            ("home", good["home"] + "pagerState.settledPage != target && !pagerState.isScrollInProgress\n", "C6"),
            ("home", good["home"].replace("pagerState.isScrollInProgress", "false"), "C6"),
            ("home", good["home"] + "snapshotFlow { pagerState.settledPage }\n", "C6"),
            ("home", good["home"].replace("decidePagerSync(", "resolvePagerTarget("), "C6"),
            ("pager", good["pager"].replace("fun decidePagerSync(", "fun resolvePagerTarget("), "C6"),
        ]
        for key, value, keyword in mutations:
            mutated = dict(good)
            mutated[key] = value
            self.assertFalse(self.find_ok(fn(mutated), keyword), f"{key} -> {keyword} 应 FAIL")

    def test_repository_sources_pass_task3_guards(self):
        fn = self.require_guard_fn()
        files: dict[str, str] = {}
        for rel in audit_deep.TASK3_GUARD_PATHS.values():
            p = ROOT / rel
            files[rel] = p.read_text(encoding="utf-8-sig") if p.is_file() else ""
        results = fn(files)
        failures = [f"{name} :: {detail}" for name, ok, detail in results if not ok]
        self.assertEqual(failures, [], "仓库现行源码 Task 3 静态守卫未全过:\n" + "\n".join(failures))


def _good_task5_guard_files() -> dict[str, str]:
    return {
        "thumb": (
            "val cacheKey = remember(body, nowMillis) { ScenePreview.key(body, nowMillis) }\n"
            "val image by produceState<ImageBitmap?>(initialValue = ScenePreviewCache.peek(cacheKey), cacheKey) {\n"
            "    value = withContext(Dispatchers.Default) { ScenePreviewCache.load(cacheKey, body, nowMillis) }\n"
            "}\n"
            "ScenePreview.renderPixels(body, epochMillis, pixels, width, height)\n"
            "android.util.LruCache<String, ImageBitmap>(ScenePreview.MAX_CACHE)\n"
        ),
    }


class Task5StaticGuardTest(unittest.TestCase):
    def require_guard_fn(self):
        fn = getattr(audit_deep, "check_task5_guards", None)
        if not callable(fn):
            self.fail("缺少纯函数接口 audit_deep.check_task5_guards")
        return fn

    @staticmethod
    def find_ok(results, keyword):
        matched = [row for row in results if keyword in row[0]]
        if len(matched) != 1:
            raise AssertionError(f"关键字 {keyword!r} 匹配到 {len(matched)} 条守卫: {results}")
        return matched[0][1]

    def test_guards_pass_good_and_reject_old_and_mutated(self):
        fn = self.require_guard_fn()
        good = _good_task5_guard_files()
        good_results = fn(good)
        bad = [(n, d) for n, ok, d in good_results if not ok]
        self.assertEqual(bad, [], f"正对照应全部 PASS: {bad}")
        self.assertEqual(len(good_results), 1)

        old = {
            "thumb": (
                'context.assets.open("offline/thumbs/body_$bodyId.webp")\n'
                "when (kind) { SceneKind.EARTH_NIGHT_CLOUD -> drawPath(ridge, brush) }\n"
            ),
        }
        self.assertFalse(self.find_ok(fn(old), "SceneThumbnail"), "旧图片缩略图实现应 FAIL")

        mutations = [
            ("thumb", good["thumb"] + "val old = BitmapFactory.decodeStream(stream)\n", "SceneThumbnail"),
            ("thumb", good["thumb"] + "when (kind) { SceneKind.EARTH_NIGHT_CLOUD -> drawPath(ridge, brush) }\n", "SceneThumbnail"),
            ("thumb", good["thumb"].replace("withContext(Dispatchers.Default)", "runBlocking"), "SceneThumbnail"),
        ]
        for key, value, keyword in mutations:
            mutated = dict(good)
            mutated[key] = value
            self.assertFalse(self.find_ok(fn(mutated), keyword), f"{key} -> {keyword} 应 FAIL")

    def test_repository_sources_pass_task5_guards(self):
        fn = self.require_guard_fn()
        files = {}
        for rel in audit_deep.TASK5_GUARD_PATHS.values():
            p = ROOT / rel
            files[rel] = p.read_text(encoding="utf-8-sig") if p.is_file() else ""
        results = fn(files)
        failures = [f"{name} :: {detail}" for name, ok, detail in results if not ok]
        self.assertEqual(failures, [], "仓库现行源码 Task 5 静态守卫未全过:\n" + "\n".join(failures))


class WebpDimensionsTest(unittest.TestCase):
    def test_real_scene_and_thumbnail_assets_removed(self):
        self.assertFalse((ROOT / "core/data/src/main/assets/offline/scenes").exists())
        self.assertFalse((ROOT / "core/data/src/main/assets/offline/thumbs").exists())
        self.assertFalse((ROOT / "core/scene/src/main/java/com/xinghou/core/scene/ScenePlate.kt").exists())


def _good_task7_guard_files() -> dict[str, str]:
    return {
        "semantic": (
            "val fa = AccentColorPolicy.resolve(sceneAccent?.toArgb())\n"
            "val accentFunctional = Color(fa.accentArgb)\n"
            "accentFunctional = accentFunctional,\n"
            "onAccent = Color(fa.onAccentArgb),\n"
            "focusRing = accentFunctional.copy(alpha = 0.80f),\n"
        ),
        "accent": (
            "object AccentColorPolicy {\n"
            "    fun resolve(sceneAccentArgb: Long?): FunctionalAccentColors\n"
            "    fun relativeLuminance(argb: Long): Double\n"
            "    fun contrastRatio(foregroundArgb: Long, backgroundArgb: Long): Double\n"
            "    fun mixArgb(first: Long, second: Long, fraction: Float): Long\n"
            "    fun interpolatePagerAccent(accents: List<Long>, position: Float): Long\n"
            "}\n"
        ),
        "home": (
            "val settledAccentArgb = remember(pagerState.settledPage, pageAccents) { pageAccents.getOrElse(pagerState.settledPage) { 0L } }\n"
            "val animatedAccent by xinghouAnimateColorAsState(targetValue = Color(settledAccentArgb), animationSpec = MotionTokens.Transition.color, label = \"sharedAccent\")\n"
            "val sharedColors = remember(animatedAccent) { xinghouColors(animatedAccent) }\n"
            "CompositionLocalProvider(LocalXinghouColors provides sharedColors) {\n"
            "    HorizontalPager(state = pagerState) { pageIndex -> HomePageContent(body = pageBody) }\n"
            "    FloatingDock(pageCount = pageCount)\n"
            "    FifteenDaySheet(body = body)\n"
            "}\n"
        ),
        "hero": "fun HomeHero(body: CelestialBody) {}\n",
        "hourly": "LazyRow(state = listState) { }\n",
        "manage": (
            "val selectionGate = remember { SelectionGate() }\n"
            "var pendingSelectId by remember { mutableStateOf<String?>(null) }\n"
            "isSelected = (pendingSelectId ?: selected?.id) == body.id,\n"
            "delay(selectionFeedbackDelayMillis(motionEnabled))\n"
        ),
        "selection": (
            "fun selectionFeedbackDelayMillis(motionEnabled: Boolean): Long = if (motionEnabled) 180L else 0L\n"
            "class SelectionGate {\n"
            "    private var active = false\n"
            "    fun tryStart(): Boolean = synchronized(this) { if (active) false else { active = true; true } }\n"
            "    fun reset() { synchronized(this) { active = false } }\n"
            "}\n"
        ),
    }


class Task7StaticGuardTest(unittest.TestCase):
    def require_guard_fn(self):
        fn = getattr(audit_deep, "check_task7_guards", None)
        if not callable(fn):
            self.fail("缺少纯函数接口 audit_deep.check_task7_guards")
        return fn

    @staticmethod
    def find_ok(results, keyword):
        matched = [row for row in results if keyword in row[0]]
        if len(matched) != 1:
            raise AssertionError(f"关键字 {keyword!r} 匹配到 {len(matched)} 条守卫: {results}")
        return matched[0][1]

    def test_guards_pass_good_and_reject_old_and_mutated(self):
        fn = self.require_guard_fn()
        good = _good_task7_guard_files()
        good_results = fn(good)
        bad = [(n, d) for n, ok, d in good_results if not ok]
        self.assertEqual(bad, [], f"正对照应全部 PASS: {bad}")
        self.assertEqual(len(good_results), 4)

        old = dict(good)
        old["semantic"] = "accentFunctional = PrimitiveTokens.Aurora,\nonAccent = PrimitiveTokens.OnAurora,\n"
        old["accent"] = ""
        old["home"] = (
            "val animatedAccent by animateColorAsState(targetValue = Color(scene.bodyAccentArgb))\n"
            "val pageColors = xinghouColors(animatedAccent)\n"
            "HorizontalPager(state = pagerState) { pageIndex -> CompositionLocalProvider(LocalXinghouColors provides pageColors) { HomePageContent() } }\n"
        )
        old["manage"] = "scope.launch { weatherRepository.selectBody(body.id); onSelected() }\n"
        old["selection"] = ""
        old["hero"] = "fun HomeHero() { detectHorizontalDragGestures { } }\n"
        old_results = fn(old)
        for keyword in ("U14 accentFunctional", "分页插值", "选中 180ms", "U16"):
            self.assertFalse(self.find_ok(old_results, keyword), f"旧实现应使 {keyword} 守卫 FAIL")

        mutations = [
            ("semantic", good["semantic"].replace("accentFunctional = accentFunctional", "accentFunctional = PrimitiveTokens.Aurora"), "U14 accentFunctional"),
            ("accent", good["accent"].replace("fun interpolatePagerAccent(", "fun interpolateAccent("), "U14 accentFunctional"),
            ("home", good["home"] + "val old = animateColorAsState(x)\n", "分页插值"),
            ("home", good["home"].replace("xinghouAnimateColorAsState(", "animateColorAsState("), "分页插值"),
            ("home", good["home"].replace("pagerState.settledPage", "0"), "分页插值"),
            ("manage", good["manage"].replace("(pendingSelectId ?: selected?.id) == body.id", "selected?.id == body.id"), "选中 180ms"),
            ("selection", good["selection"].replace("180L", "200L"), "选中 180ms"),
            ("hourly", "fun HourlySection() {}\n", "U16"),
            ("home", good["home"].replace("HomePageContent(body = pageBody)", "HomePageContent(body = pageBody) // LazyRow(\n"), "U16"),
        ]
        for key, value, keyword in mutations:
            mutated = dict(good)
            mutated[key] = value
            self.assertFalse(self.find_ok(fn(mutated), keyword), f"{key} -> {keyword} 应 FAIL")

    def test_repository_sources_pass_task7_guards(self):
        fn = self.require_guard_fn()
        files = {}
        for rel in audit_deep.TASK7_GUARD_PATHS.values():
            p = ROOT / rel
            files[rel] = p.read_text(encoding="utf-8-sig") if p.is_file() else ""
        results = fn(files)
        failures = [f"{name} :: {detail}" for name, ok, detail in results if not ok]
        self.assertEqual(failures, [], "仓库现行源码 Task 7 静态守卫未全过:\n" + "\n".join(failures))


class AccentContrastMirrorTest(unittest.TestCase):
    def test_python_mirror_matches_kotlin_fixed_vectors_and_enumerates_catalog(self):
        for scene, expected_accent, expected_on in audit_contrast.ACCENT_FIXED_VECTORS:
            self.assertEqual((expected_accent, expected_on), audit_contrast.resolve_accent(scene), hex(scene))
        colors = audit_contrast.load_scene_accent_colors()
        self.assertEqual(384, len(colors))
        for bid, key, color in colors:
            accent, on_accent = audit_contrast.resolve_accent(color)
            plate = audit_contrast.mix_double(audit_contrast.OBSIDIAN, color, audit_contrast.f32(0.06))
            self.assertGreaterEqual(audit_contrast.contrast_argb(accent, plate), 4.5, f"{bid}/{key}")
            self.assertGreaterEqual(audit_contrast.contrast_argb(accent, audit_contrast.BASALT), 4.5, f"{bid}/{key}")
            self.assertGreaterEqual(audit_contrast.contrast_argb(accent, audit_contrast.VOID), 4.5, f"{bid}/{key}")
            self.assertGreaterEqual(audit_contrast.contrast_argb(accent, on_accent), 4.5, f"{bid}/{key}")


class AuditContrastFalsifiableTest(unittest.TestCase):
    def test_missing_tokens_file_fails_loudly(self):
        checks = audit_contrast.run_audit(tokens_file_exists=False)
        self.assertEqual(2, len(checks), checks)
        failed = [(name, detail) for ok, name, detail in checks if not ok]
        self.assertEqual(1, len(failed), checks)
        self.assertIn("PrimitiveTokens.kt 存在性", failed[0][0])
        self.assertFalse(all(ok for ok, _, _ in checks), "缺失 token 文件时不得全绿")

    def test_real_tokens_file_passes_all_checks(self):
        self.assertTrue(audit_contrast.TOKENS_KT.is_file())
        checks = audit_contrast.run_audit(tokens_file_exists=True)
        self.assertEqual(17, len(checks), checks)
        self.assertTrue(all(ok for ok, _, _ in checks), [c for c in checks if not c[0]])


def _good_task8_guard_files() -> dict[str, str]:
    weather_members = [
        "SUN", "MOON", "CLOUD", "DUST", "RAIN", "SNOW", "CLOUD_SUN", "FLARE",
        "SHOCK", "MAGNETAR", "IRON_RAIN", "METHANE", "PLUME", "GEYSER", "LAVA",
    ]
    advice_members = [
        "SUIT", "SHIELD", "SUN", "THERMO", "WIND", "DUST", "PRESSURE",
        "WATER", "PULSE", "SLEEP", "SIGNAL", "OBSERVE", "EQUIPMENT", "STORM",
    ]
    metric_members = [
        "SUNLIGHT", "PRESSURE", "PHENOMENON", "RADIATION", "VISIBILITY",
        "WIND", "WATER_PRESSURE", "DUST", "TEMPERATURE", "AIR",
    ]
    obs_members = [
        "LIST", "PLUS", "SEARCH", "CLOSE", "BACK", "CHEVRON_DOWN", "LOCATE",
        "RESTORE", "WIND", "VISIBILITY", "DROP", "SUN", "PRESSURE",
    ]
    return {
        "grid": (
            "object GlyphSpec {\n"
            "    const val Viewport = 24f\n"
            "    const val StrokePrimary = 1.75f\n"
            "    const val StrokeEmphasis = 2f\n"
            "    val sizeSmall = 16.dp\n    val sizeCompact = 18.dp\n    val sizeAction = 22.dp\n"
            "    val sizeStandard = 24.dp\n    val sizeAdvice = 28.dp\n}\n"
            "fun GlyphCanvas(modifier: Modifier = Modifier, content: DrawScope.() -> Unit) {\n"
            "    Canvas(modifier = modifier) { val scale = size.minDimension / GlyphSpec.Viewport\n"
            "        withTransform({ scale(scale, scale, pivot = Offset.Zero) }) { content() } }\n}\n"
        ),
        "weather": (
            "\n".join(f"WeatherGlyphKind.{m} -> Unit" for m in weather_members) + "\n"
            "fun WeatherGlyph(kind: WeatherGlyphKind, modifier: Modifier = Modifier, phase: () -> Float = { 0f }) {\n"
            "    GlyphCanvas(modifier = modifier) { Stroke(GlyphSpec.StrokePrimary); Stroke(GlyphSpec.StrokeEmphasis) }\n}\n"
        ),
        "advice": (
            "\n".join(f"AdviceIcon.{m} -> Unit" for m in advice_members) + "\n"
            "fun AdviceGlyph(icon: AdviceIcon, modifier: Modifier = Modifier, color: Color = Color.Unspecified, phase: () -> Float = { 0f }) {\n"
            "    GlyphCanvas(modifier = modifier) { GlyphSpec.StrokePrimary }\n}\n"
        ),
        "metric": (
            "enum class MetricGlyphKind { " + ", ".join(metric_members) + " }\n"
            + "\n".join(f"MetricGlyphKind.{m} -> Unit" for m in metric_members) + "\n"
            "fun MetricGlyph(kind: MetricGlyphKind, modifier: Modifier = Modifier, color: Color = Color.Unspecified, phase: () -> Float = { 0f }) {\n"
            "    GlyphCanvas(modifier = modifier) { GlyphSpec.StrokePrimary }\n}\n"
        ),
        "observatory": (
            "enum class ObservatoryIcon { " + ", ".join(obs_members) + " }\n"
            + "\n".join(f"ObservatoryIcon.{m} -> Unit" for m in obs_members) + "\n"
            "fun ObservatoryGlyph(icon: ObservatoryIcon, modifier: Modifier = Modifier) {\n"
            "    GlyphCanvas(modifier = modifier) { GlyphSpec.StrokePrimary }\n}\n"
        ),
        "alert": (
            "fun AlertGlyph(kind: HazardKind, category: HazardCategory, severity: AlertSeverity, persistent: Boolean, modifier: Modifier = Modifier.size(22.dp)) {\n"
            "    GlyphCanvas(modifier = modifier) {\n"
            "        val severityColor = when (severity) { AlertSeverity.INFO -> colors.statusInfo; AlertSeverity.NOTICE -> colors.statusNotice; AlertSeverity.WARN -> colors.statusWarn; AlertSeverity.SEVERE -> colors.statusSevere }\n"
            "        when (category) { HazardCategory.THERMAL -> Unit; HazardCategory.ATMOSPHERE -> Unit; HazardCategory.WIND -> Unit; HazardCategory.RADIATION -> Unit; HazardCategory.ACTIVITY -> Unit; HazardCategory.ORBITAL -> Unit; HazardCategory.ENVIRONMENT -> Unit }\n"
            "        when (kind) { HazardKind.WARNING -> Unit; HazardKind.RISK -> Unit; HazardKind.WATCH -> Unit }\n"
            "    }\n}\n"
        ),
        "dock": "GlyphCanvas(modifier = Modifier.size(GlyphSpec.sizeAction)) { }\nval heat = ComponentTokens.Dock.buttonSize\n",
        "model": (
            "enum class WeatherGlyphKind { " + ", ".join(weather_members) + " }\n"
            "enum class AdviceIcon { " + ", ".join(advice_members) + " }\n"
        ),
        "atmos": (
            "enum class HazardKind { WARNING, RISK, WATCH }\n"
            "enum class HazardCategory { THERMAL, ATMOSPHERE, WIND, RADIATION, ACTIVITY, ORBITAL, ENVIRONMENT }\n"
        ),
        "icon_script": "PLANET_R = 17.5\nROT = math.radians(-26.0)\nPLANET_CX, PLANET_CY = 54.0, 54.0\nLIGHT_X, LIGHT_Y = 58.0, 50.0\n",
    }


class Task8StaticGuardTest(unittest.TestCase):
    def require_guard_fn(self):
        fn = getattr(audit_deep, "check_task8_guards", None)
        if not callable(fn):
            self.fail("缺少纯函数接口 audit_deep.check_task8_guards")
        return fn

    @staticmethod
    def find_ok(results, keyword):
        matched = [row for row in results if keyword in row[0]]
        if len(matched) != 1:
            raise AssertionError(f"关键字 {keyword!r} 匹配到 {len(matched)} 条守卫: {results}")
        return matched[0][1]

    def test_guards_pass_good_and_reject_old_and_mutated(self):
        fn = self.require_guard_fn()
        good = _good_task8_guard_files()
        good_results = fn(good)
        bad = [(n, d) for n, ok, d in good_results if not ok]
        self.assertEqual(bad, [], f"正对照应全部 PASS: {bad}")
        self.assertEqual(len(good_results), 4)

        old = {
            "grid": "",
            "weather": "fun WeatherGlyph(kind: WeatherGlyphKind, modifier: Modifier = Modifier) { Canvas(modifier = modifier) { Stroke(GlyphTokens.GlyphStrokeBold.toPx()) } }\nWeatherGlyphKind.SUN -> Unit\n",
            "advice": "fun AdviceGlyph(icon: AdviceIcon, modifier: Modifier = Modifier) { Canvas(modifier = modifier) { } }\nAdviceIcon.SUIT -> Unit\n",
            "metric": "enum class MetricGlyphKind { SUNLIGHT }\nfun MetricGlyph(kind: MetricGlyphKind, modifier: Modifier = Modifier) { Canvas(modifier = modifier) { } }\n",
            "observatory": "enum class ObservatoryIcon { LIST }\nfun ObservatoryGlyph(icon: ObservatoryIcon, modifier: Modifier = Modifier) { Canvas(modifier = modifier) { val stroke = Stroke(width = 0.073f) } }\n",
            "alert": "",
            "dock": "Canvas(modifier = Modifier.size(22.dp)) { }\n",
            "model": good["model"],
            "atmos": good["atmos"],
            "icon_script": "PLANET_R = 22.0\n",
        }
        old_results = fn(old)
        for keyword in ("24 网格规范", "枚举分支", "AlertGlyph", "Dock"):
            self.assertFalse(self.find_ok(old_results, keyword), f"旧实现应使 {keyword} 守卫 FAIL")

        mutations = [
            ("grid", good["grid"].replace("StrokePrimary = 1.75f", "StrokePrimary = 1.5f"), "24 网格规范"),
            ("grid", good["grid"].replace("withTransform(", "run("), "24 网格规范"),
            ("weather", good["weather"].replace("WeatherGlyphKind.LAVA -> Unit", ""), "枚举分支"),
            ("weather", good["weather"] + "else -> Unit\n", "枚举分支"),
            ("weather", good["weather"].replace("GlyphSpec.StrokeEmphasis", "1.5f"), "枚举分支"),
            ("advice", good["advice"].replace("phase: () -> Float = { 0f }", ""), "枚举分支"),
            ("metric", good["metric"].replace("MetricGlyphKind.AIR -> Unit", ""), "枚举分支"),
            ("observatory", good["observatory"].replace("GlyphSpec.StrokePrimary", "GlyphTokens.GlyphStroke"), "枚举分支"),
            ("alert", good["alert"].replace("HazardCategory.ORBITAL -> Unit;", ""), "AlertGlyph"),
            ("alert", good["alert"].replace("colors.statusSevere", "colors.inkPrimary"), "AlertGlyph"),
            ("dock", good["dock"].replace("GlyphSpec.sizeAction", "22.dp"), "Dock"),
            ("icon_script", good["icon_script"].replace("PLANET_R = 17.5", "PLANET_R = 20.0"), "Dock"),
        ]
        for key, value, keyword in mutations:
            mutated = dict(good)
            mutated[key] = value
            self.assertFalse(self.find_ok(fn(mutated), keyword), f"{key} -> {keyword} 应 FAIL")

    def test_repository_sources_pass_task8_guards(self):
        fn = self.require_guard_fn()
        files = {}
        for rel in audit_deep.TASK8_GUARD_PATHS.values():
            p = ROOT / rel
            files[rel] = p.read_text(encoding="utf-8-sig") if p.is_file() else ""
        results = fn(files)
        failures = [f"{name} :: {detail}" for name, ok, detail in results if not ok]
        self.assertEqual(failures, [], "仓库现行源码 Task 8 静态守卫未全过:\n" + "\n".join(failures))


def _good_task9_guard_files() -> dict[str, str]:
    return {
        "presentation": (
            "enum class AlertLabelKind { WARNING, RISK, WATCH, ENVIRONMENT }\n"
            "fun alertLabelKind(alert: WeatherAlert): AlertLabelKind\n"
            "fun alertLabelText(kind: AlertLabelKind): String\n"
            "fun alertMetaParts(alert: WeatherAlert, nowMillis: Long): List<String> { alertProbability(alert) }\n"
            "fun resolveAlertInitialIndex(allAlerts: List<WeatherAlert>, initialId: String?): Int?\n"
            "fun orderedAlertIdsForDetail(alerts: List<WeatherAlert>): List<String>\n"
        ),
        "overlay": (
            "sealed interface HomeOverlay {\n"
            "    data object None : HomeOverlay\n"
            "    data class FifteenDay(val bodyId: String) : HomeOverlay\n"
            "    data class Environment(val bodyId: String) : HomeOverlay\n"
            "    data class LifeAdvice(val advice: LifeAdvice, val bodyId: String) : HomeOverlay\n"
            "    data class Alerts(val initialAlertId: String?, val bodyId: String) : HomeOverlay\n"
            "}\n"
            "val HomeOverlay.isVisible: Boolean get() = this != HomeOverlay.None\n"
            "fun bodyForOverlay(pages: List<CelestialBody>, overlay: HomeOverlay, fallback: CelestialBody): CelestialBody = fallback\n"
        ),
        "home": (
            "var overlay by remember { mutableStateOf<HomeOverlay>(HomeOverlay.None) }\n"
            "val paused = overlay.isVisible\n"
            "val activeAlerts = remember(body.alerts) { body.alerts.filterNot { it.persistent } }\n"
            "val persistentAlerts = remember(body.alerts) { body.alerts.filter { it.persistent } }\n"
            "AlertCarousel(alerts = activeAlerts, onAlertClick = { onOpenAlerts(activeAlerts[it].id) })\n"
            "overlay = HomeOverlay.Alerts(initialId, pageBody.id)\n"
            "AlertDetailSheet(alerts = allAlerts, initialIndex = initialIndex, nowMillis = sheetNowMillis, onDismiss = { overlay = HomeOverlay.None })\n"
            "WeatherAlertCard(alert = persistentAlerts.first(), onClick = { onOpenAlerts(null) })\n"
        ),
        "alert": (
            "internal fun WeatherAlertCard(alert: WeatherAlert, nowMillis: Long, onClick: () -> Unit, modifier: Modifier = Modifier, highlighted: Boolean = false, fillHeight: Boolean = false)\n"
            "private val sizeModifier = if (fillHeight) Modifier.fillMaxHeight() else Modifier.height(IntrinsicSize.Min)\n"
            "internal fun AlertCarousel(alerts: List<WeatherAlert>, nowMillis: Long, onAlertClick: (Int) -> Unit, modifier: Modifier = Modifier) {\n"
            "    if (alerts.size == 1) { WeatherAlertCard(alert = alerts.first(), onClick = { onAlertClick(0) }, modifier = modifier.fillMaxWidth()); return }\n"
            "    val cardHeightDp = with(density) { cardHeight.toDp() }\n"
            "    SubcomposeLayout(modifier = modifier.fillMaxWidth()) { constraints ->\n"
            "        HorizontalPager(state = pagerState, pageSize = PageSize.Fill, pageSpacing = 12.dp, modifier = Modifier.height(cardHeightDp)) { page ->\n"
            "            val position = pagerState.currentPage + pagerState.currentPageOffsetFraction\n"
            "            WeatherAlertCard(alert = alerts[page], fillHeight = true, modifier = Modifier.semantics { stateDescription = \"第 ${page + 1} 条，共 ${alerts.size} 条\" })\n"
            "        }\n"
            "    }\n"
            "}\n"
            "internal fun AlertDetailSheet(alerts: List<WeatherAlert>, initialIndex: Int?, nowMillis: Long, onDismiss: () -> Unit) {\n"
            "    val targetId = initialIndex?.let { alerts.getOrNull(it)?.id }\n"
            "    val requester = remember { BringIntoViewRequester() }\n"
            "    LaunchedEffect(targetId) { requester.bringIntoView() }\n"
            "    XinghouSheet(onDismissRequest = onDismiss, heightFraction = 0.90f, fillHeight = false) {\n"
            "        Text(\"预警与风险\"); Text(\"环境提示\")\n"
            "    }\n"
            "}\n"
            "private fun AlertContent(alert: WeatherAlert, nowMillis: Long) {\n"
            "    AlertGlyph(kind = alert.kind, category = alert.category, severity = alert.severity, persistent = alert.persistent)\n"
            "    val labelKind = alertLabelKind(alert); alertLabelText(labelKind)\n"
            "    val meta = alertMetaParts(alert, nowMillis).joinToString(\" / \")\n"
            "    XinghouText(text = alert.title)\n"
            "    XinghouText(text = alert.body, maxLines = 6)\n"
            "    XinghouText(text = action, maxLines = 4)\n"
            "}\n"
        ),
    }


class Task9StaticGuardTest(unittest.TestCase):
    def require_guard_fn(self):
        fn = getattr(audit_deep, "check_task9_guards", None)
        if not callable(fn):
            self.fail("缺少纯函数接口 audit_deep.check_task9_guards")
        return fn

    @staticmethod
    def find_ok(results, keyword):
        matched = [row for row in results if keyword in row[0]]
        if len(matched) != 1:
            raise AssertionError(f"关键字 {keyword!r} 匹配到 {len(matched)} 条守卫: {results}")
        return matched[0][1]

    def test_guards_pass_good_and_reject_old_and_mutated(self):
        fn = self.require_guard_fn()
        good = _good_task9_guard_files()
        good_results = fn(good)
        bad = [(n, d) for n, ok, d in good_results if not ok]
        self.assertEqual(bad, [], f"正对照应全部 PASS: {bad}")
        self.assertEqual(len(good_results), 4)

        old = {
            "presentation": "",
            "overlay": "",
            "home": (
                "var show15DaySheet by remember { mutableStateOf(false) }\n"
                "var selectedAlert by remember { mutableStateOf<WeatherAlert?>(null) }\n"
                "val firstAlert = body.alerts.firstOrNull { !it.persistent }\n"
                "WeatherAlertCard(alert = firstAlert, onClick = { selectedAlert = firstAlert })\n"
                "AlertDetailSheet(alert = alert, onDismiss = { selectedAlert = null })\n"
            ),
            "alert": (
                "internal fun WeatherAlertCard(alert: WeatherAlert, nowMillis: Long, onClick: () -> Unit, modifier: Modifier = Modifier)\n"
                "internal fun AlertDetailSheet(alert: WeatherAlert, onDismiss: () -> Unit) {\n"
                "    XinghouSheet(onDismissRequest = onDismiss, heightFraction = 0.62f) { XinghouSheetHeader(title = \"预警提示\", onClose = dismiss) }\n"
                "}\n"
                "private fun kindLabel(alert: WeatherAlert) = \"预警\"\n"
            ),
        }
        old_results = fn(old)
        for keyword in ("AlertPresentation", "HomeOverlay", "首页活跃预警", "预警卡"):
            self.assertFalse(self.find_ok(old_results, keyword), f"旧实现应使 {keyword} 守卫 FAIL")

        mutations = [
            ("presentation", good["presentation"].replace("alertProbability(alert)", "alert.probabilityPct"), "AlertPresentation"),
            ("presentation", good["presentation"].replace("fun orderedAlertIdsForDetail(", "fun orderedIds("), "AlertPresentation"),
            ("overlay", good["overlay"].replace("val HomeOverlay.isVisible", "val isOpen"), "HomeOverlay"),
            ("home", good["home"] + "val old = body.alerts.firstOrNull { !it.persistent }\n", "首页活跃预警"),
            ("home", good["home"].replace("filter { it.persistent }", "filter { false }"), "首页活跃预警"),
            ("home", good["home"] + "val legacy = \"查看全部 N 条\"\n", "首页活跃预警"),
            ("alert", good["alert"].replace("PageSize.Fill", "PageSize.Fixed(cardWidth)"), "预警卡"),
            ("alert", good["alert"].replace("if (alerts.size == 1)", "if (false)"), "预警卡"),
            ("alert", good["alert"].replace("fillHeight = true", "fillHeight = false"), "预警卡"),
            ("alert", good["alert"].replace("heightFraction = 0.90f", "heightFraction = 0.62f"), "预警卡"),
            ("alert", good["alert"].replace("requester.bringIntoView()", "Unit"), "预警卡"),
            ("alert", good["alert"].replace("maxLines = 4", "maxLines = 1"), "预警卡"),
        ]
        for key, value, keyword in mutations:
            mutated = dict(good)
            mutated[key] = value
            self.assertFalse(self.find_ok(fn(mutated), keyword), f"{key} -> {keyword} 应 FAIL")

    def test_repository_sources_pass_task9_guards(self):
        fn = self.require_guard_fn()
        files = {}
        for rel in audit_deep.TASK9_GUARD_PATHS.values():
            p = ROOT / rel
            files[rel] = p.read_text(encoding="utf-8-sig") if p.is_file() else ""
        results = fn(files)
        failures = [f"{name} :: {detail}" for name, ok, detail in results if not ok]
        self.assertEqual(failures, [], "仓库现行源码 Task 9 静态守卫未全过:\n" + "\n".join(failures))


def _good_task10_guard_files() -> dict[str, str]:
    return {
        "recommendation": (
            "private const val SPECIAL_GROUP = \"special\"\n"
            "fun recommendationGroupOf(body: CelestialBody): String\n"
            "class RecommendationSession(private val seed: Long) {\n"
            "    fun featuredIds(allBodies: List<CelestialBody>, savedIds: Set<String>, count: Int = 16): List<String>\n"
            "}\n"
        ),
        "legacy_featured": "",
        "search_index": (
            "class DestinationSearchIndex private constructor(private val entries: List<Entry>) {\n"
            "    fun search(query: String, scope: SearchScope = SearchScope.ALL, savedIds: Set<String> = emptySet(), featuredIds: Set<String> = emptySet()): List<SearchHit> {\n"
            "        val qNorm = normalizeText(query); val tokenNorms = tokenizeText(query)\n"
            "        for (candidate in expandedNorms) { if (text == candidate) { hit = doc.base + 60 } }\n"
            "        return results\n"
            "    }\n"
            "    companion object {\n"
            "        fun build(bodies: List<CelestialBody>): DestinationSearchIndex = DestinationSearchIndex(bodies.map { Entry(it, docFields(it)) })\n"
            "    }\n"
            "}\n"
            "private fun normalizeText(raw: String): String = Normalizer.normalize(raw, Normalizer.Form.NFKC)\n"
        ),
        "search_entry": (
            "object DestinationSearch {\n"
            "    fun normalize(raw: String): String = normalizeText(raw)\n"
            "    fun search(bodies: List<CelestialBody>, query: String, scope: SearchScope = SearchScope.ALL, savedIds: Set<String> = emptySet(), featuredIds: Set<String> = emptySet()): List<SearchHit> =\n"
            "        DestinationSearchIndex.build(bodies).search(query, scope, savedIds, featuredIds)\n"
            "}\n"
        ),
        "preview_policy": (
            "data class PreviewEntry(val minuteBucket: Long, val body: CelestialBody)\n"
            "fun selectCardDisplayBody(base: CelestialBody, liveSavedById: Map<String, CelestialBody>, previewsById: Map<String, PreviewEntry>, currentMinuteBucket: Long, isSaved: Boolean): CelestialBody = base\n"
            "fun previewTargetIds(filtered: List<CelestialBody>, savedIds: Set<String> = emptySet(), limit: Int = 16): List<String> = emptyList()\n"
        ),
        "repo_api": "interface WeatherRepository {\n    fun computeBodyWeather(bodyId: String, epochMillis: Long): CelestialBody? = null\n}\n",
        "repo_impl": "class OfflineWeatherRepository {\n    override fun computeBodyWeather(bodyId: String, epochMillis: Long): CelestialBody? = null\n}\n",
        "container": "val recommendationSession = RecommendationSession(System.nanoTime())\n",
        "navhost": (
            "LocationsRoute(recommendationSession = container.recommendationSession)\n"
            "AddLocationsRoute(recommendationSession = container.recommendationSession)\n"
        ),
        "add": (
            "val searchIndex = rememberSearchIndex(allBodies)\n"
            "val searchResults by rememberDestinationSearchResults(index = searchIndex, query = query, scope = SearchScope.ALL, savedIds = savedSet, featuredIds = featuredIds)\n"
            "items(filtered, key = { it.id }, contentType = { \"destination\" }) { body -> }\n"
        ),
        "manage": (
            "val searchIndex = rememberSearchIndex(bodies)\n"
            "val searchResults by rememberDestinationSearchResults(index = searchIndex, query = query, scope = SearchScope.ALL, savedIds = savedSet, featuredIds = featuredIds)\n"
            "val previews = rememberSearchPreviewBodies(weatherRepository, previewTargets, query)\n"
            "val displayBody = selectCardDisplayBody(base = body, liveSavedById = liveSavedById, previewsById = previews, currentMinuteBucket = currentMinuteBucket, isSaved = isSaved)\n"
            "itemsIndexed(items = rows, key = { _, row -> row.joinToString(\",\") { it.id } }, contentType = { _, _ -> \"destinationRow\" })\n"
        ),
        "state": (
            "@Composable internal fun rememberSearchIndex(bodies: List<CelestialBody>): DestinationSearchIndex = remember(bodies) { DestinationSearchIndex.build(bodies) }\n"
            "@Composable internal fun rememberDestinationSearchResults(index: DestinationSearchIndex, query: String): State<List<CelestialBody>> = produceState(emptyList()) {\n"
            "    delay(debounceMillis)\n"
            "    val hits = withContext(Dispatchers.Default) { index.search(query) }\n"
            "    value = hits.map { it.body }\n}\n"
            "val semaphore = Semaphore(4)\n"
        ),
    }


class Task10StaticGuardTest(unittest.TestCase):
    def require_guard_fn(self):
        fn = getattr(audit_deep, "check_task10_guards", None)
        if not callable(fn):
            self.fail("缺少纯函数接口 audit_deep.check_task10_guards")
        return fn

    @staticmethod
    def find_ok(results, keyword):
        matched = [row for row in results if keyword in row[0]]
        if len(matched) != 1:
            raise AssertionError(f"关键字 {keyword!r} 匹配到 {len(matched)} 条守卫: {results}")
        return matched[0][1]

    def test_guards_pass_good_and_reject_old_and_mutated(self):
        fn = self.require_guard_fn()
        good = _good_task10_guard_files()
        good_results = fn(good)
        bad = [(n, d) for n, ok, d in good_results if not ok]
        self.assertEqual(bad, [], f"正对照应全部 PASS: {bad}")
        self.assertEqual(len(good_results), 3)

        old = dict(good)
        old["recommendation"] = ""
        old["legacy_featured"] = "object FeaturedDestinations { val Ids = listOf(\"mars_029\") }\n"
        old["search_index"] = ""
        old["search_entry"] = "object DestinationSearch { fun search(bodies: List<CelestialBody>, query: String) = bodies }\n"
        old["preview_policy"] = ""
        old["repo_api"] = "interface WeatherRepository {}\n"
        old["repo_impl"] = "class OfflineWeatherRepository {}\n"
        old["container"] = ""
        old["navhost"] = ""
        old["add"] = "val filtered = DestinationSearch.search(allBodies, query, SearchScope.ALL, savedSet, featuredIds)\nval x = LaunchedEffect(1) {}\n"
        old["manage"] = "val filtered = DestinationSearch.search(bodies, query)\n"
        old_results = fn(old)
        for keyword in ("会话分层", "索引与实时预览", "两页防抖搜索"):
            self.assertFalse(self.find_ok(old_results, keyword), f"旧实现应使 {keyword} 守卫 FAIL")

        mutations = [
            ("recommendation", good["recommendation"].replace("fun featuredIds(", "fun ids("), "会话分层"),
            ("legacy_featured", "object FeaturedDestinations {}\n", "会话分层"),
            ("navhost", good["navhost"].splitlines()[0] + "\n", "会话分层"),
            ("search_index", good["search_index"].replace("val qNorm = normalizeText(query)", "val qNorm = normalizeText(query); val r = Regex(\"x\")"), "索引与实时预览"),
            ("search_index", good["search_index"].replace("for (candidate in expandedNorms)", "for (candidate in expandedNorms) { val n = Normalizer.normalize(query, Normalizer.Form.NFKC) }"), "索引与实时预览"),
            ("search_entry", good["search_entry"].replace("DestinationSearchIndex.build(bodies).search(", "DestinationSearch.search("), "索引与实时预览"),
            ("repo_api", good["repo_api"].replace("fun computeBodyWeather(bodyId: String, epochMillis: Long): CelestialBody? = null", "fun computeBodyWeather(bodyId: String)"), "索引与实时预览"),
            ("add", good["add"] + "val x = DestinationSearch.search(allBodies, query)\n", "两页防抖搜索"),
            ("add", good["add"] + "LaunchedEffect(1) {}\n", "两页防抖搜索"),
            ("manage", good["manage"].replace("rememberSearchPreviewBodies(weatherRepository, previewTargets, query)", "emptyMap()"), "两页防抖搜索"),
            ("state", good["state"].replace("delay(debounceMillis)", "Unit"), "两页防抖搜索"),
        ]
        for key, value, keyword in mutations:
            mutated = dict(good)
            mutated[key] = value
            self.assertFalse(self.find_ok(fn(mutated), keyword), f"{key} -> {keyword} 应 FAIL")

    def test_repository_sources_pass_task10_guards(self):
        fn = self.require_guard_fn()
        files = {}
        for rel in audit_deep.TASK10_GUARD_PATHS.values():
            p = ROOT / rel
            files[rel] = p.read_text(encoding="utf-8-sig") if p.is_file() else ""
        results = fn(files)
        failures = [f"{name} :: {detail}" for name, ok, detail in results if not ok]
        self.assertEqual(failures, [], "仓库现行源码 Task 10 静态守卫未全过:\n" + "\n".join(failures))


def _good_task11_guard_files() -> dict[str, str]:
    required_lines = ["界面字体 Sarasa UI SC（SIL Open Font License 1.1）：字体文件经子集化处理，随包附许可证。"]
    public_lines: list[str] = []
    other_lines = ["气候数据：星候离线气候数据 v2.0", "基础资料：NASA、JPL、USGS、IAU、PDS、ESA 公开资料，版权归原机构"]
    attr = "\n".join(["[REQUIRED]", *required_lines, "[PUBLIC]", *public_lines, "[OTHER]", *other_lines]) + "\n"
    return {
        "script": (
            '"""生成 [REQUIRED] [PUBLIC] [OTHER] 分组署名。"""\n'
            'OFL_FILE = "app/src/main/assets/licenses/SarasaGothic-OFL.txt"\n'
            'FONT_LINE = "界面字体 Sarasa UI SC（SIL Open Font License 1.1）"\n'
            'if "--check" in args:\n    print("不一致")\n'
            'if "\\u00b7" in joined:\n    problems.append("dot")\n'
        ),
        "attribution": attr,
        "parser": (
            "package com.xinghou.feature.settings\n"
            "data class AttributionGroups(val required: List<String>, val publicItems: List<String>, val other: List<String>)\n"
            "fun parseAttribution(text: String): AttributionGroups = AttributionGroups(emptyList(), emptyList(), emptyList())\n"
        ),
        "parser_test": "class AttributionParserTest { }\n",
        "settings": (
            "val attributionGroups = remember(attributionText) { parseAttribution(attributionText) }\n"
            "SelectionContainer { Column { CreditGroupTitle(\"素材与字体署名\"); attributionGroups.required.forEach { CreditRow(it) }; CreditGroupTitle(\"资料来源汇总\") } }\n"
            "var publicExpanded by remember { mutableStateOf(false) }\n"
            "\"展开完整素材署名（${attributionGroups.publicItems.size} 项）\"\n"
            "\"收起完整素材署名\"\n"
            ".heightIn(min = LayoutTokens.touchTargetMin)\n"
            "val arrowDegrees by xinghouAnimateFloatAsState(\n"
            "    targetValue = if (publicExpanded) 180f else 0f,\n"
            "    animationSpec = MotionTokens.StateChange,\n"
            ")\n"
            ".rotate(arrowDegrees)\n"
        ),
        "settings_gradle": "dependencies {\n    testImplementation(libs.junit)\n}\n",
    }


class Task11StaticGuardTest(unittest.TestCase):
    def require_guard_fn(self):
        fn = getattr(audit_deep, "check_task11_guards", None)
        if not callable(fn):
            self.fail("缺少纯函数接口 audit_deep.check_task11_guards")
        return fn

    @staticmethod
    def find_ok(results, keyword):
        matched = [row for row in results if keyword in row[0]]
        if len(matched) != 1:
            raise AssertionError(f"关键字 {keyword!r} 匹配到 {len(matched)} 条守卫: {results}")
        return matched[0][1]

    def test_guards_pass_good_and_reject_old_and_mutated(self):
        fn = self.require_guard_fn()
        good = _good_task11_guard_files()
        good_results = fn(good)
        bad = [(n, d) for n, ok, d in good_results if not ok]
        self.assertEqual(bad, [], f"正对照应全部 PASS: {bad}")
        self.assertEqual(len(good_results), 2)

        old = {
            "script": 'lines.append(f"场景素材 · {pid}：{credit}（{license}）")\n',
            "attribution": "场景素材 · a：x（CC BY 4.0）\n场景素材 · b：y（Public domain）\n",
            "parser": "",
            "parser_test": "",
            "settings": "attribution.forEach { line -> CreditRow(line) }\n",
            "settings_gradle": "dependencies {\n}\n",
        }
        old_results = fn(old)
        for keyword in ("署名资源", "许可 Sheet"):
            self.assertFalse(self.find_ok(old_results, keyword), f"旧实现应使 {keyword} 守卫 FAIL")

        mutations = [
            ("script", good["script"].replace("--check", "--verify"), "署名资源"),
            ("script", good["script"] + "CC BY 4.0\n", "署名资源"),
            ("attribution", good["attribution"].replace("基础资料：NASA、JPL、USGS、IAU、PDS、ESA 公开资料，版权归原机构\n", ""), "署名资源"),
            ("attribution", good["attribution"].replace("climate", "climate") + "x\u00b7y\n", "署名资源"),
            ("settings", good["settings"].replace("SelectionContainer { ", ""), "许可 Sheet"),
            ("settings", good["settings"].replace("publicExpanded", "expanded"), "许可 Sheet"),
            ("parser", good["parser"].replace("fun parseAttribution(", "fun parse("), "许可 Sheet"),
            ("settings_gradle", "dependencies {\n}\n", "许可 Sheet"),
        ]
        for key, value, keyword in mutations:
            mutated = dict(good)
            mutated[key] = value
            self.assertFalse(self.find_ok(fn(mutated), keyword), f"{key} -> {keyword} 应 FAIL")

    def test_repository_sources_pass_task11_guards_and_check_is_idempotent(self):
        fn = self.require_guard_fn()
        files = {}
        for rel in audit_deep.TASK11_GUARD_PATHS.values():
            p = ROOT / rel
            files[rel] = p.read_text(encoding="utf-8-sig") if p.is_file() else ""
        results = fn(files)
        failures = [f"{name} :: {detail}" for name, ok, detail in results if not ok]
        self.assertEqual(failures, [], "仓库现行源码 Task 11 静态守卫未全过:\n" + "\n".join(failures))
        proc = subprocess.run([sys.executable, str(ROOT / "scripts/build_attribution.py"), "--check"],
                              capture_output=True, text=True, encoding="utf-8", errors="replace")
        self.assertEqual(0, proc.returncode, proc.stdout + proc.stderr)


def _good_task12_guard_files() -> dict[str, str]:
    return {
        "converter": (
            "object EnvironmentConverter {\n"
            "    fun equivalentWeightKg(mass: Double, g: Double): Double? = null\n"
            "    fun formatDurationRange(low: Double, high: Double): String? = null\n"
            "    fun parsePositiveDecimal(input: String): Double? = null\n"
            "}\n"
        ),
        "snapshot": (
            "fun buildEnvironmentGroups(body: CelestialBody): List<EnvironmentGroup> {\n"
            "    groups += EnvironmentGroup(\"温度与气压\", emptyList())\n"
            '    val title = "通信时延"\n'
            "    return emptyList()\n"
            "}\n"
        ),
        "converter_test": (
            "class EnvironmentConverterTest {\n"
            "    fun groups() { buildEnvironmentGroups(body) }\n"
            "}\n"
        ),
        "sheet": (
            "XinghouSheet(onDismissRequest = onDismiss, heightFraction = 0.88f) {\n"
            '    XinghouSheetHeader(title = "环境折算", onClose = dismiss)\n'
            "    val groups = remember { buildEnvironmentGroups(body) }\n"
            "    Column(Modifier.verticalScroll(rememberScrollState())) {\n"
            "        var input by rememberSaveable(body.id) { mutableStateOf(\"60\") }\n"
            "        BasicTextField(value = input, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))\n"
            "    }\n"
            "}\n"
        ),
        "home": (
            "HomePageContent(onOpenEnvironment = { overlay = HomeOverlay.Environment(pageBody.id) })\n"
            "is HomeOverlay.Environment -> EnvironmentSheet(body = bodyForOverlay(pages, current, body), unit = unit)\n"
            "Row(Modifier.heightIn(min = LayoutTokens.touchTargetMin).xinghouClickable(onClick = onOpenEnvironment)) {\n"
            '    XinghouText("环境折算")\n'
            "    ObservatoryGlyph(ObservatoryIcon.CHEVRON_DOWN)\n"
            "}\n"
        ),
        "overlay": "sealed interface HomeOverlay {\n    data class Environment(val bodyId: String) : HomeOverlay\n}\n",
        "script": (
            "def orbit_delay_seconds(a, e):\n    return 0.0, 0.0\n"
            "def apply_environment_fields(catalog):\n    return catalog\n"
            "apply_environment_fields(catalog)\n"
            "if '--check' in sys.argv:\n    pass\n"
        ),
        "reference": (
            '{\n  "schema_version": "1.0",\n'
            '  "parentRecords": {"mars": {"fields": {"commDelayOneWaySeconds": {"min": 1.0, "max": 2.0, "method": "orbit_geometry", "sourceUrl": "https://example.org"}}}},\n'
            '  "bodyRecords": {"moon": {"fields": {"commDelayOneWaySeconds": {"min": 1.2, "max": 1.4, "method": "lunar_distance", "sourceUrl": "https://example.org"}}}}\n}\n'
        ),
        "py_test": (
            "REFERENCE = ROOT / 'data/reference/environment_fields_v1.json'\n"
            "MANIFEST = ROOT / 'data/sources_manifest.csv'\n"
            "def recompute_comm(comm):\n    return 0.0, 0.0\n"
        ),
    }


class Task12StaticGuardTest(unittest.TestCase):
    def require_guard_fn(self):
        fn = getattr(audit_deep, "check_task12_guards", None)
        if not callable(fn):
            self.fail("缺少纯函数接口 audit_deep.check_task12_guards")
        return fn

    @staticmethod
    def find_ok(results, keyword):
        matched = [row for row in results if keyword in row[0]]
        if len(matched) != 1:
            raise AssertionError(f"关键字 {keyword!r} 匹配到 {len(matched)} 条守卫: {results}")
        return matched[0][1]

    def test_guards_pass_good_and_reject_old_and_mutated(self):
        fn = self.require_guard_fn()
        good = _good_task12_guard_files()
        good_results = fn(good)
        bad = [(n, d) for n, ok, d in good_results if not ok]
        self.assertEqual(bad, [], f"正对照应全部 PASS: {bad}")
        self.assertEqual(len(good_results), 2)

        old = {
            "converter": "",
            "snapshot": "",
            "converter_test": "",
            "sheet": "",
            "home": "HomePageContent(onOpen15Day = { overlay = HomeOverlay.FifteenDay })\n",
            "overlay": "sealed interface HomeOverlay {\n    data object FifteenDay : HomeOverlay\n}\n",
            "script": "",
            "reference": "{}\n",
            "py_test": "",
        }
        old_results = fn(old)
        for keyword in ("纯函数", "Sheet"):
            self.assertFalse(self.find_ok(old_results, keyword), f"旧实现应使 {keyword} 守卫 FAIL")

        mutations = [
            ("converter", good["converter"].replace("fun formatDurationRange(", "fun formatRange("), "纯函数"),
            ("converter_test", good["converter_test"].replace("class EnvironmentConverterTest", "class Other"), "纯函数"),
            ("script", good["script"].replace("--check", "--verify"), "纯函数"),
            ("reference", good["reference"].replace("https://", "http://"), "纯函数"),
            ("py_test", good["py_test"].replace("sources_manifest.csv", "other.csv"), "纯函数"),
            ("snapshot", good["snapshot"].replace("通信时延", "通信延迟"), "Sheet"),
            ("sheet", good["sheet"].replace('title = "环境折算"', 'title = "折算"'), "Sheet"),
            ("sheet", good["sheet"].replace("BasicTextField(", "TextField("), "Sheet"),
            ("sheet", good["sheet"].replace("XinghouSheet(", "XinghouSheet(\n    val tip = \"模拟\""), "Sheet"),
            ("sheet", good["sheet"].replace("KeyboardType.Decimal", "KeyboardType.Text").replace("XinghouSheet(", "XinghouSheet(\n    val btn = \"±\""), "Sheet"),
            ("home", good["home"].replace("ObservatoryIcon.CHEVRON_DOWN", "ObservatoryIcon.LIST"), "Sheet"),
            ("overlay", good["overlay"].replace("data class Environment(val bodyId: String) : HomeOverlay", ""), "Sheet"),
        ]
        for key, value, keyword in mutations:
            mutated = dict(good)
            mutated[key] = value
            self.assertFalse(self.find_ok(fn(mutated), keyword), f"{key} -> {keyword} 应 FAIL")

    def test_repository_sources_pass_task12_guards_and_check_is_idempotent(self):
        fn = self.require_guard_fn()
        files = {}
        for rel in audit_deep.TASK12_GUARD_PATHS.values():
            p = ROOT / rel
            files[rel] = p.read_text(encoding="utf-8-sig") if p.is_file() else ""
        results = fn(files)
        failures = [f"{name} :: {detail}" for name, ok, detail in results if not ok]
        self.assertEqual(failures, [], "仓库现行源码 Task 12 静态守卫未全过:\n" + "\n".join(failures))
        proc = subprocess.run([sys.executable, str(ROOT / "scripts/build_environment_fields.py"), "--check"],
                              capture_output=True, text=True, encoding="utf-8", errors="replace")
        self.assertEqual(0, proc.returncode, proc.stdout + proc.stderr)


def _good_task13_guard_files() -> dict[str, str]:
    return {
        "model": 'data class EventRateSpec(\n    val mode: String,\n)\n',
        "engine": (
            "data class Profile(\n"
            "    val periodKind: String = \"NONE\",\n"
            "    val eventRate: EventRateSpec? = null,\n"
            ")\n"
            "private fun probability(profile: Profile, windowHours: Double): Int? {\n"
            "    return probabilityWindow(profile.eventRate, windowHours)\n"
            "}\n"
            "private fun watchRate(url: String) = EventRateSpec(mode = \"WATCH\", referenceUrl = url)\n"
            "Pattern.NOVA -> \"低态观测中\" to WeatherGlyphKind.SUN\n"
        ),
        "hazard": (
            "fun poissonAtLeastOnce(ratePerDay: Double, windowHours: Double): Double? = null\n"
            "fun probabilityWindow(spec: EventRateSpec?, hours: Double): Int? = null\n"
        ),
        "engine_test": (
            "class SpecialWeatherEngineTest {\n"
            "    fun t() {\n"
            "        val p = probabilityWindow(spec, 24.0)\n"
            "        val c = probabilityCalibrated\n"
            "        val w = \"WATCH\"\n"
            "    }\n"
            "}\n"
        ),
        "hazard_test": "class HazardProbabilityTest {}\n",
        "catalog": (
            '{"mode": "POISSON", "calibrated": true, "referenceUrl": "https://arxiv.org/abs/2307.11821",\n'
            ' "periodKind": "PRECESSION", "mode": "WATCH", "ratePerDayMin": null,\n'
            ' "periodKind": "SOLAR_DAY", "periodKind": "ORBIT", "orbitPeriodHours": 313.92}\n'
        ),
        "builder": (
            "def event_rate_for(bid):\n    pass\n"
            'SPECIAL = "specialSpec"\nFLAG = "--check"\n'
        ),
        "manifest_builder": 'SOURCE = "gravity2023_sgr_a_flares"\n',
        "backtest": "def build_special_cases():\n    return []\n",
        "report": (
            '{"schema_version": "1.2", "passed": true, "special_cases": [\n'
            '  "bh_ss433:precession_orbit_separation", "bh_sgr_a:poisson_24h", "mars_global_dust_frequency"]}\n'
        ),
        "py_test": (
            "class C12SpecialCalibrationTest:\n"
            "    def test_periods_match_verified_evidence(self):\n"
            "        pass\n"
        ),
        "dto": "val specialSpec: SpecialSpecDto? = null\n",
        "repo": (
            "fun SpecialSpecDto.toSpecialSpec(): SpecialSpec = SpecialSpec()\n"
            "val specialSpec = specialSpec?.toSpecialSpec()\n"
        ),
    }


class Task13StaticGuardTest(unittest.TestCase):
    def require_guard_fn(self):
        fn = getattr(audit_deep, "check_task13_guards", None)
        if not callable(fn):
            self.fail("缺少纯函数接口 audit_deep.check_task13_guards")
        return fn

    @staticmethod
    def find_ok(results, keyword):
        matched = [row for row in results if keyword in row[0]]
        if len(matched) != 1:
            raise AssertionError(f"关键字 {keyword!r} 匹配到 {len(matched)} 条守卫: {results}")
        return matched[0][1]

    def test_guards_pass_good_and_reject_old_and_mutated(self):
        fn = self.require_guard_fn()
        good = _good_task13_guard_files()
        good_results = fn(good)
        bad = [(n, d) for n, ok, d in good_results if not ok]
        self.assertEqual(bad, [], f"正对照应全部 PASS: {bad}")
        self.assertEqual(len(good_results), 2)

        old = {key: "" for key in good}
        old["engine"] = "private fun probability(profile: Profile, phase: Double): Int? { return profile.probabilityBase + wave }\n"
        old["catalog"] = "{}\n"
        old["report"] = '{"schema_version": "1.1"}\n'
        old_results = fn(old)
        for keyword in ("校准概率", "概率输出"):
            self.assertFalse(self.find_ok(old_results, keyword), f"旧实现应使 {keyword} 守卫 FAIL")

        mutations = [
            ("hazard", good["hazard"].replace("fun probabilityWindow(", "fun window("), "校准概率"),
            ("engine_test", good["engine_test"].replace("probabilityWindow(spec, 24.0)", "x"), "校准概率"),
            ("engine", good["engine"].replace("probabilityWindow(profile.eventRate", "probabilityWindow(null"), "校准概率"),
            ("catalog", good["catalog"].replace('"calibrated": true', '"calibrated": false'), "校准概率"),
            ("builder", good["builder"].replace("--check", "--verify"), "校准概率"),
            ("report", good["report"].replace("1.2", "1.1"), "校准概率"),
            ("dto", good["dto"].replace("specialSpec: SpecialSpecDto?", "specialSpec: String?"), "校准概率"),
            ("py_test", good["py_test"].replace("test_periods_match_verified_evidence", "test_x"), "校准概率"),
            ("engine", good["engine"] + "val stale = 8760.0\n", "概率输出"),
            ("engine", good["engine"].replace('Pattern.NOVA -> "低态观测中"', 'Pattern.NOVA -> "新星爆发"'), "概率输出"),
            ("catalog", good["catalog"].replace('"periodKind": "SOLAR_DAY"', '"periodKind": "NONE"'), "概率输出"),
            ("report", good["report"].replace('"bh_sgr_a:poisson_24h", ', ""), "概率输出"),
        ]
        for key, value, keyword in mutations:
            mutated = dict(good)
            mutated[key] = value
            self.assertFalse(self.find_ok(fn(mutated), keyword), f"{key} -> {keyword} 应 FAIL")

    def test_repository_sources_pass_task13_guards_and_check_is_idempotent(self):
        fn = self.require_guard_fn()
        files = {}
        for rel in audit_deep.TASK13_GUARD_PATHS.values():
            p = ROOT / rel
            files[rel] = p.read_text(encoding="utf-8-sig") if p.is_file() else ""
        results = fn(files)
        failures = [f"{name} :: {detail}" for name, ok, detail in results if not ok]
        self.assertEqual(failures, [], "仓库现行源码 Task 13 静态守卫未全过:\n" + "\n".join(failures))
        proc = subprocess.run([sys.executable, str(ROOT / "scripts/build_special_catalog.py"), "--check"],
                              capture_output=True, text=True, encoding="utf-8", errors="replace")
        self.assertEqual(0, proc.returncode, proc.stdout + proc.stderr)


def _good_task14_guard_files() -> dict[str, str]:
    P = audit_deep.TASK14_GUARD_PATHS
    return {
        P["motion"]: (
            "@Composable fun rememberMotionEnabled(): Boolean = LocalMotionEnabled.current\n"
            "fun <T> motionSpec(enabled: Boolean, active: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> = if (enabled) active else snap()\n"
            "@Composable fun xinghouAnimateFloatAsState(targetValue: Float, animationSpec: FiniteAnimationSpec<Float> = MotionTokens.StateChange, label: String = \"\"): State<Float> = animateFloatAsState(targetValue = targetValue, animationSpec = motionSpec(LocalMotionEnabled.current, animationSpec), label = label)\n"
            "@Composable fun xinghouAnimateColorAsState(targetValue: Color, animationSpec: FiniteAnimationSpec<Color> = MotionTokens.Transition.color, label: String = \"\"): State<Color> = animateColorAsState(targetValue = targetValue, animationSpec = motionSpec(LocalMotionEnabled.current, animationSpec), label = label)\n"
            "@Composable fun xinghouAnimateDpAsState(targetValue: Dp, animationSpec: FiniteAnimationSpec<Dp> = tween(180), label: String = \"\"): State<Dp> = animateDpAsState(targetValue = targetValue, animationSpec = motionSpec(LocalMotionEnabled.current, animationSpec), label = label)\n"
            "@Composable fun MotionAnimatedVisibility(visible: Boolean, modifier: Modifier = Modifier, enter: EnterTransition = fadeIn(MotionTokens.Content.enter), exit: ExitTransition = fadeOut(MotionTokens.Content.exit), content: @Composable () -> Unit) { AnimatedVisibility(visible = visible, modifier = modifier, enter = enter, exit = exit) { content() } }\n"
            "@Composable fun <T> MotionAnimatedContent(targetState: T, modifier: Modifier = Modifier, label: String = \"\", content: @Composable (T) -> Unit) { AnimatedContent(targetState = targetState, modifier = modifier, label = label) { state -> content(state) } }\n"
            "@Composable fun LazyItemScope.xinghouAnimateItem(): Modifier = if (LocalMotionEnabled.current) Modifier.animateItem() else Modifier\n"
        ),
        P["glyph_motion"]: (
            "val LocalGlyphMotionPaused = staticCompositionLocalOf { false }\n"
            "fun glyphPhaseOffset(base: Float, ordinal: Int): Float = if (base <= 0f) 0f else (base + ordinal * 0.113f) % 1f\nval PHASE_OFFSET_FADE_CYCLES = 0.08f\n"
            "@Composable fun rememberGlyphPhaseSource(periodMillis: Int, enabled: Boolean = true): () -> Float {\n"
            "    val active = enabled && !paused && periodMillis > 0\n"
            "    val enabledState = rememberUpdatedState(enabled && periodMillis > 0)\n"
            "    val phaseState = remember { mutableFloatStateOf(0f) }\n"
            "    LaunchedEffect(enabled, periodMillis) { if (!enabled || periodMillis <= 0) { phaseState.floatValue = 0f } }\n"
            "    LaunchedEffect(active, periodMillis) {\n"
            "        if (!active) return@LaunchedEffect\n"
            "        while (true) { withFrameMillis { now -> phaseState.floatValue = (phaseState.floatValue + 0.01f) % 1f } }\n"
            "    }\n"
            "    return remember { { if (enabledState.value) phaseState.floatValue else 0f } }\n"
            "}\n"
        ),
        P["motion_tokens"]: (
            "object MotionTokens {\n"
            "    object Feedback\n    object Transition\n    object Content\n    object Follow\n    object Number\n"
            "    object IconLoop { const val weatherPeriodMs = 16_000; const val advicePeriodMs = 6_400; const val metricPeriodMs = 12_000 }\n"
            "}\n"
        ),
        P["theme"]: (
            "const val DefaultMotionEnabled: Boolean = true\n"
            "val LocalMotionEnabled = staticCompositionLocalOf { DefaultMotionEnabled }\n"
        ),
        P["sheet"]: (
            "@Composable fun XinghouSheet(onDismissRequest: () -> Unit, content: @Composable ColumnScope.(requestDismiss: () -> Unit) -> Unit) {\n"
            "    var closeNotified by remember { mutableStateOf(false) }\n"
            "    fun dismiss() { closing = true }\n"
            "    BackHandler { dismiss() }\n"
            "    LaunchedEffect(closing) { if (closing) { if (!closeNotified) { closeNotified = true; latestOnDismiss() } } }\n"
            "    content { dismiss() }\n"
            "}\n"
        ),
        P["state_layer"]: (
            "@Composable internal fun rememberPressScaleAnimatable(interaction: MutableInteractionSource, pressedScale: Float, enabled: Boolean = true): Animatable<Float, AnimationVector1D> {\n"
            "    val motionEnabled = LocalMotionEnabled.current\n"
            "    val scale = remember { Animatable(1f) }\n"
            "    LaunchedEffect(pressed, motionEnabled) { if (motionEnabled) scale.animateTo(pressedScale, MotionTokens.Feedback.press) else scale.snapTo(1f) }\n"
            "    return scale\n"
            "}\n"
            "fun Modifier.xinghouClickable(onClick: () -> Unit): Modifier = composed { val s = rememberPressScaleAnimatable(remember { MutableInteractionSource() }, 0.96f) }\n"
        ),
        P["press_scale"]: (
            "@Composable fun Modifier.pressScale(interactionSource: MutableInteractionSource, pressedScale: Float = 0.96f): Modifier {\n"
            "    val scale = rememberPressScaleAnimatable(interactionSource, pressedScale, enabled = true)\n"
            "    return this.graphicsLayer { scaleX = scale.value; scaleY = scale.value }\n"
            "}\n"
        ),
        P["weather_glyph"]: (
            "@Composable fun WeatherGlyph(kind: WeatherGlyphKind, modifier: Modifier = Modifier, phase: () -> Float = { 0f }) {\n"
            "    GlyphCanvas(modifier = modifier) {\n"
            "        val localPhase = { glyphPhaseOffset(phase(), kind.ordinal) }\n"
            "        val p = localPhase()\n"
            "        val turn = sin(TAU * p)\n"
            "        withTransform({ translate(left = turn, top = 0f) }) { rotate(degrees = p * 360f) { scale(1f + 0.02f * turn, 1f + 0.02f * turn) { drawSun() } } }\n"
            "    }\n"
            "}\n"
        ),
        P["advice_glyph"]: (
            "@Composable fun AdviceGlyph(icon: AdviceIcon, modifier: Modifier = Modifier, phase: () -> Float = { 0f }, phaseOrdinal: Int = icon.ordinal) {\n"
            "    GlyphCanvas(modifier = modifier) {\n"
            "        val localPhase = { glyphPhaseOffset(phase(), phaseOrdinal) }\n"
            "        val wave = sin(AdviceTau * localPhase())\n"
            "        withTransform({ translate(left = 0f, top = wave * 0.55f); scale(1f + 0.015f * wave, 1f + 0.015f * wave) }) { drawAdviceGlyph(icon, color) }\n"
            "    }\n"
            "}\n"
        ),
        P["metric_glyph"]: (
            "@Composable fun MetricGlyph(kind: MetricGlyphKind, modifier: Modifier = Modifier, phase: () -> Float = { 0f }) {\n"
            "    GlyphCanvas(modifier = modifier) {\n"
            "        val localPhase = { glyphPhaseOffset(phase(), kind.ordinal) }\n"
            "        val wave = sin(MetricTau * localPhase())\n"
            "        withTransform({ translate(left = 0f, top = wave * 0.35f); scale(1f + 0.018f * wave, 1f + 0.018f * wave) }) { drawMetricGlyph(kind, color) }\n"
            "    }\n"
            "}\n"
        ),
        P["observatory_glyph"]: (
            "@Composable fun ObservatoryGlyph(icon: ObservatoryIcon, modifier: Modifier = Modifier) { GlyphCanvas(modifier) { drawObservatoryGlyph(icon) } }\n"
        ),
        P["gauges"]: "@Composable fun InstrumentGauges(value: Float, modifier: Modifier = Modifier) { Canvas(modifier) { drawArc() } }\n",
        P["home_hero"]: (
            "val scenePhaseProvider: () -> Float = { if (sceneQuality == SceneQuality.STATIC) 0f else phase.value }\n"
            "SceneState(phase = 0f)\n"
            "SceneHost(state = sceneState, phaseProvider = scenePhaseProvider)\n"
            "WeatherVeil(phase = 0f, phaseProvider = scenePhaseProvider)\n"
            "MotionAnimatedContent(targetState = temperatureText, label = \"heroTemperature\") { text -> XinghouText(text = text, maxLines = 1) }\n"
        ),
        P["home_screen"]: (
            "val pagerScrolling = pagerState.isScrollInProgress\n"
            "CompositionLocalProvider(LocalGlyphMotionPaused provides (paused || pagerScrolling || listState.isScrollInProgress)) { HomeContent() }\n"
            "MotionAnimatedVisibility(visible = scrolled, modifier = Modifier.align(Alignment.TopCenter)) { PinnedBlurHeader() }\n"
        ),
        P["manage"]: (
            "MotionAnimatedVisibility(visible = undoBody != null, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp)) { UndoBar() }\n"
            "LazyColumn(contentPadding = PaddingValues(bottom = LayoutTokens.dockOverlayHeight + LayoutTokens.listBottomInset)) {\n"
            "    items(rows) { Row(modifier = Modifier.fillMaxWidth().then(xinghouAnimateItem())) {} }\n"
            "}\n"
            "if (showResetConfirm) {\n"
            "    XinghouSheet(onDismissRequest = { showResetConfirm = false }, heightFraction = 0.50f) { dismiss ->\n"
            "        XinghouSheetHeader(title = \"恢复默认列表\", onClose = dismiss)\n"
            "        Text(\"将清空当前 ${savedIds.size} 个目的地并恢复 ${SavedDestinations.DefaultIds.size} 个默认目的地，是否继续？\")\n"
            "        Row { Button(onClick = dismiss) {}; Button(onClick = { dismiss() }) {} }\n"
            "    }\n"
            "}\n"
        ),
        P["add"]: (
            "val fill by xinghouAnimateColorAsState(targetValue = color, label = \"addCard\")\n"
            "MotionAnimatedVisibility(visible = notice.isNotBlank()) { Text(notice) }\n"
        ),
        P["settings"]: (
            "val arrowDegrees by xinghouAnimateFloatAsState(targetValue = if (publicExpanded) 180f else 0f, animationSpec = MotionTokens.StateChange, label = \"publicCreditsArrow\")\n"
            "Modifier.rotate(arrowDegrees)\n"
            "MotionAnimatedContent(targetState = value, label = \"settingValue\") { shown -> Text(shown) }\n"
        ),
        P["main"]: "MotionAnimatedVisibility(visible = showSplash, exit = fadeOut(tween(260))) { Splash() }\n",
        P["navhost"]: (
            "val pageIn = motionSpec(motionEnabled, MotionTokens.Transition.pageIn)\n"
            "val pageOut = motionSpec(motionEnabled, MotionTokens.Transition.pageOut)\n"
            "enterTransition = { slideInHorizontally(pageIn) { it } + fadeIn(pageIn) }\n"
            "popEnterTransition = { scaleIn(pageIn, initialScale = 0.96f) + fadeIn(pageIn) }\n"
            "popExitTransition = { scaleOut(pageOut, targetScale = 0.98f) + fadeOut(pageOut) }\n"
        ),
        P["hourly"]: "val weatherPhase = rememberGlyphPhaseSource(MotionTokens.IconLoop.weatherPeriodMs, enabled = LocalMotionEnabled.current)\nWeatherGlyph(kind = kind, phase = weatherPhase)\n",
        P["three_day"]: "val weatherPhase = rememberGlyphPhaseSource(MotionTokens.IconLoop.weatherPeriodMs, enabled = LocalMotionEnabled.current)\nWeatherGlyph(kind = kind, phase = weatherPhase)\n",
        P["instrument_grid"]: "val metricPhase = rememberGlyphPhaseSource(MotionTokens.IconLoop.metricPeriodMs, enabled = LocalMotionEnabled.current)\nMetricGlyph(kind = kind, phase = metricPhase)\n",
        P["life_advice"]: "val advicePhase = rememberGlyphPhaseSource(MotionTokens.IconLoop.advicePeriodMs, enabled = LocalMotionEnabled.current)\nAdviceGlyph(icon = icon, phase = advicePhase)\n",
        P["fifteen_sheet"]: "val weatherPhase = rememberGlyphPhaseSource(MotionTokens.IconLoop.weatherPeriodMs, enabled = LocalMotionEnabled.current)\nWeatherGlyph(kind = kind, phase = weatherPhase)\n",
        P["life_sheet"]: "val advicePhase = rememberGlyphPhaseSource(MotionTokens.IconLoop.advicePeriodMs, enabled = LocalMotionEnabled.current)\nAdviceGlyph(icon = icon, phase = advicePhase)\n",
        P["scene_runtime"]: (
            "interface SceneRenderer { fun Render(state: SceneState, quality: SceneQuality, paused: Boolean, modifier: Modifier, phaseProvider: (() -> Float)? = null) }\n"
            "@Composable fun SceneHost(state: SceneState, quality: SceneQuality, paused: Boolean, modifier: Modifier = Modifier, phaseProvider: (() -> Float)? = null) {}\n"
        ),
        P["shader_scene"]: (
            "@Composable fun WeatherVeil(body: CelestialBody, phase: Float, modifier: Modifier = Modifier, quality: SceneQuality, paused: Boolean, phaseProvider: (() -> Float)? = null) {\n"
            "    val effectivePhase = phaseProvider?.invoke() ?: phase\n"
            "}\n"
        ),
        P["scene_fallback"]: (
            "@Composable fun SceneFallback(body: CelestialBody, phase: Float, modifier: Modifier, layers: SceneLayers, phaseProvider: (() -> Float)? = null) {\n"
            "    val p = phaseProvider?.invoke() ?: phase\n"
            "}\n"
        ),
        P["motion_policy_test"]: (
            "class MotionPolicyTest {\n"
            "    @Test fun motionSpecDisabledReturnsSnapAndEnabledKeepsActiveSpec() { val active = tween<Float>(300); val disabled = motionSpec(false, active) }\n"
            "    @Test fun iconLoopPeriodsStayWithinFourToTwentySeconds() {}\n"
            "}\n"
        ),
    }


class Task14StaticGuardTest(unittest.TestCase):
    def require_guard_fn(self):
        fn = getattr(audit_deep, "check_task14_guards", None)
        if not callable(fn):
            self.fail("缺少纯函数接口 audit_deep.check_task14_guards")
        return fn

    @staticmethod
    def find_ok(results, keyword):
        matched = [row for row in results if keyword in row[0]]
        if len(matched) != 1:
            raise AssertionError(f"关键字 {keyword!r} 匹配到 {len(matched)} 条守卫: {results}")
        return matched[0][1]

    def test_guards_pass_good_and_reject_old_and_mutated(self):
        fn = self.require_guard_fn()
        P = audit_deep.TASK14_GUARD_PATHS
        good = _good_task14_guard_files()
        good_results = fn(good)
        bad = [(n, d) for n, ok, d in good_results if not ok]
        self.assertEqual(bad, [], f"正对照应全部 PASS: {bad}")
        self.assertEqual(len(good_results), 5)

        old = {key: "" for key in good}
        old[audit_deep.TASK14_DEAD_FILES[0]] = "class WeatherUseCases\n"
        old[P["home_hero"]] = "val activeTilt = if (sceneMotion) tilt.value else Offset.Zero\n"
        old[P["manage"]] = 'AlertDialog(onDismissRequest = {}) { Text("恢复默认") }\n'
        old[P["settings"]] = ".rotate(if (publicExpanded) 180f else 0f)\n"
        old_results = fn(old)
        for keyword in ("语义化动效", "HomeHero", "U19", "交互过渡", "死代码"):
            self.assertFalse(self.find_ok(old_results, keyword), f"旧实现应使 {keyword} 守卫 FAIL")

        whitelisted = dict(good)
        whitelisted[P["sheet"]] = good[P["sheet"]] + "val allowed by animateFloatAsState(1f)\n"
        self.assertTrue(self.find_ok(fn(whitelisted), "语义化动效"), "白名单文件内裸 API 应放行")

        mutations = [
            ("motion", good[P["motion"]].replace("fun <T> MotionAnimatedContent(", "fun <T> Content("), "语义化动效"),
            ("motion_tokens", good[P["motion_tokens"]].replace("weatherPeriodMs", "weatherPeriod"), "语义化动效"),
            ("theme", good[P["theme"]].replace("DefaultMotionEnabled: Boolean = true", "DefaultMotionEnabled: Boolean = false"), "语义化动效"),
            ("state_layer", good[P["state_layer"]].replace("Animatable(1f)", "Animatable(0.9f)"), "语义化动效"),
            ("press_scale", good[P["press_scale"]] + "val dup = Animatable(1f)\n", "语义化动效"),
            ("motion_policy_test", good[P["motion_policy_test"]].replace("class MotionPolicyTest", "class OtherTest"), "语义化动效"),
            ("add", good[P["add"]] + "val bad by animateDpAsState(1.dp)\n", "语义化动效"),
            ("home_hero", good[P["home_hero"]] + "val activeTilt = if (sceneMotion) tilt.value else Offset.Zero\n", "HomeHero"),
            ("home_hero", good[P["home_hero"]].replace("phaseProvider = scenePhaseProvider", "phaseProvider = null"), "HomeHero"),
            ("home_hero", good[P["home_hero"]].replace("MotionAnimatedContent(", "AnimatedContent("), "HomeHero"),
            ("shader_scene", good[P["shader_scene"]].replace("phaseProvider?.invoke()", "phase"), "HomeHero"),
            ("scene_fallback", good[P["scene_fallback"]].replace("phaseProvider?.invoke()", "phase"), "HomeHero"),
            ("glyph_motion", good[P["glyph_motion"]].replace("if (enabledState.value) phaseState.floatValue else 0f", "if (activeState.value) phaseState.floatValue else 0f"), "U19"),
            ("glyph_motion", good[P["glyph_motion"]].replace("if (!active) return@LaunchedEffect", "if (!active) { phaseState.floatValue = 0f; return@LaunchedEffect }"), "U19"),
            ("weather_glyph", good[P["weather_glyph"]].replace("glyphPhaseOffset(phase(), kind.ordinal)", "0f"), "U19"),
            ("advice_glyph", good[P["advice_glyph"]].replace("glyphPhaseOffset(phase(), phaseOrdinal)", "0f"), "U19"),
            ("metric_glyph", good[P["metric_glyph"]].replace("glyphPhaseOffset(phase(), kind.ordinal)", "0f"), "U19"),
            ("observatory_glyph", good[P["observatory_glyph"]] + "val loop = rememberInfiniteTransition()\n", "U19"),
            ("gauges", good[P["gauges"]] + "val loop = rememberInfiniteTransition()\n", "U19"),
            ("hourly", good[P["hourly"]].replace("rememberGlyphPhaseSource(", "phaseSource("), "U19"),
            ("home_screen", good[P["home_screen"]].replace("LocalGlyphMotionPaused provides (paused || pagerScrolling || listState.isScrollInProgress)", "LocalGlyphMotionPaused provides false"), "U19"),
            ("manage", good[P["manage"]].replace("XinghouSheet(onDismissRequest", "AlertDialog(onDismissRequest"), "交互过渡"),
            ("manage", good[P["manage"]].replace('"恢复默认列表"', '"恢复默认"'), "交互过渡"),
            ("manage", good[P["manage"]].replace(".align(Alignment.BottomCenter)", ""), "交互过渡"),
            ("manage", good[P["manage"]].replace("xinghouAnimateItem()", "animateItem()"), "交互过渡"),
            ("sheet", good[P["sheet"]].replace("BackHandler { dismiss() }", ""), "交互过渡"),
            ("sheet", good[P["sheet"]] + "latestOnDismiss()\n", "交互过渡"),
            ("settings", good[P["settings"]].replace(".rotate(arrowDegrees)", ".rotate(0f)"), "交互过渡"),
            ("main", good[P["main"]].replace("MotionAnimatedVisibility(", "AnimatedVisibility("), "交互过渡"),
            ("navhost", good[P["navhost"]].replace("initialScale = 0.96f", "initialScale = 0.90f"), "交互过渡"),
        ]
        for key, value, keyword in mutations:
            mutated = dict(good)
            mutated[P[key]] = value
            self.assertFalse(self.find_ok(fn(mutated), keyword), f"{key} -> {keyword} 应 FAIL")

        dead_mutated = dict(good)
        dead_mutated[audit_deep.TASK14_DEAD_FILES[1]] = "package com.xinghou\n"
        self.assertFalse(self.find_ok(fn(dead_mutated), "死代码"), "死文件存在应 FAIL")

    def test_repository_sources_pass_task14_guards_and_check_is_idempotent(self):
        fn = self.require_guard_fn()
        files = {rel: text for rel, text in audit_deep.kotlin_sources()}
        for rel in audit_deep.TASK14_GUARD_PATHS.values():
            p = ROOT / rel
            files[rel] = p.read_text(encoding="utf-8-sig") if p.is_file() else ""
        results = fn(files, run_check=True)
        failures = [f"{name} :: {detail}" for name, ok, detail in results if not ok]
        self.assertEqual(failures, [], "仓库现行源码 Task 14 静态守卫未全过:\n" + "\n".join(failures))
        self.assertEqual(results, fn(files, run_check=True), "Task 14 守卫应幂等")


def _good_renderer_guard_files() -> dict[str, str]:
    return {
        "settings": 'include(":app", ":core:renderer")\n',
        "renderer_gradle": 'namespace = "com.xinghou.core.renderer"\nminSdk = 26\n',
        "capabilities": (
            "const val GLES_3_0: Int = 0x30000\n"
            "const val GLES_3_1: Int = 0x30001\n"
            "const val API_OREO: Int = 26\n"
            "const val API_TIRAMISU: Int = 33\n"
            "fun select(glVersion: Int, hasCompute: Boolean, sdkInt: Int): RendererBackend = when {\n"
            "    sdkInt < API_OREO -> RendererBackend.STATIC\n"
            "    glVersion >= GLES_3_1 && hasCompute -> RendererBackend.GLES31\n"
            "    glVersion >= GLES_3_0 -> RendererBackend.GLES30\n"
            "    sdkInt >= API_TIRAMISU -> RendererBackend.AGSL\n"
            "    else -> RendererBackend.STATIC\n"
            "}\n"
            "val glVersion = am?.deviceConfigurationInfo?.reqGlEsVersion ?: 0\n"
        ),
        "runtime": (
            'const val EXTRA_GLES: String = "xinghou.gles"\n'
            'const val EXTRA_GLES30: String = "xinghou.gles30"\n'
            'const val EXTRA_QUALITY: String = "xinghou.quality"\n'
            "var glesEnabled: Boolean = false\n"
            "var forceGles30: Boolean = false\n"
            "var qualityOverride: SceneQuality? = null\n"
            "fun parseQuality(raw: String?): SceneQuality? = null\n"
            "fun resolveBackend(capabilities: RendererCapabilities, glesEnabled: Boolean): RendererBackend =\n"
            "    if (glesEnabled) capabilities.select() else RendererBackend.AGSL\n"
            "fun warmUp() {\n    CloudNoise.shapeData()\n    CloudNoise.detailData()\n    TransmittanceLut.lutData()\n}\n"
        ),
        "diagnostics": "object RendererDiagnostics { fun logFallback(backend: RendererBackend, error: Throwable) {}\n    fun logInit(ms: Long) {} }\n",
        "spec": (
            "data class SceneRenderSpec(val topArgb: Int) {\n"
            "    companion object {\n"
            "        fun from(body: CelestialBody, palette: HeroPalette, quality: SceneQuality, theme: SceneThemeSpec? = null) {\n"
            "            val a = theme?.daylight\n"
            "            daylightOverride = theme?.daylight\n"
            "            twilightOverride = theme?.twilight\n"
            "            dustOverride = theme?.dustLevel\n"
            "        }\n"
            "    }\n"
            "}\n"
        ),
        "shaders": (
            "#version 300 es\ngl_VertexID\nout vec4 fragColor\nuniform sampler2D uTransmittanceLut\n"
            "uniform float uTerrainMode\nuniform float uFogDensity\n"
            "uniform highp sampler3D uCloudNoise\nuniform highp sampler3D uCloudDetail\nuniform float uCloudCoverage\n"
            "vec3 t = texture(uTransmittanceLut, uv).rgb;\nfloat s = starfield(p, t, 0.988);\n"
            "col = applyClouds(col, uv, aspect);\ncol = applyTerrain(col, uv, aspect);\ncol = applyFog(col, uv, aspect);\n"
            "col += dither(gl_FragCoord.xy) / 255.0;\n"
            "float fade = 1.0 - smoothstep(0.72, 1.0, y);\n"
            "fragColor = vec4(clamp(col, 0.0, 1.0) * fade, fade);\n"
        ),
        "egl": (
            "EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)\n"
            "EGL14.eglInitialize(display, version, 0, version, 1)\n"
            "EGL14.eglChooseConfig(display, configAttrs, 0, configs, 0, 1, numConfigs, 0)\n"
            "const val EGL_OPENGL_ES3_BIT_KHR = 0x0040\n"
            "EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT\n"
            "EGL14.EGL_CONTEXT_CLIENT_VERSION, 3\n"
            "class EglCore(private val preferGles31: Boolean = true)\n"
            "EGL_CONTEXT_MAJOR_VERSION, 3\nEGL_CONTEXT_MINOR_VERSION, 1\n"
            "gles31 = created != EGL14.EGL_NO_CONTEXT\n"
            "GLES30.glGetIntegerv(GLES30.GL_MAJOR_VERSION, major, 0)\n"
            "EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttrs, 0)\n"
            "EGL14.eglCreateWindowSurface(display, config, surface, surfaceAttrs, 0)\n"
            "EGL14.eglMakeCurrent(display, windowSurface, windowSurface, context)\n"
            "EGL14.eglSwapInterval(display, 1)\n"
            "EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)\n"
            "EGL14.eglDestroySurface(display, windowSurface)\n"
            "EGL14.eglDestroyContext(display, context)\n"
            "EGL14.eglReleaseThread()\n"
            "EGL14.eglTerminate(display)\n"
        ),
        "program": (
            "TransmittanceLut.lutData()\nglTexImage2D(\nGL_LINEAR\nGL_CLAMP_TO_EDGE\n"
            "glUniform1i(uTransmittanceLut, 0)\nglDeleteTextures\nglDeleteProgram\n"
            "uTerrainMode\nuFogDensity\n"
            "uCloudNoise\nGLES30.glTexImage3D(\nGLES30.GL_R8\nGLES30.GL_RG8\nGLES30.GL_RED\nGLES30.GL_RG\nGL_TEXTURE_3D\n"
            "cloudNoiseTexture\ncloudDetailTexture\nCloudNoise.shapeData()\nCloudNoise.detailData()\n"
            "glUniform2f(uSunPos, sky.sunX, 1f - sky.sunY)\n"
            "fun setQuality(quality: SceneQuality) { detailLayers = quality.tier().layerCount.coerceAtLeast(1) }\n"
        ),
        "terrain_model": (
            "data class TerrainParams(val mode: Int)\n"
            "data class FogParams(val density: Float)\n"
            "data class SceneGpuParams(val terrain: TerrainParams, val fog: FogParams, val detailLayers: Int)\n"
            "const val TERRAIN_NONE = 0\nconst val TERRAIN_MARS_DUNE = 2\n"
            "const val TERRAIN_AIRLESS_CRATER = 3\nconst val TERRAIN_CLOUD_DECK = 4\nconst val TERRAIN_GENERIC_RIDGE = 5\n"
            "fun terrainModeFor(kind: SceneKind, elevationM: Double): Int\n"
            "fun terrainParamsFor(kind: SceneKind, condition: String, elevationM: Double): TerrainParams\n"
            "fun fogParamsFor(kind: SceneKind, condition: String, dust: Float, elevationM: Double): FogParams\n"
            "fun sceneGpuParamsFor(kind: SceneKind, condition: String, elevationM: Double, dust: Float, quality: SceneQuality): SceneGpuParams\n"
            "val gpu = sceneGpuParamsFor(kind, condition, elevationM, dust, quality)\ncloud = cloudParamsFor(kind, condition, dust, elevationM, quality)\n"
            "particle = particleParamsFor(kind, condition, quality)\n"
        ),
        "particle_model": (
            "data class ParticleParams(val type: Int, val count: Int)\n"
            "const val TYPE_NONE = 0\nconst val TYPE_RAIN = 1\nconst val TYPE_SNOW = 2\nconst val TYPE_DUST = 3\n"
            "fun particleTypeFor(condition: String): Int\n"
            "fun particleCountFor(type: Int, quality: SceneQuality): Int\n"
            "fun particleParamsFor(kind: SceneKind, condition: String, quality: SceneQuality): ParticleParams\n"
        ),
        "particle_shaders": (
            'const val COMPUTE: String = """#version 310 es\nlayout(local_size_x = 64) in;\n'
            "layout(std430, binding = 0) buffer ParticleBuf { vec4 posSeed[]; };\ngl_GlobalInvocationID\n"
            'const val VERTEX_SSBO: String = """#version 310 es\ngl_VertexID\ngl_PointSize\n'
            'const val VERTEX_INSTANCED: String = """#version 300 es\ngl_VertexID\ngl_PointSize\n'
            "gl_PointCoord\nvec4(uColor * a, a)\n"
            "fun fragment(version: String): String = version\n"
            "float yTop = 1.0 - gl_FragCoord.y; a *= 1.0 - smoothstep(0.72, 1.0, yTop);\n"
        ),
        "particle_program": (
            "GLES31.glDispatchCompute((activeCount + 63) / 64, 1, 1)\nGLES31.glMemoryBarrier(\n"
            "GLES31.GL_SHADER_STORAGE_BARRIER_BIT or GLES31.GL_VERTEX_ATTRIB_ARRAY_BARRIER_BIT\n"
            "GLES31.glBindBufferBase(GLES31.GL_SHADER_STORAGE_BUFFER, 0, ssbo)\n"
            "GLES31.glDeleteBuffers(1, intArrayOf(ssbo), 0)\nconst val PREWARM_STEPS = 45\n"
            "GLES20.glDrawArrays(GLES20.GL_POINTS, 0, params.count)\n"
            "GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)\n"
            "ParticleShaders.fragment(\"310 es\")\nParticleShaders.fragment(\"300 es\")\n"
            "val mode: String get() = if (computePath) \"compute\" else \"instanced\"\n"
        ),
        "particle_test": (
            "class ParticleModelTest {\n"
            "    @Test fun particleTypeForCoversConditions() {}\n"
            "    @Test fun particleParamsRespondToConditionIntensity() {}\n"
            "    @Test fun particleCountFollowsQualityTiers() {}\n"
            "    @Test fun particleParamsNoneForClearWeather() {}\n"
            "}\n"
        ),
        "post_model": (
            "data class PostParams(val exposure: Float, val bloomStrength: Float)\n"
            "fun postParamsFor(quality: SceneQuality): PostParams\n"
            "fun postEnabled(quality: SceneQuality): Boolean\n"
            "fun bloomEnabled(quality: SceneQuality): Boolean\n"
        ),
        "post_shaders": (
            "vec3 aces(vec3 x) { return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0); }\n"
            "float w = smoothstep(uThreshold, uThreshold + 0.28, lum);\n"
            "uniform vec2 uDirection;\nuniform float uBloomStrength;\n"
            "outRgb += dither(gl_FragCoord.xy) * uDither * alpha / 255.0;\n"
            "vec3 outRgb = mapped * alpha;\n"
        ),
        "post_program": (
            "fun beginScene(w: Int, h: Int): Boolean\n"
            "GLES20.glGenFramebuffers(1, framebuffers, 0)\n"
            "GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, texture, 0)\n"
            "if (status != GLES20.GL_FRAMEBUFFER_COMPLETE)\n"
            "GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, sceneFbo)\n"
            "GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)\n"
            "GLES20.glViewport(0, 0, bloomWidth, bloomHeight)\n"
            "blurPass(bloomTexA, bloomFboB, params.bloomRadius / bloomWidth, 0f)\n"
            "blurPass(bloomTexB, bloomFboA, 0f, params.bloomRadius / bloomHeight)\n"
            "failed = true\n"
            "bloomWidth = maxOf(w / 2, 1)\n"
            "GLES20.glDeleteFramebuffers(1, intArrayOf(sceneFbo), 0)\nGLES20.glDeleteTextures(1, intArrayOf(sceneTex), 0)\n"
        ),
        "post_test": (
            "class PostModelTest {\n"
            "    @Test fun postParamsFollowQualityTiers() {}\n"
            "    @Test fun postAndBloomEnableFlagsMatchTiers() {}\n"
            "}\n"
        ),
        "terrain_shader": (
            "vec2 tWarp(vec2 p) { return p; }\n"
            "float ridgeProfile(float x, float freq, float seed) {}\n"

            "vec3 applyTerrain(vec3 col, vec2 uv, float aspect) { vec2 uvTop = vec2(uv.x, 1.0 - uv.y); vec2 tuv = uvTop; vec3 n = vec3(0.0); vec3 lightDir = vec3(0.0); float lit = dot(n, lightDir); float snowField = 0.5; float mariaField = 0.5; float craterFloor = 0.5; float d = uPhase; float s = uSnowLine; float e = uEarthshine + uMoonPhase; }\n"
        ),
        "fog_shader": (
            "vec3 applyFog(vec3 col, vec2 uv, float aspect) { float fy = 1.0 - uv.y; float heightFog = tFbm(uv); float d = uPhase * uFogDrift; }\n"
        ),
        "terrain_test": (
            "class TerrainModelTest {\n"
            "    @Test fun terrainModeForCoversRepresentativeScenes() {}\n"
            "    @Test fun terrainParamsAlpineAndAirless() {}\n"
            "    @Test fun fogParamsDensityRespondsToSceneAndDust() {}\n"
            "    @Test fun sceneGpuParamsDetailLayersFollowQuality() {}\n"
            "}\n"
        ),
        "cloud_model": (
            "data class CloudParams(val type: Int, val coverage: Float)\n"
            "const val TYPE_NONE = 0\nconst val TYPE_CUMULUS = 1\nconst val TYPE_DUST = 2\nconst val TYPE_BANDS = 3\n"
            "fun cloudTypeFor(kind: SceneKind): Int\n"
            "fun cloudStepsFor(quality: SceneQuality): Int\n"
            "fun cloudShadowStepsFor(quality: SceneQuality): Int\n"
            "fun cloudParamsFor(kind: SceneKind, condition: String, dust: Float, elevationM: Double, quality: SceneQuality): CloudParams\n"
        ),
        "cloud_noise": (
            "object CloudNoise {\n"
            "    const val SHAPE_SIZE = 64\n    const val DETAIL_SIZE = 32\n"
            "    fun generateShape(): ByteArray { return ByteArray(0) }\n"
            "    fun generateDetail(): ByteArray { return ByteArray(0) }\n"
            "}\n"
        ),
        "cloud_shader": (
            "float cloudHG(float cosTheta, float g) { return 0.1; }\n"
            "float cloudSample(vec3 p, float coverage, float wind, float y0, float y1) { return texture(uCloudNoise, p).r; }\n"
            "vec3 applyClouds(vec3 col, vec2 uv, float aspect) { vec2 detail = texture(uCloudDetail, uv).rg; float s = uCloudSteps + uCloudShadowSteps + uCloudCoverage; return col; }\n"
        ),
        "cloud_model_test": (
            "class CloudModelTest {\n"
            "    @Test fun cloudTypeForCoversRepresentativeScenes() {}\n"
            "    @Test fun cloudParamsCoverageRespondsToWeatherAndDust() {}\n"
            "    @Test fun cloudStepsFollowQualityTiers() {}\n"
            "    @Test fun cloudParamsNoneSceneHasZeroBudget() {}\n"
            "}\n"
        ),
        "cloud_noise_test": (
            "class CloudNoiseTest {\n"
            "    @Test fun shapeAndDetailHaveExpectedSizeAndDeterminism() {}\n"
            "    @Test fun noiseIsNonTrivialAndFullyNormalized() {}\n"
            "    @Test fun shapeTilesSeamlesslyAcrossAxes() {}\n"
            "    @Test fun detailChannelsDifferAndTile() {}\n"
            "}\n"
        ),
        "sky_model": (
            "enum class SkyPeriod { NIGHT, TWILIGHT, GOLDEN, DAY }\n"
            "const val MODE_ATMOSPHERE = 0\nconst val MODE_AIRLESS = 1\nconst val MODE_DECK = 2\nconst val MODE_SUN = 3\n"
            "fun skyPeriodFor(solarElevationDeg: Double): SkyPeriod\n"
            "fun skyDaylightFor(solarElevationDeg: Double): Float\n"
            "fun skyTwilightFor(solarElevationDeg: Double): Float\n"
            "fun skyModeFor(kind: SceneKind): Int\n"
            "fun skySunPosition(kind: SceneKind): Pair<Float, Float>\n"
            "fun skySunColor(kind: SceneKind): Int\n"
            "fun skyKeyframeFor(period: SkyPeriod, palette: HeroPalette, sunArgb: Int): SkyKeyframe\n"
            "fun skyFramePalette(kind: SceneKind, condition: String, solarElevationDeg: Double, elevationM: Double, palette: HeroPalette, daylightOverride: Float? = null, twilightOverride: Float? = null, dustOverride: Float? = null): SkyFramePalette\n"
        ),
        "lut": (
            "const val WIDTH = 128\nconst val HEIGHT = 64\n"
            "const val BETA_R = 0.0058\nconst val BETA_G = 0.0135\nconst val BETA_B = 0.0331\nconst val BETA_MIE = 0.0040\n"
            "private val lutCache: ByteArray by lazy { generate() }\n"
            "fun lutData(): ByteArray = lutCache\n"
            "fun generate(): ByteArray { return exp(-tau) }\n"
        ),
        "sky_model_test": (
            "class SkyModelTest {\n"
            "    @Test fun skyPeriodForClassifiesFourKeyframes() {}\n"
            "    @Test fun skyFramePaletteDayAndNightSwapStarAndDaylight() {}\n"
            "    @Test fun skyFramePaletteTwilightWarmsHorizonAndAirlessKeepsStars() {}\n"
            "    @Test fun skyKeyframeNightDarkensAndTwilightWarmsBasePalette() {}\n"
            "    @Test fun skyFramePaletteThemeOverridesMatchResolver() {}\n"
            "}\n"
        ),
        "lut_test": (
            "class TransmittanceLutTest {\n"
            "    @Test fun transmittanceLutZenithExceedsHorizon() {}\n"
            "    @Test fun transmittanceLutAltitudeIncreasesTransmittance() {}\n"
            "    @Test fun transmittanceLutRedPassesMoreThanBlue() {}\n"
            "}\n"
        ),
        "thread": (
            "Looper.prepare()\nChoreographer.getInstance()\nc.postFrameCallback(cb)\nc.removeFrameCallback(cb)\n"
            "core.swapBuffers()\nLooper.loop()\nt.join(JOIN_TIMEOUT_MS)\n"
            "if (released.get() || paused) return\nif (paused) {\nchoreographer?.removeFrameCallback(frameCallback)\n"
            "scheduleNextFrame()\nrunCatching { drawFrame(0f) }\n}\nval firstDrawn = drawFrame(0f)\nif (firstDrawn) RendererDiagnostics.logInit(\nif (firstDrawn && !paused) c.postFrameCallback(cb)\n"
            "} finally {\ncallbacks.onError(t)\nreleased.get() || !surface.isValid\n"
            "Looper.myLooper()?.quitSafely()\nif (quality != SceneQuality.LOW)\nskipFrame = !skipFrame\n"
            "val core = EglCore(preferGles31 = !RendererRuntime.forceGles30)\n"
            "ParticleProgram(core.gles31)\n"
            "RendererDiagnostics.logParticleMode(particleRenderer.mode)\n"
            "particles?.release()\nrenderer.update(dt, elapsedSeconds, params)\n"
            "renderer.draw(width, height, elapsedSeconds, params)\nelapsedSeconds += dt\ndrawFrame(0f)\n"
            "PostProgram()\npostEnabled(currentQuality)\npostRenderer.beginScene(width, height)\n"
            "postRenderer.endSceneAndPresent(width, height, postParams)\npostParamsFor(currentQuality)\n"
            "post?.release()\nRendererDiagnostics.logPostMode(\nbloomEnabled(currentQuality)\n"
            "RendererDiagnostics.logPostFallback(GlesInitException(\"post target unavailable\"))\n"
        ),
        "surface": (
            "AndroidEmbeddedExternalSurface(\nisOpaque = false\nonSurface { surface, width, height ->\n"
            "threadRef = thread\ncontroller.attach(thread)\nawaitCancellation()\n} finally {\n"
            "controller.detach(thread)\nthread.release()\ncontroller.isActive(thread)\n"
            "if (!backend.isGles || failed || quality == SceneQuality.STATIC)\nfallback()\n"
            "RendererDiagnostics.logFallback(backend, error)\nglesSurfaceSize(widthPx, heightPx, quality)\n"
            "SceneRenderSpec.from(state.body, palette, quality, state.theme)\n"
        ),
        "renderer_test": (
            "class RendererCapabilitiesTest {\n"
            "    @Test fun gles31WithComputeSelectsGles31Backend() {}\n"
            "    @Test fun gles31WithoutComputeFallsBackToGles30() {}\n"
            "    @Test fun preGles3FallsBackToAgsOnApi33AndStaticOnLegacy() {}\n"
            "    @Test fun belowMinSdkAlwaysStaticEvenWithGles31() {}\n"
            "    @Test fun runtimeSwitchDefaultsOffAndRoutesToLegacyPath() {}\n"
            "    @Test fun surfaceSizeScalesByQualityTierAndStaticHasNoGlSurface() {}\n"
            "}\n"
        ),
        "home_hero": (
            "val glesBackend = remember(context) { RendererRuntime.backendFor(context) }\n"
            "var sceneQuality by remember(context) { mutableStateOf(RendererRuntime.qualityOverride ?: qualitySelector.initialQuality()) }\n"
            "val qualityMonitoring = motionEnabled && RendererRuntime.qualityOverride == null\n"
            "LaunchedEffect(qualityMonitoring) { }\n"
            "if (glesBackend.isGles) {\n"
            "    GlesWeatherSurface(state = sceneState, phaseProvider = scenePhaseProvider, fallback = {\n"
            "        SceneHost(state = sceneState, phaseProvider = scenePhaseProvider)\n"
            "    })\n"
            "}\n"
        ),
        "main": (
            "if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {\n"
            "    RendererRuntime.glesEnabled = intent?.getBooleanExtra(RendererRuntime.EXTRA_GLES, false) == true\n"
            "    RendererRuntime.forceGles30 = intent?.getBooleanExtra(RendererRuntime.EXTRA_GLES30, false) == true\n"
            "    RendererRuntime.qualityOverride = RendererRuntime.parseQuality(intent?.getStringExtra(RendererRuntime.EXTRA_QUALITY))\n"
            "}\n"
            "if (RendererRuntime.backendFor(this).isGles) {\n"
            "    kotlin.concurrent.thread(name = \"gles-warmup\", isDaemon = true) { RendererRuntime.warmUp() }\n"
            "}\n"
        ),
        "weather_gradle": 'implementation(project(":core:renderer"))\n',
        "app_gradle": 'implementation(project(":core:renderer"))\n',
    }


class RendererStaticGuardTest(unittest.TestCase):
    def require_guard_fn(self):
        fn = getattr(audit_deep, "check_renderer_guards", None)
        if not callable(fn):
            self.fail("缺少纯函数接口 audit_deep.check_renderer_guards")
        return fn

    @staticmethod
    def find_ok(results, keyword):
        matched = [row for row in results if keyword in row[0]]
        if len(matched) != 1:
            raise AssertionError(f"关键字 {keyword!r} 匹配到 {len(matched)} 条守卫: {results}")
        return matched[0][1]

    def test_guards_pass_good_and_reject_old_and_mutated(self):
        fn = self.require_guard_fn()
        good = _good_renderer_guard_files()
        good_results = fn(good)
        bad = [(n, d) for n, ok, d in good_results if not ok]
        self.assertEqual(bad, [], f"正对照应全部 PASS: {bad}")
        self.assertEqual(len(good_results), 3)

        old = {key: "" for key in good}
        old_results = fn(old)
        for keyword in ("渲染层模块边界", "EGL 生命周期", "GLES 表面"):
            self.assertFalse(self.find_ok(old_results, keyword), f"空实现应使 {keyword} 守卫 FAIL")

        mutations = [
            ("settings", good["settings"].replace(":core:renderer", ":core:extra"), "渲染层模块边界"),
            ("renderer_gradle", good["renderer_gradle"] + "externalNativeBuild { cmake { path = \"CMakeLists.txt\" } }\n", "渲染层模块边界"),
            ("capabilities", good["capabilities"].replace(
                "glVersion >= GLES_3_1 && hasCompute -> RendererBackend.GLES31",
                "glVersion >= GLES_3_1 && hasCompute -> RendererBackend.GLES30",
            ), "渲染层模块边界"),
            ("runtime", good["runtime"].replace("var glesEnabled: Boolean = false", "var glesEnabled: Boolean = true"), "渲染层模块边界"),
            ("main", good["main"].replace("FLAG_DEBUGGABLE", "FLAG_SYSTEM"), "渲染层模块边界"),
            ("renderer_test", good["renderer_test"].replace("belowMinSdkAlwaysStaticEvenWithGles31", "removedTest"), "渲染层模块边界"),
            ("weather_gradle", "", "渲染层模块边界"),
            ("sky_model", good["sky_model"].replace("enum class SkyPeriod", "class SkyPeriod"), "渲染层模块边界"),
            ("sky_model", good["sky_model"].replace("fun skyFramePalette(", "fun framePalette("), "渲染层模块边界"),
            ("lut", good["lut"].replace("const val WIDTH = 128", "const val WIDTH = 64"), "渲染层模块边界"),
            ("lut", good["lut"].replace("const val BETA_B = 0.0331", "const val BETA_B = 0.0001"), "渲染层模块边界"),
            ("program", good["program"].replace("TransmittanceLut.lutData()", "emptyLut()"), "渲染层模块边界"),
            ("sky_model_test", good["sky_model_test"].replace("skyPeriodForClassifiesFourKeyframes", "removedTest"), "渲染层模块边界"),
            ("lut_test", good["lut_test"].replace("transmittanceLutRedPassesMoreThanBlue", "removedTest"), "渲染层模块边界"),
            ("terrain_model", good["terrain_model"].replace("fun terrainModeFor(", "fun modeFor("), "渲染层模块边界"),
            ("terrain_model", good["terrain_model"].replace("const val TERRAIN_CLOUD_DECK = 4", "const val CLOUD_DECK = 4"), "渲染层模块边界"),
            ("terrain_shader", good["terrain_shader"].replace("vec2 tWarp(vec2 p)", "float tWarp(vec2 p)"), "渲染层模块边界"),
            ("terrain_shader", good["terrain_shader"].replace("vec2 uvTop = vec2(uv.x, 1.0 - uv.y)", "vec2 uvTop = uv"), "渲染层模块边界"),
            ("fog_shader", good["fog_shader"].replace("float fy = 1.0 - uv.y", "float fy = uv.y"), "渲染层模块边界"),
            ("terrain_shader", good["terrain_shader"].replace("float ridgeProfile(", "float ridge("), "渲染层模块边界"),
            ("terrain_shader", good["terrain_shader"].replace("uSnowLine", "uSnow"), "渲染层模块边界"),
            ("terrain_shader", good["terrain_shader"].replace("vec2 tuv = uvTop;", "vec2 tuv = uvTop + vec2(0.1);"), "渲染层模块边界"),
            ("fog_shader", good["fog_shader"].replace("heightFog", "fogAmount"), "渲染层模块边界"),
            ("fog_shader", good["fog_shader"].replace("uFogDrift", "uDrift"), "渲染层模块边界"),
            ("terrain_test", good["terrain_test"].replace("fogParamsDensityRespondsToSceneAndDust", "removedTest"), "渲染层模块边界"),
            ("program", good["program"].replace("uTerrainMode", "uMode2"), "渲染层模块边界"),
            ("program", good["program"].replace("tier().layerCount", "tier().cloudSteps"), "渲染层模块边界"),
            ("cloud_model", good["cloud_model"].replace("fun cloudTypeFor(", "fun typeFor("), "渲染层模块边界"),
            ("cloud_model", good["cloud_model"].replace("TYPE_BANDS", "BANDS"), "渲染层模块边界"),
            ("cloud_model", good["cloud_model"].replace("fun cloudShadowStepsFor(", "fun shadowFor("), "渲染层模块边界"),
            ("cloud_noise", good["cloud_noise"].replace("SHAPE_SIZE = 64", "SHAPE_SIZE = 32"), "渲染层模块边界"),
            ("cloud_noise", good["cloud_noise"].replace("fun generateDetail(): ByteArray", "fun detail(): ByteArray"), "渲染层模块边界"),
            ("cloud_shader", good["cloud_shader"].replace("vec3 applyClouds(", "vec3 clouds("), "渲染层模块边界"),
            ("cloud_shader", good["cloud_shader"].replace("texture(uCloudNoise", "texture(uNoise"), "渲染层模块边界"),
            ("cloud_shader", good["cloud_shader"].replace("uCloudShadowSteps", "uShadow"), "渲染层模块边界"),
            ("cloud_model_test", good["cloud_model_test"].replace("cloudStepsFollowQualityTiers", "removedTest"), "渲染层模块边界"),
            ("cloud_noise_test", good["cloud_noise_test"].replace("shapeTilesSeamlesslyAcrossAxes", "removedTest"), "渲染层模块边界"),
            ("program", good["program"].replace("GLES30.glTexImage3D(", "glTexImage2D("), "渲染层模块边界"),
            ("program", good["program"].replace("GLES30.GL_R8", "GL_RGBA"), "渲染层模块边界"),
            ("program", good["program"].replace("GLES30.GL_RED", "GL_RGBA"), "渲染层模块边界"),
            ("program", good["program"].replace("uCloudNoise", "uNoise"), "渲染层模块边界"),
            ("program", good["program"].replace("CloudNoise.shapeData()", "CloudNoise.generateShape()"), "渲染层模块边界"),
            ("program", good["program"].replace(
                "glUniform2f(uSunPos, sky.sunX, 1f - sky.sunY)",
                "glUniform2f(uSunPos, sky.sunX, sky.sunY)",
            ), "渲染层模块边界"),
            ("terrain_model", good["terrain_model"].replace("cloud = cloudParamsFor(", "cloud = defaultCloud("), "渲染层模块边界"),
            ("shaders", good["shaders"].replace("uniform highp sampler3D uCloudDetail\n", ""), "渲染层模块边界"),
            ("shaders", good["shaders"].replace("col = applyClouds(col, uv, aspect);\n", ""), "渲染层模块边界"),
            ("shaders", good["shaders"].replace(
                "col = applyClouds(col, uv, aspect);\ncol = applyTerrain(col, uv, aspect);",
                "col = applyTerrain(col, uv, aspect);\ncol = applyClouds(col, uv, aspect);",
            ), "渲染层模块边界"),
            ("shaders", good["shaders"].replace("uniform highp sampler3D uCloudNoise\n", ""), "渲染层模块边界"),
            ("runtime", good["runtime"].replace("var qualityOverride: SceneQuality? = null", "var qualityOverride: SceneQuality? = SceneQuality.HIGH"), "渲染层模块边界"),
            ("main", good["main"].replace(
                "RendererRuntime.qualityOverride = RendererRuntime.parseQuality(intent?.getStringExtra(RendererRuntime.EXTRA_QUALITY))\n",
                "",
            ), "渲染层模块边界"),
            ("home_hero", good["home_hero"].replace("LaunchedEffect(qualityMonitoring)", "LaunchedEffect(sceneMotion)"), "渲染层模块边界"),
            ("particle_model", good["particle_model"].replace("fun particleTypeFor(", "fun typeFor("), "渲染层模块边界"),
            ("particle_model", good["particle_model"].replace("TYPE_DUST", "DUST"), "渲染层模块边界"),
            ("particle_shaders", good["particle_shaders"].replace("#version 310 es", "#version 300 es"), "渲染层模块边界"),
            ("particle_shaders", good["particle_shaders"].replace("layout(local_size_x = 64) in;", ""), "渲染层模块边界"),
            ("particle_shaders", good["particle_shaders"].replace("gl_PointCoord", "vec2(0.5)"), "渲染层模块边界"),
            ("particle_shaders", good["particle_shaders"].replace("gl_PointSize", "gl_Size"), "渲染层模块边界"),
            ("particle_shaders", good["particle_shaders"].replace("vec4(uColor * a, a)", "vec4(uColor, a)"), "渲染层模块边界"),
            ("particle_shaders", good["particle_shaders"].replace("fun fragment(version: String): String", "fun frag(v: String): String"), "渲染层模块边界"),
            ("particle_program", good["particle_program"].replace("GLES31.glDispatchCompute(", "glDispatchCompute("), "渲染层模块边界"),
            ("particle_program", good["particle_program"].replace("GLES31.glMemoryBarrier(", "glMemoryBarrier("), "渲染层模块边界"),
            ("particle_program", good["particle_program"].replace(
                "GLES31.GL_SHADER_STORAGE_BARRIER_BIT or GLES31.GL_VERTEX_ATTRIB_ARRAY_BARRIER_BIT",
                "GLES31.GL_SHADER_STORAGE_BARRIER_BIT",
            ), "渲染层模块边界"),
            ("particle_program", good["particle_program"].replace("GL_POINTS", "GL_TRIANGLES"), "渲染层模块边界"),
            ("particle_program", good["particle_program"].replace("PREWARM_STEPS", "WARM_STEPS"), "渲染层模块边界"),
            ("particle_program", good["particle_program"].replace(
                'ParticleShaders.fragment("310 es")',
                'ParticleShaders.fragment("300 es")',
            ), "渲染层模块边界"),
            ("particle_program", good["particle_program"].replace(
                'val mode: String get() = if (computePath) "compute" else "instanced"',
                'val mode: String get() = "compute"',
            ), "渲染层模块边界"),
            ("particle_program", good["particle_program"].replace(
                "glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)",
                "glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)",
            ), "渲染层模块边界"),
            ("particle_test", good["particle_test"].replace("particleCountFollowsQualityTiers", "removedTest"), "渲染层模块边界"),
            ("egl", good["egl"].replace("EGL_CONTEXT_MINOR_VERSION, 1\n", ""), "渲染层模块边界"),
            ("egl", good["egl"].replace("GLES30.glGetIntegerv(GLES30.GL_MAJOR_VERSION, major, 0)\n", ""), "渲染层模块边界"),
            ("egl", good["egl"].replace("preferGles31", "prefer"), "渲染层模块边界"),
            ("runtime", good["runtime"].replace('const val EXTRA_GLES30: String = "xinghou.gles30"\n', ""), "渲染层模块边界"),
            ("runtime", good["runtime"].replace("fun warmUp()", "fun prewarm()"), "渲染层模块边界"),
            ("main", good["main"].replace("RendererRuntime.warmUp()", "noop()"), "渲染层模块边界"),
            ("main", good["main"].replace(
                "RendererRuntime.forceGles30 = intent?.getBooleanExtra(RendererRuntime.EXTRA_GLES30, false) == true\n",
                "",
            ), "渲染层模块边界"),
            ("terrain_model", good["terrain_model"].replace("particle = particleParamsFor(", "particle = defaultParticle("), "渲染层模块边界"),
            ("thread", good["thread"].replace("ParticleProgram(core.gles31)\n", ""), "EGL 生命周期"),
            ("thread", good["thread"].replace("renderer.update(dt, elapsedSeconds, params)\n", ""), "EGL 生命周期"),
            ("thread", good["thread"].replace("particles?.release()\n", ""), "EGL 生命周期"),
            ("thread", good["thread"].replace("postRenderer.beginScene(width, height)\n", ""), "EGL 生命周期"),
            ("thread", good["thread"].replace("post?.release()\n", ""), "EGL 生命周期"),
            ("post_model", good["post_model"].replace("fun postEnabled(", "fun enabled("), "渲染层模块边界"),
            ("post_model", good["post_model"].replace("fun bloomEnabled(", "fun bloom("), "渲染层模块边界"),
            ("post_shaders", good["post_shaders"].replace("vec3 aces(vec3 x)", "vec3 tone(vec3 x)"), "渲染层模块边界"),
            ("post_shaders", good["post_shaders"].replace("2.51 * x + 0.03", "x"), "渲染层模块边界"),
            ("post_shaders", good["post_shaders"].replace("uniform vec2 uDirection;", ""), "渲染层模块边界"),
            ("post_shaders", good["post_shaders"].replace("vec3 outRgb = mapped * alpha;", "vec3 outRgb = mapped;"), "渲染层模块边界"),
            ("post_program", good["post_program"].replace("GLES20.glFramebufferTexture2D(", "glFramebufferTexture("), "渲染层模块边界"),
            ("post_program", good["post_program"].replace("GLES20.GL_FRAMEBUFFER_COMPLETE", "0"), "渲染层模块边界"),
            ("post_program", good["post_program"].replace("maxOf(w / 2, 1)", "w"), "渲染层模块边界"),
            ("post_program", good["post_program"].replace("GLES20.glDeleteFramebuffers(", "glDeleteFb("), "渲染层模块边界"),
            ("post_program", good["post_program"].replace(
                "blurPass(bloomTexA, bloomFboB, params.bloomRadius / bloomWidth, 0f)",
                "blurPass(bloomTexA, bloomFboA, params.bloomRadius / bloomWidth, 0f)",
            ), "渲染层模块边界"),
            ("post_program", good["post_program"].replace(
                "GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)",
                "GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, sceneFbo)",
            ), "渲染层模块边界"),
            ("post_program", good["post_program"].replace("failed = true", "failed = false"), "渲染层模块边界"),
            ("lut", good["lut"].replace("fun lutData(): ByteArray = lutCache", "fun lut(): ByteArray = lutCache"), "渲染层模块边界"),
            ("lut", good["lut"].replace("by lazy { generate() }", "get() = generate()"), "渲染层模块边界"),
            ("diagnostics", good["diagnostics"].replace("fun logInit(ms: Long) {}", ""), "渲染层模块边界"),
            ("runtime", good["runtime"].replace("TransmittanceLut.lutData()", "TransmittanceLut.generate()"), "渲染层模块边界"),
            ("main", good["main"].replace("RendererRuntime.backendFor(this).isGles", "RendererRuntime.glesEnabled"), "渲染层模块边界"),
            ("thread", good["thread"].replace("if (firstDrawn) RendererDiagnostics.logInit(\n", ""), "渲染层模块边界"),
            ("post_test", good["post_test"].replace("postAndBloomEnableFlagsMatchTiers", "removedTest"), "渲染层模块边界"),
            ("spec", good["spec"].replace("daylightOverride = theme?.daylight", "daylightOverride = null"), "渲染层模块边界"),
            ("sky_model", good["sky_model"].replace("dustOverride: Float? = null", ""), "渲染层模块边界"),
            ("sky_model_test", good["sky_model_test"].replace("skyFramePaletteThemeOverridesMatchResolver", "removedTest"), "渲染层模块边界"),
            ("surface", good["surface"].replace(
                "SceneRenderSpec.from(state.body, palette, quality, state.theme)",
                "SceneRenderSpec.from(state.body, palette, quality)",
            ), "渲染层模块边界"),
            ("egl", good["egl"].replace("EGL14.eglReleaseThread()\n", ""), "EGL 生命周期"),
            ("egl", good["egl"].replace("EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT\n", ""), "EGL 生命周期"),
            ("egl", good["egl"].replace(
                "EGL14.eglDestroyContext(display, context)\nEGL14.eglReleaseThread()",
                "EGL14.eglReleaseThread()\nEGL14.eglDestroyContext(display, context)",
            ), "EGL 生命周期"),
            ("thread", good["thread"].replace("if (released.get() || paused) return\n", ""), "EGL 生命周期"),
            ("thread", good["thread"].replace("skipFrame = !skipFrame\n", ""), "EGL 生命周期"),
            ("thread", good["thread"].replace("runCatching { drawFrame(0f) }", "runCatching { noop() }"), "EGL 生命周期"),
            ("thread", good["thread"].replace("if (firstDrawn && !paused) c.postFrameCallback(cb)", "if (!paused) c.postFrameCallback(cb)"), "EGL 生命周期"),
            ("thread", good["thread"].replace("val firstDrawn = drawFrame(0f)", "drawFrame(0f)"), "EGL 生命周期"),
            ("surface", good["surface"].replace(
                "if (!backend.isGles || failed || quality == SceneQuality.STATIC)",
                "if (!backend.isGles)",
            ), "GLES 表面"),
            ("surface", good["surface"].replace("isOpaque = false", "isOpaque = true"), "GLES 表面"),
            ("shaders", good["shaders"].replace("smoothstep(0.72, 1.0, y)", "1.0"), "GLES 表面"),
            ("shaders", good["shaders"].replace("vec4(clamp(col, 0.0, 1.0) * fade, fade)", "vec4(col, fade)"), "GLES 表面"),
            ("shaders", good["shaders"].replace("uniform sampler2D uTransmittanceLut", "uniform sampler2D uLut"), "GLES 表面"),
            ("shaders", good["shaders"].replace("dither(gl_FragCoord.xy)", "0.0"), "GLES 表面"),
            ("shaders", good["shaders"].replace("applyTerrain(col, uv, aspect)", "col"), "GLES 表面"),
            ("shaders", good["shaders"].replace("applyFog(col, uv, aspect)", "col"), "GLES 表面"),
            ("home_hero", good["home_hero"].replace("fallback = {", "extra = {"), "GLES 表面"),
            ("home_hero", good["home_hero"].replace("SceneHost(", "OtherHost("), "GLES 表面"),
        ]
        for key, value, keyword in mutations:
            mutated = dict(good)
            mutated[key] = value
            self.assertFalse(self.find_ok(fn(mutated), keyword), f"{key} -> {keyword} 应 FAIL")

    def test_repository_sources_pass_renderer_guards_and_check_is_idempotent(self):
        fn = self.require_guard_fn()
        files = {}
        for key, rel in audit_deep.RENDERER_GUARD_PATHS.items():
            p = ROOT / rel
            files[key] = p.read_text(encoding="utf-8-sig") if p.is_file() else ""
        results = fn(files)
        failures = [f"{name} :: {detail}" for name, ok, detail in results if not ok]
        self.assertEqual(failures, [], "仓库现行源码渲染层静态守卫未全过:\n" + "\n".join(failures))
        self.assertEqual(results, fn(files), "渲染层守卫应幂等")


def _good_h1_guard_files() -> dict[str, str]:
    return {
        "overlay": (
            "sealed interface HomeOverlay {\n"
            "    data object None : HomeOverlay\n"
            "    data class FifteenDay(val bodyId: String) : HomeOverlay\n"
            "    data class Environment(val bodyId: String) : HomeOverlay\n"
            "    data class LifeAdvice(val advice: LifeAdvice, val bodyId: String) : HomeOverlay\n"
            "    data class Alerts(val initialAlertId: String?, val bodyId: String) : HomeOverlay\n"
            "}\n"
            "val HomeOverlay.bodyId: String?\n"
            "fun bodyForOverlay(pages: List<CelestialBody>, overlay: HomeOverlay, fallback: CelestialBody): CelestialBody {\n"
            "    val bodyId = overlay.bodyId ?: return fallback\n"
            "    return pages.firstOrNull { it.id == bodyId } ?: fallback\n"
            "}\n"
            "fun adviceForOverlay(body: CelestialBody, overlay: HomeOverlay.LifeAdvice): LifeAdvice =\n"
            "    body.advice.firstOrNull { it.label == overlay.advice.label } ?: overlay.advice\n"
        ),
        "home": (
            "onOpen15Day = { overlay = HomeOverlay.FifteenDay(pageBody.id) }\n"
            "onOpenEnvironment = { overlay = HomeOverlay.Environment(pageBody.id) }\n"
            "onAdviceClick = { overlay = HomeOverlay.LifeAdvice(it, pageBody.id) }\n"
            "onOpenAlerts = { initialId -> overlay = HomeOverlay.Alerts(initialId, pageBody.id) }\n"
            "is HomeOverlay.FifteenDay -> FifteenDaySheet(\n"
            "    body = bodyForOverlay(pages, current, body),\n"
            "    unit = unit,\n"
            ")\n"
            "is HomeOverlay.Environment -> EnvironmentSheet(\n"
            "    body = bodyForOverlay(pages, current, body),\n"
            "    unit = unit,\n"
            ")\n"
            "is HomeOverlay.LifeAdvice -> {\n"
            "    val adviceBody = bodyForOverlay(pages, current, body)\n"
            "    LifeAdviceSheet(\n"
            "        body = adviceBody,\n"
            "        advice = adviceForOverlay(adviceBody, current),\n"
            "        unit = unit,\n"
            "    )\n"
            "}\n"
            "is HomeOverlay.Alerts -> {\n"
            "    val alertsBody = bodyForOverlay(pages, current, body)\n"
            "    AlertDetailSheet(alerts = alertsBody.alerts, initialIndex = initialIndex)\n"
            "}\n"
        ),
    }


class H1StaticGuardTest(unittest.TestCase):
    def require_guard_fn(self):
        fn = getattr(audit_deep, "check_h1_guards", None)
        if not callable(fn):
            self.fail("缺少纯函数接口 audit_deep.check_h1_guards")
        return fn

    @staticmethod
    def find_ok(results, keyword):
        matched = [row for row in results if keyword in row[0]]
        if len(matched) != 1:
            raise AssertionError(f"关键字 {keyword!r} 匹配到 {len(matched)} 条守卫: {results}")
        return matched[0][1]

    def test_guards_pass_good_and_reject_old_and_mutated(self):
        fn = self.require_guard_fn()
        good = _good_h1_guard_files()
        good_results = fn(good)
        bad = [(n, d) for n, ok, d in good_results if not ok]
        self.assertEqual(bad, [], f"正对照应全部 PASS: {bad}")
        self.assertEqual(len(good_results), 2)

        old = {
            "overlay": (
                "sealed interface HomeOverlay {\n"
                "    data object None : HomeOverlay\n"
                "    data object FifteenDay : HomeOverlay\n"
                "    data object Environment : HomeOverlay\n"
                "    data class LifeAdvice(val advice: LifeAdvice) : HomeOverlay\n"
                "}\n"
                "fun bodyForOverlay(pages, overlay, fallback) = fallback\n"
            ),
            "home": (
                "onOpen15Day = { overlay = HomeOverlay.FifteenDay }\n"
                "HomeOverlay.FifteenDay -> FifteenDaySheet(body = body, unit = unit)\n"
                "HomeOverlay.Environment -> EnvironmentSheet(body = body, unit = unit)\n"
                "HomeOverlay.LifeAdvice -> LifeAdviceSheet(body = body, advice = current.advice, unit = unit)\n"
            ),
        }
        old_results = fn(old)
        self.assertFalse(self.find_ok(old_results, "HomeOverlay 四类浮层"), "旧 overlay 实现应 FAIL")
        self.assertFalse(self.find_ok(old_results, "首页入口传 pageBody.id"), "旧 Sheet 直用 selectedBody 应 FAIL")

        mutations = [
            ("overlay", good["overlay"].replace("data class FifteenDay(val bodyId: String)", "data object FifteenDay"), "HomeOverlay 四类浮层"),
            ("overlay", good["overlay"].replace("data class Environment(val bodyId: String)", "data object Environment"), "HomeOverlay 四类浮层"),
            ("overlay", good["overlay"].replace("val bodyId = overlay.bodyId ?: return fallback", "val bodyId = fallback.id"), "HomeOverlay 四类浮层"),
            ("overlay", good["overlay"].replace("body.advice.firstOrNull", "emptyList<LifeAdvice>().firstOrNull"), "HomeOverlay 四类浮层"),
            ("home", good["home"].replace("HomeOverlay.FifteenDay(pageBody.id)", "HomeOverlay.FifteenDay(body.id)"), "首页入口传 pageBody.id"),
            ("home", good["home"].replace("body = bodyForOverlay(pages, current, body)", "body = body", 1), "首页入口传 pageBody.id"),
            ("home", good["home"].replace(
                "EnvironmentSheet(\n    body = bodyForOverlay(pages, current, body)",
                "EnvironmentSheet(\n    body = body",
            ), "首页入口传 pageBody.id"),
            ("home", good["home"].replace("advice = adviceForOverlay(adviceBody, current)", "advice = current.advice"), "首页入口传 pageBody.id"),
            ("home", good["home"].replace("val alertsBody = bodyForOverlay(pages, current, body)", "val alertsBody = body"), "首页入口传 pageBody.id"),
        ]
        for key, value, keyword in mutations:
            mutated = dict(good)
            mutated[key] = value
            self.assertFalse(self.find_ok(fn(mutated), keyword), f"{key} -> {keyword} 应 FAIL")

    def test_repository_sources_pass_h1_guards(self):
        fn = self.require_guard_fn()
        files = {}
        for key, rel in audit_deep.H1_GUARD_PATHS.items():
            p = ROOT / rel
            files[rel] = p.read_text(encoding="utf-8-sig") if p.is_file() else ""
        results = fn(files)
        failures = [f"{name} :: {detail}" for name, ok, detail in results if not ok]
        self.assertEqual(failures, [], "仓库现行源码 H1 静态守卫未全过:\n" + "\n".join(failures))
        self.assertEqual(results, fn(files), "H1 守卫应幂等")


def _good_h2_guard_files() -> dict[str, str]:
    return {
        "hero": (
            "val qualityMonitoring = motionEnabled && RendererRuntime.qualityOverride == null\n"
            "LaunchedEffect(qualityMonitoring) { }\n"
            "val scenePhaseProvider: () -> Float = { phase.value }\n"
            "val nextCycle = kotlin.math.floor(phase.value) + 1f\n"
            "phase.animateTo(targetValue = nextCycle, animationSpec = tween())\n"
        ),
        "shader": (
            "val warmedShaderPool = ConcurrentHashMap<String, ConcurrentLinkedQueue<RuntimeShader>>()\n"
            "private fun takeShader(label: String, source: String): RuntimeShader? = null\n"
            "val palette = remember(body.condition, body.scene, body.solarElevationDeg, body.solarAzimuthDeg) { heroPalette(body) }\n"
            "val shader = remember(shaderKind, sdkInt) { takeShader(shaderKind.label, shaderSourceFor(shaderKind)) }\n"
        ),
        "fallback": (
            "val palette = remember(body.condition, body.scene, body.solarElevationDeg, body.solarAzimuthDeg) { heroPalette(body) }\n"
            "const val FRAME_BUCKETS = 72f\n"
            "val fw = 72\n"
            "val target = bitmap?.takeIf { it.width == fw && it.height == fh } ?: Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888)\n"
            "target.setPixels(pixels, 0, fw, 0, 0, fw, fh)\n"
        ),
        "runtime": (
            "const val VISUAL_CLOUD_STEPS: Int = 5\n"
            "const val VISUAL_LAYER_COUNT: Int = 2\n"
            "SceneTier(animate = true, resolutionScale = 0.75f, cloudSteps = VISUAL_CLOUD_STEPS, layerCount = VISUAL_LAYER_COUNT)\n"
            "SceneTier(animate = true, resolutionScale = 0.5f, cloudSteps = VISUAL_CLOUD_STEPS, layerCount = VISUAL_LAYER_COUNT)\n"
            "const val DOWNGRADE_COOLDOWN_MS: Long = 6_000L\n"
            "private var upgradeCooldownMs = 0L\n"
        ),
        "surface": (
            "val palette = remember(state.body.condition, state.body.scene, state.body.solarElevationDeg, state.body.solarAzimuthDeg) { heroPalette(state.body) }\n"
            "if (quality == SceneQuality.STATIC) return IntSize.Zero\n"
            "return IntSize(widthPx, heightPx)\n"
        ),
        "post": "fun bloomEnabled(quality: SceneQuality): Boolean = postEnabled(quality)\n",
        "particle": "if (quality == SceneQuality.STATIC) return 0\n",
        "cloud": "fun cloudStepsFor(quality: SceneQuality): Int = if (quality == SceneQuality.STATIC) 0 else 12\n",
    }


class H2StaticGuardTest(unittest.TestCase):
    def require_guard_fn(self):
        fn = getattr(audit_deep, "check_h2_guards", None)
        if not callable(fn):
            self.fail("缺少纯函数接口 audit_deep.check_h2_guards")
        return fn

    @staticmethod
    def find_ok(results, keyword):
        matched = [row for row in results if keyword in row[0]]
        if len(matched) != 1:
            raise AssertionError(f"关键字 {keyword!r} 匹配到 {len(matched)} 条守卫: {results}")
        return matched[0][1]

    def test_guards_pass_good_and_reject_old_and_mutated(self):
        fn = self.require_guard_fn()
        good = _good_h2_guard_files()
        good_results = fn(good)
        bad = [(n, d) for n, ok, d in good_results if not ok]
        self.assertEqual(bad, [], f"正对照应全部 PASS: {bad}")
        self.assertEqual(len(good_results), 3)

        old = {
            "hero": (
                "val scenePhaseProvider: () -> Float = { if (sceneQuality == SceneQuality.STATIC) 0f else phase.value }\n"
                "phase.snapTo(0f)\n"
                "LaunchedEffect(sceneMotion) { scoreQuality.onFrame(sceneQuality, frameMs, 60) }\n"
            ),
            "shader": "val palette = remember(body.condition, body.scene) { heroPalette(body) }\n",
            "fallback": "val palette = remember(body.condition, body.scene) { heroPalette(body) }\nval bmp = Bitmap.createBitmap(pixels, fw, fh, Bitmap.Config.ARGB_8888)\n",
            "runtime": "SceneTier(animate = true, resolutionScale = 0.75f, cloudSteps = 3, layerCount = 2)\n",
            "surface": "val scale = quality.tier().resolutionScale\nreturn IntSize((widthPx * scale).toInt(), (heightPx * scale).toInt())\n",
            "post": "fun bloomEnabled(quality: SceneQuality): Boolean = quality == SceneQuality.HIGH\n",
            "particle": "SceneQuality.MEDIUM -> 0.6f\n",
            "cloud": "SceneQuality.LOW -> 4\n",
        }
        old_results = fn(old)
        for keyword in ("相位连续", "色板缓存键", "质量档只降采样"):
            self.assertFalse(self.find_ok(old_results, keyword), f"旧实现应使 {keyword} 守卫 FAIL")

        mutations = [
            ("hero", good["hero"].replace("floor(phase.value) + 1f", "1f"), "相位连续"),
            ("hero", good["hero"] + "phase.snapTo(0f)\n", "相位连续"),
            ("hero", good["hero"].replace("LaunchedEffect(qualityMonitoring)", "LaunchedEffect(sceneMotion)"), "相位连续"),
            ("shader", good["shader"].replace("private fun takeShader(", "private fun makeShader("), "相位连续"),
            ("shader", good["shader"].replace("body.solarElevationDeg, body.solarAzimuthDeg", "body.scene"), "色板缓存键"),
            ("surface", good["surface"].replace("state.body.solarElevationDeg, state.body.solarAzimuthDeg", "state.body.scene"), "色板缓存键"),
            ("fallback", good["fallback"].replace("body.solarElevationDeg, body.solarAzimuthDeg", "body.scene"), "色板缓存键"),
            ("runtime", good["runtime"].replace("VISUAL_CLOUD_STEPS: Int = 5", "VISUAL_CLOUD_STEPS: Int = 3"), "质量档只降采样"),
            ("post", good["post"].replace("= postEnabled(quality)", "= quality == SceneQuality.HIGH"), "质量档只降采样"),
            ("particle", good["particle"] + "SceneQuality.MEDIUM -> 0.6f\n", "质量档只降采样"),
            ("cloud", good["cloud"] + "SceneQuality.LOW -> 4\n", "质量档只降采样"),
            ("surface", good["surface"].replace("return IntSize(widthPx, heightPx)", "return IntSize((widthPx * scale).toInt(), heightPx)"), "质量档只降采样"),
            ("fallback", good["fallback"].replace("val target = bitmap?.takeIf { it.width == fw && it.height == fh } ?: Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888)", "val target = Bitmap.createBitmap(pixels, fw, fh, Bitmap.Config.ARGB_8888)"), "质量档只降采样"),
        ]
        for key, value, keyword in mutations:
            mutated = dict(good)
            mutated[key] = value
            self.assertFalse(self.find_ok(fn(mutated), keyword), f"{key} -> {keyword} 应 FAIL")

    def test_repository_sources_pass_h2_guards(self):
        fn = self.require_guard_fn()
        files = {}
        for key, rel in audit_deep.H2_GUARD_PATHS.items():
            p = ROOT / rel
            files[rel] = p.read_text(encoding="utf-8-sig") if p.is_file() else ""
        results = fn(files)
        failures = [f"{name} :: {detail}" for name, ok, detail in results if not ok]
        self.assertEqual(failures, [], "仓库现行源码 H2 静态守卫未全过:\n" + "\n".join(failures))
        self.assertEqual(results, fn(files), "H2 守卫应幂等")


if __name__ == "__main__":
    unittest.main()
