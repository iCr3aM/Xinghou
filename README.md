# Xinghou (星候)

**Xinghou** 是一款 Android 原生、完全离线、零网络权限的行星与特殊天体天气 App。它把地球与太阳系、系外行星及硬科幻深空天体放进同一套日常天气界面里，用「观测台」编辑式排版和 GLES 体积云场景呈现实时天气、预报、预警与出行建议。

- 12 个主天体、154 处精选目的地（98 处基础点位 + 56 处特殊天体），上限 10 个目的地
- 当前天气 / 3 日 / 24 小时 / 15 日预报、观测仪表、生活建议、目的地管理
- °C / °F / K 与科学计数、全目录中英文别名词条搜索
- 多预警横向轮播与分组详情（生效时刻锚定）、15 日横向日列共享曲线、环境折算、许可分组折叠与长按复制
- 页面级固定 GLES 场景：3D 体积云、材质降水（玻璃/铁/岩/甲烷）、天体专属现象与小米式横滑过渡
- 可选本地预警提醒（四渠道、夜间免打扰、离线周期检查，仅开启时申请通知权限）
- 2×2 / 4×2 桌面小组件（缓存优先、离线刷新、200% 字号自适应、点击回到对应目的地）
- API 26+ 首选 GLES 3.1 单会话场景（启动定档、离屏定格帧、低端降档回退）；程序内不含任何真实图片
- 零网络权限（仅 `POST_NOTIFICATIONS` 与 `RECEIVE_BOOT_COMPLETED` 两项本地权限）、无账号、无广告、无遥测

<p>
  <img src="docs/screenshots/v36_20261226/01_home_default.png" width="200" alt="目的地页面（火星耶泽罗）">
  <img src="docs/screenshots/v36_20261226/10_home_moon.png" width="200" alt="目的地页面（月球）">
  <img src="docs/screenshots/v36_20261226/12_manage_default.png" width="200" alt="目的地管理页面">
</p>

## 安装包

- 仓库根目录 **`XingHou.apk`**：release 构建（R8 收缩/优化）产物，debug 签名便于本机直接安装；与当前 HEAD 同步（`:app:exportXinghouApk` 重新生成）。
- 正式发布前需替换为正式签名的 release 构建产物。

## 当前状态（v4.2，2027-01-01）

- [第一人称气候与交互审计](docs/superpowers/specs/2027-01-01-first-person-atmosphere-motion-audit.md)：天空去除日月盘与天体模型，太阳采用外层喷流视角，星闪由大气条件驱动；预报带统一限幅回弹和列吸附，15 日支持回今天与标题下拉。
- [首帧与切换](docs/superpowers/specs/2027-01-01-cold-start-depth-and-cards.md)：开屏等待实际场景帧，温标与云层分层交接；目的地横卡按局部天空取景，生活建议采用 14 枚双色静态图标。
- 实时横滑：HIGH/MEDIUM 在单个 GLES 窗口内绘制相邻两页，云、雾与降水按深度渐变，停稳后回到单页绘制；LOW/LITE 保留定格帧，STATIC 使用静态渐变。管理页共享容器只在有图时覆盖原页面。
- 前序 T1–T6 已落地：快照↔live 双源同语义渲染（scrim 曲线统一 + unpremultiply + live 相位桶）、单一转场时钟（锁定目标矩形 + 覆盖层自身退场 alpha）、横滑位置驱动契约（翻转点连续）、不透明表面去整层 alpha 与吸顶阈值修正、组合/时钟收敛、守卫真验收（陈旧 XML 门禁）。
- 交叉审计与复核报告：[2026-12-31-transition-flicker-deep-audit](docs/superpowers/specs/2026-12-31-transition-flicker-deep-audit.md)（R1–R8 根因、小米 APK 逆向参考、§8 复核结论）。
- 唯一待办入口：[docs/24 当前待办与验证基线](docs/24_当前待办与验证基线.md)；现行交接：[docs/25 交接与现状](docs/25_交接与现状.md)。

## 技术栈

- Kotlin 2.0.21、Jetpack Compose（BOM 2024.09.00）、Material 3、GLES 3.1
- 多模块 Gradle（10 个模块）：`app` / `core:model` / `core:domain` / `core:data` / `core:scene` / `core:weatherscene` / `core:designsystem` / `feature:weather` / `feature:locations` / `feature:settings`
- minSdk 26、targetSdk / compileSdk 35、JDK 17、Gradle Wrapper 8.9、AGP 8.7.3

## 构建与验证

环境变量（Windows PowerShell）：

