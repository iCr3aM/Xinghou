# 星候视觉语言 v3「观测台 Observatory」与 UI / 代码 / 架构重构设计

> **现行视觉裁决以 [v3.4 至 C13 批准规格](2026-12-25-v34-to-c13-approved-design.md) 为准，本文仅保留未被覆盖的设计史**：现行视觉裁决以 v3.4 至 C13 批准规格为准，本文仅保留未被覆盖的设计史；下文中旧 Filament 优先、旧 15 日竖向方案、旧模块/测试数与指向 docs/14 历史章节的描述均已被覆盖或迁入归档底稿。
>
- 日期：2026-12-24
- 基线：`HEAD 22a3c93`（`docs: 回填视觉/UI/3D 重构设计、方案 A/B/C 调研与下一工作流交接`；工作区干净，未 push）
- 状态：待评审 / 待实施（本轮只产出设计文档，不改动业务代码）
- 范围：彻底脱离小米天气 UI 风格与现有「半透明玻璃浮卡」范式，建立星候自有的视觉语言、组件体系、页面信息架构、动效与触感规范、数据模型接口、模块与代码架构重构方案及分阶段落地路径。
- 与旧文档的关系：
  - 本文件**取代** [`2026-12-24-visual-ui-3d-refactor-design.md`（已归档，仅历史参考）](../../archive/2026-12-24-visual-ui-3d-refactor-design.md) 第 5 节中以「深色沉浸 + 半透明玻璃卡片」为主体的视觉方向与页面规格；
  - **保留**该文档第 6 节之后的 `:core:scene` 抽象、Filament 主渲染 + AGSL/GLES 回退、性能预算与 3D 场景分期方向，并在第 5.7 节重新对齐边界与验收；
  - 原 [docs/14 历史底稿第 2、9 节](../../archive/14_v10_历史审计与旧待办底稿.md) 已拍板的历史口径（仅作设计史追溯）：完全离线、零权限、不做站体、主温度即参考层本征温度、°C/°F/K 三态与科学计数、特殊对象与普通地点统一上限 10、界面文案不出现模拟/模型等破坏沉浸感词汇。
- 参考图归档：`docs/ui_reference/round_20261224/`（本轮 9 张 497×1080 截图，见第 1.1 节）。

---

## 0. 本轮拍板记录（2026-12-24 第二轮，已确认）

| 编号 | 决策 | 落地口径 |
|---|---|---|
| D9 | 观测台是**视觉语言**，不是任务控制台 | 产品内核仍是面向未来人类的普通天气 App：打开 → 当前温度 / 天气 / 高低温 → 逐时 / 逐日 → 详情 / 生活建议 → 地点管理，保持今日天气 App 的 5 秒识别路径；「观测台」只负责材质、排版、仪表与场景表达；不出现任务日志、科考作业、设备清单式文案，不把仪表做成需要读说明书的专业面板 |
| D10 | **只做深色主题** | 不设浅色主题、不做切换入口与浅色扩展位；所有 token 只维护深色一套 |
| D11 | 字体改用开源的 **Sarasa UI SC（更纱黑体 UI 简体）** | SIL OFL 1.1；按应用字符集子集化打包 Light / Regular / SemiBold 三个字重；保留版权与许可文件并登记 `data/sources_manifest.csv`；子集化属修改，如原字体声明 Reserved Font Name 则内部改名；验证 `tnum` / `lnum`；字体缺失回退系统字体；不打包完整字体包（TTF 全包约 713 MiB） |
| D12 | **预警同步纳入** | `WeatherAlert` + `AlertEngine` + 首页预警卡 + 预警详情在 R2 同步落地；首期不做系统通知与桌面小组件；预警由本地风险引擎生成，v3.2 起统一「预警 / 风险提示 / 监测 / 环境提示」口径，不显示「风险提示」署名，文案过禁词守卫 |
| D13 | 数据缺口**先审计再深化** | 新增 R1.5 数据深化批次；可物理推导或确定性生成的字段（逐时风、气压周期、能见度、降水概率、昨日数据、预警输入等）补齐；**AQI 不伪造**（离线无六项污染物浓度），首版不显示；详见 5.10 |
| D14 | 3D 场景引擎**沿用 Filament 优先** | 先做 R5 最小原型量测体积 / 帧率 / 首帧，再锁定 Filament 版本与 ABI 裁剪；AGSL 默认与回退不变 |
| D15 | 测试矩阵**加入平板 / 横屏 / 折叠屏** | 覆盖 Compact / Medium / Expanded 窗口尺寸类别、横屏与折叠屏展开 / 折叠状态；布局规则见 4.11，矩阵见 5.8 |

---

## 1. 输入与现状审计

### 1.1 本轮 9 张参考截图的分组解读

| 文件 | 画面内容 | 归类与可借鉴点 | 需避免 |
|---|---|---|---|
| `01_current_venus_cards.jpg` | 金星 麦克斯韦山脉：棕色渐变背景、3 日卡、24 小时卡、2×2 详情卡、底部三件套 | **当前星候**。信息结构已具备 3 日 / 24h / 详情四格 / Dock 的基本骨架 | 卡片为低对比半透明棕色，层次弱；数字与说明层级不明显；24h 卡底部被 Dock 挡 |
| `02_reference_shenzhen_home.jpg` | 深圳：深靛蓝渐变、悬浮 3 日卡、逐时卡（时间 / 曲线 / 温度 / 图标 / 风速）、降水预报卡、紫外线与湿度卡 | **参考应用**。逐时卡把风速作为第五行信息；空气胶囊与主屏留白克制；模块按「决策顺序」排列 | 参考应用仍以多层半透明玻璃卡为主，与旧星候同质化；降水雷达小图依赖在线数据，当前离线零权限不适用 |
| `03_reference_15day_dark.jpg` | 15 日深色：5 列、今日高亮胶囊、温度曲线与点、风速行 | **参考应用**。列高与曲线带占比紧凑，今日列用独立圆角面板强调 | 每列信息密度偏高时 320dp / 200% 字体会挤压；高亮胶囊与卡片同为半透明叠层 |
| `04_reference_15day_light.jpg` | 15 日浅色：昨天 / 今天 / 明天 / 周六 / 周日，双曲线（高低温）、AQI 胶囊、夜间图标、风速 | **参考应用**。「昨天」弱化列让时间有方向感；高温 / 低温用两条线分开读；AQI 只用小胶囊表达 | 浅色只作信息结构参考；已拍板 D10 只做深色；AQI 因离线无六项污染物浓度不伪造、首版不显示（见 5.10） |
| `05_current_venus_hero.jpg` | 金星首屏：标题 + 地表温度副行、超大 377°、条件与高低温、能见度胶囊、3 日卡、24h 卡被 Dock 截断 | **当前星候**。主温度作为版面锚点有效；副行口径必须保留 | Hero 高度 48% 过大，3 日卡与 24h 卡首屏关系失衡；温度、状态、胶囊之间节奏松散；背景像一层模糊色块 |
| `06_reference_shenzhen_hero.jpg` | 深圳首屏：20°、晴、高低温、空气良 52 胶囊、3 日卡、逐时卡与 Dock 重叠 | **参考应用**。Hero 压缩到约 40–42% 屏高，信息重心上移；空气胶囊只占一行 | 3 日卡与 24h 卡之间缺少呼吸空间；玻璃卡在亮背景下对比不足 |
| `07_current_venus_detail_advice.jpg` | 金星详情：2×2 详情卡、3×2 生活建议、数据说明、Dock | **当前星候**。详情四格与生活建议 3×2 的信息分组正确 | 详情四格是「标题 + 大数字 + 一条无意义细条」，缺少仪表可视化；生活建议瓦片为同色方块，缺少个性；纵向间距过松 |
| `08_reference_baoan_instruments.jpg` | 宝安：2×2 仪表卡（风罗盘、日出弧线、气压表盘、舒适度条）+ 3×2 生活建议 + 底部署名 + Dock | **参考应用**。详情卡从「数字卡」升级为「仪表卡」是当前星候最需要吸收的一点；生活建议图标 + 短标签的网格易扫读 | 玻璃卡面与背景融合导致数字对比不稳；表盘装饰精度与数据精度不匹配时会造成误解 |
| `09_reference_guangzhou_alert.jpg` | 广州：云层背景、寒冷黄色预警卡（标题 / 更新时间 / 正文 / 警告三角）、3 日卡、Dock | **参考应用**。预警卡位于 Hero 与 3 日卡之间，标题 / 时间 / 正文 / 图标层级清晰；级别用图标 + 文字而非仅颜色 | 预警正文直接露出官方气象台署名与长段公文；星候统一使用产品内「风险提示」口径 |
| 说明 | 9 张图均归档在本仓库 `docs/ui_reference/round_20261224/`，文件名前缀 `current` 表示当前星候截图，`reference` 表示参考应用截图 | 仅作版式、信息层级与仪表形态参考，不复制素材、图标或文案 | — |

### 1.2 当前实现盘点（代码事实）

| 文件 | 行数 | 现状与问题 |
|---|---:|---|
| `core/designsystem/.../theme/XinghouTheme.kt` | 335 | 单一 `XinghouTokens` 同时存放颜色、间距（`Space0..Space92` 共 40 余个无梯度刻度）、尺寸、布局阈值、形状、描边；`XinghouType` / `XinghouLineHeight` 各一套字号但缺少字重、字距、数字字形与自适应规则；`GlassCard` 等组件直接引用该对象 |
| `core/designsystem/.../theme/WeatherTheme.kt` | 202 | `HeroPalette` 把场景色、内容背景、卡片 tint、描边、文字色、火星尘暴分支全部写在一起；`pageGradientBrush` 只做整页渐变；地球 / 火星 / 月球等分支为命令式 `if` 链，难以扩展到 30 个特殊对象 |
| `core/designsystem/.../component/GlassCard.kt` | 47 | 10dp 阴影 + 三段白色透明渐变 + 1dp 白描边；在棕色、蓝色、橙色场景上 tint 都是白色 alpha，和背景融合后对比不稳定 |
| `core/designsystem/.../component/PressScale.kt` | 38 | 已接入轻触觉 `TextHandleMove` 与弹簧缩放，但只缩放不变色；`indication = null` 的调用方较多，按下反馈依赖缩放 |
| `core/designsystem/.../component/FloatingDock.kt` | 170 | 底部三件套 + 圆点窗口；圆点宽度与颜色已有弹簧；`DockCircle` 与 `PageIndicator` 均为白色透明圈，缺少与整体视觉语言一致的「控制层」定义 |
| `core/designsystem/.../component/FifteenDaySheet.kt` | 586 | 15 日自建 `ModalBottomSheet` 形态（当前为条件渲染），曲线用 Canvas + `TextMeasurer`，列内槽位固定；Sheet 与页面没有统一壳 |
| `core/designsystem/.../component/LifeAdviceSheet.kt` | 287 | 生活建议 Sheet 同样自建壳；与 15 日 Sheet 的圆角、头部、滚动、系统栏处理各自实现 |
| `core/designsystem/.../component/WeatherGlyph.kt` / `MetricGlyph.kt` / `AdviceGlyph.kt` | 238 / 216 / 231 | 天气、指标、建议三套 Canvas 线性图标，描边 1.2–2.2dp 混用；`WeatherGlyph` 覆盖普通与特殊天气 |
| `core/designsystem/.../scene/ShaderScene.kt` / `WeatherScene.kt` / `ScenePlate.kt` | 888 / 742 / 430 | 运行时全量 AGSL 程序化场景，`uTilt` / 视差 / 传感器透视已接入；`ScenePlate` 与 manifest 保留参考与许可登记 |
| `feature/weather/.../HomeScreen.kt` | 1116 | 单文件包含 `HomeRoute`、`HomePageContent`、`HeroStage`、`EnvironmentPillChip`、`ThreeDayCard`、`ForecastRow`、`HourlyCard`、`DetailGrid`、`DetailCard`、`LifeAdviceCard`、`AdviceTile`、`FooterNote`、`rememberTiltParallax`；布局、样式、动效、数据读取混在一个文件 |
| `feature/locations/.../LocationsScreen.kt` | 900 | 管理页与添加页共用一个文件；含卡片、搜索、推荐胶囊、滑删、图标绘制；样式 token 与业务布局混合 |
| `core/domain/.../advice/AdviceEngine.kt` | 457 | 生活 / 旅行口吻已全量重写，禁词表覆盖普通与特殊引擎；文案结构化尚不完整（温度为占位符，部分说明仍为整句） |
| `core/domain/.../climate/ClimateEngine.kt` / `SpecialWeatherEngine.kt` | 808 / 415 | 25 点小时 + 15 日预报、昼夜相位、特殊对象三类预报已具备；尚无 `WeatherAlert`、逐时风速、气压 / 湿度 / 能见度结构化字段、AQI；Earth 恒为晴间多云、风速固定 3.2 m/s，雨雪分支不可达；特殊对象 details 为静态 4 条，`specialDetails()` 未被调用，逐时标签硬编码 UTC+8、`solarElevationDeg = 90*sin(2π*phase)` 非真实太阳高度（详见 5.10） |

### 1.3 现状问题归纳（来自旧审计与本轮对照）

1. **风格同质化**：黑底 + 白色半透明 28dp 圆角卡 + 左对齐小标题 + 大号白字，是当前星候、参考应用与小米深色参考的共同形式；用户明确要求摒弃。
2. **材质不可读**：`GlassCard` 的白色 alpha tint 在棕色火星 / 金星、蓝色地球、橙色暮光场景上叠出不同灰阶；表面与背景融合后，正文与次级文字对比不稳。
3. **信息层级扁**：卡片内「小标题 + 大数字 + 说明」三行在同一视觉强度；详情卡四格缺少仪表语言；生活建议网格缺少区分度。
4. **首屏比例失衡**：Hero 48% + 3 日卡使 24h 卡被 Dock 压住；参考应用首屏重心更靠上（3 日卡约从 40–42% 屏高开始）。
5. **动效与触感零散**：`pressScale` 只缩放不改色；Sheet 条件卸载导致退出无动画；Hero 跟手拖动缺速度与回弹；打开 Sheet 时 Hero 未暂停；减少动画开关未全量接入。
6. **架构耦合**：token、布局常量、组件、场景色、页面逻辑交织；`HomeScreen.kt` 1116 行、`LocationsScreen.kt` 900 行；`GlassCard` 与各 Page 直接引用同一 token 对象，导致「一套样式多处实现」风险。
7. **可访问性缺口**：部分 Canvas 文本不参与无障碍与 fontScale；热区存在 30–36dp 元素；200% 与 320dp 虽有自适应字号补丁，但布局策略仍是被动缩字而非真正的重排。

---

## 2. 联网调研与迁移结论

调研覆盖以下角度：主流天气应用形态与商业共性、开源天气应用、优秀重设计案例、Android / Material 3 Expressive、Apple HIG / Liquid Glass / visionOS 空间设计、可访问性与 WCAG 2.2、数据可视化与不确定性表达、数字排版与字体、触感与动效、天文 / 科学仪表界面、设计 token 架构、Compose / AGSL / Filament 落地性能。以下只摘录对本案有直接决策影响的结论，完整链接见第 8 节。

### 2.1 天气应用的结构共性

