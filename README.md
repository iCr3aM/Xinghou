# 星候 太阳系行星天气 Android App（v1.0 骨架与交接）

本仓库是 Android 原生行星天气 App「星候」的方案、数据底稿与正式开发前骨架。产品定位是：**像深色小米天气一样极简、沉浸的日常天气 App；未来星际出行时打开就能看各天体天气；地球与其它天体并列；可着陆天体写地表温度，无法着陆天体写 1 bar 参考层或光球有效温度。**

**当前状态（2026-12-23 离线可用版）**：v1.0 已在 JDK 17 + Android SDK 35 下编译通过（`:core:domain:test` 10 项与 `:app:assembleDebug` 均成功，产出可安装 `app-debug.apk`）；真实背景模糊（Haze 1.0.0）、15 日 Sheet（对齐各天体天气色板）、设置与数据说明、目的地搜索、矢量白线图标、86 处精选目的地正式目录、Hero 慢漂光晕、选中项持久化与沉浸感文案清理已落地，静态审计 77 项全部通过。**完全离线、零联网、无 INTERNET 权限，所有数据由本地物理模型与已入库公开基准模拟生成**：纯 Kotlin 天文与气候引擎（Mars24、火星 1D 能量平衡、月球/水星 1D 热传导、金星 VIRA、巨行星 1 bar、太阳分层表）按当前 UTC 生成当前温度、日高低温、逐时与 15 日序列；纯标准库回测 `python scripts\backtest_offline.py` 12 项全部通过。产品口径已拍版：非商业、中英双语、先不建 BFF、全球精选目的地、不做温度图鉴与金星云层参考层，详见 `docs/12` 第 6 节。

## 当前 UI 硬约束

- **一页屏结构**：首屏顶部约 54% 是天气场景，约 420 至 490dp；第一张卡从约 56% 高度开始；下方是深蓝黑静态内容区，不做底部 Tab。
- **下滑模糊吸顶**：滚动后顶部出现约 112 至 120dp（含状态栏）、底部 24dp 圆角的背景模糊栏，显示地点标题。当前骨架为 scrim 占位，真实背景模糊列 P0。
- **深色色调对齐参考截图**：深蓝黑场景、深蓝黑内容背景、深蓝灰半透明卡片、28dp 圆角、白字、小号彩色天气图标、浅绿到暖黄橙温度条。
- **主界面不显示数据等级与离线估算标签**，不出现任务身份胶囊、出舱窗口、气闸、热控余量、装甲登陆器等任务用语；来源、更新时间、许可与模型版本放关于、数据说明或内部 metadata。
- **统一 6 张固定天气卡加 1 张生活建议卡**；独立湿度卡、体感卡、风向罗盘删除，湿度与风并入大气与气压卡。
- **文案禁止间隔号字符，分隔用空格或全角竖线**；负数温度用数学负号。
- **可扩展**：页面只依赖 domain 接口，feature 独立，数据实现可替换，为后续科普 App 与联网留出边界。

详细规范：[docs/03_动态天空与主题规范.md](docs/03_动态天空与主题规范.md)、[docs/08_v10_离线数据包与极简天气UI方案.md](docs/08_v10_离线数据包与极简天气UI方案.md)。

## 先读文档

| 文档 | 内容 |
|---|---|
| [00 v1.0 详细方案](docs/00_Android原生行星天气App详细方案.md) | 产品定位、硬约束、UI 与路由、技术架构、开发计划、风险与待拍版 |
| [03 动态天空与主题规范](docs/03_动态天空与主题规范.md) | 深色首页、54% Hero、模糊吸顶、采样色值、字体图标、验收清单 |
| [08 离线数据包与极简天气 UI 方案](docs/08_v10_离线数据包与极简天气UI方案.md) | 演示目录、离线包冲突、主界面文案规范、6 卡映射 |
| [10 工程架构与骨架说明](docs/10_v10_工程架构与骨架说明.md) | 模块与文件清单、依赖方向、数据流、扩展方式、首次打开步骤 |
| [11 交叉审计与缺口清单](docs/11_v10_交叉审计与缺口清单.md) | 逐条证据、P0/P1/P2 缺口、审计脚本结果 |
| [12 开发交接文档](docs/12_v10_开发交接文档.md) | 交接状态、第一步清单、决策记录、工作流切换说明 |
| [13 落地阶段交接文档](docs/13_v10_落地阶段交接文档.md) | 落地环境与构建、已完成实现、验证结果、下一步与禁区 |
| [01 建模规格](docs/01_行星温度与气候建模规格.md) | 天文几何、模型公式、参数、PHSI 与沙尘暴分级 |
| [02 数据抓取与校对](docs/02_数据抓取与校对报告.md) | 来源清单、本地库存、校验与失败记录 |
| [04 v0.6 模型与回测](docs/04_v06_气候模型与回测报告.md) | 火星紧凑模型、MEDA 回测、太阳/地球/系外决策 |
| [05 生活建议与模块精简](docs/05_v06_生活建议与模块精简评估.md) | 生活建议写作、模块评估、A/B/C 方案 |
| [07 全球点位与统一模块](docs/07_v07_全球点位与统一模块方案.md) | 72 点、6 卡加 1 建议卡、系外行星 |
| [09 地球联网 API 与缺口审计](docs/09_v09_地球联网API与全量缺口审计.md) | API 限制、成本、代理与合规缺口 |
| [参考截图观察](docs/ui_reference/README.md) | 12 张内部参考截图的观察与 v1.0 深色采样 |
| [归档索引](docs/archive/README.md) | 旧版文档归档清单 |

