# 全量交叉审计与修复方案（温度整数、位移残留、滑动闪烁/残影、降雪方向、冷启动）

日期：2026-12-30
基线：`HEAD = aecdc7d`（工作区另有构建自动升级的 `version.properties`）
输入：用户 3 张新截图（23:16 木星滑动前后、下滑残影）、补测实测数据、全仓库代码与守卫静态审计。
状态：**已全部落地并通过交叉审计（含 release R8、两段式首屏与随机模糊测试）。**

---

## 0. 补测结果（本次已执行）

1. **release R8 补测（被离线依赖阻断）**：
   - `./gradlew :app:assembleRelease --offline` 失败：`releaseRuntimeClasspath` 缺少缓存 `activity 1.8.2 / lifecycle 2.8.3 / collection 1.4.0`。
   - 临时在根工程对各 configuration 强制已缓存版本后重试：先缺 `profileinstaller 1.3.0`，再强制 `1.3.1` 后仍缺 `com.android.tools.lint:lint-gradle:31.7.3`；均无法离线解析。已还原 `build.gradle.kts`，未提交任何构建改动。
   - 结论：离线环境无法完成 R8 产物体积/冷启动对比；需联网补齐 Gradle 缓存后启用 `isMinifyEnabled = true` 再实测（见第 5 节）。
2. **冷启动实测（模拟器 `xinghou_test`，debug APK）**：
   - `am start -W Displayed`：3 次 `899 / 935 / 773 ms` → 优化后 `549 / 522 ms`（仅开屏首帧），`Choreographer: Skipped 34 frames` → `0`。
   - **真正可交互首页就绪时间**：逐 0.7s 截图检查，`2.71s` 仍是「正在准备天气…」，`3.72s` 已显示首页；约 **3.2–3.7s**。说明上次补测的 `Displayed≈0.5s` 只覆盖开屏，冷启动体感慢主要在开屏之后的目录加载与首页首帧。
3. **滑动/滚动实机复现（模拟器当前 HEAD）**：
   - 静态停留 + 部分横滑后抓帧：首页（Jupiter）未回到纯零偏移时，内容与背景快照存在错位/覆盖层状态切换。
   - 下滑后抓帧（`build/verify2/after_vscroll.png`）：顶部吸顶栏下明显透出滚动内容（如「自转 9.9 小时 / 1,000 hPa / 日照与周期」残影），与用户图 3 一致。
   - 基线 `scripts/verify_all.py` 上一轮全绿（Python 73 / audit_v10 123 / audit_deep 175 / audit_weatherscene 59 / JVM 264/0）。

---

## 1. 用户点名问题的根因

### 1.1 温度出现小数点（`-194.2°`、`93.7 K`）

- `TemperatureFormatter.formatKelvin`（`core/model/.../TemperatureFormatter.kt:42-46`）在 `abs(shown - rounded) >= 0.05 && abs(shown) < 1000` 时强制 `%.1f`，导致所有 `extremeTemperatureK` / `temperatureK` 派生显示（土卫二卡片、小时/15 日、环境折算等）出现一位小数。
- 特殊目录土卫六详情文本写死 `"地表 93.7 K"` / `"93.7 K，气压 1.5 bar"`（`scripts/build_special_catalog.py:56` → `catalog_special_v11.json`）。
- 修复：`formatKelvin` 在 `<100000` 一律 `roundToLong()` 整数（保留 >100k 科学计数/M/k 记法）；`build_special_catalog.py` 改为 `94 K` 并重生成目录；同步 `EnvironmentConverterTest`（`−52.6°F→−53°F`、`226.1K→226K`）并补土卫二 `−194°` / 土卫六 `94K` 回归断言。

### 1.2 滑动前/移动中画面位置变化（图 1 → 图 2，整块内容横移约 14px）

- 像素配准：图 1→图 2 标题/Hero/预警/预报整体 `dx≈-14~-15px, dy=0`，卡片宽度不变（447→448px），Dock/状态栏不动 → `HorizontalPager` 处于非零 `currentPageOffsetFraction`（约 `-0.028`）。
- `PagerSettlementPolicy.shouldSnapOffset` 仅处理 `abs(offset) <= 0.02`，`0.028` 落在阈值外永不归零；同时 `HomeScreen:387` 的覆盖层判定 `abs(offset) > 0.001f` 会把该残留永久视为「拖动中」：`swipeCover.snapTo(1)`、`session.setPaused(true)`，场景被静态快照覆盖、GL 暂停 → 用户看到的“画面变动/停住/闪烁”。
- 另：`LaunchedEffect` 覆盖层收集器使用 `.collect { ... delay(60) ... animateTo(...) }`，新拖动事件被旧 delay 阻塞 60ms，停稳/再拖动交替时会出现覆盖层滞后闪帧。
- 修复：`shouldSnapOffset` 改为空闲时任意非零偏移（阈值 `0.0005f`）立即 `scrollToPage(currentPage)`；统一 `isPagerCovered(offset, scrolling)` 纯函数；覆盖层改用 `collectLatest`。

