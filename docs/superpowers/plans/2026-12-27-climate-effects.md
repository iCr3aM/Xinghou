# Climate Effects Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix lightning/snow/cloud-over-text effects end-to-end with unified trigger data, three-path visual parity, and zero new always-on full-screen cost.

**Architecture:** Pure `ScenePhenomena`/`foregroundCloudFor` drive AGSL, GLES and software fallback; Earth climate state machine gains deterministic warm-humid thunderstorm; snow becomes 5-layer octagonal depth layers (3 back + 2 foreground via WeatherVeil); lightning becomes localized multi-pulse cloud flashes.

**Tech Stack:** Kotlin, Jetpack Compose RuntimeShader (AGSL), OpenGL ES GLSL, Python static guards, JUnit.

**Spec:** `docs/superpowers/specs/2026-12-27-climate-effects-design.md`

## Global Constraints
- No real image textures; all procedural.
- Quality tiers may change resolution/detail only, not composition.
- No new alerts categories; thunderstorm uses existing 雷雨风险 phrasing.
- Every guard must fail on the old implementation.
- Commit per logical batch, no push.

### Task 1: Data layer — Earth thunderstorm + ScenePhenomena snow/cloud/lightning
**Files:** `core/domain/src/main/kotlin/com/xinghou/core/domain/climate/ClimateEngine.kt`, `core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/rules/EarthRules.kt`, `core/scene/src/main/java/com/xinghou/core/scene/ScenePhenomena.kt`, tests `ScenePhenomenaTest.kt`, `AlertEngineTest.kt`, `ClimateEngineTest.kt`.
- Add `snowHeaviness: Float`, `foregroundCloud: Float` to `ScenePhenomena`; add `fun snowHeavinessFor(condition: String): Float`, `fun foregroundCloudFor(kind: SceneKind, condition: String): Float`.
- Lightning: only 雷/暴/闪电 → 1; VENUS_CLOUD → 0.55; hot Jupiter iron rain without 雷 → 0.
- Earth thunderstorm: in `earthDayState`, when rainy, not snow, `baseHighC >= 18`, `(humidityBasePct ?: 55) >= 60`, extra deterministic roll under threshold 18–45 (higher baseHighC) → `EarthDayState("雷阵雨", RAIN, "雷阵雨", RAIN, prob, 7.5, 96)`.
- `EarthRules`: if condition contains 雷 → title 雷雨风险, body 正在出现雷阵雨…, action 雷雨时段远离大树、水边与金属栏杆。
- Tests: 雷阵雨 lightning=1/raindrop=1/snowHeaviness=0/foregroundCloud high; 晴 foregroundCloud=0; 降雪 snowHeaviness in .2..1; 铁雨 no雷 lightning=0; 金星 .55; warm humid year contains 雷阵雨, cold year does not; AlertEngine thunder title/action.
- Verify: `:core:domain:test :core:scene:testDebugUnitTest`; commit.

### Task 2: Lightning rewrite (AGSL + software + GLES)
**Files:** `core/scene/.../ShaderScene.kt`, `SceneSoftwareRenderer.kt`, `core/renderer/.../GlesShaders.kt`.
- Add `float lightningFlash(float2 uv, float t, float seed)` in NOISE_COMMON: 6s slots, hash gate, 3 decaying pulses, localized Gaussian center; no sin stripes.
- SKY: Earth mode1 uses `cov` modulation; Alpine mode8 adds localized flash; Venus mode2 uses warm localized flash; DECK gates on `uPhenomena2.x > 0.01` and calls lightningFlash.
- Software renderer: same function in Kotlin using SceneNoise.hash21; replace all stripe blocks; gate DECK by `look.phenomena.lightning > 0.01f`.
- GlesShaders: add `float lightningFlashG(vec2 uv, float phase, float seed)` and replace stripe block.
- Update audit_deep guard; ensure old sine stripe strings absent.
- Verify compile/tests; commit.

### Task 3: Snow + alpine overcast + foreground cloud/snow overlay
**Files:** `ShaderScene.kt`, `SceneFallback.kt`, `SceneSoftwareRenderer.kt`, `SceneLayerConfig` not needed, `scripts/audit_deep.py`, `ScenePhenomenaTest.kt`.
- Replace NOISE_COMMON snowLayer/snowField with octagon multi-layer `snowFlakeLayer` + `snowField(p, t, heaviness, front)` (positions: `float front`) ; layers back 2.8/3.7/4.7, front 1.1/1.8; `depUV.y -= sec * screenSpeed * spacing`; x only small slant ±0.10 + sin sway; radius fraction of height; heaviness scales density/spacing/size.
- Add uniform `uSnowHeavy` to SKY_AGSL and VEIL_AGSL; set in SkyShaderScene (`look.phenomena.snowHeaviness`) and WeatherVeil.
- Add uniform `uCloudVeil` to VEIL_AGSL; rewrite main: early return only if uDust and uCloudVeil both <=.01; foreground cloud wisps 2 vnoise, alpha <= ~0.30*uCloudVeil, band avoiding top/bottom 8%; mode1 rain mist+drops; mode2 snow mist+frost+front snow; mode0 old dust veins for non-Earth.
- `VeilLook` gains cloudVeil/snowHeavy/mode fields; `weatherVeilLook`: Earth clear returns null; Earth 云/阴/雨/雪/雷/雾/霾 returns cloudVeil from `foregroundCloudFor` plus appropriate mode; other worlds unchanged.
- `WeatherVeil` passes uSnowHeavy/uCloudVeil; SoftWeatherVeil add `cloudVeil: Float=0f, snowHeaviness: Float=0f`, draw soft cloud blobs and multi-layer near snow.
- SKY mode8: `precipSky = smoothstep(0.5,1.5,uPrecip)`, replace hardcoded sky with `uTop/uMid/uBot` overcast mix; reduce sun/halo by precipSky; snow cloud tint cooler/darker; snow calls `snowField(p,t,uSnowHeavy,0.0)`; mode1 snow call new args; mode1 cloud slight darken under snow.
- Software renderer: Kotlin snowField(cover/heavy, front) matching; mode8 sky overcast; veil cloud blobs.
- Update guards for new snow/veil; update static test fixtures if needed.
- Verify tests + audits; commit.

### Task 4: Pinned real-device minimal verification + docs
- Build debug APK; start emulator if possible; capture: Everest snow (2 frames), an Earth thunderstorm destination/date if available via adb clock or synthetic? (if cannot get real thunderstorm, use pinned fixtures? Must not fake data; can set emulator date to find thunder or choose a warm humid saved destination; else document code/unit only), Earth cloudy for foreground wisps, Moon alert no regression; verify shader compiles in logcat.
- Run full `verify_all.py --skip-android-test`; update docs/14, docs/19, README, spec/plan checkboxes; commit docs/screenshots.
