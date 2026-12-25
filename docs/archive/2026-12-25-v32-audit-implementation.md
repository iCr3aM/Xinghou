# 星候 v3.2 用户复核审计实施计划

> **2026-12-25 v3.3 更新（执行顺序以新计划为准）**：B0–B2 已按本文件落地并保留完成记录；B3 仅完成第一阶段，第二阶段（T3.2 剩余迁移与守卫）与 B4–B9 已并入 [2026-12-25 v3.3 统一实施计划](2026-12-25-v33-unified-plan.md)（C1/C3/C5/C9–C13），并与第二轮用户反馈的新批次 C0–C13 统一排序。本文件作为 v3.2 历史计划与 B5–B8 任务细节参考保留，**不再作为当前顺序入口**；最新审计与红线见 `docs/14` 0A 节。

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 按用户 2026-12-25 拍板完成 v3.2 全部审计项：未来导向预警/风险提示引擎、15 日方案 A、24h/文案命名、字体 Token 收口、仪表网格重构、随机推荐与搜索性能、数据说明精简、环境折算模块、特殊天体概率回测。

**Architecture:** 先修数据/领域层（预警/风险规则注册表、特殊天体周期与概率、名称与物理字段），再改设计系统（字体适配、仪表几何、Sheet 容量），最后逐页接 UI 并补守卫/截图；每批可独立编译、测试、提交。

**Tech Stack:** Kotlin 2.0.21、Compose BOM 2024.09.00（评估升级 Foundation 1.8+ `TextAutoSize`，离线不可用则用 `TextMeasurer` 实现同接口）、Gradle Wrapper 8.9/AGP 8.7.3、JDK 17、Python 3.12（守卫/生成脚本）、离线零权限。

**Spec:** `docs/14_v10_全量交叉审计与下一步待办.md` 第 0 节（0.1–0.7）；配套现行规范 `docs/03_动态天空与主题规范.md`、`docs/01_行星温度与气候建模规格.md`、`docs/08_v10_离线数据包与极简天气UI方案.md`。

## Global Constraints

- 完全离线、零权限：Manifest 不申请 INTERNET，运行时代码不引入网络 API；不引入联网依赖。
- 文案：简体中文；不出现 U+00B7 间隔号；主界面不使用「模拟、模型、离线模型、参考层、情景、估算、预估、非实时、仅参考、机制、规则、电脑、AI、NPC、E0–E3、气闸、出舱窗口、通信延迟」等禁词（以 `scripts/audit_v10.py` 实际 `BANNED_UI_TERMS` 与同步后的词表为准）；不伪造气象台署名；删除「星候预警」全部出现。
- 数据诚实：缺失显示「—」或隐藏；AQI 不伪造；派生量标注参考口径；概率仅使用有依据/可回测的值，否则降级为「监测」不给百分比。
- 布局：移动端优先；8pt 网格；页边距 20dp（宽屏 24dp）、区块 24dp、条距 12dp、行距 8dp、内边距 16dp、最小触控 48dp；200% 字号与 320dp、平板 200%、横屏逐项实测，不截断关键文本。
- 每批：先失败测试/守卫 → 最小实现 → 全量相关守卫/测试 → 两轮独立只读交叉审计 → 截图核验（涉及 UI 时）→ 本地 `git commit`（不 push），提交信息含任务数/失败数/耗时证据。
- 守卫基线（本轮开始前）：`audit_v10` 132/132、`audit_deep` 107/107、`audit_metrics` 10/10、`audit_contrast` 14/14、`audit_data_depth --strict` 9/9、`verify_mars24` PASS、`:core:domain:test` 59/59。

## 构建与验证命令（PowerShell）

```powershell
$env:JAVA_HOME='C:\Users\DoAiN\.jdks\jdk-17.0.21.1+2'
$env:ANDROID_HOME='F:\Cr3aM\Desktop\temperatureAPP\.android-sdk'
$PY='C:\Users\DoAiN\AppData\Local\Programs\Python\Python312\python.exe'
.\gradlew.bat :app:assembleDebug :core:domain:test --offline --no-daemon --console=plain
& $PY scripts\audit_v10.py
& $PY scripts\audit_deep.py
& $PY scripts\audit_metrics.py
& $PY scripts\audit_contrast.py
& $PY scripts\audit_data_depth.py --strict
& $PY scripts\verify_mars24.py
```

## 文件结构与职责（新增/大改）

| 文件 | 职责 |
|---|---|
| `core/model/.../AtmosphericModels.kt` | `WeatherAlert` 扩展 `kind/category/certainty/persistent`，删除 `source`；`AlertInput` 增补汇总量 |
| `core/domain/.../alerts/HazardContext.kt` | `HazardContext` 与 `HazardResult`、`HazardRule` 接口、风险等级/类别枚举 |
| `core/domain/.../alerts/rules/EarthRules.kt` 等 | 按天体族拆分的规则（Earth/Mars/Airless/Venus/Giant/Titan/Exoplanet/DeepSpace/Compound） |
| `core/domain/.../alerts/AlertEngine.kt` | 规则注册表、排序去重、稳定时间戳、有效期；不再硬编码概率 |
| `core/domain/.../climate/SpecialWeatherEngine.kt` | Profile 周期/类型修复，`EVENT/WATCH` 与概率/证据字段 |
| `core/domain/.../destinations/FeaturedDestinations.kt` | 进程级 `RecommendationSession` 分层随机抽样 |
| `core/domain/.../destinations/DestinationSearchIndex.kt` | 预归一化不可变索引（新建） |
| `feature/locations/.../DestinationSearchState.kt` | 防抖 + 后台搜索结果状态（新建） |
| `core/domain/.../env/EnvironmentConverter.kt` | 温度/气压/重力/重量/本地日/通信时延纯函数（新建） |
| `core/designsystem/.../component/AdaptiveText.kt` | 角色化自适应文本（替代启发式 `FitText`，新建） |
| `core/designsystem/.../theme/tokens/ComponentTokens.kt` | 仪表、15 日列表行、搜索/换算等新 token |
| `core/designsystem/.../component/instrument/InstrumentGauges.kt` | 全宽仪表绘制（取代固定 48dp/112×24dp） |
| `feature/weather/.../sheet/FifteenDaySheet.kt` | 方案 A：顶部趋势带 + 竖向每日列表 + 行内展开 |
| `feature/weather/.../home/WeatherAlertCard.kt` | 级别图标、预警/风险/监测标签、多条入口、无来源署名 |
| `feature/weather/.../home/InstrumentGrid.kt` | 2×2 等高/对齐/全宽仪表 |
| `feature/settings/.../SettingsScreen.kt` | 数据说明约 14 行 + 折叠公有领域 |
| `scripts/build_attribution.py`、`build_catalog_v10.py`、`build_earth_points_v07.py`、`build_special_catalog.py`、`build_reference_data.py`、`backtest_offline.py` | 数据与署名的唯一生成源；不手改 JSON/attribution |
| `scripts/audit_*.py` | 同步旧断言并新增守卫（先证伪旧实现） |

