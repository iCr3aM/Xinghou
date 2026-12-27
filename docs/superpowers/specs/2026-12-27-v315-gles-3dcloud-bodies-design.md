# v3.15：GLES 默认后端、真 3D 云预深度穿字与天体扩展设计

日期：2026-12-27  
路径分类：架构级（渲染后端切换、GLES 离屏预深度/合成层、目录与特殊天体引擎、复测与守卫）。  
批准状态：用户已批准设计（2026-12-27）。

## 1. 目标

1. 解决真机/稳定 host-GPU 复测：修复 AVD 软件 GPU 配置，使用 RTX 3070 + host-GPU 模拟器完成真实目录截图、交互与性能复测，记录证据，不造假绿。
2. 真正 3D 云预深度穿字：把 GLES 提升为默认后端，在现有 3D 体积云基础上增加深度预通道与文字上方透明前景云层，以 `depthCuttingAlpha` / `uProgress` / `uSmooth` 实现云层穿过文字。
3. 天体扩展：
   - 原地升级已有主目录 `exo_hd_189733b` 为专属「玻璃雨」天气与视觉；
   - 新增真正未入目录的特殊天体 `k2_141b`（岩雨/岩浆洋/超音速风）。

## 补充（v3.16 程序化分层雨雪与 LUT）

用户后续授权生成程序化贴图/噪声 LUT，并要求彻底解决雨雪缺少分层与遮挡文字观感的问题。实现方案：

- 新增 `core:renderer` 的 `PrecipTexture`（256×256 4×4 程序化雪晶/虚化光斑/雨滴/雨丝图集 + 256×256 可平铺噪声 LUT，零真实图片）与 `PrecipShader`（共享 GLSL，`uPrecipMode/Heavy/Quality/Front/Time/Lut/Atlas`）。
- 雪分层：HIGH 7（远 4 + 近 3）、MEDIUM 5（远 3 + 近 2）、LOW 2（远 1 + 近 1）；雨分层：HIGH 6、MEDIUM 4、LOW 2；像素等比方格（`uv.x * aspect`），近层雪使用虚化光斑图集，雨丝使用核心 + 柔边光晕。低端基准（qemu 2 核 + BelowNormal）显示 LOW 3 层雪略高于纯云成本，已降为 LOW 2 层，复测与纯云基准持平；AGSL 强制回退按拍板保持轻量 2.5D 雪景。
- 前后景合成：主 GLES 场景 path `uPrecipFront=0` 画远层（文字下方）；`GlesCloudOverlay` 透明 Surface 在文字上方以 `uPrecipFront=1` 画近层，ACES 后按预乘 alpha over 合成；地球旧 `ParticleProgram` 雨雪关闭，`WeatherVeil`/`SoftWeatherVeil` 增加 `suppressPrecip` 防叠层；AGSL 强制回退保持既有雪景。
- 实机验证：host-GPU 复测 `backend=gles31`、`cloudOverlay=ready`、无 GL/shader 错误；真实截图 5 张与性能记录归档 `docs/screenshots/v316_20261227/`。

## 2. 复测环境

- 现状：无真机连接；AVD `xinghou_test` 配置 `hw.gpu.enabled=no`、`hw.gpu.mode=auto`，此前实际走 SwiftShader 软件 GPU 并反复崩溃；本机为 NVIDIA RTX 3070，WHPX 可用，emulator 37.3.10。
- 方案：将 AVD 配置改为 `hw.gpu.enabled=yes`、`hw.gpu.mode=host`，使用 `-no-window -no-audio -no-boot-anim -no-snapshot -gpu host` 启动；先验证 `emulator -accel-check`、设备在线与 `RendererDiagnostics` 输出的 GL 版本/host renderer，再执行截图与交互脚本。
- 复测内容：
  - GLES 默认后端与 `xinghou.agsl` 强制 AGSL 回退 A/B；
  - 26 类场景真实数据截图与关键交互（分页、Sheet、生活建议、15 日）；
  - 地球多云/阴/雨/雪下 3D 云穿字前后帧（云团越过温度/状态文字）；
  - HD 189733b 玻璃雨、K2-141b 岩雨；
  - 真实数据，不填充假数据；记录低质量档/CPU 限制下的帧耗时；证据归档 `docs/screenshots/v315_20261227/`（仅保留最新）。