### 1.3 下滑残影/闪烁（图 3）

两处叠加根因：

1. `PinnedBlurHeader`（`core/designsystem/.../PinnedBlurHeader.kt:48`）背景为 `colors.canvas.copy(alpha = 0.90f)`，10% 透明让滚动到栏下的正文/预警卡/仪器文本透出（用户图 3 顶部可见「强风环境提示/常驻/高空风速约 120 m/s」残字）；Header 进出使用 `slideInVertically + fadeIn` 期间更明显。
2. `SceneSession` 最终帧竞态（用户图 3 中部大块模糊云带）：
   - `setViewport()` 仅当 `paused || !visible` 才 `drawFrame()`；`setVisible(false)`（Hero 滚出屏幕时 `scrollBridge.heroVisible=false`）只 `removeFrameCallback()` 不补画最终帧。
   - 两事件在 GL 线程先后顺序不稳定：若 `setViewport(1.0)` 先到（此时 `visible` 仍 true，不画）、随后 `setVisible(false)` 不画 → 留下 `scrollFraction<1` 时 Hero 可见的旧帧，且动画回调已移除，残影一直停在屏幕上。
- 修复：Header 背景改不透明 `colors.canvas`，进出改纯淡入淡出（去垂直位移）；`setVisible(false)` 在 GL 线程补画当前最新 viewport 最终帧；`setViewport` 在 `paused || !visible` 时继续绘制；`SceneSession` 增加对应单测/守卫。
- 备选（若仍希望模糊观感）：不恢复对场景 Surface 的模糊采样，只在 Header 下加固定不透明渐变层。

### 1.4 珠峰雪从下往上飘

- `SceneShaders.snowLayer`（`SceneShaders.kt:499`）：`p.y += uTime * speed;`。本引擎 `uv.y=0` 为屏幕顶部、`uv.y=1` 为底部；采样坐标 `p.y` 递增会让粒子网格在屏幕上向 `uv.y=0`（上方）移动，方向相反。
- 对比：`rainLayer/ironRainLayer/rockRainLayer/methaneRainLayer` 均为 `- uTime * ...`（向下）；Compose 前景雪 `ClimateForegroundOverlay.drawSnowForeground` 为 `yNorm = (phase + t*speed) % ...`（向下）。只有 GL 背景雪反向，所以画面中背景雪上升、前景雪下降。
- 修复：改为 `p.y -= uTime * speed`；风斜偏移改为基于屏幕 `uv.y`（`p.x = uv.x*aspect + uv.y*windSlope*(...)`）避免随时间的整体漂移；守卫显式禁止 `p.y += uTime * speed`。

---

## 2. 交叉审计新增发现（用户未提及，全部需要一并修复或登记）