---

## Batch B0：文档回填与计划（已完成，本轮提交）

- [x] 拍板回填 `docs/14` 0.3；新增 0.6 未来风险体系、0.7 批次总表。
- [x] 新增本计划文档。
- 验证：`audit_v10.py` 132/132。
- Commit：`docs: 回填 v3.2 拍板、未来风险提示体系与实施批次计划`。

---

## Batch B1：预警/风险模型与规则引擎 + 删除署名（T03/T04/T12 口径）

**Files:**
- Modify: `core/model/src/main/kotlin/com/xinghou/core/model/AtmosphericModels.kt`（`AlertSeverity` 保留，新增 `HazardKind`、`HazardCategory`、`AlertCertainty`；扩展 `AlertInput`/`WeatherAlert`，删除 `source`）
- Create: `core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/HazardContext.kt`、`rules/` 下拆分规则模块
- Modify: `core/domain/.../alerts/AlertEngine.kt`、`AtmosphericEnricher.kt`、`SpecialWeatherEngine.kt`、`core/data/.../OfflineWeatherRepository.kt`
- Modify: `feature/weather/.../home/WeatherAlertCard.kt`（最小适配：移除来源行、支持 kind 标签，详情列表在 B4 完整重构）
- Test: `core/domain/src/test/.../climate/AtmosphericDepthTest.kt`、新建 `alerts/AlertEngineTest.kt`、更新 `SpecialWeatherEngineTest.kt`
- Guards: `scripts/audit_deep.py`（`650` 行附近预警守卫）、`scripts/audit_v10.py`（`517`）、`docs/03`/`README.md`/设计文档同步

**Interfaces（本批落定的核心签名）:**
```kotlin
enum class HazardKind { WARNING, RISK, WATCH }
enum class HazardCategory { THERMAL, ATMOSPHERE, WIND, RADIATION, ACTIVITY, ORBITAL, ENVIRONMENT }
enum class AlertCertainty { OBSERVED, LIKELY, POSSIBLE, WATCHING }

data class WeatherAlert(
    val id: String,
    val dedupeKey: String,
    val kind: HazardKind = HazardKind.WARNING,
    val category: HazardCategory = HazardCategory.ENVIRONMENT,
    val title: String,
    val severity: AlertSeverity,
    val certainty: AlertCertainty? = null,
    val updatedAtMillis: Long,
    val validFromMillis: Long? = null,
    val expiresAtMillis: Long? = null,
    val onsetText: String? = null,
    val probabilityPct: Int? = null,
    val body: String,
    val action: String? = null,
    val persistent: Boolean = false,
)

interface HazardRule {
    val id: String
    fun evaluate(ctx: HazardContext): List<HazardResult>
}

object AlertEngine {
    val rules: List<HazardRule>
    fun generate(
        input: AlertInput,
        nowMillis: Long,
        previous: Map<String, WeatherAlert> = emptyMap(),
    ): List<WeatherAlert>
}
```
`AlertInput` 增补（均带默认值，避免破坏现有构造）：`bodyType: String = ""`, `highK: Double? = null`, `lowK: Double? = null`, `precipMm: Double? = null`, `pressureHpa: Double? = null`, `yesterdayLowC: Int? = null`, `forecastHighsC: List<Int> = emptyList()`, `forecastLowsC: List<Int> = emptyList()`, `diurnalRangeK: Double? = null`, `localSolarPhase: Double? = null`。

**Tasks:**
- [ ] **T1.1 删除 `source`/「星候预警」并先写失败测试**
  - 在 `WeatherAlert` 移除 `source`；`AlertEngine`、`AtmosphericDepthTest.kt:155`、`WeatherAlertCard.kt:104-108,136-140` 删除引用。
  - 新增守卫：UI 源码与 `AlertEngine` 运行时字符串不含「星候预警」；`docs/03` 更新「来源」表述为「时间与范围」。`audit_v10.py:517` 改为断言 `docs/03` 含「风险提示」等新口径而非「星候预警」。
  - 验证：`:core:domain:test` 失败于旧断言 → 修改实现后通过；`audit_v10`/`audit_deep` 同步。
- [ ] **T1.2 `HazardContext` 构建 + 规则注册表**
  - `AtmosphericEnricher.enrich` 填充 `AlertInput` 新字段（含 `metrics.precipMm`、`pressureHpa`、`yesterday.lowC`、`forecast15` 高一低温列表、`diurnalRangeK`）。
  - `OfflineWeatherRepository.bodyWithWeather` 维护 `alertStateCache: MutableMap<String, List<WeatherAlert>>`，调用 `AlertEngine.generate(input, now, previousByDedupeKey)`；`updatedAtMillis` 仅在标题/正文/级别/概率变化时更新，内容不变沿用上次时间；`expiresAtMillis = onset + duration`。
  - 排序：`severity` 降序 → `certainty`（OBSERVED>LIKELY>POSSIBLE>WATCHING）→ `kind`（WARNING>RISK>WATCH）→ `dedupeKey` 稳定排序。
