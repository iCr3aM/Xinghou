# 气候特效 v3.14：分支闪电、云深度切割与全天体气候扩展设计

日期：2026-12-27  
路径分类：架构级（domain 气候状态机、scene 三渲染路径、renderer 粒子门控、静态守卫与单测）。  
范围：复核现有气候是否贴合各天体；补齐地球雨雪强度、火星水冰云/极冠云/CO₂ 霜、金星云内放电/超旋变体、巨行星大红斑/大暗斑/雷暴/极区甲烷霾；复刻小米式分支闪电与前景云深度切割穿字；不新增图片素材、不新增天体、不改页面结构。

## 1. 全量审计：现有气候与天体匹配度

| 天体/模型 | 改造前条件 | 真实气候要点 | 判定与处理 |
|---|---|---|---|
| 地球（Earth） | 晴间多云/晴/多云/阴/降雪/小雨/雷阵雨 | 降水有强度分级，雪有小/中/大雪，暖湿地区雷阵雨 | 缺强度 → 增加 小雨/中雨/大雨、小雪/降雪/大雪，接 `rainHeaviness` 驱动三路径雨丝 |
| 火星（Mars） | 晴/扬尘/高尘/尘暴（仅 τ） | 远日点水冰云带（ACB，Ls 40–145°，赤道至北纬约 30°）；极冠云（秋冬高纬）；冬季高纬 CO₂ 霜；沙尘季分级 | 缺云与霜 → `marsCondition(tau, ls, lat)`：沙尘优先，低尘按季节/纬度生成 `水冰云` / `极冠云` / `CO₂ 霜` |
| 金星（Venus） | 固定「硫酸云」 | 全球硫酸云、超旋云顶、闪电证据仍有争议 | 缺变化 → 12h 确定性槽位生成 `硫酸云` / `硫酸云 超旋` / `硫酸云 云内放电`；云内放电只保留 0.35 弱强度，不生成任何地表雨滴 |
| 木星（Jupiter） | 固定「氨云」 | 大红斑（约 22°S）持续反气旋风暴；氨云对流雷暴 | → 纬度带 `大红斑 风暴`；其余槽位偶发 `氨云 雷暴` 或 `氨云` |
| 土星（Saturn） | 极区「六边形急流」/「纬向云带」 | 极区六边形急流；纬向云带；偶发氨云对流 | 保留极区判定，中低纬偶发 `氨云 雷暴` |
| 天王星（Uranus） | 固定「甲烷云」 | 极区甲烷霾、罕见甲烷云风暴 | 高纬 `极区 甲烷霾`；中低纬偶发 `甲烷云 风暴` |
| 海王星（Neptune） | 固定「强风」 | 大暗斑风暴（约 20°S 生消）、超音速风、甲烷云 | 中低纬槽位生成 `大暗斑 风暴` / `甲烷云` / `强风` |
| 月球/水星 | 无大气（晴/酷热/极夜） | 无大气、无云雨雪 | 保持；不新增降水/云 |
| 冥王星 | 极寒/冰原/薄霾 | 氮冰、极寒、薄霾、霜 | 将 `frost` 移至三路径公共尾部，使极寒/霜/冰条件真正绘制霜花 |
| 木卫一 Io | 火山羽流/SO₂ 霜 | 火山喷流与 SO₂ 霜 | 同上：`SO₂ 霜` 接入公共霜花层 |
| 土卫二 Enceladus | 冰喷泉 增强/减弱、冰面 | 水冰喷泉与冰壳霜 | 同上：`冰/霜` 接入公共霜花层 |
| 土卫六 Titan | 甲烷雨/甲烷云/橙色霾 | 甲烷循环、浓霾 | 已有相位测试锁定的 `甲烷雨` 不变；兼容「甲烷暴雨」触发甲烷雨效 |
| 系外行星 | 铁雨、岩浆海、热木星、亚海王星等 | WASP-76b 铁雨、KELT-9b 铁雨、55 Cnc e 岩浆海 | 目录现有天体保持；不新增 HD 189733b 等无目录天体（避免伪造可玩地点） |
| 黑洞/超新星/磁星/银河/深海/太阳 | 各自专属场景与现象 | 非气象类天体事件 | 保持，不纳入降水/云参数 |

