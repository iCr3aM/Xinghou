# v3.15 GLES 默认后端、3D 云预深度与天体扩展 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 将 GLES 提升为默认渲染后端并实现真正的 3D 云预深度穿字，同时升级 HD 189733b 玻璃雨并新增 K2-141b，最终在稳定 host-GPU 模拟器上完成真实数据复测。

**Architecture:** GLES 在现有 3D 体积云光线步进上增加离屏预深度 FBO（云深度/颜色），在文字层上方增加透明前景云 Surface，以切割面与 `depthCuttingAlpha` 决定云像素越过文字；GLES 失败回退 AGSL 深度切割。HD 189733b 在主目录原地升级为玻璃雨；K2-141b 进入特殊目录并接入 LAVA/岩雨/超音速风特殊引擎。

**Tech Stack:** Kotlin, Jetpack Compose 1.7, AGSL RuntimeShader, OpenGL ES 3.0/3.1 + EGL14, AndroidEmbeddedExternalSurface, Python 生成/审计脚本, JUnit, AVD host-GPU.

**Spec:** `docs/superpowers/specs/2026-12-27-v315-gles-3dcloud-bodies-design.md`

## Global Constraints

- 程序化生成，不引入真实图片/视频/音频；不改页面结构、导航、底部 Dock。
- 低端/节流为性能验收基准；前景云按质量档降分辨率/步数，STATIC 关闭并回退 AGSL。
- 文案中性、不暴露实现术语；动作按钮无 emoji；不新增未确认功能。
- 默认 GLES，保留 AGSL 回退与调试 A/B 开关；每条守卫必须能证伪旧实现。
- 验证不得假绿：失败/崩溃如实记录；不 push；每个里程碑独立 commit，提交信息含验证数字。
- 目录主计数 98/12 不变；特殊 30→31，总 128→129，对比度枚举 384→387。
- Titan 相位、既有 v3.13/v3.14 气候/闪电/云穿字回退路径不回归。

---

### Task 1: 稳定 host-GPU 复测环境与基线

**Files:**
- Modify: `%USERPROFILE%/.android/avd/xinghou_test.avd/config.ini`（仅本机环境，不入库）
- Create: `docs/screenshots/v315_20261227/`（最终证据，仅保留最新）

**Interfaces:**
- Produces: 可用的 host-GPU AVD；adb 设备在线；`RendererDiagnostics` 日志可读。

- [ ] 检查并更新 AVD：`hw.gpu.enabled=yes`、`hw.gpu.mode=host`、`hw.ramSize=2048`；清理旧 emulator/qemu 残留与锁文件。
- [ ] 启动：`emulator.exe -avd xinghou_test -no-window -no-audio -no-boot-anim -no-snapshot -gpu host`；等待 `adb wait-for-device` 与 `sys.boot_completed=1`。
- [ ] 验证设备：`adb shell getprop ro.hardware.egl`、`dumpsys SurfaceFlinger | Select-String GLES`；确认 host GPU 非 SwiftShader。
- [ ] 安装当前 `app/build/outputs/apk/debug/app-debug.apk`（或重新构建），启动并抓 logcat 中 `RendererDiagnostics` 的 `gles / GLES31 / glready`。
- [ ] 记录基线截图到 `build/device_probe/`（中间产物不入库）；若启动仍崩溃，改试 `-gpu angle_indirect`/`-gpu swiftshader_indirect` 并如实记录，继续排查而非假绿。

### Task 2: GLES 提升默认后端与回落/守卫

**Files:**
- Modify: `core/renderer/src/main/java/com/xinghou/core/renderer/RendererRuntime.kt`
- Modify: `core/renderer/src/main/java/com/xinghou/core/renderer/RendererCapabilities.kt`
- Modify: `app/src/main/java/com/xinghou/weather/MainActivity.kt`
- Modify: `core/renderer/src/test/java/com/xinghou/core/renderer/RendererCapabilitiesTest.kt`
- Modify: `scripts/audit_deep.py`, `scripts/tests/test_static_audits.py`, `scripts/capture_c13_acceptance.py`（如依赖开关）

**Interfaces:**
- Produces: `RendererRuntime.resolveBackend(capabilities, glesEnabled)` 默认 GLES；`EXTRA_AGSL = "xinghou.agsl"` 强制 AGSL；`glesEnabled` 默认 `true`。
- 新签名保持兼容：`RendererCapabilities.select(glVersion, hasCompute, sdkInt)` 不变。

