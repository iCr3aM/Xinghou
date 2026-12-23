# 星候 Android 原生行星天气 App 详细方案（v1.0）

> 版本：v1.0 日期：2026-12-21
>
> 当前阶段：正式开发前收口完成。v1.0 深色 UI 规范、Android 多模块骨架、交叉审计与交接文档已建立；骨架尚未在 Android Studio 与 Android SDK 中编译验证，详见 [11_v10_交叉审计与缺口清单.md](11_v10_交叉审计与缺口清单.md) 与 [12_v10_开发交接文档.md](12_v10_开发交接文档.md)。
>
> 旧版方案归档：[archive/00_v09_Android原生行星天气App详细方案.md](archive/00_v09_Android原生行星天气App详细方案.md)。

---

## 1. 一句话定位

**星候是一个按真实天文时间运转的太阳系天气 App：像普通天气 App 一样极简、沉浸、日常，让未来能够在任何地方旅行的人类打开就能参考天气；地球与其它天体并列，点位以全球精选目的地为主而不是城市列表，可着陆天体写地表温度，无法着陆天体写 1 bar 参考层或光球有效温度，极端深海按最深点参考处理。**

暂定名：星候。发布前做商标检索。

### 1.1 目标用户

| 用户 | 想解决的问题 | 对应功能 |
|---|---|---|
| 天文与航天爱好者 | 火星现在几度？是白天吗？ | 天体切换、当前温度、本地太阳时与季节说明 |
| 家长、教师与学生 | 为什么水星昼夜温差这么大？ | 天气卡、生活建议、星候知识科普 |
| 普通天气 App 用户 | 像看天气一样顺手看外星球 | 深色一页屏、下滑模糊吸顶、直观环境胶囊 |
| 未来星际出行设定下的用户 | 哪个天体适合出行？需要防什么？ | 可着陆地表温度、环境提示、参考层说明 |

### 1.2 v1.0 范围

- **已进入骨架的演示范围**：地球、火星、月球、水星、金星、木星、土星、冥王星 8 个天体；默认火星；7 条科普知识条目；3 个页面路由。
- **正式版目标范围**：太阳、八大行星、月球共 10 个主天体加冥王星可选；12 颗系外行星种子与用户自定义系外行星；地球约 20 个按自然地标与气候带精选的全球目的地（非城市列表，默认入口深圳仅作定位对齐参考截图），其它天体 64 个精选目的地，详见 [12_v10_开发交接文档.md](12_v10_开发交接文档.md) 第 6 节；知识科普模块可继续扩展。
- **不在 v1.0**：小天体群、虚构星球、账号体系、社区、广告、付费订阅。
- **明确不做**：宇航员任务面板、出舱窗口、气闸、热控余量、装甲登陆器、通信延迟等任务运行简报；主界面不显示数据等级与离线估算标签。

---

## 2. 硬约束（所有开发必须遵守）

| # | 约束 | 落地位置 |
|---:|---|---|
| 1 | 一页屏结构：顶部天气场景加下方一页纵向滚动，不做底部 Tab、不做多主页并列 | `HomeScreen.kt` 单个 `LazyColumn` |
| 2 | 天气场景只在首屏上半部分：约 54% 视口，第一张卡从约 56% 高度开始 | `HeroHeightFraction = 0.54f`，Hero 内裁切 |
| 3 | 下滑时顶部出现实时背景模糊吸顶栏，约 112 至 120dp（含状态栏），底部 24dp 圆角 | `PinnedBlurHeader.kt`、`TopBlurBarHeight = 112.dp` |
| 4 | 深色色调对齐 09 至 12 参考截图：深蓝黑场景、深蓝黑静态内容区、深蓝灰半透明卡、白字、彩色天气图标、浅绿到暖黄橙温度条 | `XinghouTheme.kt`、`catalog_v10.json` |
| 5 | 主界面不出现数据等级 E0 至 E3、离线快照、随包快照、模型估算、情景估算、任务身份胶囊；来源与时间放在关于、数据说明或内部 metadata | 演示目录与 UI 文案审计脚本 |
| 6 | 所有主天体统一 6 张固定天气卡加 1 张生活建议卡；独立湿度卡、体感卡、风向罗盘删除 | `docs/08` 第 4 节、`DetailGrid` 与 `LifeAdviceCard` |
| 7 | 可着陆写地表温度；无法着陆写 1 bar 参考层或光球有效温度；非地球不伪造实时、官方预警、AQI | `CelestialBody` 的 `primaryMetricLabel` 与 `temperatureKind` |
| 8 | UI 文案禁止间隔号字符 U+00B7，分隔统一用空格或全角竖线；负数用数学负号 U+2212 | `TemperatureFormatter.kt` 与审计脚本 |
| 9 | 所有图片、图标、字体与参考截图不得直接打包小米、Google、NASA 等第三方专有素材 | 合规清单与资源审计 |
| 10 | 可扩展、可维护：页面只依赖 domain 接口，数据实现可替换，feature 独立；后续能扩展成科普 App | 多模块 Gradle 骨架 + 知识 feature |