- [ ] **T1.3 通用规则实现**
  - `EarthRules`：
    - 高温：`forecastHighsC` 连续三天 ≥35 → `NOTICE`「高温黄色预警」；今日/24h ≥37 → `WARN`「高温橙色预警」；≥40 → `SEVERE`「高温红色预警」。
    - 寒潮：有 `yesterdayLowC` 与 `forecastLowsC` 时按 CMA 48h/24h 降幅与低温阈值分级（蓝/黄/橙/红）；数据不足 → `RISK`「降温风险」（不冒充寒潮）。
    - 大风：平均风速阈值 10.8/17.2/24.5/32.7 m/s 对应蓝/黄/橙/红「大风预警」，正文注明按平均风力、模型无阵风。
    - 降水/降雪：若 `precipMm` 达到国标阈值才用官方样式；当前模型不达标 → `RISK`「降水风险」/「降雪风险」，不再以概率冒充「强降水/雨雪黄色预警」。
    - 环境：UV（`metrics.uvIndex >= 8`）→ `RISK`「强紫外线风险」；高海拔（`elevationM >= 2500`）→ `RISK`「高海拔风险」；`model == DEEP_SEA` → `persistent`「深海高压环境提示」。
  - `MarsRules`：沙尘 τ≥0.5/1.2/3.0 或 dust≥0.3/0.6/1.0 → `RISK`「扬尘风险/沙尘风险/强沙尘风险」；`lowC <= -80/-100` → 严寒风险；`diurnalRangeK >= 60/90` → 昼夜温差风险；`wind.speed >= 20/30` → 强风风险。
  - `AirlessRules`（Moon/Mercury）：昼夜温差、严寒/高温、强辐射按阈值给 `RISK`，物理恒定量（真空/无大气）为 `persistent` `ENVIRONMENT`。
  - `VenusGiantRules`：金星高温/高压/硫酸云低能见度 → `persistent` 环境提示（不再每日黄色预警）；巨行星强风按参考风速阈值 → `persistent`/`RISK`，文案去「浮空平台」。
  - `TitanRules`：甲烷雨按相位/条件触发（修复 `precipProbabilityPct=0` BUG）→ `RISK`「甲烷雨风险」；橙色霾/低能见度、严寒、长夜/光照不足。
  - `ExoplanetRules`：潮汐锁定昼/夜侧极端温度、铁雨/玻璃雨相位窗口、恒星辐射/云层遮蔽。
  - `DeepSpaceRules`：黑洞/AGN/X 射线双星 `WATCH`「高能耀发监测」、磁星 `WATCH`「磁暴监测」、再发新星 `WATCH`「再发新星监测」（不给日期/概率）；周期对象（SS 433 进动 162.4d、V404 6.5d、Cyg X-1 5.6d 等）用真实周期相位输出 `RISK`/`WATCH`；无可靠概率时不填 `probabilityPct`。
  - `CompoundRules`：火星强风+高尘升一级；地球高温+UV 合并首条；文本模板去任务/站体词（「掩体/防护服/留在舱内」等）。
- [ ] **T1.4 特殊天体 Profile 周期/类型口径修复**
  - `SpecialWeatherEngine`：SS 433 拆 `orbitalPeriodDays=13.08` 与 `precessionDays=162.4`（天气相位采用 162.4d 进动，详情/ pill 一致）；V404 6.5d 轨道与爆发分离；T CrB/RS Oph `forecastKind="EVENT"` 不按年周期；Titan `periodHours=15.945*24`；KELT-9b `35.54h`；crab_pulsar/crab_nebula 自转/脉冲与天气相位分离；`probability()` 不再返回任意正弦：未校准对象返回 `null` 并以 `WATCH`/`监测中` 输出（B8 再接入校准模型）。
  - `FifteenDaySheet`/`HourlySection`/`InstrumentGrid`/`ProcessCard` 对 `probability=null` 做隐藏/监测降级（为 B4 铺路）。
- [ ] **T1.5 测试与验证**
  - 新建 `AlertEngineTest`：每类阈值边界、土卫六触发、有效期 `onset+duration`、同内容稳定 `updatedAt`、多预警排序、无 `星候预警`、无伪概率。
  - `AtmosphericDepthTest` 改断言 `earthAlerts` 包含高温/大风风险且无 `source`；`SpecialWeatherEngineTest` 断言周期/`forecastKind`/无未校准百分比。
  - 运行：`gradlew :core:domain:test :app:assembleDebug --offline`；五守卫全跑；修复回归。
  - Commit：`feat(alerts): 重构未来风险提示引擎、修复预警口径并移除星候预警署名`。

### B1 执行记录（2026-12-25 已完成）

- 完成：删除 `source`/「星候预警」；新增 `HazardKind/HazardCategory/AlertCertainty/persistent`；`AlertEngine` 规则注册表 + Earth/Mars/Airless/VenusGiant/Titan/Exoplanet/DeepSpace 规则；稳定 `updatedAt`/`expiresAt` 与 `onset+duration`；`HomeScreen` 持久化过滤与 60s 时钟；特殊天体周期/类型修复（SS433 162.4d、V404 6.5d、T CrB/RS Oph EVENT 低态监测、Titan 15.945d、KELT-9b 35.544h）；特殊目录生成脚本与 JSON 同步；`ProcessCard` 甲烷分支去除伪概率；文档/守卫同步。
- 交叉审计修订：修正 `yesterdayLowC` 真实链路、`stabilize` 有效期冻结/过期重置、Titan 伪概率、T CrB/RS Oph 相位伪造爆发、V404/Cyg X-1 周期伪造 X 射线暴、首页常驻提示排序与展示、Earth 高温 24h 窗口、Mars dust 阈值、Airless 高温/严寒可达性、Exo 静态触发；补齐特殊目录同步守卫。
- 验证：`:core:domain:test` 73/73（含新增 `AlertEngineTest`）；`:app:assembleDebug` BUILD SUCCESSFUL；`audit_v10` 132/132、`audit_deep` 107/107、`audit_metrics` 10/10、`audit_contrast` 14/14、`audit_data_depth --strict` 9/9、`verify_mars24` PASS。
- 推迟至后续批次：全量 UI 多预警/级别图标（B4）、完整回测与周期来源链接登记（B8）、Plan 中 `CompoundRules` 独立文件（目前复合升档内联于 MarsRules / 地球高温与 UV 各自输出）。

---

## Batch B2：15 日方案 A + 24h 列宽 + 命名/文案预算（T05/T06）

