# 目的地管理卡片气候样式拉伸：小米天气对齐审计（仅方案）

日期：2026-12-28
状态：已落地（含预警时间锚点与金星云层修复），交叉审计通过。

## 1. 现象与直接根因

截图显示管理页卡片中的云层/地平线明显被横向拉宽。代码根因：

- `SceneThumbnail.kt:71-78`：用「整屏竖屏比例」的 GL 定格帧（270×~585，aspect≈0.46）直接 `drawImage(dstSize = 卡片全尺寸)`（卡片约 343×140dp，aspect≈2.4），**非等比拉伸约 5 倍**。
- `WeatherSceneUi.kt:113-119`（`StaticSceneBackdrop`）：回退图 540×960（aspect≈0.56）同样用 `dstSize = 目标区域` 直接铺满卡片/局部，无 GL 或快照未就绪时也拉伸。
- `SceneHeroTransition.kt` 转场层：把整屏竖屏定格帧直接画进从卡片到 Hero 的插值矩形（`dstSize = rect 尺寸`），过渡期间同样非等比拉伸。
- `PageSwipeBackdrop.kt` 因源图与屏幕同为竖屏比例，当前未拉伸，但同样缺少统一的等比绘制约束。

这是回归性旧 BUG：之前多次只换图源/染色，没有建立统一的「等比覆盖裁剪」契约和静态守卫。

## 2. 小米天气 APK 审计（只读，18.0.1.4-R）

可恢复的实证集中在 GL 着色器与过扫描资产，而非 Dart 控件层：

- **卡片/城市背景为独立 GL 视口，而非把竖屏图硬拉到卡片**：
  - `libapp.so`：`calculateHomeLayout screenWidth:`、`CityManagerItemOpenGlBg======>`、`deleteMajesticWeatherCityEngine cityId`；每个城市项拥有自己的 OpenGL 背景引擎（与首页同源渲染器），按项目视图尺寸计算布局与投影。
- **宽幅背景采用“等比撑满 + 过扫描 + 顶部对齐”，不是 2D 非等比拉伸**：
  - `flutter_opengl/assets/cloud_lite_vertex_shader_pad.glsl`：
    - 注释明确“图片资源宽高比 `float imageAspect = 3.08;`”“保持比例撑满窗口”；
    - `tPosition.y *= screenAspect / imageAspect;`（按屏幕比例修正纵向，保持等比）；
    - `float scale = max(1.7 / screenAspect, 1.0);` + `tPosition.xy *= vec2(scale, scale);`（统一放大 1.7 倍做中心过扫描，防边缘露底）；
    - `tPosition.y += (1.0 - 1.7 / imageAspect);`（靠顶显示）。
  - 对应 `assets/pad/*_{light,dark}.webp` 实查尺寸 `1080×350`，宽高比 `3.086`，与着色器 `imageAspect = 3.08` 一致；另有常规竖屏版供首页使用。
- **天空/云层按真实视角投影，不按矩形拉伸**：
  - `bg_sky_city.glsl` 通过 `FrustumA/FrustumC` 计算俯仰角 `theta`，再映射到 `SkyView` 纹理的 v 坐标（地平线附近压缩更多纹理），是对应城市视角的球幕采样。
- 限制：Dart AOT 已混淆，无法恢复其卡片具体 `BoxFit`/Widget 代码；以上为着色器与资产层面的高置信度事实。对齐结论：**宽幅卡片应使用为该宽高比渲染/裁切的画面，而不是把整屏竖图直接填满卡片。**

## 3. 对齐方案

### 3.1 统一等比绘制契约（P0，先止血）

新增公共绘制函数（建议放 `core/weatherscene` 绘制工具或 designsystem）：

- `cropRectForAspect(srcW, srcH, dstW, dstH, anchorY = 0.5f)`：按 `scale = max(dstW/srcW, dstH/srcH)` 计算源裁剪矩形，保证源裁剪宽高比 == 目标宽高比；支持顶部对齐（`anchorY=0f`）或居中。
- `DrawScope.drawImageCover(image, dstRect, anchorY, alpha, filterQuality)`：内部只传等比裁剪后的 src 区域，**禁止非等比 dstSize**。
- 应用到所有气候图绘制点：
  1. `SceneThumbnail` 快照；
  2. `StaticSceneBackdrop` 回退叠加图（卡片模式用 cover；整屏回退保持原比例）；
  3. `SceneHeroTransitionOverlay` 转场定格帧（卡片/中间矩形用 cover）；
  4. `PageSwipeBackdrop` 统一走 cover（保持屏幕比例，行为不变）。

### 3.2 卡片专用宽幅定格帧（推荐，视觉对齐小米）

仅中心裁剪整屏竖图会导致卡片只看到很窄一条天空，构图与首页不一致。推荐：

- 用现有 `SceneSession.requestSnapshotFor(plan, width, height, heroFraction)` 渲染**卡片宽高比**的离屏帧：
  - 尺寸按卡片实际宽高比生成（如 360~384 宽，高按卡片比例，约 0.2MB/张）；着色器 `uAspect = width/height` 会自然生成宽幅构图的云层平铺、太阳位置、气体带纹；
  - 增加“无底部渐隐/不透明”定格模式（避免卡片底部被夜景色渐隐吃掉；可用 uniform 或在渲染参数中显式关闭 fade/scrim），卡片仍由卡片自身黑色渐变保证文字对比；
  - 缓存键已包含 `plan + 宽高 + heroFraction`，可直接区分竖屏/卡片两种帧；管理页预取可视卡片宽幅帧，缓存上限维持 6 张（卡片帧更小）。
