#!/usr/bin/env python3
"""星候全量离线验证入口。

统一执行 Python 单测、静态守卫、Mars24 算例、离线 Gradle JVM 测试与构建，
解析真实测试 XML 汇总数量与失败数，写入 build/verification-summary.json。
硬规则：任何命令 returncode 非 0、JVM 测试总数 <150 或任何 failures/errors>0 时 exit 1。
"""
from __future__ import annotations

import argparse
import datetime as _dt
import glob
import json
import os
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[1]
BUILD_DIR = ROOT / "build"
LOG_DIR = BUILD_DIR / "verification-logs"
SUMMARY_PATH = BUILD_DIR / "verification-summary.json"
MIN_JVM_TESTS = 150

JVM_TEST_MODULES = [
    "core/model",
    "core/domain",
    "core/data",
    "core/scene",
    "core/weatherscene",
    "core/designsystem",
    "feature/weather",
    "feature/locations",
    "feature/settings",
]

GRADLE_JVM_TASKS = [
    ":core:model:test",
    ":core:domain:test",
    ":core:data:testDebugUnitTest",
    ":core:scene:testDebugUnitTest",
    ":core:weatherscene:testDebugUnitTest",
    ":core:designsystem:testDebugUnitTest",
    ":feature:weather:testDebugUnitTest",
    ":feature:locations:testDebugUnitTest",
    ":feature:settings:testDebugUnitTest",
]


def _base_env() -> dict[str, str]:
    env = os.environ.copy()
    env["PYTHONIOENCODING"] = "utf-8"
    if not env.get("JAVA_HOME"):
        default_java = pathlib.Path(r"C:\Users\DoAiN\.jdks\jdk-17.0.21.1+2")
        if default_java.is_dir():
            env["JAVA_HOME"] = str(default_java)
    if not env.get("ANDROID_HOME"):
        default_sdk = ROOT / ".android-sdk"
        if default_sdk.is_dir():
            env["ANDROID_HOME"] = str(default_sdk)
    return env


def _gradle_cmd(*tasks: str, rerun_tests: bool = False) -> list[str]:
    wrapper = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
    command = [str(wrapper), *tasks]
    if rerun_tests:
        command.append("--rerun-tasks")
    return [*command, "--offline", "--no-daemon", "--console=plain"]


def _run_command(name: str, cmd: list[str], timeout: int = 900) -> dict:
    LOG_DIR.mkdir(parents=True, exist_ok=True)
    log_path = LOG_DIR / f"{name}.log"
    started = time.time()
    try:
        proc = subprocess.run(
            cmd,
            cwd=str(ROOT),
            env=_base_env(),
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=timeout,
        )
        returncode = proc.returncode
        output = (proc.stdout or "") + ("\n" + proc.stderr if proc.stderr else "")
    except subprocess.TimeoutExpired as exc:
        returncode = 124
        out = exc.stdout.decode("utf-8", "replace") if isinstance(exc.stdout, bytes) else (exc.stdout or "")
        err = exc.stderr.decode("utf-8", "replace") if isinstance(exc.stderr, bytes) else (exc.stderr or "")
        output = out + "\n" + err + f"\n[TIMEOUT after {timeout}s]"
    seconds = round(time.time() - started, 2)
    log_path.write_text(output, encoding="utf-8", errors="replace")
    return {
        "name": name,
        "cmd": cmd,
        "returncode": returncode,
        "tests": None,
        "failures": None,
        "errors": None,
        "skipped": None,
        "seconds": seconds,
        "log": str(log_path.relative_to(ROOT)),
        "output": output,
    }


def _parse_guard_output(name: str, output: str) -> dict:
    match = re.search(r"总计\s*(\d+)\s*项.*?失败\s*(\d+)", output)
    if match:
        return {"tests": int(match.group(1)), "failures": int(match.group(2)), "errors": 0, "skipped": 0}
    if name == "verify_mars24":
        pass_lines = [line for line in output.splitlines() if "PASS" in line]
        return {"tests": len(pass_lines), "failures": 0, "errors": 0, "skipped": 0}
    return {"tests": None, "failures": None, "errors": None, "skipped": None}


