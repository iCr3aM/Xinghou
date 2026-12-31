# 动效与文字闪烁深度审计报告（2026-12-31）

> 基线：`HEAD = c2dd6f4`（v4.1，工作区干净）。
> 输入：用户 6 张实机截图（22:03 / 22:10）与症状描述；小米天气 APK `docs/ui_reference/xiaomi_weather.apk`（`com.miui.weather2 18.0.1.4-R`）；源码、历史提交、静态守卫与联网权威资料。
> 方法：两批共 7 个独立子代理（A 管理→首页文字转场；B 纵向滚动残留；C 横滑气候位移；D 小米 APK 逆向；E 联网调研；F 交叉证伪；G 历史回归与剩余表面）+ 主代理逐行复核关键文件。**全程只读，未修改生产代码。**
> 复核：第三轮 6 个独立子代理对 R1–R8 逐条证伪式复核（见 §8），主代理亲自核对 `PagerSettlementPolicy` / `PageSwipeBackdrop` / `SceneImageDraw` / `SceneShaders` 等关键文件。
> 状态：审计与复核完成，修复方案待用户拍板后执行（brainstorming 审批门）。

---

## 0. 结论（先看这里）

用户报告的所有症状都能在代码中找到**构造性根因**，不是单个参数调优问题：

| 用户症状 | 最小充分根因（按因果链） |
|---|---|
| 「文字没有淡入淡出；从目的地管理点开地点，目的地管理文字消失→画面放大→目的地文字闪烁出现」 | **R2** `SceneHeroTransitionOverlay` 在 Hero 矩形区域内全不透明盖在 `NavHost` 之上、只画快照矩形、结束时 `active=null` 一帧撤除；首页 MANAGE→HOME 为 `EnterTransition.None`；文字 alpha 淡入被遮罩吞掉并在撤除帧一次性以 alpha=1 硬显。**叠加 R1** 快照与 live GL 语义不一致（预乘 alpha 双乘、scrim 公式不同、相位不同），使交接帧产生亮度/云相跳变。 |
| 「向下滑动残留」 | **R4** 不透明吸顶底色被 `MotionAnimatedVisibility(fadeIn 180 / fadeOut 140)` 整体做 alpha，过渡期整栏半透明透出滚动正文；**R5** 阈值只取 56dp 漏算 `statusBarsPadding()`，吸顶栏提前出现；**R6** 横滑覆盖层 `PageSwipeBackdrop.kt:114-122` 底部不透明矩形漏乘 `cover`，淡出末端单帧硬撤。 |
| 「左右滑动气候效果位移」 | **R3** `swipeCover.snapTo(1f)` 起手瞬时切到固定 `zoom=1.18` 定格帧、停稳又 140ms 淡回 1.0x GL；`swipeLayers` 按 [0,1] 设计但 `progress` 只走 [0,0.5]，换页翻转点出现到达页 0.05→0→重淡入的 alpha 阶跃与视差方向翻转，中段大半行程为纯渐变桥；**R1** 快照/实时差异放大揭示跳变。（复核修正：非平台符号反转，见 §8-1） |
| 「所有动作不丝滑、容易闪烁」 | **R1+R2+R3+R4+R7**：快照/实时不同源、多套独立帧时钟（≥2 套相位源、≥7 个动画所有者）、滚动期 `HomePageContent` 每帧重组与 LaunchedEffect 重启、主题色按 `settledPage` 离散硬切、**R6 守卫假绿**使问题反复回归。 |

**为什么反复出现 30+ 次同类「修复」**：架构上无单一动画时钟/单一过渡仲裁者/统一合成契约；验证上 60+ 条动效守卫 100% 是字符串存在性检查，且自相矛盾（一边强制 `fadeIn/fadeOut`，一边宣称「杜绝残影」），`verify_all.py` 复用陈旧 androidTest XML，UI 仪器测试普遍 `motionEnabled = false`，中间帧截图证据已被清理。**每次修复只能证明字面量存在，无法证伪视觉中间帧。**

---

## 1. 根因目录（按因果链排序，均经源码逐行复核）

### R1 双源渲染语义不统一（最上游，P0）

| 维度 | 实时 GL | 离屏快照 | 证据 |
|---|---|---|---|
| 全出血 / 渐隐 | `uFullBleed=1`，`col = mix(scrim, col, 1-dissolve)`，`fragColor = vec4(col, 1.0)` | `uFullBleed=0`，`col = mix(col, scrim, smoothstep(0.22,1,dissolve)*0.98)`，`fragColor = vec4(col*fade, fade)` | `core/weatherscene/.../gl/SceneGlProgram.kt:113,133,226`；`SceneShaders.kt:1009-1016` |
| Alpha 通道 | 直接提交窗口 | 着色器已写 `col*fade`（预乘），`readPixels` 却打包成 straight-alpha `ARGB_8888` Bitmap；Skia 再预乘一次 → 有效亮度约 `col*fade²`，渐隐带变暗 | `SceneGlProgram.kt:300-323`（复核确认：无 unpremultiply，推断链成立；仅影响 `opaque=false` 快照渐隐区） |
| 动画相位 | `elapsedSeconds + phaseBaseSeconds` 连续推进 | `deterministicSceneTime` 10 分钟桶常量；缓存层恒传桶相位，`SceneSession.requestSnapshotFor` 的 live 相位回退永不触发 | `SceneSession.kt:116,217,288,409`；`WeatherSceneSnapshots.kt:63,83,187`；`HomeScreen.kt:443-449` |
| 前景层时钟 | `ClimateForegroundOverlay.time` 从 `2.4f` 起、仅 `!pagerState.isScrollInProgress` 时推进 | `SwipeAtmosphereLayer.swipeTime` 从 `2.4f` 独立推进；降水 `layerFade > 0.5f` 硬门槛（位于 `SwipeAtmosphereLayer.kt:95`） | `ClimateForegroundOverlay.kt:50,74-75`；`SwipeAtmosphereLayer.kt:44-57,95` |

