# 星候视觉语言 v3「观测台 Observatory」与 UI / 代码 / 架构重构设计

- 日期：2026-12-24
- 基线：`HEAD 22a3c93`（`docs: 回填视觉/UI/3D 重构设计、方案 A/B/C 调研与下一工作流交接`；工作区干净，未 push）
- 状态：待评审 / 待实施（本轮只产出设计文档，不改动业务代码）
- 范围：彻底脱离小米天气 UI 风格与现有「半透明玻璃浮卡」范式，建立星候自有的视觉语言、组件体系、页面信息架构、动效与触感规范、数据模型接口、模块与代码架构重构方案及分阶段落地路径。
- 与旧文档的关系：
  - 本文件**取代** [`2026-12-24-visual-ui-3d-refactor-design.md`](2026-12-24-visual-ui-3d-refactor-design.md) 第 5 节中以「深色沉浸 + 半透明玻璃卡片」为主体的视觉方向与页面规格；
  - **保留**该文档第 6 节之后的 `:core:scene` 抽象、Filament 主渲染 + AGSL/GLES 回退、性能预算与 3D 场景分期方向，并在第 5.7 节重新对齐边界与验收；
  - 保留 [docs/14](../14_v10_全量交叉审计与下一步待办.md) 第 2 节、第 9 节已拍板的口径：完全离线、零权限、不做站体、主温度即参考层本征温度、°C/°F/K 三态与科学计数、特殊对象与普通地点统一上限 10、界面文案不出现模拟/模型等破坏沉浸感词汇。
- 参考图归档：`docs/ui_reference/round_20261224/`（本轮 9 张 497×1080 截图，见第 1.1 节）。

---

## 1. 输入与现状审计

### 1.1 本轮 9 张参考截图的分组解读