- 若 host-GPU 仍崩溃，依次尝试可验证的稳定 GPU 配置并如实记录失败原因；不将崩溃视为代码通过。

## 3. GLES 默认后端与真 3D 预深度

### 3.1 默认后端切换
- `RendererRuntime`：`glesEnabled` 默认 `true`（或改为 `forceAgsL` 反向开关）；`resolveBackend` 默认走 `capabilities.select()`（GLES 3.1/3.0），仅在 GLES 能力不足（低版本 API33+ 无 GLES3）或运行时初始化失败时回落 AGSL；`STATIC`/quality STATIC 继续走回退。
- 调试入口：保留 `xinghou.gles` 兼容，同时新增 `xinghou.agsl` 强制 AGSL 用于 A/B；`RendererRuntime.warmUp()` 在 GLES 默认启用时提前在后台预热。
- 更新 `RendererCapabilitiesTest` 与静态守卫中旧的「默认关闭」断言，改为可证伪新默认口径（必须断言默认走 GLES、AGSL 显式回退、GLES 失败回落）。
- 视觉对齐：逐个检查 GLES 与 AGSL 的 26 个 `SceneKind`、粒子/云/现象映射；修复因默认切换暴露的差异；`WeatherVeil` 继续作为文字上方天气层（雨雪霜/尘霾）保留。

### 3.2 真 3D 云预深度穿字
- 新增 GLES 预深度与前景云通道（模块 `core:renderer`）：
  - **深度预通道**：复用 `core/renderer/src/main/java/com/xinghou/core/renderer/CloudShader.kt` 的 3D 体积云采样（`CloudNoise` 3D 纹理、`cloudSample`），新增离屏 FBO（颜色 + 深度纹理）输出近云深度/颜色与透射率；在 GLES 3.0 使用 `gl_FragDepth` 或深度输出附件，分辨率按质量档缩放。
  - **前景云合成**：在 `feature/weather/src/main/java/com/xinghou/feature/weather/home/HomeHero.kt` 文字层之后新增透明 `AndroidEmbeddedExternalSurface`（`isOpaque=false`，不拦截触摸），使用独立轻量渲染线程/线程复用与低分辨率 Surface；着色器按 `uProgress`、`uSmooth` 计算切割面，使用 `depthCuttingAlpha` 决定深度更近的前景云像素覆盖文字，其余透明；云参数/噪声纹理与主 GLES 场景同源。
  - **进度驱动**：`uProgress` 由 Hero 相位/漂移驱动，云层在温度/状态文字前自然经过；速度与视觉强度沿用现有 26 秒周期，不引入新页面或按钮。
  - **二选一与回退**：当 GLES 前景云 Surface 激活时，AGSL `WeatherVeil` 的 `cloudVeil` 置 0，避免双重云；GLES 不可用、Surface 失败、STATIC 或低端回退时恢复现有 AGSL 深度切割云（2 层 vnoise）。
  - **性能**：前景云 Surface 使用 0.5–0.75 线性分辨率、4–6 步 raymarch（无自阴影步），HIGH/MEDIUM/LOW 递减，STATIC 关闭；不新增真实图片、不新增全屏 fBm；背景主场景沿用现有质量档云步进预算。
- 仅地球多云/阴/雨/雪/雾霾等有 `foregroundCloud > 0` 条件启用；晴天 `uCloudVeil=0` 时直接跳过前景云 Surface。
- 补丁（用户同意继续）：海拔 ≥3500m 的高山层积云（`TYPE_ALPINE`）删除 2D `applyAlpineClouds`，改为近地平线 3D 体积薄板（altitude 0.04、thickness 0.30），并接入 `cloudForeground` 预深度与文字上方前景云；高山不再回退 AGSL 2D 深度切割。

## 4. 天体扩展

