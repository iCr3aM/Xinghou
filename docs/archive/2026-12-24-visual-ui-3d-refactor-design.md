# 视觉系统、天气预警与 3D 场景引擎重构设计方案

- 日期：2026-12-24
- 基线：`HEAD ef3aa2f`（未 push；工作区干净）
- 状态：待评审 / 待实施
- 适用工作流：下一轮视觉与渲染重构工作流
- 目标：以视觉与交互效果最佳化为第一优先级，重构 UI、场景渲染、天气预警与相关数据/架构。
- **视觉方向更新（2026-12-24）**：第 5 节「深色沉浸 + 半透明玻璃卡片」的视觉方向已被 [`2026-12-24-xinghou-visual-language-v3-design.md`](2026-12-24-xinghou-visual-language-v3-design.md)（星候「观测台 Observatory」视觉语言 v3）取代；第 6 节 `:core:scene` / Filament / 性能预算与分期方向继续有效，并按新文档第 5.7 节对齐。

---

## 1. 背景与实机审计结论

### 1.1 实机复核

在当前 HEAD 对应的 `app-debug.apk`（约 12.5MB）上执行：

1. `adb install -r app/build/outputs/apk/debug/app-debug.apk`
2. `pm clear com.xinghou.weather`
3. `am start -n com.xinghou.weather/.MainActivity`

实机现象：

- 冷启动后约 9s 仍停留在 Splash，约 15s 后才进入首页。
- 首页仍为大面积平缓渐变 + 实色卡片，视觉上非常接近“之前的感觉”。
- 当前截图（过程证据）：`.screenshots/audit_v2/02_home_after15s.png`。
- 这不是“安装包没更新”：最新 APK 已安装，仍无云层环绕、无天气预警卡、无更细腻的详情可视化、24 小时卡仍被 Dock 压住。

### 1.2 根因判断

上一轮（`a99a807` → `ef3aa2f`）主要完成了：

- ScenePlate 真实参考底图/许可登记；
- 基础 AGSL 程序化 shader 与 `uTilt` 视差参数；
- 若干 token 与局部布局修复。

但没有完成：

1. **视觉系统重构**：卡片仍是旧材质、旧层级、旧间距，Hero 高度与组合关系未按参考重做；
2. **完整大气渲染**：仍是低频 fBm 渐变，缺少多层体积云/尘/气体、前后景遮挡与光照层次；
3. **信息架构补全**：缺天气预警卡、降水/天气过程卡、逐时风速、15 日“昨天”列、AQI 行、详情可视化仪表；
4. **像素级参考落地**：参考截图的关键比例、标题/温度/胶囊位置、卡片高度、底部 Dock 与 24h 卡关系尚未逐项固化；
5. **全量自适应**：200% 字体首屏、320dp 折行、吸顶截断、详情卡字号等仍存在边界问题。

结论：需要一轮**视觉与渲染体系级重构**，而不是继续做局部补丁。

---

## 2. 用户决策记录（已确认）

1. **不做破坏沉浸感的文案**：界面中不出现“离线模型模拟预警”“模型生成”等字样。
2. **预警卡采用“相关地点的场景预警”**：
   - 地球：使用常见气象灾害语义（如寒冷、高温、暴雨、大风等）；
   - 其他天体：使用地点情境语义（如火星沙尘暴、金星硫酸云/高压、土卫六甲烷雨等）；
   - 统一以“风险提示”作为产品内发布方，避免伪造官方气象台。
3. **预警内容可丰富**：允许提前量、延后量、概率百分比、持续时间、影响范围、行动建议等字段。
4. **渲染路线**：采用方案 C 进行调研与落地；视觉效果最佳化为第一优先级。
5. **UI/UX 参考**：需要参考优秀天气 App、Android 官方规范与优秀设计师指南，允许详细 UI/代码/架构重构。
6. **方案留档**：方案 A / B / C 全部写入文档，不允许只停留在对话流。

---

## 3. 参考截图与竞品/规范调研

### 3.1 用户提供的参考截图

