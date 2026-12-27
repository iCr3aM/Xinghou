# 交互、过渡与切页性能审计：对齐小米天气（仅审计方案）

日期：2026-12-28
状态：仅审计与方案，未修改任何代码。
范围：目的地管理点击/返回、首页目的地横向切换、页面过渡动画、Compose/GLES 性能与小米天气 APK 相关实现。

## 0. 结论摘要

当前在骁龙 8 Gen 3 上仍出现切页卡顿、残留与过渡不一致，根因不是单点 GPU 性能，而是四类问题叠加：

1. **横滑没有真正的背景过渡，且存在两套渐隐遮罩**：GL 背景只在 `settledPage` 变化时硬切到新 `FramePlan`；页面拖动期间每页在 Hero 区域叠加 220ms 淡入/淡出的静态回退图，且静态回退渐隐范围 `0.58..1` 与 GL 的 `TransitionMask`（Hero 38% 时约 `0.195..0.464`）不一致。页面整体又叠加 `scale 0.96` 与 `alpha 1-0.35*distance`，边缘和半透明处透出旧 GL 背景，形成“残留/重影/硬切”。
2. **拖动期间存在全树重组风暴**：`targetPage` 变化触发全局 `LocalXinghouColors` 每帧插值 300ms，25 个文件、58 处颜色读取者随之每帧重组；Pager 页内直接读取 `currentPage / isScrollInProgress / settledPage` 导致拖动起止和跨页时多页重组；`LocalGlyphMotionPaused` 变化波及整页；`precomposeAhead` 最多预组合 5 个完整 LazyColumn 页面。
3. **目的地管理点击过渡由三套动画互相打架**：180ms 人为延迟后才开始；`NavHost` 的 fade+scale、`SceneHeroTransitionOverlay` 的静态图矩形插值、`SharedTransitionLayout` 的标题行共享元素同时运行且目标不同（整卡 vs 标题行 vs Hero 静态图）；返回首页时 `rememberPagerState()` 恢复旧页，`PagerSync` 再 `animateScrollToPage` 横向滚到新城市，与卡片放大同时发生；过渡层与首页内容在 composition 中读取每帧 `progress`，导致整页每帧重组。
4. **表面生命周期与预加载缺口**：管理页卡片只用静态 PNG，而小米为每个城市项预热 OpenGL 背景；`SceneSession.onDetach()` 不回报 `surfaceReady=false`，返回首页时不显示回退，新表面首帧还可能与 `setPlan` 竞态，出现旧场景/空白/弹出；已存在的 `requestSnapshot()` 完全未使用。

小米天气 APK（`com.miui.weather2 18.0.1.4-R`，versionCode 180001040）的 Dart AOT 字符串与资源证据表明，其核心不是单一华丽动画，而是：**先行预加载多个城市的 OpenGL 表面与动画几何信息（`preloadAllSurface*`、`HomeToCityListAnimationInfo`、`createAnimationInfo`）→ 点击时基于 renderBox 计算缩放/位移的弹簧过渡 → 首页与城市管理各自控制内容透明度/背景渐变/模糊与底部栏联动 → 横滑由 `setBgBoundaryOffsetX` 与底部栏 offset/scale/blur 跟手驱动 → 路由栈清理在跳转前完成**。

因此方案核心：**统一为一套过渡状态机；动画进度只走 draw/layer 阶段，不进入 composition；横滑由跟手背景快照/着色器过渡取代静态图淡入与整页缩放；管理页点击返回时先完成目标页定位与表面/快照预热，再执行单一路径缩放过渡；移除 180ms 延迟与重复的共享元素/导航缩放**。

---

## 1. 审计方法与边界

- 小米 APK：只读静态分析 `docs/ui_reference/xiaomi_weather.apk`。解包 ZIP，读取 `lib/arm64-v8a/libapp.so`、`libweather_app.so`、`flutter_assets` 清单、资源 ID 表（R.txt）与着色器目录；使用 `aapt2 dump badging` 读取版本。
- 未运行小米 APK：`libapp.so` 仅提供 `arm64-v8a` ABI，且依赖 HyperOS 服务；现有 x86_64 AOSP 模拟器无法直接运行，无法实机录屏验证其精确时长与弹簧参数。
- Dart AOT 已混淆：字符串常量与日志可读，类/方法名多为混淆名；精确的阻尼、刚度、时长、曲线控制点无法从静态字符串恢复。本文明确区分“证据事实”与“行为推断”，不虚构小米数值参数。
- 星候代码：只读审计 `HomeScreen.kt`、`ManageDestinationsScreen.kt`、`SceneHeroTransition.kt`、`XinghouNavHost.kt`、`SharedElement.kt`、`SceneSession.kt`、`WeatherSceneUi.kt`、`MotionTokens.kt`、`SelectionFeedbackPolicy.kt`、`ClimateForegroundOverlay.kt`、`SceneThumbnail.kt` 等。

---

## 2. 小米天气 APK 审计

### 2.1 技术栈与相关文件

| 项 | 证据 | 结论 |
|---|---|---|
| 包信息 | `aapt2 dump badging`：`package: name='com.miui.weather2' versionCode='180001040' versionName='18.0.1.4-R'` | 审计基线版本 |
| UI 框架 | `lib/arm64-v8a/libapp.so`（10,486,704 B）、`libhyper_os_flutter.so`（18,815,256 B）、`flutter_assets` | 页面/交互/转场主要发生在 Flutter + Dart AOT |
| 天气渲染 | `libhyper_opengl.so`、`libmglnative.so`、`flutter_opengl/assets/*.glsl`、`weather_android.json` | 城市项与首页均使用独立 OpenGL 天气引擎 |
| 原生层 | `libweather_app.so` 中 `overridePendingTransition` / `Scene_override_pending_transition` | 原生层主要承担系统 Activity/权限/深链过渡，城市管理主路径在 Flutter |
| 预加载/动画 API | `libapp.so` 字符串见 2.2 | 预热表面、每项动画信息、弹簧曲线、跟手背景边界偏移 |

### 2.2 目的地管理 ↔ 首页转场证据

以下均为 `lib/arm64-v8a/libapp.so` 中可读字符串（高置信度事实）：