def _parse_unittest_output(output: str) -> dict:
    ran = re.search(r"Ran\s+(\d+)\s+tests?", output)
    tests = int(ran.group(1)) if ran else 0
    failures = 0
    errors = 0
    skipped = 0
    failed_line = re.search(r"FAILED\s*\(([^)]*)\)", output)
    if failed_line:
        body = failed_line.group(1)
        for key in ("failures", "errors", "skipped"):
            m = re.search(key + r"=(\d+)", body)
            if m:
                if key == "failures":
                    failures = int(m.group(1))
                elif key == "errors":
                    errors = int(m.group(1))
                else:
                    skipped = int(m.group(1))
    return {"tests": tests, "failures": failures, "errors": errors, "skipped": skipped}


def _parse_testsuite_xml(path: pathlib.Path) -> dict:
    root = ET.parse(path).getroot()
    if root.tag == "testsuite":
        suite = root
    else:
        suites = root.findall(".//testsuite")
        if not suites:
            return {"tests": 0, "failures": 0, "errors": 0, "skipped": 0}
        return {
            "tests": sum(int(s.attrib.get("tests", 0)) for s in suites),
            "failures": sum(int(s.attrib.get("failures", 0)) for s in suites),
            "errors": sum(int(s.attrib.get("errors", 0)) for s in suites),
            "skipped": sum(int(s.attrib.get("skipped", 0)) for s in suites),
        }
    return {
        "tests": int(suite.attrib.get("tests", 0)),
        "failures": int(suite.attrib.get("failures", 0)),
        "errors": int(suite.attrib.get("errors", 0)),
        "skipped": int(suite.attrib.get("skipped", 0)),
    }


def collect_jvm_tests() -> dict:
    modules: dict[str, dict] = {}
    total = {"tests": 0, "failures": 0, "errors": 0, "skipped": 0}
    for module in JVM_TEST_MODULES:
        pattern = str(ROOT / module / "build/test-results/**/TEST-*.xml")
        files = sorted(
            path for path in glob.glob(pattern, recursive=True)
            if pathlib.Path(path).parent.name in {"test", "testDebugUnitTest"}
        )
        agg = {"tests": 0, "failures": 0, "errors": 0, "skipped": 0, "files": []}
        for rel in files:
            path = pathlib.Path(rel)
            try:
                parsed = _parse_testsuite_xml(path)
            except Exception as exc:  # noqa: BLE001
                parsed = {"tests": 0, "failures": 1, "errors": 0, "skipped": 0}
                print(f"[WARN] 无法解析测试 XML {path}: {exc}", file=sys.stderr)
            for key in ("tests", "failures", "errors", "skipped"):
                agg[key] += parsed[key]
            agg["files"].append(str(path.relative_to(ROOT)))
        modules[module] = agg
        for key in ("tests", "failures", "errors", "skipped"):
            total[key] += agg[key]
    total["modules"] = modules
    return total


ANDROID_TEST_MAX_AGE_SECONDS = 24 * 3600


def collect_android_tests() -> dict:
    pattern = str(ROOT / "app/build/outputs/androidTest-results/**/*.xml")
    files = sorted(glob.glob(pattern, recursive=True))
    agg = {"tests": 0, "failures": 0, "errors": 0, "skipped": 0, "files": [], "stale_files": []}
    now = time.time()
    for rel in files:
        path = pathlib.Path(rel)
        # 陈旧结果门禁（R6）：超过 24h 的仪器测试 XML 不计入通过证据；
        # 旧实现直接复用 4 天前的 XML 制造假绿。
        age_seconds = now - path.stat().st_mtime
        if age_seconds > ANDROID_TEST_MAX_AGE_SECONDS:
            agg["stale_files"].append(f"{path.relative_to(ROOT)}（{age_seconds / 3600:.1f}h 前）")
            continue
        try:
            root = ET.parse(path).getroot()
        except Exception as exc:  # noqa: BLE001
            agg["failures"] += 1
            print(f"[WARN] 无法解析仪器测试 XML {path}: {exc}", file=sys.stderr)
            continue
        if root.tag != "testsuite":
            continue
        parsed = _parse_testsuite_xml(path)
        for key in ("tests", "failures", "errors", "skipped"):
            agg[key] += parsed[key]
        agg["files"].append(str(path.relative_to(ROOT)))
    return agg