本轮提供 9 张 497×1080 截图，包含当前 App 与参考 App 的首页、15 日、详情、生活建议、天气预警页。关键参考点：

- 首页：大温度/标题/状态/胶囊/3 日卡/24h 卡组合更紧凑，场景背景有云层前后景；
- 24h 卡：时间、曲线、温度、图标、风速完整，卡片不被 Dock 压住；
- 15 日：卡片更高，含“昨天”弱化列、今日胶囊、AQI、风速、紧凑曲线；
- 详情：仪表化卡片（温度舒适条、风罗盘、日出弧线、气压仪表）；
- 生活建议：3×2 大瓦片、图标更大、底部署名区；
- 天气预警：玻璃预警卡位于 Hero 与 3 日卡之间，标题/更新时间/正文/警告图标层级明确；
- 云层：深色云团具有体积感，围在标题与温度周围，而不是单层浅雾。

### 3.2 优秀产品参考

- **Breezy Weather / Geometric Weather**：Jetpack Compose + Material 3 Expressive，强可视化（24h 曲线、空气质量、风、UV、降水、严重天气预警），强调可读性、单位与无障碍。  
  https://github.com/breezy-weather/breezy-weather
- **小米天气 / Apple Weather / iOS 16 天气**：天气背景随状态变化、模块化信息卡、降水/空气质量/风/能见度/气压可视化、降雨地图与预警；视觉克制、信息按决策组织。  
  https://post.smzdm.com/p/a03kwlq9  
  https://aiqicha.baidu.com/m/articledetail?id=10830056777
- **小米天气深色参考（用户截图）**：标题/温度靠上，云层包裹文字，3 日卡与 24h 卡紧凑衔接，Dock 为悬浮三件套。

### 3.3 Android / Material 3 / 可访问性规范

- **Material 3 Cards**：卡片有三种变体，强调用层级与内容分组，而非高阴影/重边框堆叠。  
  https://m3.material.io/components/cards/overview
- **Material 3 Text Resizing**：必须支持至少 200% 字体；文字与行高放大，容器需增大/重排/滚动，避免裁切、重叠、异常截断。  
  https://m3.material.io/foundations/writing/text-resizing
- **Material 3 Typography**：大号文字行高约 1.2×，正文约 1.5×；数字使用 tabular numbers 防跳位；正文对比度 4.5:1、大字 3:1。  
  https://m3.material.io/styles/typography/applying-type
- **Android Adaptive Layout**：按窗口宽度/高度分类（compact/medium/expanded），在窄屏与大字体下重排而不是硬缩放。  
  https://developer.android.com/develop/ui/compose/layouts/adaptive
- **AGSL RuntimeShader**：API 33+ 的原生 RuntimeShader，适合程序化天空/云/粒子，注意缓存 shader、减少每帧分配、处理 premultiplied alpha 与颜色空间。  
  https://developer.android.com/reference/android/graphics/RuntimeShader  
  https://developer.android.com/develop/ui/views/graphics/agsl/using-agsl
- **OpenGL ES 3.0/3.2**：Android 4.3+/7.0+ 支持；适合自研全屏 3D/体积云渲染器。  
  https://developer.android.com/develop/ui/views/graphics/opengl/about-opengl
- **Google Filament**：Apache-2.0，实时 PBR 渲染引擎，支持 Android OpenGL ES 3.0+/Vulkan，可作为 3D 场景引擎。  
  https://google.github.io/filament/  
  https://github.com/google/filament
- **玻璃材质可读性**：玻璃只适合浮层/卡片，不应全屏滥用；需要深色 tint/scrim、1px 高光、背景约束与对比度实测，避免多层嵌套模糊。  
  https://contra.com/community/eNivxQJW-making-glassmorphism-readable-across-desktop-and
- **预警可访问性**：预警不能只靠颜色，标题/级别文字/图标/更新时间/来源/行动建议共同表达；应支持大字体与屏幕阅读器。  
  https://osis-group.com/blog/accessible-severe-weather-app-alerts  
  https://osis-group.com/blog/screen-reader-weather-alert-announcements

---

## 4. 方案 A / B / C 对比

