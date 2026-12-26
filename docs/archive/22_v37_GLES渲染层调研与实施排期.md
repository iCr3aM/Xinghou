# 22 星候 v3.7 自研轻量 OpenGL ES 渲染层：调研与实施排期

> **状态头**：调研与实施完成；C0–C7 全部落地（C0 渲染层骨架/EGL 线程/回退链；C1 4 帧时段天空调色板、透射率 LUT、天空着色器；C2 地形/山脊五模式 GLSL、气雾高度雾/Mie/漂移与深度合成、质量档细节层数；C3 体积云；C4 粒子与天气：GLES31 compute + SSBO 状态机（45 步预热）+ GLES30 无状态顶点回退、雨/雪/尘三型粒子与预乘 alpha 合成、GLES31 上下文探测与 `xinghou.gles30` 回退开关；C5 后期与光照：离屏场景 FBO、HIGH 半分辨率亮度提取 + 两趟高斯 bloom、三档统一 ACES 合成 + HIGH/MEDIUM dither、SceneThemeResolver 覆盖对接；C6 集成与性能收口：后台预热 3D 噪声/LUT、LUT 进程缓存、首帧初始化耗时日志、冷启动与 2 核测量、回退链全路径核对、截图矩阵归档 `docs/screenshots/v37_20261226/`；C7 文档与截图基线收口）。AVD 稳态 HIGH/MEDIUM 16.6ms、LOW 33.3ms/30fps，2 核默认 HIGH 16.4–16.6ms/60fps，冷启动正常 AVD 604ms 中位与 v3.6 持平、2 核 1.45s 与 AGSL 对照持平，AGSL/STATIC 旧路径无回归；`verify_all` JVM 258/258。C0–C6 提交 `879bbbe` / `7e60af7` / `90665b6` / `2fbb8e4` / `097f1ba` / `c36b760`，C7 文档随最终提交收口（本地 `main`，未 push）。  
> **目标**：按用户拍板的方案 B，为星候新增自研轻量 OpenGL ES 3.x 渲染层（`core:renderer`），承接体积云、气雾、视差、光照角度与 3D 效果；保留 AGSL 与静态回落链；不引入第三方引擎、不新增权限、保持离线与低端基准。  
> **前置**：[docs/21](21_v37_视觉特效落地与小米天气APK参考分析.md)（小米天气拆解、特效方案与引擎选型评估）。

---

## 1. 联网调研结论（参考项目与仓库）

### 1.1 引擎与互操作参考