**Files:**
- Modify: `feature/weather/.../sheet/FifteenDaySheet.kt`、`core/designsystem/.../component/XinghouSheet.kt`、`core/designsystem/.../theme/tokens/ComponentTokens.kt`、`LayoutTokens.kt`
- Modify: `feature/weather/.../home/HourlySection.kt`、`ThreeDaySection.kt`（如共用列宽）
- Data/scripts: `scripts/build_catalog_v10.py`、`scripts/build_earth_points_v07.py`、`scripts/build_special_catalog.py`、`core/data/.../CatalogDto.kt`、`core/model/.../CelestialBody.kt`、`feature/locations/.../ManageDestinationsScreen.kt`/`AddDestinationScreen.kt`/`HomeHero.kt`（短名/副标题）
- Tests: `core/domain/.../destinations/DestinationSearchTest.kt`、新建 `FifteenDayLayoutTest.kt`（纯布局计算抽出）；新增 `scripts/audit_text_budget.py` 或并入 `audit_deep.py`
- Guards: `audit_deep.py:110-124,635,641-644`、`audit_v10.py:418,531-543`、`audit_metrics.py:28-38,160-175`

**Interfaces:**
```kotlin
// 15 日行视图模型（纯 Kotlin，可单测）
data class FifteenDayRow(
    val label: String, val dateText: String, val condition: String, val nightCondition: String,
    val glyph: WeatherGlyphKind, val nightGlyph: WeatherGlyphKind,
    val highText: String, val lowText: String, val highK: Double, val lowK: Double,
    val windText: String, val windDirectionDeg: Int?, val probability: Int?,
    val isToday: Boolean, val isYesterday: Boolean,
)
fun fifteenDayRows(body: CelestialBody, unit: TemperatureUnit): List<FifteenDayRow>
```
- [ ] **T2.1 命名清理（数据/模型/脚本/文档）**
  - `catalog_v10`: `earth_mariana` 的 `nameZh` 改为 `马里亚纳海沟`，`aliases` 保留 `挑战者深渊/Mariana Trench/Challenger Deep`；`displayTitle` 自动变 6 字。
  - 新增 `BodyDto/CelestialBody` 可选字段 `shortNameZh: String = ""`、`subtitleZh: String = ""`；`displayTitle` 优先 `shortNameZh`；带空格地球地名在生成脚本里显式配置「主名 + 副标题」（如 `南极点` + `阿蒙森-斯科特站`、`因萨拉赫` + `撒哈拉腹地`），特殊长名用短名 + 副标题（如 T CrB → 短名「北冕座T」/副标题「T Coronae Borealis」等，生成脚本配置表决定）。
  - `kepler_snr` 改名「开普勒超新星遗迹」；同步 `build_special_catalog.py:84`、`catalog_special_v11.json`。
  - 同步 `docs/00:25`、`docs/08:11,68`、`README.md:64`、`earth_reference_points_v07.json`/live sample、`audit_v10.py:531-543` 断言、`DestinationSearchTest` fixture。
- [ ] **T2.2 15 日 Sheet 方案 A**
  - `XinghouSheet` 增加 `minHeightFraction: Float? = null` 与 `fillHeight` 能力（宽度仍 `sheetMaxWidth=560dp`）；15 日调用 `heightFraction=0.94f` 且最小高度使其实际撑满可用高度（≥0.86 屏高），仍可滚动。
  - 顶部保留 96–120dp 双曲线趋势带（Canvas 保留高温实线/低温虚线，可横向对齐全部 16 日）；下方 `LazyColumn`/可滚动 `Column` 渲染 16 行每日列表：日期/星期、图标、天气（maxLines=2 可换行）、低温/区间轨/高温、风（可隐藏次要）；今日行高亮；点击行展开夜间天气/风向箭头/概率/补充信息；200% 字号自动增高行并允许两行文本。
  - 抽出 `FifteenDayRow`/布局计算供单测；`ComponentTokens.FifteenDay` 增 `rowHeight/bandHeight/trendHeight`，删除旧 `visibleColumns/todayColumnIndex` 依赖或保留仅供测试映射。
- [ ] **T2.3 24h 宽度列数与行高**
  - 新增 token `ComponentTokens.Hourly.minColumnWidth = 62.dp`；列数按 `((maxWidth + gap) / (minColumnWidth + gap))` 计算并限制 4–7；320dp 自动降 4 列；大屏/200% 不依赖 `fontScale > 1.35` 硬切（改用宽度与 B3 自适应文本）。
  - 风速/温度行改 `heightIn` + 实际文本行数，允许 2 行风场；`WeatherGlyph` 等对齐。
- [ ] **T2.4 文案长度守卫**
  - 扫描 `catalog_v10.json`+`catalog_special_v11.json`：显示名/副标题字符预算（中文按 1、拉丁按 0.55 折算列宽，普通标题 ≤12 中文字符宽、特殊长名有短名+副标题）、15 日 condition ≤7 字、wind 显示 ≤10 字符；接入 `audit_deep` 并在新条目/超限时报错。
- [ ] **T2.5 测试/守卫/截图**
  - 单测 `fifteenDayRows` 覆盖昨日+今天+15 日、夜间前缀去重、今日索引；`audit_deep`/`audit_v10`/`audit_metrics` 旧断言同步改写（15 日不再 `horizontalScroll`、不再 `visibleColumns=5`、挑战者深渊断言改别名）。
  - 截图：393dp、320dp、200%、平板 200% 的 15 日顶部/滚动/展开行、24h 5 列/4 列。
  - Commit：`feat(ui): 15日改为竖向列表方案A、24h宽度列数与命名清理`。

### B2 执行记录（2026-12-25 已完成）

- 完成：新增 `FifteenDayProjection`（16 行模型/今日索引/夜间前缀去重/单位格式化）与测试；`FifteenDaySheet` 改为方案 A（`fillHeight` 近全屏、112dp 趋势带、竖向列表、行内展开夜间/风/概率、今日高亮）；`XinghouSheet` 支持 `fillHeight`；`HourlySection` 按 `minColumnWidth=62dp` 自适应 4–7 列；`ComponentTokens.FifteenDay` 更新 `trendHeight/rowMinHeight`；命名清理：`earth_mariana`→「马里亚纳海沟」（挑战者深渊保留别名）、带空格地球地名主名+副标题、`kepler_snr`→「开普勒超新星遗迹」、特殊长名短名+副标题；`CelestialBody/CatalogDto/Repository` 增 `shortNameZh/subtitleZh`；同步脚本与 `catalog_v10.json`/`catalog_special_v11.json`、docs/00/03/08/README；守卫更新为 v3.2 15 日/24h/文案预算（`audit_deep` 109 项）。
- 验证：`:core:domain:test` 77/77；`:app:assembleDebug` 成功；`audit_v10` 132/132、`audit_deep` 109/109、`audit_metrics` 10/10、`audit_contrast` 14/14、`audit_data_depth --strict` 9/9、`verify_mars24` PASS。
- 遗留：15/24h 真机与 200% 截图将在 B9 统一采集/复核；字体自适应仍待 B3。

