# 实机验收截图

> **保留口径（2027-01-01 重采）**：历史截图仅保留必要 UI 页面，且**只截普通字号（font_scale 1.0），不再采集 150%/200% 无障碍字号变体**。当前基线为 `v36_20261226/` 下 3 张 PNG + `report.json`（AVD `xinghou_test`，真实离线数据，无假填充），采集脚本 `scripts/capture_baseline.py`（可随时重采）。其余历史截图（C13 全量矩阵 77 张 + bounds/连续帧/性能/TalkBack 证据、批次 B/C/D 新卡 50 张、v33 与 legacy 归档约 68M）已于 2027-01-01 移除；其取证数字仍保留于 [docs/24 当前待办](../24_当前待办与验证基线.md) 台账历史记录。

## 当前基线 `v36_20261226/`（2027-01-01 重采）

- `01_home_default.png`：目的地页面（默认火星耶泽罗，GLES 场景）。
- `10_home_moon.png`：目的地页面（月球页，横向翻页）。
- `12_manage_default.png`：目的地管理页面。
- `report.json`：采集清单与校验记录（设备/字号/版本/断言）。

## 历史批次（已移除）

- `c13_20261225/`（C13 全量验收矩阵：77 张 PNG（不向 UI 填充假数据）+ 77 bounds + 25 连续帧（`frames_manifest.json`）+ `metrics_results.json`（85 项几何检查全 PASS）+ `perf/perf_results.json`（冷启动中位 597ms；home_scroll P50 17ms janky 0.61%）/低端降档/Monkey/`talkback_traversal.json`（54 步遍历）与 `talkback_probe_output.txt`、`scene_paths_log.txt`、`captures_manifest.json`、`scenario_manifest.json`）、`new_cards_20261231/`（批次 B/C/D 新卡 50 张 + bounds）、`docs/archive/screenshots_v33_20261225/`、`docs/archive/screenshots_legacy_20261225/`、`docs/archive/screenshots_legacy_20261223/`——2027-01-01 清理移除，不再作为物证留存；相关验证数字见各历史台账记录。
- 小米天气参考与说明见 [docs/ui_reference](../ui_reference/README.md)，概念稿说明见 [docs/ui_concept](../ui_concept/README.md)；全量矩阵采集脚本 `scripts/capture_c13_acceptance.py` 保留（`--only/--form-keys/--form-pages` 聚焦模式）；唯一待办与台账见 [docs/24](../24_当前待办与验证基线.md)，现行交接见 [docs/25](../25_交接与现状.md)。