| 文件 | 画面内容 | 归类与可借鉴点 | 需避免 |
|---|---|---|---|
| `01_current_venus_cards.jpg` | 金星 麦克斯韦山脉：棕色渐变背景、3 日卡、24 小时卡、2×2 详情卡、底部三件套 | **当前星候**。信息结构已具备 3 日 / 24h / 详情四格 / Dock 的基本骨架 | 卡片为低对比半透明棕色，层次弱；数字与说明层级不明显；24h 卡底部被 Dock 挡 |
| `02_reference_shenzhen_home.jpg` | 深圳：深靛蓝渐变、悬浮 3 日卡、逐时卡（时间 / 曲线 / 温度 / 图标 / 风速）、降水预报卡、紫外线与湿度卡 | **参考应用**。逐时卡把风速作为第五行信息；空气胶囊与主屏留白克制；模块按「决策顺序」排列 | 参考应用仍以多层半透明玻璃卡为主，与旧星候同质化；降水雷达小图依赖在线数据，当前离线零权限不适用 |
| `03_reference_15day_dark.jpg` | 15 日深色：5 列、今日高亮胶囊、温度曲线与点、风速行 | **参考应用**。列高与曲线带占比紧凑，今日列用独立圆角面板强调 | 每列信息密度偏高时 320dp / 200% 字体会挤压；高亮胶囊与卡片同为半透明叠层 |
| `04_reference_15day_light.jpg` | 15 日浅色：昨天 / 今天 / 明天 / 周六 / 周日，双曲线（高低温）、AQI 胶囊、夜间图标、风速 | **参考应用**。「昨天」弱化列让时间有方向感；高温 / 低温用两条线分开读；AQI 只用小胶囊表达 | 浅色参考只作信息结构参考，星候不默认引入浅色主题（见待确认 Q2） |
| `05_current_venus_hero.jpg` | 金星首屏：标题 + 地表温度副行、超大 377°、条件与高低温、能见度胶囊、3 日卡、24h 卡被 Dock 截断 | **当前星候**。主温度作为版面锚点有效；副行口径必须保留 | Hero 高度 48% 过大，3 日卡与 24h 卡首屏关系失衡；温度、状态、胶囊之间节奏松散；背景像一层模糊色块 |
| `06_reference_shenzhen_hero.jpg` | 深圳首屏：20°、晴、高低温、空气良 52 胶囊、3 日卡、逐时卡与 Dock 重叠 | **参考应用**。Hero 压缩到约 40–42% 屏高，信息重心上移；空气胶囊只占一行 | 3 日卡与 24h 卡之间缺少呼吸空间；玻璃卡在亮背景下对比不足 |
| `07_current_venus_detail_advice.jpg` | 金星详情：2×2 详情卡、3×2 生活建议、数据说明、Dock | **当前星候**。详情四格与生活建议 3×2 的信息分组正确 | 详情四格是「标题 + 大数字 + 一条无意义细条」，缺少仪表可视化；生活建议瓦片为同色方块，缺少个性；纵向间距过松 |
| `08_reference_baoan_instruments.jpg` | 宝安：2×2 仪表卡（风罗盘、日出弧线、气压表盘、舒适度条）+ 3×2 生活建议 + 底部署名 + Dock | **参考应用**。详情卡从「数字卡」升级为「仪表卡」是当前星候最需要吸收的一点；生活建议图标 + 短标签的网格易扫读 | 玻璃卡面与背景融合导致数字对比不稳；表盘装饰精度与数据精度不匹配时会造成误解 |
| `09_reference_guangzhou_alert.jpg` | 广州：云层背景、寒冷黄色预警卡（标题 / 更新时间 / 正文 / 警告三角）、3 日卡、Dock | **参考应用**。预警卡位于 Hero 与 3 日卡之间，标题 / 时间 / 正文 / 图标层级清晰；级别用图标 + 文字而非仅颜色 | 预警正文直接露出官方气象台署名与长段公文；星候统一使用产品内「星候预警」口径 |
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
| `core/domain/.../climate/ClimateEngine.kt` / `SpecialWeatherEngine.kt` | 808 / 415 | 25 点小时 + 15 日预报、昼夜相位、特殊对象三类预报已具备；尚无 `WeatherAlert`、逐时风速、日均 AQI 等前端新组件所需字段 |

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
- 字体选择：MiSans 已宣布面向全社会免费商用（[MiSans 官方](https://hyperos.mi.com/font/about)）；HarmonyOS Sans 为华为系统字体并强调屏幕可读性（[华为开发者文档](https://developer.huawei.com/consumer/cn/doc/doccenter-ux-design/font-0000001828772001)）；Noto Sans SC / 思源黑体为免费商用开源字体（[字体授权汇总](https://terryl.in/zh-cn/blog/free-commercial-fonts)）。本设计不在首期打包第三方字体，理由：包体增量、授权登记、跨设备字形一致性风险；改用系统字体 + 字重 / 字距 / 数字特性建立排版体系，若评审认为品牌辨识不足再评估内置 OFL 字体（见待确认 Q3）。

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
| 在线降水雷达小图、真实气象台预警原文、联网 AQI | 违背完全离线、零权限与不伪造数据；可改为本地「过程卡」与「星候预警」 |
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

**字体选择**：首期使用系统字体（中文回退到设备默认无衬线、拉丁用系统字体），通过字重、字距、行高与 OpenType 数字特性建立层级；不打包第三方字体。后续如评审确认需要品牌字体，再评估 Noto Sans SC / 思源黑体（OFL）按字符子集打包并登记授权。

**统一数字样式**：所有动态数字使用 `fontFeatureSettings = "tnum", "lnum"`（等宽 + 等高）；数字右侧单位以 `0.42×` 字号呈现、与数字基线对齐；温度负号统一 U+2212。

| 角色 | 字号 / 行高（基准 393dp） | 字重 | 字距 | 用途与规则 |
|---|---|---|---|---|
| `DisplayTemp` | 104sp / 100sp；320dp 84–96sp；可用宽度内自适应 | Light (300) | -2% | Hero 主温度；唯一超大字，不随 200% 字体无界放大，超出宽度时向下取 84–104sp 拟合，不低于 64sp |
| `TempUnit` | 0.36–0.40 × DisplayTemp | Light (300) | 0 | 温度单位 ° / °C / °F / K |
| `PageTitle` | 24sp / 30sp | Medium (500) | -1% | 页面标题、Hero 地名 |
| `SheetTitle` | 20sp / 26sp | Medium (500) | 0 | Sheet 标题 |
| `Kicker` | 12sp / 16sp | SemiBold (600) | +6% | 编号式小节标，如 `01 当前观测`；中文不使用全大写伪装，靠编号与字距区分 |
| `CardTitle` | 16sp / 22sp | Medium (500) | 0 | 卡片标题、3 日卡「今天」 |
| `Body` | 15sp / 22sp | Regular (400) | 0 | 正文、建议正文 |
| `Condition` | 14sp / 20sp | Regular (400) | 0 | 天气现象、3 日卡条件列 |
| `Caption` | 12sp / 16sp | Regular (400) | 0 | 时间、日期、说明、风 |
| `Micro` | 11sp / 14sp | Medium (500) | +2% | 单位、来源、徽标；全局最小字号 |
| `Metric` | 30sp / 34sp | Light (300) | 0 | 详情仪表主值；等宽数字 |
| `NumericS` | 14sp / 18sp | Regular (400) | 0 | 24h、15 日数值；等宽数字 |
| `Button` | 14sp / 20sp | Medium (500) | 0 | 按钮与胶囊操作 |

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

---

## 4. 信息架构与页面设计

### 4.1 首页（Home）结构与比例

目标（393dp×840dp 可视内容区，1080×2340 为参考分辨率）：

| 区块 | 高度 / 位置 | 内容 | 备注 |
|---|---|---|---|
| 状态栏 | 系统 | — | edge-to-edge，Hero 场景延伸至状态栏下 |
| 顶栏 / 吸顶标题 | 56dp，滚动后出现 | 地点名 + 返回 / 更多 | 吸顶时用控制层毛玻璃 + 场景色微弱混合；标题 autoFit |
| Hero | 40% 屏高（约 336dp），Compact 36% | 地名 24sp、口径副行 12sp、主温度 104sp、条件 + 高低温 14sp、环境胶囊 32dp | 场景底；文字 24dp 左边距；底部 20% 连续衰减至 canvas |
| 预警卡（条件显示） | 最小 96dp | 级别条 / 图标、标题 16sp、更新时间 12sp、正文 14sp 最多 3 行、来源「星候预警」 | 位于 Hero 与 3 日卡之间；无预警时不占位 |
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

- 布局（自上而下）：地名 + 下拉箭头（24/30，点击进入管理）→ 口径副行（12sp，如「地表温度」「光球」「观测参考层」）→ 主温度（104sp Light，含单位）→ 状态行（条件 + 最高 / 最低，如「晴 最高 25° 最低 15°」；单值恒温对象显示单值）→ 环境胶囊（如「能见度 约 2 km」「空气 良 52」，32dp 高）。
- 主温度区域使用 `autoFit`：在可用宽度内从 104sp 向下拟合到最低 64sp；`fontScale` 200% 时优先保证完整显示，而不是硬截断。
- 背景视差：`far` 层 0.10×、`mid` 0.18×、`near` 0.28×；前景云 / 尘透明度 0.10–0.24，只围绕文字区边缘，不覆盖主数字。
- 横滑切换：跟手拖动；前景位移 = 拖动距离，背景 0.35× 视差；阈值 25% 屏宽或 800dp/s；未过阈值弹簧回弹；页面数为 1 时橡皮筋阻尼。
- 传感器：`Rotation Vector` 低通滤波（alpha 0.12），映射到 `graphicsLayer` 平移 ±6dp 与缩放 1.02；关闭动效或后台时归零。

### 4.3 预警卡规格

**数据模型（建议，新增 `:core:model`）**

```kotlin
enum class AlertSeverity { INFO, NOTICE, WARN, SEVERE } // 对应蓝 / 黄 / 橙 / 红

data class WeatherAlert(
    val id: String,
    val title: String,            // 如：寒冷黄色预警 / 沙尘暴橙色预警
    val severity: AlertSeverity,
    val updatedText: String,      // 如：5 小时前更新
    val onsetText: String?,       // 如：预计 2 小时后影响
    val probabilityText: String?, // 如：概率 65%
    val durationText: String?,    // 如：预计持续 6 小时
    val body: String,             // 2–3 行摘要
    val action: String?,          // 如：减少外出，注意防风
    val source: String = "星候预警",
)
```

**视觉与布局**

- 卡高最小 96dp；左侧 3dp 级别色条，级别图标（三角感叹号，24dp）在标题行右侧；标题 16sp Medium，更新 / 提前量 / 概率用 Caption 12sp 排在一行，可换行不可截断；正文 14sp 最多 3 行超出省略；行动建议独立一行 13sp Medium；底部署名「星候预警」Micro 11sp。
- 级别编码：颜色 + 级别文字 + 图标三重编码，色盲可辨；`INFO` 蓝、`NOTICE` 黄、`WARN` 橙、`SEVERE` 红，背景使用对应颜色 12–14% alpha 容器。
- 交互：整卡可按压（缩放 0.98 + 叠层），点击展开完整预警详情（复用统一 Sheet）；展开后显示影响范围、行动建议与有效期。
- 文案规则：不使用「模拟」「模型」「离线模型」「系统」「机制」等破坏沉浸感或暴露实现的词；统一「星候预警」「更新于 …」「预计 … 后影响」「概率 …%」；不伪造官方气象台署名。示例：
  - 火星：`沙尘暴橙色预警 — 预计 2–4 小时后影响 — 概率 65% — 能见度可能降至约 5 km 以下 — 行动建议：减少外出，注意护目与呼吸防护`
  - 土卫六：`甲烷雨提醒 — 预计 1 小时后影响 — 低洼湖岸湿滑 — 行动建议：放慢步幅，避开积水湖岸`
  - 地球：`寒冷黄色预警 — 预计 3 小时后影响 — 最低气温将下降 8° — 行动建议：添衣保暖，减少夜间外出`
- 无预警时卡片完全不渲染，避免空状态占位。

### 4.4 3 日卡与 24 小时卡

**3 日卡**

- 3 行，每行 40dp：`今天 / 明天 / 周X`（15sp Medium，左对齐，宽度 44dp）→ 条件（14sp，列宽 64dp 居中，允许两行或缩字，不得裁切）→ 天气图标（24dp）→ 低温（NumericS 右对齐 44dp）→ 区间轨（高 4dp，圆角 2dp，渐变 `Temp-Cold→Temp-Hot`）→ 高温（NumericS 右对齐 44dp）。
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
- 特殊对象（黑洞、超新星、磁星）的仪表采用「概率带 / 活动等级」替代不存在的物理量；不得为了填满四格而编造数据，缺数据时卡片降级为双格或文字卡。
- 每个仪表 Canvas 必须暴露 `contentDescription`（如「气压 1012 hPa，位于低压侧」），文本标签用组合层 Text 而非 Canvas 绘制，确保可缩放与无障碍。

### 4.6 生活建议

- 卡片标题 `04 生活建议`；3×2 网格，瓦片高 88dp、圆角 12dp、`plateRaised` 底；图标 28dp + 标签 14sp；瓦片间 8dp。
- 点击瓦片展开生活建议 Sheet：头部显示当前天气与高低温；下方三段按日生成（今天 / 明天 / 后天）的差异化建议；正文左内边距 24dp（保留 D2 口径），三日期卡片 16dp 内边距；可纵向滚动；底部保留数据说明入口。
- 生活 / 旅行口吻延续 B3 口径，禁词表继续生效；特殊对象使用「防护 / 观景窗口 / 温控穿搭 / 行程留意」等措辞。
- 图标语义与颜色：首页生活建议图标统一 `inkSecondary`，不逐项上色；仅在瓦片选中 / 按压时使用 `accentFunctional`。

### 4.7 15 日 Sheet

- Sheet 高度 94% 屏高，顶部 28dp 圆角，`Basalt` 不透明底，状态栏区域同色填充。
- 标题「15 日天气预报」20sp 居中，右上 48dp 热区关闭按钮；下方可纵向滚动。
- 预报卡片高度约占屏高 60–62%（393dp 下约 490–510dp；320dp 与 200% 字体时允许增高并内部滚动）；卡片 `plate` 底、圆角 20dp。
- 列结构（5 列 + 右侧半列提示）：昨天（弱化，透明度约 60%，需数据层补前一日）→ 今天（高亮胶囊：`PlateInset` + 1dp `Aurora` 30% 描边）→ 后续日期。
- 每列自上而下：星期 / 日期（Caption）→ 天气图标（28dp）→ 条件（Caption，可两行）→ 高温（NumericS）→ 高温曲线（实线）→ 低温曲线（虚线或低透明度）→ 低温（NumericS）→ 夜间图标 / 条件 → AQI 胶囊（仅地球且数据可用）→ 风向 + 风速（Micro，使用带杆箭头图标）。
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
- 行高 48dp 以上；左标签 15sp、右值 13sp `inkSecondary`，修正旧版 label 大于 value 的层级倒置；分组标题使用 Kicker。
- 素材署名逐条来自 `assets/offline/scenes/manifest.json` 与 `data/sources_manifest.csv`，由脚本生成，不手写；与离线事实一致，不出现 Open-Meteo 等不符署名。

### 4.10 Dock 与全局导航

- Dock 作为控制层：底 `ControlSurface`（`Basalt` 78% + 24dp 模糊），左圆钮 52dp（管理），中胶囊 44dp（圆点 + 当前页码语义），右圆钮 52dp（添加）。
- 圆点窗口 7 个；当前点宽 18dp + `Aurora`，其余 6dp + `inkTertiary`；切换用弹簧（damping 0.82 / stiffness medium-low）；拖动 Hero 时圆点与页面进度联动。
- 触控目标 ≥48dp；Dock 与系统导航条保持 12dp 间距；三键导航下额外加 `navigationBarsPadding`。
- 预测性返回：管理页左滑返回时首页按手势进度缩放 / 位移预览，取消时弹簧恢复。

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

:core:model      纯 Kotlin：CelestialBody、ClimateSpec、Forecast*、WeatherAlert、LightingState、SceneThemeSpec、TemperatureUnit
:core:domain     纯 Kotlin：ClimateEngine、SpecialWeatherEngine、AstronomyEngine、AlertEngine、SceneThemeResolver、
                 AdviceEngine、DestinationSearch、SavedDestinations、TemperatureFormatter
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
- `core:designsystem` 只依赖 `core:model`（仅颜色规格、枚举）；不依赖 `core:domain` 或 `core:data`。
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
)
```

- `HomeScreen` 只负责 Scaffold、滚动、页面切换、Dock、Sheet 状态；各 Section 接收不可变 `UiModel` 与回调，便于预览与测试。
- `HomeViewModel` 聚合 `ObserveSelectedBodyUseCase`、`ObserveBodiesUseCase`、`ObserveForecastUseCase`、`ObserveAlertsUseCase`、`ObserveAdviceUseCase`；可见性 / 暂停状态通过 `Lifecycle` 事件驱动场景暂停。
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
| `ForecastDay` | `yesterday: DayActual?`（前一日结果）、`aqi: Int?`、`nightGlyph: WeatherGlyphKind?`、`wind: WindInfo?` | 前一日可由引擎向前推一天生成；AQI 仅地球且需离线数据源口径，暂缺时不渲染胶囊 | 15 日 Sheet |
| `HourlyPoint` | `windSpeedMps: Float?`、`windDirectionDeg: Int?` | `ClimateEngine` / `SpecialWeatherEngine` 补逐时风场（可复用现有静态风参数 + 周期变化） | 24h 卡风速行、15 日风速行 |
| `WeatherAlert` | 见 4.3 | 新增 `AlertEngine`：按 `body`、`condition`、`dustLevel`、温度、风速、能见度、`solarElevationDeg` 生成；特殊对象按确定性周期 / 概率 / 预警三类生成 | 首页预警卡、通知式提示（首期不做系统通知） |
| `LightingState` | 见 5.3 | `AstronomyEngine` + 引擎输出 | 主题、场景、预警 |
| `SceneThemeSpec` | 见 5.3 | `SceneThemeResolver` | `XinghouTheme`、场景参数 |
| `ForecastKind` / `confidence` | `DETERMINISTIC` / `PROBABILITY` / `ALERT` + 置信度文本 | 特殊对象预报已有三类，补齐结构化字段 | 特殊对象卡片与过程卡 |

约束：新增字段必须有 `null` 兜底；任何缺失数据不得用编造值填充，UI 降级为不显示该行或显示「—」。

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
    val accentArgb: Long,
    val alertIntensity: Float,
    val daylight: Float,
)

enum class SceneQuality { HIGH, MEDIUM, LOW, STATIC }
```

