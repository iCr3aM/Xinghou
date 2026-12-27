# 气候展示引擎与交互转场彻底重写方案

> 2026-12-27 追加：实机观感复盘与视觉重做。参考开源项目 flutter_weather_bg（MIT，单张手绘感云层图 + 雨雪粒子贴图 + 渐变底色，https://github.com/xiaweizi/flutter_weather_bg ）、Dark Sky Skycons（公有领域 Canvas 极简天气图形，http://darkskyapp.github.io/skycons/ ）、Meteocons（MIT 极简矢量天气图标，https://github.com/basmilius/weather-icons ）以及 Breezy Weather 等开源天气应用。放弃低分辨率云切片 billboard 与屏幕网格八边形雪；改为单张 1080×631 自研程序化手绘感积云主图（`cloud_bank.png`，RGB=受光灰度、A=覆盖）按天气覆盖度多层染色居中铺放，雪/雨改为自研精灵贴图粒子（`snow_puff.png` / `rain_streak.png`，粒子量与成熟实现同量级并带远近尺寸/速度/透明度差），静态整景叠加图同源复用云层主图重生成；修复预乘合成错误与云层平铺接缝。所有资产仍由 `scripts/build_weather_assets.py` 离线程序化烘焙，无第三方素材入库。

日期：2026-12-27  
状态：调研与方案，待用户拍板；本文不修改生产代码。  
取代：[2026-12-27-climate-effects-stability-refactor-design.md](2026-12-27-climate-effects-stability-refactor-design.md)（该文档保留为问题定位与审计记录，本方案按用户要求抛弃当前实现方式，从零重建气候展示引擎与关键转场）。

## 0. 结论摘要

用户反馈三件事：

1. 小米天气 App 是否有回退样式。
2. 实机珠穆朗玛峰下雪丑陋、性能极差；只想做简单、贴近现实的气候效果，当前实现越做越复杂。
3. 希望彻底抛弃现有实现，重写气候展示引擎；并把目的地切换、目的地管理到目的地的交互动效做到接近小米天气。

调研结论：

- **小米天气有明确回退样式**：不是低分辨率马赛克，而是同一美术语言的高质量预渲染静态云图与整场景静态氛围图，配合一个只做纹理采样的 `cloud_lite` 轻量着色器；低端/降级时保持画面质感，只减少光照、层数和实时计算。
- **小米天气的雪与雨不靠大尺寸贴图光斑**：雪是屏幕空间八边形 SDF 多深度层，按质量档缩层；粒子路径使用清晰/模糊两套小雪片纹理按深度切换；雨是 20 条竖轨道加少量层级的解析雨丝与圆头拖尾，没有大团柔光斑。
- **小米天气的首页与城市管理采用共享几何 + 背景连续 + 可交互返回**：APK 中存在 `HomeToCityListAnimationInfo{scaleX...}`、`HeroFlightDirection`、`cityItemContext/renderBox`、`CityManagerItemOpenGlBg`、`CityManager bgColor/createBgColor`、`backGesture start/update/cancel/commit`、`searchPageToHomeAndSkipCityManagement` 等实现痕迹；城市卡片自身有 OpenGL 天气背景，切城/进出管理页以卡片几何缩放、背景色渐变、返回手势跟手为主，离屏卡片直接显示不强行动画。
- **当前实现的问题**：为了堆效果引入 3D 体积云实时步进、双 Surface 双线程、7 层图集雪斑、bloom/ACES、多套 AGSL/软件回退和滚动质量降档，导致性能差、丑陋、闪烁与消失；转场只共享标题文字且仅当前选中卡片生效，和手势、背景连续性都没有闭环。

建议方向：**新建独立的 `core:weatherscene` 引擎，配置驱动、单表面单线程、预烘焙自研程序化云图 + 轻量着色器、高质量静态回退；删除旧 GLES/AGSL/软件多套主路径与前景层；转场采用快照层 + 共享卡片几何 + 背景连续渐变 + 预测返回跟手。**

## 1. 小米天气调研证据

