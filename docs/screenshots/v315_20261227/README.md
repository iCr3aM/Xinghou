# v3.15 真机/稳定 host-GPU 复测证据（2026-12-27）

环境：Windows host，NVIDIA GeForce RTX 3070，Android Emulator 37.3.10 (AVD `xinghou_test`，API 35，1080×2340 440dpi)，`hw.gpu.enabled=yes`、`hw.gpu.mode=host`，启动参数 `-no-window -no-audio -no-boot-anim -no-snapshot -gpu host -memory 2048`。
实际图形栈（SurfaceFlinger）：`Google (NVIDIA Corporation), Android Emulator OpenGL ES Translator (NVIDIA GeForce RTX 3070/PCIe/SSE2), OpenGL ES 3.1 (4.5.0 NVIDIA 621.47)`。
应用日志：`backend=gles31`、`glReady version=OpenGL ES 3.1 (4.5.0 NVIDIA 621.47)`、`cloudOverlay=ready`、`particles=compute`、`post=bloom+aces`。

截图均为真实离线目录/引擎数据与当前构建，未填充假数据（共 9 张，含 09 高山 3D 层积云补丁）：

| 文件 | 场景/验证点 |
|---|---|
| `01_home_mars_gles_water_ice_cloud.png` / `02_..._b.png` | GLES 默认后端：火星耶泽罗坑，当前日期低尘水冰云条件与冷色云层、两帧变化 |
| `03_home_mars_agsl_fallback.png` | 调试参数 `--ez xinghou.agsl true` 强制 AGSL 回退 A/B 对照 |
| `04_home_earth_gles_cloud_overlay.png` / `05_..._b.png` | GLES 默认后端：地球珠穆朗玛峰大雪，主场景 + 文字上方透明 3D 前景云预深度层（两帧切割面变化），文字可读 |
| `06_hd189733b_gles_glass_rain.png` | 主目录 HD 189733b 玻璃雨条件、预警与蓝色玻璃雨丝 |
| `07_k2_141b_gles_lava_wind.png` | 新增特殊目录 K2-141b 熔岩场景与超音速风条件（周期内亦出现岩雨/岩浆海） |
| `08_home_congo_gles_3d_cloud_overlay.png` | 地球刚果盆地（非高山）GLES 3D 前景云预深度穿字 ACES 映射后观感 |
| `09_home_everest_gles_3d_cloud_overlay.png` | 地球珠穆朗玛峰（海拔 5200m，高山层积云 3D 体积层）GLES 3D 前景云穿字与大雪，日志确认 `cloudOverlay=ready` |

性能记录（host GPU，仅用于相对参考，不代替低端手机验收）：最终构建 `dumpsys gfxinfo` 重置后执行分页切换 + 首页滚动 + 分页滑动合计 654 帧；`Janky frames: 10 (1.53%)`、50th 20ms、90th 26ms、95th 31ms、99th 48ms；GPU 50th 15ms、90th 19ms、95th 20ms、99th 24ms。冷启动 `am start -W` TotalTime 约 626–770ms。低端手机 / CPU 节流帧耗时仍列为后续待办。

注意：此前 v3.13/v3.14 因 SwiftShader 崩溃未取得的实机观感，本次已在 host-GPU 上补验 GLES 默认、AGSL 回退、火星水冰云、地球 3D 云穿字、HD 189733b 与 K2-141b；历史 v312 等其他目录保留为历史证据。