---

## 3. UI 与交互

### 3.1 首屏

- **Hero Stage**：占视口顶部约 54%，高约 420 至 490dp。场景用深蓝黑渐变与轻量 Canvas 剪影或星点；底部 96dp 渐隐到内容区。内部从上到下为地点标题与下拉箭头、口径副行、148sp Light 主温度、状态行、环境胶囊。
- **内容区**：深蓝黑静态渐变，不做循环动画。依次为 3 日/3 周期卡、24 小时卡、2 列详情卡、生活建议 3×2 六宫格、星候知识入口、数据说明与来源入口。
- **底部悬浮**：左地点列表、中回到此刻/刷新占位、右添加地点；52dp 圆形半透明按钮，字符占位待换白线图标。
- **滚动吸顶**：下滑后顶部出现圆角模糊栏，标题位于栏底；点击回到地点选择。
- **动效**：仅 Hero 允许极轻循环动画；内容区只在首次可见时做一次性淡入或温度条绘制；减少动态效果时全部停用。

详细尺寸、色值、验收见 [03_动态天空与主题规范.md](03_动态天空与主题规范.md)。

### 3.2 页面与路由

| 路由 | 当前状态 | 说明 |
|---|---|---|
| `home` | 已实现骨架 | 单页长滚动，见 `HomeRoute` |
| `locations` | 已实现骨架 | 展示演示目录 8 个天体，点击切换并返回首页 |
| `knowledge` | 已实现骨架 | 展示 7 条科普知识卡片，为科普 App 的最小入口 |
| 15 日/15 周期 Sheet | 未实现 | 3 日卡按钮目前是占位 |
| 设置与关于 | 未实现 | 承载单位、通知、数据说明、许可、隐私 |
| 数据说明与来源 | 未实现 | 首页仅有一个文字入口，跳转知识页；正式开发独立页面 |
| 晨昏线地图、对比、空间天气 | 未实现 | 后续阶段 |

### 3.3 统一卡片与知识扩展

- 卡片顺序与模块见 [08_v10_离线数据包与极简天气UI方案.md](08_v10_离线数据包与极简天气UI方案.md) 第 4 节。
- 科普 App 方向：`feature:knowledge` 独立存在；后续可在 `KnowledgeEntry` 上增加分类、关联天体、图文段落、知识图谱与收藏，不影响天气页。当前知识条目只有 `id/title/subtitle/body/relatedBodyId`。
- 首页的「星候知识」入口是唯一的科普入口；不在首屏堆叠知识卡片。

---

## 4. 技术架构

### 4.1 骨架现状

```text
:app                    应用壳、Activity、NavHost、手动依赖容器
:core:model              纯 Kotlin 领域模型 CelestialBody / SceneSpec / KnowledgeEntry
:core:domain             仓库接口、用例、TemperatureFormatter 与单元测试
:core:data               演示目录 DTO、asset 读取、离线仓库实现、XinghouData 装配
:core:designsystem       深色 token、主题、GlassCard、TempRangeBar、PinnedBlurHeader、WeatherGlyph、FloatingDock
:feature:weather         首页路由、HomeViewModel、HomeScreen、Hero 与各卡片
:feature:locations       星球与地点列表页
:feature:knowledge       星候知识列表页
```