- `AgslSceneRenderer`：把现有 `ShaderScene` / `WeatherScene` 迁入 `:core:scene`，作为 API 33+ 默认与 Filament 回退。
- `FilamentSceneRenderer`：Phase R5 做最小原型（天空穹顶 + 云层片 + 地表网格 + 相机 + tilt）；仅在单独模块引入 `filament-android`，先量测体积与帧率，再决定默认开启或仅高档位启用。
- `SceneHost`：Compose `AndroidView` 封装；管理 `SurfaceView` / `TextureView` 选择、生命周期、`pause/resume` 与首帧解码。
- 质量降级：`HIGH`（3D + 多层云）/ `MEDIUM`（AGSL 单 pass + 程序化云）/ `LOW`（预生成静态图 + 轻粒子）/ `STATIC`（静态图，无循环）；依据 `ActivityManager.isLowRamDevice`、`SceneQuality` 预设与帧率监测自动切换。
- 性能预算：中端 60fps；低端降级后 ≥30–45fps；单场景 GPU pass ≤2；首帧 ≤300ms（缓存命中）；APK 增量在原型阶段锁定并写入文档。

### 5.8 测试与守卫

| 守卫 / 测试 | 内容 | 阶段 |
|---|---|---|
| 现有脚本 | `audit_v10.py`、`audit_deep.py`、`backtest_offline.py`、`verify_mars24.py`、`:core:domain:test`、`:app:assembleDebug` 全部保持通过 | 每批 |
| `audit_contrast.py` | 语义色组合 WCAG 对比度（正文 ≥4.5:1、大号 ≥3:1、图形 ≥3:1）；不达标失败 | R0 |
| token lint | 禁止裸色 / 裸 sp / 旧 `GlassCard` / 旧 `XinghouTokens` 字段；检查 `designsystem` 单样式实现 | R1 |
| `audit_metrics.py` | 像素测量当前截图与目标比例（Hero 高度、3 日卡起点、24h 可见性、Sheet 高度、卡片间距） | R0 |
| 截图基线测试 | Roborazzi / Paparazzi 或模拟器脚本，覆盖 393dp / 320dp / 200% 的首页、滚动吸顶、15 日、生活建议、管理页、添加页、设置、特殊对象、预警态 | R2–R4 |
| Compose UI 测试 | 预警卡显示 / 隐藏、上限 10 禁用、左滑删除、Sheet 进出场卸载、减少动画行为、单位切换无残留 | R2–R4 |
| 性能测试 | Macrobenchmark 或帧率采样：首屏、滚动、Hero 动画、Sheet 打开时场景暂停；低端质量档位帧率 | R5 |
| 文案守卫 | 禁词表扩展（模拟 / 模型 / 离线模型 / 系统 / 机制 / 规则 / 电脑 / AI / NPC 等）；星候预警口径；单位 °C/°F/K 无残留 | 每批 |
| 单元测试 | `AlertEngine`、`SceneThemeResolver`、`ForecastDay` 前一日、小时风速 | R2 / R5 |

