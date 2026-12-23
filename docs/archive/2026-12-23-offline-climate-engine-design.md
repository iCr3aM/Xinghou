# 星候离线气候引擎与物理化目录设计规格

> 日期：2026-12-23  版本：v1.0 离线可用版  
> 范围：完全离线、零联网、纯本地模拟数据；所有数据由物理模型与已入库公开基准确定性生成。

## 1. 背景与问题

`scripts/climate_model_v06.py` 与 `data/processed/mars_model_params.json` 已完成基于 MEDA 五传感器均值的火星 1D 能量平衡模型校准（16 个有效 sol 日均 MAE 2.90 K、24 h 曲线 RMSE 5.25 K；4 个留出 sol 曲线 RMSE 5.77 K），且 `scripts/verify_mars24.py` 通过两组 NASA GISS 官方算例。但当前 App 实际读取的 `core/data/src/main/assets/offline/catalog_v10.json` 由 `scripts/build_catalog_v10.py` 以各天体常数加纬度微差生成，完全没有接入上述模型，导致：

- 默认火星耶泽罗撞击坑显示 −64°C、日较差 4°C；MEDA 实测日均 −52.6°C、日较差约 60 K；
- 月球 −23°C ±12°C（Diviner 赤道 +116°C 至 −180°C）、水星 167°C ±16°C（热极 +432°C 至 −181°C）；
- 土星 −185°C（NASA 1 bar 134 K = −139°C）、天王星 −214°C（NASA 76 K = −197°C）；
- 5 个太阳点位全部标记「光球」并带伪造的 ±50°C 高低温；
- 15 日标签为静态星期序列，与真实日期脱节；逐时标签固定 15:00 至 19:00；珠峰 2.2 m/s 被标为「强风」；AQI 42 硬编码。

同时 `scripts/backtest_v06.py` 依赖 `numpy`，本机离线环境无该库，回测无法执行；`climate_backtest_report.json` 的月球与水星结论文本与同文件中的计算值不一致；金星表 65 km 为 235 K 而 `docs/01` 为 243 K，气压按线性而非 `ln P` 插值。

## 2. 架构与组件

保持现有 9 个模块与单向依赖（`feature -> domain/model/designsystem`，`data -> domain`），不新增 Gradle 模块，不声明 INTERNET 权限。

| 组件 | 位置 | 职责 |
|---|---|---|
| `AstronomyEngine` | `core/domain/.../astronomy/` | 纯 Kotlin：UTC 到各天体本地太阳时 LTST、季节 Ls、太阳赤纬、日距、太阳天顶角；火星完整移植 `verify_mars24.py` |
| `MarsClimateModel` | `core/domain/.../climate/` | 1D 地表能量平衡 + 32 层土壤热传导 + 2 m 气温松弛；参数来自 `mars_model_params.json`；支持尘埃 τ 情景 |
| `AirlessClimateModel` | `core/domain/.../climate/` | 月球/水星无大气 1D 热传导；水星 3:2 共振 + 偏心轨道 |
| `ReferenceClimateModel` | `core/domain/.../climate/` | 金星 VIRA `ln P` 插值、巨行星 1 bar `P^alpha` 与纬向项、太阳分层表、深海常数 |
| `ClimateEngine` | `core/domain/.../climate/` | 输入目录气候参数与 `Instant`，输出当前温度、日高低温、逐时、15 日序列、昼夜与天气短语 |
| `OfflineWeatherRepository` | `core/data/...` | IO 调度加载目录一次，叠加气候引擎结果，持久化选中项 |
| `scripts/backtest_offline.py` | `scripts/` | 纯标准库全天体回测，产出 `data/processed/climate_backtest_report.json` |
| `scripts/build_catalog_v10.py` | `scripts/` | 生成物理一致的 `catalog_v10.json`，附 `climateSpec` 与正确标签 |

### 2.1 数据流

```text
UTC Instant (可注入 Clock，默认 System.currentTimeMillis)
  -> AstronomyEngine: LTST / Ls / declination / r_AU / zenith
  -> ClimateEngine: 按 climateSpec.model 选择物理模型
       -> WeatherSnapshot(currentC, highC, lowC, hourly[6], forecast15[15], condition, glyph)
  -> OfflineWeatherRepository: 合并目录身份/色板/知识 + 动态天气 = CelestialBody
  -> HomeViewModel StateFlow -> HomeScreen / LocationsScreen / FifteenDaySheet
```

