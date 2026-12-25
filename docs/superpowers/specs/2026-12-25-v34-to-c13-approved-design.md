# 星候 v3.4 第三轮反馈至 C13 连续实施批准设计规格

> **日期**：2026-12-25  
> **基线提交**：`39302ac`（本地、origin/main 与 GitHub 远端 HEAD 一致）  
> **批准记录**：用户在完整审计清单与 8 组推荐拍板项后回复「全按推荐」，并明确授权连续工作至 C13 全部完成、做多轮交叉审计、确认无遗漏后结束目标；中途不因拍板问题打断。  
> **计划文件**：`docs/superpowers/plans/2026-12-25-v34-to-c13-execution-plan.md`  
> **唯一待办台账**：`docs/14_v10_全量交叉审计与下一步待办.md`（仅保留现行批次与延期登记；历史底稿迁入 `docs/archive/`）。

---

## 1. 目标与边界

### 1.1 目标
在已完成 C0–C4、C6、C8（AGSL 主路径）与批次 D 的基础上，完成：
1. 前置概率与单位去伪，确保未校准百分比不出现在界面。
2. v3.4 第三轮反馈 U09–U19（U15 并入 C7，U16 按推荐保持当前手势边界并补验证，U19 与 C7 同批落地）。
3. 原 v3.3/v3.2 剩余批次 C5、C7、C9、C10 剩余项、C11、C12、C13。
4. 已标记完成批次的代码欠账：Sheet 返回键退场、C6 pager 外部同步边界、概率与仪表映射、`HomeHero` 组合期逐帧相位读取、C8 配置字段名实一致、死代码与假绿守卫。
5. 自动测试补齐、真机/模拟器实机截图与连续帧验收、低端性能与 TalkBack 验证、每批与最终多轮独立交叉审计、文档与截图归档、本地分批提交（不 push）。

### 1.2 非目标与已批准延期（在本轮 C13 中不开发，但必须登记且不得混称为已完成）
- **N1 系统通知**：排在 C13 之后。到时另拍「零 INTERNET 权限，通知权限仅用户主动开启预警提醒时申请」口径；本批不加 `POST_NOTIFICATIONS`、WorkManager 或通知代码。
- **N2 桌面小组件**：排在 C13 之后（Glance 2×2 / 4×2、缓存快照、进程被杀后渲染、200% 字号验收）。
- **Filament 主渲染路线**：正式收口为「AGSL 分层场景为默认主路径，参考底图/柔光程序化写实回退为正式降级路径」。`FilamentSceneRenderer` 与 `FilamentProbeView` 保留为未启用探针，不做 Filament A/B 默认路线替换；删除计划中暗示 Filament 默认优先的过期表述。`preferFilament` 参数如保留必须明确标注探针且默认 false，文档如实写 `available = false`。
- **英文切换、在线 AQI、在线数据包、浅色主题**：不做或明确延期。AQI 无六项污染物浓度坚决不伪造；地球联网不做；只做深色主题。
- **早期归档 P2 产品扩展**：晨昏线地图、对比模式、空间天气页、真实地貌瓦片地图、官方气象机构授权预警、SWPC 联网、降水雷达、火星 MCD v6.2 LUT、金星完整 VIRA 剖面、系外行星观测参数重写、HYG 星表、Blanet 假想对象、24h 风向风标新增 UI、风向驱动粒子专项增强，全部登记延期，不擅自加入当前 UI。
- **特殊天体伪太阳高度**：不恢复 `90*sin(...)` 之类伪太阳高度；特殊天体 `solarElevationDeg` 缺失时保持未知/由可证相位驱动视觉，不为满足旧调研项而伪造数值。

---

## 2. 全局硬约束

1. **模块与依赖方向**：当前实际为 **9 个 Gradle 模块**：`:app`、`:core:model`、`:core:domain`、`:core:data`、`:core:scene`、`:core:designsystem`、`:feature:weather`、`:feature:locations`、`:feature:settings`。所有文档与守卫统一写 9；`audit_v10.py` 必须精确解析 `settings.gradle.kts` 的 include 集合，断言等于上述 9 个且无其他模块。
   - `feature:*` 只依赖 `core:domain`、`core:model`、`core:designsystem`（及 weather 使用 `core:scene`），不直连 `core:data`。
   - `core:designsystem` 不依赖 `core:domain`；纯颜色对比度与通用数学策略放 `core:model`，业务策略放 `core:domain`。
   - 本计划不为 Macrobenchmark 新建第 10 个 Gradle 模块；基准测试如接入，放在 `:app` 的 `androidTest` 中（仅测试配置依赖，不进入发布 APK 运行依赖）。
2. **离线与权限**：运行时 Manifest 不申请 `INTERNET` 或任何权限；运行时代码无网络 API。构建期 Python/Pillow、测试专用依赖的下载或生成不进 APK 权限与运行网络链路。
3. **文案沉浸**：
   - 禁用间隔号字符 U+00B7（代码字符串、生成文案、现行文档均不得出现该字面字符）。
   - 主界面禁用词以 `scripts/audit_v10.py` 的 `BANNED_UI_TERMS` 为准：不出现模拟、模型、离线模型、参考层、情景、估算、预估、非实时、仅参考、机制、规则、电脑、AI、NPC、E0–E3、气闸、出舱窗口、通信延迟等。
   - 不使用「星候预警」署名，不伪造气象台或官方发布机构，不写破坏沉浸感的免责声明或技术解释。
   - 正在发生的天气显示「约 x 小时后结束」类结束口径，不显示「预计 x 小时后影响」。
4. **排版与视觉**：
   - LESS IS MORE：无多余编号抬头、无装饰图标堆砌、无重复入口、无嵌套卡片堆叠；新增内容优先分割线或留白分区。
   - 8pt 间距阶梯：只允许 4/8/12/16/24/32dp（4dp 仅图标/发丝线基线例外，20dp 页边距、28dp Sheet 圆角等已登记 token 除外）；页边距 20dp（宽屏 24dp）、区块间距 24dp、最小触控 48dp。
   - 字号只允许 token 与 `AdaptiveText.kt` 角色体系；非白名单 `.sp` 为 0；`fontScale` 不参与布局尺寸乘法（仅作离散断点策略输入时需经纯函数封装并在守卫白名单注明；布局宽高不乘 fontScale）。
   - 区块标题左对齐到页面边距；仅 24h 列、15 日居中/列内排版、建议 tile/三日建议列内容、纯图标、仪表内部、空态与已拍板 Footer「数据说明」允许居中。
5. **动效**：全部尊重 `LocalMotionEnabled`（由 `MainActivity` 合并应用设置与系统 `ANIMATOR_DURATION_SCALE` 后下发）；关闭动效时立即完成状态切换且保留必要静态/按压反馈，不残留半透明、位移或循环协程。所有 Sheet 关闭路径统一调用 `XinghouSheet` 内部 `dismiss()`。
6. **数据诚实**：概率只有在校准依据存在且 `probabilityCalibrated == true` 时才显示；无依据为「监测中」或隐藏；缺失字段隐藏或「—」。仪表读数游标必须对应真实数值，绝不为动画摆动读数游标（只允许装饰性光环微光变化）。
7. **参考图合规**：`docs/ui_reference/` 下参考图仅本地内部评审，不复制小米图标、色值、截图素材，不提交进 Git，不打包进 APK。
8. **工程流程**：每批先写能证伪旧实现的测试或守卫并确认 RED（对静态守卫类可用 Python unittest/临时对旧快照断言验证 FAIL），再最小实现转 GREEN；每批全量相关守卫、单测、构建通过；UI 批采集真实数据截图/连续帧并经两轮独立子代理交叉审计（规格符合性 + 视觉/交互审计）；通过后立即本地 commit，commit message 写明任务数/失败数/耗时证据，不 push。

---

## 3. 已批准的拍板汇总（唯一权威口径）

| 决策项 | 已批准最终口径 | 明确覆盖的旧口径 |
|---|---|---|
| U09 生活建议居中 | 区块标题仍左对齐，标题统一「生活建议」；首页建议 tile 内图标、标签（及正文如有）居中；生活建议 Sheet 三日列的日期、标签、温度、图标、建议正文全部居中，列间发丝线与列宽保留；tile 不加浅卡片，维持 LESS IS MORE 无卡片结构 | 覆盖 C3「生活建议整格左对齐」及旧 L1 短标签「建议」 |
| U10-A 15 日 | 采用 **U10-A 横向日列**：横向可滑日列 + 跨列共享高低温双曲线 + 今日整列竖向圆角胶囊高亮；胶囊内边距横纵至少 12dp；不另留顶部独立大趋势带（图例以一行轻量文字收口，且不用间隔号）；AQI 不显示；点击日列更新下方**选中日常驻详情区**（不做行内展开）；320dp 与 200% 字号保持同一横向架构，用更宽列/更少可见列降级（`visibleColumns` 策略），不切换成另一套竖向页面 | 正式废止并覆盖 T05 旧方案 A（竖向 16 行列表 + 顶部 112dp 趋势带 + 行内展开） |
| U11 添加去重 | 第一行固定地点短名、第二行固定所属位置（父天体，必要时非重复副标题）。5 条残留结果精确为：太阳黑子本影显示「黑子本影 / 太阳」、太阳核心显示「太阳核心 / 太阳」、天鹅座 X-1 显示「X-1 / 天鹅座」、北冕座T 显示「T CrB / 北冕座」、银河银核观测面显示「银核观测面 / 银河系」。其余项去空白分隔的父前缀，重名保留第二行父天体 | 覆盖仅去空格调前缀导致「核心 / T」不可读的机械规则 |
| U12 文案统一 | 见 3.1 唯一文案表 | 覆盖 L1 中「建议/提示」短标签差异、C5 计划详情头「预警与风险」作为 Sheet 大标题等 |
| U13 缩略图锯齿 | 从生成源重做：640×204 宽幅（约 3.14 比例，贴合卡片约 3.15 比例）、平滑过采样与抗锯齿山脊、去掉 `& 0xFC` 色阶量化、多倍频细节纹理，输出 WebP；`Image` 指定 `FilterQuality.High` 与 `ContentScale.Crop`；按实测结果更新单张/总量体积预算（目标单张 ≤40KB、总量 ≤4MB，超出时调 WebP 质量而非退回 192×128）；重拍管理页截图复核 | 覆盖 192×128 PNG、硬山脊、4 级量化与总量 2MB 旧硬约束 |
| U14 主题色与选择 | `accentFunctional`、`accent`、`focusRing` 等随目的地场景强调色变化，`accentFunctional` 经 WCAG 对比度规范化保证对 canvas/plate/sheet ≥4.5；按钮前景 `onAccent` 同步选对比度最高者。预警四级安全色与冷热语义色保持不变。首页强调色按 pager `currentPage + currentPageOffsetFraction` 在相邻页场景强调色间连续插值，整页内容、Dock、Sheet 共享同一语义色。管理页点击未选目的地：本地立即显示选中态并播约 180ms（动效关闭时 0ms），再写仓库选中并返回首页；防连点、协程离开组合即取消 | 覆盖固定 Aurora `accentFunctional` 与立即无反馈跳转 |
| U15 全局过渡 | 并入 C7，统一 MotionTokens 2.0 与语义封装 | 无 |
| U16 24h 手势范围 | 按推荐**保持现状**：页头、Hero、3 日、仪表等非子横滑区域横滑切换目的地；24h `LazyRow` 内部横滑保持浏览小时，不在边缘做强制接管，不添加手势说明文案。通过代码守卫、UI 测试与实机录屏证明这一行为，作为已验证收口而非遗漏 | 排除「只有顶部能切页」的误判，不做 edge handoff |
| U17 删除区形状 | 删除区 `topStart = 0.dp, bottomStart = 0.dp`，`topEnd/bottomEnd` 与卡片圆角一致（20dp token），左侧直角紧贴拉出边界、无缝隙；补守卫与实机截图 | 覆盖四圆角独立胶囊块 |
| U18 图标精致化 | App 图标只精修原构图（深蓝夜空、暮光行星、双层轨道、四角星、少量星点），弱化 48dp 下过细陨石坑与小星点噪声、统一轨道线宽与柔光、光学居中、adaptive 前景留在 66dp 安全区，不重画构图。建立统一 `GlyphSpec`：24×24 视图网格、主线条 1.75 单位/重点 2 单位、圆头圆角、统一光学中心与尺寸阶梯（16/18/20/22/24/28dp 按角色）。`WeatherGlyph` 采用**少彩色小块面 + 克制极简线条**（不照搬小米色值/造型），建议/仪表/观测小图标统一细线风格；Dock/返回/清除/搜索等操作图标视觉尺寸与线宽收口。新建 `AlertGlyph` 时也遵循同一 `GlyphSpec` | 不约束「纯线性无彩色」，保留少彩色辨识度；桌面 App 图标构图不重画已拍 |
| U19 图标循环动效 | **持续循环范围**：`WeatherGlyph`、`AdviceGlyph`（生活建议图标）、`MetricGlyph`（观测仪表标题小图标）做 4–20 秒克制错相位循环。`ObservatoryGlyph` 与 Dock/返回/清除/搜索/删除等属于操作/导航图标，**只做按压、回弹与选中过渡，不持续摆动**。仪表读数游标位置固定对应真实数值，只允许仪表外圈柔光/装饰刻度做极轻呼吸。后台、非当前页、Sheet 打开、列表滚动中、应用/系统减少动效或 STATIC 档时全部暂停并停在统一静态相位 0；优先在 Canvas draw 阶段读取相位 lambda，禁止每帧重组整个页面。不额外在关于页/空态增加动态 App 图标（桌面图标保持静态，启动页已有开屏动效） | 调整早期审计里「全部 ObservatoryGlyph 与游标都摆动」的过宽表述 |
| C5 多预警 | 首页外层区块标题统一「预警提示」。非 persistent 活跃预警用 peek `HorizontalPager`（可见下一张、12dp 间距）+ 跟手指示（多于 1 条才显示）；单条时关闭内层轮播横滑手势，横滑该卡可切换首页目的地。点击任意条打开统一 `XinghouSheet`（标题「预警提示」，上限 90% 自适应高度、可滚动、左对齐头），分「预警与风险」与「环境提示」两组；点击某项通过 `BringIntoViewRequester` 定位并高亮。若活跃预警为空但存在 persistent 环境提示，在原预警区位置显示一张轻量环境提示卡（无轮播点）作为入口。以 U06 轮播覆盖旧 T02「查看全部 N 条」文字入口 | 覆盖「查看全部 N 条」入口、单条 62% Sheet、首页只渲染首条 |
| C10 署名 | 确认以批次 D 已落地的「设置页摘要行 → 独立素材与许可 Sheet」为准，覆盖旧 T11「主设置页铺约 14 行含 10 条必署」。独立 Sheet 内必署 10 条（9 条 CC BY + 1 条字体 OFL）直接可见，17 条公有领域默认折叠可展开，URL 可选择/复制且不触发联网 | 覆盖旧 T11 主页面 14 行结构 |

