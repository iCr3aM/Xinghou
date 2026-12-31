# 小米天气启动优化对齐：审计、落地与交叉审计

日期：2026-12-31
对象：`docs/ui_reference/xiaomi_weather.apk`（`com.miui.weather2 18.0.1.4-R`）vs 星候当前 HEAD
状态：**已落地并验证（启动热路径二进制缓存 / 非关键初始化后置 / Activity 防重建 / Baseline Profile）**

---

## 1. 小米天气 APK 启动优化实证

| 证据 | 位置/内容 | 作用 |
|---|---|---|
| Baseline Profile | `assets/dexopt/baseline.prof`（2632B）+ `baseline.profm`（242B），`META-INF/androidx.profileinstaller_profileinstaller.version` | 安装期/首启对启动热路径做 AOT 编译，降低 JIT/解释开销 |
| profileinstaller + androidx.startup | `META-INF/androidx.startup_startup-runtime.version`，合并 `ProfileInstallerInitializer/Receiver` | 运行时可靠安装/上报 profile，不依赖商店时机 |
| 极简 Application | `application android:name="android.app.Application"` 且 `hasCode=false`，入口逻辑由 HyperOS Rust 运行时（`hyperos.rustruntime.v3` + `rust_runtime_version 3.1.0`）承载 | Application/attach 阶段几乎零 Java 初始化 |
| Flutter 引擎预热 | `libhyper_os_flutter.so`：`HyperFlutterPreLoader ctor`、`onFirstFrame callback done`、`--prefetched-default-font-manager`、`--profile_startup/trace-startup`、`AppStartUp` | 引擎/字体/首帧链路预热与追踪 |
| 场景表面预热 | `libapp.so`：`preloadAllSurface startThread/createSurface/drawFirstFrame`、`_getSurface preloadTextureId:`、`onSurfaceFirstFrame` | 目的地 GL 表面在首帧前线程化预热 |
| 系统级启动底图 | `LaunchTheme`（`windowBackground=@drawable/launch_background`，v28）+ 主 Activity 无独立 splash 组件 | 冷启动窗口背景即品牌底图，无自绘开屏延迟 |
| Activity 防重建 | 主 Activity `configChanges=0x00000f34`、`launchMode=2`、`screenOrientation=1` | 旋转/尺寸/键盘/深浅色变化不重建，GL/文本状态全保留 |
| 资源体积控制 | 天气贴图 `webp`（65–126KB/张）、云切片 `.lzstc` 压缩（73–277KB）、`AssetManifest.bin` | 首帧解码/IO 体积小 |

限制：小米为 arm64 + HyperOS Rust 运行时 + 系统组件，无法在本机直接运行采集其启动耗时；以上为静态解包与字符串级实证，不虚构其数值参数。

## 2. 星候落地对照

| 小米手段 | 星候落地 | 状态 |
|---|---|---|
| Baseline Profile + profileinstaller | `app/src/main/baseline-prof.txt`（启动热路径类规则，经 AGP 编译进 APK `assets/dexopt/baseline.prof/.profm`）+ `androidx.profileinstaller:profileinstaller:1.3.1`（合并 Initializer/Receiver） | 已落地，APK 实测含 `assets/dexopt/baseline.prof`（4565B） |
| 数据即取即用（本地 DB/缓存，不解析大 JSON） | `CatalogCodec` 二进制编解码 + `CatalogAssetLoader` 安装时间绑定缓存：首启 JSON 解析后写 `filesDir/catalog_cache_1_<lastUpdateTime>_<versionCode>.bin`，后续冷启动直接二进制反序列化，升级自动失效 | 已落地，模拟器实测 JSON 715ms(debug)/101ms(release) → 缓存命中 125ms(debug)/**6ms(release)** |
| 非关键初始化后置 | `XinghouApplication` 预警调度与桌面卡片同步延后 1200ms；未放置桌面卡片时直接跳过快照读写 | 已落地 |
| Activity 防重建 | `MainActivity` 增加 `configChanges="orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden|uiMode"` | 已落地，旋转同 pid、无开屏重放、GL 会话保留 |
| 系统启动底图 | `Theme.Xinghou` `windowBackground=#080A0F` 与自绘开屏同底色，无白屏跳变 | 已有 |
| 两段式首屏（目录+选中天气先发布） | 前轮已落地 `observeReady/displayBodies` | 已有 |
| R8 体积/启动收益 | `isMinifyEnabled=true` + 离线 release 跳过 lint/注解链路 | 前轮已落地 |
| 场景表面预热 | `SceneSession` pbuffer + FBO 定格帧预热已在架构内；全量表面线程化预热（小米 `preloadAllSurface`）暂不做，避免多 EGL 会话（单会话架构约束） | 登记，不落地 |

## 3. 实测（模拟器 `xinghou_test`，release R8 + 签名包）

| 指标 | 落地前 | 落地后 |
|---|---|---|
| 目录加载（冷启动） | JSON 解析 715ms（debug）/101ms（release） | 二进制缓存命中 125ms（debug）/**6ms（release）**；首启解析后写缓存 |
| `Displayed` | 522–549ms | 200–219ms |
| 冷启动到可交互首页 | 约 1.4–1.5s | 约 0.86–1.20s（debug）/1.2s（release 截帧） |
| APK 体积 | debug 14.6MB / release 6.24MB | 基本持平（+baseline.prof ≈4.6KB） |
| 旋转 | Activity 重建、开屏重放、GL 会话重建 | 同 pid 无重建，横屏布局正常（截图 `rotated_landscape.png`） |

截图：`docs/screenshots/20261231_startup_align/`（first/second 冷启动序列与旋转）。

## 4. 代码审核与交叉审计

- `CatalogCodec` 字段与 `CatalogDto` 一一对应，`CatalogCodecTest` 用全量 129 目的地做 `encode→decode` 数据类全等校验，损坏/截断返回 null 并由加载器删除坏缓存回退 JSON；缓存文件名绑定 `lastUpdateTime + versionCode`，升级/重装自动失效并清理旧文件。
- `XinghouApplication` 后置初始化不改变语义：`StateFlow` 延迟收集会先收到当前值；预警“启动即检查”依赖 `previous=false` 的既有语义，未变化；桌面卡片新增 id 短路，避免无卡片时的磁盘读写。
- `AndroidManifest` 权限未新增（`audit_v10` 权限守卫通过）；禁用词守卫此前因注释含“快照”失败，已改为“本地卡片数据”。
- 静态守卫新增 4 组（目录缓存/后置初始化/configChanges/Baseline Profile），`audit_weatherscene` 69 项、`audit_v10` 123 项、`audit_deep` 175 项、Python 自测 73 项全绿。
- 已知保留项：Baseline Profile 为人工整理的启动热路径类规则（非 Macrobenchmark 采集）；离线无 `com.android.test` 插件与独立 benchmark 模块，待联网后可用既有 `XinghouBaselineProfileBenchmark` 思路生成实测 profile；多表面线程化预热与单 EGL 会话架构冲突，维持单会话。

## 5. 复核命令

```bash
python scripts/verify_all.py          # Python 73 / audit_v10 123 / audit_deep 175 / audit_weatherscene 69 / JVM 全量
python scripts/audit_weatherscene.py  # 含本轮 4 组启动对齐守卫
```
