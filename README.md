# 星候 太阳系行星天气 Android App（v3 观测台离线版）

本仓库是 Android 原生行星天气 App「星候」的方案、数据底稿与可安装离线版。产品定位是：**面向未来人类的日常天气 App（当前天气 / 3 日 / 24h / 详情 / 生活建议 / 地点管理），以自有的「观测台 Observatory」视觉语言呈现行星与特殊天体天气。**

**当前状态（2026-12-25 更新）**：v3.1 观测台编辑式排版已落地；v3.2 已完成 B0–B2 与 B3 第一阶段（预警/风险提示引擎重构、15 日方案 A 竖向列表、24h 自适应列数、命名与文案预算、自适应文本 Token 与仪表网格首轮重构，代码基线 `8eafab8`）；v3.3 第二轮审计（视觉层级与留白统一、删除二次确认与跟手分页、多预警轮播、动效体系、场景写实重构）已写入 [docs/14 0A 节](docs/14_v10_全量交叉审计与下一步待办.md) 与 [v3.3 统一实施计划](docs/superpowers/plans/2026-12-25-v33-unified-plan.md)；C0 文档/归档/交接、C1 字体收口（旧 autoFitSp/fitSp、裸字号、fontScale 布局乘法全部移除）、C2 场景回退止血（删除折线/椭圆低多边形 Legacy 回退、参考底图/柔光写实回退、`SceneTier` 真实分档与路径诊断）与 C3 排版 2.0（`SectionHeader` 首页 6 类区块、Hero 三段基线高度预算、间距/对齐/底部留白收口、Sheet 单点底距、15 日统一两行布局；蓝图经 L1–L3 确认）已完成，C4–C13 待落地。

**v3.1 基线说明**：JDK 17 + Android SDK 35 下离线编译通过，`app-debug.apk` 可安装（较 v1.x 增加 Sarasa UI SC 三字重子集 3.14MiB、128 张场景缩略图与派生数据；Filament 1.69.5 依赖与最小探针已接入，默认仍走 AGSL 自动回退）。**完全离线、零联网、无任何权限**：12 主天体 98 处 + 30 处硬科幻特殊天体；全目录中英文/别名/标签搜索；上限 10；°C / °F / K 三态与科学计数。**v3.1 视觉与架构**：首页去编号抬头与卡片容器、8pt 间距网格（20/24/16/12/8dp）、字典型 Hero 38%、统一 56dp 极简吸顶、预警条与编辑式 2×2 仪表、24h 无分隔线曲线、内容自适应高度 Sheet（左对齐标题头）、15 日今日高亮安全内边距、添加页无图标无第二行并用高亮表示已添加、自适应网格与 200% 字号换行、解锁横屏与平板 4/6 列、底部 max 420dp 居中 Dock 与不透明控制区。完整设计与执行记录见 [docs/superpowers/specs/2026-12-24-xinghou-visual-language-v3-design.md](docs/superpowers/specs/2026-12-24-xinghou-visual-language-v3-design.md)，唯一待办见 [docs/14](docs/14_v10_全量交叉审计与下一步待办.md)。当前截图基线索引见 [docs/screenshots/README.md](docs/screenshots/README.md)。

## 当前 UI 硬约束（v3.1 观测台编辑式排版 + v3.2 部分重构 + C1 字体收口 + C2 场景回退止血 + C3 排版 2.0，C4–C13 待落地）