### 3.1 U12 唯一文案表（可见文案与无障碍描述同步）

| 位置 | 唯一文案 |
|---|---|
| 首页生活建议 SectionHeader | `生活建议` |
| 生活建议 Sheet 标题与无障碍描述 | `生活建议`（关闭描述 `关闭生活建议`） |
| 首页 3 日右侧动作 | `15 日预报` |
| 15 日 Sheet 标题 | `15 日预报` |
| 管理页标题、Dock 管理按钮无障碍描述、Hero 进管理标题描述 | `目的地管理` |
| 添加页标题与 Dock 添加按钮无障碍描述 | `添加目的地`（实现时核对当前 Add 页标题，不一致则统一为该值） |
| 设置页分组标签 | `场景素材与许可` |
| 设置页许可行标签与许可 Sheet 标题 | `素材与许可` |
| Footer 可见文案、Footer contentDescription、设置/数据说明页标题 | `数据说明`（Footer 不再用「数据说明与设置」作描述） |
| 首页预警 SectionHeader 与预警详情 Sheet 大标题 | `预警提示`（4 字，同时作外层入口与 Sheet 标题，彻底消除两者不一致） |
| 预警详情内分组标题 | `预警与风险`、`环境提示`（仅作内部组名，不作 Sheet 大标题） |
| 预警卡片类型标签 | `预警`、`风险提示`、`监测`、`环境提示`（按 `kind` 与 `persistent` 映射） |

---

## 4. 前置去伪与纯策略层（第 1 实施批）

### 4.1 模型字段（向后兼容默认值）
在 `core/model` 中给以下 data class **末尾追加**字段，不改动原有参数顺序：
- `ForecastDay`：`val probabilityCalibrated: Boolean = false`
- `HourlyPoint`：`val probabilityCalibrated: Boolean = false`
- `WeatherAlert`：`val probabilityCalibrated: Boolean = false`

### 4.2 概率策略（`core/domain/.../climate/ProbabilityPolicy.kt`）
纯 Kotlin，无 Android 依赖：
```kotlin
fun calibratedProbability(percent: Int?, calibrated: Boolean): Int?
fun forecastProbability(day: ForecastDay): Int?
fun hourlyProbability(point: HourlyPoint): Int?
fun alertProbability(alert: WeatherAlert): Int?
fun instrumentProbability(alerts: List<WeatherAlert>, forecast: List<ForecastDay>): Int?
fun probabilityDisplayText(percent: Int?): String? // 非空且已校准返回「概率 X%」，否则 null
```
规则：`calibrated == false` 或 `percent == null` 一律返回 `null`；`calibrated == true` 时限幅 0..100。`instrumentProbability` 先查 `!it.persistent` 的告警（按输入顺序取第一个已校准非空），再查 `forecast` 的第一个已校准非空，绝不读取未滤除的 persistent 告警或未校准字段。

### 4.3 观测仪表纯映射
将 `InstrumentGrid.kt` 的数据拼装移到 `core/domain/.../climate/InstrumentSnapshotPolicy.kt`，UI 只按快照渲染：
```kotlin
enum class InstrumentVisual { HORIZON, ARC, SCALE, PRESSURE, COMPASS }
data class InstrumentCardSnapshot(
    val title: String,
    val value: String,
    val caption: String,
    val visual: InstrumentVisual,
    val fraction: Float,
    val directionDeg: Int? = null,
    val segments: Int = 5,
)
fun instrumentCardsFor(body: CelestialBody, unit: TemperatureUnit): List<InstrumentCardSnapshot>
```
特殊对象四槽规则：
1. 「周期与节律」：value 取目录真实周期详情值，caption 说明按节律变化，图形 HORIZON。
2. 「活动与概率」：value 为 `body.condition`，caption 为 `probabilityDisplayText(instrumentProbability(body.alerts, body.forecast)) ?: if (body.forecastKind == "PROBABILITY") "监测中" else "周期节律平稳"`，游标 fraction 仅在概率非空时按概率映射，否则固定 0.5 中位或纯节律进度，绝不把未校准概率画进游标（概率为 null 时 fraction 固定 0.5 或条件映射且无数字概率暗示，推荐固定 0.5）。
3. 「观测与温度」：**value 为 `TemperatureFormatter.formatBody(body, unit, compact = true)`**（当前真实温度按所选 °C/°F/K 格式化），**caption 取温度基准详情条目的 `value`（测量层/物理量名称，如「吸积流电子温度」）而非含 K 数字范围的 `caption`**；无该条目时用 `temperatureKind` 中文短名。确保 °C/°F 下 value/caption 均不出现裸 `K` 温标残留（若 caption 本身为物理名称含拉丁字母 K 如开尔文以外词，单测按正则 `\d\s*K\b` 判定温标）。
4. 「流动与风场」：保留结构化风速文本与风向罗盘（有方向用 COMPASS，否则 SCALE）。

普通对象四槽维持现有「日照与周期 / 大气与气压 / 天气现象 / 辐射与紫外线」与批次 D 图形样式，仅由纯函数产出快照并接收 `unit` 参数；`InstrumentGrid(body, unit, modifier)` 签名补 `unit`，`HomeScreen` 调用处传 `unit`。

### 4.4 过程卡去伪
`processSummary`（抽纯函数至 domain 或保留可测纯函数并由 domain 单测覆盖）：
- 地球有 `precipProbabilityPct` 时不再显示「降水概率 X%」、不再仅凭未校准 35% 阈值断言「短时间内无降水」。标题改为当前 `body.condition`（或「降水过程」作区块头保持），headline 用中性条件摘要（当前 `body.condition`），caption 显示可用真实指标：有云量时「云量 X%」，有能见度时追加「能见度约 Y km」（多行或 `/` 分隔，不用间隔号）；无云量/能见度时 caption 为风向风速或「关注临近天气变化」。
- 其他尘暴、硫酸云、甲烷、风场、火山分支保持现有结构并扫描无禁词。

### 4.5 三日生活建议按所选主题与当日数据差异化
新建 `core/domain/.../advice/DayAdvicePolicy.kt`：
```kotlin
data class DayAdviceContent(val label: String, val summary: String, val icon: AdviceIcon)
fun dailyAdviceFor(day: ForecastDay, selected: LifeAdvice, unit: TemperatureUnit, special: Boolean): DayAdviceContent
```
规则：
- 以用户点开的 `selected.icon` 为主题族（穿搭保暖类：SUIT/THERMO；防晒光照类：SUN；风雨沙尘类：WIND/DUST/STORM/SHIELD；补水类：WATER；观测行程类：OBSERVE/PULSE/SLEEP；其余按 selected 本身主题保守回落）。
- 温度高低显示统一走 `TemperatureFormatter.formatDayHigh/Low(day, unit)`，极温 K 存储不得用 `highC = 0` 误判为冰点；温差用 K 差计算。
- 根据 `day.condition`、`day.nightCondition`、K 温差、`day.wind` 与主题生成不同的 4 字内短 `label` 和 1–2 句短 `summary`（`summary` 必须包含当日具体条件或温度/风场事实，不得只是三格轮换同一标签；例如防雨主题下晴天给「午间可短行，随身雨具可免」，雨天给「当日有雨，路面湿滑，留足通勤时间」类自然生活建议并带具体温度/条件，但严禁出现禁词与站体科考词）。
- `DayAdviceCard` 显示：`day.label`、`day.dateText`、图标、短标签、当日温度范围、`summary`（`XinghouText` 角色化、最多 3 行），其中短标签/正文在 U09 批统一居中。全卡点击不再只有按压缩放，由 C7 补统一过渡。

---

## 5. 15 日 U10-A 横向日列设计

### 5.1 数据行与选中状态
- 行序列复用 `fifteenDayRows`（昨日 `DayActual` 可转为统一行模型 + 15 日 `ForecastDay`，无昨日数据时隐藏昨日，今天索引随之调整）。定义 UI/domain 轻量行模型 `DailyForecastRow`（label、dateText、glyph、condition、nightGlyph、nightCondition、lowK/highK/lowC/highC、wind、probability、probabilityCalibrated、isYesterday），纯函数转换与今天索引可单测，旧 `FifteenDayProjection` 守卫改为断言新行模型与 15 日来源。
- `selectedIndex` 默认今天索引（有昨日为 1，无昨日为 0），`rememberSaveable(body.id)` 保存；点击列即更新 `selectedIndex`，选中列也有轻量选中描边（今日整列胶囊高亮样式优先，非今日选中用柔和底部短指示线或细描边，不叠多重色块）。
- 打开 Sheet 后横向列表初始定位：让今天列完整可见（有昨日时从昨日/今天附近起始，使用 `LaunchedEffect` 将 ScrollState 初始滚到 `maxOf(0, todayIndex - 1) * columnStepPx`，减少动效直接 `scrollTo`），不得打开后找不到今天。

### 5.2 布局尺寸纯策略
`core/model` 或 domain 纯函数 `fifteenDayColumnPolicy(maxWidthDp: Float, fontScale: Float)` 返回 `(columnWidthDp: Float, gapDp: Float, innerPaddingDp: Float = 12f, visibleColumns: Float)`：
- `gapDp = 8f`，列间不留竖分割线、列内文本居中（U10-A 日列参照天气日列语义，列内文字/图标居中；曲线标签也居中对齐列中心）。
- `fontScale >= 1.5f`（含 200%）：目标可见列 `2.7f`。
- 普通屏 `maxWidthDp < 340f`（320dp 内容约 280dp）：目标可见列 `3.2f`。
- 常规屏 `340f <= maxWidthDp < 480f`：目标可见列 `4.2f`。
- 宽内容 `maxWidthDp >= 480f`（Sheet 宽屏）：目标可见列 `5.2f`。
- `columnWidthDp = maxOf(minColumnWidthDp, maxWidthDp / visibleColumns - gapDp)`，其中 `minColumnWidthDp = if (fontScale >= 1.5f) 104f else 72f`。`innerPaddingDp` 固定 12dp（今日胶囊和非今日列都统一内缩 12dp，保证所有列内容基线一致且今日胶囊文字绝不贴边）。列最小点击热区宽 ≥72dp、高 ≥48dp。
- 列内容纵向结构（固定槽位基线，高度 `heightIn(min = ...)` 由角色行高换算，不乘 fontScale）：
  1. 日期标签（昨天/今天/周X，`RowTitle`，最多 1–2 行）与日期（`dateText`，`RowMeta`）。
  2. 白天天气图标（24–28dp）与白天条件（最多 2 行，`Condition`/`RowLabel` 角色）。
  3. 共享曲线舞台高度 `curveStageHeight`（常规约 124dp，200% 按角色行高比例增高至可容纳高/低标签分离，纯策略给出 `curveStageHeightDp(fontScale)`，范围 124–168dp，不靠 `dp * fontScale` 裸乘）：跨所有列一张 `Canvas` 按列中心 x 画最高温实线与最低温虚线（`accent` 与 `inkSecondary`/`dataRangeCold` 高对比色），每列内部在曲线点对应 y 偏移处放真实 Compose `XinghouText` 高温/低温标签。
  4. 曲线舞台下方：夜间图标（小尺寸 18dp）+ 夜间条件（去重后与白天不同才显示，最多 2 行）+ 风速 `shortText`（有风显示，`RowMeta` 最多 2 行）。
- **曲线标签碰撞消除纯函数**：`layoutCurveLabels(highValuesK: List<Double>, lowValuesK: List<Double>, stageHeightPx: Float, labelGapPx: Float): CurveLabelLayout` 返回每列归一化/像素 `highY, lowY, lineHighY, lineLowY`。数值 `y` 按全局 min/max 映射；当某列 `lowY - highY < labelGapPx` 时上下对称推开并夹紧在舞台内（先保间距再夹紧边界，互相传递二次松弛直至收敛或达迭代上限 16 次），保证标签盒互不重叠；连线仍连真实数值对应的 `lineHighY/lineLowY` 还是标签中心？为保证曲线真实读数，曲线连真实数值 y，标签偏移处用短细引线（4–8dp 发丝线）连接标签与真实曲线点（仅在偏移 >4dp 时画引线），既读数准确又不叠字。该细节写单测覆盖全等温、极窄温差、极端跨度三组数据。
- 图例：列区上方一行小号说明 `最高温实线 / 最低温虚线`（`inkSecondary`、右对齐或左对齐统一在页边距，推荐右对齐紧贴列区右上角，不占独立趋势带高度），不用 U+00B7。
- 今日胶囊：覆盖今日列**从日期标签上方到风速/夜间行下方**的整列高度，`clip(RoundedCornerShape(20dp))` 填充 `accent.copy(alpha = 0.10f)` 与 1dp `accent.copy(alpha = 0.35f)` 描边；列布局外层今日额外 margin 0，内部内容 `padding(12.dp)`（其他列同样 `padding(12.dp)`），保证 12dp 上下左右留白。非今日列不画背景胶囊。
- 手势：外层 `Row(Modifier.horizontalScroll(scrollState, flingBehavior = ...))` 或 `LazyRow` + 同层偏移 Canvas。推荐 `LazyRow` 与 `HourlySection` 同构（`LazyRow` 外 `BoxWithConstraints`，Canvas 用 `listState.firstVisibleItemIndex/firstVisibleItemScrollOffset` 计算列中心绝对 x 并在 `drawBehind` 中绘制曲线，滚动时与列共用偏移），弹簧 `snapFlingBehavior`（若按整列吸附会影响 peek 连续曲线观感，可使用指数衰减 + 低刚度弹簧或直接自然滚动：U10 要求横向跟手，采用 `rememberSnapFlingBehavior(lazyListState = listState)` 按列吸附，DOM 简单稳定；曲线绘制用 `drawBehind` 实时读取 `listState` 滚动偏移，与 `HourlySection` 已验证做法一致）。15 日共 16 列，`LazyRow` + `itemsIndexed(rows, key = { _, r -> r.stableKey }, contentType = { _, _ -> "dayColumn" })`，Canvas `drawBehind` 与 `HourlySection` 完全同层。夜间/风速行放在同一 Column 内保证高度一致（各行用 `IntrinsicSize.Min` 或统一最小高度由行内最大高度策略纯函数计算，保证不同日期条件 1 行/2 行时曲线舞台仍对齐——**关键**：曲线舞台垂直位置必须在所有列一致，因此每列顶部标签/日期/图标/条件区域使用统一 `topBlockHeightDp(fontScale)` 最小高度并用底部对齐/顶对齐固定槽位，曲线舞台紧跟固定高度顶部块之后，底部夜间/风速区域在曲线舞台之后向下自然延伸且行高由统一 `bottomBlockMinHeightDp` 提供）。`topBlockHeightDp`/`bottomBlockMinHeightDp` 从 `AdaptiveTextTokens` 对应角色的 `lineHeight` 换算并设安全余量（纯函数输入 fontScale 仅决定角色行高，或直接在 Composable 内用 density 将 `lineHeight.toDp()` 换算求和，禁止 `fontScale` 乘 dp）。
- **选中日常驻详情区**：列区下方 16–24dp 间距 + 发丝线 + 选中日期标题（如「今天 U+00B7 12月25日」不能用 `U+00B7`，用 `今天 / 12月25日` 或直接 `今天，12月25日`）+ 2 行信息布局：最高/最低温、天气与夜间天气、风向风速；仅当 `forecastProbability` 非空时显示一行「概率 X%」，未校准则不显示概率行也不显示占位词（特殊未校准对象在此处显示「活动监测中」可接受，推荐未校准特殊对象显示「活动监测中」，普通地球未校准不显示概率行）。详情区随选中切换用 C7 统一淡入过渡，200% 可纵向滚动（外层 Sheet 内容列保持 `verticalScroll`，内部横向 `LazyRow` 高度由内容确定，不嵌套同向冲突）。