### 5.9 分阶段迁移（每批可回滚、必须提交）

| 阶段 | 内容 | 验收 | 风险与回退 |
|---|---|---|---|
| R0 基准与守卫 | 归档参考图（已完成）；编写 `audit_metrics.py`、`audit_contrast.py`；采集当前 APK 模拟器截图（393dp / 320dp / 200%）；建立截图对比流程 | 输出基线报告；不改业务代码 | 无行为变化 |
| R1 token 与主题层 | 新建三层 token、`TypeScale`、`MotionTokens`、`ShapeTokens`；`SceneThemeSpec` + `SceneThemeResolver`；`XinghouTheme` 切换；保留旧组件但改为读新 token；新增 `Plate` / `StateLayer` / `DataNumber` 基础组件与 lint | 全量静态守卫通过；对比判断视觉为「同结构新皮肤」；无障碍对比达标 | 新 token 不对可回退到旧对象；删除旧 token 的提交单独拆分 |
| R2 首页重构 | 拆分 `HomeScreen`；Hero 40%；Plate 替换玻璃；Kicker；仪表 2×2；24h 风速行与吸附；预警卡（若数据模型已就绪）；3 日卡新规格；Dock 规范；场景暂停联动 | 393dp / 320dp / 200% 截图对照无重叠截断；首屏 24h 卡标题 / 时间 / 曲线可见；与目标比例误差 ≤2% | 每 Section 可单独回退；旧组件删除放最后一批 |
| R3 Sheet 与生活建议 | `XinghouSheet` 统一壳；迁移 15 日与生活建议；15 日高度 60–62%、昨天列、双曲线、AQI 胶囊（有数据时）；关闭动画完整；生活建议三日完整生成 | 200% 字体可滚动不重叠；退出动画可见；打开时 Hero 暂停 | 旧 Sheet 保留到新 Sheet 验收通过后再删 |
| R4 管理 / 添加 / 设置 / 转场 | 拆分 `LocationsScreen`；观测片卡片 + 预烘焙缩略图；左滑删除 + 撤销；搜索与上限；设置页分组层级；预测性返回与共享容器变形 | 320dp 名称完整；滑删手感阈值正确；恢复默认确认；计数与上限正确 | 转场可先 fade 回退 |
| R5 场景引擎 | 新建 `:core:scene`；迁移 AGSL；Filament 最小原型与体积 / 帧率 / 首帧量测；质量档位与降级；`LightingState` 连续驱动主题与场景 | 场景无灰蓝色块、无 pow 风险、无周期跳变；低端 ≥30–45fps；APK 增量记录 | Filament 失败自动回退 AGSL；原型独立提交 |

