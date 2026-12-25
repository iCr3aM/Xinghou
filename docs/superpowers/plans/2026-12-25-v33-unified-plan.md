# 星候 v3.3 统一实施计划（接续 v3.2，C0–C13）

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans (or subagent-driven-development) to execute the batches in order. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 在已完成 v3.2 B0–B2 与 B3 第一阶段（`HEAD 8eafab8`）基础上，按用户 2026-12-25 第二轮反馈完成：场景低多边形止血与写实升级、设计语言统一（层级/留白/对齐）、删除二次确认与误触防线、多预警横向轮播与多条详情、地点跟手分页、全局动效补齐，并收口旧 B3 剩余、B5–B9 待办。

**Architecture:** 先收口字体/间距基础（C1）与场景回退止血（C2），再统一设计语言（C3，先蓝图后代码），随后按交互优先级逐批改 UI（C4 删除安全 → C5 多预警轮播 → C6 跟手分页 → C7 动效），最后做场景写实升级原型与落地（C8）并接续旧 B5–B9（C9–C12），C13 全量收口。

**Tech Stack:** Kotlin 2.0.21、Compose BOM 2024.09.00（Compose 1.7.x / Foundation `HorizontalPager` 可用；Material3 1.3.x 无完整 M3 Expressive `MotionScheme`）、Gradle Wrapper 8.9 / AGP 8.7.3、JDK 17、minSdk 26 / compileSdk 35、Python 3.12（守卫/生成脚本）、完全离线零权限。

**Spec:** `docs/14` [0A 节](../../14_v10_全量交叉审计与下一步待办.md)（U01–U08、0A.3 红线、0A.4 默认项、0A.5 调研链接、0A.7 统一批次表）；现行规范 `docs/03`、`docs/01`、`docs/04`、`docs/08`、`docs/10`；交接见 [docs/18](../../18_v34_工作流切换交接文档.md)。旧 v3.2 计划 [2026-12-25-v32-audit-implementation.md](2026-12-25-v32-audit-implementation.md) 仅保留 B0–B2 完成记录，B3 剩余与 B4–B9 映射到本计划 C1/C5/C9–C13。

## Global Constraints

- 完全离线、零权限：Manifest 不申请 INTERNET；不引入联网依赖。
- 文案：简体中文；不出现 U+00B7 间隔号；主界面不使用「模拟、模型、离线模型、参考层、情景、估算、预估、非实时、仅参考、机制、规则、电脑、AI、NPC、E0–E3、气闸、出舱窗口、通信延迟」等禁词（以 `scripts/audit_v10.py` 的 `BANNED_UI_TERMS` 为准）；不伪造气象台署名；不出现「星候预警」。
- 数据诚实：缺失显示「—」或隐藏；AQI 不伪造；概率仅在 C12 校准后有依据时显示，否则「监测」/隐藏；派生量标注参考口径。
- 布局：移动端优先；8pt 网格，间距只允许 4/8/12/16/24/32dp（4dp 仅图标/发丝线基线例外）；页边距 20dp（宽屏 24dp）、区块 24dp、条距 12dp、行距 8dp、内边距 16dp、最小触控 48dp；200% 字号与 320dp、平板、横屏逐项实测，不截断关键文本。
- 动效：统一尊重 `LocalMotionEnabled` 与系统减少动画；关闭后即时/短淡入，不做位移缩放；不得以动画触发布局重排。
- 场景：任何 API 26+ 设备不得出现折线/椭圆低多边形回退；性能降档只降采样/步进/帧率，不降风格；所有参考/底图素材许可与来源登记在 `scenes/manifest.json` 与 `data/sources_manifest.csv`。
- 每批流程：先写能证伪旧实现/旧 UI 的测试或守卫（失败）→ 实现 → 全量相关守卫/测试 → 涉及 UI 先蓝图后改码并采集截图/录屏（含中间态）→ 两轮独立只读交叉审计 → 本地 `git commit`（不 push），提交信息含任务数/失败数/耗时证据。
- 守卫基线（C0 前）：`audit_v10` 132/132、`audit_deep` 110/110、`audit_metrics` 10/10、`audit_contrast` 14/14、`audit_data_depth --strict` 9/9、`verify_mars24` PASS、`:core:domain:test` 77/77、`:app:assembleDebug` 成功。
- C2 完成后当前基线：`audit_v10` 145/145、`audit_deep` 110/110、`audit_metrics` 10/10、`audit_contrast` 14/14、`audit_data_depth --strict` 9/9、`verify_mars24` PASS、`:core:model:test` 5/5、`:core:domain:test` 77/77、`:core:scene:testDebugUnitTest` 10/10、`:app:assembleDebug` 成功。
- C3 完成后当前基线：`audit_v10` 145/145、`audit_deep` 117/117、`audit_metrics` 15/15、`audit_contrast` 14/14、`audit_data_depth --strict` 9/9、`verify_mars24` PASS、`:core:model:test` 5/5、`:core:domain:test` 77/77、`:core:scene:testDebugUnitTest` 10/10、`:app:assembleDebug` 成功。
- 批次 D 完成后当前基线：`audit_v10` 145/145、`audit_deep` 124/124、`audit_metrics` 15/15、`audit_contrast` 14/14、`audit_data_depth --strict` 9/9、`verify_mars24` PASS、`:core:model:test` 5/5、`:core:domain:test` 79/79、`:core:scene:testDebugUnitTest` 10/10、`:app:assembleDebug` 成功。
- C4 完成后当前基线：`audit_v10` 145/145、`audit_deep` 126/126、`audit_metrics` 15/15、`audit_contrast` 14/14、`audit_data_depth --strict` 9/9、`verify_mars24` PASS、`:core:model:test` 5/5、`:core:domain:test` 82/82、`:core:scene:testDebugUnitTest` 10/10、`:app:assembleDebug` 成功。
- C6 完成后当前基线：`audit_v10` 145/145、`audit_deep` 127/127、`audit_metrics` 15/15、`audit_contrast` 14/14、`audit_data_depth --strict` 9/9、`verify_mars24` PASS、`:core:model:test` 5/5、`:core:domain:test` 82/82、`:core:scene:testDebugUnitTest` 10/10、`:app:assembleDebug` 成功。
- C8 完成后当前基线：`audit_v10` 145/145、`audit_deep` 128/128、`audit_metrics` 15/15、`audit_contrast` 14/14、`audit_data_depth --strict` 9/9、`verify_mars24` PASS、`:core:model:test` 5/5、`:core:domain:test` 82/82、`:core:scene:testDebugUnitTest` 11/11、`:app:assembleDebug` 成功。

## 构建与验证命令

```powershell
$env:JAVA_HOME='C:\Users\DoAiN\.jdks\jdk-17.0.21.1+2'
$env:ANDROID_HOME='F:\Cr3aM\Desktop\temperatureAPP\.android-sdk'
$PY='C:\Users\DoAiN\AppData\Local\Programs\Python\Python312\python.exe'
.\gradlew.bat :app:assembleDebug :core:model:test :core:domain:test :core:scene:testDebugUnitTest --offline --no-daemon --console=plain
& $PY scripts\audit_v10.py
& $PY scripts\audit_deep.py
& $PY scripts\audit_metrics.py
& $PY scripts\audit_contrast.py
& $PY scripts\audit_data_depth.py --strict
& $PY scripts\verify_mars24.py
```

截图/手势验收：模拟器 `xinghou_test`（1080×2340 @440dpi，API 35）+ 用户真机；320dp 用 `wm size 720x1280` + `wm density 360`；200% 用 `font_scale 2.0`；测后恢复 `wm size reset` / `wm density reset` / `font_scale 1.0`。中间态（分页 50%、左滑露出）用录屏抽帧或 `adb exec-out screencap` 连续抓取。

## 统一批次顺序（权威表）

