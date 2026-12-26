# 实机验收截图

> **当前基线（2026-12-26，C13 全量验收矩阵 `c13_20261225/`）**：本目录只保留最新实机矩阵 `c13_20261225/`；旧 `v33_20261225/` 已迁入 `docs/archive/screenshots_v33_20261225/`，更早截图归档在 `docs/archive/screenshots_legacy_20261225/` 与 `docs/archive/screenshots_legacy_20261223/`。现行交接见 [docs/19](../19_v35_工作流切换交接文档.md)，唯一待办与台账见 [docs/14](../14_v10_全量交叉审计与下一步待办.md)，归档索引见 [docs/archive/README.md](../archive/README.md)。

## 当前实机矩阵 `c13_20261225/`

### 采集环境与口径

- 设备：AVD `xinghou_test`（API 35，Pixel 5 形态，默认 1080×2340 @440dpi / 393dp），参数 `-avd xinghou_test -no-window -no-audio -no-boot-anim -gpu host -no-snapshot -memory 2048`。
- 固定系统时钟：`2026-12-26 12:00 +08:00`（时区 `Asia/Shanghai`）；昼夜三态另取 12:00、19:00、23:00。
- 数据来源：全程使用真实离线目录与引擎计算，不向 UI 填充假数据。`scenario_manifest.json` 记录真实场景来源：
  - 多预警：`earth_everest`（地球 珠穆朗玛峰）在 12:00 自然产生「强紫外线风险」「严寒风险」两条活跃预警与常驻「高海拔环境提示」；
  - 纯常驻：`moon_017`（月球 第谷撞击坑）无活跃预警，常驻「强辐射风险」与「无大气环境提示」；
  - 默认：`mars_029`（火星 耶泽罗撞击坑）。
- 采集结束恢复 `wm size`、`wm density`、`font_scale`、系统时钟与无障碍设置，并确认无 qemu 残留。
- 采集脚本：`scripts/capture_c13_acceptance.py`（长期验收资产，需要 Python 3.12 与 Pillow），输出到 `build/c13_raw/` 后可归档到本目录：

```powershell
python scripts/capture_c13_acceptance.py
python scripts/capture_c13_acceptance.py --only default,forms
python scripts/capture_c13_acceptance.py --archive-dir docs/screenshots/c13_20261225
```

### 77 张 PNG 矩阵（同名 `bounds/*.xml` 共 77 份）

**默认 393dp 全流程（42 张）**

- 首页与预报：`01_home_mars_top`、`02_home_mars_mid`、`03_home_mars_bottom`、`04_15day_open`、`05_15day_scrolled_selected`、`12_home_jupiter`。
- 多预警与常驻：`07_home_everest_multi_alert`、`08_home_everest_alert_second_card`、`09_alert_detail_multi`、`10_home_moon_persistent_only`、`11_alert_detail_persistent`。
- 生活建议与环境折算：`16_life_advice_home`、`17_life_advice_sheet`、`17b_life_advice_sheet_everest`、`18_environment_entry`、`18b_environment_sheet_top`、`18c_environment_sheet_bottom`。
- 目的地管理：`20_manage_default`、`21_manage_swipe_open`、`22_manage_delete_undo`、`23_manage_undo_restored`、`24_manage_keep_one_blocked`、`25_manage_reset_confirm`、`26_manage_reset_cancel`、`27_manage_reset_done`。
- 添加目的地：`30_add_default`、`31_add_search_mars`、`32_add_search_sun`、`33_add_search_core`、`34_add_search_x1`、`35_add_search_coronae`、`35b_add_search_galactic_core`、`36_add_after_add_highlight`。
- 设置与许可：`40_settings`、`41_credits_required`、`41b_credits_public_collapsed`、`42_credits_expanded`、`43_credits_expanded_scrolled`、`44_settings_after_credits_close`。
- 昼夜三态：`45_home_everest_day`、`45_home_everest_dusk`、`45_home_everest_night`。

**多形态（35 张）**

- 320dp（`wm density 540`）：`50_home_320`、`51_15day_320`、`52_life_advice_320`、`53_manage_320`、`54_add_320`、`55_settings_320`。
- 320dp + 200%（`density 540` + `font_scale 2.0`）：`56_home_320_200`、`57_15day_320_200`、`58_life_advice_320_200`、`59_manage_320_200`、`60_add_320_200`、`61_settings_320_200`。
- 393dp + 200%：`62_home_393_200`、`63_15day_393_200`、`64_life_advice_393_200`、`65_manage_393_200`、`66_add_393_200`、`67_settings_credits_393_200`。
- 360dp（`density 480`）：`68_home_360`、`69_15day_360`。
- 393dp + 150%：`70_home_393_150`、`71_15day_393_150`、`72_life_advice_393_150`、`73_manage_393_150`。
- 平板 840dp（`wm size 1680x2520` + `wm density 320`）：`74_home_tablet`、`75_home_bottom_tablet`、`76_15day_tablet`、`77_manage_tablet`、`78_add_tablet`。
- 平板 + 200%：`79_home_tablet_200`、`79b_home_tablet_200_observatory`、`80_15day_tablet_200`。
- 横屏（`wm size 2340x1080` + `wm density 440`）：`81_home_landscape`、`82_15day_landscape`、`83_manage_landscape`。

