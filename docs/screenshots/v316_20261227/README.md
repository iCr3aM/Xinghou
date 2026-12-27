# v3.16 程序化分层雨雪与 LUT 实机复测（2026-12-27）

环境：Windows host，NVIDIA GeForce RTX 3070，Android Emulator 37.3.10（AVD `xinghou_test`，API 35，1080×2340 440dpi），启动参数 `-avd xinghou_test -no-window -no-audio -no-boot-anim -no-snapshot -gpu host -memory 2048`。
实际图形栈：`OpenGL ES 3.1 (4.5.0 NVIDIA 621.47)`，SurfaceFlinger `Android Emulator OpenGL ES Translator (NVIDIA GeForce RTX 3070/PCIe/SSE2)`。
应用日志：`backend=gles31`、`glReady version=OpenGL ES 3.1`、`cloudOverlay=ready`、`post=bloom+aces`；无 `GlesInitException`、无 shader compile error、无 FATAL/ANR。

截图均为真实离线目录与引擎计算数据，未填充假数据（时间 2026-12-27 20:05–20:32；01 为最终构建复采，20:17 两帧间隔 700ms 均值像素差 8.52/255，确认动态渲染；02 为 LOW 雪降为 2 层后的复采）：

| 文件 | 场景与验证点 |
|---|---|
| `01_snow_everest_high.png` | 地球珠穆朗玛峰 大雪，HIGH 档：7 层雪（远 4 + 近 3），远处六角薄片/六臂雪晶细小，中近层柔边虚化光斑叠加，近景雪穿过标题与温度文字，文字仍可读 |
| `02_snow_everest_low.png` | 同上 LOW 档（`xinghou.quality low`）：2 层雪（远 1 清晰 + 近 1 虚化），层数/密度下降、近景光斑放大，验证低端降档与质量分层生效 |
| `03_rain_typhoon_medium.png` | 地球西北太平洋台风带 中雨，HIGH 档：6 层雨（远 3 + 近 3），远层细密短雨丝与近层加宽柔边光晕雨丝分层，近层越过标题与温度 |
| `04_rain_manaus_light.png` | 地球亚马逊雨林 小雨，HIGH 档：弱降水档密度/粗细/透明度下降，仍保留远近雨丝层次 |
| `05_snow_everest_agsl_fallback.png` | 珠峰大雪强制 `xinghou.agsl=true` AGSL 回退：保留既有 2.5D 雪景与云切割，`uSuppressPrecip` 不误伤回退路径，按拍板维持低成本回退不做 LUT |

性能（host GPU 仅作相对参考，不代替低端手机验收）：珠峰大雪 HIGH 档重置 gfxinfo 后静置 5 秒，307 帧，`Janky frames: 0 (0.00%)`，P50 20ms / P90 23ms / P95 24ms / P99 30ms，GPU P50 17ms / P99 22ms。

低端基准（`perf_lowend.json`）：qemu 进程限 2 逻辑核 + BelowNormal（host GPU 仍为 RTX 3070，属极端 CPU 压力相对基准，22s 稳定后采样 15s）：

| 场景 | 帧数 | P50 | P90 | P95 | P99 | Janky |
|---|---|---|---|---|---|---|
| LOW 云层 Only（earth_vostok 阴，无降水） | 74 | 350ms | 650ms | 700ms | 700ms | 93.24% |
| LOW 大雪（earth_everest，2 层） | 83 | 300ms | 600ms | 700ms | 800ms | 96.39% |
| LOW 中雨（earth_typhoon，2 层） | 76 | 350ms | 600ms | 650ms | 950ms | 89.47% |
| 自适应默认（HIGH→MEDIUM→LOW→STATIC） | 76（STATIC 后 10s） | 250ms | 450ms | 550ms | 750ms | 88.16% |

结论：低端数据暴露 LOW 3 层雪成本略高于纯云基准后，已将 LOW 雪降为 2 层（远 1 + 近 1）；降档后 LOW 大雪 P50/P95 为 300ms/700ms，与纯云基准 350ms/700ms 持平，且优于 v3.10 低端基线 P50 350ms / P95 950ms，无需继续削减层数或分辨率；自适应档位在约 3.5s 内从 HIGH 降至 STATIC，避免卡死。内存 PSS：大雪 113489KB、中雨 120069KB。
