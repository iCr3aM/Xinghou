# Xinghou (星候)

**Xinghou** 是一款 Android 原生、完全离线、零网络权限的行星与特殊天体天气 App。它把地球与太阳系、系外行星及硬科幻深空天体放进同一套日常天气界面里，用「观测台」编辑式排版和 GLES 体积云场景呈现实时天气、预报、预警与出行建议。

- 12 个主天体、129 处精选目的地（98 处基础点位 + 31 处特殊天体）
- 当前天气 / 3 日 / 24 小时 / 15 日预报、观测仪表、生活建议、目的地管理
- °C / °F / K 与科学计数、全目录中英文别名词条搜索、上限 10 个目的地
- 多预警横向轮播与分组详情（生效时刻锚定）、15 日横向日列共享曲线、环境折算、许可分组折叠与长按复制
- 页面级固定 GLES 场景：3D 体积云、材质降水（玻璃/铁/岩/甲烷）、天体专属现象与小米式横滑淡出/淡入过渡
- 可选本地预警提醒（蓝/黄/橙/红四渠道、22:00–07:00 夜间免打扰、离线周期检查，仅在设置页主动开启时申请通知权限）
- 2×2 / 4×2 桌面小组件（缓存优先、离线刷新、`tnum` 与 200% 字号自适应、点击回到对应目的地）
- API 26+ 首选 GLES 3.1 单会话场景（启动定档、离屏定格帧、低端降档回退）；程序内不含任何真实图片
- 零网络权限（仅 `POST_NOTIFICATIONS` 与 `RECEIVE_BOOT_COMPLETED` 两项本地权限）、无账号、无广告、无遥测

<p>
  <img src="docs/screenshots/v36_20261226/01_home_everest.png" width="200" alt="珠峰首页">
  <img src="docs/screenshots/v36_20261226/04_hourly_end.png" width="200" alt="逐时末端">
  <img src="docs/screenshots/v36_20261226/05_fifteen.png" width="200" alt="15 日预报">
  <img src="docs/screenshots/v36_20261226/10_home_moon.png" width="200" alt="月球首页">
</p>

## 安装包

- 仓库根目录 **`XingHou.apk`**：release 构建（R8 收缩/优化）产物，使用 debug 签名便于本机直接安装体验。
- 重新生成：`gradlew.bat :app:exportXinghouApk --offline --no-daemon`（内部执行 `assembleRelease` 并复制重命名到根目录）。
- 正式发布前需替换为正式签名的 release 构建产物。

## 当前状态（v4.1，2026-12-31）