依赖方向：

```text
app -> feature:* -> domain -> model
app -> data -> domain -> model
feature:* -> designsystem -> model
```

约束：feature 不直接依赖 data 实现；data 实现 domain 接口；模型模块不依赖 Android；designsystem 不依赖 data 与 domain。

### 4.2 版本基线

| 项 | 当前骨架 | 说明 |
|---|---|---|
| 构建 | Gradle Wrapper 8.9 + Kotlin DSL + Version Catalog | wrapper 脚本与 jar 已下载，未在本机运行 |
| AGP | 8.7.3 | 需要 Android Studio Ladybug 或更新版本 |
| Kotlin | 2.0.21 | 配套 Compose 编译器插件 |
| Compose BOM | 2024.09.00 | Material 3 与 Foundation |
| compileSdk / targetSdk / minSdk | 35 / 35 / 26 | 与旧文档 36 不一致，首次同步确认 |
| JDK | source/target 17 | 本机只有 JDK 25，需要 Android Studio 自带 JDK 17 或另装 |
| 依赖 | core-ktx 1.13.1、activity-compose 1.9.2、lifecycle 2.8.6、navigation-compose 2.8.3、kotlinx-serialization-json 1.7.3、coroutines 1.9.0 | 未同步验证 |

### 4.3 依赖注入与数据流

- 现阶段用手动装配：`XinghouApplication` 持有 `XinghouContainer`，容器创建 `XinghouData` 并暴露 `WeatherRepository`、`KnowledgeRepository`；`HomeViewModel` 通过工厂拿用例。
- 正式开发可迁移 Hilt 或保留手动装配；迁移时只需把 `XinghouContainer` 属性改成 `@Provides`，页面与仓库接口不变。
- 数据流：`catalog_v10.json` → `CatalogAssetLoader` → `OfflineWeatherRepository` / `OfflineKnowledgeRepository` → domain 用例 → ViewModel `StateFlow` → Compose。
- 当前局限：仓库构造时同步读取 asset（主线程风险）；两个仓库各自读一次目录；选择天体只保存在内存 `StateFlow`，重启丢失；`refreshEarth()` 是空实现。
- 后续网络方案：增加 `core:network` 与 BFF 代理；地球实时源、SWPC、官方预警通过受控 HTTPS 域名访问；离线回退读取本地缓存；来源与更新时间只写入 metadata 与数据说明页。

### 4.4 统一数据模型

当前骨架模型在 `core/model/src/main/kotlin/com/xinghou/core/model/CelestialBody.kt`，包含：

- 天体基础信息：`id`、`nameZh`、`nameEn`、`bodyType`、`landable`、`primaryMetricLabel`、`temperatureKind`；
- 当前读数：`locationName`、`condition`、`temperatureC`、`highC`、`lowC`、`environmentPill`；
- 视觉：`scene` 的 8 个色值与场景类型；
- 列表：`forecast`、`hourly`、`details`、`advice`、`knowledgeIds`。

正式版需要补：点位坐标与类型、本地时间与天文状态、`Provenance` 内部 metadata（来源、证据层级、观测时间、抓取时间、模型版本、不确定度、许可）、预警与风险、多日/15 日序列、知识层级结构。内部证据层级可以保留用于数据管理，但主界面不展示等级标签。

### 4.5 离线数据

- 当前演示目录：`core/data/src/main/assets/offline/catalog_v10.json`，8 天体、7 条知识，由 `scripts/build_demo_catalog_v10.py` 生成。
- 旧 v0.8 包：`data/processed/offline_bundle_v08/`，保留作迁移输入；存在旧地球 34 城与 72 点冲突、旧任务字段、无逐小时等问题。
- 正式 v1.0 包应统一 manifest、统一 72 点地球点位、去除旧任务字段、补齐太阳/天王星/海王星/系外行星与知识内容，再打包为 Android asset 或下载包。