---

## 6. U14 目的地主题色与过渡

### 6.1 纯 ARGB 对比度规范化（`core/model/.../AccentColorPolicy.kt`）
纯 Kotlin，只用 Long ARGB 与 `kotlin.math`，不依赖 Android/Compose，便于 JVM 单测与 Python 镜像：
```kotlin
data class FunctionalAccentColors(val accentArgb: Long, val onAccentArgb: Long)
object AccentColorPolicy {
    fun resolve(sceneAccentArgb: Long?): FunctionalAccentColors
    fun relativeLuminance(argb: Long): Double
    fun contrastRatio(foregroundArgb: Long, backgroundArgb: Long): Double
    fun mixArgb(first: Long, second: Long, fraction: Float): Long
}
```
算法：
- `sceneAccentArgb == null` 返回 Aurora `0xFF7FE3D2` 与 OnAurora `0xFF06231F`。
- 非空时先把场景强调色与 Aurora 以 `0.65 * scene + 0.35 * Aurora` 混合（保留目的地色相同时避免过暗或过浊）。
- 对 `plate = mix(Obsidian, sceneAccent, 0.06)`、`sheet = Basalt`、`canvas = Void` 三个背景求最小对比度，要求 `>= 4.6`。若候选不足 4.6，二分搜索向白色混合比例 `t in 0..0.85` 找到最小满足阈值者；若过亮导致与按钮前景对比不足，按钮前景 `onAccent` 在 `Obsidian(#0E1117)` 与 `Ink1(#F5F7FA)` 中选对比度更高者，并要求 `contrast(accent, onAccent) >= 4.5`（由于候选已与深色 plate/sheet ≥4.6，选择浅 `Ink1` 或深 `Obsidian` 中更优者之一必然存在 ≥4.5 解，算法以 64 步搜索 t 保证；白底情况不在深色主题内）。
- 输出 alpha 固定 `0xFF`。
- 测试：固定向量与 Python 镜像结果逐位一致；1000 个确定性随机 ARGB（含极黑、极白、灰、纯红蓝绿）均满足对 plate/Basalt/canvas ≥4.5 且 `contrast(accent, onAccent) >= 4.5`；`audit_contrast.py` 镜像同一算法，枚举 128 个目录 `accentMidColor`（及 start/end 共 384 色）校验功能色对比度，并把该项纳入非假绿 PASS（缺目录数据则 FAIL）。

### 6.2 Compose 语义色与首页插值
- `defaultXinghouColors(sceneAccent: Color?)`：
  - `accent = sceneAccent ?: Aurora`；
  - `val fa = AccentColorPolicy.resolve(sceneAccent?.toArgb())`；`accentFunctional = Color(fa.accentArgb)`；`onAccent = Color(fa.onAccentArgb)`；`focusRing = accentFunctional.copy(alpha = 0.80f)`；
  - `plate/plateRaised` 继续按场景色 6% 微混；`status*` 预警四色与 `dataRangeCold/Hot` 不变。
- `XinghouTheme` 内 `MaterialTheme.colorScheme.primary` 使用动态 `accentFunctional`、`onPrimary` 使用 `onAccent`。
- `HomeScreen`：移除每个 page 内部各自孤立的 `animateColorAsState` + `xinghouColors` 包裹；在 Pager 外层统一计算：
  - 预解析 `pageAccents: List<Color>`（`SceneThemeResolver.resolve(page).bodyAccentArgb`）；
  - 纯函数 `interpolatedPagerAccent(pageAccents: List<Long>, currentPage: Int, offsetFraction: Float): Long` 在 `currentPage` 与 `currentPage + sign(offset)` 相邻页之间按 `abs(offset)` 插值（处理边界夹紧）；
  - `sharedColors = xinghouColors(Color(interpolatedArgb))`，用 `CompositionLocalProvider(LocalXinghouColors provides sharedColors)` 包住首页 Pager、Dock 底衬、Dock、PinnedBlurHeader 与 Sheet 调用点，使整页与 Dock 在拖动过程中颜色同步连续变化；不再叠加会滞后的 `animateColorAsState(tween 280)` 妨碍跟手。页面稳定后昼夜/分钟级 palette 变化如需要可在 `SceneThemeResolver` 输出非拖动场景状态时用 `motionSpec` 过渡，首要不引入拖动滞后。
- 首页 Pager 外层 `colors` 在非 pager 处（吸顶模糊等）也用 `sharedColors`；页面背景渐变保持各页自己的 `scene` 天空色，文字/控件读 `sharedColors`，场景本身背景无需强行染成另一页颜色（相邻页各自渲染真实天空与场景，主题色控件跟手插值，视觉自然）。
- 管理页 `colors` 也使用 `xinghouColors` 动态功能色（已传 `selectedScene` 色，改语义色函数后自动生效）。
- 管理页选择延迟与门控：抽 domain 纯函数 `selectionFeedbackDelayMillis(motionEnabled: Boolean): Long`（true→180，false→0）与纯状态门 `SelectionGate`（`start(id): Boolean` 在已有 pending 时拒绝重复触发；`reset()`），UI `remember { SelectionGate() }` 配合 `pendingId` state。点击时 `pendingId = id` 并 `scope.launch { delay(delayMs); weatherRepository.selectBody(id); onSelected() }`；目标卡片的选中边框/底色立即按 `pendingId ?: selected?.id` 渲染，带 180ms `animateColorAsState`（读 `LocalMotionEnabled`）平滑高亮。

### 6.3 U16 收口
不改 `HourlySection` 的内层 `LazyRow` 横滑归属；`HomeScreen` 外层仍为整页 `HorizontalPager`。补 `audit_deep` 守卫（外层 pager 包住 `HomePageContent`、内层 LazyRow 限定在 HourlySection、Hero 无阈值自翻页）与 `androidTest`/实机 swipes 在 y 对应页头、Hero、3 日、仪表处切页成功，在 24h 行内横滑时当前目的地不变且小时列表偏移变化。

---

## 7. U18 / U19 图标与循环动效

### 7.1 GlyphSpec 与绘制网格
在 `core/designsystem` 新增 `component/GlyphGrid.kt`（或并入清理后的 `GlyphTokens.kt`）：
```kotlin
object GlyphSpec {
    const val Viewport = 24f
    const val StrokePrimary = 1.75f
    const val StrokeEmphasis = 2f
    val sizeSmall = 16.dp
    val sizeCompact = 18.dp
    val sizeAction = 22.dp
    val sizeStandard = 24.dp
    val sizeAdvice = 28.dp
}
@Composable
fun GlyphCanvas(modifier: Modifier = Modifier, content: DrawScope.() -> Unit)
```
`GlyphCanvas` 内部 `Canvas` 使用 `scale(size.minDimension / GlyphSpec.Viewport, pivot = Offset.Zero)` 后执行 `content`，因此所有 Glyph 的 `Stroke(width = 1.75f, cap = StrokeCap.Round, join = StrokeJoin.Round)` 以 24 坐标单位定义并随图标尺寸等比缩放；需要像素恒定时显式说明。所有 Glyph 保持原有公开签名兼容并**末尾追加** `phase: () -> Float = { 0f }`：
- `WeatherGlyph(kind, modifier, color, phase)`（如现有参数顺序不同，以 `phase` 放最后为准）
- `AdviceGlyph(icon, modifier, color, phase)`
- `MetricGlyph(kind, modifier, color, phase)`
- `ObservatoryGlyph(icon, modifier, color)`（操作图标不接循环 phase，或保留兼容参数但不读循环；以零持续动画为准）
- 新增 `AlertGlyph(kind: HazardKind, category: HazardCategory, severity: AlertSeverity, persistent: Boolean, modifier: Modifier = Modifier)`，内部使用 `GlyphCanvas` 与语义色（预警色取 `statusInfo/Notice/Warn/Severe`，固定不受目的地主题色干扰），覆盖全部 `HazardKind` × 类别代表造型（热/大气/风/辐射/活动/轨道/环境用极简符号 + 圆形轻底章），22–24dp 视觉尺寸。

所有现有 `WeatherGlyphKind`（15 个）、`AdviceIcon`（14 个）、Metric/Observatory 枚举值必须有分支，静态守卫用正则解析枚举声明并与 Glyph `when` 分支集合比对，禁止漏分支或落 `else` 静默画圆点。相邻已有可见文字标签时图标保持装饰性（避免 TalkBack 重复念两遍），独立图标按钮必须有 contentDescription。

App 图标：`scripts/generate_app_icon.py` 保持原构图坐标体系，仅调整小尺寸视觉权重（轨道线略增、柔光收敛、陨石坑数量/对比下降、星点减少且不在安全区边缘、四角星位置与留白平衡），运行脚本更新 mipmap PNG、adaptive XML（如脚本输出）和 `docs/icon_preview.png`，用图片 Read 与两轮视觉子代理核对 48dp/108dp/512dp 预览。

### 7.2 U19 相位源（C7 批接入）
在 `core/designsystem/.../component/GlyphMotion.kt`：
- `val LocalGlyphMotionPaused = staticCompositionLocalOf { false }`。
- `@Composable fun rememberGlyphPhaseSource(periodMillis: Int, phaseOffset: Float = 0f, enabled: Boolean = true): () -> Float`：
  - 内部读 `LocalMotionEnabled.current` 与 `LocalGlyphMotionPaused.current`，`active = enabled && motionEnabled && !paused`；
  - 用 `remember { mutableFloatStateOf(phaseOffset % 1f) }` 保存当前相位，`LaunchedEffect(active, periodMillis)`：若 `!active` 则不启动循环且保持静态基准相位（返回 lambda 中 `if (!activeState.value) return@s... 0f` 确保关闭后立即静态，不残留半空雨滴）；若 active，用 `withFrameMillis` 累加 `deltaMs / periodMillis` 并对 1 取模，单帧 delta 夹紧最大 50ms（防后台恢复跳变）；
  - 返回的 lambda 在 draw 阶段读取 phase state，不触发外层重组。
- 周期：`WeatherGlyph` 16000ms（不同 kind 固定偏移由调用方 `phaseOffset = index * 0.137f` 错相位）、`AdviceGlyph` 6400ms、`MetricGlyph` 12000ms。
- 各图标 phase 绘制规则（相位 0 必须是完整静态可看的图形）：
  - SUN/CLOUD_SUN 光芒：缓慢旋转 `360*phase` 度或呼吸半径 ±6%，外圈简洁；MOON：上下浮动 `sin(2πphase) * 0.8` 网格单位；CLOUD：横向 `sin(2πphase) * 1.2` 网格单位；RAIN/METHANE/IRON_RAIN：雨滴 y 位置 `(baseY + phase * dropSpan) % dropSpan`，并用 `clipRect` 裁剪在云层下方的雨滴槽内，相位 0 时雨滴位于初始安全点；SNOW：旋转与缓移；DUST：微粒缓慢横移；FLARE/SHOCK/MAGNETAR：外环透明度 `0.75..1` 呼吸；静态其他图标仅 ±1.5% 缩放或完全固定。
  - AdviceGlyph：整体内容在绘制变换内轻微 `sin(2πphase)*0.6` 单位上下浮动或 `1 + 0.015*sin` 呼吸，不改变点击热区与布局尺寸。
  - MetricGlyph：小幅呼吸线宽/外圈光晕或 1 度内视觉微摆（纯装饰图标，不是数据指针）；仪表本体 Canvas 数据游标不摆，只可给外圈柔光透明度加 `0.85..1` 呼吸。
  - 滚动暂停：首页 `HomePageContent` 提供 `LocalGlyphMotionPaused provides (paused || listState.isScrollInProgress)`，同时提供前台状态（`HomeScreen` 已有 lifecycle foreground 状态则合并传入）；二级页面 Sheet 打开时不显示底层首页图标循环（`paused` 已为 true）。

---

## 8. C5 多预警轮播与详情设计

### 8.1 卡片与类型映射
在 domain 新增纯函数（便于单测与文案统一）：
```kotlin
enum class AlertLabelKind { WARNING, RISK, WATCH, ENVIRONMENT }
fun alertLabelKind(alert: WeatherAlert): AlertLabelKind // persistent 优先为 ENVIRONMENT；否则按 kind
fun alertLabelText(kind: AlertLabelKind): String // 预警 / 风险提示 / 监测 / 环境提示
```
`WeatherAlertCard` 参数扩展保持默认兼容：
`WeatherAlertCard(alert: WeatherAlert, nowMillis: Long, onClick: () -> Unit, modifier: Modifier = Modifier, highlighted: Boolean = false)`。
布局（无卡片堆叠，遵循现行无圆角容器条样式或极轻底色按现有 token）：
- 左侧 3dp 级别色条（INFO/NOTICE/WARN/SEVERE 对应 `statusInfo/statusNotice/statusWarn/statusSevere`）；
- 标题行：`AlertGlyph`（20–22dp）+ 类型标签（`alertLabelText`）+ 标题 `SheetTitle`/`ItemTitle` 角色（正文不截断，`body` 不设 Ellipsis 单行）；
- meta 行（`RowMeta`/`Caption`）：更新时间格式（与 `nowMillis` 差 `<60s` 显示「刚刚更新」类允许文案或 `HH:mm 更新`，更中性推荐 `HH:mm 更新`）、`onsetText`（非空显示）、有效期 `expiresAtMillis`（非空显示「至 HH:mm」或跨天「M月d日 HH:mm 结束」，由纯函数 `alertMetaParts(alert, nowMillis)` 生成可单测片段并用 `" / "` 连接）、概率仅在 `alertProbability(alert) != null` 时追加「概率 X%」；
- 正文 `body`（Condition/Body 角色，自然换行，无 maxLines 硬截断）；
- 行动建议 `action`（非空才显示，前缀不用重复标签噪音，可用强调色文字直接呈现）。
- TalkBack：整张卡合并语义为一个可点击节点，文本依次为「类型标签，标题，meta，正文，行动建议」；轮播容器对每页补 `semantics { contentDescription = ... }`？若合并子文本已完整，附加 `stateDescription = "第 N 条，共 M 条"` 比拼进 contentDescription 更标准（Compose `semantics { stateDescription = "第 ${page+1} 条，共 ${count} 条" }`），TalkBack 会自然朗读状态，且不丢子文本。