| 顺序 | 批次 | 主题 | 依赖 | 对应旧/新 | 状态 |
|---|---|---|---|---|---|
| 1 | C0 | 文档、计划、归档与交接 | — | 本轮新增 | 已完成（已提交，未 push） |
| 2 | C1 | 字体 Token 收尾与裸字号/行高守卫 | C0 | 旧 B3 剩余 | 已完成（已提交 `fc99d83`，未 push） |
| 3 | C2 | 场景渲染诊断与低多边形回退止血 | C0 | 新 U05 第一阶段 | 已完成（守卫 145/110、scene 10/10、assembleDebug 成功，未 push；截图受限见 T2.5） |
| 4 | C3 | 设计语言统一（层级/间距/留白/对齐） | C1 | 新 U01/U04 | 已完成（守卫 145/117/15、构建通过，未 push；2026-12-25 已补拍实机截图） |
| 4.5 | D | 本轮实机反馈修复批次 | C3 | 新 U02 前奏 + 用户实机反馈 | 已完成（守卫 145/124/15、domain 79、构建通过，未 push；已补拍实机截图） |
| 5 | C4 | 删除二次确认与全应用误触防线 | C3 | 新 U02 | 已完成（守卫 145/126、domain 82、SwipeRevealTest 3/3、构建通过，未 push；已补拍左滑露出截图） |
| 6 | C5 | 多预警轮播与多条详情 | C3/C4 | 新 U06 + 旧 B4 | 暂缓（用户确认先做 C6 → C8） |
| 7 | C6 | 首页地点跟手分页与 Dock 联动 | C5 | 新 U03 | 已完成（守卫 145/127、domain 82、构建通过，未 push；静态页已补拍，连续录屏待 C13） |
| 8 | C7 | 动效系统全应用补齐 | C3–C6 | 新 U07 | 待开工 |
| 9 | C8 | 场景写实升级 | C2 | 新 U05 第二阶段 | 已完成（守卫 145/128、scene 11、构建通过，未 push；已补拍 AGSL HIGH 火星/月球/木星截图） |
| 10 | C9 | 推荐随机与搜索性能 | C0 | 旧 B5（T08/T09） | 待开工 |
| 11 | C10 | 数据说明精简与署名资源 | C3 | 旧 B6（T11） | 待开工 |
| 12 | C11 | 环境折算模块 | C3 | 旧 B7（T10） | 待开工 |
| 13 | C12 | 特殊天体概率校准与回测 | C5 | 旧 B8（T12） | 待开工 |
| 14 | C13 | 全量收口与验收 | C1–C12 | 旧 B9 | 待开工 |

> D1–D6 默认项见 `docs/14` 0A.4；用户确认顺序 D → C4 → C6 → C8 已全部完成，剩余 C5/C7/C9–C13 待继续；C3 复核项 L1–L3 已确认（L1 5 类标签、L2 数据说明保持居中、L3 文案「15 日预报」）。

## 文件结构与职责（新增/大改）

| 文件 | 批次 | 职责 |
|---|---|---|
| `core/designsystem/.../tokens/LayoutTokens.kt` | C1/C3 | 新增 `dockOverlayHeight`、`listBottomInset`、`sectionSpacing`、`sectionLabelHeight`、`sheetContentBottomPadding` 等；间距阶梯 |
| `core/designsystem/.../tokens/MotionTokens.kt` | C7 | 语义化 spring/时长：Feedback/Transition/Content/Follow/Number；统一 motionEnabled |
| `core/designsystem/.../component/SectionHeader.kt`（改造已有未引用文件） | C3 | 首页/Sheet 统一区块标题（左对齐、可选动作/说明、48dp 热区） |
| `core/designsystem/.../component/AdaptiveText.kt`、`AdaptiveTextTokens.kt` | C1 | 完成所有角色迁移；若加纯函数适配测试可抽出 `TextFitPolicy` |
| `core/designsystem/.../component/FitText.kt` | C1 | 已删除（旧启发式接口，由 `AdaptiveText` 角色替代） |
| `core/scene/.../SceneRuntime.kt`、`ShaderScene.kt`、`SceneFallback.kt`、`ScenePlate.kt`、`SceneRuntimeTest.kt` | C2 | 诊断日志与路径判定；移除 Legacy 折线回退（删除 `WeatherScene.kt`）；`SceneTier` 真实分档；参考底图/柔光程序化写实回退 |
| `core/scene/...`（C8 写实管线） | C8 | GLES2/3 片元/顶点着色器、体积云/大气/地形/后处理；Filament 原型接入与量测 |
| `feature/weather/.../HomeScreen.kt`、`HomeHero.kt` | C3/C6 | 首页 pager/跟手、Hero 三段基线、底部留白、手势仲裁 |
| `feature/weather/.../home/ThreeDaySection.kt`、`HourlySection.kt`、`InstrumentGrid.kt`、`LifeAdviceSection.kt`、`ProcessCard.kt`、`WeatherAlertCard.kt` | C1/C3/C5 | 字体迁移、SectionHeader、轮播、数字/展开动效、概率口径 |
| `feature/weather/.../sheet/FifteenDaySheet.kt`、`LifeAdviceSheet.kt`、`XinghouSheet.kt` | C1/C3/C7 | 字体迁移、统一头/底距、展开动画、退场动画 |
| `feature/locations/.../ManageDestinationsScreen.kt`、`AddDestinationScreen.kt` | C1/C3/C4 | 字体迁移、对齐/padding、左滑只露按钮、单展开、撤销条 |
| `feature/settings/.../SettingsScreen.kt` | C3/C10 | 对齐/间距收口；C10 数据说明精简 |
| `core/designsystem/.../component/FloatingDock.kt` | C6 | 进度联动指示点/指示条，点击切换动画 |
| `core/designsystem/.../component/AlertGlyph.kt`（新建） | C5 | 预警/风险/监测级别图标 |
| `scripts/audit_v10.py`、`audit_deep.py`、`audit_metrics.py` | 各批 | 文档链接/归档、无低多边形回退、无滑动直接删除、pager/轮播、字体/间距/对齐、动效降级等守卫（先证伪旧实现） |

---

## Batch C0：文档、计划、归档与交接（本轮完成）

**Files:**
- Modify: `docs/14_v10_全量交叉审计与下一步待办.md`（新增 0A 节，横幅更新，旧链接改归档路径）
- Create: `docs/superpowers/plans/2026-12-25-v33-unified-plan.md`、`docs/17_v33_工作流切换交接文档.md`（已归档；现行交接见 `docs/18_v34_工作流切换交接文档.md`）
- Move: `docs/16_v31_工作流切换交接文档.md` → `docs/archive/16_v31_工作流切换交接文档.md`；`docs/superpowers/specs/2026-12-24-visual-ui-3d-refactor-design.md` → `docs/archive/2026-12-24-visual-ui-3d-refactor-design.md`
- Modify: `scripts/audit_v10.py`（`live_docs` 加 docs/17；归档断言加 docs/16 与旧 3D 设计；`REQUIRED_FILES` 加 docs/17）；`docs/superpowers/specs/2026-12-24-xinghou-visual-language-v3-design.md`（旧设计链接改归档路径）；`README.md`；`docs/archive/README.md`；`docs/superpowers/plans/2026-12-25-v32-audit-implementation.md`（顶部加接续说明）

**Tasks:**
- [x] **T0.1** 写入 `docs/14` 0A 节（U01–U08 现状证据/方案/验收、红线、默认项、调研链接、统一批次表、交叉审计记录）。
- [x] **T0.2** 新建统一计划与本文件；旧计划保留 B0–B2 记录并加接续说明。
- [x] **T0.3** 归档 docs/16 与旧视觉/3D 设计；更新 README、archive 索引、docs/14 与 v3 设计内引用。
- [x] **T0.4** 更新 `scripts/audit_v10.py` 文档链接与归档守卫。
- [x] **T0.5** 两轮独立只读交叉审计（A：覆盖/顺序/交接一致性；B：代码事实/行号/链接/守卫），修复后已回填 `docs/14` 0A.6（原工作流两个 Explore 子任务因额度失败，由接手工作流完成两轮复核）。
- [x] **T0.6** 运行守卫与单测，本地提交（不 push）。**结果**：全量守卫 133/110/10/14/9、77 个单测与 `:app:assembleDebug` 通过；C0 文档批次已提交（未 push），工作区干净。