| 字符串 | 证据含义（推断置信度） |
|---|---|
| `HomeToCityListAnimationInfo{scaleX: ` | 存在专门的“首页 ↔ 城市列表”动画信息对象，含 `scaleX` 等缩放字段（高） |
| `createAnimationInfo: renderBox is null or detached`、`createAnimationInfo: cityItemContext is unmounted`、`createAnimationInfo error:`、`cityItemContext is null` | 每个城市项在点击/转场时基于 `RenderBox` 与 `cityItemContext` 生成动画几何信息；布局未挂载/脱离时会放弃或降级（高） |
| `SpringCurveConfig(damping: `、`SpringCurveParams(damping: ` | 转场/动画使用可配置阻尼的弹簧曲线，而非单一固定 tween（高） |
| `fixedDuration: `、`enterAnim:`、`exitAnim:` | 存在固定时长与入/出场动画配置日志（中：可能同时用于兼容旧入口/系统动画） |
| `CityManager prepare enter gradient data.`、`CityManager createBgColor error=`、`CityManager bgColor=` | 进入城市管理前预先准备背景渐变色，避免进入时现算/闪色（高） |
| `home build: _contentOpacity=`、`fade_opacity` | 首页内容透明度参与转场状态控制，而非仅限于卡片图片缩放（高） |
| `homeBackdropFilter`、`initBackgroundBlur`、`background_blur_enable`、`gradientBlur`、`city_management_page appbar blur fallback enable, clipExpanded:`、`bottom_bar_nav_blur`、`bottom_bar_action_blur`、`bottom_bar_action2_blur` | 首页/管理页/底部栏存在背景模糊与渐变模糊，且有模糊能力回退逻辑（高） |
| `bottom_bar_nav_scale`、`bottom_bar_action_offset$` | 底部导航与底部操作栏在页面切换时参与缩放/位移联动（高） |
| `CityManagerItemOpenGlBg======>`、`deleteMajesticWeatherCityEngine  cityId:~` | 城市管理列表项拥有自己的实时 OpenGL 天气背景引擎，删除城市时释放对应引擎（高） |
| `preloadAllSurface startThread cityId`、`preloadAllSurface preloadCityIdList size`、`preloadAllSurface createSurface cityId`、`preloadAllSurface drawFirstFrame state='`、`PreloadState.`、`unPreload`、`_isEditModeHasPreload`、`_visibleOpenGl called, setting openGlVisible=true` | 首页/城市列表提前为城市列表批量创建 GL 表面、启动线程并绘制首帧；进入列表/编辑态会预加载，离开或删除时卸载（高） |
| `scrollToSpecificCardAnim`、`ScrollToSpecificCardWidget jump to specific card, index:` | 存在“定位到指定城市卡片”的动画/组件，保证目标卡片在转场前可见并对齐（高） |
| `_onCityManagerToHomeResult send UpdateSidebarCityEvent pageBeforeJump:`、`searchPageToHomeAndSkipCityManagement routeStack:`、`_onCityManagerClick: route not on top, cleaning route stack`、`_navigateToHomeWithoutAnimation` | 返回首页前先发送结果事件/更新选中项、清理路由栈；搜索直达首页可跳过城市管理；特定场景使用无动画跳转（高） |
| `allowRouteSnapshotting`、`The page is transitioning` | 路由快照与“页面转场中”状态有显式处理（中高） |
| `HomePage back debounced, ignore repeated back event, interval=`、`initFullScreenGestureMode`、`startBackGesture`、`cancelBackGesture`、`commitBackGesture` | 返回手势有防抖与全屏手势模式，返回进度有显式开始/取消/提交（高） |

### 2.3 首页横向切换相关证据

| 字符串 | 证据含义（推断置信度） |
|---|---|
| `HomePageView scrollable : `、`calculateHomeLayout screenWidth: ` | 首页使用自定义 `HomePageView`（非简单默认列表），按屏宽计算布局（高） |
| `onHomePageIndexWillChange: `、`onHomePageIndexChange index: `、`check page index,page: ` | 页面索引切换区分“即将改变”与“已改变”，并有索引合法性检查（高） |
| `setBgBoundaryOffsetX offsetLogical: ` | 拖动/切页时按逻辑偏移设置背景边界 offset，背景与页面跟手联动（高） |
| `PageCoverChangeExtension home pause` / `home resume`、`onHomePageDispose` | 首页被其他页面覆盖时暂停、恢复；首页销毁有专门清理（高） |
| `_visibleOpenGl called, setting openGlVisible=true` | 页面可见性变化时显式控制 OpenGL 可见与恢复（高） |
| 2.2 中的 `preloadAllSurface*` / `unPreload` | 横滑目标城市的 GL 表面/首帧在拖动前已准备好，不在滑动中新建 EGL/解码/首帧渲染（高） |

### 2.4 小米实现归纳（用于对齐的目标行为）

1. **点击城市 → 回首页**：点击瞬间即以该卡片 `RenderBox` 建立动画几何（`HomeToCityListAnimationInfo` / `createAnimationInfo`），使用弹簧曲线完成缩放/位移；首页内容透明度、背景渐变色、appbar/底部栏模糊与缩放协同；目标场景是**预热的真实 OpenGL 背景/已绘制首帧**，不是临时解码的静态图；跳转前完成路由栈清理与结果事件。
2. **城市管理列表卡片**：每张卡片有独立 OpenGL 天气背景引擎，并整体预热（`preloadCityIdList` 批量创面、画首帧）；删除城市释放引擎；目标卡片可被滚动定位（`scrollToSpecificCardAnim`），保证收起/放大动画有真实可用的源/目标矩形。
3. **首页横向切换**：自定义 `HomePageView` + 背景边界偏移（`setBgBoundaryOffsetX`）+ 底部栏模糊/位移/缩放随拖动联动；页面索引变化有 will-change/change 两个节点；首页被覆盖时暂停渲染、恢复时恢复；城市表面已预加载，不在滑动过程中创建。
4. **返回手势**：全屏手势模式 + 返回进度显式开始/取消/提交 + 连续返回防抖。

> 说明：以上为结构级、行为级证据；不包含小米私有图片/代码复用，也不声称可静态恢复精确弹簧阻尼/刚度值。

---

## 3. 星候现状代码审计

### 3.1 横滑残留与“没有过渡处理”

**问题链 A：背景与 Pager 拖动解耦，切换瞬间硬切**

- `HomeScreen.kt:273-274`：`activePageIndex = pagerState.settledPage`；`HomeScreen.kt:375` 将 `activePlan = pagePlans[activePageIndex]` 传给 `WeatherSceneHost`。
- `WeatherSceneUi.kt:248-250`：`LaunchedEffect(session, plan) { session?.setPlan(plan) }`。
- `SceneSession.kt:88-92`、`316-333`：`setPlan` 直接替换 `currentPlan`，下一次 `drawFrame` 直接绘制新计划，没有任何前后景混合/跟手插值。
- 结果：拖动期间 GL 一直是旧页场景；松手落位 `settledPage` 改变后整屏背景瞬时切换，视觉上没有横滑过渡。

**问题链 B：Hero 静态回退图与 GL 渐隐范围不一致，产生残留条带**

- `HomeScreen.kt:397`：`showStaticBackdrop = pagerScrolling || pagerState.settledPage != pageIndex`，只要开始横向拖动，所有已组合页面的 Hero 内都切换为 `StaticSceneBackdrop`。
- `HomeScreen.kt:587-589`：`fallbackAlpha` 在 `showStaticBackdrop` 变化时用 `tween(220)` 淡入/淡出；拖动开始后 220ms 才完全盖住，结束松手后再用 220ms 淡出 → 开始/结束必然有新旧图重叠的“残影期”。
- `HomeScreen.kt:640-645`：页内静态回退使用 `fadeOutProvider = { 0.58f to 1f }`；而 `WeatherSceneHost` 的 GL 使用 `TransitionMask.fadeRange(heroFraction, scrollFraction)`（`SceneTypes.kt:122-131`）。以 Hero 占屏高 38%、滚动 0 计算：
  - GL 渐隐区间约 `0.195..0.464`（屏高比例）；
  - 页内静态图渐隐区间为 Hero 的 `58%..100%`，即约 `0.220..0.380`（屏高比例）。
  - 两套区间在下半部完全不重合：GL 已开始淡出时静态图仍不透明，GL 完全淡出后静态图又提前消失，产生横向明暗带和残留。
- 静态回退只覆盖 Hero 区域（`HomePageContent` 的 hero Box 内），页面其余区域仍透出底层旧 GL 场景；切页缩放露出四边时全部显示旧场景。

**问题链 C：整页缩放/透明露出旧背景，直接制造“残留”**