- 对 45 款在架天气应用的分析指出：首屏必须在**不滚动**的情况下回答「现在多暖 / 会不会湿 / 什么时候」；数据点通常 5–6 个，温度字号远大于其他元素，因为用户是在**识别**而不是阅读；小时预报横向滑动、日预报纵向列表；管理地点是第二高频页面；预警需要粒度分级。常见错误是背景插画抢数字、把露点 / 气压 / 能见度等所有数据赋予同等权重、把广告放在小时条下方。来源：[Weather app UI: what 45 shipping weather apps actually build](https://www.mobileappdesign.io/blog/weather-app-ui)。
- 该分析同时指出大多数商业天气产品外观高度相似，原因在于任务窄且高频；**新布局会增加识别成本**。因此新视觉语言应改变「材质、排版、色彩与场景表达」，但**不应推翻用户已熟悉的信息顺序**（首屏结论 → 3 日 → 24 小时 → 详情 → 生活建议），避免为了不同而不同。
- Apple Weather 用「共同区域」把海量数据分成可扫描的卡片，逐时与逐日沿用同一套图标语言降低认知负担（[Pratt IXD 设计评析](https://ixd.prattsi.org/2022/02/design-critique-weather-app-iphone-app/)；[Gestalt 视角分析](https://olivia-penn.framer.ai/apple-weather-app)）。
- 优秀案例提供了四条可借鉴方向：
  - **MyObservatory 重设计**：把预警层级做成一致体系，让图表与降雨数据可访问，简化地点切换，并沉淀字体、对比度、图标与响应式规范（[Phoebe Yu 案例](https://phoebeyu.design/myobservatory)）。
  - **Arcus 重设计**：旧版根因是文字过密、缺少明显视觉层级；重设计把图表保留但重排信息密度（[Richard Westenra 案例](https://www.richardwestenra.com/arcus-redesign/)）。
  - **Mercury Weather**：顶部当前条件区用渐变色表达温度或云量，下方小时横向滑动、再下方逐日；结构与星候一致（[MacStories](https://www.macstories.net/reviews/mercury-weather-a-crystal-clear-design-for-every-apple-device/)）。
  - **CARROT Weather**：同一应用同时服务「娱乐」与「专业」两种诉求，并通过布局预设与模块开关实现个性化（[Apple Behind the Design](https://developer.apple.com/news/?id=kf623ldf)；[MacStories 5.2 布局更新](https://www.macstories.net/tag/carrot-weather/)）。星候不复制其角色化文案，但可借鉴「零散部件由统一布局预设驱动」的架构。
- **材质趋势的反证**：Forecast Bar 11.7 把「天空」改成由当前位置太阳高度与真实天气绘制的动态背景，核心是「开口前屏幕已经告诉你一些东西」（[Forecast Bar 11.7](https://forecastbar.com/whats-new/11.7/)）；RainViewer 8.0 把图层按钮改为显示图层全名、多余时间轴收进单个按钮，强调「十秒一眼」而不是堆叠（[RainViewer 8.0](https://www.rainviewer.com/fr/blog/radar-wins-the-map-screen.html)）。这说明下一阶段应把视觉投入放在**场景表达与信息层级**，而不是再加更多玻璃图层。

### 2.2 平台规范：Material 3 Expressive、Android 与 Apple HIG

**Material 3 Expressive（2025）**

- 基于 46 项研究、18,000+ 受试者，结论包括：表达性设计更易用，关键 UI 元素被识别的速度快至 4 倍；表达性设计偏好跨年龄成立（[Material 官方博客](https://m3.material.io/blog/building-with-m3-expressive/)）。
- 动效改为**物理弹簧系统**，分 spatial（空间位移）与 effects（颜色 / 透明度）两类；推荐大部分场景使用 expressive 方案（带轻微 overshoot），功能型、高频交互可用 standard 方案（[Motion](https://m3.material.io/styles/motion/)）。
- 官方给出的 expressive 规格片段：fast spatial 曲线 `0.42, 1.67, 0.21, 0.90`，时长 350ms；default spatial 为 `0.38, 1.21, 0.22, 1.00`，500ms；slow spatial 为 `0.39, 1.29, 0.35, 0.98`，650ms；fast effects 为 `0.31, 0.94, 0.34, 1.00`，150ms（[Motion specs](https://m3.material.io/styles/motion/overview/specs)）。Compose 接入方式见 [Adding Motion Physics with Jetpack Compose](https://m3.material.io/blog/m3-expressive-motion-theming)。
- 字体提供 30 个层级（15 个基础 + 15 个强调），强调样式用于突出重点信息，可配合可变字体做编辑式排版（[Typography](https://m3.material.io/styles/typography)）。
- 色彩体系强调角色（26+ 颜色角色）与对比度关系，深色主题的 surface 与 on-surface 成对设计，保证可访问对比（[Color system](https://m3.material.io/styles/color/system)）。
- 官方给出的表达性策略包括：多样形状、丰富色彩、用排版引导注意力、用容器分组、流体动效、组件灵活性，以及**只保留一到两个「英雄时刻」**——过多会分散注意力（[博客](https://m3.material.io/blog/building-with-m3-expressive/)）。本设计据此把英雄时刻限定为「场景视差 + 温度锚点」与「卡片到 Hero 的容器变形」两处。

**Android 平台规范**

- 自适应布局以窗口尺寸类别（compact / medium / expanded）组织，而非设备型号；Compose 提供窗口尺寸类别 API（[自适应应用入门](https://developer.android.google.cn/develop/ui/compose/layouts/adaptive/get-started-with-adaptive-apps)）。
- Android 14 起支持对**非线性字体放大至 200%**，字号必须使用 `sp`，不得用 `sp` 做内边距，也不得依赖固定高度假设文本只占一行（[Android 14 功能和 API](https://developer.android.google.cn/about/versions/14/features?hl=zh-cn)）。
- 预测性返回：手势未完成时预览目标页面，取消后内容缩放回原状态（[预测性返回设计](https://developer.android.google.cn/design/ui/mobile/guides/patterns/predictive-back?hl=zh-cn)）。
- 触感反馈：区分清晰（clear）、丰富（rich）与蜂鸣（buzz）三类；优先使用 `HapticFeedbackConstants` 预定义效果；高频事件（滚动）要极轻，重要事件（提交、删除）可更强；按键按压的清晰触感建议 10–20ms；视觉与触感要对齐（[Android 触感反馈设计原则](https://developer.android.com/develop/ui/views/haptics/haptics-principles)）。
- Compose 的 `graphicsLayer` 可隔离绘制指令并高效复用，适合视差、共享变形等不触发重新布局的动效（[图形修饰符](https://developer.android.google.cn/develop/ui/compose/graphics/draw/modifiers?hl=zh-cn)）。

**Apple HIG 与空间设计**

- HIG 明确规定：**Liquid Glass 只能用于控制与导航等功能层，不得用于内容层**；内容层应使用标准材质（[Materials](https://developer.apple.com/design/human-interface-guidelines/materials)）。这条规范直接支持本设计「内容不透明、控制层可轻透」的决策。
- 动效三原则：有目的地加入动效；动效可选；不要让人等待动画结束才能操作；并应尊重「减弱动态效果」（[Motion](https://developer.apple.com/design/human-interface-guidelines/motion)）。
- 空间设计把「深度」作为层级与焦点的变量，依赖距离、遮挡、阴影、反射与色温建立层次（[Spatial layout](https://developer.apple.com/design/human-interface-guidelines/spatial-layout/)；[WWDC23 Design for spatial user interfaces](https://developer.apple.com/videos/play/wwdc2023/10076)；[Principles of spatial design](https://developer.apple.com/videos/play/wwdc2023/10072)）。
- 小组件的核心是「一眼可读、即时相关」（[Widgets](https://developer.apple.com/design/human-interface-guidelines/widgets)），这对首屏 Hero 与 3 日卡的扫描效率提出同样要求。

**Liquid Glass 的可用性反证**

- NN/g 指出 iOS 26 的 Liquid Glass 在可读性与可用性上付出代价（[Liquid Glass Is Cracked, and Usability Suffers in iOS 26](https://www.nngroup.com/articles/liquid-glass/)）；Fast Company 采访的专家认为其低对比会让年长用户更难辨认（[Fast Company](https://fastcompanyme.com/technology/apples-liquid-glass-the-liquid-works-but-the-glass-is-broken/)）。
- 一篇 2025 年的用户研究论文发现：透明控件会让用户误判开关状态，前景与背景颜色混合是主要原因；用户会沿用「实心填充 = 开启」的既有约定，透明动态背景会制造冲突线索（[Through the Liquid Glass: When UI Transparency Blurs Perception](https://mau.diva-portal.org/smash/get/diva2:2082418/FULLTEXT02.pdf)）。
- 结论：星候的**内容卡片不使用实时模糊 / 半透明叠层**；仅在底部控制条、Sheet 把手与关闭按钮等「控制层」使用受控透明与背景模糊，且必须通过对比度脚本验证。

**跨品类视觉趋势**

- 2026 年的 UI 趋势综述强调：生成式与自适应界面、智能体式交互、图形优先控件、可访问性优先、有目的的动效、Liquid Glass、空间界面、数据叙事（[Mockflow UI Trends 2026](https://mockflow.com/blog/ui-design-trends)）；Smashing Magazine 从扁平到交互体验的回顾把 2025 定义为 Liquid Glass 年，并指出 2026 年在继续修正它（[Smashing Magazine](https://www.smashingmagazine.com/2026/12/moving-beyond-flat-design-interactive-experiences/)）。星候不追随液态玻璃的形态，而采纳「深度、场景、数据叙事」这三条与行星天气高度契合的方向。

### 2.3 可访问性、数据可视化与设计原则

- WCAG 2.2（W3C 2024-12-12 推荐标准）要求正文对比度 ≥4.5:1、大号文本 ≥3:1，支持文本放大到 200% 不丢失内容（[WCAG 2.2](https://www.w3.org/TR/WCAG22/)）。
- 数据可视化不能只靠颜色传达含义，需配合文字标签、形状或纹理；图形元素与背景对比 ≥3:1，文本 ≥4.5:1（[Material Data visualization](https://m2.material.io/design/communication/data-visualization.html)；[NHS Turas Accessible data](https://www.turasdesignsystem.nhs.scot/design/data-visualisation/accessible-data/)）。
- 数字排版：表格、时间戳、仪表与动态数值应使用**等高数字（lining figures）与等宽数字（tabular figures）**，避免数值变化时宽度跳动；对比阅读一串数字时等高数字明显更易扫描（[Adobe Spectrum 排版规范](https://spectrum.adobe.com/foundations/typography/applying-the-type-system)；[Web Typography: Numerals and tables](https://www.book.webtypography.net/Web-Typography_Numerals-and-tables.pdf)）。星候现有 `TabularNumbers`（`tnum`）应扩展为统一数字样式并覆盖时间、温度、气压、风速。
- 仪表盘设计原则：避免信息过载与视觉杂乱，按时间排序，按属性分组，颜色一致，呈现「信息」而非「原始数据」，并明确元数据（[Dashboard Design Patterns](https://dashboarddesignpatterns.github.io/processguidelines.html)；[论文 PDF](https://www.pure.ed.ac.uk/ws/portalfiles/portal/292854807/2205.00757_1_.pdf)）。
- 不确定性表达：概率预报宜采用「图形 + 数字」双通道；语言上优先「有…可能」而非生硬概率术语；过度精确的图示会导致公众高估确定性（[Probability forecasts – Part 2 (2026)](https://rmets.onlinelibrary.wiley.com/doi/10.1002/wea.70016)；[Mixed Uncertainty in One View (arXiv)](https://arxiv.org/html/2608.05487v1)；[BAMS 集合预报可视化](https://journals.ametsoc.org/view/journals/bams/104/9/BAMS-D-22-0192.1.xml)）。星候特殊对象的「概率 / 趋势 / 预警」三类预报应采用「等级词 + 百分比 + 时间窗」三件套，不画虚假的精确曲线。
- 交互原则：可用性十原则（状态可见、匹配心智模型、用户控制、一致性、防错、识别优于回忆、灵活高效、美观简约、帮助识别错误、帮助文档）（[NN/g](https://www.nngroup.com/articles/ten-usability-Heuristics/)）；移动会话常短于 15 秒（[NN/g Mobile Microsessions](https://www.nngroup.com/articles/mobile-microsessions/)）；希克定律、菲茨定律、米勒定律、雅各布定律分别约束选项数量、触控目标大小与位置、信息分组与沿用既有习惯（[UX Principles Explained](https://sanjayshrestha.com/blog/ux-principles-explained)）。
- 天文类应用：Sky Tonight 把底部导航与单手可达作为重设计核心（[Vito Technology](https://vitotechnology.com/news/bottom-navigation-one-handed-use-of-sky-tonight)）；SkySafari 把天空图作为主屏，顶部时间 / 罗盘 / 状态，底部工具栏（[SkySafari 帮助](https://userguide.skysafariastronomy.com/app-specific/sky-chart-help-ios)）。星候的 Hero 场景应像「观测窗」，底部 Dock 保持单手可达。

### 2.4 字体与设计 token 架构

- 三层层级 token 架构：第 1 层原始值（primitive）、第 2 层语义角色（semantic）、第 3 层组件专用（component）；语义层用用途命名而非外观命名（[Brad Frost](https://bradfrost.com/blog/post/the-many-faces-of-themeable-design-systems/)；[Figma Tokens 指南](https://help.figma.com/hc/en-us/articles/18490793776023-Update-1-Tokens-variables-and-styles)）。
- 字体选择（已拍板 D11）：采用开源的 **Sarasa UI SC（更纱黑体 UI 简体）**，SIL OFL 1.1；官方仓库与说明见 [be5invis/Sarasa-Gothic](https://github.com/be5invis/Sarasa-Gothic)、[Sarasa Gothic 字体样本](https://picaq.github.io/sarasa/)。该字体由 Inter（拉丁）、Iosevka 与思源黑体（汉字）合并而来，分为 Gothic / UI / Mono / Term / Fixed 子族与 SC / TC / HC / CL / J / K 字形区域；UI 子族为比例无衬线、窄引号，适合界面。上游全量 TTF 包每个子族约 713 MiB（[镜像站目录](https://mirror4.lzu.edu.cn/github-release/be5invis/Sarasa-Gothic/LatestRelease/?C=S&O=D)），必须按应用字符集子集化打包（见 3.5）。此前评估的 MiSans（[官方](https://hyperos.mi.com/font/about)）、HarmonyOS Sans（[华为文档](https://developer.huawei.com/consumer/cn/doc/doccenter-ux-design/font-0000001828772001)）、Noto Sans SC / 思源黑体（[授权汇总](https://terryl.in/zh-cn/blog/free-commercial-fonts)）仅作备选与回退参考。

### 2.5 技术落地参考

- AGSL `RuntimeShader` 在 Pixel 6 实测：单个 shader 约占 3–5% GPU；5 个以上相似复杂度叠加，GPU 时间从 8ms 升到 18ms，接近 60fps 预算；合并 pass 比优化单 pass 指令更有效（[AGSL RuntimeShader 性能](https://xckevin.com/en/blog/android-agsl-runtimeshader-skia/)）。
- Filament：开发者实测 4 个 ABI 合计约 5.5MB，仅保留 arm64 约 1.5MB（[Kotlin Slack 讨论](https://slack-chats.kotlinlang.org/t/29881532/i-m-trying-to-create-something-like-animoji-that-apple-has-i)）；官方定位为实时 PBR 渲染引擎，支持 GLES 3.0 / Vulkan / Metal（[Filament](https://google.github.io/filament/)）。SceneView 已重构为 Compose 原生 3.0，但其与当前 AGP / Kotlin / JVM 版本的兼容性仍需在原型阶段验证（[SceneView 迁移指南](https://sceneview.github.io/migration/)；[性能建议](https://sceneview.github.io/docs/performance/)）。
- 以上结论支撑：场景引擎分阶段推进，先完成 UI 视觉语言与数据层重构，再在 `:core:scene` 中做 Filament 最小原型与体积 / 帧率 / 首帧量测，同时保留现有 AGSL 渲染作为回退。

### 2.6 明确不采纳

| 不采纳项 | 依据 |
|---|---|
| 内容卡片使用实时模糊玻璃 / 多层半透明叠加 | Apple HIG 禁止 Liquid Glass 用于内容层；NN/g 与用户研究显示透明导致状态误判与对比不足 |
| 全屏插画与高饱和蓝天白云 PNG 背景 | 会抢走温度与数字，且在日光下可读性下降；星候改用程序化场景 + 可控遮罩 |
| 仿小米蓝灰渐变与初代配色 | 用户明确要求摒弃；视觉语言目标为自主品牌 |
| 在线降水雷达小图、真实气象台预警原文、联网 AQI | 违背完全离线、零权限与不伪造数据；可改为本地「过程卡」与「风险提示」 |
| 逐个目的地单独写死卡片配色 | 扩展性差；改为统一场景 → token 推导 |

---

## 3. 新视觉语言：星候「观测台 Observatory」

### 3.1 核心概念

> **你打开的不是一张天气预报卡片，而是一台属于这颗天体的观测仪。**

三条隐喻构成整套视觉语言的骨架：

1. **观测窗（Viewport）**：Hero 区域的天空、地表、云带是「观测窗」，负责情绪与真实感；它向内容区连续衰减，不被卡片切割。
2. **观测片（Plate）**：数据承载面不是漂浮玻璃，而是不透明的哑光「观测片」——深空碳色底、1px 发丝线、按天体矿物色微调 6%；文字在其上始终有稳定对比。
3. **仪表（Instrument）**：详情、风、气压、日照、紫外线、周期等复杂信息以刻度、弧线、罗盘、区间轨表达，像观测仪读数而不是表格。

与旧方案和小米 / 参考应用的核心差别：

| 维度 | 旧星候 / 参考应用 | 星候 v3 观测台 |
|---|---|---|
| 内容材质 | 白色 alpha 玻璃卡，随背景变色 | 不透明深空观测片 + 天体矿物色 ≤6% 微调 |
| 场景角色 | 整页渐变背景 + 卡片浮在上面 | 独立观测窗 + 连续衰减；文字只放在受控遮罩内 |
| 字体气质 | 通用 Roboto 混排、字号多套 | 编辑式排版：超细大温度 + 中等字重中文标题 + 等宽数字 + 编号式小节标 |
| 色彩 | 每个场景一套棕色 / 蓝色，重色铺满 | 中性深空基底 + 天体色只做「天空 / 强调 / 微调」；功能强调色全局唯一 |
| 详情 | 2×2 数字卡 + 进度细条 | 2×2 仪表卡（弧线 / 刻度 / 罗盘 / 区间轨） |
| 导航 | 底部三件套 + 圆点 | 控制层/仪器条：保留三件套但规范化尺寸、玻璃仅用于控制层 |
| 品牌记忆点 | 无明显符号 | 观测标尺：Hero 与主卡角的 1px 刻度角标、编号式 section kicker |

### 3.2 五条设计原则

1. **一屏回答一个问题**：首屏 3 秒内回答「此刻多暖 / 什么天气 / 趋势」；其余数据按决策顺序向下展开。
2. **场景负责感受，界面负责结论**：场景不做文字背景的花纹；数据面必须保证可读，不允许文字直接压在高对比云带或光斑上。
3. **内容不透明，控制才轻透**：观测片完全不透明；只有底部 Dock、Sheet 把手、关闭按钮等瞬态控制使用受控透明与背景模糊。
4. **数字是主角，秩序来自字体**：温度是唯一超大字；其他数字使用同一套等宽数字体系；单位小于数字、对齐基线；所有数值不因刷新跳动。
5. **一处强调色，其余退后**：每个天体场景只有一个强调色（来自场景 `accent`），交互态使用全局唯一功能色 Aurora；警示色（蓝 / 黄 / 橙 / 红）只用于预警，不用于装饰。

### 3.3 色彩系统：Atmospheric Mineral

**原始色（Primitive，中性深空基底）**

| Token | 色值（建议初始值） | 用途 |
|---|---|---|
| `Void` | `#080A0F` | 页面最底、卡片间隙透出的深空 |
| `Obsidian` | `#0E1117` | 观测片默认底色 |
| `Basalt` | `#141821` | 抬升观测片、Sheet 面板 |
| `Slate` | `#1C212C` | 交互控件底、搜索框、瓦片 |
| `Mist` | `#2A303D` | 强交互底、禁用态分隔 |
| `Ink-1` | `#F5F7FA` | 主文字 / 主数字 |
| `Ink-2` | `#B0B8C6` | 次级文字 / 说明 |
| `Ink-3` | `#7F8898` | 说明文字 / 标签 |
| `Aurora` | `#7FE3D2` | 全局功能强调色（交互、选中、链接式操作） |
| `On-Aurora` | `#06231F` | Aurora 上的文字 |
| `Signal-Info` | `#7FB8FF` | 蓝色预警 / 提示 |
| `Signal-Notice` | `#F4C76B` | 黄色预警 / 注意 |
| `Signal-Warn` | `#F2A05C` | 橙色预警 / 警告 |
| `Signal-Severe` | `#F27A7A` | 红色预警 / 严重 |
| `Temp-Cold` | `#7FB4FF` | 温度区间冷端 |
| `Temp-Hot` | `#F2A05C` | 温度区间热端 |

**语义色（Semantic，按用途而非外观命名）**

| 语义 Token | 映射 | 规则 |
|---|---|---|
| `canvas` | `Void` + 场景底部色轻微混合（≤4%） | 页面根背景 |
| `plate` | `mix(Obsidian, sceneAccent, 6%)` | 观测片；**不透明**，不同场景下变化极小 |
| `plateRaised` | `mix(Basalt, sceneAccent, 8%)` | 嵌套瓦片、按钮、搜索框 |
| `plateInset` | `Slate` | 内嵌槽位、图表底 |
| `hairline` | `#FFFFFF` @ 8% | 内部分隔线、图表网格 |
| `hairlineStrong` | `#FFFFFF` @ 14% | 卡片外描边、输入框描边 |
| `inkPrimary` | `Ink-1` | 所有主文字 |
| `inkSecondary` | `Ink-2` | 说明、副标题、未选中标签 |
| `inkTertiary` | `Ink-3` | 时间戳、单位、脚注；不得用于低于 11sp 文本 |
| `accent` | 场景 `accent`（降饱和后）或 `Aurora` | 当前天体 / 数据强调；强调色面积不超过单屏 8% |
| `accentFunctional` | `Aurora` | 操作类交互（点击、选中、焦点） |
| `scrimStrong` | `#000000` @ 55% | Hero 文字下方局部保护；仅在文字区域，不做全屏 |
| `scrimSoft` | `#000000` @ 30% | 云层与文字之间的软遮罩 |
| `statusContainer` | 对应 `Signal-*` @ 14% | 预警卡 / 胶囊底 |
| `statusInk` | 对应 `Signal-*` | 预警级别文字与图标 |
| `dataRangeTrack` | `plateInset` | 区间轨底色 |
| `dataRangeFill` | `Temp-Cold` → `Temp-Hot` 线性渐变 | 温度范围条 |
| `focusRing` | `Aurora` @ 80% | 键盘 / 无障碍焦点 |

硬性规则：

- 观测片与正文的对比度在**所有场景**下均需达到 AA：正文 ≥4.5:1，大号 ≥3:1，图形标记 ≥3:1；实施期新增 `scripts/audit_contrast.py` 对语义 token 组合自动验算。以上色值为设计初值，以脚本结果为准微调。
- 颜色不得单独承载状态：预警必须同时有级别文字、图标与时间；范围轨必须以数字显示上下限；选中态同时有描边或标记。
- 不再出现 `GlassCard` 的 `Color.White.copy(alpha = …)` 这类随背景漂移的卡片填充。

### 3.4 材质与容器：Plate（观测片）

| 层级 | 材质 | 圆角 | 描边 | 阴影 | 用途 |
|---|---|---|---|---|---|
| `Plate` | 不透明 `plate` + 顶部 1px 高光（白 10% 内描边） | 20dp | `hairlineStrong` 1dp | 无 / 0–2dp 环境暗影 | 3 日、24h、详情仪表、生活建议、管理卡 |
| `PlateInset` | `plateRaised` / `plateInset` | 12dp | `hairline` 1dp | 无 | 瓦片、按钮、搜索框、胶囊 |
| `ControlSurface` | `Basalt` @ 78% + 背景模糊 24dp + 1dp 描边 | 全圆 / 28dp | 白 16% | 8dp 柔和投影 | **仅** Dock、Sheet 头部控件、悬浮关闭按钮 |
| `Sheet` | 不透明 `Basalt` | 顶部 28dp | 顶部 1dp 白 12% | 上方 16dp 遮挡阴影 | 15 日、生活建议、设置弹层 |

- **禁止**：卡片嵌套玻璃、卡片上再盖一层模糊、全屏背景模糊、单卡实时 AGSL。
- **观测标尺**：仅 Hero 主视觉与主卡（3 日卡）四角可出现 1px、8dp 长的 L 形角标，透明度 30%；同一屏不超过 2 处，避免装饰泛滥。

### 3.5 字体系统：Editorial Almanac（编辑式历书）

**字体选择（D11）**：采用 **Sarasa UI SC**（更纱黑体 UI 简体），SIL OFL 1.1，版本在落地时固定为上游最新 release 并记录（当前上游为 v1.0.44，见 [releases](https://github.com/be5invis/Sarasa-Gothic/releases/latest)）。打包策略：

- 仅打包 `Sarasa UI SC` 的 **Light / Regular / SemiBold** 三个字重（下表中的 Medium 映射到 SemiBold）；ExtraLight 与 Bold 不打包，需要时以字重映射降级。
- 按字符集子集化：构建期脚本 `scripts/build_font_subset.py` 使用 `fonttools` / `pyftsubset`（仅构建工具，不进入运行时），输入「应用全部静态文案 + 目录 / 建议 / 特殊对象 / 常用汉字集（至少 GB2312 一级字 3,755 字）+ 拉丁、数字、标点、单位与符号」，输出到 `core/designsystem/src/main/res/font/`；单字重目标 ≤1.5MB，三字重合计在构建后量测并回填本文件。字体加载方式见 [Compose 使用字体文档](https://developer.android.com/develop/ui/compose/text/fonts?hl=zh-cn) 与 [Android 14 非线性字体放大](https://developer.android.google.cn/about/versions/14/features?hl=zh-cn)。
- 许可与登记：在 `assets/licenses/` 打包 OFL 1.1 全文与原版权声明；在 `data/sources_manifest.csv` 登记来源 URL、版本、许可、修改说明（子集化）与 SHA-256；子集化属于修改，若原字体声明 Reserved Font Name 则内部字体族改名（如 `XinghouText`）并注明派生关系，否则保留原名。
- 数字特性验证：本批次必须用 `fontTools.ttLib` 检查子集字体是否存在 `tnum` / `lnum` OpenType 特性；若缺失，数值改用 `Sarasa Mono SC` 等宽变体或独立等宽数字方案，禁止在特性缺失时宣称等宽数字。
- 回退：字体资源缺失或解析失败时回退系统字体，`TypeScale` 角色不变、字重映射到系统可用字重；`tnum` 特性缺失时降级为默认数字并保持右对齐。
- 风险与取舍：全量 TTF 子族包约 713 MiB，因此禁止整包入 APK；子集化后若出现生僻字缺字（户名、天体名、提示语），由覆盖率脚本扫描所有字符串资源与目录 JSON 生成缺字清单并拦截构建。

**统一数字样式**：所有动态数字使用 `fontFeatureSettings = "tnum", "lnum"`（等宽 + 等高）；数字右侧单位以 `0.42×` 字号呈现、与数字基线对齐；温度负号统一 U+2212。

| 角色 | 字号 / 行高（基准 393dp） | 字重 | 字距 | 用途与规则 |
|---|---|---|---|---|
| `DisplayTemp` | 104sp / 100sp；320dp 84–96sp；可用宽度内自适应 | Light (300) | -2% | Hero 主温度；唯一超大字，不随 200% 字体无界放大，超出宽度时向下取 84–104sp 拟合，不低于 64sp |
| `TempUnit` | 0.36–0.40 × DisplayTemp | Light (300) | 0 | 温度单位 ° / °C / °F / K |
| `PageTitle` | 24sp / 30sp | SemiBold (600) | -1% | 页面标题、Hero 地名 |
| `SheetTitle` | 20sp / 26sp | SemiBold (600) | 0 | Sheet 标题 |
| `Kicker` | 12sp / 16sp | SemiBold (600) | +6% | 编号式小节标，如 `01 当前观测`；中文不使用全大写伪装，靠编号与字距区分 |
| `CardTitle` | 16sp / 22sp | SemiBold (600) | 0 | 卡片标题、3 日卡「今天」 |
| `Body` | 15sp / 22sp | Regular (400) | 0 | 正文、建议正文 |
| `Condition` | 14sp / 20sp | Regular (400) | 0 | 天气现象、3 日卡条件列 |
| `Caption` | 12sp / 16sp | Regular (400) | 0 | 时间、日期、说明、风 |
| `Micro` | 11sp / 14sp | SemiBold (600) | +2% | 单位、来源、徽标；全局最小字号 |
| `Metric` | 30sp / 34sp | Light (300) | 0 | 详情仪表主值；等宽数字 |
| `NumericS` | 14sp / 18sp | Regular (400) | 0 | 24h、15 日数值；等宽数字 |
| `Button` | 14sp / 20sp | SemiBold (600) | 0 | 按钮与胶囊操作 |

**中文排版规则**

- 中文标题与正文严格左对齐到 20dp（Hero 24dp）基线；标题不使用居中式拼贴，Sheet 例外（标题居中，右上关闭）。
- 中文与拉丁 / 数字之间保留 1/4 字宽空格语义（由排版规则处理，不手写空格），如「最高 377°」保持现有空格规范。
- 一屏最多出现 5 个字号层级（不含温度与单位），禁止「同类项不同字号」。
- 行高按内容类型：大字 1.0–1.15，标题 1.25，正文 1.45–1.5，说明 1.33。
- **200% 字体**：所有字号随系统 `fontScale` 放大（温度用自适应拟合）；容器高度允许增高；关键行禁止 `maxLines=1` + 截断；必要时整页纵向滚动；固定槽位只固定最小高度，不固定最大高度。

### 3.6 形状与网格

**间距刻度（8dp 基准，取代 Space0–Space92 无梯度阶梯）**

| Token | 值 | 用途 |
|---|---|---|
| `Space1` | 4dp | 图标与文字最小间隔 |
| `Space2` | 8dp | 瓦片间距、图标与数值 |
| `Space3` | 12dp | 卡片间距、行内列距 |
| `Space4` | 16dp | 卡片内次级间距 |
| `Space5` | 20dp | 卡片内边距、页面边距（标准） |
| `Space6` | 24dp | 页面边距（Hero / Wide）、区块间距 |
| `Space7` | 32dp | 大区块间距、Sheet 内边距 |
| `Space8` | 40dp | 详情仪表与标题间距 |
| `Space9` | 48dp | 最小触控目标、列表行高 |
| `Space10` | 64dp | 大留白、Dock 底部安全区参考 |

- 页面左右边距：标准 20dp、Compact（≤359dp）16dp、Wide（≥412dp）24dp。
- 圆角刻度：`RadiusXS` 4dp、`RadiusSM` 12dp、`RadiusMD` 20dp、`RadiusLG` 28dp、`RadiusFull` 999dp。
- 卡片间距：12dp；卡片内边距：20dp；区块间距：24dp；Hero 内文字左边距：24dp。
- 网格：393dp 下内容宽 353dp（20dp 边距）；2 列时每列 170.5dp，间距 12dp；3 列瓦片每列约 106dp，间距 8dp。

### 3.7 图标与符号：Observatory Glyph

- 统一 24dp 画板、1.75dp 描边、圆头圆角；16dp 以下使用简化版（减少细节）而不是直接缩放。
- 三套符号分层：天气符号（面性填充 + 少量线性细节，适配深色底）、指标符号（纯线性）、生活建议符号（线性外框 + 一个小面积实心焦点）。
- 颜色跟随 `inkSecondary`；激活或命中时使用 `accentFunctional`；不使用渐变描边与多色图标。
- Dock 两个动作图标（管理、添加）重绘为统一描边的「表盘列表」与「十字星加号」，不用 emoji（遵循「按钮不含 emoji」的既有口径）。
- 图标尺寸：列表 22dp、Dock 22dp、天气卡 24–28dp、生活建议 28dp、详情仪表标题 16dp。

### 3.8 场景艺术方向

- **探索窗结构**：场景分为 `far`（天空 / 星野 / 天体）、`mid`（体积云 / 尘 / 气体带）、`near`（前景云丝 / 粒子 / 雨雪）、`scrim`（文字保护层）四层；`far` 与 `mid` 由 AGSL / Filament 渲染，`near` 可用 Compose Canvas 粒子。
- **场景高度**：Hero 区域高度从 48% 降至 **40%**（Compact 36%），3 日卡顶边落在 42–45% 屏高区间；首屏必须完整可见 3 日卡与 24h 卡标题行。
- **天体差异**：地球（珠峰雪穹 / 云层 / 大气透视）、火星（沙尘分级 / 蓝调暮光）、月球与水星（无大气硬光 / 昼间星点压低）、金星（琥珀霾）、巨行星（纬向云带 / 土星六边形）、太阳（按点位：光球米粒 / 黑子 / 日冕 / 核心）、冥王星（氮冰平原）、深海（光衰与海雪）、系外行星（按类型）、黑洞 / 超新星 / 磁星（吸积光环、爆发、磁力线）。
- **场景与 UI 的契约**：所有场景必须在底部 20% 区域向 `canvas` 连续衰减；Hero 文字仅放在 `scrimSoft` 保护区内；文字后方不出现高对比云带与光斑；打开 Sheet 或转场时暂停场景动画。
- **昼夜与天气**：由 `LightingState`（太阳高度角、昼光因子、天气强度、尘量）连续插值驱动主题色与场景参数，主题色切换用 `animateColorAsState` 200–320ms，禁止跨昼夜瞬跳。
- **性能**：单场景 pass 数 ≤2；每帧只更新 uniform；场景纹理 / `RuntimeShader` 只创建一次；Hero 不可见、后台、打开 Sheet 时停帧；低端机按质量档位降低噪声 octave 与粒子数。

### 3.9 动效系统：Thin-Atmosphere Motion

| Token | 规格 | 用途 |
|---|---|---|
| `Press` | 缩放 0.96（大卡 0.98）；弹簧 damping 0.85 / stiffness 900；按压叠层透明度 0→1 120ms | 所有按钮、卡片、胶囊 |
| `PressOut` | 弹簧 damping 0.9 / stiffness 700 | 松手回弹 |
| `StateChange` | 颜色 / 透明度 180ms，曲线 `0.31, 0.94, 0.34, 1.00` | 选中态、图标切换、单位切换 |
| `Enter` | 280ms，曲线 `0.22, 1, 0.36, 1`；位移 ≤8dp + 透明度 0→1 | 列表项、详情卡入场、吸顶栏出现 |
| `Exit` | 180ms，反向曲线 | 移除项、关闭浮层 |
| `SheetIn` | 弹簧 damping 0.86 / stiffness 320（约 380–450ms），同时 scrim 0→0.45 | 15 日、生活建议、设置弹层 |
| `SheetOut` | 弹簧 damping 1.0 / stiffness 460（约 260ms），动画结束再卸载 | 同上 |
| `PageFlip` | 弹簧 damping 0.85 / stiffness 320；背景视差 0.35×；阈值 25% 屏宽或 800dp/s | Hero 左右切换、管理卡回首页 |
| `NumberRoll` | 220ms 交叉淡入 + 轻微竖向位移（2dp） | 温度单位切换、时间刷新 |
| `SceneLoop` | 26–60s 连续周期，无 `snapTo(0)` 跳变 | 云、尘、耀发、颗粒 |

- 遵循 M3 Expressive：空间位移用 spatial 弹簧（允许轻微 overshoot），颜色透明度用 effects 曲线（无 overshoot）。
- 仅保留两个「英雄时刻」：① Hero 场景随传感器倾斜 / 手势产生三层视差，温度与文字产生 0.15× 反向位移；② 管理页卡片点击后容器变形放大为首页 Hero。
- `LocalMotionEnabled = false` 或系统减弱动态效果时：禁用位移 / 缩放 / 弹簧与场景循环，保留 120ms 透明度变化与按压叠层；场景显示静态首帧。
- 打开 15 日 / 生活建议 Sheet、设置页或切后台时暂停 Hero 动画并释放帧预算。

### 3.10 触感系统

遵循 Android 触感原则：少而清晰，优先 `HapticFeedbackConstants`，高频事件极轻，重要事件增强，且与视觉同步。

| 事件 | 反馈 | 说明 |
|---|---|---|
| 按钮 / 卡片按下 | `TextHandleMove` 或 `CLOCK_TICK` 轻触 | 与 0.96 缩放同帧触发 |
| Hero 翻页越过阈值 | `CLOCK_TICK` | 仅越过阈值时一次，拖动过程不连续震动 |
| 底部圆点切换 | `CLOCK_TICK` | 轻量 |
| 温度单位切换 | `CLOCK_TICK` | 与数字滚动同步 |
| 删除目的地确认 | `CONFIRM`（成功） | 仅一次；撤销给 `REJECT` |
| 达到上限 10 个 / 禁止操作 | `REJECT` | 与禁用态视觉同步 |
| 预警出现 | 不主动震动；进入页面后 `CONTEXT_CLICK` 一次可选 | 避免突兀 |
| 长按 / 拖动排序开始 | `LONG_PRESS` | 若未来实现排序 |

- 触感不得作为唯一反馈：每个触感事件必须同时有视觉变化。
- 不在滚动、场景循环、动画播放中触发触感。
- `HapticFeedbackConstants` 的 `CONFIRM` / `REJECT` 等常量在 `minSdk 26` 设备上按 API 级别分层：封装 `Haptics` 工具，优先使用常量，不可用时降级为同语义可用常量或空操作；禁止在业务组件内直接散落调用。

---

## 4. 信息架构与页面设计

### 4.1 首页（Home）结构与比例

目标（393dp×840dp 可视内容区，1080×2340 为参考分辨率）：

| 区块 | 高度 / 位置 | 内容 | 备注 |
|---|---|---|---|
| 状态栏 | 系统 | — | edge-to-edge，Hero 场景延伸至状态栏下 |
| 顶栏 / 吸顶标题 | 56dp，滚动后出现 | 地点名 + 返回 / 更多 | 吸顶时用控制层毛玻璃 + 场景色微弱混合；标题 autoFit |
| Hero | 40% 屏高（约 336dp），Compact 36% | 地名 24sp、口径副行 12sp、主温度 104sp、条件 + 高低温 14sp、环境胶囊 32dp | 场景底；文字 24dp 左边距；底部 20% 连续衰减至 canvas |
| 预警卡（条件显示） | 最小 96dp | 级别条 / 图标、标题 16sp、更新时间 12sp、正文 14sp 最多 3 行、级别标签「预警 / 风险提示 / 监测 / 环境提示」，不显示「风险提示」署名 | 位于 Hero 与 3 日卡之间；无预警时不占位 |
| 3 日卡 | 约 176dp | 3 行 × 40dp + 「查看 15 日天气」44dp | 圆角 20dp；条件列居中；温度列右对齐 |
| 24 小时卡 | 约 200–216dp | 标题、时间行、曲线带 44dp、温度行、图标行、风速行 | 5 列；横向吸附；首屏必须露出标题 + 时间 + 曲线 |
| 过程卡（条件显示） | 88dp | 地球：短时降水 / 无降水摘要；其他天体：尘暴 / 酸云 / 甲烷雨过程 | 仅摘要，不做在线雷达图 |
| 详情仪表 2×2 | 每卡 ≥148dp | 日照与周期 / 大气与气压 / 天气现象 / 辐射与紫外线 | 每卡含一个轻量仪表 |
| 生活建议 | 3×2 瓦片，瓦片 88dp | 图标 28dp + 标签 14sp；点击进入生活建议 Sheet | 卡片 padding 20dp，瓦片间距 8dp |
| 数据说明 | 48dp 触控高 | 一行说明 + 署名入口 | 进入设置页 |
| Dock | 底部悬浮，距导航栏 12dp | 左：管理 52dp；中：圆点胶囊 44dp；右：添加 52dp | 控制层材质；列表底部预留 `Dock 高度 + 32dp` 滚动空间 |

首页与旧版的主要差异：

1. Hero 48% → 40%，3 日卡起始位置由约 49% 提前到约 43%，24h 卡首屏可见。
2. 内容卡全部换成不透明观测片；页面背景不再是「Hero 渐变 + 内容另一层渐变」的拼接，而是 `canvas` 纯色，Hero 在底部衰减到 `canvas`。
3. 卡片标题统一为 Kicker（`01 3 日预报` / `02 24 小时天气` / `03 详情` / `04 生活建议`），编号是视觉记忆点，不重复堆叠大标题。
4. 详情卡由数字卡改为仪表卡，见 4.5。

### 4.2 Hero 规格

- 布局（自上而下）：地名 + 下拉箭头（24/30，点击进入管理）→ 口径副行（12sp，如「地表温度」「光球」「云顶」「观测面」）→ 主温度（104sp Light，含单位）→ 状态行（条件 + 最高 / 最低，如「晴 最高 25° 最低 15°」；单值恒温对象显示单值）→ 环境胶囊（如「能见度 约 2 km」「空气 良 52」，32dp 高；无对应数据时胶囊不渲染，文案不得出现「参考层」「模型」「模拟」等词）。
- 主温度区域使用 `autoFit`：在可用宽度内从 104sp 向下拟合到最低 64sp；`fontScale` 200% 时优先保证完整显示，而不是硬截断。
- 旧布局中 `HeroMinHeight = 380dp`、紧凑判定 `heroHeight < 420dp` 与 40% 目标冲突（393×840 的 40% 约 336dp）：实施时删除 380dp 下限，紧凑态改用 `WindowSizeClass` 宽度与可用高度比例判定；`HeroStage` 高度 = 可用高度 × 比例，但不得小于内容实测高度，并以 `audit_metrics.py` 截图测量验收。
- 背景视差：`far` 层 0.10×、`mid` 0.18×、`near` 0.28×；前景云 / 尘透明度 0.10–0.24，只围绕文字区边缘，不覆盖主数字。
- 横滑切换：跟手拖动；前景位移 = 拖动距离，背景 0.35× 视差；阈值 25% 屏宽或 800dp/s；未过阈值弹簧回弹；页面数为 1 时橡皮筋阻尼。
- 传感器：`Rotation Vector` 低通滤波（alpha 0.12），映射到 `graphicsLayer` 平移 ±6dp 与缩放 1.02；关闭动效或后台时归零。

### 4.3 预警卡规格

**数据模型（D12 纳入 R2，新增 `:core:model`）**

```kotlin
enum class AlertSeverity { INFO, NOTICE, WARN, SEVERE } // 对应蓝 / 黄 / 橙 / 红

data class AlertInput(
    val bodyId: String,
    val condition: String,
    val temperatureC: Int,
    val highC: Int,
    val lowC: Int,
    val dustLevel: Float? = null,
    val dustTau: Double? = null,
    val wind: WindInfo? = null,
    val visibilityKm: Double? = null,
    val precipProbabilityPct: Int? = null,
    val probabilityPct: Int? = null,
    val solarElevationDeg: Double? = null,
    val localHour: Int,
    val periodPhase: Float? = null,
)

data class WeatherAlert(
    val id: String,               // 由 bodyId + 规则键 + 时间窗生成的稳定 id
    val dedupeKey: String,        // 同一天体同一级别同一天去重
    val title: String,            // 如：寒冷黄色预警 / 沙尘暴橙色预警
    val severity: AlertSeverity,
    val updatedAtMillis: Long,    // 用于「5 小时前更新」等相对时间
    val validFromMillis: Long? = null, // 预计开始生效
    val expiresAtMillis: Long? = null, // 预计结束
    val onsetText: String?,       // 如：预计 2 小时后影响
    val probabilityPct: Int?,     // 如：65，渲染为「概率 65%」
    val body: String,             // 2–3 行摘要
    val action: String?,          // 如：减少外出，注意防风
    val kind: HazardKind,       // WARNING / RISK / WATCH
    val category: HazardCategory,
    val certainty: AlertCertainty?,
    val persistent: Boolean = false,
)
```

- 输入由 `WeatherSnapshot.alertInput: AlertInput` 统一提供；`AlertEngine` 为纯函数，按「天体 + 本地日期 + 规则键 + 时间窗」确定性生成，禁止随机闪烁；`AlertInput` 字段为 `null` 时对应规则不触发。
- 相对时间文案由当前时间与 `updatedAtMillis` / `validFromMillis` / `expiresAtMillis` 计算，使用设备时区的本地时间；同一 `dedupeKey` 在同一时间窗只展示一次。
- 首期仅展示于首页预警卡与预警详情 Sheet；不做系统通知、桌面小组件与常驻通知（零权限约束下不申请通知权限）。

**视觉与布局**

- 卡高最小 96dp；左侧 3dp 级别色条，级别图标在标题行右侧；标题 `CardTitle` 16sp SemiBold，更新 / 提前量 / 有效期 / 概率（仅在有依据时）用 Caption 12sp 排在一行，可换行不可截断；正文不截断；行动建议独立一行 SemiBold；底部仅显示级别标签（预警 / 风险提示 / 监测 / 环境提示），不显示「风险提示」署名。
- 级别编码：颜色 + 级别文字 + 图标三重编码，色盲可辨；`INFO` 蓝、`NOTICE` 黄、`WARN` 橙、`SEVERE` 红，背景使用对应颜色 12–14% alpha 容器。
- 交互：整卡可按压（缩放 0.98 + 叠层），点击展开完整预警详情（复用统一 Sheet）；展开后显示影响范围、行动建议与有效期。
- 文案规则：不使用「模拟」「模型」「离线模型」「系统」「机制」等破坏沉浸感或暴露实现的词；显示「预警 / 风险提示 / 监测」标签、「更新于 …」「预计 … 后影响」；概率仅在经校准后显示；不伪造官方气象台署名；v3.2 起不显示「风险提示」署名。示例：
  - 火星：`沙尘暴橙色预警 — 预计 2–4 小时后影响 — 概率 65% — 能见度可能降至约 5 km 以下 — 行动建议：减少外出，注意护目与呼吸防护`
  - 土卫六：`甲烷雨提醒 — 预计 1 小时后影响 — 低洼湖岸湿滑 — 行动建议：放慢步幅，避开积水湖岸`
  - 地球：`寒冷黄色预警 — 预计 3 小时后影响 — 最低气温将下降 8° — 行动建议：添衣保暖，减少夜间外出`
- 无预警时卡片完全不渲染，避免空状态占位。

### 4.4 3 日卡与 24 小时卡

**3 日卡**

- 3 行，每行 40dp：`今天 / 明天 / 周X`（15sp SemiBold，左对齐，宽度 44dp）→ 条件（14sp，列宽 64dp 居中，允许两行或缩字，不得裁切）→ 天气图标（24dp）→ 低温（NumericS 右对齐 44dp）→ 区间轨（高 4dp，圆角 2dp，渐变 `Temp-Cold→Temp-Hot`）→ 高温（NumericS 右对齐 44dp）。
- 区间轨按三日全局最低 / 最高归一；当日温度点用 2dp 白点标记。
- 底部主按钮「查看 15 日天气」44dp 高、圆角 12dp、`plateRaised` 底、`Aurora` 文字或 `inkPrimary`；整行可点击，附按压缩放与触感。
- 320dp 紧凑布局：隐藏区间轨上的点，条件列自适应 56dp，温度列 36dp，图标 20dp。

**24 小时卡**

- 标题行 `02 24 小时天气` + 右侧当前日期或时区说明（Caption）。
- 列宽统一：393dp 下 5 列，每列约 68dp；与 15 日 Sheet 均为 5 列，保持跨组件列数一致。
- 每列自上而下：时间（Caption，`现在` 用 `Aurora` 或高亮胶囊）→ 温度曲线带（44dp，平滑贝塞尔曲线贯穿各列，圆点标记当前）→ 温度（NumericS）→ 天气图标（24dp）→ 风速（Micro，如 `1.1 m/s`，无数据时隐藏）。
- 列间 1dp 竖线（左右 8dp 留白）；标题下 1dp 横线。
- 交互：`LazyRow` + 吸附（每列对齐，吸附时长 220–260ms）；两端橡皮筋 overscroll（0.25 位移）并弹簧回弹；滚动位置按 `bodyId` 保存；打开时默认定位到「现在」列（含前一小时共 25 点）。
- 首屏与 Dock 关系：首页 `LazyColumn` 底部预留 `Dock 高度 + 32dp`；未滚动时 24h 卡必须露出标题、时间与曲线，不允许 Dock 覆盖温度 / 图标文字。

### 4.5 详情仪表 2×2

每张仪表卡结构：Kicker 标题（16dp 图标 + 12sp 标题）→ 主值（Metric 30sp Light，单位 13sp）→ 说明（Caption）→ 仪表（底部 40–48dp）。网格 2 列，列距 12dp，行距 12dp，最小高度 148dp。

| 卡片 | 主值 | 仪表类型 | 数据与规则 |
|---|---|---|---|
| 日照与周期 | 太阳日天数 / 昼长 / 当前相位 | `HorizonArc`：地平线弧 + 太阳 / 月亮位置 + 端点刻度 | 地球显示日出日落；无大气天体显示太阳日；特殊对象显示轨道相位（确定性周期） |
| 大气与气压 | 气压值 + 单位 | `ArcGauge`：半圆弧 + 刻度 + 指针 | 无大气天体改为「真空 / 稀薄大气」并向下一格让位；数值缺失时显示「—」 |
| 天气现象 | 当前现象 | `RangeTrack`：能见度 / 沙尘等级分段轨 | 使用场景化图标 + 等级词 + 数值；不可用「晴」描述无大气天体 |
| 辐射与紫外线 | 辐射等级 | `ScaleTrack`：分段刻度 + 当前标记 | 地球用紫外线指数，其他天体用恒星辐射 / 耀发强度；标题与口径分开，不混用同一物理量名称 |

- 移除旧 `DetailCard` 底部 64dp×4dp 指示条与 `TempRangeBar` 的重复；温度范围条只存在于 3 日卡与 15 日 Sheet。
- **结构化输入**：旧目录 `details` 为文案字符串（98 基础各 4 条，部分运行时被覆盖；30 特殊对象为静态 4 条「温度口径 / 观测层 / 耀发节奏 / 历史」等，`SpecialWeatherEngine.specialDetails()` 为未被调用的死代码），不能直接驱动仪表。需在 `WeatherSnapshot` 增加结构化 `AtmosphericMetrics`（见 5.6），由引擎产出；旧 `DetailMetric` 仅作展示降级，禁止在 UI 反解析 `details` 文本。
- **特殊对象（30 个无大气 / 极端对象）仪表映射与降级**：

| 仪表槽 | 内容 | 数据来源 | 缺数据降级 |
|---|---|---|---|
| 1 周期与节律 | 周期 / 相位 / 昼面占比 | `periodHours`、`phase`、`ForecastKind` | 文本卡 |
| 2 活动与概率 | 概率 / 活动等级（替代气压表） | `probability` / `confidence` / pattern | 文字等级 |
| 3 观测面与温度 | 查看层口径 + 本征温度 | `primaryMetricLabel`、`extremeTemperatureK` | 仅主值 |
| 4 流动与风场 | 风速幅值与单位（km/s、c、m/s）；无方向不画罗盘 | 结构化 `WindInfo`（`directionDeg = null` 时仅文字） | 文本 |

- 无大气天体（月球 / 水星 / 冥王星 / 无大气卫星）不显示气压、湿度、罗盘、能见度，可显示「无大气」；`solarElevationDeg` 不再使用 `90*sin(2π*phase)` 伪造真实太阳高度，没有可证天球几何的特殊对象只显示周期相位，不生成昼夜图标。
- **AQI 决定**：离线包没有 PM2.5 / PM10 / SO₂ / NO₂ / O₃ / CO 六项浓度，按 HJ 633—2026 的 IAQI 公式无法得到可信 AQI；首版不显示 AQI，目录与模型保留 `null`，禁止用温度 / 能见度反推伪造。
- 每个仪表 Canvas 必须暴露 `contentDescription`（如「气压 1012 hPa，位于低压侧」），文本标签用组合层 Text 而非 Canvas 绘制，确保可缩放与无障碍；仪表刻度只做可视化，不显示超出数据精度的假精度。

### 4.6 生活建议

- 卡片标题 `04 生活建议`；3×2 网格，瓦片高 88dp、圆角 12dp、`plateRaised` 底；图标 28dp + 标签 14sp；瓦片间 8dp。
- 点击瓦片展开生活建议 Sheet：头部显示当前天气与高低温；下方三段按日生成（今天 / 明天 / 后天）的差异化建议；正文左内边距 24dp（保留 D2 口径），三日期卡片 16dp 内边距；可纵向滚动；底部保留数据说明入口。
- 生活 / 旅行口吻延续 B3 口径，禁词表继续生效；特殊对象使用「防护 / 观景窗口 / 温控穿搭 / 行程留意」等措辞。
- 图标语义与颜色：首页生活建议图标统一 `inkSecondary`，不逐项上色；仅在瓦片选中 / 按压时使用 `accentFunctional`。

### 4.7 15 日 Sheet

- Sheet 高度 94% 屏高，顶部 28dp 圆角，`Basalt` 不透明底，状态栏区域同色填充。
- 标题「15 日天气预报」20sp 居中，右上 48dp 热区关闭按钮；下方可纵向滚动。
- 预报卡片高度约占屏高 60–62%（393dp 下约 490–510dp；320dp 与 200% 字体时允许增高并内部滚动）；卡片 `plate` 底、圆角 20dp。
- 列结构（**16 列 = 昨天 + 今天 + 后续 14 天**）：昨天由 `WeatherSnapshot.yesterday: DayActual?` 单独提供，**不塞进 `ForecastDay`**（`ForecastDay` 仍保持 15 项）；今天为索引 1。昨天列透明度约 60%，无数据时隐藏整列；今天为高亮胶囊（`PlateInset` + 1dp `Aurora` 30% 描边）。`FifteenDaySheet` 的 `isToday` 判定由 `index == 0` 改为 `index == 1`，相关守卫与单测同批更新。
- 每列自上而下：星期 / 日期（Caption）→ 天气图标（28dp）→ 条件（Caption，可两行）→ 高温（NumericS）→ 高温曲线（实线）→ 低温曲线（虚线或低透明度）→ 低温（NumericS）→ 夜间图标 / 条件 → 风向 + 风速（Micro；仅当 `WindInfo.directionDeg != null` 时画带杆箭头，无方向时仅文字；特殊对象 km/s 流动不画方向箭头）。
- **AQI 胶囊首版不显示**（离线无污染物浓度，不伪造）；仅在未来离线数据包提供六项浓度时才显示并纳入守卫。
- 曲线带 120–140dp；高温线用 `Temp-Hot`、低温线用 `Temp-Cold`；标签直接用组合层 Text 定位到曲线端点，使用 `autoFit` 防止重叠。
- 200% 字体：列宽不变，文本允许换行 / 最小字号 10sp 仅用于微标；卡片整体增高并支持纵向滚动；曲线与标签不重叠。

### 4.8 管理页与添加页

**管理页**

- 顶部：左侧标题「目的地」24sp，下方小字计数「已添加 4 / 10」；右侧文字按钮「恢复默认」（点击弹确认，仅保留这一操作）；不再有 ⋮ 菜单与编辑态。
- 搜索框：46dp 高、圆角 12dp、`plateRaised` 底、前导搜索图标、占位「搜索目的地」；输入非空时检索全目录并分区「已添加 / 可添加」；空查询显示已添加列表。
- 卡片：整卡高 112dp、圆角 20dp；背景为**预烘焙场景缩略图**（首帧缓存 / 静态离线位图，不逐卡实时 AGSL），上方自顶向下暗色渐变压稳文字；左上地名 + 定位图标，左下天气与温度，右侧大温度与高低温。
- 左滑删除：跟手 1:1，右侧露出 80dp 红色删除区；松手越过 30% 宽或 800dp/s 触发删除，否则弹簧回弹；最后一个目的地禁止删除并给轻提示；删除后 `animateItem()` 收缩上移，支持 Snackbar 撤销；触感 `CONFIRM` / `REJECT`。
- 选中项：1dp `Aurora` 30% 描边 + 左侧 3dp 指示条；点击卡片通过容器变形回首页（共享元素或记录 bounds 放大）。

**添加页**

- 顶部返回 + 标题「添加目的地」+ 计数；搜索框自动聚焦策略：转场结束后聚焦，不抢转场；显示推荐胶囊（16 个）与「推荐」分组；搜索时全目录分组结果 + 空状态建议词。
- 结果项：左侧小场景缩略图 40dp、名称、父天体 / 类别；右侧添加按钮（40dp 触控）；已添加显示勾选并禁用；达到 10 个时全部添加按钮禁用并提示先删除或替换。
- 添加成功：轻触感 + 120ms 背景过渡 + 计数更新，连续添加不强制退出；返回首页后新目的地加入轮播。

### 4.9 设置页

- 顶栏返回 + 标题「数据说明与设置」；内容分三组：数据说明（离线数据来源、场景素材署名、许可）、单位与偏好（温度单位 °C / °F / K 三态；动效开关跟随系统）、关于。
- 行高 48dp 以上；左标签 Body 15sp 主色，右值 15sp `inkSecondary`（等宽数字），二者**同字号**、以颜色与字重区分职责，修正旧版「标签 13sp 大于数值 12sp」的层级倒置；分组标题使用 Kicker。
- 文案不得出现「模型」「模拟」「离线模型」等暴露实现的词：旧「星候离线气候模型 v2.0」改为「星候离线气候数据」，并纳入禁词守卫（`audit_v10.py` / `audit_deep.py` 同步扫描界面文案与设计示例）。
- 素材署名逐条由 `scripts/build_attribution.py`（或扩展 `scripts/build_scene_assets.py`）从 `assets/offline/scenes/manifest.json` 与 `data/sources_manifest.csv` 生成到资源/代码文件，不手写；与离线事实一致，不出现 Open-Meteo 等不符署名。字体许可与署名同样从此脚本生成。

### 4.10 Dock 与全局导航

- Dock 作为控制层：底 `ControlSurface`（`Basalt` 78% + 24dp 模糊），左圆钮 52dp（管理），中胶囊 44dp（圆点 + 当前页码语义），右圆钮 52dp（添加）。
- 圆点窗口 7 个；当前点宽 18dp + `Aurora`，其余 6dp + `inkTertiary`；切换用弹簧（damping 0.82 / stiffness medium-low）；拖动 Hero 时圆点与页面进度联动。
- 触控目标 ≥48dp；Dock 与系统导航条保持 12dp 间距；三键导航下额外加 `navigationBarsPadding`。
- 预测性返回：管理页左滑返回时首页按手势进度缩放 / 位移预览，取消时弹簧恢复。
- Snackbar（删除撤销等）使用控制层材质，圆角 12dp，距 Dock 上方 12dp，超时 5 秒；不可被 Dock 遮挡。

### 4.11 自适应布局（平板 / 横屏 / 折叠屏，D15）

窗口尺寸类别采用 Compose 自适应规范（[Android 自适应应用](https://developer.android.google.cn/develop/ui/compose/layouts/adaptive/get-started-with-adaptive-apps)）：Compact < 600dp，Medium 600–839dp，Expanded ≥ 840dp；横屏按可用宽度与高度同时判定。

| 区域 | Compact（手机竖屏） | Medium / Expanded（平板、折叠展开、横屏） |
|---|---|---|
| 内容容器 | 全宽，左右 20dp（窄屏 16dp） | 居中最大宽度 720dp（首页）/ 840dp（管理页网格）；左右自动留白 |
| 首页 Hero | 高 40%（Compact 36%） | 高 32–36%，或 280–340dp 取较大值；内容左对齐保持在容器内 |
| 3 日卡 / 24h 卡 | 上下堆叠 | Medium 仍上下堆叠但 24h 列数增至 7–8 列；Expanded 可并排（左 3 日 0.42 宽，右 24h 0.58 宽） |
| 详情仪表 | 2×2 | Medium 2 列；Expanded 4 列单行，仪表等高 |
| 生活建议 | 3×2 | Medium 3 列 × 2 行；Expanded 6 列 × 1 行 |
| Sheet（15 日 / 生活建议） | 全宽 94% 高 | 居中面板，最大宽度 560dp，高 88%；15 日显示 7–9 列 |
| 管理 / 添加页 | 单列列表 | Medium+ 两列网格；搜索框与顶栏吸顶 |
| Dock | 三件套全宽 | 居中容器最大宽 420dp，保持单手可达 |
| 折叠屏 | — | 使用 `WindowSizeClass` 与 `WindowInsets` 避开铰链 / 挖孔（`displayCutout` 与折叠 posture）；折叠（Compact）与展开（Medium/Expanded）切换时保存选中目的地、滚动位置、Sheet 状态与搜索词 |
| 横屏 | — | 使用 `WindowInsets.safeDrawing`，内容不被系统手势栏遮挡；Hero 高度降低，24h 与详情可同屏 |

规则：

- 所有栅格由同一套 `LayoutTokens` + 当前 `WindowSizeClass` 推导，不在业务组件内写固定 `width` 魔法数（明确断点 token 除外）。
- 旋转 / 折叠展开 / 分屏不重建页面状态：`HomeUiState`、`SavedStateHandle`、`rememberSaveable` 保留输入与滚动位置。
- 平板 / 折叠屏不引入新的导航模式（不加侧边栏或双栏首页），保持一套信息架构与回归面；管理页可用两列网格而不引入双栏详情。
- Medium / Expanded / 横屏 / 折叠展开 / 折叠 的截图与 Compose 测试进入 R0 基线与 5.8 守卫。

---

## 5. 代码与架构重构

### 5.1 目标模块结构

```text
:app
 ├─ :feature:weather
 ├─ :feature:locations
 ├─ :feature:settings
 ├─ :core:data
 ├─ :core:domain
 ├─ :core:model
 ├─ :core:designsystem
 └─ :core:scene（新增）

:core:model      纯 Kotlin：CelestialBody、ClimateSpec、Forecast*、WindInfo、AtmosphericMetrics、DayActual、AlertInput、
                 WeatherAlert、LightingState、SceneThemeSpec、TemperatureUnit、TemperatureFormatter（格式化下沉至此）
:core:domain     纯 Kotlin：ClimateEngine、SpecialWeatherEngine、AstronomyEngine、AlertEngine、SceneThemeResolver、
                 AdviceEngine、DestinationSearch、SavedDestinations
:core:data       目录加载、OfflineWeatherRepository、OfflineSettingsRepository、assets
:core:designsystem
  theme/         tokens（PrimitiveTokens、SemanticTokens、ComponentTokens）、XinghouTheme、TypeScale、MotionTokens、ShapeTokens
  component/     Plate、PlateInset、SectionHeader、DataNumber、EnvironmentChip、ControlSurface、XinghouSheet、PressScale、StateLayer
  glyph/         WeatherGlyph、MetricGlyph、AdviceGlyph、ObservatoryGlyph（Dock / 搜索 / 关闭等）
  instrument/    HorizonArc、ArcGauge、CompassDial、RangeTrack、ScaleTrack、TemperatureCurve
  scene/         ScenePlate（参考登记）；运行时渲染迁移到 :core:scene
:core:scene      SceneRenderer 接口、SceneHost、SceneState、SceneQuality、AgslSceneRenderer、FilamentSceneRenderer、SceneRegistry
:feature:weather
  home/          HomeScreen、HomeHero、WeatherAlertCard、ThreeDaySection、HourlySection、ProcessCard、InstrumentGrid、LifeAdviceSection、FooterNote
  sheet/         FifteenDaySheet、LifeAdviceSheet（业务组合，复用 designsystem 的 XinghouSheet）
  HomeViewModel、HomeUiState
:feature:locations
  ManageDestinationsScreen、AddDestinationScreen、DestinationCard、DestinationSearchField、SwipeRevealDelete、FeaturedPills
:feature:settings
  SettingsScreen、AttributionSection
```

依赖规则：

- `feature:*` 不依赖 `core:data`；通过 `core:domain` 接口与 `core:model` 数据类通信。
- `core:designsystem` 只依赖 `core:model`（颜色规格、枚举与纯格式化）；不依赖 `core:domain` 或 `core:data`。现状 `core/designsystem/build.gradle.kts` 仍依赖 `core:domain`（`TemperatureFormatter` 等），R1 时把 `TemperatureFormatter` 迁入 `core:model`（或把格式化结果由 feature 传入），删除该依赖。
- `core:scene` 依赖 `core:model` 与 Compose UI；不依赖 `feature` 与 `designsystem`（场景只接收 `SceneState`，颜色由外部传入 ARGB）。
- `core:domain` 的 `SceneThemeResolver` 输出纯数据 `SceneThemeSpec`（ARGB Long、亮度因子、场景参数）；`designsystem` 在 `XinghouTheme` 中映射为 `Color`，避免把 Compose 类型引入纯 Kotlin 模块。

### 5.2 Token 三层层级

**现状问题**：`XinghouTokens` 集 40+ 个间距、全部颜色、所有组件尺寸与阈值于一身；业务代码直接引用具体色值（如 `GlassCardTint`、`CardTint`），样式与实现耦合。

**重构方案**：

| 层级 | 文件 | 内容 | 使用约束 |
|---|---|---|---|
| Tier 1 Primitive | `theme/tokens/PrimitiveTokens.kt` | 中性深空色、Signal 色、Aurora、温度冷热端、间距刻度、圆角、描边宽度、字体原始字号 | 只允许 Tier 2 / 3 引用；禁止 feature 直接引用 |
| Tier 2 Semantic | `theme/tokens/SemanticTokens.kt` | `SurfaceTokens`（canvas / plate / plateRaised / plateInset / sheet / control）、`InkTokens`、`StrokeTokens`、`AccentTokens`、`StatusTokens`、`ChartTokens`、`MotionTokens`、`TypeScale`、`LayoutTokens` | 业务组件优先引用；需通过 `XinghouTheme` 的 `LocalXinghouTokens` 获取 |
| Tier 3 Component | `theme/tokens/ComponentTokens.kt` | `PlateTokens`、`ThreeDayTokens`、`HourlyTokens`、`InstrumentTokens`、`AdviceTokens`、`SheetTokens`、`DockTokens`、`ManageCardTokens` | 仅对应组件内部引用；组件不得跨用其他组件 token |

**迁移映射（示例）**

| 旧 Token | 新 Token | 说明 |
|---|---|---|
| `CardTint` / `GlassFill` / `GlassCardTint` | `surface.plate` | 不透明，移除白色 alpha 叠层 |
| `CardStroke` / `GlassStroke` | `stroke.hairlineStrong` | 1dp，白 14% |
| `TextPrimary` | `ink.primary` | `Ink-1` |
| `TextSecondary` | `ink.secondary` | `Ink-2` |
| `TextTertiary` | `ink.tertiary` | `Ink-3` |
| `AccentGreen/Yellow/Orange` | `accent.body`（来自场景） | 不再固定为三种浅色 |
| `MetricWater/Radiation/...` | `chart.metric.*` | 只用于数据仪表与图表 |
| `Space0..Space92` | `space.1..10` | 按 4dp 基准重新归档；未使用的刻度删除 |
| `CardCorner` / `SheetTopCorner` | `radius.md` / `radius.lg` | 20dp / 28dp |
| `HeroHeightFraction` 0.48 | `hero.heightFraction` 0.40 | Compact 0.36 |
| `SheetCardHeightFraction` 0.54 | `fifteenDay.cardHeightFraction` 0.60–0.62 | 按 200% 字体可滚动 |
| `GlassCard` | `Plate` / `PlateInset` | 删除 GlassCard 实现与引用 |
| `XinghouType` / `XinghouLineHeight` | `TypeScale` 角色表 | 每角色绑定字号、行高、字重、字距、数字特性 |

**命名与守卫**：

- 所有语义 token 使用用途命名（`surface.plate`、`ink.secondary`），不得以颜色命名（`blue500`、`brownCard`）。
- 新增 token lint（扩展 `scripts/audit_deep.py`）：feature 与 component 内禁止裸 `Color(0x…)`、`Color.White.copy(alpha=…)`、裸 `sp`（除 `fontScale` 计算外）、裸 `dp` 常量；禁止使用已删除的 `GlassCard` 与 `XinghouTokens` 旧字段。
- 新增 `scripts/audit_contrast.py`：对关键语义组合（`ink.primary` / `ink.secondary` / `ink.tertiary` / `accentFunctional` / `status.*` 对 `surface.plate` / `surface.canvas` / `sheet` / `control`）计算 WCAG 对比度并输出报告；不达标 CI 失败。

### 5.3 主题推导：从场景到语义色

当前 `WeatherTheme.kt` 用命令式分支把火星、地球、月球等颜色写死。重构为：

```kotlin
// :core:model
data class LightingState(
    val solarElevationDeg: Double,
    val daylight: Float,      // 0..1 连续
    val twilight: Float,      // 0..1 连续
    val dustLevel: Float,     // 0..1
    val condition: String,
)

data class SceneThemeSpec(
    val skyTopArgb: Long,
    val skyMidArgb: Long,
    val skyBottomArgb: Long,
    val bodyAccentArgb: Long,
    val surfaceTintArgb: Long,   // 用于 plate 6% 混色
    val daylight: Float,
    val twilight: Float,
    val dustLevel: Float,
    val isAirless: Boolean,
    val sceneParams: Map<String, Float>,
)
```

```kotlin
// :core:domain
interface SceneThemeResolver {
    fun resolve(body: CelestialBody, lighting: LightingState): SceneThemeSpec
}
```

- `SceneThemeResolver` 按 `SceneKind` + 昼夜 + 天气强度查表 / 插值，输出 `SceneThemeSpec`；特殊对象（30 个）通过 `SceneKind` 映射到 24 个必需场景与兜底，不逐对象写分支。
- `designsystem` 的 `XinghouTheme` 用 `animateColorAsState` 200–320ms 在 `SceneThemeSpec` 变化时平滑过渡 `surface` / `ink` / `accent`；文字与卡片表面不随场景大幅变色，只有 `sky`、`bodyAccent`、`surfaceTint` 变化。
- 旧 `HeroPalette` 删除；`pageGradientBrush` 改为 `canvas` 纯色 + Hero 底部衰减到 `canvas` 的单向渐变。

### 5.4 组件库清单与去重规则

**需要新建 / 重写的组件**

| 组件 | 类型 | 职责 | 替换 / 来源 |
|---|---|---|---|
| `Plate` / `PlateInset` | 原子容器 | 观测片材质、描边、圆角、按压态 | 替换 `GlassCard`、多处手写 `.background(...).border(...)` |
| `StateLayer` | 原子 | 按下叠层、焦点态、禁用态 | 与 `PressScale` 合并为统一点击修饰符 |
| `SectionHeader` | 原子 | Kicker 编号 + 标题 + 右侧操作 | 替换各卡片内手写标题行 |
| `DataNumber` | 原子 | 等宽数字 + 单位 + 基线对齐 + 数字滚动 | 替换温度 / 气压 / 风速各处 `Text` 拼接 |
| `EnvironmentChip` | 原子 | 环境胶囊（图标 + 文本），可点击 | 替换 `EnvironmentPillChip` |
| `XinghouSheet` | 分子 | 统一上滑 / 关闭拖拽 / 退出动画 / 系统栏 / 滚动 | 替换 `FifteenDaySheet` 与 `LifeAdviceSheet` 各自的自建壳 |
| `HorizonArc` / `ArcGauge` / `CompassDial` / `RangeTrack` / `ScaleTrack` | 分子 | 仪表可视化 | 新建，替换旧 `DetailCard` 细条 |
| `TemperatureCurve` | 分子 | 24h 与 15 日曲线（含端点标签、无障碍语义） | 从 `HomeScreen` / `FifteenDaySheet` 抽取 |
| `WeatherGlyph` v2 | 原子 | 统一 24 网格线性 + 面性天气符号 | 重写 `WeatherGlyph` |
| `ObservatoryGlyph` | 原子 | Dock / 搜索 / 关闭 / 箭头等操作符号 | 提取 `LocationsScreen` 内手绘 Canvas 与 `FloatingDock` 内图标 |
| `FloatingDock` | 分子 | 控制层材质、圆点、触控目标 | 重写现有 `FloatingDock` |
| `DestinationCard` / `SwipeRevealDelete` | 分子 | 管理页卡片、左滑删除、撤销 | 从 `LocationsScreen` 抽取 |
| `SearchField` | 分子 | 搜索框、清除、IME 搜索 | 从 `LocationsScreen` 抽取 |
| `WeatherAlertCard` | 分子 | 预警卡与级别编码 | 新建 |
| `InstrumentGrid` | 有机体 | 2×2 仪表布局与缺数据降级 | 新建，替换 `DetailGrid` |

**去重规则**

- 一个样式只允许存在一个实现；发现第二处实现时抽到 `designsystem` 并在同一批提交中删除旧实现。
- `feature` 层不写 `Modifier.background(Color(...))`、不写 `RoundedCornerShape(任意值)`、不写裸 `sp`。
- `designsystem` 的 `component` 包不包含业务数据模型（如 `CelestialBody` 分支）；组件通过参数接收数据和语义 token。
- 旧 `XinghouTokens` 在新 token 层落地后删除，不保留兼容别名（避免双轨）。
- `HomeScreen.kt` 目标 ≤250 行；`LocationsScreen.kt` 拆分后每个文件 ≤300 行；单文件超过 400 行需要说明职责。

### 5.5 页面拆分与状态模型

**Home**

```kotlin
data class HomeUiState(
    val body: CelestialBody,
    val bodies: List<CelestialBody>,
    val palette: SceneThemeSpec,
    val hero: HeroUiModel,          // 温度、条件、高低温、胶囊、口径
    val alert: WeatherAlert?,
    val threeDay: List<DayForecastUi>,
    val hourly: List<HourlyUi>,
    val process: ProcessUi?,
    val instruments: List<InstrumentUi>,
    val advice: List<AdviceUi>,
    val unit: TemperatureUnit,
    val isLoading: Boolean = false,
    val error: UiError? = null,
    val scenePlaying: Boolean = true,
)
```

- `HomeScreen` 只负责 Scaffold、滚动、页面切换、Dock、Sheet 状态；各 Section 接收不可变 `UiModel` 与回调，便于预览与测试。
- `HomeViewModel` 聚合 `ObserveSelectedBodyUseCase`、`ObserveBodiesUseCase`，R1.5 / R2 扩展 `WeatherRepository`（或由 `observeSelectedBody` 投影）补充 forecast / alerts / advice / metrics；可见性 / 暂停状态通过 `Lifecycle` 事件驱动场景暂停。
- 现状仓库接口只有 `observeBodies` / `observeSelectedBody` 等基础流，无 `ObserveForecast` / `ObserveAlerts` / `ObserveAdvice` 用例；`XinghouNavHost` 也未向设置路由注入 `SettingsRepository`。R1 补齐设置路由注入与偏好持久化；R2 定义 `HomeUiState` 的加载 / 错误态（目录解析失败、天气计算异常不得显示空白页）。
- 现状 `observeBodies()` 会对 30 个特殊对象全部调用 `bodyWithWeather`，每次 `clockTick` / 组合都全量计算并缓存；R1.5 起改为仅对「已添加 + 当前选中 + 管理页可见」的目的地按需计算，直接服务于 5.10 与启动优化。
- `HeroStage` 拆为 `HeroSceneHost`（`:core:scene`）与 `HeroOverlay`（文字、胶囊、手势），拖动状态下沉到 `HeroOverlay` 内部，避免整页重组。

**Locations**

- `ManageDestinationsScreen` 与 `AddDestinationScreen` 拆为两个路由文件；共享 `DestinationSearchField` 与 `DestinationCard`；搜索仍走 `DestinationSearch` domain，不改搜索口径。
- 管理页背景场景使用 `SceneThemeSpec` 的静态缩略（首帧缓存），不逐卡启动 shader。

**Sheets**

- `XinghouSheet` 提供：进场 / 退场弹簧、拖拽关闭、scrim、状态栏背景、圆角、可滚动容器、关闭按钮语义；业务 Sheet 只提供内容。
- 关闭动画播完后再卸载；打开时通过 `ScenePlaybackController.pause()` 暂停 Hero 场景；减少动画时直接显隐（保留 120ms 淡入）。

### 5.6 数据模型扩展（接口先行）

| 模型 | 新增字段 / 类型 | 数据来源与前提 | 消费方 |
|---|---|---|---|
| `WindInfo` | `speed: Double`、`unit: WindUnit`（MPS / KM_S / C / TEXT）、`directionDeg: Int?`、`label: String?` | 地球 / 火星 / 土卫六 / 金星 / 巨行星由 R1.5 周期风场模型产出；等离子体与光速流动仅幅值、`directionDeg = null`；`label` 作兜底文案 | 24h 风速行、15 日风向、Hero 胶囊 |
| `AtmosphericMetrics` | `pressureHpa: Double?`、`pressureText: String?`、`humidityPct: Double?`、`visibilityKm: Double?`、`uvIndex: Double?`、`radiationLevel: String?`、`dustTau: Double?`、`precipProbabilityPct: Int?`、`precipMm: Double?`、`cloudCoverPct: Int?` | 由 `ClimateEngine` / `SpecialWeatherEngine` 在 `WeatherSnapshot` 输出；只填可推导字段，其余 `null`；旧 `details` 字符串不参与仪表 | 详情仪表 2×2、预警、过程卡 |
| `WeatherSnapshot` | `yesterday: DayActual?`、`metrics: AtmosphericMetrics`、`wind: WindInfo?`、`alertInput: AlertInput?` | 前一日由同一确定性引擎按 `epochMillis - 1 day` 计算；`DayActual` 含条件、图标、高低温与风；特殊对象按相位向前推一日 | 15 日昨天列、预警 |
| `ForecastDay` | `wind: WindInfo?`（替代/补足 `windText`）、`probability`（已有）、`nightGlyph`（已有） | **不添加 `yesterday`、不渲染 `aqiText`**；`aqiText` 保留 nullable 供未来离线数据包，首版恒为 `null` | 3 日卡、15 日 Sheet |
| `HourlyPoint` | `wind: WindInfo?`、`precipitationProbabilityPct: Int?`、`precipitationMm: Double?`、`cloudCoverPct: Int?` | 逐时风与降水概率由 R1.5 深化引擎产出；无数据为 `null` | 24h 卡、过程卡 |
| `WeatherAlert` | 见 4.3（含 `validFromMillis` / `expiresAtMillis` / `probabilityPct` / `dedupeKey`） | 新增 `AlertEngine` 纯函数；输入 `AlertInput`（见 4.3）；字段缺失对应规则不触发 | 首页预警卡、预警详情 |
| `LightingState` | `solarElevationDeg`、`daylight`、`twilight`、`dustLevel`、`condition` | `AstronomyEngine` + 引擎输出；特殊对象若无可证天球几何仅提供周期相位字段，不伪造太阳高度 | 主题、场景、预警 |
| `SceneThemeSpec` | 见 5.3 | `SceneThemeResolver` | `XinghouTheme`、场景参数 |
| `ForecastKind` / `confidence` | `DETERMINISTIC` / `PROBABILITY` / `ALERT` + 置信度文本 | 特殊对象已有三类，补齐结构化字段 | 特殊对象卡片、过程卡、预警 |

约束：新增字段必须有 `null` 兜底；任何缺失数据不得用编造值填充，UI 降级为不显示该行或显示「—」。`CatalogDto` 增加 `schemaVersion` 校验；`CatalogAssetLoader` 解析失败时保留上一版目录并上报错误，不静默返回空列表（现状静默失败）。

### 5.7 `:core:scene` 与 UI 的边界

```kotlin
interface SceneRenderer {
    fun attach(host: SceneHost)
    fun setScene(state: SceneState)
    fun updateTilt(tiltX: Float, tiltY: Float)
    fun updatePhase(phase: Float)
    fun setQuality(quality: SceneQuality)
    fun pause()
    fun resume()
    fun release()
}

data class SceneState(
    val bodyId: String,
    val sceneKind: SceneKind,
    val lighting: LightingState,
    val weather: String,
    val skyTopArgb: Long,
    val skyMidArgb: Long,
    val skyBottomArgb: Long,
    val accentStartArgb: Long,
    val accentMidArgb: Long,
    val accentEndArgb: Long,
    val alertIntensity: Float,
    val daylight: Float,
    val elevationM: Double = 0.0,
    val dustTau: Double? = null,
)

enum class SceneQuality { HIGH, MEDIUM, LOW, STATIC }
```

- 现状 `ShaderScene.kt` 依赖 `uTilt`、`elevationM`、`accentStart/Mid/End`、天气 / 尘量等输入，迁移时 `SceneState` 必须完整映射，避免切到 `:core:scene` 后场景层缺参变平；`ScenePlate` / `scenes/manifest.json` 仅保留许可与参考登记。
- `AgslSceneRenderer`：把现有 `ShaderScene` / `WeatherScene` 迁入 `:core:scene`，作为 API 33+ 默认与 Filament 回退；API 26–32 走 `LOW` / `STATIC` 纹理回退路径。
- `FilamentSceneRenderer`：Phase R5 做最小原型（天空穹顶 + 云层片 + 地表网格 + 相机 + tilt）；仅在单独模块引入 `filament-android`，先量测体积与帧率，再决定默认开启或仅高档位启用。
- `SceneHost`：Compose `AndroidView` 封装；管理 `SurfaceView` / `TextureView` 选择、生命周期、`pause/resume` 与首帧解码。
- 质量降级：`HIGH`（3D + 多层云）/ `MEDIUM`（AGSL 单 pass + 程序化云）/ `LOW`（预生成静态图 + 轻粒子）/ `STATIC`（静态图，无循环）；依据 `ActivityManager.isLowRamDevice`、`SceneQuality` 预设与帧率监测自动切换；切档加滞回窗口（连续低于阈值 1s 才降档，回升需连续 3s），避免抖动。
- 性能预算：中端 60fps；低端降级后 ≥30–45fps；单场景 GPU pass ≤2；首帧 ≤300ms（缓存命中）；冷启动场景首帧另设预算并在 R0 实测后写入；APK 增量在原型阶段锁定并写入文档。

### 5.8 测试与守卫

| 守卫 / 测试 | 内容 | 阶段 |
|---|---|---|
| 现有脚本与守卫迁移 | `audit_v10.py`、`audit_deep.py`、`backtest_offline.py`、`verify_mars24.py`、`:core:domain:test`、`:app:assembleDebug` 每批保持通过；**每批先加新断言再删旧断言**：`HeroHeightFraction = 0.48`、`CardCorner = 28`、`GlassCard.kt` / `WeatherTheme.kt` 存在、目录禁止 `aqiText`、15 日 `isToday = index == 0`、`docs/03` 的 48%、`audit_v10.py:REQUIRED_FILES`、`audit_deep.py` 固定路径均须随新设计同批更新 | 每批（R0 先列迁移清单） |
| `audit_contrast.py` | 枚举 128 个目的地场景派生色 × 语义表面（含 `surface.plate = mix(Obsidian, sceneAccent, 6%)`、`canvas`、`sheet`、`control`）对关键文本 / 图形 / 状态色计算 WCAG 对比度：正文 ≥4.5:1、大号与图形 ≥3:1；不达标失败 | R0 |
| token lint | 禁止裸色 / 裸 sp / 旧 `GlassCard` / 旧 `XinghouTokens` 字段；检查 `designsystem` 单样式实现与「designsystem 不依赖 domain」；业务组件内不得有第二套实现 | R1 |
| `audit_metrics.py` | 像素测量截图与目标比例：Hero 40%（Compact 36%）、3 日卡起步 42–45%、24h 标题 / 时间 / 曲线可见且不被 Dock 遮挡、Sheet 94% 与卡片 60–62%、卡片间距 12dp；含平板 / 横屏 / 折叠屏检查项 | R0 |
| 字体检查 | OFL 全文与版权声明存在、版本 / SHA-256 与 `sources_manifest.csv` 一致、子集覆盖全部字符串与目录（无缺字 / tofu）、`tnum`/`lnum` 特性检测、三字重总包体预算、缺失回退系统字体测试 | R1 |
| `audit_data_depth.py` | 98 基础 + 30 特殊字段覆盖率；逐时风 / 气压 / 湿度 / 能见度 / 降水概率 / 昨日可用率；`aqiText` 必须为 `null` 且 UI 不渲染；特殊对象不得伪造太阳高度与硬编码 UTC+8；目录 `schemaVersion` 与加载失败回退测试 | R1.5 |
| 截图基线测试 | Roborazzi / Paparazzi 或模拟器脚本（先做工具选型验证无 AGSL 截图盲区）；覆盖 393 / 360 / 320dp × 100% / 150% / 200% 字体 + Medium / Expanded / 横屏 / 折叠展开 / 折叠；页面含首页、滚动吸顶、15 日、生活建议、管理、添加、设置、特殊对象、预警态 | R2–R4（R0 建工具与基线） |
| Compose UI 测试 | 预警卡显示 / 隐藏 / 展开；上限 10 禁用；左滑删除与撤销；Sheet 进出场卸载；减少动画行为；单位切换无残留；搜索空状态；旋转 / 折叠 / 分屏状态恢复；预测性返回 | R2–R4 |
| 性能与启动 | R0 实测冷启动 Splash → 首页（旧审计约 15s）并按目录解析 / 特殊对象全量计算 / 首帧 shader 编译拆账；Macrobenchmark：冷启动、首屏、滚动、Hero 动画、Sheet 打开暂停、平板 / 横屏帧率、低端质量档位；门禁阈值在 R0 报告后写入 | R0 基线，R5 门禁 |
| 文案守卫 | 禁词表扩展（模拟 / 模型 / 离线模型 / 系统 / 机制 / 规则 / 电脑 / AI / NPC 等）覆盖 UI 字符串、设计示例与署名；「风险提示」口径；°C/°F/K 无残留；界面文案集中到 Copy / `strings.xml` | 每批 |
| 无障碍与兼容 | TalkBack 全流程（Hero、预警、仪表、删除撤销、结果播报）；Canvas 语义与组合层文本；48dp 触控断言；API 26–32 场景回退；三键 / 手势导航与 edge-to-edge；折叠屏 `WindowInsets` | R2–R5 |
| 单元测试 | `AlertEngine`（触发 / 不触发 / 边界 / 去重 / 时区）；`SceneThemeResolver`（128 目的地）；`WindInfo` / 气压 / 能见度 / 降水 / 昨日；`SpecialWeatherEngine` 结构化指标与时间标签；目录 schema 回退；`ForecastDay` 15 项 vs `DayActual` 昨日 | R1.5 / R2 / R5 |

### 5.9 分阶段迁移（每批可回滚、必须提交）

| 阶段 | 内容 | 验收 | 风险与回退 |
|---|---|---|---|
| R0 基准与守卫 | 归档参考图（已完成）；编写 `audit_metrics.py`、`audit_contrast.py`、`audit_data_depth.py` 骨架；截图矩阵含 393/360/320dp × 200% 与 Medium / Expanded / 横屏 / 折叠；冷启动基线拆账（旧审计约 15s）；列出旧守卫迁移清单 | 输出基线报告；不改业务代码；守卫迁移清单明确 | 无行为变化 |
| R1 字体 / token / 主题层 | Sarasa UI SC 三字重子集 + 许可登记 + `tnum/lnum` 验证；三层 token、`TypeScale`、`MotionTokens`、`ShapeTokens`；`TemperatureFormatter` 下沉 model；`SceneThemeSpec` + `SceneThemeResolver`；`designsystem` 去 domain 依赖；`Plate` / `StateLayer` / `DataNumber` / `SectionHeader` / `EnvironmentChip` / `ObservatoryGlyph` / `Haptics`；`MainActivity` 实时监听动效开关；设置路由注入 `SettingsRepository`；Splash / themes 换新 token | 字体覆盖率无缺字；对比度通过；lint 通过；全量静态守卫通过；视觉为「同结构新皮肤」 | 新 token 失败回退旧对象；删除旧 token 的提交单独拆分；字体缺失回退系统字体 |
| R1.5 数据深化与预警引擎 | `WindInfo` / `AtmosphericMetrics` / `DayActual` / `AlertInput` / `WeatherAlert` 等模型；目录参数扩展；`ClimateEngine` / `SpecialWeatherEngine` 深化（逐时风、气压、湿度、能见度、地球天气状态机、降水概率、昨日、特殊对象结构化指标与设备时区、移除伪造太阳高度）；`AlertEngine` 规则与去重；`CatalogDto` schema 与加载回退 | `audit_data_depth.py` 通过；`aqiText` 恒 null 且 UI 不渲染；`backtest_offline` 无显著漂移；预警单测通过；无禁词 | 模型字段全部 nullable；旧 `details` 仅作降级；数据深化可独立回退 |
| R2 首页重构 | 拆分 `HomeScreen`；Hero 40%；Plate 替换玻璃；Kicker；3 日卡新规格；24h（LazyRow 吸附、持久滚动、默认「现在」、风速行、曲线）；预警卡同步纳入；过程卡；仪表 2×2 + 特殊对象映射；生活建议 3×2；Dock 规范；场景暂停联动；加载 / 错误态 | 全矩阵截图对照无重叠截断；首屏 24h 卡标题 / 时间 / 曲线可见；与目标比例误差 ≤2%；预警可见 / 隐藏 / 展开正常 | 每 Section 可单独回退；旧组件删除放最后一批 |
| R3 Sheet 与生活建议 | `XinghouSheet` 统一壳；迁移 15 日与生活建议；15 日高度 60–62%、昨日列（`DayActual`、16 列、今天 index=1、无数据隐藏）、双曲线、风向仅在有方向时绘制、无 AQI；关闭动画完整；生活建议三日完整生成 | 200% 字体可滚动不重叠；退出动画可见；打开时 Hero 暂停；`isToday` 守卫更新 | 旧 Sheet 保留到新 Sheet 验收通过后再删 |
| R4 管理 / 添加 / 设置 / 转场 | 拆分 `LocationsScreen`；观测片卡片 + 预生成场景缩略图（脚本 / 体积上限 / 缺图回退）；左滑删除 + 撤销；搜索与上限；设置页分组层级与署名脚本；预测性返回与共享容器变形；平板 / 折叠两列网格 | 320dp 名称完整；滑删阈值正确；恢复默认确认；计数与上限正确；缩略图体积守卫通过 | 转场可先 fade 回退；缩略图缺失回退场景渐变 |
| R5 场景引擎 | 新建 `:core:scene`；迁移 AGSL 与 `SceneState` 字段；Filament 最小原型与体积 / 帧率 / 首帧量测；质量档位与滞回；`LightingState` 连续驱动主题与场景；API 26–32 降级；启动优化（按需计算 / 预解析 / 首帧缓存） | 场景无灰蓝色块、无 pow 风险、无周期跳变；低端 ≥30–45fps；APK 增量记录；冷启动显著低于基线 | Filament 失败自动回退 AGSL；原型独立提交；启动优化可独立回退 |
| R6 验收与文档 | 全设备矩阵截图 + TalkBack 流程 + 性能 / 启动 / 对比度 / 文案 / 单位 / 数据深度守卫 + 文档同步（`docs/14`、`README.md`、`docs/03`、`docs/10`、`docs/screenshots/README.md`） | 全部守卫通过；报告归档；工作区干净，分批提交不 push | — |

每批完成后运行第 5.8 节全部守卫并提交（不 push）；跨批同步更新 `docs/14`、`README.md`、`docs/03`、`docs/10` 与 `docs/screenshots/README.md`。详细顺序见第 11 节。<br>**说明**：第 0 节 D13 的「R1.5」与本表 R1.5 为同一批次，位于 R1 与 R2 之间。

### 5.10 数据缺口审计与深化方案（D13，R1.5 依据）

审计方式：读取 `CelestialBody.kt`、`ClimateSpec.kt`、`ClimateEngine.kt`、`SpecialWeatherEngine.kt`、`OfflineWeatherRepository.kt`、`CatalogDto.kt`、`CatalogAssetLoader.kt` 与两份目录资产（98 基础 + 30 特殊），统计字段覆盖率，并联网核对主流天气数据接口与本项目的行星 / 卫星参考口径。

**现状事实（代码与目录实测）**

| 字段 | 基础 98 处 | 特殊 30 个 | 缺口结论 |
|---|---|---|---|
| 逐时风（速度 / 方向） | `hourly` 仅 `timeLabel` / `temperatureC` / `glyph`，无风 | `hourly` 由引擎算，无风 | **缺**；`forecast.windText` 294/294 存在但为静态字符串（地球恒「东南风 3.2 m/s」、火星「西风 7.4 m/s」、金星「东风 0.4 m/s」等） |
| 日风文本 | 294/294 行，无结构化速度 / 方向 | `profile.windText` 为 km/s、c、m/s 混合文本 | 缺结构化 `WindInfo`，无法绘风向箭头 |
| 气压 | `details` 的「大气与气压」98/98 为静态文案（运行时仅部分覆盖），无结构化数值 | 特殊对象无气压字段，`details` 静态 | **部分缺**；Mars 有 τ 但无气压周期 |
| 湿度 | 仅部分 `details` caption 静态出现（如 20%），无逐时 / 逐日 | 无 | **缺** |
| 能见度 | 火星运行时由 `marsVisibilityKm(tau)` 生成，8 处 `VISIBILITY` 胶囊 + 部分 caption；其他天体静态 | 特殊对象无 | 部分缺；无大气天体不应显示能见度 |
| 降水概率 / 量 | `forecast` / `hourly` 无；Earth 恒为晴间多云，风速固定 3.2 m/s，雨雪分支不可达 | 特殊对象仅 `probability`（概率型） | **缺**，地球过程卡与地球预警无输入 |
| AQI | `forecast.aqiText` 键存在，但 **0/294 非空**；目录守卫禁止 `aqiText` | 无 | **无离线数据源，不伪造** |
| 昨日预报 | 模型无 `yesterday` 字段 | 无 | 可由确定性引擎向前推算，**可补** |
| 预警输入 | 无 `WeatherAlert` / `AlertInput` / `AlertEngine`；只有 `condition` / `dustTau` / `pill` / 局部 `solarElevationDeg` 可用 | 提供 `forecastKind`、`probability`、`pattern` | **缺**，需补输入与规则 |
| 特殊对象 details / 时间 | — | 30 个为静态 4 条（温度口径 / 观测层 / 耀发节奏 / 历史等）；`specialDetails()` 为死代码；逐时标签硬编码 UTC+8；`solarElevationDeg = 90*sin(2π*phase)` 非真实太阳高度 | **需重构**，否则仪表与昼夜联动会读错数据 |
| 日出日落 / 天球几何 | Earth / Mars 有日出日落文本；恒温对象多为固定值 | 无真实天球几何 | 可补 / 明确降级，不伪造 |

**联网口径（可核验来源）**

- 主流小时级字段：Open-Meteo 小时变量包含温度、相对湿度、露点、降水概率、降水、雨、阵雨、降雪、天气代码、海平面 / 地面气压、云量、能见度、10m 风速、10m 风向等（[Open-Meteo Docs](https://open-meteo.com/en/docs)；[Single Runs API](https://open-meteo.com/en/docs/single-runs-api)）；Apple WeatherKit `HourWeather` 提供 condition、isDaylight、visibility、uvIndex、wind（speed / direction / gust）、precipitationChance 等（[HourWeather](https://developer.apple.com/documentation/weatherkit/hourweather)）。→ 星候 v3 的 24h 风速行、详情仪表与预警输入属于行业标准字段，应予补全。
- 火星：MCD v6.2 计划于 2026 年中发布，含气压、风、尘等环境数据（[EPSC 2026 摘要](https://meetingorganizer.copernicus.org/EPSC2026/EPSC2026-776.html)）；MEDA/TIRS 观测显示 Jezero 气溶胶光学厚度日变化在正午附近最大（[JGR Planets 2023](https://agupubs.onlinelibrary.wiley.com/doi/10.1029/2022JE007560)）；Curiosity 记录 τ 季节变化（南半球秋季降至约 0.3，Ls 135–140° 后升至约 0.7，[PMC 综述](https://pmc.ncbi.nlm.nih.gov/articles/PMC8981195/)）。→ 火星日风与气压周期可依 MCD / MEDA 气候态参数深化，沿用现有 `marsTau` 基线并加日变化 τ。
- 地球风场与天气序列：日变化边界层风可由简单 1D 边界层动量模型解释（[JAS 2015 中国东部 WRF 日变化风分析](https://journals.ametsoc.org/downloadpdf/view/journals/atsc/72/2/jas-d-14-0186.1.pdf)）；随机天气发生器按短波辐射与云量逐时确定 Pasquill 稳定度并计算近地风速（[Peleg et al. 2017](https://agupubs.onlinelibrary.wiley.com/doi/10.1002/2016MS000854)）；高频风矢量的统计生成可参考 [Stochastic weather generators for high-frequency wind vector time series](https://arxiv.org/html/2606.09941v1)。→ 地球逐时风、降水概率与天气状态机可采用「确定性子种子 + 季节 / 纬度气候态 + 日变化」的轻量统计模型，不声称精确时刻。
- 土卫六：厚氮大气、稳定液体与甲烷循环（[Hörst 2017, Titan's atmosphere and climate](https://agupubs.onlinelibrary.wiley.com/doi/full/10.1002/2016JE005240)；[The Climate of Titan, Annual Review](https://www.annualreviews.org/docserver/fulltext/earth/44/1/annurev-earth-060115-012428.pdf)）；Huygens 数据支持近地弱风、甲烷云 / 毛毛雨与表面液态甲烷（[Methane drizzle on Titan, Nature 2006](http://deepblue.lib.umich.edu/bitstream/2027.42/62668/1/nature04948.pdf)；[Rain, winds and haze during the Huygens probe's descent, Nature](https://www.nature.com/articles/nature04126.pdf)）。→ Titan 可补甲烷湿度、降水概率与结构化风速（保持保守量级）。
- AQI：中国现行标准 HJ 633—2026（及 2012 版）规定 AQI 由 PM2.5、PM10、SO₂、NO₂、O₃、CO 六项污染物浓度经 IAQI 计算取最大值（[HJ 633—2026 官方 PDF](https://www.mee.gov.cn/ywgz/fgbz/bz/bzwb/jcffbz/202602/W020260225366493492011.pdf)；[HJ 633—2012](https://www.mee.gov.cn/ywgz/fgbz/bz/bzwb/jcffbz/201203/W020250407406362045613.pdf)）。离线包没有六项浓度数据，无法计算可信 AQI → 首版不显示，不用温度 / 能见度反推伪造。

**深化方案（R1.5，纯数据与引擎，不改视觉）**

1. **目录参数扩展**（由 `scripts/build_catalog_v10.py` / `scripts/build_special_catalog.py` 生成，不手改 JSON）：为每个点位补充 `prevailingWindDeg`、`windBaseMps`、`windVariability`、`pressureBaseHpa`（或由既有 `referencePressureBar` / `elevationM` 推导）、`humidityBasePct`、`precipClimatology`（纬度 / 季节降水概率）、`cloudBaseline`、`uvBaseline`；来源、许可与派生等级（`OBSERVED` / `CLIMATOLOGY` / `DERIVED`）写入 `data/sources_manifest.csv` 与目录 metadata。缺文献依据的字段取保守参考值。
2. **结构化模型**：落地 `WindInfo`、`AtmosphericMetrics`、`DayActual`、`AlertInput` 与 `WeatherSnapshot` 新输出（见 5.6）；旧 `DetailMetric` 文本只作展示兜底，禁止 UI 解析 `details`。
3. **`ClimateEngine` 深化**：
   - 风：地球 = 基准风 + 日变化边界层（白天混合增强、夜间静稳，保守幅度 30–60%）+ 云量 / 降水调制；火星 = 基准风 + 日变化热风 + 沙尘等级调制；土卫六 / 金星 / 巨行星 = 参考层基准风 + 日 / 季节调制；无大气天体 = 无风（`WindInfo` 为空或 `TEXT`「无风」）；特殊对象等离子体 / 光速流 = 幅值单位 `KM_S` / `C`、`directionDeg = null`。
   - 气压：地球 = 海拔标准大气 + 约 1–2 hPa 半日气压潮；火星 = CO₂ 季节循环 + 参考气压；土卫六 = 季节；其余按 `referencePressureBar` 参考值或 `null`；不在无数据对象上伪造小数精度。
   - 能见度：地球由降水 / 雾 / 云量映射（雨雪下降）；火星继续 `marsVisibilityKm(τ)` 并叠加日变化 τ；金星按云层光学厚度给参考值；无大气天体为 `null`（不显示能见度，显示「无大气」）。
   - 湿度：地球由温度与露点参数做昼夜反相日变化；火星 / 土卫六给保守参考湿度（标注近似）；无大气 / 高温等离子体为 `null`。
   - 降水：地球采用确定性、按 `(lat, lon, date)` 播种的天气状态机（晴 / 多云 / 阴 / 雨 / 雪，概率受季节与纬度控制），输出逐时 `precipitationProbabilityPct`、`precipitationMm`、条件与图标，保证雨雪分支可达且可复现；口径为「概率性趋势」，不声称精确时刻。
   - 昨日：`WeatherSnapshot.yesterday = compute(spec, epochMillis - 1 day)` 取当日字段，生成精简 `DayActual`；特殊对象按周期相位向前推一日。
   - 太阳高度：无真实天球几何的特殊对象不再伪造 `solarElevationDeg`；`LightingState` 由 `AstronomyEngine` 或显式周期相位字段提供，不生成虚假昼夜图标。
4. **`SpecialWeatherEngine` 深化**：30 个 profile 增补结构化 `WindInfo`、`periodHours`、`phase`、`forecastKind`、`probability`、`confidence`；删除或接入死代码 `specialDetails`；逐时标签改为设备时区（不再 `hours + 8` 硬编码）；与 `ForecastDay.windText` 同源。
5. **`AlertEngine`**：纯函数，输入 `AlertInput`；规则按天体类别分层（地球气象灾害语义、火星沙尘 / 低温、金星硫酸云 / 高压、土卫六甲烷雨、巨行星强风、特殊对象概率 / 预警）；每条含阈值、提前量、持续时间、概率、行动建议模板；输出稳定 `id` / `dedupeKey`，同一时间窗同规则不重复；单测覆盖触发 / 不触发 / 边界 / 去重 / 设备时区。
6. **守卫与测试**：新增 `scripts/audit_data_depth.py`（98 + 30 字段覆盖率、`yesterday` 可用率、`WindInfo` 非空率、`aqiText` 必须为 `null` 且 UI 不渲染、特殊对象无伪造太阳高度与无硬编码 UTC+8）；新增 `WeatherSnapshot` / `AlertEngine` / 风场 / 降水 / 昨日单测；扩展 `backtest_offline.py` 确认温度核心公式无显著漂移；`audit_deep.py` 的 `aqiText` 禁止断言改为「目录必须 null 且 UI 不渲染」；`audit_v10.py` / `audit_deep.py` 的旧常量与文件断言在新设计批次同批迁移。
7. **UI 展示契约**：所有新增字段均 `null` 安全；缺失即隐藏该行或显示「—」；24h 风速行在 `WindInfo == null` 时整行隐藏；15 日风向箭头仅在 `directionDeg != null` 时绘制；特殊对象按 4.5 降级表；AQI 永不渲染。

**本轮审计结论（回答「数据会缺失吗」）**

- **若不深化**：会缺逐时风速 / 风向、降水概率与量、动态气压 / 湿度 / 能见度（多数天体）、预警输入、特殊对象结构化指标；AQI 缺离线浓度源；昨日列无法直接点亮。
- **深化后**：除 AQI 与真实观测类数据外，v3 界面所需的逐时风、气压、能见度、湿度、降水概率、昨日数据、预警输入与特殊对象结构化指标均可由离线物理 / 统计模型确定性生成；AQI 与真实观测值不伪造，首版不显示。深化后的数值均为「参考 / 近似的本地推演」，界面继续遵守 D5 的「约 / 等级」口径，不伪装实测精度。

---

## 6. 验收标准

### 6.1 视觉

- 首屏 3 日卡起步于屏高 42–45%（393dp）；Hero 40%（Compact 36%）；24h 卡标题、时间、曲线首屏可见且不被 Dock 压住。
- 内容卡片为不透明观测片；任意场景下正文对比度 ≥4.5:1、大号数字 ≥3:1；无「卡片随背景糊成一片」。
- 详情四格呈现仪表（弧线 / 刻度 / 罗盘 / 区间），不存在旧的无意义细条。
- 预警卡按级别（蓝 / 黄 / 橙 / 红）展示标题、更新时间、正文、行动建议与「风险提示」署名，无模拟 / 模型文案。
- 15 日 Sheet 高 94%、卡片占屏 60–62%；昨天列在数据可用时弱化显示、无数据隐藏；今日高亮胶囊、双曲线与标签不重叠；首版不显示 AQI。
- 字体层级仅使用 `TypeScale` 角色；全屏最少 5 级；全量使用 Sarasa UI SC 子集（Light / Regular / SemiBold）与统一等宽数字；无缺字（tofu）、无同类项字号不一致；°C / °F / K 切换后无旧单位残留。

### 6.2 自适应与无障碍

- 393dp / 360dp / 320dp × 字体 100% / 150% / 200% 全页面无裁切、无重叠、无异常省略；关键内容可滚动到达。
- Medium / Expanded / 横屏 / 折叠屏展开 / 折叠 五类形态按 4.11 规则布局，无内容被铰链 / 手势栏 / 挖孔遮挡；旋转与折叠切换保留状态。
- 所有可点击目标 ≥48dp；Canvas 文本有组合层文本或 `contentDescription`；预警不仅靠颜色；`LocalMotionEnabled=false` 时保留静态反馈。
- 预测性返回、三键导航与手势导航、edge-to-edge 正常；TalkBack 可读出温度、天气、预警、仪表与操作结果。

### 6.3 性能与兼容

- 中端模拟器 / 设备 60fps 目标；低端降级后 ≥30–45fps；打开 Sheet 与后台时场景停帧。
- 场景单 pass ≤2；不每帧重建 `RuntimeShader`；管理页无逐卡实时 shader。
- Filament 初始化失败或 GPU 不支持时自动回退 AGSL / 静态图，不黑屏不崩溃；API 26–32 走 LOW / STATIC 路径可用。
- APK 体积增量记录在案；Sarasa UI SC 三字重子集合计体积在预算内并登记；字体许可随包分发。
- 冷启动 Splash → 首页显著低于 R0 基线（旧审计约 15s），目录解析 / 特殊对象计算 / 首帧 shader 编译按拆账达标；Macrobenchmark 门禁通过。

### 6.4 架构与工程

- `HomeScreen.kt` / `LocationsScreen.kt` 拆分达标；`GlassCard` 与旧 `XinghouTokens` 删除；不存在一套样式两处实现。
- `core:domain` 仍为纯 Kotlin，不引入 Compose 类型；`core:scene` 与 UI 通过 `SceneRenderer` 解耦；`core:designsystem` 不依赖 `core:domain`；`TemperatureFormatter` 已下沉 `core:model`。
- `CatalogDto` 有 `schemaVersion` 与加载失败回退；`observeBodies` 仅按需计算可见目的地；界面文案集中于 Copy / `strings.xml`（英文切换留作后续，不散落硬编码）。
- 现有全部脚本与单测通过；新增对比度、token lint、指标、截图基线守卫通过；每批提交独立、工作区干净、不 push。

---

## 7. 风险与回退

| 风险 | 缓解 |
|---|---|
| 大规模重构引入旧 BUG 回归 | 分 R0–R6（含 R1.5）批提交，每批全量守卫 + 截图；组件替换先在测试预览，再删旧实现 |
| 观测片视觉过于「平」，缺少层次 | 用表面明度阶梯（Void → Obsidian → Basalt → Slate）+ 1px 高光 + 发丝线 + 方块节奏制造层次；每轮截图对照再微调 |
| 去除玻璃后品牌辨识度下降 | 以「观测窗 + 观测片 + 仪表 + 编号 Kicker + 观测角标」建立识别系统；不依靠材质堆叠 |
| 字体子集缺字、特性缺失或包体超预算 | 覆盖率脚本扫描全部字符串与目录；`tnum` / `lnum` 检测与备选；三字重预算上限；缺失回退系统字体；OFL 与来源登记 |
| 字体方案在 200% 与 320dp 下仍溢出 | `TypeScale` 每角色带 min/max 与自适应；固定最小高度；整页滚动；截图矩阵验收 |
| 仪表 / 预警所需数据缺失或深化后精度失真 | R1.5 先行并输出覆盖率报告；字段 nullable，UI 隐藏或降级；不伪造 AQI 与实测；沿用「约 / 等级」口径；温度核心公式不动并通过回测 |
| 冷启动慢（旧审计约 15s）与全量特殊对象计算 | R0 拆账基线；R1.5 起按需计算；R5 预解析 / 首帧缓存 / Macrobenchmark 门禁 |
| 旧守卫与新设计冲突（常量、文件、`aqiText`、`isToday`） | 每批先加新断言再删旧；R0 输出迁移清单；`docs/03` 等文档同批同步；禁止假绿 |
| 平板 / 横屏 / 折叠屏布局回归 | 4.11 窗口尺寸类别规则 + R0 基线与 5.8 截图 / UI 测试；折叠与旋转状态恢复测试 |
| Filament 体积或帧率不达标 | 原型阶段量测；仅高档位启用，默认 AGSL；低端走静态图；保留全部降级路径 |
| 预警文案触碰禁词或伪造署名 | 统一「风险提示」模板与禁词守卫；文案进入 B3 禁词扫描并覆盖设计示例；所有规则由 `AlertEngine` 生成，不在 UI 硬编码 |
| 分阶段期间双轨 token 维护成本 | R1 内先用适配层，R2 结束前删除旧 token；每批清理遗留代码不跨批累积 |

---

## 8. 已拍板与剩余待定（2026-12-24 第二轮更新）

**已拍板（详见第 0 节 D9–D15）**

1. 「观测台 Observatory」作为视觉语言通过；D9 明确产品内核仍是面向未来人类的普通天气 App，观测台不是任务控制台。
2. 只做深色主题，不做浅色扩展位。
3. 字体改用 **Sarasa UI SC**（OFL 1.1）Light / Regular / SemiBold 三字重子集，附许可登记、缺字检查、`tnum/lnum` 验证、系统字体回退。
4. `WeatherAlert` / `AlertEngine` / 首页预警卡同步纳入 R2；首期不做系统通知与小组件。
5. 数据先审后补：R1.5 深化引擎与目录参数；AQI 因无六项浓度不伪造、首版不显示；其余字段缺失时 UI 隐藏或降级（见 5.10）。
6. 3D 场景引擎沿用 Filament 优先、AGSL 默认与回退，先做 R5 原型再锁定版本与 ABI。
7. 测试矩阵加入平板 / 横屏 / 折叠屏（见 4.11、5.8）。

**实现期量测后锁定（不阻塞排期）**

1. Sarasa UI SC 子集后三字重总包体、`tnum` / `lnum` 实测结果与是否需要 `Sarasa Mono SC` 数字备选（R1 字体批次记录）。
2. Filament 实际版本、ABI 裁剪与包体增量（R5 原型量测后锁定，不预先写死版本号）。
3. `audit_contrast.py` 对 128 个目的地场景色 × `surface.plate` 等组合验算后的最终色值微调（以 R0 / R1 报告为准）。
4. 特殊对象 30 个的 4 个仪表槽实际字段与降级形态（以 R1.5 数据批次产出为准）。
5. 冷启动 / 帧率门禁阈值（以 R0 实测基线报告为准写入 5.8）。

**明确不在本期范围**：系统通知与桌面小组件；浅色主题；英文切换（仅做文案集中与可提取，不实现切换）；在线数据、真实气象台预警、降水雷达图；AQI 与真实观测值。

---

## 9. 参考资料

> 以下链接均来自本轮检索并核对可访问；分类列出以便查证。

### 9.1 天气应用、交互与案例

- [Weather app UI: what 45 shipping weather apps actually build — mobileappdesign.io](https://www.mobileappdesign.io/blog/weather-app-ui)
- [MyObservatory 重设计案例 — Phoebe Yu](https://phoebeyu.design/myobservatory)
- [Redesigning the Arcus mobile app — Richard Westenra](https://www.richardwestenra.com/arcus-redesign/)
- [Mercury Weather: A Crystal Clear Design for Every Apple Device — MacStories](https://www.macstories.net/reviews/mercury-weather-a-crystal-clear-design-for-every-apple-device/)
- [Behind the Design: Carrot Weather — Apple Developer](https://developer.apple.com/news/?id=kf623ldf)
- [CARROT Weather 5.2 布局与模块更新 — MacStories](https://www.macstories.net/tag/carrot-weather/)
- [Breezy Weather 产品与特性介绍 — Fossdroid](https://fossdroid.com/a/breezy-weather.html)
- [Forecast Bar 11.7 — A sky that knows what time it is](https://forecastbar.com/whats-new/11.7/)
- [RainViewer 8.0 雷达地图屏幕重设计](https://www.rainviewer.com/fr/blog/radar-wins-the-map-screen.html)
- [Design Critique: Weather App (iPhone app) — IXD@Pratt](https://ixd.prattsi.org/2022/02/design-critique-weather-app-iphone-app/)
- [How Apple’s Weather App uses Design Principles — Olivia Penn](https://olivia-penn.framer.ai/apple-weather-app)
- [Sky Tonight 底部导航与单手使用 — Vito Technology](https://vitotechnology.com/news/bottom-navigation-one-handed-use-of-sky-tonight)
- [SkySafari Sky Chart 帮助 — SkySafari](https://userguide.skysafariastronomy.com/app-specific/sky-chart-help-ios)

### 9.2 Material 3 Expressive 与 Android 规范

- [Start building with Material 3 Expressive — Material Design](https://m3.material.io/blog/building-with-m3-expressive/)
- [Motion — Material Design 3](https://m3.material.io/styles/motion/)
- [Motion specs — Material Design 3](https://m3.material.io/styles/motion/overview/specs)
- [Adding Motion Physics with Jetpack Compose — Material Design](https://m3.material.io/blog/m3-expressive-motion-theming)
- [Typography — Material Design 3](https://m3.material.io/styles/typography)
- [Color system — Material Design 3](https://m3.material.io/styles/color/system)
- [自适应应用入门 — Android Developers（Compose）](https://developer.android.google.cn/develop/ui/compose/layouts/adaptive/get-started-with-adaptive-apps)
- [Android 14 功能和 API：非线性字体放大至 200% — Android Developers](https://developer.android.google.cn/about/versions/14/features?hl=zh-cn)
- [预测性返回设计 — Android Developers](https://developer.android.google.cn/design/ui/mobile/guides/patterns/predictive-back?hl=zh-cn)
- [触感反馈设计原则 — Android Developers](https://developer.android.com/develop/ui/views/haptics/haptics-principles)
- [图形修饰符（graphicsLayer / Modifier.graphicsLayer）— Android Developers](https://developer.android.google.cn/develop/ui/compose/graphics/draw/modifiers?hl=zh-cn)

### 9.3 Apple HIG、Liquid Glass 与空间设计

- [Materials — Apple Human Interface Guidelines](https://developer.apple.com/design/human-interface-guidelines/materials)
- [Motion — Apple Human Interface Guidelines](https://developer.apple.com/design/human-interface-guidelines/motion)
- [Spatial layout — Apple Human Interface Guidelines](https://developer.apple.com/design/human-interface-guidelines/spatial-layout/)
- [Widgets — Apple Human Interface Guidelines](https://developer.apple.com/design/human-interface-guidelines/widgets)
- [Meet Liquid Glass — WWDC25](https://developer.apple.com/videos/play/wwdc2025/219)
- [Get to know the new design system — WWDC25](https://developer.apple.com/videos/play/wwdc2025/356/)
- [Design for spatial user interfaces — WWDC23](https://developer.apple.com/videos/play/wwdc2023/10076)
- [Principles of spatial design — WWDC23](https://developer.apple.com/videos/play/wwdc2023/10072)
- [Liquid Glass Is Cracked, and Usability Suffers in iOS 26 — Nielsen Norman Group](https://www.nngroup.com/articles/liquid-glass/)
- [Through the Liquid Glass: When UI Transparency Blurs Perception（硕士论文 PDF）](https://mau.diva-portal.org/smash/get/diva2:2082418/FULLTEXT02.pdf)
- [Apple’s Liquid Glass: The liquid works, but the glass is broken — Fast Company](https://fastcompanyme.com/technology/apples-liquid-glass-the-liquid-works-but-the-glass-is-broken/)
- [The Secret Of Tomorrow: Moving Beyond Flat Design To Interactive Experiences — Smashing Magazine](https://www.smashingmagazine.com/2026/12/moving-beyond-flat-design-interactive-experiences/)
- [UI Design Trends 2026 — Mockflow](https://mockflow.com/blog/ui-design-trends)

### 9.4 可访问性、数据可视化、排版与设计原则

- [Web Content Accessibility Guidelines (WCAG) 2.2 — W3C](https://www.w3.org/TR/WCAG22/)
- [Data visualization — Material Design](https://m2.material.io/design/communication/data-visualization.html)
- [Accessible data — NHS Scotland Turas Design System](https://www.turasdesignsystem.nhs.scot/design/data-visualisation/accessible-data/)
- [Applying the type system（tabular numbers）— Adobe Spectrum](https://spectrum.adobe.com/foundations/typography/applying-the-type-system)
- [Web Typography: Numerals and tables（PDF）](https://www.book.webtypography.net/Web-Typography_Numerals-and-tables.pdf)
- [Dashboard Design Patterns — 过程指南](https://dashboarddesignpatterns.github.io/processguidelines.html)
- [Dashboard Design Patterns（论文 PDF）](https://www.pure.ed.ac.uk/ws/portalfiles/portal/292854807/2205.00757_1_.pdf)
- [10 Usability Heuristics for User Interface Design — NN/g](https://www.nngroup.com/articles/ten-usability-Heuristics/)
- [Mobile Microsessions — NN/g](https://www.nngroup.com/articles/mobile-microsessions/)
- [19 UX Design Principles Explained — Sanjay Shrestha](https://sanjayshrestha.com/blog/ux-principles-explained)
- [Probability forecasts – Part 2: will people understand? — Weather (Wiley, 2026)](https://rmets.onlinelibrary.wiley.com/doi/10.1002/wea.70016)
- [Mixed Uncertainty in One View — arXiv](https://arxiv.org/html/2608.05487v1)
- [An Iterative Approach toward Development of Ensemble Visualization Techniques — BAMS](https://journals.ametsoc.org/view/journals/bams/104/9/BAMS-D-22-0192.1.xml)
- [The Many Faces of Themeable Design Systems — Brad Frost](https://bradfrost.com/blog/post/the-many-faces-of-themeable-design-systems/)
- [Tokens, variables, and styles — Figma Learn](https://help.figma.com/hc/en-us/articles/18490793776023-Update-1-Tokens-variables-and-styles)
- [MiSans 官方介绍](https://hyperos.mi.com/font/about)
- [鸿蒙黑体 HarmonyOS Sans — 华为开发者文档](https://developer.huawei.com/consumer/cn/doc/doccenter-ux-design/font-0000001828772001)
- [免费商用字体推荐：Noto Sans SC / 思源黑体等](https://terryl.in/zh-cn/blog/free-commercial-fonts)

### 9.5 场景渲染与工程实现

- [Android AGSL RuntimeShader: Skia Compilation and Compose Effects（性能数据）](https://xckevin.com/en/blog/android-agsl-runtimeshader-skia/)
- [SceneView Migration Guide](https://sceneview.github.io/migration/)
- [SceneView Performance](https://sceneview.github.io/docs/performance/)
- [Google Filament 官方站](https://google.github.io/filament/)
- [Filament 包体讨论（Kotlin Slack）](https://slack-chats.kotlinlang.org/t/29881532/i-m-trying-to-create-something-like-animoji-that-apple-has-i)

### 9.6 数据口径、字体与第二轮补充调研

- [Open-Meteo Docs（小时 / 逐日变量）](https://open-meteo.com/en/docs)
- [Open-Meteo Single Runs API](https://open-meteo.com/en/docs/single-runs-api)
- [Apple WeatherKit HourWeather](https://developer.apple.com/documentation/weatherkit/hourweather)
- [Mars Climate Database v6.2 计划（EPSC 2026 摘要）](https://meetingorganizer.copernicus.org/EPSC2026/EPSC2026-776.html)
- [MEDA/TIRS Diurnal and Seasonal AOD at Jezero — JGR Planets 2023](https://agupubs.onlinelibrary.wiley.com/doi/10.1029/2022JE007560)
- [Mars Science Laboratory Curiosity 八年综述（PMC）](https://pmc.ncbi.nlm.nih.gov/articles/PMC8981195/)
- [Analysis of WRF-Simulated Diurnal Boundary Layer Winds — JAS 2015](https://journals.ametsoc.org/downloadpdf/view/journals/atsc/72/2/jas-d-14-0186.1.pdf)
- [An advanced stochastic weather generator — Peleg et al. 2017](https://agupubs.onlinelibrary.wiley.com/doi/10.1002/2016MS000854)
- [Stochastic weather generators for high-frequency wind vector time series — arXiv](https://arxiv.org/html/2606.09941v1)
- [Titan's atmosphere and climate — Hörst 2017](https://agupubs.onlinelibrary.wiley.com/doi/full/10.1002/2016JE005240)
- [The Climate of Titan — Annual Review](https://www.annualreviews.org/docserver/fulltext/earth/44/1/annurev-earth-060115-012428.pdf)
- [Methane drizzle on Titan — Nature 2006](http://deepblue.lib.umich.edu/bitstream/2027.42/62668/1/nature04948.pdf)
- [Rain, winds and haze during the Huygens probe's descent — Nature](https://www.nature.com/articles/nature04126.pdf)
- [环境空气质量指数（AQI）技术规定 HJ 633—2026（官方 PDF）](https://www.mee.gov.cn/ywgz/fgbz/bz/bzwb/jcffbz/202602/W020260225366493492011.pdf)
- [环境空气质量指数（AQI）技术规定 HJ 633—2012（官方 PDF）](https://www.mee.gov.cn/ywgz/fgbz/bz/bzwb/jcffbz/201203/W020250407406362045613.pdf)
- [be5invis/Sarasa-Gothic 官方仓库](https://github.com/be5invis/Sarasa-Gothic)
- [Sarasa-Gothic Releases（当前 v1.0.44）](https://github.com/be5invis/Sarasa-Gothic/releases/latest)
- [Sarasa Gothic 字体样本（子族 / 字重说明）](https://picaq.github.io/sarasa/)
- [兰州大学镜像站 Sarasa-Gothic 发布目录（TF 包体积）](https://mirror4.lzu.edu.cn/github-release/be5invis/Sarasa-Gothic/LatestRelease/?C=S&O=D)
- [Jetpack Compose 使用字体（res/font 与可变字体）](https://developer.android.com/develop/ui/compose/text/fonts?hl=zh-cn)
- [localtools-font-subsetter（字体子集化工具说明）](https://pypi.org/project/localtools-font-subsetter/1.0.2/)

---

## 10. 变更记录

- 2026-12-24 初稿：基于 9 张参考图、当前代码审计与 20 余次联网检索，提出视觉语言 v3「观测台 Observatory」、三层 token 与组件 / 页面架构拆分、动效与触感规范、场景引擎边界与 R0–R5 迁移计划；本文件只做设计，未改动业务代码。
- 2026-12-24 二轮回填（本日）：写入第 0 节 D9–D15 拍板；字体改为 Sarasa UI SC 子集与许可 / 特性 / 回退要求；预警模型、仪表结构化输入、15 日 16 列与昨日 `DayActual`、AQI 不显示、设置页字号与禁词修正、4.11 平板 / 横屏 / 折叠屏规则；新增 5.10 数据缺口审计与 R1.5 深化方案、5.8 守卫迁移 / 冷启动 / 字体 / 数据 / 设备矩阵；新增第 11 节落地计划顺序表与第 12 节独立交叉审计缺口处置；补充 9.6 数据与字体参考资料。

---

## 11. 落地计划顺序表（Plan List，按执行顺序）

> 原则：每项完成即跑全量守卫并提交（不 push）；每批先加新守卫、再改实现、最后删旧实现；任何阶段不得出现旧 BUG 回归或新 BUG；不写时间估算，以依赖与验收为准。

| 顺序 | 批次 | 事项 | 依赖 | 验收 / 产出 |
|---:|---|---|---|---|
| 1 | R0 基准 | 参考图归档与基线（已完成文档归档） | — | `docs/ui_reference/round_20261224/` |
| 2 | R0 | 采集当前 APK 截图矩阵：393/360/320dp × 100%/150%/200%；Medium / Expanded / 横屏 / 折叠展开 / 折叠；首页、滚动吸顶、15 日、生活建议、管理、添加、设置、特殊对象 | — | 基线目录与 `docs/screenshots/README.md` 索引 |
| 3 | R0 | 脚本：`audit_metrics.py`、`audit_contrast.py`（128 目的地场景色 × 语义表面枚举）、`audit_data_depth.py` 骨架；冷启动拆账（旧审计约 15s：目录解析 / 特殊对象全量计算 / 首帧 shader 编译） | 2 | 基线报告；不改业务代码 |
| 4 | R0 | 守卫迁移清单：列出待改旧断言（`HeroHeightFraction=0.48`、`CardCorner=28`、`GlassCard` / `WeatherTheme` 文件存在、`aqiText` 禁止、`isToday=index0`、`docs/03` 48%、`audit_v10.py:REQUIRED_FILES`、`audit_deep.py` 固定路径） | 3 | 迁移清单；每批按「先加新断言再删旧」执行 |
| 5 | R1 字体 | `scripts/build_font_subset.py` 生成 Sarasa UI SC Light / Regular / SemiBold 子集；OFL 全文与版权声明；`sources_manifest.csv` 登记版本 / SHA-256 / 修改说明；缺字覆盖率扫描；`tnum`/`lnum` 检测与数字备选；系统字体回退 | 4 | 字体批次报告（覆盖率 / 特性 / 三字重包体）；无 tofu |
| 6 | R1 Token | 三层 token（Primitive / Semantic / Component）、`TypeScale`、`MotionTokens`、`ShapeTokens`；删除 Space0..Space92 无梯度刻度；旧 token 适配层 | 5 | lint 与对比度通过；无裸色 / 裸 sp |
| 7 | R1 主题 | `TemperatureFormatter` 下沉 `core:model`；`SceneThemeSpec` + `SceneThemeResolver`（纯 Kotlin）；`designsystem` 去除 domain 依赖；场景色 → 语义色推导 | 6 | 依赖规则守卫通过；单测覆盖 128 目的地 |
| 8 | R1 基础组件 | `Plate` / `PlateInset` / `StateLayer` / `PressScale` 改造 / `DataNumber` / `SectionHeader` / `EnvironmentChip` / `ObservatoryGlyph` / `Haptics` 封装；`XinghouTheme` 接入 `LocalXinghouTokens` | 6,7 | 组件预览；按下 / 触感 / 禁用态测试 |
| 9 | R1 基础设施 | `MainActivity` 实时监听 animator scale；`XinghouNavHost` 向 settings 注入 `SettingsRepository`；`HomeUiState` 加载 / 错误态；Splash / themes 换新 token；界面文案集中 Copy / `strings.xml` | 8 | 动效开关实时生效；设置路由可用；无禁词 |
| 10 | R1.5 数据模型 | `WindInfo` / `AtmosphericMetrics` / `DayActual` / `AlertInput` / `WeatherAlert` / `ForecastKind+confidence`；`ForecastDay` / `HourlyPoint` 扩字段（nullable）；`CatalogDto` schemaVersion 与 `CatalogAssetLoader` 失败回退 | 4 | 模型单测；目录兼容加载 |
| 11 | R1.5 目录参数 | 扩展生成脚本：98 基础 + 30 特殊的风向 / 风速 / 气压 / 湿度 / 云 / 降水气候参数；来源、许可与 `DERIVED/CLIMATOLOGY` 等级登记 | 10 | 不手改 JSON；覆盖率报告 |
| 12 | R1.5 引擎深化 | 逐时风（地球边界层日变化、火星热风、Titan / Venus / 巨行星、无大气无风、特殊对象幅值）、气压周期、能见度、湿度、地球确定性天气状态机（雨雪可达、降水概率）、昨日生成、特殊对象结构化指标与设备时区标签、移除伪造太阳高度 | 11 | 单测 + `audit_data_depth.py` + `backtest_offline.py` 无显著漂移 |
| 13 | R1.5 预警引擎 | `AlertEngine`：分层规则（地球 / 火星 / 金星 / 土卫六 / 巨行星 / 特殊对象）、阈值 / 提前量 / 概率 / 持续时间 / 行动建议；稳定 id 与去重；禁词扫描；单测覆盖触发 / 不触发 / 边界 / 去重 / 时区 | 12 | 预警单测；`aqiText` 恒 null 且 UI 不渲染；无禁词 |
| 14 | R2 首页拆分 | `HomeScreen` 拆分为 `HomeScreen` / `HomeHero` / `WeatherAlertCard` / `ThreeDaySection` / `HourlySection` / `ProcessCard` / `InstrumentGrid` / `LifeAdviceSection` / `FooterNote`；`HomeViewModel` + `WeatherRepository` 扩展流 | 8,13 | 文件行数达标；UI 测试通过 |
| 15 | R2 Hero | 40%（Compact 36%）、删除 `HeroMinHeight=380dp`、`autoFit` 64–104sp、传感器视差、横滑跟手 / 弹簧翻页、场景暂停联动 | 14 | 比例误差 ≤2%；393 / 320 / 200% 无遮挡 |
| 16 | R2 预警卡 | `WeatherAlertCard` + 预警详情 Sheet（标题 / 级别色条 / 图标 / 更新时间 / 正文 3 行 / 行动建议 / 风险提示署名；200% 不截断） | 14 | UI 测试 + 截图；无禁词；无通知 |
| 17 | R2 3 日卡 | 新规格：区间轨、条件列居中、320dp 紧凑、按钮 44dp、按压反馈 | 14 | 截图 + UI 测试 |
| 18 | R2 24h 卡 | `LazyRow` 吸附 + overscroll 橡皮筋 + 按 bodyId 持久化滚动位置 + 默认定位「现在」(index 1) + 风速行 + 温度曲线；标题「24 小时天气」 | 12,14 | 交互测试；Dock 不遮挡；无数据隐藏风速行 |
| 19 | R2 过程卡 | 地球降水摘要 / 其他天体尘暴、酸云、甲烷雨（不做在线雷达） | 12,14 | 空数据不渲染；无禁词 |
| 20 | R2 详情仪表 | 2×2 仪表（HorizonArc / ArcGauge / CompassDial / RangeTrack / ScaleTrack）+ 特殊对象仪表映射与缺数据降级 + Canvas 语义与组合层文本 | 12,14 | 无旧细条；TalkBack 可读；200% 不重叠 |
| 21 | R2 生活建议 / Dock | 生活建议 3×2 新样式与 Sheet 入口；`FloatingDock` 控制层材质、48dp 触控、圆点弹簧；Footer；吸顶适配 | 14 | 截图 + 触控断言 |
| 22 | R3 Sheet 壳 | `XinghouSheet` 统一壳（弹簧进出、拖拽关闭、动画结束后卸载、暂停 Hero、系统栏、滚动）；业务组合迁回 feature | 8,14 | Sheet UI 测试；退出动画可见；Hero 暂停 |
| 23 | R3 15 日 | 94% 高、卡片 60–62%、昨日列（`DayActual`、16 列、今天 index=1、无数据隐藏）、今日胶囊、双曲线、风向仅在有方向时绘制、无 AQI、200% 可滚动 | 12,22 | 截图与 UI 测试；守卫迁移完成 |
| 24 | R3 生活建议 Sheet | 正文 24dp、三日差异化、可滚动、底部数据说明入口 | 22 | 文案与截图 |
| 25 | R4 管理 / 添加 | 拆分 `LocationsScreen`；观测片卡片 + 场景缩略图脚本 `build_scene_thumbnails.py`（除 128 目的地数量 / 体积上限 / 缺图回退）+ 左滑删除 / 撤销 / 保底 | 8,14 | 320dp / 平板网格正常；滑删阈值正确；缩略图守卫通过 |
| 26 | R4 搜索与导航 | 搜索（全目录、图标、清除、空状态建议、添加成功反馈、上限 10 禁用）、顶栏仅恢复默认确认、选中态、容器变形回首页（回退 fade） | 25 | 搜索单测保持；UI 测试 |
| 27 | R4 设置与返回 | 设置页分组层级、单位与偏好、署名脚本生成、去禁词；预测性返回与三键 / 手势导航适配 | 9,25 | 设置截图；署名与 manifest 一致 |
| 28 | R5 场景模块 | 新建 `:core:scene`：`SceneRenderer` / `SceneHost` / `SceneState` / `SceneQuality`；迁移 AGSL 与 `WeatherScene` / `ShaderScene`；`SceneState` 补齐 elevation / accent 字段；`ScenePlate` 仅保留登记 | 7,15 | 全场景截图回归；API 26–32 降级可用 |
| 29 | R5 3D 原型 | Filament 最小原型（天空穹顶 / 云片 / 地表 / 相机 / tilt）；量测 APK 增量、首帧、内存、帧率；质量档位与滞回；`LightingState` 连续驱动主题与场景 | 28 | 原型报告；不达标自动回退 AGSL / 静态图 |
| 30 | R5 性能与启动 | 冷启动拆账落地：按需计算可见目的地、目录异步预解析、首帧 shader 缓存；Macrobenchmark 门禁 | 3,28 | 冷启动显著低于基线（阈值 R0 实测后写入）；中端 60fps / 低端 30–45fps |
| 31 | R6 验收 | 全矩阵截图（393 / 360 / 320 × 100 / 150 / 200% + 平板 / 横屏 / 折叠展开 / 折叠）+ TalkBack 流程 + 对比度 / 文案 / 单位 / 禁词 / 数据深度 / 性能 / 启动守卫 + 文档同步 | 5–30 | 全部守卫通过；报告归档；工作区干净；分批提交不 push |

---

## 12. 交叉审计：缺失与补齐事项

对设计文档与代码 / 数据做了一次独立只读交叉审计，发现并已在本文档与第 11 节计划中补齐的事项如下（按严重度排序）：

| # | 发现（缺口 / 冲突） | 证据 | 处置位置 |
|---:|---|---|---|
| 1 | 旧守卫与新设计直接冲突：`audit_deep.py` 断言 `HeroHeightFraction=0.48`、`CardCorner=28`、`HomeScreen` 含 `DetailGrid` / `heroPalette` / `pageGradientBrush`；`audit_v10.py` 要求 `GlassCard.kt` / `WeatherTheme.kt` 存在、`docs/03` 写 48%、目录禁止 `aqiText` | `scripts/audit_deep.py:59-79,553-562`；`scripts/audit_v10.py:42-130,405-424` | 5.8 守卫迁移规则、5.9 R0 迁移清单、第 11 节第 4 项；每批先加新断言再删旧 |
| 2 | 仪表数据缺口：压力 / 湿度 / 能见度 / UV 只有静态字符串，`DetailMetric` 无结构化数值；AQI 全 null 且守卫禁止 | `CatalogDto.kt`；`catalog_v10.json`；`OfflineWeatherRepository.kt:172-188` | 4.5 结构化输入与降级表、5.6 `AtmosphericMetrics`、5.10 R1.5、第 11 节第 10–12 项 |
| 3 | 地球恒为晴间多云、风速固定 3.2 m/s，雨雪分支不可达 → 过程卡 / 地球预警 / 雨雪场景无输入 | `ClimateEngine.kt:649-700` | 5.10 地球确定性天气状态机、5.6 逐时降水字段、第 11 节第 12–13 项 |
| 4 | `HourlyPoint` 无风；`ForecastDay.windText` 静态；特殊对象为 km/s、0.99c 混合文本，无法绘风向箭头 | `CelestialBody.kt:127-149`；`ClimateEngine.kt:193,689`；`SpecialWeatherEngine.kt:45-75` | 4.4 / 4.7 方向降级规则、5.6 `WindInfo`、5.10 风场深化 |
| 5 | 预警输入不足：`WeatherSnapshot` 无 `AlertInput`；`WeatherAlert` 无时间戳 / 有效期，难做「更新于 / 预计…后」与去重 | `ClimateEngine.kt:73-89` | 4.3 模型与确定性规则、5.10 `AlertEngine`、第 11 节第 13 项 |
| 6 | 昨日 / AQI 放在 `ForecastDay` 语义错位，加列会破坏现有 `isToday = index == 0` 与目录守卫 | `FifteenDaySheet.kt:106,221,245`；`audit_deep.py:91,265-279` | 4.7 改用 `WeatherSnapshot.yesterday: DayActual?`、16 列今天 index=1、守卫同批更新；AQI 首版不显示 |
| 7 | 特殊对象 30 个 `details` 为静态 4 条，`specialDetails()` 从未执行；逐时标签硬编码 UTC+8；`solarElevationDeg = 90*sin(2π*phase)` 非真实昼夜 | `catalog_special_v11.json`；`SpecialWeatherEngine.kt:87,131-137,154,196-218` | 4.5 特殊对象仪表映射、5.10 引擎深化（设备时区、删除 / 接入死代码、不伪造太阳高度）、第 11 节第 12 项 |
| 8 | 依赖与布局冲突：`designsystem` 实际依赖 `core:domain`；`SceneState` 缺 `elevationM` 与 `accentStart/Mid/End`；`HeroMinHeight=380dp` 与 40% ≈ 336dp 冲突；`compact` 判定 `heroHeight<420dp` | `core/designsystem/build.gradle.kts:30-31`；`ShaderScene.kt:14-15,125,218-233`；`XinghouTheme.kt:141-143`；`HomeScreen.kt:289-291,440` | 5.1 依赖修订、5.7 `SceneState` 补齐、4.2 Hero 最小高度删除与断点修订 |
| 9 | 冷启动约 15s（Splash ~9s）未纳入计划；`observeBodies` 每次对 30 个特殊对象全量计算；设计只写场景首帧 ≤300ms | `docs/14:713`；`OfflineWeatherRepository.kt:65-102` | 5.5 按需计算、5.10 / 第 11 节第 3、30 项、6.3 验收；R0 先拆账 |
| 10 | 字体与文案冲突：原设计写「系统字体、不打包第三方」，未提 Sarasa；示例「观测参考层」含禁词「参考层」；设置页旧文案含「模型」；新规格左 15sp > 右 13sp 与「修正倒置」自相矛盾；署名要求脚本生成但无脚本 | 设计 2.4 / 3.5 / 4.2 / 4.9 / 5.8；`SettingsScreen.kt:93-95,116-126`；`audit_v10.py:18-39` | D11 / 3.5 Sarasa 子集与许可、4.2 改「观测面」、4.9 同字号与去禁词、署名脚本、第 11 节第 5、27 项 |
| 11 | 动效 / 触感 / 设置 / 用例缺口：`MainActivity` 仅 `onCreate` 读一次动画倍率；设置路由未注入 `SettingsRepository`；`PressScale` 只用 `TextHandleMove`，新触感常量需 API 分层；`HomeUiState` 无加载 / 错误态；`ObserveForecast/Alerts/Advice` 接口不存在 | `MainActivity.kt:37-44`；`XinghouNavHost.kt:79-81`；`PressScale.kt:27`；`SettingsScreen.kt:40-113` | 3.10 `Haptics` 分层封装、5.5 仓库扩展与加载 / 错误态、第 11 节第 8、9、14 项 |
| 12 | 24h / 15 日交互与无障碍：24h 当前为 `horizontalScroll` 非 `LazyRow`；滚动位置 `remember(body.id)` 非持久；默认定位「现在」未实现；15 日曲线标签用 Canvas `TextMeasurer` | `HomeScreen.kt:297,781-881`；`FifteenDaySheet.kt:447-551` | 4.4 / 4.7 明确 `LazyRow` 吸附、按 bodyId 持久、默认 index=1、组合层文本与语义；第 11 节第 18、23 项 |
| 13 | 管理页缩略图与场景资产：设计要每卡预烘焙 / 首帧缓存，但 128 目的地仅 25 个 SceneKind + 3 个 body 覆盖，未规划生成脚本、数量 / 尺寸 / 包体上限与缺图回退；当前管理页仍整页 `HeroScene` | `LocationsScreen.kt:139-146,643`；`ScenePlate.kt:161-197` | 4.8 预生成缩略图、第 11 节第 25 项（脚本 / 体积守卫 / 回退）、5.5 管理页静态缩略 |
| 14 | 文件路径与守卫脚本耦合：新增 `:core:scene`、删 `GlassCard` / `WeatherTheme` 后 `audit_v10.py:REQUIRED_FILES` 与 `audit_deep.py` 固定路径失效；`SplashScreen` / `themes.xml` 仍用旧色 `#0D1226`；`CatalogAssetLoader` 失败静默；UI 硬编码中文无 i18n | `audit_v10.py:42-130,433-453`；`SplashScreen.kt:47`；`themes.xml:4`；`CatalogAssetLoader.kt:10-34` | 5.8、5.9 R0 / R1、5.6 schema 与加载回退、4.11 / 第 11 节第 9、28 项、6.4 文案集中 |
| 15 | API 26–32 场景默认路径与质量切换无滞回；`SceneView` 与 Filament 版本兼容性未量测 | `ShaderScene.kt:84,113,249`；`app/build.gradle.kts` minSdk 26 | 5.7 API 26–32 走 LOW / STATIC、质量滞回、D14 先原型量测 |
| 16 | AQI 在离线条件下不可得（需六项污染物浓度），原计划把 AQI 胶囊列为 R3 交付项 | HJ 633—2026 公式；`catalog_v10.json` aqiText 全 null | 4.5 / 4.7 / 5.10 明确首版不显示、目录守卫改为「必须 null 且 UI 不渲染」，从 R3 交付项移除 |
| 17 | 平板 / 横屏 / 折叠屏只有测试矩阵、无布局规则 | 4.11 新补窗口尺寸类别与各区域规则，5.8 / 6.2 纳入验收 | 4.11、5.8、6.2、第 11 节第 2、31 项 |
| 18 | 启动性能、文案集中、样式单实现缺少可证伪的量化指标 | 5.8 已补冷启动 / 帧率门禁、`audit_metrics` / `audit_contrast` / `audit_data_depth`、token lint 与文案守卫 | 5.8、6.3、6.4、第 11 节第 3、31 项 |

结论：以上 18 项均已落入设计正文或第 11 节顺序表，无悬空待办；进入落地阶段后按第 11 节 1→31 顺序推进，每批验收后提交（不 push）。

---

## 13. 执行记录（落地阶段）

| 批次 | 状态 | 已完成事项 | 验证 / 证据 |
|---|---|---|---|
| R0 | 完成 | 参考图归档；新增 `audit_metrics.py`、`audit_contrast.py`、`audit_data_depth.py` 骨架；建立 `docs/screenshots/v3_work/` 过程截图目录并采集 R1 首页；旧守卫迁移清单落入各批脚本改造（先加新断言再删旧） | 三个新脚本通过（R0 过渡态）；`audit_v10` 105/105、`audit_deep` 99/99（R1 迁移后） |
| R1 | 完成 | Sarasa UI SC v1.0.44 三字重子集（Light 1078KB / Regular 1070KB / SemiBold 1066KB，共 3.14MiB，`tnum=True`、`lnum=False`、关闭 hinting）；OFL 许可入库并登记 `sources_manifest.csv`；三层 token（Primitive/Semantic/Component/TypeScale/MotionTokens/ShapeTokens/LayoutTokens）；`TemperatureFormatter` 下沉 `core:model`，`designsystem` 去除 domain 依赖；`SceneThemeSpec` + `SceneThemeResolver` + 单测；基础组件 Plate / PlateInset / StateLayer / DataNumber / SectionHeader / EnvironmentChip / ObservatoryGlyph / Haptics；`GlassCard` 过渡为 Plate 委托；`MainActivity` 实时监听动效开关；设置路由注入 `SettingsRepository`；Splash/themes 换新底色；文案去「模型」 | `:core:domain:test` 通过（含 3 个新 resolver 测试）；`:app:assembleDebug` 成功；模拟器实机截图 `docs/screenshots/v3_work/01_home_r1.png` 正常；`audit_v10` 105/105、`audit_deep` 99/99；对比度 14/14、指标 9/9、数据深度 R0 清单 |
| R1.5 | 完成 | 新增 `AtmosphericModels`（`WindInfo` / `AtmosphericMetrics` / `DayActual` / `AlertInput` / `WeatherAlert`）与 `AlertEngine`；`ForecastDay` / `HourlyPoint` / `CelestialBody` / `ClimateSpec` / `CatalogDto` 扩字段；`scripts/enrich_climate_catalog.py` 为 98 处补风 / 气压 / 湿度 / 云 / 降水 / UV / 种子参数并在 `sources_manifest.csv` 以 `derived` 登记；`AtmosphericEnricher` 输出逐时与逐日风、气压（地球海拔 + 半日潮、火星周期）、湿度、能见度、UV、降水概率、前一日 `DayActual`、预警输入与预警列表；地球启用确定性天气状态机（雨雪可达，无 seed 点位保持基准晴间多云）；`SpecialWeatherEngine` 改为设备时区、移除伪造太阳高度与死代码 `specialDetails`、输出结构化指标与预警；`AlertEngine` 覆盖地球 / 火星 / 金星 / 土卫六 / 巨行星 / 特殊对象规则与去重 | `:core:domain:test` 新增 5 个 R1.5 单测通过；`audit_data_depth.py --strict` 9/9；`audit_v10` 105/105、`audit_deep` 99/99 |
| R2 | 完成 | `HomeScreen` 拆分为 HomeScreen + `home/` 下 HomeHero / WeatherAlertCard / ThreeDaySection / HourlySection / InstrumentGrid / ProcessCard / LifeAdviceSection / FooterNote / TiltParallax；Hero 40%（Compact 36%、横屏 / 宽屏 34%）、删除 380dp 下限、`autoFit` 64–104sp、跟手拖动与阈值翻页、传感器视差、Sheet 打开暂停；预警卡与预警详情 Sheet 同步纳入；3 日卡新规格（40dp 行、条件居中、区间轨、44dp 按钮「查看 15 日天气」）；24h 卡改 `LazyRow` + 吸附 + overscroll 橡皮筋 + `rememberSaveable(body.id, LazyListState.Saver)` 持久滚动 + `Canvas` 贯穿曲线 + 风速行；详情 2×2 仪表（HorizonArc / ArcGauge / CompassDial / ScaleTrack）+ 特殊对象 4 槽映射 + 缺数据降级 + Canvas 语义；过程卡（地球降水摘要 / 尘暴 / 硫酸云 / 甲烷 / 强风 / 火山）；生活建议 3×2 与 Footer；Dock 改控制层材质与触感；PinnedBlurHeader 补 `statusBarsPadding` 并跟随 72dp 高度；守卫同步迁移到 v3 文件与断言 | 模拟器截图 `docs/screenshots/v3_work/02_home_r2.png`、`03_scroll_r2.png`：Hero 40%、首屏 24h 标题 / 时间 / 曲线可见、仪表与过程卡正常、吸顶不压状态栏；`:app:assembleDebug` 成功；`audit_v10` 116/116、`audit_deep` 103/103 |
| R3 | 完成 | 新增统一 `XinghouSheet`（`Animatable` 弹簧进出场、动画结束后卸载、scrim、拖拽关闭、48dp 关闭热区）；旧 designsystem 两份 Sheet 删除，业务组合迁入 `feature/weather/sheet/`；15 日 Sheet 改为 16 列（`yesterday: DayActual` + 15 日，今天索引按 `ComponentTokens.FifteenDay.todayColumnIndex`；无数据进行隐藏）、今日高亮胶囊、双曲线（实线高温 / 虚线低温）、风向箭头仅在有方向时绘制、温度标签用组合层 Text 不再走 Canvas `TextMeasurer`、200% 可纵向滚动；首版不显示 AQI；生活建议 Sheet 正文 24dp 缩进 + 三日差异化卡片 + 底部数据说明入口；打开 Sheet 时 HomeHero 停止场景循环 | 模拟器截图 `docs/screenshots/v3_work/04_15day_r3.png`：Sheet 顶部圆角、居中标题、关闭按钮、昨天 12/24、今天 12/25 高亮胶囊、5 列双曲线、无 AQI；`:app:assembleDebug` 成功；`audit_v10` 116/116、`audit_deep` 104/104 |
| R4 | 完成 | 新增 `scripts/build_scene_thumbnails.py` 生成 128 张预烘焙场景缩略图（192×128，总量 1026.5 KiB，单张 ≤11 KiB，缺图渐变回退）与 `SceneThumbnail`（IO 解码 + 缓存）；`LocationsScreen` 拆为 `ManageDestinationsScreen` 与 `AddDestinationScreen`（旧文件删除）；管理页：左标题 + 计数、右上仅恢复默认（确认）、搜索框、整卡缩略图/文字 scrim/选中描边、左滑露出 48dp 删除区（>30% 露出、>55% 直接删除）、保底 1 个、5s 撤销条、宽屏两列、`animateItem()`；添加页：推荐 16 处 / 搜索全目录 / `GridCells.Fixed(2)` / 上限 10 禁用与提示 / 聚焦延后 320ms；设置页重构：分组层级、同字号 InfoRow（3 行）、单位三态切换、动效跟随系统、`scripts/build_attribution.py` 生成 30 条署名资源（场景参考 / 字体 OFL / 派生数据 / 基础资料）；Manifest 开启预测性返回，容器过渡保留 scale + fade 回退 | 模拟器截图 `docs/screenshots/v3_work/05_manage_r4.png`：标题 / 计数 / 恢复默认 / 搜索框 / 整卡缩略背景 / 选中指示正常；`:app:assembleDebug` 成功；`audit_v10` 117/117、`audit_deep` 106/106、对比度 14/14、比例 9/9、数据深度 --strict 9/9 |
| R5 | 完成（Filament 原型受离线依赖限制，见备注） | 新建 `:core:scene` 模块并纳入 settings / app / weather / designsystem 依赖；`ShaderScene` / `WeatherScene` / `SceneMask` / `ScenePlate` 迁入 `core.scene` 包；`HeroPalette` / `heroPalette` 迁入 `ScenePalette.kt`，`WeatherTheme.kt` 保留类型别名 + `pageGradientBrush` 兼容；新增 `SceneRuntime.kt`：`SceneState`（elevationM / dustTau / accentStart-Mid-End / lighting / theme / phase / tilt）、`SceneQuality`、`SceneRenderer`、`AgslSceneRenderer`、`FilamentSceneRenderer`（`available=false`，Render 自动回退 AGSL）、`SceneQualitySelector`（API<33 → STATIC、低内存 → LOW；连续 1s 跌破帧预算降档、连续 3s 恢复升档）、`SceneHost`；HomeHero 改用 `SceneHost(SceneState(...))`；HomeScreen 场景强调色 `animateColorAsState` 280ms 平滑过渡；`OfflineWeatherRepository.observeBodies` 改为仅计算已添加 + 当前选中，管理/搜索页不再全量推演 | 模拟器冷启动 `am start -W`：`TotalTime 1214ms`（旧审计 Splash ~9s / 首页 ~15s，软件渲染器下启动画面 3s 后仍可见，真实设备待测）；`audit_v10` 132/132、`audit_deep` 106/106；**备注**：离线构建缓存无 `filament-android` 原生依赖，未在 APK 中实际引入 Filament；已保留可实现同一 `SceneRenderer` 协议的原型占位与回退，体积 / 帧率 / 首帧量测需联网依赖后补做 |
| R6 | 完成 | 文档同步：README / docs/03（v3 观测台规范重写）/ docs/10（v3 架构重写，单测 59）/ docs/14 顶部 v3 落地状态横幅 / docs/screenshots/README（v3 最新基线）；删除废弃 `GlassCard.kt`；采集最终首页（`07_home_final.png`）、200% 字体（`08_home_font200.png`）、320dp（`09_home_320dp.png`）模拟器截图；最终独立交叉审计发现并修复：15 日今天标签索引偏移（`forecastTodayIndex`）、特殊对象 3 日区间轨改用 K 值、管理页拖拽震动去抖、预警详情迁移 `XinghouSheet`、宽屏列数（24h 7 列 / 详情 Expanded 4 列 / 建议 6 列 / 15 日 7 列）、`SceneQualitySelector.onFrame` 接入 `withFrameNanos` 帧监测、风场相位重复计入、预警相对时间随 `body.alerts` 刷新、生活建议跳设置先关 Sheet；并逐条复核文档与守卫 | `:app:assembleDebug` 成功；`:core:domain:test` 59 个通过；`audit_v10` 132/132、`audit_deep` 106/106、`audit_contrast` 14/14、`audit_metrics` 9/9、`audit_data_depth --strict` 9/9、`backtest_offline` 无回归、`verify_mars24` 两组 PASS；200% / 320dp 模拟器截图无严重遮挡；工作区干净、分批提交不 push。已知遗留：Filament 原生依赖（离线未引入）、旧 `XinghouTokens` 仅剩设计系统内部 glyph / 吸顶 / 温度条 / 场景色板兼容层、真机像素与 TalkBack 全流程、英文切换、在线 AQI 数据包 |

---

## 14. v3.1 简约编辑式排版重构（2026-12-25，用户复核反馈批次）

用户复核指出：UI 仍是以小米为底微调换色，添加页图标与第二行信息重复，内外间距不统一，胶囊内边距不一致，15 日近底栏与文字重叠、部分文字截断，截图未下滑且未覆盖其他页面，320dp “8”字压状态行；要求摒弃旧风格、完整排查多余内容、先调研再给方案、可以做换行，并且必须多轮交叉审计后才结束。

### 14.1 调研结论（4 轮资料检索，摘要）

- **8pt 间距网格**：4/8dp 基准，常用 8/16/24/32/48；组内间距 < 组间间距；移动端页边距 16–20dp；触控目标 ≥48dp；文字容器按内容增高而不是固定卡片高度。
- **极简天气与编辑式排版**：一屏只保留一个超大温度主锚点与一条左对齐基线；信息按排版层级（字号 / 字重 / 留白 / 发丝线）而不是圆角卡片分组；去掉装饰性编号标题与重复元信息；主操作保留 48dp 可点但弱化为文本链接。
- **中文界面换行**：标题、名称、说明允许 2–4 行；数字与单位不应被拆散；说明行按可用宽度 autoFit 到下限，避免“m/s”“km”孤字；200% 系统字号下优先换行，禁止单行截断。
- **Dieter Rams「Less, but better」**：删去所有不承载状态或操作的装饰（环境胶囊、编号抬头、卡片容器、添加/对勾图标、第二行重复星球与天气）；已有高亮即可表达“已添加”；颜色、边框、字重共同承担状态不仅靠图标。
- **材料与动效**：表面只在预警、缩略图、选中/已添加胶囊等必要元素出现；Sheet 高度随内容收缩（94% 仅作上限），底部控制区不透明托底以消除滚动内容与 Dock 的重叠观感。

### 14.2 重构方案与落地

- **Token**：`LayoutTokens` 更新为 Hero 38%（Compact 36%、横屏 32%）、页边距 20dp（宽屏 24dp）、区块间距 24dp、条距 12dp、行距 8dp、内边距 16dp、吸顶 56dp、Dock 最大宽 420dp、Sheet 最大宽 560dp、内容最大宽 720dp；删除废弃 `threeDayStartMin/Max` 与 `fifteenDayCardHeightFraction`，删除 Hero 胶囊 token；`ComponentTokens` 保留观测片 / 仪表 / Sheet / Dock 等有效令牌。
- **首页**：删除全部编号 `SectionHeader`（01/02/03/04）与 `Plate` 容器；`HomeScreen` 以 `LazyColumn` `spacedBy(24.dp)` + 内容最大宽 720dp 居中 + 页边距组织各段，底部用 76dp 不透明 `canvas` 控制区覆盖滚动内容；Hero 删除环境胶囊、固定槽位（标题 32 / 口径 18 / 状态 24 / 温度 min 84、autoFit 64–104sp，横屏上限 64sp），320dp 与 200% 字号通过高度与宽度的双重约束适配；吸顶栏重写为 56dp 左对齐地名 + 小箭头，Haze + 96% canvas 并覆盖状态栏，不再随主题色做 palette 参数。
- **3 日预报**：无卡片容器；每行“标签 / 图标 / 天气（可 2 行）/ 低温 / 高温”+ 下一行独立 `TempRangeBar` 双端区间轨；区间计算统一为 K 值（修复高低温混用 K/C 导致轨道错位）；底部文本链接「查看 15 日天气预报」48dp 触控。
- **24 小时**：无卡片容器、无竖分隔线；`LazyRow` 吸附与 `saveable` 持久保留；风速按 0.8 列宽 autoFit 避免 200% 字号列间粘连；4 列（200% 字号）/ 5 列 / 7 列（宽屏）自适应；曲线与温度的 K 值计算统一。
- **过程摘要**：发丝线 + Kicker / CardTitle / Caption，无卡片容器。
- **当前观测**：编辑式 2×2（内容宽 ≥540dp，约窗口 600dp 起 4 列），每格发丝线 + 标题 / 数值 / 说明 / 仪表，最小高 148dp；说明支持显式换行（湿度与风分两行）并按行 `fitSp` 到 7sp 下限、最多 2 行，200% 字号不出现孤字截断；特殊对象四槽降级保留。
- **生活建议**：去掉卡片与内嵌瓦片，3 列（约窗口 600dp 起 6 列）图标 + 标签直接落在画布，按实测列宽 autoFit 标签、温度可两行，最多 2 行。
- **预警**：卡片改无圆角内联 banner（3dp 级别条 + 容器底色，去掉无意义太阳图标）；详情 Sheet 统一左对齐头与 20dp 边距。
- **Sheet 壳**：`XinghouSheet` 从系统 Dialog 改为页面根 Box 内联覆盖，解决 Dialog 窗口高度受限导致的下半裁切；高度随内容自适应、`heightFraction` 为上限；新增 `XinghouSheetHeader`（52dp 左对齐标题 + 48dp 关闭热区）；`HomeScreen` 加 `BackHandler` 关 Sheet；`LifeAdviceSheet` 改发丝分隔三列、`FifteenDaySheet` 内容自适应高度 + 今日高亮带安全内边距（高亮内缩 2dp、文字列内边距 6dp）+ 夜间描述去重前缀 + Canvas 风向箭头 + 风速宽度扣除箭头与安全余量 + 4/5/7 列。
- **管理 / 添加 / 设置**：管理页去掉重复的“已添加目的地”行与卡片定位图标，统一 16dp 顶部与 12dp 间距；添加页删除缩略图、添加/对勾图标、第二行星球与天气、自动聚焦键盘，仅用 `accentFunctional` 16% 填充 + 85% 描边 + SemiBold 高亮表示已添加，改为 `GridCells.Adaptive(120.dp)`（320dp 为 2 列），名称最多 4 行完整换行；设置页改无卡片分组（`GroupLabel` + 发丝线），32% / 68% 分栏，首组改名“数据来源”消除与页标题重复。
- **自适应**：解锁 Manifest 竖屏锁定；横屏 Hero 32% 且最低 176dp + 状态栏、主温度上限 64sp；Dock 最大宽 420dp 居中；平板/横屏 24h 7 列、仪表 4 列、建议 6 列；内容最大宽 720dp 居中。
- **场景依赖**：`core:scene` 接入 `com.google.android.filament:filament-android:1.69.5`（联网拉取）并加入 `FilamentProbeView` 最小探针（Engine / Renderer / Scene / View / Camera / SwapChain / Choreographer），`FilamentSceneRenderer.available` 仍为 false，默认走 AGSL 自动回退；APK 体积约 28.9MB。
- **守卫**：`audit_v10` 132 项、`audit_deep` 107 项、`audit_metrics` 10 项、`audit_contrast` 14 项、`audit_data_depth --strict` 9 项全部与 v3.1 token / 新结构同步并通过。

### 14.3 v3.1 截图矩阵

见 [docs/screenshots/README.md](../../screenshots/README.md) 的 `v3_final/`：首页首屏与两段滚动、15 日（含横滑）、生活建议、设置、管理、添加、320dp 三屏、200% 五屏、平板两屏、真实横屏、预警条首页、月球特殊天体。

### 14.4 多轮交叉审计记录

- **第 1 轮（实现自审 + 守卫）**：发现并修复以下问题：3 日 / 24h / 15 日轨道与曲线混用 K/C 导致区间错位；`XinghouSheet` Inline 化后底部控制区重叠；吸顶栏背景未覆盖状态栏；200% 字号风速列间粘连、仪表说明孤字截断、添加长名称 maxLines=2 截断、15 日风速在 200% 折行；横屏主温度被状态行遮挡；添加页 `maxLines` 与文末“数据说明”重复；`BackHandler` 缺失。每项修复后重跑守卫并重新采集对应截图。
- **第 2 轮（独立只读审查）**：覆盖 Home / Sheet / 生活建议 / 添加 / 管理 / 设置 / tokens / 文档一致性。发现并修复：Sheet 标题固定 52dp 在 200% 下会裁切（改 `heightIn(min)`）；320dp compact 3 日温度列 36dp + 9sp 下限不足（加宽到 40dp、下限 5.5sp）；生活建议 96dp 硬编码宽度高估（改 `BoxWithConstraints` 实测列宽，温度允许两行）；管理卡 112dp 固定高与标题单行截断（按 fontScale 放大至 1.65×、标题按两倍可用宽 autoFit 两行、区间 autoFit、计数允许换行）；添加页长名称 4 行上限不足（改 6 行）；特殊对象仪表说明单行裁切（改最多 2 行、下限 7sp）；“另有 N 条”无对应入口（删除）；预警正文/行动建议与生活建议正文的 `maxLines` 截断（移除）；15 日无差异夜间返回空串导致重复渲染（修正判定）；横屏主温度被状态行遮挡（176dp + 状态栏 + 64sp 上限）；吸顶背景不覆盖状态栏；BackHandler 补回；Filament 状态与文档一致性。
- **第 3 轮（终审，只读 subagent + 全量守卫）**：复跑 `audit_v10` 132/132、`audit_deep` 107/107、`audit_metrics` 10/10、`audit_contrast` 14/14、`audit_data_depth --strict` 9/9、`:app:assembleDebug` 与 `:core:domain:test` 成功；剩余问题收敛：320dp + 200% 组合下 Hero 标题/状态行与 3 日温度更低 autoFit 下限、管理页标题/计数与添加页 6 行换行、文档阈值措辞与 `docs/10` Filament 状态同步；确认添加页无图标、无第二行、已添加高亮与 15 日今日高亮无重叠。

### 14.5 通知与小组件排期

已写入 [docs/03](../../03_动态天空与主题规范.md) 第 8 节：系统通知 N1（仅用户开启时请求 Android 13+ 通知权限、按预警级别分渠道、AlertEngine + WorkManager 本地触发、零网络零 INTERNET 权限）；桌面小组件 N2（Jetpack Glance 2×2 / 4×2、读取选中目的地与缓存快照、深色观测台排版、`tnum`、200% 字号验收）。两项均排在 v3.1 视觉稳定之后，不改变离线零权限定位。

