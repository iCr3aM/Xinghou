# 实机验收截图

> **保留口径（2027-01-01 截图清理）**：历史截图仅保留必要 UI 页面——目的地页面（`01_home_everest.png`、`10_home_moon.png`）与目的地管理页面（`12_manage_393_200.png`、`13_manage_320_200.png`），及采集基线指标 `report.json`（地点切换 P50 17–19ms、janky <6% 等）。其余历史截图（C13 全量矩阵 77 张 PNG + bounds/连续帧/性能/TalkBack 证据、批次 B/C/D 新卡 50 张、v33 与 legacy 归档约 68M）已于 2027-01-01 移除；其取证数字与描述仍保留于 [docs/14](../14_v10_全量交叉审计与下一步待办.md) 台账与 [docs/19](../19_v35_工作流切换交接文档.md) 的历史记录中，采集脚本（`scripts/capture_c13_acceptance.py`、`scripts/capture_new_cards.py`）保留，可随时重新采集。

## v3.6 基线 `v36_20261226/`（保留）

- 采集：AVD `xinghou_test`（API 35，393dp 与 393dp+200% 字号），真实离线数据，无假填充。
- `01_home_everest.png` / `10_home_moon.png`：目的地页面（首页 Hero 与正文）。
- `12_manage_393_200.png` / `13_manage_320_200.png`：目的地管理页面。
- `report.json`：本轮验收指标取证。

## 历史批次（已移除）

- `c13_20261225/`（C13 全量验收矩阵：77 张 PNG（不向 UI 填充假数据）+ 77 bounds + 25 连续帧（`frames_manifest.json`）+ `metrics_results.json`（85 项几何检查全 PASS）+ `perf/perf_results.json`（冷启动中位 597ms；home_scroll P50 17ms janky 0.61%）/低端降档/Monkey/`talkback_traversal.json`（54 步遍历）与 `talkback_probe_output.txt`、`scene_paths_log.txt`、`captures_manifest.json`、`scenario_manifest.json`）、`new_cards_20261231/`（批次 B/C/D 新卡 50 张 + bounds）、`docs/archive/screenshots_v33_20261225/`、`docs/archive/screenshots_legacy_20261225/`、`docs/archive/screenshots_legacy_20261223/`——2027-01-01 清理移除，不再作为物证留存；相关验证数字见各历史台账记录。
- 小米天气参考与说明见 [docs/ui_reference](../ui_reference/README.md)，概念稿说明见 [docs/ui_concept](../ui_concept/README.md)；唯一待办与台账见 [docs/14](../14_v10_全量交叉审计与下一步待办.md)，现行交接见 [docs/19](../19_v35_工作流切换交接文档.md)。