- `HomeScreen.kt:398-409`：每个页面根 Box 每帧应用 `scale = 1 - 0.04*distance`、`translationY = 12dp*distance`、`alpha = 1 - 0.35*distance`。
- 当前页滑到 0.5 偏移时 alpha≈0.825；下一页滑到 0.5 时 alpha≈0.825，两者半透明叠加，同时缩小 2% 露出旧 GL 背景。横向拖动过程中视觉上是“两张半透明页面 + 旧背景透出”，不是干净的整页跟手切换，表现为残留、发灰、重影。
- 同时页面内容在 `HomePageContent` 内包含 LazyColumn 多卡片，整页层做 alpha/scale/translation 每帧变换会放大 GPU 合成与栅格化成本。

**问题链 D：回退渐变与底部遮罩重复计算**

- 根背景 `HomeScreen.kt:362-373` 每一帧根据 `currentPage/currentPageOffsetFraction` 重画三层渐变色；但 GL 表面全屏不透明，该层实际被遮挡，属于无效每帧绘制。
- 底部 scrim `HomeScreen.kt:437-466` 同样每帧读取拖动偏移重画四停靠渐变；Dock `HomeScreen.kt:467-476` 通过 `pageOffsetFraction` lambda 跟手（这部分方向正确，可保留并加强）。

### 3.2 横滑卡顿：Compose 重组与组合风暴

**3.2.1 全局颜色 CompositionLocal 每帧变化（最高优先级主线程热点）**

- `HomeScreen.kt:294-303`：`targetAccentArgb = remember(pagerState.targetPage, pageAccents)`；`animatedAccent by xinghouAnimateColorAsState(..., MotionTokens.Transition.color /* 300ms */)`；`sharedColors = remember(animatedAccent) { xinghouColors(animatedAccent) }`。
- `HomeScreen.kt:360`：`CompositionLocalProvider(LocalXinghouColors provides sharedColors)`。
- `Motion.kt:52-60`：`animateColorAsState` 每帧产生新 `Color`；`sharedColors` 每帧是新 `XinghouColors` 对象；`CompositionLocalProvider` 值变化会令所有读取者失效。
- 全仓统计：`LocalXinghouColors.current` 出现在 **25 个文件、58 处**，包括首页、Hero、Dock、各卡片、管理页、设置页、弹层等。
- 拖动过程中只要跨过 `targetPage` 判定或松手落位，300ms 内整个首页/预组合页/底部栏的所有颜色消费者每帧重组；与页面拖动、静态回退、GL 渲染叠加，8 Gen 3 也容易掉帧。这是“切换特别卡”的第一嫌疑。

**3.2.2 Pager 状态在 composition 中读取，拖动起止/跨页触发多页重组**

- `HomeScreen.kt:395-397` 在每个 Pager 页 lambda 中直接读取：
  - `pagerState.isScrollInProgress`；
  - `pagerState.currentPage != pageIndex`；
  - `pagerState.settledPage != pageIndex`。
- 这些读取位于 composition；开始拖动、跨过半页、松手结束都会让已组合的 3~5 个页面重组；`pagePaused` 与 `showStaticBackdrop` 作为参数变化进一步向下传播。
- `HomeScreen.kt:614`：`LocalGlyphMotionPaused provides (paused || pagerScrolling || listState.isScrollInProgress)`：拖动开始/结束时改变整个页面的 CompositionLocal，所有读取该 Local 的图标/动画一起重组。
- `HomeScreen.kt:660-663`：`showStaticBackdrop` 变化还引入/移除 `StaticSceneBackdrop` composable，并启动 `fallbackAlpha` 动画；开始与结束各一次组合变更。

**3.2.3 过度预组合与整页重量**

- `HomeScreen.kt:232-239`：`precomposeAhead` 在页数 ≤4 时为 `pages.size - 1`（最多同时组合 4 页），页数 >4 时为 `2`（最多同时组合 5 页）。
- 每个 `HomePageContent` 都是完整 `LazyColumn` + 多段卡片 + 多个 `LaunchedEffect`（如 Hero、clock 60s、滚动桥、foreground 动画循环）。虽 LazyColumn 只组合可见 item，但页面壳、状态、响应式计算、边框/阴影/Modifier 链和预组合成本仍随页数线性放大，低端机与高刷屏更明显。

**3.2.4 场景宿主与前景层双渲染路径争用**

- `WeatherSceneHost` 的 GL 线程以 Choreographer 每帧全屏绘制（`SceneSession.kt:271-304`）；当前 `applyCloudBank` 为最多 3 层云 × 每层 2 次纹理采样 + 噪声流动 + 雾/降水/前景；`FramePlanner` 每页 plan 组合于 `HomeScreen.kt:244-252`。
- `ClimateForegroundOverlay.kt:37-47` 在组合层用 `withFrameNanos` 每帧写 `time`，`Canvas` 每帧重建径向渐变/椭圆/线段（`drawCloudVeils`/`drawRainForeground`/`drawSnowForeground`/`drawGlassForeground` 内多处临时 list、Brush、Offset 计算），与 GL 线程同时占用 GPU/CPU。
- 拖动期间 `ClimateForegroundOverlay` 因 `pagerScrolling` 被暂停本身是对的，但该暂停是通过 composition 传参导致的重组；且无证据表明拖动期间暂停 GL 渲染或降频。切换帧同时要承担 GL 全屏绘制 + 页面层合成 + 静态回退离屏层，帧预算被挤压。
- `StaticSceneBackdrop` 在 `fadeOutProvider != null` 时使用 `CompositingStrategy.Offscreen`（`WeatherSceneUi.kt:93-95`）并以 `FilterQuality.High` 缩放 540×960 叠加图 + DstIn 蒙版；横滑时所有预组合页同时进入静态模式，离屏图层数量成倍增加。

### 3.3 目的地管理点击 → 首页过渡审计

**3.3.1 点击开始阶段存在人为延迟与主线程计算**

- `ManageDestinationsScreen.kt:411-438`：点击卡片后：
  - 立即在点击回调中同步执行 `pendingPlan = planFor(displayBody)`（`planFor` 内 `WeatherSceneAdapter.from + FramePlanner.plan`，还可能触发主题/色板计算）；
  - 随后 `scope.launch { delay(selectionFeedbackDelayMillis(motionEnabled)) ... }`，`SelectionFeedbackPolicy.kt:3-4` 为 **180ms**；
  - 180ms 后才调用 `weatherRepository.selectBody/addSavedBody`；再等 `selected` 与 `savedIds` 流更新（`Observe...` 在 `Dispatchers.Default`，`OfflineWeatherRepository.kt:105-119`），`LaunchedEffect`（`ManageDestinationsScreen.kt:166-179`）满足条件后才 `playExpand(source, plan)` 并 `onSelected()`。
- 用户实际感受：点按后先停顿约 180ms 甚至更久，然后才突然开始转场；这与小米“点击即建立动画信息并启动”的手感明显不一致。

**3.3.2 三套过渡机制同时运行且目标不一致**

1. `SceneHeroTransitionOverlay`（`XinghouNavHost.kt:162-165`、`SceneHeroTransition.kt:145-200`）：从被点卡片矩形插值到首页 `heroRect`，绘制的是 `StaticSceneBackdrop` 静态叠加图；`MotionTokens.heroExpand = tween(320ms)`（`MotionTokens.kt:24`）。
2. `NavHost`（`XinghouNavHost.kt:91-102`）：HOME 进入 `fadeIn(180ms) + scaleIn(0.985)`，MANAGE 退出 `fadeOut(180ms) + scaleOut(0.99)`。
3. `SharedTransitionLayout` + `sharedCityElement`（`XinghouNavHost.kt:84-108`、`SharedElement.kt:28-39`）：首页套在 `HomeHero` 标题 Row（`HomeHero.kt:150-155`），管理页套在整张 `ManagedDestinationCard`（`ManageDestinationsScreen.kt:470-476`，且只在 `(pendingSelectId ?: selected?.id) == body.id` 时才加）。共享元素 key 相同、目标边界分别取“标题行”和“整张卡片”。

