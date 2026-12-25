# 2026-12-25 v3.3 观测台编辑式排版 2.0 逐元素蓝图（C3）

> **状态**：L1–L3 已确认并完成 T3.2–T3.5 代码/守卫落地（L1 按默认 5 类标签；L2 数据说明保持居中；L3 使用「15 日预报」）；T3.7 文档/审计/提交完成；T3.6 截图因本机 AVD 崩溃未采集，留待 C13/真机补拍。  
> **范围**：首页（Hero、预警、3 日、24h、过程、观测、生活建议、Footer、吸顶、Dock）、15 日 / 生活建议 / 预警详情 Sheet、管理 / 添加 / 设置页；393×851dp（默认基准）、320×568dp、200% 字号、横屏与平板。  
> **依据**：[docs/14 0A.3 U01/U04](../../14_v10_全量交叉审计与下一步待办.md)、[统一计划 C3](../plans/2026-12-25-v33-unified-plan.md)、[docs/03](../../03_动态天空与主题规范.md)、[docs/18](../../18_v34_工作流切换交接文档.md)。  
> **前置批次**：C1 字体收口、C2 场景回退止血已完成；本蓝图不改变 C2 的场景路径与分档。

---

## 0. 复核要点（需拍板 / 默认采用）

| 编号 | 事项 | 已确认方案 |
|---|---|---|
| L1 | 首页新增 Section 标签 | **按默认 5 类标签**：2–4 字左对齐 Kicker：**预报 / 逐时 / 观测 / 建议 / 提示**；过程区块使用自身 4 字类别（降水过程 / 局地过程 / 云层过程 / 风场过程 / 喷发过程） |
| L2 | 首页「数据说明」Footer | **保持居中**（作为独立 footer 动作，允许居中例外；48dp 触控高） |
| L3 | 3 日区块「15 日」入口 | 移到区块标题行右侧动作，文案 **「15 日预报」**，强调色 Button，48dp 触控高 |

---

## 1. 排版 2.0 最小规则集

### 1.1 三级层级

1. **区块层（Section）**：`SectionHeader`（12sp Kicker，SemiBold，字距 0.7sp）+ 可选右侧动作；首页每个区块有且仅有一个 SectionHeader 起点。
2. **主信息层**：Hero 主温度、区块主标题（20sp SheetTitle）、卡片标题（16sp CardTitle SemiBold）、仪表数值（30sp Metric Light）。
3. **数据与说明层**：15sp Body、14sp Condition、12sp Caption、11sp Micro、14sp NumericS；说明与元信息统一次色 `inkSecondary`，弱化信息 `inkTertiary`。

`SectionHeader` 接口固定为：

```kotlin
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
    caption: String? = null,
)
```

- 根 Row：`fillMaxWidth().heightIn(min = LayoutTokens.sectionLabelHeight /* 20dp */)`, `verticalAlignment = CenterVertically`；当提供 `action` 时，动作外层 48dp 热区会使该行自然增高到 48dp（仅 3 日「预报」行），其余无动作行为 20dp。
- `title`：Kicker 12/16 SemiBold，`inkSecondary`，`maxLines = 1`（`AdaptiveTextTokens.Kicker`，SingleLineFit，超宽以 minSp 收口）。
- `action`：右侧对齐，48dp 最小触控区域（`Box(heightIn(min = 48.dp), contentAlignment = CenterEnd)`），内部用 Button 14/20 SemiBold、`accentFunctional`；不额外加图标。
- `caption`（可选）：标题下方 4dp 处 Caption 12/16 `inkSecondary`，最多 2 行；首页默认不使用，供后续 Sheet/次要区块复用。
- 不使用编号（01/02/03）、不使用分隔卡片、不使用装饰图标。

### 1.2 对齐规则

- 页面/区块标题、正文、列表项、表单行标签：**左对齐到 `pagePadding`**（Compact/默认 20dp，宽屏 24dp）。
- 仅以下允许居中：纯图标按钮、仪表/图表内部绘制、24h 逐时列文本、空态与错误提示、Sheet 拖拽柄、首页 Footer「数据说明」入口（L2 用户确认）。
- 右对齐仅用于：同行数值列（温度/区间）、设置行右侧值、列表行尾部辅助值。
- 二级页（管理 / 添加 / 设置）统一标题栏：返回热区 48×48dp 贴页面左边距，返回图标 22dp 左对齐于热区；标题列左缘 = `pagePadding + 48dp`；标题行垂直内边距 8dp。

### 1.3 间距阶梯

- 允许值：**4 / 8 / 12 / 16 / 24 / 32dp**；4dp 仅用于图标与文字基线、发丝线与内容基线例外。
- 语义：页面边距 20/24（token 例外）、区块间距 24、区块标题到内容 12、条距 12、行距 8、组件内边距 16、列表行垂直内边距 8、大留白 32。
- 既有尺寸 token 例外（不入 8pt 阶梯校验）：`topBlurBarHeight 56`、`sheetTopCorner 28`、`Sheet.headerHeight 52`、`Dock.buttonSize 52`、`Dock.pillHeight 48`、`Manage.cardHeight 112`、`Details.cellHeight 164`、`Details.instrumentHeight 44`、`Advice.tileHeight 88`、`FifteenDay.trendHeight 112`、`FifteenDay.rowMinHeight 64`、`Hourly.curveBandHeight 44`、`Hourly.minColumnWidth 62`。
- 需要清除的偏离字面量（逐文件）：6dp（Hero 标题/箭头间隙、InstrumentGrid 图标间隙、ProcessCard 间距、ThreeDay 行内间距、LifeAdviceSheet 行距）、10dp（Manage 顶栏垂直、卡片行距、15 日行内边距、设置行垂直）、14dp（Manage/Add 搜索框图标与文本、卡片内边距）、18dp（Hero 标题/描述/状态行高 token 之外的间隙）、20dp 非 token 写法（管理底部条/撤销条水平 padding、Sheet 头结尾等）。保留 20dp 页面边距与 20dp Sheet 内容边距 token。

