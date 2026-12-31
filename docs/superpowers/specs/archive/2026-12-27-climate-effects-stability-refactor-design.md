# 气候特效稳定性重构审计与完整方案

日期：2026-12-27  
状态：已被 [2026-12-27-weather-engine-motion-rewrite-design.md](2026-12-27-weather-engine-motion-rewrite-design.md) 取代，保留作问题定位与审计记录；本文不修改任何生产代码。  
关联现状：`docs/14_v10_全量交叉审计与下一步待办.md` v3.16、`docs/superpowers/specs/2026-12-27-v315-gles-3dcloud-bodies-design.md`。

## 1. 结论摘要

用户反馈：往下滑动再滑回顶部时，气候特效会闪烁、消失；提供的南极点截图出现明显块状低分辨率云层。目标不是继续叠加特效，而是回到“简单、贴近现实、稳定”的天气场景。

根因不是单个着色器参数，而是渲染架构同时存在四类问题：

1. **场景宿主挂在 LazyColumn 的 item 中**：英雄区滚出屏幕即销毁 Composition，EGL 线程、Surface、前景层、相位与质量状态全部释放；滑回后重新创建并初始化，出现特效消失、闪回、相位重置。
2. **运行期按滚动帧耗时切换质量甚至切换渲染器**：滚动卡顿触发 `HIGH -> MEDIUM -> LOW -> STATIC`；`STATIC` 会切到 72px 宽的软件位图放大（块状云的直接来源）。英雄区重建后质量又重置为首档，形成反复跳变。
3. **主场景与前景层是两个独立 Surface、两个 EGL 线程、两个控制器**：前景层何时就绪通过异步状态反向开关 AGSL 云雪与主场景剪裁，暂停、切页、前台后台、切档都会拆除或重建前景层。
4. **同一效果有多个实现同时存在**：GLES 主场景、GLES 前景层、AGSL SKY、AGSL VEIL、Compose SoftWeatherVeil、软件回退、旧粒子各自拥有云或雨雪；Compose 层还给承载外部 Surface 的容器叠加 `Offscreen + DstIn` 淡出、`graphicsLayer` 位移与 Haze 模糊，进一步造成裁切、透底与闪动。

目标架构：**一个页面只保留一个长期存活的场景会话，一个主渲染线程，一套效果模型；质量在启动时定档且绝不切换渲染器和 Surface；场景移出 LazyColumn，不再随滚动销毁；淡出、视差收进着色器，前景层（若保留）由同一会话统一管理。**

## 2. 现象复现与证据

### 2.1 用户截图指向软件低分辨率回退