---

## Batch C1：字体 Token 收尾与裸字号/行高守卫（旧 B3 剩余）

**Goal:** 消除剩余 22 处外部 `autoFitSp/fitSp`（9 个文件）、`LifeAdviceSheet.kt` 的 2 个裸字号（`11.sp`/`14.sp`）与 5 个文件的 `fontScale` 布局乘法，完成 T07/T01 收尾，为 C3 间距/对齐铺底。

**Files:**
- Modify: `HomeHero.kt`（4 处 autoFitSp → `XinghouText`/`HeroTemp` 等角色）、`ThreeDaySection.kt`（3 处）、`HourlySection.kt`（3 处 + 行高 fontScale 乘法）、`LifeAdviceSection.kt`（1 处）、`FifteenDaySheet.kt`（2 处 `fitSp` + fontScale）、`LifeAdviceSheet.kt`（3 处 + 裸 `11.sp/14.sp`）、`PinnedBlurHeader.kt`（1 处）、`ManageDestinationsScreen.kt`（4 处 + 卡片高度 fontScale）、`AddDestinationScreen.kt`（1 处）、`HomeScreen.kt`（底部 padding/Hero 高度/maxTempOverride 的 fontScale 乘法）
- Modify: `AdaptiveText.kt`、`AdaptiveTextTokens.kt`（补齐所需角色/行数/最小字号）、`FitText.kt`（删或仅兼容包装）
- Modify: `scripts/audit_v10.py`、`scripts/audit_deep.py`、`scripts/audit_metrics.py`、`docs/03`（字体/自适应口径）

**Interfaces:**
```kotlin
// AdaptiveTextTokens 角色补充示例（以实际实现为准）
val HeroTemp: AdaptiveRole      // SingleLineFit 24..104sp（C1 实测：200% 下允许降至 24sp 防溢出）
val RowValue: AdaptiveRole      // 3日/24h/15日 行内数值，单行缩放下限 10sp，tnum
val ListTitle: AdaptiveRole     // 管理/添加/15 日标题，WrapFirst，min 11sp
val Note: AdaptiveRole          // 说明/正文，WrapFirst，min 10sp
@Composable fun XinghouText(text: String, role: AdaptiveRole, modifier: Modifier = Modifier, ...)
```
高度一律 `heightIn(min = ...)` 或由内容决定；禁止 `dp * fontScale` 布局乘法。

**Tasks:**
- [x] **T1.1** 迁移 9 个文件的 `autoFitSp/fitSp` 到 `AdaptiveTextTokens`/`XinghouText`；`LifeAdviceSheet` 裸字号收口；`PinnedBlurHeader` 长标题 200% 换行/单行策略明确。**已完成**：新增 `HeroTitle/HeroCaption/HeroStatus/PinnedTitle/RowLabel/RowValue/RowMeta/CardTemp` 角色，全部 22 处迁移，`PinnedBlurHeader` 用 `PinnedTitle` 单行实测（min 11sp），管理/添加标题与卡片标题用 `PageTitle`/`ItemTitle` 换行。
- [x] **T1.2** 去除 `fontScale` 布局乘法：`HomeScreen.listBottomPadding`/`heroHeight`/`maxTempOverride`、`HourlySection` 行高与图标、`ThreeDaySection.rowMinHeight`、`FifteenDaySheet`、`ManageDestinationsScreen.cardHeight`；改用实测/实际行数/`AdaptiveTextTokens`；保留纯文本测量内的 density 行为，不显式乘 fontScale。**已完成**：`HomeScreen` 底部固定 128dp（C3 再改 token 公式）、去掉 Hero 随字号增高与 `fontScale>=1.5` 分支；`HourlySection` 行高由角色行高 `toDp()` 换算、图标 24dp；`Manage` 卡片最小高 112dp 随内容增高；`HeroTemp` 最小 24sp。
- [x] **T1.3** `FitText.kt` 收口：删除或标 `@Deprecated` 并禁止新调用；`audit_v10` 旧 `HomeHero 含 autoFitSp` 等断言同步改写，新断言能证伪迁移前实现。**已完成**：删除 `FitText.kt`，`audit_v10` 改为 `XinghouText` 断言并新增 3 项 C1 守卫；`audit_deep` 同步。
- [x] **T1.4** 仪表 200% 复核：`InstrumentGrid`/`InstrumentGauges` 同行等高、说明 2 行/长文案时仪表底对齐不挤压；`cellHeight/captionMinHeight` 若需改同步 token/docs/守卫。**已完成**：仪表已走 `XinghouText`（Caption/Metric），`cellHeight=164dp`/`captionMinHeight=32dp` 保持，`heightIn`/`IntrinsicSize.Min` 支持长说明增高并底对齐。
- [x] **T1.5** 新增静态守卫：扫描 `feature/`、`app/`、`core/` 的 `.sp` 使用（白名单 `tokens/`、`AdaptiveText.kt`）；扫描 `autoFitSp(`/`fitSp(`/`textWidthEm` 全仓 0 命中；扫描 `fontScale` 0 命中。**已完成**：守卫覆盖 `feature/`、`app/`、`core/`（排除 build 与测试），旧接口 0 命中、白名单外 `.sp` 0 命中、`fontScale` 0 命中；`REQUIRED_FILES` 删 FitText、加 AdaptiveText/AdaptiveTextTokens/TextFitPolicy。
- [x] **T1.6** 验证：单测 200% 下关键文本角色实际字号增长；`:core:domain:test`、`:app:assembleDebug`；全部守卫；393/320/200% 首页/15 日/生活建议/管理/添加/设置截图（与 C3 一起重拍基线）；**已完成代码级验证**：`TextFitPolicyTest` 5/5（含 200% 实际字号增长且不溢出、base<min 不放大）、`:core:domain:test` 77/77、`:app:assembleDebug` 成功、全部守卫 136/110/10/14/9；截图留待 C3 统一重拍（本机 AVD 启动后崩溃/掉线，未采集）。
- [x] **T1.7** 两轮独立只读交叉审计 + 本地提交：`refactor(ui): 完成字体自适应迁移并移除fontScale布局乘法`。**已完成**：见 `docs/14` 0A.6 C1 记录，提交见 git log（未 push）。

**验收：** 外部 `autoFitSp/fitSp` 调用 0；裸 `.sp` 0（白名单外）；`fontScale` 布局乘法 0；200% 下文本真实放大且容器随内容增高不截断；旧守卫更新且新守卫能证伪旧实现。

---

## Batch C2：场景渲染诊断与低多边形回退止血（U05 第一阶段）

**Goal:** 立即消除用户手机上的折线/椭圆低多边形观感；让 `SceneQuality` 真正控制渲染；为 C8 写实升级建立可测基线。