结果：点击一张卡片时，同时发生：
- 卡片→Hero 的静态图矩形放大；
- 整张卡片→标题行的 Compose 共享元素缩放/变形；
- HOME 整页轻微缩放淡入、MANAGE 整页缩小淡出；
- 卡片本身在 MANAGE 页面并未淡出（行 alpha 动画只对 `COLLAPSE_TO_CARD` 生效，见 `ManageDestinationsScreen.kt:374-383`），在过渡期间作为完整卡片继续留在原地。
四种边界/内容不一致的动画叠加，视觉上必然“完全不一致”。

**3.3.3 返回首页时的 Pager 旧状态与二次滑动**

- `HomeScreen.kt:231`：`rememberPagerState(initialPage = initialPage, pageCount = ...)` 使用 Compose 默认 `rememberSaveable` 保存状态。
- `XinghouNavHost.kt:42-48, 113-137`：从 MANAGE 选城后 `navigate(Routes.HOME) { popUpTo(HOME) { inclusive=false }; launchSingleTop = true }`，会复用 HOME 路由保存的状态；Pager 恢复的是离开首页时的旧页面（城市 A），而 `selectedBody` 已是新城市 B。
- `HomeScreen.kt:307-354`：`PagerSyncSnapshot` 发现 `selectedId=B` 而 `settledPage=A`，走 `PagerSyncDecision.ScrollTo`，在 `motionEnabled` 时调用 `pagerState.animateScrollToPage(indexB)`。
- 结果：在卡片放大过渡播放期间，首页内容同时在执行一次 Pager 横滑动画（从 A 滚到 B）；由于 `activePageIndex` 仍取 `settledPage`，GL 场景也在滚动结束时再硬切一次；期间 `showStaticBackdrop` 又被 `pagerScrolling` 置为 true，每个可见页再叠一层静态 Hero 回退。用户看到的是：卡片放大 + 页面横移 + 静态图淡入淡出 + 背景最终硬切，完全无法成为“点击 → 放大 → 平滑进入目标城市”。

**3.3.4 过渡层与首页内容在 composition 中逐帧重组**

- `SceneHeroTransition.kt:180-199`：`val p = state.progress` 直接读在 composable 函数体，每帧重组整个转场层；内部 `StaticSceneBackdrop` 每帧重算 `Canvas`、尺寸、圆角、布局。
- `HomeScreen.kt:591-595`：`expandProgress = ... state.progress` 读在 `HomePageContent` composition；`heroTextAlpha` 随之每帧变化 → 整个 `HomePageContent`（含 LazyColumn、卡片、Hero）在 320ms 过渡内每帧重组。
- `HomeScreen.kt:660-661`：`heroTextAlpha` 用 `graphicsLayer` 设置；本可以只更新 layer，但计算在 composition 中完成，仍导致上游整页重组。
- 过渡层 `StaticSceneBackdrop` 若目标图未在 LRU 中，会走 `WeatherOverlayCache.load` 异步 IO 解码（`WeatherSceneUi.kt:58-71`），首次转场先出现无图渐变/柔光占位，再跳出图片，造成“闪一下”。

**3.3.5 收起过渡（首页 → 目的地管理）的额外问题**

- `HomeScreen.kt:283-288` 在返回前调用 `playCollapse(heroBounds, activePlan)`，但 `collapseTargetRect` 只有管理页选中卡片完成布局后才由 `onGloballyPositioned` 设置（`ManageDestinationsScreen.kt:456-469`）。
- `SceneHeroTransition.kt:155-161`：若目标矩形在 **140ms** 内未就绪就直接 `finish()` 放弃动画。
- 管理页首帧组合包含搜索索引构建、预览准备、LazyColumn 布局等；若选中城市不在首屏（列表已滚动或城市多），目标卡片还未组合/在屏幕外，`collapseTargetRect` 永远为零，收起动画必然缺失，只剩 NavHost fade/scale + 标题共享元素。
- 小米对应做法有 `scrollToSpecificCardAnim` / `ScrollToSpecificCardWidget` 先定位指定卡片，保证几何信息可用；星候没有这一步。

**3.3.6 表面生命周期、首帧竞态与 GL/静态切换**

- `SceneSession.kt:242-250`：`onDetach()` 只把 `attached=false`、`surfaceAttached=false` 并 `egl.detach()`，**没有回调 `callbacks.onSurfaceLost()`**。
- `WeatherSceneUi.kt:242-244, 294-301`：`WeatherSceneHost` 用 `!status.surfaceReady` 决定是否显示 `StaticSceneBackdrop`；`surfaceReady` 在离开首页时保持 true，返回首页时 `showFallback=false`，新 `AndroidEmbeddedExternalSurface` 附加前的空窗不会显示回退图。
- 返回首页时 `WeatherSceneHost` 的 `LaunchedEffect(session, plan) { session.setPlan(plan) }` 与 `onInit` 中 `session.attachSurface(...)` 可能竞态：`onAttach` 在 GL 线程先用 `currentPlan` 画首帧，若此时 `setPlan` 尚未投递，首帧画的是旧城市或旧天气，再下一帧切到新城市；表现为过渡中出现旧画面/闪跳。
- 管理页卡片缩略图 `SceneThumbnail` 只用 `FramePlanner.plan(..., QualityTier.LITE)` + `StaticSceneBackdrop` 静态图（`SceneThumbnail.kt:20-35`），没有实时 GL；放大到全屏后真实 GL 与卡片静态图细节/云形/亮度不一致，正是“看起来完全不是同一个东西”的另一来源；小米管理页卡片是 `CityManagerItemOpenGlBg` 真实 GL 背景。

**3.3.7 选中态副作用**

- 点击后 `pendingSelectId` 变化，目标卡片 `isSelected` 立即变化（边框 1.5dp + 左侧强调条），选中态驱动 `selectedScene`/`colors`/`pageBg`（`ManageDestinationsScreen.kt:154-156,196-197,222-225`）在动画启动时重算，管理页背景渐变可能瞬间变色，再叠加 NavHost 淡出，增加一次全页重组和颜色跳变。
- `PredictiveBack.kt:71-79` 在 composition 读取 `progress.value` 并生成 `graphicsLayer` 参数，预测返回手势期间整个被包裹页面每帧重组。

### 3.4 锁竞争/渲染路径补充

- `SceneSession.setPlan` 在运行中仅替换字段，下一帧直接生效；没有过渡期暂停/双计划/快照；`SceneSession.requestSnapshot()`（`SceneSession.kt:144-162`）已实现却无调用方，可直接改造成过渡快照/管理页预览预热能力。
- `SceneGlProgram` 在 `create()` 时一次性加载三张 1440×810 云端图与噪声/雪/雨纹理（`SceneGlProgram.kt:56-58`），切城市只改 uniform，不重传纹理——这是既有优点，应保留。
- 但在拖动/转场同时，`WeatherSceneHost` 仍以全速渲染旧场景，同时 Compose 正在做大量重组、离屏静态层合成和页面层变换；没有“被过渡层覆盖时暂停/降频 GL、只保留最后帧或目标快照”的机制。小米有 `PageCoverChangeExtension home pause/resume` 与 `openGlVisible` 显式控制。

