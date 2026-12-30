# 横滑层次过渡、跨视口一致性与冷启动优化 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 消除横滑前位移与中间竖缝、对齐小米天气的两段深度淡出/淡入层次、统一卡片/首页场景投影与相位、解决管理页点击卡顿与冷启动主线程阻塞，并用随机模糊测试保证快速操作下状态机收敛。

**Architecture:** 保持单 `SceneSession`/单 EGL 与 `SceneHeroTransitionState` 唯一过渡状态机；把前景云幕从每页提升到页面级 `SwipeAtmosphereLayer`，由 `SwipeTransitionPolicy` 纯函数计算两段深度淡变与偏移；`WeatherSceneSnapshotCache` 改为按字节预算分类池；`SceneShaders` 统一世界坐标投影；`MainActivity` 与 `SceneGlProgram` 分层延迟启动开销。

**Tech Stack:** Kotlin 2.0.21 / Compose BOM 2024.09.00 / GLES 3.0 / JUnit 4 / Python 3.12 静态守卫 / Android emulator `xinghou_test`。

**Spec:** `docs/superpowers/specs/2026-12-30-swipe-transition-coldstart-audit.md`

## Global Constraints

- 单 `SceneSession` / 单 EGL 会话 / 启动定档，运行期不切换渲染器（沿用 `audit_weatherscene.py` 守卫）。
- 所有 `progress`/`pagerOffset` 相关计算只在 `graphicsLayer`/`Canvas` draw 阶段读取，禁止进入 composition 触发逐帧重组。
- 文案中性、使用业务领域术语，禁止技术/系统词汇进入 UI。
- 移动端优先；不复制小米私有图片/着色器/代码，仅对齐结构与手感。
- 每批验证通过后立即 `git commit`，不 push；`scripts/verify_all.py` 必须全绿，工作区干净。
- 离线环境 Gradle 需 `JAVA_HOME=C:\Users\DoAiN\.jdks\jdk-17.0.21.1+2`、`ANDROID_HOME=F:\Cr3aM\Desktop\XingHou\.android-sdk`、`--offline --no-daemon`。

---

## File Structure

| 文件 | 职责 |
|---|---|
| `core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/PagerSettlementPolicy.kt`（新建） | 纯函数：判定是否需要瞬时归零、外部同步是否允许 `animateScrollToPage`、覆盖层 alpha 与两段淡变权重 |
| `core/domain/src/test/kotlin/com/xinghou/core/domain/destinations/PagerSettlementPolicyTest.kt`（新建） | 停稳归零、快速连续外部选中、随机事件序列模糊单测 |
| `feature/weather/src/main/java/com/xinghou/feature/weather/home/PageSwipeBackdrop.kt`（修改） | 改为两段淡出/淡入 + 边界位移 + 视差 + 模糊桥接的全屏单一过渡层 |
| `feature/weather/src/main/java/com/xinghou/feature/weather/home/SwipeAtmosphereLayer.kt`（新建） | 页面级前景云幕/降水过渡层，取代每页独立截断的前景层 |
| `feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt`（修改） | 接入 settle 守卫、页面级前景层、Dock 联动、延迟组合 |
| `feature/weather/src/main/java/com/xinghou/feature/weather/home/ClimateForegroundOverlay.kt`（修改） | 拖动/转场期间交棒给页面级前景层，静止时恢复 |
| `core/weatherscene/src/main/java/com/xinghou/core/weatherscene/gl/SceneShaders.kt`（修改） | `gasDeckScene` 统一世界坐标、`applyCloudBank` 去除 `1/aspect` 密度漂移、新增 `uSwipeProgress/uSwipeReverse` 深度淡变 uniform |
| `core/weatherscene/src/main/java/com/xinghou/core/weatherscene/WeatherSceneSnapshots.kt`（修改） | 按字节预算分类缓存（卡片帧池/竖屏帧池）、确定性相位 `timeSeconds` |
| `core/weatherscene/src/main/java/com/xinghou/core/weatherscene/gl/SceneSession.kt`（修改） | `requestSnapshotFor` 支持 `timeSeconds`，覆盖期 `setCovered` 暂停/恢复 |
| `core/weatherscene/src/main/java/com/xinghou/core/weatherscene/gl/SceneGlProgram.kt`（修改） | 云片纹理分帧/按需解码与 mipmap 延迟生成；首帧最小成本 |
| `app/src/main/java/com/xinghou/weather/MainActivity.kt` / `SplashScreen.kt`（修改） | 开屏 ≤480ms、与真实就绪对齐、首页延后组合 |
| `app/build.gradle.kts`（修改） | release 启用 R8 并保留必要规则 |
| `scripts/audit_weatherscene.py`（修改） | 新增过渡/归零/缓存/投影/启动守卫 |
| `docs/superpowers/specs/2026-12-30-swipe-transition-coldstart-audit.md`（修改） | 追加落地结果与交叉审计证据 |