影响：所有「快照 ↔ live GL」交接（管理点击收尾、横滑停稳揭示、卡片→首页、静态回退→GL）都有亮度/条带/云相位跳变。`scripts/audit_weatherscene.py:427-435` 声称「同源确定性相位」，无法证伪该漂移。

### R2 管理页 → 首页的文字淡入被覆盖层吞掉（P0）

- `app/.../XinghouNavHost.kt:93-116`：MANAGE→HOME `EnterTransition.None` + 管理页 `fadeOut(pageOut = 180ms)`（`:51-54,67-70`）。
- `XinghouNavHost.kt:158-161`：`SceneHeroTransitionOverlay` 位于 `NavHost` **之后**，在 Hero 插值矩形区域内全不透明绘制（复核修正：仅矩形内不透明，矩形外正文 section 的 `contentReveal` 淡入实际可见；被吞的是 HomeHero 内文字）。
- `SceneHeroTransition.kt:278,281-356`：Canvas 只做 `lerpRect` + 圆角 + 两张同源定格帧 `heroMix` 交叉淡化；**无文字、无 overlay 自身 alpha 淡出**；`finish()`（`:154-158`）令 `active=null`，`:278` 一帧移除整层。
- `HomeScreen.kt:673-697`（正文 `contentReveal = (progress-0.42)/0.58`）、`:772-783`（Hero `(progress-0.35)/0.65`）：文字 alpha 曲线确实存在，但 spring `heroExpand(0.88, 420)`（`MotionTokens.kt:24`）**复核修正：首次逼近 1 约 230–240ms、完全收敛约 300–350ms**（原报告 80–120ms 低估 2–3 倍，不影响结论）；淡入全程处于覆盖层存在期间；`finish()` 时覆盖层撤除 + section `graphicsLayer` 卸载 → 文字以 alpha=1 硬闪出现。
- `SceneHeroTransition.kt:88-108`：`playExpand` 未重置陈旧 `heroRect`；`:257-265` 只要 `targetRect()` 非零就启动动画，`HomeScreen.kt:748-756` 每次布局无条件写 `heroRect` → 放大途中锚点跳变。
- `SceneHeroTransition.kt:212-213,319-354`：快照迟到时单图/fallback 分支硬切换（fallback 从卡帧瞬变为 hero 帧），无交叉淡化。
- `AdaptiveText.kt:41-99` 无 alpha 参数；全应用没有统一的文字级 crossfade 原语。

### R3 横滑覆盖层契约不自洽（P0；归因经复核修正）

- `HomeScreen.kt:397-398`：`covered` 为真时 `swipeCover.snapTo(1f)` 瞬时置 1（无淡入），`PageSwipeBackdrop.SWIPE_BACKDROP_ZOOM = 1.18f` 固定中心裁切（15.25%）；停稳后 `delay(60)` + `animateTo(0f, tween(140))` 淡回 1.0x GL → 起手与收尾各一次缩放位移。
- **复核修正（最重要）**：`PagerSettlementPolicy.kt:66-81` 的 `toNext = fraction >= 0` 假设与 Compose Pager 平台语义**一致**（`getOffsetDistanceInPages = page - currentPage - offsetFraction` 官方算例 + `performScroll/applyScrollDelta` 源码双重印证：正 fraction = 滑向下一页 0→+0.5，翻转后 -0.5→0）。`docs/14:507`「平台符号反转」是对 KDoc「offset towards the start」的误读。真实缺陷是**内部契约失配**：`swipeLayers` 设计域 [0,1] 而 `progress` 只走 [0,0.5]（正偏移段），翻转后角色反转再走 [0,0.5] → 到达页在翻转点 0.05→0 消失、再经旧页槽位 0→1 重淡入（**阶跃幅度约 0.05→1.0，比原文 0↔0.052 更严重**）；旧页 `pan = direction*progress` 与 Pager 内容反向（`SceneImageDraw.kt:62`：pan>0 = 内容左移；`PageSwipeBackdrop.kt:78` 旧页 pan<0 = 内容右移）；`SwipeAtmosphereLayer.kt:77-78` 复用同一公式一起反向。`spatialT = continuous - left` 是位置量、在翻转点天然连续，是修复的正确锚点。
- `PagerSettlementPolicy.kt:52-63` `swipeLayers` 按 `p ∈ [0,1]` 设计而实际域失配；`p=0.48` 处旧页 `oldFade=0`、新页 `newFade≈0.03`（瞬时权重 0.97 成立；"约95%行程"表述不准确，bridge>0.5 区间约 47% 行程）；`:97-107` bridge 只是竖向渐变矩形（非纯色、非真实模糊）。
- `PageSwipeBackdrop.kt:114-122` 底部不透明渐变矩形**未乘 `cover`**，仅在 `:40 cover <= 0.001f` 时整层 return → 淡出末端单帧硬切。
- `HomeScreen.kt:302-306` `themeColors` 按 `settledPage` 离散硬切，而 `:469-479 homeBackdropAt` 连续插值 → 停稳瞬间强调色跳变。