---

## 4. 对齐小米的目标方案（仅方案）

### 4.1 交互规范（不复制小米样式，只对齐手感与结构）

**A. 目的地管理点击城市 → 首页**

- 点击即响应：卡片按压反馈立即触发；不设 180ms 全局等待；转场在按下/抬起同一帧启动。
- 目标感知：点击的是“城市卡片”，进入的是该城市的全屏首页；过渡应让卡片/其天气场景放大铺满屏幕，同时首页内容（标题、温度等）在场景基本铺开后柔和淡入/就位；管理页其余内容在后方轻微退场（缩放/淡出/模糊），而不是整张卡片凭空留在原位。
- 视觉连续性：卡片预览与首页场景使用同一真实场景画面（优先 GL 快照/预热画面），不得从静态 LUT 图突然变成 GL 实景。
- 返回/收起对称：首页标题回管理页时，首页场景收起至目标城市卡片；若目标卡片不在屏幕内，先无动画定位/预滚动到该卡片并等待其布局完成，再启动收起过渡，而不是 140ms 后直接放弃。

**B. 首页横向切换**

- 1:1 跟手：页面内容跟随手指，不缩放整页、不把整页降透明度、不露出底层旧场景；相邻页背景预先完整存在。
- 背景连续：背景随拖动偏移做视差位移 + 交叉淡化（或按方向边界移动），不是松手后硬切；底部 scrim/Dock 继续跟手并增加轻微的缩放/模糊联动（参考 `bottom_bar_nav_scale`/`bottom_bar_action_offset` 的结构思路，不自造夸张效果）。
- 无残留：去掉 Hero 局部静态图淡入淡出与两套渐隐区间；保证滑出页与滑入页背景都完整覆盖全屏，不出现旧背景从缝隙/透明区域透出。
- 松手收尾：使用与拖动速度衔接的弹簧/高效 cubic 落位；只切换一次状态（索引前后两个钩子），不在落位后再叠加 220ms 静态图淡出。

**C. 返回手势**

- 返回/预测返回与收起/放大使用同一过渡状态机与同一进度来源，只更新渲染层变换，不在 composition 读取 progress。

**D. 进入目的地管理**

- 进入管理页前准备背景渐变（对应小米 `CityManager prepare enter gradient data`），避免目标页背景从第一帧才现算；选中卡片如果在屏幕外，先定位后做收起或采用统一的轻量淡出降级，不出现“有时有动画、有时没有”的不稳定体验。

### 4.2 架构方案

#### 方案 1：唯一过渡状态机 `CityTransitionState`（替代三套并存）

- 统一管理三类过渡：
  - `EXPAND_CARD_TO_HOME`：管理页卡片 → 首页全屏；
  - `COLLAPSE_HOME_TO_CARD`：首页 → 管理页卡片（含预测返回进度）；
  - `NAV_DIM`：普通管理页入退场的轻量背景/内容变化（只保留一层，不再与 hero 过渡叠加 NavHost 的 `scaleIn/scaleOut`）。
- 状态字段（纯模型，可 JVM 单测）：
  - `direction`、`sourceRect`、`targetRect`、`progress`、`spring/animatable`、`gestureDriven`；
  - `sourcePlanId/targetPlanId`、`sourceSnapshot/targetSnapshot`、`sourceCorner/targetCorner`；
  - `contentRevealStart/End`（首页文字/内容淡入区间）、`scrim/blur` 等；
  - `phase`：Idle/Preparing/Running/Settled/Cancelled。
- 渲染：所有 `progress` 相关计算只通过 `Modifier.graphicsLayer { ... }` 或 `Canvas` 的 draw 阶段读取；`SceneHeroTransitionOverlay` 不再在 composable 体读取 `state.progress`、不再每帧变更 `size/offset` 触发 layout。改为固定全屏容器 + 内部 layer 变换；源/目标画面用固定尺寸的层缩放/平移/裁剪或 `GraphicsLayer` 变换，避免每帧重排与重组。
- 文字/内容透明度：首页 `heroTextAlpha` 等也放到 `graphicsLayer` lambda 读取 `Animatable` 值，避免 `HomePageContent` 重组。
- 删除/停用冲突机制：
  - 移除点击路径上的 `NavHost` `scaleIn(0.985)/scaleOut(0.99)` 与 `SceneHeroTransitionOverlay` 并存；普通页面只保留很轻的 fade/可选背景模糊，城市过渡只走 `CityTransitionState`；
  - 移除 `sharedCityElement` 在“整张卡片 ↔ 标题 Row”上的重复使用（或彻底改造成只服务于非场景的小元素，且不再与场景过渡同时运行）；城市过渡的共享对象是“场景/卡片整体”，不是标题行；
  - 保留 `PredictiveBack` 进度输入，但改为写入同一状态机的 `progress`，去掉 `PredictiveBack.kt` 在 composition 读取 `progress.value`。

#### 方案 2：点击/返回的准备与同步顺序

1. 点击卡片（用户点击目标一定可见）：
   - 立即记录源矩形（已有 `cardBounds`），并同步取得**已缓存的场景快照**（见方案 3）；不进行 `delay(180ms)`；
   - 先更新选中城市与保存列表（repository 写入可异步但不阻塞动画）；在内存中立即把首页 Pager 定位到目标页（`scrollToPage`/`snapToPage`，不 `animateScrollToPage`），并确保 `WeatherSceneHost` 目标 `plan` 在表面附加前已设置；
   - 启动 `CityTransitionState` 放大过渡；路由切换在同一帧或下一帧发生；
   - 过渡结束/首页稳定后再完成底层持久化（或持久化失败回滚但保持当前选中；不阻塞视觉）。
2. 返回管理页收起（首页标题点击/预测返回）：
   - 先确定目标管理页列表项：若选中卡片不在当前管理页列表视口内，进入管理页时用无动画 `scrollToItem` 定位到目标卡（或先以首页快照执行统一收起并让管理页列表滚动到目标位置），待其布局稳定（`onGloballyPositioned` 就绪，最多等布局而不是固定 140ms 后放弃）后启动收起；
   - 预测返回使用手势进度直接驱动同一状态；取消时回弹。
3. 页面索引同步：
   - 增加“选择来源”标记：来自目的地管理点击时，HOME 的 Pager 必须在**可见前**直接对齐到目标页（重置/恢复 state 后覆盖为 `selectedIndex`，不走 `animateScrollToPage`）；只有用户横滑或点击底部下一目的地时才更新选中并同步；
   - 检查 `PagerSyncPolicy` 单测，补“管理页选择返回不触发滚动动画”的纯函数决策。
4. 表面生命周期：
   - 修复 `SceneSession.onDetach()` 通知状态（`surfaceReady=false` / 或新增 `onSurfaceDetached`），避免返回首页时 `showFallback` 误判；`attachSurface` 同时带入要绘制的 `plan` 或先同步 `setPlan` 再 attach，禁止首帧用旧计划；或者过渡期间直接使用快照层，GL 在后台就绪后无缝接管（先画好首帧再显示，不在过渡中暴露 Surface 建链过程）。
   - 过渡覆盖期间可以让 GL 暂停绘制最后一帧/目标快照，过渡结束恢复；对应小米 `home pause/resume` 与 `openGlVisible` 控制。