---

## Batch B3：字体 Token 收口 + 仪表网格重构（T07/T01）

**Files:**
- Create: `core/designsystem/.../component/AdaptiveText.kt`、`core/designsystem/.../theme/tokens/AdaptiveTextTokens.kt`
- Modify: `FitText.kt`（保留兼容或标记 deprecated）、`TypeScale.kt`、`ComponentTokens.kt`
- Modify: 所有 UI 调用 `autoFitSp/fitSp` 或裸 `fontSize` 的文件（`HomeHero`、`ThreeDaySection`、`HourlySection`、`FifteenDaySheet`、`LifeAdviceSection`、`LifeAdviceSheet`、`InstrumentGrid`、`ManageDestinationsScreen`、`AddDestinationScreen`、`PinnedBlurHeader`、`WeatherAlertCard`、`SettingsScreen`、`ProcessCard` 等）
- Modify: `InstrumentGrid.kt`、`InstrumentGauges.kt`
- Tests: 新增纯函数测试 `AdaptiveTextTest`/`InstrumentLayoutTest`；`audit_metrics`/`audit_deep` 新增几何与字号守卫

**Interfaces:**
```kotlin
enum class FitPolicy { WrapFirst, SingleLineFit, NoShrink }
data class AdaptiveRole(
    val base: TextStyle, val minSp: Float, val maxLines: Int, val policy: FitPolicy,
)
object AdaptiveTextTokens {
    val Title: AdaptiveRole // 例：base=PageTitle, minSp=11f, maxLines=2, WrapFirst
    val Body: AdaptiveRole
    val Caption: AdaptiveRole // minSp=10f
    val Numeric: AdaptiveRole
    val Metric: AdaptiveRole
    val HeroTemp: AdaptiveRole // SingleLineFit, 64..104
}
@Composable
fun XinghouText(
    text: String, role: AdaptiveRole, modifier: Modifier = Modifier,
    color: Color = LocalXinghouColors.current.inkPrimary,
    textAlign: TextAlign? = null,
): Unit
```
实现要求：`XinghouText` 用 `rememberTextMeasurer` 按当前 density（含系统 fontScale）实测；先按 base 字号在 `maxLines` 内换行，若放不下再逐级缩到 `minSp`；**不得除以 `fontScale`**；容器高度由内容决定（`heightIn` 而非固定 dp×fontScale）。若离线可升级 Compose BOM 到含 Foundation 1.8+，内部改用 `TextAutoSize.StepBased`，接口不变；升级失败则保持 `TextMeasurer` 实现（不阻塞）。

- [ ] **T3.1 角色表与 `XinghouText` 实现 + 测试**
  - 定义 6 类角色（PageTitle/SheetTitle/CardTitle/Body/Condition/Caption/Micro/NumericS/Metric/HeroTemp 映射见代码）；每个角色最小字号 ≥10–11sp（Hero 除外），行数/策略明确。
  - 单测纯函数部分：给定可用宽度与文本返回的角色适配方案；用 Compose 布局测试或截图验证 200% 下实际物理字号增大（同一文本宽度下，字号返回值不再随 fontScale 反比缩小）。
- [ ] **T3.2 全量迁移调用点**
  - 替换 `autoFitSp`/`fitSp` 与裸 `fontSize = ...sp`；`LifeAdviceSheet.kt:171` 裸 `11.sp/14.sp` 收口；`WeatherAlertCard` 补行高；`200%` 列数断点改由实际测量/宽度决定；移除 `fontScale` 乘法布局（Home/15 日/24h/3 日/管理）。
  - 新增静态守卫：扫描 `feature/`+`app/`+`core/designsystem` 数字字面量 `.sp`，只允许 `tokens/TypeScale.kt`、`AdaptiveTextTokens.kt`、`AdaptiveText.kt` 白名单；同步更新 `audit_v10.py:443`、`audit_deep.py:259-268`。
- [ ] **T3.3 仪表网格蓝图与实现**
  - 2×2 蓝图（内容宽 353dp、列距 24dp，单格 164.5dp）：顶发丝线 → 12dp → 标题行（14dp `MetricGlyph` + 6dp + 标题，行高 20dp）→ 8dp → 数值行（min 36dp）→ 说明区（预留 2 行，最小 32dp，实际内容增高）→ 12dp → 仪表区（整格宽、高 40–44dp，底对齐）→ 行内所有格等高（`IntrinsicSize.Min` 或 `ComponentTokens.Details.cellHeight = 164.dp` 统一）。
  - `InstrumentGauges` 改为 `Modifier.fillMaxWidth().height(44.dp)` 绘制（`HorizonArc/ArcGauge/CompassDial/ScaleTrack` 全部按可用宽高取尺寸，保留语义 `contentDescription`）；`ComponentTokens.Details.instrumentHeight` 改为 44dp 或删除旧常量；Special 四槽降级同骨架。
  - 4 列（内容宽 ≥540dp）复用同一蓝图。
  - 守卫：`audit_deep` 新增断言（引用新 token、`fillMaxWidth` 仪表、等高），且旧 48dp 固定实现无法通过；`audit_metrics` 增加仪表几何/字号最小下限。
- [ ] **T3.4 验证与截图**
  - 全页 393/320/200% 截图检查（Home 首屏/滚动/仪表/15 日/建议/管理/添加/设置）；单元/守卫全绿。
  - Commit：`feat(ui): 收口字体自适应token并重构仪表网格对齐与利用率`。

### B3 执行记录（2026-12-25 第一阶段完成，后续任务继续）

- 已完成：新增 `AdaptiveTextTokens`（角色表/最小字号 10–11sp/FitPolicy）与 `XinghouText`/`XinghouCaption`（`rememberTextMeasurer` 真实测量、不反向缩放）；`ComponentTokens.Details` 新增 `cellHeight=164dp`、`instrumentHeight=44dp`、`captionMinHeight=32dp`；`InstrumentGauges` 移除固定 48dp/112×24dp，全部按调用方尺寸铺满整格；`InstrumentGrid` 改为同行等高 `IntrinsicSize.Min` + 底对齐全宽仪表 + `XinghouText` 角色文本；docs/03 同步字体与仪表口径；`audit_deep` 110 项（新增字体/仪表守卫）。
- 验证：`:core:domain:test` 77/77；`:app:assembleDebug` 成功；`audit_v10` 132/132、`audit_deep` 110/110、`audit_metrics` 10/10、`audit_contrast` 14/14、`audit_data_depth --strict` 9/9。
- 待继续：其余页面（HomeHero/3 日/24h/15 日/建议/管理/添加/设置/预警）迁移到 `XinghouText`、裸数字 `.sp` 静态守卫、删除/降级 `FitText` 启发式；截图 393/320/200% 核验。

