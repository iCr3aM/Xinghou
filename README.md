# 星候 太阳系行星天气 Android App（v1.0 离线版）

本仓库是 Android 原生行星天气 App「星候」的方案、数据底稿与可安装离线版。产品定位是：**像深色小米天气一样极简、沉浸的日常天气 App；未来星际出行时打开就能看各天体天气；地球与其它天体并列；可着陆天体写地表温度，无法着陆天体写 1 bar 参考层或光球有效温度。**

**当前状态（2026-12-24 更新，HEAD `ef3aa2f`）**：v1.x 在 JDK 17 + Android SDK 35 下离线编译通过，产出可安装 `app-debug.apk`（约 12.3MB）。**完全离线、零联网、无任何权限，所有数据由本地引擎生成**：12 主天体 98 处 + 30 处硬科幻特殊天体（首发 18 + 扩展 12），支持全目录中英文/别名/标签搜索；添加目的地统一上限 10；温度单位 °C / °F / K 三态与极端温度科学计数。**场景管线已切换为运行时统一 AGSL 程序化 shader + `uTilt/parallax` 传感器视差**，真实授权底图降级为参考/许可登记（`ScenePlate` + manifest，不再作为运行时贴图）。**下一工作流**：进入「视觉系统 v2 + 天气预警卡 + 方案 C 3D 场景引擎」重构，完整审计、方案 A/B/C、竞品/规范调研与落地方案见 [docs/superpowers/specs/2026-12-24-visual-ui-3d-refactor-design.md](docs/superpowers/specs/2026-12-24-visual-ui-3d-refactor-design.md) 与 [docs/14](docs/14_v10_全量交叉审计与下一步待办.md) 第 13 节。当前截图基线索引见 [docs/screenshots/README.md](docs/screenshots/README.md)。

## 当前 UI 硬约束

> 注：以下为旧版视觉基线；下一工作流将按 `docs/superpowers/specs/2026-12-24-visual-ui-3d-refactor-design.md` 重定 Hero 比例、卡片材质、15 日比例与预警卡，实施前以新设计文档为准。

- **一页屏结构**：首屏顶部约 48% 是天气场景，约 420 至 490dp；第一张卡从约 50% 高度开始；下方是深蓝黑静态内容区，不做底部 Tab。
- **下滑模糊吸顶**：滚动后顶部出现约 112 至 120dp（含状态栏）、底部 24dp 圆角的真实背景模糊栏（Haze，API 26–30 退化 scrim），显示地点标题。
- **深色色调对齐参考截图**：深蓝黑场景、深蓝黑内容背景、深蓝灰半透明卡片、28dp 圆角、白字、小号彩色天气图标、浅绿到暖黄橙温度条。
- **主界面不显示数据等级与离线估算标签**，不出现任务身份胶囊、出舱窗口、气闸等任务用语；来源、更新时间、许可与模型版本放设置与数据说明页或内部 metadata。
- **统一 6 张固定天气卡加 1 张生活建议卡**；独立湿度卡、体感卡、风向罗盘删除，湿度与风并入大气与气压卡。
- **文案禁止间隔号字符，分隔用空格或全角竖线**；负数温度用数学负号；长数字与长文案按规则缩小字号，不截断。
- **可扩展**：页面只依赖 domain 接口，feature 独立，数据实现可替换，为后续科普 App 与联网留出边界。

详细规范：[docs/03_动态天空与主题规范.md](docs/03_动态天空与主题规范.md)、[docs/08_v10_离线数据包与极简天气UI方案.md](docs/08_v10_离线数据包与极简天气UI方案.md)。

## 先读文档