**Files（已按实施更新）：**
- Modify: `core/scene/.../SceneRuntime.kt`（`SceneTier` / `ScenePath` / `resolveScenePath` / `SceneDiagnostics`；`SceneHost(state, quality, paused)`；选择器首档 API<33 走 MEDIUM/LOW，新增 `resetHysteresis()`，恢复逐档回升）
- Modify: `core/scene/.../ShaderScene.kt`（移除 Legacy 调用；着色器创建失败写诊断日志；`uDetail` 控制 fBm 步进并归一化；`ScaledShaderCanvas` 按 `resolutionScale` 降采样渲染）；删除 `core/scene/.../WeatherScene.kt`
- Create: `core/scene/.../SceneFallback.kt`（`SceneFallback` / `SoftSkyScene` / `SoftWeatherVeil`；参考底图 + 柔光程序化回退，无折线/椭圆）
- Modify: `core/scene/.../ScenePlate.kt`（支持 `layers`、柔光团替换 `drawOval`、注释同步）；`feature/weather/.../HomeHero.kt`（下发 `quality/paused`、STATIC 停相位与漂移、暂停复位滞回）；`core/scene/build.gradle.kts`（JUnit 与离线版本约束）
- Guards: `scripts/audit_v10.py`（145 项：移除 Legacy/`WeatherScene.kt`/`lineTo`/`relativeLineTo`/`drawOval`/`addOval`/`Path()` 断言（含子目录扫描），四份 AGSL 均在 `$NOISE_COMMON` 前声明 `uDetail`，新增 `SceneFallback`、`ScaledShaderCanvas`、`SceneTier`/`ScenePath`/诊断断言与 HomeHero 下发断言）；`scripts/audit_deep.py`（110 项：重写旧低多边形守卫为“旧回退已移除 + 写实回退/分档生效”，加密 HomeHero 暂停/档位/复位断言）；新建 `core/scene/src/test/java/.../SceneRuntimeTest.kt`（10 项）

**Interfaces：**
```kotlin
enum class SceneQuality { HIGH, MEDIUM, LOW, STATIC }
data class SceneTier(
    val animate: Boolean,
    val resolutionScale: Float, // 1f / 0.75f / 0.5f / 0f(静态)
    val cloudSteps: Int,
    val layerCount: Int,
)
fun SceneQuality.tier(): SceneTier
enum class ScenePath { AGSL, FALLBACK_PLATE, FALLBACK_SOFT, STATIC_PLATE, STATIC_SOFT }
fun resolveScenePath(quality: SceneQuality, sdkInt: Int, agslReady: Boolean, hasPlate: Boolean): ScenePath
@Composable fun SceneHost(state: SceneState, quality: SceneQuality, paused: Boolean, modifier: Modifier = Modifier, preferFilament: Boolean = false)
```
回退优先级：HIGH/MEDIUM/LOW 走 AGSL（API33+ 且 shader 可用）或写实回退（API26–32 / AGSL 失败：参考底图 `ScenePlateLayer`，无底图地球城镇走 `SoftSkyScene`）；STATIC 走参考底图/柔光单帧；`LegacyHeroScene` 已不存在。

**Tasks：**
- [x] **T2.1** 真机路径诊断：`SceneDiagnostics`（tag `XinghouScene`）在路径/档位变化时记录 `path / quality / sdk / kind / shader / tier`，着色器失败记录 `shader=... unavailable`；确认步骤写入 `docs/03` 第 6 节与 `docs/17` 第 11 节；主界面无技术词。
- [x] **T2.2** 写实回退实现：`SceneFallback.kt` 用随包参考底图 + 光照/氛围层（`ScenePlateLayer`，层数随档位）或 `SoftSkyScene`（渐变天空 + 柔光云层 + 地平线雾带 + 条件降水）输出；`WeatherVeil` 回退为 `SoftWeatherVeil`；`WeatherScene.kt` 与全部 `Path.lineTo`/`drawOval` 已删除。
- [x] **T2.3** 质量档真实分档：`SceneTier` 控制 `resolutionScale / cloudSteps / layerCount / animate`；AGSL 用 `ScaledShaderCanvas` 降采样 + `uDetail` 步进；回退层数按 `layerCount`；`STATIC` 走单帧并停相位/漂移；`paused`/后台/减少动效停帧并复位滞回；`SceneQualitySelector` 首档 API<33 为 MEDIUM（低内存 LOW），恢复逐档 LOW→MEDIUM→HIGH。
- [x] **T2.4** 守卫与测试：`SceneRuntimeTest` 10/10 覆盖初始档位（API<33 走写实回退而非 STATIC）、STATIC 单帧路径、AGSL 条件、档位参数单调、1s 降档/3s 逐档恢复、暂停复位与中段帧打断连续窗口；`audit_deep` 断言旧低多边形回退已移除且新回退/分档生效（对旧实现会 FAIL）。
- [x] **T2.5** 渲染基线采集（受限）：本机 `xinghou_test` AVD 启动后 qemu 崩溃（退出码 `0xC0000005`，与 C1 记录一致），未采集到截图与帧率；已在代码内提供 `adb logcat -s XinghouScene` 真机路径核对，模拟器各 SceneKind 截图矩阵留待 C13/可用环境的补拍，不伪造。
- [x] **T2.6** 文档（`docs/03` 场景节、`docs/10` 架构、`docs/14` 0A.6/0A.7、`docs/17`、README）同步；两轮独立只读交叉审计；本地提交：`fix(scene): 移除低多边形回退并让场景质量档真正分档`（未 push）。

**验收：** 静态与单测层面已达成：API26–35 用户可见路径均不存在折线/椭圆低多边形；`STATIC/LOW` 的参数与停帧真实生效；守卫可证伪旧实现。视觉/帧率实机对照因本机 AVD 崩溃未完成，需在用户真机或 C13 可用模拟器上补拍（不伪造）。

---

## Batch C3：设计语言统一（U01/U04，先蓝图后代码）

**Goal:** 建立统一排版 2.0 规则与全页蓝图，收口层级、对齐、间距、底部留白；所有页面与 Sheet 视觉语言一致、精致、清晰。

**Files:**
- Spec/Blueprint: `docs/superpowers/specs/2026-12-25-v33-editorial-layout-2-design.md`（新建，逐元素位置/尺寸/对齐/间距/最大行数表；393/320/200%）
- Modify: `LayoutTokens.kt`、`ComponentTokens.kt`、`XinghouTypeScale.kt`（如需）
- Modify: `core/designsystem/.../component/SectionHeader.kt`（已有未引用组件，改造并启用）
- Modify: `HomeScreen.kt`、`HomeHero.kt`、`ThreeDaySection.kt`、`HourlySection.kt`、`ProcessCard.kt`、`InstrumentGrid.kt`、`LifeAdviceSection.kt`、`WeatherAlertCard.kt`、`FifteenDaySheet.kt`、`LifeAdviceSheet.kt`、`XinghouSheet.kt`、`ManageDestinationsScreen.kt`、`AddDestinationScreen.kt`、`SettingsScreen.kt`
- Guards: `audit_v10.py`、`audit_deep.py`、`audit_metrics.py`；`docs/03`（排版 2.0 规则）

**Interfaces:**
```kotlin
object LayoutTokens {
    val dockOverlayHeight = 76.dp
    val listBottomInset = 16.dp
    val sheetContentBottomPadding = 20.dp
    val sectionLabelHeight = 20.dp
}
@Composable fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
    caption: String? = null,
)
```
规则：页面/区块标题/正文/列表项左对齐 `pagePadding`；仅纯图标、仪表图形、24h 列、空态、首页 Footer「数据说明」入口（L2）允许居中；间距仅 4/8/12/16/24/32dp；底部 `listBottomPadding = dockOverlayHeight + listBottomInset + navigationBottomInset`（不乘 fontScale）；Sheet 底距由壳单点提供。

