#!/usr/bin/env python3
"""星候 v4.1 新卡（批次 B/C/D）最小化实机采集工具。

职责（遵循「实机采集默认最小化」口径，不跑全量矩阵）：
1. 冷启动模拟器（-avd xinghou_test -no-window -gpu host -no-snapshot），安装最新 debug APK，
   固定系统时钟，全程真实目录与引擎数据操作，无 UI 注入假数据。
2. 对每张新卡执行：pm_clear → 添加页搜索（截图搜索结果）→ 点「添加」胶囊 → 等待直达首页 →
   截图首页渲染（英雄区标题/条件/温度真实可见）。
3. 结束时恢复设备设置并确认无 qemu 残留；输出 PNG + bounds XML 到 build/new_cards_raw/。

用法：
    python scripts/capture_new_cards.py                 # 全部新卡
    python scripts/capture_new_cards.py --only bennu,comet_67p
    python scripts/capture_new_cards.py --archive-dir docs/screenshots/new_cards_20261231
"""
from __future__ import annotations

import argparse
import pathlib
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from capture_c13_acceptance import (  # noqa: E402
    CaptureContext,
    Device,
    EmulatorSession,
    RAW,
    capture,
    find_node,
    node_center,
    parse_nodes,
    search_on_add_page,
    wait_home,
    wait_text,
)

# (卡片 id, 搜索词, 首页英雄区应有文本) —— 搜索词使用目录别名，确保命中唯一卡
NEW_CARDS = [
    # 批次 B：第一梯队特殊天体
    ("bennu", "贝努", "贝努"),
    ("comet_67p", "67P", "67P 彗星"),
    ("charon", "冥卫一", "冥卫一"),
    ("mimas", "土卫一", "土卫一"),
    ("miranda", "天卫五", "天卫五"),
    ("star_sirius_b", "天狼星B", "天狼星B"),
    ("star_luhman_16b", "Luhman", "鲁赫曼16B"),
    ("vela_pulsar", "船帆座脉冲星", "船帆座脉冲星"),
    ("jwst_l2", "韦布", "韦布望远镜"),
    # 批次 C：系外行星
    ("trappist_1b", "TRAPPIST-1b", "TRAPPIST-1b"),
    ("trappist_1c", "TRAPPIST-1c", "TRAPPIST-1c"),
    ("trappist_1d", "TRAPPIST-1d", "TRAPPIST-1d"),
    ("trappist_1f", "TRAPPIST-1f", "TRAPPIST-1f"),
    ("trappist_1g", "TRAPPIST-1g", "TRAPPIST-1g"),
    ("trappist_1h", "TRAPPIST-1h", "TRAPPIST-1h"),
    ("lhs_3844b", "LHS 3844b", "LHS 3844b"),
    ("kepler_10b", "开普勒-10b", "开普勒-10b"),
    ("wasp_121b", "WASP-121b", "WASP-121b"),
    ("kepler_16b", "开普勒-16b", "开普勒-16b"),
    ("toi_700_d", "TOI-700 d", "TOI-700 d"),
    ("ross_128b", "Ross 128b", "Ross 128b"),
]

# 批次 D：人造天体
PROBE_CARDS = [
    ("voyager_1", "旅行者1号", "旅行者 1 号"),
    ("voyager_2", "旅行者2号", "旅行者 2 号"),
    ("pioneer_10", "先驱者10号", "先驱者 10 号"),
    ("pioneer_11", "先驱者11号", "先驱者 11 号"),
]


def capture_card(dev: Device, ctx: CaptureContext, cid: str, query: str, hero_text: str) -> None:
    """单卡全链路：清空 → 首页 → 添加页搜索 → 添加 → 首页渲染截图。"""
    dev.pm_clear()
    dev.launch()
    if wait_home(dev, timeout=20) is None:
        ctx.failures.append(f"{cid}: 首页未加载")
        return
    time.sleep(0.8)
    nodes = parse_nodes(dev.dump_ui())
    add_btn = find_node(nodes, tag="dock_add")
    if add_btn is None:
        ctx.failures.append(f"{cid}: 未找到 dock_add")
        return
    dev.tap(*node_center(add_btn))
    if wait_text(dev, "推荐目的地", timeout=10) is None:
        ctx.failures.append(f"{cid}: 添加页未打开")
        return
    time.sleep(0.8)
    # 搜索结果截图（真实别名检索）
    before = len(ctx.failures)
    search_on_add_page(dev, ctx, f"nc_{cid}_search", query, [hero_text, "搜索结果"])
    if len(ctx.failures) != before:
        return
    # 点目标卡的「添加 …」胶囊：搜索可能并列命中多张卡（如 LHS 1140b/LHS 3844b），
    # 必须按 hero_text 精确选胶囊，不能取第一个。
    nodes = parse_nodes(dev.dump_ui())
    addable = [n for n in nodes if n["desc"].startswith("添加 ")]
    target = next((n for n in addable if n["desc"] == f"添加 {hero_text}"), None)
    if target is None:
        ctx.failures.append(f"{cid}: 未找到目标胶囊（实际 {sorted(n['desc'] for n in addable)}）")
        return
    dev.tap(*node_center(target))
    if wait_home(dev, timeout=12) is None:
        ctx.failures.append(f"{cid}: 添加后未直达首页")
        return
    time.sleep(1.2)
    nodes = parse_nodes(dev.dump_ui())
    hero = find_node(nodes, text=hero_text, contains=True)
    if hero is None:
        ctx.failures.append(f"{cid}: 首页英雄区未出现 {hero_text}")
        return
    capture(dev, ctx, f"nc_{cid}_home", expected_texts=[hero_text, "预报"], settle=0.8)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="新卡最小化实机采集")
    parser.add_argument("--only", type=str, default="", help="逗号分隔卡片 id，默认全部")
    parser.add_argument("--archive-dir", type=str, default="", help="归档复制目录")
    args = parser.parse_args(argv)

    cards = list(NEW_CARDS) + list(PROBE_CARDS)
    if args.only:
        wanted = {s.strip() for s in args.only.split(",") if s.strip()}
        cards = [c for c in cards if c[0] in wanted]

    RAW.mkdir(parents=True, exist_ok=True)
    session = EmulatorSession()
    dev = Device()
    ctx = CaptureContext()
    started = time.time()
    try:
        session.start()
        dev.root()
        dev.snapshot_settings()
        dev.prepare()
        dev.install()
        from capture_c13_acceptance import enable_test_ime
        enable_test_ime(dev)
        for (cid, query, hero) in cards:
            print(f"=== card {cid} (query={query}) ===", flush=True)
            capture_card(dev, ctx, cid, query, hero)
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
        cleanup = session.stop()
        ctx.scenario["new_cards_capture"] = {
            "cards": [c[0] for c in cards],
            "seconds": round(time.time() - started, 1),
            "cleanup": cleanup,
            "fake_data": False,
        }
        ctx.save()
        if args.archive_dir:
            from capture_c13_acceptance import archive
            archive(RAW, pathlib.Path(args.archive_dir))

    print("=" * 72, flush=True)
    print(f"截图 {len(ctx.captures)} 张，失败 {len(ctx.failures)} 项", flush=True)
    for f in ctx.failures:
        print("  - " + f, flush=True)
    return 1 if ctx.failures else 0


if __name__ == "__main__":
    raise SystemExit(main())