- 横滑修复：GL 暂停改单写者 + 停稳轮询收敛（旧实现复查失败即静默放弃导致雨冻结）；横滑氛围层时钟推进消灭 t=2.4 静态雨；GL 相位对齐确定性桶（停稳揭示不再跳变）；GL Surface 丢失有限次自愈；定格帧失败即时重试；分页同步/预取 key 签名稳定化。
- 气候口径修复（v4.1 批次 A）：火星能见度 `max(2.7, 3.5/τ)`、全球风暴概率化（约一半年份）、金星放电迹象 ≤5%、海王星大暗斑瞬变窗口、土星 150 m/s、木卫一 110 K、55 Cnc e 1800 K、KELT-9b 4600/3040 K、WASP-76b 2500/1400 K、K2-141b 1.75 km/s；文献依据与交叉审计记录见 docs/14 台账 v4.1 节。
- 交互与过渡：单一城市过渡状态机 + 同源 GL 定格帧，横滑两段淡出/淡入与页面级前景层（对齐小米天气层次），停稳偏移归零，管理页点击预热缓存、无现渲染卡顿。
- 视觉修复：吸顶栏不透明去残影、跨视口统一物理投影（木星卡片/首页一致）、降雪向下、温度统一整数显示、金星纬向硫酸云带。
- 冷启动对齐小米：目录二进制缓存（release 缓存命中 6ms，原 JSON 解析 101ms）、两段式首屏、非关键初始化后置、`configChanges` 防重建、Baseline Profile + profileinstaller（APK 内含 `assets/dexopt/baseline.prof`）。
- release 构建：R8 收缩/优化启用；APK 约 6.2MB（debug 约 14.6MB）；实测模拟器 `Displayed` 约 200ms、冷启动到可交互首页约 1.2s。
- 验证基线：`verify_all.py` 全绿（Python 73、audit_v10 123、audit_deep 175、audit_weatherscene 69、JVM 269、androidTest 汇总 16 项 0 失败）；详细审计与实测见 [docs/superpowers/specs/2026-12-30-full-cross-audit.md](docs/superpowers/specs/2026-12-30-full-cross-audit.md)、[docs/superpowers/specs/2026-12-31-xiaomi-startup-alignment.md](docs/superpowers/specs/2026-12-31-xiaomi-startup-alignment.md) 与 [docs/14_v10_全量交叉审计与下一步待办.md](docs/14_v10_全量交叉审计与下一步待办.md)。
- 实机截图：横滑过渡与冷启动序列见 [docs/screenshots/20261231_cross_audit_fix/](docs/screenshots/20261231_cross_audit_fix/) 与 [docs/screenshots/20261231_startup_align/](docs/screenshots/20261231_startup_align/)；v3.15 GLES 复测见 [docs/screenshots/v315_20261227/README.md](docs/screenshots/v315_20261227/README.md)；C13 历史矩阵见 [docs/screenshots/c13_20261225/](docs/screenshots/c13_20261225/01_home_mars_top.png)；更早归档见 [docs/archive/README.md](docs/archive/README.md)。

## 技术栈

- Kotlin 2.0.21、Jetpack Compose（BOM 2024.09.00）、Material 3、GLES 3.1
- 多模块 Gradle（10 个模块）：`app` / `core:model` / `core:domain` / `core:data` / `core:scene` / `core:weatherscene` / `core:designsystem` / `feature:weather` / `feature:locations` / `feature:settings`
- minSdk 26、targetSdk / compileSdk 35、JDK 17、Gradle Wrapper 8.9、AGP 8.7.3
- 离线气候与天文引擎、GLES 单通道着色器 + 程序化体积云切片、Compose Canvas 仪表与排版 token

## 构建与验证

环境变量（Windows PowerShell）：

```powershell
$env:JAVA_HOME='C:\Users\DoAiN\.jdks\jdk-17.0.21.1+2'
$env:ANDROID_HOME='F:\Cr3aM\Desktop\XingHou\.android-sdk'
.\gradlew.bat :app:assembleDebug :core:model:test :core:domain:test :core:data:testDebugUnitTest :core:scene:testDebugUnitTest :core:weatherscene:testDebugUnitTest :core:designsystem:testDebugUnitTest :feature:weather:testDebugUnitTest :feature:locations:testDebugUnitTest :feature:settings:testDebugUnitTest --offline --no-daemon --console=plain
```

静态守卫与全量验证（Python 3.12，全部离线）：

```powershell
python scripts\audit_v10.py          # 静态、物理与版本守卫（123 项）
python scripts\audit_deep.py         # 逻辑、精度与交互交叉审计（175 项）
python scripts\audit_metrics.py      # 比例/排版 token 真实断言（默认 14 项；支持 --bounds/--expect/--require-measurement）
python scripts\audit_contrast.py     # 语义色对比度（17 项）
python scripts\audit_data_depth.py --strict
python scripts\audit_weatherscene.py # 气候展示引擎与交互/启动守卫（69 项）
python scripts\verify_mars24.py
python -m unittest discover -s scripts\tests -v
python scripts\verify_all.py         # 单测、守卫、Mars24、JVM 测试与构建汇总（androidTest 汇总复用最近一次 connected 结果 XML）
```