### 1.4 发丝线、图标、数值、触控

- **发丝线三级语义收口**：结构分隔线 `hairlineStrong`（1dp，14%）用于区块内组边界/仪表格顶部；行间分隔线 `divider`（1dp，8%）用于列表行之间；轮廓线 `hairline`（1dp，8%）仅用于搜索框/卡片/输入轮廓。不再新增其它透明度的线。
- **图标尺寸**：14（仪表标题）/ 18（Hero 与吸顶箭头、搜索清除）/ 20（Sheet 关闭、搜索图标）/ 22（二级页返回）/ 24（天气图标）/ 26（15 日行天气图标）/ 28（生活建议图标）。图标颜色只用 `inkPrimary/inkSecondary/inkTertiary` 或语义色。
- **数值**：温度、气压、湿度、风速、概率、日期等统一 `tnum`（`XinghouTypeScale` 已内置）与 `AdaptiveTextTokens` 数值角色；同行数值列固定宽度、右对齐；宽度不足走角色 minSp，禁止硬裁剪。
- **触控**：所有可点击目标热区 ≥ 48dp；纯文字动作（15 日、恢复默认、撤销、数据说明、设置行）通过外层 `heightIn(min = 48.dp)` 扩大热区，不放大视觉文字。

### 1.5 底部留白与 Dock

- `LayoutTokens.dockOverlayHeight = 76.dp`（12 上 + 52 按钮 + 12 下），`listBottomInset = 16.dp`。
- 首页 `LazyColumn` 的 `contentPadding.bottom = dockOverlayHeight + listBottomInset + navigationBottomInset`（无系统底部 inset 时 92dp；不乘系统字号；替换旧固定 128dp）。
- 底部不透明 canvas 遮罩高度 = `dockOverlayHeight + navigationBottomInset`（遮罩与 FloatingDock 同时应用 `navigationBarsPadding`，内容 padding 另加同一 inset，保证最后内容到 Dock 上沿恒为 16dp）。
- Footer 不再叠加额外 24dp 空白：Footer 作为最后一个 Lazy item，与上一区块的间距由 `cardSpacing = 24dp` 提供；Footer 自身 `heightIn(min = 48.dp)`，内部无额外垂直 padding。
- 目标测量值：393/320/200% 下，最后内容（Footer 底或最后区块底）到 Dock 上沿 = **16dp ± 4dp**；不得随 fontScale 膨胀。

---

## 2. Token 与组件契约变更

### 2.1 `LayoutTokens` 新增

```kotlin
val dockOverlayHeight = 76.dp
val listBottomInset = 16.dp
val sheetContentBottomPadding = 20.dp
val sectionLabelHeight = 20.dp
```

保留：`pageHorizontalPadding 20`、`pageHorizontalPaddingWide 24`、`cardSpacing 24`、`cardInnerPadding 16`、`sectionSpacing 24`、`itemGap 12`、`rowGap 8`、`touchTargetMin 48`。

### 2.2 `ComponentTokens` 调整

- `Hero`：`titleRowHeight 32`、`descriptorRowHeight 18`、`statusRowHeight 24`、`minTemp 24`、`maxTemp 104` 保留；新增高度预算常量 `ComponentTokens.Hero`：`titleBudgetShare = 0.06f`、`captionBudgetShare = 0.04f`、`statusBudgetShare = 0.04f`、`tempBudgetShare = 0.86f`（先保留各角色 minSp 行高与最小行盒，再把剩余高度按上述份额分配，四者和为 1.0）。
- `Hourly`：`minColumnWidth 62`、`curveBandHeight 44`、`columnWidth 68` 保留；`visibleColumns/visibleColumnsWide` 由自适应计算取代（保留常量仅兼容寄存器，不再强制 5 列）。
- `ThreeDay`：`labelWidth 44/38`、`tempWidth 44/40`、`glyphSize 24/20`、`rowHeight 40/36`、`rangeBarHeight 4` 保留（属尺寸 token）；行内垂直 padding 调 8dp。
- `Advice`：`tileHeight 88`、`iconSize 28`、`tileGap 8`、`columns 3/6` 保留；tile 内部水平 padding 改 0（内容左对齐网格列起点），垂直 padding 8dp。
- `Manage`：`cardHeight 112`、`corner 20`、`swipeRevealWidth 80` 保留；卡片内边距统一 16dp（横/纵）。
- `FifteenDay`：`trendHeight 112`、`rowMinHeight 64` 保留；行内垂直 padding 8dp，行外 `vertical = 0`，行间用 `divider` 或 0 间距。
- `Details`：`cellHeight 164`、`instrumentHeight 44`、`captionMinHeight 32` 保留。

### 2.3 文本角色映射（不改 TypeScale 字号，仅规范使用）