### 4.6 本地验证

本机 Windows 环境有 Python 3.13.16、JDK 25、Node、PowerShell 7.6.4，没有 Android Studio、Android SDK、Gradle 缓存与 `adb`。因此：

- 可运行 `python scripts/audit_v10.py`、Python 语法检查与 JSON 校验；
- 不能在当前环境编译 APK；
- 首次在 Android Studio 打开后先同步 Gradle，再修编译错误并跑 `gradlew.bat :app:assembleDebug` 与单元测试。

---

## 5. 开发计划

| 阶段 | 内容 | 完成标志 |
|---|---|---|
| P0 收口与验证 | 在 Android Studio 同步工程，解决编译问题，产出可运行 debug APK；实现真实背景模糊吸顶；补全数据说明页 | 首屏与下滑在真机对齐参考截图；`assembleDebug` 通过 |
| P1 数据收口 | 合并旧离线包冲突，补太阳/天王星/海王星/12 系外行星与完整点位；生成 v1.0 manifest 与全量知识条目 | 数据校验脚本通过；APK 可读新目录 |
| P2 核心功能 | 15 日 Sheet、地点搜索与管理、设置与关于、数据说明、逐小时与多日真实序列、Hero 动画 | P0 缺口全部关闭 |
| P3 地球联网与合规 | BFF 代理、Open-Meteo 许可落地、缓存与回退、官方预警、中文许可页 | 署名与隐私合规可查 |
| P4 扩展与发布 | 晨昏线地图、对比、空间天气、知识分类与知识图谱、桌面小组件、无障碍与性能基线 | 上线检查表通过 |

详细缺口与优先级见 `docs/11`，交接步骤见 `docs/12`。

---

## 6. 验收指标

- 主界面 8 个演示天体可切换，首屏、下滑、吸顶与卡片无布局跳动。
- 深色场景只在首屏顶部约 54% 出现；下滑后顶部模糊栏能清楚表现背景被模糊。
- 主温度默认 148sp Light（两位数字 142 至 154sp；长负数自适应缩小），320dp 宽与 200% 字体不截断。
- 主界面、演示目录与 UI 规范中无禁用标签、任务用语与间隔号字符。
- 知识入口可进入知识页；后续科普扩展不修改天气页接口。
- 数据来源、更新时间、许可、模型版本可在关于或数据说明页查得。
- 构建：`gradlew.bat :app:assembleDebug`、`:core:domain:test` 通过；后续补 Compose UI 与截图基线。

---

## 7. 风险、合规与待拍版

### 7.1 主要风险

| 风险 | 影响 | 对策 |
|---|---|---|
| 本机无 Android SDK 与 Gradle 缓存 | 骨架未编译，首次同步可能出现版本或导入错误 | 交接文档列为首要步骤；预留 1 天修同步问题 |
| 真实背景模糊在旧系统能力有限 | API 26 至 30 只能退化 scrim | API 31 及以上优先真模糊，旧系统保底可读 |
| 演示数据与旧 v0.8 包不一致 | 误把演示值当正式数据 | 文档与构建脚本标明演示目录；P1 数据收口 |
| 证据标签与沉浸感冲突 | 用户要求去掉主界面标签，但合规署名仍需要 | 主界面去标签，关于与数据说明承载来源与许可 |
| 公开仓库或发布时带参考截图 | 版权风险 | 参考截图目录不打包；公开前删除或加入忽略 |
| 商业 API 许可未拍版 | 上线合规风险 | 先非商业原型；上线前确认 Open-Meteo 商用或换源 |
| 旧任务字段残留 | 文案回潮 | 审计脚本检查禁用词；正式目录生成时删除旧字段 |

### 7.2 合规清单