### 方案 A：表面视觉刷新（低风险）

- 内容：调整 Hero 高度、卡片间距/透明度/圆角、字号层级、玻璃 tint、Dock 位置、15 日比例、详情卡排版。
- 优点：改动小、速度快、回归风险低。
- 缺点：仍依赖现有 fBm 场景，云层/大气/气体细感不足；预警卡、降水卡、仪表卡需要单独补。
- 结论：可作为视觉兜底/过渡，但不满足“视觉效果最佳化”。

### 方案 B：视觉系统 v2 + AGSL 2.5D 大气引擎（平衡）

- 内容：完整重构 UI 组件 + 视觉 token + 参考比例；AGSL 多层云/尘/气体/粒子，`uTilt` 多层视差，前后景包裹文字；预警卡/降水卡/仪表卡/15 日列补齐。
- 优点：兼容 API 33+，包体增加很小，迭代快；保留 Compose 原生 UI。
- 缺点：API 26–32 需要 Canvas/离屏纹理降级；体积云纵深受限；真 3D 地形/球体/光环需要额外近似。
- 结论：若以“短期显著改善 + 低风险”为目标，可优先 B。

### 方案 C：接入真实 3D 渲染引擎 / 自研 3D 大气渲染器（推荐）

按调研结果拆成两个可选子路线：

#### C1：Google Filament（推荐作为主方案）

- 依赖：`com.google.android.filament:filament-android`（Apache-2.0），不依赖 SceneView 4.x（SceneView 4.79 需要 compileSdk 37 / AGP 9.4 / Kotlin 2.3 / JVM 21，与当前 AGP 8.7.3 / Kotlin 2.0.21 / JVM 17 不兼容；若使用 SceneView 只能选旧版并承担维护风险）。
- 渲染：Filament `Engine/Renderer/Scene/View/Camera` + 自定义材质；Compose 通过 `AndroidView` 承载 `SurfaceView`/`TextureView`；Hero 区域接入 3D 场景，Compu 做 UI 覆盖。
- 3D 内容：可做天体球面/地形网格、光环、云层体积/层片、粒子、光照与后处理；天空/云可用自定义 material 或离屏 raymarch pass。
- 传感器：Rotation Vector → 相机姿态/场景层级视差；`uTilt` 继续用于 Compose 前层。
- 风险与约束：需评估 AAR/so 体积、GLES3/Vulkan 兼容、SurfaceView 生命周期、HWC/滚动性能、首帧初始化成本。
- 结论：Google 维护、Apache-2.0、社区成熟、视觉上限高，适合“效果最佳化”目标。

#### C2：OpenGL ES 3.0/3.2 自研渲染器（备选）

- 依赖：仅 `android.opengl` / `GLES30`，无额外引擎包体。
- 渲染：自定义 full-screen fragment shader 做 raymarch 体积云/天空/地形，或 `GLSurfaceView` 绘制 3D 网格；完全掌控采样、噪声、光照、层叠与后处理。
- 优点：包体最小、控制力最强、更贴合 Space Engine 式全屏程序化大气；minSdk 26 支持 GLES3。
- 缺点：PBR/材质/后处理全部自研，工作量更大；需要处理不同 GPU 的精度/性能/纹理限制。
- 结论：适合作为 C1 的技术备选或低端/兼容回退。

#### 方案 C 推荐组合

- **主渲染：C1 Filament** 负责 3D 天体/地形/云层/光照场景；
- **前层大气：AGSL/OpenGL 前层** 负责围绕文字的近景云丝、天气粒子与无明显接缝的包裹层；
- **兼容回退：C2 OpenGL ES 3.0 或现有 AGSL 2.5D 场景**，在 Filament 初始化失败、GL 能力不足或 API 26–32 上降级；
- **UI：Compose 继续承载**，通过 `SceneRenderer` 接口与 3D 层解耦。

---

## 5. 目标视觉与 UI 设计

### 5.1 视觉方向