调研方式：本地只读静态分析 `docs/ui_reference/base.apk`（`com.miui.weather2` 18.0.1.4-R，41.6 MB）、`build/apk_analysis/` 字符串与资源、`docs/ui_reference/xiaomi_weather/` 参考截图，以及既有归档 [21_v37_视觉特效落地与小米天气 APK 参考分析.md](file:///F:/Cr3aM/Desktop/XingHou/docs/archive/21_v37_视觉特效落地与小米天气APK参考分析.md)。未运行小米应用（依赖 HyperOS 服务，AOSP 模拟器不可直接运行）；静态证据置信度标注见下。

### 1.1 回退样式：有，而且是高质量静态图 + 轻量着色器

高置信证据（APK 资源与着色器直接存在）：

| 证据 | 位置/内容 | 说明 |
|---|---|---|
| 轻量云着色器 | `flutter_opengl/assets/cloud_lite_fragment_shader.glsl` | 仅 `texture(uTex, vec2(vUv.x, 1.0-vUv.y))` 乘 `uOpacity`，无光照、无噪声计算 |
| 轻量云顶点 | `cloud_lite_vertex_shader.glsl` / `cloud_lite_vertex_shader_pad.glsl` | 按屏幕比例与过扫描图 3.08 宽高比铺满；`pad/` 版本防视差露边 |
| 云静态图 | `cloud_light.webp`、`cloud_dark.webp` 及 `pad/cloud_*.webp` | 高质量手绘级程序化云图，360 至 720 宽，过扫描版约 1080×350 |
| 天气整景图 | `overcast/rain/snow/fog/sand/small_sand/sun/mai_{light,dark}.webp` 及 `pad/` 版本 | 每种天气与昼夜的静态氛围图，共 39 个相关静态资源，供低端/降级整体替换 |
| 质量裁层 | `snow_screen_fragment_shader.glsl`、`rain_screen_fragment_shader.glsl`、`sun_fragment_shader.glsl`、`weather_android_data_OS2.json` | `uQuality` 控制雪/雨层数、太阳光斑数、云布局数量（0 至 23 朵） |
| 粒子降级 | `particle_snow_frag_shader.glsl`、`snow_image.zstc`、`snow_image3x3.zstc`、`snow_image_blur3x3.zstc` | 按 `vDepth.x < vDepth.y` 在清晰与模糊雪片纹理之间切换，alpha 乘 0.8 |

结论：

- 小米天气的回退不是“把实时场景降成 72px 位图”，而是**保持同一美术语言的高质量预渲染云图/整景图 + 最简着色器**。
- 低端裁的是光照计算、云切片数量、雨雪层数与分辨率，不牺牲造型质量。
- 其静态图属于第三方应用资产；星候不会复制或打包，而是用自有程序化生成脚本烘焙同等定位的自研云图/静态图。

### 1.2 雨雪与云的真实做法

- **雪**：`snow_screen_fragment_shader.glsl` 为屏幕空间多层解析：
  - `fixRamp(1.3, 1.9, 2.6, heaviness)` 控制每层密度；
  - `fixRamp(4.8, 4.2, 3.8, heaviness)` 控制层间深度，`SPEED_Y 1.4`，`WIDTH 0.3` 风斜；
  - 每层每格用噪声纹理生成随机数，用 `max(posUV.x - posUV.y, posUV.x + posUV.y)+max(posUV.x,posUV.y)` 生成**八边形雪花**，按层号衰减透明度与尺寸；
  - `uQuality` 按 2 至 8 层范围裁剪（源码常量注释称原版最近 5 层/最远 24 层被大幅裁剪）；
  - `uFilter` 正负值把层分为文字前/文字后两组；
  - 粒子路径用两套雪片纹理按深度在清晰与模糊间切换，不是全屏大光斑图集。
- **雨**：`rain_screen_fragment_shader.glsl` 使用 20 条竖轨道（`SCALE_X 20`），每层独立 alpha/scale，竖条内解析计算下落速度、拖尾、圆头与向下条带；`vtargetAlpha/Scale[5]` 最多 5 组预设，按质量与强度筛选；没有大柔光晕斑。
- **云**：完整版是预烘焙 25/17/10 张云切片 + billboard 深度排序 + 法线/密度/散射图 + 早期深度预写（`cloud_earlyz_fragment_shader.glsl` 先写入 alpha≥0.95 的深度再算光照）；低端用 `cloud_lite` 静态云图。
- **气雾**：约 8 步屏幕循环，把深度折叠到 2D 噪声图，无 3D 纹理。
- **配置驱动**：`weather_android_data_OS2.json` 定义 8 套天空与 14 种天气，每种天气有 4 或 17 个时段关键帧（灯光、雾色、云色、散射参数、湿度映射）；`weather_android.json` 定义云预设与布局；同一套着色器不按天体写分支。
- **云穿文字**：`cloud_fragment_shader.glsl` 与 `cloud_earlyz_fragment_shader.glsl` 都带 `depthCuttingAlpha(alpha, depth)` 与 `uProgress/uSmooth/uReverse`，注释写明用于 cloud through text，并采用预乘 alpha 合成。

### 1.3 转场与交互的 APK 痕迹

静态字符串（位于 `build/apk_analysis/libapp_strings.txt`、`anim_hits*.txt`）表明：

| 字符串/日志 | 对应的交互设计 |
|---|---|
| `HomeToCityListAnimationInfo{scaleX: `、`createAnimationInfo: renderBox is null or detached`、`cityItemContext is unmounted` | 首页到城市列表按目标卡片的 RenderBox 计算缩放信息，做共享元素/Hero 飞行；元素离屏或未挂载时跳过动画 |
| `HeroFlightDirection.` | Flutter Hero 飞行转场 |
| `CityManagerItemOpenGlBg======>`、`deleteMajesticWeatherCityEngine cityId:~` | 城市管理卡片拥有独立 OpenGL 天气背景预览，随卡片生命周期创建/销毁 |
| `CityManager createBgColor error=`、`CityManager bgColor=`、`prepare enter gradient data` | 城市管理页背景由当前城市天气色计算并参与进场渐变 |
| `city_management_page appbar blur fallback enable, clipExpanded:` | 管理页顶部大标题/模糊栏随滚动折叠，支持模糊不可用时回退 |
| `backGesture`、`startBackGesture`、`updateBackGestureProgress`、`cancelBackGesture`、`commitBackGesture` | 返回手势进度直驱转场，可取消回弹与提交 |
| `_onCityManagerToHomeResult send UpdateSidebarCityEvent pageBeforeJump:`、`searchPageToHomeAndSkipCityManagement` | 选城结果返回首页时直接切换目标页，搜索添加跳过城市管理页 |
| `The card is outside the screen, do not show any animations, display the card directly` | 离屏卡片不做假动画，直接显示，保证可达性与稳定 |
| `onHomePageIndexWillChange/Change`、`SpringCurveConfig/SpringCurveParams` | 首页切城索引变化 + 弹簧曲线体系 |
| `No offset occurs, compensation animation will perform when release the point` | 手势松手后的补偿吸附 |

对星候的启发（不照搬视觉风格与素材，只借鉴机制）：

- 进入/离开目的地管理以**卡片几何共享**和**背景色连续**为主，不是整页生硬的左右平推。
- 管理页卡片有自身天气场景预览，与首页场景同源；切城结果在转场前就确定，避免转场中状态抖动。
- 返回手势必须直接驱动转场进度，可取消回弹；动画不可用或卡片离屏时直接切换，不做半截动画。

### 1.4 为什么当前珠峰下雪丑陋且性能差

对照用户实机截图与当前实现：

- 当前高配雪为 7 层（远 4 + 近 3），每层从 4×4 图集取清晰雪晶或虚化光斑；近层用大尺寸柔边光斑，密度高、透明度高，截图里呈现大量白色大小圆斑覆盖文字与背景，缺乏小米那种小而清晰的八边形雪粒层次。
- 这些雪层由主场景与前景透明 Surface 两套线程重复渲染，且每帧还有 3D 体积云 12 步、前景云 6 步、bloom 与 ACES；真机同时承担两个 EGL 上下文与重叠全屏片元，性能差，随后质量降档把云降成 72px 软件位图，观感更差。
- 现有云和雪是实时计算为主的“技术展示”路线，不是小米的“高质量预烘焙造型 + 轻量着色器 + 分层降级”路线。

## 2. 重写目标与边界

### 2.1 目标

1. **彻底重写气候展示引擎**：以新引擎取代现有 GLES 主场景、前景层、AGSL 场景、软件回退、WeatherVeil 和旧粒子；不再在旧代码上继续打补丁。
2. **简单、贴近现实、稳定**：晴、多云、阴、雨、雪、雾、尘、雷暴等核心天气用同一套物理观感语言；云有自然明暗与慢漂移，雨是细密雨丝，雪是小而清晰的雪花，不再出现满屏白斑。
3. **高性能**：主路径不做实时体积步进，不用 bloom，不建第二套 Surface；用预烘焙自研程序化云切片/云图与轻量屏幕着色器；低端有高质量静态回退。
4. **无闪烁、无消失**：场景会话常驻，不随滚动销毁，不随质量切换渲染器；回退只发生在启动选型或 Surface 丢失时的最后一帧冻结。
5. **交互动效深度重构**：首页切城、首页到目的地管理、目的地管理到目的地、搜索添加返回首页、返回手势与底部 Dock 动画形成完整体系，接近小米天气的几何连续性、背景渐变连续与跟手返回。
6. **零真实图片、零网络权限、完整离线**：所有云图、噪声、静态回退图由自有脚本程序化生成，可复现、可校验；不打包任何第三方图片或字体之外的外部素材。

### 2.2 非目标

1. 不改气候数据、天体物理模型、预警规则、生活建议、目录数据。
2. 不改首页内容排版与 15 日、管理页的字段布局，只改场景承载与转场动效。
3. 不引入 Vulkan、Flutter、Filament 或外部渲染引擎。
4. 不恢复已被用户否决的复杂装饰；以减法为主。

## 3. 新气候展示引擎设计

### 3.1 模块与职责

新建独立模块，避免与旧 `core:renderer`、`core:scene` 纠缠：

| 模块/目录 | 职责 |
|---|---|
| `core/weatherscene` | 纯 Kotlin：`WeatherSceneSpec`、`WeatherPreset`（天气类别）、`TimeKeyframe`、`CloudLayout`、`QualityTier`、`FramePlan`、色板与天文输入适配；JVM 单测与黄金图求值 |
| `core/weatherscene-gles`（或 `core:weatherscene` 内 `gl` 源集） | 单线程 GLES 渲染：`SceneSession`、`SceneThread`、`SkyPass`、`CloudSpritePass`、`WeatherOverlayPass`、`PostPass`、纹理缓存、帧快照 |
| `core/weatherscene/assets`（程序化生成产物） | 自研脚本生成并入库的云切片图集/云精灵、噪声 LUT、静态回退图与资产清单哈希；不包含真实照片 |
| `feature/weather` | `WeatherSceneHost` 固定背景宿主、`WeatherTransitionLayer` 快照转场层、`HomeScreen`/`HomeHero` 接入 |
| `app` | 导航与共享卡片转场、返回手势、切城状态先行写入 |

旧 `core/renderer`（`SkyProgram`、`GlesShaders`、`GlesCloudOverlay`、`ParticleProgram`、`PrecipShader/PrecipTexture` 等）、旧 `core/scene` 的 AGSL/软件运行时（`ShaderScene`、`SceneFallback`、`SceneSoftwareRenderer`、`SoftWeatherVeil`）在迁移完成后删除，不在主路径保留开关分叉。

### 3.2 配置驱动的场景模型

借鉴小米 `weather_android_data_OS2.json` 的结构，将“条件分支堆在着色器里”改为“配置数据驱动着色器”：

- **天气预设**：`CLEAR_DAY/CLEAR_NIGHT/CLOUDY/PARTLY/OVERCAST/FOG/HAZE/DUST/RAIN_LIGHT/RAIN_MID/RAIN_HEAVY/THUNDER/SNOW_LIGHT/SNOW_MID/SNOW_HEAVY/BLIZZARD` 等，其他天体映射到同类预设并附带天体外貌参数（天空色、云色、雨色、尘色、日月光色）。
- **关键帧**：每种预设 4 或 8 个时段（黎明、白天、黄昏、夜晚）关键帧，线性/平滑插值输出天顶色、地平色、云顶/云底颜色、雾色、太阳/环境光强度和方向、云漂移速度。
- **云布局**：每个预设 0 至 12 个云层实例（云图切片编号、屏幕位置、缩放、深度、透明度、漂移速度、翻转/随机种子）；晴夜 0 个，多云 3 至 6 个，阴雨天 5 至 12 个；同一天气在高/中/低档使用相同布局，只减层数与细节。
- **降水参数**：类型（无/雨/雪/尘/特殊）、强度 0 至 1、分层数、透明度、风速斜率、颜色；雨雪强度由现有气候数据直接映射，不再由质量档决定是否存在。
- **特殊现象**：闪电、结霜、热浪、甲烷雨、铁雨、玻璃雨等由现有 `ScenePhenomena` 数据映射为统一开关和颜色参数，进入同一管线固定槽位。
- **质量档**：只控制内部渲染预算：内部视口比例、云层数、云图切片细节、雨雪层数、雾步数；不改变现象、不改变云布局类型、不切换渲染器。

与现有数据的关系：气候引擎、`heroPalette` 天文/太阳高度、`ScenePhenomena` 等纯数据模型继续作为输入，由新的 `WeatherSceneAdapter` 转成 `WeatherSceneSpec`；不重写气候物理。

### 3.3 渲染管线：预烘焙云造型 + 轻量着色器

主路径（单线程、单 EGL 上下文、默认单 Surface）：

```text
Pass 0 背景与天体：天空渐变 + 星点（夜间）+ 日月光晕（解析/LUT）
Pass 1 云层：预烘焙云切片 billboard 按深度排序绘制（最多 N 层），做简单光照/色调/透明度与抖动溶解；
             低档用 1 至 3 张云精灵或整景 overcast 云图
Pass 2 天气氛围：雾/霾/尘（折叠 2D 噪声 4 至 6 步或静态雾图）、热浪/冷雾等
Pass 3 降水：屏幕空间解析雨丝/八边形雪花（2 至 5 层随档位），按近远层做尺寸/透明度/速度差
Pass 4 特殊现象：闪电闪光与分支、霜花、其他天体专用雨/尘（同一着色器参数化）
Pass 5 输出：曝光/色调映射/有序抖动去色带 + 底部淡出与滚动视差 uniform
```

不做的内容：

- 运行时 3D 体积云步进、3D 纹理噪声、自阴影步进。
- 屏幕空间 bloom/高斯模糊链（只保留极轻的太阳辉光解析计算）。
- 第二个前景 Surface 独立线程（除非用户坚持文字穿字，见 D1）。
- 每帧创建纹理/对象；全部纹理启动时上传并缓存。

### 3.4 自研程序化资产生成

离线脚本 `scripts/build_weather_assets.py`（numpy/Pillow 或等价离线工具）以固定种子生成：

| 资产 | 规格建议 | 用途 | 体积预算 |
|---|---|---|---|
| 云切片图集 | 8 至 12 张 512×256 或 1024×512 RGBA 云图（含密度/边缘/内部明暗通道），拼成 4096×2048 或分 2 至 3 张纹理 | 主路径云 billboard；低档只取少量切片 | ≤ 1.8 MB WebP/ETC 压缩后 |
| 云精灵/整景回退图 | 每种天气类别 × 昼夜，约 10 至 14 张 720×600 或 1080×900 WebP，含 `pad` 过扫描边 | Lite 静态回退与缩略图 | ≤ 1.0 MB |
| 噪声 LUT | 256×256 RGBA 可平铺 | 云边溶解、风场、雨雪随机数 | ≤ 80 KB |
| 雨雪辅助图 | 可选 128×128 柔边雪花/雨滴小图 | 仅用于极少量近景柔化或粒子降级，不做大光斑 | ≤ 40 KB |

要求：

- 画面造型统一：同一噪声/密度模型生成云图与回退图，确保主路径与静态回退风格一致。
- 生成脚本输出 `assets_manifest.json`（种子、尺寸、SHA-256、生成脚本版本），守卫核对“无第三方图片、可复现、体积达标”。
- 所有生成图均为自研程序化产物；允许构建期烘焙，禁止真实照片/网络下载素材。需用户确认 D2。

### 3.5 雪与雨的新视觉规格（对齐小米机制，独立自研实现）

**雪（屏幕空间八边形解析，不再用大图集光斑）**：

- 每层网格内用 2D 噪声 LUT 取随机数；用八边形距离场 `max(|x|-|y|, ... )` 生成小雪花；层间按深度增大尺寸、降低密度与透明度。
- 档位层数：HIGH 5 层、MEDIUM 4 层、LOW 3 层、LITE 2 层；强度只改密度、尺寸、速度、透明度，不改变层数。
- 无大面积虚化光斑；最多 1 层极小近景柔化雪花（透明度 ≤ 0.25），保证文字可读。
- 风斜与摆动由时间/层号统一驱动；近大远小、速度递增；与小米原版“小而清晰的雪粒”观感一致。

**雨（屏幕空间竖轨道解析，不再加大光晕）**：

- 18 至 20 条竖轨道，按强度与档位取 1 至 4 层；每轨道随机速度与相位；
- 条带由拖尾 + 圆头组成，宽度细、透明度克制；强降雨增加密度与轻微倾斜，不增加粗大柔光；
- 颜色随天体和时段变化（地球冷灰蓝、火星/金星/系外行星按大气色）。

**云（配置驱动云切片）**：

- 预烘焙云切片按场景配置分层放置与漂移；每张切片带边缘透明与内部明暗通道，用简单方向光与时段光照混合；
- 同一套云图覆盖晴间多云、阴、雨、雪、雾天；夜间降低对比并叠冷色；其他天体通过替换色调与云速适配。

**回退（高质量静态，不是马赛克）**：

- LITE：1 至 3 张预烘焙静态云精灵 + 简单漂移 + 2 层屏幕雨雪；无光照计算，执行成本极低。
- STATIC_FALLBACK：整场景预烘焙回退图（按预设与昼夜选择，1080 宽级），仅在启动探测无 GLES、Surface 无法创建、或极端低端时启用；可叠加 0 至 2 层屏幕降水；保底也有清晰云形，不出现 72px 块面。
- 回退只在会话启动时选定；运行期不切换。

### 3.6 质量档与性能预算

启动时一次性定档，运行期不因滚动/UI 帧耗时降档：

| 档位 | 适用 | 内部渲染 | 云 | 雨/雪层 | 雾 | 其他 |
|---|---|---|---|---|---|---|
| HIGH | 现代中高端手机 / 平板 | 1.0 全分辨率 | 预烘焙 8 至 12 层云切片，简单光照 | 5 层雪 / 4 层雨 | 6 步 | 允许全部现象、抖动、轻辉光 |
| MEDIUM | 中端手机 | 0.75 内部视口乘全尺寸 Surface 拉伸 | 5 至 8 层切片 | 4 层雪 / 3 层雨 | 4 步 | 保留现象 |
| LOW | 低端 / 省电 | 0.5 内部视口乘全尺寸 Surface | 2 至 4 层切片或整景云图 | 3 层雪 / 2 层雨 | 关闭或静态 | 保留现象简化 |
| LITE | 极端低端 / GLES 受限 | 静态预烘焙云图 + 屏幕层 | 1 至 3 张云精灵，无光照 | 2 层雪 / 2 层雨 | 静态图切片 | 无额外现象特效 |

性能目标（待实机校准）：

- 主路径无实时 3D 步进、无 bloom、无第二 EGL 上下文；
- host-GPU 高中档稳定 60fps；低端 2 核 + BelowNormal 低档帧耗时不劣于现有 v3.16 LOW 基准（P50 350ms / P95 700ms 相对值）；
- 纹理显存：单上下文共享一份云图/LUT；同屏不保留多页 GL 线程；
- 冷启动初始化：纹理/程序启动时预热，首帧占位用色板渐变或回退图，不出现透明空白。

### 3.7 生命周期与 Compose 承载

- `WeatherSceneHost` 固定在 `HomePageContent` 的 Hero 区域，位于列表下方，不随 LazyColumn item 销毁。
- 页面级 `SceneSession` 状态机：Idle、Starting、Running、Paused、Offscreen、SurfaceLost、Stopped；只有真正离开页面/退出路由才释放。
- 滚动：偏移通过绘制阶段传入，只改着色器视差与底部淡出；英雄区滚出视口时停止调度但保留 EGL 与最后一帧，返回立即继续原相位。
- 暂停/前后台：停止帧回调但保持表面与最后一帧；恢复直接续播。
- Surface 丢失：缓存最后一帧位图覆盖；新 Surface 到来先显示快照再恢复渲染，不闪黑。
- 禁止把外接 Surface 放入 LazyColumn item、`graphicsLayer` 变换、`Offscreen + DstIn` 淡出、Haze 捕获源；底部淡出与视差在着色器内完成。
- 顶部吸顶栏使用纯色高不透明度背景；不对场景 Surface 做模糊采样。
- 相邻页预组合不再创建 GL 线程；切页使用缓存的静态回退图或共享同一会话，避免多上下文竞争。

## 4. 全新交互与转场方案

### 4.1 目标与原则

- **共享几何**：从哪个卡片/区域进入，就从该几何展开；返回时回到原几何；几何信息由布局真实测量取得，不用写死坐标。
- **背景连续**：转场期间背景色板从来源场景颜色平滑过渡到目标页面背景，不出现硬切。
- **场景快照接力**：转场过程用场景最后一帧或静态回退图做视觉连续；真实引擎在新页面稳定后接管，避免外部 Surface 在缩放中闪烁。
- **手势跟手可取消**：返回手势直接驱动转场进度，取消回弹，提交完成。
- **稳健退化**：卡片离屏、尺寸不可用、关闭动效或低端设备时直接切换或简单淡入，不做半截动画，不出现元素消失。

### 4.2 首页城市切换（横滑分页）

- 背景：继续按分页偏移在相邻城市色板间连续插值（现有 `homeBackdropAt` 机制保留）。
- 内容：进入页文字/温度从轻微下方 12dp 位移与 0.98 缩放淡入，退出页对称淡出；底部 Dock 指示器阻尼跟随。
- 场景：进入/退出页不降质量档、不切渲染器；开始拖动时相邻页显示静态回退图（预烘焙对应城市当前天气），停稳后主会话接管当前页新场景，约 200 至 300ms 交叉淡入，避免两套 GL 同时渲染。
- 取消/回弹：手指反向拖回原页时恢复原页快照，不出现黑块或画面重置。

### 4.3 首页到目的地管理

目标体验接近小米的“当前城市卡片/场景展开为城市列表”：

1. 点击首页标题/管理入口，触发按压反馈（0.97 缩放）。
2. 导航前采集首页 Hero 标题/场景锚点矩形与当前场景快照（同源静态图或最后一帧）。
3. 管理页进场以共享卡片容器为核心：
   - 来源首页 Hero 区域语义上收拢到管理页顶部选中卡片位置；
   - 管理页背景从首页场景色板渐变到管理页背景（当前选中城市色驱动）；
   - 管理页列表其余卡片以 20ms 间隔错峰淡入/上移 8dp；
   - 被选中的当前目的地卡片使用共享背景快照，与首页视觉连续。
4. 管理页顶部标题栏随列表滚动折叠；吸顶状态用纯色半透明，不使用无法捕获外部 Surface 的模糊。
5. 返回键/返回手势：进度反向驱动共享容器回到首页 Hero 位置，背景色回退；取消时弹回；完成后关闭管理页。

实现方式：

- 页面级使用 Compose `SharedTransitionLayout` 管理文字、卡片容器等非 Surface 元素；场景内容使用 `SceneSnapshotOverlay`（缓存位图）参与共享变形，不让实时 Surface 直接做缩放。
- 共享元素 key 使用目标 bodyId；不要只对 `selected?.id` 生效，需要支持“即将选中的目的地”。
- 若来源卡片离屏或布局测量未就绪，自动退化为管理页 180ms 淡入/上移，不做假共享。

### 4.4 目的地管理到目的地

当前问题：只共享标题文字；只对当前选中卡片生效；选城状态异步导致共享元素丢失；整页使用通用左右滑/缩放转场。

目标体验（对齐小米选城返回）：

1. 点击管理页卡片：
   - 按下 0.97 缩放并高亮；
   - **先写入目标选择状态**（repository select/add 完成，或把目标 id 同步传给导航），确保首页与共享元素在转场开始前已锁定目标目的地。
2. 卡片从自身真实 bounds 展开到首页 Hero 区域（共享容器 + 快照，圆角从卡片圆角过渡到 Hero 形状，背景场景色连续交叉淡入）。
3. 管理页其余内容淡出并轻微缩放至 0.98；底部 Dock 在转场后段淡入。
4. 首页 Hero 文字/温度/状态在场景展开到位后交叉淡入（约 180 至 220ms），避免文字在缩放中拉伸变形。
5. 清栈直达首页，不保留中间管理页；返回手势不可回到管理页（与小米“选城返回首页”一致）。
6. 动画时长建议：卡片展开 300 至 340ms 强调缓动或阻尼 0.86/刚度 380 弹簧；文字淡入 180ms；背景色 280ms。关闭动效时直接切换并淡入 120ms 或 snap。
7. 卡片离屏、共享 bounds 失效、低端或动画进行中再次点击：直接切换目的地并清栈，最差也是简单淡入，不出现卡死或空白。

### 4.5 添加/搜索页到首页

- 搜索添加成功后跳过管理页，直接回首页（沿用现有路由清栈逻辑）。
- 搜索结果卡片按压后以轻量展开/淡入进入首页新目的地，目标选中状态先行写入；键盘与搜索页同步退场。
- 搜索无结果或添加超限保持现有提示，不触发转场。

### 4.6 返回手势与系统返回

- 管理页、添加页使用预测返回进度驱动页面退场：
  - 管理页：进度 p 直接映射共享容器从管理页卡片回到首页 Hero 的插值；背景色、卡片圆角、缩放同步；取消时弹簧回位。
  - 添加页/设置页：进度驱动轻微缩放（0.96 至 1）与淡出，避免目前只有 6% 缩放、25% 透明的生硬感；与页面内容保持同步。
- 首页返回：保持系统默认退出行为，不拦截。
- 所有手势在动效关闭时退化为直接返回。

### 4.7 动效令牌与实现边界

- 新增/统一转场令牌：`heroExpand`（300 至 340ms 强调曲线/弹簧）、`heroCollapse`（260ms）、`pageFade`（180ms）、`background`（280ms）、`press`（0.97 弹簧）、`listStagger`（20ms）。
- 统一由 `Motion` 封装管理，支持 `LocalMotionEnabled`；测试覆盖令牌与关闭动效退化。
- 转场层使用页面级 `SceneTransitionLayer`：捕获来源/目标快照、目标卡片 bounds、当前背景色板；动画结束后释放，不长期占用内存。
- 禁止在转场期间创建/销毁 GL 上下文；禁止转场中切换质量档或渲染器。

## 5. 代码改造清单

| 文件/模块 | 动作 | 说明 |
|---|---|---|
| 新增 `core/weatherscene` | 新建 | 场景模型、配置、质量档、帧计划、JVM 黄金测试 |
| 新增 `core/weatherscene-gles`（或同模块 gl 源集） | 新建 | `SceneEngine`、`SceneSession`、`SceneThread`、云切片/天空/天气/后处理着色器、纹理缓存、帧快照 |
| 新增 `scripts/build_weather_assets.py`、`assets_manifest.json` | 新建 | 自研程序化云图/噪声/静态回退图生成与哈希校验 |
| 新增 `feature/weather/.../WeatherSceneHost.kt`、`WeatherTransitionLayer.kt` | 新建 | 固定 Hero 背景宿主、会话接入、转场快照层 |
| `feature/weather/HomeScreen.kt`、`HomeHero.kt` | 重写 | 场景移出 LazyColumn；首页切城与内容动效；接入共享容器与转场层 |
| `feature/locations/ManageDestinationsScreen.kt`、`AddDestinationScreen.kt` | 重写转场 | 卡片共享容器 key 与 bounds 上报；目标先行选中；搜索直达首页；预测返回进度驱动 |
| `app/XinghouNavHost.kt`、`XinghouContainer` | 修改 | 管理/添加/设置转场策略；目标状态与导航顺序；共享作用域；移除整页左右平推为主的旧过渡 |
| `core/designsystem/SharedElement.kt`、`Motion.kt`、`PredictiveBack.kt` | 重写 | 共享容器/卡片状态、转场令牌、返回手势进度输出 |
| 删除 `core/renderer/*` 旧实现 | 删除 | `SkyProgram`、`GlesShaders`、`GlesCloudOverlay`、`ParticleProgram`、`PostProgram`、`PrecipShader/PrecipTexture`、`CloudShader` 等旧引擎 |
| 删除 `core/scene/ShaderScene.kt`、`SceneFallback.kt`、`SceneSoftwareRenderer.kt`、`SceneRuntime` 中旧渲染器 | 删除/迁移 | 仅保留纯数据/色板/天文/现象模型并迁入新场景模块 |
| `core/designsystem/SceneThumbnail.kt` | 重写数据源 | 改用新引擎预烘焙静态回退图或同源预览，不再走旧软件求值器 |
| `core/designsystem/PinnedBlurHeader.kt`、`SceneMask.kt` | 修改/删除 | 吸顶栏纯色半透明；删除离屏 DstIn 对外部 Surface 的包裹 |
| `scripts/audit_deep.py`、`scripts/tests/`、各模块测试 | 重写守卫 | 覆盖新引擎资产清单、无旧引擎引用、单会话保活、启动定档、无 72px 回退、转场状态机；删除旧架构守卫 |
| `docs/14`、`docs/19`、截图与证据 | 更新 | 记录重写里程碑、验证数字与滚动/转场实机截图 |

## 6. 分批实施计划

### R0 方案确认与守卫先行

- 用户确认第 8 节决策。
- 建立新守卫清单与旧实现反向断言：旧 `GlesCloudOverlay`、`SkyProgram`、`ShaderScene`、`SceneFallback` 在最终迁移后必须不存在或不可达；当前阶段先写能让旧架构失败的测试基线。
- 输出新旧视觉对照基准：珠峰大雪、南极点阴、台风带中雨、玛瑙斯小雨、火星晴/尘、气态行星；记录当前实机问题作为反例。

验收：方案确认；测试与资产脚本框架可运行；不进入功能实现前先锁定验收。

### R1 新引擎模型与程序化资产

- 实现 `core:weatherscene` 配置模型与适配器（复用现有气候/天文/现象纯数据）。
- 实现 `build_weather_assets.py` 生成云切片图集、噪声 LUT、静态回退图与清单哈希。
- JVM 黄金测试：每种预设的关键帧插值、云布局/降水参数确定、资产尺寸与哈希稳定。

验收：高强度场景配置可输出确定的 `FramePlan`；资产总体积达标；无第三方图片；哈希校验通过。

### R2 单线程 GLES 渲染器与离屏视觉验证

- 实现 `SceneEngine` 单线程/单 EGL 上下文：天空 + 云切片 billboard + 雾 + 屏幕雨雪 + 特殊现象 + 淡出/视差 + 色调抖动。
- 关闭旧 3D 步进/bloom/前景 Surface；先通过测试 Activity/离屏渲染或预览页验证各预设画面。
- 对比小米参考观感：珠峰大雪为小而清晰的雪花 + 少量近景柔化，不出现大片白斑；阴天云层有自然明暗，不出现块状。

验收：离线黄金图与截图对照通过；单帧片元成本显著低于旧实现；无 3D 纹理与第二上下文。

### R3 Compose 宿主接入与场景保活

- `WeatherSceneHost` 固定 Hero 背景；移除 LazyColumn 中的场景 Surface；会话状态机与滚动视差接入。
- 质量档启动定档；Lite/Static 回退；Surface 丢失最后一帧兜底；前后台/暂停/离屏保活。
- 首页切城采用快照交叉淡入，停止拖动质量/渲染器不切换。

验收：滚动到底再返回无重建、无空白、无质量跳变；日志单会话单 `glInit`；低端 2 核基准达标；LITE 回退无块状。

### R4 视觉效果与全天气收口

- 细化雪、雨、云、雾、尘、闪电、霜与特殊天体效果；删除旧 `WeatherVeil`、`SoftWeatherVeil`、旧粒子等残留路径。
- 检查所有天体预设观感与性能；把用户反例（珠峰大雪）作为重点视觉验收场景。

验收：全部预设截图与小米参考风格对照；珠峰大雪性能与观感达标；`verify_all.py` 全量通过。

### R5 转场与手势重构

- 实现 `SceneTransitionLayer`、卡片共享容器、目标状态先行、返回手势进度驱动。
- 首页到管理、管理到目的地、搜索添加回首页、首页切城、返回手势与底部 Dock 联动上线；移除通用整页左右平推为主的旧过渡与只共享标题的旧逻辑。
- 保留离屏/失败/关闭动效直接切换兜底。

验收：连续帧截图/录屏核对几何连续；无黑帧/元素消失；快速连点与中途取消稳定；预测返回跟手且可取消。

### R6 清理、测试与归档

- 删除旧下 `core/renderer`、旧 AGSL/软件运行时、旧资产与旧守卫；移除废弃入口与文档描述。
- 更新 `docs/14`、`docs/19`、README、截图与性能记录；归档旧截图目录。
- 执行全量回归：单元、守卫、host-GPU 实机滚动/转场矩阵、低端 2 核、前后台、旋转、减少动效、TalkBack/Monkey（设备可用时）。

验收：全量测试 0 失败；滚动/转场/低端/性能证据归档；工作区干净并分批提交（不 push）。

## 7. 验收标准

### 7.1 视觉

1. 雪：小尺寸清晰雪花、2 至 5 层按档位、近层略大略柔但透明度克制；文字清晰可读；无大片白色光斑；珠峰大雪不再丑陋。
2. 雨：细长雨丝、轨道自然、强降雨仅增加密度与速度，无粗大光晕；中雨、小雨层次明显可辨。
3. 云：多云/阴/雨/雪为自然云层明暗与慢漂移，无块状马赛克；各天体色板与光照符合时段。
4. 回退：LITE/STATIC 回退仍为清晰自研预烘焙云图/整景图；任何页面不出现 72px 像素块。
5. 全部预设与特殊现象保持现有气候语义，不缺失、不重复叠加。

### 7.2 稳定性

1. 首页滚动到底再返回、快速投掷、切页、打开 Sheet、前后台切换、旋转、减少动效：场景不消失、不闪烁、不重置相位。
2. 页面会话创建一次；滚动/返回不产生新 `glInit`；不出现运行期渲染路径切换与质量跳变。
3. 离开页面真正销毁时资源释放干净；后台不泄漏 EGL、线程与纹理。

### 7.3 性能

1. 主路径每帧无 3D 步进、无 bloom、无第二 Surface 线程；单 EGL 上下文。
2. host-GPU：HIGH 档 60fps，janky 接近 0；低端 2 核 + BelowNormal 低档不劣于现有基准（P50 350ms / P95 700ms 相对值），并以新引擎实际数据记录。
3. 内存与包体：云图/回退图总体积控制在预算内；单份纹理缓存；预组合页不创建多个 GL 上下文。
4. 切城/进入管理/选城返回转场在低端下保持流畅，转场期间不出现质量降档。

### 7.4 交互

1. 首页到管理页：共享容器/快照、背景连续、列表错峰、标题折叠；返回手势跟手可取消。
2. 管理页到目的地：目标先行选中，卡片真实 bounds 展开到 Hero，文字晚于场景淡入，背景色连续，清栈直达首页。
3. 搜索添加：直达首页，无多余管理页；离屏卡片或动效关闭直接切换。
4. 首页切城：背景渐变连续，场景快照交叉淡入，Dock 阻尼跟随，无两套 GL 打架。

### 7.5 测试与守卫

- JVM：配置插值、场景计划、资产清单、会话状态机、转场状态机、目标先行选中策略。
- 静态守卫：旧引擎文件/入口不可达、无 72px 主路径回退、单会话单线程、禁止将外部 Surface 放入 LazyColumn 或离屏/Haze 源、资产全部程序化生成且哈希一致。
- 实机矩阵：上述场景与动作组合的连续帧截图 + 关键日志 + gfxinfo 低端数据；不得使用假数据。

## 8. 需用户拍板事项

| 编号 | 决策 | 选项 | 推荐 |
|---|---|---|---|
| D1 | 是否保留文字上方 3D 云穿字 | A：新引擎默认单 Surface，云雨雪都在文字下方，最简洁稳定、性能最好，符合“简单贴近现实”；B：保留一层轻量前景云穿字，由同一引擎会话管理（复杂度与预算增加，需重新控制性能） | **A**（彻底做减法，先回归简单稳定；若日后确需云穿字，再作为独立可选层按新架构补） |
| D2 | 程序化资产形态 | A：构建期用自有脚本烘焙云切片/静态回退图并入库（推荐，运行零生成耗时、性能稳、可哈希校验）；B：运行期首次生成（包体小但启动慢、内存峰值不可控） | **A** |
| D3 | 云的主实现 | A：预烘焙自研云切片 billboard + 轻量光照（最接近小米且性能可控）；B：纯运行时 2D 噪声云（零资产但层次与真实感较弱）；C：继续实时 3D 体积云（否决，性能与稳定性代价过高） | **A** |
| D4 | 回退档位形态 | A：HIGH/MEDIUM/LOW/LITE 四档，LITE 为 1 至 3 张静态云精灵 + 2 层屏幕雨雪；STATIC 整景图仅用于无 GL 或 Surface 失败；B：低端直接整景静态图（性能最高但动态弱） | **A** |
| D5 | 质量策略 | A：启动时按设备能力定档，运行期不自动降档；B：运行期仅在同一引擎内部按 GPU 时间最多降一次并淡入 | **A** |
| D6 | 转场重构范围 | A：首页切城、首页到管理、管理到目的地、搜索添加、返回手势、底部 Dock 全部按新体系重做；B：仅重做管理到目的地与首页切城 | **A** |
| D7 | 代码去留 | A：新建 `core:weatherscene` 后删除旧 `core:renderer`/旧场景运行时，不留双引擎开关；B：新旧并存按开关切换（增加维护与测试面，不推荐） | **A** |
| D8 | 吸顶栏与页面模糊 | A：吸顶栏纯色半透明，不对场景做 Haze 采样；B：保留模糊但需额外快照方案 | **A** |

## 9. 风险与应对

| 风险 | 影响 | 应对 |
|---|---|---|
| 预烘焙云图程序化生成质量不足 | 云看起来假或重复 | 生成脚本先做原型图评审；增加随机变体、图层叠合、时段色调；对比参考截图后再进主路径 |
| 静态资产增大包体 | APK 体积上升 | 控制切片数量与分辨率，WebP/ETC 压缩，预算约 2 至 3 MB；低端共用同一资产 |
| Compose 共享容器与快照转场复杂 | 转场抖动或错位 | 用真实 bounds 采集 + 快照层隔离 Surface；先做单链路原型（管理到目的地），通过后再推广；离屏/失败直接切换 |
| 低端档画面过于静态 | 低端体验单调 | LITE 保留云图缓慢漂移与 2 层屏幕雨雪；只在极端情况用整景静态图 |
| 删除旧引擎影响其他调用点 | 编译/功能回归 | 先建新模块与适配器；列出所有旧引擎引用后一次性替换；每批全量测试与实机回归 |
| 用户仍想念 3D 云穿字 | 视觉预期差异 | D1 单独拍板；如选 B，在新引擎内以单会话同线程实现并给独立性能预算 |

## 10. 调研来源与工作区状态

- 小米 APK 只读分析：`docs/ui_reference/base.apk`；关键着色器 `cloud_lite_*`、`cloud_*`、`snow_screen_fragment_shader.glsl`、`rain_screen_fragment_shader.glsl`、`particle_snow_frag_shader.glsl`；静态资源 `cloud/overcast/snow/rain/fog/sand/sun/mai_{light,dark}.webp` 与 `pad/` 版本；配置 `weather_android_data_OS2.json`、`weather_android.json`。
- APK 字符串证据：`build/apk_analysis/libapp_strings.txt`、`anim_hits.txt`、`anim_hits2.txt`、`anim_hits3.txt`。
- 参考截图：`docs/ui_reference/xiaomi_weather/01_home.png`、`04_city_manage.png`、`05_city_search.png` 等（仅本地内部参考，不分发）。
- 当前实现审计：本仓库 v3.16 及 2026-12-27 稳定性审计文档中的代码位置与模拟器复现记录。
- 本次仅新增调研与方案文档，未修改生产代码；未运行小米应用（仅静态参考），所有“推测”均基于资产、着色器、配置与日志字符串证据。