### 8.2 首页与详情链路
- `HomeScreen` 删除 `firstAlert = body.alerts.firstOrNull { !it.persistent }` 单独状态模式，改为：
  - `activeAlerts = body.alerts.filterNot { it.persistent }`
  - `persistentAlerts = body.alerts.filter { it.persistent }`
  - 预警状态统一为 `var alertSheetRequest by remember { mutableStateOf<AlertSheetRequest?>(null) }`（data class `AlertSheetRequest(val initialAlertId: String?)`，`initialAlertId == null` 表示从纯环境提示入口打开）。Sheet 状态与 15 日、生活建议 Sheet 互斥打开（打开一个时其余置空）。
  - `HomePageContent` 接收回调 `onOpenAlerts: (initialAlertId: String?) -> Unit` 或直接接收列表与回调（保持每页 pager 对应自己的 `pageBody.alerts`！**关键 bug 防线**：当前 Sheet 在 Pager 外层用外层 `body` 渲染，若用户切页后 Sheet 未关或跨页状态可能错配；Sheet 打开时 `paused` 暂停其他页滑动，且 `HomePageContent` 回调携带 `pageBody.alerts` 快照或 Sheet 根据当前 `body` 打开。最稳妥：`AlertSheetRequest` 内保存 `bodyId: String`，渲染 Sheet 时从当前 `pages` 找 `bodyId` 对应 body，找不到则关闭，避免索引错配）。
  - 活跃 > 0：显示 `AlertCarousel(alerts = activeAlerts, nowMillis, onAlertClick = { index -> onOpenAlerts(activeAlerts[index].id) })`：`HorizontalPager(pageCount = { activeAlerts.size }, beyondViewportPageCount = 1)`，`Modifier.fillMaxWidth()` 配合 `pageSize` 自定义或外层 `Row` 卡宽 `fillMaxWidth(0.90f)`？Foundation `HorizontalPager` 通过 `pageSize = PageSize.Fixed(...)`（Compose Foundation 1.7 `PageSize` API 可用；需查 BOM 1.7 是否支持 `PageSize.Fill`/`Fixed`，若 `PageSize.Fixed` 在 1.7 experimental 可用加 `@OptIn(ExperimentalFoundationApi::class)`），或用 `Modifier.fillMaxWidth(0.88f)` 作为 pager 宽度并在父层左侧对齐页面边距、右侧自然露出下方？Pager 本身宽 88% 只显示一张卡但右边界外无法 peek 下一张（pager viewport 裁剪在自身宽度内）。正确 peek 做法：Pager 宽度为**全宽**（含左右负向 offset 或 contentPadding）：`contentPadding = PaddingValues(start = pagePadding, end = pagePadding)` 会让 page 可用宽变成内容宽；要看到下一张 peek，设置 `pageSize = PageSize.Fixed(cardWidth)`（cardWidth = 内容宽 × 0.88）+ `pageSpacing = 12.dp` + `contentPadding = PaddingValues(start = pagePadding, end = pagePadding)`，Pager 本身 `fillMaxWidth()`，则视口右边能看到下一张卡宽剩余 12% 的 peek（当起始 start padding = 20dp，首卡占 88% 内容宽，右侧露出约 12% - 12dp spacing - 20dp end padding？精确算：视口宽 W=屏幕宽；startPadding=20；cardW=(W-40)*0.88；cardEnd=20+cardW；下一卡起点 cardEnd+12；若 cardW 过大下一卡可能露不出。因此 cardW 应定义为 `viewportWidth - startPadding - endPadding - peekWidth - pageSpacing`，即 `PageSize.Fixed((screenWidth - 20 - 20 - 36 - 12).dp)`，使下一张固定露出 36dp peek）。用 `BoxWithConstraints` 计算 `cardWidth = maxWidth - 40.dp - 48.dp`（右侧至少 48dp 露出，含 12dp spacing 后约 36dp 卡面可见）并保证 320dp 下 `cardWidth >= 240.dp`；`PageSize.Fixed(cardWidth)`、`pageSpacing = 12.dp`、`contentPadding = PaddingValues(horizontal = 20.dp)`（首卡左缘正好在 20dp 页边距，宽屏页面居中时对齐 `pageHorizontalPadding`）。实现者在 Compose 1.7 中核对 `PageSize` 所在包为 `androidx.compose.foundation.pager.PageSize`。
  - 指示器：仅 `activeAlerts.size > 1` 显示，下方 8dp 间距，居中或左对齐（推荐居中细胶囊轨或 3–5 个短指示点随 `currentPageOffsetFraction` 插值宽度与透明度，复用 Dock 的 `lerp` 纯函数算法）。`userScrollEnabled = activeAlerts.size > 1`（1 条时不拦截横向滑动，外层可切目的地）。
  - 活跃 == 0 且 persistent > 0：渲染一张轻量 `WeatherAlertCard`（取 `persistentAlerts.first()` 或汇总首条）显示「环境提示」，点击进入详情 `initialAlertId = null` 并自动定位环境提示组。
  - 两者皆空：不占位、不显示空预警区块（预警 Section 仅在有 alerts 时出现）。
- `AlertDetailSheet(alerts: List<WeatherAlert>, initialIndex: Int?, nowMillis: Long, onDismiss: () -> Unit)`（为保持外部调用清晰，参数用 `List<WeatherAlert>` + `initialIndex: Int?`，`HomeScreen` 把 `initialAlertId` 解析为在完整 `allAlerts` 列表中的 index，纯环境提示入口传首个 persistent 的 index）：
  - `XinghouSheet(onDismissRequest = onDismiss, heightFraction = 0.90f, fillHeight = false)`；
  - `Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp))` 内放：
    - 标题由 `XinghouSheetHeader(title = "预警提示", onClose = dismiss)`（在壳内顶部，`XinghouSheet` 本身会自动渲染 header 还是调用方渲染？检查当前 `XinghouSheet` 实现：当前 `FifteenDaySheet` 在 content 内显式调用 `XinghouSheetHeader`，`XinghouSheet` 壳只画拖拽把手和内容槽，所以新 Sheet 也在 content 顶部调用 `XinghouSheetHeader(title = "预警提示", onClose = dismiss)`）；
    - 活跃组标题「预警与风险」（非空时）+ 所有活跃卡，每张下方 12dp 间距与轻分隔；
    - 环境组标题「环境提示」（非空时）+ 所有 persistent 卡；
    - `initialIndex` 对应的全局列表卡片附加 `BringIntoViewRequester`，`LaunchedEffect(Unit)` 请求 `bringIntoView()` 并设 `highlighted = true`（高亮用 1dp accent 描边或左侧强调色条，动效关闭静态呈现）。
  - `BackHandler` 不在 `AlertDetailSheet`/`HomeScreen` 外部重复写，统一由 `XinghouSheet` 内部处理（见 C7 状态机；C5 批如早于 C7，先在 C5 把 `XinghouSheet` BackHandler 与状态机修好，C7 再扩展守卫——**为避免 C5 先落地时返回键仍绕过动画，将「XinghouSheet 内置 BackHandler + dismiss 状态机 + 删除 HomeScreen/SettingsScreen 外层 Sheet BackHandler」提前放到 C5 或前置小批完成**。本规格决定：**放入第 1 前置去伪批一起做**，根因明确、测试纯状态机可先写，避免带病开发多个新 Sheet）。

### 8.3 XinghouSheet 关闭状态机（提前到前置批修复）
在 `XinghouSheet.kt` 内：
- 增加 `BackHandler(enabled = !closing) { dismiss() }`。
- `dismiss()` 只做 `if (!closing) closing = true`（用 `rememberUpdatedState` 或直接 state 读，防同帧连点；若用 `var closing by mutableStateOf` 连续两次点击第二帧前读到的是旧值？Compose snapshot state 立即写立即读可见，安全）。
- 用 `LaunchedEffect(closing, motionEnabled)` 执行退场：
  - `closing == false` 且未播放进场则播进场（合并现有进场 `LaunchedEffect`）；
  - `closing == true`：若 `motionEnabled` 则 `progress.animateTo(0f, MotionTokens.SheetOut)`，否则 `progress.snapTo(0f)`；完成后调用一次 `onDismissRequest()`（用 `rememberUpdatedState(onDismissRequest)` 保证调用最新回调；局部 `finished` flag 防重复）。
- 拖拽偏移使用 `Animatable`（`dragAnim`），`graphicsLayer` 读取 `progress.value + dragAnim.value` 仅触发 layer 更新；松手未超阈值时用 `LaunchedEffect`/协程 `dragAnim.animateTo(0f, motionSpec(motionEnabled, MotionTokens.Press))` 回弹（或简单状态 `dragTarget` + `LaunchedEffect(dragTarget)` 动画），超过阈值（当前 90dp）则置 `closing = true` 并把 `dragAnim` 归零由统一退场动画接管。拖拽关闭阈值纯函数 `shouldDismissSheetOnDrag(dragPx: Float, thresholdPx: Float): Boolean` 可单测。
- 删除 `HomeScreen.kt` 第 183–189 行 Sheet `BackHandler` 与 `SettingsScreen.kt` 第 69 行 `BackHandler`（检查 `LifeAdviceSheet`、`FifteenDaySheet` 内部是否也有多余 `BackHandler` 一并删除，所有 Sheet 只由壳处理返回）。

---

## 9. C9 推荐随机、搜索与缩略图性能

### 9.1 RecommendationSession
在 `core/domain/.../destinations/RecommendationSession.kt`：
```kotlin
class RecommendationSession(private val seed: Long) {
    fun featuredIds(
        allBodies: List<CelestialBody>,
        savedIds: Set<String>,
        count: Int = 16,
    ): List<String>
}
fun recommendationGroupOf(body: CelestialBody): String
```
分组：
- `body.specialSpec != null`（或 special catalog 标识）→ `"special"`；
- `body.parentBodyId.startsWith("exo_")` → `"exo"`；
- 其余 → `body.parentBodyId`（对应 earth、mars、moon、mercury、venus、pluto、sun、jupiter、saturn、uranus、neptune 共 11 组，加 exo 正好 12 个主组）。

分层抽样（保持相对顺序稳定）：
- 初始化/首次见到某组时，用 `Random(seed * 31L + groupKey.hashCode().toLong())` 对该组内按 `id` 排序后的列表做一次确定性 shuffle 并缓存，因此调用顺序不影响结果。
- 每次 `featuredIds` 纯读取缓存顺序，根据当前 `savedIds` 过滤：
  1. 从 12 个非 special 主组的**未添加**候选各抽 1（组内按缓存顺序取第一个未选中的）→ 最多 12 席。
  2. 从 special 组的**未添加**候选抽 `specialTarget`（默认 3，可参数默认常量 3）席（若 special 池总数 <3 则取全部可用）→ 当前 13–15 席。
  3. 从剩余**未添加**全池（排除已选）按各组交错/打乱后的确定性会话顺序补足到 `count`（16）。
  4. 若未添加池总数仍不足 `count`（例如用户已添加很多，极端总数 <16 不会发生因目录 128 >16，但若 `count` 参数或池子被测试裁剪到 <16），再用已添加候选按确定性顺序补足到 `min(count, allBodies.size)`。
  5. 结果去重、数量 = `min(count, distinctBodies.size)`；同一 session 同一 `savedIds` 多次调用结果完全一致；不同 seed 产生不同顺序（测试至少 5 个 seed 中输出互不相同）；默认 4 处不强制出现（测试选一个 seed 验证存在默认 4 不全部占席，而非断言某固定 seed 永不包含某一个）。
- `XinghouContainer` 持有 `val recommendationSession = RecommendationSession(System.nanoTime())`；`XinghouNavHost` 显式传给 `LocationsRoute(recommendationSession = container.recommendationSession, ...)` 与 `AddLocationsRoute(recommendationSession = container.recommendationSession, ...)`，两个 Route 参数带默认 `RecommendationSession(0L)` 仅供预览/兼容，导航路径必须传同一实例。
- 移除静态 `FeaturedDestinations.Ids` 与 `FeaturedDestinations.order`（或让 `FeaturedDestinations` 文件只保留分组常量/注释而由新类取代；直接删除 `FeaturedDestinations.kt` 并将分组函数放进 `RecommendationSession.kt` 最干净）。更新 `FeaturedDestinationsTest`、`docs/08:103`、`docs/03` 推荐说明、`audit_deep` 固定 ID 解析守卫改为断言无静态 `Ids`、存在 `RecommendationSession` 与分层测试。

### 9.2 DestinationSearchIndex 与防抖
在 `core/domain/.../destinations/DestinationSearchIndex.kt`：
```kotlin
class DestinationSearchIndex private constructor(
    private val entries: List<Entry>,
) {
    fun search(
        query: String,
        scope: SearchScope = SearchScope.ALL,
        savedIds: Set<String> = emptySet(),
        featuredIds: Set<String> = emptySet(),
    ): List<SearchHit>

    companion object {
        fun build(bodies: List<CelestialBody>): DestinationSearchIndex
    }
}
```
- `Entry` 预存 `body` 与 `docs: List<DocField(normalized: String, baseWeight: Int)>`（构建期调用归一化一次）以及预归一化同义词表（companion 初始化一次）。查询时只做 `raw.trim()`、单次 `normalize(raw)`、`tokens(raw)` 一次、字符串 `equals/startsWith/contains`，查询函数源码块内不得调用 `Normalizer` 或 `Regex(`。
- 分数公式、bouns（saved +15、featured +8）、单字保护（`base < 800` 跳过）、多 token 条件（仅 `base >= 800`）与排序（分数降序、`body.id` 字典序升序）与旧 `DestinationSearch.search` 完全一致。
- 保留 `DestinationSearch` 公开入口，委托 `DestinationSearchIndex.build(bodies).search(...)`（或内部缓存同引用 index），使现有 `DestinationSearchTest` 全量原语义通过；新增 `DestinationSearchIndexTest` 对比新旧（测试内保留一份参考旧算法或直接对已知关键词断言分数/顺序）并断言 128 条索引 1000 次查询耗时 `< 500ms`（宽松 CI 阈值，记录实测毫秒到报告）且无 hot-path `Regex`/`Normalizer`（由静态脚本检查 `search` 方法体）。
- UI `feature/locations/.../DestinationSearchState.kt`：
  - `rememberSearchIndex(bodies: List<CelestialBody>): DestinationSearchIndex`（`remember(bodies)`）。
  - `@Composable fun rememberDestinationSearchResults(index: DestinationSearchIndex, query: String, scope: SearchScope, savedIds: Set<String>, featuredIds: Set<String>, debounceMillis: Long = 120L): State<List<CelestialBody>>`：用 `produceState` 包 `delay(debounceMillis)` + `withContext(Dispatchers.Default) { index.search(...) }`；输入框 `query` 本地即时更新，结果区域按 `query` 显示；空 query 立即返回空列表（不 delay）；旧请求随 key 变化取消。结果列表 `items(..., key = { it.id }, contentType = { "destination" })` / grid `items(..., key = ...)` 稳定键。
  - 添加页和管理页搜索都改用它；`audit_deep` 旧断言「源码直接出现 `DestinationSearch.search`」改为断言两页使用 `rememberDestinationSearchResults` 且 `AddDestinationScreen.kt` 无 `LaunchedEffect`。