当前温度与高低温、逐时、15 日序列全部来自同一个 24 h 或 1 sol 周期曲线，因此不会出现主读数与预报自相矛盾。

## 3. 模型口径与修正

1. **Mars24**：逐式移植 `scripts/verify_mars24.py`，单元测试覆盖两组 NASA 算例（Ls 277.18759°、LTST 00:00:00.72、方位角 179.994°）。
2. **火星**：`albedo=0.455`、`k_soil=0.0443`、`h_sens=6.69`、`eps0=0.51`、`eps_dust=0.0876`、`tau_air_h=0.538`、`tdeep0=210.2`、`tdeep_slope=0.0249`、`tau0=0.42`、`tau_peak=0.0`，`rho_c=1.2e6`，`nstep=144`、`spinup=7`、`nlayers=32`、`depth=1.2 m`。按 Ls、日距和纬度计算逐 sol 曲线；τ 晴 0.30 / 名义 0.42 / 尘暴 2.8。
3. **月球/水星**：`AIRLESS_PARAMS` 与 `_airless_solve` 同样的 1D 热传导；月球太阳日 29.530588 d、水星 87.9691 d 与 `e=0.205630`，水星 3:2 共振按经度计算热极/冷经度。
4. **金星**：节点 0–70 km，65 km 修正为 243 K；气压按 `ln P` 线性插值；地表昼夜温差约 0 K，温度随高程按 VIRA 剖面变化。
5. **巨行星**：1 bar NASA 值（木 165 K、土 134 K、天 76 K、海 72 K），0.1 bar 参考值，`T(P)=T1·P^alpha`，纬向项 `amp·(1/3−sin²φ)`；仅 0.1–1 bar 作为官方参考区间。
6. **太阳**：按参考层与磁活动特征表给唯一值，不伪造高低温；光球 5772 K、本影约 4240 K、日冕 1.5 MK、活动区日冕 4 MK、核心 15 MK；`temperatureKind` 按层区分。
7. **地球**：离线阶段以 2026-12-21 已入库 Open-Meteo 样例作为基准，叠加确定性太阳日变化；不联网、不伪造 AQI 数值；气压按海拔静力公式，风速短语按真实数值分档。
8. **深海**：马里亚纳挑战者深渊 1–4°C、约 1,093 bar、无日照，固定 3°C。

## 4. 数据与 UI 约束

- 保持 86 处目的地、11 个主天体、7 条知识、默认火星耶泽罗撞击坑；不新增现实城市默认入口。
- 主界面禁用词 0 命中；不出现间隔号 U+00B7；负数使用数学负号 U+2212。
- 15 日与逐时标签由当前日期与本地太阳时派生；15 日列对应每个天体自身的一个周期（地球日、火星 sol、月昼等），不写死星期名。
- `displayTitle` 统一为 `parentNameZh + nameZh`，符合 `docs/08` §3.1。
- Hero 仅 1–2 层慢漂/光晕循环动画，遵循 `LocalMotionEnabled`，不可见或后台暂停。
- 选中目的地用 `SharedPreferences` 持久化；目录加载迁移到 `Dispatchers.IO`。

## 5. 验证与验收

| 项 | 通过标准 |
|---|---|
| 离线回测 `scripts/backtest_offline.py` | 纯 Python 标准库可运行；火星全量 16 sol 与 4 留出 sol 指标复现；月球/水星/金星/巨行星/太阳/系外逐项输出误差 |
| Mars24 单测 | 两组 NASA 算例误差 <0.02° / <1 s |
| 气候单测 | 火星耶泽罗日较差 50–70 K；月球 >250 K；水星热极 >500 K；金星 10.5 km 381±2°C；巨行星 1 bar 与 NASA 差 ≤3 K；太阳层级正确 |
| 目录物理审计 | `audit_v10.py` 扩展物理不变量与日期标签检查；全部 PASS |
| 编译 | JDK 17 + SDK 35 下 `:app:assembleDebug :core:domain:test` 成功，产出可安装 APK |
| 离线边界 | `AndroidManifest.xml` 无 INTERNET 权限；`scripts/` 运行不访问网络 |

## 6. 非目标

- 不接入 Open-Meteo、SWPC、MCD 在线接口，不请求任何网络资源；
- 不做地球官方预警、雷达、分钟降水、站点 AQI；
- 不做 `extreme_objects` 温度图鉴、金星 50/60 km 云层参考层入口；
- 不做商业授权、BFF 与多语言切换。