| 场景 | 角色 | 基准 | 策略 / 最大行 |
|---|---|---|---|
| 首页 Section 标签 | `Kicker` / `XinghouTypeScale.Kicker` | 12/16 SemiBold，0.7sp | SingleLineFit，1 行 |
| 3 日行标签 / 15 日行标签 / 管理卡标题 | `ItemTitle` / `RowTitle` | 16/22 SemiBold | WrapFirst（管理卡最多 3 行）；15 日行标签 `RowTitle` SingleLineFit 1 行 |
| 主信息标题（过程 headline / Sheet 内大标题） | `SheetTitle` | 20/26 SemiBold | WrapFirst，2 行 |
| 页面主标题 | `PageTitle` | 24/30 SemiBold -0.5sp | WrapFirst，2 行 |
| 正文 / 设置行 | `Body` | 15/22 Normal | WrapFirst，4 行 |
| 条件 / 预警正文 / 建议标签 | `Condition` | 14/20 Normal | WrapFirst，3 行 |
| 说明 / 元信息 / 日期 | `Caption` | 12/16 Normal | WrapFirst，3 行 |
| 标签 / 环境提示尾标 | `Micro` | 11/14 SemiBold 0.2sp | WrapFirst，2 行 |
| 数值：行内温度 / 范围 | `RowValue` / `NumericS` | 14/18 | SingleLineFit，1 行 |
| 数值：管理卡温度 | `CardTemp` | 26/28 Light | SingleLineFit，1 行 |
| 数值：仪表主值 | `Metric` | 30/34 Light | SingleLineFit，1 行 |
| Hero 标题/描述/状态/温度 | `HeroTitle/HeroCaption/HeroStatus/HeroTemp` | 见 Hero 规范 | SingleLineFit，1 行 + 高度预算 |

说明：`XinghouText` 作为所有自适应文本的入口；静态短文本可继续直接使用 `XinghouTypeScale`，但尺寸与对齐必须符合本表。

---

## 3. 通用组件规范

### 3.1 Hero（固定三段基线 + 高度预算）

- 高度：`max(屏高 × 0.38 / Compact 0.36 / 横屏 0.32, 竖屏 220dp / 横屏 176dp + 状态栏)`，上限 560dp；宽度 `min(屏宽, 720dp)` 居中，水平内边距 `pagePadding`（20/24）。
- 内部可用高：`H = Hero 高 - 状态栏 inset`；内容纵向 padding 顶 8dp、底 12dp → `Hc = H - 20dp`；固定间距 = 标题到描述 4dp、描述到温度弹性区至少 8dp、温度到状态 8dp。
- 文本预算：`availableForText = H - 40dp`（扣除上下 padding 20dp 与三个间距 4+8+8=20dp）；先计算 `minLine = minSp × lineHeight/fontSize`（按 density 换算 dp）与最小行盒 `titleMinBox = max(32dp, titleMinLine)`、`captionMinBox = max(18dp, captionMinLine)`、`statusMinBox = max(24dp, statusMinLine)`，`reservedMin = titleMinBox + captionMinBox + statusMinBox + tempMinLine`，`free = max(0, availableForText - reservedMin)`；各角色行高上限 = 最小盒/最小行 + `free × share`（title 6% / caption 4% / status 4% / temp 86%），再按 `toSp()/lineRatio` 收口 maxSp 并受 minSp 下限约束；四者上限之和 ≤ availableForText，保证任意字号不重叠。
- 垂直布局（`Column(fillMaxHeight)`，上下 padding 8/12）：
  1. 标题行：`heightIn(min = 32dp)`，左对齐；`HeroTitle`（`Modifier.weight(1f, fill = false)`）+ 8dp + 向下箭头 18dp；`maxWidth = contentWidth - 26dp`。
  2. 描述行：上间距 4dp，`heightIn(min = 18dp)`，`HeroCaption` 次色；`maxWidth = contentWidth`。
  3. 弹性留白：`Spacer(weight(1f))`，只吸收多余空间（负空间），不改变温度底基线。
  4. 温度区：`contentAlignment = BottomStart`，距状态带 8dp；`HeroTemp` 字重 Light，`maxSp = min(屏宽档位上限, TextBudget 高度上限)`，屏宽档位 78/86/94/104sp，横屏上限 64sp；最小 24sp。
  5. 状态带：`heightIn(min = 24dp)`，`HeroStatus` 主色；底边距 12dp 固定。
- 393×851dp 示例（状态栏 24dp，Hero 高 323dp）：标题行 y=8–40（绝对 y=32–64），描述 y=44–62（绝对 68–86），弹性留白 110dp，温度块 y=172–255（绝对 196–279），状态带 y=263–287（绝对 287–311），底距 12dp。温度底基线固定在状态带上方 8dp。
- 200% + 320dp：`H = 196dp`、`availableForText = 156dp`；最小保留 = 标题行盒 32（minSp 12sp 行 30）+ 描述 26.7 + 状态 22.9（HeroStatus minSp 8sp）+ 温度 46.2 = 127.8dp，余量 28.2dp 按 6/4/4/86 分配（温度约 +24.3dp → 上限约 70.5dp），四角色均不低于 minSp 且总和 ≤ 可用高，无重叠、不截断。
- 横屏：内容宽度上限 720dp 居中；温度上限 64sp；`Hero` 最低 176dp + 状态栏，并由预算保证不重叠。200% 时角色可缩至 minSp。

### 3.2 首页区块通用结构

每个首页区块作为**一个 LazyColumn item**，内部：

```text
Column(fillMaxWidth)
├─ SectionHeader(title, action?)
├─ Spacer(12dp)
└─ 内容
```

区块之间由 `LazyColumn(verticalArrangement = spacedBy(24dp))` 统一分隔；区块内部不再重复顶部 24dp 或底部 24dp 留白。

### 3.3 WeatherAlertCard（首页预警区）

- 区块：`SectionHeader("提示")` + 12dp + 卡片（C5 将在卡片上方/下方接入轮播指示条，C3 预留区域但不实现轮播）。
- 卡片：**无圆角容器**（保留现有柔和级别底色），左侧严重度色条 3dp 全高，内容区 padding `start=16, end=16, top=12, bottom=12`；`Row(IntrinsicSize.Min)`。
- 内容：标题 CardTitle 16/22 maxLines 2；4dp；元信息 Caption 12/16 maxLines 2；8dp；正文 Condition 14/20；8dp；行动建议 Condition 14/20 SemiBold（可选）；8dp；类型标签 Micro 11/14 次弱色。
- 对齐：全部左对齐到卡片内容左缘（色条右侧 16dp）；多行自动增高。

