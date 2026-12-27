# 通用天体气候动画与过渡重做（B1–B6）

日期：2026-12-28
状态：已落地实现；全部修改经离线验证与模拟器实机截图复核。

## 1. 问题根因

1. **玻璃雨 / 岩浆雨异常**：`WeatherPresets.precipFor` 将甲烷、铁、岩、玻璃雨统一交给 `exoticPrecip`，该函数以噪声椭圆拉长绘制 3 层粗条纹，缺少材质差异（液滴/玻璃碎片/金属高光/熔岩余烬），且不按真实风向区分（HD 189733b 实际为横向高速风携带硅酸盐颗粒）。
2. **熔岩行星云层异常**：`FramePlanner` 只排除气态行星与全屏模式，其余大气天体均复用地球实拍云图；55 Cancri e 的“火山云”命中 CLOUDY 后直接铺出白色/灰蓝地球云块，与橙红熔岩天空冲突。
3. **发光天体系统不正确**：气态行星 `sunVisible=false`；系外行星无宿主恒星轨道/半径表，默认按 1 AU（0.533°）；着色器最小半径钳位 `0.0016` 混淆木星 0.10° 与火星 0.35° 的真实大小排序。
4. **过渡生硬**：GL 渐隐带仅英雄区后 30%，且着色器 `scrim` 使用 `smoothstep(0,0.5,y)` 混合 `contentTop→contentMid`，而 Compose 整页背景使用等距线性 `top→mid→bottom`，两者在同一 y 处颜色不同，渐隐结束时出现横向接缝；底部 Dock 仅 76dp 的 `bottomColor→canvas` 渐变，无暗角 scrim。

## 2. 设计决策（用户确认）

- 气态行星保留全屏气体、无地平线/星空，但显示**宿主恒星微小锐利日盘 + 克制光晕**。
- 超热系外巨恒星按真实轨道/半径换算，采用指数压缩可读上限（后续统一审计收紧至渐近 4.2°，暖色临边昏暗，避免遮挡温度文字），保留大小排序。
- 全页统一渐变 + 底部暗角 + 半透明柔光 Dock，参考小米天气与 MIT `flutter_weather_bg` 分层/交叉淡化思路。
- 位置不再绑定真实太阳高度角/方位角，采用按场景/昼夜/天气状态锚定的通用光照天体位置（参考小米天气状态驱动天空动画）。

## 3. 实现

### 3.1 通用发光体（B1–B2）
- 新增 `IlluminatorKind / IlluminatorSpec` 与 `StarCatalog`：
  - 太阳系按轨道半长轴换算真实角直径；
  - 系外行星宿主恒星表（半径 Rsun、半长轴 AU、主星色），含 WASP-76b、KELT-9b、HD 189733b、HD 209458b、WASP-12b、51 Peg b、55 Cnc e、K2-141b、KEPLER-22b、K2-18b、KEPLER-452b、GJ 1214b、TRAPPIST-1e、Proxima b、LHS 1140b、KEPLER-186f 等。
  - `displayAngularDeg = cap·(1-exp(-real/cap))`，统一审计后 cap=4.2°；`haloScale` 限制在 1.6 倍内。
- 所有场景存在照明即显示发光体；地球夜由月亮接管；深空/深海/自发光天体不套用外部日盘。
- 着色器 `addSunDisc` 移除小角直径硬钳位，提高恒星核心亮度、近距巨恒星增加十字星芒与暖色外冕；气态云顶分支末绘制微小宿主恒星。

### 3.2 过渡与底部（B3）
- 新增 `TransitionMask.fadeRange(heroFraction, scrollFraction)`：渐隐终点延伸至英雄区外约 0.22×hero，英雄区 38% 屏高时终点约 46%，滚动时同步收缩；静态回退与 GL 共用。
- 着色器 `scrim` 改为与 Compose `Brush.verticalGradient(0/0.5/1)` 完全一致的线性插值，消除双套渐变接缝。
- 底部 Dock 区域扩展为 172dp 三段渐变 scrim（透明→底主题色→canvas），FloatingDock 圆形/胶囊改为上下渐变的半透明柔光底。

