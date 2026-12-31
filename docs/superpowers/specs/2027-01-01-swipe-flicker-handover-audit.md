# 实机横滑/气候过渡残留问题交接审计（2027-01-01）

## 实施更新：单窗口实时横滑（2027-01-01）

下方原审计是改动前的记录。**不再以截图作为 HIGH/MEDIUM 横滑主路径**。以下区分样本中可以确认的事实与星候自己的实现，不用符号名推断小米整套动效时间线。

### 参考包证据与边界

- 样本 `com.miui.weather2` 18.0.1.4-R，SHA-256 `B5166848C357FDF8DAEC4F7CCF1058D808F082D993BDE0B5D1D459AB6965C479`。ZIP 校验通过，2,141 项，清单 `hasCode=false`，`hyperos_application_entry` 指向 `libweather_app.so`，无 DEX；`libapp.so` 为 Flutter AOT。解包、资源表和清单解析、14 个 ELF 的 `.text` 反汇编、76 个 GLSL 及重点渲染函数的伪代码仅在本地 `build/mi-audit/`，不进入 App。反汇编不是源码恢复；没有复原完整 Dart 工程、Flutter 页面动画参数，亦没有在小米设备同步录制参考包。
- `libhyper_opengl.so` 中 `WeatherRenderer::setBoundaryOffsetX`（0xb6ff0）将偏移写入 0x1784，0xb5414 / 0xb5674 读出交给雨、雪绘制器；`setEffectX`（0xb513c）另更新粒子当前位置。`CloudInstance::getDrawX`（0xce198）读取天空和场景 X，`CloudDrawParam::getCloudAlpha`（0xcf678）读取近远端和过渡区间，使用 smoothStep。云片元着色器 97–110、143–144、242–245 行用纹理深度、进度与反向标志分层，并注明用于云穿文字。不能据此认定 `uProgress` 就是 Pager 进度，也不能从 `CityScene` 的存在推出所有城市在首页同时渲染。

### 实现与复验

- `b23d032` 的 `swipeFrame` 位置语义保留。旧版 `swipeLayers` 在 0.45–0.55 让两张图同时消失；旧时钟分别用 10 分钟、20 秒的桶编号异或散列，时间差没有 20 秒上界。旧版录屏中按下后月盘纵向移动、页顶色带出现竖缝。
- `SceneFrame` 一次发布左右计划、各页纵向位置和有符号页距；`SceneClock` 只给会话播种一次。中高档在同一背缓冲写左页、按常量权重混合右页，一次 swap。与原 B1 的双 FBO 再混合相比，省掉两张全屏纹理和第三次绘制。端点只有一次绘制。手势不暂停 GL，云幕随窗口而非随子页裁剪，降水仅由 GL 绘制。GLSL 内按云纹理 R 与云组、雾采样层、降水速度层分别消隐，日月盘先退后入。曲线由星候自行设计，不是小米的原参数。
- 纵向滚动按 Hero 高度归一，避免按整屏高度提前消失。标题渐变只绘一次。共享容器仍用快照，卡片在下、竖屏帧在上，避免两层同时淡化导致中点漏底；无图时不画渐变占位，管理标题延迟到原标题移开后出现。
- 回归用例 `XinghouUiBehaviorTest.heldHalfSwipeKeepsWeatherMovingAndReversesWithoutSelecting`：在两页暴雪之间按住，确认相邻页位置，用系统合成截图间隔 320 ms 检查天空变化，再回拖确认未提交选中。旧版失败样本为 0/31,590 个采样点蓝通道变化超过 3；新版同场景通过。该测试证明停留时画面仍在更新，不能替代帧率或视觉一致性验收。
- AVD `xinghou_test` API 35，1080×2340，主机 GPU。无障碍探针按 `capture_c13_acceptance.py` 设定默认火星起点和 2026-12-26 12:00 +08:00 的多预警场景，运行后恢复 AVD 时钟。真实高刷设备、低档持续负载和小米逐帧对照仍未覆盖。

---

## 原始交接记录（改动前）

> 目的：v4.2 批次（T1–T6）在模拟器（AVD `xinghou_test`，API 35，60Hz）离线验证全部通过后，用户真机反馈**横滑/移动仍出现画面变动**，且**气候特效（云层、雾气等）仍达不到小米 APK 的逐层淡入淡出**。本文档为交接审计：现状架构、已修复与证据、真机残留假设清单（含判别实验）、小米式逐层淡出的架构差距与落地路线（方案 B 细化）、验收口径。供接手模型直接开工。
> 输入：全部源码、两轮审计报告（`2026-12-31-transition-flicker-deep-audit.md` 及其 §8 复核）、模拟器实采基线（`docs/screenshots/v36_20261226/`）、小米 APK 逆向证据（`build/apk_analysis/`、`docs/ui_reference/`）。
> 边界：本文档只读审计产物，未改生产代码。