| 参考 | 关键结论 | 采用方式 |
|---|---|---|
| [Google Grafika – TextureViewGLActivity](https://raw.githubusercontent.com/google/grafika/master/app/src/main/java/com/android/grafika/TextureViewGLActivity.java) | 官方样例：独立 Renderer 线程创建 `EglCore` + `WindowSurface`，以 `SurfaceTexture` 为生产者渲染；`TextureView` 负责把纹理合成到窗口；需自行处理 `onSurfaceTextureAvailable/Destroyed`、`swapBuffers` 阻塞与退出。 | `GlesRenderThread` 生命周期与退出逻辑直接参考 |
| [Android Developers – AndroidExternalSurface](https://developer.android.google.cn/reference/kotlin/androidx/compose/foundation/AndroidExternalSurface.composable) / [AndroidEmbeddedExternalSurface](https://developer.android.google.cn/reference/kotlin/androidx/compose/foundation/AndroidEmbeddedExternalSurface.composable) | Compose 1.7 提供 `AndroidExternalSurface`（SurfaceView 式独立层，默认在窗口后，`surfaceSize` 可低于布局分辨率再拉伸）与 `AndroidEmbeddedExternalSurface`（TextureView 式嵌入合成，支持变换矩阵）。官方建议能用 External 时优先（省电/帧时序好），但嵌入场景/需要变换时用 Embedded。 | 星候 Hero 位于 `LazyColumn` 顶部并随列表滚动、分页时缩放，采用 **`AndroidEmbeddedExternalSurface`**；若后续实测其合成成本高，再评估 `AndroidExternalSurface(Behind)` |
| [Android Media3 – Surface 类型](https://developer.android.google.cn/media/media3/ui/surface) | SurfaceView 比 TextureView 功耗更低、帧时序更准；TextureView 适合需要变换/Alpha/非矩形裁剪的场景。 | 与上一条结合：Hero 需要随列表滚动与分页缩放 → 先用 Embedded（TextureView 路径），记录帧时序 |
| [AOSP – Graphics architecture](https://source.android.google.cn/docs/core/graphics/architecture) | SurfaceTexture = Surface + GLES 纹理的 BufferQueue 消费者模型；TextureView 把纹理再合成到窗口。 | 理解互操作与截图链路（`screencap` 能截到 Embedded 内容） |
| [Android 5.0 API – OpenGL ES 3.1](https://developer.android.com/about/versions/lollipop/android-5.0) / [NDK stable APIs](https://developer.android.google.cn/ndk/guides/stable_apis.html) | GLES 3.0 自 API 18、3.1（compute shader、SSBO、image load/store）自 API 21、3.2 自 API 24；Java 绑定为 `GLES30`/`GLES31`。 | 星候 minSdk 26：GLES 3.0 作为主路径；3.1 compute 作为可选增强（运行时探测） |
| [Khronos docs.gl – glTexImage3D (ES 3)](https://docs.gl/es3/glTexImage3D) / [Khronos 论坛：ES 3 片元使用 sampler3D](https://community.khronos.org/t/use-3d-texture-for-fragment-shader-on-android/104889) | GLES 3.0 原生支持 3D 纹理（`GL_TEXTURE_3D`、`sampler3D`、`glTexImage3D`/`glTexSubImage3D`），无需扩展。 | 体积云/3D 噪声直接使用 `GL_TEXTURE_3D` |
| [ARM – ASTC 3D 纹理与 GPU 粒子](https://community.arm.com/arm-community-blogs/b/mobile-graphics-and-gaming-blog/posts/inside-the-demo-gpu-particle-systems-with-astc-3d-textures) | 移动端可用 ASTC 3D 压缩存 3D 噪声/体素，降低带宽与内存。 | 第一阶段用 R8/RGBA8 小体积 3D 纹理（64³ ≈ 256 KB）即可，不引入压缩工具链 |

### 1.2 体积云 / 大气 / 粒子参考

| 参考 | 关键结论 | 采用方式 |
|---|---|---|
| [Hillaire 2020 – A Scalable and Production Ready Sky and Atmosphere Rendering Technique（PDF）](https://sebh.github.io/publications/egsr2020.pdf) / [Wiley 页面](https://onlinelibrary.wiley.com/doi/10.1111/cgf.14050) | 透射率 LUT + 多散射近似的天空/空气透视方案，可在低端设备实时更新；动态大气/天气参数无需重建大 LUT。 | 天空 pass：2D 透射率 LUT（128×64）+ 简化多散射 + 空气透视 |
| [Guerrilla Games – Nubis Cubed](https://www.guerrilla-games.com/read/nubis-cubed) | 体素云体系：压缩 SDF 加速步进、流体建模、上采样、光照采样加速、云内辉光/暗边近似；说明 2.5D 与 3D 体积的取舍。 | 云 pass 的步进加速（空域跳跃/低分辨率密度）、暗边与银边光照近似 |
| [Jack Tollenaar – Volumetric Cloud Rendering](https://www.jacktollenaar.top/articles/clouds.html) | 基于 Nubis 的体素云渲染教程：ray marching、Beer-Lambert、朝光步进、历史帧重投影（temporal reprojection）降采样数。 | 体积云基础算法与后续时间累积参考 |
| [takram – three-clouds](https://www.npmjs.com/package/@takram/three-clouds) | 工程化特性清单：Beer shadow maps、时间上采样/滤波、光柱（crepuscular rays）、薄雾（haze）。 | 作为云光照与后期特性优先级参考 |
| [Sebastian Lague – Ray-Marching](https://github.com/SebLague/Ray-Marching) | 面向学习的 ray marching/体积渲染示例。 | 仅作算法教学参考，不引入 Unity 代码 |
| [Live Weather Wallpaper（GitLab）](https://gitlab.com/PsyNut/live-weather-wallpaper) | Android 端实时天气动态着色器壁纸的小型开源参考（真实天气驱动云/雨/雪/雾/日月与着色器背景）。 | 参考其“天气 → 参数 → 着色器”映射与低端降级思路（页面抓取受 GitLab 限流，结论以搜索结果与仓库说明为据） |
| [Mozilla Firefox – AndroidImageReader.cpp](https://raw.githubusercontent.com/mozilla-firefox/firefox/main/gfx/layers/AndroidImageReader.cpp) | 用 `eglCreateImageKHR` 把 `AHardwareBuffer` 导入为 EGLImage 再绑定 `GL_TEXTURE_EXTERNAL_OES`。 | 仅作为后续零拷贝/外部纹理扩展参考，C0–C5 不需要 |

### 1.3 第三方引擎评估（已排除）

- [google/filament](https://github.com/google/filament)：PBR 渲染引擎，支持 GLES 3.0/Vulkan；[ARM 分享](https://community.arm.com/cfs-file/__key/communityserver-blogs-components-weblogfiles/00-00-00-20-66/5_2D00_mmg2020_2D00_filament_2D00_romain.pdf) 给出 aarch64 约 480 KiB 压缩体积，Android AAR（1.82）约 5.3 MB（[SourceForge 镜像](https://sourceforge.net/projects/filament.mirror/files/v1.82.0/)）。能力过剩、无现成体积云方案、引入 C++/JNI 与资产管线，维持“不推荐”结论；仅借鉴其“渲染器与 UI 解耦、后端抽象”的工程思想。

### 1.4 本机/模拟器能力核实

- 模拟器 AVD `xinghou_test`（API 35）启动参数含 `androidboot.opengles.version=196609`（`0x30001` → OpenGL ES 3.1），可直接验证 3D 纹理与 compute；真机 minSdk 26 需运行时按 `ActivityManager.deviceConfigurationInfo.glEsVersion` 与 `GLES31` 能力探测降级。
- 项目 Compose 版本：BOM 2024.09.00 → `foundation-android 1.7.5`，已确认包含 `AndroidExternalSurface` / `AndroidEmbeddedExternalSurface`（`javap` 核实）。

---

## 2. 架构设计

### 2.1 模块与边界

- 新增 Gradle 模块 **`:core:renderer`**（Kotlin + `android.opengl.GLES30/GLES31` + `EGL14`，**不写 C++/NDK**：每帧仅十余次 GL 调用，JNI 收益极低，Java 绑定可避免 ABI 分包与 CMake 复杂度）。
- 对外只暴露少量接口，`feature:weather` 不感知 GL 细节：

```
interface WeatherRenderer {
    fun setScene(spec: SceneRenderSpec)      // 复用现有 SceneThemeResolver / SceneSpec 派生
    fun setQuality(quality: SceneQuality)
    fun setPaused(paused: Boolean)
    fun setSize(width: Int, height: Int)
    fun release()
}
```

- `SceneRenderSpec` 由现有 `SceneThemeSpec/SceneSpec` + 新 `GpuSceneParams`（太阳方位/高度、云量/云型、雾密度、4 帧时段调色板、地形模式）组成；不新建第二套天气数据模型。
- 渲染后端选择（`RendererBackend`）：`GLES31`（3D 纹理 + compute）→ `GLES30`（3D 纹理 + instancing，无 compute）→ `AGSL`（现有 API 33+ 路径）→ `STATIC`（现有 plate）。选择结果由纯函数 `RendererCapabilities.select(glVersion, hasCompute, sdkInt)` 决定，可单测。

### 2.2 线程与 EGL 生命周期

```
Compose (AndroidEmbeddedExternalSurface.onInit)
  └─ onSurface(surface, w, h) 协程回调
       └─ GlesRenderThread（独立线程，持有 EGLDisplay/EGLContext/EGLSurface）
            ├─ onSurfaceCreated: 创建 EGLContext（GLES30/31）、编译/链接着色器、上传 3D 噪声与 LUT、建 FBO
            ├─ Choreographer 帧回调：仅当 !paused 且有新帧需求时 draw + eglSwapBuffers（swapInterval=1）
            ├─ onSizeChanged: 重建交换链尺寸与 FBO（按 quality.resolutionScale 或 surfaceSize 低分辨率）
            └─ onSurfaceDestroyed: 释放 surface/context/纹理；协程取消时 join 线程
```

- 参考 Grafika：`Surface` 与 `EGLSurface` 是不同对象；退出时先停帧循环再销毁 EGLSurface/EGLContext，避免 `swapBuffers` 阻塞。
- 暂停策略与 v3.6 一致：`paused || pagerScrolling || 非当前页 || 应用后台` → 停止 Choreographer 回调（不重绘，但保留 EGL 上下文与纹理）；Surface 销毁/内存紧张时释放 GL 资源，恢复时重建。
- 帧节流：`Choreographer.postFrameCallback` 对齐 vsync；低端可降到 30fps（每两帧一绘）作为自动降档动作之一。

### 2.3 渲染管线（单帧，线性空间）

1. **天空 pass**：全屏三角形；2D 透射率 LUT（128×64，启动时或首帧生成）+ 简化多散射 + 空气透视；夜晚星图（程序化或 2K 星图纹理）与银河；太阳圆盘/光晕。
2. **体积云 pass**：`GL_TEXTURE_3D` 噪声（64³ R8 形状 + 32³ RG8 细节，启动时 GPU/CPU 生成，约 0.5 MB 显存）→ 云层 slab 内 ray-march（HIGH 12 步 / MEDIUM 8 / LOW 4，带空域跳过与提前退出）；朝太阳 3 步自阴影（或低分辨率 2D light buffer 近似）；Beer-Lambert + HG 相函数 + 环境光 + 暗边/银边；与天空按深度合成。
3. **地形/山脊 pass**：把现有 AGSL 高海拔雪山等模式移植为 GLSL（保留有界哈希、像素级 AA、分层视差），新增 3D 视角透视与真实法线光照；与云层按深度排序（远山→云→近山可选）。
4. **气雾 pass**：高度雾 + Mie 前向散射 + 噪声漂移；与天空/云/地形统一合成（airlight）。
5. **粒子 pass**（GLES31 时 compute，GLES30 时 instancing/点精灵）：雨/雪/尘/星粒子，SSBO 状态机（参考小米 `particle_*.comp` 与 v3.6 屏幕空间层）；否则回退到屏幕空间雨雪。
6. **后期**：半分辨率 bloom（阈值 + 两趟高斯/降采样升采样）→ ACES 近似 tonemap → 4×4 蓝噪声 dither → 输出。
7. **VEIL**：结霜/玻璃雨滴等屏幕空间效果在 GL 或现有 Compose `WeatherVeil` 中二选一（优先复用现有 VEIL 减少重复）。

### 2.4 Compose 互操作（HomeHero）

- `HomeHero` 场景区域替换为 `GlesWeatherSurface`（内部 `AndroidEmbeddedExternalSurface(isOpaque = true, surfaceSize = 低分辨率尺寸)`），保持：
  - 现有 `fadeOutBottom` 渐变、文字层、`graphicsLayer` 倾斜/漂移（作用在 Compose 容器或 GL 内相机参数）；
  - 分页缩放/滑动暂停/Sheet 暂停/前后台切换；
  - `SceneQuality` 四档与自动降档（连续帧耗时超阈值则降档并记录一次诊断日志）。
- 回退：GL 初始化失败/能力不足/测试注入 → 自动使用现有 `SkyShaderScene`（API 33+）或 `SceneFallback`；回退链每一级都有日志与守卫断言。
- 截图：`AndroidEmbeddedExternalSurface` 属窗口合成内容，`adb exec-out screencap` 可直接截到（与现有验收脚本兼容）。

### 2.5 性能与质量档

| 档位 | 表面分辨率 | 云步进 | 自阴影步 | 地形层 | 粒子 | 后期 |
|---|---|---|---|---|---|---|
| HIGH | 1.0× | 12 | 3 | 3 | compute/instancing | bloom + ACES + dither |
| MEDIUM | 0.75× | 8 | 2 | 2 | 减半 | ACES + dither |
| LOW | 0.5× | 4 | 1 | 1 | 屏幕空间 | ACES（无 bloom/dither，避免暂停/降档色差） |
| STATIC | 静态图 | 0 | 0 | 0 | 无 | 无 |

- 预算：正常 AVD 稳态 P95 ≤ 24ms；2 核低端切换 P50 ≤ 133ms / P95 ≤ 600ms（v3.6 基线不劣化）；冷启动 ~600ms 不劣化（GL 初始化放在首帧后/空闲，与 v3.6 的延迟预热一致）；包体增量 ≤ 300 KB（纯 Kotlin，无大资产）；显存增量 ≤ 20 MB（3D 噪声 + LUT + FBO）。
- 自动降档：滑动平均帧耗时连续 60 帧 > 24ms → 降一档；持续 300 帧 < 12ms 才回升（避免抖动）。
- 测量：`gfxinfo`（整机）+ `GL_EXT_disjoint_timer_query`（若支持，分 pass 计时）+ 冷启动 `am start -W`；2 核低端口径同 v3.6。

---

## 3. 实施排期（批次 C0–C7）

| 批次 | 内容 | 交付物 | 验收 |
|---|---|---|---|
| **C0** | `:core:renderer` 骨架、`RendererCapabilities`、`GlesRenderThread`（EGL14 + Choreographer + 暂停/恢复/销毁）、`GlesWeatherSurface`（AndroidEmbeddedExternalSurface）、纯色/渐变测试 shader、回退链与运行时开关、`HomeHero` 接入（默认关闭→打开验证） | 新模块 + 最小可运行 GL 背景 + 单测 + 守卫 | 模拟器显示 GL 渐变且可暂停/恢复/旋转不崩；回退到 AGSL/STATIC 可验证；`assembleDebug` 与 `verify_all` 通过；无新权限 |
| **C1** | 天空/大气：GLSL 透射率 LUT + 多散射近似 + 空气透视 + 夜晚星空/太阳 + dither；4 帧时段调色板接入 | `sky.frag`、LUT 生成、调色板纯函数与单测 | 昼/昏/夜三态截图与 AGSL 对照；场景守卫；无回退 |
| **C2** | 地形/山脊 GLSL 化（先地球高海拔雪山 + 火星/月球/木星代表场景）+ 气雾（高度雾/Mie/漂移）+ 深度合成 | `terrain.frag`、`fog.frag`、`SceneGpuParams` | 五场景截图；雾/山脊视差；帧耗时实测；旧 AGSL 路径不受影响 |
| **C3** | 体积云：3D 噪声生成、云层 ray-march、自阴影、相函数、暗边/银边、质量档步数；低分辨率空域跳过 | `cloud.frag`、`noise3d` 生成器 | 珠峰/火星/木星云层截图；HIGH/MEDIUM/LOW 档对照；2 核低端帧耗时达标或触发降档 |
| **C4** | 粒子与天气：GLES31 compute（雨/雪/沙/星，SSBO 状态机 + 预热）或 instancing 回退；屏幕空间 VEIL 结霜/雨滴 | `particle.comp` / `instanced.vert`、粒子参数 | 雨/雪/沙场景截图与动画；无 compute 设备回退正常；守卫 |
| **C5** | 后期与光照：4 帧时段关键帧、太阳方位/高度、半分辨率 bloom、ACES + dither；与 `SceneThemeResolver` 对接 | `post.frag`、`GpuSceneParams` 完整化 | 昼/昏/夜/倾斜对比截图；帧耗时；守卫与单测 |
| **C6** | 集成与性能收口：分页缩放/滑动暂停/半分辨率、自动降档、冷启动优化（延迟初始化）、回退链全路径、2 核低端与正常 AVD 测量、截图矩阵归档 | 集成代码 + 性能报告 + `docs/screenshots/v37_*` | 冷启动/切换/稳态达标；无旧 BUG 回归；交叉审计两轮 |
| **C7** | 文档与收口：更新 `docs/03`、`docs/14`、`docs/19`、`docs/20`、`docs/21`、README、截图基线；全量 `verify_all`、提交 | 文档 + 提交 | 全部通过；工作区干净 |

**C3 落地记录**：`CloudNoise.kt`（64³ R8 形状 + 32³ RG8 细节，进程内缓存，可平铺）、`CloudModel.kt`（云型/云量/密度/高度厚度/步进 12-8-4 与自阴影 3-2-1）、`CloudShader.kt`（云层 ray-march + 朝太阳自阴影 + Beer-Lambert + HG 相函数 + 银边/暗边 + 空域跳过）、`SkyProgram.kt`（`GL_TEXTURE_3D` 上传与纹理单元 1/2 绑定）、`GlesShaders.kt`（云在地形之前合成）；新增仅 debuggable 生效的 `xinghou.quality` 档位开关用于三档对照；`uSunPos.y` 上传翻转为底向上坐标系，使太阳/月亮位置与云光照方向同 AGSL 构图一致。模拟器实测：AVD HIGH 16.64ms、MEDIUM 16.66ms、LOW 33.33ms/30fps（0.5× 表面）；2 核 AVD 默认档 16.67ms/60fps；珠峰/火星/木星/月球/太阳截图无回退、无 FATAL；AGSL 旧路径无回归；`verify_all` JVM 251/251、耗时 116.5s。

**C4 落地记录**：`ParticleModel.kt`（雨/雪/尘类型判定与质量档数量 HIGH 720·MEDIUM 60%·LOW 32%·STATIC 0）、`ParticleShaders.kt`（`#version 310 es` compute + SSBO 顶点、`#version 300 es` 无状态回退顶点、共享片元按版本头拼装）、`ParticleProgram.kt`（SSBO 状态机、45 步预热、dispatch + 屏障、预乘混合与点精灵，compute 编译失败自动降级 instanced）；`EglCore.kt` 优先创建 GLES 3.1 上下文并以 `GL_MAJOR/MINOR_VERSION` 复核，失败回退 3.0；`GlesRenderThread.kt` 接入 dt/elapsed 推进、静态帧 dt=0、暂停时切换场景补绘、释放；新增仅 debuggable 生效的 `xinghou.gles30` 强制回退开关。模拟器实测：WASP-76b「铁雨 傍晚」与土卫六「橙色霾」为当日真实数据，`particles=compute` 渲染铁雨/尘粒且两帧位置变化；`xinghou.gles30` 启动日志 `particles=instanced` 画面正常；HIGH 帧耗时 16.57ms/60fps；无回退、无 FATAL。雪型当日无真实目的地（地球全为晴/多云/阴），由 `ParticleModelTest` 4 项与共享粒子管线覆盖。

**C5 落地记录**：`PostModel.kt`（HIGH bloom+ACES+dither / MEDIUM ACES+dither / LOW ACES / STATIC 无后期）、`PostShaders.kt`（亮度提取、可分离高斯、非预乘还原 + ACES 近似 + dither + 预乘输出）、`PostProgram.kt`（场景 FBO + 半分辨率 bloom 乒乓 + 合成，尺寸变化重建、创建失败禁用并回退直出）；`SceneRenderSpec.from` 接入 `SceneThemeSpec` 的 daylight/twilight/dustLevel，`SkyModel` 支持覆盖参数并与 `SceneThemeResolver` 同源。模拟器实测：HIGH `post=bloom+aces` 16.6ms/60fps、MEDIUM `post=aces` 16.6ms/60fps、LOW `post=aces` 33.2ms/30fps（0.5× 表面，与 HIGH/MEDIUM 色调一致）；地球昼、月球夜、土卫六霾、WASP-76b 铁雨与传感器倾斜（左/中/右 13.8 万像素差异）截图正常，无回退、无 FATAL。交叉审计建议项（LOW/HIGH 色调跳变、目标创建失败逐帧重试、守卫乒乓/恢复顺序）已修复。

**C6 落地记录**：`TransmittanceLut.lutData()` 与 `CloudNoise.shapeData()/detailData()` 进程内缓存，`RendererRuntime.warmUp()` 由 `MainActivity` 按实际 GLES 后端门控在后台线程预热；`GlesRenderThread` 首帧成功绘制后记录 `glInit ms=`；`RendererDiagnostics` 新增 `logInit`。性能实测：正常 AVD 冷启动 GL `am start -W` 620/561/604ms（中位 604ms，v3.6 AGSL 基线 598ms 持平）、glInit 41–95ms；2 核 AVD 冷启动 GL 1453/1450ms（AGSL 对照 1436/1399ms）、预热后首帧线程约 300ms、其余约 100ms；稳态 HIGH 16.6ms/60fps（2 核默认档 16.4–16.6ms，max 21ms）、MEDIUM 16.6ms、LOW 33.3ms/30fps（0.5× 表面）；分页滑动期降为 LOW（暂停、30fps），停稳恢复 HIGH；回退链默认 AGSL、`xinghou.gles30` → `particles=instanced`、`xinghou.quality STATIC` → `XinghouScene path=STATIC_PLATE` 全部实测正常；post/particle 初始化失败自动降级直出。内存实测：GL PSS 134.6–136.3MB vs AGSL 114.9MB（+约 20MB，7 目的地预组合最多 5 个 GL 上下文）；暂停时释放 FBO 的 trim 实测无收益且引入恢复抖动，已移除。交叉审计两轮：第 1 轮发现归档截图错配与 LUT 缓存/守卫/日志口径建议，已重拍改名并补 `docs/screenshots/v37_20261226/README.md`；第 2 轮无阻断，补 `lutCache` lazy 与 `logInit` 守卫 token 及变异。

**每批次纪律**：独立提交（不 push）；先写/更新守卫与单测再改实现；模拟器真实数据截图；2 核低端性能对比；独立子代理交叉审计；发现旧 BUG 回归立即修复后再进下一批。

---

## 4. 风险与对策

| 风险 | 对策 |
|---|---|
| 模拟器与真机 GLES 行为差异（精度、扩展、compute 可用性） | 能力探测 + 三档回退；不依赖非核心扩展（如 timer query 仅作可选诊断）；着色器避免未定义行为（初始化全部变量、常量循环上界） |
| EGL/线程生命周期崩溃或泄漏（旋转、切后台、内存压力） | 参考 Grafika 的退出顺序；`onSurface` 协程取消时 join 线程；`release()` 幂等；进程级单例上下文可选但先按页面独立上下文 |
| Compose 互操作（裁剪/圆角/变换/滚动） | 用 `AndroidEmbeddedExternalSurface`（随 Compose 变换与滚动）；Hero 渐变与圆角由 Compose 覆盖层处理；C6 专门做滑动/分页截图回归 |
| 3D 纹理与步进在低端过热/掉帧 | 分辨率缩放 + 步数档位 + 自动降档 + 暂停不重绘 + 30fps 节流；实测数据决定默认档位 |
| 预组合页各自持有 EGL 线程/上下文（实测 7 目的地最多 5 个 GL 线程，暂停态空闲） | 已量化：GL 相对 AGSL PSS +约 20MB（134.6–136.3 vs 114.9MB，低端 4GB 设备约 0.5%）；保留预组合页 GL 以维持滑动期视觉一致，暂停页仅按 0.5× 表面分配；如后续需进一步收敛可改为共享 EGL 上下文 |
| 包体/启动时间 | 纯 Kotlin GL 代码，无大资产；3D 噪声启动后延迟生成；LUT 首帧或后台生成；冷启动口径纳入验收 |
| 截图/自动化验收 | `AndroidEmbeddedExternalSurface` 走窗口合成，`screencap` 可见；验收脚本沿用 v3.6 的 AVD 流程与节点断言 |
| 与现有 AGSL/守卫冲突 | AGSL 路径保留为回退；守卫新增 GLSL/能力选择/回退断言，不删除旧守卫 |

---

## 5. 参考资料（可核验链接）

1. Google Grafika – TextureViewGLActivity：https://raw.githubusercontent.com/google/grafika/master/app/src/main/java/com/android/grafika/TextureViewGLActivity.java
2. Android Developers – AndroidExternalSurface：https://developer.android.google.cn/reference/kotlin/androidx/compose/foundation/AndroidExternalSurface.composable
3. Android Developers – AndroidEmbeddedExternalSurface：https://developer.android.google.cn/reference/kotlin/androidx/compose/foundation/AndroidEmbeddedExternalSurface.composable
4. Android Developers – Surface 类型（Media3）：https://developer.android.google.cn/media/media3/ui/surface
5. AOSP – Graphics architecture：https://source.android.google.cn/docs/core/graphics/architecture
6. Android 5.0 API – OpenGL ES 3.1：https://developer.android.com/about/versions/lollipop/android-5.0
7. Android NDK – Stable APIs（GLES 版本与 API 级别）：https://developer.android.google.cn/ndk/guides/stable_apis.html
8. Khronos docs.gl – glTexImage3D（OpenGL ES 3）：https://docs.gl/es3/glTexImage3D
9. Khronos Forums – 3D Texture in ES 3 fragment shader：https://community.khronos.org/t/use-3d-texture-for-fragment-shader-on-android/104889
10. Hillaire 2020 – A Scalable and Production Ready Sky and Atmosphere Rendering Technique（PDF）：https://sebh.github.io/publications/egsr2020.pdf
11. Wiley – 同论文页面：https://onlinelibrary.wiley.com/doi/10.1111/cgf.14050
12. Guerrilla Games – Nubis Cubed：https://www.guerrilla-games.com/read/nubis-cubed
13. Jack Tollenaar – Volumetric Cloud Rendering：https://www.jacktollenaar.top/articles/clouds.html
14. takram – three-clouds（Beer shadow maps / temporal upscaling / light shafts / haze）：https://www.npmjs.com/package/@takram/three-clouds
15. Sebastian Lague – Ray-Marching：https://github.com/SebLague/Ray-Marching
16. ARM – GPU particle systems with ASTC 3D textures：https://community.arm.com/arm-community-blogs/b/mobile-graphics-and-gaming-blog/posts/inside-the-demo-gpu-particle-systems-with-astc-3d-textures
17. Live Weather Wallpaper（GitLab）：https://gitlab.com/PsyNut/live-weather-wallpaper
18. google/filament：https://github.com/google/filament
19. ARM – What is Filament（体积/设计目标）：https://community.arm.com/cfs-file/__key/communityserver-blogs-components-weblogfiles/00-00-00-20-66/5_2D00_mmg2020_2D00_filament_2D00_romain.pdf
20. SourceForge – Filament 1.82.0 归档（AAR 体积）：https://sourceforge.net/projects/filament.mirror/files/v1.82.0/
21. Mozilla Firefox – AndroidImageReader.cpp（AHardwareBuffer → EGLImage）：https://raw.githubusercontent.com/mozilla-firefox/firefox/main/gfx/layers/AndroidImageReader.cpp
