# 星候 v3.4 至 C13 连续实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 按用户已批准的「全按推荐」规格完成 v3.4 第三轮反馈（U09–U19）、前置概率去伪与 C5、C7、C9–C13 全部剩余功能、测试与实机验收、交叉审计和文档归档，本地分批提交直至完整收口。  
**Architecture:** 先校准文档台账与防假绿守卫，把可测纯策略放入 `core:model` / `core:domain`，UI 只消费快照与统一设计系统封装；再按小批 UI → C5 → C9/C10 → C11/C12 → C7+U19 → 测试与 C13 验收顺序推进，避免同一组件在未定型时重复返工。  
**Tech Stack:** Kotlin 2.0.21、Compose BOM 2024.09.00（Foundation `HorizontalPager`/`PageSize`）、Material3 1.3.x、navigation-compose 2.8.3、Gradle 8.9 / AGP 8.7.3、JDK 17、Python 3.12 + Pillow（构建期缩略图与截图测量工具）、完全离线零权限运行时。

**Spec:** `docs/superpowers/specs/2026-12-25-v34-to-c13-approved-design.md`（唯一绑定规格，实施者必读对应章节与第 17 节裁决）。  
**Ledger:** `docs/14_v10_全量交叉审计与下一步待办.md` 是仓库内唯一待办台账；`.superpowers/sdd/v34-to-c13/progress.md` 是本次会话跨压缩恢复的私有执行账本。

## Global Constraints

- 当前分支 `feat/v34-to-c13`（从 `39302ac` 创建），不使用 worktree；所有任务完成终审后本地 fast-forward 回 `main`，全程不 push。
- 实际 Gradle 模块固定为 **9 个**：`:app`、`:core:model`、`:core:domain`、`:core:data`、`:core:scene`、`:core:designsystem`、`:feature:weather`、`:feature:locations`、`:feature:settings`。`feature` 不依赖 `core:data`，`designsystem` 不依赖 `domain`，不为 benchmark 新建第 10 个模块。
- 运行时零网络权限（不申请 `INTERNET`）、零网络 API。测试专用依赖只放 `testImplementation` / `androidTestImplementation` / `debugImplementation`（ui-test-manifest），不进 release 运行权限。Pillow 只用于构建期脚本。
- 生产 Kotlin 源码（`feature`、`app`、`core` 的非 test 目录）遵守 C1 守卫：**不得出现子串 `fontScale`**、非白名单 `.sp`、`autoFitSp`/`fitSp`/`textWidthEm`。获取离散字号断点时，在 Composable 内用 `with(density) { AdaptiveTextTokens.RowLabel.base.lineHeight.toDp() }.value` 除以该角色 `lineHeight.value` 得到 `textScale: Float` 传给纯函数，纯函数参数也命名为 `textScale`（不用 `fontScale` 命名）。`audit_v10.py` 的 C1 扫描仅在计划允许处增加跳过 `"/src/androidTest/"`（测试配置允许设字号缩放，生产代码仍 0 命中）。
- 禁用间隔号字符 U+00B7（所有代码字符串、生成文案、现行文档中均不得出现字面字符）；禁用词以 `scripts/audit_v10.py` 的 `BANNED_UI_TERMS` 为准；不得出现「星候预警」或破坏沉浸感的免责声明/推演说明。
- 间距只用 4/8/12/16/24/32dp（4dp 仅图标/发丝线，20dp 页边距等现行登记 token 除外）；最小触控 48dp；字体只走 `XinghouText` 角色与 `XinghouTypeScale` token。新增 `AdaptiveTextTokens` 角色只能加在该文件内（已在 `.sp` 白名单）。
- 概率只在 `probabilityCalibrated == true` 且值非空时显示；AQI 不显示；缺失隐藏或「—」。仪表数据游标不摆动；`ObservatoryGlyph` 与操作图标不持续循环。
- U10-A 正式废止旧竖向 15 日方案：横向日列 + 共享高低温曲线 + 今日整列胶囊（横纵内边距 ≥12dp）+ 下方选中日常驻详情区，不保留旧独立趋势带，不做行内展开。
- 预警外层区块标题与预警详情 Sheet 大标题统一为「预警提示」（4 字）；生活建议外层与 Sheet 标题统一「生活建议」；15 日统一「15 日预报」；管理统一「目的地管理」；许可行与 Sheet 统一「素材与许可」。
- U16 保持当前手势归属：非 24h 区域外层切目的地，24h `LazyRow` 内横滑不切页，不做 edge handoff、不加手势提示文案。
- 每批严格 TDD：先写测试/守卫并运行确认因预期原因 FAIL（静态守卫则证明对迁移前代码会 FAIL），再最小实现转 PASS，跑相关守卫/单测/构建。UI 批必须通过实机或仪器行为测试及交叉审计。
- 每个任务由独立 implementer 子代理实施、自测并本地 commit（commit 信息附测试数/失败数/耗时），随后主会话生成 diff 包派独立 reviewer 子代理审规格与质量；Critical/Important 未清零不得进入下一任务。控制器不自己改业务修复代码。
- 所有子代理禁止再派生子代理；禁止 push；禁止修改 `docs/ui_reference/` 内部参考图或将其加入 git；禁止在正式截图中填假数据。

## 统一命令前缀（PowerShell）

```powershell
$env:JAVA_HOME='C:\Users\DoAiN\.jdks\jdk-17.0.21.1+2'
$env:ANDROID_HOME='F:\Cr3aM\Desktop\temperatureAPP\.android-sdk'
$PY='C:\Users\DoAiN\AppData\Local\Programs\Python\Python312\python.exe'
$GRADLE='.\gradlew.bat'
```

静态守卫全组（每次任务收尾至少跑修改相关项与全组快速脚本）：
```powershell
& $PY scripts\audit_v10.py
& $PY scripts\audit_deep.py
& $PY scripts\audit_metrics.py
& $PY scripts\audit_contrast.py
& $PY scripts\audit_data_depth.py --strict
& $PY scripts\verify_mars24.py
```

离线构建与 JVM 测试标准组（模块新增测试后同步加入）：
```powershell
.\gradlew.bat :app:assembleDebug :core:model:test :core:domain:test :core:scene:testDebugUnitTest :core:data:testDebugUnitTest :core:designsystem:testDebugUnitTest :feature:weather:testDebugUnitTest :feature:locations:testDebugUnitTest :feature:settings:testDebugUnitTest --offline --no-daemon --console=plain
```

---

## Task 1: 基线台账、旧文档归档与防假绿静态守卫

**规格章节：** Spec 第 1、2、16 节；裁决记录见 Spec 第 17 节。

**Files:**
- Modify: `.gitignore`（追加 `.trae/`、`.superpowers/`）
- Modify: `docs/14_v10_全量交叉审计与下一步待办.md`（重写为精简唯一待办台账，历史章节移出）
- Create: `docs/archive/14_v10_历史审计与旧待办底稿.md`
- Move（`git mv`）:
  - `docs/superpowers/plans/2026-12-25-v32-audit-implementation.md` → `docs/archive/2026-12-25-v32-audit-implementation.md`
  - `docs/superpowers/plans/2026-12-25-v33-unified-plan.md` → `docs/archive/2026-12-25-v33-unified-plan.md`
  - `docs/superpowers/specs/2026-12-25-v33-editorial-layout-2-design.md` → `docs/archive/2026-12-25-v33-editorial-layout-2-design.md`
- Modify: `docs/superpowers/plans/2026-12-25-v34-to-c13-execution-plan.md`（本计划，纳入 git）
- Modify: `README.md`、`docs/00_Android原生行星天气App详细方案.md`、`docs/03_动态天空与主题规范.md`、`docs/08_v10_离线数据包与极简天气UI方案.md`、`docs/10_v10_工程架构与骨架说明.md`、`docs/18_v34_工作流切换交接文档.md`、`docs/superpowers/specs/2026-12-24-xinghou-visual-language-v3-design.md`、`docs/archive/README.md`、`docs/screenshots/README.md`（所有指向被移动文件或 docs/14 旧 0A/0B 节的链接与说明更新）
- Modify: `scripts/audit_v10.py`（模块数精确守卫、`docs/14` 新断言、归档文件断言、REQUIRED_FILES 更新、C1 跳过 `/src/androidTest/`）
- Modify: `scripts/audit_deep.py`（只改受 `docs/14` 或文件移动影响的链接/文本断言，UI 旧断言暂留给对应 UI 批改）
- Modify: `scripts/audit_metrics.py`（删除无 bounds 也 PASS 的假截图项；新增真实 uiautomator bounds 几何测量与 `--require-measurement`）
- Modify: `app/src/main/java/com/xinghou/weather/MainActivity.kt`（根布局开启 `testTagsAsResourceId = true`）
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt`、`core/designsystem/src/main/java/com/xinghou/core/designsystem/component/FloatingDock.kt`、`feature/weather/src/main/java/com/xinghou/feature/weather/home/FooterNote.kt`（仅添加测量 tag，不改视觉/行为）
- Test: `scripts/tests/test_static_audits.py`（新建 Python `unittest` 测试）

**Interfaces（Produces，后续所有任务依赖）:**
- `audit_metrics.py` 新增 CLI 参数：`--bounds PATH`（uiautomator XML 路径）、`--density-dpi INT`、`--expect` 新增选项 `bottom-gap` / `fifteen-today-padding` / `non-overlap`、布尔参数 `--require-measurement`；`--bounds` 与 `--screenshot` 至少给一个才可配合 `--require-measurement` 成功。
- 纯 Python 函数（测试可直接 import）：
  ```python
  def parse_uiautomator_bounds(xml_text: str) -> dict[str, tuple[int, int, int, int]]:
      # 返回 tag -> (left, top, right, bottom)，tag 匹配 resource-id 等于 tag 或以 ":id/" + tag 结尾
  def measure_bottom_gap_from_bounds(xml_text: str, density_dpi: int) -> dict[str, float | bool]:
      # 读取 tag footer_data_note 与 dock_bounds_anchor，gapPx = dock.top - footer.bottom
      # gapDp = gapPx * 160.0 / density_dpi；pass = abs(gapDp - 16.0) <= 4.0
  def measure_today_padding_from_bounds(xml_text: str, density_dpi: int) -> dict[str, float | bool]:
      # 读取 today_fifteen_capsule 与其内部 today_fifteen_content，计算左/上/右/下内边距 dp，全部 >= 11.5dp（浮点容差 0.5）判 pass
  ```
- 新增测量 tag（Compose `Modifier.testTag(...)`）：
  - `MainActivity` `XinghouNavHost` 外层根 Box：`.semantics { testTagsAsResourceId = true }`（在 `semantics` 块内赋 `testTagsAsResourceId = true`，需 import `androidx.compose.ui.semantics.semantics` 与 `androidx.compose.ui.semantics.testTagsAsResourceId`）；
  - `FloatingDock` 外层底衬容器（`HomeScreen` 第 241–248 行 `.align(Alignment.BottomCenter)` 高 `dockOverlayHeight` 的底衬 Box）tag `dock_bounds_anchor`（也可同时给 `FloatingDock` 根加，但测量间距以屏幕底部 Dock 控制区上沿即该底衬 Box 顶为准）；
  - `FooterNote` 最外层可点击 Box tag `footer_data_note`（本批只加 `testTag`，不改 20–23 行高度/对齐）；
  - U10 任务后续加 `today_fifteen_capsule`（今日整列胶囊外框）和 `today_fifteen_content`（今日胶囊内部内容列，不含 padding 前外层，用 `onSizeChanged`/`layout` 边界还是 modifier 顺序？**测量方法明确**：`today_fifteen_capsule` tag 放在 `padding(horizontal=12.dp)` 之前的胶囊容器上，`today_fifteen_content` 放在 `padding(12.dp)` 之后的内部 Column 上，uiautomator 节点 bounds 分别为修饰后绘制边界；本任务只在文档/测试中写明契约，具体由 U10 实现）。

- [ ] **Step 1: 写失败的 Python 测试并运行确认 RED**

在 `scripts/tests/test_static_audits.py` 写 `unittest.TestCase`：
```python
import pathlib, subprocess, sys, unittest
ROOT = pathlib.Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "scripts"))
import audit_metrics

SAMPLE_BOUNDS_OK = """<hierarchy><node resource-id="com.xinghou.weather:id/footer_data_note" bounds="[40,2080][1040,2136]" text="数据说明"/><node resource-id="com.xinghou.weather:id/dock_bounds_anchor" bounds="[0,2180][1080,2340]"/></hierarchy>"""
SAMPLE_BOUNDS_BAD = SAMPLE_BOUNDS_OK.replace("2180", "2140")

class StaticAuditTruthTest(unittest.TestCase):
    def test_metrics_default_has_no_fake_screenshot_pass(self):
        p = subprocess.run([sys.executable, str(ROOT / "scripts/audit_metrics.py")], capture_output=True, text=True)
        self.assertEqual(p.returncode, 0, p.stdout + p.stderr)
        self.assertNotIn("截图测量", p.stdout)
        self.assertIn("总计 14 项，通过 14", p.stdout)

    def test_require_measurement_without_input_fails(self):
        p = subprocess.run([sys.executable, str(ROOT / "scripts/audit_metrics.py"), "--require-measurement"], capture_output=True, text=True)
        self.assertNotEqual(p.returncode, 0, p.stdout)

    def test_bottom_gap_real_bounds_math(self):
        r = audit_metrics.measure_bottom_gap_from_bounds(SAMPLE_BOUNDS_OK, 440)
        self.assertTrue(r["pass"], r)
        self.assertAlmostEqual(r["gapDp"], 16.0, places=2)
        bad = audit_metrics.measure_bottom_gap_from_bounds(SAMPLE_BOUNDS_BAD, 440)
        self.assertFalse(bad["pass"])

    def test_module_guard_counts_exact_nine_modules(self):
        from scripts import audit_v10
        self.assertTrue(hasattr(audit_v10, "parse_included_modules"))
```
（模块导入 `from scripts import audit_v10` 在 `scripts` 无 `__init__.py` 时改用 `importlib.util.spec_from_file_location` 加载；`audit_v10` 顶层只做函数/常量定义，main 在 `if __name__ == "__main__"` 中——先检查该结构，若顶层直接执行则抽 `parse_included_modules(settings_text)` 纯函数并保证 import 无副作用）。

运行：
```powershell
& $PY -m unittest discover -s scripts\tests -v
```
预期 FAIL：默认输出仍含「截图测量」且 `audit_metrics` 无 `measure_bottom_gap_from_bounds`，`audit_v10` 无 `parse_included_modules`。

- [ ] **Step 2: 实现 `audit_metrics.py` 与 `audit_v10.py` 的模块数精确解析**
- `audit_metrics.py`：默认只输出 `check_layout_tokens()` 的 14 项真实 token/公式断言；传 `--bounds` 时按 `--expect` 追加真实 bounds 测量检查；`--require-measurement` 且无有效 `--bounds`/`--screenshot` 时追加 FAIL（或 exit 1）；保留 `--screenshot` 旧入口但移除其内部无条件 `True` 的「截图读取」伪断言（改为文件可读且尺寸非零的真实检查）。补 `measure_today_padding_from_bounds` 的 Python unittest（内边距 12dp 通过、4dp 失败）并在本步转 PASS。
- `audit_v10.py`：新增纯函数 `parse_included_modules(settings_text: str) -> list[str]`，正则提取 `include(...)` 块内所有 `":..."` 字符串；断言排序后等于 9 个目标模块列表（含 `:core:scene`），文案改为「settings 精确包含 9 个模块（含 core:scene，无 knowledge）」。C1 循环跳过条件改为 `"/build/" in rel or "/src/test/" in rel or "/src/androidTest/" in rel`。运行单测确认新增部分 PASS。

- [ ] **Step 3: 归档旧计划、旧蓝图与 docs/14 历史底稿，重写唯一待办台账**
1. 先 `git mv` 三个计划/蓝图文件到 `docs/archive/`（保留 git 历史）。
2. 读取当前 `docs/14`，从 `## 0A.` 开始到文件末尾的全部内容原样写入 `docs/archive/14_v10_历史审计与旧待办底稿.md`（顶部加一级标题 `# 历史审计与旧待办底稿（非执行依据）`、归档日期与「当前唯一待办见 `../14_v10_全量交叉审计与下一步待办.md`」相对链接——注意该文件位于 `docs/archive/`，回 `docs/14` 相对路径是 `../14_v10_...`，引用移动后的 v33 计划路径改为同目录文件名）。
3. 重写 `docs/14` 为以下固定结构（无 U+00B7、无「未 push」谎言、无 8 模块错误）：
   - 标题：`# 14 星候下一步待办与批次台账（唯一待办文档）`
   - 状态头：当前基线 `feat/v34-to-c13`（起点 `39302ac`）、远端公开仓库历史重写后已同步、本目标内新提交不 push；模块数 9。
   - 权威入口链接：新批准规格 `superpowers/specs/2026-12-25-v34-to-c13-approved-design.md`、新执行计划 `superpowers/plans/2026-12-25-v34-to-c13-execution-plan.md`、现行交接 `18_v34_工作流切换交接文档.md`、历史底稿 `archive/14_v10_历史审计与旧待办底稿.md`。
   - 「现行批次 Plan List（唯一执行顺序）」表：第 1 到第 16 任务对应本计划 Task 1–16（编号、主题、状态「进行中/待开工」，后续每批 commit 前同步改「已完成」及 commit hash 与验证数字）。
   - 「已拍板覆盖记录」短表：列出 U10-A 废止旧 T05 竖向 A、U12 预警双标题统一「预警提示」、C10 许可独立子页覆盖旧主页 14 行、C5 peek 轮播覆盖旧「查看全部 N 条」、Filament/AGSL 路线收口、延期项不占 C13 完成条件。
   - 「延期登记（本目标不开发，非遗漏）」表：N1、N2、英文切换、在线 AQI/数据包、浅色、地球联网、归档 P2 地图/官方源扩展、MCD LUT/系外重写/HYG/Blanet、风向粒子与 24h 风标、Filament 主路径替换——逐项写延期原因与重启前提。
   - 「验证基线与命令」：写 Task 1 完成后实测的脚本项数（此时 `audit_metrics` 默认是 14 项）、JVM 测试数（从 XML 汇总真实数）和离线命令。
4. 用 Grep 全仓搜 `2026-12-25-v33-unified-plan.md`、`2026-12-25-v32-audit-implementation.md`、`2026-12-25-v33-editorial-layout-2-design.md` 的非 archive 引用：在现行 `README.md`、`docs/03`、`docs/08`、`docs/00`、`docs/10` 中改指新执行计划；在 `docs/18` 改指新计划并注明历史交接将在 C13 被 docs/19 取代；在保留的 `docs/superpowers/specs/2026-12-24-xinghou-visual-language-v3-design.md` 顶部加「现行视觉裁决以 v3.4 至 C13 批准规格为准，本文仅保留未被覆盖的设计史」并修正相对路径。被移动到 `docs/archive/` 的旧文件之间互相引用改为同目录文件名，不依赖根目录相对路径。
5. 更新 `docs/archive/README.md` 归档表加入 4 份新归档文件并说明旧历史交接 `18` 在 C13 后归档。`README.md` 与 `docs/10` 的模块数写 9（如 `docs/10` 表格已是 9 行只修文字数与 R5 测试数 11、domain 测试数按实测 82 而非 77）。
6. `audit_v10.py` 更新：`REQUIRED_FILES` 删除三个已移动旧路径、加入新执行计划与新归档底稿（以及新规格已存在则加入）；第 11 节 `docs/14` 断言改查新标题含「唯一」「下一步待办」、含 `Plan List`、链接到新计划；归档断言检查三个刚移动文件在 `docs/archive/` 存在且不在原 `docs/superpowers/` 路径，`18` 仍存在。检查 `audit_v10` 的 `live_docs` 链接检查列表是否含新移动目标，确保全部链接实测通过。

- [ ] **Step 4: 添加测量 tag（纯修饰，不改布局参数）**
- `MainActivity.kt` 的 `Box` 增加 `.semantics { testTagsAsResourceId = true }`。
- `HomeScreen.kt` 底部高 `LayoutTokens.dockOverlayHeight` 的 `Box` 增加 `.testTag("dock_bounds_anchor")`（用 `Modifier.testTag` 包在 `semantics` 或 `Modifier.testTag` 扩展，需 import `androidx.compose.ui.platform.testTag`）。
- `FooterNote.kt` 外层 Box `modifier` 链中 `testTag` 通过参数或直接加（若外部传了 modifier，最稳直接在内部链 `modifier.testTag("footer_data_note")`）加 `testTag("footer_data_note")`；同步写一条静态断言进 `audit_deep` 或 Python 单测验证三个 tag 字符串存在（防漏）。

- [ ] **Step 5: 运行全量守卫、单测与构建，确认 GREEN**
运行「统一命令前缀」下全部 6 个静态脚本 + Python unittest discover + 标准 Gradle 离线构建与现有测试任务（此时 `core:data`/feature 测试任务尚无测试或已存在配置则只跑已有 `:core:model:test :core:domain:test :core:scene:testDebugUnitTest`），确保退出码 0。从 XML 统计测试总数、失败数并记录耗时。

- [ ] **Step 6: 自检并本地提交**
- 检查 `git status --short` 无 `.trae`、`.superpowers`、临时 xml 或参考图被加入。
- `git commit`（提交信息示例：`docs+test: 建立唯一待办台账与真实 bounds 几何守卫（基线校准）`，正文写 Python/静态守卫任务数、失败数 0、耗时秒数）。将新 commit hash 回填到 `docs/14` Task 1 状态并执行 `git commit --amend --no-edit` 或单独小 amend？规则禁止无请求 amend；改为 **Task 1 提交后再补一行台账更新不 amend**，而是允许 Task 1 提交信息写证据，`docs/14` 的 hash 在下一任务提交前统一回填（避免额外污染提交历史），或直接先写「已提交（hash 见 git log）」。选后者：`docs/14` 状态写「已完成」与验证数字，hash 由 git log 追溯，避免事后改已提交文件产生脏工作区。
- 返回 DONE、commit SHA、文件清单、测试/守卫数字与耗时、顾虑（若有）。

---

## Task 2: 前置概率去伪、观测仪表纯映射、Sheet 退场状态机与三日建议差异化

**规格章节：** Spec 第 4、8.3 节；裁决 Ruling 5、6、10。

**Files:**
- Modify: `core/model/src/main/kotlin/com/xinghou/core/model/CelestialBody.kt`（`ForecastDay`、`HourlyPoint` 末尾加 `probabilityCalibrated: Boolean = false`）
- Modify: `core/model/src/main/kotlin/com/xinghou/core/model/AtmosphericModels.kt`（`WeatherAlert` 末尾加 `probabilityCalibrated: Boolean = false`）
- Create: `core/domain/src/main/kotlin/com/xinghou/core/domain/climate/ProbabilityPolicy.kt`
- Create: `core/domain/src/main/kotlin/com/xinghou/core/domain/climate/InstrumentSnapshotPolicy.kt`
- Create: `core/domain/src/main/kotlin/com/xinghou/core/domain/advice/DayAdvicePolicy.kt`
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/home/InstrumentGrid.kt`（消费快照、接 `unit`，删私有拼卡逻辑）
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt`（给 `InstrumentGrid` 传 `unit`；删除外层 Sheet `BackHandler` 并同步移除多余 import）
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/home/ProcessCard.kt`（去未校准概率显示；纯摘要逻辑可移到 domain 或同文件纯函数）
- Modify: `feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt`（删除许可 Sheet 外层 `BackHandler` 及多余 import，不改其他视觉）
- Modify: `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/XinghouSheet.kt`（内置 `BackHandler` 调 `dismiss()`，关闭状态机用 `LaunchedEffect` + `Animatable` 修复退场与拖拽回弹）
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/sheet/LifeAdviceSheet.kt`（使用 `dailyAdviceFor` 渲染短标签与按日正文 `summary`，对齐暂保持 Task 4 再统一改居中，本批只加正文行并保证现有守卫不冲突）
- Test:
  - Create `core/domain/src/test/kotlin/com/xinghou/core/domain/climate/ProbabilityPolicyTest.kt`
  - Create `core/domain/src/test/kotlin/com/xinghou/core/domain/climate/InstrumentSnapshotPolicyTest.kt`
  - Create `core/domain/src/test/kotlin/com/xinghou/core/domain/advice/DayAdvicePolicyTest.kt`
  - Create `core/model/src/test/kotlin/com/xinghou/core/model/ProbabilityFieldDefaultTest.kt`（或加入现有合适测试文件）
  - Modify `scripts/audit_deep.py`（新增能证伪旧实现的静态守卫；将检查 `LifeAdviceSection` 左对齐的断言留到 Task 4 改，本批不动）
  - Modify `scripts/audit_v10.py`（如 `XinghouSheet` 或 `HomeScreen` 旧 BackHandler 子串断言受影响则精确改写）

**Interfaces（Produces，后续任务依赖）:**
- 模型新字段：`ForecastDay.probabilityCalibrated: Boolean = false`、`HourlyPoint.probabilityCalibrated: Boolean = false`、`WeatherAlert.probabilityCalibrated: Boolean = false`。
- `ProbabilityPolicy.kt` 顶层函数（签名严格按 Spec 4.2）：
  `calibratedProbability(percent: Int?, calibrated: Boolean): Int?`、`forecastProbability(day: ForecastDay): Int?`、`hourlyProbability(point: HourlyPoint): Int?`、`alertProbability(alert: WeatherAlert): Int?`、`instrumentProbability(alerts: List<WeatherAlert>, forecast: List<ForecastDay>): Int?`、`probabilityDisplayText(percent: Int?): String?`（注意 `probabilityDisplayText` 参数语义是「已过滤后的已校准值」，函数内只检查 null 与 coerce 0..100；调用方必须先经 `calibratedProbability` 过滤）。
- `InstrumentSnapshotPolicy.kt`：`InstrumentVisual { HORIZON, ARC, SCALE, PRESSURE, COMPASS }`、`InstrumentCardSnapshot(...)`、`fun instrumentCardsFor(body: CelestialBody, unit: TemperatureUnit): List<InstrumentCardSnapshot>`。
- `ProcessCard.kt` 或 domain 纯函数：`fun processSummary(body: CelestialBody): ProcessSummary?`（无概率百分比，caption 用云量与能见度事实）。
- `DayAdvicePolicy.kt`：`data class DayAdviceContent(val label: String, val summary: String, val icon: AdviceIcon)` 与 `fun dailyAdviceFor(day: ForecastDay, selected: LifeAdvice, unit: TemperatureUnit, special: Boolean): DayAdviceContent`。
- `XinghouSheet`：组件签名不变；内部 `BackHandler(enabled = !closing) { dismiss() }`；关闭动画由 `LaunchedEffect(closing, motionEnabled)` 驱动并在结束后调用最新 `onDismissRequest()`；纯函数 `internal fun shouldDismissSheetOnDrag(dragPx: Float, thresholdPx: Float): Boolean = thresholdPx > 0f && dragPx > thresholdPx`（放 domain 纯函数或 model 以便无 Android JVM 测试：推荐放 `core/domain/.../motion/SheetDismissPolicy.kt` 顶层函数，方便 domain 单测，不引入 feature/designsystem 测试依赖）。

- [ ] **Step 1: 根因复现与失败测试（RED）**
按 systematic-debugging 已确认的根因写断言（不得先改实现）：
1. `ProbabilityPolicyTest`：
   - `calibratedProbability(62, false) == null`、`calibratedProbability(null, true) == null`、`calibratedProbability(120, true) == 100`；
   - 构造 `WeatherAlert` 列表 `[persistent 告警 probabilityPct=88（即使 calibrated 为 true 也必须忽略）、非 persistent 告警 probabilityPct=30 calibrated=false、非 persistent 告警 probabilityPct=45 calibrated=true]`，断言 `instrumentProbability(alerts, forecast) == 45`（对旧 `body.alerts.firstOrNull()` 逻辑必 FAIL）；
   - 全无已校准值返回 `null`；`probabilityDisplayText(null) == null`、`probabilityDisplayText(45) == "概率 45%"`。
2. `InstrumentSnapshotPolicyTest`：
   - 构造特殊 body：`primaryMetricLabel = "吸积流电子温度"`、`temperatureC` / `extremeTemperatureK` 有效、`details` 含 `DetailMetric("温度基准", "吸积流电子温度", "光子环外缘观测面；10^9–10^10 K")`，分别用 CELSIUS、FAHRENHEIT、KELVIN 调 `instrumentCardsFor`；断言第 3 槽 `value` 等于 `TemperatureFormatter.formatBody(body, unit, compact=true)`，`value` 与 `caption` 均不匹配正则 `Regex("\\d\\s*K\\b")`，`caption` 不含 `10^9`；
   - 构造特殊 PROBABILITY body 带未校准 `ForecastDay(probability = 72, probabilityCalibrated = false)`，断言第 2 槽 caption 为「监测中」且 `fraction` 不等于 `0.72f`；改成 `probabilityCalibrated = true` 后 caption 为「概率 72%」（具体格式与 `probabilityDisplayText` 一致）。
3. `DayAdvicePolicyTest`：
   - 构造三天条件差异明显的 `ForecastDay`（今天晴 26°、明天雨 19°、后天雪 -4°），点选防雨类 `LifeAdvice`；调用三次 `dailyAdviceFor` 断言三条 `summary` **互不相同**（旧轮换标签逻辑无法提供不同正文，且旧代码无 `summary` 函数直接编译失败 RED）、每条含当天温度格式化串（`TemperatureFormatter.formatDayHigh` 或数值），且°F 模式下 `summary` 含 `°F` 不含对应未转换的裸 °C 值；
   - 构造 `lowK/highK` 极大（如 `1e6 K`）而 `lowC/highC = 0` 的特殊天，断言 `summary` 不把当天称为「温和/冰点」而使用 K 格式化后的极温值；
   - 扫描所有生成字符串不含 `BANNED_UI_TERMS` 代表性词（模拟、模型、预估、估算、参考层、规则、机制、系统、AI、NPC、气闸、装备/科考等现有禁词）与 U+00B7。
4. `SheetDismissPolicy` 单测：`shouldDismissSheetOnDrag(91f, 90f) == true`、阈值相等不触发（`>` 还是 `>=` 以规格「超过 90dp」为 `>`）、负值/0 阈值 false。
5. 静态守卫先加后跑确认 RED：
   - `HomeScreen.kt`、`SettingsScreen.kt` 不含对 Sheet 状态的 `BackHandler`（`HomeScreen.kt` 源码不含 `"BackHandler"`，`SettingsScreen.kt` 不含 `"BackHandler"`）；
   - `XinghouSheet.kt` 含 `BackHandler(enabled = !closing)` 且 `dismiss()` 设置 `closing = true` 而不直接调用 `onDismissRequest()`（检查 `dismiss()` 函数体在 `LaunchedEffect` 外不直接调回调）；
   - `ProcessCard.kt` 不含 `降水概率 $prob%`；`InstrumentGrid.kt` 不含 `alerts.firstOrNull()?.probabilityPct` 且含 `instrumentCardsFor(`；`LifeAdviceSheet.kt` 含 `dailyAdviceFor(`。
   运行 `./gradlew.bat :core:model:test :core:domain:test --offline --no-daemon --console=plain` 与 `audit_deep.py` 确认新测试/守卫 FAIL 且原失败原因清晰（编译缺新符号或断言 False）。

- [ ] **Step 2: 最小实现模型字段、概率策略与仪表快照**
- 按 Interfaces 添加模型字段与纯函数。
- `InstrumentSnapshotPolicy` 普通分支保持现有四个指标文案/几何 fraction 逻辑，只将 `InstrumentKind` 换为 `InstrumentVisual`，`temperature` 显示用 `TemperatureFormatter`；`InstrumentGrid.kt` 中 `instrumentCards(body, unit)` 调 domain `instrumentCardsFor`，`metricKindForTitle` 改基于 snapshot title（保持四个普通槽与特殊槽图标对应原映射），仪表绘制分支用 `InstrumentVisual`。
- `HomeScreen.kt` 调用 `InstrumentGrid(body = body, unit = unit, ...)`（核对现有参数顺序用命名参数），删除外层 `BackHandler` 块并清理 import。`SettingsScreen.kt` 同样删除 `BackHandler(enabled = showCredits)` 和 import。

