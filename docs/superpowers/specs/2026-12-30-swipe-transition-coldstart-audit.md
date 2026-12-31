# 横滑位移、层次过渡与冷启动性能审计：对齐小米天气（详细审计与落地方案）

日期：2026-12-30
基线：`HEAD = 1487e76`（已含 12-30 00:18/00:28 的前景云幕与木星卡片修复）
输入：用户 5 张实机截图（20:32–20:36）、小米天气 APK `docs/ui_reference/xiaomi_weather.apk`（`com.miui.weather2 18.0.1.4-R`）、星候现行源码与模拟器冷启动实测。
状态：已分批落地并通过交叉审计与随机模糊测试。实现计划：`docs/superpowers/plans/archive/2026-12-30-swipe-transition-coldstart.md`（已归档）。

---

## 0. 结论摘要

1. **滑动前位置变化**：图 1→图 2 的像素配准显示标题/Hero/预警/预报整块水平位移约 **-8px（约屏宽 1.6%）**，而底部 Dock 位移为 0。说明是 `HorizontalPager` 的 `currentPageOffsetFraction` 残留（落位/回弹动画尚未归零或被同步逻辑再次触发），不是内容自身排版漂移。模拟器静止状态 `home_list=[0,0][1080,2340]` 稳定，问题出现在有交互残留/外部选中同步的瞬间。
2. **横滑中间缝隙（图 3）**：现行实现把两张全屏页面 1:1 并排平移，前景云幕/文字/卡片随各自页面整体移动，在页边界形成硬竖线；`PageSwipeBackdrop` 只是把两张定格帧按 `overscan=8%` 平移后线性交叉淡化，没有小米的「旧天气先按深度淡出 → 新天气再按深度淡入」层次感。
3. **冷启动慢**：模拟器冷启动 `Displayed +773~935ms`、`glInit#1 initMs=81ms`、`surfaceAttach 1080×2340`，首帧后立刻 `Choreographer: Skipped 34 frames`（约 566ms 主线程阻塞）；叠加 760ms+260ms 开屏动画，实际可交互约 2s+。根因是 `XinghouNavHost` 在开屏遮罩下已完整组合首页（10 个目的地）、纹理/目录解析/首帧与开屏动画争抢同一启动窗口。
4. **木星卡片与首页样式不一致（图 4/5）**：截图拍于 12-29 20:36，早于用户 12-30 00:18 的 `b39b809`（已修 `gasDeckScene` 宽幅坐标与 `opaqueCard` 分支）。当前 HEAD 已改善大红斑比例，但**卡片与首页仍不是同一投影口径**：卡片走 `opaqueCard=1` + `y=uv.y` 全幅映射，首页走 `y=uv.y*1.85` 上半幅映射；且 `applyCloudBank` 的 `tileW = tileH*1.7778/aspect` 随视口宽高比改变云纹密度，`SceneThumbnail` 定格帧 `timeSeconds=0f` 与首页动画相位不同。需要统一「同一世界坐标 + 同一相位」口径。
5. **管理页点击卡顿**：180ms 延迟已移除，但缓存 LRU 仅 6 张，`10/10` 目的地场景在管理页/首页之间来回淘汰，点击下方卡片时会现渲染两张 FBO 定格帧；过渡仍是「矩形放大 + 两张平图交叉淡化」，没有小米的「预热真实 GL 首帧 + 内容透明度分层 + 背景渐变/模糊协同」的丝滑手感。

---

## 1. 五项截图的逐项证据