每批完成后运行第 5.8 节全部守卫并提交（不 push）；跨批同步更新 `docs/14`、`README.md`、`docs/03`、`docs/10` 与 `docs/screenshots/README.md`。

---

## 6. 验收标准

### 6.1 视觉

- 首屏 3 日卡起步于屏高 42–45%（393dp）；Hero 40%（Compact 36%）；24h 卡标题、时间、曲线首屏可见且不被 Dock 压住。
- 内容卡片为不透明观测片；任意场景下正文对比度 ≥4.5:1、大号数字 ≥3:1；无「卡片随背景糊成一片」。
- 详情四格呈现仪表（弧线 / 刻度 / 罗盘 / 区间），不存在旧的无意义细条。
- 预警卡按级别（蓝 / 黄 / 橙 / 红）展示标题、更新时间、正文、行动建议与「星候预警」署名，无模拟 / 模型文案。
- 15 日 Sheet 高 94%、卡片占屏 60–62%、昨天列弱化、今日高亮胶囊、双曲线与标签不重叠。
- 字体层级仅使用 `TypeScale` 角色；全屏最少 5 级；数字全部等宽；无同类项字号不一致。

### 6.2 自适应与无障碍

- 393dp / 360dp / 320dp × 字体 100% / 150% / 200% 全页面无裁切、无重叠、无异常省略；关键内容可滚动到达。
- 所有可点击目标 ≥48dp；Canvas 文本有组合层文本或 `contentDescription`；预警不仅靠颜色；`LocalMotionEnabled=false` 时保留静态反馈。
- 预测性返回、三键导航与手势导航、edge-to-edge 正常；TalkBack 可读出温度、天气、预警、仪表与操作结果。

