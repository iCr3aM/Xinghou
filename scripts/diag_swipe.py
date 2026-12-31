# -*- coding: utf-8 -*-
"""一次性诊断：横滑中间帧验证 fullBleed 场景与跟手背景合成（不入库）。"""
import sys
import time
import pathlib

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from capture_c13_acceptance import (  # noqa: E402
    Device, EmulatorSession, capture, find_node, parse_nodes, wait_home,
)
import capture_c13_acceptance as cap  # noqa: E402

session = EmulatorSession()
dev = Device()
ctx = cap.CaptureContext()
try:
    session.start()
    dev.root()
    dev.prepare()
    dev.install()
    dev.pm_clear()
    dev.launch()
    if wait_home(dev, timeout=20) is None:
        raise SystemExit("home not loaded")
    time.sleep(1.0)
    # 慢速横滑到中途截帧（从火星滑向相邻目的地）
    dev.swipe(900, 1400, 400, 1400, 900)
    time.sleep(0.25)
    capture(dev, ctx, "swipe_mid_fullbleed", expected_texts=[], settle=0.0)
    time.sleep(1.2)
    dev.swipe(900, 1400, 400, 1400, 900)
    time.sleep(0.25)
    capture(dev, ctx, "swipe_mid2_fullbleed", expected_texts=[], settle=0.0)
    time.sleep(1.2)
    # 回滑再截一帧
    dev.swipe(300, 1400, 800, 1400, 900)
    time.sleep(0.25)
    capture(dev, ctx, "swipe_back_fullbleed", expected_texts=[], settle=0.0)
finally:
    session.stop()