### 9.3 搜索结果实时预览一致性
- `WeatherRepository` 接口追加带默认实现的非 suspend 方法（默认 null，不破坏测试 fake）：
  `fun computeBodyWeather(bodyId: String, epochMillis: Long): CelestialBody? = null`
- `OfflineWeatherRepository` override：从当前已加载 `bodiesFlow.value` 找到 `bodyId`，调用现有纯计算 `bodyWithWeather(body, epochMillis)`（内部无 suspend 阻塞，安全在 `Dispatchers.Default` 执行），找不到返回 null。
- UI 层 `SearchPreviewCache`（`remember { SearchPreviewStore() }`，纯逻辑 `SearchPreviewPolicy` 可测）：
  - 输入当前过滤后的前 16 个结果（默认推荐列表非搜索时 savedBodies 已是实时值，不需 preview；`query.isBlank()` 时 preview map 清空/不使用），以分钟桶 `epochMillis / 60_000L` 为失效键，限制并发 `Semaphore(4)` 在 `Dispatchers.Default` 计算缺失项并写入快照状态 Map。
  - 展示优先级纯函数 `displayBodyForCard(base: CelestialBody, liveSaved: Map<String, CelestialBody>, preview: Map<String, PreviewEntry>, currentMinute: Long): CelestialBody`：已添加（liveSaved 含）优先用 liveSaved；否则若 preview 新鲜（同一分钟桶）用 preview；否则暂用 base（约 120ms 内后台预览补齐，列高固定不跳动）。这样搜索出非已添加地点时，卡片条件与温度与点进首页后的实时值一致，同时不在每次 tick 全量计算 128 项。

### 9.4 缩略图缓存与并发（与 U13 同文件，分两次 commit 或合并到 U13 批避免同文件冲突）
为避免同文件并行/串行返工，**将 `SceneThumbnail.kt` 的并发与缓存改造并入 Task 5（U13）一起做**，C9 只验收其守卫：
- `ThumbCache` 用 `LinkedHashMap<String, ImageBitmap?>` 包 `synchronized` 或 `ConcurrentHashMap` + 简单 LRU 上限（上限 64 张，640×204 ARGB 每张解码后约 522KB，64 张约 33MB 偏大！注意 640×204 ARGB 内存约 0.5MB，管理页最多同时显示十几张，缓存上限设 **24 张**约 12.5MB，LRU 淘汰，绝不可缓存 160 张（80MB）导致 OOM）。纯 LRU 顺序用 `LinkedHashMap(capacity, loadFactor, accessOrder=true)` 加锁或同步块，写 `ThumbCacheTest`? JVM 单测 `ImageBitmap` Android 类型在本地 JVM 需 mock，不好测；把泛型 LRU 缓存抽为纯 Kotlin `LruCache<K, V>(maxEntries)` 放 `core:model` 或 `core:designsystem` 纯文件，泛型测试容量与命中顺序（Android JVM 测试泛型无 Android 类加载问题），`ThumbCache` 用 `LruCache<String, ImageBitmap>(24)`。`BitmapFactory.Options.inSampleSize` 不需要因源尺寸已是 640×204；解码并发用顶层 `private val thumbDecodePermits = Semaphore(4)`（`kotlinx.coroutines.sync.Semaphore`），`withContext(Dispatchers.IO) { thumbDecodePermits.withPermit { decode } }`。进程级 semaphore 限流，多个卡片并发组合也不会解码风暴。

---

## 10. C10 署名资源格式

`scripts/build_attribution.py` 从 `core/data/src/main/assets/offline/scenes/manifest.json` 与 manifest 中字体/其他来源字段（若无字体条目则显式常量+许可文件存在性校验）生成 `feature/settings/src/main/res/raw/attribution.txt`：
```text
[REQUIRED]
...9 条 CC BY 行...
界面字体 Sarasa UI SC（SIL Open Font License 1.1）：字体文件经子集化处理，随包附许可证。
[PUBLIC]
...17 条公有领域来源明细...
[OTHER]
气候与天体基础资料：NASA/JPL/USGS/IAU/PDS 等公开资料汇总行（≤2 行，忠实于 manifest/sources 实际口径，不伪造 Open-Meteo 实时署名）
```
9 条 CC BY 行必须逐条包含：
- 作品/场景标识（中文或场景 ID 可读名）、作者 `credit`、许可证版本（从 `source.license` 原值取，如 `CC BY 4.0` / `CC BY 3.0` / `CC BY 2.0`）；
- 对应版本的 `licenseUrl`（从 `source.licenseUrl` 读取并以 `https://creativecommons.org/licenses/by/...` 开头校验版本一致）；
- 修改说明（固定如实写「已裁切、缩放与压缩」，与 `build_scene_assets.py` 实际处理一致；若脚本还做了调色/合成则按实际写「已裁切、调色与压缩」，核对 `build_scene_assets.py` 后选定）；
- 字符串不含 `U+00B7`。
脚本自检：`REQUIRED` 中 CC BY 恰为 9 条且每条含 `http` 许可 URL、版本与「已」修改说明；字体 1 行；`PUBLIC` 恰为 17 行（若 manifest 实际条数不同，以 manifest 分类动态计算并在守卫中断言分类总数与 manifest 非重复集合一致且等于当前实际基线，不硬写错误数——审计基线为 9 CC BY + 17 公有领域，实现时核对 manifest 确为 26 场景来源，若有其他类型归 OTHER 并记录）。`audit_deep` 调用生成器 `--check`（脚本支持 `--check` 比对磁盘文件与生成结果一致，防止手改 txt）并校验必署数量、版本 URL 匹配、无间隔号。

UI 许可 Sheet（位于 `SettingsScreen.kt` 内现有 credits Sheet）：
- `XinghouSheetHeader(title = "素材与许可", ...)`；
- 解析分组为 `AttributionGroups(required: List<String>, public: List<String>, other: List<String>)` 纯函数（放在不依赖 Android 的文件或 feature 纯 Kotlin 文件并补单测，或 domain 纯函数 `parseAttribution(text)` 更便于 domain JVM 测试——推荐放 `core/domain`？署名解析属设置展示逻辑放 feature/settings 纯 Kotlin object，给 `:feature:settings` 加 `testImplementation(libs.junit)` 离线 JUnit 已缓存，可直接测）；
- `SelectionContainer` 包住署名文本区域（支持长按选择复制 URL）；
- 必署组标题「素材与字体署名」（10 行逐条 `XinghouText` 或 Text + token 样式，自然换行无 Ellipsis）；
- 其他资料组（`other`）显示 ≤2–3 行；
- 折叠行（48dp 热区，整行可点，`xinghouClickable`）文案 `展开完整素材署名（17 项）` / `收起完整素材署名`，右侧 `ObservatoryGlyph` 下箭头随展开状态旋转（动画在 C7 统一封装，本批用状态角度 + motionEnabled 控制），展开时渲染 17 条 `PUBLIC` 明细，每条之间 8–12dp 间距、发丝线分隔。不在主设置页铺这 27 行。

---

## 11. C11 环境折算模块

### 11.1 数据字段与来源
`CelestialBody` 与 `CatalogDto.BodyDto` 末尾追加可空字段（默认 null，JSON 缺省兼容）：
- `surfaceGravityMps2: Double? = null`
- `solarDayHours: Double? = null`
- `siderealRotationHours: Double? = null`
- `distanceLy: Double? = null`
- `commDelayOneWaySecondsMin: Double? = null`
- `commDelayOneWaySecondsMax: Double? = null`

数据源与生成链：
- 新建人工核对的事实数据表 `data/reference/environment_fields_v1.json`（每个非空字段附带 `sourceUrl`，距离/时延组可共用条目的 `sourceUrl`），只存可核验事实或基于公开轨道常数的确定上下界（上下界在 JSON 里存计算参数并注明公式，由生成脚本算入字段，不手填无来源范围）。
- `scripts/build_reference_data.py` / 新脚本 `scripts/build_environment_fields.py`：从 NASA fact sheet 本地存档 `data/raw/nasa_factsheets/` 或已核对 NASA 页面常量提取重力/自转/太阳日，URL 写 `https://nssdc.gsfc.nasa.gov/planetary/factsheet/`（各天体具体页 URL 按 NASA 实际链接写入 JSON 与 `sources_manifest.csv`）。对于行星通信时延范围，若 `AstronomyEngine`/轨道数据无当前瞬时距离，按轨道半长轴与偏心率给出日心距范围再算相对地球距离几何上下界（计算脚本内写明 AU、光速 `299792.458 km/s` 常数），字段存秒数范围，UI 显示「单程约 X–Y 分钟」并在组说明用一句中性「按轨道距离范围」表达（不出现「参考/估算」禁词）。对火星同时核对 NASA 明确任务通信范围 3–22 分钟（优先采用有文献直接给出任务的 3–22 分钟，来源 NASA Mars 2020 通信页 URL 已存在于 `sources_manifest.csv`/调研链接）；月球用近远地点距离算约 1.2–1.3 秒或精确秒值范围。
- 特殊天体：Titan `solarDayHours = 15.945 * 24`、木卫一/土卫二/木卫二/海卫一/谷神星等潮汐锁定天体太阳日=公转周期（从可核验事实表读值）；Sgr A* 等距离用已核验来源光年值（Sgr A* 约 26,700 光年，对应 `distanceLy = 26670` 或来源文献精确值，T CrB 约 3,000 光年等）并填单程光速秒数 `distanceLy * 365.25 * 86400`（光速年定义换算，区间 min=max 时 UI 显示单值「约 X」）。黑洞/遗迹无重力字段保持 null，对应组隐藏；脉冲星毫秒级自转没有普通昼日概念则 `solarDayHours` 留 null 并可用 `siderealRotationHours` 显示自转周期（若实现自转显示，按格式化纯函数处理秒/毫秒量级）。
- 修改 `build_catalog_v10.py`、`build_special_catalog.py` 或统一 enrichment 脚本将字段写入 JSON；禁止只手改 JSON 而不改生成脚本（写幂等守卫：跑生成脚本 `--check` 或对比重生成结果无 diff）。将新来源追加进 `data/sources_manifest.csv` 的生成流程（`build_sources_manifest.py`），保证 URL 唯一、字段合法。

### 11.2 `EnvironmentConverter`（`core/domain/.../env/EnvironmentConverter.kt`）
纯 Kotlin object：
- `celsiusToKelvin(c: Double) = c + 273.15`、`celsiusToFahrenheit(c: Double) = c * 9 / 5 + 32`、`fahrenheitToCelsius(f: Double) = (f - 32) * 5 / 9`；格式化复用 `TemperatureFormatter`（新增 `formatConvertedCelsius(valueC: Double, unit: TemperatureUnit, compact: Boolean = false)` 或直接调用 `formatKelvin` 传转换后的 K 以复用科学计数阈值 1e5；写测试锁定 ≥1e5 科学计数）。
- 气压：`hpaToKpa = hPa / 10`、`hpaToBar = hPa / 1000`、`hpaToAtm = hPa / 1013.25`（1 atm = 1013.25 hPa = 101.325 kPa = 1.01325 bar，NIST 常数写注释/常量）。
- 重力：`gravityRatio(localG: Double) = localG / 9.80665`；`equivalentWeightKg(earthKg: Double, localG: Double) = earthKg * localG / 9.80665`（也可给牛顿力 `forceNewton = earthKg * localG`，UI 明确写「等效称重 X kg」避免把质量变化说错；体重/输入为负或 NaN/无穷时返回 null 不显示异常计算）。
- 时间：`localDayToEarthHours(solarDayHours)`、`earthDayToLocalDays(earthDays, solarDayHours)`（除零/null 安全返回 null）。
- 通信：`commDelayRoundTripSeconds(oneWay) = 2 * oneWay`；纯格式化 `formatDurationRange(secondsMin, secondsMax, locale=US)`：按量级自动选秒/分钟/小时/年（<120 秒显示秒，<180 分钟显示分钟，<96 小时显示小时，更长显示天或年，光年尺度直接按年显示 `X 万年`，区间同单位合并为 `X–Y`），负值返回 null。
- 首页读数入口值构造纯函数 `environmentSnapshotFor(body: CelestialBody, unit: TemperatureUnit)` 返回各组可空视图模型（组数据全 null 时该组不渲染），方便单测火星（sol 24h39m35s、重力约 0.377g、通信 3–22 分钟）、月球（29.53 地球日）、无重力黑洞组隐藏。

### 11.3 UI 入口与 Sheet
- 入口位于首页「观测」区块内 `InstrumentGrid` 下方，48dp 高整行可点文本「环境折算」+ 右侧轻箭头（左对齐、页边距对齐、无卡片、无 emoji），点击设置 `showEnvironmentSheet = true`（纳入 `paused` 条件，与 15 日/建议/预警 Sheet 互斥）。
- `feature/weather/.../sheet/EnvironmentSheet.kt`：`XinghouSheet`（标题「环境折算」，上限 88–90% 自适应高度、内容 `verticalScroll`、页边距 20dp）。四组用 `Hairline` 分隔（不嵌套卡片）：
  1. 「温度与气压」：当前读数换算行（°C/°F/K 同时显示选定与参考行或直接一行「当前温度」按当前单位显示，另提供输入换算框「输入温度（°C）」默认当前摄氏温度字符串，实时换算显示 °C / °F / K 三行或一行三值不挤压，200% 分行显示）；气压组仅当 `pressureHpa != null` 显示（读数 + 输入气压 hPa 换算 hPa/kPa/bar/atm，无气压隐藏子组）。
  2. 「重力与重量」（`surfaceGravityMps2 != null` 才显示）：重力比「约 0.38 g」与本地重力加速度、输入地球重量 kg（默认 `60`，纯数字键盘 `KeyboardType.Decimal`、无 ± 按钮、不持久化）→ 等效称重 kg。
  3. 「时间」（有 `solarDayHours` 或 `siderealRotationHours` 才显示）：本地太阳日对应地球小时/天数（火星格式化 `24 小时 39 分` 或精确 `24h 39m 35s` 中文文案「约 24 小时 39 分」），1 地球日折合本地日；潮汐锁定对象若太阳日=轨道周期在说明中用中性「与公转周期相同」（不要写「模型」）。
  4. 「通信时延」（有单程秒数范围才显示）：单程、往返格式化范围。
- 输入解析纯函数 `parsePositiveDecimal(input: String): Double?` 处理空串（空时对应输出隐藏或显示当前值说明，推荐空时显示「—」且不报错）、非法字符、超限（如 >1e12 拒绝），由 `EnvironmentConverterTest` 覆盖。文本输入样式用 `XinghouTypeScale.Body`，禁止裸 `.sp`。

