#!/usr/bin/env python3
"""星候 C13 全量实机验收采集工具（长期验收资产）。

职责：
1. 以 `-avd xinghou_test -no-window -no-audio -no-boot-anim -gpu host -no-snapshot -memory 2048`
   冷启动模拟器，安装最新 debug APK，固定系统时钟到真实自然时刻（2026-12-26 12:00 +08:00），
   全程用真实目录与引擎数据操作 App，不向 UI 注入假数据；结束时恢复所有设备设置并确认无 qemu 残留。
2. 通过 uiautomator 节点树等待数据加载后再截图，Pillow 校验尺寸/颜色数/亮度标准差，保存原始 PNG 与
   同名 bounds XML 到 `build/c13_raw/`。
3. 调用 `scripts/audit_metrics.py --require-measurement` 做真实几何测量：底部 16±4dp、今日胶囊内边距、
   叶子文本两两不重叠，结果写入 `metrics_results.json`。
4. 采集多形态矩阵、连续动作中间帧、场景路径日志、冷启动/帧率/内存/Monkey/低端降档、昼夜三态与
   TalkBack 遍历，输出 JSON/PNG 证据；`--archive-dir` 可把正式归档集复制到 `docs/screenshots/c13_20261225/`。

用法：
    python scripts/capture_c13_acceptance.py                 # 全部阶段
    python scripts/capture_c13_acceptance.py --only default,forms
    python scripts/capture_c13_acceptance.py --archive-dir docs/screenshots/c13_20261225
"""
from __future__ import annotations

import argparse
import datetime as _dt
import io
import json
import os
import pathlib
import re
import shutil
import subprocess
import sys
import threading
import time
import xml.etree.ElementTree as ET

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parents[1]
SDK = pathlib.Path(os.environ.get("ANDROID_HOME") or (ROOT / ".android-sdk"))
ADB = str(SDK / "platform-tools" / "adb.exe")
EMULATOR = str(SDK / "emulator" / "emulator.exe")
AVD = "xinghou_test"
PACKAGE = "com.xinghou.weather"
ACTIVITY = "com.xinghou.weather/.MainActivity"
TEST_PACKAGE = "com.xinghou.weather.test"
TEST_IME = "com.xinghou.weather.test/com.xinghou.weather.UnicodeInputIme"
TEST_IME_RECEIVER = "com.xinghou.weather.test/com.xinghou.weather.UnicodeInputImeReceiver"
TALKBACK_SERVICE = "com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService"
APK = ROOT / "app/build/outputs/apk/debug/app-debug.apk"
TEST_APK = ROOT / "app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
RAW = ROOT / "build/c13_raw"
BOUNDS_DIR = RAW / "bounds"
FRAMES_DIR = RAW / "frames"
PERF_DIR = RAW / "perf"
TZ = _dt.timezone(_dt.timedelta(hours=8))
FIXED_TIME = _dt.datetime(2026, 12, 26, 12, 0, 0, tzinfo=TZ)

BANNED_TERMS = [
    "星候预警", "模拟", "模型", "离线模型", "参考层", "情景", "估算", "预估",
    "非实时", "仅参考", "机制", "规则", "电脑", "AI", "NPC", "E0", "E1", "E2", "E3",
    "气闸", "出舱窗口", "通信延迟", "\u00b7",
]
BANNED_WORDS = {"AI", "NPC", "E0", "E1", "E2", "E3"}


def epoch_ms(dt: _dt.datetime) -> int:
    return int(dt.timestamp() * 1000)


def rel(path: pathlib.Path) -> str:
    try:
        return str(path.resolve().relative_to(ROOT.resolve())).replace("\\", "/")
    except ValueError:
        return str(path)


def adb(*args: str, timeout: int = 60, binary: bool = False):
    proc = subprocess.run([ADB, *args], capture_output=True, timeout=timeout)
    if binary:
        return proc.stdout
    return proc.stdout.decode("utf-8", "replace") + proc.stderr.decode("utf-8", "replace")


class EmulatorSession:
    def __init__(self) -> None:
        self.proc: subprocess.Popen | None = None
        self.log_handle = None

    def start(self) -> None:
        RAW.mkdir(parents=True, exist_ok=True)
        existing = adb("devices", timeout=20)
        if "emulator-" in existing:
            raise RuntimeError(f"已有模拟器连接，先关闭再运行采集脚本:\n{existing}")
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
                raise RuntimeError("模拟器进程提前退出，见 build/c13_raw/emulator.log")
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

    def stop(self) -> dict:
        result = {"adb_emu_kill": None, "process_exited": False, "qemu_remaining": []}
        try:
            result["adb_emu_kill"] = adb("emu", "kill", timeout=20).strip()
        except Exception as exc:  # noqa: BLE001
            result["adb_emu_kill"] = f"error: {exc}"
        if self.proc is not None:
            try:
                self.proc.wait(timeout=25)
            except subprocess.TimeoutExpired:
                self.proc.terminate()
                try:
                    self.proc.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    self.proc.kill()
            result["process_exited"] = self.proc.poll() is not None
        time.sleep(2)
        ps = subprocess.run(
            ["powershell", "-NoProfile", "-Command",
             "Get-Process | Where-Object { $_.ProcessName -like 'qemu-system*' } | Select-Object -ExpandProperty ProcessName"],
            capture_output=True, text=True, timeout=30,
        )
        result["qemu_remaining"] = [line.strip() for line in ps.stdout.splitlines() if line.strip()]
        if self.log_handle is not None:
            self.log_handle.close()
        return result


class Device:
    def __init__(self) -> None:
        self.saved_timezone = ""
        self.saved_auto_time = ""
        self.saved_auto_time_zone = ""
        self.saved_font_scale = ""
        self.saved_animator = ""
        self.saved_a11y_enabled = ""
        self.saved_a11y_services = ""
        self.saved_ime = ""
        self.saved_screen_off_timeout = ""
        self.saved_stay_on = ""
        self.saved_show_ime = ""
        self.original_time_ms = 0

    # ---- basic adb ----
    def shell(self, cmd: str, timeout: int = 60, binary: bool = False):
        return adb("shell", cmd, timeout=timeout, binary=binary)

    def adb(self, *args: str, timeout: int = 60, binary: bool = False):
        return adb(*args, timeout=timeout, binary=binary)

    def root(self) -> None:
        out = adb("root", timeout=30)
        time.sleep(2)
        adb("wait-for-device", timeout=60)
        print(f"[setup] adb root: {out.strip()}", flush=True)

    def snapshot_settings(self) -> None:
        self.saved_timezone = self.shell("getprop persist.sys.timezone").strip()
        self.saved_auto_time = self.shell("settings get global auto_time").strip()
        self.saved_auto_time_zone = self.shell("settings get global auto_time_zone").strip()
        self.saved_font_scale = self.shell("settings get system font_scale").strip()
        self.saved_animator = self.shell("settings get global animator_duration_scale").strip()
        self.saved_a11y_enabled = self.shell("settings get secure accessibility_enabled").strip()
        self.saved_a11y_services = self.shell("settings get secure enabled_accessibility_services").strip()
        self.saved_ime = self.shell("settings get secure default_input_method").strip()
        self.saved_screen_off_timeout = self.shell("settings get system screen_off_timeout").strip()
        self.saved_stay_on = self.shell("settings get global stay_on_while_plugged_in").strip()
        self.saved_show_ime = self.shell("settings get secure show_ime_with_hard_keyboard").strip()
        try:
            self.original_time_ms = int(self.shell("date +%s").strip()) * 1000
        except ValueError:
            self.original_time_ms = 0
        print(
            "[setup] 原始设置: tz=%s auto_time=%s font=%s animator=%s a11y=%s/%s ime=%s"
            % (self.saved_timezone, self.saved_auto_time, self.saved_font_scale, self.saved_animator,
               self.saved_a11y_enabled, self.saved_a11y_services, self.saved_ime),
            flush=True,
        )

    def prepare(self) -> None:
        # 先恢复干净基线：关闭无障碍/第三方测试输入法/动效缩放，避免历史设置污染截图
        self.shell("settings put secure accessibility_enabled 0")
        self.shell("settings put secure enabled_accessibility_services ''")
        self.shell("settings put secure default_input_method com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME")
        self.shell("settings put global animator_duration_scale 1.0")
        self.shell("ime reset")
        self.shell("settings put global auto_time 0")
        self.shell("settings put global auto_time_zone 0")
        self.shell("cmd alarm set-timezone Asia/Shanghai")
        self.shell("settings put system screen_off_timeout 1800000")
        self.shell("settings put global stay_on_while_plugged_in 7")
        self.shell("settings put secure show_ime_with_hard_keyboard 1")
        self.shell("input keyevent KEYCODE_WAKEUP")
        self.shell("wm dismiss-keyguard")
        self.reset_display()
        time.sleep(1.0)

    def restore_settings(self) -> None:
        self.shell("wm size reset")
        self.shell("wm density reset")
        restore_font = self.saved_font_scale if self.saved_font_scale not in ("", "null") else "1.0"
        restore_animator = self.saved_animator if self.saved_animator not in ("", "null") else "1.0"
        self.shell(f"settings put system font_scale {restore_font}")
        self.shell(f"settings put global animator_duration_scale {restore_animator}")
        if self.saved_timezone:
            self.shell(f"cmd alarm set-timezone {self.saved_timezone}")
        if self.original_time_ms:
            self.set_time(self.original_time_ms)
        if self.saved_auto_time:
            self.shell(f"settings put global auto_time {self.saved_auto_time}")
        if self.saved_auto_time_zone:
            self.shell(f"settings put global auto_time_zone {self.saved_auto_time_zone}")
        self.shell("settings put secure accessibility_enabled 0")
        self.shell("settings put secure enabled_accessibility_services ''")
        if self.saved_a11y_enabled and self.saved_a11y_enabled not in ("0", "null", ""):
            self.shell(f"settings put secure accessibility_enabled {self.saved_a11y_enabled}")
        if self.saved_a11y_services and self.saved_a11y_services not in ("null", ""):
            self.shell(f"settings put secure enabled_accessibility_services {self.saved_a11y_services}")
        if self.saved_ime and self.saved_ime not in ("null", ""):
            self.shell(f"settings put secure default_input_method {self.saved_ime}")
        self.shell("ime reset")
        if self.saved_screen_off_timeout and self.saved_screen_off_timeout not in ("null", ""):
            self.shell(f"settings put system screen_off_timeout {self.saved_screen_off_timeout}")
        if self.saved_stay_on and self.saved_stay_on not in ("null", ""):
            self.shell(f"settings put global stay_on_while_plugged_in {self.saved_stay_on}")
        if self.saved_show_ime and self.saved_show_ime not in ("null", ""):
            self.shell(f"settings put secure show_ime_with_hard_keyboard {self.saved_show_ime}")

    def set_time(self, ms: int) -> None:
        out = self.shell(f"cmd alarm set-time {ms}")
        time.sleep(0.4)
        cur = self.shell("date +%s").strip()
        ok = False
        try:
            ok = abs(int(cur) * 1000 - ms) <= 90_000
        except ValueError:
            ok = False
        if not ok:
            local = _dt.datetime.fromtimestamp(ms / 1000.0, TZ)
            self.shell(f"date {local:%m%d%H%M%Y.%S}")
            time.sleep(0.3)
            cur = self.shell("date +%s").strip()
        print(f"[time] set {ms} -> {self.shell('date').strip()} (cmd: {out.strip()[:60]})", flush=True)

    def reset_display(self) -> None:
        self.shell("wm size reset")
        self.shell("wm density reset")
        self.shell("settings put system font_scale 1.0")
        time.sleep(1.5)

    def apply_display(self, size: str | None, density: int, font_scale: float) -> None:
        if size:
            self.shell(f"wm size {size}")
        else:
            self.shell("wm size reset")
        self.shell(f"wm density {density}")
        self.shell(f"settings put system font_scale {font_scale}")
        time.sleep(2.2)

    def wm_size(self) -> tuple[int, int]:
        out = self.shell("wm size")
        m = re.search(r"Override size:\s*(\d+)x(\d+)", out) or re.search(r"Physical size:\s*(\d+)x(\d+)", out)
        return (int(m.group(1)), int(m.group(2))) if m else (0, 0)

    def density_dpi(self) -> int:
        out = self.shell("wm density")
        m = re.search(r"Override density:\s*(\d+)", out) or re.search(r"Physical density:\s*(\d+)", out)
        return int(m.group(1)) if m else 0

    def install(self) -> None:
        if not APK.is_file():
            raise RuntimeError(f"缺少 APK: {APK}（先运行 verify_all.py 或 assembleDebug）")
        out = self.adb("install", "-r", str(APK), timeout=180)
        print(f"[install] app: {out.strip().splitlines()[-1]}", flush=True)
        if TEST_APK.is_file():
            out = self.adb("install", "-r", str(TEST_APK), timeout=180)
            print(f"[install] androidTest: {out.strip().splitlines()[-1]}", flush=True)

    # ---- app lifecycle ----
    def pm_clear(self) -> None:
        self.shell(f"pm clear {PACKAGE}")

    def force_stop(self) -> None:
        self.shell(f"am force-stop {PACKAGE}")

    def launch(self) -> None:
        self.shell(f"am start -n {ACTIVITY}")
        time.sleep(0.3)

    # ---- screen ----
    def screencap(self) -> bytes:
        return self.adb("exec-out", "screencap", "-p", binary=True, timeout=30)

    def dump_ui(self, retries: int = 6) -> str:
        for _ in range(retries):
            out = self.shell("uiautomator dump /sdcard/window_dump.xml", timeout=40)
            if "dumped" in out or "UI hierchary" in out:
                data = self.adb("exec-out", "cat", "/sdcard/window_dump.xml", binary=True, timeout=30)
                try:
                    root = ET.fromstring(data)
                    if root.tag == "hierarchy":
                        return data.decode("utf-8", "replace")
                except ET.ParseError:
                    pass
            time.sleep(0.35)
        return ""

    def tap(self, x: int, y: int) -> None:
        self.shell(f"input tap {int(x)} {int(y)}")

    def swipe(self, x1: int, y1: int, x2: int, y2: int, duration_ms: int) -> None:
        self.shell(f"input swipe {int(x1)} {int(y1)} {int(x2)} {int(y2)} {int(duration_ms)}")

    def key(self, code: str) -> None:
        self.shell(f"input keyevent {code}")


def parse_rect(raw: str):
    m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", raw or "")
    if not m:
        return None
    return tuple(int(v) for v in m.groups())


def parse_nodes(xml: str) -> list[dict]:
    if not xml:
        return []
    try:
        root = ET.fromstring(xml)
    except ET.ParseError:
        return []
    out = []
    for node in root.iter("node"):
        rid = node.attrib.get("resource-id", "").strip()
        tag = rid.rsplit(":id/", 1)[1] if ":id/" in rid else rid
        out.append({
            "text": node.attrib.get("text", "").strip(),
            "desc": node.attrib.get("content-desc", "").strip(),
            "tag": tag,
            "rid": rid,
            "bounds": parse_rect(node.attrib.get("bounds", "")),
            "clickable": node.attrib.get("clickable") == "true",
            "class": node.attrib.get("class", ""),
        })
    return out


def node_center(node: dict) -> tuple[int, int]:
    l, t, r, b = node["bounds"]
    return (l + r) // 2, (t + b) // 2


def find_node(nodes, text=None, desc=None, tag=None, contains=False, tag_prefix=None):
    for n in nodes:
        if text is not None:
            value = n["text"]
            if not ((text in value) if contains else (value == text)):
                continue
        if desc is not None:
            value = n["desc"]
            if not ((desc in value) if contains else (value == desc)):
                continue
        if tag is not None and n["tag"] != tag:
            continue
        if tag_prefix is not None and not n["tag"].startswith(tag_prefix):
            continue
        return n
    return None


def find_all(nodes, tag_prefix=None, text_contains=None, desc_contains=None):
    res = []
    for n in nodes:
        if tag_prefix is not None and not n["tag"].startswith(tag_prefix):
            continue
        if text_contains is not None and text_contains not in n["text"]:
            continue
        if desc_contains is not None and desc_contains not in n["desc"]:
            continue
        res.append(n)
    return res


def wait_for(dev: Device, predicate, timeout: float = 25.0, interval: float = 0.5):
    deadline = time.time() + timeout
    last_xml = ""
    last_nodes: list[dict] = []
    while time.time() < deadline:
        xml = dev.dump_ui()
        nodes = parse_nodes(xml)
        last_xml, last_nodes = xml, nodes
        if predicate(xml, nodes):
            return xml, nodes
        time.sleep(interval)
    return None, last_nodes


def wait_text(dev: Device, text: str, timeout: float = 20.0, contains: bool = True):
    def pred(xml, nodes):
        return find_node(nodes, text=text, contains=contains) is not None
    return wait_for(dev, pred, timeout=timeout)


def wait_title_centered(dev: Device, title: str, timeout: float = 8.0):
    """等待分页标题水平居中（页面已吸附），避免在翻页动画中间态截图。"""
    w, h = screen_wh(dev)

    def pred(xml, nodes):
        node = find_node(nodes, text=title, contains=True)
        if node is None or not node["bounds"]:
            return False
        l, t, r, b = node["bounds"]
        # 标题左对齐：完整落在视口内（未被左右边缘裁切）且左缘位于页面左侧区域即视为该页已吸附
        return l >= w * 0.02 and r <= w * 0.98 and l <= w * 0.35

    return wait_for(dev, pred, timeout=timeout)


def wait_tag(dev: Device, tag: str, timeout: float = 20.0):
    def pred(xml, nodes):
        return find_node(nodes, tag=tag) is not None
    return wait_for(dev, pred, timeout=timeout)


def wait_desc(dev: Device, desc: str, timeout: float = 20.0, contains: bool = True):
    def pred(xml, nodes):
        return find_node(nodes, desc=desc, contains=contains) is not None
    return wait_for(dev, pred, timeout=timeout)


def wait_home(dev: Device, timeout: float = 30.0):
    def pred(xml, nodes):
        return find_node(nodes, text="预报", contains=False) is not None and find_node(nodes, tag="home_list") is not None
    return wait_for(dev, pred, timeout=timeout)


def wait_gone(dev: Device, desc: str, timeout: float = 10.0, contains: bool = True) -> bool:
    deadline = time.time() + timeout
    while time.time() < deadline:
        xml = dev.dump_ui()
        if xml:
            nodes = parse_nodes(xml)
            if find_node(nodes, desc=desc, contains=contains) is None:
                return True
        time.sleep(0.3)
    return False


def screen_wh(dev: Device) -> tuple[int, int]:
    w, h = dev.wm_size()
    return w or 1080, h or 2340