#### 方案 3：场景快照/预览预热（解决静态与 GL 不一致、去除首帧空白）

- 首选复用已实现的 `SceneSession.requestSnapshot(callback)`：
  - 进入目的地管理页或选中变化时，在 GL 线程为卡片/相邻页面生成**缩小的场景快照**（例如 270×585 或 360×780，ARGB_8888 约每张 0.6–1.1MB），存入 LRU（建议上限 4–6 张，约 3–7MB），供管理页卡片预览与转场起止画面使用；
  - 首页自动预取下一条/上一条目的地的快照；横滑时直接用两张全屏快照跟随拖动做边界平移/交叉淡化；
  - 落位后 GL 绘制目标 `FramePlan`，在快照层下方对齐同一帧内容，再移除快照层（或 1 帧内无缝切换），避免硬切与残影；
  - 管理页卡片预览从 `SceneThumbnail` 静态 LITE overlay 升级为快照（无快照时回退现有静态图），保持零额外 EGL 会话，不违背现有“单页面单会话”架构。
- 备选：离线烘焙更高分辨率全屏静态图（资产预算不设限可支持），但始终不如运行时 GL 快照与实时场景完全一致；作为无 GL/STATIC 档位回退更有价值。
- 预加载时机：
  - 进入管理页时，为可见/相邻城市准备快照或复用缓存；
  - 进入首页后空闲时预生成相邻页快照；
  - 避免在点击回调内同步解码/生成，所有快照在后台/GL 线程完成，点击只取缓存。

#### 方案 4：横滑背景跟手方案（三选一，推荐 A）

- **A（推荐）：跟手快照层 + 单 GL 后台切换**
  - Pager 拖动时：使用当前页/相邻页的**全屏背景快照**，按拖动偏移做整页横向移动 + 背景视差（例如背景层 0.85–0.92 倍位移）+ 轻微交叉淡化；页面内容（标题/卡片/列表）跟随 Pager 原速移动，不做整页缩放/透明度衰减；背景层始终不透明，无旧 GL 透出。
  - GL 线程可在拖动期间暂停（保留最后帧），落位时以目标 `FramePlan` 绘制一帧并替换快照；因为 GL 首帧与快照同源（由同一渲染器生成），切换无跳变。
  - 优点：主线程只移动现有层；不增加第二个 EGL；不双倍全屏着色器成本；在 8 Gen 3 与低端机都更可控。
  - 需要：`requestSnapshot` 输出缩小版全屏帧；LRU/内存预算；首帧/页面首次进入快照生成策略（冷启动可为当前页直接 GL，预生成只服务相邻页）。
- **B：着色器内双计划混合**
  - `SceneSession` 保存 `fromPlan/toPlan`，`SceneGlProgram` 在拖动期间同时计算两套场景并按偏移混合/视差；视觉最连续，但全屏片元成本至少翻倍（当前体积云已经是多层双采样），高刷/低端机风险高，且需要重写大量 uniform 结构；不推荐作为首选，可作为后续仅 HIGH 档实验项。
- **C：小米式多 GL 表面预加载**
  - 为首页与每个管理卡片/相邻城市维护独立 EGL/线程/Surface（`preloadAllSurface` 模式）；最接近小米实现但内存、EGL 上下文、线程数、功耗和生命周期复杂度最高，违反现有“单页面仅一个 SceneSession/单线程”的既定架构约束；不推荐直接采用，除非 A/B 经实机验证仍不达标且用户明确放宽架构。

#### 方案 5：Compose 重组隔离与主线程减负

1. **消除全局颜色每帧动画**：
   - 取消把 300ms 动画中的 `XinghouColors` 通过 `LocalXinghouColors` 下发给整个 Home 子树的做法；
   - 页面切换时颜色变化改为：页面内使用各自静态 `XinghouColors`（按 body 计算并缓存）；仅需要强调色的少量元素（如 Dock 选中点、强调线、可点击强调文字）在 draw 阶段或单独小 Composable 中读取动画色；或直接在 `PageUi` 中保留颜色并在拖动期间不做颜色动画，落位后一次性切换（可配 120–160ms 仅作用于少量强调元素）。
2. **Pager 状态读取移出 composition**：
   - 页面层 `graphicsLayer` 内的偏移计算保留在 layer lambda；
   - 页面暂停/显示状态改用 `State<Boolean>` 在 `LaunchedEffect`/`snapshotFlow` 或 `derivedStateOf` 中消费，不把 `pagerScrolling/currentPage` 作为 composition 参数传给每页；
   - 去掉 `LocalGlyphMotionPaused provides ( ... pagerScrolling ...)` 的全树 provider 变更，改为由图标/动效组件自身在需要时读取一个稳定的“是否允许动画”State，或用 `MotionPolicy` 在非活动页不启动动画；至少确保拖动起止不触发重组合。
   - `pagePaused` 不再包含 `pagerState.currentPage != pageIndex` 的 composition 读取；非活动页暂停可通过 Pager 组合作用域/lazy 预组合或动画自身生命周期自然处理。
3. **移除横滑静态回退开关**：
   - 删除 `showStaticBackdrop = pagerScrolling || settledPage != pageIndex` 与 `fallbackAlpha` 动画；`StaticSceneBackdrop` 仅作为 GL 未就绪/STATIC 降级的冷启动兜底（且全屏、与 GL 同一 TransitionMask），不再参与 Pager 拖动。
4. **预组合和页面成本收敛**：
   - `beyondViewportPageCount` 降到 1（相邻各 1 页，共 3 页）作为起点；配合全屏快照，无需预组合 5 个完整 LazyColumn；
   - `pagePlans` 按 `bodyId + 条件/时刻/tier` 缓存；`pages` 变化时只算新增 body，不在组合期间对全列表重算；把 `FramePlanner.plan` 产出于后台/remember 缓存；
   - 非活动页只组合 Hero 骨架或延迟组合下方列表项（配合 `LazyColumn` 首屏项数控制），等页面即将激活再补齐；避免初始 5 页的全量 Modifier 图与动画节点。
   - `WeatherSceneHost` 的 `visible = scrollBridge.heroVisible.value` 读取移出 HomeScreen composition，改用 `State` 传入或 `derivedStateOf` 驱动 session；根背景 `drawBehind` 在 GL 正常使用时跳过或只供回退使用。
5. **前景层与渐变/纹理预算**：
   - `ClimateForegroundOverlay` 的每帧 `withFrameNanos` 动画改为仅在活动稳定页运行；拖动/转场期间暂停且不引起重组（动画循环内部检查 `paused` 状态，不依赖 composition 参数重跑）；不在每次 draw 中创建新 `Brush`/临时 List，预计算粒子参数/复用 Paint 或移入 GL 前景 pass；若仍超预算，则低档位减少 puff 数与渐变层数。
   - 对照小米 `uQuality`/低端静态精灵回退：明确 HIGH/MEDIUM/LOW/LITE 在转场期间的降载策略（例如转场使用快照，GL 暂停），而不是在运行期切换渲染器。
6. **预测返回**：
   - `PredictiveBack.kt` 把 `graphicsLayer` 参数读取改为在 lambda 中读取 `progress.value`（或改用 `Animatable.asState()` 在 layer 中消费），避免整页每帧重组；将返回进度直接写入统一 `CityTransitionState`。

#### 方案 6：目的地管理页预览与转场视觉对齐