- [ ] **Step 3: 实现 `XinghouSheet` 安全退场状态机**
完整阅读现有 `XinghouSheet.kt`（重点 88–230 行）后最小改造：
- `progress = remember { Animatable(if (motionEnabled) 1f else 0f) }` 改初始为 `0f`（motionEnabled false 时直接 1f）；`dragAnim = remember { Animatable(0f) }`。
- `dismiss()` 非局部函数内用 `var closing by remember { mutableStateOf(false) }` 设置 `closing = true`，**不在 scope.launch 里完成回调**；改由 `LaunchedEffect(closing, motionEnabled)`：
  - 初始 `closing=false` 分支：若 `progress.value < 1f` 且 `motionEnabled` 则 `progress.animateTo(1f, MotionTokens.SheetIn)`，否则 `progress.snapTo(1f)`；
  - `closing=true` 分支：若 `motionEnabled` 则 `progress.animateTo(0f, MotionTokens.SheetOut)` 否则 `progress.snapTo(0f)`；随后 `latestOnDismiss()`（用 `rememberUpdatedState(onDismissRequest)`）。
- `dismiss()` 被 `BackHandler(enabled = !closing) { dismiss() }`、遮罩 clickable、拖拽松手超阈值、Header 外部传入的 `dismiss` lambda 共同调用；外层 content lambda 参数仍是 `dismiss: () -> Unit` 函数引用，因此所有现有 `XinghouSheetHeader(... onClose = dismiss)` 与 content `requestDismiss` 自动走同一关闭流程。
- `dragPx` 替换为 `dragAnim`：拖拽中 `scope.launch { dragAnim.snapTo((dragAnim.value + amount).coerceAtLeast(0f)) }`（或使用 `MutableInteractionSource` 直接 float 同步状态但 `graphicsLayer { translationY = (1f - progress.value) * sheetHeightPx + dragAnim.value }` 在 layer 块读 state，保证只重绘 layer）；松手 `onDragEnd` 若 `shouldDismissSheetOnDrag(dragAnim.value, 90.dp.toPx())` 则先 `scope.launch { dragAnim.snapTo(0f) }` 再 `dismiss()`，否则 `scope.launch { if (motionEnabled) dragAnim.animateTo(0f, MotionTokens.Press) else dragAnim.snapTo(0f) }`；`onDragCancel` 同样回弹。若 `dismiss` 函数体内 `scope` 未使用可移除多余 `rememberCoroutineScope`（拖拽还在用则保留）。
- 注意：`progress` 在 `val p = progress.value` 第 125 行于组合期读取会让整个 Sheet 每帧重组——顺手改为 `graphicsLayer` 内与 scrim `drawBehind`/alpha 读 `progress.value`（scrim alpha 用 `.graphicsLayer { alpha = 0.45f * ... }` 或 background alpha 参数若保持现状也可接受，但最好 scrim 用 `Modifier.background(colors.scrimStrong.copy(alpha=0.45f)).graphicsLayer { alpha = progress.value.coerceIn(0f,1f) }` 避免每帧重组 content Column）。确保关闭期间 content 不闪烁。

- [ ] **Step 4: 实现过程卡去伪、仪表接线与三日建议正文**
- `ProcessCard.kt`：保留 `ProcessSummary` data class（或映射 domain 快照），地球分支 `isEarth && m.precipProbabilityPct != null` 时不再输出 `prob%`：
  - 标题组（由 HomeScreen SectionHeader 使用 `summary.title`）：维持 `"降水过程"`；
  - `headline` = `body.condition`（中性当前天气条件）；
  - `caption`：优先组合可用事实列表 `cloudCoverPct?.let { "云量 ${it}%" }`、`visibilityKm?.let { "能见度约 ${...} km" }`，非空用 `" / "` 连接；两者都空用 `body.wind?.shortText() ?: "关注天气过程变化"`。
  - 非地球分支保持原有结构不变。
- `DayAdvicePolicy`：按 Spec 4.5 主题族 + 当日条件/温差/风生成 `label`（≤4 字）与 `summary`（建议 18–48 个汉字内，最多 3 行能容；包含 `day.condition` 或温差/风速具体事实与格式化温度），使用 `TemperatureFormatter.formatDayHigh/Low(day, unit)`。`DayAdviceCard` 在温度文本与图标后额外渲染 `summary`（`XinghouText` 角色 `AdaptiveTextTokens.Note` 或现有 `Condition`，`maxLines = 3`），`label` 用 `daily.label`（`TextAlign.Start` 暂保持至 Task 4 改居中）。由于新增了正文高度，DayAdviceCard 在 `height(IntrinsicSize.Min)` 的 Row 内自然撑高、三日列等高，不加固定裁剪高度。

- [ ] **Step 5: 验证全绿与相关守卫**
- 跑 `:core:model:test`、`:core:domain:test`、`:app:assembleDebug`；
- 跑 6 个静态守卫脚本，重点确认 `audit_v10` 的禁词扫描与 C1 规则全过、`audit_deep` 新守卫与旧「建议左对齐」守卫暂时都过（本批未改 LifeAdviceSection 对齐）。若 `audit_deep` 有旧断言检查 `FifteenDay` 或 `XinghouSheet` `dismiss` 内部直接调用回调，按新契约改写为结构断言（能证伪直接调用版本）而不是删守卫。

- [ ] **Step 6: 提交**
`git add` 本任务文件，commit：`fix(ui): 前置概率去伪、仪表快照映射与 Sheet 统一退场修复`，正文附测试数/失败数 0/耗时。更新 `docs/14` 对应批次状态一并提交（若更新后只改 md 无需重跑构建，跑 `audit_v10` 确认链接有效即可）。

---

## Task 3: U12 文案统一、U11 全目录去重、U17 删除区形状与 C6 分页同步边界

**规格章节：** Spec 3.1 文案表、U11 表、U17、6.3；裁决 Ruling 3、4。本任务属小改动同批打包，四项共享门禁一次审完。