- **一页屏结构（C3 排版 2.0）**：首屏 Hero 38%（Compact 36%、横屏 32%，横屏最低 176dp + 状态栏、竖屏最低 220dp），区块间距 24dp、页边距 20dp（宽屏 24dp）、区块标题到内容 12dp、条距 12dp、行距 8dp、内边距 16dp；每个区块以 `SectionHeader` 2–4 字 Kicker 起头（预报/逐时/过程类别/观测/建议/提示），3 日动作为标题行「15 日预报」；Hero 三段基线（标题贴顶、温度贴底距状态 8dp、状态带贴底）并按 6/4/4/86% 余量分配（先保留 minSp 行高与最小行盒）高度预算收口；间距仅 4/8/12/16/24/32dp（4dp 仅图标/发丝线基线例外，20dp 页边距/56 顶栏/52 Sheet 头等尺寸 token 除外）；内容底部 `listBottomPadding = dockOverlayHeight 76 + listBottomInset 16 + navigationBottomInset`（无 inset 时 92dp，不乘系统字号），数据说明保持居中（L2）；不做底部 Tab。
- **内容不透明，控制才轻透**：首页正文无卡片容器，以留白 + 1dp 发丝线分隔；仅预警条、缩略图卡、已添加胶囊保留表面（`surface.plate = mix(Obsidian, sceneAccent, 6%)`）；Dock 控制区用不透明 `canvas` 托底遮住滚动内容。
- **下滑模糊吸顶**：56dp + `statusBarsPadding`，背景覆盖状态栏，Haze 真实模糊 + `canvas` 96% 底；左对齐地名 + 下箭头，无大圆角色块。
- **字体与换行**：Sarasa UI SC（SIL OFL 1.1，v1.0.44 子集）Light / Regular / SemiBold；数值统一 `tnum`；极端温度仍为科学计数；禁止关键文本截断，允许两到四行换行，仪表说明按角色文本换行不截断（C1 收口字体与自适应口径；C3 新增 `RowTitle` 用于 15 日行标签单行收口，15 日行统一两行布局）。
- **仪表与预警**：详情编辑式 2×2 仪表（宽屏 4 列，最小高 164dp）；特殊对象四槽降级；预警按「预警 / 风险提示 / 监测 / 环境提示」统一口径，不显示发布方署名，系统通知与桌面小组件已排期（docs/03 第 8 节），本批不实现。
- **场景与回退（C2）**：API 33+ 且着色器可用走 AGSL；API 26–32、着色器失败或 `STATIC` 走写实回退（随包参考底图 + 光照/氛围层，或地球城镇柔光程序化天空 + 条件降水）与柔和天气 veil，不再出现折线/椭圆低多边形；`HIGH/MEDIUM/LOW/STATIC` 通过 `SceneTier` 控制降采样（1/0.75/0.5）、fBm 步进（5/3/2）与氛围层数（3/2/1），低档不降风格；`STATIC`/暂停/后台/减少动效停帧。真机路径核对 `adb logcat -s XinghouScene`，说明见 docs/03 第 6 节。
- **数据诚实**：缺失字段隐藏或「—」；AQI 无离线浓度数据，首版不显示；派生风 / 气压 / 湿度 / 能见度 / 降水均标注为参考与气候态派生，不伪装实测。
- **文案禁用词**：主界面不含模拟、模型、参考层、情景、估算、预估、机制、规则、电脑、AI、NPC 等；设置页可保留「跟随系统设置」等客观说明；不出现 U+00B7 间隔号；分隔使用 `/` 或空格。
- **可扩展**：feature 只依赖 domain 接口；`core:scene` 与 `core:designsystem` 单向依赖；数据实现可替换，为后续联网或科普内容留出边界。

详细规范：[docs/03_动态天空与主题规范.md](docs/03_动态天空与主题规范.md)、[docs/10_工程架构与骨架说明.md](docs/10_v10_工程架构与骨架说明.md)；v3 设计底稿与 R0–R6 执行记录见 [v3 设计文档](docs/superpowers/specs/2026-12-24-xinghou-visual-language-v3-design.md)（历史口径）。

## 先读文档