def scroll_down(dev: Device, fraction: float = 0.45) -> None:
    w, h = screen_wh(dev)
    dev.swipe(w // 2, int(h * 0.72), w // 2, int(h * (0.72 - fraction)), 350)


def scroll_up(dev: Device, fraction: float = 0.45) -> None:
    w, h = screen_wh(dev)
    dev.swipe(w // 2, int(h * 0.30), w // 2, int(h * (0.30 + fraction)), 350)


def scroll_to_bottom(dev: Device, max_swipes: int = 26) -> list[dict]:
    nodes: list[dict] = []
    for _ in range(max_swipes):
        nodes = parse_nodes(dev.dump_ui())
        footer = find_node(nodes, tag="footer_data_note")
        dock = find_node(nodes, tag="dock_bounds_anchor")
        if footer is not None and footer["bounds"]:
            if dock is None or dock["bounds"] is None or footer["bounds"][3] <= dock["bounds"][1] + 2:
                return nodes
        scroll_down(dev, 0.35)
        time.sleep(0.5)
    return nodes


def scroll_to_top(dev: Device, max_swipes: int = 12) -> list[dict]:
    nodes: list[dict] = []
    w, h = screen_wh(dev)
    for _ in range(max_swipes):
        nodes = parse_nodes(dev.dump_ui())
        node = find_node(nodes, text="预报", contains=False)
        if node is not None and node["bounds"] and -8 <= node["bounds"][1] < h * 0.45:
            if find_node(nodes, text="15 日预报", contains=False) is not None:
                return nodes
        scroll_up(dev)
        time.sleep(0.45)
    return nodes


def _visible_above_dock(nodes: list[dict], node: dict, height: int) -> bool:
    if node is None or not node["bounds"]:
        return False
    dock = find_node(nodes, tag="dock_bounds_anchor")
    limit = dock["bounds"][1] - 8 if dock is not None and dock["bounds"] else int(height * 0.86)
    return node["bounds"][1] >= 0 and node["bounds"][3] <= limit


def scroll_until_tag(dev: Device, tag: str, max_swipes: int = 22):
    w, h = screen_wh(dev)
    for _ in range(max_swipes):
        nodes = parse_nodes(dev.dump_ui())
        node = find_node(nodes, tag=tag)
        if _visible_above_dock(nodes, node, h):
            return node
        scroll_down(dev, 0.4 if node is not None else 0.55)
        time.sleep(0.5)
    return None


def scroll_until_text(dev: Device, text: str, max_swipes: int = 22, contains: bool = True):
    w, h = screen_wh(dev)
    for _ in range(max_swipes):
        nodes = parse_nodes(dev.dump_ui())
        node = find_node(nodes, text=text, contains=contains)
        if _visible_above_dock(nodes, node, h):
            return node
        scroll_down(dev, 0.4 if node is not None else 0.55)
        time.sleep(0.5)
    return None


# ---------------- image helpers ----------------

def validate_png(png_bytes: bytes, expect_size: tuple[int, int] | None) -> dict:
    im = Image.open(io.BytesIO(png_bytes)).convert("RGB")
    info = {"width": im.size[0], "height": im.size[1], "size_ok": True}
    if expect_size and im.size != expect_size:
        info["size_ok"] = False
        info["expected"] = list(expect_size)
    small = im.resize((135, 292))
    colors = small.getcolors(maxcolors=200000)
    info["sampled_colors"] = len(colors) if colors else 200000
    pixels = list(small.get_flattened_data()) if hasattr(small, "get_flattened_data") else list(small.getdata())
    luma = [0.2126 * r + 0.7152 * g + 0.0722 * b for r, g, b in pixels]
    mean = sum(luma) / len(luma)
    std = (sum((v - mean) ** 2 for v in luma) / len(luma)) ** 0.5
    info["luma_std"] = round(std, 2)
    info["non_blank"] = info["sampled_colors"] > 50 and std > 8.0
    return info


def green_focus_box(png_bytes: bytes):
    im = Image.open(io.BytesIO(png_bytes)).convert("RGB")
    w, h = im.size
    px = im.load()
    xs, ys = [], []
    for y in range(0, h, 2):
        for x in range(0, w, 2):
            r, g, b = px[x, y]
            if g > 110 and g > r + 35 and g > b + 35:
                xs.append(x)
                ys.append(y)
    if not xs:
        return None
    return (min(xs), min(ys), max(xs), max(ys))


def match_node_by_box(nodes: list[dict], box):
    if not box:
        return None
    cx = (box[0] + box[2]) / 2.0
    cy = (box[1] + box[3]) / 2.0
    best = None
    for n in nodes:
        if not n["bounds"]:
            continue
        l, t, r, b = n["bounds"]
        if l - 10 <= cx <= r + 10 and t - 10 <= cy <= b + 10:
            if n["text"] or n["desc"] or n["tag"]:
                area = (r - l) * (b - t)
                if best is None or area < best[0]:
                    best = (area, n)
    return best[1] if best else None


def screencap_raw_image(dev: Device):
    """无 PNG 编码的原始帧抓取（显著降低单帧延迟，用于捕捉退场动画中间位移）。"""
    data = dev.adb("exec-out", "screencap", binary=True, timeout=30)
    if len(data) < 16:
        return None
    w = int.from_bytes(data[0:4], "little")
    h = int.from_bytes(data[4:8], "little")
    fmt = int.from_bytes(data[8:12], "little")
    pixels = data[12:12 + w * h * 4]
    if fmt == 1:
        return Image.frombytes("RGBA", (w, h), pixels).convert("RGB")
    if fmt == 2:
        return Image.frombytes("RGB", (w, h), pixels, "raw", "RGBX")
    if fmt == 3:
        return Image.frombytes("RGB", (w, h), data[12:12 + w * h * 3])
    return None


def region_diff(a, b, top_frac: float = 0.34, bottom_frac: float = 0.96) -> float:
    """下半屏区域平均通道差（降采样），用于识别半透明/位移中的 Sheet 中间帧。"""
    sa = a.convert("RGB").resize((135, 292))
    sb = b.convert("RGB").resize((135, 292))
    pa = list(sa.get_flattened_data()) if hasattr(sa, "get_flattened_data") else list(sa.getdata())
    pb = list(sb.get_flattened_data()) if hasattr(sb, "get_flattened_data") else list(sb.getdata())
    y0 = int(292 * top_frac)
    y1 = int(292 * bottom_frac)
    total = 0
    count = 0
    for y in range(y0, y1):
        base = y * 135
        for x in range(135):
            r1, g1, b1 = pa[base + x]
            r2, g2, b2 = pb[base + x]
            total += abs(r1 - r2) + abs(g1 - g2) + abs(b1 - b2)
            count += 3
    return round(total / max(count, 1), 3)


def sheet_top_y(source, panel_rgb: tuple[int, int, int], threshold: int = 7):
    im = source if isinstance(source, Image.Image) else Image.open(io.BytesIO(source)).convert("RGB")
    w, h = im.size
    px = im.load()
    x = w // 2

    def match(xx, yy):
        r, g, b = px[xx, yy]
        return abs(r - panel_rgb[0]) <= threshold and abs(g - panel_rgb[1]) <= threshold and abs(b - panel_rgb[2]) <= threshold

    run = 0
    start = None
    for y in range(h):
        if match(x, y) and match(w // 2 - 150, y) and match(w // 2 + 150, y):
            if start is None:
                start = y
            run += 1
            if run >= 8:
                return start
        else:
            start = None
            run = 0
    return None


# ---------------- capture / metrics context ----------------

class CaptureContext:
    def __init__(self) -> None:
        self.captures: list[dict] = []
        self.metrics: list[dict] = []
        self.scenario: dict = {}
        self.frames_manifest: dict = {}
        self.perf: dict = {}
        self.talkback: dict = {"steps": [], "banned_hits": []}
        self.failures: list[str] = []

    def load_existing(self) -> None:
        metrics_path = RAW / "metrics_results.json"
        if metrics_path.is_file():
            try:
                data = json.loads(metrics_path.read_text(encoding="utf-8"))
                self.captures = data.get("captures", [])
                self.metrics = data.get("checks", [])
            except (json.JSONDecodeError, OSError):
                pass
        scenario_path = RAW / "scenario_manifest.json"
        if scenario_path.is_file():
            try:
                self.scenario = json.loads(scenario_path.read_text(encoding="utf-8"))
            except (json.JSONDecodeError, OSError):
                pass

    def save(self) -> None:
        RAW.mkdir(parents=True, exist_ok=True)
        # 分阶段运行时合并既有采集结果：同名截图/同一测量项以最新为准
        existing_captures: dict[str, dict] = {}
        existing_checks: dict[tuple[str, str], dict] = {}
        metrics_path = RAW / "metrics_results.json"
        if metrics_path.is_file():
            try:
                data = json.loads(metrics_path.read_text(encoding="utf-8"))
                existing_captures = {c["name"]: c for c in data.get("captures", []) if "name" in c}
                existing_checks = {(m["bounds"], m["expect"]): m for m in data.get("checks", []) if "bounds" in m and "expect" in m}
            except (json.JSONDecodeError, OSError):
                pass
        for c in self.captures:
            existing_captures[c["name"]] = c
        for m in self.metrics:
            existing_checks[(m["bounds"], m["expect"])] = m
        captures_out = [existing_captures[k] for k in sorted(existing_captures)]
        checks_out = [existing_checks[k] for k in sorted(existing_checks)]
        scenario_out: dict = {}
        scenario_path = RAW / "scenario_manifest.json"
        if scenario_path.is_file():
            try:
                scenario_out = json.loads(scenario_path.read_text(encoding="utf-8"))
            except (json.JSONDecodeError, OSError):
                scenario_out = {}
        for key, value in self.scenario.items():
            if isinstance(value, dict) and isinstance(scenario_out.get(key), dict):
                merged = dict(scenario_out[key])
                merged.update(value)
                scenario_out[key] = merged
            else:
                scenario_out[key] = value
        scenario_path.write_text(json.dumps(scenario_out, ensure_ascii=False, indent=2), encoding="utf-8")
        metrics_path.write_text(
            json.dumps({"checks": checks_out, "captures": captures_out}, ensure_ascii=False, indent=2), encoding="utf-8")
        (RAW / "captures_manifest.json").write_text(
            json.dumps(captures_out, ensure_ascii=False, indent=2), encoding="utf-8")


def run_metric(ctx: CaptureContext, expect: str, bounds_path: pathlib.Path, density_dpi: int) -> dict:
    cmd = [
        sys.executable, str(ROOT / "scripts/audit_metrics.py"),
        "--require-measurement", "--bounds", str(bounds_path),
        "--density-dpi", str(density_dpi), "--expect", expect,
    ]
    proc = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")
    tail = [line for line in (proc.stdout or "").splitlines() if line.startswith("[") or line.startswith("总计")]
    entry = {
        "expect": expect,
        "bounds": rel(bounds_path),
        "density_dpi": density_dpi,
        "returncode": proc.returncode,
        "pass": proc.returncode == 0,
        "output": tail,
    }
    ctx.metrics.append(entry)
    if proc.returncode != 0:
        ctx.failures.append(f"metrics FAIL: {expect} on {rel(bounds_path)}")
    return entry


def capture(dev: Device, ctx: CaptureContext, name: str, expected_texts=(), expected_tags=(),
            forbidden_tags=(), timeout: float = 20.0, settle: float = 0.7, subdir: str = "",
            metrics: tuple[str, ...] = ("text-overlap",), quick: bool = False) -> dict | None:
    expected_texts = tuple(expected_texts)
    expected_tags = tuple(expected_tags)
    forbidden_tags = tuple(forbidden_tags)

    def pred(xml, nodes):
        for exp in expected_texts:
            if find_node(nodes, text=exp, contains=True) is None and find_node(nodes, desc=exp, contains=True) is None:
                return False
        for tag in expected_tags:
            if find_node(nodes, tag=tag) is None:
                return False
        for tag in forbidden_tags:
            if find_node(nodes, tag=tag) is not None:
                return False
        return True

    xml, nodes = wait_for(dev, pred, timeout=timeout)
    if xml is None:
        missing = []
        for exp in expected_texts:
            if find_node(nodes, text=exp, contains=True) is None and find_node(nodes, desc=exp, contains=True) is None:
                missing.append(f"text:{exp}")
        for tag in expected_tags:
            if find_node(nodes, tag=tag) is None:
                missing.append(f"tag:{tag}")
        for tag in forbidden_tags:
            if find_node(nodes, tag=tag) is not None:
                missing.append(f"forbidden-present:{tag}")
        ctx.failures.append(f"capture {name} 期望未满足: {missing}")
        print(f"[capture] FAIL {name} 期望未满足: {missing}", flush=True)
        return None
    if quick:
        time.sleep(0.12)
        xml1 = dev.dump_ui()
        xml2 = xml1
    else:
        time.sleep(settle)
        # 两次 dump 一致才认为动画/加载稳定
        xml1 = dev.dump_ui()
        time.sleep(0.35)
        xml2 = dev.dump_ui()
        if xml1 and xml2 and xml1 != xml2:
            time.sleep(0.5)
            xml2 = dev.dump_ui()
    nodes2 = parse_nodes(xml2 or xml1)
    if not quick:
        for exp in expected_texts:
            if find_node(nodes2, text=exp, contains=True) is None and find_node(nodes2, desc=exp, contains=True) is None:
                ctx.failures.append(f"capture {name} 稳定后缺少文本 {exp}")
    png = dev.screencap()
    expect_size = dev.wm_size()
    info = validate_png(png, expect_size)
    out_dir = RAW / subdir if subdir else RAW
    out_dir.mkdir(parents=True, exist_ok=True)
    png_path = out_dir / f"{name}.png"
    png_path.write_bytes(png)
    bounds_path = BOUNDS_DIR / f"{name}.xml"
    BOUNDS_DIR.mkdir(parents=True, exist_ok=True)
    bounds_path.write_text(xml2 or xml1, encoding="utf-8")
    entry = {
        "name": name,
        "png": rel(png_path),
        "bounds": rel(bounds_path),
        "size": [info["width"], info["height"]],
        "size_ok": info["size_ok"],
        "sampled_colors": info["sampled_colors"],
        "luma_std": info["luma_std"],
        "non_blank": info["non_blank"],
        "density_dpi": dev.density_dpi(),
        "wm_size": f"{info['width']}x{info['height']}",
        "font_scale": dev.shell("settings get system font_scale").strip(),
        "expected_texts": list(expected_texts),
        "expected_tags": list(expected_tags),
        "forbidden_tags": list(forbidden_tags),
    }
    ctx.captures.append(entry)
    ok = info["size_ok"] and info["non_blank"]
    if not ok:
        ctx.failures.append(f"capture {name} 图像校验失败: {info}")
    print(
        f"[capture] {'OK ' if ok else 'FAIL'} {name} {info['width']}x{info['height']} colors={info['sampled_colors']} std={info['luma_std']}",
        flush=True,
    )
    for expect in metrics:
        run_metric(ctx, expect, bounds_path, dev.density_dpi())
    return entry


# ---------------- search input via test IME ----------------

def enable_test_ime(dev: Device) -> None:
    dev.shell(f"ime enable {TEST_IME}")
    dev.shell(f"ime set {TEST_IME}")


def ime_type(dev: Device, text: str) -> None:
    dev.adb("shell", "am", "broadcast", "-n", TEST_IME_RECEIVER, "-a", "com.xinghou.weather.test.IME_SET_TEXT", "--es", "text", text)
    time.sleep(0.5)
    dev.key("KEYCODE_BACK")
    time.sleep(0.6)


def search_on_add_page(dev: Device, ctx: CaptureContext, name: str, query: str, expected_texts, extra_asserts=None) -> None:
    # 确保搜索框为空且可见
    nodes = parse_nodes(dev.dump_ui())
    if find_node(nodes, desc="清除搜索") is not None:
        dev.tap(*node_center(find_node(nodes, desc="清除搜索")))
        time.sleep(0.5)
        nodes = parse_nodes(dev.dump_ui())
    field = find_node(nodes, text="搜索目的地")
    if field is None:
        ctx.failures.append(f"{name}: 未找到搜索框")
        return
    dev.tap(*node_center(field))
    time.sleep(0.7)
    ime_type(dev, query)
    # 等待实时搜索结果稳定（去抖 500ms 内）
    xml, nodes = wait_for(dev, lambda x, n: find_node(n, text=query, contains=True) is not None and find_node(n, text="搜索结果", contains=True) is not None, timeout=8)
    if xml is None:
        ctx.failures.append(f"{name}: 搜索 {query} 结果未出现")
    capture(dev, ctx, name, expected_texts=expected_texts, settle=0.5)
    if extra_asserts:
        nodes = parse_nodes(dev.dump_ui())
        for fn in extra_asserts:
            ok, msg = fn(nodes)
            if not ok:
                ctx.failures.append(f"{name}: {msg}")
    ctx.scenario.setdefault("search_results", {})[query] = [
        {"text": n["text"], "desc": n["desc"]}
        for n in parse_nodes(dev.dump_ui())
        if n["text"] and (n["clickable"] or n["class"].endswith("TextView"))
    ][:20]


# ---------------- Stage: default 393dp ----------------

def stage_default(dev: Device, ctx: CaptureContext) -> None:
    print("=== stage default (393dp) ===", flush=True)
    dev.reset_display()
    dev.set_time(epoch_ms(FIXED_TIME))
    dev.pm_clear()
    enable_test_ime(dev)
    dev.launch()
    xml, nodes = wait_home(dev)
    if xml is None:
        ctx.failures.append("default: 首页未加载")
        return
    time.sleep(1.0)

    # 1) 首页火星
    capture(dev, ctx, "01_home_mars_top", expected_texts=["火星 耶泽罗撞击坑", "预报", "15 日预报", "逐时"])
    scroll_down(dev, 0.42)
    time.sleep(0.6)
    capture(dev, ctx, "02_home_mars_mid", expected_texts=["逐时", "观测"], settle=0.6)

    # 环境折算入口（在观测下方）
    env_node = scroll_until_text(dev, "环境折算", max_swipes=6)
    if env_node is None:
        ctx.failures.append("default: 未找到环境折算入口")
    else:
        capture(dev, ctx, "18_environment_entry", expected_texts=["环境折算", "观测"], settle=0.5)

    # 滚到底部：生活建议 + 底部间距测量
    nodes = scroll_to_bottom(dev)
    time.sleep(0.6)
    if find_node(nodes, tag="footer_data_note") is None:
        ctx.failures.append("default: 未滚动到 Footer")
    capture(
        dev, ctx, "03_home_mars_bottom",
        expected_texts=["数据说明", "生活建议"],
        expected_tags=["footer_data_note", "dock_bounds_anchor", "advice_tile_0"],
        metrics=("bottom-gap", "text-overlap"),
    )
    capture(dev, ctx, "16_life_advice_home", expected_texts=["生活建议"], expected_tags=["advice_tile_0"], settle=0.5)

    # 生活建议 Sheet
    nodes = parse_nodes(dev.dump_ui())
    tile = find_node(nodes, tag="advice_tile_0")
    if tile is None:
        ctx.failures.append("default: 未找到 advice_tile_0")
    else:
        dev.tap(*node_center(tile))
        xml, nodes = wait_desc(dev, "关闭生活建议")
        if xml is None:
            ctx.failures.append("default: 生活建议 Sheet 未打开")
        else:
            capture(dev, ctx, "17_life_advice_sheet", expected_texts=["生活建议", "关闭"], expected_tags=["life_day_col_0", "life_day_col_1", "life_day_col_2"], settle=0.8)
            nodes = parse_nodes(dev.dump_ui())
            labels = [n["text"] for n in find_all(nodes, tag_prefix="life_day_advice_") if n["text"]]
            ctx.scenario.setdefault("life_advice_sheet", {})["mars_day_labels"] = labels
            if len(labels) < 3:
                ctx.failures.append(f"default: 生活建议三日列缺失: {labels}")
            dev.tap(*node_center(find_node(nodes, desc="关闭生活建议")))
            wait_gone(dev, "关闭生活建议")
            time.sleep(0.6)

    # 15 日预报
    scroll_to_top(dev)
    nodes = parse_nodes(dev.dump_ui())
    action = find_node(nodes, text="15 日预报")
    if action is None:
        ctx.failures.append("default: 未找到 15 日预报入口")
    else:
        dev.tap(*node_center(action))
        xml, nodes = wait_desc(dev, "关闭 15 日预报")
        xml2, nodes2 = wait_tag(dev, "today_fifteen_capsule")
        if xml is None or xml2 is None:
            ctx.failures.append("default: 15 日 Sheet 未打开或缺少今日胶囊")
        else:
            time.sleep(0.8)
            capture(
                dev, ctx, "04_15day_open",
                expected_texts=["15 日预报"],
                expected_tags=["today_fifteen_capsule", "today_fifteen_content"],
                metrics=("fifteen-today-padding", "text-overlap"),
                settle=0.7,
            )
            # 横滑到后部日期（列已无选中详情区，仅核对列存在与图例/详情已移除）
            nodes = parse_nodes(dev.dump_ui())
            strip_y = None
            for n in nodes:
                if n["tag"].startswith("fifteen_day_col_") and n["bounds"]:
                    strip_y = (n["bounds"][1] + n["bounds"][3]) // 2
                    break
            if strip_y is None:
                cap = find_node(nodes, tag="today_fifteen_capsule")
                strip_y = (cap["bounds"][1] + cap["bounds"][3]) // 2 if cap and cap["bounds"] else 1300
            w, _ = screen_wh(dev)
            for _ in range(2):
                dev.swipe(int(w * 0.88), strip_y, int(w * 0.18), strip_y, 500)
                time.sleep(0.8)
            nodes = parse_nodes(dev.dump_ui())
            cols = [n for n in find_all(nodes, tag_prefix="fifteen_day_col_") if n["bounds"]]
            capture(dev, ctx, "05_15day_scrolled_selected", expected_texts=["15 日预报"], expected_tags=[], settle=0.7)
            ctx.scenario.setdefault("fifteen_day", {})["columns_visible_after_scroll"] = len(cols)
            ctx.scenario["fifteen_day"]["detail_removed"] = find_node(nodes, tag="fifteen_day_detail") is None
            ctx.scenario["fifteen_day"]["legend_removed"] = all("最高温实线" not in n["text"] for n in nodes)
            mars_capsule = find_node(nodes, tag="today_fifteen_content")
            ctx.scenario["fifteen_day"]["mars_today_text"] = mars_capsule["text"] if mars_capsule else ""
            ctx.scenario["fifteen_day"]["mars_sheet_texts"] = sorted({n["text"] for n in nodes if n["text"]})
            # 关闭
            nodes = parse_nodes(dev.dump_ui())
            close = find_node(nodes, desc="关闭 15 日预报")
            if close is not None:
                dev.tap(*node_center(close))
            wait_gone(dev, "关闭 15 日预报")
            time.sleep(0.6)

    # 分页到第 2 页：地球 珠穆朗玛峰（真实多预警）
    w, h = screen_wh(dev)
    time.sleep(0.8)
    xml = None
    for _ in range(3):
        dev.swipe(int(w * 0.86), int(h * 0.38), int(w * 0.14), int(h * 0.38), 350)
        xml, nodes = wait_text(dev, "地球 珠穆朗玛峰", timeout=8)
        if xml is not None:
            break
        time.sleep(1.0)
    if xml is None:
        ctx.failures.append("default: 未切换到地球 珠穆朗玛峰")
    else:
        # H1：翻页刚停稳立刻打开 15 日预报，核对日期/今日内容与当前页一致而不是滞后选中项。
        immediate_action = find_node(nodes, text="15 日预报")
        if immediate_action is not None:
            dev.tap(*node_center(immediate_action))
            xml15, _ = wait_desc(dev, "关闭 15 日预报")
            xml15cap, nodes15 = wait_tag(dev, "today_fifteen_capsule")
            if xml15 is None or xml15cap is None:
                ctx.failures.append("default: 翻页停稳后立即打开 15 日 Sheet 失败")
            else:
                time.sleep(0.6)
                capture(
                    dev, ctx, "07b_everest_15day_immediate",
                    expected_texts=["15 日预报"],
                    expected_tags=["today_fifteen_capsule", "today_fifteen_content"],
                    settle=0.5,
                )
                everest_sheet_texts = sorted({n["text"] for n in nodes15 if n["text"]})
                mars_sheet_texts = ctx.scenario.get("fifteen_day", {}).get("mars_sheet_texts", [])
                ctx.scenario.setdefault("fifteen_day", {})["everest_sheet_texts"] = everest_sheet_texts
                if not everest_sheet_texts or (mars_sheet_texts and everest_sheet_texts == mars_sheet_texts):
                    ctx.failures.append(
                        f"default: 翻页立即打开 15 日内容未体现当前页: {everest_sheet_texts[:6]!r}"
                    )
                close15 = find_node(nodes15, desc="关闭 15 日预报")
                if close15 is not None:
                    dev.tap(*node_center(close15))
                wait_gone(dev, "关闭 15 日预报")
                time.sleep(0.6)
        wait_title_centered(dev, "地球 珠穆朗玛峰", timeout=6)
        time.sleep(1.2)
        cap = capture(
            dev, ctx, "07_home_everest_multi_alert",
            expected_texts=["地球 珠穆朗玛峰", "预警提示", "强紫外线风险"],
            expected_tags=["alert_carousel"],
            settle=0.8,
        )
        nodes = parse_nodes(dev.dump_ui())
        titles = [n["text"] for n in nodes if n["text"] in ("强紫外线风险", "严寒风险", "高海拔环境提示")]
        ctx.scenario.setdefault("scenarios", {})["multi_alert"] = {
            "bodyId": "earth_everest",
            "displayTitle": "地球 珠穆朗玛峰",
            "system_time": "2026-12-26T12:00:00+08:00",
            "timezone": "Asia/Shanghai",
            "active_alert_titles_observed": [t for t in titles if t != "高海拔环境提示"],
            "persistent_alert_titles_observed": [t for t in titles if t == "高海拔环境提示"],
            "evidence": "uiautomator 节点文本 + alert_carousel 标签",
        }
        # 轮播横滑到第二张
        carousel = find_node(nodes, tag="alert_carousel")
        if carousel is not None:
            cx, cy = node_center(carousel)
            dev.swipe(int(w * 0.80), cy, int(w * 0.22), cy, 450)
            time.sleep(0.9)
            capture(dev, ctx, "08_home_everest_alert_second_card", expected_texts=["严寒风险"], settle=0.7)
        # 点击第二张打开详情
        nodes = parse_nodes(dev.dump_ui())
        card = find_node(nodes, text="严寒风险")
        if card is None:
            ctx.failures.append("default: 未找到第二张预警卡 严寒风险")
        else:
            dev.tap(*node_center(card))
            xml, nodes = wait_desc(dev, "关闭预警提示")
            if xml is None:
                ctx.failures.append("default: 预警详情 Sheet 未打开")
            else:
                time.sleep(0.9)
                capture(
                    dev, ctx, "09_alert_detail_multi",
                    expected_texts=["预警提示", "预警与风险", "环境提示", "强紫外线风险", "严寒风险", "高海拔环境提示"],
                    expected_tags=["alert_detail_highlighted"],
                    settle=0.8,
                )
                nodes = parse_nodes(dev.dump_ui())
                close = find_node(nodes, desc="关闭预警提示")
                if close is not None:
                    dev.tap(*node_center(close))
                wait_gone(dev, "关闭预警提示")
                time.sleep(0.7)

        # 珠峰多日天气有差异：验证生活建议 Sheet 三日正文各不相同
        tile = scroll_until_tag(dev, "advice_tile_0")
        if tile is not None:
            dev.tap(*node_center(tile))
            xml, _ = wait_desc(dev, "关闭生活建议", timeout=10)
            if xml is not None:
                time.sleep(0.9)
                capture(dev, ctx, "17b_life_advice_sheet_everest", expected_texts=["生活建议"],
                        expected_tags=["life_day_col_0", "life_day_col_1", "life_day_col_2"], settle=0.8)
                nodes = parse_nodes(dev.dump_ui())
                labels = [n["text"] for n in find_all(nodes, tag_prefix="life_day_advice_") if n["text"]]
                ctx.scenario.setdefault("life_advice_sheet", {})["everest_day_labels"] = labels
                if len(labels) < 3:
                    ctx.failures.append(f"default: 珠峰生活建议三日标签缺失: {labels}")
                close = find_node(nodes, desc="关闭生活建议")
                if close is not None:
                    dev.tap(*node_center(close))
                wait_gone(dev, "关闭生活建议")
                time.sleep(0.6)
        scroll_to_top(dev)
        time.sleep(0.5)

    # 分页到第 3 页：月球 第谷撞击坑（仅 persistent）
    time.sleep(1.2)

    def goto_next_page(title: str, max_tries: int = 4) -> bool:
        for _ in range(max_tries):
            nodes_ = parse_nodes(dev.dump_ui())
            if find_node(nodes_, text=title, contains=True) is not None:
                wait_title_centered(dev, title, timeout=5)
                return True
            dev.swipe(int(w * 0.86), int(h * 0.36), int(w * 0.14), int(h * 0.36), 350)
            xml_, _ = wait_text(dev, title, timeout=6)
            if xml_ is not None:
                wait_title_centered(dev, title, timeout=5)
                return True
            time.sleep(0.9)
        return False

    if not goto_next_page("月球 第谷撞击坑"):
        ctx.failures.append("default: 未切换到月球 第谷撞击坑")
    else:
        time.sleep(1.6)
        capture(
            dev, ctx, "10_home_moon_persistent_only",
            expected_texts=["月球 第谷撞击坑", "预警提示", "强辐射风险"],
            forbidden_tags=["alert_carousel"],
            settle=0.8,
        )
        nodes = parse_nodes(dev.dump_ui())
        card = find_node(nodes, text="强辐射风险")
        ctx.scenario.setdefault("scenarios", {})["persistent_only"] = {
            "bodyId": "moon_017",
            "displayTitle": "月球 第谷撞击坑",
            "system_time": "2026-12-26T12:00:00+08:00",
            "timezone": "Asia/Shanghai",
            "active_alert_titles_observed": [],
            "persistent_alert_titles_observed": [n["text"] for n in nodes if n["text"] in ("强辐射风险", "无大气环境提示")],
            "evidence": "uiautomator 节点文本 + 无 alert_carousel 标签；首页仅展示首个常驻提示，详情 Sheet 展示全部常驻项",
        }
        if card is not None:
            dev.tap(*node_center(card))
            xml, nodes = wait_desc(dev, "关闭预警提示")
            if xml is None:
                ctx.failures.append("default: 纯常驻预警详情未打开")
            else:
                time.sleep(0.8)
                capture(
                    dev, ctx, "11_alert_detail_persistent",
                    expected_texts=["预警提示", "环境提示", "强辐射风险", "无大气环境提示"],
                    settle=0.8,
                )
                nodes = parse_nodes(dev.dump_ui())
                if find_node(nodes, text="预警与风险") is not None:
                    ctx.failures.append("default: 纯常驻预警详情不应出现 预警与风险 分组")
                close = find_node(nodes, desc="关闭预警提示")
                if close is not None:
                    dev.tap(*node_center(close))
                wait_gone(dev, "关闭预警提示")
                time.sleep(0.7)

    # 分页到第 4 页：木星 赤道带
    time.sleep(1.0)
    if not goto_next_page("木星 赤道带"):
        ctx.failures.append("default: 未切换到木星 赤道带")
    else:
        time.sleep(1.5)
        capture(dev, ctx, "12_home_jupiter", expected_texts=["木星 赤道带", "预报"], settle=0.7)

    # 回到第 1 页火星
    for _ in range(4):
        nodes = parse_nodes(dev.dump_ui())
        if find_node(nodes, text="火星 耶泽罗撞击坑") is not None:
            break
        indicator = find_node(nodes, tag="dock_indicator")
        if indicator is None:
            break
        dev.tap(*node_center(indicator))
        time.sleep(1.2)
    time.sleep(0.8)

    # ---- 管理页 ----
    nodes = parse_nodes(dev.dump_ui())
    manage_btn = find_node(nodes, tag="dock_manage")
    if manage_btn is None:
        ctx.failures.append("default: 未找到 dock_manage")
    else:
        dev.tap(*node_center(manage_btn))
        xml, nodes = wait_text(dev, "目的地管理")
        if xml is None:
            ctx.failures.append("default: 管理页未打开")
        else:
            time.sleep(1.5)
            capture(dev, ctx, "20_manage_default", expected_texts=["目的地管理", "已添加 4 / 10", "恢复默认"], settle=0.8)
            # 左滑第一张卡片展开
            nodes = parse_nodes(dev.dump_ui())
            card = find_node(nodes, tag="manage_card_mars_029")
            if card is None:
                ctx.failures.append("default: 未找到 manage_card_mars_029")
            else:
                l, t, r, b = card["bounds"]
                cy = (t + b) // 2
                dev.swipe(r - 80, cy, r - 300, cy, 600)
                time.sleep(0.9)
                capture(dev, ctx, "21_manage_swipe_open", expected_texts=["删除"], settle=0.7)
                nodes = parse_nodes(dev.dump_ui())
                delete_btn = find_node(nodes, tag="manage_delete_mars_029")
                if delete_btn is None:
                    ctx.failures.append("default: 未找到 manage_delete_mars_029")
                else:
                    dev.tap(*node_center(delete_btn))
                    xml, nodes = wait_text(dev, "已移除 火星 耶泽罗撞击坑", timeout=8)
                    if xml is None:
                        ctx.failures.append("default: 删除后未出现撤销条")
                    else:
                        # 撤销条只保留 5 秒：立即抓帧并立刻点击撤销，避免额外 dump 超时
                        png = dev.screencap()
                        info = validate_png(png, dev.wm_size())
                        png_path = RAW / "22_manage_delete_undo.png"
                        png_path.write_bytes(png)
                        bounds_path = BOUNDS_DIR / "22_manage_delete_undo.xml"
                        bounds_path.write_text(xml, encoding="utf-8")
                        ctx.captures.append({
                            "name": "22_manage_delete_undo",
                            "png": rel(png_path),
                            "bounds": rel(bounds_path),
                            "size": [info["width"], info["height"]],
                            "size_ok": info["size_ok"],
                            "sampled_colors": info["sampled_colors"],
                            "luma_std": info["luma_std"],
                            "non_blank": info["non_blank"],
                            "density_dpi": dev.density_dpi(),
                            "expected_texts": ["已移除 火星 耶泽罗撞击坑", "撤销"],
                            "expected_tags": [],
                            "forbidden_tags": [],
                        })
                        print(f"[capture] {'OK ' if info['non_blank'] else 'FAIL'} 22_manage_delete_undo {info['width']}x{info['height']} colors={info['sampled_colors']} std={info['luma_std']}", flush=True)
                        if not info["non_blank"]:
                            ctx.failures.append(f"capture 22_manage_delete_undo 图像校验失败: {info}")
                        undo = find_node(nodes, desc="撤销移除")
                        if undo is None:
                            ctx.failures.append("default: 未找到撤销按钮")
                        else:
                            dev.tap(*node_center(undo))
                            xml2, _ = wait_text(dev, "已添加 4 / 10", timeout=8)
                            if xml2 is None:
                                ctx.failures.append("default: 撤销未恢复 4 个目的地")
                            else:
                                time.sleep(0.9)
                                capture(dev, ctx, "23_manage_undo_restored", expected_texts=["已添加 4 / 10"], settle=0.7)

            # 依次删除到只剩 1 个（保留火星，删除其余 3 个），每次等待计数变化后再继续
            for expected_count, body_id in ((3, "earth_everest"), (2, "moon_017"), (1, "jupiter_044")):
                deleted = False
                for attempt in range(3):
                    nodes = parse_nodes(dev.dump_ui())
                    card = find_node(nodes, tag=f"manage_card_{body_id}")
                    if card is None or not card["bounds"]:
                        time.sleep(0.6)
                        continue
                    l, t, r, b = card["bounds"]
                    cy = (t + b) // 2
                    dev.swipe(r - 80, cy, r - 300, cy, 600)
                    time.sleep(1.0)
                    nodes = parse_nodes(dev.dump_ui())
                    delete_btn = find_node(nodes, tag=f"manage_delete_{body_id}")
                    if delete_btn is None or not delete_btn["bounds"]:
                        time.sleep(0.5)
                        continue
                    dev.tap(*node_center(delete_btn))
                    xml, _ = wait_text(dev, f"已添加 {expected_count} / 10", timeout=8)
                    if xml is not None:
                        deleted = True
                        break
                if not deleted:
                    ctx.failures.append(f"default: 删除 {body_id} 未成功到 {expected_count} 个")
                time.sleep(0.8)
            nodes = parse_nodes(dev.dump_ui())
            if find_node(nodes, text="已添加 1 / 10") is None:
                ctx.failures.append(f"default: 删除到只剩 1 个失败: {[n['text'] for n in nodes if '已添加' in n['text']]}")
            else:
                # 对最后一张左滑，触发保底提示
                nodes = parse_nodes(dev.dump_ui())
                card = find_node(nodes, tag="manage_card_mars_029")
                if card is not None:
                    l, t, r, b = card["bounds"]
                    cy = (t + b) // 2
                    dev.swipe(r - 80, cy, r - 340, cy, 700)
                    xml, nodes = wait_text(dev, "至少保留 1 个目的地", timeout=6)
                    time.sleep(0.6)
                    capture(dev, ctx, "24_manage_keep_one_blocked", expected_texts=["至少保留 1 个目的地", "已添加 1 / 10"], settle=0.6)

            # 恢复默认确认面板
            nodes = parse_nodes(dev.dump_ui())
            reset_btn = find_node(nodes, desc="恢复默认列表")
            if reset_btn is None:
                ctx.failures.append("default: 未找到 恢复默认列表 入口")
            else:
                dev.tap(*node_center(reset_btn))
                xml, nodes = wait_text(dev, "恢复默认列表", timeout=8)
                if xml is None:
                    ctx.failures.append("default: 恢复默认确认面板未打开")
                else:
                    time.sleep(0.8)
                    capture(dev, ctx, "25_manage_reset_confirm", expected_texts=["恢复默认列表", "取消", "将清空当前"], settle=0.7)
                    nodes = parse_nodes(dev.dump_ui())
                    cancel = find_node(nodes, desc="取消恢复默认")
                    if cancel is not None:
                        dev.tap(*node_center(cancel))
                    wait_gone(dev, "关闭恢复默认确认")
                    time.sleep(0.7)
                    nodes = parse_nodes(dev.dump_ui())
                    if find_node(nodes, text="已添加 1 / 10") is None:
                        ctx.failures.append("default: 取消恢复默认后列表发生变化")
                    capture(dev, ctx, "26_manage_reset_cancel", expected_texts=["已添加 1 / 10"], settle=0.5)
                    # 重新打开并确认恢复
                    nodes = parse_nodes(dev.dump_ui())
                    reset_btn = find_node(nodes, desc="恢复默认列表")
                    if reset_btn is not None:
                        dev.tap(*node_center(reset_btn))
                        wait_desc(dev, "确认恢复默认", timeout=8)
                        time.sleep(0.6)
                        nodes = parse_nodes(dev.dump_ui())
                        confirm = find_node(nodes, desc="确认恢复默认")
                        if confirm is not None:
                            dev.tap(*node_center(confirm))
                        wait_text(dev, "已添加 4 / 10", timeout=8)
                        time.sleep(1.2)
                        capture(dev, ctx, "27_manage_reset_done", expected_texts=["已添加 4 / 10"], settle=0.7)

            # 返回首页
            nodes = parse_nodes(dev.dump_ui())
            back = find_node(nodes, desc="返回")
            if back is not None:
                dev.tap(*node_center(back))
            wait_home(dev)
            time.sleep(0.8)

    # ---- 添加页 ----
    nodes = parse_nodes(dev.dump_ui())
    add_btn = find_node(nodes, tag="dock_add")
    if add_btn is None:
        ctx.failures.append("default: 未找到 dock_add")
    else:
        dev.tap(*node_center(add_btn))
        xml, nodes = wait_text(dev, "推荐目的地", timeout=10)
        if xml is None:
            ctx.failures.append("default: 添加页未打开")
        else:
            time.sleep(1.0)
            capture(dev, ctx, "30_add_default", expected_texts=["添加目的地", "推荐目的地", "已添加 4 / 10"], settle=0.7)

            def no_dup_prefix(nodes_):
                bad = [n["text"] for n in nodes_ if "火星 耶泽罗" in n["text"] or "太阳 黑子" in n["text"]]
                return (not bad, f"添加页存在重复父前缀: {bad}")

            search_on_add_page(dev, ctx, "31_add_search_mars", "火星", ["火星", "搜索结果", "耶泽罗撞击坑"], [no_dup_prefix])
            search_on_add_page(dev, ctx, "32_add_search_sun", "太阳", ["太阳", "搜索结果", "太阳核心"])
            search_on_add_page(dev, ctx, "33_add_search_core", "核心", ["太阳核心", "太阳"], [
                lambda ns: (
                    find_node(ns, text="太阳核心") is not None and find_node(ns, desc="添加 太阳核心") is not None,
                    "搜索 核心 未命中 太阳核心 / 太阳",
                )
            ])
            search_on_add_page(dev, ctx, "34_add_search_x1", "X-1", ["X-1", "天鹅座"])
            search_on_add_page(dev, ctx, "35_add_search_coronae", "北冕", ["T CrB", "北冕座"])
            # 清除搜索后在搜索结果中点击一个未添加胶囊：结果列表保留该项并变为已添加高亮
            nodes = parse_nodes(dev.dump_ui())
            clear = find_node(nodes, desc="清除搜索")
            if clear is not None:
                dev.tap(*node_center(clear))
                wait_text(dev, "推荐目的地", timeout=8)
                time.sleep(0.6)
            nodes = parse_nodes(dev.dump_ui())
            field = find_node(nodes, text="搜索目的地")
            if field is None:
                ctx.failures.append("default: 添加页清空后未找到搜索框")
            else:
                dev.tap(*node_center(field))
                time.sleep(0.7)
                ime_type(dev, "火星")
                wait_for(dev, lambda x, n: find_node(n, text="搜索结果", contains=True) is not None, timeout=8)
                time.sleep(0.4)
                nodes = parse_nodes(dev.dump_ui())
                addable = [n for n in nodes if n["desc"].startswith("添加 ")]
                if not addable:
                    ctx.failures.append("default: 火星搜索结果中无未添加胶囊")
                else:
                    target = addable[0]
                    title = target["desc"][len("添加 "):]
                    dev.tap(*node_center(target))
                    # E1：搜索添加后写入选中并直接落到首页（路由去重清栈）
                    xml, nodes = wait_home(dev, timeout=10)
                    time.sleep(1.0)
                    nodes = parse_nodes(dev.dump_ui())
                    on_home = find_node(nodes, tag="home_list") is not None
                    ctx.scenario.setdefault("add_flow", {})["added_title"] = title
                    ctx.scenario["add_flow"]["direct_home_after_add"] = on_home
                    if not on_home:
                        ctx.failures.append("default: 搜索添加后未直达首页")
                    else:
                        capture(dev, ctx, "36_add_after_add_home", expected_texts=["预报"], settle=0.7)
            # 返回首页（E1 后添加已直达首页；若仍在添加页则点返回）
            nodes = parse_nodes(dev.dump_ui())
            if find_node(nodes, tag="home_list") is None:
                back = find_node(nodes, desc="返回")
                if back is not None:
                    dev.tap(*node_center(back))
                wait_home(dev)
                time.sleep(0.8)

    # ---- 设置与许可 ----
    scroll_to_bottom(dev)
    time.sleep(0.6)
    nodes = parse_nodes(dev.dump_ui())
    footer = find_node(nodes, tag="footer_data_note")
    if footer is None:
        ctx.failures.append("default: 未找到 Footer 数据说明")
    else:
        dev.tap(*node_center(footer))
        xml, nodes = wait_text(dev, "单位与偏好", timeout=10)
        if xml is None:
            ctx.failures.append("default: 设置页未打开")
        else:
            time.sleep(0.8)
            capture(dev, ctx, "40_settings", expected_texts=["数据说明", "单位与偏好", "数据来源", "素材与许可", "跟随设备设置"], settle=0.7)
            nodes = parse_nodes(dev.dump_ui())
            credits_row = find_node(nodes, desc="查看素材与许可")
            if credits_row is None:
                ctx.failures.append("default: 未找到素材与许可行")
            else:
                dev.tap(*node_center(credits_row))
                xml, nodes = wait_desc(dev, "关闭素材与许可", timeout=10)
                if xml is None:
                    ctx.failures.append("default: 许可 Sheet 未打开")
                else:
                    time.sleep(1.0)
                    capture(dev, ctx, "41_credits_required", expected_texts=["素材与许可", "素材与字体署名"], settle=0.8)
                    # 必署条目在折叠区上方，向下滚动 Sheet 找到「展开完整素材署名」行
                    w, h = screen_wh(dev)
                    expand = None
                    for _ in range(6):
                        nodes = parse_nodes(dev.dump_ui())
                        expand = find_node(nodes, desc="展开完整素材署名")
                        if expand is not None and expand["bounds"]:
                            break
                        dev.swipe(w // 2, int(h * 0.78), w // 2, int(h * 0.36), 400)
                        time.sleep(0.6)
                    if expand is None:
                        # D2 起许可页只保留字体与数据来源，公有领域折叠区（publicItems）为空时该行按设计不渲染
                        nodes = parse_nodes(dev.dump_ui())
                        has_required = find_node(nodes, text="素材与字体署名") is not None
                        ctx.scenario.setdefault("credits", {})["public_fold_removed"] = True
                        if not has_required:
                            ctx.failures.append("default: 许可 Sheet 缺少素材与字体署名")
                    else:
                        capture(dev, ctx, "41b_credits_public_collapsed", expected_texts=["展开完整素材署名"], settle=0.6)
                        nodes = parse_nodes(dev.dump_ui())
                        expand = find_node(nodes, desc="展开完整素材署名")
                        if expand is not None:
                            dev.tap(*node_center(expand))
                            wait_desc(dev, "收起完整素材署名", timeout=8)
                            time.sleep(0.9)
                            capture(dev, ctx, "42_credits_expanded", expected_texts=["收起完整素材署名"], settle=0.8)
                            for _ in range(2):
                                dev.swipe(w // 2, int(h * 0.75), w // 2, int(h * 0.32), 400)
                                time.sleep(0.6)
                            capture(dev, ctx, "43_credits_expanded_scrolled", expected_texts=["https://"], settle=0.8)
                    nodes = parse_nodes(dev.dump_ui())
                    close = find_node(nodes, desc="关闭素材与许可")
                    if close is not None:
                        dev.tap(*node_center(close))
                    wait_gone(dev, "关闭素材与许可")
                    time.sleep(0.8)
                    nodes = parse_nodes(dev.dump_ui())
                    if find_node(nodes, text="单位与偏好") is None:
                        ctx.failures.append("default: 关闭许可 Sheet 后未回到设置页")
                    capture(dev, ctx, "44_settings_after_credits_close", expected_texts=["单位与偏好"], settle=0.5)
            nodes = parse_nodes(dev.dump_ui())
            back = find_node(nodes, desc="返回")
            if back is not None:
                dev.tap(*node_center(back))
            wait_home(dev)
            time.sleep(0.8)

    # 恢复默认 4 个目的地并保持火星为当前页（添加步骤加了第 5 个）
    dev.pm_clear()
    dev.launch()
    wait_home(dev)
    time.sleep(1.2)


# ---------------- Stage: multi-form matrix ----------------

FORMS = [
    {"key": "320", "size": None, "density": 540, "font": 1.0,
     "pages": ["home", "15day", "life", "manage", "add", "settings"]},
    {"key": "320_200", "size": None, "density": 540, "font": 2.0,
     "pages": ["home", "15day", "life", "manage", "add", "settings"]},
    {"key": "393_200", "size": None, "density": 440, "font": 2.0,
     "pages": ["home", "15day", "life", "manage", "add", "credits"]},
    {"key": "360", "size": None, "density": 480, "font": 1.0, "pages": ["home", "15day"]},
    {"key": "393_150", "size": None, "density": 440, "font": 1.5, "pages": ["home", "15day", "life", "manage"]},
    {"key": "tablet", "size": "1680x2520", "density": 320, "font": 1.0,
     "pages": ["home", "home_bottom", "15day", "manage", "add"]},
    {"key": "tablet_200", "size": "1680x2520", "density": 320, "font": 2.0, "pages": ["home", "15day"]},
    {"key": "landscape", "size": "2340x1080", "density": 440, "font": 1.0, "pages": ["home", "15day", "manage"]},
]
PAGE_NAMES = {
    "home": "home", "home_bottom": "home_bottom", "15day": "15day", "life": "life_advice",
    "manage": "manage", "add": "add", "settings": "settings", "credits": "settings_credits",
}


def stage_forms(dev: Device, ctx: CaptureContext) -> None:
    print("=== stage forms ===", flush=True)
    dev.set_time(epoch_ms(FIXED_TIME))
    form_index: dict[str, int] = {}
    idx = 50
    for f in FORMS:
        form_index[f["key"]] = idx
        idx += len(f["pages"])
    selected_keys = getattr(ctx, "form_keys", None)
    page_override = getattr(ctx, "form_pages", None)
    for form in FORMS:
        if selected_keys and form["key"] not in selected_keys:
            continue
        print(f"--- form {form['key']} ---", flush=True)
        pages = [p for p in form["pages"] if (not page_override or p in page_override)]
        dev.apply_display(form["size"], form["density"], form["font"])
        expected_size = tuple(int(v) for v in form["size"].split("x")) if form["size"] else (1080, 2340)
        w, h = dev.wm_size()
        if (w, h) != expected_size:
            ctx.failures.append(f"form {form['key']}: 实际尺寸 {w}x{h} != {expected_size}")
        dev.pm_clear()
        dev.launch()
        xml, nodes = wait_home(dev)
        if xml is None:
            ctx.failures.append(f"form {form['key']}: 首页未加载")
            continue
        time.sleep(1.2)

        for page in pages:
            name = f"{form_index[form['key']] + form['pages'].index(page):02d}_{PAGE_NAMES[page]}_{form['key']}"
            if page == "home":
                capture(dev, ctx, name, expected_texts=["火星 耶泽罗撞击坑", "预报"], settle=0.8)
            elif page == "home_bottom":
                nodes = scroll_to_bottom(dev)
                time.sleep(0.7)
                if find_node(nodes, tag="footer_data_note") is None:
                    ctx.failures.append(f"form {form['key']}: 未滚动到 Footer")
                capture(dev, ctx, name, expected_texts=["数据说明"], expected_tags=["footer_data_note", "dock_bounds_anchor"],
                        metrics=("bottom-gap", "text-overlap"), settle=0.6)
                scroll_to_top(dev)
            elif page == "15day":
                scroll_to_top(dev)
                nodes = parse_nodes(dev.dump_ui())
                action = find_node(nodes, text="15 日预报")
                if action is None:
                    ctx.failures.append(f"form {form['key']}: 未找到 15 日预报入口")
                    continue
                dev.tap(*node_center(action))
                xml, _ = wait_desc(dev, "关闭 15 日预报", timeout=10)
                xml2, _ = wait_tag(dev, "today_fifteen_capsule", timeout=10)
                if xml is None or xml2 is None:
                    ctx.failures.append(f"form {form['key']}: 15 日 Sheet 未打开")
                    continue
                time.sleep(0.9)
                capture(dev, ctx, name, expected_texts=["15 日预报"], expected_tags=["today_fifteen_capsule", "today_fifteen_content"],
                        metrics=("fifteen-today-padding", "text-overlap"), settle=0.8)
                nodes = parse_nodes(dev.dump_ui())
                close = find_node(nodes, desc="关闭 15 日预报")
                if close is not None:
                    dev.tap(*node_center(close))
                wait_gone(dev, "关闭 15 日预报")
                time.sleep(0.7)
            elif page == "life":
                tile = scroll_until_tag(dev, "advice_tile_0")
                if tile is None:
                    ctx.failures.append(f"form {form['key']}: 未找到 advice_tile_0")
                    continue
                dev.tap(*node_center(tile))
                xml, _ = wait_desc(dev, "关闭生活建议", timeout=10)
                if xml is None:
                    ctx.failures.append(f"form {form['key']}: 生活建议 Sheet 未打开")
                    continue
                time.sleep(0.9)
                capture(dev, ctx, name, expected_texts=["生活建议"], expected_tags=["life_day_col_0"], settle=0.8)
                nodes = parse_nodes(dev.dump_ui())
                close = find_node(nodes, desc="关闭生活建议")
                if close is not None:
                    dev.tap(*node_center(close))
                wait_gone(dev, "关闭生活建议")
                time.sleep(0.7)
            elif page == "manage":
                nodes = parse_nodes(dev.dump_ui())
                manage_btn = find_node(nodes, tag="dock_manage")
                if manage_btn is None:
                    ctx.failures.append(f"form {form['key']}: 未找到 dock_manage")
                    continue
                dev.tap(*node_center(manage_btn))
                xml, _ = wait_text(dev, "目的地管理", timeout=10)
                if xml is None:
                    ctx.failures.append(f"form {form['key']}: 管理页未打开")
                    continue
                time.sleep(1.4)
                capture(dev, ctx, name, expected_texts=["目的地管理", "已添加 4 / 10"], settle=0.8)
                nodes = parse_nodes(dev.dump_ui())
                back = find_node(nodes, desc="返回")
                if back is not None:
                    dev.tap(*node_center(back))
                wait_home(dev)
                time.sleep(0.8)
            elif page == "add":
                nodes = parse_nodes(dev.dump_ui())
                add_btn = find_node(nodes, tag="dock_add")
                if add_btn is None:
                    ctx.failures.append(f"form {form['key']}: 未找到 dock_add")
                    continue
                dev.tap(*node_center(add_btn))
                xml, _ = wait_text(dev, "推荐目的地", timeout=10)
                if xml is None:
                    ctx.failures.append(f"form {form['key']}: 添加页未打开")
                    continue
                time.sleep(0.9)
                capture(dev, ctx, name, expected_texts=["添加目的地", "推荐目的地"], settle=0.8)
                nodes = parse_nodes(dev.dump_ui())
                back = find_node(nodes, desc="返回")
                if back is not None:
                    dev.tap(*node_center(back))
                wait_home(dev)
                time.sleep(0.8)
            elif page in ("settings", "credits"):
                nodes = scroll_to_bottom(dev)
                time.sleep(0.6)
                nodes = parse_nodes(dev.dump_ui())
                footer = find_node(nodes, tag="footer_data_note")
                if footer is None:
                    ctx.failures.append(f"form {form['key']}: 未找到 Footer")
                    continue
                dev.tap(*node_center(footer))
                xml, _ = wait_text(dev, "单位与偏好", timeout=10)
                if xml is None:
                    ctx.failures.append(f"form {form['key']}: 设置页未打开")
                    continue
                time.sleep(0.8)
                if page == "settings":
                    capture(dev, ctx, name, expected_texts=["数据说明", "单位与偏好", "素材与许可"], settle=0.8)
                else:
                    nodes = parse_nodes(dev.dump_ui())
                    row = find_node(nodes, desc="查看素材与许可")
                    if row is not None:
                        dev.tap(*node_center(row))
                        xml, _ = wait_desc(dev, "关闭素材与许可", timeout=10)
                        if xml is not None:
                            time.sleep(1.0)
                            capture(dev, ctx, name, expected_texts=["素材与许可", "素材与字体署名"], settle=0.9)
                            nodes = parse_nodes(dev.dump_ui())
                            close = find_node(nodes, desc="关闭素材与许可")
                            if close is not None:
                                dev.tap(*node_center(close))
                            wait_gone(dev, "关闭素材与许可")
                            time.sleep(0.7)
                nodes = parse_nodes(dev.dump_ui())
                back = find_node(nodes, desc="返回")
                if back is not None:
                    dev.tap(*node_center(back))
                wait_home(dev)
                time.sleep(0.8)
    dev.reset_display()


# ---------------- Stage: day/night ----------------

def stage_daynight(dev: Device, ctx: CaptureContext) -> None:
    print("=== stage daynight ===", flush=True)
    dev.reset_display()
    dev.pm_clear()
    dev.launch()
    wait_home(dev)
    time.sleep(1.0)
    w, h = screen_wh(dev)
    # 切到第 2 页：地球 珠穆朗玛峰
    nodes = parse_nodes(dev.dump_ui())
    indicator = find_node(nodes, tag="dock_indicator")
    if indicator is not None:
        dev.tap(*node_center(indicator))
    xml, nodes = wait_text(dev, "地球 珠穆朗玛峰", timeout=10)
    if xml is None:
        ctx.failures.append("daynight: 未切换到地球 珠穆朗玛峰")
        return
    states = [
        ("day", _dt.datetime(2026, 12, 26, 12, 0, 0, tzinfo=TZ)),
        ("dusk", _dt.datetime(2026, 12, 26, 19, 0, 0, tzinfo=TZ)),
        ("night", _dt.datetime(2026, 12, 26, 23, 0, 0, tzinfo=TZ)),
    ]
    records = {}
    for label, when in states:
        dev.force_stop()
        dev.set_time(epoch_ms(when))
        dev.launch()
        xml, nodes = wait_home(dev)
        if xml is None:
            ctx.failures.append(f"daynight: {label} 首页未加载")
            continue
        time.sleep(2.0)
        name = f"45_home_everest_{label}"
        capture(dev, ctx, name, expected_texts=["地球 珠穆朗玛峰"], settle=1.0, metrics=())
        nodes = parse_nodes(dev.dump_ui())
        status = next((n["text"] for n in nodes if "最高" in n["text"] and "最低" in n["text"]), "")
        temp = next((n["text"] for n in nodes if n["text"].endswith("°")), "")
        records[label] = {"device_time": when.isoformat(), "status_line": status, "temp_text": temp, "png": f"{name}.png"}
    if all(k in records for k in ("day", "dusk", "night")):
        imgs = {k: Image.open(RAW / records[k]["png"]).convert("RGB") for k in ("day", "dusk", "night")}
        diffs = {
            "day_vs_dusk": region_diff(imgs["day"], imgs["dusk"], 0.0, 0.72),
            "dusk_vs_night": region_diff(imgs["dusk"], imgs["night"], 0.0, 0.72),
            "day_vs_night": region_diff(imgs["day"], imgs["night"], 0.0, 0.72),
        }
        records["scene_region_differences"] = diffs
        if min(diffs.values()) < 1.5:
            ctx.failures.append(f"daynight: 三态场景区域差异过小 {diffs}")
    ctx.scenario["day_night"] = records
    dev.set_time(epoch_ms(FIXED_TIME))


# ---------------- Stage: continuous frames ----------------

def swipe_capture_frames(dev: Device, x1: int, y1: int, x2: int, y2: int, duration_ms: int,
                         targets_ms: list[int], save_prefix: str) -> list[dict]:
    proc = subprocess.Popen(
        [ADB, "shell", "input", "swipe", str(x1), str(y1), str(x2), str(y2), str(duration_ms)],
        stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
    )
    t0 = time.time()
    frames = []
    for target in targets_ms:
        wait = (t0 + target / 1000.0) - time.time()
        if wait > 0:
            time.sleep(wait)
        mid = (time.time() - t0) * 1000
        png = dev.screencap()
        end = (time.time() - t0) * 1000
        FRAMES_DIR.mkdir(parents=True, exist_ok=True)
        path = FRAMES_DIR / f"{save_prefix}_{int(round(mid))}ms.png"
        path.write_bytes(png)
        frames.append({"file": rel(path), "capture_start_ms": round(mid), "capture_end_ms": round(end),
                       "png": png, "target_ms": target})
    try:
        proc.wait(timeout=duration_ms / 1000.0 + 10)
    except subprocess.TimeoutExpired:
        proc.kill()
    return frames


def ensure_page_mars(dev: Device) -> None:
    w, h = screen_wh(dev)
    for _ in range(6):
        nodes = parse_nodes(dev.dump_ui())
        if find_node(nodes, text="火星 耶泽罗撞击坑") is not None:
            return
        dev.swipe(int(w * 0.14), int(h * 0.38), int(w * 0.86), int(h * 0.38), 300)
        time.sleep(1.0)


def stage_frames(dev: Device, ctx: CaptureContext) -> None:
    print("=== stage frames ===", flush=True)
    for stale in FRAMES_DIR.glob("*.png"):
        stale.unlink()
    dev.reset_display()
    dev.set_time(epoch_ms(FIXED_TIME))
    dev.pm_clear()
    dev.launch()
    wait_home(dev)
    time.sleep(1.2)
    w, h = screen_wh(dev)
    manifest: dict = {"pager_drag": {}, "manage_swipe": {}, "fifteen_day_drag": {}, "sheet_open": {}, "sheet_dismiss": {}, "reduced_motion": {}}

    # 1) 首页 pager 拖动 25/50/75：从屏内 0.90w 拖到 0.10w（避开系统边缘返回手势区），
    # 位移 0.80w，按时间线性近似进度；多次独立 swipe 各抓一帧，选最接近目标进度的真实帧
    targets = {"25": 812, "50": 1625, "75": 2437}
    drag_duration = 2600
    drag_x1, drag_x2 = int(w * 0.90), int(w * 0.10)
    y = int(h * 0.38)
    for label, target_ms in targets.items():
        best = None
        for attempt in range(2):
            ensure_page_mars(dev)
            time.sleep(0.8)
            frames = swipe_capture_frames(dev, drag_x1, y, drag_x2, y, drag_duration,
                                          [target_ms], f"pager_{label}_try{attempt}")
            for f in frames:
                score = abs(f["capture_start_ms"] - target_ms)
                if best is None or score < best[0]:
                    best = (score, f)
            time.sleep(1.8)
        if best is not None:
            chosen = FRAMES_DIR / f"pager_drag_{label}.png"
            chosen.write_bytes(best[1]["png"])
            manifest["pager_drag"][label] = {
                "file": rel(chosen),
                "capture_start_ms": best[1]["capture_start_ms"],
                "target_ms": target_ms,
                "duration_ms": drag_duration,
                "drag": {"x1": drag_x1, "x2": drag_x2, "y": y, "page_width_px": w},
                "estimated_progress": round((best[1]["capture_start_ms"] / drag_duration) * ((drag_x1 - drag_x2) / w), 3),
                "from": "火星 耶泽罗撞击坑",
                "to": "地球 珠穆朗玛峰",
            }
        else:
            ctx.failures.append(f"frames: pager {label}% 帧未采集到")
    # 松手吸附后稳定帧
    time.sleep(1.5)
    xml, nodes = wait_text(dev, "地球 珠穆朗玛峰", timeout=10)
    if xml is not None:
        time.sleep(1.2)
        png = dev.screencap()
        settle_path = FRAMES_DIR / "pager_settled_everest.png"
        settle_path.write_bytes(png)
        manifest["pager_drag"]["settled"] = {"file": rel(settle_path), "title": "地球 珠穆朗玛峰"}
        info = validate_png(png, dev.wm_size())
        if not info["non_blank"]:
            ctx.failures.append("frames: 分页吸附稳定帧图像校验失败")
    else:
        ctx.failures.append("frames: 分页拖动松手后未吸附到地球 珠穆朗玛峰")

    # 2) 管理页左滑 40% 中间帧
    ensure_page_mars(dev)
    time.sleep(0.8)
    nodes = parse_nodes(dev.dump_ui())
    manage_btn = find_node(nodes, tag="dock_manage")
    if manage_btn is not None:
        dev.tap(*node_center(manage_btn))
        xml_manage, _ = wait_text(dev, "目的地管理", timeout=10)
        if xml_manage is None:
            ctx.failures.append("frames: 管理页未打开")
        time.sleep(1.4)
        nodes = parse_nodes(dev.dump_ui())
        card = find_node(nodes, tag="manage_card_mars_029")
        if card is not None:
            l, t, r, b = card["bounds"]
            cy = (t + b) // 2
            reveal_px = int(80 * dev.density_dpi() / 160.0)  # swipeRevealWidth = 80dp
            # 40% 露出：拖动 reveal_px，速度均匀，在 40% 时间点抓中间帧
            total_px = reveal_px
            target_ms = 720
            frames = swipe_capture_frames(dev, r - 100, cy, r - 100 - total_px, cy, 1800, [target_ms], "manage_swipe")
            if frames:
                chosen = FRAMES_DIR / "manage_swipe_40.png"
                chosen.write_bytes(frames[0]["png"])
                manifest["manage_swipe"]["mid"] = {
                    "file": rel(chosen), "capture_start_ms": frames[0]["capture_start_ms"],
                    "reveal_width_px": reveal_px, "target_ms": target_ms,
                    "estimated_reveal_percent": round(frames[0]["capture_start_ms"] / 1800.0 * 100, 1),
                    "note": "拖动 80dp 删除区全宽，在 40% 时间点抓取的中间帧",
                }
            else:
                ctx.failures.append("frames: 管理左滑中间帧未采集到")
            time.sleep(1.2)
        else:
            ctx.failures.append("frames: 未找到 manage_card_mars_029")
        nodes = parse_nodes(dev.dump_ui())
        back = find_node(nodes, desc="返回")
        if back is not None:
            dev.tap(*node_center(back))
        wait_home(dev)
        time.sleep(0.8)
    else:
        ctx.failures.append("frames: 未找到 dock_manage")

    # 3) 15 日列横滑中间帧 + 列间距固定验证
    scroll_to_top(dev)
    nodes = parse_nodes(dev.dump_ui())
    action = find_node(nodes, text="15 日预报")
    if action is not None:
        dev.tap(*node_center(action))
        xml_open15, _ = wait_desc(dev, "关闭 15 日预报", timeout=10)
        if xml_open15 is None:
            ctx.failures.append("frames: 15 日 Sheet 未打开")
        time.sleep(1.0)
        nodes = parse_nodes(dev.dump_ui())
        strip = None
        for n in nodes:
            if n["tag"].startswith("fifteen_day_col_") and n["bounds"]:
                strip = n
                break
        if strip is None:
            strip = find_node(nodes, tag="today_fifteen_capsule")
        if strip is not None and strip["bounds"]:
            sy = (strip["bounds"][1] + strip["bounds"][3]) // 2
            frames = swipe_capture_frames(dev, int(w * 0.88), sy, int(w * 0.22), sy, 1600, [700], "fifteen_drag")
            if frames:
                chosen = FRAMES_DIR / "fifteen_day_drag_mid.png"
                chosen.write_bytes(frames[0]["png"])
                manifest["fifteen_day_drag"]["mid"] = {
                    "file": rel(chosen), "capture_start_ms": frames[0]["capture_start_ms"],
                }
            else:
                ctx.failures.append("frames: 15 日列横滑中间帧未采集到")
            time.sleep(1.2)
            # 松手后检查可见列间距是否恒定（colWidth+gap）
            nodes = parse_nodes(dev.dump_ui())
            cols = [n for n in nodes if (n["tag"].startswith("fifteen_day_col_") or n["tag"] == "today_fifteen_capsule") and n["bounds"]]
            cols.sort(key=lambda n: n["bounds"][0])
            all_lefts = [n["bounds"][0] for n in cols]
            all_widths = [n["bounds"][2] - n["bounds"][0] for n in cols]
            # 视口左右边缘可能裁切首尾列：仅用完整宽度的列计算相邻步长
            max_w = max(all_widths) if all_widths else 0
            full = [n for n in cols if (n["bounds"][2] - n["bounds"][0]) >= max_w - 2]
            lefts = [n["bounds"][0] for n in full]
            widths = [n["bounds"][2] - n["bounds"][0] for n in full]
            diffs = [lefts[i + 1] - lefts[i] for i in range(len(lefts) - 1)]
            spacing_ok = bool(diffs) and max(diffs) - min(diffs) <= 2
            manifest["fifteen_day_drag"]["columns_after_scroll"] = {
                "visible_lefts": all_lefts, "visible_widths": all_widths,
                "full_columns_lefts": lefts, "full_columns_widths": widths,
                "step_px": diffs, "spacing_ok": spacing_ok,
                "note": "首尾列可被视口裁切；完整可见列左缘步长恒定即列宽+列间距固定，共享曲线随 LazyRow 同偏移绘制",
            }
            if not spacing_ok:
                ctx.failures.append(f"frames: 15 日列间距不恒定 diffs={diffs}")
        else:
            ctx.failures.append("frames: 未找到 15 日日期列节点")

        # 4) Sheet 打开上滑中间帧
        nodes = parse_nodes(dev.dump_ui())
        close = find_node(nodes, desc="关闭 15 日预报")
        if close is not None:
            dev.tap(*node_center(close))
        wait_gone(dev, "关闭 15 日预报")
        time.sleep(0.9)
    else:
        ctx.failures.append("frames: 未找到 15 日预报入口")

    # 重新打开 15 日抓打开帧 + 采样面板颜色
    # 系统动画时长倍率临时设为 3.0，使 Compose 弹簧进出场放慢 3 倍，便于高频抓帧记录真实中间位移；
    # 采集完恢复 1.0（减少动效测试另设为 0）。
    dev.shell("settings put global animator_duration_scale 3.0")
    time.sleep(1.5)
    scroll_to_top(dev)
    nodes = parse_nodes(dev.dump_ui())
    action = find_node(nodes, text="15 日预报")
    if action is not None:
        home_ref = screencap_raw_image(dev)
        if home_ref is not None:
            home_ref.save(FRAMES_DIR / "sheet_ref_home.png")
        ax, ay = node_center(action)
        open_frames = []
        tap_thread = threading.Thread(target=lambda: (time.sleep(0.05), dev.tap(ax, ay)), daemon=True)
        t0 = time.time()
        tap_thread.start()
        for i in range(8):
            img = screencap_raw_image(dev)
            end = (time.time() - t0) * 1000
            if img is None:
                continue
            path = FRAMES_DIR / f"sheet_open_{i:02d}.png"
            img.save(path)
            open_frames.append({"file": rel(path), "t_ms": round(end), "img": img})
        tap_thread.join(timeout=5)
        time.sleep(1.2)
        nodes = parse_nodes(dev.dump_ui())
        if find_node(nodes, desc="关闭 15 日预报") is None:
            ctx.failures.append("frames: 15 日 Sheet 打开帧采集时未打开")
        else:
            # 采样面板颜色（Sheet 底部中心）
            open_png = dev.screencap()
            im = Image.open(io.BytesIO(open_png)).convert("RGB")
            open_ref_img = im.copy()
            panel_rgb = im.getpixel((im.size[0] // 2, im.size[1] - 40))
            open_top = sheet_top_y(open_png, panel_rgb)
            for f in open_frames:
                img = f["img"]
                f["sheet_top_y"] = sheet_top_y(img, panel_rgb)
                if home_ref is not None:
                    d_home = region_diff(img, home_ref)
                    d_open = region_diff(img, open_ref_img)
                    f["diff_home"] = d_home
                    f["diff_open"] = d_open
                    f["openness"] = round(d_home / (d_home + d_open + 1e-6), 3)
                    f["sheet_present"] = d_open < d_home
                    f["transitional"] = d_home > 2.0 and d_open > 2.0
                del f["img"]
            manifest["sheet_open"] = {"panel_rgb": list(panel_rgb), "open_top_y": open_top, "frames": open_frames,
                                      "animator_duration_scale": 3.0}
            if open_top is None:
                ctx.failures.append("frames: 无法检测打开后 Sheet 面板顶部")

            # 5) 返回键退场帧：首帧拍打开态，约 0.12s 后发送返回键，随后连续抓帧捕捉退场中间位移
            back_frames = []
            back_thread = threading.Thread(target=lambda: (time.sleep(0.05), dev.key("KEYCODE_BACK")), daemon=True)
            t0 = time.time()
            back_thread.start()
            for i in range(10):
                img = screencap_raw_image(dev)
                end = (time.time() - t0) * 1000
                if img is None:
                    continue
                path = FRAMES_DIR / f"sheet_back_{i:02d}.png"
                img.save(path)
                back_frames.append({"file": rel(path), "t_ms": round(end), "img": img})
            back_thread.join(timeout=5)
            time.sleep(0.8)
            for f in back_frames:
                img = f["img"]
                f["sheet_top_y"] = sheet_top_y(img, panel_rgb)
                if home_ref is not None:
                    d_home = region_diff(img, home_ref)
                    d_open = region_diff(img, open_ref_img)
                    f["diff_home"] = d_home
                    f["diff_open"] = d_open
                    f["openness"] = round(d_home / (d_home + d_open + 1e-6), 3)
                    f["sheet_present"] = d_open < d_home
                    f["transitional"] = d_home > 2.0 and d_open > 2.0
                    f["closed"] = d_home <= 2.0
                else:
                    f["sheet_present"] = f["sheet_top_y"] is not None
                    f["closed"] = not f["sheet_present"]
                del f["img"]
            intermediate_frames = [f for f in back_frames if f.get("transitional")]
            intermediate_tops = [
                f["sheet_top_y"] for f in back_frames
                if f["sheet_present"] and f["sheet_top_y"] is not None and open_top is not None
                and f["sheet_top_y"] > open_top + 4
            ]
            manifest["sheet_dismiss"] = {
                "panel_rgb": list(panel_rgb),
                "open_top_y": open_top,
                "frames": back_frames,
                "first_frame_sheet_present": bool(back_frames and back_frames[0].get("sheet_present")),
                "last_frame_sheet_present": bool(back_frames and not back_frames[-1].get("closed", False)),
                "intermediate_top_ys": intermediate_tops,
                "intermediate_ratio_frames": [
                    {"file": f["file"], "t_ms": f["t_ms"], "openness": f.get("openness"),
                     "diff_home": f.get("diff_home"), "diff_open": f.get("diff_open"), "sheet_top_y": f.get("sheet_top_y")}
                    for f in intermediate_frames
                ],
                "animator_duration_scale": 3.0,
                "note": "系统动画倍率 3.0 下放慢 Compose 弹簧；transitional = 与打开态/关闭态参考帧的下半屏区域差异均 >2，openness 为差异占比",
            }
            if not back_frames or not back_frames[0].get("sheet_present"):
                ctx.failures.append("frames: 返回键后首帧 Sheet 已消失（疑似瞬切，退场动画未生效）")
            if back_frames and not back_frames[-1].get("closed", False):
                ctx.failures.append("frames: 返回键退场末帧 Sheet 仍未关闭")
            if not intermediate_frames and not intermediate_tops:
                ctx.failures.append("frames: 返回键退场未捕捉到 translationY/alpha 中间帧")
            wait_gone(dev, "关闭 15 日预报", timeout=8)
            dev.shell("settings put global animator_duration_scale 1.0")
            time.sleep(1.2)

            # 6) 减少动效：返回键立即关闭且无卡死
            dev.shell("settings put global animator_duration_scale 0")
            time.sleep(1.5)
            scroll_to_top(dev)
            nodes = parse_nodes(dev.dump_ui())
            action = find_node(nodes, text="15 日预报")
            if action is not None:
                dev.tap(*node_center(action))
                xml, _ = wait_desc(dev, "关闭 15 日预报", timeout=8)
                if xml is None:
                    ctx.failures.append("frames: 减少动效下 15 日 Sheet 未打开")
                else:
                    t0 = time.time()
                    dev.key("KEYCODE_BACK")
                    time.sleep(0.15)
                    quick_png = dev.screencap()
                    elapsed = round((time.time() - t0) * 1000)
                    quick_top = sheet_top_y(quick_png, panel_rgb)
                    closed_ms = elapsed if quick_top is None else None
                    if closed_ms is None:
                        for _ in range(20):
                            nodes = parse_nodes(dev.dump_ui())
                            if find_node(nodes, desc="关闭 15 日预报") is None:
                                closed_ms = round((time.time() - t0) * 1000)
                                break
                            time.sleep(0.1)
                    manifest["reduced_motion"] = {
                        "animator_duration_scale": 0,
                        "sheet_closed_after_back_ms": closed_ms,
                        "sheet_closed": closed_ms is not None,
                        "method": "返回键后 150ms 抓帧检测 Sheet 面板是否已消失（辅以节点树确认）",
                        "note": "应用内动效读取系统 ANIMATOR_DURATION_SCALE；0 时直接切换无位移弹跳",
                    }
                    if closed_ms is None:
                        ctx.failures.append("frames: 减少动效下返回键未关闭 Sheet")
            else:
                ctx.failures.append("frames: 减少动效下未找到 15 日预报入口")
            dev.shell("settings put global animator_duration_scale 1.0")
            time.sleep(1.2)
    else:
        ctx.failures.append("frames: 重新打开 15 日 Sheet 时未找到入口")
    ctx.frames_manifest = manifest
    (RAW / "frames_manifest.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")


# ---------------- Stage: perf ----------------

def parse_gfxinfo(text: str) -> dict:
    out: dict = {}
    patterns = {
        "total_frames": r"Total frames rendered:\s*(\d+)",
        "janky_frames": r"Janky frames:\s*(\d+)\s*\(([\d.]+)%\)",
        "p50": r"50th percentile:\s*(\d+)ms",
        "p90": r"90th percentile:\s*(\d+)ms",
        "p95": r"95th percentile:\s*(\d+)ms",
        "p99": r"99th percentile:\s*(\d+)ms",
    }
    for key, pat in patterns.items():
        m = re.search(pat, text)
        if not m:
            continue
        if key == "janky_frames":
            out["janky_frames"] = int(m.group(1))
            out["janky_percent"] = float(m.group(2))
        else:
            out[key] = int(m.group(1))
    return out


def parse_meminfo_pss(text: str) -> int:
    m = re.search(r"TOTAL(?:\s+PSS:)?\s+(\d+)", text)
    return int(m.group(1)) if m else 0


def gfx_scenario(dev: Device, name: str, action_fn) -> dict:
    dev.shell(f"dumpsys gfxinfo {PACKAGE} reset")
    time.sleep(0.3)
    action_fn()
    time.sleep(0.5)
    raw = dev.shell(f"dumpsys gfxinfo {PACKAGE}", timeout=60)
    parsed = parse_gfxinfo(raw)
    parsed["name"] = name
    return parsed


def stage_perf(dev: Device, ctx: CaptureContext) -> None:
    print("=== stage perf ===", flush=True)
    dev.reset_display()
    dev.set_time(epoch_ms(FIXED_TIME))
    dev.pm_clear()
    w, h = screen_wh(dev)
    perf: dict = {}

    # 场景渲染路径日志
    dev.shell("logcat -c")
    dev.launch()
    wait_home(dev)
    time.sleep(2.0)
    for _ in range(3):
        dev.swipe(int(w * 0.86), int(h * 0.38), int(w * 0.14), int(h * 0.38), 350)
        time.sleep(1.4)
    nodes = parse_nodes(dev.dump_ui())
    indicator = find_node(nodes, tag="dock_indicator")
    # 打开 15 日与生活建议/环境折算以覆盖各场景
    scroll_to_top(dev)
    nodes = parse_nodes(dev.dump_ui())
    action = find_node(nodes, text="15 日预报")
    if action is not None:
        dev.tap(*node_center(action))
        time.sleep(1.2)
        nodes = parse_nodes(dev.dump_ui())
        close = find_node(nodes, desc="关闭 15 日预报")
        if close is not None:
            dev.tap(*node_center(close))
        time.sleep(1.0)
    env = scroll_until_text(dev, "环境折算", max_swipes=6)
    if env is not None:
        dev.tap(*node_center(env))
        time.sleep(1.0)
        nodes = parse_nodes(dev.dump_ui())
        close = find_node(nodes, desc="关闭环境折算")
        if close is not None:
            dev.tap(*node_center(close))
        time.sleep(0.9)
    scene_log = dev.shell("logcat -d -s XinghouScene", timeout=30)
    (RAW / "scene_paths_log.txt").write_text(scene_log, encoding="utf-8")
    lines = [line.strip() for line in scene_log.splitlines() if "path=" in line]
    perf["scene_paths"] = {
        "log": "scene_paths_log.txt",
        "lines": lines,
        "has_agsl_high": any("path=AGSL" in line and "quality=HIGH" in line for line in lines),
        "has_unavailable": any("unavailable" in line for line in lines),
    }
    if not perf["scene_paths"]["has_agsl_high"]:
        ctx.failures.append("perf: 场景日志缺少 path=AGSL quality=HIGH")
    if perf["scene_paths"]["has_unavailable"]:
        ctx.failures.append("perf: 场景日志出现 shader unavailable")

    # 冷启动 5 次
    dev.pm_clear()
    cold = []
    for i in range(5):
        dev.force_stop()
        time.sleep(1.0)
        out = dev.shell(f"am start -W -n {ACTIVITY}", timeout=60)
        total = re.search(r"TotalTime:\s*(\d+)", out)
        wait_t = re.search(r"WaitTime:\s*(\d+)", out)
        cold.append({
            "run": i + 1,
            "total_time_ms": int(total.group(1)) if total else None,
            "wait_time_ms": int(wait_t.group(1)) if wait_t else None,
        })
        time.sleep(1.2)
    totals = sorted(x["total_time_ms"] for x in cold if x["total_time_ms"])
    perf["cold_start"] = {"runs": cold, "median_total_ms": totals[len(totals) // 2] if totals else None}
    # 首帧后数据就绪时间（uiautomator 轮询，含 dump 延迟）
    dev.force_stop()
    time.sleep(0.8)
    t0 = time.time()
    dev.launch()
    wait_home(dev, timeout=20)
    perf["cold_start"]["home_ready_after_launch_ms"] = round((time.time() - t0) * 1000)
    time.sleep(1.2)

    # 帧率场景
    def act_home_scroll():
        end = time.time() + 10
        while time.time() < end:
            scroll_down(dev, 0.35)
            time.sleep(0.25)
            scroll_up(dev, 0.35)
            time.sleep(0.25)

    def act_hourly():
        nodes = parse_nodes(dev.dump_ui())
        hourly = find_node(nodes, desc="24 小时逐时天气", contains=True)
        if hourly is None:
            scroll_until_text(dev, "逐时")
            nodes = parse_nodes(dev.dump_ui())
            hourly = find_node(nodes, desc="24 小时逐时天气", contains=True)
        if hourly is None or not hourly["bounds"]:
            return
        cy = (hourly["bounds"][1] + hourly["bounds"][3]) // 2
        end = time.time() + 10
        while time.time() < end:
            dev.swipe(int(w * 0.82), cy, int(w * 0.20), cy, 300)
            time.sleep(0.3)
            dev.swipe(int(w * 0.20), cy, int(w * 0.82), cy, 300)
            time.sleep(0.3)

    def act_fifteen():
        scroll_to_top(dev)
        nodes = parse_nodes(dev.dump_ui())
        action = find_node(nodes, text="15 日预报")
        if action is None:
            return
        dev.tap(*node_center(action))
        time.sleep(1.0)
        nodes = parse_nodes(dev.dump_ui())
        strip = None
        for n in nodes:
            if (n["tag"].startswith("fifteen_day_col_") or n["tag"] == "today_fifteen_capsule") and n["bounds"]:
                strip = n
                break
        if strip is not None:
            sy = (strip["bounds"][1] + strip["bounds"][3]) // 2
            end = time.time() + 10
            while time.time() < end:
                dev.swipe(int(w * 0.85), sy, int(w * 0.25), sy, 300)
                time.sleep(0.3)
                dev.swipe(int(w * 0.25), sy, int(w * 0.85), sy, 300)
                time.sleep(0.3)
        nodes = parse_nodes(dev.dump_ui())
        close = find_node(nodes, desc="关闭 15 日预报")
        if close is not None:
            dev.tap(*node_center(close))
        time.sleep(0.8)

    def act_pager():
        end = time.time() + 10
        while time.time() < end:
            dev.swipe(int(w * 0.86), int(h * 0.38), int(w * 0.14), int(h * 0.38), 300)
            time.sleep(0.5)
            dev.swipe(int(w * 0.14), int(h * 0.38), int(w * 0.86), int(h * 0.38), 300)
            time.sleep(0.5)

    perf["gfx"] = [
        gfx_scenario(dev, "home_scroll", act_home_scroll),
        gfx_scenario(dev, "hourly_scroll", act_hourly),
        gfx_scenario(dev, "fifteen_day_scroll", act_fifteen),
        gfx_scenario(dev, "pager_switch", act_pager),
    ]
    for item in perf["gfx"]:
        if not item.get("total_frames"):
            ctx.failures.append(f"perf: gfxinfo 场景 {item['name']} 无帧数据")

    # 内存：初始与 20 次切换后
    ensure_page_mars(dev)
    time.sleep(1.5)
    pss_initial = parse_meminfo_pss(dev.shell(f"dumpsys meminfo {PACKAGE}", timeout=60))
    for i in range(10):
        dev.swipe(int(w * 0.86), int(h * 0.38), int(w * 0.14), int(h * 0.38), 300)
        time.sleep(0.45)
        dev.swipe(int(w * 0.14), int(h * 0.38), int(w * 0.86), int(h * 0.38), 300)
        time.sleep(0.45)
    scroll_to_top(dev)
    nodes = parse_nodes(dev.dump_ui())
    action = find_node(nodes, text="15 日预报")
    if action is not None:
        dev.tap(*node_center(action))
        time.sleep(0.9)
        nodes = parse_nodes(dev.dump_ui())
        close = find_node(nodes, desc="关闭 15 日预报")
        if close is not None:
            dev.tap(*node_center(close))
        time.sleep(0.9)
    ensure_page_mars(dev)
    time.sleep(2.5)
    pss_after = parse_meminfo_pss(dev.shell(f"dumpsys meminfo {PACKAGE}", timeout=60))
    growth = round((pss_after - pss_initial) / pss_initial * 100.0, 2) if pss_initial else None
    perf["memory"] = {"pss_initial_kb": pss_initial, "pss_after_switches_kb": pss_after, "growth_percent": growth}
    if growth is not None and growth >= 15.0:
        ctx.failures.append(f"perf: 内存增幅 {growth}% >= 15%")
    ctx.perf = perf
    (PERF_DIR).mkdir(parents=True, exist_ok=True)
    (PERF_DIR / "perf_results.json").write_text(json.dumps(perf, ensure_ascii=False, indent=2), encoding="utf-8")


# ---------------- Stage: low-end CPU throttling ----------------

def stage_lowend(dev: Device, ctx: CaptureContext) -> None:
    print("=== stage lowend ===", flush=True)
    dev.reset_display()
    dev.set_time(epoch_ms(FIXED_TIME))
    dev.pm_clear()
    dev.launch()
    wait_home(dev)
    time.sleep(1.5)
    w, h = screen_wh(dev)
    ps_set = (
        "$p = Get-Process | Where-Object { $_.ProcessName -like 'qemu-system*' } | Select-Object -First 1; "
        "if ($p) { $orig = $p.ProcessorAffinity.ToInt64(); $prio = $p.PriorityClass.ToString(); "
        "$p.ProcessorAffinity = [IntPtr]3; $p.PriorityClass = 'BelowNormal'; "
        "Write-Output \"AFFINITY_SET orig=$orig prio=$prio pid=$($p.Id)\" } else { Write-Output 'NO_QEMU' }"
    )
    out = subprocess.run(["powershell", "-NoProfile", "-Command", ps_set], capture_output=True, text=True, timeout=30).stdout.strip()
    print(f"[lowend] {out}", flush=True)
    m = re.search(r"orig=(\d+)", out)
    orig_affinity = int(m.group(1)) if m else 0
    dev.shell("logcat -c")
    dev.shell(f"dumpsys gfxinfo {PACKAGE} reset")
    end = time.time() + 15
    while time.time() < end:
        scroll_down(dev, 0.32)
        time.sleep(0.3)
        scroll_up(dev, 0.32)
        time.sleep(0.3)
    time.sleep(0.5)
    gfx_raw = dev.shell(f"dumpsys gfxinfo {PACKAGE}", timeout=60)
    gfx = parse_gfxinfo(gfx_raw)
    scene_log = dev.shell("logcat -d -s XinghouScene", timeout=30)
    tier_lines = [line.strip() for line in scene_log.splitlines() if "quality=" in line]
    lowend = {
        "cpu_affinity": out,
        "duration_seconds": 15,
        "gfx": gfx,
        "scene_tier_lines": tier_lines,
        "note": "限制 qemu 进程到 2 个逻辑核并降为 BelowNormal，采集首页滑动帧数据与场景档位日志",
    }
    # 恢复 affinity 与优先级
    if orig_affinity:
        restore = (
            "$p = Get-Process | Where-Object { $_.ProcessName -like 'qemu-system*' } | Select-Object -First 1; "
            f"if ($p) {{ $p.ProcessorAffinity = [IntPtr]{orig_affinity}; $p.PriorityClass = 'Normal'; "
            "Write-Output \"RESTORED affinity=$($p.ProcessorAffinity.ToInt64()) prio=$($p.PriorityClass)\" }"
        )
        lowend["restore"] = subprocess.run(["powershell", "-NoProfile", "-Command", restore], capture_output=True, text=True, timeout=30).stdout.strip()
    PERF_DIR.mkdir(parents=True, exist_ok=True)
    (PERF_DIR / "lowend.json").write_text(json.dumps(lowend, ensure_ascii=False, indent=2), encoding="utf-8")
    ctx.perf["lowend"] = lowend


# ---------------- Stage: monkey ----------------

def stage_monkey(dev: Device, ctx: CaptureContext) -> None:
    print("=== stage monkey ===", flush=True)
    dev.shell("logcat -c")
    out = dev.shell(
        f"monkey -p {PACKAGE} --pct-touch 70 --pct-motion 20 --pct-nav 10 --pct-syskeys 0 -s 42 -v 400",
        timeout=600,
    )
    events = re.search(r"Events injected:\s*(\d+)", out)
    log = dev.shell("logcat -d", timeout=60)
    fatal = [line for line in log.splitlines() if "FATAL EXCEPTION" in line or ("ANR in" in line and PACKAGE in line)]
    crash_in_app = any(PACKAGE in line for line in fatal)
    dev.force_stop()
    dev.launch()
    xml, nodes = wait_home(dev, timeout=25)
    interactive = False
    if xml is not None:
        time.sleep(0.8)
        nodes = parse_nodes(dev.dump_ui())
        manage_btn = find_node(nodes, tag="dock_manage")
        if manage_btn is not None:
            dev.tap(*node_center(manage_btn))
            xml2, _ = wait_text(dev, "目的地管理", timeout=8)
            interactive = xml2 is not None
            nodes2 = parse_nodes(dev.dump_ui())
            back = find_node(nodes2, desc="返回")
            if back is not None:
                dev.tap(*node_center(back))
            wait_home(dev)
    result = {
        "seed": 42,
        "events_injected": int(events.group(1)) if events else None,
        "fatal_lines": fatal[:20],
        "app_crashed": crash_in_app,
        "interactive_after": interactive,
        "log_excerpt_tail": [line for line in out.splitlines() if "Events injected" in line or "Monkey finished" in line][:5],
    }
    if result["events_injected"] is None:
        ctx.failures.append("monkey: 未解析到 Events injected")
    if crash_in_app:
        ctx.failures.append(f"monkey: logcat 出现 App FATAL/ANR: {fatal[:3]}")
    if not interactive:
        ctx.failures.append("monkey: 压力测试后 App 不能正常交互")
    PERF_DIR.mkdir(parents=True, exist_ok=True)
    (PERF_DIR / "monkey.json").write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding="utf-8")
    ctx.perf["monkey"] = result


# ---------------- Stage: TalkBack ----------------

def enable_talkback(dev: Device) -> bool:
    dev.shell("settings put secure accessibility_enabled 1")
    dev.shell(f"settings put secure enabled_accessibility_services {TALKBACK_SERVICE}")
    time.sleep(3.0)
    # 关闭可能出现的通知权限弹窗
    for _ in range(3):
        nodes = parse_nodes(dev.dump_ui())
        btn = find_node(nodes, text="Allow", contains=False) or find_node(nodes, text="Don’t allow", contains=False) or find_node(nodes, text="Don't allow", contains=False)
        if btn is None:
            break
        dev.tap(*node_center(btn))
        time.sleep(1.5)
    out = dev.shell("dumpsys accessibility", timeout=30)
    bound = "TalkBackService" in out and "Bound services" in out
    print(f"[talkback] enabled bound={bound}", flush=True)
    return bound


def tb_record(dev: Device, ctx: CaptureContext, screen: str, key: str, before_nodes: list[dict]) -> dict:
    png = dev.screencap()
    box = green_focus_box(png)
    xml = dev.dump_ui()
    nodes = parse_nodes(xml)
    focused = match_node_by_box(nodes, box) if box else None
    rec = {
        "screen": screen,
        "key": key,
        "focus_box": list(box) if box else None,
        "focused_text": focused["text"] if focused else "",
        "focused_desc": focused["desc"] if focused else "",
        "focused_tag": focused["tag"] if focused else "",
        "focused_bounds": list(focused["bounds"]) if focused and focused["bounds"] else None,
        "screen_texts": [n["text"] for n in nodes if n["text"]][:8],
    }
    ctx.talkback["steps"].append(rec)
    return rec


def tb_walk(dev: Device, ctx: CaptureContext, screen: str, max_steps: int = 8, key: str = "KEYCODE_TAB") -> list[dict]:
    """在当前页面按 TAB/DPAD 顺序移动无障碍焦点，记录每步绿色焦点框匹配到的真实节点。"""
    records = []
    last_sig = None
    stuck = 0
    for i in range(max_steps):
        dev.key(key)
        time.sleep(0.55)
        rec = tb_record(dev, ctx, screen, key, [])
        sig = (rec["focused_text"], rec["focused_desc"], rec["focused_tag"])
        records.append(rec)
        if sig == last_sig and sig != ("", "", ""):
            stuck += 1
            if stuck >= 2:
                break
        else:
            stuck = 0
        last_sig = sig
    return records


def tb_activate_focused(dev: Device, ctx: CaptureContext, screen: str, label: str) -> None:
    before = parse_nodes(dev.dump_ui())
    dev.key("KEYCODE_DPAD_CENTER")
    time.sleep(0.9)
    png = dev.screencap()
    box = green_focus_box(png)
    nodes = parse_nodes(dev.dump_ui())
    focused = match_node_by_box(nodes, box) if box else None
    ctx.talkback["steps"].append({
        "screen": screen,
        "key": "KEYCODE_DPAD_CENTER",
        "label": label,
        "focus_box": list(box) if box else None,
        "focused_text": focused["text"] if focused else "",
        "focused_desc": focused["desc"] if focused else "",
        "focused_tag": focused["tag"] if focused else "",
        "screen_texts": [n["text"] for n in nodes if n["text"]][:8],
        "before_texts": [n["text"] for n in before if n["text"]][:6],
    })


def tb_back(dev: Device, ctx: CaptureContext, screen: str, expect_gone_desc: str | None = None) -> bool:
    dev.key("KEYCODE_BACK")
    time.sleep(1.0)
    nodes = parse_nodes(dev.dump_ui())
    gone = True
    if expect_gone_desc:
        gone = find_node(nodes, desc=expect_gone_desc, contains=True) is None
    ctx.talkback["steps"].append({
        "screen": screen,
        "key": "KEYCODE_BACK",
        "closed": gone,
        "screen_texts": [n["text"] for n in nodes if n["text"]][:8],
    })
    return gone


def stage_talkback(dev: Device, ctx: CaptureContext) -> None:
    print("=== stage talkback ===", flush=True)
    dev.reset_display()
    dev.set_time(epoch_ms(FIXED_TIME))
    if not enable_talkback(dev):
        ctx.failures.append("talkback: 服务未绑定")
        return
    dev.pm_clear()
    dev.launch()
    xml, nodes = wait_home(dev, timeout=30)
    if xml is None:
        ctx.failures.append("talkback: 首页未加载")
        return
    time.sleep(2.0)
    ctx.talkback["service"] = TALKBACK_SERVICE
    ctx.talkback["enabled"] = True
    dev.shell("logcat -c")

    # 1) 首页顺序遍历
    tb_walk(dev, ctx, "home_top", max_steps=8, key="KEYCODE_TAB")

    # 2) 15 日：首页 TAB 遍历后直接点击入口（TalkBack 开启状态），Sheet 内继续 TAB 遍历
    nodes = parse_nodes(dev.dump_ui())
    action = find_node(nodes, text="15 日预报") or find_node(nodes, text="15 日预报", contains=True) or find_node(nodes, desc="15 日预报", contains=True)
    if action is None:
        scroll_to_top(dev)
        time.sleep(0.5)
        nodes = parse_nodes(dev.dump_ui())
        action = find_node(nodes, text="15 日预报") or find_node(nodes, text="15 日预报", contains=True) or find_node(nodes, desc="15 日预报", contains=True)
    if action is not None:
        dev.tap(*node_center(action))
        xml, _ = wait_desc(dev, "关闭 15 日预报", timeout=8)
        ctx.talkback["steps"].append({"screen": "home", "key": "TAP", "label": "打开 15 日预报", "opened": xml is not None})
        if xml is not None:
            time.sleep(0.8)
            tb_walk(dev, ctx, "fifteen_day", max_steps=8)
            if not tb_back(dev, ctx, "fifteen_day", "关闭 15 日预报"):
                ctx.failures.append("talkback: 15 日 Sheet 返回未关闭")
            time.sleep(0.8)
        else:
            ctx.failures.append("talkback: 15 日预报点击未打开")
    else:
        ctx.failures.append("talkback: 未找到 15 日预报入口")

    # 3) 生活建议：滚动到建议 tile，用坐标点击打开（TalkBack 开启下 app 仍接收点击）
    nodes = scroll_until_tag(dev, "advice_tile_0")
    if nodes is None:
        ctx.failures.append("talkback: 未找到 advice_tile_0")
    else:
        dev.tap(*node_center(nodes))
        xml, _ = wait_desc(dev, "关闭生活建议", timeout=8)
        if xml is None:
            ctx.failures.append("talkback: 生活建议 Sheet 未打开")
        else:
            tb_walk(dev, ctx, "life_advice_sheet", max_steps=6)
            if not tb_back(dev, ctx, "life_advice_sheet", "关闭生活建议"):
                ctx.failures.append("talkback: 生活建议 Sheet 返回未关闭")
            time.sleep(0.8)

    # 4) 环境折算
    env = scroll_until_text(dev, "环境折算", max_swipes=8)
    if env is None:
        ctx.failures.append("talkback: 未找到环境折算入口")
    else:
        dev.tap(*node_center(env))
        xml, _ = wait_desc(dev, "关闭环境折算", timeout=8)
        if xml is None:
            ctx.failures.append("talkback: 环境折算 Sheet 未打开")
        else:
            tb_walk(dev, ctx, "environment_sheet", max_steps=6)
            if not tb_back(dev, ctx, "environment_sheet", "关闭环境折算"):
                ctx.failures.append("talkback: 环境折算 Sheet 返回未关闭")
            time.sleep(0.8)

    # 5) 重新冷启到首页顶部（保持 TalkBack 开启），切到第 2 页地球（多预警）后读取 stateDescription 与预警详情
    dev.pm_clear()
    dev.launch()
    xml_home, _ = wait_home(dev, timeout=25)
    if xml_home is None:
        ctx.failures.append("talkback: 重新冷启后首页未加载")
    else:
        time.sleep(1.6)
        w_, h_ = screen_wh(dev)
        nodes = parse_nodes(dev.dump_ui())
        indicator = find_node(nodes, tag="dock_indicator") or find_node(nodes, desc="个目的地", contains=True)
        if indicator is not None:
            dev.tap(*node_center(indicator))
        else:
            dev.swipe(int(w_ * 0.86), int(h_ * 0.36), int(w_ * 0.14), int(h_ * 0.36), 320)
        xml2, _ = wait_text(dev, "地球 珠穆朗玛峰", timeout=8)
        centered, _ = wait_title_centered(dev, "地球 珠穆朗玛峰", timeout=6)
        if xml2 is None or centered is None:
            dev.swipe(int(w_ * 0.86), int(h_ * 0.36), int(w_ * 0.14), int(h_ * 0.36), 320)
            time.sleep(1.0)
            centered, _ = wait_title_centered(dev, "地球 珠穆朗玛峰", timeout=5)
        if centered is None:
            ctx.failures.append("talkback: 未切换到地球 珠穆朗玛峰")
        time.sleep(0.8)
        nodes = parse_nodes(dev.dump_ui())
        card = find_node(nodes, text="强紫外线风险")
        if card is None:
            ctx.failures.append("talkback: 地球页未找到 强紫外线风险 卡片")
        else:
            dev.tap(*node_center(card))
            xml, _ = wait_desc(dev, "关闭预警提示", timeout=8)
            if xml is None:
                ctx.failures.append("talkback: 预警详情 Sheet 未打开")
            else:
                time.sleep(0.8)
                tb_walk(dev, ctx, "alert_detail", max_steps=6)
                if not tb_back(dev, ctx, "alert_detail", "关闭预警提示"):
                    ctx.failures.append("talkback: 预警详情返回未关闭")
                time.sleep(0.8)
        tb_walk(dev, ctx, "home_multi_alert", max_steps=5)

    # 6) 管理页：打开 → 删除/撤销 → 恢复默认确认面板取消 → 返回
    scroll_to_top(dev)
    nodes = parse_nodes(dev.dump_ui())
    manage_btn = find_node(nodes, tag="dock_manage") or find_node(nodes, desc="目的地管理", contains=True)
    if manage_btn is not None:
        dev.tap(*node_center(manage_btn))
        xml, _ = wait_text(dev, "目的地管理", timeout=8)
        if xml is None:
            ctx.failures.append("talkback: 管理页未打开")
        else:
            time.sleep(1.4)
            tb_walk(dev, ctx, "manage", max_steps=6)
            nodes = parse_nodes(dev.dump_ui())
            card = find_node(nodes, tag="manage_card_earth_everest")
            if card is None:
                ctx.failures.append("talkback: 管理页未找到 manage_card_earth_everest")
            else:
                l, t, r, b = card["bounds"]
                cy = (t + b) // 2
                dev.swipe(r - 80, cy, r - 300, cy, 600)
                time.sleep(0.9)
                nodes = parse_nodes(dev.dump_ui())
                delete_btn = find_node(nodes, tag="manage_delete_earth_everest")
                if delete_btn is not None:
                    dev.tap(*node_center(delete_btn))
                    xml_undo, nodes_undo = wait_text(dev, "已移除", timeout=8)
                    if xml_undo is not None:
                        undo = find_node(nodes_undo, desc="撤销移除")
                        ctx.talkback["steps"].append({
                            "screen": "manage_undo_bar",
                            "key": "OBSERVED",
                            "focused_text": next((n["text"] for n in nodes_undo if n["text"].startswith("已移除")), ""),
                            "focused_desc": "撤销移除" if undo is not None else "",
                            "screen_texts": [n["text"] for n in nodes_undo if n["text"]][:8],
                        })
                        if undo is not None:
                            dev.tap(*node_center(undo))
                            wait_text(dev, "已添加 4 / 10", timeout=8)
                            time.sleep(0.9)
            nodes = parse_nodes(dev.dump_ui())
            reset_btn = find_node(nodes, desc="恢复默认列表")
            if reset_btn is not None:
                dev.tap(*node_center(reset_btn))
                xml, _ = wait_text(dev, "恢复默认列表", timeout=8)
                if xml is not None:
                    time.sleep(0.8)
                    tb_walk(dev, ctx, "manage_reset_confirm", max_steps=5)
                    nodes = parse_nodes(dev.dump_ui())
                    cancel = find_node(nodes, desc="取消恢复默认")
                    if cancel is not None:
                        dev.tap(*node_center(cancel))
                    wait_gone(dev, "关闭恢复默认确认")
                    time.sleep(0.7)
            nodes = parse_nodes(dev.dump_ui())
            back = find_node(nodes, desc="返回")
            if back is not None:
                dev.tap(*node_center(back))
            else:
                dev.key("KEYCODE_BACK")
            wait_home(dev)
            time.sleep(0.8)
    else:
        ctx.failures.append("talkback: 未找到 Dock 管理入口")

    # 7) 添加页：搜索框、胶囊添加状态
    nodes = parse_nodes(dev.dump_ui())
    add_btn = find_node(nodes, tag="dock_add") or find_node(nodes, desc="添加目的地", contains=True)
    if add_btn is not None:
        dev.tap(*node_center(add_btn))
        xml, _ = wait_text(dev, "推荐目的地", timeout=8)
        if xml is not None:
            time.sleep(0.9)
            tb_walk(dev, ctx, "add", max_steps=6)
            nodes = parse_nodes(dev.dump_ui())
            back = find_node(nodes, desc="返回")
            if back is not None:
                dev.tap(*node_center(back))
            else:
                dev.key("KEYCODE_BACK")
            wait_home(dev)
            time.sleep(0.8)
        else:
            ctx.failures.append("talkback: 添加页未打开")
    else:
        ctx.failures.append("talkback: 未找到 Dock 添加入口")

    # 8) 设置与许可
    scroll_to_bottom(dev)
    time.sleep(0.6)
    nodes = parse_nodes(dev.dump_ui())
    footer = find_node(nodes, tag="footer_data_note") or find_node(nodes, desc="数据说明", contains=True)
    if footer is not None:
        dev.tap(*node_center(footer))
        xml, _ = wait_text(dev, "单位与偏好", timeout=8)
        if xml is not None:
            time.sleep(0.8)
            tb_walk(dev, ctx, "settings", max_steps=6)
            nodes = parse_nodes(dev.dump_ui())
            row = find_node(nodes, desc="查看素材与许可")
            if row is not None:
                dev.tap(*node_center(row))
                xml, _ = wait_desc(dev, "关闭素材与许可", timeout=8)
                if xml is not None:
                    time.sleep(0.9)
                    tb_walk(dev, ctx, "credits_sheet", max_steps=5)
                    w, h = screen_wh(dev)
                    expand = None
                    for _ in range(6):
                        nodes = parse_nodes(dev.dump_ui())
                        expand = find_node(nodes, desc="展开完整素材署名")
                        if expand is not None and expand["bounds"]:
                            break
                        dev.swipe(w // 2, int(h * 0.78), w // 2, int(h * 0.36), 400)
                        time.sleep(0.6)
                    if expand is not None:
                        dev.tap(*node_center(expand))
                        wait_desc(dev, "收起完整素材署名", timeout=8)
                        time.sleep(0.8)
                        tb_walk(dev, ctx, "credits_expanded", max_steps=4)
                    if not tb_back(dev, ctx, "credits_sheet", "关闭素材与许可"):
                        ctx.failures.append("talkback: 许可 Sheet 返回未关闭")
                    time.sleep(0.8)
            nodes = parse_nodes(dev.dump_ui())
            back = find_node(nodes, desc="返回")
            if back is not None:
                dev.tap(*node_center(back))
            else:
                dev.key("KEYCODE_BACK")
            wait_home(dev)
            time.sleep(0.8)
        else:
            ctx.failures.append("talkback: 设置页未打开")
    else:
        ctx.failures.append("talkback: 未找到 Footer 数据说明入口")

    # 9) 检查 TalkBack 崩溃与禁词
    log = dev.shell("logcat -d", timeout=60)
    tb_crash = [line for line in log.splitlines() if "FATAL EXCEPTION" in line and "talkback" in line.lower()]
    ctx.talkback["talkback_crash_lines"] = tb_crash[:10]
    if tb_crash:
        ctx.failures.append(f"talkback: 出现 TalkBack 崩溃: {tb_crash[:2]}")
    all_text = []
    for step in ctx.talkback["steps"]:
        for key in ("focused_text", "focused_desc"):
            if step.get(key):
                all_text.append(step[key])
        for t in step.get("screen_texts", []):
            all_text.append(t)
    hits = []
    for text in all_text:
        for term in BANNED_TERMS:
            if term in BANNED_WORDS:
                if re.search(rf"(?<![A-Za-z0-9]){re.escape(term)}(?![A-Za-z0-9])", text):
                    hits.append({"term": term, "text": text[:80]})
            elif term in text:
                hits.append({"term": term, "text": text[:80]})
    ctx.talkback["banned_hits"] = hits
    if hits:
        ctx.failures.append(f"talkback: 焦点文本命中禁词: {hits[:5]}")
    non_empty_focus = [
        s for s in ctx.talkback["steps"]
        if s.get("key") in ("KEYCODE_TAB", "KEYCODE_DPAD_DOWN", "KEYCODE_DPAD_RIGHT", "KEYCODE_DPAD_CENTER")
        and (s.get("focused_text") or s.get("focused_desc"))
    ]
    screens_covered = sorted({s.get("screen", "") for s in ctx.talkback["steps"] if s.get("screen")})
    ctx.talkback["summary"] = {
        "total_steps": len(ctx.talkback["steps"]),
        "non_empty_focus_steps": len(non_empty_focus),
        "screens_covered": screens_covered,
        "sample_focus": [
            {"screen": s.get("screen"), "text": s.get("focused_text"), "desc": s.get("focused_desc")}
            for s in non_empty_focus[:12]
        ],
    }
    if len(non_empty_focus) < 5:
        ctx.failures.append(f"talkback: 非空焦点记录过少 ({len(non_empty_focus)})")

    # 恢复无障碍设置后再运行无障碍节点探针（instrumentation 会重启被测进程，故放在遍历完成后）
    dev.shell("settings put secure accessibility_enabled 0")
    dev.shell("settings put secure enabled_accessibility_services ''")
    time.sleep(1.5)
    # 清空 App 数据恢复默认 4 个目的地顺序（管理页撤销可能改变保存顺序），探针点击指示器切到第 2 页地球
    dev.pm_clear()
    dev.shell("logcat -c")
    inst = dev.shell(
        f"am instrument -w -e class com.xinghou.weather.AccessibilityProbeTest {TEST_PACKAGE}/androidx.test.runner.AndroidJUnitRunner",
        timeout=120,
    )
    probe_log = dev.shell("logcat -d", timeout=30)
    (RAW / "talkback_probe_output.txt").write_text(
        inst + "\n--- logcat ---\n" + "\n".join(l for l in probe_log.splitlines() if "A11Y_PROBE" in l),
        encoding="utf-8",
    )
    states = [line.split("A11Y_PROBE_STATES=", 1)[1].strip() for line in probe_log.splitlines() if "A11Y_PROBE_STATES=" in line]
    visited = [line.split("A11Y_PROBE_VISITED=", 1)[1].strip() for line in probe_log.splitlines() if "A11Y_PROBE_VISITED=" in line]
    ctx.talkback["carousel_state_descriptions"] = {
        "visited": int(visited[-1]) if visited else None,
        "states": states[-1] if states else "",
        "instrument_ok": "OK (" in inst,
        "instrument_output_tail": [line for line in inst.splitlines() if "OK (" in line or "FAILURES" in line or "Tests run" in line][:4],
    }
    if "OK (" not in inst:
        ctx.failures.append("talkback: 无障碍节点探针未通过（stateDescription「第 N 条，共 M 条」缺失）")
    if not states or "第 " not in states[-1] or "共 " not in states[-1]:
        ctx.failures.append("talkback: 探针输出缺少 stateDescription「第 N 条，共 M 条」")
    (RAW / "talkback_traversal.json").write_text(json.dumps(ctx.talkback, ensure_ascii=False, indent=2), encoding="utf-8")


# ---------------- Stage: extras（环境折算 Sheet、银核搜索、分页稳定帧重拍与场景清单修正） ----------------

def stage_extras(dev: Device, ctx: CaptureContext) -> None:
    print("=== stage extras ===", flush=True)
    dev.reset_display()
    dev.set_time(epoch_ms(FIXED_TIME))
    dev.pm_clear()
    enable_test_ime(dev)
    dev.launch()
    xml, _ = wait_home(dev)
    if xml is None:
        ctx.failures.append("extras: 首页未加载")
        return
    time.sleep(1.2)

    # 1) 环境折算入口 → Sheet 首屏与滚动到底
    env = scroll_until_text(dev, "环境折算")
    if env is None:
        ctx.failures.append("extras: 未找到环境折算入口")
    else:
        dev.tap(*node_center(env))
        xml, _ = wait_desc(dev, "关闭环境折算", timeout=10)
        if xml is None:
            ctx.failures.append("extras: 环境折算 Sheet 未打开")
        else:
            time.sleep(0.9)
            capture(dev, ctx, "18b_environment_sheet_top",
                    expected_texts=["环境折算", "温度与气压", "输入温度（°C）", "华氏", "开尔文"], settle=0.8)
            w, h = screen_wh(dev)
            for _ in range(6):
                nodes = parse_nodes(dev.dump_ui())
                if any(find_node(nodes, text=t, contains=True) for t in ("通信时延", "往返", "等效称重", "自转周期")):
                    break
                dev.swipe(w // 2, int(h * 0.78), w // 2, int(h * 0.34), 400)
                time.sleep(0.6)
            time.sleep(0.5)
            capture(dev, ctx, "18c_environment_sheet_bottom", expected_texts=[], settle=0.7)
            nodes = parse_nodes(dev.dump_ui())
            bottom_texts = [n["text"] for n in nodes if n["text"]][:24]
            ctx.scenario.setdefault("environment_sheet", {})["bottom_texts"] = bottom_texts
            if not any(any(k in t for k in ("通信时延", "往返", "等效称重", "自转周期")) for t in bottom_texts):
                ctx.failures.append(f"extras: 环境折算 Sheet 滚动到底后未见后续分组: {bottom_texts[:8]}")
            # 滚动到底后标题栏与关闭按钮已滚出视口：用返回键关闭 Sheet
            dev.key("KEYCODE_BACK")
            if not wait_gone(dev, "关闭环境折算", timeout=6):
                nodes = parse_nodes(dev.dump_ui())
                close = find_node(nodes, desc="关闭环境折算")
                if close is not None:
                    dev.tap(*node_center(close))
                if not wait_gone(dev, "关闭环境折算", timeout=4):
                    ctx.failures.append("extras: 环境折算 Sheet 返回键未关闭")
            time.sleep(0.7)

    # 2) U11 第 5 条残留：搜索「银核」→ 银核观测面 / 银河系
    scroll_to_top(dev)
    time.sleep(0.5)
    nodes = parse_nodes(dev.dump_ui())
    add_btn = find_node(nodes, tag="dock_add")
    if add_btn is None:
        ctx.failures.append("extras: 未找到 dock_add")
    else:
        dev.tap(*node_center(add_btn))
        xml, _ = wait_text(dev, "推荐目的地", timeout=10)
        if xml is None:
            ctx.failures.append("extras: 添加页未打开")
        else:
            time.sleep(0.9)
            search_on_add_page(dev, ctx, "35b_add_search_galactic_core", "银核", ["银核观测面", "银河系"])
            nodes = parse_nodes(dev.dump_ui())
            back = find_node(nodes, desc="返回")
            if back is not None:
                dev.tap(*node_center(back))
            wait_home(dev)
            time.sleep(0.8)

    # 3) 重拍 moon_017 与 jupiter 分页稳定帧（等待标题居中）
    w, h = screen_wh(dev)

    def pager_next(title: str) -> bool:
        for _ in range(4):
            dev.swipe(int(w * 0.86), int(h * 0.36), int(w * 0.14), int(h * 0.36), 350)
            xml_, _ = wait_text(dev, title, timeout=6)
            if xml_ is not None:
                wait_title_centered(dev, title, timeout=6)
                return True
            time.sleep(0.8)
        return False

    if not pager_next("地球 珠穆朗玛峰"):
        ctx.failures.append("extras: 未切换到地球 珠穆朗玛峰")
    else:
        time.sleep(1.0)
        try:
            texts09 = [n["text"] for n in parse_nodes((BOUNDS_DIR / "09_alert_detail_multi.xml").read_text(encoding="utf-8")) if n["text"]]
            ma = ctx.scenario.setdefault("scenarios", {}).setdefault("multi_alert", {})
            ma["active_alert_titles_observed"] = [t for t in ("强紫外线风险", "严寒风险") if t in texts09]
            ma["persistent_alert_titles_observed"] = [t for t in ("高海拔环境提示",) if t in texts09]
            ma["evidence"] = "uiautomator 节点文本（首页轮播 07/08 与详情 Sheet 09）+ alert_carousel 标签"
        except OSError:
            pass
        if not pager_next("月球 第谷撞击坑"):
            ctx.failures.append("extras: 未切换到月球 第谷撞击坑")
        else:
            time.sleep(1.6)
            capture(dev, ctx, "10_home_moon_persistent_only",
                    expected_texts=["月球 第谷撞击坑", "预警提示", "强辐射风险"],
                    forbidden_tags=["alert_carousel"], settle=0.8)
            nodes = parse_nodes(dev.dump_ui())
            card = find_node(nodes, text="强辐射风险")
            if card is None:
                ctx.failures.append("extras: 未找到 强辐射风险")
            else:
                dev.tap(*node_center(card))
                xml, _ = wait_desc(dev, "关闭预警提示", timeout=10)
                if xml is None:
                    ctx.failures.append("extras: 纯常驻预警详情未打开")
                else:
                    time.sleep(0.8)
                    capture(dev, ctx, "11_alert_detail_persistent",
                            expected_texts=["预警提示", "环境提示", "强辐射风险", "无大气环境提示"], settle=0.8)
                    nodes = parse_nodes(dev.dump_ui())
                    if find_node(nodes, text="预警与风险") is not None:
                        ctx.failures.append("extras: 纯常驻预警详情不应出现 预警与风险 分组")
                    texts11 = [n["text"] for n in nodes if n["text"]]
                    po = ctx.scenario.setdefault("scenarios", {}).setdefault("persistent_only", {})
                    po["persistent_alert_titles_observed"] = [t for t in ("强辐射风险", "无大气环境提示") if t in texts11]
                    po["home_card_titles_observed"] = ["强辐射风险"]
                    po["evidence"] = "uiautomator 节点文本：首页轻量卡 10（无 alert_carousel）+ 详情 Sheet 11 环境提示组"
                    close = find_node(nodes, desc="关闭预警提示")
                    if close is not None:
                        dev.tap(*node_center(close))
                    wait_gone(dev, "关闭预警提示")
                    time.sleep(0.7)
            if not pager_next("木星 赤道带"):
                ctx.failures.append("extras: 未切换到木星 赤道带")
            else:
                time.sleep(1.5)
                capture(dev, ctx, "12_home_jupiter", expected_texts=["木星 赤道带", "预报"], settle=0.7)


# ---------------- Stage: probe（单独调试无障碍节点探针） ----------------

def stage_probe(dev: Device, ctx: CaptureContext) -> None:
    print("=== stage probe ===", flush=True)
    dev.pm_clear()
    dev.shell("logcat -c")
    inst = dev.shell(
        f"am instrument -w -e class com.xinghou.weather.AccessibilityProbeTest {TEST_PACKAGE}/androidx.test.runner.AndroidJUnitRunner",
        timeout=120,
    )
    probe_log = dev.shell("logcat -d", timeout=30)
    lines = [line for line in probe_log.splitlines() if "A11Y_PROBE" in line or "AccessibilityProbeTest" in line or "AssertionError" in line]
    (RAW / "talkback_probe_output.txt").write_text(inst + "\n--- logcat ---\n" + "\n".join(lines), encoding="utf-8")
    print(inst[-2000:], flush=True)
    print("\n".join(lines[:12]), flush=True)
    if "OK (" not in inst:
        ctx.failures.append("probe: 探针未通过，见 talkback_probe_output.txt")


# ---------------- Stage: followup（修复后定向补拍：27 恢复默认清提示、平板 200% 观测读数完整帧） ----------------

def stage_followup(dev: Device, ctx: CaptureContext) -> None:
    print("=== stage followup ===", flush=True)
    dev.reset_display()
    dev.set_time(epoch_ms(FIXED_TIME))
    dev.pm_clear()
    dev.launch()
    xml, _ = wait_home(dev)
    if xml is None:
        ctx.failures.append("followup: 首页未加载")
        return
    time.sleep(1.2)

    # 1) 管理页：删除到只剩 1 个 → 触发保底提示 → 恢复默认确认 → 断言提示消失并重拍 27
    nodes = parse_nodes(dev.dump_ui())
    manage_btn = find_node(nodes, tag="dock_manage")
    if manage_btn is None:
        ctx.failures.append("followup: 未找到 dock_manage")
    else:
        dev.tap(*node_center(manage_btn))
        xml, _ = wait_text(dev, "目的地管理", timeout=10)
        if xml is None:
            ctx.failures.append("followup: 管理页未打开")
        else:
            time.sleep(1.4)
            for expected_count, body_id in ((3, "earth_everest"), (2, "moon_017"), (1, "jupiter_044")):
                deleted = False
                for _ in range(3):
                    nodes = parse_nodes(dev.dump_ui())
                    card = find_node(nodes, tag=f"manage_card_{body_id}")
                    if card is None or not card["bounds"]:
                        time.sleep(0.6)
                        continue
                    l, t, r, b = card["bounds"]
                    cy = (t + b) // 2
                    dev.swipe(r - 80, cy, r - 300, cy, 600)
                    time.sleep(1.0)
                    nodes = parse_nodes(dev.dump_ui())
                    delete_btn = find_node(nodes, tag=f"manage_delete_{body_id}")
                    if delete_btn is None or not delete_btn["bounds"]:
                        time.sleep(0.5)
                        continue
                    dev.tap(*node_center(delete_btn))
                    xml, _ = wait_text(dev, f"已添加 {expected_count} / 10", timeout=8)
                    if xml is not None:
                        deleted = True
                        break
                if not deleted:
                    ctx.failures.append(f"followup: 删除 {body_id} 未成功到 {expected_count} 个")
                time.sleep(0.8)
            nodes = parse_nodes(dev.dump_ui())
            card = find_node(nodes, tag="manage_card_mars_029")
            if card is not None and card["bounds"]:
                l, t, r, b = card["bounds"]
                cy = (t + b) // 2
                dev.swipe(r - 80, cy, r - 340, cy, 700)
                wait_text(dev, "至少保留 1 个目的地", timeout=6)
                time.sleep(0.5)
            nodes = parse_nodes(dev.dump_ui())
            reset_btn = find_node(nodes, desc="恢复默认列表")
            if reset_btn is None:
                ctx.failures.append("followup: 未找到 恢复默认列表")
            else:
                dev.tap(*node_center(reset_btn))
                xml, _ = wait_desc(dev, "确认恢复默认", timeout=8)
                if xml is None:
                    ctx.failures.append("followup: 恢复默认确认面板未打开")
                else:
                    time.sleep(0.6)
                    nodes = parse_nodes(dev.dump_ui())
                    confirm = find_node(nodes, desc="确认恢复默认")
                    if confirm is not None:
                        dev.tap(*node_center(confirm))
                    xml2, _ = wait_text(dev, "已添加 4 / 10", timeout=8)
                    if xml2 is None:
                        ctx.failures.append("followup: 恢复默认后未回到 4 / 10")
                    time.sleep(1.2)
                    capture(dev, ctx, "27_manage_reset_done", expected_texts=["已添加 4 / 10"], settle=0.8)
                    nodes = parse_nodes(dev.dump_ui())
                    if find_node(nodes, text="至少保留 1 个目的地", contains=True) is not None:
                        ctx.failures.append("followup: 恢复默认后仍残留「至少保留 1 个目的地」提示")
                    back = find_node(nodes, desc="返回")
                    if back is not None:
                        dev.tap(*node_center(back))
                    wait_home(dev)
                    time.sleep(0.8)

    # 2) 平板 200%：滚动到观测读数完整可见后补拍
    dev.apply_display("1680x2520", 320, 2.0)
    dev.pm_clear()
    dev.launch()
    xml, _ = wait_home(dev)
    if xml is None:
        ctx.failures.append("followup: 平板 200% 首页未加载")
    else:
        time.sleep(1.2)
        w, h = screen_wh(dev)
        for _ in range(10):
            nodes = parse_nodes(dev.dump_ui())
            node = find_node(nodes, text="05:38 / 18:22", contains=True)
            if node is not None and node["bounds"] and node["bounds"][1] > h * 0.25 and node["bounds"][3] <= h * 0.86:
                break
            scroll_down(dev, 0.22)
            time.sleep(0.5)
        time.sleep(0.6)
        capture(dev, ctx, "79b_home_tablet_200_observatory",
                expected_texts=["05:38 / 18:22", "7.40 hPa", "辐射与紫外线"], settle=0.8)
    dev.reset_display()


# ---------------- Stage: life（生活建议三日差异化修复后重拍受影响截图） ----------------

LIFE_TARGETS = [
    {"key": "393", "size": None, "density": 440, "font": 1.0, "name": "17_life_advice_sheet", "everest": False},
    {"key": "393_everest", "size": None, "density": 440, "font": 1.0, "name": "17b_life_advice_sheet_everest", "everest": True},
    {"key": "320", "size": None, "density": 540, "font": 1.0, "name": "52_life_advice_320", "everest": False},
    {"key": "320_200", "size": None, "density": 540, "font": 2.0, "name": "58_life_advice_320_200", "everest": False},
    {"key": "393_200", "size": None, "density": 440, "font": 2.0, "name": "64_life_advice_393_200", "everest": False},
    {"key": "393_150", "size": None, "density": 440, "font": 1.5, "name": "72_life_advice_393_150", "everest": False},
]


def stage_life(dev: Device, ctx: CaptureContext) -> None:
    print("=== stage life ===", flush=True)
    dev.set_time(epoch_ms(FIXED_TIME))
    for target in LIFE_TARGETS:
        dev.apply_display(target["size"], target["density"], target["font"])
        dev.pm_clear()
        dev.launch()
        xml, _ = wait_home(dev)
        if xml is None:
            ctx.failures.append(f"life {target['key']}: 首页未加载")
            continue
        time.sleep(1.2)
        if target["everest"]:
            nodes = parse_nodes(dev.dump_ui())
            indicator = find_node(nodes, tag="dock_indicator")
            if indicator is None:
                ctx.failures.append("life everest: 未找到 dock_indicator")
                continue
            dev.tap(*node_center(indicator))
            xml, _ = wait_text(dev, "地球 珠穆朗玛峰", timeout=10)
            if xml is None:
                ctx.failures.append("life everest: 未切换到地球 珠穆朗玛峰")
                continue
            wait_title_centered(dev, "地球 珠穆朗玛峰", timeout=6)
            time.sleep(1.0)
        tile = scroll_until_tag(dev, "advice_tile_0")
        if tile is None:
            ctx.failures.append(f"life {target['key']}: 未找到 advice_tile_0")
            continue
        dev.tap(*node_center(tile))
        xml, _ = wait_desc(dev, "关闭生活建议", timeout=10)
        if xml is None:
            ctx.failures.append(f"life {target['key']}: 生活建议 Sheet 未打开")
            continue
        time.sleep(0.9)
        capture(dev, ctx, target["name"], expected_texts=["生活建议"],
                expected_tags=["life_day_col_0", "life_day_col_1", "life_day_col_2"], settle=0.8)
        nodes = parse_nodes(dev.dump_ui())
        labels = [n["text"] for n in find_all(nodes, tag_prefix="life_day_advice_") if n["text"]]
        if len(labels) < 3:
            # 大字号下标签区在首屏下方：在 Sheet 内向上滚动后读取
            w_, h_ = screen_wh(dev)
            for _ in range(3):
                dev.swipe(w_ // 2, int(h_ * 0.78), w_ // 2, int(h_ * 0.38), 400)
                time.sleep(0.6)
                nodes = parse_nodes(dev.dump_ui())
                labels = [n["text"] for n in find_all(nodes, tag_prefix="life_day_advice_") if n["text"]]
                if len(labels) >= 3:
                    break
        ctx.scenario.setdefault("life_advice_sheet", {})[f"{target['key']}_day_labels"] = labels
        if len(labels) < 3:
            ctx.failures.append(f"life {target['key']}: 三日标签缺失 {labels}")
        dev.key("KEYCODE_BACK")
        if not wait_gone(dev, "关闭生活建议", timeout=6):
            nodes = parse_nodes(dev.dump_ui())
            close = find_node(nodes, desc="关闭生活建议")
            if close is not None:
                dev.tap(*node_center(close))
            wait_gone(dev, "关闭生活建议", timeout=4)
        time.sleep(0.6)
    dev.reset_display()


# ---------------- main ----------------

def archive(raw: pathlib.Path, target: pathlib.Path) -> None:
    if target.exists():
        shutil.rmtree(target)
    target.mkdir(parents=True, exist_ok=True)
    for item in raw.iterdir():
        if item.is_file() and item.name in ("emulator.log", "captures_manifest.json"):
            continue
        if item.is_dir() and item.name == "bounds":
            shutil.copytree(item, target / "bounds")
        elif item.is_dir() and item.name == "frames":
            shutil.copytree(item, target / "frames")
        elif item.is_dir() and item.name == "perf":
            shutil.copytree(item, target / "perf")
        else:
            shutil.copy2(item, target / item.name)
    print(f"[archive] copied {raw} -> {target}", flush=True)


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description="星候 C13 实机验收采集")
    parser.add_argument("--only", type=str, default="", help="逗号分隔阶段: default,life,extras,forms,daynight,frames,perf,lowend,monkey,talkback")
    parser.add_argument("--form-keys", type=str, default="", help="仅运行指定多形态 form key（逗号分隔，如 320_200,tablet_200）")
    parser.add_argument("--form-pages", type=str, default="", help="仅运行指定页面（逗号分隔，如 home,15day,life,manage,add,settings,credits,home_bottom）")
    parser.add_argument("--archive-dir", type=str, default="", help="将 build/c13_raw 归档复制到指定目录")
    args = parser.parse_args(argv)
    stages = [s.strip() for s in args.only.split(",") if s.strip()] or [
        "default", "life", "extras", "forms", "daynight", "frames", "perf", "lowend", "monkey", "talkback",
    ]
    RAW.mkdir(parents=True, exist_ok=True)
    BOUNDS_DIR.mkdir(parents=True, exist_ok=True)
    FRAMES_DIR.mkdir(parents=True, exist_ok=True)
    PERF_DIR.mkdir(parents=True, exist_ok=True)

    session = EmulatorSession()
    dev = Device()
    ctx = CaptureContext()
    if args.only:
        ctx.load_existing()
    if args.form_keys:
        ctx.form_keys = {k.strip() for k in args.form_keys.split(",") if k.strip()}
    if args.form_pages:
        ctx.form_pages = {p.strip() for p in args.form_pages.split(",") if p.strip()}
    started = time.time()
    exit_code = 0
    cleanup_info = {}
    try:
        session.start()
        dev.root()
        dev.snapshot_settings()
        dev.prepare()
        dev.install()
        runners = {
            "default": stage_default,
            "life": stage_life,
            "extras": stage_extras,
            "followup": stage_followup,
            "probe": stage_probe,
            "forms": stage_forms,
            "daynight": stage_daynight,
            "frames": stage_frames,
            "perf": stage_perf,
            "lowend": stage_lowend,
            "monkey": stage_monkey,
            "talkback": stage_talkback,
        }
        for stage in stages:
            if stage not in runners:
                raise ValueError(f"未知阶段: {stage}")
            runners[stage](dev, ctx)
            ctx.save()
        dev.restore_settings()
    except Exception as exc:  # noqa: BLE001
        ctx.failures.append(f"脚本异常: {exc!r}")
        print(f"[error] {exc!r}", flush=True)
        try:
            dev.restore_settings()
        except Exception:  # noqa: BLE001
            pass
    finally:
        cleanup_info = session.stop()
        if cleanup_info.get("qemu_remaining"):
            ctx.failures.append(f"清理后仍有 qemu 进程: {cleanup_info['qemu_remaining']}")
        env = ctx.scenario.setdefault("capture_environment", {})
        history = env.get("stage_runs", [])
        if not isinstance(history, list):
            history = []
        history.append({
            "stages": stages,
            "failures": list(ctx.failures),
            "seconds": round(time.time() - started, 1),
            "cleanup": cleanup_info,
        })
        env.update({
            "avd": AVD,
            "emulator_args": "-avd xinghou_test -no-window -no-audio -no-boot-anim -gpu host -no-snapshot -memory 2048",
            "api_level": "35",
            "device_time_fixed": "2026-12-26T12:00:00+08:00",
            "timezone": "Asia/Shanghai",
            "fake_data": False,
            "cleanup": cleanup_info,
            "stages": stages,
            "stage_runs": history,
            "total_seconds": round(time.time() - started, 1),
        })
        ctx.save()
        if args.archive_dir:
            archive(RAW, ROOT / args.archive_dir)

    print("=" * 72, flush=True)
    print(f"截图 {len(ctx.captures)} 张，几何/文本检查 {len(ctx.metrics)} 项（失败 {sum(1 for m in ctx.metrics if not m['pass'])}）", flush=True)
    print(f"清理: {cleanup_info}", flush=True)
    if ctx.failures:
        print(f"采集存在 {len(ctx.failures)} 项失败：", flush=True)
        for f in ctx.failures:
            print("  - " + f, flush=True)
        exit_code = 1
    else:
        print("全部阶段通过。", flush=True)
    return exit_code


if __name__ == "__main__":
    sys.exit(main())