**Tasks:**
- [x] **T3.1** 产出排版 2.0 规范 + 全页蓝图（先给用户/评审确认 D1 与 L1–L3）；蓝图含首页各区块、15 日、生活建议、管理、添加、设置、预警/环境折算 Sheet，标注 x/y/w/h/对齐/基线/底部 Dock 区。**已完成**：蓝图 `docs/superpowers/specs/2026-12-25-v33-editorial-layout-2-design.md`；用户确认 L1 按默认 5 类标签、L2 数据说明保持居中、L3 动作文案「15 日预报」（提交 `b621594`）。
- [x] **T3.2** Token 收口：新增 `dockOverlayHeight/listBottomInset/sheetContentBottomPadding/sectionLabelHeight`；`HomeScreen.listBottomPadding` 改公式并删除 `fontScale` 乘法；`FooterNote` 与底部间距合并；Sheet 内容底距统一，去掉各页重复 24dp。**已完成**：`listBottomPadding = dockOverlayHeight + listBottomInset + navigationBottomInset`（无 inset 时 92dp）；`XinghouSheet` 统一 `navigationBarsPadding + 20dp` 底距，15 日/生活建议/预警详情移除重复底部 padding。
- [x] **T3.3** 首页层级：改造并启用 `SectionHeader`，用于 3 日/24h/过程/观测/生活建议/预警区；`ProcessCard` 复用；3 日「查看 15 日天气预报」移到区块标题动作；Hero 三段固定基线；预警区留出轮播位置（C5 接入）。**已完成**：`SectionHeader(title, modifier, action, caption)` 无编号；首页 6 类区块使用「预报/逐时/观测/建议/提示」与过程 `summary.title`；3 日标题行动作「15 日预报」并移除旧底部入口（`ThreeDaySection` 去掉 `onOpen15Day`）；Hero 三段基线 + 6/4/4/86% 余量分配（先保留 minSp 行高与最小行盒）高度预算；`ProcessCard` 改为仅 SheetTitle + Caption。
- [x] **T3.4** 全页对齐/间距/精致度：管理/添加/设置标题栏统一左对齐 + 48dp 返回热区；全页/卡片内边距/行距收口；发丝线两级、数值 `tnum`、图标尺寸、空态与错误提示居中对齐规则；管理/添加卡片、设置行、Sheet 头/内容边距统一。**已完成**：生活建议网格/生活建议 Sheet 三日列左对齐；管理搜索框与添加入口统一 48dp/12dp/16-48 间距；管理卡 16/16 内边距、撤销条 2 行（`heightIn` 最小 56dp）与 12dp 间隔、撤销可见时列表底距 128dp；添加卡 16/12；设置行 label weight + 值右对齐 2 行（clickable 在 padding 外 52dp 热区）、信息 12dp、署名 8dp、底 32dp；吸顶宽屏 24dp 页边距、箭头 18dp；Dock 胶囊内边距 16/点距 4；15 日统一两行布局（标签 72/温度 80，不按字号宽度分支）+ `RowTitle`；`audit_deep` 间距扫描 6/10/14/18dp 清零（剥离行/块注释）。
- [x] **T3.5** 守卫：`audit_metrics` 断言新 token 与 `listBottomPadding` 公式；`audit_deep` 断言 `SectionHeader` 在首页各区块复用、无旧 `Alignment.CenterEnd` 3 日入口、无 `fontScale` 布局乘法；扫描非白名单 6/10/14/18dp（白名单旧 token/圆角/头部等）；旧守卫同步更新且能证伪旧实现。**已完成**：`audit_v10` 145/145、`audit_deep` 117/117（新增 SectionHeader/6 类区块/15 日移动作/Footer L2 与含导航 inset 的底部公式/生活建议左对齐/Sheet 单点底距/15 日统一两行布局与 RowTitle/间距扫描 7 项）、`audit_metrics` 15/15（新增 4 token + 底部公式含导航 inset）。
- [ ] **T3.6** 截图：393/320/200%/平板/横屏全页（首屏 + 滚动到底部），像素测量底部最后内容到 Dock 上沿 16dp±4；更新 `docs/screenshots/README.md`。**受限**：本机 `xinghou_test` AVD 启动后 qemu 崩溃（0xC0000005），未采集新截图；已在截图索引如实记录，留待 C13/可用环境或真机补拍，不伪造。
- [x] **T3.7** 两轮独立只读交叉审计；同步 `docs/03`/`docs/10`/README；本地提交：`feat(ui): 统一观测台排版层级、间距与底部留白`（本地提交未 push，见 git log）。

**验收：** 首页各区块均有层级起点且左对齐一致；底部额外空白 ≤ 24dp 且不随 fontScale 膨胀；200% 无挤压/截断；全页间距在对齐的 8pt 阶梯（允许 4dp 例外）；守卫可证伪旧实现。**代码/静态/单测层面已达成；截图与像素实测因 AVD 崩溃留待补拍。**

---

## Batch C4：删除二次确认与全应用误触防线（U02）

**Goal:** 左滑只露出删除按钮，只有点击按钮才删除；同一时刻最多一张卡展开；全应用误触路径审计并加固。

**Files:**
- Modify: `feature/locations/.../ManageDestinationsScreen.kt`（`ManagedDestinationCard` 左滑/删除/撤销/单展开/防连点）
- Guard: `scripts/audit_deep.py`（新断言：拖动/`onDragEnd` 不调用 `onDelete`；按钮仍调用；单展开状态；撤销条非 Ellipsis 关键名称）；新建纯函数测试（吸附阈值/方向判定可抽出 `SwipeRevealState`）
- Docs: `docs/14` 或 `docs/superpowers/specs/2026-12-25-v33-editorial-layout-2-design.md` 附「误触点审计清单」勾选结果

**Interfaces:**
```kotlin
// 可抽出的纯状态/阈值（便于单测）
internal fun settleReveal(currentPx: Float, revealWidthPx: Float, velocityPxPerSec: Float): Boolean
@Composable internal fun ManagedDestinationCard(..., revealed: Boolean, onRevealRequest: (Boolean) -> Unit, ...)
```
（实现细节可调整，但必须满足：拖动不删、按钮删、单展开、可动画、可测。）

**Tasks:**
- [ ] **T4.1** 先写失败守卫：对当前 `ManageDestinationsScreen.kt` 断言 `onDragEnd`/横向拖动回调中不得出现 `onDelete(`，运行应 FAIL。
- [ ] **T4.2** 重写左滑：`onDragStart` 保留当前偏移；`onHorizontalDrag` 仅横向消费并限制 `0..revealWidth`；`onDragEnd` 只按阈值/速度吸附展开或收回（`Animatable`/spring），**永不调用 `onDelete`**；删除按钮 `xinghouClickable` 点击后执行删除并防连点（删除后立即失活）。
- [ ] **T4.3** 单展开：展开状态提升（`openId` 或 `revealedId`）；列表滚动/搜索词变化/切换选中时自动收回；点击已展开卡片先收回；删除后 `animateItem` 协作（具体动效可在 C7 统一精修但本批不得回退）。
- [ ] **T4.4** 撤销条：5 秒撤销保留；显示完整名称（允许 2 行或 `displayTitle/shortName`），入场/退出接入统一过渡（C7 精修）；「至少保留 1 个」提示保持。
- [ ] **T4.5** 全应用误触点审计并逐项加固/记录：管理恢复默认确认文案具体化（列出清空自定义项数/恢复默认项）；管理卡片拖动后不触发点击；Hero 横向拖动与点击/单位切换冲突（在 C6 处理但本批记录）；Dock 圆点热区/防抖（C6）；Sheet 遮罩/返回键（C5/C7）；搜索清除/返回热区 320/200%；添加页上限提示；无数据丢失路径。
- [ ] **T4.6** 守卫/单测/截图：`settleReveal` 单测（阈值、速度、边界）；`audit_deep` 新断言（旧实现 FAIL、新实现 PASS）；截图/录屏：左滑未松手中间态、松手展开、点击删除、撤销恢复、至少保留 1 个、恢复默认确认、320/200%。
- [ ] **T4.7** 两轮独立只读交叉审计；本地提交：`fix(ui): 左滑仅露出删除按钮并补齐误触防线`。

**验收：** 任一滑动/拖动/长按均不会直接删除；必须点击删除按钮；误删可由撤销条恢复；同时只展开一张；无文字截断关键名称；守卫可证伪旧实现。

---

## Batch C5：多预警横向轮播与多条详情（U06 + 旧 B4）

**Goal:** 首页多预警按参考图横向轮播（peek 卡 + 指示条），点击进入多条卡片详情；收口概率/监测展示口径。