## 2. 联网调研依据

- 火星水冰云带（ACB）与季节云：`https://insu.hal.science/insu-01814976/file/acrefore-9780190647926-e-114.pdf`；NASA CRISM 云研究 `https://ntrs.nasa.gov/api/citations/20240003611/downloads/JGR%20Planets%20-%202023%20-%20Khayat.pdf?attachment=true`；NASA 火星冬季霜雪 `https://www.nasa.gov/missions/mars-reconnaissance-orbiter/nasa-explores-a-winter-wonderland-on-mars/?site=insight`；MCS CO₂ 雪 `http://luna1.diviner.ucla.edu/~dap/pubs/059.pdf`。
- 金星硫酸云、超旋与闪电争议：`https://azmth.space/venus/learn/atmosphere-of-venus`；`https://arxiv.org/pdf/2409.13256`；`https://www.discovermagazine.com/does-lightning-exist-on-venus-nasa-s-parker-solar-probe-may-help-this-50-year-old-hypothesis-50093`。
- 巨行星风暴、闪电与暗斑：`https://arxiv.org/html/2606.29362`；`https://ntrs.nasa.gov/api/citations/20190001263/downloads/20190001263.pdf`；Uranus/Neptune 云与风暴 `https://arxiv.org/pdf/2201.04516v2.pdf`、`https://www.cosmos.esa.int/documents/13611/1854427/20190704_Hueso.pdf`。
- 土卫六甲烷循环：`https://agupubs.onlinelibrary.wiley.com/doi/full/10.1002/2016JE005240`；`https://climate.fas.harvard.edu/files/climate/files/mitchell.lora_.16.titan_.climate.review.pdf`。
- 木卫一/土卫二/冥王星霜冰与喷流：`https://www.nationalacademies.org/index.php/read/26522/chapter/11`；`https://arxiv.org/pdf/2410.04595v1`；`https://cfpl.ae.utexas.edu/wp-content/uploads/2025/07/dePater-Goldstein-and-Lellouch.pdf`。
- 系外行星铁雨/玻璃雨背景：`https://pmc.ncbi.nlm.nih.gov/articles/PMC7212060/pdf/EMS85600.pdf`；`https://arxiv.org/pdf/2109.00163v2.pdf`。
- 小米天气 APK 本地参考（`docs/ui_reference/base.apk`）：`thunder_frag.glsl` 分支闪电（程序化线段/扰动）、`cloud_fragment_shader.glsl` 的 `depthCuttingAlpha` 与 `// used for cloud through text`、`cloud_earlyz_fragment_shader.glsl` 预深度通道。本实现以程序化 SDF/2D 深度切割近似复刻，不引入纹理资产。

## 3. 视觉与性能实现

### 3.1 程序化分支闪电（三路径同式）
- `NOISE_COMMON` / GLES / Kotlin 软件回退均新增 `boltSegDist` 与 `lightningBolt(uv,t,seed)`。
- 与 `lightningFlash` 共用 6 秒槽位哈希：`strikeOn` 为 0 时立即 `return 0.0`；仅击穿脉冲窗口 `boltEnv >= 0.015` 才计算 6 段距离（主干 3 段 + 两条分叉各 1–2 段），输出 `(core * 0.95 + glow * 0.32) * boltEnv`。
- 黄线为主干，`core` 细亮、`glow` 柔光；无图片纹理、无全屏亮带；未击穿时开销接近 0。
- 地球、高山、DECK 云海、金星与 GLES 均继续由 `uPhenomena2.x` 门控。

