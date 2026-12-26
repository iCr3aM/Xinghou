# 星候 Android 原生行星天气 App 设计大纲（v1.0 离线版）

> 版本：v1.0（2026-12-23 重写，核对至当时代码实际功能；旧版方案见 [archive 索引](README.md)）
>
> **历史口径说明**：本文是 v1.0 详细方案底稿，其中 48% Hero、112dp 缩略图、旧模块/知识 feature、旧守卫数量与验证命令等描述已被 v3 观测台方案与后续批次取代；现行视觉、架构、验证基线以 [03 动态天空与主题规范](03_动态天空与主题规范.md)、[10 工程架构](10_v10_工程架构与骨架说明.md)、[14 全量交叉审计与下一步待办](../14_v10_全量交叉审计与下一步待办.md) 与 [19 Xinghou v3.5 工作流切换交接文档](../19_v35_工作流切换交接文档.md) 为准。  
> **当前状态（2026-12-26，C13 收口）**：Task 1–16 全部完成，9 个 Gradle 模块（`:app`、`:core:model`、`:core:domain`、`:core:data`、`:core:scene`、`:core:designsystem`、`:feature:weather`、`:feature:locations`、`:feature:settings`）；U09–U19、C5 多预警轮播、C7 动效系统、C9 推荐随机与搜索防抖、C10 许可分组、C11 环境折算、C12 特殊天体校准与 C13 全量验收均已落地。实机截图与性能/TalkBack 证据见 [docs/screenshots/c13_20261225](../screenshots/README.md)，现行交接见 [docs/19](../19_v35_工作流切换交接文档.md)；本地 `main` 已 fast-forward 合并到本分支最终提交（2026-12-26，不 push），`origin/main` 仍为 `39302ac`。  
> 关联文档：[01 建模规格](01_行星温度与气候建模规格.md)、[02 数据抓取与校对](02_数据抓取与校对报告.md)、[03 动态天空与主题规范](03_动态天空与主题规范.md)、[04 气候模型与回测](04_v06_气候模型与回测报告.md)、[08 离线数据包与 UI 文案](08_v10_离线数据包与极简天气UI方案.md)、[10 工程架构](10_v10_工程架构与骨架说明.md)、[14 下一步待办与批次台账](../14_v10_全量交叉审计与下一步待办.md)、[19 工作流切换交接](../19_v35_工作流切换交接文档.md)、[v3.4 至 C13 执行计划](../superpowers/plans/2026-12-25-v34-to-c13-execution-plan.md)。

---

## 1. 一句话定位

**星候是一个按真实天文时间运转的太阳系天气 App：像普通天气 App 一样极简、沉浸、日常，让未来能够在任何地方旅行的人类打开就能参考天气；地球与其它天体并列，点位以全球精选目的地为主而不是城市列表，可着陆天体写地表温度，无法着陆天体写 1 bar 参考层或光球有效温度，极端深海按最深点参考处理。**

暂定名：星候。发布前做商标检索。当前交付口径为**完全离线版**：零联网、无 INTERNET 权限，所有数据由本地物理气候引擎与已入库公开基准确定性生成。

### 1.1 目标用户

| 用户 | 想解决的问题 | 对应功能 |
|---|---|---|
| 天文与航天爱好者 | 火星现在几度？是白天吗？ | 天体切换、物理引擎实时读数、本地太阳时 |
| 家长、教师与学生 | 为什么水星昼夜温差这么大？ | 天气卡与生活建议中的环境提示 |
| 普通天气 App 用户 | 像看天气一样顺手看外星球 | 深色一页屏、下滑模糊吸顶、环境胶囊 |
| 未来星际出行设定下的用户 | 哪个天体适合出行？需要防什么？ | 可着陆地表温度、环境提示、参考层口径 |

### 1.2 当前范围