---

## 12. C12 概率校准、周期口径与回测

### 12.1 实施前文献核验（硬要求）
在改 C12 数值与 Profile 前，先派独立调研子代理联网检索可核验一手来源（NASA/论文 DOI/arXiv/官方任务页），核对并输出链接、原文口径摘录与可用数值区间，写入 `docs/superpowers/specs/2026-12-25-c12-evidence-notes.md`（或作为本规格附录单独提交的小证据文档）与 `data/sources_manifest.csv` 生成源。至少覆盖：
- Sgr A* 近红外耀发频率（文献中的典型范围与是否不规则）与单次持续时间；只有找到明确原文频率区间才启用 Poisson 校准。
- M87* 磁场极化结构跨年翻转/慢变时间尺度（证明非 7 天正弦周期）。
- 磁星巨耀发稀有性（SGR 1806-20 2004 事件、SGR J1935+2154 自转 3.24s 与 FRB 200428 关联），证伪 30 天周期和 20–25% 日概率。
- T CrB（约 80 年再发）与 RS Oph（约 15 年再发）复发间隔及不规则性，维持 EVENT/WATCH 不给精确日期。
- SS 433 轨道周期（约 13.08 天）与进动周期（约 162.4–162.5 天）分离；V404 Cyg 轨道周期约 6.47 天；Cygnus X-1 轨道周期约 5.60 天；Io 公转约 1.769 天；Titan 太阳日约 15.945 地球日；KELT-9b 轨道周期约 1.481 天（精确小时由文献值换算）；脉冲星自转毫秒级与天气活动周期分离。
- 火星全球尘暴频率口径（NASA 平均约 3 火星年，另有 6–8 地球年间隔表述，写区间年际差异）。
- 地球/火星大气概率或沙尘校准可回测项（按已有 Montabone 2015、MEDA 2024 等 `docs/04` 链接核对，不新造论文）。

引用链接必须实际 HTTP 可访问或 DOI/arXiv 可解析（用 WebFetch 或 curl 带真实 UA 核验状态码与标题），登记完整 URL，核验失败的链接不写入正式证据字段。

### 12.2 校准模型接口（core:domain / core:model）
在 model 增加纯数据配置：
```kotlin
data class EventRateSpec(
    val mode: String, // "POISSON" 或 "WATCH"
    val ratePerDayMin: Double? = null,
    val ratePerDayMax: Double? = null,
    val referenceUrl: String,
    val calibrated: Boolean = false,
)
```
`EventRateSpec` 挂到 `SpecialSpec` 末尾可选字段（`val eventRate: EventRateSpec? = null`），由目录 JSON DTO 与 `build_special_catalog.py` 生成（特殊目录 JSON 加 `eventRate` 可选对象，脚本为唯一写入源），`SpecialWeatherEngine.Profile` 同步读取。
`HazardProbability.kt`（domain 纯函数）：
```kotlin
fun poissonAtLeastOnce(ratePerDay: Double, windowHours: Double): Double? // rate<0 或 window<0 或非法 -> null；1-exp(-rate*h/24)
fun probabilityWindow(spec: EventRateSpec?, hours: Double): Int? {
    // spec == null || !spec.calibrated || spec.mode != "POISSON" || referenceUrl 非 https 开头 -> null
    // rateMin/Max 缺任一或范围倒置 -> null
    // 用 rate 中点计算 24h 或 hours 窗口至少一次概率并四舍五入 Int（0..100），不伪造逐小时精准曲线
}
```
规则：
- 仅 Sgr A* 等**确有文献发生率且通过核验**的对象启用 `mode = "POISSON", calibrated = true`，窗口采用预报步长或明确时间窗（小时点用 1 小时或 3 小时间隔与窗口说明一致；为避免同一日相邻小时都显示高 24h 概率混淆，UI 只在 15 日选中详情显示按 24h 窗口的校准概率，24h 列表不显示概率行；内部 `probabilityWindow` 按传入 `hours` 精确计算，ForecastDay 用 `hours = 24.0` 或日长度规则，HourlyPoint 也用真实窗口 `hours` 但不在 24h UI 呈现数字）。
- M87*、磁星巨耀发/FRB、T CrB、RS Oph、无发生率来源的类星体/遗迹等 `mode = "WATCH", calibrated = false`，`probability` 为 null。
- `SpecialWeatherEngine` 生成 `ForecastDay`/`HourlyPoint` 时把 `probabilityCalibrated` 设为 `probability != null && profile 对应 eventRate.calibrated`（通过 `ProbabilityPolicy.calibratedProbability` 一致），不再对未校准项输出 `probabilityBase + wave*40` 正弦概率。`conditionFor` 在 `prob == null` 时 FLARE/MAGNETAR/QUASAR 分支走「监测中」/低活动态，绝不落「强耀发」「巨耀发警戒」伪警报分支（检查第 268–273 行 `prob == null` 已先分支，保留并加强测试覆盖每个 PROBABILITY pattern 的 null 分支）。
- **温度与周期去伪**：对无真实周期依据的遗迹/星系/黑洞活动，Profile 温度振幅 `swingK` 改为 0 或保留物理有依据的小幅昼夜/轨道调制（禁止无文献的 8760h、720h 假周期大幅正弦温度波；Sgr A* 吸积电子温度/本征温度若有随机耀发模型不画伪周期大幅温度正弦，改为基准温度 + 已观测相位/平稳基线）。分两类字段或注释明确「轨道/自转周期」与「进动周期」，目录 `details` 周期文本与 Profile 参数一致性写单测：SS 433 `orbitPeriodHours`（若新增可选字段）13.08d 与展示进动 162.4d 分开，V404 6.47d、KELT-9b 1.481d（35.544h，容差 ≤0.5%）、Titan 15.945d、Cyg X-1 5.6d、Io 1.769d；T CrB/RS Oph 的复发间隔不作为天气温度波动周期（天气相位周期可置 24h 纯窗口但振幅 0，UI 周期槽展示真实物理/复发说明文本并标注「事件监测」）。
- 概率 UI 联动（T12.3）：U10 15 日选中详情使用 `forecastProbability(day)`，非空显示「概率 X%」（24h 窗口口径可在特殊对象详情用中性词「24 小时活动概率 X%」，比裸「概率」更准确且不破坏沉浸）；生活建议 `hasProbability` 判断改用已校准概率（`SpecialWeatherEngine` 内部 `prob != null` 只在已校准非空时为 true，原本就一致）。

### 12.3 回测扩展与报告
- `scripts/backtest_offline.py`：
  - `schema_version` 升 `"1.2"`；保留原 7 个气候 `cases` 结构与结论一致性，新增 `special_cases` 数组（或并入 `cases` 但同步 `audit_v10.py` 不再硬编码 `cases == 7`，改为 `schema_version == "1.2"`、基础气候 7 项 id 全在、`special_cases` 非空且全 PASS）；
  - 新增周期核对项：Io 公转、Cyg X-1 轨道、SS 433 轨道与进动分离、V404 轨道、Titan 太阳日、KELT-9b 轨道周期（从引擎/Profile 实际值读取计算，不与硬编码期望自比：测试/脚本应从生成的目录 JSON 或解析 `SpecialWeatherEngine` Profile 常量读取实际周期，与文献期望值比误差阈值；仅 Python 从 `catalog_special_v11.json` 的 `specialSpec`/`periodHours` 字段读取，所以生成目录必须带真实周期字段而非 Python 读自己写的常数——在 `SpecialSpec` 或目录 `climateSpec` 明确写入真实 `periodHours` 与周期语义 `periodKind: "ORBIT" | "SOLAR_DAY" | "PRECESSION" | "NONE"`，回测直接核对 JSON 中的真实值）；
  - 火星尘暴频率区间检查（周期年数换算地球年落在约 5.5–8.0 年口径区间）；
  - 概率输出 sanity：遍历所有特殊 Profile 的 24h/小时窗口输出，断言 `calibrated=false` 概率全 null，`calibrated=true` 概率在 [0,100] 且单调于窗口小时数（同速率下窗口越长至少一次概率越大，边界测试）；
  - 报告写入 `data/processed/climate_backtest_report.json`（及 `docs/04` 回测表同步数字）。
- `audit_v10.py` 同步 schema 1.2 与新增 special 断言；`SpecialWeatherEngineTest` 与新增 `HazardProbabilityTest` 覆盖 Poisson 数学值、WATCH 全 null、周期一致性、SS433 两周期分离、温度无伪大周期振荡、单位显示。

---

## 13. C7 动效、U15 与 U19 集成

### 13.1 MotionTokens 2.0 与统一封装
`MotionTokens.kt` 保留现有顶层属性名（委托到新分组或保持值），新增嵌套对象：
```kotlin
object MotionTokens {
    object Feedback {
        val press = spring<Float>(dampingRatio = 0.86f, stiffness = 600f)
        val pressOut = spring<Float>(dampingRatio = 0.9f, stiffness = 520f)
        val toggle = spring<Float>(dampingRatio = 0.82f, stiffness = 520f)
    }
    object Transition {
        val pageIn = tween<Float>(320, easing = EasingEmphasized)
        val pageOut = tween<Float>(240, easing = EasingEmphasized)
        val sheetIn = spring<Float>(dampingRatio = 0.88f, stiffness = 360f)
        val sheetOut = spring<Float>(dampingRatio = 1f, stiffness = 460f)
        val color = tween<Color>(300, easing = EasingEffects) // Color 类型可放 Motion.kt 避免 token 文件额外依赖或仍用 ui.graphics Color（已有模块依赖）
    }
    object Content {
        val enter = tween<Float>(260, easing = EasingEmphasized)
        val exit = tween<Float>(180, easing = EasingEmphasized)
        val expand = spring<IntSize>(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)
        const val staggerStepMs = 28
    }
    object Follow {
        val snap = spring<Float>(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.001f)
    }
    object Number {
        val roll = tween<Float>(260, easing = EasingEmphasized)
    }
    object IconLoop {
        const val weatherPeriodMs = 16_000
        const val advicePeriodMs = 6_400
        const val metricPeriodMs = 12_000
    }
    // 旧名 Press/PressOut/SheetIn/SheetOut/DockDot/Enter/Exit/StateChange/... 保留指向上述新 token
}
```
新建 `core/designsystem/.../theme/Motion.kt`：
- `@Composable fun rememberMotionEnabled(): Boolean = LocalMotionEnabled.current`（复用 MainActivity 的 ContentObserver，不重复注册 ContentObserver）。
- `fun <T> motionSpec(enabled: Boolean, active: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> = if (enabled) active else snap()`（纯函数可单测 disabled 为 snap spec）。
- 统一可组合封装（全部内部读 `LocalMotionEnabled.current`，调用方不需要重复传 enabled）：
  - `@Composable fun <T> xinghouAnimateFloatAsState(targetValue: Float, animationSpec: FiniteAnimationSpec<Float> = MotionTokens.StateChange, label: String = ""): State<Float>` —— 泛型名改准确：`xinghouAnimateFloatAsState` 返回 `State<Float>`；同类提供 `xinghouAnimateColorAsState`、`xinghouAnimateDpAsState`（内部 motionEnabled false 时 `snap()`）；
  - `@Composable fun MotionAnimatedVisibility(visible: Boolean, modifier: Modifier = Modifier, enter: EnterTransition = ..., exit: ExitTransition = ..., content: @Composable AnimatedVisibilityScope.() -> Unit)`：包装 `AnimatedVisibility`，`motionEnabled=false` 时若 visible 直接渲染内容于普通 Box（或传 `EnterTransition.None`/`ExitTransition.None` + `MutableTransitionState`，更稳妥是 motionEnabled false 时 `if (visible) Box(modifier, content)`，不用动画 API）；
  - 按压统一：淘汰 `StateLayer.kt` 的无补间 scale 版本或让 `xinghouClickable` 内部使用唯一弹簧按压 `Animatable`（读 `LocalMotionEnabled.current`），按压时只做 `graphicsLayer { scaleX = scale; scaleY = scale }` 不触发重排；统一触觉反馈只在一个层触发（删除 SettingsScreen 手动震动叠加）。`StateLayer` 若无其他用途删除文件并清理守卫；`PressScale` 统一代理到同一实现。
- 列表/组件改造点（全部核对减少动效）：
  - `XinghouNavHost`：使用 `MotionTokens.Transition` 时长（motionEnabled 已接，保留并核对 predictive back 参数与 navigation 2.8.3 默认行为，pop 缩放不宜过大：当前 pop 0.90 改为轻量 0.96，避免缩放感突兀）。
  - `HomeScreen`：Sheet `BackHandler` 已在前置批移除；Sheet 打开状态互斥集中在一个 sealed/data state `HomeOverlay`（`None`、`FifteenDay`、`LifeAdvice`、`Alerts(initialId)`、`Environment`），单一状态天然保证互斥与 `paused`（减少多布尔状态漏改导致 Sheet 叠层）。迁移后 `HomeScreen` 无 5 个分散布尔/可空状态。`tween` 改走 `xinghouAnimateColorAsState`（仅非 pager 状态）或 pager 直接插值。首屏区块入场不做每次切页重复 stagger（LESS IS MORE，避免切地点整页乱动；仅导航进入时整体 NavHost fade/slide 已够，**拍板落地裁决：取消 T7.3 首屏区块逐个 stagger 建议**，因为切页时会造成文字跳位感，改用平滑主题与内容过渡即可——记入 ledger Ruling）。缩略图/图片加载用占位渐变 + 淡入（motionEnabled 关闭直接显示）。
  - 温度单位切换：`Hero` 温度文本与单位标签做轻量 `NumberRoll`（如 `AnimatedContent` 上下滑动 + fade，motionEnabled=false 时直接 Text，等宽数字 `tnum` 已由 token 提供或补 `fontFeatureSettings = "tnum"`）。
  - `FifteenDaySheet`（U10-A 横向版）：列选中高亮与下方选中详情区文字切换用淡入/短滑过渡（motionEnabled false 直切）；不再出现旧的行内 `animateContentSize`（因为 U10-A 用常驻详情区，以 U10-A 为准更新 T7.3 描述）。
  - `LifeAdviceSheet`/`LifeAdviceSection`：打开走 Sheet 弹簧，三日切换无多余跳动；瓦片按压统一。
  - 管理/添加：搜索清除与结果变化轻量 fade（不逐键抖动整列位置，列表项稳定 key + `Modifier.animateItem(fadeInSpec, fadeOutSpec, placementSpec)` 且关闭动效时不传 placement 动画或用状态 key）；删除后列表项协作 `animateItem`（管理页已有 `animateItem` 的保留并确认读 `motionEnabled`）；撤销条与 `notice` 提示条改用 `MotionAnimatedVisibility`（或顶部固定槽位 `AnimatedVisibility` 不引起剩余列表瞬间跳动：撤销条当前占位推动列表，改为底部 Dock 上方悬浮条或预留固定高？LESS IS MORE：撤销条出现在底部固定位置浮层 `Box` overlay 不挤压列表布局，避免进出时整列位移，且 5 秒自动消失带滑入淡出）；添加高亮背景/描边颜色用 `xinghouAnimateColorAsState`。
  - 管理页「恢复默认」确认弹窗：拍板迁移到统一底部确认壳（`XinghouSheet` heightFraction 自适应约 0.42–0.6）还是保留对话框？推荐统一 `XinghouSheet` 轻量确认面板（标题「恢复默认列表」，正文「将清空当前 N 个目的地并恢复 4 个默认目的地」，两个并排按钮「取消」（次色）与「恢复默认」（危险色，明确动作），返回/遮罩走壳 dismiss 动画，按钮热区 ≥48dp，无 emoji）。这与 C3「统一 Sheet 壳」及用户禁止未统一弹窗偏好一致，记为已落地决策。
  - `SettingsScreen`：删除行内多余手动震动，clickable 移到 padding 外侧保证热区 ≥48dp；温度单位文字切换用 `MotionAnimatedVisibility` 或简单 `AnimatedContent` 封装；许可折叠箭头旋转走 `xinghouAnimateFloatAsState`。