### 3.2 云深度切割穿字（2D 近似）
- `VEIL_AGSL` 前景云：2 层 `vnoise`（x 方向慢漂、y 方向拉伸）合成 `cloudField`；移动切割面 `cut = 0.48 + 0.10 * sin(t * 2.1)`；`smoothstep(cut, cut + 0.24, cloudField)` 形成云团，叠加边缘 `rim` 与纵向 `band`；alpha 上限 0.86，白字保持可读。
- 仅 `uCloudVeil > 0.01` 时执行并采样；晴朗天气 `foregroundCloudFor=0`，VEIL 入口直接跳过。没有新增全屏 fBm 或纹理采样。
- 说明：真正 3D 深度预通道需要 Compose + GL 合层重构，仍列为后续架构选项；当前 2D 切割已实现“云团在文字前经过”的视觉与零纹理、低开销目标。

### 3.3 雨雪强度与公共霜花层
- `ScenePhenomena` 新增 `rainHeaviness`：暴雨/大雨 1、雷阵雨 .85、中雨/阵雨 .55、小雨 .25；仅地球雨条件生效；`uRainHeavy` 驱动 AGSL/软件回退雨丝网格密度、下落速度、单滴亮度与门限。
- 地球 `earthDayState`：降雪按温度与确定性抽签分 小雪/降雪/大雪；降雨非雷雨日分 小雨/中雨/大雨。
- `frost`/`raindrop` 从 Earth mode1 内部迁移到 SKY 主函数公共尾部（AGSL 与软件回退各一处），使火星 CO₂ 霜、冥王星极寒/冰、木卫一 SO₂ 霜、土卫二冰/霜共享同一表层；无霜/雨滴条件不执行。

### 3.4 火星云与巨行星视觉联动
- 火星 mode0 低尘云条件设置 `cloud=0.55`、冷蓝 `cloudColor`；着色器仅增加 `if (uCloud > 0.01)` 分支，2 次 `vnoise` 构成冷色云团，无额外 fBm。
- 火星色板新增 `水冰云/极冠云` 冷灰蓝与 `霜` 冷靛蓝分支；`SceneModel` 云量/风暴纯函数识别 `风暴/雷暴/霜/云`。
- 金星 `云内放电` 仍使用 2 层 fBm 既有云带，仅触发弱 `lightning=0.35` 与原有局部闪光，不叠加雨滴（ParticleModel 仍对金星直接返回 `TYPE_NONE`）。
- 气态巨行星新条件（氨云雷暴、极区甲烷霾、大红斑/大暗斑风暴）由 DECK 云海、涡旋与闪电分支表现；`ParticleModel` 对木/土/天/海四类 DECK 场景返回 `TYPE_NONE`，避免青壮氨云雷暴叠加地球式雨滴。
- 木星大红斑、海王星大暗斑仍由 DECK/AGSL 既有 `vortex` 参数与 `storm` 云量驱动；本次补齐数据条件与风暴强度，不改变原有场景构图。

## 4. 交叉审计结论与修正

