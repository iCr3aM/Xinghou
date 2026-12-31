"""基线实机截图（最小化）：目的地页面与目的地管理页面，普通字号。

口径（2027-01-01 拍板）：
- 只截普通版（font_scale 1.0），不再采集 150%/200% 无障碍字号变体；
- 仅保留必要 UI 页：目的地页面（首页 Everest/月球）与目的地管理页面；
- 真实离线数据，不向 UI 填充假数据；AVD `xinghou_test`，headless，最小化时长。

用法：
    python scripts/capture_baseline.py

前置：`gradlew :app:assembleDebug` 已产出 app-debug.apk；当前无其他模拟器连接；
输出覆盖 docs/screenshots/v36_20261226/（01/10/12 + report.json）。
"""
from __future__ import annotations

import datetime as _dt
import json
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[1]
SDK = ROOT / ".android-sdk"
ADB = str(SDK / "platform-tools" / "adb.exe")
EMULATOR = str(SDK / "emulator" / "emulator.exe")
AVD = "xinghou_test"
APK = ROOT / "app/build/outputs/apk/debug/app-debug.apk"
PACKAGE = "com.xinghou.weather"
ACTIVITY = "com.xinghou.weather/.MainActivity"
OUT = ROOT / "docs/screenshots/v36_20261226"
RAW = ROOT / "build/baseline_raw"


def adb(*args: str, timeout: int = 60, binary: bool = False):
    proc = subprocess.run([ADB, *args], capture_output=True, timeout=timeout)
    if binary:
        return proc.stdout
    return proc.stdout.decode("utf-8", "replace") + proc.stderr.decode("utf-8", "replace")


class EmulatorSession:
    """与 capture_c13_acceptance 同口径的 headless 启动/等待/关闭。"""

    def __init__(self) -> None:
        self.proc: subprocess.Popen | None = None
        self.log_handle = None

    def start(self) -> None:
        RAW.mkdir(parents=True, exist_ok=True)
        existing = adb("devices", timeout=20)
        if "emulator-" in existing:
            raise RuntimeError(f"已有模拟器连接，先关闭再运行:\n{existing}")
        self.log_handle = open(RAW / "emulator.log", "wb")
        self.proc = subprocess.Popen(
            [
                EMULATOR, "-avd", AVD, "-no-window", "-no-audio", "-no-boot-anim",
                "-gpu", "host", "-no-snapshot", "-memory", "2048",
            ],
            stdout=self.log_handle,
            stderr=subprocess.STDOUT,
            cwd=str(ROOT),
        )
        deadline = time.time() + 240
        while time.time() < deadline:
            out = adb("devices", timeout=20)
            if "emulator-" in out and re.search(r"emulator-\d+\s+device", out):
                break
            if self.proc.poll() is not None:
                raise RuntimeError("模拟器进程提前退出，见 build/baseline_raw/emulator.log")
            time.sleep(2)
        else:
            raise RuntimeError("等待模拟器设备超时")
        adb("wait-for-device", timeout=120)
        deadline = time.time() + 240
        while time.time() < deadline:
            if adb("shell", "getprop", "sys.boot_completed", timeout=20).strip() == "1":
                break
            time.sleep(2)
        else:
            raise RuntimeError("等待 sys.boot_completed 超时")
        time.sleep(3)

    def stop(self) -> None:
        try:
            adb("emu", "kill", timeout=20)
        except Exception:
            pass
        if self.proc is not None:
            try:
                self.proc.wait(timeout=25)
            except subprocess.TimeoutExpired:
                self.proc.terminate()
        if self.log_handle is not None:
            self.log_handle.close()


def shell(cmd: str, timeout: int = 60) -> str:
    return adb("shell", cmd, timeout=timeout)


def dump_ui(retries: int = 6) -> str:
    for _ in range(retries):
        out = shell("uiautomator dump /sdcard/window_dump.xml", timeout=40)
        if "dumped" in out or "UI hierchary" in out:
            data = adb("exec-out", "cat", "/sdcard/window_dump.xml", binary=True, timeout=30)
            try:
                root = ET.fromstring(data)
                if root.tag == "hierarchy":
                    return data.decode("utf-8", "replace")
            except ET.ParseError:
                pass
        time.sleep(0.35)
    return ""