### 3.4 ThreeDaySection（3 日预报）

- 区块：`SectionHeader(title = "预报", action = 「15 日预报」入口)` + 12dp + 3 行 + 行间隔线 `divider`（不加额外上下 padding）。
- 行：`Column(heightIn(min = 40dp, compact 36dp))`；内部 Row padding vertical 8dp，`spacedBy(8dp)`；列：标签 `width(labelWidth 44/38)` 左对齐（ItemTitle SemiBold maxLines 2）、天气图标 24/20、条件 `weight(1f)` Condition maxLines 2、低温 `width(tempWidth 44/40)` RowValue 右对齐次色、高温同宽 RowValue 右对齐主色 SemiBold；`TempRangeBar` 高 12dp（轨 4dp）占整行；底部 8dp。
- 移除旧「查看 15 日天气预报」底部整行（`Alignment.CenterEnd`）与底部条发丝线；15 日动作在 SectionHeader 右侧，热区 48dp。
- 320dp：标签 38、温度列 40、图标 20；条件列仍保留至少 1 字宽并最多 2 行；200% 时行高随文字增高。

### 3.5 HourlySection（24 小时逐时）

- 区块：`SectionHeader("逐时")` + 12dp + 横向滚动画布。
- 列宽：`gap = 8dp`，`minCol = 62dp`，`visibleColumns = ((contentWidth + gap) / (minCol + gap)).toInt().coerceIn(4, 7)`；`columnWidth = (contentWidth - gap*(n-1))/n`；实际：320 → 4 列，393 → 5 列，≥600 → 7 列。
- 行高：时间行（RowLabel 行高 `toDp()+2`）、曲线带 44dp、温度行（RowValue 行高 `toDp()+8`）、间距 8dp、图标 24dp、风行（RowMeta 行高 `toDp()+4`，无风时 0）、列顶 padding 2dp + 底 8dp；列内不支持换行，文本均居中 SingleLineFit，`maxWidth = columnWidth*0.94`（风 0.80）。
- 曲线绘制：`bandTop = 时间行高 + 2dp`（C1 修正保留）；圆点 2dp、线宽 1.6dp、色值沿用。
- 对齐：列文本居中（允许例外）；整块左缘对齐 pagePadding。

### 3.6 ProcessCard（过程摘要）

- 区块：`SectionHeader(title = summary.title)`（4 字类别直接作为标签，如「降水过程」）+ 12dp + `SheetTitle` 20/26 主色 headline + 8dp + `Caption` 12/16 次色说明（可多行）。
- 删除旧顶部 `Hairline(hairlineStrong)` 与旧 Kicker；无过程时不占位（保持现有 `processSummary() == null` 逻辑）。

### 3.7 InstrumentGrid（当前观测）

- 区块：`SectionHeader("观测")` + 12dp + 2×2（内容宽 ≥540dp 时 4 列）网格，行/列 gap 24dp。
- 格：`heightIn(min = 164dp)`，`fillMaxHeight()` 同行等高；无卡片背景；顶部 `hairlineStrong`；12dp；标题行：14dp 图标 + 8dp + Caption SemiBold 次色 maxLines 2；8dp；数值 Metric 30/34 Light maxLines 1；10→8dp；说明区 `heightIn(min = 32dp)`，逐行 Caption 12/16 次色 maxLines 2；`Spacer(weight(1f))`；8dp；仪表区 `fillMaxWidth().height(44dp)` 居中绘制（图形居中为允许例外）。
- 对齐：格标题/数值/说明左对齐到格左缘（格左缘 = 页面列起点）；仪表内部居中；说明长文使整行等高增长，仪表仍贴底对齐。

### 3.8 LifeAdviceSection（生活建议）

- 区块：`SectionHeader("建议")` + 12dp + 3 列（内容宽 ≥540dp 时 6 列）网格，gap 8dp。
- Tile：`heightIn(min = 88dp)`，内容**左对齐**（取消整格居中），内边距水平 0、垂直 8dp；图标 28dp + 8dp + 标签 Condition 14/20 主色 maxLines 3；整格可点击（热区自然 ≥88dp）。
- 320dp：每格 (280-16)/3 ≈ 88dp，标签 4 字可两行完整显示；200% 标签最多 3 行。

### 3.9 FooterNote（数据说明入口）

- 位置：LazyColumn 最后一项，直接复用 `sectionModifier`（页面边距/最大宽）；高度 `heightIn(min = 48dp)`；**文本居中**（L2 用户确认，作为独立 footer 动作）；文字 Caption 12/16 `inkTertiary`；无额外垂直 padding；点击进入设置页。

### 3.10 PinnedBlurHeader（吸顶栏）

- 高度 56dp + `statusBarsPadding`；背景遮罩 canvas 96% + haze；内容宽 `min(屏宽, 720dp)`，水平 padding = `pagePadding`（宽屏 24dp）；左对齐 `PinnedTitle` 17/22 SemiBold + 4dp + 向下箭头 18dp；`onClick` 整栏 48dp+ 热区；文字溢出 Ellipsis（保持 C1 兜底）。

### 3.11 FloatingDock 与底部遮罩

- 遮罩：全宽 canvas 不透明，高 `dockOverlayHeight = 76dp`；Dock 内容在其内垂直居中：`padding(vertical = 12dp)`，按钮 52dp，胶囊 48dp。
- 布局：`Row(widthIn(max=420dp), fillMaxWidth, padding(horizontal=16dp), SpaceBetween)`；左管理圆钮 52dp、中指示胶囊（padding 水平 16dp、6dp 点 / 18dp 激活点，点间距 4dp）、右添加圆钮 52dp。
- 不新增文字标签；语义描述保持现文案（C6 改跟手进度）。