### 清单与几何测量

- `captures_manifest.json`：77 项采集记录，含 `form_key`、`font_scale`、`wm_size`、`wm_density`、期望文本与节点标签。
- `scenario_manifest.json`：真实多预警、纯常驻、默认场景、环境折算 Sheet 文本、生活建议三日正文差异、昼夜三态与场景差异。
- `metrics_results.json`：85 项几何检查全部 PASS（`bottom-gap` 实测 16.00dp 命中 16±4dp；今日胶囊四向内边距 12dp；叶子文本重叠 0 失败）。

### 连续帧（`frames_manifest.json` 与 `frames/` 共 25 张）

- Pager 跟手：`pager_drag_25.png`、`pager_drag_50.png`、`pager_drag_75.png`、`pager_settled_everest.png`。
- 管理页左滑：`manage_swipe_40.png`（40.1% 展开中间帧，未触发删除）。
- 15 日横滑：`fifteen_day_drag_mid.png`（列间距 231px 恒定，共享曲线随列同偏移）。
- Sheet 打开：`sheet_open_00.png` 至 `sheet_open_07.png`（中间帧 openness 0.376/0.724）。
- Sheet 返回键退场：`sheet_back_00.png` 至 `sheet_back_09.png`（首帧 open → 中间帧 openness 0.215 → 末帧 closed）；`sheet_ref_home.png` 为首页参照帧。
- 减少动效：`animator_duration_scale=0` 时返回键关闭 486ms。

### 性能、降档、压力与无障碍

- `scene_paths_log.txt`：全程 `path=AGSL quality=HIGH`，无 `unavailable`。
- `perf/perf_results.json`：冷启动 5 次 TotalTime 641/596/597/615/587ms（中位数 597ms）；gfxinfo：home_scroll 655 帧 P50 17/P90 21/P95 22/P99 31 janky 0.61%；hourly_scroll 817 帧 17/18/18/18 0.0%；fifteen_day_scroll 1303 帧 19/21/22/23 0.15%；pager_switch 677 帧 32/36/44/48 1.62%；内存 PSS 106438KB→117250KB（+10.16%）。
- `perf/lowend.json`：qemu 限 2 核并降为 BelowNormal，档位依次 `AGSL MEDIUM → LOW → STATIC_PLATE`，测后恢复 affinity 与优先级。
- `perf/monkey.json`：seed 42，400 事件，无 FATAL/ANR，重启后可交互。
- `talkback_traversal.json`：TalkBack 绑定成功，54 步、19 个非空焦点、14 个屏幕，禁词 0，TalkBack 崩溃 0；轮播 `stateDescription` 实测「第 2 条，共 2 条」「第 1 条，共 2 条」，`instrument_ok=true`。
- `talkback_probe_output.txt`：`AccessibilityProbeTest` 定向实机输出（自启动 `MainActivity` 的真实无障碍节点探针，仅位于测试 APK）。

### 已知保留 Minor（非阻塞）

- `59_manage_320_200`：管理页 320dp+200% 标题与副标题换行。
- `64_life_advice_393_200`、`72_life_advice_393_150`：生活建议温度范围两行。
- `79_home_tablet_200`：平板 200% 观测读数在首屏底被 Dock 压边；`79b_home_tablet_200_observatory` 滚动后完整，四列数值顶对齐。
- `82_15day_landscape`：横屏 15 日首屏需纵向滚动。
- `07`/`08`：轮播 peek 卡片边缘半字。
- `52`/`58`：单字孤行。
- 15 日大字号列宽 140dp（规格 104dp 基础上为风速单行加宽，可见列数更少）。

以上均为可读换行或可滚动截断，不影响功能与可读性。

## 历史截图归档

- `docs/archive/screenshots_v33_20261225/`：v3.3 时期静态矩阵 23 张与 `scene_paths_log.txt`，已被 C13 矩阵 `c13_20261225/` 取代，仅作历史追溯。
- `docs/archive/screenshots_legacy_20261225/`：2026-12-25 之前的 6 个截图目录（`audit_20261223/`、`v3_final/`、`v3_work/`、`verify_20261224/`、`verify_20261224_current/`、`verify_20261224_scenes/`，共 80 个文件）已整体归档，仅作历史追溯。
- 更早的 2026-12-23 截图在 `docs/archive/screenshots_legacy_20261223/`。