- **已交付**：12 个主天体共 98 处精选目的地（地球 22 处含珠穆朗玛峰与马里亚纳海沟，挑战者深渊为最深点别名，其它太阳系天体 64 处，系外行星 12 颗 = 4 颗可登陆岩石行星写地表温度 + 8 颗气态/亚海王星/成分未知写云顶温度）、默认火星 耶泽罗撞击坑；普通天气 App，不含科普/知识入口；纯 Kotlin 天文与气候引擎按当前 UTC 生成当前温度、日高低温、逐时与 15 日序列；15 日 Sheet、目的地搜索、设置与数据说明页、Hero 分层天气动画与观测视角、点击温度切换 °C/°F、选中项持久化、本地原创应用图标。
- **已拍版**：非商业优先、仅中文与英文、先不建 BFF、精选点位覆盖各种气候情况、保留 15 日 Sheet 且对齐参考图 `06_15day.png`、不做 `extreme_objects` 温度图鉴、不做金星 50/60 km 参考层、compileSdk 35、保留手动 `XinghouContainer`、删除现实城市默认入口、移除星候知识与一切破坏沉浸感的内容、数据说明只保留必要署名、底部仅悬浮按钮与数据说明入口。
- **明确不做（v1.0）**：联网数据源、官方预警、雷达、分钟降水、站点 AQI、`extreme_objects` 温度图鉴、金星 50/60 km 云层参考层、账号体系、社区、广告、付费订阅、宇航员任务面板用语。
- **后续方向**：见 [14 全量交叉审计与下一步待办](../14_v10_全量交叉审计与下一步待办.md)。

---

## 2. 硬约束（所有开发必须遵守）

| # | 约束 | 落地位置 |
|---:|---|---|
| 1 | 一页屏结构：顶部天气场景加下方一页纵向滚动，不做底部 Tab、不做多主页并列 | `HomeScreen.kt` 单个 `LazyColumn` |
| 2 | 天气场景只在首屏上半部分：约 48% 视口，第一张卡从约 50% 高度开始 | `HeroHeightFraction = 0.48f` |
| 3 | 下滑时顶部出现真实背景模糊吸顶栏，约 112 至 120dp（含状态栏），底部 24dp 圆角 | `PinnedBlurHeader.kt`（Haze，API 26–30 退化 scrim） |
| 4 | 深色色调对齐 09 至 12 参考截图：深蓝黑场景、深蓝黑静态内容区、深蓝灰半透明卡、白字、彩色天气图标、浅绿到暖黄橙温度条 | `XinghouTheme.kt`、`catalog_v10.json` |
| 5 | 主界面不出现数据等级、离线快照、模型估算、任务身份等破坏沉浸感文案；来源与时间放在设置与数据说明页或内部 metadata | `audit_v10.py` 禁用词扫描 |
| 6 | 统一 6 张固定天气卡加 1 张生活建议卡；独立湿度卡、体感卡、风向罗盘删除 | `docs/08` 第 4 节、`DetailGrid` 与 `LifeAdviceCard` |
| 7 | 可着陆写地表温度；无法着陆写 1 bar 参考层或光球有效温度；非地球不伪造实时、官方预警、AQI | `temperatureKind` 与目录校验 |
| 8 | UI 文案禁止间隔号 U+00B7，分隔用空格或全角竖线；负数用数学负号 U+2212 | `TemperatureFormatter.kt` 与审计脚本 |
| 9 | 所有图片、图标、字体不得直接打包小米、Google、NASA 等第三方专有素材；应用图标为本地原创绘制 | `ic_launcher_*` 与 `scripts/generate_app_icon.py` |
| 10 | 可扩展、可维护：页面只依赖 domain 接口，数据实现可替换 | 多模块 Gradle + 知识 feature |
| 11 | 完全离线：不声明 INTERNET 权限，运行时源码无网络 API；文献核验只在离线脚本与文档层面进行 | `audit_deep.py` 联网边界检查 |

---

## 3. UI 与交互

### 3.1 首屏

- **Hero Stage**：视口约 48%（380 至 560dp 夹紧）。地点标题与下拉箭头、口径副行、自适应 Light 主温度（148sp 起，按字符数 148/124/104/86/72/60/52sp 逐级缩小防截断，≥1000 加千分位逗号）、状态行（长短自适应 18/16/14sp）、环境胶囊。点击主温度切换 °C/°F 并持久化。
- **场景模式**：可登陆天体播放分层天气动画（远景雾/云层 → 中景云团/尘卷 → 近景光晕/流线，慢漂+缩放景深）；不可登陆天体（太阳、巨行星、系外非可登陆）播放航天器观测视角（星野背景 + 天体大弧面特写 + 边缘大气辉光）。火星按 τ 分晴/扬尘/高尘/尘暴四级换色，尘暴时半透明尘幕与风沙流线覆盖在温度之上。仅 Hero 允许循环动画，后台暂停、系统关闭动画时停用。
- **动效**：仅 Hero 允许 1 层慢漂加 1 层径向光晕（18s 往复）；不可见或后台暂停；系统动画时长为 0 或 `LocalMotionEnabled=false` 时停用。内容区无循环动画。
- **内容区**：深蓝黑静态渐变，依次为 3 日卡（含查看 15 日按钮）、24 小时卡、2 列固定高度详情卡（148dp，值按可用宽度与中英文字宽自适应字号）、生活建议 3×2 六宫格、数据说明入口。底部悬浮按钮下方有渐变遮罩，列表底部留白 148dp，避免文字被按钮压住。
- **底部悬浮**：地点列表、回到此刻、添加地点；白线矢量图标与无障碍描述。
- **15 日 Sheet**：固定 62dp 宽的日期列（今天/明天/MM-DD）、昼夜天气、高低温双折线（固定 90dp 起点与 62dp 槽位对齐文字）、风向/风速两行排版、今日列高亮（索引 0）、可点击关闭；配色取当前目的地 scene 与 accent。