### 6.3 性能与兼容

- 中端模拟器 / 设备 60fps 目标；低端降级后 ≥30–45fps；打开 Sheet 与后台时场景停帧。
- 场景单 pass ≤2；不每帧重建 `RuntimeShader`；管理页无逐卡实时 shader。
- Filament 初始化失败或 GPU 不支持时自动回退 AGSL / 静态图，不黑屏不崩溃。
- APK 体积增量记录在案；首期不打包第三方字体。

### 6.4 架构与工程

- `HomeScreen.kt` / `LocationsScreen.kt` 拆分达标；`GlassCard` 与旧 `XinghouTokens` 删除；不存在一套样式两处实现。
- `core:domain` 仍为纯 Kotlin，不引入 Compose 类型；`core:scene` 与 UI 通过 `SceneRenderer` 解耦。
- 现有全部脚本与单测通过；新增对比度、token lint、指标、截图基线守卫通过；每批提交独立、工作区干净、不 push。

---

## 7. 风险与回退

| 风险 | 缓解 |
|---|---|
| 大规模重构引入旧 BUG 回归 | 分 R0–R5 批提交，每批全量守卫 + 截图；组件替换先在测试预览，再删旧实现 |
| 观测片视觉过于「平」，缺少层次 | 用表面明度阶梯（Void → Obsidian → Basalt → Slate）+ 1px 高光 + 发丝线 + 方块节奏制造层次；每轮截图对照再微调 |
| 去除玻璃后品牌辨识度下降 | 以「观测窗 + 观测片 + 仪表 + 编号 Kicker + 观测角标」建立识别系统；不依靠材质堆叠 |
| 字体方案在 200% 与 320dp 下仍溢出 | `TypeScale` 每角色带 min/max 与自适应；固定最小高度；整页滚动；截图矩阵验收 |
| 仪表需要的数据缺失 | 数据允许 `null`，UI 降级为双格或文字；不伪造数值；优先用已具备的日照、气压、能见度、辐射、风速 |
| Filament 体积或帧率不达标 | 原型阶段量测；仅高档位启用，默认 AGSL；低端走静态图；保留全部降级路径 |
| 预警文案触碰禁词或伪造署名 | 统一「星候预警」模板与禁词守卫；文案进入 B3 禁词扫描；所有规则由 `AlertEngine` 生成，不在 UI 硬编码 |
| 分阶段期间双轨 token 维护成本 | R1 内先用适配层，R2 结束前删除旧 token；每批清理遗留代码不跨批累积 |

