# Xinghou (星候)

**Xinghou** 是一款 Android 原生、完全离线、零网络权限的行星与特殊天体天气 App。它把地球与太阳系、系外行星及硬科幻深空天体放进同一套日常天气界面里，用「观测台」编辑式排版和程序化 AGSL 场景呈现实时天气、预报与出行建议。

- 12 个主天体、129 处精选目的地（98 处基础点位 + 31 处特殊天体）
- 当前天气 / 3 日 / 24 小时 / 15 日预报、观测仪表、生活建议、目的地管理
- °C / °F / K 与科学计数、全目录中英文别名词条搜索、上限 10 个目的地
- 多预警横向轮播与分组详情、15 日横向日列共享曲线、环境折算、许可分组折叠与长按复制
- 推荐分层随机、搜索索引防抖与结果实时预览、全应用语义动效与图标循环、无障碍状态描述
- 可选本地预警提醒（蓝/黄/橙/红四渠道、22:00–07:00 夜间免打扰、离线周期检查，仅在设置页主动开启时申请通知权限）
- 2×2 / 4×2 桌面小组件（缓存优先、离线刷新、`tnum` 与 200% 字号自适应、点击回到对应目的地）
- API 26+ 首选 GLES 3D 体积云场景（3D 云预深度穿字）；GL 能力不足/初始化失败自动回退 AGSL 深度切割与程序化写实场景（程序内不含任何真实图片）
- 零网络权限（仅 `POST_NOTIFICATIONS` 与 `RECEIVE_BOOT_COMPLETED` 两项本地权限）、无账号、无广告、无遥测

<p>
  <img src="docs/screenshots/v36_20261226/01_home_everest.png" width="200" alt="珠峰首页">
  <img src="docs/screenshots/v36_20261226/04_hourly_end.png" width="200" alt="逐时末端">
  <img src="docs/screenshots/v36_20261226/05_fifteen.png" width="200" alt="15 日预报">
  <img src="docs/screenshots/v36_20261226/10_home_moon.png" width="200" alt="月球首页">
</p>

## 当前状态

- 版本：**0.1（正式发布版本）**（`versionName = "0.1"`，`versionCode = 1`）。
- 代码基线：公开仓库历史重写后远端 `origin/main` 仍为 `39302ac`；本地 `main` 已完成 Task 1–16、C13 收口、v3.6 体验修复/场景/性能批次 B1–B7、v3.7 自研轻量 GLES 渲染层 C0–C7（默认关闭，debuggable 启动开关 `xinghou.gles` 验证）、v3.8 真实感与交互批次 D1–D8 与 E1–E2、v3.9 交互细节 F1–F5、v3.10 批次 H1–H9 与后续 R1–R7 全屏场景/主题批次、v3.11 N1 预警提醒通知与 N2 桌面小组件、v3.12 专项修复（15 日曲线首尾、预警精简与文案、生活建议静态图标、降雪重写与珠峰性能、首页主题色与背景连续渐变）、v3.13 气候特效审计与修复（暖湿雷阵雨、三路径云内局部闪电、5 层八边形前后景雪、高山阴雪天空、前景云丝/雪覆盖温度文字）、v3.14 气候扩展与视觉升级（地球雨雪强度、火星水冰云/极冠云/CO₂ 霜、金星超旋/云内放电弱闪电、巨行星大红斑/大暗斑/极区风暴/雷暴/极区甲烷霾、分支闪电 SDF、VEIL 深度切割云穿字、公共霜花层）、v3.15（GLES 提升为默认后端、真 3D 云预深度 FBO + 文字上方透明前景云穿字、HD 189733b 玻璃雨升级、新增 K2-141b 特殊天体、host-GPU 实机复测；提交未 push；仅保留太阳/光源天体展示与天气、气候、现象特效，无任何地表地形）。
- 实机截图：2026-12-27 v3.15 host-GPU 复测（GLES 默认、AGSL 回退、火星水冰云、地球 3D 云穿字、HD 189733b 玻璃雨、K2-141b）见 [docs/screenshots/v315_20261227/README.md](docs/screenshots/v315_20261227/README.md)；v3.10 收口矩阵见 [docs/screenshots/v310_20261227/README.md](docs/screenshots/v310_20261227/README.md)；v3.8 矩阵见 [docs/screenshots/v38_20261226/README.md](docs/screenshots/v38_20261226/README.md)；C13 历史矩阵见 [docs/screenshots/c13_20261225/](docs/screenshots/c13_20261225/01_home_mars_top.png)（说明见 [docs/screenshots/README.md](docs/screenshots/README.md)），更早截图归档见 [docs/archive/README.md](docs/archive/README.md)。
- 唯一待办与审计：[docs/14_v10_全量交叉审计与下一步待办.md](docs/14_v10_全量交叉审计与下一步待办.md)（Task 1–16、v3.6–v3.11 台账、D1–D8/E1–E2/H1–H9/R1–R7/N1–N2 已完成记录、已拍板覆盖、延期登记与验证基线）；v3.8 真实感审计方案见 [docs/23](docs/archive/23_v38_真实感审计与渲染优化方案.md)；v3.7 GLES 渲染层排期与落地记录见 [docs/22](docs/archive/22_v37_GLES渲染层调研与实施排期.md)；v3.6 审计与方案见 [docs/20](docs/archive/20_v36_体验修复与场景性能审计方案.md)。docs 根目录仅保留唯一交接文档与唯一待办文档，规格/计划与旧方案文档已归档至 [docs/archive](docs/archive/README.md)。
- 批准规格与执行计划（已归档仅历史参考）：[v3.4 至 C13 批准规格](docs/archive/2026-12-25-v34-to-c13-approved-design.md)、[v3.4 至 C13 执行计划](docs/archive/2026-12-25-v34-to-c13-execution-plan.md)。
- 交接文档：[docs/19_v35_工作流切换交接文档.md](docs/19_v35_工作流切换交接文档.md)（已补 v3.6–v3.11 状态）；旧 `docs/18` 已归档至 [archive/18](docs/archive/18_v34_工作流切换交接文档.md)。

