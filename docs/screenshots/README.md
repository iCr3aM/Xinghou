# 实机验收截图

> **当前专项（2026-12-31）**：`new_cards_20261231/` 为批次 B/C/D 新卡（特殊天体 10 + 系外行星 12 + 人造天体 4）最小化实机采集——每卡搜索结果与添加后首页渲染共 50 张 PNG + bounds，工具 `scripts/capture_new_cards.py`（真实目录与引擎数据，无假填充）。同日含场景-内容一体过渡验证 `seam_jupiter/seam_earth` 与 15 日左列裁剪验证 `seam_15day_open/scrolled`（存 `build/c13_raw/` 后归档于同目录）。
>
> **保留目录**：C13 全量验收矩阵 `c13_20261225/`（77 张 PNG + bounds + 连续帧 + 性能/低端/Monkey/TalkBack 证据，`audit_v10` 守卫锁定）为全量历史基线；v3.6 回归矩阵 `v36_20261226/` 为 UI/交互样式基线。其余历史批次截图（v310–v323、v37/v38、20261230/20261231 回归组）已于 2026-12-31 清理，样式取证以 C13 与 v36 为准；更早截图在 `docs/archive/screenshots_v33_20261225/`、`docs/archive/screenshots_legacy_20261225/` 与 `docs/archive/screenshots_legacy_20261223/`。小米天气参考与说明见 [docs/ui_reference](../ui_reference/)，概念稿说明见 [docs/ui_concept](../ui_concept/README.md)。现行交接见 [docs/19](../19_v35_工作流切换交接文档.md)，唯一待办与台账见 [docs/14](../14_v10_全量交叉审计与下一步待办.md)，归档索引见 [docs/archive/README.md](../archive/README.md)。

## new_cards_20261231（批次 B/C/D 新卡验证）

- 设备：AVD `xinghou_test`（API 35，1080×2340），`-gpu host -no-snapshot`；每卡 `pm clear` 冷启后经添加页真实搜索 → 点击目标「添加」胶囊 → 等待直达首页截图。
- 覆盖：批次 B（贝努、67P、冥卫一、土卫一、天卫五、天狼星 B、鲁赫曼16B、船帆座脉冲星、韦布望远镜）、批次 C（TRAPPIST-1b/c/d/f/g/h、LHS 3844b、开普勒-10b、WASP-121b、开普勒-16b、TOI-700 d、Ross 128b）、批次 D（旅行者 1/2、先驱者 10/11）。
- 命名：`nc_<id>_search.png`（添加页搜索结果）与 `nc_<id>_home.png`（首页渲染）；`bounds/nc_*.xml` 为同名节点树。
- 已知口径：搜索并列命中时按目标卡胶囊精确添加（LHS 1140b/LHS 3844b 案例）。

## v3.6 回归矩阵 `v36_20261226/`（UI/交互样式基线）

- 15 张 PNG + `report.json`：珠峰首页多条预警轮播、预警详情分组、逐时末端、15 日 Sheet（无图例/风速基线一致）、环境折算、生活建议、月球常驻、393dp+200% 三日列与管理页等。
- 关键取证与性能实测（地点切换 P50 17–19ms、janky <6%）见 `report.json` 与 [docs/14](../14_v10_全量交叉审计与下一步待办.md) v3.6 节。

## C13 全量验收矩阵 `c13_20261225/`（守卫锁定基线）

- 采集：AVD `xinghou_test` API 35，固定时钟 `2026-12-26 12:00 +08:00`，昼夜三态 12:00/19:00/23:00；真实离线数据，不向 UI 填充假数据；脚本 `scripts/capture_c13_acceptance.py`。
- 77 张 PNG 矩阵 + 77 份 bounds + 连续帧 25 张（`frames_manifest.json`）+ `metrics_results.json`（85 项几何检查全 PASS）+ 性能（冷启动中位 597ms；home_scroll P50 17ms janky 0.61%，明细 `perf/perf_results.json`）与低端降档（`perf/lowend.json`）/Monkey（`perf/monkey.json`）/TalkBack（`talkback_traversal.json`）证据。
- 矩阵明细与已知保留 Minor 见 `captures_manifest.json`、`scenario_manifest.json` 与 [docs/14](../14_v10_全量交叉审计与下一步待办.md) C13 节。

## 历史截图归档（docs/archive/）

- `screenshots_v33_20261225/`：v3.3 静态矩阵 23 张。
- `screenshots_legacy_20261225/`：2026-12-25 之前 6 个截图目录整体归档。
- `screenshots_legacy_20261223/`：更早的 2026-12-23 截图。