### 3.3 通用云系与材质降水（B4–B5）
- `CloudMorph` 显式分流：`PHOTO_BANKS`（地球/金星/火星/土卫六实拍云图）、`ASH_PLUME`（熔岩行星火山灰）、`SO2_PLUME`（木卫一）、`EXO_HAZE`（系外岩质），气态/真空/自发光为 `NONE`。
- 新增 `applyAshCloud / applySo2Plume / applyExoHaze` 专属 GLSL 程序化云系。
- 替换 `exoticPrecip` 为四套材质独立着色器：
  - `glassRainLayer` 横向高速细长玻璃碎片 + 锐利高光；
  - `ironRainLayer` 金属液滴 + 短促亮拖尾；
  - `rockRainLayer` 熔融岩滴核心 + 橙红余烬拖尾；
  - `methaneRainLayer` 低重力慢速琥珀色大液滴 + 高光。
- 静态回退新增 7 张叠加图：`overlay_ash/so2/exo_haze/glass_rain/iron_rain/rock_rain/methane_rain.png`，与动态材质一致；`FramePlanner.overlayNameFor` 按降水材质与天体映射。

## 4. 实机验收说明（v3.21）

- 已归档 11 张实机截图至 `docs/screenshots/v321_20261228/`：
  - `hd189733b_glass.png`：侧向细长玻璃碎片与星芒宿主恒星；不再出现粗蓝光柱。
  - `k2_141b_rock.png`：熔融岩滴/余烬、火山灰霾与白热宿主恒星。
  - `cancri55e_ash.png`：程序化火山灰云，不再出现地球白云块。
  - `jupiter_sun.png` / `saturn_sun.png`：全屏气体带纹/环系 + 微小锐利宿主恒星，无地平线与星空。
  - `titan_methane.png`、`trappist_haze.png`、`moon_sun.png`：通用发光体与专属云霾回归正常。
  - `earth_day.png` / `earth_heavy_rain.png` / `earth_heavy_snow.png`：地球实拍云型、雨雪与长渐变/底部暗角/柔光 Dock。
- 注：超热木星宿主恒星真实角直径极大，后续统一审计已收紧至 4.2° 可读上限并改为暖色临边昏暗球体 + 星芒外冕；合金/冰/深空场景不绘制外部日盘。

## 5. 验证