- 无 GL/STATIC 回退：`StaticSceneBackdrop` 用 `drawImageCover` 覆盖裁剪，不再拉伸；可接受构图裁切但比例正确。

### 3.3 转场用图约定

- 管理卡片 → 首页：过渡层在卡片阶段使用**卡片宽幅帧**，按中间目标矩形 `drawImageCover` 等比裁剪；进入 Hero 阶段后交叉淡入「首页顶部 Hero 裁剪帧」（从整屏帧按 `heroFraction` 顶部裁剪，比例与 Hero 矩形一致），避免从卡片宽幅帧硬拉到首页比例。
- 首页 → 管理收起：反向使用首页 Hero 顶部裁剪帧 → 目标卡片宽幅帧 cover 裁剪。
- 不在过渡期间改变图像宽高比，只改变裁剪窗口/位置与圆角。

### 3.4 其他补充

- 卡片快照预取与现有 `WeatherSceneSnapshotCache` 共用串行队列，避免点击时现渲染掉帧。
- 文字对比仍由卡片自带黑色纵向渐变承担；宽幅渲染避免把首页底部渐隐压进卡片。
- 不引入真实图片素材，不复制小米私有 shader/资产；仅对齐“按视口比例渲染/等比裁剪”的工程原则。

## 4. 验证与守卫（落地阶段）

- 纯函数单测：`cropRectForAspect` 在竖图→宽卡片、竖图→Hero、宽图→宽卡片、极小尺寸下，源/目标宽高比一致、居中/顶部锚点正确、不越界。
- 静态守卫：
  - `SceneThumbnail` / `StaticSceneBackdrop` / `SceneHeroTransitionOverlay` / `PageSwipeBackdrop` 必须走统一 cover helper，禁止 `dstSize = 容器全尺寸` 直接绘制竖屏定格帧/叠加图；
  - 管理页 `SceneThumbnail` 必须请求卡片宽高比帧（宽/高由卡片尺寸推导），缓存键含尺寸；
  - 回归测试截图检查：卡片内圆/云层/气体带纹不再横向拉宽；转场中间帧无拉伸。
- 实机/模拟器截图：管理页卡片网格（1 列与 2 列）、进入/退出过渡中间帧、横滑背景，均使用真实场景数据，归档到新截图目录。

## 5. 分批建议

- **A（P0）**：新增等比裁剪 helper，修 `SceneThumbnail`（先对现有竖屏快照 cover 裁剪止血）、`StaticSceneBackdrop` 回退图、`SceneHeroTransitionOverlay` 中间帧。
- **B（P1）**：卡片宽幅定格帧渲染（含不透明/无渐隐参数、缓存键与预取），转场改为卡片宽幅帧 + Hero 顶部裁剪帧衔接。
- **C（P2）**：补纯函数单测、静态守卫、模拟器/实机截图与文档更新，全量 `verify_all` 后提交。

## 6. 拍板结论

1. **卡片画面方案**：采纳 A——`cardSnapshotSize` 按卡片实际宽高比（约 3.06）用 GL FBO 渲染宽幅定格帧。
2. **卡片无渐隐模式**：采纳 A——`opaque = true` 将 fade/scrim 窗口移出可见范围，输出不透明场景帧，卡片自带黑色渐变承担文字对比。

## 7. 落地与交叉审计

- **等比绘制契约**：`SceneImageDraw.kt` 提供 `cropRectForAspect` / `drawImageCover`；`SceneThumbnail`、`StaticSceneBackdrop`、`SceneHeroTransitionOverlay`、`PageSwipeBackdrop` 全部走 cover，禁止把竖屏定格帧直接铺满宽幅矩形。
- **转场衔接**：卡片宽幅不透明帧与整屏 Hero 顶部裁剪帧按进度交叉淡入，矩形插值期间始终等比覆盖裁剪。
- **预警时间锚点**：`alertMetaParts` 以 `validFromMillis` 为起点，预测型显示「HH:mm 预计生效」、已发生显示「已生效」、长期/常驻显示「持续生效」「常驻」，不再把进入页面时的生成时间显示成「HH:mm 更新」。
- **金星云层与叠加图**：确认 `build_weather_assets.py` 软边窗口初值为 255 且边界 `continue` 留下全不透明像素，形成矩形硬切线；改为从 0 起步并重烘焙 11 张叠加图与清单。金星 GL 云系新增 `CloudMorph.VENUS_DECK` / `applyVenusDeck`（纬向超自转硫酸云带 + 多级湍流），替代低频云片放大形成的椭圆雾块。
- **守卫与验证**：`audit_weatherscene.py` 新增等比裁剪、卡片宽幅不透明帧、预警时间锚点、金星云幕与软边窗口守卫；`WeatherSceneModelTest` 补 `cropRectForAspect` / `cardSnapshotSize` 与金星云型断言，`AlertPresentationTest` 补预测生效/已发生/常驻断言。`verify_all.py` 全绿（Python 73、audit_v10 123、audit_deep 175、audit_weatherscene 54、JVM 257/0）。
- **模拟器实机截图**：`build/aspect_verify/`（真实数据，无注入）——管理页 4 张卡片云带/星空比例正常、金星首页为连续纬向云带、预警元信息显示「常驻」「持续生效」而非入口时间。
