# 气候特效交叉审计与实现设计（2026-12-27）

路径分类：架构级（跨 domain 天气状态机、scene 三渲染路径、Compose 文字叠层、静态守卫与实机验证）。
范围：云、降雨、降雪、雷电的触发条件与视觉表现；前景云/雪覆盖温度文字的层级；与本地小米天气 APK 的实现对照。不新增音频、振动、天气图标或页面。

## 1. 审计结论

### 1.1 雷电
- 地球离线天气状态机 `ClimateEngine.earthDayState` 只会生成 `晴间多云 / 降雪 / 小雨 / 阴 / 多云 / 晴` 六种条件，**不存在任何含「雷」的条件**；因此地球 `ScenePhenomena.lightning` 恒为 0，AGSL/GLES/软件回退三路径的地球闪电分支永远不会执行。
- 金星硫酸云闪电分支检查 `uPhenomena2.x`，但 `scenePhenomenaFor(VENUS_CLOUD, "硫酸云")` 只置 `sulfuric=1`、`lightning=0`，该分支同样是死代码。
- AGSL 气态云海 `DECK_AGSL` 的闪电条件是 `uStyle < 0.5 || (3.5 < uStyle < 4.5) || uStorm > 0.72`，**与 `uPhenomena2.x` 无关**：木星/热木星/部分风暴在没有雷雨条件时也常驻闪烁；GLES/软件回退气态云海则未按同一条件门控。这是三路径不一致，也是“云层打雷奇怪”的直接来源。
- 闪电公式本身是三路径各写一套的全屏移动正弦亮带（`sin(uv.x * 14 + t * ...) ^ 20`），不是云内局部的击穿闪光，且随屏幕横向扫过，观感像扫描线而非闪电。
- 真实口径：闪电主要是云内放电（IC）与云地放电（CG），云内放电最常见，表现为云体内部短促、多次回击式的局部提亮；小米 APK 同时有 `thunder_frag.glsl` 分支闪电 + `thunder_light_frag.glsl` 全局闪灯与 `cloud_fragment_shader.glsl` 的云内散射提亮两套系统。

### 1.2 珠峰降雪
- 现行 `snowField` 为 3 层圆形柔边亮斑：近层半径可达十几像素、发光叠加、无强度分级；珠峰 `uMode=8` 的高山天空硬编码为晴天亮蓝（`skyHigh/skyLow`），**未使用 `uTop/uMid/uBot` 的阴雪色板**，太阳光晕在降雪时仍然全强，导致白雪点叠在亮蓝高亮云上，观感像星点/光斑而不是降雪。
- `snow` 层只存在于场景着色器内，永远在温度文字下面；`WeatherVeil` 只有一层均匀雾化 alpha，没有近景雪花。
- 小米 APK 的雪系统：`snow_screen_fragment_shader.glsl` 纯数学分层（`layerIndex 2.1..4.1 + uQuality*3`，八边形雪花，层间距随深度增大、尺寸随层衰减、x 偏移与 y 联动形成斜落，`uHeaviness`/`uDensity` 控量，无噪声贴图采样）；原生 `SnowPainterScreen` / `SnowPainterCity` 并通过 `initFront/initBack` 分成文字/UI 前后两层；`SnowUniform` 提供 `Small/Middle/Big` 三档与 `uFilter` 景深过滤。另有 `snow.frag` 做屏幕边缘积雪/霜化。

### 1.3 云层覆盖温度文字
- 小米 APK：`cloud_fragment_shader.glsl` 明确含 `depthCuttingAlpha`、`uProgress`、`uSmooth` 与注释 `// used for cloud through text`；`cloud_earlyz_fragment_shader.glsl` 有 `// preDepth draw, prepare for cloud through text`、`uFilter` 深度过滤，说明其 3D 云层用深度切面/预深度通道让近处云团在页面/文字过渡时从文字前方穿过。
- 本项目：`HomeHero` 虽把 `WeatherVeil` 放在文字之后（位于最上层），但 `weatherVeilLook` 对地球只在 雨/雪/雷 时返回一个纯色雾化 alpha，晴/多云/阴返回 null；VEIL 着色器在雨雪模式只画均匀雾和少量网格雨滴，不生成云团形状。因此“云层覆盖温度文字”从未真正出现过，只是在代码注释里有意图。