| 图 | 现象 | 量化/代码证据 | 根因归类 |
|---|---|---|---|
| 图 1 / 图 2 | 未主动横滑，整页内容水平偏移 | 像素垂直/水平配准：最佳 `dy=0`、`dx≈-8px`；Dock 区 `dx=0`；`HomeScreen.kt:457` `HorizontalPager` 与 Dock 分属不同布局层 | `pagerState.currentPageOffsetFraction` 残留 / `PagerSyncPolicy` 触发的 `animateScrollToPage` 未彻底归零 |
| 图 3 | 横滑中间有硬竖缝、无淡出淡入层次 | 左半金星、右半冥王星在 x≈245 处硬切；`PageSwipeBackdrop.kt:63-93` 仅位移+线性交叉淡化；`ClimateForegroundOverlay.kt:83-105` 前景云幕/降水挂在每页内部随页平移 | 缺少小米式「背景边界偏移 + 深度分层淡出/淡入 + 全局前景层」 |
| 图 4 / 图 5 | 木星卡片与首页云带、大红斑观感不同 | `SceneShaders.kt:741-824` 卡片 `opaqueCard=1`、`y=uv.y`，首页 `y=uv.y*1.85`；`framePlanner` 同 plan 但 `uAspect` 3.06 vs 0.46；`SceneGlProgram.renderSnapshot` `timeSeconds=0f` | 宽高比映射与动画相位未统一；卡片/首页采样了同一着色器的不同视口切片 |
| 图 4 | 管理页 `已添加 10/10` | `WeatherSceneSnapshotCache.DEFAULT_MAX_ENTRIES=6`；首页预取相邻 3 张竖屏帧 + 管理页可见 5 张卡片帧 > 6 | 缓存容量按张数而非字节预算，导致跨页面 FBO 淘汰 |
| 图 1/2 | 预警显示「已生效 / 12月31日 06:31 结束」 | `AlertPresentation.kt` 已在上一轮改为发生时刻锚点，实机确认生效 | 已修复，无回归 |

---

## 2. 小米天气 APK 最详细解包审计

### 2.1 包与渲染栈（实证）

- `docs/ui_reference/xiaomi_weather.apk`：`com.miui.weather2 18.0.1.4-R`，`versionCode=180001040`，2141 个 ZIP 条目。
- 核心库：`lib/arm64-v8a/libapp.so`（10,486,704 B，Flutter + Dart AOT）、`libhyper_os_flutter.so`（18,815,256 B）、`libhyper_opengl.so`、`libmglnative.so`、`libweather_app.so`（原生 Activity/深链）。
- `assets/flutter_assets/packages/flutter_opengl/assets/`：194 个着色器与纹理文件，**分层渲染**而非单通道整屏：
  - 天空散射：`bg_skylut.glsl`（8966 B，瑞利/米氏/臭氧散射 + tonemap）、`bg_sky_city.glsl`（按视锥 `FrustumA/FrustumC` 计算俯仰角映射到天空 LUT）、`bg_sky_interp.glsl`（`mix(SkyView_Interp, skyColor, percent)` 支持天空插值过渡）、`bg_lut.glsl`、`bg_transmittance.glsl`；
  - 体积云：`cloud_fragment_shader.glsl`（8220 B）、`cloud_vertex_shader.glsl`、`cloud_earlyz_fragment_shader.glsl`、`cloud_noise_*`、`cloud_lite_*`；17 层卷层云 + 25 层积云 + 10 层雨层云 `.lzstc` 压缩切片（每层 73–277 KB），叠加 `cloud_light.webp` / `cloud_dark.webp` 等 14 组天气贴图（65–126 KB/张）；
  - 后处理：`bloom_blur_x/y.glsl`、`blur*.glsl`、`gradient_fragment_shader.glsl`（支持 LinearDodge/Burn/Light 与 Lab 混色）、`fog_fragment_shader.glsl`、`glow.glsl`、`rain_city_*`、`snow_city_*`。
- 宽幅卡片对齐：`cloud_lite_vertex_shader_pad.glsl` 明确注释「图片资源宽高比 `float imageAspect = 3.08;`」「保持比例撑满窗口」，通过 `tPosition.y *= screenAspect / imageAspect; scale = max(1.7/screenAspect, 1.0); tPosition.y += (1.0 - 1.7/imageAspect)` 做**等比过扫描 + 靠顶对齐**；对应 `assets/pad/*_{light,dark}.webp` 实查 `1080×350`（比率 3.086）。

### 2.2 横滑淡出/淡入与层次感（用户重点）