- 管理页卡片背景从 `StaticSceneBackdrop`（静态叠加图 LITE）升级为方案 3 的场景快照（首帧/预加载），无快照时回退静态图；目标卡片被点击时直接使用该快照作为过渡源，保证源 = 目标场景一致。
- 进入管理页前预计算 `pageBg` 渐变色，选中的城市变更时不要在过渡启动瞬间重算整页背景（先维持旧背景，或随过渡同步渐变）；卡片选中高亮可在按下时立即变化，但不再触发整页 `colors` 重算。
- 列表项进入动画 `xinghouAnimateItem()` 与过渡行透明度用 layer/draw 控制；点击过渡开始后避免同时做 stagger。
- 底部 Dock：继续保留跟手偏移，可增加缩放/模糊由同一个 `pagerOffset` 驱动（参考 `bottom_bar_nav_scale`/`bottom_bar_action_offset`），但所有读取在 graphicsLayer/draw 阶段；不新增每帧 CompositionLocal。
- 过渡动画参数：
  - 小米精确阻尼/刚度不可从 APK 字符串恢复；建议先采用一组便于调校的共用 token（示例初值：位置/圆角/缩放使用 `spring(dampingRatio≈0.86–0.90, stiffness≈380–520)`；内容透明度使用 180–240ms `CubicBezier(0.22,1,0.36,1)`；禁止固定 180ms 点击延迟），然后只在 8 Gen 3 实机用逐帧录屏对照小米手感微调，调完写回 `MotionTokens` 与单测。

#### 方案 7：表面与生命周期修正

- `SceneSession.onDetach()` 后主线程通知 `surfaceReady=false`（或新增 `onSurfaceDetached` 回调），保证 `WeatherSceneHost` 在返回首页时正确显示回退/快照，直到新表面首帧完成；`attachSurface` 首帧前确保 `currentPlan` 已是最新计划（把 plan 作为 attach 参数或主线程同步更新后再 attach），避免旧计划首帧。
- 过渡层覆盖期间允许 GL 会话暂停绘制（`setPaused(true)` 或专用 `setCovered(true)`），过渡结束后恢复；避免在过渡/拖动时旧场景继续全速渲染争用 GPU。
- 保留跨路由 `WeatherSceneSessionHolder` 复用 EGL 上下文/纹理的既有设计（这是优于重新创建的优点），但用快照/暂停覆盖返回过程中的空窗，确保首帧可见即可用。

---

## 5. 性能预算与验证方案

### 5.1 实机指标（8 Gen 3 为当前用户基准，另保留低端基准）

- 用 `Perfetto` / `Choreographer` / `JankStats` / `adb shell dumpsys gfxinfo com.xinghou.weather framestats` 采集：
  - 目的地管理点击 → 首页落稳；
  - 首页连续横滑 5 次（含快速 fling、半途取消回弹）；
  - 首页 → 管理页收起；
  - 预测返回手势取消/提交；
  - 首页列表上下滚动与静止对比。
- 通过标准（建议）：
  - 转场关键帧无 > 32ms 的帧；滚动/拖动 p95 帧时间低于 16.6ms（120Hz 设备按 8.3ms 目标分档评估），不出现连续 3 帧超预算；
  - 点击到动画首帧延迟 < 1 帧（消除 180ms 延迟）；
  - 过渡结束后无旧场景/旧页/静态图残影，连续录屏逐帧检查无硬切；
  - GL 线程/主线程/RenderThread 各阶段耗时记录；管理点击过渡主线程耗时明显下降，无每帧整页重组。
- 低端基准仍按项目既定口径：2 核 + CPU 节流模拟器/设备，验证 LITE 降级与快照复用不超内存预算。

### 5.2 内存与资产

- 场景快照：建议缓存上限 4–6 张（270×585 约 0.6MB/张；360×780 约 1.1MB/张），总预算 ≤8MB；超限 LRU 淘汰，首屏与相邻页优先。
- `WeatherOverlayCache` 现有 LRU 12 张 540×960（未压缩位图约 2MB/张，理论约 24MB）需纳入内存统计；若升级为真实 GL 快照，可降低静态 overlay 预解码数量或按需解码。
- 不在过渡路径做 PNG 解码/IO；所有资源在进入页面前后空闲时准备，并在切页前完成。

### 5.3 回归守卫（方案落地阶段再实现）

- JVM 纯函数测试：
  - `CityTransitionState` 进度、目标矩形缺失降级、取消/提交、预测返回进度；
  - `PagerSyncPolicy` 增加“来源=管理页选择时不得产生 ScrollTo 动画”的决策断言；
  - 页面索引直接对齐 vs 用户横滑同步的纯函数。
- 静态守卫：
  - 禁止 `SceneHeroTransitionOverlay` / 过渡层在 composition 读取 `state.progress`（要求出现在 graphicsLayer/draw lambda）；
  - 禁止 `LocalXinghouColors` 由逐帧动画驱动（或禁止 `xinghouAnimateColorAsState` 结果直接提供给全局 `LocalXinghouColors`）；
  - 禁止 `Page` 回调中再用 `settledPage` 决定 `activePlan` 而无法过渡（如引入新过渡 API，守卫改为检查使用过渡计划）；
  - 禁止 `selectionFeedbackDelayMillis` 在点击动画路径阻塞启动（改语义/删延迟）；
  - 禁止 `sharedCityElement` 与场景 Hero 过渡同时挂在同一路由/元素上；
  - `onDetach` 后必须有 `surfaceReady=false` 语义；`attachSurface` 首帧计划必须与当前选择一致；
  - `Pager` 拖动路径禁止 `showStaticBackdrop` 式页内淡入回退与不匹配的 `fadeOutProvider`。
- 实机验收：
  - 8 Gen 3 实机录屏/逐帧截图（管理点击、返回、横滑起停、取消、预测返回）；
  - 无假数据、无旧场景/残影/黑帧；保留切换前后城市场景连续性对比；
  - 关键链路不卡死，低端档位与 STATIC/GL 回退仍可用。

---

## 6. 分阶段实施建议（待确认后执行）

> 仅列方案，不包含本次代码修改；按推荐顺序，每批验证通过即提交、不 push。

- **R1 过渡单一化与同步（最高优先）**
  - 目的：先消除“点击后等待/先旧页再横滑/多动画打架”。
  - 范围：`SceneHeroTransition`、`XinghouNavHost`、`SharedElement`、`ManageDestinationsScreen` 点击/返回流程、`HomeScreen` Pager 同步、`SceneSession`/`WeatherSceneUi` 表面生命周期、`SelectionFeedbackPolicy`。
  - 产出：唯一 `CityTransitionState`；点击即启动；管理页选城返回时首页 Pager 直接对齐目标页；删除 180ms 阻塞延迟、移除重复 NavHost scale 与标题共享元素；修复 `surfaceReady`/旧计划首帧；接入预热快照。
- **R2 横滑跟手背景与去残留**
  - 目的：消除残留、硬切与整页缩放假象。
  - 范围：`HomeScreen` Pager 页层、`WeatherSceneHost`、GL 快照缓存、`SceneSession.requestSnapshot` 接入、删除 `showStaticBackdrop` 拖动回退与 `fallbackAlpha`。
  - 产出：全屏跟手快照/视差背景；拖动期间暂停 GL 或保留后台帧；统一 `TransitionMask`；移除整页 alpha/scale 衰减。