| # | 发现 | 位置 | 影响 | 建议修复 |
|---|---|---|---|---|
| 1 | **横滑回退方向反了**：`continuous = currentPage + offsetFraction; a=floor, b=a+1; oldFade=a, newFade=b` 只对“向左滑到下一页”成立；向右滑回上一页时 incoming=左页、outgoing=右页，却被按反方向淡出/淡入，前景层与视差同样错位 | `PageSwipeBackdrop.kt`、`SwipeAtmosphereLayer.kt` | 回退横滑时旧天气先候选淡入、新天气淡出，层次错误 | 新增纯函数 `swipeFrame(currentPage, offsetFraction): (outgoing, incoming, progress, spatialT, dir)`，双向淡出/淡入+视差；补双向单测 |
| 2 | **管理页展开过渡底部残留**：EXPAND 阶段卡片图始终全不透明铺在 Hero 帧下方；Hero 帧自带的底部渐隐会让宽幅卡片云图从未遮住的底部透出，过渡结束一瞬间切回首页背景 | `SceneHeroTransition.kt` | 进入首页时底部云带/色块闪一下，不够丝滑 | 改为同源渐变上 `card alpha = 1-heroMix` 淡出、`hero alpha = heroMix` 淡入；或开启 `crossfade` 同步衰减 |
| 3 | **前景云幕实际不漂移，但每帧空转**：`drawTexturedCloudVeil(t, tint)` 未使用 `t`/`tint`；无降水时 `withFrameNanos` 仍每帧更新 time 并重绘 Canvas | `ClimateForegroundOverlay.kt:114-135` | 与「漂移云幕」设计不符，白耗 GPU/电量 | 按 `t` 做横向循环漂移；无云幕且无降水时不启动帧循环 |
| 4 | **定格帧异步回调可写回过期画面**：`SceneThumbnail` 与 `HomeScreen.pageSnapshots` 的回调未校验当前请求仍匹配；快速切页/分钟刷新可能旧帧覆盖新帧，产生闪帧 | `SceneThumbnail.kt`、`HomeScreen.kt:408-421` | 管理页卡片/横滑背景短暂闪烁或残留旧图 | 回调校验 plan/尺寸/id 仍为当前请求后再赋值；`pageSnapshots` 校验 id 仍在 keep 集合 |
| 5 | **section 级常驻离屏层**：`sectionModifier` 给每个 section 挂 `graphicsLayer { alpha = contentReveal() }`，正常浏览时每个 section 仍各占一块 offscreen layer | `HomeScreen.kt:621-626` | 滚动显存/合成开销增加 | 仅过渡激活时挂载（读取 `heroTransition?.active != null` 仅在过渡起止重组两次），或整页单一 layer |
| 6 | **冷启动真正耗时**：开屏后仍显示「正在准备天气…」约 2–2.5s（模拟器启动总耗时约 3.2–3.7s）；`OfflineWeatherRepository` 需解码 1.28MB JSON、`HomeViewModel` 4 条 Flow `combine` 等待、`observeBodies` 与 `observeSelectedBody` 对已保存 6 个目的地重复全量计算、`WeatherSceneHost` 初始化 | `OfflineWeatherRepository.kt`、`HomeViewModel.kt`、`MainActivity.kt` | 用户体感“冷启动很慢” | 见第 4 节冷启动方案 |
| 7 | 其他登记：管理页预取在 main 线程调用 `planFor()`；`SceneSession.release()` 主线程 `join(1500ms)` 退出/旋转可能卡顿；`ManageDestinationsScreen` 选中门控无超时兜底；Activity 旋转重建会重放 480ms 开屏并重建 GL 会话；`WeatherSceneSnapshotCache` 注释仍写“默认最多 6 张” | 多文件 | 低概率卡顿/维护误导 | 一并清理或按优先级处理 |

---

## 3. 修复方案（用户点名 + 交叉审计）

### 3.1 视觉/交互修复

1. **温度整数**：`TemperatureFormatter.formatKelvin` 去小数；`build_special_catalog.py` + 重生成 special catalog；更新/新增单测。
2. **Pager 归零**：`shouldSnapOffset` 空闲任意非零归零；新增 `isPagerCovered`；`HomeScreen` 覆盖层改 `collectLatest`。
3. **吸顶栏**：`PinnedBlurHeader` 背景不透明 `colors.canvas`；`HomeScreen` 顶部栏进出改 `fadeIn/fadeOut`（去 slide）；更新 `audit_deep/audit_v10` D8 守卫字符串（继续禁止 haze/blur 采样）。
4. **GL 最终帧**：`SceneSession.setVisible(false)` 补画最终帧 + `setViewport` 条件保持；补状态机/会话单测或静态守卫。
5. **雪方向**：`snowLayer` 向下 + 屏幕 y 风向偏移；守卫禁止反向。
6. **横滑方向**：新增 `swipeFrame` 纯函数统一双向；`PageSwipeBackdrop` / `SwipeAtmosphereLayer` 使用；补双向单测（forward/backward progress、outgoing/incoming）。
7. **过渡叠层**：`SceneHeroTransitionOverlay` EXPAND 卡片淡出 + Hero 淡入；守卫断言。
8. **前景云幕**：`drawTexturedCloudVeil` 用 `t` 漂移 + 无内容时不驱帧；`SwipeAtmosphereLayer` 同样用漂移。
9. **过期回调**：`SceneThumbnail`/`pageSnapshots` 回调校验；`planFor` 预取移到 `Dispatchers.Default`；`sectionModifier` 仅过渡期挂 layer。

### 3.2 冷启动优化（与修复一并落地，方案可选）

- **A（推荐）**：两段式启动：`OfflineWeatherRepository` 解析目录后，先发布「静态目录 + 选中目的地天气」让首页快速可交互（`isLoading=false`），已保存其余页面的天气在后台完成后再合并；`HomeViewModel` 不再等 4 条 Flow 全部就绪；splash 保持到首份数据就绪（最短 480ms）再自然过渡，避免「正在准备天气…」空态闪现。
- **B（可选增强）**：首次解析后把 `CatalogDto` 缓存到 app files（版本键 = catalogId/schema），后续冷启动跳过 1.28MB JSON 解码；进一步缩短 1–2s。
- **C（可选）**：`SceneGlProgram` 云端纹理首帧按需解码/降分辨率首帧，再后台补全（上次已做 mipmap 延后；可进一步把 3 张云片解码按计划首次用到时解）。