### R4 不透明表面被整层 alpha 动画稀释（P0，滚动残留与透底）

| 位置 | 机制 |
|---|---|
| `HomeScreen.kt:901-911` + `theme/Motion.kt:74-93` + `PinnedBlurHeader.kt:49` | 不透明 `background(colors.canvas)` 被 `MotionAnimatedVisibility(fadeIn 180 / fadeOut 140)` 整体做 alpha，进/出与阈值附近快滑时透出滚动正文（「预报」残片）（复核修正：180/140 为调用点覆盖值，封装默认 260/180） |
| `XinghouSheet.kt:146,163` | Scrim 与 Sheet 本体同乘 `alpha = progress`，弹簧进出场期间面板本体半透明透出下方文字。（复核修正：`:132-135` 退场**先播完动画再** `latestOnDismiss()`，原报告「未播完即卸载」不成立） |
| `MainActivity.kt:100-105` | Splash 以 `fadeOut(tween(160))` 淡出，首页从背后透出；`SplashScreen.kt:42` 在组合阶段读 `Animatable.value`（480ms 内每帧重组） |
| `PredictiveBack.kt:71-80` + `ManageDestinationsScreen.kt:320-335` | 预测返回整页 `alpha = 1 - 0.45p` + `scale = 1 - 0.04p` 与 `SceneHeroTransitionOverlay.beginBackGesture` 双动画并行，取消时叠层瞬时撤除、整页仍 240ms 回弹 |
| `ManageDestinationsScreen.kt:581-599` | 撤销条不透明底板 + fadeIn/slide 短暂透底 |

### R5 吸顶阈值与真实遮挡高度不一致（P0）

`HomeScreen.kt:655-660` `headerThresholdPx = LayoutTokens.topBlurBarHeight.toPx()` = 56dp；而 `PinnedBlurHeader.kt:49-51` 为 `background(canvas)` → `.statusBarsPadding()` → `.height(56.dp)`，实际遮挡高度为 `statusBar + 56dp`（`statusBarInset` 在 `HomeScreen.kt:262` 已算但未传给 `HomePageContent`）。吸顶栏提前约一个状态栏高度出现，与 R4 叠加形成顶部残字。`PinnedBlurHeader.kt:55` 的 `pressedScale = 0.99f` 作用于含不透明底色的整盒（复核修正：仅按压期间生效，下缘回缩约 0.8–1.2px）。

### R6 静态守卫假绿（流程根因，P0）

- `scripts/audit_v10.py:678-679` 强制 `MotionAnimatedVisibility` + `fadeIn` + `fadeOut`，`:726-731` 却宣称「纯色不透明遮罩……不透出滚动残影」（复核修正：属宣称口径张力——726-731 约束可见态底色，fade 属过渡期，但「不透出残影」未豁免过渡期）；`scripts/tests/test_static_audits.py:2332` 夹具同样把 `PinnedBlurHeader` 包在默认 fade 的 `MotionAnimatedVisibility` 中。`audit_deep.py:95-100,2138-2146`、`audit_weatherscene.py:385-388,427-435,447-464` 全为字符串存在性断言。
- `scripts/audit_deep.py:1963-1971` 的 `TASK14_BARE_ANIMATION_APIS` 不含 `Animatable(` / `spring(` / `tween(` / `withFrame*`，而 `theme/Motion.kt:30` 宣称「全应用唯一允许直接调用裸动画 API」，**复核实测白名单外 9 个文件绕过**（MainActivity/SplashScreen/PredictiveBack/SceneHeroTransition/StateLayer/ManageDestinationsScreen/HomeScreen/ClimateForegroundOverlay/SwipeAtmosphereLayer）且守卫仍绿。
- `scripts/verify_all.py:193-211,282-286` 只编译 `androidTest`、复用 `app/build/outputs/androidTest-results/connected/debug/TEST-xinghou_test(AVD) - 15-_app-.xml`（`timestamp=2026-12-27T05:49:41`，比 HEAD 早 4 天）作为本轮通过证据（复核精确复现）。
- `XinghouUiBehaviorTest.kt:320,418,701` 多数以 `motionEnabled = false` 组合；`TransitionFuzzTest.kt:71-79` 断言进程存活与无 FATAL/ANR（**复核修正：非"仅"进程存活，但仍是崩溃级而非行为级断言**）；`PagerSettlementPolicyTest.kt:34-58` 锚定与平台一致的符号假设（**复核修正：符号本身正确；单测问题是"纯函数自证"而非"与平台相反"**）。

### R7 性能与时钟熵（P1，不丝滑）