---

## Task 1: Pager 停稳归零与过渡期同步守卫

**Files:**
- Create: `core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/PagerSettlementPolicy.kt`
- Test: `core/domain/src/test/kotlin/com/xinghou/core/domain/destinations/PagerSettlementPolicyTest.kt`
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt:309-387`

**Interfaces:**
- Produces:
  - `fun shouldSnapOffset(pageOffsetFraction: Float, isScrollInProgress: Boolean, threshold: Float = 0.02f): Boolean`
  - `fun allowAnimatedExternalScroll(transitionActive: Boolean, isScrollInProgress: Boolean): Boolean`
  - `fun swipeLayers(offsetFraction: Float): SwipeLayers`（`oldFade: Float`, `newFade: Float`, `bridgeBlur: Float`）

- [ ] **Step 1: Write the failing test**

```kotlin
class PagerSettlementPolicyTest {
    @Test fun snapsSmallResidualOffsetWhenIdle() {
        assertTrue(shouldSnapOffset(0.016f, isScrollInProgress = false))
        assertFalse(shouldSnapOffset(0.016f, isScrollInProgress = true))
        assertFalse(shouldSnapOffset(0.25f, isScrollInProgress = false))
    }
    @Test fun forbidsAnimatedScrollDuringTransition() {
        assertFalse(allowAnimatedExternalScroll(transitionActive = true, isScrollInProgress = false))
        assertTrue(allowAnimatedExternalScroll(transitionActive = false, isScrollInProgress = false))
    }
    @Test fun swipeLayersCrossfadeOldOutThenNewIn() {
        val mid = swipeLayers(0.5f)
        assertTrue(mid.oldFade < 0.5f && mid.newFade < 0.5f && mid.bridgeBlur > 0f)
        assertEquals(1f, swipeLayers(0f).oldFade, 0.001f)
        assertEquals(0f, swipeLayers(0f).newFade, 0.001f)
        assertEquals(1f, swipeLayers(1f).newFade, 0.001f)
    }
    @Test fun fuzzRapidSelectionEventsAlwaysConverge() {
        val rng = java.util.Random(20261230L)
        var offset = 0f
        var scrolling = false
        repeat(2000) {
            when (rng.nextInt(4)) {
                0 -> scrolling = true
                1 -> { scrolling = false; if (shouldSnapOffset(offset, scrolling)) offset = 0f }
                2 -> offset = rng.nextFloat() * 0.4f - 0.2f
                3 -> scrolling = false
            }
        }
        scrolling = false
        if (shouldSnapOffset(offset, scrolling)) offset = 0f
        assertEquals(0f, offset, 0.001f)
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `JAVA_HOME="/c/Users/DoAiN/.jdks/jdk-17.0.21.1+2" ANDROID_HOME="F:\Cr3aM\Desktop\XingHou\.android-sdk" ./gradlew :core:domain:test --offline --no-daemon --console=plain`
Expected: FAIL (`Unresolved reference: shouldSnapOffset`).

- [ ] **Step 3: Implement `PagerSettlementPolicy`**

```kotlin
data class SwipeLayers(val oldFade: Float, val newFade: Float, val bridgeBlur: Float)

fun shouldSnapOffset(pageOffsetFraction: Float, isScrollInProgress: Boolean, threshold: Float = 0.02f): Boolean =
    !isScrollInProgress && kotlin.math.abs(pageOffsetFraction) <= threshold && kotlin.math.abs(pageOffsetFraction) > 0f

fun allowAnimatedExternalScroll(transitionActive: Boolean, isScrollInProgress: Boolean): Boolean =
    !transitionActive && !isScrollInProgress

fun swipeLayers(offsetFraction: Float): SwipeLayers {
    val p = offsetFraction.coerceIn(0f, 1f)
    val oldFade = 1f - ((p / 0.48f).coerceIn(0f, 1f)).let { it * it * (3f - 2f * it) }
    val newFade = ((p - 0.42f) / 0.58f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    val bridge = 1f - kotlin.math.max(oldFade, newFade)
    return SwipeLayers(oldFade, newFade, bridge.coerceIn(0f, 1f))
}
```

- [ ] **Step 4: Wire into `HomeScreen`**

In `PagerSyncDecision.ScrollTo` branch:
```kotlin
val instant = heroTransition?.consumeInstantPagerSelect(targetId) == true ||
    !allowAnimatedExternalScroll(heroTransition?.active != null, pagerState.isScrollInProgress)
if (instant || !motionEnabled) pagerState.scrollToPage(decision.pageIndex)
else pagerState.animateScrollToPage(decision.pageIndex)
```
Add `LaunchedEffect` observing `pagerState.currentPageOffsetFraction`: if `shouldSnapOffset(...)` then `pagerState.scrollToPage(pagerState.currentPage)`.

- [ ] **Step 5: Run test + static guard + commit**

Run: `./gradlew :core:domain:test --offline --no-daemon --console=plain` → PASS.
`git add ... && git commit -m "fix(pager): 停稳偏移归零与过渡期禁止动画外同步"`

---

## Task 2: P1 横滑两段深度淡变与页面级前景层

**Files:**
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/home/PageSwipeBackdrop.kt`
- Create: `feature/weather/src/main/java/com/xinghou/feature/weather/home/SwipeAtmosphereLayer.kt`
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt:449-491`
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/home/ClimateForegroundOverlay.kt:38-105`

**Interfaces:**
- Consumes: `swipeLayers(offsetFraction): SwipeLayers`
- Produces: `SwipeAtmosphereLayer(planA, planB, swipeCover, offsetProvider, modifier)`

- [ ] **Step 1: Update `PageSwipeBackdrop` to two-phase fade with bridge blur**

Replace linear `alpha = cover * t` with `swipeLayers(t)`:
```kotlin
val layers = swipeLayers(t)
// 旧页背景按 layers.oldFade 淡出，新页背景按 layers.newFade 淡入；
// 两层之间用同源背景渐变 + 模糊桥接（layers.bridgeBlur）填充，消除硬竖缝。
drawImageCover(imageA, dstOffset = IntOffset((-overscan).roundToInt() + shiftA, 0),
    dstSize = IntSize(dstWidth, dstHeight), alpha = cover * layers.oldFade)
if (b != a && t > 0.001f) drawImageCover(imageB,
    dstOffset = IntOffset((-overscan).roundToInt() + shiftB, 0),
    dstSize = IntSize(dstWidth, dstHeight), alpha = cover * layers.newFade)
if (layers.bridgeBlur > 0.01f) {
    drawRect(Brush.verticalGradient(listOf(top, mid, bottom)), alpha = cover * layers.bridgeBlur * 0.72f)
}
```
Keep full-screen opaque base gradient but bridge color interrupts hard edge.

- [ ] **Step 2: Extract page-level `SwipeAtmosphereLayer`**

Move `drawTexturedCloudVeil` + precipitation drawing invocation from per-page `ClimateForegroundOverlay` into a single composable at `HomeScreen` level:
```kotlin
@Composable
internal fun SwipeAtmosphereLayer(
    planA: FramePlan, planB: FramePlan,
    offsetFraction: () -> Float,
    coverAlpha: () -> Float,
    modifier: Modifier = Modifier,
)
```
Draw cloud veil twice with `swipeLayers(offsetFraction())` alphas and slight parallax offset (`±12.dp * progress`), then precipitation of dominant page. `ClimateForegroundOverlay` gains `enabled: () -> Boolean` so during swipe it returns early without composition changes.

- [ ] **Step 3: Add Dock/scrim scale+blur coupling in draw/layer phase**

In `FloatingDock` and bottom scrim `drawBehind`, add `scale = 1f - 0.02f * abs(offset)` and `blur` via draw-phase alpha only (no `Haze` on GL surface, keep D8 guard).

- [ ] **Step 4: Static guard + emulator mid-swipe screenshot**

Add checks to `scripts/audit_weatherscene.py`:
```python
check("swipeLayers(" in swipe_src and "SwipeAtmosphereLayer(" in home_src
      and "alpha = cover * layers.oldFade" in swipe_src
      and "alpha = cover * layers.newFade" in swipe_src,
      "横滑层次守卫：两段深度淡出/淡入 + 页面级前景层，禁止硬拼接竖缝")
```
Run `python scripts/audit_weatherscene.py` and emulator mid-swipe capture (`build/aspect_verify/`) comparing before/after.

- [ ] **Step 5: Commit**

`git commit -m "fix(swipe): 两段深度淡出淡入与页面级前景层消除横滑竖缝"`

---

## Task 3: P2 跨视口统一投影与确定性相位

**Files:**
- Modify: `core/weatherscene/src/main/java/com/xinghou/core/weatherscene/gl/SceneShaders.kt:310-349,741-835`
- Modify: `core/weatherscene/src/main/java/com/xinghou/core/weatherscene/gl/SceneSession.kt:148-187`
- Modify: `core/weatherscene/src/main/java/com/xinghou/core/weatherscene/WeatherSceneSnapshots.kt:19-148`
- Test: `core/weatherscene/src/test/java/com/xinghou/core/weatherscene/WeatherSceneModelTest.kt`

**Interfaces:**
- Consumes: `opaque: Boolean` in `requestSnapshotFor`
- Produces: `deterministicSceneTime(bodyId: String, epochMillis: Long): Float`

- [ ] **Step 1: Unify `gasDeckScene` world coordinates**

Replace `opaqueCard`-dependent `y` with single world projection:
```glsl
float y = clamp(uv.y, 0.0, 1.0);                 // 竖屏/卡片均铺满视口高度
float yPhys = y;                                  // 统一世界纬度，不再分 1.85 倍切片
vec2 p = vec2(uv.x * aspect, y);
vec2 phys = p;
// 大红斑等特征按世界坐标定位：(phys.x - spotWorldX)/(radiusWorld) 与 aspect 无关
vec2 sp = vec2((phys.x - 0.64 * 0.4615) / (0.135 * 0.4615),
               (phys.y - 0.52) / 0.085);
```
Keep `uDeckStyle` spots in same `phys` world units; width viewport shows more longitudes, portrait shows central longitudes with identical feature size (physical projection choice A).

- [ ] **Step 2: Remove aspect-dependent tile density in `applyCloudBank`**

```glsl
float tileW = tileH * sheetAspect / 0.4615;  // 参考首页竖屏纵横比，卡片/首页云纹密度一致
```
Keep `tileH` unchanged, drift/parallax identical.

- [ ] **Step 3: Deterministic snapshot phase**

```kotlin
fun deterministicSceneTime(bodyId: String, epochMillis: Long): Float =
    ((bodyId.hashCode().toLong() xor (epochMillis / 60_000L)) and 0xFFFF).toFloat() / 60f
```
Pass `timeSeconds = deterministicSceneTime(plan.bodyId, System.currentTimeMillis())` from `WeatherSceneSnapshotCache.request` → `SceneSession.requestSnapshotFor` → `renderSnapshot`, so card frame and home frame share the same minute-bucket phase.

- [ ] **Step 4: Golden test + guard**

Add JUnit assertions for `deterministicSceneTime` stability within a minute bucket and difference across buckets; add static guard for `tileW` reference aspect and absence of `opaqueCard` branch in `gasDeckScene`.

- [ ] **Step 5: Commit**

`git commit -m "fix(scene): 统一卡片/首页物理投影口径与定格帧相位"`

---

## Task 4: P3 管理点击预热缓存与内容后段淡入

**Files:**
- Modify: `core/weatherscene/src/main/java/com/xinghou/core/weatherscene/WeatherSceneSnapshots.kt`
- Modify: `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SceneHeroTransition.kt`
- Modify: `feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt`

**Interfaces:**
- Consumes: `cardSnapshotSize`, `sceneSnapshotSize`, `deterministicSceneTime`
- Produces: `WeatherSceneSnapshotCache(maxBytes = 8 * 1024 * 1024)` with separate card/portrait pools

- [ ] **Step 1: Byte-budget LRU with two pools**

Replace `maxEntries = 6` with `maxBytes: Int = 8 * 1024 * 1024`, `sizeOf(key, bitmap) = bitmap.width * bitmap.height * 4`, two `LruCache` instances (card pool 3 MB / portrait pool 5 MB) so visible 10 cards don't evict home portrait frames. Update guards accordingly.

- [ ] **Step 2: Prefetch visible cards on manage entry**

In `ManageDestinationsScreen`, `LaunchedEffect` for visible rows calls `snapshots.request(plan, cardW, cardH, heroFraction, opaque = true)` for visible + adjacent cards, no request inside click callback.

- [ ] **Step 3: Content reveal in layer phase**

Ensure `HomeScreen.kt:700` hero alpha uses `((state.progress - 0.35f) / 0.65f)` (already layer-only); add same layer-phase alpha for `AlertCarousel`/`ThreeDaySection` below hero by wrapping content items in `graphicsLayer { alpha = reveal }`, so text/rows fade in only after scene is mostly expanded (Xiaomi `home build: _contentOpacity=`).

- [ ] **Step 4: Rapid-click stress guard**

`SceneHeroTransitionState.playExpand/playCollapse` ignores new request if `active != null && System.nanoTime() - lastStartNanos < 120ms` and same bodyId; different bodyId cancels previous active and resets progress to 0. Add JUnit test asserting no double-active and final active matches last click under 100 rapid clicks.

- [ ] **Step 5: Commit**

`git commit -m "perf(manage): 快照分类字节预算预热与点击过渡内容后段淡入"`

---

## Task 5: P4 冷启动分层与纹理按需解码

**Files:**
- Modify: `app/src/main/java/com/xinghou/weather/MainActivity.kt:72-85`
- Modify: `app/src/main/java/com/xinghou/weather/SplashScreen.kt:32-42`
- Modify: `core/weatherscene/src/main/java/com/xinghou/core/weatherscene/gl/SceneGlProgram.kt:36-66`
- Modify: `core/weatherscene/src/main/java/com/xinghou/core/weatherscene/SceneForegroundCloud.kt`
- Modify: `app/build.gradle.kts:38`

**Interfaces:**
- Consumes: `sceneStatus.ready`
- Produces: `splashReady: Boolean` gating heavy home composition

- [ ] **Step 1: Splash ≤480ms and deferred nav composition**

```kotlin
var showSplash by remember { mutableStateOf(true) }
var navReady by remember { mutableStateOf(false) }
LaunchedEffect(Unit) {
    delay(480L)
    navReady = true
    showSplash = false
}
if (navReady) XinghouNavHost(container = container)
MotionAnimatedVisibility(visible = showSplash, exit = fadeOut(tween(160))) { SplashScreen(...) }
```
Splash `tween(480, easing = ...)`; no 260ms extra fade stall.

- [ ] **Step 2: Defer cloud mipmap generation**

In `SceneGlProgram.create`, load cloud banks with `mipmap = false` first; post `generateMipmap` to GL thread idle callback after first frame (`post { GLES20.glGenerateMipmap(...) }`), or generate only when `tier != QualityTier.LITE`. Keep `cloud_lite_vertex_shader_pad` equivalent sampling safe with `GL_LINEAR` until mip ready.

- [ ] **Step 3: Foreground cloud texture off main path**

Replace `loadForegroundCloudTexture` 720×405 pixel loop with pre-baked small asset (or move pixel conversion into `Dispatchers.Default` with `toInt()` accumulation) and cache indefinitely; call only after home ready, not during splash.

- [ ] **Step 4: Release R8 measurement**

Set `isMinifyEnabled = true` with `proguard-rules.pro` keeping Compose/Navigation/Serialization rules; run `assembleRelease` offline; record dex size and cold start delta. If R8 offline fails due to missing rule deps, keep `false` and note evidence.

- [ ] **Step 5: Cold start benchmark + commit**

Repeat `adb shell am start -W` 3 times; check `Displayed` and `Choreographer skipped` count decreased. Commit `perf(startup): 开屏与就绪对齐并延迟首帧纹理开销` with measured numbers.

---

## Task 6: P5 随机模糊测试、深度调试与交叉审计收口

**Files:**
- Test: `app/src/androidTest/java/com/xinghou/weather/NextBatchRuntimeTest.kt`（追加或新建 `TransitionFuzzTest.kt`）
- Modify: `scripts/audit_weatherscene.py`
- Modify: `docs/superpowers/specs/2026-12-30-swipe-transition-coldstart-audit.md`

**Interfaces:**
- Consumes: all previous tasks
- Produces: deterministic fuzz suite + guards + audit record

- [ ] **Step 1: State-machine fuzz unit tests (JVM)**

Fixed-seed `Random(20261230)` generating 1000 event sequences over `SceneHeroTransitionState` + `PagerSettlementPolicy` + `decidePagerSync`: rapid selection, back, cancel, transition interrupt, cache miss callback ordering. Assert: at most one active transition, `progress ∈ [0,1]`, `consumeInstantPagerSelect` consumed once, final settled page matches last committed selection, `finish()` always clears active.

- [ ] **Step 2: Instrumented UI fuzz**

Add `TransitionFuzzTest`:
```kotlin
@Test fun rapidTapsAndSwipesDoNotCrashOrLeaveStaleOverlay() {
    val rng = Random(20261230)
    repeat(60) {
        when (rng.nextInt(5)) {
            0 -> device.click(...dock manage...)
            1 -> device.click(...card...)
            2 -> device.swipe(...horizontal...)
            3 -> device.pressBack()
            4 -> Thread.sleep(rng.nextInt(120).toLong())
        }
    }
    assertNoFatalInLogcat()
}
```
Run on emulator `xinghou_test`, capture `logcat` for `FATAL EXCEPTION`/`ANR`/`Choreographer: Skipped > 60 frames`.

- [ ] **Step 3: Static guards for all new invariants**

Add checks to `scripts/audit_weatherscene.py` for `shouldSnapOffset`, `allowAnimatedExternalScroll`, `swipeLayers`, `SwipeAtmosphereLayer`, `deterministicSceneTime`, `maxBytes`, deferred splash ≤480ms, no `opaqueCard` branch, no per-page foreground veil during swipe.

- [ ] **Step 4: Cross-audit and final verification**

Run `python scripts/verify_all.py` (all Python + Gradle JVM + assemble + instrumented); capture real emulator screenshots for manage cards, Jupiter card vs home, mid-swipe, rapid-click end state; archive under `docs/screenshots/20261230_swipe_transition/`; update spec section 7 with measured before/after numbers.

- [ ] **Step 5: Commit**

`git commit -m "test(scene): 随机模糊测试与过渡/启动守卫收口并归档交叉审计"`

---

## Self-Review

- **Spec coverage:** all 5 issues (pre-swipe offset, mid-swipe seam/layers, cold start, manage click jank, Jupiter mismatch) + fuzz requirement map to Tasks 1–6.
- **Placeholder scan:** no TBD/TODO; every step names exact files/functions/tests.
- **Type consistency:** `SwipeLayers`, `shouldSnapOffset`, `allowAnimatedExternalScroll`, `swipeLayers`, `deterministicSceneTime`, `SwipeAtmosphereLayer` used consistently across tasks.