---

## 8. 待确认事项

1. **视觉语言方向是否采用「观测台 Observatory」**：以中性深空基底 + 天体矿物色微调 + 单一功能强调色 Aurora + 编辑式大写 / 编号排版 + 仪表化详情为核心。若希望对比备选方向（如「历书 Almanac」浅色纸感为主，或「深空信号 Deep-Space Signal」更高对比霓虹），请指出，我可另出一版并排方案。
2. **是否只做深色主题**：参考图中有浅色 15 日版本，但星候定位为深空观测；建议首版只做深色，不设浅色切换，是否需要保留浅色扩展位？
3. **字体方案**：首版采用「系统字体 + 排版体系」，不打包第三方字体、不增加 APK 体积；是否接受？若要求品牌字体，建议 Noto Sans SC / 思源黑体（OFL）子集，需额外评估包体与授权登记。
4. **预警是否本轮纳入**：`WeatherAlert` 模型与 `AlertEngine` 会让首页增加预警卡并丰富信息，但需要新增规则与文案审核；是否按「地球气象灾害语义 + 其他天体地点情境语义」在 R2 同步落地？
5. **详情仪表依赖数据**：逐时风速、AQI、前一日预报、气压 / 风场等字段部分缺失；是否接受「有数据才展示，缺数据降级」的渐进策略？AQI 是否只对地球提供、其他天体不显示？
6. **3D 场景引擎路线**：沿用旧设计「Filament 为主、AGSL/GLES 回退」，但先做 R5 原型量测后锁定版本与 ABI 裁剪；是否同意不先写死 Filament 版本？
7. **测试矩阵**：默认 393dp + 360dp + 320dp + 200% 字体 + 三键 / 手势导航；是否需要增加平板 / 横屏 / 折叠屏？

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

---

## 10. 变更记录

- 2026-12-24：初稿。基于 9 张参考图、当前代码审计与 20 余次联网检索，提出视觉语言 v3「观测台 Observatory」、三层 token 与组件 / 页面架构拆分、动效与触感规范、场景引擎边界与 R0–R5 迁移计划；本文件只做设计，未改动业务代码。