- `HomeScreen.kt:708-714,748-756`：Hero item `onGloballyPositioned` 每帧写 `localHeroBounds`（Compose State）→ `LaunchedEffect(isActiveHero, localHeroBounds)` 每帧重启、重建 `HomePageContent` content lambda。**复核确认修正**：`heroBounds` 与 `heroRect` 仅在点击 lambda / draw / snapshotFlow 中读取，不触发 `HomeScreen` 整页重组；真实代价是每帧 `HomePageContent` 重组 + 协程重启，属 P1 性能而非视觉残影直接根因。
- `WeatherAlertCard.kt:244` 在 `SubcomposeLayout` 组合体内读 `pagerState.currentPageOffsetFraction`，轮播每帧重组重测；`SwipeAtmosphereLayer.kt:45-57` 常驻 `withFrameNanos`（复核修正：`ClimateForegroundOverlay.kt:65-78` 有 `layerPaused || !needsFrames` 门控，非全生命周期常驻）。
- `theme/Motion.kt:96-119` `MotionAnimatedContent` 未 `.using(null)`，带默认 `SizeTransform(clip = true, spring)`，新旧文本在 260/180ms 重叠期叠画（温度/设置值切换）；**复核确认否决**「带 `scaleIn(0.92f)`」——已被显式 slide+fade 覆盖；NavHost 2.8.3 默认 `sizeTransform = null`，亦非裁剪源。
- `SceneThumbnail.kt:62-94` GL 帧（`anchorY=0.5`）与 `StaticSceneBackdrop`（`anchorY=0.25`）无过渡硬切；`WeatherSceneUi.kt:245-247,302-309` 静态回退色板（`topArgb/midArgb/bottomArgb`）与 live GL `contentTop/Mid/Bottom` 不一致。
- **复核否决原 R7「GlyphMotion ≈12 条帧循环且不随非活动页暂停」**：实际峰值 3 条（活动页 3 处相位源；`pagePaused`/`LocalGlyphMotionPaused` 正确暂停非活动页与 Sheet 场景），原断言不成立。

### R8 交叉审计明确否决 / 修正的误判（避免误导后续修复）

1. **否决**「`WeatherSceneUi.kt:285-299 isOpaque=false` 会让透明 surface 压住 Compose 文字」：BOM 2024.09.00 的 `AndroidEmbeddedExternalSurface` 实现为 `AndroidView(TextureView)` + `isOpaque`（复核经 androidx 源码证实），按声明顺序位于 `HorizontalPager` 文字之前；live GL `uFullBleed=1` 输出 alpha 恒 1，不参与透明混合。✅ 否决成立。
2. **否决**「`MotionAnimatedContent` 带 `scaleIn`」「NavHost 缺 `sizeTransform = null`」✅ 成立；**复核再修正**：R8 原否决「`PageSwipeBackdrop.kt:90` 新页 pan 反向」不成立——行 90 在其可见段（跨页点后经旧页槽位）以 full alpha 出现到达页画面，存在约 0.05→1.0 的槽位 alpha 阶跃；「新页 pan 同向/反向」的单一方向标签不能描述该层行为，需按 §8-1 的位置驱动契约重构。
3. **修正**「每帧整页重组」→ 实际为每帧 `HomePageContent` 重组 + LaunchedEffect 重启（P1 性能，非视觉硬残影根因）。✅ 成立。

---

## 2. 小米天气 APK 完整参考（实证 + 边界）

目标：`docs/ui_reference/xiaomi_weather.apk`，`com.miui.weather2 18.0.1.4-R / 180001040`；单 Activity `ActivityWeatherMain`（`singleTask`, `hardwareAccelerated=true`）；Flutter/Dart AOT `libapp.so` + 原生 `libhyper_opengl.so`（`WeatherRenderEngine`/`MainScene`/`CityScene`/`FrameSync`/`FolmeCore`）+ `libhyper_os_flutter.so`（HyperMaterial 模糊）。证据路径：`build/apk_analysis/libapp_strings.txt`、`build/apk_analysis/assets/flutter_assets/packages/flutter_opengl/assets/*.glsl`、`aapt2 dump xmltree`。

| 机制 | 实证锚点 | 星候可对齐结构 |
|---|---|---|
| **管理→首页：几何与透明度双通道** | `HomeToCityListAnimationInfo{scaleX: `（:6242）、`createAnimationInfo: renderBox is null or detached`（:9151）、`SpringCurveConfig(damping: `（:11093）、`SceneBuilder::pushOpacity`（:7806）、`home build: _contentOpacity=`（:8187）、`animFadeIn/animFadeOut/animAlphaEnter/animAlphaExit/fade_opacity`、`animToFinish: ... reset home transform directly`（:10155） | 单一转场编排器；几何弹簧与文字 alpha 双通道解耦；覆盖层必须与内容层分离，结束复位 transform 并带自身退场 alpha |
| **就绪门控与真实首帧预热** | `skipAnim: boxHeight=0, waiting for real height`（:9926）、`The card is outside the screen, do not show any animations`（:21428）、`scrollToSpecificCardAnim`、`CityManager prepare enter gradient data.`、`preloadAllSurface drawFirstFrame state='`、`subSurfaceFirstFrameComplete` | `playExpand` 等待当前目标 body 的 `heroRect` + `heroFraction` + 快照就绪；超时降级直跳，不中途换锚 |
| **纵向滚动驱动引擎 + 文字渐进模糊** | `setBgEffectY, y: `（:20389）、`setTemperatureTransY`、`fun = %s, alpha: %f, isScrolling: %d, aimAlpha: %f`、`text_temperature.glsl:368-377`「解决上划模糊时文字抖动问题」：`textureBlur(uTex, tempUv, (1.-uAlpha)*5.)` + `fragColor = vec4(col, tex.a*uAlpha)` | 滚动量作为场景一等输入；关键文字用「渐进模糊 + alpha 收敛」替代硬切；吸顶栏用不透明底/能力回退（`city_management_page appbar blur fallback enable, clipExpanded:`） |
| **横滑单一边界偏移源** | `setBgBoundaryOffsetX offsetLogical:`（:6657）/ `offsetPhysical:`、`MainScene::setBgBoundaryOffsetX`、`Rain/SnowDropPainter::setBoundaryOffsetX(i)+updateBoundary()`、`screen_texture_fragment.glsl:12-14 uv.x += uOffsetX`、`thunder_fragment_shader.glsl:33 st.x -= uOffsetX`、`No offset occurs, compensation animation will perform when release the point`（:23916） | 单一 swipe offset → 背景 UV + 粒子边界 + 前景视差；停稳补偿归零；禁止反向 pan 与双源 |
| **深度分层消隐** | `cloud_fragment_shader.glsl:97-111,139-144,242-249`：`calcDepthAlpha(depth)` 按 `per=(1+uSmooth)-clamp(uProgress,0,1)` 建深度窗口，`depthCuttingAlpha` + `uReverse` 反向；`cloud_earlyz_fragment_shader.glsl:84`；`SceneParam::getOpacityNear/Far*`；`alphaProgressAppear/Disappear` | 在 GLSL 内按深度通道做渐进消隐，替代整屏两层位图交叉淡化（需多活场景/共享上下文前提，见 §3 方案对比） |
| **天空插值与去条带** | `bg_sky_interp.glsl:13,31,34,45,47`：`mix(SkyView_Interp, skyColor, percent)` + `NOISE_GRANULARITY=0.3/255` + 随机抖动；`bg_skylut_interp.glsl:7-13`；`cloud_lite_vertex_shader_pad.glsl:9-21` 等比过扫描靠顶对齐 | 换城天空/色板连续 mix，所有效果层统一 `uAlpha/uOpacity`，零进度早退（`frost.frag:165-169`），粒子预热（`particle_vertex_shader.glsl:19,40`） |
| **分级暂停/首帧回调** | `home: pause --->didPushNext`、`PageCoverChangeExtension home pause/resume`、`openGLManager app pause start recycle engine`、`MainScene::pauseScene/resumeScene/recycle/recover`、`pauseSimulation` | 覆盖→暂停循环、后台→回收、回前台→首帧后再显示；暂停时冻结模拟 dt，恢复不瞬移 |