**Files:**
- Create: `core/designsystem/.../component/AlertGlyph.kt`
- Modify: `WeatherAlertCard.kt`（卡片结构/级别图标/标签/时间 meta；新增 `AlertCarousel`、重写 `AlertDetailSheet` 多条）、`HomeScreen.kt`（传全部非 persistent alerts、选中项/初始索引、Sheet 调用）、`ProcessCard.kt`/`FifteenDaySheet.kt`（概率口径）、`XinghouSheet.kt`（多卡片滚动/底距）
- Guards: `audit_deep.py`（Home 接收全部 alerts 并过滤 persistent；源码含 pager/轮播与指示器；`AlertDetailSheet` 接收列表；无「星候预警」；无无入口「另有 N 条」）；截图

**Interfaces:**
```kotlin
@Composable internal fun AlertCarousel(
    alerts: List<WeatherAlert>, nowMillis: Long,
    onAlertClick: (Int) -> Unit, modifier: Modifier = Modifier,
)
@Composable internal fun AlertDetailSheet(
    alerts: List<WeatherAlert>, initialIndex: Int?, nowMillis: Long, onDismiss: () -> Unit,
)
```
卡片字段：级别图标（`HazardKind`/`AlertSeverity`）、3dp 级别条、标签（预警/风险提示/监测/环境提示）、标题、meta（相对更新时间/提前量/有效期/概率仅非空）、正文、行动建议；详情增补 `expiresAtMillis`/影响范围；`persistent` 仅进详情「环境提示」组。

**Tasks:**
- [ ] **T5.1** 先写失败守卫：当前 `HomeScreen` 只取 firstOrNull、详情单条参数 → 新断言 FAIL；再改实现。
- [ ] **T5.2** `AlertCarousel`：`HorizontalPager`（可见约 88% 卡宽 + `pageSpacing=12dp` + `contentPadding` 对齐页面边距，peek 下一张）；>1 条显示底部细条/圆点指示器并随 `currentPageOffsetFraction` 跟手（`MotionTokens.DockDot`）；单条隐藏指示条复用原单卡样式；`motionEnabled=false` 时即时切换。
- [ ] **T5.3** `WeatherAlertCard`：级别图标/色条/标签/标题/meta/正文/行动建议；保留文字不截断/最多行数；`AlertGlyph` 简洁线性/实心双风格，符合观测台语汇。
- [ ] **T5.4** `AlertDetailSheet`：统一 `XinghouSheet`（上限 94%/自适应高度/可滚动/左对齐头「预警与风险」）；活跃组全部卡片 + 「环境提示」组；点击首页卡片打开并高亮/定位对应项；关闭统一走 `dismiss()`（返回键不直接置空，同步修旧 P1）。
- [ ] **T5.5** 概率口径：未校准/无依据时 `probabilityPct` 不展示；`ProcessCard`「降水概率」与 15 日概率在 C12 校准前改为中性表述或隐藏；`MONITOR/WATCH` 显示「监测」。
- [ ] **T5.6** 守卫/截图：`audit_deep` 新断言；单条/多条首卡与 peek/指示条/点击详情多卡片/仅环境提示/无预警 393/320/200% 截图；TalkBack 语义（第 N 条/共 M 条、级别/标签/正文）。
- [ ] **T5.7** 两轮独立只读交叉审计；同步 docs/03、docs/14 0.7 状态；本地提交：`feat(alerts): 多预警横向轮播与多条详情卡片`。

**验收：** 多条预警可在首页左右滑动查看、有 peek 与跟手指示条；点击任意条打开含全部预警与分组环境的详情；单条样式不退化；概率仅在有依据时显示；无「星候预警」。

---

## Batch C6：首页地点跟手分页与 Dock 联动（U03）

**Goal:** 首页地点可跟手左右滑动、停在两地点中间并看到相邻地点，松手按距离/速度吸附；Dock 指示随进度联动。

**Files:**
- Modify: `HomeScreen.kt`（`HorizontalPager` 承载 `HomePageContent`，同步 `selectedIndex`；移除/降级 `AnimatedContent`）、`HomeHero.kt`（移除阈值拖动与硬编码 drag 视差，接收 pager 进度/或由父层 `graphicsLayer` 驱动）、`FloatingDock.kt`（进度联动/点击动画）、`HomeViewModel.kt`/`XinghouNavHost.kt`（选中状态、删除当前页后的索引处理）
- Guards: `audit_deep.py`（无 `detectHorizontalDragGestures` 阈值翻页/`onSelectNext` 由 Hero 拖动触发；含 `HorizontalPager`；Dock 进度参数）；截图/录屏（50% 中间态）

**Interfaces:**
```kotlin
@Composable fun HomePager(pages: List<CelestialBody>, selectedId: String, onSelected: (String) -> Unit, ...)
// 或等价：rememberPagerState + HorizontalPager(beyondViewportPageCount = 1, key = { pages[it].id })
@Composable fun FloatingDock(pageCount: Int, currentPage: Int, pageOffsetFraction: Float, ...)
```
视觉参数：相邻页 `graphicsLayer` 缩放 1→0.96、透明度 1→0.55、场景/文字轻微视差；指示点/条随 `pageOffsetFraction` 插值；边界橡皮筋；单页时禁用滑动。

**Tasks:**
- [ ] **T6.1** 先写失败守卫/测试：当前 `HomeHero` 阈值翻页 → 新断言 FAIL；`HotSpot`/手柄切换状态单测：`snapshotFlow { pagerState.settledPage }` 写回 repository、`selectedIndex` 外部变化触发 `animateScrollToPage`、删除当前页时索引夹紧。
- [ ] **T6.2** 接入 `HorizontalPager`：每页 `HomePageContent`（Hero + 区块 + 列表；`LazyListState` 按 body.id `rememberSaveable`）；`beyondViewportPageCount=1`；仅相邻页组合；切页时 Haze 源/暂停/tilt 正确更新。
- [ ] **T6.3** 跟手视觉与手势仲裁：Hero/整页横向拖动由 pager 处理，垂直滚动优先；移除 `detectHorizontalDragGestures` 阈值翻页与 `drag*0.35/0.18`；拖动进度驱动每页缩放/透明度/场景视差；`AnimatedContent` 仅保留非手势/系统关闭动效时的淡入或移除；**嵌套横向手势**（C5 预警轮播 `HorizontalPager`、24h `LazyRow`）在自身区域内消费横向拖动、不得触发整页切换（与 C5 轮播手势仲裁一并验收）。
- [ ] **T6.4** Dock 联动：`FloatingDock` 接收偏移进度，圆点/指示条宽度与透明度连续插值；点击圆点/胶囊 `animateScrollToPage(next)` 并触觉反馈；保留 7 点窗口；`pageCount==1` 禁用。
- [ ] **T6.5** 删除/添加/管理页返回时 pager 状态一致：管理页删除当前目的地后 pager 页数/索引正确，无越界/闪白；添加新地点后选中项正确。
- [ ] **T6.6** 守卫/验收：`audit_deep` 新断言；录屏/连续截图：拖动 25%/50%/75% 中间态（两地点同时可见、Dock 指示跟随）、松手吸附/回弹、边界阻尼、点击圆点切换、竖向滚动与 24h 横滑/预警轮播不冲突、320/200%/横屏；低端模拟器帧率记录。
- [ ] **T6.7** 两轮独立只读交叉审计；同步 docs/03；本地提交：`feat(ui): 首页地点跟手分页与Dock进度联动`。

**验收：** 拖动跟手无跳变，可停在两地点中间并看到相邻地点；松手按距离/速度吸附；Dock 指示跟手；不与垂直滚动/子横滑冲突；无越界/闪白；动画关闭时仍可切换。

---

## Batch C7：动效系统全应用补齐（U07）

**Goal:** 按 M3 motion physics 语义重建 `MotionTokens`，补齐导航/列表/数字/展开/撤销/骨架/图标/场景过渡，并全量尊重减少动效。