### 1.4 数据触发与视觉不一致
- 地球无雷阵雨数据；雪强固定；`CloudModel`/`ParticleModel`/`SceneLook` 对「雷」已有部分分支但未形成闭环。
- 软件回退仍保留旧的全屏正弦闪电与旧较 diffuse 的云；AGSL 与回退的珠峰雪/云参数不同步。

## 2. 对照方案与取舍

| 方案 | 内容 | 结论 |
|---|---|---|
| A（采用） | 复用现有三路径 + 统一纯函数：补地球雷阵雨状态机；重写局部云内闪电函数（三路径同式）；按小米分层法重写雪为近/远景多层八边形雪花，并在 `WeatherVeil` 增加前景云丝与近景雪；珠峰雪天改用阴雪色板；移除常驻伪闪电 | 改动集中在 scene/domain/renderer，性能可控（闪电/云丝仅 1-2 次噪声，雪为 5 层哈希），符合无图片素材约束 |
| B | 引入小米式 3D 云层深度预通道，让真正的 3D 云透过文字 | 需要重做 Compose 与 GL 合成层或自研 GL 场景，超出当前 2D AGSL 架构，风险与成本过高；列为后续路线 |
| C | 只删掉/隐藏所有雷电与云遮字，不做新特效 | 满足“不奇怪”，但无法回答并实现用户明确要的云覆盖文字与雷雨效果；不采用 |

## 3. 设计

### 3.1 触发数据（domain）
- `ClimateEngine.earthDayState`：在原有种子/概率序列内，仅当雨天且暖湿（`earthBaseHighC >= 18` 且 `humidityBasePct >= 60`）时，用额外确定性 roll（阈值约 18–45%，随基温分级）生成 `雷阵雨`（glyph 仍用 RAIN）。寒冷/干燥点位不受影响，Everest 12 月仍为晴/降雪。
- `AlertEngine.EarthRules`：雷阵雨归入较强降水，标题「雷雨风险」，正文/建议明确雷雨时段远离大树、水边和金属栏杆；不新增预警种类。
- `ScenePhenomena` 新增 `snowHeaviness`（0..1，按 小雪/降雪/中雪/大雪/暴雪 映射）与 `foregroundCloud`（0..1，按 晴 0 / 云 .35 / 阴 .55 / 雨雪雷 .72 / 雾霾暴 .85）；`lightning` 仅在条件含 雷/暴/闪电 时为 1；金星硫酸云允许 0.55 的弱云内闪电；热木星仅铁雨不再常驻闪电；气态云海闪电由 `uPhenomena2.x > 0` 门控。

### 3.2 闪电（scene 三路径）
- 在 NOISE_COMMON 增加 `lightningFlash(uv, t, seed)`：6 秒槽位哈希决定是否有一次击穿，局域位置由槽位哈希给出；击穿窗内 3 个指数衰减脉冲（0.18s / 0.48s / 0.80s），中心高斯亮斑并乘云量/云场局部权重。无全屏横移条纹、无全屏白闪。
- AGSL SKY 地球、金星、高山模式；DECK 云海加 `if (uPhenomena2.x > 0.01)` 门控并改用同函数；GLES 与软件回退同口径（Kotlin 用 SceneNoise 实现同式）。闪电强度乘 `uPhenomena2.x`。