**边界声明**：Dart AOT 已混淆，无法静态恢复 Flutter 路由的精确弹簧阻尼/刚度、淡入区间与毫秒数。APK 内 `anim/alpha_enter`（600ms）、`anim/alpha_exit`（200ms）、`anim/spring_phy_default`（damping 0.95/response 0.3）、`animator/fragment_*`（alpha 50ms / scale 300ms）属 MIUIX/AndroidX 原生库资源，**不可当作 Flutter 首页↔city_manage 路由参数照搬**。云片 `uTexRGB.r` 是逐像素深度通道而非每片标量深度，不能断言「近景先淡出」方向。

---

## 3. 联网调研结论与可核验链接

- **AnimatedContent 默认转场含 `scaleIn(0.92f)` + `SizeTransform(clip=true)`，转场结束 dispose 旧内容**：官方 API https://d.android.com/reference/kotlin/androidx/compose/animation/AnimatedContent.composable ；源码 https://android.googlesource.com/platform/frameworks/support/+/refs/heads/androidx-main/compose/animation/animation/src/commonMain/kotlin/androidx/compose/animation/AnimatedContent.kt ；相关 Issue https://issuetracker.google.com/issues/372512085 、https://issuetracker.google.com/issues/550924680?hl=zh-cn 。→ `.using(null)` / `sizeTransform = null` 是必须显式保证的约束。
- **NavHost 基于 AnimatedContent；`currentPageOffsetFraction` 平台语义为正 = 滑向下一页（0→+0.5，翻转为 -0.5→0）；在 `graphicsLayer {}` / `drawBehind {}` lambda 中读状态可跳过组合**：https://developer.android.com/reference/kotlin/androidx/navigation/compose/NavHost.composable ；https://developer.android.com/reference/kotlin/androidx/compose/foundation/pager/PagerState ；https://developer.android.com/develop/ui/compose/phases 。（复核修正：原报告「负 = 向布局起点偏移导致符号反转」系对 KDoc 的误读，见 §8-1）
- **Pager 手势优先级高于程序化动画；`requestScrollToPage` 可取消进行中滚动；`PagerDefaults.flingBehavior` 负责贴靠**：https://android.googlesource.com/platform/frameworks/support/+/refs/heads/androidx-main/compose/foundation/gestures/ScrollableState.kt ；https://android.googlesource.com/platform/frameworks/support/+/refs/heads/androidx-main/compose/foundation/foundation/src/commonMain/kotlin/androidx/compose/foundation/pager/PagerState.kt 。
- **SurfaceView 独立合成层、默认不随 View 树变换/淡变；TextureView 在普通 View 层级支持 alpha/变换；Compose + SurfaceView 在 Pager/尺寸同步上有已知缺陷**：https://source.android.com/docs/core/graphics/arch-sv-glsv ；https://developer.android.com/reference/kotlin/androidx/compose/foundation/AndroidEmbeddedExternalSurface.composable ；https://issuetracker.google.com/issues/283147300 。
- **`graphicsLayer { alpha<1 }` 触发离屏缓冲；`Modifier.blur`/`RenderEffect` 仅 API 31+；在 chain 起始 `clip(RectangleShape)` 约束变换溢出**：https://developer.android.com/develop/ui/compose/graphics/draw/modifiers ；https://developer.android.com/reference/kotlin/androidx/compose/ui/draw/blur.modifier 。
- **M3 入场/退场曲线不对称（Emphasized decelerate 400ms / accelerate 200ms）**：https://m3.material.io/styles/motion/easing-and-duration/tokens-specs 。项目 `MotionTokens.EasingEmphasized` 单曲线复用于进出两个方向。
- **SharedTransitionLayout / `sharedBounds()` 用于文字与容器（不支持 AndroidView/Surface 共享元素）**：https://developer.android.com/develop/ui/compose/animation/shared-elements 。
- 小米天气公开技术文章未检索到权威逐行反编译资料；可核验讨论与设计叙述：http://www.v2ex.com/t/993391 、https://www.miui.com/thread-1770467-1-1.html 、分层云专利 https://patents.google.com/patent/CN115761080A （权属需自行核验）。