## 工程骨架

```text
temperature/
├─ settings.gradle.kts / build.gradle.kts / gradle.properties
├─ gradle/libs.versions.toml
├─ gradlew / gradlew.bat / gradle/wrapper/
├─ app/                    # Activity、NavHost、手动依赖容器、Manifest、资源
├─ core/
│  ├─ model/               # CelestialBody 等领域模型
│  ├─ domain/              # 仓库接口、用例、TemperatureFormatter、astronomy/climate 引擎与单测
│  ├─ data/                # 演示目录 DTO、asset 读取、离线仓库
│  └─ designsystem/        # 深色 token、GlassCard、TempRangeBar、PinnedBlurHeader 等
├─ feature/
│  ├─ weather/             # 首页路由、ViewModel、HomeScreen
│  ├─ locations/           # 天体与地点列表
│  └─ knowledge/           # 星候知识列表
├─ docs/                   # 方案、规范、审计、交接与归档
├─ data/                   # 原始资料、处理数据与旧离线包
└─ scripts/                # 建模、回测、生成演示目录与审计脚本
```

版本基线：Gradle Wrapper 8.9、AGP 8.7.3、Kotlin 2.0.21、Compose BOM 2024.09.00、compileSdk / targetSdk 35、minSdk 26、JDK 17。工作区已预置 JDK 17、Android SDK 35 与 Gradle 8.9（见 `docs/13` 第 3 节），编译与单测均已通过。

精选目的地目录：`core/data/src/main/assets/offline/catalog_v10.json`，由 `scripts/build_catalog_v10.py` 生成；含 11 个主天体共 86 处精选目的地（地球 22 处含珠穆朗玛峰与马里亚纳海沟挑战者深渊最深处，其它天体 64 处）、每处 15 日序列与独立天气色板、7 条知识，默认火星 耶泽罗撞击坑。旧 v0.8 包仅保留作历史输入，不再接入 UI。

## 快速验证

本机可立即运行：

```powershell
python scripts\audit_v10.py
python scripts\backtest_offline.py
python scripts\build_catalog_v10.py
```

首次在安装 Android Studio 的环境：

```powershell
.\gradlew.bat :core:domain:test
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:installDebug
```

详细步骤与已知编译风险见 `docs/10` 第 5.2 与第 7 节，缺口见 `docs/11`。

## 关键数据文件

| 文件 | 说明 |
|---|---|
| `core/data/src/main/assets/offline/catalog_v10.json` | 正式精选目的地目录，11 主天体 86 处、15 日序列与 7 条知识 |
| `data/processed/offline_bundle_v08/` | 旧 v0.8 离线包，保留待迁移，含旧字段与点位冲突 |
| `data/processed/mars_model_params.json` | 火星 v0.6 校准参数、逐 sol 误差与留出结果 |
| `data/processed/climate_backtest_report.json` | 全天体回测与误差摘要 |
| `data/processed/meda_hourly_curves.json` | 17 个 MEDA 季节 sol 解析曲线 |
| `data/processed/earth_reference_points_v07.json` | 全球 72 个代表性地球点位 |
| `data/processed/exoplanet_seed_catalog_v07.json` | 12 颗系外行星离线候选库 |
| `data/processed/terrain_lut/` | 火星、月球、水星、金星程序化高度 LUT 与锚点 |
| `data/sources_manifest.csv` | 来源 URL、状态、本地路径与 SHA-256 |

## 合规提示

- `docs/ui_reference/xiaomi_weather/` 与 `docs/ui_concept/` 为内部参考与历史概念稿，不打包进 APK，不进应用商店素材；公开仓库前请删除参考截图目录。
- 不复制小米、澎湃 OS、Google Pixel Weather 等专有名称、图标、字体或截图素材。
- Open-Meteo 免费层非商业且需署名；商业发布前确认许可或换源。当前骨架未接入网络，未声明 INTERNET 权限。
- NASA、USGS、IAU、PDS、NOAA、中国气象局、LMD/CNRS 等资料版权归原机构，不得暗示官方背书。

## 历史归档

旧版方案、v0.5 主题规范、v0.6 审计、v0.8 两版 UI 方案已移入 `docs/archive/`，索引见 [docs/archive/README.md](docs/archive/README.md)。现行开发不要引用归档文档中的旧 UI 与数据标签口径。