### 4.1 HD 189733b 玻璃雨（原地升级）
- 保留主目录 `exo_hd_189733b`（98 处基础点位不变，云顶温度 1209 K/936°C 口径不变）；更新生成脚本 `build_catalog_v10.py` 的条件/预报文案为「玻璃雨」相关条件与 `windText`（超音速风），catalog JSON 重新生成。
- `ClimateEngine` 的 `EQUILIBRIUM` 分支为 `exo_hd_189733b` 输出确定性玻璃雨条件（保持 steady 云顶温度或不改变温差口径），`WeatherGlyph` 复用 `RAIN`/现有图标，不新增 UI 元素；`ExoplanetRules` 已有玻璃雨风险规则直接生效。
- 新增 `ScenePhenomena.glassRain`；在 AGSL DECK、GLES 天空/DECK、软件回退中绘制蓝色斜向玻璃雨丝/玻璃碎片高光（程序化、无纹理），并保留现有 `ironRain`/`rockRain` 边界，避免所有「雨」误映射为铁雨。
- 来源登记 ESA/Hubble heic1312、NASA Hubble 新闻；更新搜索别名/标签一致性测试。

### 4.2 K2-141b（新增特殊目录）
- 在 `scripts/build_special_catalog.py` 新增 `k2_141b`：
  - 名称：K2-141b（K2-141 b）；类型 PLANET；不可登陆；分类系外行星；场景 `LAVA_PLANET`；
  - 数值依据：NASA Exoplanet Archive/公开研究，轨道约 0.28 天（约 6.7 小时），潮汐锁定，昼侧约 2049 K（A&A 2022），岩浆洋深约 100 km，超音速风约 5000 km/h（约 1.4 km/s，MNRAS 2020）；岩雨循环；`environmentPill`、周期、重力/距离等字段按现有生成器格式补齐；
  - `SpecialWeatherEngine` 新增 `Pattern.ROCK_RAIN`（或等价专用模式）：条件循环包括「岩雨」「岩浆海」「超音速风」，`WeatherGlyphKind` 复用 LAVA/DUST/RAIN；补齐 `specialAdvice`、`AlertEngine` 对「岩雨」的风险提示、`ScenePhenomena` 的 `rockRain`/熔岩场景；
  - 来源清单登记 MNRAS 2020、A&A 2022、McGill/NASA 资料；同步 `build_environment_fields.py`、特殊目录 JSON 与搜索别名。
- 计数与守卫同步：特殊目录 30→31、总目的地 128→129、对比度枚举 384→387；更新 `CatalogParserTest`、`SpecialWeatherEngineTest`、`test_c12_special_calibration.py`、`audit_contrast.py`、`audit_deep.py`、`audit_v10.py`、`audit_data_depth.py`、README/docs。主目录 98 与 12 主组保持不变。

## 5. 交叉审计与验证

- 单测：GLES 预深度 FBO/前景云纯函数与着色器守卫、默认后端回落链、HD 189733b 玻璃雨条件/现象、K2-141b 周期/温度/建议/告警、目录计数与来源校验；新增软件回退/GLSL 静态断言必须能证伪旧实现。
- 全量：`verify_all.py --skip-android-test` 全通过（记录最终 JVM/Python/守卫数字与耗时）。
- 交叉审计：两轮独立子代理只读审查 GLES 默认切换回归、预深度 FBO 正确性/性能、GLSL ES 保留字与三路径一致性、新天体数据与测试假绿；修复所有 HIGH/MED 问题。
- 文档：更新 `docs/14` v3.15 台账、`docs/19`、`README.md` 与源清单；提交本批里程碑（不 push）。
- 不做的内容：不引入新的真实图片/视频/音频；不改页面结构与底部导航；不新增更多未确认天体；不把旧 AGSL 路径删除。

## 6. 调研来源

- HD 189733b 玻璃雨/风速：https://esahubble.org/news/heic1312/ 、https://www.nasa.gov/news-release/nasa-hubble-finds-a-true-blue-planet/
- K2-141b 岩雨/岩浆洋/超音速风：https://academic.oup.com/mnras/article/499/4/4605/5948140 、https://www.mcgill.ca/channels/fr/channels/news/vents-supersoniques-et-pluies-de-roches-un-cocktail-meteo-sur-une-planete-de-lave-325719 、https://www.aanda.org/articles/aa/full_html/2022/08/aa42912-21/aa42912-21.html
- 小米天气 APK 云预深度参考：`docs/ui_reference/base.apk` 中 `cloud_earlyz_fragment_shader.glsl`（preDepth）与 `cloud_fragment_shader.glsl`（`depthCuttingAlpha/uProgress/uSmooth`、`cloud through text`）。