- 不复制小米、澎湃 OS、Google Pixel Weather、Apple Weather 的名称、图标、字体、截图素材或专有实现。
- Open-Meteo 免费层非商业且需署名，商业发布前确认许可或替换。
- NASA、USGS、IAU、PDS、NOAA、中国气象局、LMD/CNRS 等资料需署名且不得暗示官方背书。
- 非地球不称实时、官方预警、AQI；不把气候态或情景包装成实测。
- 参考截图只做内部设计对照，不进入 APK、应用商店截图或公开仓库。

### 7.3 待用户拍版与已拍版记录

**2026-12-23 已拍版**：非商业优先、仅中文与英文、先不建 BFF、精选点位需覆盖各种气候情况（不压缩到 20 至 30 点）、保留 15 日 Sheet 且对齐参考图 `06_15day.png`、不做 `extreme_objects` 温度图鉴、不做金星 50/60 km 参考层（保留气态巨行星 1 bar 与太阳光球口径）、compileSdk 保持 35、保留手动 `XinghouContainer`。完整结论与待补确认项见 [12_v10_开发交接文档.md](12_v10_开发交接文档.md) 第 6 节。

以下为原始待拍版清单（来自 `docs/09`，保留作追溯，以上述拍版结论为准）：

1. 正式产品商业或非商业？决定 Open-Meteo 是否可用免费层。
2. 中国区优先还是全球优先？决定默认语言、点位与数据源。
3. 是否接受自有 BFF 代理与 API Key 管理？
4. 地球 72 点是否补中亚、中美洲、太平洋岛国？
5. 是否保留 15 日 Sheet、预警、雷达、分钟降水、站点 AQI？
6. 是否保留 `extreme_objects` 温度图鉴？
7. 金星 50/60 km 参考层是否正式加入点位表？
8. 是否接受骨架的 compileSdk 35 基线，还是首次同步时升到 36？
9. 是否迁移 Hilt，还是保留手动 `XinghouContainer`？

---

## 8. 文档索引

| 文档 | 内容 |
|---|---|
| [01_行星温度与气候建模规格.md](01_行星温度与气候建模规格.md) | 天文几何、点位、模型公式、PHSI、沙尘暴分级 |
| [02_数据抓取与校对报告.md](02_数据抓取与校对报告.md) | 来源清单、本地库存、校验与失败记录 |
| [03_动态天空与主题规范.md](03_动态天空与主题规范.md) | v1.0 深色首页、54% Hero、模糊吸顶、色板与验收 |
| [04_v06_气候模型与回测报告.md](04_v06_气候模型与回测报告.md) | 火星紧凑模型、MEDA 回测、太阳/地球/系外决策 |
| [05_v06_生活建议与模块精简评估.md](05_v06_生活建议与模块精简评估.md) | 生活建议、模块评估、A/B/C 方案 |
| [07_v07_全球点位与统一模块方案.md](07_v07_全球点位与统一模块方案.md) | 72 点、6 卡加 1 建议卡、系外行星 |
| [08_v10_离线数据包与极简天气UI方案.md](08_v10_离线数据包与极简天气UI方案.md) | 演示目录、离线包、文案规则、6 卡映射 |
| [09_v09_地球联网API与全量缺口审计.md](09_v09_地球联网API与全量缺口审计.md) | Open-Meteo 限制、API 对照、成本与缺口 |
| [10_v10_工程架构与骨架说明.md](10_v10_工程架构与骨架说明.md) | 模块、文件、数据流、扩展方式、首次打开步骤 |
| [11_v10_交叉审计与缺口清单.md](11_v10_交叉审计与缺口清单.md) | 逐条证据、P0/P1/P2 缺口、审计脚本结果 |
| [12_v10_开发交接文档.md](12_v10_开发交接文档.md) | 交接状态、第一步清单、决策记录、工作流切换说明 |
| [ui_reference/README.md](ui_reference/README.md) | 12 张参考截图观察与色值采样 |
| [ui_concept/README.md](ui_concept/README.md) | 历史概念稿索引 |
| [archive/README.md](archive/README.md) | 旧文档归档索引 |
| `data/processed/`、`data/raw/`、`scripts/` | 数据与可复现脚本 |