---

## 4. 为什么反复失败（历史回归量化）

全仓 289 个提交中，明确声称修复同类动效问题的提交按口径统计约 19–33 个（复核口径敏感：窄词表 19、宽词表 27–33，原报告严格 33/宽 162 不可精确复现，方向成立）；密集反复区 v3.9 F5 → v3.10 H2 → v3.12 → v3.16 → R1–R6 → v4.0 → v4.1（`6bc33a6`、`dbc99cb`、`2076150`、`eb44d3b`、`ba93ad6`、`08160b0`、`1bb5f1d`、`fabeaf0`、`508b0b8` 等）。

关键断裂点：
1. `398f8db` / `59ae815` 为治重组风暴**删除了页面级连续颜色插值与整页 alpha**，用缩放/静态派发/硬切替代（复核修正：`398f8db` 保留 1→0.96 缩放而非位移），直接牺牲文字淡入淡出；`MotionTokens.Transition.pageIn/pageOut` 自此只留在 token 与测试中。
2. `dbc99cb`（v4.1）commit body 明写「**实机复测待用户执行**」，而 `docs/14:3` 汇总为「全部落地并验证」。（复核精确属实）
3. `docs/14:507` 把「swipeFrame 平台符号反转 + 穿越点 5% alpha 幽灵」判为「视觉影响低」延期——现象真实（视差反向 + 翻转点阶跃），但归因错误（见 §8-1）。
4. `6bc33a6` 清理了横滑中间帧截图证据（422 files, -8856 lines，复核精确属实），后续回归以静止终态截图与守卫数字为准。

---

## 5. 深度修复方案（三选一，待拍板）

### 方案 A（推荐）：单真相编排器 + 同源渲染契约 + 中帧验证守卫（不改单会话架构）

**架构不变量 I1–I8**
- **I1 单一相位时钟**：全局唯一单调时间函数，快照/前景/横滑/GL 全部由同一相位派生；禁止 `2.4f` 常量重启。
- **I2 单一过渡仲裁者与 z 序契约**：一次手势仅一个转场 `active`；覆盖层不得盖住需要可见淡入的文字；overlay 必须有自身退场 alpha，禁止 `active=null` 一帧硬撤。
- **I3 生命周期完整性**：`onDismiss()` / 导航 pop 必须等退场动画到达终值；禁止 `animateTo` 与 `onDismiss` 同块并行。
- **I4 淡入淡出第一类路径**：提供统一 `XinghouCrossfadeText` / `LocalContentRevealAlpha`，路由、管理点击、Sheet、分页、顶栏全部走连续 alpha；性能优化不得删淡变。
- **I5 平台语义单点锚定**：`swipeFrame` 位置契约（`spatialT` 连续性）由 `androidTest` 真实拖动锚定，禁止纯函数自证。（复核修正：符号已与平台一致，锚定目标改为位置连续性与翻转点无阶跃）
- **I6 全层 alpha 一致性**：所有覆盖绘制（含 `PageSwipeBackdrop` 底部矩形）统一乘 `cover`，退出逐帧收敛到 0。
- **I7 帧时钟预算**：常驻 `withFrame*` 循环有上限；非活动页/滚动/覆盖/后台统一暂停；禁止组合阶段读逐帧 Animatable 或做测量循环。
- **I8 令牌—路径一致**：`MotionTokens` 每个 token 要么真实接线，要么删除，不得「token 存在即视为已实现」。

**关键改造点**
1. `SceneHeroTransition` → 单一 `TransitionClock`（唯一 `Animatable` + 派生 `geometryProgress`、`targetTextAlpha`、`overlayAlpha`）；overlay 结束时用 `overlayAlpha` 淡出而非硬删；`playExpand` 重置陈旧 `heroRect`、等待目标 body 的 `heroRect`/`heroFraction`/快照全就绪并**锁定矩形**；单/双图分支统一为「卡帧在下、hero 帧按 `heroMix` 交叉淡化在上」，迟到快照平滑汇入。
2. `SceneGlProgram` + `WeatherSceneSnapshots` 统一 scrim 混合公式与 straight alpha（`readPixels` 做 unpremultiply，禁止 `col*fade` 写入 straight Bitmap）；快照相位改「live 相位 20s 桶」并周期刷新（≤20s 陈旧），透传 `scrollFraction`（0.25 步进）与 `heroFraction`；建立快照↔live 交接的像素差分阈值守卫。
3. `PagerSettlementPolicy` 契约改**位置驱动**：`swipeFrame.progress = spatialT`（翻转点连续）、`swipeLayers` 输出 leftFade/rightFade（位置函数，双向连续）；`PageSwipeBackdrop`/`SwipeAtmosphereLayer` 改画 left/right 槽位（pan = +t / -(1-t)，位置视差对双向物理正确）；`zoom = 1 + 0.18·cover` 消除起手过扫跳变；`cover` 改 90ms 淡入 + 140ms 淡出对称；底部矩形乘 `cover`；降水 `layerFade > 0.5f` 硬门槛改连续 alpha；`themeColors` 改经 `xinghouAnimateColorAsState` 连续过渡（隔离重组作用域）。
4. 吸顶栏：不透明底衬移到 fade 之外（expand/shrink 替代整层 fade，仅内容按压缩放），阈值含 `statusBarsPadding()`；`XinghouSheet` 面板本体去 alpha（保留位移 + scrim fade）；`Splash` 硬切替代淡出透底；撤销条去整层 fade。
5. 性能：删除 `localHeroBounds` 状态与每帧 LaunchedEffect（heroRect 直写无组合读者）；`AlertCarousel` 偏移读取下沉到 draw；`MotionAnimatedContent` 加 `.using(null)`；Splash 组合期读值下沉 draw；前景时钟改 `deterministicSceneTime` 同源初始化。
6. 验证守卫替换：V1 中帧采样（≥5 帧/动作，alpha 单调无 0↔1 硬跳）；V2 `androidTest` 真实拖动锚定 Pager 位置契约；V3 裸动画 API 白名单纳入 `Animatable/spring/tween/withFrame*` 并以「动效所有者文件清单」收口；V4 overlay 活跃期目标文字可见 alpha 连续性；V5 UI 测试默认 `motionEnabled=true`；V6 `verify_all.py` 陈旧 XML 不计入通过；V7 低端机 2 核节流 + 120Hz 帧连续性门槛；V8 文档「已验证」必须绑定留存中帧证据。