### 3.12 Sheet 壳与头部

- 拖拽区 24dp 高，拖拽柄 36×4dp，顶部圆角 28dp；`XinghouSheet` 最大宽 560dp 居中，`heightFraction` 上限与 `fillHeight` 机制不变。
- 内容底部留白由**壳单点提供**：`navigationBarsPadding()` + `LayoutTokens.sheetContentBottomPadding = 20dp`；各 Sheet 内容区移除自己的底部 24/16dp 叠加。
- 头部 `XinghouSheetHeader`：`heightIn(min = 52dp)`，`padding(start = 20dp, end = 8dp)`，标题 `SheetTitle` 20/26 SemiBold 左对齐 maxLines 2 权重 1，右侧关闭热区 48×48dp（20dp 图标）。
- Sheet 内边距：统一水平 `pageHorizontalPadding`（20dp）；内容不允许再各写 16/24dp 底部 padding。

---

## 4. 首页逐元素蓝图

### 4.1 393×851dp 基准（竖屏默认，pagePadding=20，内容宽 353）

| 顺序 | 区块 | 起始位置/间距 | 宽度/对齐 | 内部元素与关键尺寸 |
|---|---|---|---|---|
| 1 | Hero | y=0；高 0.38×851=323dp（最小 220，上限 560） | 全宽场景；前景内容宽 353，水平 padding 20 | 状态栏后：标题行（min 32）→4dp→描述（min 18）→弹性留白→温度（底对齐，上限 104sp，距状态 8）→状态带（min 24）→底 padding 12；三段基线固定，高度预算见 3.1 |
| 2 | 预警区（有非 persistent 预警时） | Hero 底 + 24dp | 内容宽 353；左对齐 | `SectionHeader("提示")` 20dp + 12dp + `WeatherAlertCard`（色条 3 + padding 16/12；标题/元信息/正文/行动/标签间距 4/8/8/8） |
| 3 | 3 日预报 | 前一区块底 + 24dp | 内容宽 353；左对齐；15 日动作右对齐于标题行 | `SectionHeader("预报", "15 日预报")` + 12 + 3×行（min 40/compact 36，行内 padding 8，列 gap 8，标签 44/图标 24/条件 weight/温度列 44/44，区间轨 12dp）+ 行间 divider |
| 4 | 24h 逐时 | +24dp | 内容宽 353；列内居中 | `SectionHeader("逐时")` + 12 + LazyRow：gap 8，minCol 62，5 列；列宽 64.2dp；行高 ≈140dp（时间/曲线 44/温度/8/图标 24/风/底 8） |
| 5 | 过程摘要（有过程时） | +24dp | 内容宽 353；左对齐 | `SectionHeader(summary.title)` + 12 + SheetTitle 20/26 + 8 + Caption 12/16 |
| 6 | 当前观测 | +24dp | 内容宽 353；2 列，列 gap 24 | `SectionHeader("观测")` + 12 + 2×2 格（格宽 164.5dp，min 高 164dp，顶部 hairlineStrong，内 12/8/8，标题 14 图标+8，数值 30/34，说明区 min 32，仪表 44 全宽居中） |
| 7 | 生活建议 | +24dp | 内容宽 353；3 列，gap 8 | `SectionHeader("建议")` + 12 + tile 宽 ≈112.3dp，min 高 88，内容左对齐（图标 28 + 8 + Condition 最多 3 行） |
| 8 | Footer | +24dp | 与内容同宽；居中（L2） | 高 ≥48dp，Caption 12/16 inkTertiary「数据说明」；Lazy contentPadding bottom=76+16+系统底部 inset |
| — | Dock/遮罩 | 贴屏底 | 遮罩高 76dp + 系统底部 inset；Dock 最大宽 420 居中居上于底部 inset | 左 52 管理圆钮 / 中 48 胶囊 / 右 52 添加圆钮；按钮距 Dock 上下各 12dp；最后内容到 Dock 上沿 16±4dp |
| — | 吸顶栏 | 滚动超过首屏阈值后显示 | 56dp + 状态栏；内容宽 ≤720，水平 20/24 | 左对齐地址 17/22 + 4dp 箭头 18dp |

> 注：上表 y 值为流式累计，实际 y 随预警/过程是否存在与文字换行自适应；区块间恒为 24dp、区块内 Header 到内容恒为 12dp。

### 4.2 320×568dp（Compact，pagePadding=20，内容宽 280）

| 区块 | 变化 |
|---|---|
| Hero | 高 max(0.36×568=204, 220)=220dp；温度上限 78sp；文本预算按 3.1 公式；标题/描述/状态单行自适应，不重叠 |
| 预警 | 卡片宽度 280；正文/元信息可多行，卡片增高；无水平挤压 |
| 3 日 | 标签 38 / 图标 20 / 温度列 40；条件列至少保留 48dp；行高 min 36 随内容增高；15 日动作仍在标题行右侧，48dp 热区 |
| 24h | 4 列，列宽 (280-24)/4=64dp；曲线/圆点/风行按列宽绘制；文本 SingleLineFit |
| 过程 | 单列全宽，标题/说明可换行 |
| 观测 | 2 列，每格 128dp；说明 2 行内；同行等高；200% 增高不重叠 |
| 建议 | 3 列，每格 ≈88dp；标签最多 3 行左对齐 |
| Footer | 居中（L2）；底部 padding = 76+16+系统底部 inset；最后内容到 Dock 上沿 16dp |

### 4.3 200% 字号（393 与 320）