从 `libapp.so` AOT 字符串与 `cloud_fragment_shader.glsl` 恢复的关键机制：

1. **场景按深度分层消隐**（高置信度，源码级证据）：`cloud_fragment_shader.glsl:97-111`
   ```glsl
   float calcDepthAlpha(float depth) {
       float per = (1.0 + uSmooth) - clamp(uProgress, 0.0, 1.0);
       return clamp(perFromVal(depth, per - uSmooth, per), 0.0, 1.0);
   }
   float depthCuttingAlpha(float alpha, float depthAlpha) {
       float smoothAlpha = clamp(uProgress, 0.0, 2.0);
       smoothAlpha = 1.0 - clamp(smoothAlpha - 1.0, 0.0, 1.0);
       smoothAlpha *= clamp(uProgress * 3.0, 0.0, 1.0);
       return alpha * (uReverse == 1.0 ? matchAlphaToAlpha(alpha * depthAlpha, alpha)
                                      : alpha * depthAlpha * smoothAlpha);
   }
   ```
   `uProgress` 0→1 期间，按云片深度 `uTexRGB.r` 与 `uSmooth` 逐层裁切：近景云先淡出、远景云后淡出；反向时逐层淡入，形成「层次感」。`uReverse`、`uStartEdge`、`uEndEdge`、`uFogDensity`、`cloudDepth` 共同参与。对应 AOT 字符串：`animFadeIn`、`animFadeOut`、`CrossFadeState.`、`SceneBuilder::pushOpacity`、`SceneBuilder::pushOffset`、`fade_opacity`、`home build: _contentOpacity=`。
2. **背景边界跟手**（高置信度）：`setBgBoundaryOffsetX offsetLogical:` / `setBgBoundaryOffsetX` + `HomePageView scrollable :` + `calculateHomeLayout screenWidth:` + `onHomePageIndexWillChange:` / `onHomePageIndexChange index:`。背景与页面内容按同一逻辑边界偏移联动，而不是两张整页硬并排。
3. **多层模糊与内容渐隐**（高置信度）：`homeBackdropFilter`、`initBackgroundBlur`、`gradientBlur`、`blendBlur`、`background_blur_enable`、`city_management_page appbar blur fallback enable, clipExpanded:`、`bottom_bar_nav_blur`、`bottom_bar_action_blur`、`bottom_bar_action2_blur`、`bottom_bar_nav_scale`、`bottom_bar_action_offset$`、`bottom_bar_action2_offset`。横滑中通过模糊/透明度过渡桥接，不出现深色硬缝。
4. **落位补偿**：`No offset occurs, compensation animation will perform when release the point` — 偏移不足时释放由补偿动画归位，避免停在非零 offset；`scrollBlocOffset=`、`lastOffset=` 记录滚动偏移。
5. **覆盖暂停**：`PageCoverChangeExtension home pause` / `home resume`、`_visibleOpenGl called, setting openGlVisible=true`、`onSurfaceFirstFrame` — 被覆盖/拖动时暂停 GL 与前景动画，避免与合成争用。

> 边界：Dart AOT 已混淆，无法静态恢复精确弹簧阻尼/刚度、淡出区间百分比与动画时长数值；上述为字符串+着色器源码级事实，不虚构小米数值参数。未运行小米 APK（仅 `arm64-v8a` 且依赖 HyperOS 服务）。

### 2.3 目的地管理 → 首页气候过渡（用户重点）

`libapp.so` 可读字符串与行为链（高置信度）：