- [ ] 写失败测试：默认 `resolveBackend(modern, glesEnabled = true)` 为 GLES31；`glesEnabled=false` 仅显式回退 AGSL；旧 GL20 API30 仍 STATIC。
- [ ] 修改 `RendererRuntime`：`var glesEnabled: Boolean = true`；`resolveBackend = if (glesEnabled) capabilities.select() else RendererBackend.AGSL`；`reset()` 重置为 `true`；增加 `EXTRA_AGSL`。
- [ ] `MainActivity`：commit 外保留 `xinghou.gles` 兼容；debug 下 `xinghou.agsl true` 时将 `glesEnabled=false`；其余默认不再关闭；`warmUp` 在默认 GLES 路径也执行。
- [ ] `RendererCapabilities.select` 确认 API33+ GL<3 回落 AGSL，API26–32 GL<3 回落 STATIC。
- [ ] 更新 `audit_deep.py` 旧「默认关闭」守卫为「默认 GLES + 显式 AGSL 回退 + 失败回落」，更新 fixture 与可证伪断言。
- [ ] 运行 `:core:renderer:test`、`python scripts/audit_deep.py`、`verify_all --skip-android-test`；修复 GLES 与 AGSL 场景对齐差异（通过 GLES 渲染测试/模拟器截图对照 26 类 SceneKind）。
- [ ] 提交：`feat(renderer): 将 GLES 提升为默认渲染后端并保留 AGSL 回退`（含测试数字）。

### Task 3: 真正 3D 云预深度 FBO 与文字上方前景云