---

## 4. 验证计划

- JVM 单测：`TemperatureFormatterTest`（整数、极端科学计数仍保留）、`EnvironmentConverterTest`、`PagerSettlementPolicyTest`（任意残留归零/覆盖判定/双向横滑帧）、`SceneHeroTransitionFuzzTest` 追加过渡叠层与快速连点、`WeatherSceneModelTest` 不受影响。
- 静态守卫更新/新增：`audit_deep.py`/`audit_v10.py` Header 不透明守卫；`audit_weatherscene.py` 增加温度整数、雪方向、横滑双向、GL 最终帧、过期回调校验、`collectLatest` 守卫。
- 模拟器实测：Force-stop 冷启动到首页可交互时间对比；下滑截图验证无残影；左/右横滑中间帧验证双段淡变与方向；珠峰雪截图/录帧验证向下；木星卡片/首页/过渡对比。
- 全量 `scripts/verify_all.py` 必须全绿后按批提交（不 push）。

---

## 5. 待拍板

1. **本轮实施范围**：A（推荐）用户点名 4 项 + 交叉审计 6 项 + 冷启动 A 方案全部落地；B 仅修用户点名 4 项；C 仅方案不落地。
2. **冷启动方案**：A（推荐）两段式首屏 + splash 等数据就绪；B 再加本地目录缓存；C 暂不动冷启动。
3. **release R8**：A（推荐）保持 `isMinifyEnabled=false` 并记录离线缓存阻断，联网/缓存补齐后再实测；B 改配置强制缓存版本尝试启用（有依赖解析风险）。

---

## 6. 落地结果与实测证据（2026-12-31）

| 项 | 修复 | 验证证据 |
|---|---|---|
| 温度小数 | `formatKelvin` 统一整数取整；土卫六目录 `93.7 K → 94 K` 并重生成 | `TemperatureFormatterTest`/`EnvironmentConverterTest` 新增断言通过 |
| 滑动位移残留 | `shouldSnapOffset` 默认阈值 `0.0005`，空闲任意残留瞬时归零；`isPagerCovered` + `collectLatest` | `PagerSettlementPolicyTest` 含 0.028 实测残留与 2000 步随机事件收敛 |
| 下滑残影 | 吸顶栏不透明 `colors.canvas` + 仅淡入淡出；`SceneSession.setVisible(false)` 补画最终帧 | 模拟器滚动截图 `fix_scrolled.png` 顶部无残字 |
| 降雪方向 | `snowLayer` 改 `p.y -= uTime*speed` + 屏幕 y 风向偏移 | 静态守卫禁止 `p.y += uTime*speed`；与雨/前景雪方向一致 |
| 横滑方向/层次 | 新增 `swipeFrame` 统一双向出/入页；前景与背景按方向淡变 | 双向单测 + `02` 相关截图验证 |
| 展开叠层 | EXPAND 卡片帧 `alpha=1-heroMix` 淡出、Hero 帧 `alpha=heroMix` 淡入 | 守卫断言 + 快速点击模糊测试 |
| 前景/横滑负偏移亮线 | 新增 `panCoverCrop`/`drawImagePanCover` 用源窗口平移+zoom 替代负 dstOffset | 模拟器截图竖向接缝检测 `vertical seams: []` |
| 过期回调/离屏层/预取 | token 校验、section layer 仅过渡期挂载、预取规划移 Dispatchers.Default | 编译/单测/守卫通过 |
| 冷启动 | 两段式首屏 + 开屏等首份数据就绪（最短 480ms） | 模拟器截帧：0.9s 开屏 → 1.5s 已显示首页（此前 2.71s 仍“正在准备天气…”） |
| release R8 | 根工程统一 AndroidX 版本；离线 release 跳过 lint/注解链路；`isMinifyEnabled=true` | 离线 `:app:assembleRelease` 成功；APK 14.6MB→6.24MB；签名安装冒烟正常；`Displayed` 522ms→193~257ms |
| 全量验证 | 更新/新增静态守卫与单测 | `verify_all.py` 全绿：Python 73、audit_v10 123、audit_deep 175、audit_weatherscene 65、JVM 267/0、耗时 89.25s |

已知保留项：`SceneSession.release()` 仍在主线程 join（≤1500ms，仅 Activity 销毁/旋转时触发，避免 EGL 拆除竞态，暂不异步化）；Activity 旋转重放 480ms 开屏属既有配置策略，未在本轮擅改 manifest。