- 深色沉浸天气背景 + 半透明玻璃卡片 + 高可读文字。
- 卡片不是实色块：深色 tint（建议 alpha 0.18–0.30 区间，按背景实测）+ 1dp 高光 + 受控 scrim；不做多层嵌套玻璃，不做全屏玻璃。
- 场景调色板由每个天体/天气决定，但卡片、文字、按钮保持统一对比度；避免单一棕色/单色铺满全屏。
- 场景背景有“远/中/近”三层；温度/标题位于中间层，云/尘前层可轻微覆盖文字。

### 5.2 参考比例目标（实施前用像素脚本锁定）

以 497×1080 参考截图换算到 393dp/1080×2340 设备，首版目标：

- 页面左右安全边距：16dp；卡片圆角：28dp；卡片间距：12dp。
- 首页 Hero：标题距状态栏下约 14–20dp；温度/状态/胶囊紧凑排列；3 日卡约从屏高 **40–42%** 开始（当前约 49%，偏高）。
- 3 日卡：3 行 + 按钮，卡片总高约 180–200dp（当前偏大）；行高 38–40dp；条件列居中、温度列右对齐。
- 24 小时卡：标题 + 时间行 + 曲线带 + 温度行 + 图标 + 风速行；首屏至少露出“标题 + 时间 + 曲线”，Dock 不得压住温度/图标文字。
- 15 日 Sheet：卡片高度约屏高 **60–62%**（当前 0.54），底部留白与参考一致；卡片顶部/列宽/曲线带按参考重新量测。
- 详情卡：2×2 网格，卡片高度至少 148dp，内部使用仪表/弧线/罗盘/舒适条，不再使用底部残留细条。
- 生活建议：3×2 瓦片，图标 32dp、瓦片高约 90dp，底部保留数据说明入口。
- Dock：左右圆钮 52dp，中间胶囊 44dp；与内容之间保持稳定间距；允许在滚动区域下方悬浮，但首屏 24h 卡关键文字应在 Dock 之上。

### 5.3 页面与组件重构

#### 首页

- `HeroSection`：标题、副标题（地表温度/参考层）、大温度、状态行、环境胶囊、场景背景；
- `WeatherAlertCard`：有预警时放在 Hero 与 3 日卡之间；
- `ThreeDayCard`：3 天预报 + 查看 15 日按钮；
- `HourlyCard`：24 小时标题/时间/曲线/温度/图标/逐时风速；
- `WeatherProcessCard`：地球为降水预报/短时无降水；其他天体为尘暴/酸云/甲烷雨等过程卡（可选但建议）；
- `DetailGrid`：4 个仪表/可视化卡；
- `LifeAdviceCard`：3×2 生活建议网格；
- `FooterNote`：数据说明/素材署名入口；
- `PinnedBlurHeader`：滚动吸顶，大字体自动适配；
- `FloatingDock`：保留三件套，位置按参考。

#### 15 日 Sheet

- 增加“昨天”弱化首列（数据层补前一日结果）；
- 今日高亮胶囊独立高度/圆角 token；
- 列内 AQI 胶囊（仅地球/有数据时）、夜间天气、风向风速；
- 曲线按温度范围自适应，不再出现巨量空白；
- 200% 字体与 320dp 下不重叠/不截断，必要时允许整页纵向滚动。

#### 天气预警卡

- 位置：Hero 下方、3 日卡上方。
- 视觉：深色半透明玻璃卡 + 级别色条/图标 + 标题 + 更新时间 + 正文摘要（2 行 Ellipsis）+ 右侧警告三角。
- 数据模型建议：

```kotlin
enum class AlertSeverity { BLUE, YELLOW, ORANGE, RED }

data class WeatherAlert(
    val id: String,
    val title: String,          // 如：寒冷黄色预警 / 沙尘暴橙色预警
    val severity: AlertSeverity,
    val updatedText: String,    // 如：5 小时前更新
    val validFromText: String?, // 如：预计 2 小时后影响
    val probabilityText: String?, // 如：概率 70%
    val source: String,         // 统一：风险提示
    val body: String,
    val action: String?,        // 如：减少外出 / 注意防风
)
```