| 文档 | 内容 |
|---|---|
| [00 设计大纲](docs/00_Android原生行星天气App详细方案.md) | 产品定位、硬约束、UI 与路由、技术架构、模型精度口径、验收指标 |
| [14 全量交叉审计与下一步待办](docs/14_v10_全量交叉审计与下一步待办.md) | **唯一待办文档**：本轮审计结论、缺陷修复、精度核验与推进顺序 |
| [视觉/UI/3D 重构设计](docs/superpowers/specs/2026-12-24-visual-ui-3d-refactor-design.md) | 下一工作流设计：视觉系统 v2、天气预警卡、云层包裹、方案 A/B/C、Filament/GLES 调研与实施阶段 |
| [15 交互重构交接文档（归档）](docs/archive/15_v10_交互重构交接文档.md) | 上一轮工作流切换快照，方案已落地，仅作历史参考 |
| [03 动态天空与主题规范](docs/03_动态天空与主题规范.md) | 深色首页、48% Hero、模糊吸顶、采样色值、字体图标、验收清单 |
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
│  ├─ model/               # CelestialBody、ClimateSpec 等领域模型
│  ├─ domain/              # 仓库接口、用例、TemperatureFormatter、astronomy/climate 引擎与单测
│  ├─ data/                # 目录 DTO（含 climateSpec）、asset 读取、离线仓库
│  └─ designsystem/        # 深色 token、GlassCard、FifteenDaySheet、PinnedBlurHeader 等
├─ feature/
│  ├─ weather/             # 首页路由、ViewModel、HomeScreen、Hero 动效
│  ├─ locations/           # 目的地搜索与管理
│  └─ settings/            # 数据说明
├─ docs/                   # 现行方案、规范、审计与归档
├─ data/                   # 原始资料、处理数据与旧离线包
└─ scripts/                # 建模、回测、目录与图标生成、审计脚本
```

版本基线：Gradle Wrapper 8.9、AGP 8.7.3、Kotlin 2.0.21、Compose BOM 2024.09.00、compileSdk / targetSdk 35、minSdk 26、JDK 17。工作区已预置 JDK 17、Android SDK 35 与本地 Gradle 8.9（见 `docs/10` 第 2 节），编译与单测均已离线通过。

精选目的地目录：`core/data/src/main/assets/offline/catalog_v10.json`，由 `scripts/build_catalog_v10.py` 生成；含 12 个主天体共 98 处精选目的地（地球 22 处含珠穆朗玛峰与马里亚纳海沟挑战者深渊最深处，其它太阳系天体 64 处，系外行星 12 颗 = 4 可登陆写地表温度 + 8 不可登陆写云顶温度）、每处 `climateSpec` 与 15 日序列、独立天气色板，默认火星 耶泽罗撞击坑。运行时由 `AstronomyEngine` 与 `ClimateEngine` 按当前 UTC 覆盖为物理一致的动态天气。旧 v0.8 包仅保留作历史输入，不再接入 UI。

## 快速验证

本机可立即运行（全部离线、纯标准库）：

```powershell
python scripts\audit_v10.py        # 静态与物理不变量
python scripts\audit_deep.py       # 规则/逻辑/精度/交互守卫交叉审计
python scripts\backtest_offline.py # 19 项全天体回测
python scripts\verify_mars24.py    # Mars24 两组 NASA 算例
python scripts\build_catalog_v10.py    # 复现正式目录
python scripts\generate_app_icon.py    # 复现应用图标
```

本机离线构建：

```powershell
$env:JAVA_HOME = "C:\Users\DoAiN\.jdks\jdk-17.0.21.1+2"
$env:GRADLE_OPTS = "--enable-native-access=ALL-UNNAMED"
cd F:\Cr3aM\Desktop\temperatureAPP
.\gradlew.bat :app:assembleDebug :core:domain:test --offline --no-daemon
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

v0.9 方案、v0.5 主题规范、v0.6/v0.7/v0.9 阶段文档、v1.0 交接与审计文档、离线引擎设计规格已移入 `docs/archive/`，索引见 [docs/archive/README.md](docs/archive/README.md)。现行开发不要引用归档文档中的旧 UI 与数据标签口径；下一步待办只看 [docs/14](docs/14_v10_全量交叉审计与下一步待办.md)。