### 3.2 页面与路由

| 路由 | 状态 | 说明 |
|---|---|---|
| `home` | 已实现 | 单页长滚动 + 模糊吸顶 + 15 日 Sheet |
| `locations` | 已实现 | 98 处目的地按 12 个主天体分组（含系外行星）、搜索过滤、选中态；固定高度卡片 |
| `settings` | 已实现 | 数据说明：单一卡片 3 行（气候模型、Open-Meteo CC BY 4.0、资料归属） |
| 晨昏线地图、对比、空间天气 | 未实现 | 见 [docs/14 延期登记](../14_v10_全量交叉审计与下一步待办.md)（本目标不开发） |

### 3.3 数据流

```text
UTC Instant（可注入 Clock）
  -> AstronomyEngine（Mars24 / 地球 / 月球朔望 / 水星 3:2 / 自转相位）
  -> ClimateEngine（按 climateSpec 选模型：MARS/MOON/MERCURY/VENUS/GIANT/SUN/EARTH/DEEP_SEA/PLUTO）
  -> OfflineWeatherRepository（IO 加载目录一次 + SharedPreferences 持久化选中项）
  -> HomeViewModel StateFlow -> HomeScreen / LocationsScreen / FifteenDaySheet
```

当前温度、日高低温、逐时与 15 日序列来自同一物理曲线，互不自相矛盾；火星/地球的「日照与周期」卡日出日落按当日赤纬与纬度实时计算。

---

## 4. 技术架构

### 4.1 模块现状

```text
:app                    应用壳、MainActivity、NavHost、手动依赖容器、启动图标
:core:model             纯 Kotlin 领域模型 + ClimateSpec + TemperatureUnit
:core:domain            仓库接口、用例、TemperatureFormatter、astronomy/climate 引擎与领域单测
:core:data              目录 DTO（含 climateSpec）、asset 读取、离线仓库与设置仓库、IO 装配
:core:designsystem      深色 token、主题、GlassCard、TempRangeBar、PinnedBlurHeader、FifteenDaySheet、WeatherGlyph、FloatingDock、AdaptiveText/XinghouText
:core:scene             场景运行时抽象、SceneTier 质量分档、ShaderScene(AGSL 写实场景) + SceneFallback/ScenePlate(参考底图/柔光写实回退)
:feature:weather        首页路由、ViewModel、HomeScreen
:feature:locations      目的地搜索与管理
:feature:settings       数据说明
```

依赖方向：`app -> feature:* -> domain -> model`，`app -> data -> domain -> model`，`feature:* -> designsystem -> model`，`feature:weather -> :core:scene -> :core:model`。feature 不直接依赖 data 实现；模型模块不依赖 Android。

### 4.2 版本基线

Gradle Wrapper 8.9、AGP 8.7.3、Kotlin 2.0.21、Compose BOM 2024.09.00、compileSdk/targetSdk 35、minSdk 26、JDK 17（工作区预置 `C:\Program Files\Microsoft\jdk-17.0.10.7-hotspot` 与 `.android-sdk`、`.gradle-dist/gradle-8.9`）。编译与单测均已在本机离线通过。

### 4.3 离线数据

- 正式目录：`core/data/src/main/assets/offline/catalog_v10.json`（schema 1.0，98 处目的地含 `climateSpec`），由 `scripts/build_catalog_v10.py` 复现生成；基线温度由同一物理引擎在参考时刻 2026-12-23 计算，运行时按当前 UTC 覆盖。
- 文献与原始数据：见 [02 数据抓取与校对](02_数据抓取与校对报告.md) 与 `data/sources_manifest.csv`（94 条，含本地 SHA-256）。
- 旧 v0.8 包仅作历史输入，不接入 UI。