- 文案规则：不出现“模拟/模型生成/离线模型”字样；使用“风险提示”“更新于 …”“预计 … 后影响”“概率 …%”等沉浸式表达。
- 级别色：蓝/黄/橙/红；同时必须有级别文字与图标，不能只靠颜色（可访问性）。
- 预警卡支持 200% 字体，正文最多 3 行，超出 Ellipsis；不挤压其他元素。

#### 详情卡（仪表化）

- 日照/周期：弧形/时钟轴 + 当前阶段（如“太阳日 117 天”）。
- 大气/气压：半圆或横条仪表 + 主值 + 辅助说明。
- 天气现象：天气图标/能见度条 + 主文案。
- 辐射/紫外线：刻度条 + 等级 + 遮罩提示。
- 不再使用无意义的底部细条；保留轻量进度/刻度只作为可视化的一部分。

#### 管理页 / 生活建议 Sheet / 设置页

- 所有卡片统一玻璃材质、间距、圆角；
- 管理页背景使用场景 3D/大气层，不阻塞卡片可读性；
- 生活建议头部与卡区同边距，正文可滚动，不做硬裁切；
- 设置页素材署名/数据说明保持简洁，但必须与 manifest 同步。

### 5.4 字体与自适应

- 字体大小由我们自定义，不依赖系统字体缩放逐项猜；建立 `TypeScale` token（Display/Temp、Headline、Title、Body、Caption、Micro）。
- 所有可缩放文本使用 `autoFitSp/fitSp` 或明确允许换行/滚动；禁止“固定高度 + maxLines=1 + 无 overflow”的硬截断。
- 关键数字使用 tabular numbers，避免单位切换/刷新时元素跳动。
- 三种断点：Compact（≤359dp）、Standard（360–411dp）、Wide（≥412dp）；字体倍率 1x/1.5x/2x 分别验证。
- 固定槽位用于防元素移动：标题/温度/状态/胶囊/卡片标题行固定最小高度；允许整卡高度随字体放大，但不允许字溢出/重叠。

### 5.5 云层环绕与天气特效

- 背景层：Filament/GL 3D 大气场景（天空、远云、中云、地表/天体结构）。
- 中景层：Compose `WeatherVeil` 样式的前层云丝/尘雾，覆盖在文字之上但保留可读 scrim。
- 包裹感实现：
  - 以 Hero 标题/温度区域为 `wrapCenter/wrapSize`，在 shader 中围绕该区域增加云密度与柔边；
  - 前层云使用较低 alpha（约 0.12–0.30）和 blur/softness，主要在文字边缘/下方形成环绕；
  - 后层云位于文字之后，提供深度；
  - `uTilt` 驱动远/中/近层不同偏移与相机旋转，形成 3D 透视。
- 天气状态：
  - 沙尘暴：近层尘幕 + 横向流线 + 低能见度色调；
  - 云层/气体：多层体积云/气体带；金星硫酸云偏厚、土卫六橙色霾；
  - 雨雪/粒子：Canvas/GL 粒子层，注意与文字遮挡关系；
  - 天体特效：黑洞/超新星/磁星/太阳耀斑使用对应发光/辐射结构，不再用居中简笔画。

---

## 6. 技术架构

### 6.1 模块边界

```text
:core:model        数据模型（WeatherAlert、ForecastDay 扩展、SceneState）
:core:domain       预警规则引擎、气候/场景计算
:core:designsystem UI token、组件、AGSL 前层
:core:scene        新增：SceneRenderer 抽象 + Filament/GLES/AGSL 实现
:feature:weather   首页/15 日/生活建议
:feature:locations 管理页
:feature:settings  数据说明/素材署名
```

`core:scene` 的职责：

```kotlin
interface SceneRenderer {
    fun attach(host: SceneHost)
    fun setScene(state: SceneState)
    fun updateTilt(tiltX: Float, tiltY: Float)
    fun updatePhase(phase: Float)
    fun setQuality(quality: SceneQuality)
    fun release()
}
```

