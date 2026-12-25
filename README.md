# Xinghou (星候)

**Xinghou** 是一款 Android 原生、完全离线、零权限的行星与特殊天体天气 App。它把地球与太阳系、系外行星及硬科幻深空天体放进同一套日常天气界面里，用「观测台」编辑式排版和程序化 AGSL 场景呈现实时天气、预报与出行建议。

- 12 个主天体、128 处精选目的地（98 处基础点位 + 30 处特殊天体）
- 当前天气 / 3 日 / 24 小时 / 15 日预报、观测仪表、生活建议、目的地管理
- °C / °F / K 与科学计数、全目录中英文别名词条搜索、上限 10 个目的地
- API 33+ AGSL 分层写实场景；低版本或不可用时自动回退参考底图/柔光路径
- 无网络权限、无账号、无广告、无遥测

<p>
  <img src="docs/screenshots/v33_20261225/01_home_mars_top.png" width="200" alt="火星首页">
  <img src="docs/screenshots/v33_20261225/12_home_moon_top.png" width="200" alt="月球首页">
  <img src="docs/screenshots/v33_20261225/14_home_jupiter_top.png" width="200" alt="木星首页">
  <img src="docs/screenshots/v33_20261225/04_15day_sheet.png" width="200" alt="15 日预报">
</p>

## 当前状态

- 代码基线：C0–C4、C6、C8 与批次 D 已完成（本地提交，未 push）。
- 实机截图：2026-12-25 最新矩阵 23 张，见 [docs/screenshots/README.md](docs/screenshots/README.md)；旧截图已归档至 [docs/archive/README.md](docs/archive/README.md)。
- 待办与审计：[docs/14_v10_全量交叉审计与下一步待办.md](docs/14_v10_全量交叉审计与下一步待办.md)（0B 节为 v3.4 第三轮反馈审计，U09–U19 先不落地；参考图在 `docs/ui_reference/`，仅内部参考）。
- 交接文档：[docs/18_v34_工作流切换交接文档.md](docs/18_v34_工作流切换交接文档.md)。

## 技术栈

- Kotlin 2.0.21、Jetpack Compose（BOM 2024.09.00）、Material 3
- 多模块 Gradle：`app` / `core:model` / `core:domain` / `core:data` / `core:designsystem` / `core:scene` / `feature:weather` / `feature:locations` / `feature:settings`
- minSdk 26、targetSdk / compileSdk 35、JDK 17、Gradle Wrapper 8.9、AGP 8.7.3
- 离线气候与天文引擎、AGSL RuntimeShader、Compose Canvas 仪表与排版 token

## 构建与验证

环境变量（Windows PowerShell）：

```powershell
$env:JAVA_HOME='C:\Users\DoAiN\.jdks\jdk-17.0.21.1+2'
$env:ANDROID_HOME='F:\Cr3aM\Desktop\temperatureAPP\.android-sdk'
.\gradlew.bat :app:assembleDebug :core:model:test :core:domain:test :core:scene:testDebugUnitTest --offline --no-daemon --console=plain
```

静态守卫与验证（Python 3.12，纯标准库，全部离线）：

```powershell
python scripts\audit_v10.py          # 静态、物理与版本守卫（145 项）
python scripts\audit_deep.py         # 规则/逻辑/精度/交互交叉审计（128 项）
python scripts\audit_metrics.py      # 比例/排版 token（15 项）
python scripts\audit_contrast.py     # 语义色对比度（14 项）
python scripts\audit_data_depth.py --strict
python scripts\verify_mars24.py
```

APK 产物：`app/build/outputs/apk/debug/app-debug.apk`。

## 目录结构

```text
app/                  # Activity、NavHost、依赖容器、启动图标
core/
  model/              # 天体、气候规格、大气指标、温度格式化
  domain/             # 天文/气候/预警/建议引擎、仓库接口与单测
  data/               # 离线目录 JSON、资产、仓库实现
  scene/              # SceneRuntime、AGSL 场景、参考底图/柔光回退
  designsystem/       # 语义 token、字体、Sheet、Dock、仪表与图标
feature/
  weather/            # 首页、预报、逐时、观测、建议与 Sheet
  locations/          # 目的地管理与添加
  settings/           # 数据说明、单位与署名
docs/                 # 规范、架构、审计待办、交接与归档
data/                 # 原始资料、处理数据与回测报告
scripts/              # 数据/资产生成、回测与审计脚本
```

## 文档

| 文档 | 用途 |
|---|---|
| [14 全量交叉审计与下一步待办](docs/14_v10_全量交叉审计与下一步待办.md) | 唯一待办入口：0B 最新反馈审计，0A 上一轮审计与落地记录 |
| [18 Xinghou v3.4 工作流切换交接文档](docs/18_v34_工作流切换交接文档.md) | 当前交接快照：基线、命名、架构、待办顺序、构建与 AVD 要点 |
| [03 动态天空与主题规范](docs/03_动态天空与主题规范.md) | 现行视觉、排版、场景、断点与文案规范 |
| [10 工程架构与骨架说明](docs/10_v10_工程架构与骨架说明.md) | 模块职责、依赖方向与数据流 |
| [截图索引](docs/screenshots/README.md) | 当前实机截图矩阵与归档说明 |
| [归档索引](docs/archive/README.md) | 旧文档与旧截图归档清单 |

## 合规与署名

- 本仓库不申请网络权限；离线气候数据、场景素材、字体与公开资料署名见设置页「素材与许可」及 [attribution.txt](feature/settings/src/main/res/raw/attribution.txt)。
- 场景参考底图来自 NASA/JPL/USGS/ESO 等公开许可资料，许可与 SHA-256 登记在 `core/data/src/main/assets/offline/scenes/manifest.json` 与 `data/sources_manifest.csv`。
- `docs/ui_reference/` 与 `docs/ui_concept/` 为内部参考与历史概念稿，不打包进 APK；公开仓库前请移除参考截图素材。
- 界面字体为 Sarasa UI SC 子集（SIL OFL 1.1）；应用图标为本地原创绘制。