- **点击即建几何**：`HomeToCityListAnimationInfo{scaleX: `、`createAnimationInfo: renderBox is null or detached`、`createAnimationInfo: cityItemContext is unmounted`、`cityItemContext is null`、`createAnimationInfo error:`、`SpringCurveConfig(damping: `、`SpringCurveParams(damping: `、`SpringType.`。点击瞬时由目标卡片 `RenderBox` 生成缩放/位移动画信息，而不是等待固定延迟。
- **每项真实 GL 背景 + 批量预热**：`CityManagerItemOpenGlBg======>`、`deleteMajesticWeatherCityEngine  cityId:~`、`preloadAllSurface startThread cityId`、`preloadAllSurface preloadCityIdList size`、`preloadAllSurface createSurface cityId`、`preloadAllSurface drawFirstFrame state='`、`PreloadState.`、`unPreload`、`_isEditModeHasPreload`、`onSurfaceFirstFrame`。卡片不是静态图，目标城市在转场前已画好首帧。
- **目标卡片先定位 + 渐变预准备**：`scrollToSpecificCardAnim`、`ScrollToSpecificCardWidget jump to specific card, index:`、`CityManager prepare enter gradient data.`、`CityManager bgColor=`、`CityManager createBgColor error=`。
- **内容/背景/底栏协同**：`home build: _contentOpacity=`、`fade_opacity`、`homeBackdropFilter`、`gradientBlur`、`bottom_bar_nav_scale`、`bottom_bar_action_offset$`、`city_management_page appbar blur fallback enable`。
- **路由栈清理与结果事件**：`_onCityManagerToHomeResult send UpdateSidebarCityEvent pageBeforeJump:`、`_onCityManagerClick: route not on top, cleaning route stack`、`_navigateToHomeWithoutAnimation`、`allowRouteSnapshotting`、`The page is transitioning`、`HomePage back debounced, ignore repeated back event, interval=`、`startBackGesture/cancelBackGesture/commitBackGesture`。

**总结目标行为**：预热真实 GL 首帧 → 点击即以卡片 RenderBox 建弹簧几何 → 场景整体放大铺满、首页内容按独立 `opacity` 后段淡入 → 背景渐变/底栏模糊缩放协同 → 路由栈清理在跳转前完成。星候应对齐「结构与手感」，不复用小米私有素材/代码，也不宣称恢复其精确数值参数。

---

## 3. 星候代码审计与冷启动性能

### 3.1 横滑位移残留（图 1/2）

- `HomeScreen.kt:234` `rememberPagerState(initialPage=...)`；`HomeScreen.kt:309-361` `PagerSyncPolicy` 在外层 `selectedId` 与 `settledPage` 不同时调用 `animateScrollToPage`（仅管理页选择返回时经 `consumeInstantPagerSelect` 走 `scrollToPage`）。
- `HomeScreen.kt:371-387` 用 `abs(currentPageOffsetFraction) > 0.001f` 判定是否覆盖；落位阶段 `delay(60)` + `swipeCover.animateTo(0, tween(140))` 之间存在一个小窗口，若同步逻辑再次触发 `animateScrollToPage` 或手势残留未完全归零，整页会停在几像素偏移上。
- 无「停稳强制归零」守卫，也没有把 pager offset 与背景/前景过渡进度解耦。

### 3.2 横滑硬缝与无层次（图 3）

- `HomeScreen.kt:457-491` `HorizontalPager(beyondViewportPageCount = 1, pageSpacing = 0.dp)` 内每页是完整 `HomePageContent`（含 `LazyColumn` + `ClimateForegroundOverlay`），按页边界 1:1 平移 → 必然出现硬竖缝。
- `PageSwipeBackdrop.kt:63-93` 只有 `overscan=8%` 位移 + 线性 `alpha=cover*t` 交叉淡化；两张背景图均不透明、同层绘制，没有按云层深度的先后淡出/淡入。
- `ClimateForegroundOverlay.kt:83-105` 每页独立前景云幕/降水，`drawTexturedCloudVeil` 用 `drawImageCover` 全幅铺满 Hero，随页滑动在边界截断（用户 12-30 `1487e76` 已消除负偏移竖向亮线，但页边界硬缝仍在）。
- `HomeScreen.kt:494-534` 底部 scrim 与 Dock 已按 `currentPageOffsetFraction` 跟手，但缺少小米的模糊/缩放层次联动。

### 3.3 冷启动与主线程阻塞（实测）

模拟器冷启动实测（debug APK，`app-debug.apk` 14.6 MB）：