### 方案 B：升级为多活场景/共享 EGL 上下文（对齐小米逐层深度消隐）

按 cityId 管理多个 `CityScene` + 每卡真实 GL 首帧 + `setBgBoundaryOffsetX` UV/粒子边界联动 + GLSL `depthCuttingAlpha` 逐像素深度裁切。**优点**：最接近小米的层次感，可从构造上消灭快照↔live 交接。**代价**：改动 `SceneSession` 单会话根基、显存与低端机风险高、周期长，需重新拍板性能预算。

### 方案 C：仅局部参数补丁（不推荐）

调 spring 阻尼、淡入区间、cover 时长。**否决理由**：R1–R6 是结构与验证口径问题，且历史上已有 30+ 次局部补丁全部复现；继续打补丁会再次制造假绿。

---

## 6. 分批落地与验收口径（方案 A，待批准后执行）

| 批次 | 范围 | 可证伪验收 |
|---|---|---|
| T1 | R1 快照↔live 同源（straight alpha、scrim 公式、相位 20s 桶+周期刷新、scrollFraction 步进透传、前景时钟同源） | 快照与 live 同帧像素差分低于阈值；`audit_weatherscene` 守卫替换 |
| T2 | R2 单一转场时钟 + overlay 自身退场 alpha + 目标矩形就绪锁定 + 迟到快照平滑汇入 | 管理→首页逐帧 alpha 曲线连续、`finish()` 前后帧差分低于阈值 |
| T3 | R3 位置驱动 swipeFrame/swipeLayers + 去固定 zoom 过扫 + cover 对称与全层乘 cover + 主题色连续 | `PagerSettlementPolicyTest` 翻转点连续性单测；左右滑无位移反向/色阶跳变 |
| T4 | R4/R5 吸顶栏 expand/shrink + 阈值含状态栏、Sheet/Splash/撤销条恒不透明底衬 | 下滑逐帧无「预报」残字；Splash 硬切无透底 |
| T5 | R7 性能与组合收敛、`.using(null)`、SceneThumbnail/回退色板对齐 | 低端 2 核节流帧间隔 P95/P99、滚动期重组计数下降 |
| T6 | R6 守卫与 `verify_all.py` 真验收、文档口径锁 | 中帧证据留存；旧实现可被新守卫证伪；`verify_all` 全绿且无陈旧 XML |

---

## 7. 证据索引

- 用户截图：6 张（22:03 / 22:10）；关键现象：吸顶栏下缘「预报」残片、横滑中间态背景与标题错动、停稳色带。
- 小米 APK：`docs/ui_reference/xiaomi_weather.apk`；`build/apk_analysis/libapp_strings.txt`；`build/apk_analysis/assets/flutter_assets/packages/flutter_opengl/assets/{cloud_fragment_shader.glsl,cloud_earlyz_fragment_shader.glsl,screen_texture_fragment.glsl,thunder_fragment_shader.glsl,text_temperature.glsl,bg_sky_interp.glsl,bg_skylut_interp.glsl,cloud_lite_vertex_shader_pad.glsl,frost.frag,snow.frag}`。
- 星候源码：`app/.../XinghouNavHost.kt`、`MainActivity.kt`、`SplashScreen.kt`；`core/designsystem/.../SceneHeroTransition.kt`、`PinnedBlurHeader.kt`、`theme/Motion.kt`、`XinghouSheet.kt`、`PredictiveBack.kt`、`StateLayer.kt`、`AdaptiveText.kt`、`SceneThumbnail.kt`、`tokens/MotionTokens.kt`；`feature/weather/.../HomeScreen.kt`、`home/{PageSwipeBackdrop,SwipeAtmosphereLayer,ClimateForegroundOverlay}.kt`；`core/domain/.../destinations/{PagerSettlementPolicy,PagerSyncPolicy}.kt`；`core/weatherscene/.../{WeatherSceneUi,WeatherSceneSnapshots,SceneImageDraw,SceneForegroundCloud}.kt`、`gl/{SceneSession,SceneGlProgram,SceneShaders}.kt`。
- 守卫与历史：`scripts/{audit_v10,audit_deep,audit_weatherscene,verify_all}.py`、`scripts/tests/test_static_audits.py`、`app/src/androidTest/.../{XinghouUiBehaviorTest,TransitionFuzzTest}.kt`、`docs/14_v10_全量交叉审计与下一步待办.md:3,363-380,507`、`docs/superpowers/specs/2026-12-30-swipe-transition-coldstart-audit.md:191,201`。