最新全量结果（v4.0，2026-12-31）：Python 73/73；静态守卫 123/123、175/175、14/14、17/17、9/9、69/69 与 Mars24 2/2；JVM 269/269（model 13、domain 191、data 10、scene 16、weatherscene 14、designsystem 15、weather 7、settings 3）；assembleDebug 与 androidTest 编译通过；失败 0；全量耗时 73.22s。冷启动实测（release，模拟器）：目录缓存命中 6ms、`Displayed` 约 200ms、首页约 1.2s；横滑/滚动/旋转回归截图见 `docs/screenshots/20261231_cross_audit_fix/` 与 `docs/screenshots/20261231_startup_align/`。实机回归采集脚本：`python scripts\capture_c13_acceptance.py`。

## 目录结构

```text
XingHou.apk           # 根目录安装包（release + debug 签名，:app:exportXinghouApk 生成）
app/                  # Activity、NavHost、依赖容器、启动图标、预警提醒与桌面小组件（reminder/、widget/）
core/
  model/              # 天体、气候规格、大气指标、温度格式化
  domain/             # 天文/气候/预警/建议/环境折算引擎、预警提醒与小组件纯策略、仓库接口与单测
  data/               # 离线目录 JSON 与二进制缓存、资产、仓库实现与单测
  scene/              # 天文光照、月相、场景纯模型
  weatherscene/       # 单会话 GLES 场景引擎、定格帧缓存、帧计划与守卫
  designsystem/       # 语义 token、字体、Sheet、Dock、仪表、图标与动效封装
feature/
  weather/            # 首页、预报、逐时、观测、建议、环境折算与 Sheet
  locations/          # 目的地管理与添加
  settings/           # 数据说明、单位与署名
docs/                 # 唯一待办台账、交接文档、最新 specs/plans、截图与归档
data/                 # 原始资料、处理数据与回测报告
scripts/              # 数据/资产生成、回测、审计与验收采集脚本
```

## 文档

| 文档 | 用途 |
|---|---|
| [14 下一步待办与批次台账](docs/14_v10_全量交叉审计与下一步待办.md) | 唯一待办入口：Task 1–16 完成状态、v4.0 启动对齐与交叉审计记录、已拍板覆盖、延期登记与验证基线 |
| [19 工作流切换交接文档](docs/19_v35_工作流切换交接文档.md) | 交接史与现行状态入口（含 v4.0 状态行） |
| [全量交叉审计（2026-12-30）](docs/superpowers/specs/2026-12-30-full-cross-audit.md) | 横滑/冷启动/管理点击全量审计与落地结果 |
| [小米启动对齐（2026-12-31）](docs/superpowers/specs/2026-12-31-xiaomi-startup-alignment.md) | 小米天气 APK 启动优化实证与星候对齐落地 |
| [10 工程架构与骨架说明](docs/archive/10_v10_工程架构与骨架说明.md) | 10 模块职责、依赖方向、数据流与测试覆盖（已归档，仅历史参考） |
| [截图索引](docs/screenshots/README.md) | C13 实机截图矩阵、各轮回归截图与归档说明 |
| [归档索引](docs/archive/README.md) | 旧文档与旧截图归档清单（含已执行 specs/plans 的 archive 子目录说明） |

## 合规与署名

- 本仓库不申请任何网络权限；仅声明 `POST_NOTIFICATIONS`（仅在用户主动开启「预警提醒」时申请）与 `RECEIVE_BOOT_COMPLETED`（重启后恢复本地提醒检查）；离线气候数据、字体与公开资料署名见设置页「素材与许可」及 [attribution.txt](feature/settings/src/main/res/raw/attribution.txt)。
- 程序内不含任何真实图片：场景底图与缩略图已全部移除，场景与缩略图均为程序化绘制（体积云切片与定格帧由离线脚本烘焙）。
- `docs/ui_reference/` 仅保留本地参考说明，参考截图与 APK 不随公开仓库分发；`docs/ui_concept/README.md` 保留说明，历史概念大图不入库。
- 界面字体为 Sarasa UI SC 子集（SIL OFL 1.1）；应用图标为本地原创绘制。