- **R3 重组风暴治理**
  - 目的：解决 8 Gen 3 主线程掉帧。
  - 范围：`HomeScreen` 颜色 provider、Pager 状态读取、`LocalGlyphMotionPaused`、`precomposeAhead`、Page plan 缓存、根/底部背景绘制、`PredictiveBack`、`ClimateForegroundOverlay` 暂停机制与分配优化。
  - 产出：拖动/过渡期间不改全局 CompositionLocal；不在 composition 读 Pager/过渡进度；相邻页预组合收敛；前景动画仅在活动页稳定时运行；移除被 GL 遮挡的无效全屏渐变重画。
- **R4 管理页视觉与预热对齐**
  - 目的：让管理页卡片与首页是同一真实场景，动画稳定一致。
  - 范围：`SceneThumbnail`/`ManagedDestinationCard`、管理页背景渐变预准备、选中卡片定位滚动、卡片进入 stagger、底部栏/模糊联动、`MotionTokens` 调校。
  - 产出：卡片使用预热快照；收起前定位目标卡片并等待布局（不固定 140ms 放弃）；背景渐变预计算；统一弹簧/透明度 token。
- **R5 GPU/内存与低端回退**
  - 目的：验证新方案在高刷与低端都稳。
  - 范围：体积云着色器/前景层成本测量；快照与 overlay 内存预算；低端档位快照分辨率/前景降级；GL 过渡期间暂停/恢复调度；清理无用绘制。
  - 产出：8 Gen 3 主线程/RenderThread/GL 线程帧时间报告 + 低端节流基准报告。
- **R6 交叉审计与守卫收口**
  - 目的：防回归。
  - 范围：新增 JVM 纯函数测试与静态守卫、实机逐帧截图/录屏归档、文档更新、全量 `verify_all`。
  - 产出：无旧 BUG 回归、无新 BUG、守卫全绿、工作区干净。
- 各批不改变既有产品口径；跨模式共用内核不变；如实现中遇到阻碍，记录到文档，不擅自改口径。

---

## 7. 需用户拍板事项

1. **目的地管理点击过渡的主方案**
   - A（推荐）：对齐小米“卡片/场景整体放大为首页”的单一路径缩放 + 内容交叉淡入；删除现有 Hero 静态叠加、标题共享元素、NavHost scale 三套并存。
   - B：保留现有“卡片→Hero 局部容器”的视觉叙事，只修复为单一状态机并消除其他冲突（改动较小，但与小米整页缩放手感不同）。
2. **横滑背景过渡实现**
   - A（推荐）：跟手全屏场景快照 + 单 GL 后台切换（性能/内存最可控，不增加 EGL 会话）。
   - B：着色器内双计划混合（视觉最连续，但当前体积云双采样下全屏成本可能翻倍，需实机评估）。
   - C：小米式多 EGL Surface 预加载（最接近小米，但内存/线程/生命周期复杂，突破现有单会话约束）。
3. **目的地管理卡片预览**
   - A（推荐）：使用与首页同源的运行时 GL 快照（预热缓存，点击缩小/放大都一致）。
   - B：继续使用静态 LITE 叠加图（零 GL 成本，但与首页真实场景存在细节/亮度差）。
4. **参数调校方式**
   - A（推荐）：先按推荐初值落地，再在 8 Gen 3 实机上逐帧录屏对照小米手感，仅调 `MotionTokens`（不靠猜固定数值）。
   - B：先直接固定一组参数不再调校（不建议）。

---

## 8. 证据与引用索引

### 8.1 小米 APK 证据

- 包信息：`aapt2 dump badging docs/ui_reference/xiaomi_weather.apk` → `com.miui.weather2 18.0.1.4-R (180001040)`。
- `lib/arm64-v8a/libapp.so` 可读字符串：
  - 转场几何/弹簧：`HomeToCityListAnimationInfo{scaleX:`、`createAnimationInfo: renderBox is null or detached`、`createAnimationInfo: cityItemContext is unmounted`、`cityItemContext is null`、`createAnimationInfo error:`、`SpringCurveConfig(damping:`、`SpringCurveParams(damping:`、`fixedDuration:`。
  - 列表项实时背景/预加载：`CityManagerItemOpenGlBg======>`、`deleteMajesticWeatherCityEngine  cityId:~`、`preloadAllSurface startThread cityId`、`preloadAllSurface preloadCityIdList size`、`preloadAllSurface createSurface cityId`、`preloadAllSurface drawFirstFrame state='`、`PreloadState.`、`unPreload`、`_isEditModeHasPreload`、`_visibleOpenGl called, setting openGlVisible=true`。
  - 管理页/首页联动：`CityManager prepare enter gradient data.`、`CityManager createBgColor error=`、`CityManager bgColor=`、`CityManager _onBackClick`、`home build: _contentOpacity=`、`fade_opacity`、`homeBackdropFilter`、`initBackgroundBlur`、`background_blur_enable`、`gradientBlur`、`city_management_page appbar blur fallback enable, clipExpanded:`、`bottom_bar_nav_blur`、`bottom_bar_action_blur`、`bottom_bar_action2_blur`、`bottom_bar_nav_scale`、`bottom_bar_action_offset$`。
  - 路由/定位/手势：`scrollToSpecificCardAnim`、`ScrollToSpecificCardWidget jump to specific card, index:`、`_onCityManagerToHomeResult send UpdateSidebarCityEvent pageBeforeJump:`、`searchPageToHomeAndSkipCityManagement routeStack:`、`_onCityManagerClick: route not on top, cleaning route stack`、`_navigateToHomeWithoutAnimation`、`allowRouteSnapshotting`、`The page is transitioning`、`HomePage back debounced, ignore repeated back event, interval=`、`initFullScreenGestureMode`、`startBackGesture`、`cancelBackGesture`、`commitBackGesture`。
  - 首页横向：`HomePageView scrollable :`、`calculateHomeLayout screenWidth:`、`onHomePageIndexWillChange:`、`onHomePageIndexChange index:`、`check page index,page:`、`setBgBoundaryOffsetX offsetLogical:`、`PageCoverChangeExtension home pause` / `home resume`、`onHomePageDispose`。

### 8.2 星候代码位置

- 首页 Pager/颜色/回退：`feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt:231-303, 307-354, 360-434, 437-477, 587-663`。
- 管理页点击/共享元素/预览：`feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt:142-189, 243-266, 353-478, 630-873`；`core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SceneThumbnail.kt:20-35`。
- 转场/共享元素/导航：`core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SceneHeroTransition.kt:52-200`；`core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SharedElement.kt:20-39`；`app/src/main/java/com/xinghou/weather/XinghouNavHost.kt:42-103, 126-165`；`feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt:150-155`；`core/designsystem/src/main/java/com/xinghou/core/designsystem/component/PredictiveBack.kt:23-82`。
- 场景/GL/状态：`core/weatherscene/src/main/java/com/xinghou/core/weatherscene/WeatherSceneUi.kt:229-302`；`core/weatherscene/src/main/java/com/xinghou/core/weatherscene/gl/SceneSession.kt:88-92, 139-162, 242-333`；`core/weatherscene/src/main/java/com/xinghou/core/weatherscene/gl/SceneGlProgram.kt:56-58`。
- 动画与延迟/前景：`core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/MotionTokens.kt:18-28`；`core/domain/src/main/kotlin/com/xinghou/core/domain/selection/SelectionFeedbackPolicy.kt:3-4`；`feature/weather/src/main/java/com/xinghou/feature/weather/home/ClimateForegroundOverlay.kt:29-86`；`core/data/src/main/java/com/xinghou/core/data/OfflineWeatherRepository.kt:105-129`。