### 4.4 模型与精度口径

| 天体 | 模型 | 校准/回测结论 |
|---|---|---|
| 火星 | 1D 地表能量平衡 + 32 层土壤热传导 + 2 m 气温松弛（MEDA 校准 10 参数）+ 季节沙尘 τ(Ls) 与每 3 火星年一次确定性全球风暴 | 16 sol 日均 MAE 2.90 K、曲线 RMSE 5.25 K；4 留出 sol RMSE 5.77 K；全球风暴（τ≈7.2）日较差缩小约 24 K，对齐 MSL 2018 的约 30 K |
| 月球/水星 | 无大气 1D 表土热传导（月球 Hayne 2017 温度依赖热导率；水星 3:2 共振 + 偏心轨道） | 月球日均偏差 3.63 K、极值 ≤4 K；水星热极峰值误差 2.3 K |
| 金星 | VIRA 0–70 km 查表（65 km=243 K，气压按 ln P 插值） | 锚点误差 ≤2 K |
| 巨行星 | 1 bar 参考 `P^alpha` + 纬向项 | 与 NASA 1 bar 差 ≤2.2 K |
| 太阳 | 参考层 + 磁活动特征表 | 有效温度 5772.003 K |
| 地球 | 离线基线（2026-12-21 Open-Meteo 样例）+ 太阳日变化 + 赤纬季节摆幅 | 方向正确，幅度 ±8 K/半球量级 |
| 深海/冥王星 | 深海 3°C 常数；冥王星有效反照率能量平衡，定标 NASA fact sheet 24–38 K | 文献区间内，日较差约 8 K |
| 系外行星 | 可登陆 4 颗：Teq(A=0.3 全再分配) + 地球式温室 33 K，潮汐锁定按固定经度、非锁定按 24 h 自转；非可登陆 8 颗：云顶温度 = NASA Exoplanet Archive 平衡温度 | 12 颗逐颗回测；TRAPPIST-1e −12°C、比邻星 b −22°C、开普勒-186f −50°C、LHS 1140b −26°C；热木星 936–2328°C |

全部回测由 `scripts/backtest_offline.py`（纯标准库）复算，19 项 PASS；详见 [04 气候模型与回测](04_v06_气候模型与回测报告.md)。

---

## 5. 验收指标

- 98 处目的地可切换，首屏、下滑、吸顶与卡片无布局跳动；320dp 宽与长数字不截断（主温度与状态行、详情卡均自适应字号）；点击主温度可在 °C/°F 间切换并在重启后保持。
- 深色场景只在首屏顶部约 38%；下滑吸顶栏表现真实模糊（API 31+）。
- `python scripts/audit_v10.py`（145 项）、`python scripts/audit_deep.py`（166 项）、`python scripts/backtest_offline.py`、`python scripts/verify_mars24.py`（2 组算例）全部 PASS；9 个 Gradle 模块的 JVM 单测 212 项与 `:app:assembleDebug` / `:app:assembleDebugAndroidTest` 通过；C13 实机矩阵见 [docs/screenshots/c13_20261225](../screenshots/README.md)（77 张 PNG 与 77 份 bounds、metrics 85 项全 PASS、连续帧与 TalkBack 记录）；旧 98 项 / 77 项与早期截图口径仅作历史。
- 主界面、目录与规范无禁用词、无间隔号；Manifest 无任何权限。
- 数据来源、许可、目录版本可在设置与数据说明页查得。

## 6. 风险与合规

- 视觉对齐已由 C13 实机矩阵 `docs/screenshots/c13_20261225/` 验收（77 张 PNG、77 份 bounds、metrics 85 项全 PASS）；静态与代码级审计不能替代实机复核。
- 参考截图目录 `docs/ui_reference/` 不打包、不公开；公开仓库前删除。
- Open-Meteo 样例数据 CC BY 4.0 署名已放入设置与数据说明页；未来联网需重新确认许可。
- NASA、USGS、IAU、PDS、NOAA、LMD/CNRS 等资料版权归原机构，不得暗示官方背书。
- 应用图标为本地原创绘制（`scripts/generate_app_icon.py` 可复现），不含第三方素材。