**Files:**
- Modify: `core/designsystem/.../tokens/MotionTokens.kt`、新增 `Motion.kt`（`xinghouAnimate*`/`motionEnabled` 统一封装、系统 duration scale 检测）
- Modify: `HomeScreen.kt`、`HomeHero.kt`、`ThreeDaySection.kt`、`HourlySection.kt`、`InstrumentGrid.kt`、`LifeAdviceSection.kt`、`WeatherAlertCard.kt`、`FifteenDaySheet.kt`、`LifeAdviceSheet.kt`、`ManageDestinationsScreen.kt`、`AddDestinationScreen.kt`、`SettingsScreen.kt`、`XinghouNavHost.kt`、`FloatingDock.kt`、`XinghouSheet.kt`、`PinnedBlurHeader.kt`、`SceneThumbnail.kt`
- Guards: `audit_deep.py`（动画 API 白名单/封装断言、`LocalMotionEnabled` 读取）；录屏/抽帧；`docs/03` 动效节

**Interfaces:**
```kotlin
object MotionTokens {
    // 兼容旧名 + 语义分组
    object Feedback { val press: SpringSpec<Float>; val toggle: SpringSpec<Float> }
    object Transition { val pageIn: ...; val pageOut: ...; val sheetIn: ...; val sheetOut: ... }
    object Content { val enter: ...; val exit: ...; val expand: ...; val collapse: ...; val staggerStep: Int }
    object Follow { val drag: ...; val snap: ... }
    object Number { val roll: ... }
}
@Composable fun rememberMotionEnabled(): Boolean // 应用开关 && 系统动画缩放 > 0
```
Compose BOM 2024.09.00 无完整 `MotionScheme`，使用 `spring(dampingRatio, stiffness)` + `CubicBezierEasing` 等价实现；spatial 可轻微回弹，effects（颜色/透明度）damping=1 不回弹。

**Tasks:**
- [ ] **T7.1** `MotionTokens 2.0` + `rememberMotionEnabled`（监听应用开关与 `Settings.Global.ANIMATOR_DURATION_SCALE`/`TRANSITION_ANIMATION_SCALE` 变化）；旧名保留避免大面积破坏。
- [ ] **T7.2** 导航/页面：`NavHost` 进入/退出过渡（fade + 轻微 scale/slide 或共享容器，配合预测性返回；核对 navigation-compose 版本可用 API）；所有 Sheet 退场走 `dismiss()` 动画（含 BackHandler/遮罩/下拉），`HomeScreen` 不再直接置空。
- [ ] **T7.3** 首页与列表内容：首页区块首次进入轻量 stagger/fade（仅首屏一次，切页/滚动回来不重复）；预警轮播切换/卡片进入；管理搜索/添加搜索结果变化过渡、撤销条进入/退出；设置分组/折叠；15 日行内展开（`animateContentSize` + 箭头旋转）；生活建议/预警详情展开；缩略图/搜索加载骨架或占位淡入；空态淡入。
- [ ] **T7.4** 数字与反馈：Hero 温度/24h/概率/仪表数值变化 `NumberRoll`（等宽 `tnum`，单位切换平滑）；按钮按压统一 `xinghouClickable` + 触觉覆盖（Dock、删除、添加、返回、Sheet 关闭、生活建议、15 日行、设置开关、温度点击、清除/搜索）；图标状态过渡（下箭头/对勾/清除/单位）；`notice` 提示条进入/退出。
- [ ] **T7.5** 场景/主题联动：昼夜/天气 veil/云尘状态变化 600–900ms 平滑插值（由 `condition`/`sunElevationDeg`/`HeroPalette` 驱动）；主题 accent 过渡覆盖场景切换（C6 pager 联动）；`paused`/后台/Sheet 打开停帧。
- [ ] **T7.6** 性能与降级：所有动画走 `graphicsLayer`/draw 层/`animateContentSize`，禁止布局重排循环；关闭动效后全部页面可用且无残留半透明/位移；低端模拟器帧率记录；`audit_deep` 新断言（直接使用 `animate*`/`AnimatedVisibility`/`animateItem`/`rememberInfiniteTransition` 等需经封装/读取 motionEnabled；能证伪旧代码）。
- [ ] **T7.7** 验收：逐项清单勾选；真机/模拟器录屏抽帧（首页入场、切换地点、轮播、展开、删除撤销、管理/设置转场、关闭动效）；两轮独立只读交叉审计；同步 docs/03；本地提交：`feat(ui): 补齐全应用语义化动效与减少动效降级`。

**验收：** 清单全勾；无跳变/生硬切换；关闭动效后关键反馈保留且可用；无新增卡顿；守卫可证伪旧实现。

---

## Batch C8：场景写实升级（U05 第二阶段）

**Goal:** 把天体 Hero 场景提升到接近太空模拟游戏（SpaceEngine/Universe Sandbox 思路）的写实与动态层次；以原型量测决定 Filament 或自研 GLES/AGSL 默认路线。

**Files:**
- Prototype（可在分支/独立 screen 或 `debug` 入口，不破坏主界面）：Filament 路线（`core/scene/.../FilamentSceneRenderer` + `FilamentProbeView` 扩展）；自研路线（`core/scene/...` 新增 GLES/AGSL 管线、预烘焙/程序化噪声资源、大气 LUT、云 raymarch、地形高度场/法线、后处理）
- Assets/scripts: 若需预烘焙 3D/2D 噪声/云剖面纹理（小体积、离线生成），脚本登记 `scripts/`、`scenes/manifest.json` 或 `data/sources_manifest.csv`
- Modify: `ShaderScene.kt`、`SceneFallback.kt`、`SceneRuntime.kt`、`SceneMask.kt`/`ScenePalette.kt`、`HomeHero.kt`（质量/暂停/进度）
- Guards: `audit_deep.py`（无直线折线地形/椭圆星球；场景分层字段/质量档断言）、单测；`docs/03` 场景规范

**Interfaces（原型与最终统一）：**
```kotlin
data class SceneLayerConfig(
    val sky: SkyModel,          // 物理/解析大气散射参数（Rayleigh/Mie/ozone 或行星定制）
    val cloud: CloudModel,      // coverage/type/height/raymarch steps
    val terrain: TerrainModel,  // 程序化高度场/法线/材质（或 2.5D 高度图光照）
    val veil: VeilModel,        // 尘/雨雪/霾/热辉
    val post: PostConfig,       // bloom/tonemap/soft particles
)
fun sceneLayerConfig(kind: SceneKind, condition: String, palette: HeroPalette, quality: SceneQuality): SceneLayerConfig
```
**Tasks:**
- [ ] **T8.1** 技术原型 A/B（Filament vs 自研 GLES/AGSL）：各实现 1 个地球+1 个火星+1 个黑洞/超新星场景，测量 APK 体积增量、首帧、内存、低端模拟器帧率、观感截图；对照 0A.5 调研资料（Nubis 体积云、Hillaire 大气、SpaceEngine 地形/材质、Universe Sandbox 软粒子/辉光）；产出量测表与默认路线建议（对照 D6 门槛：APK 增量 ≤ 8MB、高端 60fps/低端 ≥ 30fps）。
- [ ] **T8.2** 选定路线落地主渲染：按 `SceneKind` 建立分层模板（地球、火星、月球/水星、金星、巨行星、土卫六、深海、系外、黑洞、超新星、磁星、星系、熔岩行星）；地形/云/星云全部域扭曲 fBm + 高度场/噪声；物理大气散射（可按行星调参：地球蓝、火星尘橙、金星厚云、土卫六橙霾、月面真空）；云/尘多层 + 软粒子过渡；后处理 bloom/tonemap。
- [ ] **T8.3** 天气/昼夜/交互联动：`condition`/`HeroPalette`/`sunElevationDeg`/`daylight` 驱动云量、降水/雪、尘暴、veil、极光/岩浆/辉光；昼夜/天气切换平滑插值；tilt 视差保留；`paused`/后台/Sheet 打开停帧；C6 pager 进度驱动相邻页场景视差。
- [ ] **T8.4** 质量档与回退统一：HIGH/MEDIUM/LOW 仅降分辨率/步进/层数/帧率（不换风格）；STATIC 用同风格参考底图/单帧渲染；API26–32 GLES 与 API33+ AGSL 输出一致（同一场景参数/色板）；Filament 若选为 HIGH 档则失败自动回退到自研写实路径。
- [ ] **T8.5** 性能/体积验收：记录 APK 大小、首帧、内存、帧率（模拟器 + 用户真机按交接步骤）；必要时降默认档；确保不引入联网/权限。
- [ ] **T8.6** 守卫/截图：`audit_deep` 禁止低多边形退化、断言分层配置/质量档；各 SceneKind 393/320/200%/横屏截图；与调研参考质感对照评审；两轮独立只读交叉审计；同步 `docs/03`/`docs/10`/README；本地提交（可拆 `feat(scene): 场景写实管线原型与量测`、`feat(scene): 接入写实分层场景并统一各端回退`）。