def find_desc_rect(xml: str, desc: str):
    """按 content-description 精确匹配节点，返回中心坐标。"""
    try:
        root = ET.fromstring(xml)
    except ET.ParseError:
        return None
    for node in root.iter("node"):
        if node.attrib.get("content-desc", "").strip() == desc:
            m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", node.attrib.get("bounds", ""))
            if m:
                left, top, right, bottom = (int(v) for v in m.groups())
                return ((left + right) // 2, (top + bottom) // 2)
    return None


def ui_texts(xml: str) -> list[str]:
    try:
        root = ET.fromstring(xml)
    except ET.ParseError:
        return []
    out: list[str] = []
    for node in root.iter("node"):
        for key in ("text", "content-desc"):
            value = node.attrib.get(key, "").strip()
            if value:
                out.append(value)
    return out


def wait_until(pred, timeout: float, interval: float = 0.8) -> bool:
    deadline = time.time() + timeout
    while time.time() < deadline:
        if pred():
            return True
        time.sleep(interval)
    return False


def save_shot(name: str) -> None:
    data = adb("exec-out", "screencap", "-p", binary=True, timeout=30)
    if len(data) < 50_000:
        raise RuntimeError(f"{name}: 截图过小（{len(data)}B），疑似空白/未加载")
    (OUT / name).write_bytes(data)
    print(f"[shot] {name}（{len(data) // 1024}KB）", flush=True)


def swipe_pager_next() -> None:
    shell("input swipe 950 1200 130 1200 260")
    time.sleep(1.4)


def main() -> int:
    if not APK.is_file():
        raise RuntimeError(f"缺少 APK: {APK}（先运行 gradlew :app:assembleDebug）")
    OUT.mkdir(parents=True, exist_ok=True)
    session = EmulatorSession()
    checks: dict[str, bool] = {}
    session.start()
    try:
        shell("input keyevent 224")  # WAKEUP
        shell("wm dismiss-keyguard")
        # 普通字号口径：重置尺寸/密度，font_scale 固定 1.0（不采集 150%/200% 变体）
        shell("wm size reset")
        shell("wm density reset")
        shell("settings put system font_scale 1.0")
        time.sleep(1.5)
        shell(f"pm clear {PACKAGE}")
        print("[install]", adb("install", "-r", str(APK), timeout=180).strip().splitlines()[-1], flush=True)
        shell(f"am start -n {ACTIVITY}")

        def has_home_list() -> bool:
            return "home_list" in dump_ui()

        if not wait_until(has_home_list, timeout=60):
            raise RuntimeError("60s 内未等到首页（home_list），启动失败")
        time.sleep(1.5)

        # 目的地页面：默认选中目的地（火星耶泽罗，保存列表首位）
        xml = dump_ui()
        texts = ui_texts(xml)
        checks["home_default_title"] = any(("火星" in t or "耶泽罗" in t) for t in texts)
        if not checks["home_default_title"]:
            raise RuntimeError(f"首页未找到默认目的地标题，当前文本: {texts[:12]!r}")
        save_shot("01_home_default.png")

        # 目的地页面（月球）：横向翻页至月球页
        found_moon = False
        for _ in range(4):
            swipe_pager_next()
            texts = ui_texts(dump_ui())
            if any("月球" in t for t in texts):
                found_moon = True
                break
        checks["home_moon_title"] = found_moon
        if not found_moon:
            raise RuntimeError("4 次翻页内未找到月球页")
        save_shot("10_home_moon.png")

        # 目的地管理页面：经英雄标题（contentDescription=目的地管理）进入
        rect = find_desc_rect(dump_ui(), "目的地管理")
        if rect is None:
            raise RuntimeError("未找到「目的地管理」入口（英雄标题）")
        shell(f"input tap {rect[0]} {rect[1]}")

        def has_manage_cards() -> bool:
            return "manage_card_" in dump_ui()

        if not wait_until(has_manage_cards, timeout=30):
            raise RuntimeError("30s 内未等到管理页卡片（manage_card_）")
        time.sleep(1.2)
        xml = dump_ui()
        texts = ui_texts(xml)
        checks["manage_cards"] = "manage_card_" in xml and any("月球" in t for t in texts)
        if not checks["manage_cards"]:
            raise RuntimeError(f"管理页卡片校验失败: {texts[:12]!r}")
        save_shot("12_manage_default.png")

        shell("input keyevent 4")  # BACK
        shell(f"am force-stop {PACKAGE}")

        package_dump = shell(f"dumpsys package {PACKAGE}", timeout=30)
        version_name = next((m for m in re.findall(r"versionName=([\w.\-]+)", package_dump)), "")
        version_code = next((m for m in re.findall(r"versionCode=(\d+)", package_dump)), "")
        resolution = shell("wm size", timeout=20).strip().splitlines()[-1].strip()
        density = shell("wm density", timeout=20).strip().splitlines()[-1].strip()
        api = shell("getprop ro.build.version.sdk", timeout=20).strip()
        report = {
            "captured_at": _dt.datetime.now().isoformat(timespec="seconds"),
            "device": {
                "avd": AVD,
                "resolution": resolution,
                "density": density,
                "font_scale": "1.0",
                "api": api,
            },
            "apk": {"file": "app/build/outputs/apk/debug/app-debug.apk",
                    "version_name": version_name, "version_code": version_code},
            "shots": [
                {"file": "01_home_default.png", "page": "目的地页面（默认火星耶泽罗）"},
                {"file": "10_home_moon.png", "page": "目的地页面（月球）"},
                {"file": "12_manage_default.png", "page": "目的地管理页面"},
            ],
            "口径": "普通字号（font_scale 1.0），不采集 150%/200% 无障碍变体；真实离线数据，无假填充",
            "checks": checks,
        }
        (OUT / "report.json").write_text(
            json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8",
        )
        print(f"[report] {OUT / 'report.json'}", flush=True)
        failed = [name for name, ok in checks.items() if not ok]
        if failed:
            print(f"校验失败: {failed}", flush=True)
            return 1
        print("基线截图完成：01/10/12 普通字号三张 + report.json", flush=True)
        return 0
    finally:
        session.stop()


if __name__ == "__main__":
    sys.exit(main())
