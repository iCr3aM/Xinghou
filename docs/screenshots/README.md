# 实机验收截图

> **最新专项验证（2026-12-31）**：v4.0 启动对齐与交叉审计回归 `20261231_startup_align/`（release 冷启动序列 0.55/0.95/1.40/2.00s、旋转横屏同 pid 无重建）与 `20261231_cross_audit_fix/`（横滑过渡 5 帧、下滑无残影、木星首页、珠峰页）；`20261230_swipe_transition/` 为横滑过渡修复前对照。更早的 v3.16 host-GPU 实机复测 `v316_20261227/`（程序化图集+噪声 LUT、多层 2.5D 雨雪远/近层穿字，珠峰大雪 HIGH/LOW、台风带中雨、玛瑙斯小雨、AGSL 回退共 5 张真实截图与性能记录，见 [v316_20261227/README.md](v316_20261227/README.md)）、v3.15 host-GPU 复测 `v315_20261227/`（GLES 默认后端、AGSL 回退对照、地球 3D 云预深度穿字、HD 189733b、K2-141b、珠峰高山 3D 层积云，共 9 张）与 v3.12 专项最小化实机验证 `v312_20261227/` 及更早目录保留为历史基线。
>
> **历史全量基线（2026-12-27）**：v3.10 收口矩阵 `v310_20261227/`（默认流程 + 多形态 + 昼夜三态 + 性能/低端/Monkey/TalkBack，见 [v310_20261227/README.md](v310_20261227/README.md)）为最新实机基线；v3.8 真实感与交互收口矩阵 `v38_20261226/`（默认流程 + 昼夜三态，见 [v38_20261226/README.md](v38_20261226/README.md)）为上一实机基线；v3.7 自研 GLES 渲染层矩阵 `v37_20261226/`（14 张 PNG + 清单，见 [v37_20261226/README.md](v37_20261226/README.md)）保留为 GLES 历史基线（v3.15 起 GLES 已提升默认后端，保留 `xinghou.agsl` 强制回退）；v3.6 回归矩阵 `v36_20261226/` 为 UI/交互历史基线；C13 全量矩阵 `c13_20261225/`（77 张 PNG + bounds + 连续帧 + 性能/低端/monkey/TalkBack 证据）保留在本目录作为全量历史基线；更早截图在 `docs/archive/screenshots_legacy_20261225/` 与 `docs/archive/screenshots_legacy_20261223/`。v3.10 审计与待办见 [docs/14](../14_v10_全量交叉审计与下一步待办.md)，交接见 [docs/19](../19_v35_工作流切换交接文档.md)。

## v3.8 收口矩阵 `v38_20261226/`

- 设备：AVD `xinghou_test`（API 35，1080×2340 @440dpi），参数 `-avd xinghou_test -no-window -no-audio -no-boot-anim -gpu host -no-snapshot -memory 2048`；真实离线目录与引擎数据，不填充假数据；脚本 `scripts/capture_c13_acceptance.py --only default,daynight --archive-dir docs/screenshots/v38_20261226`。
- 覆盖：默认流程（首页火星、15 日、生活建议、环境折算、管理页左滑删除/撤销/恢复默认、添加页搜索与 E1 直达首页、设置与许可）与昼夜三态 `45_home_everest_day/dusk/night`；明细与实测数字见 [v38_20261226/README.md](v38_20261226/README.md)。
- 口径同步：E1 搜索添加后直接落到首页并选中新目的地（截图 `36_add_after_add_home`）；D2 起许可页仅保留字体与数据来源，无公有领域折叠行时脚本记录移除状态；关闭任意 Sheet 后首页横滑分页恢复正常（`PagerSyncPolicy` 基线时序修复）。

## v3.6 回归矩阵 `v36_20261226/`

### 采集环境与口径

- 设备：AVD `xinghou_test`（API 35，Pixel 5 形态，默认 1080×2340 @440dpi / 393dp），参数 `-avd xinghou_test -no-window -no-audio -no-boot-anim -gpu host -no-snapshot -memory 2048`；每次测量前 `pm clear` 冷启。
- 数据来源：全程使用真实离线目录与引擎计算，不填充假数据。
- 15 张 PNG + `report.json`（节点 bounds 与文本断言）+ `05_fifteen.xml`（15 日列风速对齐取证）：