def _print_result(item: dict) -> None:
    parts = [f"[{'PASS' if item['returncode'] == 0 else 'FAIL'}] {item['name']}"]
    if item.get("tests") is not None:
        parts.append(f"tests={item['tests']}")
    if item.get("failures") is not None:
        parts.append(f"failures={item['failures']}")
    if item.get("errors") is not None:
        parts.append(f"errors={item['errors']}")
    parts.append(f"rc={item['returncode']}")
    parts.append(f"{item['seconds']}s")
    print(" ".join(parts), flush=True)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="星候离线全量验证")
    parser.add_argument("--skip-android-test", action="store_true", help="跳过 assembleDebugAndroidTest 构建")
    parser.add_argument("--timeout", type=int, default=900, help="单条命令超时秒数")
    args = parser.parse_args(argv)

    started = time.time()
    BUILD_DIR.mkdir(parents=True, exist_ok=True)
    commands: list[dict] = []

    # 1. Python 单测
    unit_item = _run_command(
        "python_unittest",
        [sys.executable, "-m", "unittest", "discover", "-s", "scripts/tests", "-v"],
        timeout=args.timeout,
    )
    unit_item.update(_parse_unittest_output(unit_item["output"]))
    commands.append(unit_item)

    # 2. 静态守卫 + Mars24 算例
    guards = [
        ("audit_v10", [sys.executable, str(ROOT / "scripts/audit_v10.py")]),
        ("audit_deep", [sys.executable, str(ROOT / "scripts/audit_deep.py")]),
        ("audit_weatherscene", [sys.executable, str(ROOT / "scripts/audit_weatherscene.py")]),
        ("audit_metrics", [sys.executable, str(ROOT / "scripts/audit_metrics.py")]),
        ("audit_contrast", [sys.executable, str(ROOT / "scripts/audit_contrast.py")]),
        ("audit_data_depth", [sys.executable, str(ROOT / "scripts/audit_data_depth.py"), "--strict"]),
        ("verify_mars24", [sys.executable, str(ROOT / "scripts/verify_mars24.py")]),
    ]
    for name, cmd in guards:
        item = _run_command(name, cmd, timeout=args.timeout)
        item.update(_parse_guard_output(name, item["output"]))
        commands.append(item)

    # 3. 离线 Gradle：全部 JVM 测试 + 构建
    jvm_item = _run_command("gradle_jvm_tests", _gradle_cmd(*GRADLE_JVM_TASKS, rerun_tests=True), timeout=args.timeout)
    commands.append(jvm_item)
    debug_item = _run_command("gradle_assemble_debug", _gradle_cmd(":app:assembleDebug"), timeout=args.timeout)
    commands.append(debug_item)
    if args.skip_android_test:
        android_item = {
            "name": "gradle_assemble_debug_android_test",
            "cmd": _gradle_cmd(":app:assembleDebugAndroidTest"),
            "returncode": 0,
            "tests": 0,
            "failures": 0,
            "errors": 0,
            "skipped": 0,
            "seconds": 0.0,
            "log": None,
            "output": "",
            "skipped_by_flag": True,
        }
        commands.append(android_item)
    else:
        android_item = _run_command(
            "gradle_assemble_debug_android_test",
            _gradle_cmd(":app:assembleDebugAndroidTest"),
            timeout=args.timeout,
        )
        commands.append(android_item)

    # 4. 解析真实测试 XML
    jvm = collect_jvm_tests()
    android_tests = collect_android_tests()
    jvm_item.update({
        "tests": jvm["tests"],
        "failures": jvm["failures"],
        "errors": jvm["errors"],
        "skipped": jvm["skipped"],
    })
    debug_item.update({"tests": 0, "failures": 0, "errors": 0, "skipped": 0})
    android_item.update({"tests": 0, "failures": 0, "errors": 0, "skipped": 0})

    for item in commands:
        _print_result(item)
    print(
        f"JVM 测试汇总: {jvm['tests']} 项，failures={jvm['failures']}，errors={jvm['errors']}，"
        f"skipped={jvm['skipped']}",
        flush=True,
    )
    for module, counts in jvm["modules"].items():
        print(f"  {module}: {counts['tests']} 项（failures={counts['failures']}, errors={counts['errors']}）")
    print(
        f"仪器测试汇总: {android_tests['tests']} 项，failures={android_tests['failures']}，"
        f"errors={android_tests['errors']}，skipped={android_tests['skipped']}",
        flush=True,
    )
    if android_tests.get("stale_files"):
        print(
            f"  [WARN] 陈旧仪器测试结果（>24h，未计入通过证据）: {'; '.join(android_tests['stale_files'][:4])}",
            flush=True,
        )

    # 5. 硬性规则：任何失败都不吞
    rule_failures: list[str] = []
    for item in commands:
        if item["returncode"] != 0:
            rule_failures.append(f"命令失败: {item['name']} rc={item['returncode']}")
        if (item.get("failures") or 0) > 0 or (item.get("errors") or 0) > 0:
            rule_failures.append(
                f"命令报告失败: {item['name']} failures={item.get('failures')} errors={item.get('errors')}"
            )
    if unit_item.get("tests", 0) <= 0:
        rule_failures.append("Python 单测数量为 0")
    if jvm["tests"] < MIN_JVM_TESTS:
        rule_failures.append(f"JVM 测试总数 {jvm['tests']} < {MIN_JVM_TESTS}")
    if jvm["failures"] > 0 or jvm["errors"] > 0:
        rule_failures.append(f"JVM 测试失败 failures={jvm['failures']} errors={jvm['errors']}")
    if android_tests["failures"] > 0 or android_tests["errors"] > 0:
        rule_failures.append(
            f"仪器测试失败 failures={android_tests['failures']} errors={android_tests['errors']}"
        )
    if android_tests["tests"] == 0 and android_tests["stale_files"] and not args.skip_android_test:
        rule_failures.append(
            "仪器测试 XML 全部陈旧（>24h），不作为通过证据：请在真机/模拟器重跑 :app:connectedDebugAndroidTest；"
            "陈旧文件: " + "; ".join(android_tests["stale_files"][:4])
        )

    total_seconds = round(time.time() - started, 2)
    summary = {
        "generated_at": _dt.datetime.now().isoformat(timespec="seconds"),
        "ok": not rule_failures,
        "total_seconds": total_seconds,
        "skip_android_test": args.skip_android_test,
        "commands": [{k: v for k, v in item.items() if k != "output"} for item in commands],
        "jvm_tests": jvm,
        "android_tests": android_tests,
        "rules": {
            "min_jvm_tests": MIN_JVM_TESTS,
            "jvm_total_ok": jvm["tests"] >= MIN_JVM_TESTS,
            "failures": rule_failures,
        },
    }
    SUMMARY_PATH.write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"汇总已写入: {SUMMARY_PATH.relative_to(ROOT)}（总耗时 {total_seconds}s）", flush=True)
    if rule_failures:
        print("验证失败：", flush=True)
        for failure in rule_failures:
            print("  - " + failure, flush=True)
        return 1
    print("全部验证通过。", flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