- Hero：按 3.1 高度预算收口，标题/描述/状态/温度均保持单行完整；不出现与下方区块重叠。320+200% 四角色取 minSp 组合总高 ≤ 可用高。
- 3 日：行高随文字（标签/条件最多 2 行）自动增高；温度列 SingleLineFit 保持完整；区间轨始终跟随行宽。
- 24h：列宽保持，列内文字 SingleLineFit；24dp 图标不放大；行高按角色行高换算自动增高。
- 观测：格子 `heightIn(min=164)` + `IntrinsicSize.Min` 自动增高，说明逐行换行最多 2 行、不截断；仪表贴底。
- 建议：标签最多 3 行，tile 最小高 88 自动增高。
- 预警/过程/Footer：全文换行，无 maxLines 截断（预警正文不设 maxLines；卡片自动增高）。
- 底部：padding 不随字号变化，最后内容到 Dock 仍 16±4dp。
- 二级页/Sheet：容器不设固定高（除卡片最小高、Sheet 上限），全部随内容增高并可滚动。

### 4.4 横屏与平板

- 横屏：Hero 0.32×屏高、最低 176dp + 状态栏（200% 时按文本预算收口）；内容宽 ≤720 居中；24h 7 列；观测 4 列；建议 6 列；Dock 最大宽 420 居中；遮罩 76dp + 导航 inset。
- 平板（宽 ≥600dp）：`pagePadding = 24dp`，内容最大宽 720dp 居中；24h 7 列；观测 4 列；建议 6 列；管理/添加 2 列（管理双列卡片）；Sheet 最大宽 560dp 居中。

---

## 5. 二级页面蓝图

### 5.1 管理目的地（ManageDestinationsScreen）

| 区域 | 规格（393 / 320 一致；宽屏内容最大 840） |
|---|---|
| 顶部栏 | 水平 padding `pagePadding`，垂直 8dp，最小高 48dp；返回热区 48×48、图标 22；标题列左缘 = pagePadding+48：「目的地」PageTitle 24/30 SemiBold（最多 2 行）+ Caption 12/16「已添加 N / 10」；右侧「恢复默认」Button 14/20，热区 ≥48dp，与标题列间距 8dp |
| 搜索框 | 顶栏下 8dp；宽 = 内容宽（屏宽-2×pagePadding）；高 48dp；圆角 12dp；底 `plateRaised`，1dp `hairline`；放大镜 20dp 距左 16dp；输入文本 Body 15/22，左 padding 48dp（16+20+12），右 padding 16dp（有内容时 48dp 留给清除热区）；清除图标 18dp，48×48 热区贴右 |
| 结果/提示行 | 搜索词非空时：顶 8dp，左右 `pagePadding`，高 ≥24dp；左 Caption 12/16 次色「搜索结果：N 处」；空结果在列表区显示空态（不在该行重复「未找到」）。提示（notice）行：顶 8dp，Condition 14/20 statusWarn，左右 pagePadding |
| 列表 | LazyColumn contentPadding：左右 `pagePadding`，top 16dp，bottom = 24dp（无撤销条）/ `dockOverlayHeight + listBottomInset + cardInnerPadding + itemGap + rowGap = 128dp`（撤销条可见时，覆盖 100% 56dp 与 200% 两行约 120dp 总计，避免遮住末卡）；行距 12dp；<540dp 单列，≥540dp 双列（列 gap 12dp） |
| 管理卡片 | 最小高 112dp，圆角 20dp；选中左条 3dp 宽、上下 16dp、贴卡左缘；内容 padding 16/16；标题 ItemTitle 16/22 SemiBold 白色 maxLines 3；8dp；副标题 Caption 12/16 白 86% maxLines 3；右侧温度列 maxWidth 120dp、右对齐：CardTemp 26/28 Light（maxWidth 88）、8dp、RowLabel maxWidth 112；删除露出区宽 80dp、全高、右圆角 20、白字 Button（C4 改交互，C3 只统一尺寸/间距） |
| 空态 | 居中于列表区：padding vertical 32dp，Body 15/22 主色 + 8dp + Caption 12/16 次色 |
| 撤销条 | 贴底；左右 20dp（pagePadding），下 16dp（+导航 inset）；`heightIn(min = 56dp)`（200% 两行自动增高）；圆角 12dp；底部 control 94% + hairlineStrong；内 padding 16dp；消息 Body 15/22 maxLines 2 权重 1；右「撤销」Button 14/20 accent，热区 ≥48×48dp；间距 12dp |
| 恢复默认弹窗 | 保持现有 AlertDialog；标题 CardTitle、正文 Body、确认 accent、取消次色；文案在 C4 补齐清空项数 |

### 5.2 添加目的地（AddDestinationScreen）

| 区域 | 规格 |
|---|---|
| 顶部栏 | 与 5.1 同几何：返回 48/22，标题列左缘 pagePadding+48；「添加目的地」PageTitle 24/30 SemiBold maxLines 2 + Caption「已添加 N / 10」（满额 statusWarn，单行） |
| 搜索框 | 与 5.1 共用 `DestinationSearchField`（48dp/圆角 12/左 16/文本 48/右清除 48） |
| 提示行 | notice 顶 8dp，左右 pagePadding，Condition 14/20 statusWarn |
| 分组元信息 | 顶 12dp + 底 12dp，左右 pagePadding，Caption 12/16 次色：默认「推荐目的地」，搜索时「搜索结果：N 处」；左对齐 |
| 网格 | `LazyVerticalGrid(GridCells.Adaptive(120dp))`，左右 pagePadding，bottom 24dp（+导航 inset 由根处理），横纵 gap 12dp；320 → 2 列（每列 134dp），393 → 2 列（每列 170.5dp），宽屏更多列 |
| 卡片 | 最小高 56dp（随文字增高）；圆角 12dp；内 padding 横 16、纵 12；已添加：accent 16% 填充 + accent 85% 边 + SemiBold；可添加：plateRaised + hairline；不可用：plateRaised 55% + inkTertiary；文本 Body 15/22 maxLines 6 完整换行；无图标/无第二行/无对勾 |
| 空态 | 居中于内容区（允许例外）：padding vertical 32dp，Body 主色 + 8dp + Caption 次色 |