| 文档 | 内容 |
|---|---|
| [00 设计大纲](docs/00_Android原生行星天气App详细方案.md) | 产品定位、硬约束、UI 与路由、技术架构、模型精度口径、验收指标 |
| [14 全量交叉审计与下一步待办](docs/14_v10_全量交叉审计与下一步待办.md) | **唯一待办文档**：0A 节 v3.3 最新审计（U01–U08）与统一批次；下方为 v3.2 历史审计底稿 |
| [v3.3 统一实施计划](docs/superpowers/plans/2026-12-25-v33-unified-plan.md) | 当前执行顺序 C0–C13：字体收尾、场景止血/写实升级、设计语言统一、删除误触防线、多预警轮播、跟手分页、动效补齐与旧 B5–B9 接续；C4 为下一步 |
| [排版 2.0 逐元素蓝图](docs/superpowers/specs/2026-12-25-v33-editorial-layout-2-design.md) | C3 规范与全页蓝图（393/320/200%/横屏/平板、对齐/间距/底部 Dock、L1–L3 已确认） |
| [17 v3.3 工作流切换交接文档](docs/17_v33_工作流切换交接文档.md) | 最新交接快照：基线提交、用户红线、v3.2 已落地内容、v3.3 待办顺序、验证结果、常见坑与启动步骤 |
| [16 v3.1 工作流切换交接文档（归档）](docs/archive/16_v31_工作流切换交接文档.md) | 上一轮交接快照（基线 `e22f18e`），仅历史参考 |
| [v3 视觉语言与架构重构设计](docs/superpowers/specs/2026-12-24-xinghou-visual-language-v3-design.md) | v3 视觉与架构设计底稿及 R0–R6 执行记录（历史设计口径；现行规范见 docs/03 与 docs/10） |
| [视觉/UI/3D 重构设计（归档）](docs/archive/2026-12-24-visual-ui-3d-refactor-design.md) | 上一版视觉方向（第 5 节已被 v3 取代）；`:core:scene` 与 Filament 调研仅作历史参考 |
| [03 动态天空与主题规范](docs/03_动态天空与主题规范.md) | 当前视觉口径（v3.1 排版 + v3.2 部分重构 + C1 字体收口 + C2 场景回退与分档 + C3 排版 2.0，C4–C8 待落地标注）：38% Hero、8pt 网格与 SectionHeader、Hero 三段基线、自适应 Sheet 单点底距、添加页高亮态、风险提示、场景路径/质量档/诊断、断点、通知/组件排期与守卫 |
| [15 交互重构交接文档（归档）](docs/archive/15_v10_交互重构交接文档.md) | 上一轮工作流切换快照，方案已落地，仅作历史参考 |
| [08 离线数据包与极简天气 UI 方案](docs/08_v10_离线数据包与极简天气UI方案.md) | 目录口径、离线包边界、主界面文案规范、6 卡映射 |
| [10 工程架构与骨架说明](docs/10_v10_工程架构与骨架说明.md) | 模块与文件清单、依赖方向、数据流、扩展方式、构建环境 |
| [01 建模规格](docs/01_行星温度与气候建模规格.md) | 天文几何、模型公式、参数、PHSI 与沙尘暴分级 |
| [02 数据抓取与校对](docs/02_数据抓取与校对报告.md) | 来源清单、本地库存、SHA-256 校验与文献记录 |
| [04 v0.6 模型与回测](docs/04_v06_气候模型与回测报告.md) | 火星紧凑模型、MEDA 回测、全天体误差与修正记录 |
| [参考截图观察](docs/ui_reference/README.md) | 12 张内部参考截图的观察与 v1.0 深色采样 |
| [归档索引](docs/archive/README.md) | 历史方案、旧审计与交接文档归档清单 |

## 工程骨架

```text
temperature/
├─ settings.gradle.kts / build.gradle.kts / gradle.properties
├─ gradle/libs.versions.toml
├─ gradlew / gradlew.bat / gradle/wrapper/
├─ app/                    # Activity、NavHost、手动依赖容器、启动图标、Manifest
├─ core/
│  ├─ model/               # CelestialBody、ClimateSpec、AtmosphericModels、TemperatureFormatter
│  ├─ domain/              # 仓库接口、climate/atmosphere/alert 引擎、SceneThemeResolver 与单测
│  ├─ data/                # 目录 DTO 与资产、缩略图/场景登记、离线仓库
│  ├─ scene/               # SceneRenderer/SceneHost/SceneState/SceneTier/质量选择、AGSL 场景与参考底图/柔光写实回退
│  └─ designsystem/        # 三层 token、Sarasa 字体、Plate/Sheet/Dock/仪表/符号
├─ feature/
│  ├─ weather/             # HomeScreen + home/* 拆分、sheet/*、ViewModel
│  ├─ locations/           # ManageDestinationsScreen、AddDestinationScreen
│  └─ settings/            # 数据说明、单位、署名资源
├─ docs/                   # 现行方案、规范、审计与归档
├─ data/                   # 原始资料、处理数据与旧离线包
└─ scripts/                # 建模、回测、目录/字体/缩略图/署名生成与审计脚本
```

版本基线：Gradle Wrapper 8.9、AGP 8.7.3、Kotlin 2.0.21、Compose BOM 2024.09.00、compileSdk / targetSdk 35、minSdk 26、JDK 17。工作区已预置 JDK 17、Android SDK 35 与本地 Gradle 8.9（见 `docs/10` 第 2 节），编译与单测均已离线通过。

精选目的地目录：`core/data/src/main/assets/offline/catalog_v10.json`，由 `scripts/build_catalog_v10.py` 生成；含 12 个主天体共 98 处精选目的地（地球 22 处含珠穆朗玛峰与马里亚纳海沟最深处，挑战者深渊为别名/备注，其它太阳系天体 64 处，系外行星 12 颗 = 4 可登陆写地表温度 + 8 不可登陆写云顶温度）、每处 `climateSpec` 与 15 日序列、独立天气色板；默认 4 处：火星 耶泽罗撞击坑、地球 珠穆朗玛峰、月球 第谷撞击坑、木星 赤道带。运行时由 `AstronomyEngine` 与 `ClimateEngine` 按当前 UTC 覆盖为物理一致的动态天气。旧 v0.8 包仅保留作历史输入，不再接入 UI。

## 快速验证

本机可立即运行（全部离线、纯标准库）：

