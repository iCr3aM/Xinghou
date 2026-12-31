# 星候：第一人称气候与跟手交互审计（2027-01-01）

## 范围与取舍

本次检查两份离线目录中 154 个地点、70 个分组、25 个 `SceneKind` 的映射，以及从天气条件、现象分档、帧计划到 GL、前景、定格帧、无 GL 回退的路径。详见[自动生成清单](2026-12-27-weather-asset-coverage.md)。按实时主渲染路径统计，33 个地点使用体积云切片，金星走独立的程序化 `VENUS_DECK`，不是旧清单里的第 4 组贴图天空。**映射全覆盖不代表逐个地点实拍，更不是预报准确率或真实视野认证。**

小米天气样本、Flutter AOT 和本地分析的边界见[先前交接](2027-01-01-swipe-flicker-handover-audit.md)。借鉴横向预报、今日列、共享曲线和不打断天气背景的层级。参考截图不能测弹簧，反汇编也没有恢复完整的 Dart 手势源码；下列参数均为星候设计和实测。未引入第三方 APK 的代码、图片或二进制资源。

## 为什么改动这些交互

| 操作 | 以前的风险 | 现在的行为和复验点 |
|---|---|---|
| 15 日、24 小时慢拖和快甩 | 两套吸附规则；日列默认居中；整表被系统拉伸 | `ForecastStrip` 按真实整数列宽和列距从起点吸附，惯性与最终目标都受内容边界约束。只在预报带局部关闭系统拉伸。 |
| 拉到头再反拖 | 原始拖距过大时，回拉会有空程；剩余速度可能带动城市切换 | 只处理横向未消费位移。剩余弹性空间按指数收缩，上限 18dp；反向优先消掉可见位移，余量交回列表。松手、取消回零，减弱动效时不越界。外层纵向仍可滚动。 |
| 跨列看温度 | 低温虚线从首个可见段重画，跨列时虚线相位会跳 | 两条带都把 `Path` 和 `Stroke` 缓存于内容坐标，绘制阶段才读取滚动量；首尾只向数据边沿外推。列、胶囊与曲线在同一层回弹。[Compose 绘制缓存](https://developer.android.com/develop/ui/compose/graphics/draw/modifiers) |
| 查看远期、回到起点 | 回看今天要滑多次；小屏纵向滚动会把标题带走 | 15 日标题固定，今日移出左侧时才出现“回今天”，回到初始视口，保留昨天作比较。右侧关闭位不移动。 |
| 面板拖下又改变主意 | 每次指针移动都发起异步位置更新，回弹与手指竞争 | 短柄和标题都能下拉，直接更新平移，遮罩随手指变淡。短拖归位，可打断；超过 90dp 走剩余行程，关闭回调只触发一次。按钮及横滑条独立。 |
| 图标循环 | 小幅摆动也每帧请求重绘，滚动中与手势争用 | `GlyphMotion` 只降低装饰图标采样频率，用实际时间差保持周期；两条预报带在滚动和惯性阶段冻结自身图标相位，停止后接续，不影响手势、曲线、弹簧和 GL 时钟。 |
| 切换目的地、进出管理 | 切页时天空或颜色断裂；定格帧和实时交接不一致 | 保留 `8a5c78a` 实时双场景与低档定格帧策略、已有卡片共享转场。统一渐隐、纹理锚点和无 GL 位图生命周期；不额外增加整页缩放、延迟或叠加模糊。 |

## 视觉审计与文献边界

标签「观测」只表示现象或形态有观测依据；「推断」包括间接证据与气候模型；「示意」表示视点、速度、颜色或尺度为展示选择。离线预报不是实时遥测。天空不放天体模型；小尺寸天气图标仍是读数符号。

| 场景（地点数） | 依据与修正 | 明确不作的推断 |
|---|---|---|
| `EARTH_NIGHT_CLOUD` (21) | [Osborn 等，MNRAS 2015](https://arxiv.org/abs/1506.06921)：大气湍流导致闪烁。用独立种子控制星位、亮度、色温和快慢噪声，低视线增强起伏但降低透射。云、雾、雨雪遮星。月相和地照仅影响照度。雨雪向下并受横风投影；面南取东风向右。雨滴附着再消退，霜不自动触发降雪。 | 不是实测湍流谱，也不根据模拟风速推算每滴的真实终端速度。雷电为受条件和档位约束的示意。 |
| `SUN_PHOTOSPHERE` (6) | [ESA/NASA Solar Orbiter EUI](https://www.esa.int/ESA_Multimedia/Videos/2024/04/The_Sun_s_fluffy_corona_in_exquisite_detail) 的针状喷流、顺磁场纤维与日冕雨；[活动区伪彩说明](https://www.esa.int/media/the-sun-s-active-regions-coronal-rain-and-solar-moss)。`solarEnvelope` 以局部开放磁束、向上穿行的喷流与沿束回落的暗结替换球面。SUN 的气候输入由母体改为地点，活动区、宁静区和本影不再一律“光球 活跃”。天狼星 B 仅冷色漫射。 | 不画完整太阳、黑子模型或日面边界。暖色是极紫外结构的伪彩，非肉眼色。太阳核心条目也统一借用外层意象，不是核心或本影内部实拍。 |
| `MARS_TWILIGHT` (11) | [NASA Curiosity](https://science.nasa.gov/resource/sunset-in-mars-gale-crater/)：蓝辉只集中在晨昏光照方向；细尘分级、漂移遮星，午夜不再常亮。 | 弱闪参数为分档，不是火星地面闪烁观测值。 |
| `VENUS_CLOUD` (8) | [NASA 金星](https://science.nasa.gov/venus/facts/)：硫酸云幕、强风和层间错动。只在条件包含放电时做弱云内闪亮，去掉地球式雨丝和主干。 | 不把放电当成已证实的常态雷雨。 |
| `TITAN` (1) | [NASA 土卫六](https://science.nasa.gov/saturn/moons/titan/facts/) 的有机霾和烃类循环；甲烷雨与甲烷云分开，专用液滴。 | 不把每片云都画成降水，不从外部俯视湖泊。 |
| `JUPITER_BANDS` (4)、`SATURN_RINGS` (4) | [木星](https://science.nasa.gov/jupiter/facts/)、[土星](https://science.nasa.gov/saturn/facts/)：有组织的纬向风带、相对运动的涡丝和亮暗区。连续笛卡尔坐标扭曲代替存在角度断点的噪声，土星用较柔的层次。 | 不显示整颗大红斑或环系；保留自然明暗带，不把风带本身当成 UI 接缝。 |
| `URANUS_BANDS` (4)、`NEPTUNE_BANDS` (4) | [天王星](https://science.nasa.gov/uranus/facts/)、[海王星](https://science.nasa.gov/neptune/facts/)：分别降低局部反差、加强高速流动与卷丝。 | 色差用于区分主题，非真彩反演；无完整暗斑。 |
| `MOON_NIGHT` (12)、`MERCURY_SOLAR` (8) | [月球](https://science.nasa.gov/moon/facts/)、[水星](https://science.nasa.gov/mercury/facts/) 的外逸层不按地球大气处理。黑底星点稳定，去掉球盘和雾。 | 不把钠外逸画成肉眼可见的浓雾或彗尾；星等与曝光为示意。 |
| `PLUTO_ICE` (12) | [新视野号分层薄霾](https://science.nasa.gov/photojournal/plutos-haze-in-bands-of-blue/)。蓝色层理限冥王星和海卫一，后者为类比。移除心形地貌。 | 复用该色板的彗星、小卫星等不继承霾。海卫一、67P 不在此版本单独模拟喷流动力学。 |
| `ENCELADUS` (2)、`IO` (1) | [卡西尼与哈勃](https://science.nasa.gov/missions/europa-clipper/nasa-missions-provide-new-insights-into-ocean-worlds-in-our-solar-system-3/)、[Webb 对木卫二的观测](https://science.nasa.gov/missions/webb/nasas-webb-finds-carbon-source-on-surface-of-jupiters-moon-europa/)、[Galileo 木卫一羽流](https://science.nasa.gov/photojournal/eruption-on-io-2/)。土卫二冰粒上行、强度有别；木卫一 SO₂ 羽流上行，霜期减弱。 | 木卫二羽流有线索，未检出也不能证明没有；目录、引擎、天气动画与预警均不再给出确定的周期喷泉。 |
| `EXO_HOT_JUPITER` (5)、`HOT_JUPITER` (3) | [Hubble HD 189733 b](https://science.nasa.gov/missions/hubble/nasas-hubble-finds-a-true-blue-planet/) 的硅酸盐推断、[ESO WASP-76b](https://www.eso.org/public/news/eso2005/) 的铁蒸气证据。按条件绘横向玻璃细丝或金属亮滴。 | 不是直接拍到的玻璃或铁滴；褐矮星复用云海不等于同样降水。 |
| `EXO_SUB_NEPTUNE` (5)、`EXO_ROCKY` (12) | [Webb TRAPPIST-1](https://science.nasa.gov/mission/webb/science-overview/science-explainers/what-is-webb-revealing-about-the-trappist-1-system/)；区分云海示意、候选大气薄霾与 `BARE_ROCK`。后者禁用云、雾及大气星闪。 | 对 TRAPPIST-1 b/c、LHS 3844b 的裸岩处理是目录的保守可视化，不宣称完全排除稀薄大气。其他候选世界也没有直接天气观测。 |
| `LAVA_PLANET` (3) | [Nguyen 等，K2-141b 理想模型](https://arxiv.org/abs/2010.14101)：局部热霾、上升灰柱；只有明确的岩雨条件才画岩滴。 | 岩浆海不是降水证据；颜色、粒径、相位为示意。 |
| `BLACK_HOLE` (7) | [NASA 黑洞结构](https://science.nasa.gov/universe/black-holes/anatomy/)：只展示穿过视野的局部吸积物质流动，移除中心暗球、完整环与盘。 | 非广义相对论光线追迹，非所有黑洞都存在可见吸积流。 |
| `SUPERNOVA_REMNANT` (7)、`SUPERNOVA_PROGENITOR` (4)、`MAGNETAR` (3) | [Hubble 面纱星云](https://science.nasa.gov/missions/hubble/hubble-revisits-the-veil-nebula/)、[NASA 恒星类型](https://science.nasa.gov/universe/stars/types/)。局部激波细丝、抛射物和磁场脉动分开。 | 脉冲星等复用材质只表达环境，不按自转频率频闪；不预言爆发时刻。 |
| `GALAXY` (6)、`DEEP_SEA` (1) | [NASA 银河系视角](https://science.nasa.gov/universe/galaxies/)：尘带与稳定星场；[NOAA 海雪](https://oceanservice.noaa.gov/facts/marinesnow.html)：颗粒缓慢沉降，偶发微光。 | 深空探测器不重建实时所指星图；海雪不是雪晶，微光为氛围处理，不是该深度的生物测量。 |

## 可复验记录

- 环境：API 35 `xinghou_test`，1080×2340、60 Hz、主机 GPU。多预警探针采用仓库 C13 固定时刻 2026-12-26 12:00 +08:00，结束后恢复。调试覆盖样片与 release 帧统计分开。
- `forecastEdgesResistThenReturnWithoutMovingTheRestingColumn`：实际 Compose 列坐标，左右端外拉约 17.99dp；放手推进测试时钟 224ms 后，端点误差 ≤0.8dp。该数字是测试采样点，不是承诺的输入延迟。另测大幅越界后短反拖、回今天、关闭动效无越界、24h 末端快甩不切城市、标题短拖与长拖。
- `firstPersonAtmosphereSnapshotsDistinguishAirlessSkyFromScintillation`：同一 GL 会话，360×720 快照上半幅，比较相隔 0.43s、蓝通道变化超过 3 的像素；无气星场原为 511，现为 0。另测有星、地球晴夜不按整秒循环和太阳在 0.6s 内有持续变化。
- 横线：旧云幕矩形被截断。把 alpha 羽化烘入缓存，在源图底缘对齐后做浮点平移；前景粒子同步淡出。主渐隐覆盖到未滚动 Hero 的 1.30 倍，末段使用同一抖动。截图测量方法：逐列取 y 和 y−1 两行 RGB 绝对差最大值，再求横向 P90。火星 `mars_029` y=889 修前 10、修后 1，邻行均为 1；新木星 `jupiter_044` y=887…891 各行 P90 均为 1。独立移除木星角噪声的分支切线，但不能单凭截图认定它是用户设备内接缝的唯一原因。
- STATIC：太阳和风带使用开放笔触，无气世界用确定性星点；其他深空回退允许仅保留渐变。动态与静态不是逐像素相同。低档横滑仍允许使用同着色器的定格帧。
- `glyphStaggerDoesNotRestartWhenTheClockWraps`：使用 1 秒测试周期加速复验。修前编号 5 的图标跨周期从 0.531 跳到 0.014。修后仅第一轮淡入错峰，随后保存一轮标记，规约后每次推进不超过本帧时间上限；跨三轮测试通过。雨、雪、铁雨和甲烷图标的粒子在首尾完全透明，静态初值错开边界。另测暂停不追赶、装饰采样不改变周期。

## 帧时间对照

测试为本地离线 release，默认火星 15 日面板，API 35 AVD，60 Hz，1080×2340。没有在录屏时测性能。438 为本轮前的包；439 已修改预报和场景；440 加入图标调度；441 另修正图标循环边界。以下均为模拟器观察，不是输入延迟或稳定帧率承诺。

- 早期快慢混合测试：每轮横滑 7 次、间隔约 390 ms，按 `dumpsys gfxinfo com.xinghou.weather framestats` 汇总 4 轮。438 复测卡顿 143/1125（12.71%），439 为 144/1132（12.72%），440 为 159/1057（15.04%）。每轮 P95 从 46–48 ms 降至 36–42 ms，卡顿比例却略升。438 第一次运行仅 3/1219（0.25%），与相同版本复测差别很大，不能挑最快一轮作基线。
- 分离慢拖和装饰：每个版本清装后，先记静置 3 秒，再在 y=1640、x=940 和 116 之间往返，4 次各 2150 ms，逐次重置并读取 gfxinfo。初轮 438 → 440 的静置绘制数为 164 → 89，慢拖 Slow UI thread 计数合计 29 → 12、每轮 P95 从 42–53 ms 变为 34–38 ms；但 Janky frames 64/486 → 71/465。静置少绘制是减少装饰更新，不代表手势帧率更高。
- 呈现间隔：用 `dumpsys SurfaceFlinger --latency` 读取主窗口层，按 [AOSP FrameTracker](https://android.googlesource.com/platform/frameworks/native/+/ee4bf4c9660809e7fb967cccfd6bdcfc67b3b113/services/surfaceflinger/FrameTracker.cpp) 第二列取相邻呈现时间差。每版两次清装，顺序新→旧→旧→新。相同坐标，4 次各 1780 ms；每次只取命令开始 250 ms 后到结束前 130 ms 的拖动段，避免把停留和回弹计入；每版合并 8 次。首轮 438 / 440 的 P95 为 30.81 / 31.05 ms。25 ms 为本次 60 Hz 的 1.5 帧间隔观察线，不是系统卡顿定义。

### 最终验证包 3.19.122（441）对照 3.19.119（438）

| 同场复测指标 | 438 | 441 |
|---|---:|---:|
| 静置 3 秒提交绘制数（gfxinfo） | 164 | 88 |
| 静置 3 秒 Janky frames（gfxinfo） | 21/164 | 52/88 |
| 4 次慢拖 Slow UI thread 计数 | 37 | 11 |
| 4 次慢拖各轮 P95（gfxinfo） | 48–53 ms | 34–36 ms |
| 4 次慢拖 Janky frames（gfxinfo） | 63/489（12.88%） | 69/460（15.00%） |
| 8 次慢拖呈现间隔 P50 / P95 / P99 | 16.90 / 29.52 / 32.12 ms | 17.07 / 30.42 / 33.42 ms |
| 呈现间隔超过 25 ms | 74/610 | 92/596 |

**结论：交互行为已修正，不能据此宣布整体更流畅。** 预报图标避免了周期跳位和滚动抢帧，装饰刷新数和慢 UI 计数下降，但新版的慢拖呈现间隔尾部略差，系统标记卡顿的比例也更高。两种 P95 不是同一指标，且 AVD 出现过 GPU P95 为 4950 ms 等异常值。下一步应在相同负载的 60/120 Hz 真机上分别测拖动、放手、反向接管，采集 FrameTimeline 与 [FrameTimingMetric](https://developer.android.com/reference/androidx/benchmark/macro/FrameTimingMetric)，把帧超期、触摸到呈现的延迟、装饰空闲工作量分开验收。