- `FilamentSceneRenderer`：3D 场景主实现（SurfaceView/TextureView + Filament + custom materials）。
- `GlesSceneRenderer`：OpenGL ES 3.0/3.2 自研回退。
- `AgslSceneRenderer`：API 33+ 轻量回退/前层大气。
- `SceneHost`：Compose `AndroidView` 封装，负责生命周期、Surface 销毁重建、帧率控制。
- `SceneState`：`bodyId`、`sceneKind`、`weather`、`palette`、`solarElevation`、`alertIntensity`、`quality`。

### 6.2 渲染管线

- **背景**：Filament scene（天空/星图/天体/云层/地表）→ 输出到 Surface；
- **前层**：Compose `Canvas`/AGSL 或 Filament 后处理层负责近景云丝、粒子、文字包裹；
- **UI**：Compose `GlassCard` 等叠加在上层，确保文字对比度；
- **传感器**：Rotation Vector → `SceneRenderer.updateTilt()` 与 Compose `graphicsLayer`；
- **降级**：根据 `ActivityManager.isLowRamDevice`、GPU 能力、帧率预算切换质量档位（High/Medium/Low）。

### 6.3 性能预算

- 目标：Hero 场景 60fps（中端机）/ 45fps 低端机；帧率不足自动降档（减少 raymarch 步数、采样分辨率、粒子数）。
- 缓存：RuntimeShader/MaterialInstance/纹理只初始化一次；帧间只更新 uniform。
- 玻璃：不在滚动列表大量使用实时 blur；只在必要卡片使用 tint/scrim，限制嵌套。
- 内存：场景纹理/噪声纹理复用；避免每帧分配对象。

### 6.4 数据与预警规则

- `AlertEngine` 根据 `body`、`condition`、`dustLevel`、`temperature`、`wind`、`visibility`、`solarElevation` 等生成 `WeatherAlert?`。
- 示例：
  - 火星：`沙尘暴橙色预警`，正文含“预计 2–4 小时后影响”“能见度可能降至 5 km 以下”“概率 65%”；
  - 金星：`硫酸云黄色预警` / `高压注意`，正文含“云层遮挡”“能见度 2 km”“预计持续”；
  - 土卫六：`甲烷雨提醒`，正文含“低洼湖岸湿滑”“建议放慢步幅”；
  - 地球：寒冷/高温/暴雨/大风等常见级别。
- 字段支持提前量/延后量/概率/持续时间/影响范围/行动建议；文案保持简洁、可扫描，不使用“模拟/模型”。
- 任何预警均为产品内“风险提示”，不冒充官方气象台。

---

## 7. 实施阶段

### Phase 0：基准与像素测量（0.5–1 天）

- 把 9 张参考截图与当前模拟器截图（393dp/320dp/200%）做像素测量表：标题/温度/状态/胶囊/3 日卡/24h 卡/详情卡/15 日卡/Dock 的位置、尺寸、间距、字号；
- 产出 `docs/superpowers/specs/reference-metrics.md`（或并入本设计文档）；
- 建立截图基线目录与对比脚本。

### Phase 1：UI 视觉系统 v2 + 组件重构（2–3 天）

- 更新 `XinghouTokens` / 新增 `XinghouTypeScale` / `GlassCard` / `WeatherAlertCard` / `DetailGaugeCard`；
- 重构首页 Hero 高度与组合、3 日卡、24h 卡（含风速）、详情卡、生活建议、15 日、Dock、吸顶栏；
- 接入预警卡与天气过程卡；
- 先使用 AGSL/现有 shader 作为场景底；保证 UI 层可独立验证。

### Phase 2：SceneRenderer 抽象 + Filament 3D 原型（2–4 天）

- 新增 `:core:scene`；接入 `filament-android`；
- 实现 `FilamentSceneRenderer` 最小原型：天空 + 云层 + 地面/天体 + 相机 + tilt；
- 量测 APK 体积、首帧时间、内存、帧率；确定质量档位与降级策略；
- 保留现有 AGSL 作为 fallback，避免一次性替换风险。

### Phase 3：大气/云层/天气引擎（2–4 天）