| 指标 | 实测值 | 说明 |
|---|---|---|
| `am start -W TotalTime` / `Displayed` | 773–935 ms（3 次：899 / 935 / 773） | 进程启动 + 首次绘制 |
| `glInit#1` | `tier=high initMs=81` | GL 线程解码 3×1440×810 云片 + 噪声/雪/雨并生成 mipmap；解码后约 3×4.66MB + mipmap ≈ 18MB 显存 |
| `surfaceAttach` | `1080×2340` | 高刷/高分屏全分辨率片元着色（HIGH `internalScale=1.0`） |
| `Choreographer` | `Skipped 34 frames!`（约 566 ms） | 首帧后约 0.7s 主线程长时间阻塞 |
| 开屏 | `SplashScreen` 760ms + `fadeOut(tween(260))` | `MainActivity.kt:72-85` 在开屏覆盖期间 `XinghouNavHost` 已开始组合 |

启动链路热点：

1. `MainActivity.setContent` 同时组合 `XinghouNavHost` 与 `SplashScreen`，10 个已添加目的地的 `pagePlans`/`HomePageContent`/`LazyColumn` 在开屏遮罩下全量组合，与首帧 GL 争用主线程。
2. `XinghouApplication.onCreate` 同步构造 `XinghouContainer`/`XinghouData`，并拉起 `WidgetSnapshotFactory` + `WeatherWidgetUpdater.updateAll`、`AlertReminderScheduler.scheduleNext` 两个协程。
3. `OfflineWeatherRepository.init` 异步解析 `catalog_v10.json`（1,200,859 B）+ `catalog_special_v11.json`（83,967 B），每次 60s `clockTick` 对已添加+选中目的地重算 `ClimateEngine.compute` + `AlertEngine.generate`。
4. `SceneGlProgram.create` 在 GL 首帧同步解码 6 张 PNG 并生成 3 组 mipmap；`loadForegroundCloudTexture` 首次再解码 1440×810 云片、缩放并逐像素转换 ARGB（720×405 ≈ 29 万像素循环）。
5. `release { isMinifyEnabled = false }`（`app/build.gradle.kts:38`）未启用 R8，dex 体积与类装载成本偏高。
6. `WeatherSceneSnapshotCache` 6 张 LRU vs 10/10 目的地：管理页与首页互相淘汰定格帧，点击时现渲染 FBO（双帧）造成卡顿。

### 3.4 交叉审计：样式/一致性缺口

- 场景类型覆盖：`scripts/weather_coverage_report.py` 129/129 地点有视觉分支，无「无样式」地点；缺口不在场景种类，而在**跨视口一致性**与**过渡层**。
- 视口一致性缺口：`gasDeckScene` 的 `opaqueCard` 分支与首页 `uv.y*1.85` 分支采样不同纬度带；`applyCloudBank` 的 `tileW ∝ 1/aspect` 让卡片/首页云纹密度不同；`renderSnapshot(timeSeconds=0f)` 与实时动画相位不同。
- 过渡层缺口：无深度分层淡出/淡入、无全局前景层、无背景渐变/模糊协同、无「预热首帧 → 内容后段淡入」时序、无停稳偏移归零守卫。
- 性能缺口：启动期过早组合、纹理解码阻塞首帧、快照缓存按张数淘汰、未启用 release R8、前景云幕逐像素转换在主线程/IO 的开销。

---

## 4. 对齐方案（架构级）

### 4.1 横滑：去硬缝 + 深度淡出/淡入（对齐小米结构）

- **单一背景过渡层**：把 `PageSwipeBackdrop` 从「两页快照硬拼接」升级为 **连续视口投影 + 分层交叉淡化**：
  - 旧页/新页全屏快照按 `setBgBoundaryOffsetX` 思路随 `pagerOffset` 做 1:1 边界移动 + 背景层 0.88–0.92 视差，但**不再让内容页各自带背景硬切**；
  - 引入 `uSwipeProgress`/`uSwipeReverse` 式的两段淡变：`t∈[0,0.45]` 旧天气样式（云幕/前景/色调）按层从近到远淡出，`t∈[0.45,1]` 新天气样式按层从远到近淡入；中间由同源背景渐变 + 轻微 `background_blur`/模糊桥接，彻底取消硬竖缝；
  - 前景云幕/降水从「每页内部」提升到**页面级单一前景层**，由当前 `pagerOffset` 与两段进度驱动，不再随页边界被裁断。