**Files:**
- Create: `core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/DestinationLabels.kt`
- Create: `core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/PagerSyncPolicy.kt`
- Modify: `feature/locations/src/main/java/com/xinghou/feature/locations/AddDestinationScreen.kt`（使用 `destinationTitleFor`/`destinationLocationFor`，标题统一「添加目的地」，管理文案核对）
- Modify: `feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt`（页面标题改「目的地管理」、删除区左直右圆角，删除卡片标题/副标题复用相同纯函数保持管理/添加一致；若管理卡片现在 `label` 计算有自定义逻辑，先读清楚 `duplicateNameSet` 用途再统一去重）
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt`（生活建议 SectionHeader title `"建议"` → `"生活建议"`；预警 SectionHeader `"提示"` → `"预警提示"`；Pager 外部同步 LaunchedEffect 改 `snapshotFlow` 实时读当前 target 与滚动结束；Footer 描述经 FooterNote 改）
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/sheet/FifteenDaySheet.kt`（仅 Sheet 标题改 `"15 日预报"`，其他结构留给 Task 6）
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/sheet/LifeAdviceSheet.kt`（关闭描述已是 `关闭生活建议`，核对标题 `"生活建议"`）
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/home/WeatherAlertCard.kt`（仅 `AlertDetailSheet` 壳内标题改为 `"预警提示"`，单条 alert.title 作为正文标题保留在内容区避免信息丢失）
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/home/FooterNote.kt`（`contentDescription` 统一为 `"数据说明"`，去掉「数据说明与设置」）
- Modify: `feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt`（核对分组「场景素材与许可」、许可行标签与 Sheet 标题均为「素材与许可」；页面标题与 Footer 对齐为「数据说明」，若当前页标题已是数据说明则保持不变；许可行值文案简洁如「查看署名与许可」）
- Modify: `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/FloatingDock.kt`（确认管理描述已是「目的地管理」、添加描述「添加目的地」，不一致则统一）
- Test: Create `core/domain/src/test/kotlin/com/xinghou/core/domain/destinations/DestinationLabelsTest.kt`、`PagerSyncPolicyTest.kt`
- Modify: `scripts/audit_deep.py`、`scripts/audit_v10.py`（同步文案与形状断言；`audit_deep` 中 `"title = \"建议\""` 等旧左标签断言改为新值）

**Interfaces（Produces）:**
```kotlin
fun destinationTitleFor(body: CelestialBody): String
fun destinationLocationFor(body: CelestialBody): String
fun destinationCardLabelFor(body: CelestialBody): Pair<String, String> // 默认即 titleFor to locationFor，供需要单组件测试的调用
fun resolvePagerTarget(ids: List<String>, selectedId: String, settledPage: Int, isScrollInProgress: Boolean): Int?
```
- `resolvePagerTarget` 规则：`ids` 为空或 `selectedId` 不在 `ids` 返回 `null`；`isScrollInProgress == true` 返回 `null`；`targetIndex == settledPage` 返回 `null`；其余返回合法 `targetIndex`。

- [ ] **Step 1: 失败单测与守卫（RED）**
1. `DestinationLabelsTest` 精确断言 5 个构造 body（设 id/nameZh/shortNameZh/parentNameZh 匹配真实目录字段，可先读 JSON 或 Python 打印这 5 条字段填入 fixture）：
   - `sun_umbra_example` → `"黑子本影"` 与 `"太阳"`
   - `sun_core_center` → `"太阳核心"` 与 `"太阳"`
   - `bh_cyg_x1` → `"X-1"` 与 `"天鹅座"`
   - `nova_t_coronae_borealis` → `"T CrB"` 与 `"北冕座"`
   - `milky_way` → `"银核观测面"` 与 `"银河系"`
   另测：
   - 普通父前缀带空格 `nameZh="火星 耶泽罗撞击坑", shortNameZh="耶泽罗撞击坑"` → `("耶泽罗撞击坑", "火星")`；若 `shortNameZh` 为空而 `cleanNameZh` 以 `"火星 "` 开头 → 去前缀后非空则返回去前缀部分；
   - 重名 `"赤道带"` 不同父天体时 `destinationLocationFor` 返回各自父天体名（不做全局按标题去重丢项）；
   - 副标题 `subtitleZh` 非空、不等于父名且不出现在标题中时可由 location 函数决定是否追加（推荐固定第二行只放父天体以保持胶囊整齐，副标题已有 `label` 第二行语义时不混入；**落地裁决：第二行固定为 `parentNameZh`，父名为空才回退 `locationName` 短段，确保一行干净不溢出**）。
2. `PagerSyncPolicyTest`：滚动中返回 null、滚动结束后 target 与 settledPage 不同返回新页索引、目标已当前返回 null、删除后 selectedId 不在列表返回 null（由调用方用 `pages.firstOrNull()` 回退逻辑处理，测试写明仓库保证 selectedId 有效）。
3. Python/audit_deep 新守卫（先跑 FAIL）：
   - `HomeScreen` 含 `title = "生活建议"` 与 `title = "预警提示"`、不含 `title = "建议"`（精确模式匹配 SectionHeader 参数）；
   - `FifteenDaySheet.kt` 含 `title = "15 日预报"`；
   - `ManageDestinationsScreen.kt` 含 `"目的地管理"` 与 `topStart = 0.dp`、`bottomStart = 0.dp`，且删除按钮 Box 不再单独 `.clip(shape)` 产生四圆角（允许非对称 `RoundedCornerShape`）；
   - `FooterNote.kt` 不含 `"数据说明与设置"`；`WeatherAlertCard.kt` Sheet header 使用 `"预警提示"`；
   - `HomeScreen` 含 `resolvePagerTarget(` 且同步 effect 监听 `pagerState.isScrollInProgress`。
运行 `audit_deep.py` 与 domain 测试确认 RED。

- [ ] **Step 2: 实现 `DestinationLabels` 与接入管理/添加**
- 纯函数显式覆盖表（常量 Map 以 id 为 key 的特例只有 3 条：`sun_core_center` → `"太阳核心"`、`bh_cyg_x1` → `"X-1"`、`nova_t_coronae_borealis` → `"T CrB"`；`sun_umbra_example` 与 `milky_way` 由通用规则推出，或直接 5 条都走「特例只覆盖规范化短名」——为可测通用性推荐：通用规则先算 base = `shortNameZh.ifBlank { cleanNameZh }`，若 `id` 在显式特例 map 则取 map 值，否则若 `base.removePrefix(parentNameZh).trim()` 非空且剩余去空格长度 ≥2 则取去除父前缀并去多余空格的结果（`"太阳黑子 本影"` 去 `"太阳"` 后得 `"黑子 本影"` → 去掉内部多余单空格得 `"黑子本影"`；`"银河系银核观测面"` 去 `"银河系"` 得 `"银核观测面"`）；特例表另外包含 `sun_core_center`、`bh_cyg_x1`、`nova_t_coronae_borealis` 共 3 条，确保精确输出上述五个期望值）。
- 第二行 `destinationLocationFor`：`parentNameZh.ifBlank { locationName.substringBefore(' ').ifBlank { nameZh } }`。
- `AddDestinationScreen` 卡片第一行改调 `destinationTitleFor(body)`、第二行 `destinationLocationFor(body)`；保留 72dp 最小高、16/12 padding、`RowTitle`/`RowLabel`、高亮逻辑不变。管理页卡片 `label` 若需要重名父天体消歧，用同一 `destinationTitleFor` 作标题行，`destinationLocationFor` 作副标题（管理卡当前副标题是 `subtitleZh / condition`，不要在管理卡凭空多塞重复行——管理卡标题行若 `duplicateNames` 当前已做去重消歧，保留 `duplicateNames` 处理或替换为 `destinationTitleFor` + 副标题仍含原 `body.condition` 等现有信息，只修标题前缀重复，不删管理卡天气信息，因为用户圈定未提管理卡信息删减）。先读 Manage 卡片 `label` 计算段（约 500 行附近）再精准替换标题拼接，确保管理卡温度与条件不丢。

- [ ] **Step 3: U12 文案替换与 U17 形状**
- 按 Step 1 清单替换字符串；搜索全仓运行时代码中残留的 `"数据说明与设置"`、`title = "建议"`、`"15 日天气预报"`、`"title = \"目的地\""` 确认对应可见/描述文案统一（`WeatherAlertCard` 的 `AlertDetailSheet` 标题改 `"预警提示"` 后，把 `alert.title` 放进详情内容区 `XinghouText` 顶部角色 `ItemTitle` 显示，避免丢失具体预警名称）。
- 检查 `AddDestinationScreen` 页内标题字符串：`AddLocationsRoute`/`AddDestinationScreen` 中若写 `"添加目的地"` 或 `"添加"`，统一为 `"添加目的地"`，并同步 `audit_v10`/`audit_deep` 对应子串断言（若有）。
- U17：找到 `ManagedDestinationCard` 删除 Box 的 `.width(revealWidth).clip(shape).background(...)`，改为非对称 `RoundedCornerShape(topStart = 0.dp, bottomStart = 0.dp, topEnd = corner, bottomEnd = corner)`；若外层有 `clip(shape)` 包裹会把左缘也切圆，核对层级确保最终合成左缘直角（推荐外层 reveal 容器不 clip 圆角或按同非对称 shape clip，内部删除背景直角填充父级裁切，保证右缘 20dp 圆角与卡片对齐、左缘完全垂直）。

- [ ] **Step 4: C6 Pager 同步修复**
`HomeScreen` 外部选中同步改为：
```kotlin
val latestSelectedId by rememberUpdatedState(body.id)
LaunchedEffect(pagerState, pages.size, motionEnabled) {
    snapshotFlow { Triple(latestSelectedId, pages.size, pagerState.isScrollInProgress) }
        .distinctUntilChanged()
        .collect { (targetId, _, scrolling) ->
            val target = resolvePagerTarget(pages.map { it.id }, targetId, pagerState.settledPage, scrolling)
            if (target != null) {
                if (motionEnabled) pagerState.animateScrollToPage(target) else pagerState.scrollToPage(target)
            }
        }
}
```
（避免每次 collect 重建 `pages.map` 开销小，16 项以内可接受；也可用 `remember(pages) { pages.map { it.id } }` 提前存 `pageIds`。）同时检查 `pages` 为空时的 `initialPage` 与 `pagerState` 边界不越界（原有 `coerceAtLeast(0)` 保持）。

- [ ] **Step 5: 运行测试/守卫/构建并提交**
跑 `:core:domain:test`、`:app:assembleDebug`、6 个静态脚本全绿；在 `docs/14` 标记本批完成，`git add` 提交：`fix(ui): 统一入口与弹层文案、添加胶囊去重并修正删除区形状与分页同步`。

---

## Task 4: U09 生活建议居中（首页 tile 与 Sheet 三日列）

**规格章节：** Spec 3 表 U09；覆盖旧 L1/C3 左对齐。

**Files:**
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/home/LifeAdviceSection.kt`
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/sheet/LifeAdviceSheet.kt`
- Modify: `docs/03_动态天空与主题规范.md`（第 4 节生活建议行与第 5 节建议 Sheet 行改为「区块头『生活建议』左对齐，tile/三日列内容居中、无卡片」）
- Modify: `scripts/audit_deep.py`（反向证伪旧左对齐：要求 `CenterHorizontally` 与 `TextAlign.Center`，禁止 `AdviceTile`/`DayAdviceCard` 主内容列 `Alignment.Start`；保留不截断与宽度约束断言）

**Interfaces:**
- 不改 `LifeAdviceSection` 公开参数签名；不加新卡片背景。

- [ ] **Step 1: 守卫先改为新期望并在旧代码上跑出 FAIL（RED）**
在 `audit_deep.py` 中把原 `horizontalAlignment = Alignment.Start ... textAlign = TextAlign.Start` 断言替换为：
- `LifeAdviceSection.kt` 包含 `horizontalAlignment = Alignment.CenterHorizontally` 与 `textAlign = TextAlign.Center`，且 `AdviceTile` 函数体（提取 `private fun AdviceTile` 到下一个函数的代码块）不含 `Alignment.Start` 或 `TextAlign.Start`；
- `LifeAdviceSheet.kt` 的 `DayAdviceCard` 函数体含 `Alignment.CenterHorizontally` 且所有 `XinghouText` 调用未残留 `textAlign = TextAlign.Start`；
- `LifeAdviceSection.kt` 与 `LifeAdviceSheet.kt` 均含内边距（tile 水平内边距 4–8dp、DayAdviceCard 水平内边距至少 4dp 或列间距保证不贴发丝线）且不加卡片圆角填充（不含 `RoundedCornerShape` 背景卡）。
先运行 `python scripts/audit_deep.py` 确认新守卫 FAIL 而代码仍左对齐。同时检查 `audit_v10.py` 是否有 `"建议"` SectionHeader 断言并同步为 `"生活建议"`。

- [ ] **Step 2: 最小修改布局**
- `LifeAdviceSection.kt`：先读 `AdviceTile` 全部实现。外层 `Column` `horizontalAlignment = Alignment.CenterHorizontally`；内部所有 `XinghouText`（`label`、若有正文）设 `textAlign = TextAlign.Center` 且 modifier `fillMaxWidth()`（确保文本在其槽宽内真正居中而不是左贴自身最小宽），`maxLines` 保持或合理（label 3 行、无正文不新增），水平 padding 4–8dp（4dp 属允许阶梯）防止相邻 tile 文字贴在一起；图标居中。`SectionHeader` 保持左对齐（已在 HomeScreen 外层）。宽屏 6 列/普通 3 列逻辑不变，不加卡片容器。
- `LifeAdviceSheet.kt` `DayAdviceCard`：外层 Column `horizontalAlignment = Alignment.CenterHorizontally`，Modifier `padding(horizontal = 4.dp, vertical = LayoutTokens.rowGap)`（不贴两侧 1dp 发丝分隔线）；日期 `day.label`（用 `fillMaxWidth()` + `TextAlign.Center`），`day.dateText`、温度 `tempText`、短标签 `label`、正文 `summary` 全部 `textAlign = TextAlign.Center` + `modifier = Modifier.fillMaxWidth()`；`AdviceGlyph` 居中显示；间距只用 4/8/12dp（如当前 Spacer 用 `rowGap`=8dp 保持）。三日列外层 `Row(Modifier.height(IntrinsicSize.Min))` 保持同行等高与列间发丝线 `fillMaxHeight`（发丝线本身不应因三列内容高度不同出现长短不齐——检查 Row 的 `height(IntrinsicSize.Min)` 下 Divider Box `fillMaxHeight()` 生效）。
- 检查 320dp 与 200% 下 `maxLines`：三日列单列在 393dp 下约 `(353 - 40 padding? Sheet 内页边距20dp*2 = 353宽 - 列间距12*2 - 分隔线2)/3` ≈ 104dp，200% 字号下短标签/温度/summary 若固定 `maxLines = 2` 且 `XinghouText` 角色 min 10sp 会缩字或截断。**规则**：三日列 `day.label` 用 `RowLabel`/`ItemTitle` 允许 2 行并 `fillMaxWidth()`，`tempText` 若 `"1e6 K / ..."` 太长允许 2 行，`summary` `maxLines = 4`（角色 `AdaptiveTextTokens.Note` 或 `Caption`，最小 10sp，200% 下约 16–20sp 在 104dp 宽每行约 5 字、4 行约 20 字；`summary` 长度控制在 ≤24 个汉字或角色自适应行数由 `DayAdvicePolicy` 输出精炼摘要 ≤22 字，`maxLines = 4` 确保不截断）。若实测 UI 测试中 summary 超框，压缩 `summary` 文案为短句（≤20 字）而不是把字号缩到 6sp。更新 `DayAdvicePolicyTest` 断言所有 `summary.length <= 26`（含格式化温度串长度单独断言核心条件在 `label`+`summary` 内可读；为兼容极温科学计数 `1e6°C` 长度，限制中文部分 ≤20 字）。

- [ ] **Step 3: 验证守卫/构建并提交**
跑 `audit_deep.py`、`audit_v10.py`、`:app:assembleDebug` 与 domain 测试（若调整了 summary 长度）。在 `docs/14` 更新状态，commit：`feat(ui): 生活建议首页网格与三日详情统一居中`。

---

## Task 5: U13 缩略图重烘焙抗锯齿 + 解码并发与 LRU 缓存

**规格章节：** Spec 3 U13、9.4；裁决 Ruling 11。同时改生成源、`SceneThumbnail.kt`、体积守卫。

**Files:**
- Modify: `scripts/build_scene_thumbnails.py`（重写渲染源为 640×204 高抗锯齿 WebP，使用 Pillow，2× 超采样 1280×408 后 LANCZOS 降到 640×204，移除 `& 0xFC` 量化与硬折线）
- Generated: `core/data/src/main/assets/offline/thumbs/body_*.webp`（128 个新文件；删除全部旧 `body_*.png` 跟踪文件）
- Modify: `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/SceneThumbnail.kt`（读 `.webp`、LruCache、Semaphore(4)、`FilterQuality.High`）
- Create: `core/designsystem/src/main/java/com/xinghou/core/designsystem/util/LruMemoryCache.kt`（纯 Kotlin 泛型 LRU，无 Android 类型）
- Test: Create `core/designsystem/src/test/kotlin/com/xinghou/core/designsystem/util/LruMemoryCacheTest.kt`
- Modify: `core/designsystem/build.gradle.kts`（确认有 `testImplementation(libs.junit)`，没有则添加）
- Modify: `scripts/audit_v10.py`、`scripts/audit_deep.py`（缩略图 glob 由 `.png` 改 `.webp`、尺寸/数量/体积预算按实测更新、静态断言 `FilterQuality.High`、`Semaphore` 与有界缓存；移除断言 192×128 的旧字符串）
- Modify: `docs/03_动态天空与主题规范.md`（第 5 节管理页 `192×128` 描述更新为新尺寸与 WebP 预算）

**Interfaces（Produces）:**
- 资产契约：`assets/offline/thumbs/body_<bodyId>.webp`，宽 640、高 204，共 128 张，无残留 `.png`。
- `SceneThumbnail` 公开签名不变（Task 7 主题色改动不影响它）；内部 `Image(..., filterQuality = FilterQuality.High)`。
- `LruMemoryCache<K, V>(private val maxEntries: Int)`：`fun get(key: K): V?`、`fun put(key: K, value: V)`、`val size: Int`、`fun clear()`，内部 `LinkedHashMap<K, V>(initialCapacity, 0.75f, true)` 包 `synchronized(lock)`；`maxEntries <= 0` 抛 `IllegalArgumentException`。容量上限常量 `THUMB_CACHE_MAX_ENTRIES = 24`。

- [ ] **Step 1: 测试与守卫 RED**
1. `LruMemoryCacheTest`：
   - `maxEntries=3` 插入 a,b,c 后 `get("a")` 命中（刷新 a 为最近使用），再 `put("d")`，断言 `"b"` 被淘汰（`get("b") == null`）、`"a"`/`"c"`/`"d"` 存在且 `size == 3`；
   - 多线程测试：4 个线程各 put/get 500 次不抛 `ConcurrentModificationException`（`CountDownLatch` 并发启动，收集异常断言为空）。
2. Python 单测或临时运行 `audit_v10`/`audit_deep` 加入新检查并先跑 FAIL：
   - `SceneThumbnail.kt` 含 `FilterQuality.High`、`Semaphore(4)`（或 `Semaphore(` 且常量为 4）、`.webp`、`LruMemoryCache`，不含 `HashMap<String, ImageBitmap?>`；
   - `build_scene_thumbnails.py` 含 `W, H = 640, 204` 或等价常量且不含 `& 0xFC`；
   - 目录有 128 个 `.webp` 且 0 个 `.png`（重烘焙前必 FAIL）。
跑 `audit_deep.py` 确认 RED。

- [ ] **Step 2: 重写 `build_scene_thumbnails.py` 生成抗锯齿 WebP**
- 使用 Pillow（本机已装 Pillow 13.0.0，webp=True）。构建期脚本顶部 docstring 写明依赖 Pillow（构建工具，不进运行时）。
- 渲染 `1280×408` 浮点 RGB 缓冲（Python list 计算 52 万像素 × 128 ≈ 6700 万像素，纯 Python 全像素多 octave 循环约需 20–60 秒可接受；为提速使用 `bytearray`/数组或预计算 x/y 查表 + 噪点表，控制在 <60 秒内完成 128 张；优化方法：预计算每行 `fy` 渐变基色与每列噪声行缓存，内层只做有限运算，或渲染 960×306 超采样到 640×204——规格定 2× 1280×408 就按 2× 并预计算行基色数组与列纹波数组提升速度）。
- 视觉算法要求（保持每个天体场景原有色调，不引入外部图片）：
  - 背景纵向渐变 top→mid→bottom + 大面积柔和径向辉光（Gaussian smooth，不量化为 4 级）；
  - 地形类（MOON_NIGHT/MERCURY_SOLAR/MARS_TWILIGHT/PLUTO_ICE/DEEP_SEA/ALPINE 等）山脊用**多倍频平滑 value noise**（至少 5 个 octave、频率 3/7/15/31/63、振幅递减）生成自然起伏 `ridgeY(fx)`，覆盖山脊用 `smoothstep(ridgeY - aa, ridgeY + aa, fy)` 亚像素抗锯齿过渡（`aa = 1.5 / H_hi`），山体内部有透视纹理亮度与柔和明暗，绝不用尖锐两段正弦折线；
  - 云海/巨行星类：横向纬向带 + 平滑域扭曲（`sin` 叠加多频相位）柔化带边界；
  - 深空类：柔和星云辉光 + 少量小半径高斯软星点（半径 1.2–2.5 像素高采样坐标下，不画单像素噪点闪烁）；
  - 全部通道 `round` 连续浮点颜色转 0..255 整数（不 `& 0xFC`），生成 `Image.frombytes("RGB", (W_hi, H_hi), bytes)`，`.resize((640, 204), Image.Resampling.LANCZOS)`，保存 `format="WEBP", quality=84, method=6`。
- 清理旧 PNG：脚本在写出前/后删除 `OUT.glob("body_*.png")`（只删匹配生成的缩略图）与多余失效 `.webp`（不在当前 128 集合内的）。脚本跑完后实测：
  - 用 PIL 重新打开每张验证尺寸 `(640, 204)`；
  - 统计 128 张最大单张字节数与总字节数。优先把 quality 调到使 **单张 ≤40KB 且总量 ≤4MB**（128 张 640×204 WebP q82 通常约 8–18KB/张，总量约 1–2.5MB，实测应轻松达标）；若个别复杂星云超 40KB，对该张二分降 quality 到满足 ≤40KB（下限 65，保画质同时控体积）。脚本把 `MAX_SINGLE = 40 * 1024`、`MAX_TOTAL = 4 * 1024 * 1024` 写为真实硬上限并在生成时超预算返回非零退出码（不能假绿）。
- `audit_v10` 与 `audit_deep` 检查改为 glob `.webp`、数量恰 128、0 个 `.png`、单张 ≤40KB、总 ≤4MB，并增加抽样用纯 Python 解析 WebP RIFF/VP8X/VP8 头宽高？纯标准库解析 VP8 lossy 宽高略繁琐，直接静态断言脚本含 `(640, 204)` 与生成日志/实测尺寸记录，或 Python 测试环境 PIL 可用写 `scripts/tests` 断言；离线标准守卫用 RIFF 头中 VP8/VP8L 尺寸解析函数（10 行纯 Python 可实现 VP8 lossy frame header 或 VP8L bits）更通用，或调用 PIL（现在已装）——为免其他机器无 PIL 时守卫崩，写纯标准库 `webp_dimensions(path)`：RIFF bytes 12..16 chunk type：`VP8 ` 则在 payload 偏移 6 处 3 字节帧头 `9d 01 2a` 后读 little-endian 14bit 宽高；`VP8L` 则读 4 字节签名位打包；`VP8X` 读 canvas 宽高位。写进 `audit_v10.py` 或共享小模块并断言实测宽高==(640,204)，这样守卫无 Pillow 也真测尺寸，不假绿。给该函数写 Python 单元测试（用真实生成的 `.webp` 测）。

- [ ] **Step 3: 更新 `SceneThumbnail.kt` 解码、缓存与滤波**
- 资产路径 `offline/thumbs/body_$key.webp`。
- `ThumbCache` 用 `LruMemoryCache<String, ImageBitmap>(24)`。
- 文件级 `private val thumbDecodeSemaphore = Semaphore(4)`（`kotlinx.coroutines.sync.Semaphore` 与 `withPermit`）。
- `produceState` 中 `withContext(Dispatchers.IO) { thumbDecodeSemaphore.withPermit { loadThumb(context, key) } }`，`Image(..., filterQuality = FilterQuality.High)`（确认 `androidx.compose.ui.graphics.FilterQuality` import 与 `Image` 参数存在；BOM 2024.09 Compose Foundation 1.7 `Image` 有 `filterQuality: FilterQuality = FilterQuality.Low`）。
- 更新 `docs/03` 描述。

- [ ] **Step 4: 验证与提交**
跑 Python unittest（含 LRU、webp 尺寸解析）与 6 个静态脚本；跑 `:core:designsystem:testDebugUnitTest`（离线）与 `:app:assembleDebug`（确认 128 webp 打包成功、APK 体积变化记录到 commit message，目标 APK 体积增量合理 <5MB）。提交：`fix(ui): 重烘焙高分辨率抗锯齿缩略图并收口解码并发缓存`。

---

## Task 6: U10-A 15 日横向日列、共享曲线、今日胶囊与常驻详情

**规格章节：** Spec 第 5 节全文；裁决 Ruling 9、10。

**Files:**
- Create: `core/domain/src/main/kotlin/com/xinghou/core/domain/forecast/FifteenDayPresentation.kt`（纯函数：行模型转换、列宽/高度策略、标签碰撞布局、选中详情模型；包名可按现有目录 `climate`/`forecast` 选，本计划固定 `domain/forecast`）
- Modify（整体重写 Sheet 内容）: `feature/weather/src/main/java/com/xinghou/feature/weather/sheet/FifteenDaySheet.kt`
- Modify: `core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/ComponentTokens.kt`（如需增加 15 日曲线舞台/间距 token，保持已有 `ComponentTokens.FifteenDay` 引用兼容或清理未用字段时同步守卫）
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt`（仅当调用参数或 tag 传递需要；Sheet 签名默认保持 `FifteenDaySheet(body, unit, onDismiss, modifier)`）
- Modify: `scripts/audit_deep.py`、`scripts/audit_v10.py`、`scripts/audit_metrics.py`（移除旧竖向 16 行、`dayLayout`、行内 `verticalScroll` 16 行、旧 `trendHeight`/112dp 趋势带、`RowTitle` 两行 72/80 标签宽等专属旧断言；替换为能证伪旧竖向列表的新结构断言；`audit_metrics` 若有 `fifteen` 旧图片期望保留兼容但不要与 0.03–0.10 顶部线旧硬指标冲突，改为校验标题区 bounds 或更新文档）
- Modify: `docs/03_动态天空与主题规范.md`（第 5 节 15 日整条重写为 U10-A 横向规格）

**Interfaces（Produces，C7 与 C12 依赖）:**
在 `FifteenDayPresentation.kt`：
```kotlin
data class DailyForecastRow(
    val key: String,
    val label: String,
    val dateText: String,
    val glyph: WeatherGlyphKind,
    val condition: String,
    val nightGlyph: WeatherGlyphKind,
    val nightCondition: String,
    val lowC: Int,
    val highC: Int,
    val lowK: Double?,
    val highK: Double?,
    val wind: WindInfo?,
    val probability: Int?,
    val probabilityCalibrated: Boolean,
    val isYesterday: Boolean = false,
)
data class FifteenDayRows(val rows: List<DailyForecastRow>, val todayIndex: Int)
fun fifteenDayRowsFor(body: CelestialBody): FifteenDayRows // 由 yesterday 生成第 0 行，label="昨天"，dateText=yesterday.dateText；今天索引为 1（无 yesterday 时 0）

data class FifteenDayColumnPolicy(
    val columnWidthDp: Float,
    val gapDp: Float,
    val innerPaddingDp: Float,
    val curveStageHeightDp: Float,
    val targetVisibleColumns: Float,
)
fun fifteenDayColumnPolicy(maxWidthDp: Float, textScale: Float): FifteenDayColumnPolicy

data class CurveColumnPoints(val highLabelY: Float, val lowLabelY: Float, val lineHighY: Float, val lineLowY: Float)
fun layoutCurveLabels(highValuesK: List<Double>, lowValuesK: List<Double>, stageHeightPx: Float, labelGapPx: Float): List<CurveColumnPoints>
```
- `fifteenDayColumnPolicy` 按 Spec 5.2 的 `textScale` 分支：`>= 1.5f` targetVisible=2.7、minColumn=104；`maxWidth < 340` targetVisible=3.2、minColumn=72；`maxWidth < 480` targetVisible=4.2、minColumn=72；否则 targetVisible=5.2、minColumn=72。`columnWidthDp = maxOf(minColumn, maxWidthDp / targetVisible - gapDp)`，`innerPaddingDp = 12f`（**固定 12dp 不随 textScale 减少**），`curveStageHeightDp` 为 124f（`textScale < 1.35`）、152f（1.35..1.8）、168f（`>=1.8`）。
- `layoutCurveLabels`：`lineHighY`/`lineLowY` 是真实高低温值映射到舞台 `[topPadPx, stageHeightPx - bottomPadPx]` 的 y（temperature 高则 y 小，留 14% 顶部余量与 14% 底部余量）；`highLabelY`/`lowLabelY` 初始等于 lineY，然后循环（最多 16 轮）处理每列 `lowLabelY - highLabelY < labelGapPx` 的冲突（对称外推并夹紧到 `[labelHalfHeightPx, stageHeightPx - labelHalfHeightPx]`，相邻传播），保证最终每列 `lowLabelY - highLabelY >= labelGapPx`（极端 stageHeight 不足以放下两个标签时夹紧最大化分离且不在列表外，纯函数输入在组件保证 `stageHeightPx >= labelGapPx + 2*labelHeightPx`），且所有 y 在 `[0, stageHeightPx]` 内。

- [ ] **Step 1: 失败单测与反竖向守卫（RED）**
1. `FifteenDayPresentationTest`：
   - 构造有 `yesterday` 与 `forecast15`（或 `forecast` 15 条）的 body，断言 rows 数 = 16（有 yesterday）或 15，`todayIndex` 为 1 或 0，第 0 行 `isYesterday` 与 `label="昨天"`；
   - 列策略测试 `maxWidth=353, textScale=1.0` 内边距 12dp 且 columnWidth ≥72；`maxWidth=280, textScale=1.0` columnWidth ≥72；`maxWidth=353, textScale=2.0` columnWidth ≥104 且目标可见列 <3；所有分支 `innerPaddingDp >= 12f`；
   - 曲线防碰撞：构造 4 列高低温完全相等（如全 300K）、温差极小（0.01K）的输入，`stageHeightPx=400f, labelGapPx=40f`，断言每列 `lowLabelY - highLabelY >= 39.5f` 且所有坐标在 `[0,400]` 内；同时全相同温度输入 `lineHighY` 与 `lineLowY` 不除零产生 NaN（检查 `isFinite()`）。
2. 在 `audit_deep.py` 写新守卫并在旧代码上跑出 FAIL：
   - `FifteenDaySheet.kt` 含 `LazyRow(`、`fifteenDayColumnPolicy(`、`layoutCurveLabels(`、`drawBehind`（或共享 Canvas 绘制函数）、`today_fifteen_capsule`、`today_fifteen_content`、`15 日预报`、`最高温实线`；
   - 含选中详情区（如 `selectedIndex` 与 `DailyForecastDetail` 或具体 detail composable 名）且 **不含** `DayRowItem`（旧行组件名）、不含 `trendHeight` 旧独立趋势带、不含 `Column` 内 16 行竖向 `items(fifteenDayRows` 结构；
   - 今日高亮 `padding(12.dp)` 或 `innerPaddingDp` 12dp 链路存在。
运行单测和 `audit_deep` 确认 RED。

- [ ] **Step 2: 实现纯展示策略层**
按接口实现 `FifteenDayPresentation.kt`，并把温度换算辅助写纯函数（如将 `DailyForecastRow` 的 low/high K 转 Double K 排序区间，使用 `lowK ?: (lowC + 273.15)`）。注意 `DailyForecastRow` 构造 `yesterday` 时把 `DayActual` 的 `lowK/highK` 保留。单元测试跑通 GREEN。

- [ ] **Step 3: 重写 `FifteenDaySheet.kt` 横向结构**
完整遵循 Spec 5.1–5.2：
- 壳：`XinghouSheet(onDismissRequest = onDismiss, modifier = modifier, heightFraction = 0.90f, fillHeight = false)`（原为 94%，U10 横向近全屏约 88–90% 避免大片空高；由于 `audit_v10` 断言全局 `LayoutTokens.fifteenDaySheetHeightFraction = 0.94f` token 保留不动，`FifteenDaySheet` 调用默认 `heightFraction = LayoutTokens.fifteenDaySheetHeightFraction` 仍传 0.94f 最省事且遵守「近全屏」，**统一用默认值 0.94f**，内容不足时下方自然留白由壳包裹；为让 Sheet 接近全屏视觉饱满，`fillHeight = false` 自适应内容高度但内容列总高含详情区约 560–650dp，高屏占比约 65–75%，若 `audit_deep` 旧断言要求 `fillHeight = true` 则同步改为 U10 新断言不要求强制撑满底部空洞）。
- content Column 保持壳自带底距，不在内容末尾再加 24dp padding。顶部：
  - `XinghouSheetHeader(title = "15 日预报", onClose = dismiss, closeDescription = "关闭15日预报")`；
  - 列区上方图例行：`Box(Modifier.fillMaxWidth().padding(horizontal = pagePadding), contentAlignment = Alignment.CenterEnd) { Text("最高温实线 / 最低温虚线", style = XinghouTypeScale.Caption, color = colors.inkSecondary) }`（或 `XinghouText` 角色 Caption，maxLines 1）。
- 横向日列区 `BoxWithConstraints(Modifier.fillMaxWidth())`：
  - 计算 `textScale`（严格遵守 Global Constraints 方法，不写 `fontScale` 子串）：
    `val density = LocalDensity.current`
    `val scaledLabelLine = with(density) { AdaptiveTextTokens.RowLabel.base.lineHeight.toDp() }.value`
    `val textScale = (scaledLabelLine / AdaptiveTextTokens.RowLabel.base.lineHeight.value).coerceAtLeast(0.5f)`
  - `policy = fifteenDayColumnPolicy(maxWidth.value, textScale)`；
  - `listState = rememberSaveable(body.id, saver = LazyListState.Saver) { LazyListState(initialFirstVisibleItemIndex = maxOf(0, rowsModel.todayIndex - 1)) }`（`LazyListState` saver 在 Compose 1.7 为 `LazyListState.Saver`，`rememberSaveable` key 用 body.id）；
  - 外层容器 `Box(Modifier.fillMaxWidth())`：
    - 在容器 `drawBehind`（或 `.matchParentSize()` 的 `Canvas`）绘制共享高低温曲线：由于 Column 顶部块高/间距必须精确对应，`topBlockHeight` 用 `height(dp)` 固定槽位（由 `AdaptiveTextTokens` 角色 lineHeight.toDp() 求和得到具体 Dp 传给固定高度 Box，这不算 `fontScale` 字面量乘法且已含字体缩放）—— 计算 `topSectionHeightDp` = 标签行高 Dp + 日期行高 Dp + 8dp 间距 + 28dp 图标 + 条件 2 行高度 Dp + 8dp 上间距 + 内边距 `12.dp` 上下（数值在 Composable 内从 TextUnit.toDp() 求和，约 150–180dp）。为保证所有列顶部块严格同高，每列 `Column` 最上方放一个固定 `height(topSectionHeight)` 的 Box 装标签/日期/图标/条件并底对齐排布（文字多行时底部对齐紧贴曲线舞台，顶部留白随内容行数自然变化，或顶对齐+底部 Spacer 固定高；推荐顶对齐固定槽位且子块不超高：label/date 各 `maxLines=1` 用 `RowTitle`/`RowMeta` 单行适配，glyph 28dp，condition `maxLines=2` 固定 2 行高度，这样内容永不超槽）。
    - 曲线 Canvas 垂直位置 = 列区内容 Column 的顶部内边距（`12.dp`）+ `topSectionHeight` 之后，高度 = `policy.curveStageHeightDp.dp`；宽度 = `LazyRow` 可视宽（利用 `drawBehind` 读取 `listState.firstVisibleItemIndex` 与 `firstVisibleItemScrollOffset` 计算第 i 列中心 x = `innerPaddingPx + policy.colWidthPx/2 + i*stepPx - scrollPx` 的绝对位置，与 `HourlySection` 已验证公式完全一致）；用 `drawLine` 或平滑 `Path`（三段/二次曲线保持单调不过冲：用相邻点中点二次贝塞尔 `quadraticTo` 比 cubic 更不易 overshoot，低温虚线 `pathEffect = PathEffect.dashPathEffect(...)`）连接全部 16 个点的真实 `lineHighY`/`lineLowY`（注意用全局 `CurveLabelLayout` 的 `lineHighY/lineLowY`，在 `remember(rowsModel, stageHeightPx, labelGapPx)` 中预先算出 `List<CurveColumnPoints>`，Canvas 绘制与每列标签 y 偏移共用同一份计算结果，绝不各算各的导致连线对不上标签点）。
    - `LazyRow(state = listState, flingBehavior = snapBehavior, contentPadding = PaddingValues(horizontal = LayoutTokens.pageHorizontalPadding), horizontalArrangement = Arrangement.spacedBy(policy.gapDp.dp), modifier = Modifier.fillMaxWidth())`：`itemsIndexed(rows, key = { _, r -> r.key }, contentType = { _, _ -> "fifteenDayColumn" })`：
      - 外层列 `Box(modifier = Modifier.width(policy.columnWidthDp.dp).heightIn(min = totalColumnMinHeight))`；
      - 今日列背景胶囊：在内容 `Column` 后面/外层用 `Box` 匹配整列高 `matchParentSize()`？若内容高度由 Column 决定，外层 `Box(modifier = Modifier.width(w).height(totalColumnHeightDp))` 固定计算总列高（topSection + curveStage + bottomSectionMin，其中 bottomSectionMin 同样由文本角色行高求和安全值，条件/风速超行已限制 maxLines 所以永不超），然后今日列在底层画 `Box(Modifier.matchParentSize().testTag("today_fifteen_capsule").clip(RoundedCornerShape(20.dp)).background(colors.accent.copy(alpha = 0.10f)).border(1.dp, colors.accent.copy(alpha = 0.35f), RoundedCornerShape(20.dp)))`（注意 `testTag` 必须放在能测到**胶囊视觉边界**的节点上；`matchParentSize` 的 Box 在 LazyRow 内会被 uiautomator 识别，若无 semantics 节点默认纯 Box 不合并可能不出现在 uiautomator XML！为确保 tag 节点在无障碍树可见，加 `.semantics(mergeDescendants = false) {}` 空语义块或把 tag 放在真实有 semantics 的可点击外层卡上——**关键**：Compose 无 semantics 的纯 layout Box 即使 testTag 也可能只产生 layout node 不进 uiautomator 的 AccessibilityNodeInfo 树，`testTag` 本身属于 semantics 配置会生成 semantics node，所以 `Modifier.testTag` 本身足够产生节点。但 `matchParentSize()` 在 LazyRow item 的 Box 内有效，尺寸等于父尺寸，bounds 精确等于胶囊外框）。
      - 非今日选中列在底部画一条居中的短强调指示条（宽 24dp 高 2–3dp，在总列底部预留 8dp 槽位内，不遮挡文字）。
      - 内容 `Column`：`Modifier.fillMaxSize().padding(12.dp)` 并在最外层内容 Column 上 `testTag(if (row.isToday??))`——给今日内容 Column 单独加 `.then(if (index == todayIndex) Modifier.testTag("today_fifteen_content") else Modifier)`，该 Column bounds 即胶囊内边距内缩后的内容边界（uiautomator 测得 `capsule` 与 `content` 四边差均为约 12dp；注意 Column 子项居中且 Column 本身 `fillMaxSize` 才使 content 边界等于内框，必须 `Modifier.fillMaxSize()`）。
      - 整列可点击 `xinghouClickable`（或 `Modifier.clickable` 统一走 `xinghouClickable`）`onClick = { selectedIndex = index }`，并给无障碍 `role = Role.Button` 与选中语义 `selected = (index == selectedIndex)`。
      - 标签内容：在 `Box(Modifier.height(curveStageHeight).fillMaxWidth())` 内用 `Modifier.offset { IntOffset(0, highLabelYPxRounded) }` 放置居中高/低 `XinghouText`（offset 会按像素放，但内容 Column 已有 12dp padding 和顶部 offset，计算 y 时以舞台 `Box` 左上角为原点：`Box(modifier = Modifier.fillMaxSize()) { XinghouText(..., modifier = Modifier.align(Alignment.TopCenter).offset { IntOffset(0, (p.highLabelY - halfLabelPx).roundToInt().coerceAtLeast(0)) }) ... }`），保证高/低标签中心和 `highLabelY/lowLabelY` 对齐；数值文本 `TemperatureFormatter.formatDayHigh`/`formatDayLow`（先把 `DailyForecastRow` 转成临时或扩展 formatter 支持直接 `(k, c, unit)` 纯函数 `formatTempPair(lowK, lowC, highK, highC, unit)`，避免为格式化构造假 ForecastDay——在 `TemperatureFormatter` 新增重载 `formatDayLow(lowK: Double?, lowC: Int, unit, compact)` 与 `formatDayHigh(...)` 重载，原 ForecastDay 版本委托新重载，简洁无重复逻辑）。当偏移后标签与真实曲线点距离 > 6dp 时可在标签 Box 内画短引线（可选简化：标签紧邻点且 `lineY` 也画小圆点 `drawCircle` 半径 2.5dp 标示真实温度点，曲线点与标签上下相邻即使偏移 10dp 也一眼对应，不画复杂引线仍清晰；规格允许引线，实现可画 4dp 细短竖线在 `lineY` 与 `labelY` 之间——在共享 Canvas 里同时画每个点的 `lineY` 到 `labelY` 的短连接线 `drawLine` 宽度 1dp、alpha 0.5，就能直观连接真实曲线点与偏移标签，非常干净！采用此方法）。
- 图例与选中详情区：
  - 横向列表下方 `Spacer(16.dp)` + `Hairline` + 选中详情 `Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp))` 内用 `key(selectedIndex)` 或普通 Column（C7 再加过渡）：
    - 第一行：标题 `row.label`（如「今天」）+ 右侧/第二行日期 `row.dateText`（拼接用 `row.label + " / " + row.dateText`，若无日期直接 label）；
    - 高低温与天气：`"最高 ... / 最低 ..."` 用格式化函数，`row.condition`；
    - 夜间（非空且不等于白天 condition）：`"夜间 " + row.nightCondition`（前缀去重规则保留）；
    - 风向风速（`row.wind` 非空）：`WindArrow` 可保留复用现有绘制函数或显示 `displayText`（保留原有 WindArrow 组件或简洁风场文本，U10 主要要求曲线日列与胶囊，风速放详情区比挤在 76dp 列底部更清晰——**裁决精简**：日列曲线下方只放天气图标/条件（已在曲线舞台上方？按上面列结构条件是白天在曲线舞台上方，曲线下方放夜间 icon + 简短夜间条件（可选）与风速 `shortText`），选中详情区展示完整风向风速与夜间天气，列内风速允许 `shortText` 1–2 行）；
    - 概率：`val prob = forecastProbability(ForecastDay(...))`（或纯函数直接接收 `row.probability, row.probabilityCalibrated` 重载 `calibratedProbability(row.probability, row.probabilityCalibrated)`）：非空显示 `"概率 ${prob}%"`（特殊对象显示 `"24 小时活动概率 ${prob}%"` 需区分行是否特殊：传 `special: Boolean = body.forecastKind != "NORMAL"` 给 Sheet，普通地球校准后才可能非空显示概率，特殊校准显示「24 小时活动概率 X%」），null 时不显示该行（保持 LESS IS MORE）。
  - Sheet 外层 content Column `verticalScroll(rememberScrollState())`（高度小屏/横屏时可滚动，横向 LazyRow 手势与纵向滚动手势方向正交由 Compose pointer input 自动仲裁）。

- [ ] **Step 4: 守卫、测试与构建 GREEN**
- 同步 `audit_deep`/`audit_v10` 中检查旧 `FifteenDaySheet` 结构的断言（先列出所有命中行再改，不粗暴删除覆盖范围：保留 `heightFraction` 上限 token、`XinghouSheetHeader` 标题与关闭热区、无伪造 AQI、RowTitle/RowLabel 角色化、底部壳单点 padding 等有效断言；将竖向行断言替换为横向 LazyRow + 共享曲线 + 12dp 胶囊 + 常驻详情断言）。
- 跑 domain 测试、`:app:assembleDebug`、6 个静态守卫全绿。若 `audit_metrics` 默认 14 项仍通过确认。

- [ ] **Step 5: 提交**
`docs/14` 更新状态后一起提交：`feat(ui): 15 日改为横向日列共享曲线与整列今日胶囊`。commit 正文写单测/守卫数字与耗时。

---

## Task 7: U14 目的地主题色与选择反馈 + U16 现状收口验证

**规格章节：** Spec 第 6 节、3 表 U16；裁决 U16 保持现状。

**Files:**
- Create: `core/model/src/main/kotlin/com/xinghou/core/model/AccentColorPolicy.kt`
- Modify: `core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/SemanticTokens.kt`
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt`（主题插值提升共享、移除每页孤立 `animateColorAsState`、底部 Dock 底衬与 Sheet 同享共享色）
- Modify: `feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt`（pendingId 本地高亮 + 180ms 延迟写仓库返回 + SelectionGate 防连点）
- Create: `core/domain/src/main/kotlin/com/xinghou/core/domain/selection/SelectionFeedbackPolicy.kt`（延迟与纯门控）
- Test:
  - Create `core/model/src/test/kotlin/com/xinghou/core/model/AccentColorPolicyTest.kt`
  - Create `core/domain/src/test/kotlin/com/xinghou/core/domain/selection/SelectionFeedbackPolicyTest.kt`
  - Create `core/domain/src/test/kotlin/com/xinghou/core/domain/theme/PagerThemeInterpolationTest.kt`（若插值纯函数放 `AccentColorPolicy` 则直接在 model 测试，推荐插值纯函数放 `AccentColorPolicy.interpolatePagerAccent(accents: List<Long>, currentPage: Int, offsetFraction: Float): Long`，集中在 model）
- Modify: `scripts/audit_contrast.py`（镜像 AccentColorPolicy 算法，枚举目录 accent 组合验证动态 `accentFunctional`/`onAccent` 对比度，移除仅检查固定 Aurora 就算功能色达标的局限；保留安全色对比检查）
- Modify: `scripts/audit_deep.py`（U14 断言：accentFunctional 不再硬编码固定 Aurora 值、含 `AccentColorPolicy.resolve`、首页含插值纯函数且无每页 `animateColorAsState` 孤立包、管理含 180ms/pending；U16 断言：外层 Pager 包 `HomePageContent`、内层 LazyRow 只在 `HourlySection`、Hero 无阈值翻页）
- Modify: `docs/03_动态天空与主题规范.md`（第 2 节色彩与第 4 节主题色/手势口径更新）

**Interfaces（Produces）:**
- `AccentColorPolicy`（在 Spec 6.1 签名上追加）：
  `fun interpolatePagerAccent(accents: List<Long>, currentPage: Int, offsetFraction: Float): Long`
  规则：`accents` 空返回 Aurora ARGB；`currentPage` 夹紧到 `0..lastIndex`；`offsetFraction > 0` 表示朝下一页偏移时目标索引 `(currentPage + 1).coerceAtMost(lastIndex)`、fraction = `abs(offset).coerceIn(0f,1f)`；`< 0` 表示朝上一页目标 `(currentPage - 1).coerceAtLeast(0)`；调用方从 Compose `pagerState` 传 `currentPage = pagerState.currentPage, offsetFraction = pagerState.currentPageOffsetFraction`（注意 Compose `currentPageOffsetFraction` 正负语义：首页页码 i 到 i+1 拖动时 offset 为正还是负？Compose Foundation Pager `currentPageOffsetFraction` 是 `currentPage - targetPage` 相对当前 settled/current page 的偏移，向右滑向上一页还是下一页符号易混。**关键验证**：实现测试与实机日志/读取确认 `pagerState.currentPage` 与 `currentPageOffsetFraction` 组合语义，通用安全公式是 `val position = pagerState.currentPage + pagerState.currentPageOffsetFraction`（Compose 文档定义当前页位置即 `currentPage + currentPageOffsetFraction`），直接用连续浮点页位置 `position` 计算：`fun interpolatePagerAccent(accents: List<Long>, position: Float): Long` 取 `base = floor(position).toInt().coerceIn(0,last)`、`next = (base+1).coerceAtMost(last)`、`frac = (position - floor(position)).coerceIn(0f,1f)`，对 `mixArgb(accents[base], accents[next], frac)`。这比手写 offset 符号语义更可靠——**接口改为 `interpolatePagerAccent(accents: List<Long>, position: Float): Long`**，UI 传 `position = pagerState.currentPage + pagerState.currentPageOffsetFraction`）。
- `SelectionFeedbackPolicy.kt`：
  `fun selectionFeedbackDelayMillis(motionEnabled: Boolean): Long = if (motionEnabled) 180L else 0L`
  `class SelectionGate { fun tryStart(): Boolean; fun reset() }`（非线程安全 UI 主线程状态或 synchronized 简单门：`private var active = false; fun tryStart(): Boolean = synchronized(this) { if (active) false else { active = true; true } }`）。

- [ ] **Step 1: 测试与守卫 RED**
1. `AccentColorPolicyTest`：
   - `null` 输入返回 Aurora 与 OnAurora；
   - 固定 8 个代表 ARGB（纯黑、纯白、纯红、深绿、暗黄、紫、灰、Aurora）输出对 `plate = mixArgb(0xFF0E1117, scene, 0.06f)`、`Basalt 0xFF141821`、`Void 0xFF080A0F` 对比度均 `>= 4.5`，`accent` 与 `onAccent` 对比度 `>= 4.5`；alpha 均为 `0xFF`；
   - 1000 个确定性 `Random(42)` ARGB 全部满足上述不等式；
   - `interpolatePagerAccent` 传 `[0xFFFF0000, 0xFF0000FF]`，position=0→纯红，position=0.5→紫（红蓝均值），position=1→纯蓝，position=-0.5/1.5 边界夹紧不越界。
2. `SelectionFeedbackPolicyTest`：延迟 true=180L、false=0L；`SelectionGate` 第一次 `tryStart` true、未 reset 前第二次 false、reset 后 true。
3. `audit_contrast.py` 先扩展镜像算法与测试向量（从 `AccentColorPolicy` 手算 3 个已知输入断言 Python 与 Kotlin 输出完全相同——用 Python 打印一个运行结果生成固定向量填入两边测试，防 Python/Kotlin 算法漂移），并在枚举 128 目的地 accent 时检查 `accentFunctional` 对 plate/Basalt/canvas ≥4.5、`onAccent` 对 accentFunctional ≥4.5。在旧 `SemanticTokens.kt` 尚未接入时先加 `audit_deep` 断言 `SemanticTokens.kt` 含 `AccentColorPolicy.resolve` 并跑 FAIL。

- [ ] **Step 2: 实现 `AccentColorPolicy` 与对比度脚本**
- 在 `AccentColorPolicy` 中实现精确 sRGB 相对亮度（注意 alpha 忽略或先合成不透明）：`channel/255.0` 后 `<=0.04045` 用 `/12.92` 否则 `((c+0.055)/1.055)^2.4`；`contrastRatio` 标准 `(Lmax+0.05)/(Lmin+0.05)`；`mixArgb` 逐通道 `round(a*(1-f)+b*f)` alpha 固定 255。
- `resolve` 按 Spec 6.1 实现二分向白混合找到最小 `t`（步数 64），如极端输入在 t=0.85 仍不满足则继续搜索至 t=0.95，保证 1000 随机色必过；`onAccent` 在 `0xFF0E1117` 和 `0xFFF5F7FA` 中选对比度更高者。
- Python `audit_contrast.py` 镜像相同常量与二分（64 次）并在顶部自检 4 个固定向量与硬编码期望十六进制值相等（防止两侧同时错也保持一致），再枚举 base 98 + special 30 的 `accentStartColor/accentMidColor/accentEndColor` 共 384 个输入色，检查每个解析出的功能色对三种背景 ≥4.5、对 `onAccent` ≥4.5。保留原有 14 项之外的检查项增加，脚本汇总全部真实检查（更新 commit 与 docs/14 中对比度基线计数）。

- [ ] **Step 3: 接入 `SemanticTokens.kt` 与 `HomeScreen` 共享主题**
- `SemanticTokens.kt`：`defaultXinghouColors(sceneAccent: Color?)` 内：
  `val fa = AccentColorPolicy.resolve(sceneAccent?.toArgb())`
  `accent = sceneAccent ?: PrimitiveTokens.Aurora`
  `accentFunctional = Color(fa.accentArgb)`
  `onAccent = Color(fa.onAccentArgb)`
  `focusRing = accentFunctional.copy(alpha = 0.80f)`。
- `HomeScreen.kt`：
  - 在 Pager 组合层级（`HorizontalPager` 所在的外层 Box 内、`BoxWithConstraints` 或普通 Composable 作用域）计算 `val pageAccents = remember(pages) { pages.map { SceneThemeResolver.resolve(it).bodyAccentArgb } }`；
  - `val sharedAccentArgb = AccentColorPolicy.interpolatePagerAccent(pageAccents, pagerState.currentPage + pagerState.currentPageOffsetFraction)`（在组合期读 pagerState 使拖动时重组外层主题 provider 与 Dock，但不要在每页重算 `remember` 场景对象）；`val sharedColors = remember(sharedAccentArgb) { xinghouColors(Color(sharedAccentArgb)) }`；
  - 用 `CompositionLocalProvider(LocalXinghouColors provides sharedColors)` 包住 Pager、Dock 底衬 Box、FloatingDock 以及 PinnedBlurHeader（`PinnedBlurHeader` 当前在 Pager 同级读取根 `colors`，包进同一 provider 作用域内它自然读到 sharedColors；`pageBody` 内部的 `HomePageContent` 不再另外 `CompositionLocalProvider(pageColors)` 覆盖外层共享色，删除每页 `animatedAccent`/`pageColors` 与 `animateColorAsState` 块，保留 `pagePaused` 传给场景）；
  - 各页 Hero 场景背景与 sky palette 保持 `remember(pageBody) { SceneThemeResolver.resolve(pageBody) }` 传给自己的 `HomePageContent`，所以相邻两页拖动时各自显示真实天体场景、而文字/按钮/曲线 accent 与 Dock 同步插值，符合 Spec 6.2。
  - 检查 `audit_metrics.py` 底部留白公式读取 `home_src` 不因重排丢失公式字符串。

- [ ] **Step 4: 管理页 180ms 选中过渡与 U16 守卫**
- `ManageDestinationsScreen.kt`：先读卡片点击逻辑（约 430–450 行及 `ManagedDestinationCard` 参数）。加入：
  - `var pendingSelectId by remember { mutableStateOf<String?>(null) }`，`val gate = remember { SelectionGate() }`；
  - 当用户点击一个「已添加可切为当前」的目的地时（未添加点击是添加操作，不是选中返回，**只对切换选中且返回的链路应用选中过渡**；如果当前逻辑点已添加卡立即 `selectBody` + `onSelected()`，改成该分支）：`if (gate.tryStart()) { pendingSelectId = body.id; scope.launch { delay(selectionFeedbackDelayMillis(motionEnabled)); weatherRepository.selectBody(body.id); onSelected() } }`；`motionEnabled` 从 `LocalMotionEnabled.current` 读取（文件已有 `motionEnabled` 变量则复用）。注意 `scope` 若离开页面组合会被取消，若 `weatherRepository.selectBody` 和 `onSelected` 在同一协程顺序执行，delay 完成后先 selectBody 再 popBack，正常；不要在 onDispose 取消后留下未选中的高亮页（页面已销毁无影响）。
  - 卡片视觉选中依据改为 `val isHighlighted = (pendingSelectId ?: selected?.id) == body.id`；选中背景/边框色动画用 `animateColorAsState` 读取 `LocalMotionEnabled`（或先静态高亮 180ms 也足够感知选中反馈，规格允许静态 180ms 再返回；为减少散用动画，本批用即时高亮底色/描边 + 轻微 `graphicsLayer` 按压已有反馈即可，或加 `animateColorAsState(tween(if (motionEnabled) 180 else 0))`）。
  - 确保未添加添加逻辑、`openId` 收起、`onDelete` 防误触逻辑不受 pending 影响：若点击已展开露删除的卡先收回原逻辑优先（即 `revealed` 时点击先收起不触发选中）。
- `audit_deep` U16 守卫加入后跑过（当前代码已满足外层 Pager/内层 LazyRow，作为正向保护而非必须 RED 的旧缺陷，在报告中注明这是防回归守卫，并另外用 `SelectionFeedback` 与 U14 守卫满足先 RED 后 GREEN）。

- [ ] **Step 5: 验证并提交**
跑 model/domain/designsystem 测试、`audit_contrast.py`、`audit_v10.py`、`audit_deep.py`、`:app:assembleDebug`。提交：`feat(ui): 目的地主题色随分页连续插值并补齐选中过渡反馈`。更新 `docs/14` 同批提交。

---

## Task 8: U18 App 图标精致化、GlyphSpec 与全套 Glyph + AlertGlyph

**规格章节：** Spec 7.1、U18；App 图标不重画构图；`AlertGlyph` 提前在此按统一规范建好供 Task 9 使用。

**Files:**
- Modify: `scripts/generate_app_icon.py`（只精修参数与细节，保留 PLANET_CX/CY、轨道旋转、构图拓扑）
- Regenerate: `app/src/main/res/mipmap-*/ic_launcher*.png`、`app/src/main/res/drawable/ic_launcher_*.xml` 或脚本实际输出、`docs/icon_preview.png`（先看脚本 `main()` 输出清单，全部生成物一并纳入）
- Create: `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/GlyphGrid.kt`（`GlyphSpec` 与 `GlyphCanvas`）
- Rewrite/Modify: `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/WeatherGlyph.kt`
- Modify: `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/AdviceGlyph.kt`
- Modify: `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/MetricGlyph.kt`
- Modify: `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/ObservatoryGlyph.kt`（线宽、24 网格、圆头圆角、尺寸默认不改外部布局）
- Create: `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/AlertGlyph.kt`
- Modify: `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/FloatingDock.kt`（Dock 操作图标视觉尺寸 22dp 与线宽对齐 `GlyphSpec`，52dp 点击热区不动）
- Test: Create `core/designsystem/src/test/kotlin/com/xinghou/core/designsystem/component/GlyphCoverageTest.kt`（或在 domain/model 测枚举清单常量并配静态扫描守卫验证所有 `when` 覆盖所有枚举值）
- Modify: `scripts/audit_deep.py`、`scripts/audit_v10.py`（新增 GlyphSpec 统一与枚举穷尽守卫、App 图标构图不变参数守卫；`audit_v10` 的图标文件存在检查保留）

**Interfaces（Produces，Task 9 与 Task 14 依赖）:**
- `GlyphSpec` 在 `GlyphGrid.kt`：`Viewport = 24f`、`StrokePrimary = 1.75f`、`StrokeEmphasis = 2f`、`sizeSmall = 16.dp`、`sizeCompact = 18.dp`、`sizeAction = 22.dp`、`sizeStandard = 24.dp`、`sizeAdvice = 28.dp`。
- `@Composable fun GlyphCanvas(modifier: Modifier = Modifier, content: DrawScope.() -> Unit)`（内部 `Canvas` 按 `size.minDimension / 24f` 等比 scale 后绘制）。
- 所有 Glyph 在原有参数末尾追加 `phase: () -> Float = { 0f }`（`ObservatoryGlyph` 可不加 phase 或接受但忽略持续循环——为保持简单**不给 `ObservatoryGlyph` 加 phase 参数**，它只做按压变换在按钮层完成）：
  - `WeatherGlyph(kind: WeatherGlyphKind, modifier: Modifier = Modifier, color: Color = ..., phase: () -> Float = { 0f })`（保留原 color 默认值，先读原签名再只追加 phase 参数）
  - `AdviceGlyph(icon: AdviceIcon, modifier: Modifier = Modifier, color: Color = ..., phase: () -> Float = { 0f })`
  - `MetricGlyph(kind: ..., modifier: Modifier = Modifier, color: Color = ..., phase: () -> Float = { 0f })`（先读原 kind 类型，MetricGlyph 可能接收 String 或自定义 enum，按原类型保留并追加 phase）
- 新建：
  ```kotlin
  @Composable
  fun AlertGlyph(
      kind: HazardKind,
      category: HazardCategory,
      severity: AlertSeverity,
      persistent: Boolean,
      modifier: Modifier = Modifier,
  )
  ```
  默认尺寸由调用方 `Modifier.size(22.dp)` 或内部 `sizeIn`？标准做法是 Icon 组件内部 `modifier` 直接传给 `GlyphCanvas`，调用方负责 `.size(22.dp)`；提供清晰默认尺寸 `modifier: Modifier = Modifier.size(22.dp)` 方便默认显示（与 WeatherGlyph 原约定一致则按原风格）。

- [ ] **Step 1: 失败守卫（枚举覆盖、GlyphSpec、图标构图保护）RED**
1. 在 `audit_deep.py` 写通用枚举分支提取器：
   - 用 Python 读取 `CelestialBody.kt` 提取 `enum class WeatherGlyphKind` 和 `AdviceIcon` 的成员名列表；
   - 检查 `WeatherGlyph.kt` 每个枚举成员名至少出现一次在 `WeatherGlyphKind.XXX` 分支中；`AdviceGlyph.kt` 对 `AdviceIcon.XXX` 同理；`MetricGlyph.kt` 若参数为 `String`（先读源码），检查项目 `MetricGlyph` 调用处传入的所有 kind 字符串在组件内都有专门分支；
   - 检查四个 Glyph 文件都使用 `GlyphCanvas`（或统一 `drawGlyphGrid` 包装）且 `Stroke` 线宽引用 `GlyphSpec.StrokePrimary`/`StrokeEmphasis` 或常量 1.75f/2f（优先要求引用 `GlyphSpec.Stroke...` 常量），无遗留 `1.5.dp`/`2.4.dp` 等杂散线宽字面量混用；
   - `WeatherGlyph.kt`、`AdviceGlyph.kt`、`MetricGlyph.kt` 签名含 `phase: () -> Float = { 0f }`；`AlertGlyph.kt` 存在且覆盖 `HazardKind.` 分支与安全色 token（不随目的地色乱变）；
   - `FloatingDock.kt` 引用 `GlyphSpec` 或 22.dp 尺寸常量，Dock 点击热区 `48.dp`/`52.dp` 断言保持通过。
2. App 图标保护守卫：记录当前 `generate_app_icon.py` 的 `PLANET_R`、`ROT` 角度等构图核心常数范围（如 `PLANET_R` 保持 17.5±1.0、轨道 `ROT` 保持 -26°±4°，防止有人借机完全重画），加入 `audit_v10.py` 或 Python 单测。
3. 先跑 `audit_deep.py` 确认新守卫在旧 Glyph 上 FAIL。

- [ ] **Step 2: 精修 App 图标生成脚本并生成产物**
- 阅读 `generate_app_icon.py` 全文（约 200 行）理解 `pixel()` 与 adaptive 前景/背景坐标；只做小尺寸精修：
  - 陨石坑：减少数量或降低对比透明度（例如 3 个 crater 保留位置但 blend alpha 降到原 50% 左右、半径微调，48dp 下不糊成脏点）；
  - 轨道：`back_band`/`front_band` 主线 alpha 略提高或线宽平滑过渡更圆润，柔光不要外溢到 adaptive 圆角裁切区；
  - 四角星主星：边缘更干净锐利，位置光学居中（检查相对行星右上留白），小星点从多个减为 1–2 个低存在感点且远离圆角边缘；
  - 行星光照与边缘 rim 高光柔化顺滑，原行星大小/中心/轨道倾角基本不动。
- 运行 `python scripts/generate_app_icon.py`；检查输出的 mipmap 各密度 PNG 尺寸正确，`docs/icon_preview.png` 更新；用 Read 工具直接查看 `docs/icon_preview.png` 确认无绘制错误/裁切/丑陋伪影（将图像观察写进实施报告）。

- [ ] **Step 3: 实现 `GlyphGrid` 与统一四类 Glyph**
- `GlyphCanvas` 用 `Canvas(modifier)`，`drawScope.scale(size.minDimension / GlyphSpec.Viewport, pivot = Offset.Zero)`（`androidx.compose.ui.graphics.drawscope.scale` 或 `withTransform { scale(scale, scale, Offset.Zero) { ... } }`——在 `withTransform` 的 transform 块内 `scale(scaleFactor, scaleFactor, pivot = Offset.Zero)` 是标准 API）。
- `WeatherGlyph` 用 `GlyphCanvas`，15 个枚举全部分支：
  - 双色少色块面+线条：太阳用暖黄实心小圆盘（色值用 `PrimitiveTokens`/固定柔和金黄 token 或现有 glyph 色，不能硬编码散色？在 `WeatherGlyph.kt` 内部定义私有语义少色常量 `private val SunGold = Color(0xFFF2C96D)` 等并同步在守卫白名单注明仅 Glyph 内部语义色，或放在 `PrimitiveTokens` 增加 `SunGold/RainBlue/DustOchre/CloudTint` 四个集中色 token 更干净——**采用放 `PrimitiveTokens.kt`** 并同步 docs/03 色彩节，`color` 参数作为云体/主线条基础色或 tint 来源）；
  - 云用柔和浅蓝白填充块面（alpha 0.22–0.9）+ `GlyphSpec.StrokePrimary` 轮廓弧线，云底平直线改圆角下缘；
  - 雨/甲烷/铁雨用云 + 2–3 条斜/直圆头短线；雪用云 + 六瓣简线或雪花点线组合（在 24 网格 24dp 下雪花用 3 条交叉圆头线比六角复杂几何更清晰）；CLOUD_SUN 为云后露半轮太阳与 3 条光芒；DUST 为两条水平圆头流线 + 2 个柔点；FLARE 用星芒放射线 + 中心点；SHOCK 用弧形激波线；MAGNETAR 用磁偶极双线弧 + 中心点；IRON_RAIN 云+斜滴；METHANE 云+大滴；PLUME 羽流三道上扬曲线；GEYSER 间歇泉扇形喷流；LAVA 熔岩波浪线 + 上方热雾；SUN/MOON 单独完整绘制（MOON 用月牙 `Path` 或圆差集绘制路径/clipPath 方式：`drawPath` 画标准月牙外弧内弧，phase 参数在偏移微浮预留接口，本批 phase 可只用于极轻旋转/位移或暂不读但签名存在——Task 14 U19 再实现完整 phase 读取并加行为测试）。
- `AdviceGlyph` 14 个 `AdviceIcon` 全部用 24 网格细线造型（统一 stroke 1.75f 圆头，语义形状清晰：衣服/伞盾/太阳/温度计/风/尘/气压表/水滴/脉搏/睡眠月/信号弧/望远镜或眼睛观景/工具简化线条（文案已避免「装备」字样，图形画简洁水瓶或防护包轮廓亦可）/风暴云电）；保留原图标语义辨识度。
- `MetricGlyph` 与 `ObservatoryGlyph`：将所有 `Stroke(width = ...)` 线宽统一引用 `GlyphSpec.StrokePrimary`（换算到 24 坐标）与 `StrokeCap.Round`/`StrokeJoin.Round`，把分散 16 坐标或手绘任意偏移的视图包成统一 24 网格路径，视觉中心移到 (12,12)。**注意**：不要把原来按 `size` 像素硬算的圆心乘错缩放，统一写 0..24 数值由 `GlyphCanvas` scale。
- 不改外部调用参数默认值导致原有 14dp/28dp 调用尺寸突变；Task 8 只在组件内部统一网格线宽，外部尺寸迁移（如仪表 MetricGlyph 14→16dp）只在有把握且更新 token/截图检查时做——本批保留调用方 size 不动，Dock 内部 glyph 尺寸统一改 `GlyphSpec.sizeAction`（22dp）。

- [ ] **Step 4: 新建 `AlertGlyph`**
按 24 网格 `GlyphCanvas` 绘制简洁圆形细线徽章/符号组合：
- 背景轻色圆章用 `severityColor.copy(alpha = 0.16f)`，外/主符号线用 `severityColor`（`statusInfo` 蓝、`statusNotice` 黄、`statusWarn` 橙、`statusSevere` 红）；
- 中央符号按 `category`：`THERMAL` 温度计线；`ATMOSPHERE` 云/层线；`WIND` 风流线；`RADIATION` 三段弧或太阳芒线（简洁 3 小圆点/弧，不画复杂核辐射三叶扇）；`ACTIVITY` 火山/脉冲折角线；`ORBITAL` 轨道椭圆弧+小点；`ENVIRONMENT` 地球/地平线圆弧线；`persistent` 时在底部加一小横线或点作常驻标记，`kind == WATCH` 可用小圆环点缀；整体在 24 网格内不拥挤（徽章半径 10，中心符号控制在 x=6..18 范围，线宽 1.75f 改为内部符号 1.6f 也可由 `GlyphSpec.StrokePrimary` 1.75 统一）。组件默认 `.size(22.dp)`，`contentDescription = null`（卡片合并语义朗读文字标签，避免图标重复读）。

- [ ] **Step 5: 验证与提交**
跑枚举/图标守卫、`:app:assembleDebug`、所有静态守卫。提交：`feat(ui): 统一 24 网格图标规范并精修应用与语义图标`。更新 `docs/14` 同批提交。

---

## Task 9: C5 多预警轮播、多条详情与环境提示入口

**规格章节：** Spec 第 8 节、U12 预警文案、Ruling 3。

**Files:**
- Create: `core/domain/src/main/kotlin/com/xinghou/core/domain/alerts/AlertPresentation.kt`（`AlertLabelKind`、`alertLabelKind`、`alertLabelText`、`alertMetaParts` 纯函数）
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/home/WeatherAlertCard.kt`（重写卡片与新增 `AlertCarousel`、重写 `AlertDetailSheet` 列表分组与 BringIntoView）
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt`（用统一 overlay state 管理 Sheet，删除 `firstAlert` 与 `selectedAlert` 单条模式，接入活跃轮播/纯环境提示入口；Sheet 打开时暂停背景；保持 Task 7 的 `sharedColors` provider 不被覆盖）
- Test:
  - Create `core/domain/src/test/kotlin/com/xinghou/core/domain/alerts/AlertPresentationTest.kt`
  - Create `feature/weather/src/test/kotlin/com/xinghou/feature/weather/HomeOverlayStateTest.kt`（或把纯 overlay reducer 放 domain 测，省 feature 测试配置：推荐纯函数 `resolveAlertInitialIndex(allAlerts: List<WeatherAlert>, initialId: String?): Int?` 放 `AlertPresentation.kt` 在 domain 测）
- Modify: `scripts/audit_deep.py`、`scripts/audit_v10.py`（删除「仅首条/firstOrNull」「单条 AlertDetailSheet(alert =」旧断言或允许旧实现 PASS 的断言，替换为轮播/列表/persistent 过滤/第 N M 条/概率口径守卫）
- Modify: `docs/03_动态天空与主题规范.md`（第 4 节预警行从「当前仅展示首条…由 C5 落地」改为已实现轮播与分组详情规格）

**Interfaces（Produces，C12/C13 依赖）:**
- `AlertPresentation.kt`：
  ```kotlin
  enum class AlertLabelKind { WARNING, RISK, WATCH, ENVIRONMENT }
  fun alertLabelKind(alert: WeatherAlert): AlertLabelKind
  fun alertLabelText(kind: AlertLabelKind): String
  fun alertMetaParts(alert: WeatherAlert, nowMillis: Long): List<String>
  fun resolveAlertInitialIndex(allAlerts: List<WeatherAlert>, initialId: String?): Int?
  ```
  - `alertLabelKind`：`persistent` → ENVIRONMENT；否则 `kind == HazardKind.WARNING` → WARNING、`RISK` → RISK、`WATCH` → WATCH。
  - `alertMetaParts`：片段列表不含分隔符本身，UI 用 `" / "` 连接。顺序：更新时间（`HH:mm 更新`，用 `java.time.Instant` + `ZoneId.systemDefault()` + `DateTimeFormatter.ofPattern("HH:mm")`），`onsetText` 非空加入，`expiresAtMillis` 非空加入结束时间（同一天 `至 HH:mm`，跨天 `M月d日 HH:mm 结束`，格式字符串用「至」或「结束」不含「预计」禁词，若 `onsetText` 已含有效期语义避免重复可只做 expiry 段）；概率最后经 `alertProbability(alert)`（Task 2 的 ProbabilityPolicy）过滤后非空才加 `"概率 $it%"`；结果为空返回 `emptyList()`。
  - `resolveAlertInitialIndex`：`initialId == null` 时返回第一个 `persistent` 的 index（没有 persistent 则 null）；`initialId` 非空时返回第一个匹配 id 的 index，找不到则返回 null（找不到不崩、不高亮错卡）。
- `WeatherAlertCard`：
  `@Composable internal fun WeatherAlertCard(alert: WeatherAlert, nowMillis: Long, onClick: () -> Unit, modifier: Modifier = Modifier, highlighted: Boolean = false)`（若现有签名是 `(alert, onAlertClick, modifier)` 则保持参数名兼容并新增带默认值的 `nowMillis`/`highlighted`，避免漏改其他调用点，先 Grep 所有调用点同步更新）。
- `AlertCarousel`：
  `@Composable internal fun AlertCarousel(alerts: List<WeatherAlert>, nowMillis: Long, onAlertClick: (Int) -> Unit, modifier: Modifier = Modifier)`
- `AlertDetailSheet`：
  `@Composable internal fun AlertDetailSheet(alerts: List<WeatherAlert>, initialIndex: Int?, nowMillis: Long, onDismiss: () -> Unit)`（完整列表 `alerts` 包含 persistent 与非 persistent，函数内分组，禁止只传活跃列表导致详情无环境提示）。

- [ ] **Step 1: 失败测试与守卫（RED）**
1. `AlertPresentationTest`：
   - 四种组合映射标签正确（persistent=true 即使 kind=WARNING 也显示「环境提示」）；
   - `alertMetaParts` 中未校准 `probabilityPct=80, probabilityCalibrated=false` 不输出概率，改为 `true` 时输出 `"概率 80%"`；`expiresAtMillis` 非空包含结束时间且不含 U+00B7 和禁词；
   - `resolveAlertInitialIndex`：id 命中第 2 条返回 1；id 找不到返回 null；`initialId=null` 且列表 `[active, persistent]` 返回 1（指向 persistent）。
2. 静态守卫写入 `audit_deep.py` 并先跑 FAIL：
   - `HomeScreen.kt` 不含 `body.alerts.firstOrNull`（首页不再只取首条）；含 `AlertCarousel(`、`filterNot`（或 `filter { !it.persistent }`）以及持久入口分支；
   - `WeatherAlertCard.kt` 含 `internal fun AlertCarousel(`、`HorizontalPager(`、跟手偏移（`currentPageOffsetFraction`）、`BringIntoViewRequester`、`bringIntoView()`、`AlertGlyph(`、`stateDescription`、`第 ` 与 `共 `；
   - `AlertDetailSheet(` 签名接收 `alerts: List<WeatherAlert>` 与 `initialIndex: Int?`，且含 `heightFraction = 0.9`（或 0.90f）与分组标题 `"预警与风险"`、`"环境提示"`；
   - `WeatherAlertCard.kt` 与 `HomeScreen.kt` 不含「星候预警」、不含「另有」无入口文本；
   - `HomeScreen` 中 `show15DaySheet`、`selectedAdvice` 等散乱状态合并为单一 overlay 状态（本任务顺带按 C7 计划建议把 `show15DaySheet`、`selectedAdvice`、`selectedAlert` 合并为单一 `HomeOverlay` sealed interface，加纯 domain 类 `HomeOverlay` 单测互斥与 paused 派生，减少后面 Task 12/14 再加环境 Sheet 时又加第 4 个布尔——**本任务落地 `HomeOverlay` 统一状态机**，后续环境 Sheet 只需加一个分支，结构更稳）。

新建 domain `core/domain/.../alerts/HomeOverlay.kt`（或 `domain/navigation/HomeOverlay.kt`）：
```kotlin
sealed interface HomeOverlay {
    data object None : HomeOverlay
    data object FifteenDay : HomeOverlay
    data class LifeAdvice(val advice: LifeAdvice) : HomeOverlay
    data class Alerts(val initialAlertId: String?, val bodyId: String) : HomeOverlay
}
val HomeOverlay.isVisible: Boolean get() = this != HomeOverlay.None
```
（`paused = overlay != HomeOverlay.None || environmentOpen...` 本批还没有环境 Sheet，Task 12 加 `data object Environment : HomeOverlay`。）单测三种打开互斥替换与 `bodyId` 定位函数（纯函数 `bodyForOverlay(pages: List<CelestialBody>, overlay: HomeOverlay): CelestialBody` 返回对应页 body 或回退当前 body）。先写单测跑出编译 FAIL RED。

- [ ] **Step 2: 实现 `AlertPresentation`、`HomeOverlay` 与卡片**
- `WeatherAlertCard` 保留 3dp 级别色条与无卡片容器语言，顶部行加入 `AlertGlyph`（`.size(22.dp)`）+ 类型标签 + 标题（`SheetTitle`/`ItemTitle` 角色、自然换行）；meta 用 `alertMetaParts(alert, nowMillis).joinToString(" / ")` 非空才显示；正文 `alert.body` 完整换行不截断（不用 `maxLines = 1`）；`action` 非空显示；`highlighted` 时外框或左侧加 1–2dp accent 强调线（`drawBehind` 或 `border(1.dp, colors.accent, shape)`，不套多层卡）。
- 点击统一用 `xinghouClickable`，合并子语义（`.semantics(mergeDescendants = true) {}`），`stateDescription` 在 `AlertCarousel` 页容器设置 `"第 ${index + 1} 条，共 ${alerts.size} 条"`（注意 outer/inner semantics 合并后 stateDescription 可读到，测试用 uiautomator/Compose 断言验证）。
- 检查卡片 320dp 与 200% 字号：`AlertGlyph` + 标签 + 长标题同一行可能挤；把标题放第二行或让标签与图标为顶部小行、标题另起一行（更稳：第一行 `AlertGlyph` + 类型标签（左）+ 有效期短 meta（可选右）容易挤，干脆第一行 `AlertGlyph` + 类型标签左对齐，第二行标题完整换行，第三行 meta（可 2 行）、正文、行动建议，全部左对齐到同一基准线——层级清晰且 320/200 永不挤压，符合 C3 左对齐层级）。采用此四段式纵向结构。

- [ ] **Step 3: 实现 `AlertCarousel` 与 `AlertDetailSheet`**
- `AlertCarousel`：
  - `BoxWithConstraints(modifier = modifier.fillMaxWidth())`：计算 `cardWidth = (maxWidth - 52.dp).coerceIn(240.dp, maxWidth)`（外层 Home 内容宽 353dp 时 cardWidth=301dp，右侧露出剩余 `353 - 301 - 12 spacing = 40dp` 下一张卡面，peek 明显；若 Pager 宽为 `maxWidth` 且 `contentPadding = PaddingValues(horizontal = 0.dp)`，注意 Home 区块本身外层是否已加了 pagePadding——**先读 `HomePageContent` 的 LazyColumn contentPadding**！若 LazyColumn 已经统一加 `contentPadding = PaddingValues(horizontal = 20.dp)`，则 `AlertCarousel` 的可用 `maxWidth` 已是内容宽 353dp 且起始 x 已在 20dp 页边距，Pager 若 `Modifier.width(maxWidth)` 则 Pager 右边缘在 `20+353 = 373dp`，正好在内容右边界；要让 Pager viewport 延伸到屏幕右边缘露出 peek，需给 Pager 加 `Modifier.offset(x = (-pagePadding))` 加宽或简单接受卡宽在内容宽内 peek——更简单：**Pager 宽 `maxWidth + pageHorizontalPadding`**（右侧延伸 20dp 到屏幕边缘，左缘仍对齐内容左缘 20dp），卡宽取 `(maxWidth - 48.dp)`，这样首卡宽 `353-48 = 305dp`，位于 x=20..325，下一张从 x=337 开始，屏幕右边缘 x=393 还有 56dp 空间，Pager 宽到 x=373 能完整露出 36dp 下一张卡面，同时下一张 peek 也清晰可见。实现时读 LazyColumn padding 确认左缘 x 计算，并让 `FloatingDock` 底部与预警轮播无重叠；用 `androidx.compose.foundation.pager.PageSize.Fixed(cardWidth)`（import `androidx.compose.foundation.pager.PageSize`）。
  - `pageSpacing = 12.dp`、`userScrollEnabled = alerts.size > 1`、`beyondViewportPageCount = 1`、`key = { alerts[it].id }`（`HorizontalPager` 参数 key 写法 `key = { page -> alerts[page].id }`）。
  - 指示器仅 `size > 1`：居中 Row，6–7 个指示点或胶囊条，宽度/颜色随 `pagerState.currentPage + currentPageOffsetFraction` 连续插值（复用纯函数 `lerp`，motionEnabled 关闭时动画不用但 pager 跟手拖动本身直接更新视觉位置是拖动反馈，点击指示点滚动 `if(motionEnabled) animateScrollToPage else scrollToPage` 用 `rememberCoroutineScope`）。
- `AlertDetailSheet`：
  - `val active = alerts.filterNot { it.persistent }`、`val env = alerts.filter { it.persistent }`；全局 index 与分组后位置映射：构建有序展示列表 `ordered = active + env`（保持活跃在前、环境在后），若 `initialIndex` 是传入 `alerts`（原始顺序）的 index，需把原始 `alerts.getOrNull(initialIndex)?.id` 映射到 `ordered.indexOfFirst { it.id == id }`——**接口统一约定**：`initialIndex` 指传入的原始 `alerts` 参数下标（与 `resolveAlertInitialIndex` 输出一致），函数内部先取 `val targetAlertId = initialIndex?.let { alerts.getOrNull(it)?.id }`，再在 `ordered` 中找位置或按 id 匹配高亮，避免分组重排后定位错卡（这是隐藏坑，专门写纯函数 `orderedAlertIdsForDetail(alerts: List<WeatherAlert>): List<String>` 与映射单测覆盖输入顺序 `[persistentA, activeB, activeC]` 时 initialIndex=2 仍高亮 `activeC` 而非错位项）！
  - `XinghouSheet(onDismissRequest = onDismiss, heightFraction = 0.90f, fillHeight = false)`；content 内先 `XinghouSheetHeader(title = "预警提示", onClose = dismiss, closeDescription = "关闭预警提示")`，再 `Column(Modifier.fillMaxWidth().verticalScroll(scrollState).padding(horizontal = LayoutTokens.pageHorizontalPadding))` 渲染两个组；目标卡 modifier 加 `.bringIntoViewRequester(requester)` 且 `LaunchedEffect(targetAlertId) { if (targetAlertId != null) requester.bringIntoView() }`。

- [ ] **Step 4: 接入 `HomeScreen` 单一 overlay 状态**
- 定义 `var overlay by remember { mutableStateOf<HomeOverlay>(HomeOverlay.None) }`，`val paused = overlay.isVisible`（后续环境折算也进此 sealed class）。
- `onOpen15Day = { overlay = HomeOverlay.FifteenDay }`、`onAdviceClick = { overlay = HomeOverlay.LifeAdvice(it) }`、预警卡点击 `onOpenAlerts = { initialId -> overlay = HomeOverlay.Alerts(initialId, body.id) }`（`HomePageContent` 增加参数或传 `onOpenAlerts: (String?) -> Unit` 在当前 page composable lambda 中闭包捕获 `pageBody.id`，这样每个 page 回调携带自己的 `pageBody.id` 最准确）。
- Sheet 渲染区（在 Pager 外层、同受 `sharedColors` CompositionLocalProvider 包裹的位置）：
  - `when (val current = overlay)`：
    - `is HomeOverlay.FifteenDay` → `FifteenDaySheet(body = body, unit = unit, onDismiss = { overlay = HomeOverlay.None })`（body 若翻页互斥无妨；更稳用 `body` 当前选中页）；
    - `is HomeOverlay.LifeAdvice` → `LifeAdviceSheet(body = body, advice = current.advice, unit = unit, onDismiss = { overlay = HomeOverlay.None })`；
    - `is HomeOverlay.Alerts` → 从 `pages.firstOrNull { it.id == current.bodyId } ?: body` 取 alertsBody，`allAlerts = alertsBody.alerts`，`initialIndex = resolveAlertInitialIndex(allAlerts, current.initialAlertId)`，渲染 `AlertDetailSheet(alerts = allAlerts, initialIndex = initialIndex, nowMillis = nowMillis（HomeScreen 现有 nowMillis/clock 状态，若无则 remember(overlay) { System.currentTimeMillis() }）, onDismiss = { overlay = HomeOverlay.None })`；
    - `None` → 不渲染。
  - 删除所有旧 `BackHandler`（Task 2 已删）与旧 `if (show15DaySheet)` 等残块。
- 首页预警区块渲染（在 `HomePageContent` 内）：
  - `val activeAlerts = body.alerts.filterNot { it.persistent }`
  - `val persistentAlerts = body.alerts.filter { it.persistent }`
  - 当 `activeAlerts.isNotEmpty() || persistentAlerts.isNotEmpty()` 时用 `HomeSection(title = "预警提示")`（读 `HomeSection` 辅助函数签名确认参数名 title）：
    - active 非空放 `AlertCarousel(alerts = activeAlerts, nowMillis = nowMillis, onAlertClick = { idx -> onOpenAlerts(activeAlerts[idx].id) })`；若同时有 persistent，可在轮播下方加一行轻量文本入口？U06 说 persistent 不进首页轮播、只进详情环境提示组，点击轮播卡打开的详情已含环境提示组，所以**不需要**在首页额外加 persistent 入口（LESS IS MORE），点击任意活跃预警卡打开的 Sheet 就能往下看到「环境提示」组；
    - active 为空且 persistent 非空：渲染一张 `WeatherAlertCard(alert = persistentAlerts.first(), ...)` 点击 `onOpenAlerts(null)`（打开后定位首条 persistent 环境组），若 persistent 多于 1 条用户点进去可看到全部，卡片本身第一张标题显示具体环境提示。

- [ ] **Step 5: 运行测试/守卫/构建并提交**
跑 domain 测试、6 个静态守卫、`:app:assembleDebug`。确认 `audit_deep` 无残留「预警详情单条/星候预警/查看全部」错误断言。提交：`feat(alerts): 多预警横向轮播与分组多条详情`。

---

## Task 10: C9 推荐随机、搜索索引防抖、结果实时预览一致性

**规格章节：** Spec 第 9 节（除已随 Task 5 完成的缩略图并发缓存外）。

**Files:**
- Create: `core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/RecommendationSession.kt`（含 `recommendationGroupOf`）
- Delete: `core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/FeaturedDestinations.kt`（移除静态 16 ID 列表）
- Create: `core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/DestinationSearchIndex.kt`
- Modify: `core/domain/src/main/kotlin/com/xinghou/core/domain/destinations/DestinationSearch.kt`（公开 `normalize` 保留，旧 `search` 委托新索引或保持兼容包装）
- Modify: `core/domain/src/main/kotlin/com/xinghou/core/domain/repository/WeatherRepository.kt`（加带默认实现的 `computeBodyWeather`）
- Modify: `core/data/src/main/java/com/xinghou/core/data/OfflineWeatherRepository.kt`（override `computeBodyWeather`）
- Create: `feature/locations/src/main/java/com/xinghou/feature/locations/DestinationSearchState.kt`（`rememberSearchIndex`、`rememberDestinationSearchResults`、前 16 结果预览计算与分钟缓存、纯选择函数）
- Create: `feature/locations/src/main/java/com/xinghou/feature/locations/SearchPreviewPolicy.kt`（纯 Kotlin 可单测逻辑，放 feature 并加 junit 或放 domain 测纯逻辑——推荐纯选择/缓存过期判定函数放 domain `destinations/SearchPreviewPolicy.kt`，在 domain 单测，feature Composable 只负责协程调度）
- Modify: `app/src/main/java/com/xinghou/weather/XinghouContainer.kt`（添加进程级 `val recommendationSession = RecommendationSession(System.nanoTime())`）
- Modify: `app/src/main/java/com/xinghou/weather/XinghouNavHost.kt`（向 `LocationsRoute` 和 `AddLocationsRoute` 显式传 `recommendationSession = container.recommendationSession`）
- Modify: `feature/locations/src/main/java/com/xinghou/feature/locations/AddDestinationScreen.kt` 与 `ManageDestinationsScreen.kt`（Route 参数加 `recommendationSession: RecommendationSession = RecommendationSession(0L)`，接 helper，列表稳定 key/contentType，缩略图/温度卡片用预览后的 displayBody）
- Modify: `scripts/audit_deep.py`、`scripts/audit_v10.py`（移除静态 `FeaturedDestinations.Ids` 解析与 `FeaturedDestinations.order`、`DestinationSearch.search` 直接调用断言；改为断言 `RecommendationSession` 分层测试存在、静态 `Ids` 不存在、`DestinationSearchIndex` search 体无 `Regex(`/`Normalizer`、两页使用 `rememberDestinationSearchResults`、Add 页无 `LaunchedEffect`）
- Modify: `docs/08_v10_离线数据包与极简天气UI方案.md`、`docs/03_动态天空与主题规范.md`（推荐随机 16 席分层规则、搜索索引防抖与结果实时预览口径）

**Interfaces（Produces）:**
- `RecommendationSession(seed: Long)` 与 `recommendationGroupOf(body): String`（按 Spec 9.1）。
- `DestinationSearchIndex.build(bodies)` 与 `.search(query, scope = SearchScope.ALL, savedIds = emptySet(), featuredIds = emptySet()): List<SearchHit>`（按 Spec 9.2）。
- `WeatherRepository.computeBodyWeather(bodyId: String, epochMillis: Long): CelestialBody?`（默认 null；OfflineWeatherRepository 调 `bodyWithWeather`）。
- Domain `SearchPreviewPolicy.kt`：
  `fun selectCardDisplayBody(base: CelestialBody, liveSavedById: Map<String, CelestialBody>, previewsById: Map<String, Pair<Long, CelestialBody>>, currentMinuteBucket: Long, isSaved: Boolean): CelestialBody`（`previewsById` value 为 minuteBucket 与 body；isSaved 优先 liveSaved，无 preview 或过期回退 base）。以及 `fun previewTargetIds(filtered: List<CelestialBody>, limit: Int = 16): List<String>`（query 非空时前 limit 个非 saved id）。

- [ ] **Step 1: 失败单测与守卫（RED）**
1. `RecommendationSessionTest`（新建，替代旧 `FeaturedDestinationsTest` 固定 ID 测试，可删除或改写旧 `FeaturedDestinationsTest.kt` 文件名保留无妨但内容改为新类）：
   - 从合成列表构造 12 主组（含 3 个 `exo_*` 父级归为同一 exo 组）+ 30 个 `specialSpec != null` 特殊项（`specialSpec` 构造合法 `SpecialSpec`），总数 128（或构造 12 主组各 5 项 + 30 特殊）：
     - 同一 seed 同一 savedIds 连调 3 次结果完全相同；
     - `seed=1` 与 `seed=2` 的列表顺序不同；
     - 无重复、数量恰 16；未添加充足时返回结果全部 `id !in savedIds`；特殊项数量在 2..4 内（默认目标 3，允许因池约束 2–4）；12 个主组尽量覆盖（在未添加充足时 12 个非 special 主组每组恰 1 席或至少全部出现——按算法每组 1 席应每组恰好 1 个，断言 `12 个主组 IDs 全部包含在结果中`！注意 12 主席 + 3 特殊 = 15 席，第 16 席从剩余池抽，可能落在某主组使该组 2 个，仍断言 12 个主组**每个组至少出现一次**，且 special 数为 3 或在未添加池充足时精确等于 3）。
   - 把默认 4 个特定 id 放进池，断言至少存在一个 seed（测 seeds 1..20）使得推荐结果**不全部包含默认 4 项**（证明不再强制默认占席）。
   - 当 `savedIds` 包含第一推荐中的 5 项时，第二次调用保留的其余 11 项相对顺序不变（稳定性）。
2. `DestinationSearchIndexTest`：
   - 用合成 body 集合覆盖现有 `DestinationSearchTest.kt` 的全部典型查询（读取该文件全部用例，把相同输入在新 `index.search` 上跑，断言命中 body 顺序与 `DestinationSearch.search` 参考结果完全一致，覆盖父天体英文/别名/单字保护/多 token 不跨字段误中/condition 不命中/权重同分按 id 排序）；
   - 用反射或源码文本检查测试不方便，在 Python `audit_deep` 中提取 `fun search(` 到下一个 `fun ` 之间的代码块，断言不含 `Normalizer` 与 `Regex(`；
   - 性能测试：构造 128 个带 aliases/tags 的 body，索引构建后连续 1000 次查询不同关键词（含命中/未命中），记录 `System.nanoTime()` 耗时断言 `< 500ms`（Windows CI 抖动保护阈值 500ms，测试打印实际 ms）。
3. `SearchPreviewPolicyTest`：saved body 始终取 `liveSavedById`；非 saved 有当前分钟 preview 取 preview；上一分钟旧 preview 过期回退 base；`previewTargetIds` 过滤掉已 saved 且最多 16 个。
4. 静态守卫改新期望先跑 FAIL（旧代码固定 `FeaturedDestinations.Ids`、两页直接 `DestinationSearch.search` 必 FAIL）。

- [ ] **Step 2: 实现 `RecommendationSession` 与 `DestinationSearchIndex`**
- `RecommendationSession` 注意 `body.specialSpec != null` 判断真实 30 个特殊项都非空（先用 Python 或读 `CatalogAssetLoader` 确认 special JSON 的 `specialSpec` 字段是否解析进 model；若 loader 对特殊项设置了 `specialSpec`，Grep/测试验证；若某些特殊项 `specialSpec == null` 如普通卫星 Titan/Io/Enceladus/WASP-76b/55Cnc e 也在 special JSON 但靠 `forecastKind != "NORMAL"` 或 `bodyType` 识别，**需核实**：先读 `CatalogAssetLoader.kt` 或 `SpecialSpec` 填充代码确认特殊 30 项的判定标志，选一个能精确区分 30 special 与 98 base 的字段——最稳妥判据：`body.category == "special"` 或 `body.tags.contains("特殊天体")`？必须读 loader 代码确认，不能猜！实施者第一步先 Grep `catalog_special` 与 `specialSpec =` 读取 loader 填充逻辑，必要时定义公共常量集合 `SPECIAL_ID_SET` 由脚本目录生成或 `body.id !in baseIds` 不可静态知 baseIds，所以找到 model 明确标志写单测读真实目录或断言合成规则。如果 loader 给所有 special JSON 项统一设置了某字段（如 `climateSpec == null` 且 `specialSpec != null` 或 `forecastKind != "NORMAL"` 中 Titan 是 DETERMINISTIC != NORMAL、Titan special 也有 specialSpec），核实 30 项全部满足同一条件，并把该条件写成 `recommendationGroupOf` 且有测试对照两份 JSON bodyId 集合断言 group==special 的恰为 special 文件 30 个 id。可用 domain 测试读相对路径 `../data/src/main/assets/offline/catalog_special_v11.json`？Domain 测试工作目录通常是 `core/domain`，用 `File("../data/src/main/assets/offline/catalog_special_v11.json")` 读 raw JSON 提取 `"bodyId"` 正则集合（测试代码允许正则），再构造带相应标志的 bodies 或直接测试 `recommendationGroupOf` 用真 loader 不可（loader 在 data 模块）。在 domain 测试中解析 JSON 得到 specialIds 集合，再用简单 body stub 或反射不可设字段——直接确认 model 字段条件即可，测试用断言条件对 stub 生效；同时 Python `audit_data_depth` 或 `audit_deep` 校验生成目录分层分组 12+special 真实覆盖）。
- `DestinationSearchIndex` 严格复刻旧评分公式与 `tokens`/`normalize` 语义，构建时一次性 `normalize` 每个 doc 文本；`synonyms` 预归一化为 `(queryKey -> synonymNorm)`；`search` 中 `val expandedNorms = ...` 只算一次，内层只比较 `expandedNorms` 的字符串。
- 运行这两个新测试确认 GREEN，再改 UI。

- [ ] **Step 3: 协程搜索 helper、实时预览与仓库接口**
- `WeatherRepository.computeBodyWeather` 默认返回 null；`OfflineWeatherRepository` override 实现（注意类内部 `bodyWithWeather` 的可见性：若是 `private fun`，同类 override 可直接调用）。检查 `OfflineWeatherRepository` 初始化未完成（`bodiesFlow` 空）时返回 null 安全。
- `DestinationSearchState.kt`：
  - `rememberSearchIndex(bodies)` 用 `remember(bodies)` 构建（`bodies` 每分钟 tick 更新引用会导致 index 重建！`observeBodies()` 每分钟返回新 list 导致搜索索引每分钟重建，可接受 120 项构建仅几毫秒；为更稳用 `remember(bodies.size)` 不行因为语言/目录不变只有天气变，搜索只关心 name/alias/tag/parent 静态字段，索引可 `remember(bodies.map { it.id to it.cleanNameZh })` 成本较高，直接 `remember(bodies.size)` 并更新 SearchHit 的 body 引用时从当前 bodies map 找？不要复杂化：128 条索引构建耗时几毫秒，每分钟一次完全无感，`remember(bodies)` 足够）。
  - `rememberDestinationSearchResults`：`produceState(initialValue = emptyList(), index, query, scope, savedIds, featuredIds)`：空 query 立即 `value = emptyList()` 并 return；否则 `delay(120L)` 后 `val hits = withContext(Dispatchers.Default) { index.search(query, scope, savedIds, featuredIds) }`；回到主线程 `value = hits.map { it.body }`（注意 `hits` 中的 body 是建索引时捕获的旧 body 引用！映射时传入最新 `currentBodiesById: Map<String, CelestialBody>` 或随后用预览/live map 替换 body 显示，避免搜索命中项天气变旧）。helper 增加参数 `bodies: List<CelestialBody>` 或在 `DestinationSearchIndex.search` 返回 `SearchHit` 后由 `rememberSearchIndex` 每次构建持最新 body 即可：`remember(bodies)` 索引本身就持有最新列表 body，ok。
  - 预览协程：`LaunchedEffect(targetIds, query, minuteBucket)`（**允许**放在 `DestinationSearchState.kt` helper 内或管理页，但 `AddDestinationScreen.kt` 文件源码本身不能出现字符串 `"LaunchedEffect"`——`audit_deep` 断言检查 AddDestinationScreen 文件，所以预览协程也必须写在 helper 文件 `DestinationSearchState.kt` 内，提供 `@Composable fun rememberSearchPreviewBodies(repository: WeatherRepository, targetIds: List<String>, query: String): Map<String, Pair<Long, CelestialBody>>`，内部用 `produceState` + `Semaphore(4)` + `withContext(Dispatchers.Default)` 逐个/并发 `async` 调 `repository.computeBodyWeather`，对已有当前分钟缓存的不重复计算，结果写 `mutableStateMapOf` 或不可变 map `value = nextMap`；`query.isBlank()` 时返回 emptyMap 不计算）。Add 页和管理页只调用该 helper（helper 函数名不含禁用字符串）。
- 两页接入：推荐非搜索列表 `filtered`（管理 savedBodies 或 Add 推荐列表）用 `session.featuredIds(allBodies = bodies, savedIds = savedSet, count = 16)` 映射 `bodies` 排序（Add 页未搜索时显示 session 16 个推荐；管理页未搜索时仍显示 `savedBodies` 不变，与管理职责一致，搜索加权传入 `featuredIds` 集合）。
- 卡片显示 body：通过 `selectCardDisplayBody(base, liveById, previews, currentMinute, isSaved)` 选出的 `displayBody` 传给温度/condition 展示，但标题/副标题用稳定 `base`（两者 id 相同字段名一致）。稳定 `key`：LazyColumn `items(filtered, key = { it.id }, contentType = { "destination" })`，LazyVerticalGrid `items(filtered.size, key = { filtered[it].id }, contentType = { "destination" })`（先读 Add 页 grid `items` 调用形式改对重载）。

- [ ] **Step 4: 验证性能与回归并提交**
跑 `:core:domain:test`（确认性能测试与旧搜索测试全过）、`:core:data` 编译、`:app:assembleDebug`、6 个静态守卫。提交：`feat(data): 推荐地点会话分层随机与搜索索引防抖优化`。更新 `docs/14`。

---

## Task 11: C10 署名分组资源生成与许可 Sheet 折叠/复制

**规格章节：** Spec 第 10 节与 3 表 C10；U12 素材文案已在 Task 3 统一，本批接结构。

**Files:**
- Modify: `scripts/build_attribution.py`（输出 `[REQUIRED]/[PUBLIC]/[OTHER]`，支持 `--check`，无 U+00B7）
- Generated: `feature/settings/src/main/res/raw/attribution.txt`
- Modify: `feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt`（解析分组、必署可见、公有领域折叠展开、`SelectionContainer` 复制、折叠行 ≥48dp）
- Create: `feature/settings/src/main/java/com/xinghou/feature/settings/AttributionParser.kt`（纯 Kotlin 解析器）
- Test: Create `feature/settings/src/test/java/com/xinghou/feature/settings/AttributionParserTest.kt`
- Modify: `feature/settings/build.gradle.kts`（加 `testImplementation(libs.junit)`）
- Modify: `scripts/audit_deep.py`、`scripts/audit_v10.py`（更新设置页署名断言为分组格式、必署 9+字体、公有领域 17 或 manifest 精确一致、许可 URL/版本/修改说明与 `--check` 幂等验证；不要调用会卡慢的脚本超过合理时间）
- Modify: `docs/03_动态天空与主题规范.md`（第 5 节设置与许可 Sheet 结构更新）

**Interfaces（Produces）:**
- `attribution.txt` 严格三段头：`[REQUIRED]`、`[PUBLIC]`、`[OTHER]`。
- `AttributionParser.kt`：
  `data class AttributionGroups(val required: List<String>, val publicItems: List<String>, val other: List<String>)`
  `fun parseAttribution(text: String): AttributionGroups`（跳过空行与 `#` 注释，未识别段头容错归入 other 或忽略空段；已知段按当前 section 归类，绝不把 `[REQUIRED]` 条目丢到 public）。

- [ ] **Step 1: 解析测试与生成检查 RED**
- `AttributionParserTest`：输入包含 10 行 required、17 行 public、2 行 other 及空行，断言三组数量分别 10/17/2、CC BY URL 字符串完整保留；旧代码无该类编译失败 RED。
- Python `unittest`（加到 `scripts/tests/test_static_audits.py` 或新 `test_attribution.py`）调用 `build_attribution.py --check`：先写预期检查函数跑在旧脚本上 FAIL（旧脚本不支持 `--check`/无分组标签）。

- [ ] **Step 2: 实现生成脚本并核对 manifest 法律信息**
- 读 `core/data/src/main/assets/offline/scenes/manifest.json` 前 2 个条目与 `build_scene_assets.py` 处理流程（确认是否裁切/缩放/调色/压缩，写真实修改说明）以及字体 OFL 文件路径（`core/designsystem` 或 app assets/res 下找 OFL.txt 位置，断言文件存在，文案写「随包附 SIL Open Font License 1.1 许可证」）。
- 按 manifest 每条 `source.license` 分类：
  - 许可证字符串含 `"CC BY"`（且非公有领域 CC0）→ 进必署；核对条数是否为 9，若不是 9 先停下来审计为什么与旧审计 9 不一致（可能某个是 CC BY-SA 或 CC BY 4.0 不同写法），将真实分类写清楚，但当前审计基线 `audit_deep` 已说 9 条 CC BY、17 条公有领域，预期正好 9 和 17。每条生成文本如：
    `earth_everest（Vyacheslav Argenberg，CC BY 4.0）：已裁切、缩放与压缩；许可 https://creativecommons.org/licenses/by/4.0/`
    （注意括号与标点用中文逗号/冒号，无 U+00B7；credit 字段若包含 URL 或多余前缀只取作者名部分需核对原始 `credit` 字段，不要破坏作者署名要求）。
  - 许可证为 public domain / CC0 / NASA 等公有领域性质且非第三方特殊限制 → `PUBLIC`，保留机构/作者与来源说明（17 条明细一条不丢，行内可附来源主页 URL 若 manifest 有 `sourceUrl`）。
  - 其他气候/基础资料汇总行 → `OTHER`（保留现有 attribution.txt 中正确的基础资料行，去掉重复行与「离线/推演」等技术句，先读现有 29 行确认保留哪些汇总事实，且不重新加入 Open-Meteo 联网署名因当前完全离线）。
- 支持 `--check`：比较生成字符串与磁盘 `attribution.txt` 完全一致，不一致打印 diff 摘要并 exit 1。运行生成，再跑 `--check` 确认通过。

- [ ] **Step 3: 许可 Sheet UI**
- 设置主页面保持批次 D 的简洁行：分组标题「场景素材与许可」、行标签「素材与许可」、右侧值「查看署名与许可」。
- 独立许可 Sheet 内：
  - 必署组标题（如「必署来源」）下渲染 `groups.required`（含 9 CC BY + 1 字体）每行用 `XinghouText` 角色 `Condition`/`Note`（角色允许字号与 2+ 行），`maxLines` 不设 1 行截断（设 `Int.MAX_VALUE` 或省略 maxLines 默认无限，URL 很长时允许中间换行——Compose Text 默认可在任意字符边界换行 URL，不会横向溢出）；
  - `SelectionContainer` 包必署与公有领域文本列表；
  - `other` 作为「资料来源汇总」段放必署后或前（LESS IS MORE 顺序：必署 10 条 → 折叠公有领域 → 其他来源汇总 ≤3 行，页面底距由壳提供）；
  - 折叠行 `Row(Modifier.fillMaxWidth().heightIn(min = LayoutTokens.touchTargetMin).xinghouClickable { expanded = !expanded })`，左文字 `展开完整素材署名（17 项）`（数量用 `groups.publicItems.size` 动态拼）与右侧旋转箭头；`expanded` 时用 `Column` 显示 `groups.publicItems`（直接 `if (expanded)` 渲染，C7 批再加过渡包装，不要现在引入 raw `AnimatedVisibility` 导致后续重复改；本批静态展开已可交互，C7 再统一包动画）。
  - 确保设置页 `audit_v10`/`audit_deep` 对主页面 `InfoRow` 数量限制仍通过（主页面不铺 27 行，行数不变）。

- [ ] **Step 4: 测试/守卫/构建并提交**
跑 `:feature:settings:testDebugUnitTest`、Python unittest、静态守卫与 `:app:assembleDebug`。提交：`feat(settings): 生成合规分组署名资源并收口许可折叠展示`。更新 `docs/14`。

---

## Task 12: C11 环境折算模块（数据、来源、纯函数、首页入口与 Sheet）

**规格章节：** Spec 第 11 节全文；用户全局约束「数字输入只有纯输入、无 ± 按钮」。

**Files:**
- Create: `data/reference/environment_fields_v1.json`（带来源 URL 与轨道计算参数的事实表）
- Create/Modify: `scripts/build_environment_fields.py`（计算/校验并输出可合并进目录的环境字段，支持 `--check` 或提供生成函数供 catalog 脚本调用）
- Modify: `scripts/build_catalog_v10.py`、`scripts/build_special_catalog.py`（把环境字段按 body/parent 写入生成目录 JSON；不能只改生成后的 JSON）
- Modify: `scripts/build_sources_manifest.py` 或环境脚本导出登记（保证新增 NASA/文献 URL 写入 `data/sources_manifest.csv` 且不破坏现有校验，遵循项目 CSV 格式与去重规则；先读 `build_sources_manifest.py` 决定正确生成路径）
- Generated: `core/data/src/main/assets/offline/catalog_v10.json`、`catalog_special_v11.json`（由脚本重生成，核对除新增字段外无意外漂移）
- Modify: `core/data/src/main/java/com/xinghou/core/data/CatalogDto.kt`（BodyDto 加 6 个可空字段默认值 null）
- Modify: `core/data/src/main/java/com/xinghou/core/data/CatalogAssetLoader.kt`（映射新 DTO 字段到 model）
- Modify: `core/model/src/main/kotlin/com/xinghou/core/model/CelestialBody.kt`（CelestialBody 末尾加 6 个可空字段，默认 null；TemperatureFormatter 增加支持 `Double? K, Int C` 的通用重载如需要）
- Create: `core/domain/src/main/java/com/xinghou/core/domain/env/EnvironmentConverter.kt`（Kotlin 源码路径按 domain 模块现有 src/main/kotlin 还是 src/main/java？前面读路径是 `core/domain/src/main/kotlin/...`，**统一放 `src/main/kotlin/com/xinghou/core/domain/env/EnvironmentConverter.kt`**）
- Create: `core/domain/src/main/kotlin/com/xinghou/core/domain/env/EnvironmentSnapshot.kt`（或直接同文件视图快照构建）
- Create: `feature/weather/src/main/java/com/xinghou/feature/weather/sheet/EnvironmentSheet.kt`
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/home/InstrumentGrid.kt`（或在 `HomeScreen` 观测区块下方加入口，不改四仪表内部结构；放 `HomeScreen.kt` 的观测 HomeSection 内容 Column 中 InstrumentGrid 下方最干净，不用改 InstrumentGrid）
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt`（HomeOverlay 增加 `data object Environment`，观测区末尾加入口，Sheet 分支渲染并纳入 paused）
- Modify: `feature/locations`/`CatalogDto` 其他 DTO 测试同步（`audit_v10` 的 `BodyDto` 必填/识别断言；`audit_data_depth.py` 数据深度校验若对 JSON 新字段敏感检查并适配）
- Test:
  - Create `core/domain/src/test/kotlin/com/xinghou/core/domain/env/EnvironmentConverterTest.kt`
  - Create `scripts/tests/test_environment_fields.py`（校验 JSON 每条非空字段 sourceUrl 非空且 https、生成值与重算一致、来源已进 `sources_manifest.csv`）
- Modify: `scripts/audit_deep.py`（加 C11 守卫：纯函数测试文件存在、Sheet 用 `XinghouSheet` 与标题「环境折算」、入口热区 48dp、含「通信时延」不含「通信延迟」、无 `±` 按钮、主界面无禁词）
- Modify: `docs/01_行星温度与气候建模规格.md`（或新模型字段说明节）、`docs/10_v10_工程架构与骨架说明.md`、`docs/03_动态天空与主题规范.md`（观测区与环境折算 Sheet 规格）

**Interfaces（Produces）:**
- Model 新字段名严格为：
  `surfaceGravityMps2: Double?`、`solarDayHours: Double?`、`siderealRotationHours: Double?`、`distanceLy: Double?`、`commDelayOneWaySecondsMin: Double?`、`commDelayOneWaySecondsMax: Double?`（全部 `= null` 默认）。
- `EnvironmentConverter`（纯 Kotlin）按 Spec 11.2 签名：
  - `celsiusToKelvin(c: Double): Double`、`celsiusToFahrenheit(c: Double): Double`、`fahrenheitToCelsius(f: Double): Double`、`formatConvertedTemperatureC(celsius: Double, unit: TemperatureUnit): String`（内部走 `TemperatureFormatter.formatKelvin(celsius + 273.15, unit)` 以复用科学计数）；
  - `hpaToKpa(hpa: Double): Double`、`hpaToBar(hpa: Double): Double`、`hpaToAtm(hpa: Double): Double`；
  - `gravityRatio(localGravity: Double): Double`、`equivalentWeightKg(earthMassKg: Double, localGravity: Double): Double?`（非有限或负值/重力<=0 返回 null）；
  - `earthDayToLocalDays(earthDays: Double, solarDayHours: Double): Double?`（solarDay<=0 或非有限返回 null）；
  - `formatDurationRange(secondsMin: Double?, secondsMax: Double?): String?`（自动单位秒/分钟/小时/年，区间排序、单位一致合并，非法负值/NaN 返回 null；光年尺度如 Sgr A* 秒数 ~8.4e11 秒对应 2.67 万年，格式化 `"约 2.67 万年"` 类短句）；
  - `parsePositiveDecimal(input: String): Double?`（trim 后 `toDoubleOrNull()`，`isFinite() && it >= 0.0` 且 `<= 1e12` 返回，空串返回 null）。
- 视图快照纯函数：`fun buildEnvironmentGroups(body: CelestialBody): List<EnvironmentGroup>`（data class `EnvironmentGroup(title: String, rows: List<Pair<String, String>>)`，四组顺序固定，组内所有行空则整组省略；本函数负责把 body 的真实字段转成展示行字符串，方便测试 Mars/Moon/黑洞隐藏规则，输入自定义换算由 Sheet 用 Converter 单独渲染动态行）。

- [ ] **Step 1: 失败测试与守卫（RED）**
1. `EnvironmentConverterTest`：
   - `celsiusToKelvin(0.0) == 273.15`、`celsiusToFahrenheit(100.0) == 212.0`；
   - `hpaToAtm(1013.25)` 约为 1.0（误差 1e-9），`hpaToKpa(1013.25) ≈ 101.325`；
   - 火星重力 `3.721` 时 `gravityRatio ≈ 0.379`（或在 0.37..0.39），60kg 等效约 22.8kg；
   - 非法体重 `-5`、`NaN` 返回 null；
   - `formatDurationRange(180.0, 1320.0)` 输出分钟区间且包含「3」与「22」与「分钟」（180s=3min,1320s=22min），往返函数（`formatDurationRange(min*2, max*2)`）为 6–44 分钟；
   - `parsePositiveDecimal("60.5") == 60.5`、空串与 `"abc"` 返回 null。
2. `buildEnvironmentGroups` 测试：
   - 火星 body（有重力、太阳日 24.6597h、通信 180..1320 秒）生成四组且组名含「温度与气压」「重力与重量」「时间」「通信时延」，不出现「通信延迟」字样与 U+00B7；
   - 黑洞 body（重力/太阳日/时延全 null，气压 null）只生成「温度与气压」组（或若温度总有则只该组），重力组与时间组完全隐藏；
   - Titan 太阳日 `15.945 * 24` 显示约 15.95 地球日或对应小时。
3. Python `test_environment_fields.py` 在数据生成前运行 FAIL（JSON/字段尚不存在）。先记录 RED 输出再实现。

- [ ] **Step 2: 数据源、生成脚本与来源登记**
- 先检查 `data/raw/nasa_factsheets/` 是否存在及文件名列表（Glob）。使用已存在的本地 NASA HTML 与官方 NASA Fact Sheet URL 作来源；无法从本地快照直接解析的常数，用已有 `data/processed/planets_reference.json` 的 `solar_day_hours`/`sidereal` 字段和 NASA Fact Sheet 公开重力表（URL 明确）整理成 `data/reference/environment_fields_v1.json`。每条记录结构明确含 `"id"` 或 `"parentBodyId"`、`"fields"` 对象、`"sourceUrls": [...]`。
- 行星日长/重力按 `parentBodyId` 映射到该天体全部地表点位（地球珠峰/深海/城镇用地球重力与太阳日、气态巨行星重力注明 1 bar 层等效重力（如木星 24.79 m/s²、土星 10.44 等 NASA 值），太阳黑子/核心重力可用太阳表面重力或不填——不确定层级的点位宁可只对光球填，核心重力若不准确则保持 null 隐藏）。物理常数不要随手估：直接用 NASA Fact Sheet 标准值（Mercury 3.7、Venus 8.87、Earth 9.80665（标准重力）或 9.8、Moon 1.62、Mars 3.71、Jupiter 24.79、Saturn 10.44、Uranus 8.69、Neptune 11.0、Pluto 0.62、Sun 274.0，单位 m/s²，全部对应 NASA factsheet gravity 列并在脚本中注明）。
- 太阳日小时：Earth 24.0（太阳日 24h；`planets_reference.json` 的 24.0 核对）、Mars 24.6597、Moon 708.73、Mercury 4222.6（NASA solar day 175.94 天 × 24 = 4222.6h）、Venus 2802.0（116.75 天 × 24 = 2802h，核对 fact sheet）、Jupiter/Saturn/Uranus/Neptune 太阳日约等于自转周期或 NASA 值（若 gas giant 无明确太阳日而用自转周期，填 `siderealRotationHours` 而不是冒充太阳日，时间组标签写「自转周期」而非「太阳日」——区分字段名很重要）。Pluto 太阳日 `6.387*24` 天核对 fact sheet。
- 特殊目录中卫星（Titan、Io、Enceladus、Triton、Europa、Ceres）潮汐锁定：`solarDayHours` 等于各自公转周期小时（Titan 382.68h、Io 42.456h、Enceladus 32.89h、Europa 85.2h、Triton 141.24h 等需以可核验事实来源填写），`siderealRotationHours` 同步；其他系外行星周期如 KELT-9b、WASP-76b、55 Cnc e 若潮汐锁定日长=公转周期有来源也可填，无来源留 null。
- 通信时延：火星 min 180s max 1320s（NASA 3–22 分钟 URL）；其他行星用轨道几何上下界由脚本计算秒数范围并在事实 JSON 存半长轴/偏心率参数及 NASA 来源 URL（UI 组说明行注明「按轨道距离范围」）；月球用近/远地点距离算秒数范围；特殊天体有 `distanceLy`（Sgr A* 26670 ly、T CrB 3000 ly、M87* 约 5350 万光年（需来源链接）等，**凡找不到可核验精确距离链接的对象保持 `distanceLy = null`**，宁可少显示也不编造光年数）才计算光速单程秒数 `ly * 31557600.0`（1 儒略年秒数 = 365.25×86400 = 31,557,600 秒）。
- `build_catalog_v10.py`、`build_special_catalog.py` 调用统一读取 `data/reference/environment_fields_v1.json` 合并进每个 body 输出，执行生成脚本更新两份 catalog JSON，并对比 `git diff --stat` 确认除新增字段外其余字段未因脚本版本漂移大幅重写（若脚本本身非幂等会改无关字段，先查脚本是否有幂等 `--check` 或只写新字段到已生成 JSON 的更新函数但函数仍放在生成脚本内——规则是「不能只改 JSON 不改生成脚本」，可以在生成脚本中提供 `apply_environment_fields(data)` 并在主流程调用，同时运行主流程后只 stage 相关 JSON 变化；若主流程带来大量历史无关变化，用 `git diff` 审计确认均为确定性重算或改为幂等合并函数直接对现有 JSON 做确定性 merge 并保持主入口一致）。
- 更新 `data/sources_manifest.csv`：读现有表头列，用 Python `csv` 模块追加不重复的 URL 行（字段格式与现有 `source_id,url,...` 完全对齐；若有生成脚本 `build_sources_manifest.py` 从某源列表生成，把新 URL 加入源列表再跑该脚本，保持单一来源原则）。

- [ ] **Step 3: DTO/Model 映射与纯转换器**
- 实现字段与 `EnvironmentConverter`，跑 Step 1 测试转 GREEN。检查 `audit_v10` 的 DTO 必填字段断言（14 个必填字段不含新可选字段，应保持通过），若 DTO `ignoreUnknownKeys` 或字段识别测试解析 JSON 键白名单需把 6 个新键加入允许列表（该测试本意防 JSON 键未被 DTO 识别，加入 DTO 后即应自动识别）。

- [ ] **Step 4: `EnvironmentSheet` 与入口接入**
- `HomeOverlay` 加 `data object Environment`（放在定义 HomeOverlay 的文件中并同步更新 `HomeOverlayTest` 覆盖互斥）；`HomeScreen` 的 `paused` 自动因 `overlay.isVisible` 生效；`overlay` when 分支补 `HomeOverlay.Environment -> EnvironmentSheet(body = body, unit = unit, onDismiss = { overlay = HomeOverlay.None })`。
- 在 `HomePageContent` 的观测区块 `HomeSection(title = "观测")` 内 `InstrumentGrid(...)` 后加 4dp/8dp 间距与入口 Row：`Modifier.fillMaxWidth().heightIn(min = LayoutTokens.touchTargetMin).xinghouClickable(onClick = { onOpenEnvironment() })`，左 `XinghouText("环境折算", role = AdaptiveTextTokens.RowLabel, color = colors.accentFunctional)`，右 `ObservatoryGlyph` 下箭头/右箭头（若 ObservatoryIcon 有 CHEVRON_RIGHT 之类先读枚举，没有合适箭头就只放文字或用下箭头，不新增 emoji）。`HomePageContent` 增加参数 `onOpenEnvironment: () -> Unit` 从外层 pager 调用传入 `{ overlay = HomeOverlay.Environment }`。
- `EnvironmentSheet`：
  - `XinghouSheet(onDismissRequest = onDismiss, heightFraction = 0.88f, fillHeight = false)`，Header 标题「环境折算」；
  - 内容 `Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = LayoutTokens.pageHorizontalPadding))`；
  - 静态组用 `buildEnvironmentGroups(body)` 渲染标题（`SectionHeader` 或角色化小标题）与行（左 label `Modifier.weight(1f)`，右 value 右对齐最多 2 行，用 `XinghouText` 角色防溢出），组间 16dp + `Hairline`；
  - 交互换算输入区：
    - 温度与气压组内：温度输入框 `temperatureInput`（`rememberSaveable(body.id) { mutableStateOf(...) }` 存 String，默认当前 °C 格式化不带后缀的数字如 `"26.5"`），标签「输入温度（°C）」，右侧/下方显示三单位结果（`"18.5°C / ..."` 禁止用斜杠分隔三个温度歧义？写成三行或两行清晰标签：`"摄氏 18.5°C"`、`"华氏 65.3°F"`、`"开尔文 291.7 K"`，三行最清晰且 200% 不挤压！直接三行「°C / °F / K」带标签）；输入为空/非法时三行结果不显示假数，显示「输入数值后换算」或隐藏结果（推荐显示「—」简短）。
    - 气压子组（仅 `body.metrics.pressureHpa != null`）输入 hPa 默认当前值字符串，结果四行 hPa/kPa/bar/atm 或两行配对（四行最稳，LESS IS MORE 但都是直接结果，保留）。
    - 重力与重量组输入地球 kg 默认 `"60"`，结果显示本地等效称重 kg 与本地重力加速度 m/s²。
  - 输入框使用 `BasicTextField(value = ..., onValueChange = { new -> if (new.matches(Regex("^\\d*(\\.\\d{0,2})?$")) && new.length <= 12) state = new })`（允许小数点输入过程 `"12."`，用正则 `^\\d*(\\.\\d*)?$` 不限制 2 位以免体验别扭），`keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)`，`textStyle = XinghouTypeScale.Body.copy(color = colors.inkPrimary)`，`modifier = Modifier.heightIn(min = LayoutTokens.touchTargetMin).fillMaxWidth()` 配底部 1dp 下划线 `drawBehind`（不加圆角卡框堆叠），`singleLine = true`。注意 BasicTextField 高度 48dp 内文字垂直居中可用外层 Row/Box `contentAlignment = Alignment.CenterStart`。
  - 所有用户输入仅存 `rememberSaveable`（配置变化保留、退出页面销毁不持久化），不访问网络、不存 SharedPreferences。文案全部扫描无禁词、无 U+00B7。

- [ ] **Step 5: 运行全量相关验证并提交**
跑 Python 环境字段测试、`audit_v10.py`、`audit_deep.py`、`audit_data_depth.py --strict`、`audit_v10` 的 DTO 检查、domain 测试与 `:app:assembleDebug`。若 `backtest_offline` 或报告 `schema` 与 catalog 哈希绑定检查（`audit_v10` 离线回测报告结论一致）因目录新增字段失败，先按 systematic-debugging 看脚本哈希范围是否只哈希气候输入；必要时重新运行 `backtest_offline.py` 生成报告并核对数值未变。提交：`feat(env): 新增环境折算模块与天体物理字段来源登记`。更新 `docs/14`。

---

## Task 13: C12 概率文献核验、特殊天体校准与回测 schema 1.2

**规格章节：** Spec 第 12 节全文。分两阶段执行（先只读文献调研子代理，再 implementer 子代理实施），严格先证据后数值。

### 阶段 A：文献调研（主会话派只读 general-purpose 调研子代理，不写业务代码）
- [ ] 用 WebSearch/WebFetch（通过 ToolSearch 加载）或 curl 真实 UA 核验一手来源，输出文件 `docs/superpowers/specs/2026-12-25-c12-evidence-notes.md`，包含：每条论断的原文数值、上下文口径、精确 URL/DOI、HTTP 验证结果与访问日期。
- [ ] 必覆盖：Sgr A* 近红外耀发频率范围与单次持续时间、M87* 磁场跨年变化时间尺度、SGR 1806-20 巨耀发与 SGR J1935+2154 3.24s 自转/FRB 200428、T CrB（约 80 年）与 RS Oph（约 15 年）不规则再发、SS 433 13.08d 轨道与 162.4d 进动、V404 Cyg 6.47d 轨道、Cyg X-1 5.6d 轨道、Io 1.769d、Titan 15.945d 太阳日、KELT-9b 1.481d 轨道、火星全球尘暴平均 3 火星年与 6–8 年间隔口径。
- [ ] 只允许把有明确文献发生率的对象标为可校准 Poisson；其他一律 WATCH/null。若 Sgr A* 文献给的是范围（如 1–2 次/天或每分钟等），记录来源原文上下限与 Poisson 中点用法；若找不到可核验明确日发生率，Sgr A* 也宁可 WATCH 不显示概率（数据诚实优先，绝不硬凑概率值）。
- [ ] 调研笔记自审链接无编造、URL 格式完整，提交单独 docs commit（可由主会话提交该调研文档，随后实施 C12 代码批引用其精确数值）。

### 阶段 B：代码、生成脚本与回测（implementer 子代理）

**Files:**
- Modify: `core/model/src/main/kotlin/com/xinghou/core/model/CelestialBody.kt`（`SpecialSpec` 末尾加 `val eventRate: EventRateSpec? = null`、`val periodKind: String = "NONE"`；新增 `data class EventRateSpec(...)`；若需要区分进动/轨道周期追加 `precessionPeriodHours: Double? = null`，`orbitPeriodHours: Double? = null` 可选字段，默认 null 不破坏现有构造）
- Modify: `core/data/src/main/java/com/xinghou/core/data/CatalogDto.kt`（SpecialSpec DTO 对应可选字段与 eventRate DTO；先读 SpecialSpecDto 实际定义位置再改）
- Modify: `core/data/src/main/java/com/xinghou/core/data/CatalogAssetLoader.kt`（映射新可选字段）
- Modify: `scripts/build_special_catalog.py`（写入修正后的真实 `periodHours`、`periodKind`、进动/轨道字段、调整后的 `swingK`/`probability` 配置与 `eventRate`（含来源 URL 与 calibrated 标志）；保证重跑脚本与生成 JSON 一致）
- Generated: `core/data/src/main/assets/offline/catalog_special_v11.json`
- Modify: `core/domain/src/main/kotlin/com/xinghou/core/domain/climate/SpecialWeatherEngine.kt`（Profile 支持 EventRateSpec、WATCH 去正弦概率与无依据大温度振荡、period 校准、ForecastDay/HourlyPoint 的 `probability` 与 `probabilityCalibrated` 赋值）
- Create: `core/domain/src/main/kotlin/com/xinghou/core/domain/climate/HazardProbability.kt`
- Test: Create `core/domain/src/test/kotlin/com/xinghou/core/domain/climate/HazardProbabilityTest.kt`，Modify `SpecialWeatherEngineTest.kt`（扩展校准与周期断言）
- Modify: `scripts/backtest_offline.py`（schema 1.2、special_cases 周期与概率校准回测、从 catalog JSON 读取实际值比对）
- Generated: `data/processed/climate_backtest_report.json`（由脚本生成）
- Modify: `scripts/audit_v10.py`（schema `"1.2"`、cases 不再死卡 `== 7` 而是验证基础 7 项仍在且 `special_cases` 全 PASS、来源 URL 检查）、`scripts/audit_deep.py`（概率校准守卫：WATCH 全 null、profile `referenceUrl` 非空当 calibrated=true、禁止残留 `probabilityBase + wave` 未校准正弦公式进入输出、DTO/目录字段齐全）
- Modify: `docs/01_行星温度与气候建模规格.md`、`docs/04_v06_气候模型与回测报告.md`（更新概率口径、周期表、回测新结果与来源链接，删过时「任意正弦」描述或标历史已修）
- Modify: `feature/weather` 概率显示复核（Task 2/6 已统一经 `forecastProbability` 过滤 `probabilityCalibrated`，本批确认 U10 详情文案对特殊校准对象显示「24 小时活动概率 X%」，其他位置不自动冒出未校准数字）

**Interfaces（Produces）:**
- `EventRateSpec(mode: String, ratePerDayMin: Double? = null, ratePerDayMax: Double? = null, referenceUrl: String, calibrated: Boolean = false)`（可放在 core/model 与 `SpecialSpec` 同文件）。
- `HazardProbability.kt`：
  `fun poissonAtLeastOnce(ratePerDay: Double, windowHours: Double): Double?`
  `fun probabilityWindow(spec: EventRateSpec?, hours: Double): Int?`（按 Spec 12.2 校验 `mode == "POISSON"`、`calibrated`、URL 非空、速率区间有效；`hours` 由调用方传 24.0 给日预测）。

- [ ] **Step 1: 先写失败单测与回测期望（RED）**
1. `HazardProbabilityTest`：
   - `poissonAtLeastOnce(1.0, 24.0)` ≈ `1 - e^-1`（0.63212，误差 1e-4）；`probabilityWindow` 在该速率下返回 63；
   - `probabilityWindow` 同速率下 `hours=12` 返回结果 < `hours=24` 结果且单调不减；`hours=0.0` 返回 0；负速率/负小时/NaN 返回 null；
   - `calibrated=false`、`mode="WATCH"`、空 URL、`rateMin=null` 均返回 null。
2. `SpecialWeatherEngineTest` 新增：
   - 遍历全部 30 个特殊 Profile（通过目录或 Profile 构造入口）生成 24h 与 15 日，断言：所有 `ForecastDay.probability != null` 的点必有 `probabilityCalibrated == true`；所有 `calibrated=false` 对象概率全为 null；
   - 若 Sgr A* 证据支持 calibrated=true，断言其 `probabilityWindow(spec, 24.0)` 非空且 15 日 `probabilityCalibrated=true`（数值等于纯函数结果而非 `probabilityBase + wave*40`）；
   - WATCH 对象（磁星、T CrB、RS Oph、M87*）不生成非空概率，也不生成「强耀发」「巨耀发警戒」「新星爆发」等概率阈值条件词（分别对应 pattern 检查条件文本合理为监测/平稳态）；
   - 周期一致性：`catalog_special_v11.json`（测试直接读文件 JSON 文本提取字段验证）中 SS 433 轨道周期与进动周期分别存在且差异约 12 倍（13.08 vs 162.4 天），`periodKind` 标明语义；V404、Titan、KELT-9b、SS 433 周期与证据表值误差在声明容差内（KELT-9b 1.481d=35.544h）；无依据 WATCH 大振幅周期温度摆动取消（检查对应 Profile swingK==0 或温差不超过声明的小幅物理范围）。
3. 运行新测试确认 RED；跑旧 `backtest_offline.py` 写 schema 断言确认 audit_v10 对新断言 FAIL。

- [ ] **Step 2: 实现校准概率与 Profile 清理，更新生成脚本**
- 按证据笔记填 `EventRateSpec` 与 `periodHours/periodKind`，重写 `probability(profile, phase)` 为：当 profile 是日窗口预测或小时预测时调用 `probabilityWindow(profile.eventRate, windowHours)`（小时点若 Profile 生成 hourly 调 `probability()` 当前签名只有 phase 无 hours，重载私有方法 `probability(profile: Profile, windowHours: Double)`：hourly 传 1.0 或小时步长，forecast15 传 24.0，DayActual 用当前窗口 24.0；返回 Int 后 `ForecastDay.probability = if (profile.eventRate?.calibrated == true) computed else null`、`probabilityCalibrated = probability != null`；不再用 `probabilityBase + wave*40`，删除 `Profile.probabilityBase` 或改为仅供迁移编译的私有未用字段并在清理时删掉，推荐直接删字段并更新所有构造点）。`probabilityBase` 参数在 `Profile` data class 与 `Profiles` map 中移除最干净，同步删所有命名实参 `probabilityBase = ...`（30 个 Profile 机械删除行尾字段）。
- `conditionFor` 对 FLARE/QUASAR/MAGNETAR 在 `prob == null` 已走「监测中」分支，保持；删除 `Pattern.NOVA` 中非 EVENT 才会进爆发分支？T CrB/RS Oph 已是 `EVENT` 固定「低态观测中」，检查其他 NOVA 对象 forecastKind 确保不用 8760h 伪周期触发「新星爆发」：把所有 NOVA pattern 统一 `forecastKind = "EVENT"` 或 `WATCH` 下返回 `"低态观测中"`（除非证据支持真实爆发窗口，当前没有），并加单测断言任意采样 100 个时间点 NOVA WATCH 永不出现「新星爆发」假警报。
- 温度曲线：`swingK` 对无物理周期依据的 WATCH 对象设为 `0.0`（或证据支持的小幅值），保留轨道/自转有依据对象的相位调制；若温度完全恒定在曲线上是一条平线，这是诚实的平稳基准而非伪波动，UI 曲线绘制已处理 span 0 防除零（核对 U10 Canvas `span.coerceAtLeast(0.0001)`）。
- 更新 `SpecialSpec` DTO 与 loader 映射，运行 `build_special_catalog.py` 重生成 `catalog_special_v11.json`。核对 30 个条目数量不变、ID 不变、文案禁词无新增、来源链接登记进 `data/sources_manifest.csv`（沿用 Task 12 的来源登记生成路径，去重追加）。

- [ ] **Step 3: 扩展 `backtest_offline.py` 与报告**
- 阅读现有脚本结构（schema_version、7 个 cases、报告写入与结论一致性校验），最小侵入加：
  - `schema_version = "1.2"`；
  - 从 `core/data/src/main/assets/offline/catalog_special_v11.json` 读取特殊条目的 `specialSpec`（周期、periodKind、eventRate）或生成 Profile 对应字段，新增 `special_cases` 列表（每项含 `id`, `kind`, `passed`, `expected`, `actual`, `sourceUrl`）：周期核对（Io、Cyg X-1、SS433 轨道+进动、V404、Titan、KELT-9b 等至少有 8 项可自动复算）+ 概率回测（对每个特殊条目计算 `probabilityWindow` 等价公式 Python 版：WATCH 必须 null，POISSON 结果在 0..100 且随窗口单调递增）+ 火星尘暴年周期换算区间检查。
  - 脚本 exit code 在任何 case failed 时非零；控制台输出总数/通过/失败；更新 `data/processed/climate_backtest_report.json` 与 `docs/04` 对应结果摘要表（数字由脚本实际输出抄入，不手写编造耗时）。
- 更新 `audit_v10.py` 回测报告断言与 `audit_deep` 校准静态守卫，运行回测脚本与全部 6 个静态守卫、domain 测试、`assembleDebug` 全绿。

- [ ] **Step 4: 提交**
提交代码与证据笔记更新（若证据笔记未单独提交则一起），commit：`feat(model): 校准特殊天体概率与周期并扩展回测报告`。更新 `docs/14` 状态。

---

## Task 14: C7 动效系统全应用补齐（含 U15）、U19 图标循环与死代码清理

**规格章节：** Spec 第 7.2、13、14.1 节；裁决 Ruling 5、7、8、9。

**Files（主要清单，实施者先 Grep 确认现有调用再精准修改）:**
- Modify: `core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/tokens/MotionTokens.kt`
- Create: `core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/Motion.kt`
- Create: `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/GlyphMotion.kt`
- Modify: `core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/XinghouTheme.kt`（Material colorScheme primary/onPrimary 已经跟随 colors，无需重复改；如需 CompositionLocal 提供 motion 保持）
- Modify: `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/XinghouSheet.kt`（裸 `MotionTokens` 常量由新 token 兼容值直接生效，关闭动画时长/弹簧更新到 Transition token；`dismiss` 状态机已在前置修好，本批核对 motionEnabled 切换时 LaunchedEffect key 包含 motionEnabled 会重启关闭动画并调用 onDismissRequest 一次：加一个 `dismissNotified` flag 防重启重复通知——**重要边界**：当前 Task 2 `LaunchedEffect(closing, motionEnabled)` 在动画进行中若 `motionEnabled` 切换会重启该协程，前一次被取消没调回调，后一次完成后调一次仍 OK，但若 `closing` 状态已因其他原因完成卸载不会重组；加 `var dismissDispatched by remember { mutableStateOf(false) }` 且回调前检查并置 true 最稳）
- Modify: `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/StateLayer.kt`、`PressScale.kt`（统一按压实现；清理双轨）
- Modify: `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/WeatherGlyph.kt`、`AdviceGlyph.kt`、`MetricGlyph.kt`（实现 `phase()` 在 draw 阶段驱动的克制循环绘制，phase 为 0 时静态完整）
- Modify: `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/instrument/InstrumentGauges.kt`（可选外圈装饰微光相位或保持仪表读数完全静止——**裁决精简**：仪表读数仪表不做相位摆动，避免视觉噪点与误读，U19 仪表相关动效由 `MetricGlyph` 小图标承担，仪表 Canvas 保持准确读数；更新 Spec 7.2 备注）
- Modify: `app/src/main/java/com/xinghou/weather/XinghouNavHost.kt`（转场使用 MotionTokens 轻量参数，pop 缩放从 0.90/0.92 改 0.96/0.98 柔和曲线；motionEnabled 已处理）
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/HomeScreen.kt`（裸 `tween`/`AnimatedVisibility`/`animateColorAsState` 换成 Motion 封装，提供 `LocalGlyphMotionPaused`，天气图标相位 offset 通过 section 或 glyph 内部默认 phaseOffset 参数？`WeatherGlyph` phase lambda 由调用方传入；为避免改遍所有调用处，`WeatherGlyph` 内部默认 phaseOffset 由 `kind.ordinal * 0.113f` 错开，Advice/Metric 可由调用方传 `phase: () -> Float`，其中内部根据 kind 的 `phaseOffset` 计算 `(phase() + offset) % 1f`——在组件内部合成 phaseOffset 更简洁：Glyph 函数体第一行 `val localPhase = { (phase() + kind.ordinal * 0.113f) % 1f }`，内部全部用 `localPhase()`！这样调用方只传统一相位源 `rememberGlyphPhaseSource(period)` 或甚至 Glyph 内部自动调用 `rememberGlyphPhaseSource`？如果 Glyph 内部默认参数写成 `phase: () -> Float = { 0f }`，普通列表 25 个图标若全部自动开循环性能与乱动大。正确做法：在展示区块（`HourlySection` 每列、`ThreeDaySection` 每行、`LifeAdviceSection` tile、`LifeAdviceSheet` 三日卡、`FifteenDaySheet` 每列、`InstrumentGrid` 标题 MetricGlyph）由区块统一创建一个相位源（**每个区块 1 个 `rememberGlyphPhaseSource` 实例**，所有列共享一个相位源 lambda 再加各自 kind/index 偏移，而不是 25 个图标各开一个 `LaunchedEffect` 帧循环！这是关键性能优化：一个区块一个协程，draw 阶段各自偏移，CPU 开销最小）。在 `WeatherGlyph` 内部合成 `kind.ordinal` 偏移，Advice/Metric 内部也可按 `icon.ordinal`/`kind.hashCode()` 合成偏移（MetricGlyph kind 是 enum 或 string 用 ordinal/hash），调用处只传 `phase = weatherPhase` 同一个 lambda 即可）。
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/home/*`（`HomeHero.kt` 相位/tilt draw 阶段读取下沉、Hero 温度单位切换数字过渡、按压热区 48dp、`ThreeDaySection`、`HourlySection`（区块 1 个 weatherPhase 源传给每个 WeatherGlyph）、`InstrumentGrid`（1 个 metricPhase 源）、`LifeAdviceSection`（1 个 advicePhase 源）、`ProcessCard` 按压/显示由 HomeSection 过渡）
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/HomeViewModel.kt`（仅在需要时不动）
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/sheet/FifteenDaySheet.kt`、`LifeAdviceSheet.kt`、`EnvironmentSheet.kt`（选中详情过渡与 Glyph phase 接入；裸显隐走封装）
- Modify: `feature/weather/src/main/java/com/xinghou/feature/weather/home/WeatherAlertCard.kt`（预警轮播切换/展开提示动效封装，probability/meta 颜色无跳变）
- Modify: `feature/locations/src/main/java/com/xinghou/feature/locations/ManageDestinationsScreen.kt`（撤销条改为底部浮层非推挤布局或平滑过渡、notice 提示过渡、列表 `animateItem` 减少动效封装、恢复默认确认从 Material `AlertDialog` 迁到 `XinghouSheet` 确认面板、搜索清除/结果切换过渡、左滑吸附动画尊重 motionEnabled、删除双震）
- Modify: `feature/locations/src/main/java/com/xinghou/feature/locations/AddDestinationScreen.kt`（已添加高亮颜色平滑过渡、上限 notice 过渡、Capsule 按压统一）
- Modify: `feature/settings/src/main/java/com/xinghou/feature/settings/SettingsScreen.kt`（单位切换文字过渡、许可折叠箭头旋转与展开过渡、去掉多余手动震动、clickable 放到垂直 padding 外侧确保 48dp 热区）
- Modify: `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/PinnedBlurHeader.kt`（返回/标题点击按压反馈与 48dp 热区）
- 死代码删除（**删除前逐一 Grep 验证零业务引用**，若有引用则保留或改调用后再删）：
  - `core/domain/src/main/kotlin/com/xinghou/core/domain/usecase/WeatherUseCases.kt`
  - `core/designsystem/src/main/java/com/xinghou/core/designsystem/component/Plate.kt`、`DataNumber.kt`、`EnvironmentChip.kt`、`DialogSystemBars.kt`、`StateLayer.kt`（若并入 xinghouClickable 后零引用）
  - `core/designsystem/src/main/java/com/xinghou/core/designsystem/theme/WeatherTheme.kt`（若零 import）
  - 未引用 token 字段（逐个 Grep 零引用才删：`LayoutTokens.cardCorner/innerCorner`、清理后的 `GlyphTokens.kt` 未用字段、`ShapeTokens`/`TypeScale`/`ComponentTokens` 死字段；MotionTokens 兼容旧名若仍有外部引用保留委托，无引用则可删并同步守卫）
- Modify: `scripts/audit_v10.py`、`scripts/audit_deep.py`（删除锁定已删死文件/死 token 的断言与 REQUIRED_FILES 项；新增 C7/U19 动效封装与减少动效守卫、图标相位源封装守卫、`HomeHero` 不在组合期裸读 `phase.value` 的守卫）；更新 `docs/10` 清单。
- Test:
  - Create `core/designsystem/src/test/kotlin/com/xinghou/core/designsystem/theme/MotionPolicyTest.kt`（测 `motionSpec(false, ...)` 返回 snap 行为或类型、`LocalMotionEnabled` 默认值、图标周期常量范围 4–20 秒、静态相位函数偏移取模边界）
  - Create `core/domain/src/test/kotlin/com/xinghou/core/domain/motion/` 纯状态测试（如关闭状态 reducer 或撤销状态计时纯函数）
- Modify: `docs/03_动态天空与主题规范.md`（第 6 节动效规范写最终 MotionTokens 2.0、图标循环范围与暂停规则、减少动效行为）

**关键接口（Produces）:**
`Motion.kt`：
- `@Composable fun rememberMotionEnabled(): Boolean = LocalMotionEnabled.current`
- `fun <T> motionSpec(enabled: Boolean, active: FiniteAnimationSpec<T>): FiniteAnimationSpec<T>`
- `@Composable fun xinghouAnimateFloatAsState(targetValue: Float, animationSpec: FiniteAnimationSpec<Float> = MotionTokens.StateChange, label: String = ""): State<Float>`
- `@Composable fun xinghouAnimateColorAsState(targetValue: Color, animationSpec: FiniteAnimationSpec<Color> = tween(180), label: String = ""): State<Color>`（默认 spec 内 `tween` 允许在白名单文件 Motion.kt 内）
- `@Composable fun MotionAnimatedVisibility(visible: Boolean, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit)`（内部 motionEnabled 时 `AnimatedVisibility` + fade/expandVertically 或 fade，false 时 `if (visible) Box(modifier, content)`；由于返回 content 参数是 BoxScope，调用方原来是 `AnimatedVisibilityScope` 内容如 `Column(Modifier.align(...))` 若用 `Modifier.align` 在 BoxScope 下同样可用，迁移时检查对齐 modifier 接收类型；更简单提供与 AnimatedVisibility 相同签名子集：`content: @Composable AnimatedVisibilityScope.() -> Unit` 不能在普通 Box 中调用，所以定义自己的 `MotionVisibilityScope` 或 content 为 `@Composable () -> Unit` 最通用——用 `@Composable () -> Unit` 最简单，所有现有内部 lambda 若用了 `Modifier.align` 包一层 Box 传入 modifier，实施者逐个检查）。
- `@Composable fun Modifier.xinghouAnimateItem(): Modifier`（扩展函数需非 @Composable 读取 CompositionLocal？`Modifier` 工厂内读 `LocalMotionEnabled.current` 只能在 `@Composable` 函数中：`@Composable fun Modifier.xinghouAnimateItem(): Modifier` 合法 Kotlin，内部读 `LocalMotionEnabled.current` 返回 `if (motionEnabled) Modifier.animateItem() else Modifier`——在 LazyItemScope 内调用需要 `LazyItemScope` 接收者：`fun LazyItemScope` 组合函数：`@Composable fun LazyItemScope.xinghouAnimateItem(): Modifier = if (LocalMotionEnabled.current) Modifier.animateItem() else Modifier`，在 LazyColumn/LazyVerticalGrid item 作用域内直接写 `Modifier.xinghouAnimateItem()` 即可）。
- `GlyphMotion.kt`：
  - `val LocalGlyphMotionPaused = staticCompositionLocalOf { false }`
  - `@Composable fun rememberGlyphPhaseSource(periodMillis: Int, enabled: Boolean = true): () -> Float`（按 Spec 7.2 单协程推进 phase state，lambda 读 state；`active` false 时 lambda 返回 0f；`withFrameMillis` 每帧更新 `MutableFloatState`，只 invalidate 使用它的 Canvas draw 作用域）。

- [ ] **Step 1: 守卫与纯测试 RED**
在 `audit_deep.py` 增加：
1. 非白名单（白名单精确文件路径列表：`Motion.kt`、`XinghouSheet.kt`、`MotionTokens.kt`、`GlyphMotion.kt`）不得出现 `animateColorAsState(`、`animateFloatAsState(`、`animateDpAsState(`、`AnimatedVisibility(`、`rememberInfiniteTransition(`（对源码剥离注释后扫描；注意 `MotionAnimatedVisibility(` 中包含子串 `AnimatedVisibility(`！正则要加词边界负向后顾：`(?<![A-Za-z])AnimatedVisibility\(`，同理 `animateFloatAsState` 用 `\banimateFloatAsState\(` 但 `xinghouAnimateFloatAsState` 含 `animateFloatAsState` 且前面字符 `u` 是单词字符，`\b` 不会匹配 `u` 和 `a` 之间（两者都是 word char，无边界），所以 `\banimateFloatAsState\(` 只匹配独立函数调用，完美！在 Python 正则用 `(?<![A-Za-z0-9_])animateFloatAsState\(` 同理）。
2. `HomeHero.kt` 组合主体中不得直接以 `phase = ... phase.value` 传给子 Composable 参数导致每帧重组 Hero（检查 `HomeHero` 将 `phase` 与 `tilt` 的读取下沉方式，具体重构见 Step 3）。守卫断言 `HomeHero.kt` 不在 `@Composable` 顶层参数传值处出现 `phase = ... phase.value`（提取 `HeroScene(`/`ShaderScene(` 调用块检查不直接含 `phase.value` 于 Composable 参数，而在 graphicsLayer/draw 内读取或通过 SceneHost 传 lambda）。实现设计：`ShaderScene`/`SceneHost` 当前 `SceneState` 含 `phase: Float`（data class 不可变，每帧新 SceneState 必重组）。改法（控制重构范围）：
   - `SceneState` 增加可选 `phaseProvider: (() -> Float)? = null`？或 `HomeHero` 内对场景外层使用 `graphicsLayer` 只承载漂移/视差，而 AGSL shader 相位本来就通过 `phase` 参数画在 Canvas `drawBehind` 里：`ShaderScene` 内部绘制用的是 `Canvas`/`RuntimeShader` draw 作用域——若 `HeroScene` 参数接收 `phase: () -> Float` 或 `SceneState` 保持但 `HomeHero` 内读取 phase 在 draw 阶段传给 shader，需要改 `HeroScene` 签名。最小侵入改法：给 `HeroScene` / `SceneHost` 的 state 不变前提下，`HomeHero` 用 `val phaseState = ...` 不直接在 Column 组合层解包 `phase.value`，而是只在传给 `SceneHost` 的 `remember` lambda 参数 `phase: () -> Float` 中读取——给 `SceneHost` 增加可选参数 `phaseOverride: (() -> Float)? = null`，在 `AgslSceneRenderer`/`SceneFallback` 绘制 lambda（Canvas draw 块内）读取 `phaseOverride?.invoke() ?: state.phase`，这样相位推进只重绘 Canvas draw，不重组 HomeHero Column！`WeatherVeil` 同理加可选 `phase: (() -> Float)? = null` 在其 Canvas `drawBehind`/`drawIntoCanvas` 内读取。同时 `tilt` 已经主要进 `graphicsLayer`（检查第 147 行 `translationX = ... activeTilt.x` 在 `graphicsLayer` 块内读 `activeTilt`——第 93 行 `val activeTilt = if (sceneMotion) tilt.value else Offset.Zero` 在组合期读了 `tilt.value`！改为传 `activeTilt` 通过 lambda 或在 `graphicsLayer` 块内读 `tilt.value`：`graphicsLayer { val t = if (sceneMotion) tilt.value else Offset.Zero; translationX = ... }`，彻底删除组合期 `val activeTilt = tilt.value`）。`HomeHero` 文本颜色等不依赖逐帧 phase，只有 `SceneHost` 和 `WeatherVeil` 绘制需要相位，所以下沉后 Hero 文字树在动画期间零重组。写守卫断言 `HomeHero.kt` 不含 `val activeTilt = if (sceneMotion) tilt.value` 且 `SceneHost(` 调用传 `phaseProvider`/`phase` lambda。
3. `WeatherGlyph.kt`/`AdviceGlyph.kt`/`MetricGlyph.kt` 源码函数体读取 `phase()`（调用局部 phase 函数）且包含 `sin` 或周期运动绘制逻辑，`ObservatoryGlyph.kt` 不含 `rememberInfiniteTransition` 或循环引用。
4. 死代码文件若删除，`audit_v10` REQUIRED_FILES 同步删且新增断言「死文件不存在」（能证伪保留死代码的旧状态）。
5. `HomeScreen`/`SettingsScreen`/`Manage`/`Add` 中 `Material3 AlertDialog` 不再用于恢复默认确认（`AlertDialog` 字符串从 Manage 消失，改为 `XinghouSheet` 标题「恢复默认列表」与正文「将清空当前 N 个目的地并恢复 4 个默认目的地」）。
先跑 `audit_deep.py` 确认新守卫在旧代码 FAIL；写 `MotionPolicyTest` 编译 FAIL RED。

- [ ] **Step 2: 实现 MotionTokens 2.0、Motion.kt、GlyphMotion 与按压统一**
- 按 Spec 13.1 写 MotionTokens（注意 `androidx.compose.ui.geometry`/`IntSize`/`Color` 依赖在 designsystem 已有，旧字段名全部委托新值避免未改调用编译失败：`val Press = Feedback.press` 等，保证旧引用值合理且更新弹簧手感）。
- 写 `Motion.kt` 的 `motionSpec`、三个 animateAsState 封装（motionEnabled false 时传 `snap()`）与 `MotionAnimatedVisibility`（motionEnabled false 时 `if (visible) Box(modifier) { content() }`；true 时 `AnimatedVisibility(visible, modifier, enter = fadeIn(...)+..., exit = fadeOut(...)) { content() }` 注意 content lambda 类型一致内部包 Box）。
- `xinghouClickable` 找到定义文件（Grep `fun .*xinghouClickable` 或 `Modifier.xinghouClickable`）：读完整实现，把 `StateLayer` 跳变 scale 和 `PressScale` 两套合一到 `xinghouClickable` 内部 `Animatable(1f)` 按压动画（`collectIsPressedAsState` + `LaunchedEffect(pressed, motionEnabled)` 用 `animateTo(if (pressed) 0.97f else 1f, if (pressed) MotionTokens.Feedback.press else MotionTokens.Feedback.pressOut)`，motionEnabled false 时 `snapTo(1f)` 静态无位移，触觉只在 press 起点轻触发一次）。`StateLayer.kt` 若无其他调用删除。`PressScale.kt` 若还有外部引用改为代理到 `xinghouClickable` 或删除并迁移调用点。
- `rememberGlyphPhaseSource` 实现注意 `phaseOffset` 不需要参数（偏移在 Glyph 内部按枚举 ordinal 合成），内部 `var phase by remember { mutableFloatStateOf(0f) }`，`val activeState = rememberUpdatedState(active)`，`LaunchedEffect(active, periodMillis) { if (active) { var last = 0L; while (true) { withFrameMillis { now -> val delta = if (last == 0L) 0L else (now - last).coerceAtMost(50L); last = now; phase = (phase + delta.toFloat() / periodMillis) % 1f } } } }`，返回 `remember { { if (activeState.value) phase else 0f } }`（lambda 内读取 `phase` delegated state 属性在 Canvas draw 作用域被读取时触发 draw 订阅；若 lambda 是普通对象 invoke 且在 DrawScope 内调用，Compose snapshot 读跟踪覆盖 DrawScope 执行过程，成立）。

- [ ] **Step 3: HomeHero 相位/tilt 下沉与 Glyph phase 绘制**
- 先读 `SceneHost`、`AgslSceneRenderer`、`SceneFallback`、`WeatherVeil` 的 `phase` 传递链，给绘制末端加 `phaseProvider: (() -> Float)? = null`（命名统一 `phaseProvider`），末端在 Canvas/draw 绘制 lambda 内 `val effectivePhase = phaseProvider?.invoke() ?: state.phase` 使用。确保暂停/`STATIC` 时 `HomeHero` 的 `phaseProvider` 返回 0f（或原暂停固定值：`if (sceneQuality == SceneQuality.STATIC) 0f else ...`，暂停时相位协程停止保持当前值——规格说 STATIC 相位固定 0，暂停时继续原相位或静态当前帧，保持现有暂停语义，`!sceneMotion` 时 phase 状态不再推进且返回值固定当前 phase 或 0：`LaunchedEffect(sceneMotion)` 已有推进 phase 的 Animatable，直接传 `phaseProvider = { if (sceneQuality == SceneQuality.STATIC) 0f else phase.value }` 这个 lambda 本身在 draw 时读 `phase.value`！那么 `HomeHero` 的 `phase` Animatable 继续由现有 LaunchedEffect 更新，只要**不在组合期写 `phase.value`**而是把 `{ ... phase.value }` 传给 SceneHost/WeatherVeil 在 draw 中读，就完全不用改 SceneState 数据类！同理 `WeatherVeil` 加 `phaseProvider` 默认 null，不填则读原参数 phase）。这是最干净的方案，改动集中在 HomeHero 参数传递与 SceneHost/ShaderScene/Fallback/Veil 末端 draw 读取。
- tilt：把 `graphicsLayer` 外的 `activeTilt` 删掉，凡需要 tilt 的 `graphicsLayer` lambda 内部直接读 `val t = if (sceneMotion) tilt.value else Offset.Zero`；如果文本也有偏移在同一个 `graphicsLayer` 内处理；`SceneHost` 若通过 `SceneState.tilt` 接收 tilt，也需要给 `SceneHost` 加 `tiltProvider: (() -> Offset)? = null` 在绘制/draw layer 内读取，避免组合期解包。检查 `ShaderScene` 如何把 `state.tilt` 转成 `uTilt` uniform：AGSL `RuntimeShader` 在 draw 时 `shader.setFloatUniform(...)` 在 `Canvas` draw 阶段设置 uniform 是可行的（当前 `RuntimeShader` 在 `drawIntoCanvas`/`withTransform` 内 setUniform 然后 drawRect），把 `uTilt` 与 `uPhase` 的设置放在 draw 阶段用 provider 值即可，彻底消除每帧组合期解包。实施者必须完整读 `ShaderScene.kt` 渲染函数确认 `uPhase`/`uTilt` setUniform 执行位置再改，改后 `:core:scene:testDebugUnitTest` 全过。
- `WeatherGlyph`/`AdviceGlyph`/`MetricGlyph` 实现 Spec 7.2 phase 绘制：
  - `WeatherGlyph` 内部 `val offsetPhase = { (phase() + kind.ordinal * 0.113f) % 1f }`，按 kind 分支用 offsetPhase 做光芒旋转（`rotate(degrees = p * 360f, pivot = center)` 外圈光芒 layer）/云漂移（translate ±1.2f）/雨滴下落（`val cycle = 8f; val dy = (p * cycle) % cycle`，画雨滴时 y = baseY + dy，并用 `clipRect(left=0f, top=cloudBottom, right=24f, bottom=24f)` 裁剪确保不出画布；phase=0 时雨滴画在初始固定位置 `baseY` 且雨丝长度 2.5f 在裁剪框内完整可见——用多个雨丝槽 `i` 各自 `(baseOffset + p*cycle)%cycle` 当 phase=0 时如果某雨丝偏移恰好为 0 位置在顶部，仍在裁剪框内，看起来是正常静态雨丝，**只要裁剪框够高且初值把雨丝均匀分布在槽内初始偏移 `i * (cycle/count)`** 即可：y = top + ((i * (cycle/3f)) + p * cycle) % cycle，phase=0 时三个雨丝恰好等距分布 `i*cycle/3`，完整静态漂亮！采用这个公式）。
  - `AdviceGlyph` 内部内容包在 `translate(0f, sin(2π*p) * 0.55f)`（`withTransform { translate(0f, dy) { ... } }`）或 `scale` 1±0.015 中心变换。
  - `MetricGlyph` 内部对装饰线组轻微呼吸 `alpha = 0.85 + 0.15*sin(2π*p)` 或整体 `scale(1+0.015*sin)`，不影响尺寸与布局。
  - 在 `HourlySection`（在 LazyRow 外/内每列组合都可调用 remember 但每列一个源也可接受，最好 `HourlySection` 顶层建 `val iconPhase = rememberGlyphPhaseSource(MotionTokens.IconLoop.weatherPeriodMs, enabled = motionEnabled)` 传进每个 item 的 `WeatherGlyph(..., phase = iconPhase)`；`HourlySection` 需能读 motionEnabled `LocalMotionEnabled.current`）、`ThreeDaySection`（`weatherPhase`）、`FifteenDaySheet`（`weatherPhase` 传给各列与详情）、`LifeAdviceSection`（`advicePhase` 传给 AdviceGlyph）、`LifeAdviceSheet`（`advicePhase` 传给三日卡）、`InstrumentGrid`（`metricPhase` 传给每个 MetricGlyph）。非当前页/Sheet 暂停通过 `LocalGlyphMotionPaused`（HomeScreen 给每页 `HomePageContent` 包 `CompositionLocalProvider(LocalGlyphMotionPaused provides (pagePaused || listState.isScrollInProgress))`，其中 `listState` 是 HomePageContent 的 LazyListState，在组合期读 `listState.isScrollInProgress` 滚动时会重组 provider 一次切换 true/false，仅在滚动开始/结束翻转而非每帧，开销极小）。

- [ ] **Step 4: 页面交互过渡与减少动效清扫**
- 按 Task 描述逐个文件替换裸动画 API 为 Motion.kt 封装，修复：
  - `HomeScreen` 吸顶 `AnimatedVisibility` 改 `MotionAnimatedVisibility`（检查 modifier.align(TopCenter) 移到包装调用处 modifier 上，因为 MotionAnimatedVisibility 接收 modifier）；
  - `HomeHero` 温度单位变化：`AnimatedContent` 也属于扫描禁用词（加 `AnimatedContent(` 到扫描）→ 封装 `@Composable fun <T> MotionAnimatedContent(targetState: T, modifier: Modifier = Modifier, content: @Composable (T) -> Unit)` 在 `Motion.kt`（motionEnabled false 直接 `Box(modifier) { content(targetState) }`，true 用 `AnimatedContent` fade/slide 短 200ms），Hero 温度文字与单位切换处使用（保证 `tnum`）。
  - 撤销条：从 LazyColumn item 或布局流内改为根 `Box` 底部对齐浮层（位于底部管理底栏上方，避开底部「添加/恢复默认」按钮条，设 `Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp, start = 20.dp, end = 20.dp)`，包在 `MotionAnimatedVisibility` 内，宽度 `fillMaxWidth().widthIn(max=520.dp)`，背景 `colors.plateRaised` + 1dp hairline + 圆角 12–16dp（圆角 token 用现有 `ShapeTokens`），内有「已移除 ...」「撤销」2 行/单行布局，5 秒倒计时逻辑保留原 `LaunchedEffect(undoBody)` 延迟消失）。这样进出不推挤列表，删除后 `animateItem` 也不与撤销条互推。检查管理页 LazyColumn 原底部 padding 是否已为撤销条预留 128dp：现在改浮层后底部 padding 可恢复正常 `listBottom`（如 96–112dp），不要底部留巨大空白（C3 曾加撤销可见 128dp 分支，移除条件分支改固定合理底部 padding）。
  - 恢复默认确认：`AlertDialog` 改为 `if (showResetConfirm) XinghouSheet(onDismissRequest = { showResetConfirm = false }, heightFraction = 0.50f) { dismiss -> ... }`（`heightFraction` 范围在 XinghouSheet 内 coerce 0.45..0.96，0.50f 合法，内容自适应高度约 220dp），标题「恢复默认列表」，正文准确计算当前数量与默认 4 项（保留现有确认文案计算逻辑，例如「将清空当前 N 个目的地并恢复 4 个默认目的地」），下方两个按钮各 `Modifier.weight(1f).heightIn(min = 48.dp)`：取消（`onClick = dismiss`）与恢复默认（`onClick` 执行原恢复逻辑并调 `dismiss()`，**注意原代码可能直接 `showResetConfirm = false` 再执行 reset，改为统一调传入的 `dismiss()` 使其走退场动画**）。
  - `SettingsScreen`：`clickable`/`xinghouClickable` 修饰符顺序改为 `.clickable(...).padding(horizontal = ..., vertical = 8.dp)` 或 `Row` 外层 clickable 内层 padding，确保 `boundsInRoot` 高度 ≥48dp（Settings 行当前 `padding(vertical = 8.dp)` 若在 clickable 内会导致内容高度不足 32dp；把外层 Row 设 `heightIn(min = 48.dp)` 且 clickable 在 heightIn 上，内层文字 padding 8dp 即可）。删除多余手动 `performHapticFeedback`（`xinghouClickable` 已统一给触觉，普通开关切换可用开关 toggle 触觉一次不重复）。
  - 所有 `Modifier.animateItem()` 改 `Modifier.xinghouAnimateItem()`，并扩展扫描守卫 `animateItem(` 在非 Motion.kt 不得裸出现。

- [ ] **Step 5: 死代码删除与守卫清理**
- 对拟删的每个文件/组件名用 Grep 查全仓（排除自身文件与 build），确认零引用后再 `git rm` 或删除文件；若 `audit_v10.py`/`audit_deep.py` 字符串断言引用它们，删除对应断言并新增反向断言「这些死文件不存在」；同步 `REQUIRED_FILES` 与 `docs/10` 表格清单（docs/10 第 18 行列了一堆 Plate/DataNumber 等，清理后只列现存组件，避免文档再次过期）。
- 未用 token 字段逐个 Grep，只删确定零引用的；`TypeScale.kt` 如果整个文件零引用但 `audit_v10` 白名单列它，白名单可保留文件名不影响运行（或连文件一起删并把 `XinghouTypeScale` 来源核实清楚——`XinghouTypeScale` 在 TypeScale.kt 内！前面 agent 说 `TypeScale.kt:32,45` 部分字段未用，说明 TypeScale.kt 仍含正在使用的 `XinghouTypeScale`，**绝不删整个 TypeScale.kt**，只删其中零引用的个别属性）。

- [ ] **Step 6: 全量验证与提交**
跑：
- 全部 6 个静态守卫（含新动效正则守卫与死代码反向守卫）+ Python unittest；
- `:core:model:test`、`:core:domain:test`、`:core:scene:testDebugUnitTest`、`:core:designsystem:testDebugUnitTest`、`:feature:weather`/`settings` 测试（存在的都跑）与 `:app:assembleDebug`。
若测试或守卫失败，按 systematic-debugging 查根因，不放宽断言口径（尤其不能为绕过新动效守卫把文件加入白名单）。
更新 `docs/14` 与 `docs/10` 后提交：`feat(ui): 补齐全应用语义化动效与图标循环并清理死代码`。

---

## Task 15: 测试体系补齐、core:data 离线测试与 Compose 仪器测试

**规格章节：** Spec 第 14.2 节。

**Files:**
- Modify: `gradle/libs.versions.toml`（按需加 test-only 坐标：`androidx-test-runner`、`androidx-test-ext-junit`、`androidx-compose-ui-test-junit4`、`androidx-compose-ui-test-manifest`、`benchmark-macro-junit4`、`kotlinx-coroutines-test`）
- Modify: `core/data/build.gradle.kts`（加 junit、unitTests returnDefaultValues、unit test profileinstaller 1.3.1 force）
- Modify: `core/data/src/main/java/com/xinghou/core/data/CatalogAssetLoader.kt`（抽纯 JSON 解析函数供无 Context 单测）
- Create: `core/data/src/test/java/com/xinghou/core/data/CatalogParserTest.kt`（路径 src/test/kotlin 按模块 kotlin 插件配置，先读现有模块 src 目录结构选能编译的位置）
- Modify: `feature/weather/build.gradle.kts`、`feature/locations/build.gradle.kts`、`app/build.gradle.kts`（加相应 junit / coroutines-test testImplementation 与 androidTest 依赖、`testInstrumentationRunner`）
- Create: `feature/weather/src/test/kotlin/com/xinghou/feature/weather/HomeViewModelTest.kt`（用 `Dispatchers.setMain` + fake repository/settings 测单位切换、selectPage、状态组合）
- Create: `feature/locations/src/test/kotlin/com/xinghou/feature/locations/SearchStateReducerTest.kt`（若 C9 纯逻辑已在 domain 覆盖，则补管理删除/撤销 reducer 纯函数测试，不重复凑数）
- Create: `app/src/androidTest/java/com/xinghou/weather/XinghouUiBehaviorTest.kt`（Compose UI 行为、居中像素 bounds、热区、左滑不删与撤销、预警轮播与详情、Sheet 返回退场、减少动效）
- Create: `app/src/androidTest/java/com/xinghou/weather/XinghouPerformanceBenchmark.kt`（Macrobenchmark 冷启动与帧率测试、BaselineProfileRule，运行说明与 root 前置检测）
- Create: `scripts/verify_all.py`（统一跑静态守卫、Python unittest、离线 JVM 测试与 assembleDebug、assembleDebugAndroidTest 或保留参数跳过 androidTest 构建，汇总测试 XML 数与失败数、耗时，写 `build/verification-summary.json`，任一非零即 exit 1，绝不吞失败）
- Modify: `scripts/audit_v10.py`、`scripts/audit_deep.py`（将「未指定输入也算 PASS」或纯源码子串存在性但已无意义的假绿断言改为真实检查；本步集中审计剩余静态守卫清单）

- [ ] **Step 1: `core:data` 离线 JVM 测试先跑通（可能遇到依赖问题按 systematic-debugging 处理）**
- 给 `core:data` 加 `testImplementation(libs.junit)` 与一个最小 `CatalogParserTest`（先写失败断言测新提取纯函数），运行 `.\gradlew.bat :core:data:testDebugUnitTest --offline --no-daemon --console=plain`。
- 若报 `androidx.profileinstaller:profileinstaller:1.3.0` 无 AAR 或 Android 方法未 mock，分别用 unitTest 配置 force 1.3.1（本机缓存有 1.3.1 AAR）与 `testOptions.unitTests.isReturnDefaultValues = true` 解决；若涉及 `android.util.Log` 等，测试代码或纯函数中避免调用 Android Log（把纯解析函数设计成不调用 Log，loader 在外层包 try/catch Log），保持纯 JVM 可测。成功后扩展测试读取真实 `src/main/assets/offline/catalog_v10.json` 与 `catalog_special_v11.json` 验证：98、30、ID 唯一、环境字段可解析、DTO 与 model 映射正确、无缺失必填字段。

- [ ] **Step 2: 补 HomeViewModel 真实单测**
- 先检查本地 Gradle 缓存是否有 `kotlinx-coroutines-test`（Glob `C:\Users\DoAiN\.gradle\caches\modules-2\files-2.1\org.jetbrains.kotlinx\kotlinx-coroutines-test*`）；若无，临时去掉 `--offline` 运行一次 `:feature:weather:testDebugUnitTest` 让 Gradle 拉取 test-only `kotlinx-coroutines-test:1.9.0`（明确告知主会话这是测试库下载，不进 APK），再恢复 `--offline` 验证离线可复现。
- 阅读 `HomeViewModel.kt` 与 `SettingsRepository` 接口实现最小 fake（基于 `MutableStateFlow` 内存实现，不 mock 行为）：测试初始状态、切换温度单位循环与持久化回调、selectPage/selectBody 调用仓库、删除当前页后选中回退（与仓库协作真实行为）、生命周期 clock tick（若有）。

- [ ] **Step 3: 联网一次拉取 Android 仪器测试依赖（仅 test 配置）并编译**
- 在 `gradle/libs.versions.toml` 添加：
  - `androidx-test-runner = { group = "androidx.test", name = "runner", version = "1.6.2" }`
  - `androidx-test-ext-junit = { group = "androidx.test.ext", name = "junit", version = "1.2.1" }`
  - `androidx-compose-ui-test-junit4 = { group = "androidx.compose.ui", name = "ui-test-junit4" }`（由 BOM 管版本）
  - `androidx-compose-ui-test-manifest = { group = "androidx.compose.ui", name = "ui-test-manifest" }`
  - `benchmark-macro-junit4 = { group = "androidx.benchmark", name = "benchmark-macro-junit4", version = "1.3.1" }`
- 在 `app/build.gradle.kts` `defaultConfig` 加 `testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"`，`dependencies` 加对应 `androidTestImplementation(...)` 和 `debugImplementation(libs.androidx.compose.ui.test.manifest)`。
- 先不带 `--offline` 跑一次 `:app:assembleDebugAndroidTest` 让 AGP 解析下载测试依赖（这些依赖只在 androidTest/debug APK 测试环境使用，release app manifest 权限守卫仍检查主 Manifest 无权限）。检查下载后运行 `:app:assembleDebugAndroidTest --offline` 成功以证明后续离线可复现。若某具体版本在 Google Maven 404，查缓存/ Maven 元数据选择存在的兼容版本（如 benchmark 1.3.x 实际最新可用版本），记录最终解析版本到报告。

- [ ] **Step 4: 编写 Compose UI 行为测试（先证伪旧行为逻辑验证覆盖真实场景）**
在 `XinghouUiBehaviorTest.kt` 用 `createAndroidComposeRule<ComponentActivity>()`（或 `createComposeRule()`），测试内实现 `FakeWeatherRepository`/`FakeSettingsRepository`（实现 domain 接口，Flow 用 MutableStateFlow），构造含多预警（active 3 条 + persistent 2 条）和足够 16 日数据的合成 `CelestialBody`（**这是代码测试，不是归档截图，允许测试 fixture**），包 `XinghouTheme(motionEnabled = ...)` 渲染公开 `HomeRoute`（或分别渲染内部 public 组件如果 internal 跨模块不可见：androidTest 在 `:app` 模块看不到 `feature:weather` 的 `internal` 组件，但 `HomeRoute`、`LocationsRoute`、`AddLocationsRoute`、`SettingsRoute` 都是 `public` 顶层函数，用公开 Route 测完整链路最真实）。注意 `HomeRoute` 包含 Haze 模糊和场景 AGSL 在测试 Activity 中运行：在 API35 模拟器上真实运行应正常，若 Haze 测试环境特别慢可在测试注入 motionEnabled=false 减少动画但仍渲染场景。
至少写以下测试方法：
1. `lifeAdviceTilesAndSheetColumnsAreCentered`：
   - 找到「生活建议」SectionHeader（断言其左边缘约为屏幕左 20dp = 页边距）；
   - 对首页前 3 个建议 tile 的文字节点调用 `getUnclippedBoundsInRoot()` 与父 tile 区域或格子宽度中心比对：由于外层 Column 居中，`XinghouText` 的 bounds 中心应接近格子中心（偏差 ≤3dp）；更直接断言文本节点左边界明显大于其所在列左边界且右边界小于列右边界（居中文字短于整格宽时左右留白都 >4dp），若文字占满整格宽则用测试 tag `advice_tile_0` 的 Column bounds 与内部 Text 中心差 ≤2dp（给 `LifeAdviceSection` tile 和内部文本加稳定 testTag 以便精确断言，这不改视觉）。
   - 点击「生活建议」打开 Sheet，对 `day.label` 三个节点检查各自中心与三列中心对齐（tag `life_day_col_0..2` 与内部文本中心差 ≤2dp），且三列正文内容互不相同（Task 2 已保证）。
2. `fifteenDayHorizontalColumnsCapsulePaddingAndSelectionDetail`：
   - 打开「15 日预报」，断言存在横向日列节点（tag 或文本），旧竖向 `DayRowItem` 不存在（由 tag/语义断言）；
   - 今日胶囊 `onNodeWithTag("today_fifteen_capsule")` 与 `onNodeWithTag("today_fifteen_content")` 的 `getUnclippedBoundsInRoot()` 差值左右上下均 ≥ `11.5.dp`（Compose DpRect 直接减，比像素浮点更准）；
   - 点击非今日某一可见列（如 label 为「周一」或构造已知 label），断言下方详情区文本更新为该日 label/日期/温度。
3. `swipeLeftOnManageDoesNotDeleteAndUndoRestores`：
   - 打开管理路由 `LocationsRoute`（fake 初始 saved 4 项），对第一张卡 `performTouchInput { swipeLeft(...) }` 或 `swipe(start, end)` 后松开；
   - 断言 fake repository `removeCalls` 仍为 0、4 项仍存在、「删除」按钮文本显示在语义树；点击「删除」后 `removeCalls == 1`、撤销提示出现；点击「撤销」恢复 4 项且 `addCalls` 或恢复回调发生（按真实管理页 undo 实现调 `addSavedBody`）。
4. `multiAlertCarouselOpensCorrectDetailAndEnvironmentGroup`：
   - 首页有多条活跃预警时存在轮播与「第 1 条，共 3 条」状态语义（Compose test 用 `SemanticsMatcher` 匹配 `SemanticsProperties.StateDescription`）；
   - 横向滑动轮播到下一条后点击该卡，详情 Sheet 标题为「预警提示」，同时存在组名「预警与风险」与「环境提示」，高亮项是点击的那条（可用高亮 tag 断言）。
5. `backKeyDismissesSheetWithAnimationWhenMotionEnabled`：
   - `motionEnabled = true` 下打开「15 日预报」，使用 `rule.activity.onBackPressedDispatcher.onBackPressed()` 触发系统返回；
   - 立即（或 `mainClock` 推进 16ms 不执行整段 idle）检查 Sheet 根节点仍存在；推进 `mainClock.advanceTimeBy(1000)` + `waitForIdle()` 后 Sheet 完全消失，页面回到首页（证明走了退场动画而非 HomeScreen BackHandler 瞬切）。若 `mainClock` 自动推进导致立刻完成，测试设 `rule.mainClock.autoAdvance = false` 后执行 back 再手动推进帧验证。
6. `u16NonHourlySwipesPageButHourlySwipeStaysOnBody`：
   - 在首页页头/Hero 坐标做横滑（`onRoot().performTouchInput { swipe(center + Offset(300, -200), center + Offset(-200, -200)) }` 选择非 24h y 区），断言外层 pager 切到第 2 个 body 标题；
   - 切回原 body，对 24h `LazyRow` 内部 item 节点 `performTouchInput { swipeLeft() }`，断言首页当前 body 标题**未变**且小时列表滚动偏移发生（横向内部消费生效）。
7. `touchTargetsAreAtLeast48Dp`：
   - 对关键交互节点（Dock 管理、添加、圆点/胶囊、Sheet 关闭、生活建议 tile、15 日列、设置行、许可折叠行）用 `onAllNodes` 或 testTag 获取 `boundsInRoot`，断言 width ≥ 47.5dp、height ≥ 47.5dp（允许 0.5dp 像素舍入容差）。

- [ ] **Step 5: 运行模拟器仪器测试并修复真实问题**
- 用 Python 或 PowerShell 在同一命令生命周期内启动 `xinghou_test`（`-gpu host -no-snapshot -no-window -no-audio -no-boot-anim -memory 2048`），等待 `sys.boot_completed=1` 与 `pm` 可用，解锁屏幕（`input keyevent 82`），安装运行：
  `.\gradlew.bat :app:connectedDebugAndroidTest`（不带 `--offline` 或 `--offline` 均可，连同一台已启动 emulator-5554），结束后 `adb emu kill` 并确认无 qemu 残留。
- 检查 `app/build/outputs/androidTest-results/connected/*.xml`：测试数、失败数必须为失败 0，不得只看 Gradle 退出码（同时检查 XML）。若测试发现真实 BUG（例如 HomeRoute 点按热区 <48dp、返回动画未走、15 日中心偏移超差、持久提示定位错），按 systematic-debugging 流程写根因，修复源码并在本批同 commit 修复（若涉及已提交任务回归，单独一个 fix commit 写明根因与证伪测试）。**严禁为了让测试过而删除难跑的测试或把断言改松。**

- [ ] **Step 6: Macrobenchmark 与 Baseline Profile 实测（尽可能实跑）**
- 先 `adb root`（若失败记录）并确认模拟器 build type：`adb shell getprop ro.build.type`（userdebug 通常支持 root 与 profiling；user 镜像 Macrobenchmark 需要 `android:profileable` 或 root）。debug 包默认 profileable/可 root 时运行 `:app:connectedDebugAndroidTest` 或专门 `-Pandroid.testInstrumentationRunnerArguments.class=...` 只跑 `XinghouPerformanceBenchmark`（避免 macrobenchmark 与 ui 测试互相干扰）。
- 编写 `StartupBenchmark`（`StartupTimingMetric`, `StartupMode.Cold`, iterations=5, packageName = `com.xinghou.weather`）与 `ScrollBenchmark`（`FrameTimingMetric`, 首页滑动、Pager 滑动），运行后从 `app/build/outputs/macrobenchmark`（实际输出目录）读取 JSON 指标（median/min/max ms）记录到验收报告。
- `BaselineProfileRule`：编写生成 profile 的测试，启动模拟器 root 后运行 `:app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments...` 或官方 Gradle 任务生成 `baseline-prof.txt`（Macrobenchmark 库自带 `BaselineProfileRule` 会输出到设备 Download 或 app build 目录，按运行日志拉取 `adb pull`），放入 `app/src/main/generated/baselineProfiles/baseline-prof.txt`（AGP 8.7 对非 release 的 source path 可放 `app/src/main/baseline-prof.txt`？AGP 官方约定位置是 `src/main/generated/baselineProfiles/baseline-prof.txt`（AGP 8 自动识别）或 `src/main/baseline-prof.txt`（老约定），检查 AGP 文档/构建输出验证打包进 APK `assets/dexopt/baseline.prof`：`unzip -l app-debug.apk | grep baseline.prof` 用 Python zipfile 检查条目存在）。若 debug 构建默认不打包 baseline profile，检查 release 配置或启用 `baselineProfile { ... }`，验证产物确实包含 profile 才算生效，不能只放一个未被打包的 txt 文件。
- 若 `adb root` 不可用或 user build 阻止 Macrobenchmark（错误信息明确记录），按 Spec 14.2 fallback 用 `am start -W` 和 `dumpsys gfxinfo framestats` 实测记录，并在最终报告中如实区分（不伪造 Macrobenchmark 成功）。由于本步在 C13 前做，若工具可修复（如改用 emulator `-writable-system` 或 userdebug 镜像）优先修好让 Macrobenchmark 真正通过。

- [ ] **Step 7: 编写 `scripts/verify_all.py` 并清理假绿守卫**
- `verify_all.py`：
  - 运行所有 Python `unittest`（`discover`）与 6 个静态守卫（`audit_metrics` 默认只测 token 14 项；另加参数 `--bounds` 模式留给 C13 实机 strict 调用）、`verify_mars24.py`；
  - 离线运行 Gradle 全部 JVM 测试任务与 `:app:assembleDebug :app:assembleDebugAndroidTest`（`--offline --no-daemon --console=plain`，除非 androidTest 依赖已缓存），设置超时（如 900s），实时把 stdout/stderr 汇总到内存或日志文件；
  - 解析所有模块 `build/test-results/**/TEST-*.xml` 与 `build/outputs/androidTest-results/**/*.xml` 统计测试数、failures、errors，写 `build/verification-summary.json`（含每项命令 exit code、测试数、失败数、总耗时秒）；
  - **硬性规则**：测试 XML 总数为 0（当预期至少应有 JVM 测试 >150 项时）或任何 failures/errors>0 或任何命令 returncode!=0 时 exit 1，杜绝「没有测试也算过」。
- 审查现有 `audit_deep.py` 与 `audit_v10.py` 中仍残留的恒真断言（例如 `audit_contrast.py` 第 92 行 `PrimitiveTokens.kt` 缺失时 append True、第 97 行 `if True:` 这种写法：`audit_contrast.py` 里 `if not TOKENS_KT.is_file(): checks.append((True, "PrimitiveTokens.kt 尚未落地"...))` 是明显假绿！改为缺失时 append False，`if True:` 清理为直接代码块）；`audit_v10.py` `if "...":` 带 `or True` 或子串撞车断言改为精准检查。新增 Python 单元测试验证 `audit_contrast` 在临时指向不存在 token 文件（或把 `check` 逻辑抽纯函数传入 `tokens_file_exists=False`）时返回失败，证明能证伪缺失文件。
- 跑 `verify_all.py` 全绿并记录耗时、任务与测试总数。提交：`test: 补齐仓库与 ViewModel 单测、Compose 仪器测试和性能基准`。

---

## Task 16: C13 全量实机验收、连续帧、性能与 TalkBack、多轮交叉审计与归档收口

**规格章节：** Spec 第 15、16、17 节；用户目标「确认按照文档要求完成，确保无任何遗漏事项，确认完成后结束目标」。

本任务由主会话协调执行（涉及长时模拟器生命周期、图像检查和两轮外部子代理审计），代码修复仍派 implementer 子代理完成。主会话按下列阶段顺序执行，任何硬验收不通过都不宣布完成。

### 阶段 16.1：最终代码与文档预审计 + 构建全量绿
- [ ] 运行 `python scripts/verify_all.py`（含全部 JVM 单测、Python 单测、6 静态守卫、assembleDebug），记录 `build/verification-summary.json` 结果。
- [ ] 构建并安装最新 APK 到 `xinghou_test`（或交给 16.2 采集脚本自动构建安装）。
- [ ] 编写可复现的实机采集工具 `scripts/capture_c13_acceptance.py`（提交进仓库，作为长期验收资产）：
  - 标准库 + Pillow（图像非空验证、抽帧拼接），`subprocess.Popen` 启动 AVD（参数严格 `-avd xinghou_test -no-window -no-audio -no-boot-anim -gpu host -no-snapshot -memory 2048`），`try/finally` 中执行 `adb emu kill`（失败则 terminate 进程）并恢复 `wm size/density reset`、`font_scale 1.0`、自动时间设置、TalkBack 原设置（若开启过），最终用 `tasklist`/PowerShell Get-Process 确认无 `qemu-system` 残留。
  - 命令封装：`adb`、`uiautomator dump`（拉取 XML 到本地内存解析节点 text/desc/bounds，定位节点点击中心或滑动坐标），`wait_for_text(text, timeout)` 条件等待（禁止只用固定 sleep 导致未加载截图）；`capture(name, expected_texts=[...], expect_metrics=...)` 在截图前校验节点树存在期望文本，截图后 PIL 校验尺寸匹配当前 `wm size`、颜色数 >50 且亮度标准差非近纯色（避免全黑 Splash/白屏），再保存 PNG。
  - 采集目录先输出到临时目录 `build/c13_raw/`，经过主会话和两轮视觉子代理审核无瑕疵后，才把正式归档集复制到 `docs/screenshots/c13_20261225/`，并同步迁移旧 `docs/screenshots/v33_20261225/` 到 archive。

### 阶段 16.2：真实数据自然场景定位（不伪造预警状态）
- [ ] 在采集前用一个小型 Python/JVM 查询（或 JVM 单测临时打印后删临时文件，正式可写 `scripts/find_alert_scenarios.py` 调用或解析规则与目录计算）确定：
  - 哪个真实 `bodyId` 在当前默认时刻（或指定时刻）产生 **≥2 条非 persistent 活跃预警**（例如地球极端点位同时满足降温/大风/降水规则，或火星沙尘+严寒）；若当前模拟器时刻没有 ≥2 条的点位，检查不同真实小时时刻（引擎是纯确定性的，可以先在 Python/ Kotlin 里查询今天未来几小时的 AlertEngine 输出，选一个几小时后有天然多预警的点位，用 root `date` 把模拟器系统时钟临时拨到那个真实时刻再启动 App 让引擎自然算出多条，或者调整模拟器时区 `settings put global time_zone ...` 改变本地小时来触发地球规则——**改时区或系统时钟使本地小时变化是完全真实的系统环境状态，引擎自然计算，不是往 UI 塞假 alert**！采集完恢复时区/自动时间）。
  - 哪个真实 `bodyId` 在当前时刻是 **persistent-only**（`activeAlerts.isEmpty() && persistentAlerts.isNotEmpty()`，如月球/水星无大气常驻真空提示且无瞬时超阈值告警；若月球当前昼夜温差触发 transient 风险，切换其他无大气点或时刻直至找到真实 persistent-only；实在所有真实点位都有至少一条 active 时，再按 Spec 15.2 记录该子项由 Compose 测试覆盖——先认真查完 128 点位当前时刻，几乎肯定有纯常驻项）。
  - 将选中的场景 bodyId、当前系统时间/时区、活跃与 persistent 数量、标题列表保存到 `docs/screenshots/c13_20261225/scenario_manifest.json`（脚本自动生成），供审计子代理核对截图确实对应真实数据。

### 阶段 16.3：完整截图矩阵（Spec 15.2 逐项）
- [ ] 按 Spec 15.2 清单拍摄所有场景（393 默认、预警单/多/详情/纯环境、15 日首屏+横滑后+选中详情、生活建议首页居中与 Sheet 差异化正文、环境折算入口与 Sheet、管理默认+锯齿复核+左滑展开+删除撤销+保底 1 个拦截+恢复默认确认面板、添加推荐+搜索去重与特殊标题+点击高亮、设置+许可折叠展开）。
  - 保底 1 个测试注意别破坏后续截图：把保底测试安排在管理功能组最后做，测完点「恢复默认」并在统一确认面板点「恢复默认」，断言回到 4 个默认目的地再继续拍添加页；或者顺序上先拍添加页默认 4，再做管理破坏性组，最后恢复默认（推荐后者：先添加页 4→5 高亮测试，再做管理页删除撤销/保底，最后恢复默认并确认设置页顺序不受影响）。任何 `pm clear` 只在进入新的大组需要干净初始状态时执行。
  - 搜索「太阳」「火星」与特殊词「核心」「X-1」「北冕」各截图并验证第一行文案精确符合 Task 3 映射；添加搜索预览等待 ≤500ms 实时值填入后再截图（确认数据已加载）。
  - 预警详情的「返回键退场中间帧」与最终关闭帧在 16.4 连续帧中验证；静态详情图确认定位到点击项高亮。
- [ ] 多形态组全部按 Spec 15.2 参数设置（用脚本每次改完等待 `wm size`/`density` 生效与 Compose 重排 2 秒并重新 dump 节点确认尺寸宽度 dp 等于目标 ±2dp）：
  - 320dp（density 540）：首页、15 日、生活建议 Sheet、管理、添加、设置；
  - 320dp + 200%（density 540 + font_scale 2.0）：首页、15 日、生活建议、管理、添加、设置；
  - 393dp + 200%（density 440 + font_scale 2.0）：首页、15 日、生活建议、管理、添加、设置/许可；
  - 360dp（density 480）、150%（density 440 + font_scale 1.5）：各至少首页与 15 日，加 150% 生活建议与管理；
  - 平板 840dp（1680×2520 @320）：首页顶、首页底、15 日、管理、添加，加平板 200% 首页与 15 日；
  - 横屏（2340×1080 @440）：首页、15 日、管理；
  - 断点窄/宽两态代表折叠 compact/unfolded（若 AVD 非折叠在报告说明无物理铰链，附 `pm` 设备类型）。
- [ ] 像素与 bounds 测量（保存 JSON 结果到 `docs/screenshots/c13_20261225/metrics_results.json`）：
  - 对每个首页滚到底部截图同时保存 `bounds.xml` 并运行 `python scripts/audit_metrics.py --require-measurement --bounds ... --density-dpi <dpi> --expect bottom-gap`（footer_data_note 到 dock_bounds_anchor 的间距 16±4dp，无导航 inset 或 inset 已体现在 Dock 位置——`dock_bounds_anchor` 高度含 navigationBarsPadding 底衬，其 top 正好位于 Dock 控制区上沿，footer 底部到底衬 top 应为 `listBottomInset` 附近 16±4dp 加上 LazyColumn 最后一个 item spacing！**注意 LazyColumn `verticalArrangement.spacedBy(24dp)` 与底部 `listBottomPadding` 的叠加**：当前 `HomeScreen` LazyColumn 如果同时有 `verticalArrangement.spacedBy(LayoutTokens.cardSpacing)`（24dp）和底部 spacer/padding `listBottomPadding`，最后一个 item FooterNote 下沿到 LazyColumn 底部之间间距是 `contentPadding bottom = listBottomPadding`（92dp），其中 Dock 底衬高度 76dp，因此 footer 下沿到 Dock 上沿间距 = `listBottomPadding - dockOverlayHeight = 16dp` 是成立的——前提是 footer 是 LazyColumn 的最后一个 item 且 contentPadding 包含 `listBottomPadding`。用真实 bounds XML 运行脚本验证，若实测不等于 16±4 说明 padding 或底部 Box 重复叠加，派 implementer 用 systematic-debugging 修正根因直至测量通过）。
  - 对每张 15 日截图 dump bounds XML 并跑 `--expect fifteen-today-padding`（今日胶囊四向内边距 ≥11.5dp）；
  - 写 `non-overlap` 检查函数用于核心可见文本节点对（或 15 日曲线高/低标签节点：给高/低标签加 testTag `curve_high_i`/`curve_low_i` 或用详情 bounds 检查列内 label 互不重叠——若逐标签 tag 太多，加语义 bounds 扫描：在 15 日截图 bounds XML 中检查所有同列内文本节点两两矩形相交面积 < 小容差（排除父子容器节点重叠，只比较 `text` 非空的叶子文本节点！）规则：**任意两个不同叶子 Text 节点的屏幕矩形交集高度 >2px 且宽度 >4px 即判重叠失败**（除非文字嵌套在另一个同文本 accessibility 合并节点里——过滤掉 `bounds` 完全相等且文本为子串的合并父节点，只比较叶子可绘制节点）。为所有关键页面 bounds XML 运行这个叶子文本相交检测，若有真实重叠立即修复，这比肉眼更严）。把该检查加进 `audit_metrics.py`（`--expect text-overlap`）并先写 Python 合成 XML 单测验证 2 个相交文本返回 FAIL、相邻不重叠文本 PASS。

### 阶段 16.4：连续动作中间帧（真合成器抓帧）
- [ ] 用 Python `subprocess.Popen` 执行 `adb shell input swipe ... 1200` 慢速滑动，同时用线程每 ~120ms 执行 `adb exec-out screencap -p` 抓取真实中间帧（或 `screenrecord` + ffmpeg 抽帧；优先 `screencap` 定时抓帧避免额外安装 ffmpeg，每次 screencap 约 50–120ms，1.2s 内可抓 8–12 帧足够捕捉中间态，或把 swipe duration 拉到 2000ms 让抓帧更密集）：
  - 首页 pager 拖动过程：筛出两页相邻标题都出现在各自屏幕半区的帧，归档 `pager_drag_25.png`、`pager_drag_50.png`、`pager_drag_75.png`（选最接近对应进度的真实抓取帧，保存 manifest 写明每张抓取时间戳和可见左右页标题，**允许从多次独立 swipe 中分别捕捉停在/慢过 25%、50%、75% 附近的自然帧**，不能后期合成两页图）；每次慢 swipe 后用 `uiautomator` 找当前相邻两页标题节点在 XML 中的位置与 bounds，当左右页文本中心分别落在 `[0.15W,0.48W]` 与 `[0.52W,0.85W]`（50% 附近）时立即抓帧，能精确保证相邻两页同时可见。
  - 松手吸附后新目的地页标题与主题色稳定帧。
  - 管理页左滑 40% 展开过程抓中间帧（按钮部分露出且卡片仍占列表、未删除）。
  - 15 日列横滑过程抓中间帧（日期列与背景共享曲线同步偏移，用图像与 XML bounds 核对相邻列日期标签间距仍固定为 `colWidth+gap` 像素，证明曲线与列不错位）。
  - Sheet 打开上滑与返回键关闭：调用 `input keyevent KEYCODE_BACK` 后用线程每 40–80ms 抓 5 帧，检查前 1–2 帧 Sheet 仍在且 translationY 有中间值或 alpha 渐变，末帧消失（保存 JSON 记录每帧时刻与检测到的 Sheet 标题节点是否存在及其 bounds 顶部 y 坐标：若返回后第一抓帧（约 60ms）Sheet 顶部 y 已开始下移或仍存在说明走了退场；若第 1 帧即消失则 BackHandler 仍绕过动画，判 FAIL 修根因）。同时验证在减少动效开启（`settings put global animator_duration_scale 0` 或应用内设置——应用设置读系统 `ANIMATOR_DURATION_SCALE`，模拟器设 `settings put global animator_duration_scale 0` 时 MainActivity ContentObserver 会收到并 `motionEnabled=false`！用此系统开关做减少动效实测最真实）下返回键立即关闭且无卡死，测完恢复 `animator_duration_scale 1.0`。

### 阶段 16.5：场景渲染路径、帧率、内存、低端降档与昼夜三态
- [ ] `logcat -c` 清空日志后操作各场景，采集 `adb logcat -d -s XinghouScene` 保存 `scene_paths_log.txt`，断言包含火星/月球/木星等 `path=AGSL quality=HIGH`，无 `shader=... unavailable`（对 API35 默认 HIGH 验收组；若降档实验组出现 LOW 单独写清楚对应实验场景，正式 23+ 主组保持 HIGH）。
- [ ] 性能实测：
  - `pm clear` 后冷启动 `adb shell am start -W -n com.xinghou.weather/.MainActivity`（确认 MainActivity 组件完整名通过 `cmd package resolve-activity` 查，别猜 `.MainActivity` 包名相对位置）连续 5 次（每次 `am force-stop` 后启动），解析 `TotalTime` 记录到 JSON（算中位数）。若启动后长时间停 Splash（旧审计约 15s），记录 Splash 结束真实耗时（轮询节点树「15 日预报」或首页温度出现的时间）与原因，若 Splash 人为固定延迟过长属于启动性能问题，派子代理修复 Splash 最小展示时长或数据并行预载（不破坏开屏视觉，Splash 最短停留可设为 600–900ms 且目录加载并行）。
  - 首页上下滚动、24h 横滑、15 日横滑、Pager 切页各执行 10 秒操作流，操作前后 `dumpsys gfxinfo ... reset`，结束后 `dumpsys gfxinfo com.xinghou.weather framestats` 拉取最新窗口帧数据保存文本并用 Python 解析帧间隔（columns 含 `FrameCompleted`/`IntendedVsync` 或 legacy `gfxinfo` 汇总行 `Janky frames`、`50th percentile`、`90th`、`95th`、`99th`）：直接解析 Android 自带汇总输出中的百分位与 janky %（最稳、跨版本格式差异小），保存 JSON。
  - `dumpsys meminfo com.xinghou.weather` 在初始、连续来回切换 20 个目的地/页面后各测一次 PSS Total，增幅 `<15%` 且无 OOM；用 `Monkey` 做 300–500 个随机 touch/key 事件压力测试（种子固定，`adb shell monkey -p com.xinghou.weather --pct-touch 70 --pct-motion 20 --pct-nav 10 -s 42 -v 400` 过滤动作只限本包或加 `--pct-syskeys 0` 避免跳出 App）检查 logcat 无 `FATAL EXCEPTION`、无 ANR（`dumpsys dropbox` 或 grep ANR in logcat），测试后回首页确认 App 仍可交互。**严禁 Monkey 误触退出导致后续截图错页，压力测试放在所有截图采集完成之后、TalkBack 之前，测完 force-stop 重启 App 恢复干净状态。**
  - 低端模拟：重启或限制当前 emulator 进程 CPU affinity（Windows PowerShell `(Get-Process qemu-system-x86_64-headless).ProcessorAffinity = 0x3` 限 2 个逻辑核 + `PriorityClass = 'BelowNormal'`，或 AVD 启动参数 `-cores 2`），采集 15 秒首页滑动 `gfxinfo` 与 `SceneDiagnostics` 档位变化日志：验证 `SceneQualitySelector` 触发降档时 `SceneTier` 只改变采样/步进/层数，**不出现 Legacy 折线或椭圆低多边形**，恢复 CPU affinity 后或数秒好帧内按滞回升档且无高频振荡。测完恢复 affinity（模拟器关闭即恢复）。记录前后帧耗时与档位日志作为低端验证证据。
  - 昼夜三态：尝试 `adb root` 后用 `date`/`cmd` 设置不同小时或调整时区（改 `persist.sys.timezone` 或 `settings put global auto_time_zone 0` + `time_zone` 到 UTC-8/UTC/UTC+8 使同一地球点位本地太阳时变为白天/黄昏/夜晚——改时区不需要 root，API35 用 `adb shell settings put global auto_time_zone 0; adb shell settings put global time_zone America/Los_Angeles` 或 `service call alarm`/`cmd timezone`：Android 12+ `cmd timezone set-dst-override`? 查 `adb shell cmd timezone help` 或用 root `setprop persist.sys.timezone Asia/Shanghai` 改时区最可靠）拍同一地球点位（如珠峰）在白天、暮光、夜晚三张首页 Hero 截图，并保存当时 `solarElevationDeg` 日志或节点状态；测完恢复原时区与自动时间。确认白天不是夜景星空、暮光偏暖、夜晚暗星且 UI 文字可读。
- [ ] Macrobenchmark（若 Task 15 已跑通则把最终代码重新跑一遍采集最新指标；若 Task 15 未完成 root 运行在本批继续完成）。

### 阶段 16.6：真实 TalkBack 全流程
- [ ] 在模拟器运行检查 `pm list packages | findstr talkback`（PowerShell Select-String），也查找 `com.google.android.marvin.talkback` 的 APK 路径（`pm path`）。
- [ ] 若未安装：先查本地 SDK system-images 目录内所有 `.apk` 有无 TalkBack；没有则下载 Android Accessibility Suite 官方/可信镜像 APK（记录来源 URL、版本、SHA-256，仅安装进本地测试模拟器，**不复制进项目仓库或 APK assets**），`adb install -r` 安装。
- [ ] 开启 TalkBack 服务：
  `settings put secure accessibility_enabled 1`
  `settings put secure enabled_accessibility_services com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService`（先用 `pm dump com.google.android.marvin.talkback | Select-String Service` 确认真实 Service component 全名再写 settings，避免类名猜错导致服务未绑定）。
  用 `dumpsys accessibility` 确认 `TalkBackService` 状态为 Bound/enabled。
- [ ] 遍历链路：
  - 使用 `adb shell input keyevent KEYCODE_TAB` / `KEYCODE_DPAD_DOWN` / `KEYCODE_DPAD_RIGHT`（TalkBack 下方向键或 Tab 移动无障碍焦点，`KEYCODE_DPAD_CENTER` 或双击屏幕 `input tap x y` 激活焦点项；不同 TalkBack 版本 Tab 在 Android 13+ 映射无障碍焦点移动）或更可靠的 `UiAutomator` AccessibilityService 方式：用 `uiautomator dump` 查看当前获得 `accessibility_focus` 的节点？`uiautomator` XML 属性不含 accessibility focus，但 TalkBack 当前焦点节点在 `dumpsys accessibility` 的 `focusedNodeId`/`AccessibilityNodeInfo` 树或 logcat `TalkBack` 日志中有；更简单用键盘 `TAB` 移动后 `uiautomator dump` 的 `focused="true"` 可能只有输入框，而 TalkBack 朗读日志（`adb logcat | findstr TalkBack`）会输出朗读文本或 `AccessibilityEvent` `TYPE_VIEW_ACCESSIBILITY_FOCUSED`（text 字段包含节点文本）——用 `adb logcat -s AccessibilityEvent`? Android log 不一定输出完整文本，TalkBack 自身 verbose log 默认关闭。替代：**开启系统 `AccessibilityManager` 的 Touch Exploration + DPAD 遍历同时用 Python 通过 ADB 调用 `uiautomator` 读取当前窗口节点，配合 `input keyevent KEYCODE_DPAD_DOWN` 逐步记录焦点变化（`dumpsys accessibility` 包含 `Accessibility Focus` 或 `focus` 节点描述）**；或者写一个仅测试用的 `androidTest` AccessibilityService？那测的是服务不是 TalkBack 本身。
  - 最稳妥可观测方法：开启 TalkBack 的同时开启 TalkBack 设置中的「TalkBack 日志（调试）」不可 UI 操作复杂，直接抓取 **`dumpsys accessibility` 中的 `Accessibility Service` 事件回调或屏幕录屏观察 TalkBack 绿色/蓝色焦点框位置变化 + TalkBack TTS 音频流日志（`logcat -s TextToSpeech`/`AudioTrack`）+ `uiautomator` 中节点 `checked/focused/selected` 状态变化**。另外 Android `dumpsys accessibility` 输出里通常有 `Window[...]` 节点 dump 包含 `focused` 与 `accessibilityFocused` 标记（AOSP `AccessibilityNodeInfo.dumpToString` 会输出 `accessibilityFocused` 字段，标志为 `accessibilityFocused` 或 `A11yFocus`——实测运行一次 `dumpsys accessibility | findstr /i focus` 看真实格式即可准确解析！）。先做一次实测探测 `dumpsys accessibility` 输出格式，然后按真实字段追踪每次 TAB/DPAD 后 `accessibilityFocused` 节点的文本/contentDescription/stateDescription，形成一条有序朗读节点列表，写入 `docs/screenshots/c13_20261225/talkback_traversal.json`。
  - 链路至少覆盖：首页（页头、主温度单位切换、预警轮播、3 日 15 日动作、生活建议 tile、环境折算入口、Footer 数据说明、Dock 三个按钮）→ 打开预警详情（确认第 N 条/组名可读，Back 关闭）→ 打开 15 日（确认日列可选、今日标签、关闭）→ 打开生活建议（三日标签与正文可读，关闭）→ 打开环境折算（确认单位说明可读，关闭）→ Dock 进入管理（卡片、撤销/删除、恢复默认确认面板打开与取消）→ Dock 添加（搜索框、胶囊添加状态）→ Footer 数据说明进入设置（单位切换、许可折叠展开与 URL 文本）→ Back 返回首页。
  - 记录全程 logcat 无 TalkBack 崩溃；所有焦点节点描述合并文本扫描不含「星候预警」、模拟/模型等禁词（注意设置页技术来源词白名单只限允许位置，主流程焦点不得读出不雅重复词）；轮播页至少有一个焦点节点的 stateDescription 含「第 」和「共 」。
  - 测完恢复原 `enabled_accessibility_services`（通常恢复为空字符串）与 `accessibility_enabled 0`。

### 阶段 16.7：两轮独立视觉审计 + 一轮独立代码全分支终审（子代理交叉审计）
所有审计子代理只读、不写代码，报告写到 `.superpowers/sdd/v34-to-c13/` 对应文件并返回结论摘要。必须提供具体 PNG 文件路径列表让它们用 Read 工具**逐张实际看图**（手机竖屏与多形态），不允许只读文件名或文字报告走过场：

1. **视觉与像素审计 A**（`Explore` 或 `general-purpose` 只读子代理）：
   - 输入：新截图目录关键 PNG（至少覆盖 393 首屏/底部、15 日、建议首页与 Sheet、预警轮播与详情、管理/左滑/删除/撤销/确认、添加、设置、许可展开、环境折算，以及 320、320+200%、393+200%、平板、横屏代表图）+ 本地参考图 `docs/ui_reference/xiaomi_weather/06_15day.png`、`12_dark_life_grid.png`、`03_cards_life.png` 作布局原则对比 + U09–U19 视觉要求清单。
   - 逐项审：居中/左对齐边界、胶囊上下左右留白 ≥12dp 不贴字、曲线与日期列对齐无遮挡、15 日高/低温标签不叠字不叠线、管理缩略图放大无锯齿、左滑删除左直右圆角无缝隙、App/小图标线宽统一、主题色随目的地变化、字体一致无忽大忽小、无重叠/截断/显示不全/间距不一/底部留白异常/横屏和平板拉伸空洞、LESS IS MORE 无多余卡片装饰。每条给 PASS 或具体 PNG 文件名 + 问题位置坐标/严重级。
2. **视觉与交互回归审计 B**（第二个独立子代理，不看 A 的结论以免锚定）：
   - 独立查看同样截图与连续帧中间态 PNG、`scenario_manifest.json`、`talkback_traversal.json`、`metrics_results.json`、`scene_paths_log.txt`；
   - 对照 Spec 第 3 节 8 项拍板与 U09–U19 逐项验收映射表，核对连续帧证明分页相邻页可见、返回退场非瞬切、左滑不直接删、减少动效立即响应、U16 手势归属，核对 TalkBack 遍历记录真实焦点文本非空且顺序合理、无禁词，核对文档与代码口径无遗漏。
3. **代码全分支终审 C**（SDD final review，按 `requesting-code-review` 最强模型子代理）：
   - 生成完整 diff 包（`git diff -U10 39302ac..HEAD`，若文件过大拆成代码与测试/脚本/文档两个包给同一 reviewer 两个路径），输入 Spec、本计划、`docs/14` 当前台账和 ledger 中所有 deferred minor/parked 项与 Rulings；
   - 审：功能完整、无新 BUG、无旧 BUG 回归（含误触、删除保底、状态同步、并发缓存线程安全、协程取消泄漏、内存缓存上限、对比度、减少动效、后台/Sheet 暂停）、架构边界（9 模块、无 feature→data、无 designsystem→domain）、测试不假绿、无秘密/参考图误提交。
- [ ] 对 A/B/C 发现的任何 Critical/Important/视觉明确缺陷：按 SDD 流程派**一个整合修复子代理**（同一语义批次问题合并给同一 fixer 防上下文重复）带全部 findings 列表修复并重跑测试/重拍受影响截图；然后做一次**scoped re-review**（原 reviewer 或新独立 reviewer 审 fix diff 与新图）确认全部 ADDRESSED，无新增 breakage。
- [ ] 若有 Minor 发现，逐项记录到 ledger 并在本轮顺手修掉所有 UI 可见的小瑕疵（用户要求视觉精致、LESS IS MORE，不要以 Minor 名义留下可见毛边；只有纯偏好性不影响显示的 Minor 可在 ledger 记 Ruling 延期或接受）。

### 阶段 16.8：文档全套同步、旧截图与旧交接归档、新交接创建
- [ ] 确认 `docs/screenshots/` 下只有 `README.md` 与唯一最新目录 `c13_20261225/`（把旧 `v33_20261225` 用 `git mv` 移入 `docs/archive/screenshots_legacy_20261225/` 下合适子目录，并确认 archive 索引更新；临时审计裁切图不进正式目录）。
- [ ] 更新 `docs/screenshots/README.md`：写明采集环境（`-gpu host`、API35、无假数据、恢复参数与杀模拟器证据）、每张新 PNG 内容说明、`scenario_manifest.json`、`metrics_results.json`、连续帧抽帧、`talkback_traversal.json`、性能数据与已知断点/非折叠形态说明（不夸大未做项）。
- [ ] `git mv docs/18_v34_工作流切换交接文档.md docs/archive/18_v34_工作流切换交接文档.md`；创建 `docs/19_v35_工作流切换交接文档.md`：
  - 代码基线（合并后 hash 可先写分支 HEAD，合并 main 后 hash 不变因为 ff merge）、规格与计划链接、9 模块架构、全部完成批次与本地提交列表（含未 push 的当前状态——C13 结束时若远端仍是 `39302ac` 而本地 ahead，此时写「本地提交未 push（遵守用户不 push 要求）」是**真实正确**的！注意只有远端等于本地时才能写未 push；以后端 `git rev-parse origin/main` 与 `HEAD` 比较结果如实写）；
  - 验证矩阵汇总（守卫项数、JVM 测试数、androidTest 测试数、失败数 0、构建、截图张数、bounds 像素测量结果、冷启动与帧率数据、内存、Monkey、性能 benchmark、TalkBack 实测摘要）；
  - 延期项完整表（N1、N2 等 Spec 1.2 全部项）与推荐后续顺序。
- [ ] 更新：
  - `README.md`（顶部 4 张图片改新目录里存在的真实文件名、当前状态为 C13 完成、特性列表补多预警轮播/横向 15 日/环境折算/图标动效、9 模块、测试与验证命令含 `verify_all.py` 与 `--require-measurement`、链接 docs/19 与 docs/14，不写过期未 push 状态）
  - `docs/03`（UI/排版/15 日/预警/动效/图标/主题色最终规范，删「当前仅首条」「待 C5」「建议左对齐」等全部已过期句）
  - `docs/08`（推荐分层随机 16、搜索索引防抖、结果预览一致、许可结构、禁词口径）
  - `docs/00`（新模块/页面能力与大行数旧描述清理，保持其原有 `audit_v10` 需要的产品关键词「任何地方旅行」「全球精选目的地」「挑战者深渊」「而不是城市列表」「删除现实城市默认入口」保留）
  - `docs/01`、`docs/04`（C12 模型概率/周期/回测最终数字与链接核对，`docs/04` 不含过时误差数字与报告一致）
  - `docs/10`（9 模块表格、现存文件清单无已删 Plate/WeatherUseCases 等、依赖方向、测试覆盖说明）
  - `docs/14`（所有 Task 1–16 标已完成及证据摘要，只保留延期登记和后续唯一推荐 N1/N2 等顺序，让后续工作流一眼知道 C13 已完成）
  - `docs/archive/README.md`（新增归档的 docs/18 与旧截图位置）
  - `docs/superpowers/plans/2026-12-25-v34-to-c13-execution-plan.md` 中全部已完成步骤 `[ ]` 改 `[x]`（历史已完成的步骤用批量精确替换，未做或降级的步骤不得盲目勾——在终审确认全部完成后勾上，若有个别工具环境项走了批准的替代验收路径则在任务尾部注明证据）。
- [ ] 更新 `scripts/audit_v10.py`：`docs/18` 改为归档路径断言（archive 中存在、`docs/` 根不存在 18）、`docs/19` 加入现行 `REQUIRED_FILES` 与链接检查，`README.md` 链接断言同步；`audit_deep.py` 若有 docs/18 链接同步改。跑全量 `verify_all.py` 确认最终文档与代码全绿。

### 阶段 16.9：最终验证、本地合并 main、清理与工作区干净检查
- [ ] 再次执行 `git status --short`：只允许已纳入本批提交的文件改动，无未跟踪垃圾；`.superpowers`、`.trae`、`build/` 均被 gitignore。
- [ ] 最后一次跑 `python scripts/verify_all.py`，记录最新测试数/失败数/耗时；检查 `git rev-parse origin/main` 与 `git ls-remote origin HEAD` 确认远端未被本流程改动（仍为用户之前的 `39302ac`，本流程从未 push）。
- [ ] 汇总 SDD ledger 中所有 `Ruling:` 条目（包括下面预写的 12 条与中途新增裁决），写入最终交付报告草稿（放在临时目录或最终回复使用，不留在仓库根）。
- [ ] 本地合并：`git switch main` → `git merge --ff-only feat/v34-to-c13` → `git branch -d feat/v34-to-c13` → 确认 `git status --short --branch` 显示 `## main`（不 ahead 原 origin/main 除非 ahead 数正确显示 `[origin/main: ahead N]`，工作区无未提交改动），确认 `HEAD` 与 `feat` 原 hash 一致。不 push。
- [ ] 清理 `.superpowers/sdd/v34-to-c13/` 临时 SDD 工作区（先确认所有 Rulings 与 commit 都已记录进 `docs/19` 交接或最终回复草稿；用 Remove-Item 删除仅限该计划子目录，不碰其他目录）。删除后再次 `git status` 确认干净。

- [ ] 向用户输出最终交付总结（中文、简明但证据完整）：完成内容、验证数字（单测/androidTest/静态守卫、构建耗时、冷启动/帧率、TalkBack 实测）、截图与交接链接（使用 `[文件名](file:///...)` 格式）、我做的全部 Rulings（含权衡与代价）、当前分支提交状态（本地领先 origin/main N 个 commit，未 push）、已批准延期项清单，然后调用 `update_goal(status="complete")` 结束目标。

---

## 自检记录（主会话写计划后执行，不作为开发任务）

- 规格覆盖映射：
  - Spec 1.2 延期项 → `docs/14` Task 1 延期表 + `docs/19` 延期表；
  - Spec 4 前置去伪/Sheet 退场/DayAdvice → Task 2；
  - U12/U11/U17/C6 → Task 3；U09 → Task 4；U13+ThumbCache → Task 5；U10-A → Task 6；U14+U16 → Task 7；U18+GlyphSpec+AlertGlyph → Task 8；C5 → Task 9；C9 → Task 10（缩略图并发已 Task 5）；C10 → Task 11；C11 → Task 12；C12 → Task 13；C7/U15/U19/HomeHero 相位/死代码 → Task 14；测试与假绿 → Task 15；C13 全量验收/两轮视觉+代码终审/归档 → Task 16。
- 跨任务签名一致性核对：
  - `probabilityCalibrated` 在 Task 2 加入 `ForecastDay`/`HourlyPoint`/`WeatherAlert`；Task 6 的 `DailyForecastRow` 同名字段供 C12 Task 13 填充 true；
  - `forecastProbability` 接收 `ForecastDay`，若 `DailyForecastRow` 不是 `ForecastDay` 直接调 `calibratedProbability(row.probability, row.probabilityCalibrated)`（Task 6 已写明）；
  - `InstrumentGrid` 在 Task 2 加 `unit` 参数，后续 Task 12 在 `HomeScreen` 观测区块下方加「环境折算」入口不改 `InstrumentGrid` 签名，避免冲突；
  - `HomeOverlay` 在 Task 9 建立（None/FifteenDay/LifeAdvice/Alerts），Task 12 加 `Environment` 子类并同步 `when` 分支（Kotlin sealed when 无 else 时编译强制要求补分支，天然防漏），Task 14 检查所有 when 分支无遗漏；
  - `WeatherGlyph`/`AdviceGlyph`/`MetricGlyph` 的 `phase: () -> Float = { 0f }` 在 Task 8 建立签名，Task 14 实现内部运动并接入区块相位源，Task 9 `AlertGlyph` 不使用循环 phase（预警图标保持稳定可读，AlertGlyph 动效只做按压与容器过渡——与「操作/警示类不躁动」一致）；
  - `textScale` 命名规则保证所有生产 Kotlin 文件不含 `fontScale` 子串，C1 守卫持续 0 命中；
  - `docs/14` 只写最终完成状态，不在已提交文件上事后 amend hash，避免脏工作区。