---

## Batch B4：预警详情多卡片 + 风险/概率展示（T02/T12 UI）

**Files:**
- Modify: `feature/weather/.../home/WeatherAlertCard.kt`、`HomeScreen.kt`、`feature/weather/.../sheet/FifteenDaySheet.kt`（B2 行展开概率）、`HourlySection.kt`、`ProcessCard.kt`
- Create: `core/designsystem/.../component/AlertGlyph.kt`（级别/类别图标）
- Tests/guards: `audit_deep.py:641-653` 与新多预警断言；截图

- [ ] **T4.1 预警/风险卡片与 Home 入口**
  - 卡片：级别图标（圆形徽章+感叹号/类别小图形，允许图标但保持简洁）、3dp 级别色条、标签（`预警`/`风险提示`/`监测`/`环境提示`）、标题、元信息（更新/提前量/有效期/概率仅非空）；删除来源行；正文/行动建议不截断。
  - HomeScreen：接收全部 alerts，过滤 `persistent=true` 不进首页（进详情环境提示组）；按 `AlertEngine` 排序取首条；存在多条时底部 48dp 文本入口「查看全部 N 条」；点击整卡或入口打开同一详情 Sheet。
- [ ] **T4.2 详情 Sheet 多卡片列表**
  - `AlertDetailSheet(alerts: List<WeatherAlert>, nowMillis: Long, onDismiss)`；统一 `XinghouSheet`（上限 94%、自适应高度、内容滚动），左对齐头「预警与风险」；分组：活跃预警/风险（排序）→ 持续环境提示（`persistent`）；每条卡片含级别图标/色条/标题/更新时间/有效期/概率（有则显示）/正文/行动建议/影响范围。
  - 关闭走 Sheet `dismiss()` 动画（B4 同时修 BackHandler 直接置空绕过动画的 P1 旧项：通过 `onDismissRequest` 内部状态统一，或公开 `requestClose`）。
- [ ] **T4.3 概率/风险展示口径**
  - 15 日行展开与 24h/ProcessCard：`probability != null` 且经 B8 校准标记后才显示「概率 X%」；未校准/`WATCH` 显示「监测中」或隐藏；ProcessCard 的「降水概率/云量」在有校准标志前改为中性表述（或仅显示云量/条件摘要）；`InstrumentGrid` 特殊对象概率说明用 `alerts.firstOrNull` 或最新校准字段。
- [ ] **T4.4 验证**
  - 单条/多条/仅环境提示/无预警四态测试与截图（393、320、200%）；TalkBack 语义；守卫断言 Home 含「查看全部」逻辑、详情接收列表、无「星候预警」。
  - Commit：`feat(alerts): 预警风险详情多卡片与级别图标、概率展示口径`。

---

## Batch B5：推荐随机 + 搜索性能（T08/T09）

**Files:**
- Modify: `core/domain/.../destinations/FeaturedDestinations.kt`、`AddDestinationScreen.kt`、`ManageDestinationsScreen.kt`、`XinghouNavHost.kt`/`XinghouContainer.kt`（传递进程级 session 或推荐 provider）
- Create: `core/domain/.../destinations/DestinationSearchIndex.kt`、`feature/locations/.../DestinationSearchState.kt`
- Modify: `DestinationSearch.kt`（兼容/委托索引）、`SceneThumbnail.kt`（并发上限/线程安全缓存）
- Tests: `FeaturedDestinationsTest.kt`、`DestinationSearchTest.kt`、新增 `DestinationSearchIndexTest.kt`

**Interfaces:**
```kotlin
class RecommendationSession(private val seed: Long) {
    fun featuredIds(allBodies: List<CelestialBody>, savedIds: Set<String>, count: Int = 16): List<String>
}
data class DestinationSearchIndex private constructor(...) {
    fun search(query: String, savedIds: Set<String> = emptySet(), featuredIds: Set<String> = emptySet()): List<SearchHit>
    companion object { fun build(bodies: List<CelestialBody>): DestinationSearchIndex }
}
@Composable
fun rememberDestinationSearchResults(
    index: DestinationSearchIndex, query: String, savedIds: Set<String>, featuredIds: Set<String>,
): State<List<CelestialBody>>
```
- [ ] **T5.1 推荐随机**
  - `XinghouContainer` 进程启动创建 `RecommendationSession(System.nanoTime())`；添加/管理两页共用同一 session（通过 NavHost 传参或 CompositionLocal，避免两页不一致）。
  - 抽样算法：从 128 条池分层——12 主天体各抽 1（若未排除后仍有）、特殊天体抽 2–4、其余随机补足到 16；先排除已添加，未添加不足 16 时回退补已添加；固定种子可测试；同一会话稳定。
  - 更新 `FeaturedDestinationsTest`（默认 4 处不再强制、种子分布/覆盖/无重复/会话稳定）；同步 `docs/03:67`、`docs/08:103`、`audit_deep.py:289-293,297`。
- [ ] **T5.2 搜索索引与防抖**
  - `DestinationSearchIndex.build` 预归一化每条的 clean/name/parent/aliases/tags/组合串，热路径无 `Regex(`、无 `Normalizer`；搜索排序/权重/单字保护与旧 `DestinationSearch` 行为一致，并保留旧测试语义。
  - `rememberDestinationSearchResults`：`remember(index, query,...)` + `produceState`（或 ViewModel 状态）内部 `delay(120); withContext(Dispatchers.Default) { index.search(...) }`，旧请求由 produceState 取消；输入框 `query` 保持即时；结果列表 `key`/`contentType` 稳定；不引入 `LaunchedEffect` 到 `AddDestinationScreen.kt`（守卫）。
  - 管理页/添加页改用该 helper；同步 `audit_deep.py:174,298` 索引入口断言。