### 13.2 减少动效守卫
`audit_deep.py` 新增静态检查：
- `HomeScreen.kt`、`SettingsScreen.kt` 中不得对 Sheet 状态出现 `BackHandler` 直接置空；`XinghouSheet.kt` 必须含 `BackHandler` 调用 `dismiss()`；
- 非白名单文件（白名单仅限 `Motion.kt`、`XinghouSheet.kt`、`MotionTokens.kt`、`GlyphMotion.kt`）不得直接调用 `animateColorAsState`、`animateFloatAsState`、`animateDpAsState`、`AnimatedVisibility`、`AnimatedContent`、`rememberInfiniteTransition`；使用自定义封装；
- `Modifier.animateItem` 只允许在已读取 `LocalMotionEnabled` 或使用统一封装的文件出现，或封装 `Modifier.xinghouAnimateItem()`；优先提供 `Modifier.xinghouAnimateItem()` 封装并在列表使用它。

---

## 14. 死代码、测试与守卫防假绿

### 14.1 死代码与未用 token 清理（C13 前专门一批或并入 C7 后）
在最终功能稳定后用 Grep 二次确认零业务引用，再删除：
- `core/domain/.../usecase/WeatherUseCases.kt`（未被任何调用点使用）；
- `core/designsystem/.../component/Plate.kt`、`DataNumber.kt`、`EnvironmentChip.kt`、`DialogSystemBars.kt`（若二次 Grep 仍零调用）；
- `core/designsystem/.../theme/WeatherTheme.kt` 兼容别名（若零 import）与 `StateLayer.kt`（若已并入 `xinghouClickable`）；
- 未引用 token 字段（`LayoutTokens.cardCorner/innerCorner`、`GlyphTokens` 旧未用字段、`ShapeTokens` 未用字段、`TypeScale.kt` 旧未用项、`MotionTokens` 完全未用且非兼容旧名者——若 MotionTokens 旧名仍被外部引用则保留在 MotionTokens 委托，不保留两份值）。
同步删除 `audit_v10.py`/`audit_deep.py` 中强制这些死文件/死 token 存在的断言与 `REQUIRED_FILES` 条目，更新 `docs/10` 文件清单。**禁止**把死代码留着只为过守卫。

### 14.2 自动测试补齐
1. **纯 JVM 测试**：
   - `core:model`：新增概率校准字段默认 false 兼容、AccentColorPolicy 1000 随机色与边界测试（model 已有 junit）。
   - `core:domain`：所有新策略纯函数测试（概率、仪表快照、过程摘要、DayAdvice、Sheet 拖拽阈值、PagerSyncPolicy、SelectionGate、15 日列策略与曲线标签防重叠、RecommendationSession、SearchIndex 等价与性能、EnvironmentConverter、HazardProbability、周期一致性）。JUnit4 已在 domain 使用，协程基础用 `runBlocking` 即可，不依赖未缓存的 coroutines-test（若缓存有 `kotlinx-coroutines-test` 再用于 ViewModel `Dispatchers.setMain`）。
   - `feature:settings`：加 `testImplementation(libs.junit)`，测 `parseAttribution` 分组解析（9+1、17、other、非法行容错但不静默丢 CC BY）。
   - `core:data`：加 `testImplementation(libs.junit)`，将 `CatalogAssetLoader` 的纯 JSON 字符串解析提取到纯 Kotlin 函数（文件内非 Android 部分），JVM 测试直接读模块 `src/main/assets/offline/*.json` 验证 98/30 合并、环境字段解析、概率字段默认 false、ID 唯一。处理 `profileinstaller:1.3.0` 本地无 AAR：在 `core/data/build.gradle.kts` 仅对 unit test 配置 `configurations.matching { it.name.contains("UnitTest") }.configureEach { resolutionStrategy.force("androidx.profileinstaller:profileinstaller:1.3.1") }`（本机缓存 1.3.1 有 AAR，不联网也能跑）并加 `testOptions.unitTests.isReturnDefaultValues = true`，先离线运行验证通过再写报告；若仍被其他 AAR 缓存阻塞，按 systematic-debugging 查依赖树精确解决，不得绕开测试。
   - `feature:weather`：加 `testImplementation(libs.junit)`，测纯 overlay reducer（`HomeOverlay` 互斥、`alertSheetRequest` 解析当前页 body、索引删除夹紧）。若给 `HomeViewModel` 写单测需 coroutines-test，先检查缓存；无缓存时联网下载 `org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0`（测试依赖不进 APK）后写 `HomeViewModelTest`（`UnconfinedTestDispatcher`/`StandardTestDispatcher` 覆盖单位切换持久化与选中页同步）。推荐联网拉一次 test-only coroutines-test 写真实 ViewModel 测试。
2. **仪器化 Compose UI 测试（`:app` `androidTest`）**：
   - 一次性联网拉取 test-only 依赖（主 app 离线守卫不扫描 `build.gradle` 测试依赖网络 API；Manifest 仍无 INTERNET）：
     `androidx.test:runner:1.6.2`、`androidx.test.ext:junit:1.2.1`、`androidx.compose.ui:ui-test-junit4`（版本由 BOM 2024.09.00 管理，冲突以 Gradle 解析为准）、`androidx.benchmark:benchmark-macro-junit4:1.3.1`（如该版本离线解析失败则查询本地缓存或 Maven Google 可用版本 1.3.x）。
   - `app/build.gradle.kts` 配置 `testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"` 与 `androidTestImplementation(...)`，补 `debugImplementation(libs.androidx.compose.ui.test.manifest)`（需在 catalog 加坐标 `ui-test-manifest`）。
   - 测试使用真实 domain/仓库接口 fake（仅测试代码）驱动公开 `HomeRoute`/`LocationsRoute`/`SettingsRoute`：
     - 外层 pager 从非 24h 区域横滑切页、24h 区域横滑不切页（U16）；
     - 生活建议 tile 与三日列内容边界中心与列中心偏差 ≤2dp（用 `getUnclippedBoundsInRoot()` 实测，证伪左对齐旧实现）；区块标题左边缘等于页边距；
     - 15 日横向日列存在、今天胶囊横向留白 ≥12dp（通过测试 tag 的容器与文本边界差测量）、点击第 5 日下方详情区更新对应日期/温度、不叠顶部旧趋势带；
     - 管理左滑只露删除不直接删、点击删除后撤销恢复、同时只一张展开；删除按钮左缘无圆角由静态守卫覆盖；
     - 预警多条轮播 `stateDescription` 第 N/M 条存在、点击第 2 条详情定位高亮、persistent-only 入口打开环境提示组；
     - 系统返回键关闭 Sheet 走退场（测试关闭动效开启时按 back 后 Sheet 不立即从 semantics 树消失，动画结束后消失；用 `mainClock` 控制帧验证 `dismiss` 非瞬时）；
     - 交互节点 48dp 热区断言（对 `testTag` 标记的关键按钮断言 bounds 宽高 ≥48dp）；
     - 减少动效关闭时无无限动画导致 `waitForIdle` 卡死（测试 `LocalMotionEnabled provides false`）。
3. **Macrobenchmark / Baseline Profile（放 `:app` androidTest）**：
   - 模拟器若支持 `adb root`（AOSP userdebug 镜像通常支持），编写 `StartupBenchmark`（`StartupTimingMetric`，`StartupMode.Cold` 5 次迭代）与 `ScrollBenchmark`（`FrameTimingMetric`：首页滚动、Pager 切页）并运行，结果写入验收报告与 `docs/03`/交接；同时用 `BaselineProfileRule` 采集 baseline profile 放入 `app/src/main/generated/baselineProfiles/baseline-prof.txt`（若工具链输出位置不同按官方生成路径复制，并验证 APK 内打包或启动指标改善），再重跑冷启动对比。
   - 若镜像不允许 root 导致 Macrobenchmark 官方拒绝运行，不得伪造通过：改用 `adb shell am start -W` 冷启动 5 次中位数、`dumpsys gfxinfo framestats` 真实帧耗时分布（P50/P90/Jank 帧数）、`dumpsys meminfo` 内存实测，保留测试源码与明确环境原因，并在最终交付如实说明哪项以替代仪器数据完成。目标努力使 Macrobenchmark 真正运行通过。

---

## 15. C13 实机验收矩阵与通过标准

### 15.1 环境与方法
- AVD `xinghou_test`（API 35），必须用 `-gpu host -no-snapshot -no-window -no-audio -no-boot-anim -memory 2048` 并在**同一 Python/PowerShell 进程生命周期内**启动、采集、`adb emu kill` 清理（可用 Python 脚本 `subprocess.Popen` 包 `try/finally`），确认结束后无残留 `qemu-system-x86_64` 进程。
- 不使用 `swiftshader_indirect` 做场景验收（10 秒降档 STATIC）。采集日志 `adb logcat -s XinghouScene` 须确认 API35 主路径为 `path=AGSL quality=HIGH`（若主动测试 LOW/STATIC 档须另存对应测试场景说明，不混作 HIGH 证据）。
- 每个场景采集前确保：
  - 应用最新构建已安装；
  - 交互已触发（点击/滑动后等待目标 `uiautomator` 节点文本出现或坐标到位）；
  - 数据已加载（节点树含预期温度/标题，非 Splash/空白/加载骨架）；
  - 不用假数据填充（真实 App 仓库、真实目录与引擎输出）。纯行为 `androidTest` 可用测试 fake 验证逻辑，但归档截图矩阵必须来自真实 App。
- 截图非空检查：Pillow 计算像素标准差/颜色数，若近纯色（如方差 <阈值）立即判失败重拍；同时记录当前前台 Activity 与窗口尺寸。
- 所有截图用原生分辨率，不拉伸造假；每次改 `wm size`、`wm density`、`settings put system font_scale` 后，下一组或结束时必须恢复（`wm size reset`、`wm density reset`、`settings put system font_scale 1.0`、`cmd statusbar` 状态恢复，最后卸载/关闭模拟器前确认）。
- 目录整洁：
  - 将当前 `docs/screenshots/v33_20261225/` 整体迁入 `docs/archive/screenshots_legacy_20261225/`（或 `docs/archive/screenshots_legacy_20261225_v33/` 并在归档索引登记）；
  - `docs/screenshots/` 下只保留**一个**最新目录 `docs/screenshots/c13_20261225/`（外加 `README.md`），旧 `.screenshots/` 临时目录若在根目录则清理或保持 gitignore 且最终删除；
  - README 顶部 4 张展示图链接更新到新目录；
  - 连续录屏的完整 mp4 放临时目录，抽取关键中间帧 PNG 归档，临时 mp4 不提交大文件（保留抽帧 + 帧时间戳/偏移 manifest JSON 作为证据）。

### 15.2 必拍场景清单（预计 ≥45 张 PNG + 中间态序列）
默认 393dp（1080×2340 @440dpi）：
1. 首页默认火星首屏、滚动中部、滚动到底部（底部「数据说明」到 Dock 上沿像素间距实测 `16dp±4dp`，换算像素按当前 density：`16dp * 440/160 = 44px`，容差 ±11px）。
2. 目的地主题色跨页：拖动到 50% 时相邻目的地同屏（左右两页内容同时可见，Dock 圆点/指示随进度），松手吸附新目的地主题色（accentFunctional 变化）静态帧。
3. 预警：
   - 真实目录下找到有多条非 persistent 活跃预警的目的地/时刻（通过 domain/仓库测试或脚本列出真实产生多条活跃预警的 bodyId；若默认时刻无多条，可在模拟器上用系统时间设置或选择天然多预警点位生成真实多条，记录点位与条件，不伪造 alert 对象）；拍轮播首卡 peek + 指示器；
   - 预警详情多卡（从点击第 2 条打开，显示分组、定位高亮、返回键退场后回首页）；
   - 仅 persistent 环境提示入口与 Sheet 环境组（找真实仅 persistent 天体，若无任何真实组合能在自然时刻产生 persistent-only，则在仪器测试中构造该组合验证逻辑，并在 C13 报告如实注明该子项由 Compose UI 测试覆盖、不用假数据冒充真机截图——优先先在代码里查找天然存在的 persistent-only 天体与时刻，月/水/冥王星真空常驻提示极可能满足 persistent-only）。
4. U10-A 15 日：打开首屏（昨日/今天起始、今日整列胶囊、12dp 留白、横向日列与共享曲线、图例一行、选中详情区），横滑到后部日期并点击某日选中详情更新帧，曲线标签密集场景帧。
5. 生活建议：首页建议区块居中静态帧（含图标与标签），生活建议 Sheet（三日正文各不相同、全列居中、底部无重复数据说明）。
6. 观测仪表与「环境折算」入口；打开环境折算 Sheet（当前读数与换算组、含输入区）及滚动到底。
7. 管理页：默认列表（缩略图无明显像素锯齿、选中主题色），左滑未松手/刚松手展开直角删除区中间帧，点击删除后撤销条出现帧，点击撤销恢复后列表帧，保底只剩 1 个时拦截提示帧（可通过依次删除真实目的地到 1 个再测试，或重开管理页验证，测完恢复默认列表），「恢复默认」统一确认面板打开帧与取消后无数据变化验证。
8. 添加页：首屏推荐胶囊（双行去重、无图标无重复父名），搜索「火星」/「太阳」结果帧（验证去重与非重复标题），搜索「核心」「X-1」「北冕」命中特殊命名帧；点击一个胶囊后立即出现高亮过渡后的已添加帧（注意上限 10，先恢复默认 4 再操作）。
9. 设置与素材许可：设置首页（数据来源 ≤2 行、许可行「素材与许可」），许可 Sheet 必署可见帧，点击「展开完整素材署名」后公有领域展开帧（URL 无截断/可换行），返回键关闭后仍在设置页。
10. 图标特写裁切对照图：从原图裁切 Hero/建议/仪表/Dock 区域生成组合图仅供审计临时使用（不进正式目录或标注为审计裁切图），核对 `GlyphSpec` 线宽/光学对齐。

