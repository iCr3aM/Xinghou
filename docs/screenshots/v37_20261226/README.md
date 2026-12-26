# v3.7 自研 GLES 渲染层实机截图矩阵（2026-12-26）

> 采集环境：AVD `xinghou_test`（API 35，1080×2340 @440dpi，OpenGL ES 3.1），正常与 `-cores 2` 低端配置各测一轮；全程真实离线目录与引擎计算，无假数据。GLES 路径通过仅 debuggable 生效的启动参数开启：`am start -n com.xinghou.weather/.MainActivity --ez xinghou.gles true --es xinghou.quality HIGH`。

| 文件 | 场景与档位 | 说明 |
|---|---|---|
| `earth_day_high.png` | 地球 珠穆朗玛峰 / HIGH | 体积云 + 地形 + 气雾 + 太阳光晕 + bloom/ACES，2 核 AVD 稳态 16.6ms/60fps |
| `earth_day_medium.png` | 地球 珠穆朗玛峰 / MEDIUM | 0.75× 表面、云 8 步、无 bloom，保留 ACES + dither |
| `earth_day_low.png` | 地球 珠穆朗玛峰 / LOW | 0.5× 表面、云 4 步、30fps 节流、ACES 合成（无 bloom/dither） |
| `post_tiers_compare.png` | 地球 / HIGH·MEDIUM·LOW 对照 | 左 HIGH、中 MEDIUM、右 LOW，三档风格一致无色调跳变 |
| `tilt_compare.png` | 地球 / 传感器倾斜左·中·右 | 模拟器加速度传感器注入，视差与构图随倾斜变化 |
| `moon_night_high.png` | 月球 第谷撞击坑 / HIGH | 夜间星空 + 月面 + bloom/ACES |
| `mars_twilight_high.png` | 火星 耶泽罗撞击坑 / HIGH | 晨昏暖红调色板 + 气雾（C3 采集，后续后期仅统一色调） |
| `jupiter_bands_high.png` | 木星 赤道带 / HIGH | 气态条带体积云 + 强风预警场景 |
| `wasp76b_iron_rain_high.png` | WASP-76b / HIGH | 当日真实条件「铁雨 傍晚」，GLES31 compute 粒子（SSBO 状态机）渲染倾斜铁雨 |
| `titan_haze_dust_high.png` | 土卫六 / HIGH | 当日真实条件「橙色霾」，尘/霾粒子与橙色大气 |
| `wasp76b_iron_rain_gles30.png` | WASP-76b / GLES30 回退 | `xinghou.gles30` 强制 GLES 3.0，无状态顶点回退粒子，日志 `particles=instanced` |
| `titan_haze_gles30.png` | 土卫六 / GLES30 回退 | 同上，尘/霾粒子回退路径 |
| `titan_static_plate_fallback.png` | 土卫六 / STATIC | `xinghou.quality STATIC` 走现有静态底图回退（`XinghouScene path=STATIC_PLATE`） |
| `agsl_earth_day_reference.png` | 地球 / 默认 AGSL | 未开启 GLES 的旧路径对照，确认无回归 |

**采集要点**：`wasp76b_iron_rain_high.png` 与 `titan_haze_dust_high.png` 的天气条件来自当日真实数据（WASP-76b 相位落入铁雨区间、土卫六为橙色霾）；地球当日无雨雪条件，雪型粒子由 `ParticleModelTest` 与共享粒子管线覆盖。帧耗时口径来自 `adb logcat -s EGL_emulation` 的 `app_time_stats` 与 `XinghouRenderer` 日志。
