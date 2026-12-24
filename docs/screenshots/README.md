# 模拟器验收截图

## 当前基线（2026-12-24）

- `verify_20261224/`：本轮模拟器实测截图（API 35，Pixel 5 1080×2340，440dpi）。
  - `01_home_default.png`：默认火星首页，48% Hero，3 日卡条件居中，24 小时卡标题/时间/温度完整可见。
  - `02_home_scrolled_blur.png`：滚动后顶部模糊随主题色，无灰蓝色块；小时卡分割线与详情卡层次。
  - `03_manage_default.png`：整卡天气背景管理页，右上仅恢复默认，已添加 4/10。
  - `04_home_font200.png` / `05_manage_font200.png`：200% 字体首页与管理页，无裁切重叠。
  - `06_manage_320dp.png`：320dp 窄屏管理页完整可读。
  - `07_special_sgr_a.png` / `08_special_titan_K.png`：人马座 A*（K 科学计数、黑洞光环、概率预报）与土卫六（K 单位、甲烷雾霾场景）。
  - `09_manage_swipe_delete.png`：左滑卡片露出红色删除按钮。
  - `verify_20261224_current/10_sgr_texture.png`：人马座 A* 公开极化图纹理叠加。
  - `verify_20261224_current/11_titan_texture.png`：土卫六 Cassini 公有领域纹理叠加。
  - `verify_20261224_current/12_everest_texture.png`：珠峰 3D 地图素材历史截图。
  - `verify_20261224_current/13_everest_photo.png`：珠峰替换为 CC BY 4.0 照片后的最终基线。
- `audit_20261223/`：第五轮审计在 HEAD `c0f1405` 上发现问题的现场截图（320dp/200% 问题等），保留作为缺陷反证；对应问题已在后续提交修复。

## 历史基线（已归档）

2026-12-23 早期的 01 至 14 正式截图与 `_tmp_new_*` 已移至 `docs/archive/screenshots_legacy_20261223/`，仅作历史追溯，不再代表当前实现。