- 3D 云层/尘/气体：噪声纹理/程序化材质、前后景层、文字包裹层；
- 接入 `WeatherVeil` 前层与传感器透视；
- 各天体场景调色板/光照/特效（火星尘暴、金星酸云、土卫六甲烷霞、气态巨行星云海等）；
- 性能调优与降级验证。

### Phase 4：验收与守卫（1–2 天）

- 模拟器矩阵：393dp / 320dp / 200% 字体；首页、滚动吸顶、15 日、生活建议、管理页、设置页、预警卡、特殊天体；
- 与参考截图逐项比对（标题、温度、胶囊、3 日卡、24h 曲线、Dock、15 日列、详情卡、预警卡）；
- 补自动化守卫：无截断/重叠、token 使用、预警字段、SceneRenderer 降级；
- 更新 `docs/14`、`README`、截图索引与交接文档。

---

## 8. 验收标准

### 8.1 视觉

- 首页 3 日卡起始位置、24h 卡可见内容、Dock 遮挡关系与参考比例一致；
- 15 日卡片高度/列宽/曲线/AQI/昨天列与参考结构一致；
- 详情卡不再是简单四格，具有仪表/弧线/刻度可视化；
- 预警卡在对应天气出现时显示，标题/级别/更新时间/正文/图标层级清晰；
- 云/尘/气体具备多层次、前后景包裹文字、随传感器 tilt 产生视差；
- 卡片玻璃材质在亮/暗背景上保持可读，无脏灰/叠灰。

### 8.2 自适应

- 393dp、320dp、200% 字体均无截断、重叠、异常省略；
- 关键元素位置稳定，单位切换/数据刷新不跳动；
- 15 日与生活建议 Sheet 可滚动且内容不越界。

### 8.3 性能与兼容

- 中端模拟器/设备 60fps 目标；低端降级后不低于 30–45fps；
- Filament 初始化失败或设备不支持 GLES3.0 时自动降级，不黑屏/不崩溃；
- APK 增量在可接受范围（评估后锁定，建议先测 Filament 实际增量）。

### 8.4 测试与文档

- `audit_v10.py`、`audit_deep.py` 通过；
- 新增截图基线与守卫；
- 本设计文档、`docs/14`、`README`、截图索引同步更新。

---

## 9. 风险与回退

| 风险 | 缓解 |
|---|---|
| Filament 包体/原生库增大 | 先做原型量测；仅在 `:core:scene` 引入；必要时按 ABI 裁剪/评估 C2 |
| 低端 GPU 体积云性能不足 | 质量档位、降采样、步数限制、前层改用 AGSL/Canvas 粒子 |
| SurfaceView 与 Compose 滚动/层级冲突 | 使用 `AndroidView` + 生命周期管理，必要时用 TextureView；UI 层保持 Compose |
| 玻璃材质对比度不足 | tint + scrim + 文字阴影；按实际背景取样；不做全屏/嵌套玻璃 |
| 200% 字体裁切/重叠 | 固定最小高度 + 允许换行/滚动 + 自动字号下限与验收矩阵 |
| 预警文案破坏沉浸感 | 统一“风险提示”口径，不出现“模拟/模型/离线模型”；级别用文字+图标+颜色 |

---

## 10. 未决问题

1. 屏幕尺寸/分辨率测试矩阵是否只覆盖 393dp、320dp、200% 字体，还是还需 360dp/平板/横屏？默认按 393dp + 320dp + 200% 为主，追加 360dp。
2. Filament 具体版本与 ABI 裁剪策略需在 Phase 2 原型中量测后锁定；文档不预先写死版本号。
3. 预警级别色彩需结合每个天体的场景调色板做对比度测试后确定最终 token。

---

## 11. 文档索引

- 交接与总待办：`docs/14_v10_全量交叉审计与下一步待办.md`
- 动态天空规范：`docs/03_动态天空与主题规范.md`
- 数据与文案：`docs/08_v10_离线数据包与极简天气UI方案.md`
- 工程架构：`docs/10_v10_工程架构与骨架说明.md`
- 截图基线：`docs/screenshots/README.md`
- 本设计：`docs/superpowers/specs/2026-12-24-visual-ui-3d-refactor-design.md`