---

## 8. 交叉审计复核结论（第三轮，6 个独立子代理 + 主代理复核）

| 区域 | 判定 | 要点 |
|---|---|---|
| R1 | ✅ 成立 | 三条差异（预乘双乘 / 相位漂移 / scrollFraction 恒 0）逐条在源码确认；`layerFade>0.5f` 实位于 `SwipeAtmosphereLayer.kt:95` |
| R2 | ✅ 成立（细节修正） | spring 收敛 230–350ms（原 80–120ms 低估）；覆盖层仅遮 Hero 矩形，被吞的是 HomeHero 文字；行号全部核对无误 |
| R3 | ⚠️ 现象成立、核心归因错误 | 见 §8-1；翻转点阶跃实际约 0.05→1.0；视差反向根因为代码内部 pan/direction 约定失配，非平台符号 |
| R4 | ✅ 成立（1 处修正） | XinghouSheet「退场未播完即卸载」不成立（实际先播完再回调）；其余 5 条成立 |
| R5 | ✅ 成立 | 阈值漏状态栏、pressedScale 细节成立（仅按压期生效） |
| R6 | ✅ 总体成立 | 裸 API 绕过实测 9 个文件（原 7）；TransitionFuzzTest 还断言无 FATAL/ANR；历史计数 33/162 口径敏感不可复现（19–27/57–126），`6bc33a6` 422/-8856 与 `dbc99cb` 文案精确属实 |
| R7 | ⚠️ 部分成立 | 「GlyphMotion ≈12 条帧循环且不暂停」不成立（实际峰值 3 条且正确暂停）；ClimateForegroundOverlay 非常驻（有门控）；其余成立 |
| R8-1 | ✅ 否决正确 | TextureView + isOpaque 实现、声明顺序、alpha 恒 1 均经源码证实 |
| R8-2 | ⚠️ 部分成立 | scaleIn 否决 ✅、NavHost sizeTransform=null ✅；「新页 pan 同向」否决 ❌（见 §8-1） |

### §8-1 R3 归因修正（最重要）

- Compose `HorizontalPager.currentPageOffsetFraction` 平台语义：**正 = 滑向下一页**（滑动时 0→+0.5，跨页翻转为 -0.5→0）；负值出现在翻转后（位置在当前页 snap 点之前），KDoc「offset towards the start of the layout」描述的是页面渲染偏移方向而非滑动方向。证据：`getOffsetDistanceInPages = page - currentPage - currentPageOffsetFraction` 官方算例（currentPage=1、fraction=0.2 → 距 page 2 为 0.8、moving forward）+ `PagerState.performScroll/applyScrollDelta` 源码。故 `PagerSettlementPolicy.kt:74-75 toNext = fraction >= 0` **与平台一致，无需修正符号**；`docs/14:507` 的登记理由作废，但其中「视差反向 + 翻转点幽灵」两条现象仍真实。
- 真实根因链：`swipeLayers` 设计域 [0,1] vs `progress` 实际域 [0,0.5]×两段 + 翻转点角色反转 → 到达页 alpha 0.05→0→（旧页槽位）0→1 重淡入，槽位 alpha 阶跃约 0.05→1.0；旧页 `pan = direction*progress`（direction=-1 → pan<0 → 内容右移）与 Pager 内容（左移）反向。修复锚点：`spatialT = continuous - left` 是**位置量**，在翻转点（±0.5）前后取值连续（0.5→0.5），以位置驱动的 leftFade/rightFade 与 pan（+t / -(1-t)）重构即可对双向滑动同时成立，且与平台语义解耦。
- 对方案 A 的影响：I5/V2 的「符号锚定」改为「位置连续性锚定」；T3 第一子项由「修正符号」改为「位置驱动契约重构」；其余批次不受影响。

### §8-2 其余勘误

1. `Motion.kt` 位于 `core/designsystem/.../theme/Motion.kt`（非 component 包）；`MotionAnimatedVisibility` 默认进出场 260/180，吸顶栏 180/140 是调用点覆盖值。
2. `ClimateForegroundOverlay` 帧循环有 `layerPaused || !needsFrames` 门控，非「全生命周期常驻」。
3. R7 GlyphMotion 断言不成立：`rememberGlyphPhaseSource` 4 处调用点属实，但非活动页 `pagePaused=true`、`active=false` 时 LaunchedEffect 直接 return，实际并发峰值 3 条；Sheet 打开时页内 3 条全停。
4. R6 裸 API 白名单外绕过文件实测 9 个（MainActivity/SplashScreen/PredictiveBack/SceneHeroTransition/StateLayer/ManageDestinationsScreen/HomeScreen/ClimateForegroundOverlay/SwipeAtmosphereLayer）；`spring(` 主源集直接调用 0 处。
5. §4 历史计数：`git rev-list --count HEAD` = 289；修复类提交按窄/宽词表为 19–27/57–126，原 33/162 为口径产物，方向成立。
6. `verify_all.py` 陈旧 XML（timestamp=2026-12-27T05:49:41，早 HEAD 4 天）在磁盘上精确复现。