**Files:**
- Create: `core/renderer/src/main/java/com/xinghou/core/renderer/CloudDepthPass.kt`
- Create: `core/renderer/src/main/java/com/xinghou/core/renderer/GlesCloudOverlay.kt`
- Modify: `core/renderer/src/main/java/com/xinghou/core/renderer/GlesRenderThread.kt`
- Modify: `core/renderer/src/main/java/com/xinghou/core/renderer/CloudShader.kt` / `SkyProgram.kt`
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt`
- Modify: `core/scene/src/main/java/com/xinghou/core/scene/ShaderScene.kt`（仅在 overlay 激活时关闭 AGSL cloudVeil）
- Test: `core/renderer/src/test/java/com/xinghou/core/renderer/CloudDepthPassTest.kt`、`scripts/audit_deep.py`

**Interfaces:**
- `CloudDepthPass`: 接收 `SceneRenderSpec`/`SceneQuality`/`phase`，输出前景云 RGBA + 深度（FBO）；提供 `depthCuttingAlpha(depth, progress, smooth)` 纯函数。
- `GlesCloudOverlay(state, quality, phaseProvider, active)`：文字上方透明 `AndroidEmbeddedExternalSurface`；仅当 `sceneKind == EARTH_NIGHT_CLOUD && foregroundCloud > 0 && quality != STATIC` 启用。
- `HomeHero` 传 `suppressAgsCloudVeil = overlayActive` 给 `WeatherVeil`。

- [ ] 写纯函数测试：`depthCuttingAlpha` 切割面单调/软边边界；`overlayActiveFor(kind, condition, quality, available)` 仅地球云条件且非 STATIC；前景云步数/分辨率档位低于主场景且不改视觉构图。
- [ ] 实现 `CloudDepthPass`：复用 `CloudNoise` 与 `cloudSample` 的 3D 采样，离屏 FBO（颜色 + 深度纹理/`gl_FragDepth`），预深度仅计算前景云深度与透射率；失败返回 null 触发回退。
- [ ] 在 GLES 主渲染线程中接入深度 pass（或独立线程共享噪声数据），前景云合成着色器使用 `uProgress`、`uSmooth`、`depthCuttingAlpha` 输出透明 Surface；`uProgress` 由 Hero 相位/漂移驱动，云团可越过温度/状态文字。
- [ ] 实现 `GlesCloudOverlay` 独立轻量 surface：half/三分之二分辨率、4–6 步、无自阴影、`isOpaque=false`、不拦截触摸；初始化失败/GL 错误回调置 `failed`。
- [ ] `HomeHero`：在文字层之后、`WeatherVeil` 之后挂载层；计算 `overlayActive`，激活时将 AGSL `cloudVeil` 置 0；Surface 失败或 non-GLES 时自动恢复 AGSL cloudVeil。保持 AGSL 雨雪/霜/尘霾不受影响。
- [ ] 新守卫：禁止仅有 AGSL 2D `cut` 而无 GLES 预深度 FBO；检查 `depthCuttingAlpha`、`uProgress`、`uSmooth`、`gl_FragDepth`/深度附件、`AndroidEmbeddedExternalSurface`、回退门控、步骤/分辨率上限；更新 static fixtures。
- [ ] 运行 `:core:renderer:test`、`:core:scene:test`、`audit_deep`；用 host-GPU 模拟器截取地球多云/阴/雨/雪云穿字前后帧（真实数据）验证云层越过文字且不遮挡可读性。
- [ ] 提交：`feat(renderer): 新增 GLES 3D 云预深度与前景云穿字`。

### Task 4: HD 189733b 玻璃雨升级与 K2-141b 新增

**Files:**
- Modify: `scripts/build_catalog_v10.py` + `core/data/src/main/assets/offline/catalog_v10.json`
- Modify: `scripts/build_special_catalog.py` + `core/data/src/main/assets/offline/catalog_special_v11.json`
- Modify: `scripts/build_environment_fields.py`、`scripts/build_sources_manifest.py`、`data/sources_manifest.csv`
- Modify: `core/domain/src/main/kotlin/com/xinghou/core/domain/climate/ClimateEngine.kt`
- Modify: `core/domain/src/main/kotlin/com/xinghou/core/domain/climate/SpecialWeatherEngine.kt`
- Modify: `core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/rules/ExoplanetRules.kt`
- Modify: `core/scene/src/main/java/com/xinghou/core/scene/ScenePhenomena.kt`、`ShaderScene.kt`（DECK glassRain）、`SceneSoftwareRenderer.kt`
- Modify: `core/renderer/src/main/java/com/xinghou/core/renderer/GlesShaders.kt`、`SkyModel.kt` / `SceneModel.kt` as needed
- Tests/guards: `CatalogParserTest.kt`, `SpecialWeatherEngineTest.kt`, `ExoplanetRules` test, `scripts/tests/test_c12_special_calibration.py`, `audit_contrast.py`, `audit_deep.py`, `audit_v10.py`, `audit_data_depth.py`, `scripts/tests/test_static_audits.py`

**Interfaces:**
- `ScenePhenomena.glassRain: Float = 0f`；`glassRain = if (condition.contains("玻璃雨")) 1f else 0f`；不与 ironRain/rockRain 混淆。
- `SpecialWeatherEngine.Pattern.ROCK_RAIN` + `profileFor("k2_141b")`；`conditionFor` 产生 岩雨/岩浆海/超音速风；`SpecialWeatherEngineTest` profile ids 31。

- [ ] **HD 189733b**：`computeEquilibrium` 对 `exo_hd_189733b` 输出条件「玻璃雨」与 `windText="超音速风 2 km/s"`（保持 1209 K/936°C steady 口径）；`build_catalog_v10.py` 生成条件/预报/glyph 同步为玻璃雨（glyph 复用 RAIN），重新生成 catalog JSON；源清单登记 ESA/Hubble、NASA 链接。
- [ ] **glassRain 三路径**：`ScenePhenomena` 新增字段并映射；AGSL DECK/GLES/软件回退绘制蓝色斜向玻璃雨丝/碎片高光，颜色与 ironRain（暖铁色）/rockRain（岩浆橙）区分；守卫可证伪旧「所有雨皆铁雨」实现。
- [ ] **K2-141b**：`build_special_catalog.py` 新增 object（`k2_141b`, PLANET, 不可登陆, `LAVA_PLANET`, 周期 0.28 d=6.72h, 基准 2049K, swing/phase, 风 5000 km/h=1.4 km/s, 岩雨/岩浆洋/超音速风, aliases/tags/details/colors）；重新生成 special JSON 与环境字段。
- [ ] **SpecialWeatherEngine**：新增 `Pattern.ROCK_RAIN` 与 profile/condition/advice；`AlertEngine.ExoplanetRules` 识别「岩雨」风险；source manifest 增加 MNRAS 2020 / A&A 2022；`DestinationSearchIndex` 已有别名能力确认「K2-141b」「岩雨」可搜。
- [ ] **计数与守卫**：30→31、128→129、384→387；更新 `test_c12_special_calibration.py`（31/EXPECTED_PERIODS）、`CatalogParserTest`、`audit_contrast.py`、`audit_deep.py`、`audit_v10.py`、`audit_data_depth.py`、fixtures 与 README/docs 计数；来源清单条目增加并校验。
- [ ] 单测：HD 189733b 条件/现象/告警；K2-141b profile 周期/温度/建议/图标/告警；软件回退玻璃雨/岩雨像素差异；全量 `verify_all --skip-android-test`。
- [ ] 提交：`feat(catalog,climate): 升级 HD 189733b 玻璃雨并新增 K2-141b`。

### Task 5: 交叉审计、host-GPU 复测、文档归档与收口

**Files:**
- Modify: `docs/14_v10_全量交叉审计与下一步待办.md`, `docs/19_v35_工作流切换交接文档.md`, `README.md`
- Create: `docs/screenshots/v315_20261227/`（最终截图+manifest）

- [ ] 两轮独立只读子代理交叉审计：GLES 默认切换回归、预深度 FBO/GLSL 保留字/三路径一致、目录/来源/测试假绿；修复所有 HIGH/MED 问题。
- [ ] 全量 `verify_all.py --skip-android-test` 通过；记录最终 Python/守卫/JVM 数字与耗时。
- [ ] host-GPU 模拟器全流程复测：AGSL A/B、GLES 默认、26 类场景、地球云穿字前后帧、HD 189733b、K2-141b、分页/Sheet/建议/15日；真实数据截图归档并校验尺寸；记录低质量档帧耗时；清理残留进程。
- [ ] 文档同步：v3.15 台账、交接状态、README、来源清单；旧文档归档；确认仅保留最新截图目录。
- [ ] 提交：代码+测试+文档里程碑 commit（message 含任务数/失败数/耗时/复测证据），不 push。
- [ ] 输出最终摘要、剩余待办与需拍板事项，结束目标。
