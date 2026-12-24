# 模拟器验收截图

## 当前基线（v3 观测台，2026-12-24）

- `v3_work/`：v3 观测台落地过程与最终实机截图（API 35 模拟器，Pixel 5 1080×2340，440dpi；软件渲染）。
  - `01_home_r1.png`：R1 字体/主题基座后的首页（Sarasa UI SC + 观测片过渡）。
  - `02_home_r2.png` / `03_scroll_r2.png`：R2 首页 40% Hero、3 日卡、24h LazyRow 风速行、2×2 仪表卡、过程卡、3×2 生活建议、72dp 吸顶。
  - `04_15day_r3.png`：R3 15 日 Sheet（16 列：昨天 12/24 + 今天 12/25 高亮 + 后续；高温实线 / 低温虚线；无 AQI）。
  - `05_manage_r4.png`：R4 目的地管理页（标题 / 计数 / 恢复默认 / 搜索 / 预烘焙缩略图卡片 / 选中指示）。
  - `06_home_r5.png`：R5 场景迁移后启动帧（软件渲染器下 SplashScreen，Activity 启动 TotalTime 1214ms）。
  - `07_home_final.png` / `08_home_font200.png` / `09_home_320dp.png`：R6 最终首页、200% 系统字号、320dp 宽度（模拟 `wm density 540`）实机截图，无严重遮挡与裁切。
  - 说明：v3 截图均为本轮实机采集，不含假数据填充；旧 `verify_20261224_scenes/`、`verify_20261224_current/`、`verify_20261224/`、`audit_20261223/` 为 v1.x / 审计历史归档，不再代表当前视觉。

## 历史基线（2026-12-24 v1.x）

- `verify_20261224_scenes/`：B1 场景底图体系（`a99a807`）模拟器实测（API 35，Pixel 5 1080×2340，440dpi；预置 7 个目的地后逐屏截取）。
  - `01_mars_home_393dp.png`：火星耶泽罗首页，Curiosity 耶泽罗真实地表全景（PD NASA/JPL-Caltech/ASU/MSSS）+ 光照分级动态层。
  - `02_everest_home_393dp.png`：珠穆朗玛峰首页，ScenePlate 真实底图（CC BY 4.0 照片，夜间变体）+ 光照分级/底缘淡出动态层。
  - `03_sgr_a_home_393dp.png`：人马座 A* 首页，Sgr A* 极化底图 + 8.5e9 K 科学计数温度。
  - `04_m87_home_393dp.png`：室女座 M87* 首页，M87* 专属 EHT 底图（不再复用 Sgr A* 图）。
  - `05_milkyway_home_393dp.png`：银河系银核观测面首页，真实银河全景底图 + 光照分级动态层。
  - `06_wasp76b_home_393dp.png`：飞马座 WASP-76b 首页，ESO 高温木星真实概念图底图（不再误走木星 style0）。
  - `07_titan_home_393dp.png`：土星 土卫六首页，第一人称甲烷雾霾地平线（不再使用太空球体照）。
  - `08_mars_home_320dp.png` / `09_everest_home_320dp.png`：320dp 窄屏首页；滚动到底时 Dock 不遮挡 24h 文本，初始视图下 24h 卡温度行部分位于 Dock 下方（与参考 09/11 一致）。
  - `10_everest_home_font200.png`：200% 字体珠峰首页，无裁切重叠。
  - `11_manage_scene_cards.png`：管理页整卡真实底图（Mars/Everest/Moon/Jupiter），不再走程序化卡面。
- `verify_20261224_current/`：最新 APK 布局复测（API 35，Pixel 5 1080×2340，440dpi）。
  - `01_home_latest.png` / `02_detail_latest.png`：393dp 默认首页与详情卡最新版。
  - `04_home_font200_latest.png` / `05_detail_font200_latest.png` / `06_detail_font200_fixed.png` / `07_detail_font200_fixed_scrolled.png`：200% 字体详情卡修复前后对照。
  - `08_320dp_home.png` / `09_320dp_detail.png`：320dp 首页与详情卡。
  - **注意**：`03_cold_start_latest.png` 是开屏动画（SplashScreen 图标动效）的一帧，**不是真实页面截图**，不用于布局验收。
- `verify_20261224/`：B2 之前的模拟器实测截图（API 35，Pixel 5 1080×2340，440dpi）。
  - `01_home_default.png`：默认火星首页，48% Hero，3 日卡条件居中，24 小时卡标题/时间/温度完整可见。
  - `02_home_scrolled_blur.png`：滚动后顶部模糊随主题色，无灰蓝色块；小时卡分割线与详情卡层次。
  - `03_manage_default.png`：整卡天气背景管理页，右上仅恢复默认，已添加 4/10。
  - `04_home_font200.png` / `05_manage_font200.png`：200% 字体首页与管理页，无裁切重叠。
  - `06_manage_320dp.png`：320dp 窄屏管理页完整可读。
  - `07_special_sgr_a.png` / `08_special_titan_K.png`：人马座 A*（K 科学计数、黑洞光环、概率预报）与土卫六（K 单位、甲烷雾霾场景）。
  - `09_manage_swipe_delete.png`：左滑卡片露出红色删除按钮。
  - `verify_20261224_current/10_sgr_texture.png`：人马座 A* 公开极化图纹理叠加（旧半透明叠图方案，已被 ScenePlate 取代）。
  - `verify_20261224_current/11_titan_texture.png`：土卫六 Cassini 球体照叠加（判定不适合第一人称场景，已移出 APK，仅归档）。
  - `verify_20261224_current/12_everest_texture.png`：珠峰 3D 地图素材历史截图。
  - `verify_20261224_current/13_everest_photo.png`：珠峰替换为 CC BY 4.0 照片后的最终基线。
- `audit_20261223/`：第五轮审计在 HEAD `c0f1405` 上发现问题的现场截图（320dp/200% 问题等），保留作为缺陷反证；对应问题已在后续提交修复。

## 历史基线（已归档）

2026-12-23 早期的 01 至 14 正式截图与 `_tmp_new_*` 已移至 `docs/archive/screenshots_legacy_20261223/`，仅作历史追溯，不再代表当前实现。