---

## 0. 结论速览

1. **气候特效达不到小米淡入淡出的根因是架构性的**：小米是「多活 GL 场景 + GLSL 逐像素深度消隐 + 单一边界偏移源」，图层在 GL 合成层是分开的；星候是「单会话单 Surface 一次只画一个城市」，横滑用**两张离屏定格位图交叉淡化**模拟——云/雾/降水被烘进位图，物理上无法按层独立淡变，且位图与 live GL 是不同相位/不同分辨率的两个源，交接处必有材质差。**这不是参数问题，任何继续在位图路径上调参都无法达到小米效果。** 出路是方案 B（见 §4）。
2. **真机残留「画面变动」最可能是以下假设的组合**（模拟器 60Hz 低帧率下不敏感、真机 120Hz 下放大）：定格帧上采样清晰度差（H1）、相位桶残差（H2）、降水双源（H3）、快滑时 90ms 淡入未完成即翻转（H4）、恢复首帧 viewport 陈旧（H6）。判别实验见 §3。
3. **T1–T6 已修复并验证的内容不要再重复排查**（见 §5）：双乘变暗、scrim 曲线差、10 分钟桶相位、符号/翻转点阶跃、整层 alpha 透底、每帧重组——这些在模拟器逐帧验证已消除。

---

## 1. 当前架构（关键文件与行）

| 组件 | 位置 | 现状 |
|---|---|---|
| 单会话 GL 引擎 | `core/weatherscene/src/main/java/com/xinghou/core/weatherscene/gl/SceneSession.kt` | 单 EGL 上下文 + 单窗口 Surface + 单 `currentPlan`；`setPaused/setVisible/setViewport` 控制帧循环；`requestSnapshotFor` 走 pbuffer 离屏 |
| 单通道全合成着色器 | `core/weatherscene/src/main/java/com/xinghou/core/weatherscene/gl/SceneShaders.kt` | 天空/云/降水/雾/曝光全部在一个 fragment shader 内按序绘制（**无独立图层**）；`uFullBleed` 双分支 RGB 已逐点一致 |
| 横滑过渡（位图路径） | `feature/weather/src/main/java/com/xinghou/feature/weather/home/PageSwipeBackdrop.kt` | 左右槽位定格帧位置视差 + leftFade/rightFade 交叉淡化 + bridge 渐变；`zoom = 1+0.18·cover`；`cover` 90ms 淡入/140ms 淡出 |
| 定格帧缓存 | `core/weatherscene/src/main/java/com/xinghou/core/weatherscene/WeatherSceneSnapshots.kt` | 270×780 竖屏 LRU（5MB 池）；透明帧相位 = `liveBucketSceneTime`（20s 桶）+ HomeScreen 20s 周期刷新 |
| 前景层 | `feature/weather/src/main/java/com/xinghou/feature/weather/home/SwipeAtmosphereLayer.kt` | 云幕 + 降水前景（`layerFade` 连续 alpha），与 backdrop 同式位置视差 |
| 暂停仲裁 | `feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt:391-414` | `isPagerCovered` 单写者 `sceneSession?.setPaused(covered || scenePause)`；covered 时 GL 暂停 + backdrop 全权 |
| 管理↔首页转场 | `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SceneHeroTransition.kt` | 单一 Animatable 时钟 + 锁定目标矩形 + overlay 0.82→1 淡出 |
| 主题色 | `feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt`（`SceneAccentTheme`） | 停稳页 accent 经 `MotionTokens.Transition.color` 300ms 连续过渡，重组作用域隔离 |

小米对照（逆向实证，详见原报告 §2）：`MainScene::setBgBoundaryOffsetX`（单一边界偏移源联动 UV/粒子）、`cloud_fragment_shader.glsl:97-144` `calcDepthAlpha`/`depthCuttingAlpha`（GLSL 内按深度窗口逐层消隐，`uReverse` 反向）、`FrameSync`、多活 `CityScene` + `SceneBuilder::pushOpacity`。

---

## 2. 用户问题的直接回答：为什么做不到小米的淡入淡出

小米的「云层淡入淡出」发生在 **GL 合成层内部**：每个城市是一个活场景（持续渲染的图层集合），换城时在 GLSL 里按深度对每层算 alpha（近云先隐/远云后隐由 `depthCuttingAlpha + uReverse` 决定），位移由 `uBoundaryOffsetX` 一个源驱动 UV 与粒子边界。**图层是 GL 里的分层 pass，不是位图。**