### 5.3 设置 / 数据说明（SettingsScreen）

| 区域 | 规格 |
|---|---|
| 顶部栏 | 与 5.1/5.2 同几何：返回 48/22；标题「数据说明」PageTitle 24/30 SemiBold 单行；无右侧动作；垂直 padding 8dp |
| 列表 | LazyColumn contentPadding：左右 `pagePadding`，top 16dp，bottom 32dp；区块间距 24dp |
| 分组 | `EditorialGroup`：Kicker 12/16 SemiBold 次色 + 底 8dp + `hairlineStrong` |
| 信息行 | 垂直 padding 12dp；左标签 32% Body 主色 + 8dp + 右值 68% Body 次色；可换行，顶对齐 |
| 设置行 | 最小高 52dp；垂直 padding 8dp；左标签 Body 主色（`weight(1f)`）+ 8dp + 右值 Body（可点击 accentFunctional / 只读 inkSecondary），右值最多 2 行、右对齐；整行可点击热区 |
| 说明/署名行 | 说明 Caption 12/16 次色，padding vertical 8dp；署名逐行 Caption 次色 padding vertical 8dp；可换行不截断 |

---

## 6. Sheet 逐元素蓝图

### 6.1 XinghouSheet 壳

- 遮罩 scrim 0.45；面板最大宽 560dp 居中贴底；顶部圆角 28dp；拖拽区 24dp（柄 36×4dp）；`heightFraction` 上限、`fillHeight` 保持。
- 底部：壳统一 `navigationBarsPadding()` + `sheetContentBottomPadding = 20dp`；内容区不再叠加 bottom padding。
- `XinghouSheetHeader`：最小高 52dp，start 20 / end 8；标题 SheetTitle 20/26 SemiBold 左对齐 maxLines 2（权重 1）；关闭 48×48 热区、图标 20dp。

### 6.2 15 日天气预报（FifteenDaySheet）

- 壳：`heightFraction = 0.94`，`fillHeight = true`；头部 52dp；内容纵向滚动，水平 padding `pageHorizontalPadding`，底部由壳提供 20dp（移除旧 `cardInnerPadding=16`）。
- 趋势带：高 112dp，宽 = 内容宽（左右 20dp）；内部图形上下留 8dp；高温实线 / 低温虚线、线宽 1.6dp、点 2.2dp；带下 8dp 进入列表。
- 行（统一两行布局，不按字号/宽度分支）：
  - 外容器：全宽，圆角 12dp；今天：accent 8% 底 + 1dp accent 32% 边；其它透明；点击整行展开/收起；行最小高 64dp，内边距垂直 8dp、水平 0（`clip/background` 与内容同宽对齐 pagePadding）。
  - 第一行：标签列 72dp（`RowTitle` + `RowLabel` SingleLineFit maxWidth 72）+ 8dp + 天气图标 24dp + 8dp + 条件 Condition 14/20 次色 `weight(1f)` maxLines 2；320dp 下条件宽 168dp，393dp 下 241dp。
  - 第二行（与第一行间距 8dp）：低温 RowValue 宽 80dp（左对齐）+ 8dp + 区间轨 `weight(1f)` 高 10dp + 8dp + 高温 RowValue 宽 80dp（右对齐 SemiBold）；320dp 下区间轨 104dp，80dp 可容纳 200% 下的负数与四位科学计数温度。
  - 展开区：顶 8dp，左缩进 80dp（72+8），使用 `FlowRow`（水平 gap 12dp、垂直 gap 8dp）承载夜间图标 18+Caption、风箭头 10+Caption、概率 Caption；320dp/200% 下自动换行而不逐字挤压，行高随内容增高。
  - 行间使用发丝线 `divider`（相邻行之间，左右与内容同宽）；昨日文字整体 60% 透明度。
- 200%：行高随文本增长；固定列内文本全部 `XinghouText` SingleLineFit（`RowTitle` min 11sp、`RowLabel`/`RowValue` min 10sp），标签/日期 72dp 与温度 80dp 在 200% 下可容纳常见与极端文本；条件最多 2 行完整换行，不截断关键文本。

### 6.3 生活建议 Sheet（LifeAdviceSheet）

- 壳：`heightFraction = 0.70`，内容可滚动；水平 padding 20dp；底部由壳提供 20dp（移除旧 `cardSpacing=24`）。
- 头部 52dp 后：`PageTitle` 24/30 主色（advice.label）；8dp；reason `Body` 15/22 次色；8dp；detail `Condition` 14/20 次色；16dp。
- 分隔线 `hairlineStrong`；12dp；三日列：`Row(IntrinsicSize.Min)`，列 gap 12dp，列间 1dp `divider`；每列 `weight(1f)` 内容**左对齐**：日期标签 ItemTitle 16/22 SemiBold（maxLines 2）→8dp→日期 Micro 11/14 次色→8dp→温度 Caption 12/16 次色（最多 2 行）→8dp→图标 28dp→8dp→建议标签 Condition 14/20 主色（maxLines 2，左对齐）；列内垂直 padding 8dp。
- 分隔线 `divider`；8dp；「数据说明」入口：48dp 高、左对齐 pagePadding、Button 14/20 次色/accent；可点击整行热区；底部壳 20dp。
- 200%：三日列仍等宽，内容换行增高，Sheet 内容滚动；不截断。

### 6.4 预警详情 Sheet（AlertDetailSheet，C3 仅统一间距，C5 重构多条）