## 技术栈

- Kotlin 2.0.21、Jetpack Compose（BOM 2024.09.00）、Material 3
- 多模块 Gradle（10 个模块）：`app` / `core:model` / `core:domain` / `core:data` / `core:scene` / `core:weatherscene` / `core:designsystem` / `feature:weather` / `feature:locations` / `feature:settings`
- minSdk 26、targetSdk / compileSdk 35、JDK 17、Gradle Wrapper 8.9、AGP 8.7.3
- 离线气候与天文引擎、AGSL RuntimeShader、Compose Canvas 仪表与排版 token

## 构建与验证

环境变量（Windows PowerShell）：

```powershell
$env:JAVA_HOME='C:\Users\DoAiN\.jdks\jdk-17.0.21.1+2'
$env:ANDROID_HOME='F:\Cr3aM\Desktop\XingHou\.android-sdk'
.\gradlew.bat :app:assembleDebug :core:model:test :core:domain:test :core:data:testDebugUnitTest :core:scene:testDebugUnitTest :core:weatherscene:testDebugUnitTest :core:designsystem:testDebugUnitTest :feature:weather:testDebugUnitTest :feature:locations:testDebugUnitTest :feature:settings:testDebugUnitTest --offline --no-daemon --console=plain
```

静态守卫与全量验证（Python 3.12，全部离线）：

```powershell
python scripts\audit_v10.py          # 静态、物理与版本守卫（152 项）
python scripts\audit_deep.py         # 逻辑、精度与交互交叉审计（194 项）
python scripts\audit_metrics.py      # 比例/排版 token 真实断言（默认 14 项；支持 --bounds/--expect/--require-measurement）
python scripts\audit_contrast.py     # 语义色对比度（17 项）
python scripts\audit_data_depth.py --strict
python scripts\verify_mars24.py
python -m unittest discover -s scripts\tests -v
python scripts\verify_all.py         # 单测、守卫、Mars24、JVM 测试与构建汇总（androidTest 汇总复用最近一次 connected 结果 XML）
```