- [ ] **T5.3 缩略图并发与缓存**
  - `ThumbCache` 改 `ConcurrentHashMap` 或 `synchronized`；`SceneThumbnail` 解码加 `Semaphore(4)`（协程库已有）或 worker 限制；保留 `produceState` 取消；管理页滚动不卡顿。
- [ ] **T5.4 测试与性能守卫**
  - 单测：旧搜索用例全通过；索引构建后查询不触发归一化（可用 counter/instrumentation 或静态扫描查询函数）；`FeaturedDestinationsTest` 种子固定断言；`audit_deep` 新守卫。
  - 简单性能脚本/单测：128 条索引 1000 次查询耗时上限（宽松阈值如 < 500ms，避免 CI 抖动）；记录到提交信息。
  - Commit：`feat(data): 推荐地点冷启动分层随机与搜索索引防抖优化`。

---

## Batch B6：数据说明精简 + 署名资源（T11）

**Files:**
- Modify: `scripts/build_attribution.py`、`feature/settings/src/main/res/raw/attribution.txt`（由脚本生成）、`feature/settings/.../SettingsScreen.kt`
- Guards: `audit_deep.py:554-557`、新增必署条目/主页面行数检查

**输出格式约定（脚本生成，Settings 解析）:**
```text
[REQUIRED]
场景参考 · earth_everest：Vyacheslav Argenberg（CC BY 4.0，https://creativecommons.org/licenses/by/4.0/，已裁切/调色）
...9 条...
界面字体 · Sarasa UI SC（SIL OFL 1.1，随包许可证 ...）
[PUBLIC]
...17 条公有领域明细...
[OTHER]
...基础资料/气候数据...
```
- [ ] **T6.1 脚本改造**
  - 从 `scenes/manifest.json` 读取 `source.credit/license/licenseUrl`；为 9 条 CC BY 输出作者、许可版本、许可 URL、修改说明（如「参考底图已裁切/压缩」）；按 `[REQUIRED]/[PUBLIC]/[OTHER]` 分组；保留 `[OTHER]` 汇总行（NASA/JPL/USGS/IAU/PDS/ESA 等）；新增验证脚本/单测（Python unittest 或 audit_deep 检查）断言必署=9、每条含许可 URL、公有领域=17 不丢失。
- [ ] **T6.2 设置页精简**
  - 解析分组；主页面约 14 行：数据来源 2 行（合并气候/地球/基础资料）+ 单位与偏好 2 行 + 必署（9 CC BY + 1 字体 OFL）10 行；公有领域 + SHA-256 说明放默认折叠项（「展开完整素材署名」，48dp 触控，展开后显示 17 行）；删除重复行与旧说明；URL 纯文本显示支持长按复制（Compose `SelectionContainer` 或点击复制剪贴板，无网络）。
  - 守卫：主区域必署条目可见、公有领域折叠逻辑存在；截图 393/200%/320。
  - Commit：`feat(settings): 精简数据说明并生成分组署名资源`。

---

## Batch B7：环境折算模块（T10）

**Files:**
- Data/scripts: `scripts/build_reference_data.py`、`scripts/build_catalog_v10.py`、`scripts/build_special_catalog.py`、`core/data/.../CatalogDto.kt`、`core/model/.../CelestialBody.kt`、`catalog_v10.json`/`catalog_special_v11.json`、`data/sources_manifest.csv`
- Create: `core/domain/.../env/EnvironmentConverter.kt` + tests
- Create: `feature/weather/.../home/EnvironmentSheet.kt`
- Modify: `HomeScreen.kt`（当前观测末尾入口）、`core/designsystem/.../tokens/ComponentTokens.kt`（如需）

**Data fields（可选默认值 null，缺失隐藏）:**
```kotlin
val surfaceGravityMps2: Double? = null,
val solarDayHours: Double? = null,
val siderealRotationHours: Double? = null,
val distanceLy: Double? = null,
val commDelayOneWaySecondsMin: Double? = null,
val commDelayOneWaySecondsMax: Double? = null,
```
- [ ] **T7.1 数据补充**
  - `build_reference_data.py` 从 `data/raw/nasa_factsheets/*.html` 补 8 行星 + 月球 + 冥王星重力/自转/太阳日；`sources_manifest.csv` 登记 NASA fact sheet URL（已有/nasa）。
  - `build_catalog_v10.py` 将重力/日长写入各 body（或运行时从 reference 合并），地球深海/珠峰等特殊点位标注；`build_special_catalog.py` 补 Titan 15.945d、Enceladus/Europa/Io/Triton/Ceres 日长（潮汐锁定=轨道周期）、特殊天体距离（Sgr A* 26,700 ly 等可核验来源）与通信时延范围（行星用 NASA 给出的距离/范围公式：火星单程 3–22 分钟）；无可靠数据保持 null。
  - 来源链接逐条写入 `sources_manifest.csv`；`audit_deep` 检查新增字段来源非空。
- [ ] **T7.2 `EnvironmentConverter` 纯函数**
  - 温度：`celsiusToKelvin/fahrenheit/formatScientific` 与现有 Formatter 统一阈值并写单测（°C/K/°F、1e5 科学计数）。
  - 气压：hPa ↔ kPa/bar/atm（1 atm=101.325kPa=1013.25hPa=1.01325bar）。
  - 重力/重量：localG/g0、地球 kg × g_local/g0；仅当 `surfaceGravityMps2 != null`。
  - 时间：1 本地日 ↔ 地球日/小时（solarDayHours）；缺失隐藏；潮汐锁定注明。
  - 通信：单程/往返由 `commDelayOneWaySecondsMin/Max` 格式化（秒/分钟/小时/年）；无范围隐藏。
- [ ] **T7.3 入口与 Sheet UI**
  - `HomeScreen` 在当前观测 `InstrumentGrid` 之后增加 48dp 文本链接「环境折算」（不新增区块/卡片）；点击打开 `XinghouSheet`（标题「环境折算」，最大宽 560dp，内容分「温度与气压 / 重力与重量 / 时间 / 通信时延」四组，发丝线分隔）。
  - 支持当前天体读数换算 + 轻量输入（温度/气压/体重：`rememberSaveable` 本地状态，默认 60kg/当前读数，可清空；不存储/不联网）；无数据组隐藏；文案不含禁词（注意「通信延迟」禁词，用「通信时延」）。
  - 验收：Mars 示例显示 sol=24h39m35s、重力 0.377g、通信 3–22 分钟单程；Moon 显示 29.53 地球日；Venus 隐藏通信范围若缺；特殊对象无重力则隐藏重力组；320/200% 无截断。
  - Commit：`feat(env): 新增环境折算模块与天体物理字段`。

