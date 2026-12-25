# 模拟器验收截图

> **2026-12-25 C1/C2/C3 说明**：下述 `v3_final/` 截图早于 B1–B5、C1 字体收口、C2 场景回退止血与 C3 排版 2.0，**不再作为当前验收依据**；本机 `xinghou_test` AVD 在 C1–C3 期间启动后 qemu 崩溃（退出码 `0xC0000005`），未采集新截图（含 C3 393/320/200% 全页与底部 16±4dp 像素测量）；最新截图矩阵将在 C13 可用环境/真机统一补拍，不伪造。

## v3.1 排版基线（2026-12-25，早于 B1–C3，仅历史参考）

- `v3_final/`：v3.1 实机验收截图（API 35 模拟器，`xinghou_test`，1080×2340 @440dpi；软件渲染；320dp = 720×1280 @360dpi，平板 = 1680×2520 @320dpi，横屏 = 系统旋转 1）；**已被后续批次取代，仅作历史参考**。
  - `01_home_top.png`：首页首屏（月球 第谷撞击坑；Hero 38%、无环境胶囊、3 日无卡片 + 区间轨、24h 曲线、底部不透明控制区 + 居中 Dock）。
  - `02_home_scroll_1.png` / `03_home_scroll_2.png`：火星 耶泽罗撞击坑下滑后的 24h、仪表、过程摘要、编辑式 2×2 仪表、3×2 生活建议与底部数据说明。
  - 说明：`07_life_advice_sheet.png` 为最新构建在木星 赤道带页打开的建议 Sheet；`01_home_top.png` 复用同一构建周期的月球首屏，`02` / `03` / `09` 为火星管理页等同一版本采集。
  - `05_15day_sheet.png` / `06_15day_hscroll.png`：15 日 Sheet（内容自适应高度、左对齐标题头、今日高亮不压字、夜间文案去重、Canvas 风向箭头、无 AQI）。
  - `07_life_advice_sheet.png`：生活建议 Sheet（统一头部、20dp 页边距、三日发丝分隔、数据说明入口）。
  - `08_settings.png`：设置页（无卡片分组、发丝线、可切换单位强调色）。
  - `09_manage.png`：管理页（112dp 缩略图卡、选中左 3dp 条 + 描边、无额外定位图标）。
  - `10_add.png`：添加页（无添加/对勾图标、无第二行星球/天气，已添加用高亮填充 + 描边 + SemiBold 表示，名称自动换行）。
  - `11_home_320dp.png` / `12_home_320dp_scroll.png` / `12b_home_320dp_bottom.png`：320dp 宽度（首页、24h 详情、底部），无温度压状态行、无文字截断。
  - `13_home_font200.png` / `14_home_font200_scroll.png` / `14b_home_font200_details.png` / `14_15day_font200.png` / `18_add_font200.png`：200% 字体（首页、24h、仪表说明单行 autoFit、15 日 4 列、添加页长名称 3 行完整显示）。
  - `15_home_tablet.png` / `16_home_tablet_scroll.png`：840dp 平板（内容居中 720dp、仪表 4 列、生活建议 6 列、Dock 居中，滚动到底）。
  - `17_home_landscape.png`：真实横屏（Hero 32% + 状态栏、主温度上限 64sp、Dock 居中）。
  - `19_body2.png`：已保存地球 珠穆朗玛峰首页（预警条形态：无图标、3dp 级别条 + 容器底色）。
  - 说明：v3.1 截图均为本轮实机采集，不含假数据填充；模拟器在多次采集后进程偶发崩溃，`20_alert_sheet`、320dp 添加页与最后一轮微调后的 07 之外的个别截图未重新采集，不影响已列截图的验收口径。

## v3.0 观测台历史基线（2026-12-24，已被 v3.1 排版取代）

- `v3_work/`：v3 观测台落地过程与最终实机截图（API 35 模拟器，Pixel 5 1080×2340，440dpi；软件渲染）。
  - `01_home_r1.png`：R1 字体/主题基座后的首页（Sarasa UI SC + 观测片过渡）。
  - `02_home_r2.png` / `03_scroll_r2.png`：R2 首页 40% Hero、3 日卡、24h LazyRow 风速行、2×2 仪表卡、过程卡、3×2 生活建议、72dp 吸顶。
  - `04_15day_r3.png`：R3 15 日 Sheet（16 列：昨天 12/24 + 今天 12/25 高亮 + 后续；高温实线 / 低温虚线；无 AQI）。
  - `05_manage_r4.png`：R4 目的地管理页（标题 / 计数 / 恢复默认 / 搜索 / 预烘焙缩略图卡片 / 选中指示）。
  - `06_home_r5.png`：R5 场景迁移后启动帧（软件渲染器下 SplashScreen，Activity 启动 TotalTime 1214ms）。
  - `07_home_final.png` / `08_home_font200.png` / `09_home_320dp.png`：R6 最终首页、200% 系统字号、320dp 宽度（模拟 `wm density 540`）实机截图，无严重遮挡与裁切。
  - 说明：旧 `verify_20261224_scenes/`、`verify_20261224_current/`、`verify_20261224/`、`audit_20261223/` 为 v1.x / 审计历史归档，不再代表当前视觉。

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