- JVM 单测新增通用发光体、云型分流、特殊降水与过渡范围断言。
- 实机截图：HD 189733b 玻璃雨、K2-141b 岩雨、55 Cancri e 火山云、木星/土星微小宿主恒星、地球晴/大雨/大雪过渡与底部渐变。
- 参考来源：
  - [flutter_weather_bg (MIT)](https://github.com/xiaweizi/flutter_weather_bg)
  - [MIUI 8 天气设计](https://m.sohu.com/a/86370195_404353/)
  - [Xiaomi HyperOS 4 天气界面](https://www.xiaomi.cn/?mod=viewthread&tid=912827)
  - [exoplanet.eu WASP-76 b](https://exoplanet.eu/catalog/wasp_76_b--1420/)
  - [HD 189733b 玻璃雨](https://sciencetrace.com/scientific-breakthroughs/scientists-discovered-a-planet-where-it-rains-glass-sideways)

## 6. 统一审计修订（2026-12-28 第二批）

用户确认：体积云切片资产预算不设上限；其余按推荐方案执行；全内容统一审计，并落地小米天气式气候文字遮挡效果。

### 6.1 地球地点标题
- `CelestialBody.displayTitle`：`shortNameZh` 非空且 `parentNameZh == "地球"` 时，若短名不以“地球”开头则补全为“地球 XX”；深空短名（WASP-76b、M87*）保持短名。
- 覆盖 9 个地球短名地点：因萨拉赫、南极点、东方站、北极点、朗伊尔城、马瑙斯、恒河三角洲、雅库茨克、乌斯怀亚；`CatalogParserTest` 增加断言。

### 6.2 离线体积云切片
- 小米天气 APK 参考审计（仅研究结构，不复制私有素材/代码）：云层使用预渲染多帧体积云序列，片元着色器通道为 `R=depth / G=背向密度 / B=alpha`，并含 `/* prepare for cloud through text */` 与 `depthCuttingAlpha/uProgress/uSmooth`，确认存在云穿文字的前景遮挡效果；降水为独立 GPU 粒子系统，雨、雪、雷各有材质与生命周期。
- 新增 `scripts/bake_volumetric_clouds.py`（纯 Python + PIL，无联网）：固定种子程序化 fbm/domain warp 生成密度与云顶高度，沿太阳方向 5 步 Beer–Lambert 累加受光，输出三张 1440×810 RGBA `cloud_overcast.png / cloud_cumulonimbus.png / cloud_thin.png`，通道约定 `R=云顶深度 / G=受光 / B=密度 / A=覆盖`。
- `applyCloudBank` 改为横向无缝平铺 + 噪声流动扭曲 + 双采样（原图 + 深度视差偏移）体积明暗；移除实拍照片抠图云与 Poly Haven 依赖，`assets_manifest.json` 标记 `procedural=true, thirdParty=false, sources=[]`，仅保留雪花形态参考许可（Skycons、Meteocons）；旧导入脚本、锁定清单、来源清单与 CC0 许可已删除。
- 静态回退叠加图按同一通道重新染色，17 张 overlay 与动态路径同源。

### 6.3 统一材质降水
- 地球雨：42 列细密雨丝（1.2–2.6px）、短长度、头亮尾淡；静态叠加图雨丝同步缩细。
- 玻璃雨：改横向高速短闪丝（长度收短至约 11–25% 单元格）+ 尖端高光与柔光点，不再出现贯穿粗杆。
- 铁雨：金属亮珠核心 + 短促亮拖尾；岩雨：熔融核心 + 橙红余烬拖尾；甲烷雨：慢速大琥珀液滴 + 高光；雪：四层混合（柔焦散景/晶体/远景针尖）保持不变。

### 6.4 小米式前景气候遮挡层
- 新增 `feature/weather/.../home/ClimateForegroundOverlay.kt`，置于英雄区文字之上、按 `FramePlan` 驱动：
  - 云带：2 条多团块宽扁云带沿水平方向漂移，上缘受光、下缘偏暗，跨过标题与温度文字；
  - 降雨：细长前雨丝 + 亮头；降雪：近景柔焦散景 + 远景细晶；玻璃雨：横向闪丝 + 高光点；铁/岩雨：熔滴拖尾；甲烷雨：琥珀大液滴；
  - 受 `paused`、`LocalMotionEnabled` 控制，`LOW/LITE` 自动减量；仅覆盖英雄区，不拦截交互。
- 与 GL 场景/静态回退同源状态，切页、弹窗遮罩、后台时暂停。

### 6.5 发光体统一调色
- `StarCatalog.DISPLAY_CAP_DEG` 收紧至 4.2°，巨恒星（>1.2°）锚定右上角 `0.80, 0.14`，避免覆盖大字号温度；
- `addSunDisc` 巨恒星增加临边昏暗、暖色核心与弥散光晕，云后二次绘制降低不透明盘比例，保持发光球体而非扁平白盘。

### 6.6 实机验证
- 截图归档 `docs/screenshots/v322_20261228/`（实机真实数据）：
  - `earth_everest_day.png`、`earth_congo_cloudy_day.png`、`earth_south_pole.png`：标题“地球”前缀、体积云、前景云带；
  - `earth_everest_snow_day.png`、`earth_vostok_snow_day.png`、`earth_longyearbyen_snow_day.png`：前景柔焦雪景覆盖文字；
  - `earth_manaus_rain_day.png`：细密雨丝与前景细雨；
  - `hd189733b_glass.png`、`wasp76b_iron.png`、`k2_141b_rock.png`：特殊材质降水与暖色巨恒星；
  - `jupiter_bands.png`、`venus_cloud.png`、`titan_haze.png`。