---

## Batch B8：特殊天体概率校准与回测深化（T12 深度）

**Files:**
- Modify: `SpecialWeatherEngine.kt`、新增 `core/domain/.../climate/HazardProbability.kt`（校准概率纯函数）
- Data: `catalog_special_v11.json`/生成脚本追加 `evidenceTier`/`sourceRefs`/概率基础参数、`data/sources_manifest.csv`
- Modify: `scripts/backtest_offline.py`、`data/processed/climate_backtest_report.json`、`docs/01`、`docs/04`
- Tests: `SpecialWeatherEngineTest.kt`、新增 `HazardProbabilityTest.kt`；Guards: `audit_v10.py:405-407`（schema/cases）、`audit_deep.py` 概率/来源检查

**概率模型接口：**
```kotlin
data class EventRateSpec(
    val kind: String, // "FLARE_RATE" / "NOVA_WATCH" / "MAGNETAR_WATCH" / "SEASONAL_DUST"
    val ratePerDay: Double? = null,      // 有文献观测统计时
    val seasonalWindow: ClosedFloatingPointRange<Double>? = null,
    val referenceUrl: String,
    val calibrated: Boolean = false,     // false -> 不显示百分比
)
fun probabilityWindow(spec: EventRateSpec, hours: Int, phase: Double): Int? // null 表示监测态
```
- [ ] **T8.1 逐对象概率/类型校准**
  - Sgr A*：使用观测统计「约 1–2 次/天、单次约 40 分钟」相关文献来源（补可核验链接）计算 24h 至少一次概率（Poisson）并标注口径；M87*：慢变年尺度活动态（无日周期概率）；磁星 SGR 1806-20/J1935：巨耀发/暴发按极低频率给 `WATCH`，无可核验频率则 `null`；T CrB/RS Oph：`EVENT/WATCH` 监测（不给日期）；3C 273/耀发类按趋势/分级而非精确日概率；无连接（`referenceUrl` 为空/`calibrated=false`）一律 `null`。
  - 目录 Profile 修正后的周期（SS 433 162.4d、V404 6.5d、Titan 15.945d、KELT-9b 35.54h 等）在 15 日/24h 曲线显示相位，并在详情标注证据口径（内部字段，不显示品牌/免责声明）。
- [ ] **T8.2 回测扩展**
  - `backtest_offline.py` 新增：周期对象相位核对（Io 1.77d、Cyg X-1 5.6d、SS 433 162.4d 等，阈值常量写脚本）；火星尘埃阈值/全球尘暴频率区间（平均约 3 火星年 + 年际区间约 5.5–8 地球年）；概率输出边界/校准 sanity（概率只在 [0,100] 且 `calibrated=false` 时绝不为非空）；警报规则边界/去重/有效期单测在 Kotlin。
  - 报告 schema 升版（如 1.2，扩展 cases），同步 `audit_v10.py:405-407`；`SpecialWeatherEngineTest`/`HazardProbabilityTest` 覆盖 null 监测态、概率范围、周期一致性。
  - 更新 `docs/01`/`docs/04`/`sources_manifest.csv`（补齐待核验链接清单，包含 M87*、RS Oph、SS 433、V404、SGR J1935、Titan 15.945d、深圳寒冷标准等）。
  - Commit：`feat(model): 校准特殊天体概率与周期并扩展回测报告`。

---

## Batch B9：全量收口与验收（文档/守卫/截图/交叉审计）

- [ ] **T9.1 全量守卫与构建**：五守卫 + `:core:domain:test` + `:app:assembleDebug`（离线 JDK17）全绿；`verify_mars24.py` PASS。
- [ ] **T9.2 两轮独立只读交叉审计**：对照 `docs/14` 0.2/0.3/0.6 与用户 8 组原话逐项核对代码、测试、截图；发现即修复再复核。
- [ ] **T9.3 截图矩阵**：393dp 首页/15 日方案 A/预警单条/多条/环境提示/环境折算/数据说明/仪表/管理/添加；320dp 对应页面；200% 首页/15 日/仪表/预警/环境折算/设置；平板与横屏、平板 200%；每张确认交互已触发、数据已加载，不做空白假数据截图。
- [ ] **T9.4 文档同步**：`docs/03`（仪表、预警/风险、15 日、字体、数据说明、断点）、`docs/08`（地点命名、推荐随机、数据说明、搜索、禁词）、`docs/00`（大纲/旧行数）、`docs/01`（模型/风险阈值/概率口径）、`docs/04`（回测）、`docs/10`（架构/字段）、`README.md`、`docs/16` 交接快照、v3 设计文档、`docs/screenshots/README.md`、`docs/14` 0.7 状态表；归档/标注旧设计文档。
- [ ] **T9.5 最终提交**：清理工作区、核对无未提交改动、`git commit`（不 push），提交信息含验证证据与遗留项（系统通知 N1、桌面组件 N2、Filament 实测等旧待办保留）。
- Commit：`docs+test: v3.2 全量收口、交叉审计与截图基线`。

---

## 自检记录

- 需求覆盖：8 组用户诉求均映射到 B1–B9（仪表 T01→B3、预警/风险 T02–T04/T12→B1/B4/B8、15 日与命名 T05/T06→B2、字体 T07→B3、随机与搜索 T08/T09→B5、数据说明 T11→B6、环境折算 T10→B7、流程与验收 T13→B9）。
- 类型一致性：`WeatherAlert` 删除 `source` 后新增 `kind/category/certainty/persistent`；`AlertInput` 新字段均带默认值；`HazardRule.evaluate` 返回 `HazardResult` 与 `WeatherAlert` 映射在 B1 实现；`DestinationSearchIndex` B5 前后接口一致；`EnvironmentConverter` 与 B7 数据字段同名。
- 已知风险与缓冲：Compose 1.8 离线依赖不可用时采用 `TextMeasurer` 实现；`catalog_v10` 物理字段生成需先核对 `build_reference_data.py` 现有 schema；截图矩阵依赖模拟器稳定性，分批采集并在崩溃时记录遗漏项（不得假称完整）。