- 壳：`heightFraction = 0.62`（C5 将按多条调整）；水平 padding 20dp；底部壳 20dp（移除末尾 24dp）。
- 头部 52dp 后：meta Caption 12/16 次色（类型 / 提前量 / 概率仅非空）；12dp；`hairline`；12dp；正文 Body 15/22 主色；12dp；行动建议 CardTitle 16/22 主色 SemiBold（仅非空）；12dp；「影响范围：当前目的地」Caption 次色；底部壳 20dp。
- 200%：全部换行，可滚动。

---

## 7. 状态与边界

- **无预警**：不渲染预警区块及 Header，后续区块紧接 Hero + 24dp。
- **无过程摘要**：不渲染过程区块，观测区块紧接逐时 + 24dp。
- **无生活建议**：不渲染建议区块（如数据为空），保持 Lazy 顺序。
- **空态/未找到**：管理/添加列表空态居中（允许例外），padding vertical 32dp；文案两级（主提示 Body + 说明 Caption）。
- **提示/错误（notice）**：Condition 14/20 statusWarn，左对齐，行高随文字换行，不覆盖搜索框。
- **加载态**（首页骨架保持现有实现，不在 C3 改动范围；C7 补骨架动效）。
- **200% 与横屏**：不得出现文字截断、覆盖、底部遮挡；关键文本（标题、条件、名称、建议、正文）只换行或按角色收口。
- **文案**：简体中文、无 U+00B7 间隔号、主界面无技术禁词；C3 不新增技术说明。

---

## 8. 改码文件清单与实施顺序（复核通过后执行）

1. **T3.2 Token 与底部**：`LayoutTokens.kt`、`ComponentTokens.kt`、`HomeScreen.kt`（`listBottomPadding = dockOverlayHeight + listBottomInset + navigationBottomInset`、Footer/遮罩、FloatingDock 同步底部 inset）、`FooterNote.kt`、`XinghouSheet.kt`（底部 padding 单点）。
2. **T3.3 首页层级**：`SectionHeader.kt`（改造并启用）、`HomeScreen.kt`（每个区块包 `SectionHeader` + 12dp）、`ThreeDaySection.kt`（移动作）、`ProcessCard.kt`（Kicker 并入）、`InstrumentGrid.kt`、`LifeAdviceSection.kt`（左对齐）、`WeatherAlertCard.kt`、`HomeHero.kt`（高度预算三段基线）。
3. **T3.4 全页收口**：`ManageDestinationsScreen.kt`、`AddDestinationScreen.kt`、`SettingsScreen.kt`、`FifteenDaySheet.kt`（统一两行布局、标签 72/温度 80、间距/对齐）、`LifeAdviceSheet.kt`、`AlertDetailSheet`（位于 `WeatherAlertCard.kt`）、`PinnedBlurHeader.kt`、`FloatingDock.kt`。
4. **T3.5 守卫**：
   - `audit_metrics.py`：断言 `dockOverlayHeight/listBottomInset/sheetContentBottomPadding/sectionLabelHeight` 存在、`listBottomPadding = dockOverlayHeight + listBottomInset + navigationBottomInset` 且不含 `fontScale`。
   - `audit_deep.py`：`SectionHeader(` 在首页 6 处使用（含 Process 复用）、无旧 `Alignment.CenterEnd` 3 日入口、无 `fontScale` 布局乘法、LifeAdvice 网格无 `CenterHorizontally`、Footer 居中（L2）、Sheet 无重复 bottom 24/16 叠加、15 日统一两行布局（无 `compactRow`/`longRowContent`，标签 72 / 温度列 80）与 `RowTitle`、Hero 预算 share 和为 1、6/10/14/18dp 间距扫描（剥离注释）。
   - 既有断言按新结构更新并验证能证伪旧实现。
5. **T3.6 截图/测量**：393/320/200%/平板/横屏全页（首屏 + 滚动到底），底部最后内容到 Dock 上沿 16±4dp；本次 AVD 崩溃导致无法采集，已记录并留待补拍，不伪造。
6. **T3.7 文档/审计/提交**：同步 `docs/03` 排版 2.0、`docs/10`、`README`、`docs/14`、`docs/17`、截图索引；两轮独立只读交叉审计；提交 `feat(ui): 统一观测台排版层级、间距与底部留白`（本地提交，不 push）。

---

## 9. 验收清单

- [x] 首页所有区块有且仅有一个 `SectionHeader`，左对齐到页面边距；无编号抬头、无装饰图标；3 日动作文案为「15 日预报」。
- [x] 全页对齐规则统一（除明确例外项）；无新的居中混用（首页 Footer 按 L2 居中）。
- [x] 非白名单的 6/10/14/18dp 间距清零；区块间距 24、Header→内容 12、行距 8、内边距 16。
- [ ] 底部留白：`listBottomPadding = dockOverlayHeight + listBottomInset + navigationBottomInset`，393/320/200% 实测最后内容到 Dock 上沿 16±4dp（公式与守卫已过，像素实测待补拍）。
- [x] Hero 三段基线固定，200% + 320dp 无重叠、无截断；温度底基线不随屏幕高度漂移（代码级高度预算校验）。
- [x] 15 日统一两行布局在 320/393/200% 下完整显示条件与温度（标签 72 / 温度 80 / 条件权重）；无按字号或宽度分支。
- [x] 管理/添加/设置标题栏与边距一致；生活建议/各 Sheet 左对齐与边距统一；Footer 居中（L2）。
- [x] Sheet 底部 padding 由壳单点提供，内容区无重复叠加。
- [x] 全部守卫/构建通过；两轮独立只读交叉审计无 P0/P1 遗留；无旧 BUG 回归（截图项待补拍）。
