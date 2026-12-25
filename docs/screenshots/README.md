# 模拟器验收截图

> **当前基线（2026-12-25，v3.3 + 批次 D/C4/C6/C8 采集矩阵）**：全部旧截图已归档到 `docs/archive/screenshots_legacy_20261225/`，本目录只保留最新实机矩阵 `v33_20261225/`。旧截图（v3.1、v3.0、B1/B2、审计现场）不再代表当前实现。后续重拍与 C13 验收顺序以 [docs/14 唯一待办台账](../14_v10_全量交叉审计与下一步待办.md) 和 [v3.4 至 C13 执行计划](../superpowers/plans/2026-12-25-v34-to-c13-execution-plan.md) 为准。

## 当前实机矩阵 `v33_20261225/`

采集环境：`xinghou_test` AVD（API 35，Pixel 5 形态，默认 1080×2340 @440dpi / 393dp），模拟器以 `-no-window -no-audio -no-boot-anim -gpu host -no-snapshot -memory 2048` 冷启动；应用为最新 `app-debug.apk`，`pm clear` 后实机操作并等待数据加载/动画结束后 `screencap`，不含假数据填充。

- `scene_paths_log.txt`：采集期间 `adb logcat -s XinghouScene`，记录到 `path=AGSL quality=HIGH`（火星 `MARS_TWILIGHT`/sky+veil、月球 `MOON_NIGHT`/sky、木星 `JUPITER_BANDS`/deck+veil），无 `shader=... unavailable`，说明 C8 分层着色器在 API 35 实机路径编译运行成功。
- `01_home_mars_top.png`：火星 耶泽罗撞击坑首页顶部（排版 2.0 的「预报 / 15 日预报」标题行、3 日区间轨、逐时曲线、底部 Dock）。
- `02_home_mars_scrolled.png`：首页滚动到逐时曲线与观测仪表（统一框架的日照/气压仪表与水平压力轨、天气现象、紫外线）。
- `03_home_mars_bottom.png`：首页底部（观测、6 项生活建议、居中「数据说明」唯一入口）。
- `04_15day_sheet.png` / `05_15day_sheet_scrolled.png`：15 日 Sheet 初始与滚动后（趋势带最高/最低图例独立成行不与曲线重叠、统一两行布局、今日轻高亮、日期/标签/条件/高低温不截断）。
- `06_life_advice_sheet.png`：生活建议 Sheet（统一头部、20dp 页边距、三日列左对齐、底部无重复「数据说明」入口）。
- `07_manage_destinations.png` / `08_manage_swipe_reveal.png`：目的地管理页与左滑中间态（左滑只露出红色「删除」按钮，未触发删除；4 个目的地仍在）。
- `09_add_destinations.png`：添加目的地页（胶囊统一最小高 72dp，第一行地点名、第二行所属位置，父天体不再重复）。
- `10_settings.png` / `11_credits_sheet.png`：设置页（单位与偏好 → 数据来源 2 行 → 完整署名与许可摘要行，动效「跟随设备设置」）与素材许可独立 Sheet。
- `12_home_moon_top.png` / `13_home_moon_scrolled.png`：月球 第谷撞击坑首页与滚动（设备时钟 20:51 对应逐时 19:00 / 现在 / 21:00；状态行最高 75° 最低 65° 与 3 日今天一致；月面写实地形与观测仪表）。
- `14_home_jupiter_top.png`：木星 赤道带首页（1 bar 多层云海、临边辉光与太阳散射，不再出现椭圆星球/低多边形观感）。
- `15_home_320dp.png`：320dp 窄屏首页（`wm density 540`，仍为 1080×2340 物理分辨率）。
- `16_add_320dp.png`：320dp 添加目的地页（2 列胶囊，双行内容完整）。
- `22_15day_320dp.png`：320dp 15 日 Sheet（两行与图例完整收口）。
- `23_manage_320dp.png`：320dp 管理页（单列整卡缩略图）。
- `17_home_font200.png`：200% 系统字号首页（`font_scale 2.0`；3 日标签单行收口，不折成两行）。
- `18_15day_font200.png`：200% 系统字号 15 日 Sheet（图例独立行，不遮挡趋势曲线）。
- `19_home_tablet_top.png` / `20_home_tablet_bottom.png`：840dp 平板首页顶部与滚动到底部（`wm size 1680x2520` + `wm density 320`）。
- `21_home_landscape.png`：横屏首页（`wm size 2340x1080` + `wm density 440`，Hero 32% 与宽屏内容居中）。

### 本轮截图触发并修复的细节

- 200% 字号下 3 日预报标签「今天/明天/周日」由两行折行改为 `RowTitle` 单行收口。
- 200% 字号下 15 日趋势带图例与曲线重叠改为图例独立行，曲线使用剩余高度。
- 添加目的地胶囊第一行去掉了父天体前缀（此前显示「火星 耶泽罗撞击坑」且第二行再写「火星」），现为「耶泽罗撞击坑 / 火星」。
- 上述修复已重新构建 APK 并重拍全部截图。

### 采集说明与限制

- 使用 `-gpu swiftshader_indirect` 软件渲染时帧耗时超过阈值，`SceneQualitySelector` 约 10 秒内会依次降到 `MEDIUM/LOW/STATIC`，因此本次统一改用 `-gpu host` 并确认日志保持 `AGSL quality=HIGH`。
- 本轮为静态截图验收：未录制跟手分页/24h 滚动的连续帧，未做逐场景 60fps 帧率与 TalkBack 全流程验证，统一由现行执行计划的 C13 收口任务（[docs/14](../14_v10_全量交叉审计与下一步待办.md) Task 16）承接；不伪造未采集的证据。

## 历史截图归档

- `docs/archive/screenshots_legacy_20261225/`：2026-12-25 之前的 6 个截图目录（`audit_20261223/`、`v3_final/`、`v3_work/`、`verify_20261224/`、`verify_20261224_current/`、`verify_20261224_scenes/`，共 80 个文件）已整体归档，仅作历史追溯，不再作为当前验收依据。
- 更早的 2026-12-23 截图在 `docs/archive/screenshots_legacy_20261223/`。