| 截图 | 覆盖内容 |
|---|---|
| `01_home_everest.png` | 珠峰首页：单条全宽预警卡（多条轮播统一卡宽 55–1025px、卡高 1043–1517px）、限时风险「已生效 / 至 HH:mm」、新雪山场景 |
| `02_home_everest_alert2.png` | 轮播第二张「严寒风险」：长期风险标签、仅「HH:mm 更新」、卡片等宽等高 |
| `03_alert_detail.png` | 预警详情 Sheet：预警与风险（限时 + 长期风险）与环境提示分组 |
| `04_hourly_end.png` | 逐时滑到最右：页面未切换、末列齐右、曲线延伸至左右视口边缘 |
| `05_fifteen.png` / `05_fifteen.xml` | 15 日 Sheet：无图例、无选中详情、全部列风速基线一致（y=2043px）、今日胶囊锚点 |
| `06_fifteen_end.png` | 15 日横滑到末端：末端列齐右、风速对齐、无半字 peek |
| `07_environment.png` | 环境折算 Sheet：仅输入框 + 实时换算，已移除重复静态当前值 |
| `08_advice_home.png` / `08b_advice_open_mid.png` / `09_advice_sheet.png` | 生活建议：新极简图标与循环微动效、点击打开 Sheet 期间图标不跳回静止位、三日列排版 |
| `10_home_moon.png` | 月球纯常驻入口：单卡全宽、仅「HH:mm 更新」 |
| `11_advice_393_200.png` | 393dp + 200%：生活建议三日列温度显式两行「高/低」、摘要均衡换行 |
| `12_manage_393_200.png` | 393dp + 200%：管理页头部 |
| `13_manage_320_200.png` | 320dp + 200%：管理页副标题「已添加 4 / 10」独立整行不换行 |

### 关键取证（`report.json`）

- 多条预警卡：`alert_card_earth:earth_uv:2026-12-26:WARN` 与 `alert_card_earth:earth_cold:long:NOTICE` 均为 `[55,1043][1025,1517]`；最后一张继续左滑后仍为「第 2 个目的地」（不泄漏切页）。
- 长期风险：`严寒风险` 标签「长期风险」，meta「12:09 更新」；限时 `强紫外线风险` meta「12:09 更新 / 已生效 / 至 18:09」。
- 逐时末端：连续 7 次左滑后仍为「第 2 个目的地」；末列 `11:00` bounds `[891,1333][984,1377]` 齐右；各列风速 top=1669 一致。
- 15 日：`fifteen_has_legend=false`、`fifteen_has_detail=false`、5 列风速 top 均为 2043。
- 环境折算：`env_has_static_rows=false`，输入默认当前值并实时换算。
- 管理页 320dp + 200%：标题 `[230,163][664,467]`、恢复默认 `[664,252][1012,378]`、副标题 `[68,508][562,616]` 单行。
- 无崩溃（crash buffer 无 xinghou）；场景路径 `AGSL quality=HIGH`（静止）/ `AGSL quality=LOW`（滑动暂停期），无 `unavailable`。

### 性能实测（新启 AVD，`pm clear` 冷启）

| 场景 | 帧数 | P50 | P90 | P95 | P99 | Janky |
|---|---|---|---|---|---|---|
| 冷启动 `am start -W`（3 次） | — | 598ms 中位（608/579/598） | — | — | — | — |
| 地点切换 第 1 次（正常 AVD） | 122 | 19ms | 31ms | 46ms | 85ms | 5.74% |
| 地点切换 返回（正常 AVD） | 125 | 17ms | 32ms | 48ms | 48ms | 2.40% |
| 地点切换 第 2 次（正常 AVD） | 128 | 19ms | 28ms | 32ms | 48ms | 1.56% |
| 地点切换 返回（正常 AVD） | 128 | 19ms | 32ms | 34ms | 46ms | 0.78% |
| 地点切换（限 2 逻辑核 + BelowNormal）第 1 次 | 34 | 133ms | 250ms | 400ms | 500ms | 58.82% |
| 地点切换（低端）返回 | 34 | 117ms | 200ms | 600ms | 650ms | 79.41% |
| 地点切换（低端）第 2 次 | 33 | 89ms | 300ms | 350ms | 350ms | 84.85% |

对比 v3.6 优化前基线：正常 AVD P50 20 / P90 48 / P95 65 / P99 150ms、janky 9.89%；低端 2 核 P50 450 / P90 950 / P95 1050 / P99 1600ms、janky 90.77%。冷启动与 C13 基线（597ms）持平。

## C13 全量验收矩阵（保留基线）

> **当前基线（2026-12-26，C13 全量验收矩阵 `c13_20261225/`）**：本目录只保留最新实机矩阵 `c13_20261225/`；旧 `v33_20261225/` 已迁入 `docs/archive/screenshots_v33_20261225/`，更早截图归档在 `docs/archive/screenshots_legacy_20261225/` 与 `docs/archive/screenshots_legacy_20261223/`。现行交接见 [docs/19](../19_v35_工作流切换交接文档.md)，唯一待办与台账见 [docs/14](../14_v10_全量交叉审计与下一步待办.md)，归档索引见 [docs/archive/README.md](../archive/README.md)。

### C13 采集环境与 77 张矩阵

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

## v3.10（2026-12-26）

H1–H8 代码与守卫已完成，离线全量验证通过；当前环境无连接实机，v3.10 实机截图矩阵（15 日一致性、珠峰第一视角、管理页卡片同步、生活建议图标、天体位置与低端质量档）地形全量删除后实机矩阵同步覆盖“无地表/仅天体与天气特效”新口径；待连机后运行 `python scripts/capture_c13_acceptance.py` 补采并归档至 `docs/screenshots/v310_20261226/`。