```powershell
python scripts\audit_v10.py        # 静态、物理与版本守卫（145 项）
python scripts\audit_deep.py       # 规则/逻辑/精度/交互交叉审计（117 项）
python scripts\audit_contrast.py   # 语义色对比度（128 目的地场景混色枚举）
python scripts\audit_metrics.py    # 比例/排版 2.0 token 与底部公式（15 项）与截图测量
python scripts\audit_data_depth.py --strict  # 数据深度与 AQI 不伪造门禁
python scripts\backtest_offline.py # 19 项全天体回测
python scripts\verify_mars24.py    # Mars24 两组 NASA 算例
python scripts\build_catalog_v10.py    # 复现正式目录
python scripts\enrich_climate_catalog.py  # 补充风/气压/湿度/云/降水/UV/种子参数
python scripts\build_scene_thumbnails.py  # 生成 128 张离线场景缩略图
python scripts\build_attribution.py       # 生成设置页署名资源
python scripts\generate_app_icon.py    # 复现应用图标
```

本机离线构建：

```powershell
$env:JAVA_HOME = "C:\Users\DoAiN\.jdks\jdk-17.0.21.1+2"
$env:GRADLE_OPTS = "--enable-native-access=ALL-UNNAMED"
cd F:\Cr3aM\Desktop\temperatureAPP
.\gradlew.bat :app:assembleDebug :core:model:test :core:domain:test :core:scene:testDebugUnitTest --offline --no-daemon
```

产物：`app/build/outputs/apk/debug/app-debug.apk`。真机安装 `.\gradlew.bat :app:installDebug`。

## 关键数据文件

| 文件 | 说明 |
|---|---|
| `core/data/src/main/assets/offline/catalog_v10.json` | 正式精选目的地目录，12 主天体 98 处（含 12 颗系外行星）、`climateSpec` 与 15 日序列 |
| `core/data/src/main/assets/offline/catalog_special_v11.json` | 30 处硬科幻特殊天体目录（首发 18 + 扩展 12），由 `SpecialWeatherEngine` 运行时生成预报 |
| `core/data/src/main/assets/offline/scenes/` | ScenePlate 真实底图资产（WebP）与 `manifest.json`（来源/许可/credit/SHA-256），由 `scripts/build_scene_assets.py` 生成 |
| `data/processed/offline_bundle_v08/` | 旧 v0.8 离线包，仅历史输入，不接入 UI |
| `data/processed/mars_model_params.json` | 火星 v0.6 校准参数、逐 sol 误差与留出结果 |
| `data/processed/climate_backtest_report.json` | 全天体回测与误差摘要（schema 1.1，由 `backtest_offline.py` 生成） |
| `data/processed/meda_hourly_curves.json` | 17 个 MEDA 季节 sol 解析曲线 |
| `data/processed/earth_reference_points_v07.json` | 全球 72 个代表性地球点位 |
| `data/processed/exoplanet_seed_catalog_v07.json` | 12 颗系外行星离线候选库 |
| `data/processed/terrain_lut/` | 火星、月球、水星、金星程序化高度 LUT 与锚点 |
| `data/sources_manifest.csv` | 101 条来源 URL、状态、本地路径与 SHA-256 |

## 合规提示

- `docs/ui_reference/xiaomi_weather/` 与 `docs/ui_concept/` 为内部参考与历史概念稿，不打包进 APK，不进应用商店素材；公开仓库前请删除参考截图目录。
- 不复制小米、澎湃 OS、Google Pixel Weather 等专有名称、图标、字体或截图素材；应用图标为本地原创绘制。
- Open-Meteo 免费层非商业且需署名；当前离线版未接入网络、未声明任何权限，样例数据署名见设置与数据说明页。
- 场景底图为 CC BY 授权第三方照片（珠峰 CC BY 4.0 Vyacheslav Argenberg；Sgr A* 与 M87* EHT Collaboration/ESO），已按许可要求在设置页署名，来源/许可/SHA-256 登记于 `core/data/src/main/assets/offline/scenes/manifest.json`；修改或新增底图须同步登记许可与体积。
- NASA、USGS、IAU、PDS、NOAA、中国气象局、LMD/CNRS 等资料版权归原机构，不得暗示官方背书。

## 历史归档

v0.9 方案、v0.5 主题规范、v0.6/v0.7/v0.9 阶段文档、v1.0/v3.1 交接与审计文档、离线引擎设计规格与旧视觉/3D 设计已移入 `docs/archive/`，索引见 [docs/archive/README.md](docs/archive/README.md)。现行开发不要引用归档文档中的旧 UI 与数据标签口径；下一步待办只看 [docs/14](docs/14_v10_全量交叉审计与下一步待办.md)。