多形态矩阵（每个形态至少覆盖首页首屏/底部、15 日、生活建议、管理、添加、设置/许可中的关键页，不得像上一版只拍首页）：
- 320dp 窄屏（按交接实测可用参数：保持 1080×2340，`wm density 540` 得 320dp 宽）：首页、U10 15 日、生活建议 Sheet、管理、添加、设置；再加一组 200%（在 320dp 或 393dp 上明确记录组合）：
- **320dp + 200% 组合**（`wm density 540` + `font_scale 2.0`）：首页、15 日、生活建议、管理、添加、设置——全部必须无重叠/关键文字裁切（为此新 UI 的 `topBlockHeight` 和曲线高度策略必须预留足够高度）。
- 393dp + 200%：`font_scale 2.0`，`density` 恢复 440（1080 宽 = 392.7dp）：首页、15 日、生活建议、管理、添加、设置/许可。
- 360dp（如 `wm size 1080x2340` + `wm density 480` → 360dp）：首页与 15 日。
- 150% 字号（`font_scale 1.5`，393dp）：首页与 15 日。
- 平板（`wm size 1680x2520` + `wm density 320` → 840dp）：首页顶部、首页底部（4 列观测/6 列建议）、15 日、管理、添加；**平板 200%**：首页与 15 日。
- 横屏（`wm size 2340x1080` + `wm density 440`）：首页（Hero 32%）、15 日 Sheet（横屏可滚动、曲线不溢出）、管理页。
- 折叠展开/折叠两态：若 AVD 不支持折叠铰链模拟（Pixel 5 AVD 非折叠设备），用宽度断点等效尺寸（compact 360dp 与 unfolded 840dp 平板已覆盖布局断点）并在报告说明 `xinghou_test` 硬件形态无铰链，未伪造铰链姿态；如有条件可用第二个 foldable AVD（SDK 内已有其他镜像则可建，无则按断点实测记录）。
- 昼夜对比：选择同一地球/火星点位，在暮光/白天/夜晚（可利用模拟器系统时间 `adb shell date` 调整，注意 API35 模拟器 `adb shell date` 需要 root 或 `cmd alarm set-time`；`adb root` 后 `date -s` 或 `service call alarm` 可改时钟）拍三张真实昼夜光照与 `uDaylight` 对比截图，测完恢复自动网络时间/原时钟；若改时钟失败则用引擎单测验证 `solarElevationDeg → uDaylight` 单调关系并记录。优先尝试 root 改时钟实机三态截图。

### 15.3 连续帧与录屏抽帧（真机模拟器运行，非后期伪造）
通过 `adb shell screenrecord` 或高频 `exec-out screencap`（screenrecord 15–30fps 足够中间态）录制以下动作，用 Python/ffmpeg 或逐帧读取提取真实帧并记录文件 SHA/时间顺序（纯 Python 读 mp4 难，优先安装/检查 `ffmpeg` 或用 `adb exec-out screencap` 在拖拽/动画过程中以 ~10–20Hz 抓帧；更可控的是用 `adb shell input touchscreen swipe` 慢速分段滑动并在每段滑动同时 `screencap`，或用 UI Automator 注入慢速手势 `UiDevice.performSwipe`/`Injection` 配合抓帧；也可用 shell `input swipe` 长 duration 1000ms 然后在第 200/500/800ms 并行 `screencap`——写 Python `threading.Thread` 在 swipe 子进程运行期间定时抓屏，抓到的是系统合成器真实中间帧，不用改图）：
- 首页 pager 横滑 25%/50%/75%（三张中必须两张相邻地点文字/场景同时可见，用 OCR 不可用时直接视觉审计 + 图像边缘/区块位置检查；子代理直接 Read PNG 肉眼确认两地点同时可见与 Dock 联动）。
- 管理页左滑 40% 露出与松手吸附中间帧（删除按钮逐步露出，且列表 4 个未减少）。
- U10 15 日横滑中间帧（日列与共享曲线一起移动，不错位分离）。
- Sheet 打开上滑与返回键下拉退场中间帧（证明返回键不再瞬切消失：抓 back 后 100ms 帧仍存在面板且位置已开始下移，末帧完全关闭）。
- 开启系统/应用减少动效后重录切换：无位移弹跳，状态直接切换且功能可用。

### 15.4 性能与 TalkBack
- **性能**：
  - 冷启动 `am start -W`（`pm clear` 后）≥5 次记录 TotalTime/WaitTime，拆分目录 IO 与首帧（logcat 时间戳或代码内临时性能 trace 点仅 debug 日志 tag `XinghouPerf`，用户界面不可见；如加正式代码保持轻量 `SystemClock.elapsedRealtime` 仅在 debug/诊断输出或 AndroidX Tracing）。对比旧文档基线（约 15s Splash）显著下降并给实测数值。
  - `dumpsys gfxinfo com.xinghou.weather framestats` 在首页滚动、24h 横滑、15 日横滑、Pager 切页各采集一段，计算 P50/P90/P95/P99 帧耗时与 >16.7ms/>32ms 帧占比；目标中端模拟器大部分帧 ≥30fps 体验且 HIGH 档不频繁降到 STATIC（logcat 验证），低端模拟通过限制模拟器 CPU（AVD 启动 `-cores 2` 且 PowerShell 设置进程 affinity 到 2 个逻辑核并降低优先级或 Windows Job Object CPU rate）模拟低端预算：记录降档行为只降采样/步进/层数、不降风格、不卡死操作。
  - `dumpsys meminfo` 记录 PSS 峰值（场景 HIGH 滚动/切页后），检查无持续增长泄漏（来回切页 20 次后 PSS 回落/稳定，增幅阈值如 <15%）。
  - Macrobenchmark 按第 14.2 节尽量实际运行，产出 JSON 指标。
- **TalkBack**：
  - 启动 AVD 后立即检查 `adb shell pm list packages` 是否含 `com.google.android.marvin.talkback`。若预装：开启无障碍服务（`settings put secure enabled_accessibility_services com.google.android.marvin.talkback/.TalkBackService` 与 `accessibility_enabled 1`），用键盘 DPAD/Tab 或 `adb shell input keyevent KEYCODE_DPAD_...`、无障碍焦点遍历（`uiautomator dump` 含 `focused="true"` 节点追踪）走完整主链路：首页标题/温度单位/3 日动作/预警轮播/建议/环境折算/Dock 管理添加 → 各 Sheet 打开与关闭 → 管理/添加/设置 → 许可折叠，抓每个焦点节点的文本/描述与 TalkBack logcat（`logcat -s TalkBack` 或 accessibility 事件日志）证明朗读内容非空、顺序合理、轮播有「第 N 条/共 M 条」、无「模拟/模型/星候预警」禁词。
  - 若 `xinghou_test` 未预装 TalkBack：先在本地磁盘搜索系统镜像内 TalkBack APK（`system-images/android-35` 下 `find *.apk`），或创建/使用预装 Google APIs 的本地已有 AVD；若本机确实无任何 TalkBack 安装包，则从可信来源（Google 官方/系统镜像包）获取 TalkBack 安装到本地测试 AVD（不打包进项目），完成上述实测；测试完恢复原 `enabled_accessibility_services`。只有真实开启 TalkBack 服务并遍历验证才算完成，不能以「TalkBack 语义已写」替代实测通过。
- **交叉审计（C13 收口门）**：
  - 最终全分支 code review（最强可用模型子代理）对照本规格与批准 8 项逐条审代码 diff、测试和守卫，找出 Critical/Important 全部清零。
  - 两轮独立只读**视觉与交互**交叉审计（两个独立子代理，各自 Read 新截图矩阵 PNG 与本地参考图、核对 manifest/连续帧指标与录屏抽帧）：第一轮审视觉（居中/对齐/边距/胶囊留白/锯齿/图标统一/颜色与对比/遮挡/截断/LESS IS MORE/三形态适配）；第二轮审交互链路与规格遗漏（U09–U19 映射、C4/C5/C6/C7/C9/C10/C11/C12 功能、返回退场、手势仲裁、减少动效、文案一致与禁词、截图真实性）。发现问题全部修复并重拍受影响截图、重新审计，不带未解决 P0/P1 结束。
  - 最终确认无未说明的遗漏；已批准延期项必须在交接与待办文档的「延期登记」中逐条有去向，不冒充完成也不丢失。

---

## 16. 文档归档与交接收口规则

1. 唯一待办文档只保留 `docs/14_v10_全量交叉审计与下一步待办.md`：
   - 开工第 0 批即把旧 `0`、`1`–`13` 历史底稿剪切到 `docs/archive/14_v10_历史审计与旧待办底稿.md`，`docs/14` 保留现行执行批次表（实时更新状态）、已拍板口径、延期登记表与验证基线。
   - `docs/superpowers/plans/2026-12-25-v32-audit-implementation.md` 与 `2026-12-25-v33-unified-plan.md` 及 `2026-12-25-v33-editorial-layout-2-design.md` 在确认新规格/计划吸收全部有效剩余项后 `git mv` 至 `docs/archive/`（若排版蓝图仍含现行几何细节，可在新规格第 5 节已完整替代后归档；保留的 v3 视觉设计文档顶部加现行规格链接与取代范围说明）。同步 `docs/archive/README.md`、所有现行引用与 `audit_v10.py` 的 `REQUIRED_FILES`/归档断言。
2. C13 全部通过后：
   - 新建 `docs/19_v35_工作流切换交接文档.md`（含新 HEAD、全部完成批次与提交哈希、验证任务数/失败数/耗时、截图矩阵与性能/TalkBack 证据路径、延期项与唯一推荐后续顺序），将 `docs/18_v34_工作流切换交接文档.md` `git mv` 到 `docs/archive/`；
   - 更新 `README.md`（状态、9 模块、截图链接、交接链接、已验证特性，无未 push 谎言；远端状态如实写不主动 push）、`docs/03`、`docs/08`、`docs/00`、`docs/01`、`docs/04`、`docs/10`、`docs/screenshots/README.md`、`docs/archive/README.md` 与 `audit_v10.py` 的现行文档链接和归档守卫；
   - 全量守卫、单测、`assembleDebug` 再跑一次全绿，独立终审复核文档与代码一致；
   - 本地将 `feat/v34-to-c13` fast-forward 合并回 `main`（或按最终 git 状态保持 `main` 与所有提交一致），删除临时分支，工作区 `git status` 干净，**不 push**；
   - 清理 SDD 临时工作区（`.superpowers/sdd/...`，gitignored）前把全部 `Ruling:` 决策汇总进最终用户交付说明。

---

## 17. 开工前冲突扫描与控制器裁决记录（写入 SDD ledger）

以下为控制器在写计划时已裁决的跨任务冲突，实施者与审核者以此为准：
1. **Ruling 1（分支与路径）**：不使用 git worktree，在当前工作目录创建本地分支 `feat/v34-to-c13` 开发，全部完成后本地 fast-forward 回 `main`。原因：AVD/SDK/文档绝对路径与用户既定流程绑定当前目录，worktree 会脱离用户观察目录；在独立分支上实施满足不直接在 main 上裸改的要求，且不 push。代价若错：需要一次本地分支切换，无代码损失。
2. **Ruling 2（U09 卡片与图标颜色歧义）**：用户「全按推荐」遇到选项文字同时列出两个备选时，按 LESS IS MORE 与文档倾向裁决：建议 tile **不加卡片**，天气图标用**少彩色小块面 + 线条**。代价：若用户更想看到浅卡，只需在 AdviceTile 外层加一层背景 token，不影响布局结构。
3. **Ruling 3（U12 预警双文案统一）**：区块头与详情 Sheet 大标题都统一为 **「预警提示」**，详情内分组标题用「预警与风险」「环境提示」。理由：U12 的核心抱怨就是外层与弹层标题不一致，若外层「预警提示」而 Sheet 大标题「预警与风险」仍是同类不一致；且 4 字满足 L1 长度约束。代价：两个字符串常量调整即可换词。
4. **Ruling 4（U11 五个特殊标题）**：按批准清单采用精确结果「黑子本影/太阳」「太阳核心/太阳」「X-1/天鹅座」「T CrB/北冕座」「银核观测面/银河系」，不机械把「北冕座T」剥成无意义的单字母「T」。代价：纯函数中 3 个显式名称覆盖项，有全 128 项测试锁定。
5. **Ruling 5（概率与游标）**：仪表「活动与概率」游标在未校准概率时不画未校准百分比位置（fraction 固定 0.5 或纯非概率节律映射，取固定 0.5 避免暗示概率），caption 显示「监测中」或「周期节律平稳」；仪表读数游标永不为动画摆动。代价：视觉少一个随机摆动的指标，但数据诚实且更稳。
6. **Ruling 6（特殊对象太阳高度）**：不恢复旧 P1-昼夜5 的伪太阳高度，特殊对象保持反伪造守卫；视觉光照只读可证相位/模型参数。代价：特殊天体不做「日出日落」宣传式光照，符合硬科幻物理诚实。
7. **Ruling 7（首页区块 stagger）**：取消旧 T7.3「首页区块首次进入 stagger 位移」建议，改用导航级平滑转场、主题/颜色与内容淡入。理由：多区块错峰位移在长页面与分页切换时会造成跳动与重组开销，违背 LESS IS MORE 与苹果式稳定感。代价：少一种入场花哨效果，换取稳定与流畅。
8. **Ruling 8（ ObservatoryGlyph 与读数指针）**：`ObservatoryGlyph` 归为操作/导航图标，不做持续循环；持续循环只覆盖 Weather/Advice/Metric 图标；仪表数值游标不摆动，仅装饰光环微光。代价：满足「图标循环」的沉浸反馈同时不造成导航图标躁动或读数漂移。
9. **Ruling 9（U10-A 详情交互）**：U10-A 用下方常驻选中详情区替代旧行内展开，因此 C7 中「15 日行内 `animateContentSize` 展开」改为「15 日选中详情区内容过渡与选中指示过渡」，测试同步更新。代价：旧计划 T7.3 对应句改写，无功能丢失。
10. **Ruling 10（XinghouSheet 修复时机）**：Sheet 内部 BackHandler + dismiss 状态机 + 移除外部直接置空 BackHandler 提前到前置批完成，不拖到 C7；C5/C11 新 Sheet 从第一天起就走正确退场。代价：前置批多改一个壳组件，但避免所有新 Sheet 返工。
11. **Ruling 11（缩略图并发与 U13 同批）**：`SceneThumbnail.kt` 的高分辨率解码、LRU 上限与 Semaphore 并发限制与 U13 缩略图重烘焙同批落地，C9 只做整体验收。代价：C9 任务文件列表少一个文件，减少同文件两次大改。
12. **Ruling 12（本批结束与分支合并）**：所有实现、测试、截图与两轮终审完成后，控制器执行本地 fast-forward 合并回 `main` 并清理临时分支（不 push），满足用户「确认完成后结束目标、工作区干净」要求，不触发 push 等外部副作用。