截图“南极点 阴”云层呈明显大块马赛克。代码中唯一以 72px 级位图放大的是 [SceneFallback.kt](file:///F:/Cr3aM/Desktop/XingHou/core/scene/src/main/java/com/xinghou/core/scene/SceneFallback.kt#L83-L107)：

- `val fw = 72`，按 72px 宽生成像素，再用 `FilterQuality.Low` 铺满 Hero。
- 触发链一：质量降到 `STATIC` → [GlesWeatherSurface.kt](file:///F:/Cr3aM/Desktop/XingHou/core/renderer/src/main/java/com/xinghou/core/renderer/GlesWeatherSurface.kt#L106-L109) 直接改走 `fallback()` → [SceneRuntime.kt](file:///F:/Cr3aM/Desktop/XingHou/core/scene/src/main/java/com/xinghou/core/scene/SceneRuntime.kt#L113-L121) 返回 `STATIC_SOFT` → 72px 位图。
- 触发链二：设备无 GLES3 且 API 低于 33，或 GLES 初始化失败后落到 `SceneHost`，但 `sdkInt < 33` 时 `resolveScenePath` 也走 `FALLBACK_SOFT` → 同样 72px 位图。

这解释了“为什么突然变糊、变块”，且与滚动后自动降档时间线吻合。

### 2.2 模拟器复现：滑走再滑回会重建 GL 线程

在 host-GPU 模拟器（AVD `xinghou_test`，API 35，RTX 3070）对 `earth_south_pole` 执行：冷启动 → 上滑到页面底部 → 快速下滑回顶部。日志证据：

- 首屏启动出现多条 `glInit ms=`（预组合相邻页也各自创建 GL 线程）；
- 滑到底后英雄区离开列表视口；
- 滑回顶部立即出现新的 `XinghouRenderer: glInit ms=190`，证明英雄区 Composition 被销毁后重建，`GlesWeatherSurface` 重新创建了渲染线程与 EGL 上下文；
- 因为 `RendererDiagnostics` 对 `backend/glReady/cloudOverlay/quality` 做进程级去重，日志表面“平静”，但 `glInit` 每次都会打，掩盖了重复初始化问题。

快速 host-GPU 上重建约 190ms，肉眼仅轻微闪动；真实手机上（尤其低端机）初始化更慢，期间没有旧帧兜底，用户就会看到特效消失后再出现；叠加质量重置到首档后再次降档，就形成反复闪烁。

### 2.3 现有低端测试已暴露质量档连跳

v3.16 低端基准（qemu 2 核 + BelowNormal）日志显示默认自适应在约 3.5s 内连续 `HIGH -> MEDIUM -> LOW -> STATIC`；`STATIC` 后进入 72px 软件位图。滚动本身造成的 UI 帧耗时会被质量选择器当成场景渲染过慢，进一步加速降档。

## 3. 当前架构与病灶定位

### 3.1 当前层级

```text
HomeScreen
└ HorizontalPager（beyondViewportPageCount 预热 1 到 2 页，每页独立 HomePageContent）
  └ LazyColumn（.haze(hazeState)）
    └ item(key="hero")
      └ HomeHero
        ├ GlesWeatherSurface（Surface A + GlesRenderThread + EGL A）
        │   └ 失败/STATIC 时替换为 SceneHost（AGSL SKY/VEIL 或 72px 软件回退）
        ├ WeatherVeil（AGSL VEIL / SoftWeatherVeil，文字上方）
        └ GlesCloudOverlay（Surface B + CloudOverlayThread + EGL B，条件挂载）
            └ 异步 onReady 后反向关闭 suppressCloudVeil / suppressPrecip 并启用 uCloudCut
```

### 3.2 关键代码证据

| 编号 | 位置 | 现状问题 |
|---|---|---|
| R1 | [HomeScreen.kt](file:///F:/Cr3aM/Desktop/XingHou/feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt#L485-L499)、[HomeHero.kt](file:///F:/Cr3aM/Desktop/XingHou/feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt#L122-L124) | 场景挂在 LazyColumn item；离屏即 dispose，`controller.release()` 释放 GL 线程 |
| R2 | [HomeHero.kt](file:///F:/Cr3aM/Desktop/XingHou/feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt#L98-L124)、[SceneRuntime.kt](file:///F:/Cr3aM/Desktop/XingHou/core/scene/src/main/java/com/xinghou/core/scene/SceneRuntime.kt#L223-L297) | 质量由 `withFrameNanos` 的 UI 帧耗时决定；1s 慢帧即降档，6s 冷却；滚动卡顿被误判为渲染过慢；重建后质量重置 |
| R3 | [GlesWeatherSurface.kt](file:///F:/Cr3aM/Desktop/XingHou/core/renderer/src/main/java/com/xinghou/core/renderer/GlesWeatherSurface.kt#L105-L109)、[SceneFallback.kt](file:///F:/Cr3aM/Desktop/XingHou/core/scene/src/main/java/com/xinghou/core/scene/SceneFallback.kt#L83-L107) | `STATIC` 或失败时在运行期替换整个渲染器；72px 软件位图直接出现在主场景 |
| R4 | [GlesCloudOverlay.kt](file:///F:/Cr3aM/Desktop/XingHou/core/renderer/src/main/java/com/xinghou/core/renderer/GlesCloudOverlay.kt#L47-L110)、[HomeHero.kt](file:///F:/Cr3aM/Desktop/XingHou/feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt#L130-L141) | 第二套 Surface/线程/控制器；`overlayReady` 异步翻转 `suppressCloudVeil`/`suppressPrecip`；暂停、切页、STATIC 会直接卸载前景层；`CloudOverlayThread` 固定 `initialPaused=false` 且无暂停同步 |
| R5 | [HomeHero.kt](file:///F:/Cr3aM/Desktop/XingHou/feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt#L181-L220)、[HomeHero.kt](file:///F:/Cr3aM/Desktop/XingHou/feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt#L383-L413) | 主场景容器挂 `fadeOutBottom`（Offscreen + `DstIn`）和 `graphicsLayer` 位移；前景层同样叠加 `fadeOutBottom` 与 `graphicsLayer`；外部 Surface 位于变换/离屏图层内 |
| R6 | [HomeScreen.kt](file:///F:/Cr3aM/Desktop/XingHou/feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt#L476-L481)、[PinnedBlurHeader.kt](file:///F:/Cr3aM/Desktop/XingHou/core/designsystem/src/main/java/com/xinghou/core/designsystem/component/PinnedBlurHeader.kt#L55-L73) | LazyColumn 整体作为 Haze 背景源，吸顶栏开启模糊时会尝试采样包含外部 Surface 的内容；外部 Surface 像素不能稳定进入 RenderEffect 捕获 |
| R7 | [SceneMask.kt](file:///F:/Cr3aM/Desktop/XingHou/core/scene/src/main/java/com/xinghou/core/scene/SceneMask.kt#L11-L31) | `fadeOutBottom` 用离屏图层 + `BlendMode.DstIn` 透明淡出；对 SurfaceView/EmbeddedExternalSurface 的离屏合成不具备稳定语义 |
| R8 | [HomeScreen.kt](file:///F:/Cr3aM/Desktop/XingHou/feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt#L202-L210)、[HomeScreen.kt](file:///F:/Cr3aM/Desktop/XingHou/feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt#L293-L333) | 相邻页预组合也各自创建 GL 线程、EGL 上下文与噪声/图集纹理（日志一次启动多条 `glInit`），资源占用与竞争增加；滚动时页面反而更容易卡顿降档 |
| R9 | [GlesRenderThread.kt](file:///F:/Cr3aM/Desktop/XingHou/core/renderer/src/main/java/com/xinghou/core/renderer/GlesRenderThread.kt#L92-L109)、[HomeHero.kt](file:///F:/Cr3aM/Desktop/XingHou/feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt#L149-L172) | 暂停只停帧不保活，且 `paused`/`motionEnabled` 与页切换、Sheet、前后台耦合；相位、漂移、质量都在可销毁的 Composition 内 |
| R10 | 多个渲染文件 | 云与雨雪归属分散：主 GLES、前景 GLES、AGSL SKY、AGSL VEIL、SoftWeatherVeil、SceneSoftwareRenderer、旧 ParticleProgram 均可画同一现象；视觉层级互相抵消又互相补丁 |

### 3.3 用户感受与代码问题的对应

- “往下滑动再滑回去会消失”：R1、R4、R9。
- “会闪烁”：R2、R3、R4、R5、R6。
- “截图一团块状”：R2、R3 的 72px 软件回退，或 API<33 下 GLES 失败回退到 `FALLBACK_SOFT`。
- “弄得一团糟”：R10 的多套特效叠加与多套回退链，没有唯一事实来源。

## 4. 重构目标与非目标

### 4.1 目标

1. 滚动、快速投掷、切页、开关 Sheet、前后台切换、旋转屏幕时，气候特效不消失、不闪黑、不闪白、不出现块状回退。
2. 一个页面只有一个长期存活的场景会话；一个会话只用一条渲染路径，不在运行期切换渲染器。
3. 质量档在启动时按设备分档决定；不再用滚动帧耗时触发降档，也不因质量变化改 Surface 尺寸或切换渲染器。
4. 保留真实气候与天体差异（云、晴阴、雨雪强度、霜、雾、尘、极光等），但每种现象只有一个效果归属，层级简单、接近现实。
5. 保留既有硬约束：零真实图片、全程序化、低端基准不退化、真 3D 云预深度能力可选保留（见第 8 节决策 D1）。

### 4.2 非目标

1. 不新增气候类型、不新增天体、不改目录与数据计算。
2. 不改首页内容排版、15 日、管理、设置等 UI 结构。
3. 不恢复小米风格以外的装饰性特效；反而删除重复叠加。
4. 本文只出方案，不落地代码；用户批准后按批次实施。

## 5. 目标架构

### 5.1 页面结构

```text
HomePageContent（每页稳定 Composition，不随 LazyColumn 销毁）
├─ WeatherSceneHost（固定在 Hero 区域，位于列表下方，不随 item 复用销毁）
│   └─ SceneSession（页面级，持有 phase / quality / lifecycle / spec）
│       ├─ SceneThread（单渲染线程，独占 EGL 上下文与纹理缓存）
│       │   ├─ BasePass（天空、日月星、大气、云、远层降水、雾、曝光、淡出）
│       │   └─ ForegroundPass（可选，紧贴文字上方；与 BasePass 共用纹理/相位/线程）
│       └─ EffectPlan（纯 Kotlin：色调、云层、雨雪层、现象开关、质量预算）
├─ LazyColumn（透明首项占位，保留现有 Hero 文字与滚动布局）
│   └─ item("hero")：只放文字、温度、状态、点击区域，不含 Surface
├─ PinnedHeader（纯色半透明，不采样外部 Surface）
├─ FloatingDock / Overlay Shetes
```

核心变化：

- 场景从“列表 item 的孩子”变成“页面的固定背景层”；列表只负责文字与内容滚动。滚动偏移通过绘制阶段 provider 或 `derivedStateOf` 传入场景，只更新视差/淡出 uniform，不触发重组、不销毁 Surface。
- 滚出屏幕时场景会话不释放：保持 EGL 上下文、纹理、最后一帧，停止或降至低帧率调度；滑回后立刻继续原相位，无初始化空白。
- 每页只有一个 `SceneSession`；对 HorizontalPager 的相邻页不再各自创建 GL 线程：只常驻当前页，预组合页用静态首帧/无 GL 占位，切页时由同一会话改绑目的地或短暂淡入切换。

### 5.2 单一渲染路径与单线程

1. 启动时一次性决定渲染后端：GLES31/GLES30 优先；仅在启动探测无 GLES3 时选 AGSL 回退；仍不可用才选静态渐变。选定后整个会话生命周期不再切换。
2. 运行期 GL 失败处理：不立刻改走另一套渲染器。保留最后一帧（缓存位图或 FBO 快照）盖住 Surface 区域，后台重试一次；仍失败则在该区域显示与色板一致的静态渐变，不出现 72px 软件位图。
3. 主场景与前景层（若保留）由同一个 `SceneThread` 管理：共享 EGL 上下文、同一份 3D 噪声/透射率 LUT/雨雪图集、同一相位时钟；不再存在第二个 `CloudOverlayThread` 与第二个 `onReady` 门控。
4. 质量档：
   - 启动时按 `ActivityManager.isLowRamDevice`、API、GLES 版本、GPU 型号能力决定 `HIGH/MEDIUM/LOW`；
   - 运行期不再监听 Compose `withFrameNanos`；
   - 若必须自适应，只允许渲染器用自身 GPU/帧耗时指标在一次会话内做最多一次内部降档，并在同一着色器内平滑过渡（不换 Surface、不换后端、不减层到可见突变，不做 STATIC 切换）。
5. 移除主路径 `STATIC_SOFT`：`SceneQuality.STATIC` 只作为“减少动效/暂停”的停帧态，保留最后一帧，不重建场景；72px 软件位图只允许用于管理页缩略图或极端低端兜底占位，不得出现在 Home Hero。

### 5.3 唯一效果模型与渲染管线

建立 `WeatherEffectPlan`（纯 Kotlin，输入为天体、条件、强度、太阳高度、质量档），输出唯一一套场景参数：

- 天空渐变与大气色、太阳/月亮/星空；
- 云层：1 到 3 层程序化云（High 可保留 3D 体积云，Low 用同轮廓的低步进版本；轮廓与明暗一致）；
- 降水：1 远层 + 1 近层（雨或雪；强度分级只改密度、透明度、速度、尺寸，不突然增减层数导致消失）；
- 特殊现象：霜、霾、尘、闪电、甲烷雨、铁雨、玻璃雨等按条件开关，统一在一个场景管线的固定槽位输出；
- 质量档只控制内部采样步数、内部渲染缩放（在固定尺寸 Surface 内视口缩放并拉伸，不改 Surface 尺寸）与噪声倍频，不改变现象是否存在。

单帧顺序（所有天体共用）：

```text
淡出前的主场景：
天空与大气 -> 日月星与地平辉光 -> 云雾 -> 远层降水 -> 特殊现象 -> 雾 -> 曝光与 ACES -> 底部淡出/视差
可选前景层（若 D1 选择保留）：
近景云深度切割 -> 近层降水 -> 预乘 alpha 合成
```

效果归属收口：

| 效果 | 保留归属 | 移除的重复实现 |
|---|---|---|
| 云 | 场景管线内唯一云模块（主场景 + 可选前景层共享同一云参数/噪声） | AGSL VEIL 云丝、SoftWeatherVeil 前景云、软件回退云（主路径） |
| 地球雨雪 | PrecipShader 统一远近层 | WeatherVeil 前景雪、SoftWeatherVeil 雪、旧 GL 点精灵（已停用） |
| 其他天体雨/尘/铁雨 | 迁入同一场景管线或同线程粒子通道 | 独立 `ParticleProgram` 单独生命周期 |
| 霜/雨滴/闪电/特殊现象 | 同一现象槽位与统一模型 | 多条渲染路径各自维护的分支 |
| 回退 | 仅启动时不可用设备的一条简洁回退 | 运行期 GLES/AGSL/软件之间来回切换 |

目标是用户能一眼看懂：晴天是干净的天空与日光，多云是 2 到 3 层自然云，阴天是厚云与灰蓝压暗，雨是远近视差雨丝，雪是远近雪晶，不再有多层引擎互搏。

### 5.4 Compose 合成与外部 Surface 规则

1. 禁止把 `AndroidEmbeddedExternalSurface` 放进 LazyColumn item、`graphicsLayer` 变换层、`CompositingStrategy.Offscreen` 离屏层或 Haze 捕获源。
2. 底部融入背景的淡出改到 GL 着色器内：按 Hero 归一化坐标输出 alpha 渐变到页面底色或透明；视差位移改用着色器 uniform（scrollProgress），不再用 Compose `graphicsLayer` 平移 Surface。
3. 保留的顶部保护渐变可继续用 Compose 普通背景渐变；PinnedBlurHeader 去掉对场景的 Haze 采样，改为 `colors.canvas` 高不透明度纯色（可保留极轻渐变），避免采样外部 Surface 造成条纹或缺失。
4. Hero 文字仍在 LazyColumn 中滚出/滚入；场景固定在 Hero 高度容器内，不随列表项销毁。滚动时用列表偏移驱动场景视差；当 Hero 完全离开视口时仅停帧/降帧，不释放 Surface。滑回时直接显示同一会话下一帧。
5. 若保留文字上方前景层（D1-A），它也必须放在 `WeatherSceneHost` 同级的固定位置，不能放进 LazyColumn item，且只在会话创建/销毁时挂载；暂停、滚动、切页、质量变化都不卸载。
6. 切页时：当前页与目标页使用同一套会话池；通过淡入淡出或直接改绑 spec 与色板过渡，避免创建多个并行 GL 上下文。

### 5.5 生命周期状态机

每个页面会话使用显式状态机，不依赖 Composition 隐式 `remember/DisposableEffect`：

| 状态 | 行为 |
|---|---|
| Idle | 未初始化；预加载纹理数据，不建 EGL |
| Starting | 建立 Surface 与线程；期间显示色板渐变占位，不显示透明/黑块 |
| Running | 正常回调帧；只在页面可见且前台时调度 |
| Paused | 保持 EGL 与最后一帧；停止或 30fps 降频；恢复不重置相位 |
| Offscreen | 英雄区滚出视口；保持会话与最后一帧，停止调度；滑回直接恢复 |
| SurfaceLost | Surface 销毁但会话保留；缓存最后一帧；新 Surface 到来后复用同一线程/纹理重绑 EGLSurface |
| Stopped | 页面真正销毁（换页销毁、退出路由、配置变化）才释放 EGL 与纹理 |

## 6. 分批实施计划

每批独立验证、独立提交，不 push；任何一批不达标不进入下一批。

### 批次 0：守卫与可观测性

- 新增会话生命周期日志：`sceneSession=create/destroy/surfaceLost/offscreen/paused/resumed`；`SceneThread` 初始化次数计数；禁止仅靠去重日志掩盖重建。
- 新增单元与仪器守卫：英雄区滚动离开再返回后，会话创建次数仍为 1、`glInit` 不增加、相位单调连续、质量与后端不变。
- 记录当前各天气基线截图与像素参考，作为后续回归对照。

验收：守卫先能在旧实现上失败（证明守卫有效），再开始改架构。

### 批次 1：场景移出 LazyColumn，会话保活

- 在 `HomePageContent` 中增加固定在 Hero 区域的 `WeatherSceneHost`；`HomeHero` 拆为透明文字内容与场景宿主两部分。
- 会话由页面级持有；滚动偏移经绘制阶段传入；英雄区离屏只降频或停帧，不释放线程与 Surface。
- 移除 `GlesWeatherSurface`/`GlesCloudOverlay` 中与 Composition 绑定的一次性 release 逻辑，改由会话状态机管理。
- 同批移除 `HomeHero` 内 `phase`/`drift` 等随 item 销毁的 `remember`，迁移到会话。

验收：模拟器与日志确认滚动到底再返回 `sceneSession` 创建次数为 1、无新的 `glInit`、返回瞬间有上一帧且无空白；滚动全程截图无黑/透明帧；相位连续无跳变。

### 批次 2：质量与回退路径稳定化

- 启动时一次性确定设备档位 `DeviceSceneTier`（isLowRamDevice、SDK、GLES 版本、GPU 能力）；删除滚动帧耗时驱动的 `SceneQualitySelector` 降档。
- 删除主路径 `STATIC -> 72px 软件位图` 与运行期 GLES/AGSL/软件切换；静态态改为保持最后一帧。
- 若后续确认需要运行期降档，只允许同一 `SceneThread` 内部调低采样步数/内部分辨率，且做 300ms 交叉淡入，不改变 Surface 尺寸与效果存在性。
- 质量档只影响内部渲染预算，不改变雨雪是否存在；雨雪强度由天气条件决定。

验收：滚动、切页、打开 Sheet、前后台切换过程日志中 `quality` 与 `path` 不变化；不再出现 72px 块状画面；低端 2 核模拟器仍能进入 LOW 并保持不高于现有 LOW 基准。

### 批次 3：合并主场景与前景层控制权

- 若 D1 选择保留：由 `SceneSession` 与 `SceneThread` 统一持有主 Surface 与前景 Surface，共享 EGL 上下文、噪声、透射率 LUT、雨雪图集与相位；每帧先主场景后前景层，或同 Surface 多 Pass。
- 删除 `CloudOverlayController` 独立线程、`overlayReady` 异步门控以及 `suppressCloudVeil`/`suppressPrecip`/`cloudCutProvider` 的双向联动；前景层始终挂载，无前景效果时输出透明。
- 暂停、滚动、切页、质量变化不再卸载前景层；前后台只停调度、保留最后一帧。

验收：日志中场景会话与前景通道各只创建一次；滚动与暂停/恢复后无重建；地球阴、雨、雪、暴雪页面截图连续稳定，文字遮挡关系保持。

### 批次 4：效果模型与渲染管线收口

- 新增纯 Kotlin `WeatherEffectPlan`，统一生成天空、云、雨雪、特殊现象与质量预算；GLES 主场景按此渲染。
- 默认 GLES 路径移除 AGSL VEIL、SoftWeatherVeil、软件回退对云和雨雪的重复绘制；`WeatherVeil` 仅保留其他天体必要的轻量现象或彻底并入场景管线。
- 其他天体粒子（尘、铁雨、甲烷雨等）并入同一场景线程或统一现象槽位，删除独立 `ParticleProgram` 生命周期。
- AGSL/软件回退仅作为启动时确定不可用设备的降级路径，使用与主路径相同的 `WeatherEffectPlan`，且运行期不切换。
- 视觉上做减法：云 1 到 3 层、降水 1 远层 + 1 近层、现象按条件出现，保持干净克制。

验收：逐一天体与条件清单检查视觉归属唯一；无重复云/重复雪/突然消失；`verify_all.py` 全量通过；更新守卫为新架构，删除或改写旧架构断言。

### 批次 5：Compose 图层与模糊解耦

- 删除场景容器上的 `fadeOutBottom`（Offscreen + DstIn）和 `graphicsLayer` 位移；改由着色器输出底部淡出与视差 uniform。
- 英雄区表面不再进入 Haze 捕获源；吸顶栏使用纯色半透明背景；如确需模糊，只允许对缓存快照做且明确降级。
- 检查 HorizontalPager 预组合逻辑：相邻页不再各自创建 GL 线程；切页时复用或延迟创建当前页会话；预热只预热 CPU 纹理数据，不创建多个 EGL 上下文。

验收：滚动出现吸顶栏、快速投掷、分页滑动、Sheet 打开关闭、旋转与前后台切换均无闪烁、无裁切、无特效消失；多页切换后内存与上下文数量不增长。

### 批次 6：清理、迁移与归档

- 删除不再使用的旧代码、旧开关、旧守卫与旧文档描述；保留的兼容入口明确标注。
- 更新 `docs/14`、`docs/19`、截图说明与性能记录；归档旧截图。
- 运行全量守卫与场景实机回归矩阵，分批提交。

## 7. 文件级改造清单

| 文件/模块 | 动作 | 说明 |
|---|---|---|
| `feature/weather/home/HomeScreen.kt` | 修改 | `WeatherSceneHost` 移出 LazyColumn；LazyColumn 首项仅占位与文字；移除场景相关 Haze 捕获；预组合页不建 GL |
| `feature/weather/home/HomeHero.kt` | 修改 | 只保留文字/温度/状态/点击与安全区；不再创建渲染线程、相位、质量选择、前景层 |
| 新增 `feature/weather/home/WeatherSceneHost.kt` | 新建 | 页面级场景宿主，固定 Hero 背景，管理 scroll 偏移、裁剪、前后台 |
| 新增 `core/renderer/SceneSession.kt` | 新建 | 会话状态机、相位、质量定档、Surface 绑定、最后帧缓存、单线程调度 |
| 新增 `core/renderer/SceneThread.kt` | 新建 | 统一主/前景渲染线程，共享 EGL 上下文与程序/纹理 |
| `core/renderer/GlesWeatherSurface.kt` | 精简/替换 | 删除 Composition 驱动的一次性线程创建与 `STATIC` 回退分支 |
| `core/renderer/GlesCloudOverlay.kt` | 合并/精简 | 移除独立控制器与线程；前景绘制并入 `SceneThread` 或同会话 Pass |
| `core/renderer/GlesRenderThread.kt`、`SkyProgram.kt`、`GlesShaders.kt`、`PrecipShader.kt` | 修改 | 增加底部淡出/视差/帧内缩放 uniform；按 `WeatherEffectPlan` 统一层与预算 |
| `core/scene/SceneRuntime.kt`、`ShaderScene.kt`、`SceneFallback.kt` | 修改 | 质量选择器退出主路径；明确回退只在启动决定；72px 回退移出 Home Hero；AGSL 与主路径共用 EffectPlan |
| `core/scene/SceneMask.kt` | 修改/停用 | Home Hero 不再用离屏 DstIn 遮罩；仅保留给非 Surface 场景的兼容用途或删除 |
| `core/designsystem/component/PinnedBlurHeader.kt` | 修改 | 去掉对场景 Surface 的 Haze 采样，改纯色半透明；保留其他无 Surface 页面的模糊能力按需 |
| `core/renderer/RendererRuntime.kt`、`RendererCapabilities.kt`、`RendererDiagnostics.kt` | 修改 | 设备档位与后端只选一次；日志区分创建、重建、销毁与表面丢失 |
| `core/renderer/ParticleProgram.kt`、`ParticleModel.kt` | 迁移/收敛 | 其他天体粒子并入统一场景；删除独立 EGL/计算路径或至少统一到单线程 |
| `scripts/audit_deep.py`、`scripts/tests/` | 修改 | 替换旧「多路径+质量切换」断言，新增会话保活、单线程、启动定档、禁止 STATIC 软件回退、外部 Surface 图层规则守卫 |
| `docs/14`、`docs/19`、`docs/screenshots/` | 更新 | 记录重构决策、验证数字与滚动稳定性截图 |

## 8. 待拍板事项与推荐选项

| 编号 | 决策 | 选项 | 推荐 |
|---|---|---|---|
| D1 | 是否保留文字上方 3D 云穿字前景层 | A：保留，收进同一会话/线程统一管理双 Surface，符合既有高山 3D 云穿字要求，但实现复杂度较高；B：砍掉前景 Surface 与文字遮挡，只保留单 Surface 主场景（云、雨雪都在文字下方），最接近简单小米式，BUG 面最小 | **A**（在保留已批准能力前提下彻底解决生命周期问题）；若用户明确把“简单稳定”置于文字遮挡之上，可选 B 并覆盖既有硬约束 |
| D2 | 质量策略 | A：启动设备分档固定，运行期不再自动降档；B：启动分档 + 仅渲染器内部最多一次降档并交叉淡入 | **A**（最简单，彻底消除滚动触发降档；低端直接以 LOW 启动，已有低端基准验证） |
| D3 | 场景布局 | A：Hero 区域固定背景 + 列表滚动驱动轻微视差与底部融入；B：全屏固定背景贯穿整个页面 | **A**（改动最小，保持现有排版与滚动体验） |
| D4 | 吸顶栏背景 | A：改用纯色半透明背景，不再模糊场景 Surface；B：保留模糊但只针对非 Surface 快照，额外维护成本高 | **A**（稳定且符合极简视觉） |
| D5 | 不兼容设备回退 | A：启动时一次性选 AGSL 回退，运行期不切换；B：彻底移除 AGSL，仅 GLES 不可用时显示静态渐变 | **A**（保留 API 33+ 可用回退，同时避免运行期切换闪烁） |
| D6 | 页面预组合场景 | A：只有当前页创建会话，相邻页仅静态色板占位，切页后淡入；B：当前页与目标页共用会话切换数据 | **A**（避免多 EGL 上下文与内存竞争） |

## 9. 验收标准

### 9.1 功能与视觉

1. 首页向下滚动到任意位置再滑回顶部：Hero 立即显示连续场景，不出现透明、黑块、块状云、特效突然消失或重新出现；相位与漂移连续。
2. 快速投掷、分页左右滑动、打开/关闭任意 Sheet、切前后台、旋转屏幕、开启减少动效：无闪烁、无重建闪烁，暂停时保持最后一帧。
3. 全部天气条件（晴、多云、阴、小雨、中雨、大雨、雷阵雨、小雪、大雪、暴雪及特殊天体现象）视觉归属唯一、层级稳定，接近现实且克制。
4. 任何时刻不再出现 72px 软件回退云层；不出现运行期 GLES/AGSL/软件路径切换。

### 9.2 日志与架构断言

1. 首次进入页面：`sceneSession=create` 一次；滚动离开再返回、暂停恢复、切页往返当前页不产生新的 `create`、`glInit` 或前景通道重建（按会话池策略，回到已缓存页也不重建）。
2. 滚动全程 `backend`/`quality`/`path` 日志不变。
3. 守卫测试可证伪旧实现：旧 `LazyColumn item 中的 GlesWeatherSurface`、`STATIC -> SceneFallback`、`overlayReady 翻转 suppressPrecip`、`Offscreen fadeOutBottom 包裹外部 Surface` 任一回归即失败。

### 9.3 性能与资源

1. host-GPU 高档：60fps，Janky 接近 0；低端 2 核 + BelowNormal 低档不劣于现有 v3.16 LOW 基准（P50 350ms / P95 700ms 相对值）。
2. 同屏只保留一个 EGL 上下文（若 D1-A：同一上下文最多两块 EGLSurface），噪声/图集/透射率 LUT 单份缓存。
3. 多页预组合不创建多个 GL 线程；后台切回恢复时间明显缩短，不出现冷启动级等待。

### 9.4 回归矩阵

- 场景：`earth_south_pole`（阴）、`earth_everest`（大雪）、`earth_typhoon`（中雨）、`earth_manaus`（小雨）、`mars_029`、`moon_017`、气态巨行星与深空天体各一。
- 动作：静置、向下滚动到底再滑回、快速投掷、左滑切页往返、打开 15 日与生活建议、切后台再返回、旋转、减少动效开关。
- 环境：host-GPU 模拟器 + 2 核 BelowNormal 低端基准；条件允许时补物理真机。
- 证据：每个场景至少首屏、滚动底部、返回瞬间、返回稳定四类截图；关键日志与帧耗时归档；不得使用假数据。

## 10. 风险与回滚

| 风险 | 影响 | 缓解 |
|---|---|---|
| Compose 与外接 Surface 布局/裁剪语义限制 | 裁剪或视差仍可能闪动 | 场景宿主放最外层固定容器；裁剪用 GL scissor 或父容器 clip 而非 Compose 变换；实现前先做最小原型验证 |
| 单线程渲染主+前景两 Surface 的 EGL 表面切换开销 | 中低端帧率下降 | 同一 EGL 上下文绑定不同 EGLSurface 绘制；预算内先测 host-GPU 与低端 2 核；必要时 D1-B 改单 Surface |
| 移除运行期自适应后部分真实机型帧率不足 | 低端掉帧 | 启动分档加入原始性能等级；允许用户可见的质量设置或重启生效，不在滚动时动态切换 |
| 移除 Haze 模糊影响视觉 | 吸顶栏风格变化 | 使用高不透明度纯色与渐变；视觉验收确认仍符合极简观测台风格 |
| 改造期间新旧路径并存 | 临时回归风险 | 按批次小步切换；每批全量守卫与滚动回归；旧代码在本批替换后立即删除，不长期保留开关分叉 |

回滚策略：每批独立提交、可单独回退；批次 1 到 3 不改视觉模型，只改生命周期与宿主，风险最低；批次 4 效果收口如出现视觉争议，可先回退该批而不影响稳定性修复。

## 11. 建议执行顺序

1. 用户确认第 8 节 D1 到 D6（若同意推荐项，即 A/A/A/A/A/A）。
2. 实施批次 0（守卫与日志）并提交，确保守卫能抓住旧实现的重建与降档问题。
3. 实施批次 1（场景移出 LazyColumn 与会话保活）→ 批次 2（质量定档与去除软件回退）→ 批次 3（合并前景控制权）→ 批次 4（效果模型收口）→ 批次 5（Compose 图层与模糊解耦）→ 批次 6（清理归档）。
4. 每批结束后在 host-GPU 与 2 核低端条件下执行滚动返回回归并归档证据，全部通过后收口。

---

附：本次审计未修改任何生产代码；用于复现的模拟器已停止清理，工作区仅新增本方案文档。