1. **金星闪电误强**：条件「硫酸云 云内放电」若先匹配通用「雷」会触发 1.0，且措辞暗示强雷暴；已改为 `cloud 条件优先`：金星恒定 0.35，且文案用「云内放电」而非「雷暴」。
2. **霜花只在 Earth mode1 生效**：审计发现 Pluto/Io/Enceladus/Mars 的 `frost` 永不渲染；已移到公共尾部并在 AGSL/软件回退各保留 1 处，避免重复叠加。
3. **火星水冰云误带霜**：曾将 `水冰云` 纳入 `cryoFrost`，会在云天错误叠加表面霜；已收紧 `MARS_TWILIGHT -> 霜`，水冰云只走云层。
4. **巨行星粒子错配**：新增「氨云 雷暴」含「雷」、「极区 甲烷霾」含「霾」，旧 `ParticleModel` 会生成雨滴/尘粒；已对气态 DECK 场景关闭粒子叠加并新增单测。
5. **沙尘优先**：火星高 τ 仍先命中 尘暴/高尘/扬尘，避免低尘云霜覆盖沙尘季；单测覆盖 τ=3.2 仍为尘暴。
6. **静态守卫同步可证伪**：更新 `audit_deep.py` 旧闪电/云丝字符串断言，并新增雨强、气候扩展、公共霜花尾部、分支闪电早退等守卫；旧字符串 `alpha += uCloudVeil * wisps * band * 0.30;`、`lightningFlashG(vec2(uv.x, 1.0 - uv.y), ...)` 已反向禁止。
7. **测试约束**：`ClimateEngineTest` 锁定 Mars 高 τ=尘暴、Earth 暖湿雷阵雨/寒冷无雷；`SpecialWeatherEngineTest` 锁定 Titan 相位「甲烷雨」未改；`ProcessSummaryPolicyTest` 仍按「硫酸云」前缀输出「硫酸云覆盖」。
8. **火星极区霜可达性**：二次审计发现 `marsTau` 在 Ls 175–325 把 τ 抬到 ≥0.5，旧判断顺序让北半球 CO₂ 霜/极冠云几乎被“扬尘”完全掩蔽；已调整为“强尘（≥1.2）优先，极区霜/极冠云优先于轻度扬尘”，测试改用目录真实 τ=0.42 与北极高原纬度 87.32° 验证可复现。
9. **确定性哈希退化**：原线性乘法槽位哈希存在等差锯齿（巨型每 6h 固定偏移、地球每个点共享同一 seed 导致同步）；改为 SplitMix64 混合并混入经纬度/天体键，保持确定性同时消除同步与周期感。
10. **金星闪电与超旋真正驱动视觉**：普通硫酸云 `lightning=0`，仅「云内放电」0.35 弱闪电；「超旋」`venusSuperRotation=1.35` 加快云带流速；`ScenePhenomenaTest` 同步收紧旧断言（不再把常量弱闪电当作条件驱动）。
11. **指标雨量与逐时不一致**：`AtmosphericEnricher` 地球 `precipMm` 改从逐时 `precipitationMm` 取最大值，与小/中/大雨、雷阵雨及小雪/降雪/大雪分级一致；新增引擎级断言。
12. **GLES 路径对齐与规范写法**：GLES 以 `uPhenomena2.y` 硫酸标记区分金星，金星只保留 0.60 闪光、不画主干；分支闪电 `smoothstep` 改为 `1.0 - smoothstep(0.0002, 0.0022, d)` 升序边，符合 GLSL ES 规范。
13. **粒子与摘要**：GLES 粒子雨/雪强度接入 `rainHeaviness`/`snowHeaviness`；`ProcessSummaryPolicy` 为「风暴」条件输出「风暴过程」。
14. **守卫可证伪性加强**：霜花/雨滴断言从“计数=1”升级为“位于所有 mode 分支之后的公共尾部、旧注释不存在、旧位置字符串反向禁止”；雨丝断言新增旧阈值 `0.972`/旧网格位移反向禁止；闪电断言补齐 AGSL/软件调用点、规范 `smoothstep` 与 GLES 金星分支。

## 5. 验证计划

- `:core:domain:test`、`:core:scene:test`、`:core:renderer:test`；新增火星低尘水冰云/极冠云/CO₂霜、金星三变体、巨行星大红斑/暗斑/雷暴/极区霾、雨强档、公共霜花/水冰云/雨强软件回退像素差、粒子门控单测。
- `scripts/audit_deep.py`（含新守卫）、`scripts/verify_all.py --skip-android-test` 全量。
- 模拟器环境延续 v3.13：SwiftShader 重启后反复退出（exit -1073741819），未取得实机截图的不做假绿；软件回退像素差单测与 AGSL 静态/SkSL 语法约束作为离线证据，真机观感复测列为待办。
- 实测（2026-12-27，两轮交叉审计修正后最终）：`verify_all.py --skip-android-test` 全通过——Python 71/71、audit_v10 152/152、audit_deep 192/192、audit_metrics 14/14、audit_contrast 17/17、audit_data_depth 9/9、Mars24 2/2、JVM 306/306（model 13、domain 182、data 6、scene 44、renderer 38、designsystem 13、weather 7、settings 3）、assembleDebug 与 androidTest 编译通过、失败 0、总耗时 209.08s。
