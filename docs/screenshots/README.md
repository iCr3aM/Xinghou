# 模拟器验收截图（2026-12-23）

设备：Android 35 模拟器（Pixel 5，1080×2340，440dpi，API 35，x86_64，软件 GPU）。  
方式：`adb install -r app-debug.apk` 后逐屏交互并用 `adb exec-out screencap -p` 截取，无任何假数据或手工填充。

| 文件 | 场景 |
|---|---|
| `01_home_mars_clear.png` | 默认火星 耶泽罗撞击坑（当前日期 Ls≈39.5，晴季）：AGSL 太阳光晕与天空渐变、固定槽位 Hero、底部遮罩 |
| `02_home_earth_night_clouds.png` | 地球 珠穆朗玛峰：fBm 夜间云层、月光、圆点星野 |
| `03_home_jupiter_observation.png` | 木星 赤道带：航天器观测视角（条带、大红斑、边缘大气辉光、左侧压暗） |
| `04_scrolled_blur_header.png` | 下滑状态：Haze 真实背景模糊吸顶栏（淡入淡出）、6 列小时卡完整显示、详情卡固定高度、底部遮罩 |
| `05_fifteen_day_sheet.png` | 15 日 Sheet：固定列槽位、双温折线与数值对齐、风向/风速两行、今日高亮 |
| `06_locations.png` | 目的地页：固定高度卡片、搜索框、状态栏与导航栏留白 |
| `07_data_page.png` | 精简后的数据说明页（1 卡 3 行） |
| `08_mars_dust_storm_2028.png` | 将设备日期设为 2028-01-01（MY39 Ls≈225，τ≈7.2）时的全球尘暴主题：赭色尘幕换色与尘雾遮温度（验证后已恢复系统日期） |