最新全量结果（v3.15 GLES 默认后端 / 真 3D 云预深度 / 天体扩展，2026-12-27）：Python 71/71；静态守卫 152/152、194/194、14/14、17/17、9/9 与 Mars24 2/2；JVM 314/314（model 13、domain 184、data 7、scene 44、renderer 43、designsystem 13、weather 7、settings 3）；assembleDebug 与 androidTest 编译通过；失败 0；离线全量耗时 155.22s。v3.15：GLES 默认渲染与显式 AGSL 回退；3D 云预深度 FBO（gl_FragDepth + depthCuttingAlpha/uProgress/uSmooth）+ 文字上方透明前景云层，按质量档降步数、静态/暂停/失败自动回退 AGSL，高山 ≥3500m 层积云接入 3D 体积与前景云；HD 189733b 玻璃雨三路径；新增特殊天体 K2-141b（岩雨/岩浆海/超音速风）；目录 98+31=129。host-GPU 实机复测（RTX 3070，模拟器 37.3.10，`-gpu host`）：backend=gles31、cloudOverlay=ready、9 张真实数据截图归档 [docs/screenshots/v315_20261227/](docs/screenshots/v315_20261227/README.md)（含珠峰高山 3D 层积云穿字），最终构建 gfxinfo 654 帧 janky 1.53%（P50 20ms / P95 31ms，仅 host 相对参考）；低端手机 CPU 节流基准仍为后续待办（详见 docs/14 v3.15 与 docs/superpowers/specs/2026-12-27-v315-gles-3dcloud-bodies-design.md）。（历史：v3.14 离线 306/306、209.08s；v3.13 SwiftShader 崩溃未取得雪效实机截图；v3.11 实机 connectedDebugAndroidTest 16 项 13 通过 3 跳过 0 失败；v3.10 收口矩阵 74 张截图 81 项检查 0 失败。）实机回归采集脚本：`python scripts\capture_c13_acceptance.py`。

APK 产物：`app/build/outputs/apk/debug/app-debug.apk`。

## 目录结构

```text
app/                  # Activity、NavHost、依赖容器、启动图标、预警提醒与桌面小组件（reminder/、widget/）
core/
  model/              # 天体、气候规格、大气指标、温度格式化
  domain/             # 天文/气候/预警/建议/环境折算引擎、预警提醒与小组件纯策略、仓库接口与单测
  data/               # 离线目录 JSON、资产、仓库实现与单测
  scene/              # SceneRuntime、AGSL 场景、参考底图/柔光回退
  designsystem/       # 语义 token、字体、Sheet、Dock、仪表、图标与动效封装
feature/
  weather/            # 首页、预报、逐时、观测、建议、环境折算与 Sheet
  locations/          # 目的地管理与添加
  settings/           # 数据说明、单位与署名
docs/                 # 规范、架构、审计待办、交接、截图与归档
data/                 # 原始资料、处理数据与回测报告
scripts/              # 数据/资产生成、回测、审计与验收采集脚本
```

## 文档

| 文档 | 用途 |
|---|---|
| [19 Xinghou v3.5 工作流切换交接文档](docs/19_v35_工作流切换交接文档.md) | 当前交接（C13 收口版）：完成批次与提交哈希、验证数字、截图与性能/TalkBack 证据、延期项与唯一推荐后续顺序 |
| [14 下一步待办与批次台账](docs/14_v10_全量交叉审计与下一步待办.md) | 唯一待办入口：Task 1–16 完成状态、已拍板覆盖、延期登记与验证基线 |
| [03 动态天空与主题规范](docs/archive/03_动态天空与主题规范.md) | 视觉、排版、场景、动效、断点与文案规范（已归档，仅历史参考） |
| [10 工程架构与骨架说明](docs/archive/10_v10_工程架构与骨架说明.md) | 10 模块职责、依赖方向、数据流与测试覆盖（已归档，仅历史参考） |
| [截图索引](docs/screenshots/README.md) | 当前 C13 实机截图矩阵、连续帧、性能与 TalkBack 证据及归档说明 |
| [归档索引](docs/archive/README.md) | 旧文档与旧截图归档清单 |

## 合规与署名

- 本仓库不申请任何网络权限；仅声明 `POST_NOTIFICATIONS`（仅在用户主动开启「预警提醒」时申请）与 `RECEIVE_BOOT_COMPLETED`（重启后恢复本地提醒检查）；离线气候数据、字体与公开资料署名见设置页「素材与许可」及 [attribution.txt](feature/settings/src/main/res/raw/attribution.txt)。
- 程序内不含任何真实图片：场景底图与缩略图已全部移除，场景与缩略图均为程序化绘制（`SceneFallback` 与 `SceneThumbnail`）。
- `docs/ui_reference/` 仅保留说明，参考截图不随公开仓库分发；`docs/ui_concept/` 历史概念大图不打包进 APK。
- 界面字体为 Sarasa UI SC 子集（SIL OFL 1.1）；应用图标为本地原创绘制。