- **内容页**：保持 1:1 跟手，不做整页缩放/透明度衰减；`ClimateForegroundOverlay` 在拖动时冻结并交棒给页面级前景层。
- **Dock/scrim**：保留跟手，增加轻量的 scale/blur 联动（在 draw/layer 阶段读取，不进 composition），对齐 `bottom_bar_nav_scale`/`bottom_bar_action_offset` 的结构思路。

### 4.2 停稳偏移归零守卫（修图 1/2）

- `HomeScreen` 增加 `PagerSettlementPolicy`：当 `!isScrollInProgress && abs(currentPageOffsetFraction) < 0.02f` 时以 `scrollToPage(currentPage)` 瞬时归零；管理页选择返回与外部同步统一使用 `scrollToPage`（禁止 `animateScrollToPage` 在过渡期运行）；补 JVM 纯函数测试与静态守卫。
- 拖动/落位覆盖层持续时间与 pager 实际 offset 严格绑定，消除 `delay(60)+tween(140)` 的错位窗口。

### 4.3 管理页点击过渡（丝滑化）

- **预热优先**：`WeatherSceneSnapshotCache` 改为按字节预算（建议 8–10 MB / 12–16 张，兼容 10/10 目的地）并区分卡片帧/竖屏帧池；进入管理页时预取可见卡片帧，首页空闲预取相邻页竖屏帧，点击时只取缓存、禁止现渲染 FBO。
- **单一路径 + 内容后段淡入**：`SceneHeroTransitionOverlay` 继续作为唯一场景过渡层（保留已落地的等比 cover 与宽幅不透明帧），但把矩形插值改为「场景整体缩放铺满 + 首页内容在场景基本铺开后淡入（layer/draw 阶段读取进度、不重组）」，并让管理页背景/选中态渐变在点击瞬间预备、底栏联动，避免多动画打架。
- **视觉一致性**：`gasDeckScene` 与 `applyCloudBank` 建立统一视口投影口径（见下节），`renderSnapshot` 使用与首页同源的确定性相位（如按 `bodyId + 分钟桶` 派生 `timeSeconds`），让卡片/过渡/首页是同一画面连续放大，而非「两张不同的图交叉淡化」。

### 4.4 木星等跨视口一致性

- `gasDeckScene`：统一为**同一世界坐标**（`wx = (uv.x - 0.5)*aspect`，`wy = y`），大红斑/白带/暗斑在世界坐标固定位置与半径；卡片宽幅视野看到更多经度带、首页竖屏看到中心带，但**带纹密度、红斑绝对尺寸与色彩一致**（对齐小米 `FrustumA/FrustumC` + `imageAspect` 投影原则）。
- `applyCloudBank`：`tileW` 改为基于参考纵横比而非屏幕 `aspect` 缩放，避免卡片云纹密度随宽度变化；卡片与首页均从同一云片坐标采样。
- 为 25 类场景补「卡片宽幅帧 vs 首页竖屏帧」的黄金截图对比守卫（至少覆盖木星/地球云/金星/土星/深空）。

### 4.5 冷启动与运行期性能