星候当前是「单会话」：一个 EGL 上下文、一个 Surface、一帧只能渲染一个城市的完整合成结果。换城时只能：
1. 把旧城渲染成一张离屏位图（定格帧，已停相）；
2. 用 Compose Canvas 把两张位图做交叉淡化（`PageSwipeBackdrop`）。

后果（构造性，不可通过调参消除）：
- 位图里的云/雾/降水已经「压平」，**没有层**可言，淡变只能是整图 alpha；
- 定格帧 270×780 vs live 1080×2340（真机），交叉淡化两侧清晰度不同（H1）；
- 定格帧相位是 20s 桶（缓存友好的折衷），live 连续推进，交接帧必有云相差（H2）。

因此**图层分开 = 方案 B（多 pass/多场景 GL 合成）**，见 §4。

---

## 3. 真机残留「画面变动」假设清单（按可能性排序）

> 真机条件：刷新率/分辨率高于模拟器（120Hz 常见）。每个假设给出判别方法与对应代码锚点。建议先在真机录屏（慢滑/快滑/雨天三组）逐帧比对再动手。

| # | 假设 | 机制 | 判别实验 | 锚点 |
|---|---|---|---|---|
| H1 | 定格帧清晰度差 | 快照 270×780 上采样 ×4，cover 淡入淡出沿 = 清晰 live ↔ 模糊位图交叉，观感即「画面变动」 | 录屏逐帧看淡入沿是否「先糊后清」；把 `MAX_WIDTH/MAX_HEIGHT` 提到 540/1170 或让快照按 `tier.internalScale` 出 540 宽做 A/B | `WeatherSceneSnapshots.kt:193-215`（`sceneSnapshotSize` 宽 270） |
| H2 | 相位桶残差 | 透明快照相位为 20s 桶 + 20s 刷新，交接帧云相最多差 ~20s+渲染排队；120Hz 下更易察觉 | 静置 >20s 后横滑，录屏看雨/云相位是否阶跃；A/B：`request` 直传精确 live 相位（缓存 key 加时间片会导致缓存失效，仅实验用） | `WeatherSceneSnapshots.kt:204-208`；`HomeScreen.kt` 预取循环（20s） |
| H3 | 降水双源 | 横滑期 GL 定格帧内已烘降水 + `SwipeAtmosphereLayer` 前景再画一层，两层雨相位不同且淡变不同步 | 雨天城市（地球/火星雨）横滑录屏，数雨丝是否成对 | `SwipeAtmosphereLayer.kt:95-108`；`PageSwipeBackdrop` 定格帧内降水 |
| H4 | 快滑两次曝光 | `covered` 翻真起 `cover` 90ms 淡入；快滑中翻转/停稳时到达页定格帧可能已全显再 140ms 淡出 → 同一画面两次曝光 | 快滑 vs 慢滑分组录屏，测起手帧 cover 曲线；实验：快滑场景直接 `snapTo(1f)`（T1 同语义后快照≈live，硬切可接受） | `HomeScreen.kt:397-403` |
| H5 | 恢复首帧 viewport 陈旧 | `setPaused(false)` 后 GL 恢复首帧可能仍是旧 viewport/旧帧，与 backdrop 淡出交叠 | 停稳瞬间录屏前 3 帧，检查 GL 首帧内容是否为滑动中 viewport | `SceneSession.kt:122-153,155-162`（暂停/可见/viewport 各自 post drawFrame） |
| H6 | 主题色 300ms 过渡与背景插值不同步 | accent 连续过渡（T3）与 `homeBackdropAt` 位置插值在停稳瞬间的时间常数不同 | 停稳瞬间录屏看强调色（dock/胶囊）是否滞后于背景 | `HomeScreen.kt`（`SceneAccentTheme` + `drawBehind homeBackdropAt`） |

---

## 4. 方案 B 细化：小米式逐层淡入淡出的落地路线

目标：换城淡变发生在 GL 内部（无位图交接），图层按深度独立淡变，横滑偏移单源。

**B1（推荐首步）单 Surface 双 pass 合成（最小可行）**
- 保持单 EGL 上下文与单 Surface；`SceneSession` 扩展为可持有**两个场景状态**（outgoing/incoming 各自 plan + 相位）。
- 每帧渲染顺序：pass1 渲染 outgoing 场景到 FBO_A → pass2 渲染 incoming 场景到 FBO_B → pass3 全屏混合（`mix(FBO_A, FBO_B, swipeT)`，swipeT 由 pager offset 单源驱动）。
- 横滑期间 GL **不再暂停**（删除 covered 暂停路径），`uSwipeOffset` 直接进 shader——位图路径 `PageSwipeBackdrop`/`SwipeAtmosphereLayer` 整体退役。
- 锚点：`SceneGlProgram.drawInternal` 增加 targetFBO/viewport 参数；`SceneSession.runLoop` 改双场景步进；`HomeScreen` covered 收集器改为 `setSwipeOffset(fraction)`。