### 3.3 降雪（scene + veil + 回退 + GLES）
- 重写 `snowField(p, t, heaviness, front)` 与 `snowFlakeLayer`：按小米 snow_screen 思路，5 层（后景 3 层 + 前景 2 层）；每层 `spacing = layer * mix(4.8, 3.6, heaviness)`，八边形距离，层越近雪花越大、越慢/越快按深度分配；x 向只做小倾角+正弦摆动，y 向严格随 `sec` 向下（`depUV.y -= sec * ...`）；`heaviness` 控制密度、尺寸与层间距；去掉发光亮斑感，使用冷白低 alpha 片状雪花。
- `SKY_AGSL` 增加 `uSnowHeavy`：地球/高山降雪调用 `snowField(..., 0.0)`；高山 `uMode=8` 在有降水时把天空切到 `uTop/uMid/uBot` 的阴雪色板并压低太阳光晕，云色转冷灰蓝；解决“亮蓝晴天+白点”的违和。
- `WeatherVeil`/`VEIL_AGSL` 增加 `uCloudVeil`、`uSnowHeavy`：雪模式叠加前景 2 层近景雪花，雨/雪/多云/阴/雾霾时叠加低成本前景云丝（2 次 vnoise，max alpha ≤0.30），从文字上方漂过；`uDust<=0.01 && uCloudVeil<=0.01` 才跳过，普通晴天不增加开销。
- 回退 `SoftWeatherVeil` 增加 `cloudVeil`/`snowHeaviness`；软件渲染器雪函数按 heaviness 分层、高山雪天同换阴雪色板；GLES 雪粒子保持竖向为主，按条件加强密度/尺寸。
- 性能约束：雪 5 层纯哈希（无 fbm）、前景云丝 2 次 vnoise、闪电 1 次哈希 + 高斯，不再增加全屏 fbm；REG/CITY 前后层拆分仅 2 次函数调用。

### 3.4 云覆盖文字
- 采用“前景云丝层”方案：`foregroundCloudFor(kind, condition)` 驱动，VEIL 着色器在温度层之上生成 2 层低频云丝（`vnoise` 叠加 + 过阈值柔化 + 纵向带遮罩，避免遮住顶部状态栏和底部 Dock；中部温度区可被云丝以低 alpha 扫过），颜色取冷灰蓝（雪/阴）与雨灰蓝，最大 alpha 约 0.30*cloudVeil，保证白字可读。
- 非地球天体沿用现有颜色雾层，不强行加云丝；晴 0 不显示。
- 说明：这是 2D 近似小米 cloud-through-text 的深度切割效果；真正 3D 深度预通道留作后续架构选项。

### 3.5 测试与守卫
- `ScenePhenomenaTest`：新增积雪强度/前景云/闪电门控（铁雨无雷=0、雷阵雨=1、金星弱闪电、DECK 非雷不闪）。
- `ClimateEngineTest`：暖湿点位全年含雷阵雨、寒冷点位不含雷；确定性可复现。
- `AlertEngineTest`：雷阵雨生成「雷雨风险」且建议含避雷要点。
- 静态守卫：闪电不得再出现全屏正弦条纹与无门控 DECK 条件；雪必须含 5 层/八边形/向下符号与 heaviness/front；VEIL 必须含 uCloudVeil 与前景雪；守卫需能证伪旧实现并更新 static fixtures。
- 验证：`:core:domain:test`、`:core:scene:testDebugUnitTest`、`:core:renderer:testDebugUnitTest`、`:feature:weather:testDebugUnitTest`、`audit_v10.py`、`audit_deep.py`、`scripts/tests` 全量；实机最小截图覆盖雷阵雨/珠峰雪/多云云丝（模拟器许可时，否则如实注明）。

## 4. 参考
- 本地 `docs/ui_reference/base.apk`：`assets/flutter_assets/packages/flutter_opengl/assets/{snow_screen_fragment_shader.glsl, cloud_fragment_shader.glsl, cloud_earlyz_fragment_shader.glsl, thunder_frag.glsl, thunder_light_frag.glsl}`；`lib/arm64-v8a/libhyper_opengl.so`（SnowUniform/SnowPainterScreen/SnowPainterCity/initFront/initBack/uHeaviness/uFilter/RainUniform.setBigStorm/ThunderPainter/ThunderLightPainter）；`lib/arm64-v8a/libmglnative.so`（CloudDrawParam/preDepthCloudMatrix/CloudLongDistanceCastShadow）。
- NWS/NSSL 雷电类型与 FAQ：https://www.nssl.noaa.gov/education/svrwx101/lightning/types/ 、https://www.weather.gov/safety/lightning-science-types-flashes 、https://www.nssl.noaa.gov/education/svrwx101/lightning/faq/
- WMO 降水强度参考（雪按能见度/水当量分档）：https://old.wmo.int/extranet/pages/prog/www/IMOP/publications/CIMO-Guide/Prelim_2018_ed/8_I_14_en_MR_tc.pdf
