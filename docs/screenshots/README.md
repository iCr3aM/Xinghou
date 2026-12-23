# 模拟器验收截图（2026-12-23 最终版）

设备：Android 35 模拟器（Pixel 5，1080×2340，440dpi，API 35，x86_64，软件 GPU）。  
方式：`adb install -r app-debug.apk` 后清空应用数据，从默认首页开始按真实交互逐屏操作并用 `adb exec-out screencap` 系列命令截取，无任何假数据或手工填充。

| 文件 | 场景 |
|---|---|
| `01_home_mars_clear.png` | 默认火星 耶泽罗撞击坑：全页连续渐变、通透玻璃卡片、16dp 页边距、底部三件套与 4 个圆点 |
| `02_home_earth_night_clouds.png` | 地球 珠穆朗玛峰：夜间云层、月光、圆点切换后页面主题随场景变化 |
| `03_home_jupiter_1bar_clouds.png` | 木星 赤道带：1 bar 云层高度第一人称云海、地平线霾、低角度日光辉光与暗红涡旋 |
| `04_home_sun_photosphere.png` | 太阳 光球 赤道：光球层观测平台视角，米粒组织等离子海面、暗斑、日珥弧与日冕流带 |
| `05_scrolled_blur_header.png` | 下滑状态：顶栏真实背景模糊、标题与下拉箭头、3 日卡与小时卡 |
| `06_fifteen_day_sheet.png` | 15 日 Sheet：430dp 卡片、固定槽位、全列统一字号、贴点双温曲线、夜间天气与风向箭头、今日高亮 |
| `07_locations_manage.png` | 目的地管理页：16dp 边距、搜索框、天气场景色卡片、统一字号、顶部 X 与 ⋮ 菜单 |
| `08_locations_manage_edit.png` | 管理页编辑态：左侧移除按钮（至少保留 1 个，移除当前项自动切相邻） |
| `09_locations_add.png` | 添加目的地页：仅列 16 处推荐目的地、2 列胶囊、统一 14sp 最多两行、已添加浅色描边 |
| `10_life_advice_sheet.png` | 生活建议详情 Sheet：大标题建议、原因与说明、未来三日对应提醒卡片与专属线性图标 |
| `11_data_page.png` | 数据说明页（1 卡 3 行） |
| `12_mars_dust_storm_2028.png` | 设备日期设为 2028-01-01（MY39 Ls≈225，τ≈7.2）的全球尘暴：整页赭色主题连续过渡、尘幕在 Hero 底缘前淡出 |
| `13_home_deep_sea.png` | 地球 马里亚纳海沟 挑战者深渊：无光超深渊、圆形柔边海雪与生物发光柔点（已移除方块粒子与虚假光柱） |
| `14_home_venus_surface.png` | 金星 麦克斯韦山脉：硫酸云盖下的琥珀色霾与暗色玄武岩平原 |