**B2 GLSL 逐层深度消隐（对齐小米）**
- 混合 pass 中按深度窗口算每层 alpha（移植小米 `calcDepthAlpha` 结构：`per=(1+uSmooth)-clamp(uProgress,0,1)`、`depthCuttingAlpha`、`uReverse`），云按 bank 深度、雾按层、降水按速度层。
- 天空底色仍用现 `uContentTop/Mid/Bottom` scrim 连续插值（已同语义）。

**B3 多活场景/共享上下文（完整形态，可选后续）**
- 每个已保存城市常驻场景状态（相位连续），预组合页直接 live—— Pager 每页一个 live 场景，不再需要定格帧预热。
- 成本：显存与低端机预算需重新拍板；`QualityTier.LITE/LOW` 保留定格帧回退路径（现 T1 路径整体保留为回退）。

**B4 守卫随架构替换**
- `audit_weatherscene.py` 的位置驱动/covered 暂停守卫 → 双 pass 混合守卫（shader 内 `uSwipeOffset` 单源、无位图路径）。
- androidTest 真实拖动锚定 `uSwipeOffset` 连续性（原 I5/V2 口径不变）。

风险与排序：B1 是结构性最小改动（不动纹理管理、不动着色器主体）；B2 是着色器新增；B3 需重新拍板性能预算。**接手建议按 B1 → 真机验证 → B2 → 真机验证 推进，每步用 §5 验收口径。**

---

## 5. 已修复与验证证据（接手者不要重复排查）

| 批次 | 内容 | 验证 |
|---|---|---|
| T1 `4af8b4f` | 快照/live scrim 曲线统一、`readPixels` unpremultiply（消除 col·fade²）、live 相位 20s 桶、前景时钟同源 | audit_weatherscene 71/71 |
| T2 `a5fccf1` | 转场单一时钟、heroRect 就绪重置+锁定、overlay 退场 alpha、迟到快照平滑汇入 | designsystem 单测 + fuzz |
| T3 `b23d032` | swipeFrame/swipeLayers 位置驱动（spatialT 翻转点连续）、位置视差、zoom 随 cover、底部渐变乘 cover、主题色连续 | domain 单测（翻转点连续性证伪断言） |
| T4 `5e74e9e` | 吸顶栏 expand/shrink（无整层 alpha）、阈值含状态栏、Sheet/Splash/撤销条恒不透明 | 四模块编译 + 守卫 |
| T5 `18e8569` | heroBounds 直写（零重组）、指示点下沉 draw、`.using(null)`、缩略图锚点对齐 | audit_deep 176/176 |
| T6 `bb7ade7` | TASK14 裸 API 收口、verify_all 24h 陈旧 XML 门禁、文档口径 | python 73/73（现 72/72） |

模拟器实采基线：`docs/screenshots/v36_20261226/`（01/10/12 普通字号 + `report.json`，2027-01-01，标题/卡片断言通过）。复现命令见 [docs/24](../../24_当前待办与验证基线.md)。

---

## 6. 交接后验收口径

1. 真机横滑（慢滑/快滑各 ≥5 次，录屏逐帧）：无相位阶跃、无清晰度跳变、无两次曝光、无亮度/色带突变。
2. 雨天城市横滑：全程**单份**降水（GL 内一层）。
3. 换城淡变：云层按深度渐隐/渐显（近层先隐或与小米方向一致），雾逐层淡变——逐帧比对 `cloud_fragment_shader.glsl` 行为。
4. 低端 2 核节流：帧间隔 P95/P99 不劣于现基线；LITE/LOW 走定格帧回退仍可用。
5. 管理↔首页转场与吸顶/Sheet/Splash 现状（T2/T4 成果）不回归。

## 7. 接手注意事项

- 不要在位图路径上继续调参（历史 30+ 次局部修复全部复现，见原报告 §4）。
- 平台事实已锚定：`currentPageOffsetFraction` 正值 = 滑向下一页（androidx 源码双重印证）；`spatialT` 位置契约有单测，勿改回方向分支制。
- 静态守卫是字符串存在性检查，**不能证明视觉中间帧**；任何修复必须附真机/模拟器录屏逐帧证据（用户实机验收口径）。
- 历史文档（`docs/archive/`）只作参考，不再维护其链接与守卫（2027-01-01 用户拍板）。