1. **启动分层**：`MainActivity` 在开屏期间只组合轻量启动壳；`XinghouNavHost` 的首次完整组合延后至开屏结束或 `catalog ready + 首帧 ready` 的最早时刻；开屏时长与真实就绪信号对齐（缩短至 ≤480ms，不再固定 760ms+260ms 空等）。
2. **首帧纹理减负**：3 张 1440×810 云片改为按需解码（先用低分辨率 mip 级/延迟生成 mipmap，空闲再补齐）；`loadForegroundCloudTexture` 预烘焙为独立小尺寸资产或移到后台空闲解码，去掉启动期 29 万像素逐像素循环。
3. **表面/帧调度**：对齐小米 `home pause/resume` / `openGlVisible`，开屏/拖动/转场覆盖期间暂停 GL 与前景动画；低档位按 `internalScale` 降渲染分辨率，高分辨率设备限制最大 surface 像素预算。
4. **目录与计算**：`catalog_v10.json` 压缩/拆分为首屏必需子集与按需增量；`observeBodies` 的 60s `clockTick` 只对当前可见+相邻目的地重算，避免 10/10 全量气候推演。
5. **发布构建**：release 启用 R8（`isMinifyEnabled = true` + 保留规则），实测 dex 与冷启动收益后再决定是否进入正式配置。
6. **缓存预算**：快照缓存按字节 LRU + 卡片/竖屏分类，消除 10/10 目的地淘汰抖动。

### 4.6 分批落地与验证

| 批次 | 范围 | 验收 |
|---|---|---|
| P0 | 停稳偏移归零守卫 + Pager 同步禁止过渡期 animateScroll | 图 1/2 类位移复现为 0；`PagerSyncPolicyTest` 新增用例 |
| P1 | 横滑单一背景过渡层 + 页面级前景层 + 两段深度淡出/淡入 + Dock 联动 | 图 3 类中间帧无竖缝；逐帧截图确认先淡出后淡入层次 |
| P2 | 木星/云片统一视口投影 + 同源确定性相位 | 卡片/首页/转场三态截图对比通过黄金守卫 |
| P3 | 管理点击：缓存分类扩容 + 预热 + 内容后段淡入 + 背景预备 | 点击到动画首帧 < 1 帧，10/10 目的地无现渲染 FBO |
| P4 | 冷启动分层 + 纹理延迟解码 +  Hunger 暂停调度 + release R8 实测 | `Displayed` 与 Skipped frames 前后对比；低端节流基准 |
| P5 | 静态守卫/JVM 单测/实机逐帧截图、`verify_all` 全绿、按批提交 | 无旧 BUG 回归、工作区干净、不 push |

---

## 5. 拍板结论（2026-12-30 已确认）

1. **木星等跨视口一致性**：采纳 A——物理投影一致（同一世界坐标与特征尺寸，卡片显示更宽经度带、首页显示中心带）。
2. **横滑层次实现**：采纳 A——全屏快照 + 两段深度淡出/淡入 + 页面级前景层 + 模糊桥接，保持单 GL 会话。
3. **冷启动开屏策略**：采纳 A——开屏与真实就绪对齐并缩短至 ≤480ms，首页延后组合，纹理按需/分帧解码。
4. **管理页点击过渡**：采纳 A——维持单会话 + `SceneHeroTransitionState`，扩容分类预热缓存、内容后段淡入与背景预备。

### 5.1 追加要求：快速点击 / 随机模糊测试与深度调试

用户明确要求额外检查**快速连点、快速连续横滑、过渡中点按/返回/删除、开屏期间点击**等非常规操作，执行随机模糊测试（输入序列含随机 tap/swipe/back、不同间隔、跨路由打断）并做深度调试：
- 状态机不变量：`SceneHeroTransitionState` / `PagerSyncPolicy` / `WeatherSceneSnapshotCache` / `SceneSession` 在任意事件交错下不得出现双过渡并存、Pager 反向拉回、快照回调写错目标城市、Surface 首帧旧计划、卡死在 `covered=true` 或 offset 非零；
- 纯模型模糊单测（固定种子、可复现）覆盖 1000+ 随机事件序列，断言状态收敛与不变量；
- 实机/模拟器 Monkey + 自定义随机手势序列，采集 `logcat` FATAL/ANR/Choreographer skipped frames 与逐帧截图；
- 对发现的竞态做架构级修复（状态机互斥与 id/时间戳校验），不得只加补丁式断言。

---

## 6. 落地与交叉审计结果

