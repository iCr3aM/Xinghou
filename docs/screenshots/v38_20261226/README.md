# v3.8 收口实机截图矩阵 `v38_20261226/`

> **版本**：App `0.1`（正式发布版本）  
> **采集时间**：2026-12-26  
> **设备**：AVD `xinghou_test`（API 35，1080×2340 @440dpi），参数 `-avd xinghou_test -no-window -no-audio -no-boot-anim -gpu host -no-snapshot -memory 2048`  
> **命令**：`python scripts/capture_c13_acceptance.py --only default,daynight --archive-dir docs/screenshots/v38_20261226`  
> **数据**：全程使用真实离线目录与引擎数据，不填充假数据；采集结束恢复系统时间并确认无 qemu 残留。

## 结果

- 截图 36 张 PNG + 36 份同名 bounds XML；几何/文本检查 34 项，失败 0；全部阶段通过。
- 阶段：`default`（首页火星、15 日、生活建议、环境折算、多预警/常驻预警、管理页左滑删除/撤销/恢复默认、添加页搜索与直达首页、设置与许可）与 `daynight`（珠峰昼夜三态）。

## 覆盖清单

| 截图 | 覆盖内容 |
|---|---|
| `01`–`03_home_mars_top/mid/bottom` | 首页火星顶部/中部/底部：D6 光照与自转后的火星尘幕场景、逐时/观测、生活建议与数据说明 |
| `04_15day_open` / `05_15day_scrolled_selected` | 15 日横向日列、今日胶囊、无图例/无选中详情区 |
| `07`–`09` | 地球珠峰多预警轮播与预警详情 Sheet（D1 雪山真实感：二维高度场坡面法线光照与雪线） |
| `10`–`11` | 月球纯常驻预警与详情（D4 月海/高地、撞击坑、硬阴影与地照） |
| `12` | 木星 1 bar 云海（D7 土星环/涡旋与条带自转相位） |
| `16`–`17b` | 生活建议首页与 Sheet（三日列标签/图标/温度） |
| `18` / `18_environment_entry` | 环境折算入口与实时换算 Sheet |
| `20`–`27` | 管理页：E1 共享元素卡片、左滑露出删除、撤销恢复、保留 1 个拦截、恢复默认确认/取消/完成 |
| `30`–`35` | 添加页：推荐列表与火星/太阳/核心/系外搜索 |
| `36_add_after_add_home` | E1：搜索添加后写入选中并直达首页（路由去重清栈） |
| `40`–`44` | 设置页与素材许可 Sheet（D2 起仅字体与数据来源，无公有领域折叠行） |
| `45_home_everest_day/dusk/night` | 珠峰昼夜三态（D6 太阳方位/高度→屏幕位置与曝光，D1 雪山光照联动） |

## 同批实机验证

- 关闭任意 Sheet 后首页横滑分页恢复正常（`PagerSyncPolicy.nextPreviousSettledId` 仅在非滚动期更新停稳基线，修复停稳被误判为外部选中而拉回旧页的时序缺陷）。
- 首页↔管理页共享元素过渡、选城返回、搜索添加直达首页、系统返回（预测返回手势）实机冒烟无崩溃。
- 全量离线验证：Python 67/67、audit_v10 152/152、audit_deep 167/167、audit_metrics 14/14、audit_contrast 17/17、audit_data_depth 9/9、verify_mars24 2/2、JVM 277/277、assembleDebug 通过、失败 0。