**验收：** 主流场景具备写实天空/大气、体积感云/尘、程序化地形/表面与后处理；无低多边形；各 API 档位风格一致、性能达标；体积/帧率数据记录在案；守卫可证伪旧实现。

---

## Batch C9：推荐随机 + 搜索性能（旧 B5，T08/T09）

按旧计划 [2026-12-25-v32-audit-implementation.md](2026-12-25-v32-audit-implementation.md) 的 **Batch B5** 执行（内容不变）：`RecommendationSession` 进程级分层随机 16 席（排除已添加不足回退）、`DestinationSearchIndex` 预归一化 + `rememberDestinationSearchResults` 120ms 防抖/后台搜索、缩略图并发与 `ThumbCache` 同步、单测/性能守卫/文档同步。提交 `feat(data): 推荐地点冷启动分层随机与搜索索引防抖优化`。

- [ ] **T9.1** 推荐随机（含 `FeaturedDestinationsTest`、`audit_deep` 旧静态 ID 断言改写）。
- [ ] **T9.2** 搜索索引/防抖/后台（保持 `AddDestinationScreen` 无 `LaunchedEffect` 守卫；旧搜索测试语义保留）。
- [ ] **T9.3** 缩略图并发/缓存；性能基线测试。
- [ ] **T9.4** 两轮交叉审计 + 截图 + 提交。

---

## Batch C10：数据说明精简 + 署名资源（旧 B6，T11）

按旧计划 **Batch B6** 执行：`build_attribution.py` 输出 `[REQUIRED]/[PUBLIC]/[OTHER]` 分组（9 条 CC BY 含作者/许可版本/许可 URL/修改说明 + 字体 OFL；17 条公有领域不丢失）；设置页主区约 14 行 + 折叠公有领域 + 可复制 URL；File/Settings 布局与 C3 对齐规则一致。提交 `feat(settings): 精简数据说明并生成分组署名资源`。

- [ ] **T10.1** 脚本分组与校验；**T10.2** 设置页解析/折叠/复制与布局；**T10.3** 守卫/截图/两轮审计/提交。

---

## Batch C11：环境折算模块（旧 B7，T10）

按旧计划 **Batch B7** 执行：补 `surfaceGravityMps2/solarDayHours/siderealRotationHours/distanceLy/commDelayOneWaySecondsMin/Max` 字段与来源登记；新增 `EnvironmentConverter` 纯函数与测试；`HomeScreen` 当前观测末尾 48dp 文本入口「环境折算」→ 统一 `XinghouSheet`（温度/气压、重力/重量、时间、通信时延四组，无数据隐藏，本地输入不存储），视觉/动效按 C3/C7 规范。提交 `feat(env): 新增环境折算模块与天体物理字段`。

- [ ] **T11.1** 数据/来源；**T11.2** 纯函数与测试；**T11.3** Sheet/入口/布局/动效；**T11.4** 守卫/截图/两轮审计/提交。

---

## Batch C12：特殊天体概率校准与回测深化（旧 B8，T12 深度）

按旧计划 **Batch B8** 执行：`HazardProbability`/`EventRateSpec` 校准（无依据 `null` 监测态）、目录 Profile 证据等级/来源、Sgr A*/M87*/磁星/T CrB/RS Oph/周期对象口径、`backtest_offline.py` 扩展与报告 schema 升级（同步 `audit_v10.py` 断言）、`docs/01`/`docs/04`/`sources_manifest.csv`；为 C5 后续概率展示提供校准字段（C5 默认走监测态/隐藏）。提交 `feat(model): 校准特殊天体概率与周期并扩展回测报告`。

- [ ] **T12.1** 概率校准与 Profile 证据；**T12.2** 回测扩展/报告 schema/来源；**T12.3** C5 概率展示联动；**T12.4** 守卫/测试/两轮审计/提交。

---

## Batch C13：全量收口与验收（旧 B9）

- [ ] **T13.1** 全量守卫/构建：`audit_v10`/`audit_deep`/`audit_metrics`/`audit_contrast`/`audit_data_depth --strict`/`verify_mars24`、`:core:model:test`、`:core:domain:test`、`:core:scene:testDebugUnitTest`、`:app:assembleDebug` 全绿；记录任务数/失败数/耗时。
- [ ] **T13.2** 两轮独立只读交叉审计：对照 `docs/14` 0A（U01–U08、红线、默认项）与旧 0.2/0.3/0.6（T01–T13）逐项核对代码、测试、守卫、截图/录屏、文档；发现即修再复核。
- [ ] **T13.3** 截图/录屏矩阵：393 首页首屏/滚动到底/中间态分页/预警单条-多条轮播-详情/15 日方案 A/建议/仪表/环境折算/数据说明/管理（左滑露出-删除-撤销）/添加/设置；320 对应页面；200% 对应页面；平板、横屏、平板 200%；API35 模拟器 + 用户真机按指引；每张确认交互触发、数据加载，不用空白/假数据。
- [ ] **T13.4** 文档同步：`docs/03`（排版 2.0、动效、场景、字体、间距/底部留白、轮播/分页）、`docs/08`、`docs/00`、`docs/01`、`docs/04`、`docs/10`、`README.md`、`docs/screenshots/README.md`、`docs/14` 0A.7 状态、`docs/17` 交接（或新归档交接）；旧文档归档索引。
- [ ] **T13.5** 最终提交（不 push），提交信息含验证证据与遗留项（系统通知 N1、桌面小组件 N2、Filament 实测、真机全流程等保留）。

---

## 自检记录

- 需求覆盖：用户 7 组反馈 + 切换要求映射到 U01–U08 → C1–C8/C0；旧 v3.2 待办 B3 剩余/B4/B5/B6/B7/B8/B9 映射到 C1/C5/C9/C10/C11/C12/C13，无遗漏。
- 顺序依赖：C1（字体/无 fontScale）→ C3（设计语言依赖字体收尾）；C2 独立且不依赖 D1–D6，可立即开工；C4/C5/C6 依赖 C3 统一样式；C7 最后统一动效；C8 依赖 C2 止血；C10/C11 依赖 C3 视觉规范；C12 为 C5 概率口径提供校准。
- 默认项：D1–D6 已在 `docs/14` 0A.4 记录，不阻塞 C2 按默认开工；C3 蓝图、C5 轮播、C8 路线开工前如用户有不同意见按对应默认调整。
- 已知风险与缓冲：Compose 1.7.x 无 M3 Expressive `MotionScheme`，以自建 spring token 等价；Filament 体积/性能与 GLES 自研评估以 C8.1 量测为准；API<33 模拟器可能不可用，C2 须以 GLSL 正确性检查 + 用户真机安装复测兜底；手势/动画截图需录屏抽帧，模拟器不稳定时记录遗漏并重试，不得假称完整。