| 批次 | 落地内容 | 验证证据 |
|---|---|---|
| Task 1 | `PagerSettlementPolicy`（`shouldSnapOffset`/`allowAnimatedExternalScroll`/`swipeLayers`）+ `HomeScreen` 停稳归零、过渡期禁止 `animateScrollToPage` | `core:domain` 188/0（含 2000 步随机事件收敛单测）、`audit_weatherscene` 55/0 |
| Task 2 | `PageSwipeBackdrop` 两段淡出/淡入 + 背景桥接；`SwipeAtmosphereLayer` 页面级前景层；`ClimateForegroundOverlay` 覆盖期交棒 | `audit_weatherscene` 56/0，模拟器横滑中间帧 `docs/screenshots/20261230_swipe_transition/02_mid_swipe.png` 无竖缝 |
| Task 3 | `gasDeckScene` 统一世界坐标（以大红斑经度为中心）、`applyCloudBank` 参考竖屏世界尺度、`deterministicSceneTime` 同源相位 | `core:weatherscene` 14/0、`audit_deep` 175/0，木星卡片/首页截图 `04_manage_cards.png` / `05_jupiter_home.png` 同色带同红斑、卡片显示更宽经度带 |
| Task 4 | 快照缓存改 3MB 卡片池 + 5MB 竖屏池、可见±1 行预热、正文后段 layer 淡入、快速连点同目标 120ms 锁 | `audit_weatherscene` 58/0，10/10 目的地不再互相淘汰 |
| Task 5 | 开屏 480ms、首页延后组合、云片 mipmap 延后首帧、前景纹理 360 宽 | 模拟器 force-stop 冷启动 `Displayed` 899/935/773ms → 549/522ms，`Choreographer: Skipped 34 frames` → 0 |
| Task 6 | JVM 状态机 1000 步模糊单测、仪器 40 步随机点击/横滑/返回模糊测试、静态守卫、实机截图归档 | `TransitionFuzzTest` OK（无 FATAL/ANR）；`verify_all.py` 全绿：Python 73、audit_v10 123、audit_deep 175、audit_weatherscene 59、JVM 264/0、耗时 70.67s |

**交叉审计与偏差登记**：
- 样式覆盖仍为 129/129 地点，无缺失场景类型；已消除卡片/首页跨视口样式口径分裂。
- release R8（`isMinifyEnabled = true`）因离线缺少 `releaseRuntimeClasspath` 的 `activity 1.8.2`/`lifecycle 2.8.3` 缓存而回退为 `false`，收益待缓存补齐或联网后实测；未在无依据情况下启用。
- 小米精确弹簧阻尼/刚度、淡出区间百分比仍无法从混淆 AOT 静态恢复，采用可调 `swipeLayers` / `MotionTokens` 初值，未虚构小米数值。
- 首次安装 APK 后的首次启动仍受磁盘缓存影响（实测 1330ms + glInit 738ms）；连续冷启动已无主线程跳帧。

## 7. 证据索引

- 小米 APK：`docs/ui_reference/xiaomi_weather.apk`；`lib/arm64-v8a/libapp.so` AOT 字符串；`assets/flutter_assets/packages/flutter_opengl/assets/cloud_fragment_shader.glsl:89-111,139-156`、`cloud_lite_vertex_shader_pad.glsl`、`bg_sky_interp.glsl`、`gradient_fragment_shader.glsl`。
- 星候代码：`feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt:230-534,575-720`、`PageSwipeBackdrop.kt:34-95`、`home/ClimateForegroundOverlay.kt:38-130`、`core/weatherscene/SceneForegroundCloud.kt`、`gl/SceneShaders.kt:310-349,741-835`、`WeatherSceneSnapshots.kt`、`gl/SceneGlProgram.kt:36-66,117-132`、`gl/SceneSession.kt:148-187`、`app/src/main/java/com/xinghou/weather/MainActivity.kt:72-85`、`SplashScreen.kt:32-42`、`app/build.gradle.kts:38`。
- 实测：`adb shell am start -W`、`logcat Displayed/XinghouScene/Choreographer`、`uiautomator dump`、用户 5 张实机截图（像素配准 `dx≈-8px, dy=0`）。
