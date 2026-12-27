# v3.12 专项最小化实机验证（2026-12-27）

- 设备：AVD `xinghou_test`（API 35，1080×2340 @440dpi），`-avd xinghou_test -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect -no-snapshot -memory 2048`；全程使用真实离线目录与引擎数据，不填充假数据；截图时间 2026-12-27 14:37–14:43（Asia/Shanghai）。
- 说明：当前会话 `-gpu host` 启动后进程退出，改用 SwiftShader 软件 GPU 完成功能与观感取证；软件 GPU 帧耗时远低于真机 GPU，不能作为性能通过口径。
- 覆盖与结论：
  - `01_home_mars_smooth.png`：首页火星；Hero 底缘与下方内容背景连续渐变，无硬边分割。
  - `02_everest_snow_a.png` / `03_everest_snow_b.png`：珠峰当日真实「降雪」；AGSL `quality=HIGH` 固定档两帧间隔 0.8s，Hero 区域像素差异 10,794 px，雪花为三层竖向匀速下落 + 轻幅正弦摆动，不再横移或倒落；`05` 时段降雪风险卡正常。
  - `04_15day_open.png` / `05_15day_end.png`：15 日 Sheet 初始（昨日 + 今日 + 后续）与滑到最右；昨日左侧与最后一日右侧外推均平滑连续，无 `stageTop` 双加尖刺，列与风速基线正常。
  - `06_moon_home.png`：月球第谷撞击坑（晴 无大气，45°/54°/34°）；仅显示常驻「强辐射风险」环境提示，无重复热环境/无正午口径；高温/严寒去重文案由 `AlertEngineTest` 覆盖。
  - `07_moon_advice.png`：生活建议 6 图标静态造型；已移除相位源与循环动效，图标清晰居中无裁切。
  - `08_theme_mid_swipe.png` / `09_theme_after_swipe.png`：月球→木星拖拽中与停稳后；整页背景按 Pager 偏移连续插值，强调色随目标页提前启动过渡。
- 性能：SwiftShader 软件 GPU 基线（旧版，固定 `LOW`，珠峰降雪）`50th percentile 109ms / 90th 133ms / 95th 150ms`（209 帧，日志保留在本地 `build/verify_min/perf_baseline_low.txt`）；新版结构开销已下降（全屏云 4×fbm→2×fbm+2×单层噪声、雨雪 veil 4×fbm→1×单层噪声、降雪 3 层哈希网格），但本会话软件 GPU 在新版复测时模拟器崩溃（exit -1073741819），未取得可比帧耗时数字；真机/可用 host GPU 的低端复测列为待办。