```powershell
$env:JAVA_HOME='C:\Users\DoAiN\.jdks\jdk-17.0.21.1+2'
$env:ANDROID_HOME='F:\Cr3aM\Desktop\XingHou\.android-sdk'
.\gradlew.bat :app:assembleDebug :core:model:test :core:domain:test :core:data:testDebugUnitTest :core:scene:testDebugUnitTest :core:weatherscene:testDebugUnitTest :core:designsystem:testDebugUnitTest :feature:weather:testDebugUnitTest :feature:locations:testDebugUnitTest :feature:settings:testDebugUnitTest --offline --no-daemon --console=plain
```

静态守卫与全量验证（Python 3.12，全部离线）：

```powershell
python scripts\audit_v10.py          # 静态、物理与版本守卫
python scripts\audit_deep.py         # 逻辑、精度与交互交叉审计（176 项）
python scripts\audit_metrics.py      # 比例/排版 token 真实断言（14 项；支持 --bounds/--expect/--require-measurement）
python scripts\audit_contrast.py     # 语义色对比度（17 项）
python scripts\audit_data_depth.py --strict
python scripts\audit_weatherscene.py # 气候展示引擎与交互/启动守卫（73 项）
python scripts\verify_mars24.py
python -m unittest discover -s scripts\tests
python scripts\verify_all.py         # 单测、守卫、Mars24、JVM 测试与构建汇总（仪器测试 XML 24h 陈旧门禁）
```

本轮验证（2027-01-01）：Python 72 项、JVM 295 项通过，模拟器验证见 [docs/24](docs/24_当前待办与验证基线.md)。基线截图重采：`python scripts\capture_baseline.py`（普通字号，实机最小化口径）。

## 目录结构

```text
XingHou.apk           # 根目录安装包（release + debug 签名，:app:exportXinghouApk 生成）
app/                  # Activity、NavHost、依赖容器、启动图标、预警提醒与桌面小组件（reminder/、widget/）
core/
  model/              # 天体、气候规格、大气指标、温度格式化
  domain/             # 天文/气候/预警/建议/环境折算引擎、分页/横滑纯策略、仓库接口与单测
  data/               # 离线目录 JSON 与二进制缓存、资产、仓库实现与单测
  scene/              # 天文光照、月相、场景纯模型
  weatherscene/       # 单会话 GLES 场景引擎、定格帧缓存、帧计划与守卫
  designsystem/       # 语义 token、字体、Sheet、Dock、仪表、图标与动效封装
feature/
  weather/            # 首页、预报、逐时、观测、建议、环境折算与 Sheet
  locations/          # 目的地管理与添加
  settings/           # 数据说明、单位与署名
docs/                 # 24 当前待办、25 交接现状、specs（审计报告）与截图
data/                 # 原始资料（来源与 SHA-256 见 data/sources_manifest.csv）
scripts/              # 数据/资产生成、回测、审计、验收采集脚本
```

## 文档

| 文档 | 用途 |
|---|---|
| [docs/24 当前待办与验证基线](docs/24_当前待办与验证基线.md) | 唯一待办入口：待办清单、已拍板口径、验证命令 |
| [docs/25 交接与现状](docs/25_交接与现状.md) | 现行交接：现状、工作流、提交链 |
| [动效深度审计（2026-12-31）](docs/superpowers/specs/2026-12-31-transition-flicker-deep-audit.md) | R1–R8 根因、小米 APK 逆向参考、§8 交叉审计复核 |
| [交接审计（2027-01-01）](docs/superpowers/specs/2027-01-01-swipe-flicker-handover-audit.md) | 实机残留问题的交接审计与修复路线 |
| [截图索引](docs/screenshots/README.md) | 截图保留口径与基线清单 |
| [归档索引](docs/archive/README.md) | 历史台账/交接/审计方案归档清单 |

## 合规与署名

- 本仓库不申请任何网络权限；仅声明 `POST_NOTIFICATIONS`（仅在用户主动开启「预警提醒」时申请）与 `RECEIVE_BOOT_COMPLETED`（重启后恢复本地提醒检查）；离线气候数据、字体与公开资料署名见设置页「素材与许可」及 [attribution.txt](feature/settings/src/main/res/raw/attribution.txt)。
- 程序内不含任何真实图片：场景底图与缩略图已全部移除，场景与缩略图均为程序化绘制（体积云切片与定格帧由离线脚本烘焙）。
- `docs/ui_reference/` 仅保留本地参考说明，参考截图与 APK 不随公开仓库分发；`docs/ui_concept/README.md` 保留说明，历史概念大图不入库。
- 界面字体为 Sarasa UI SC 子集（SIL OFL 1.1）；应用图标为本地原创绘制。
