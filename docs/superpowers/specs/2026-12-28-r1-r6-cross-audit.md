# R1–R6 落地与交叉审计记录

日期：2026-12-28
对应设计：[小米天气交互过渡与性能审计](2026-12-28-xiaomi-interaction-transition-performance-audit.md)

## 1. 交付对账

| 批次 | 设计目标 | 落地状态 | 证据 |
|---|---|---|---|
| R1 | 单一过渡状态机、点击即启动、移除共享元素/整页缩放/180ms 延迟、返回直接对齐 Pager、表面生命周期修复 | 已完成 | `SceneHeroTransition.kt`、`XinghouNavHost.kt`、`ManageDestinationsScreen.kt`、`SceneSession.kt`、`WeatherSceneUi.kt` |
| R1 | 同源 GL 离屏定格帧（卡片/过渡/预热） | 已完成 | `WeatherSceneSnapshots.kt`、`SceneGlProgram.renderSnapshot(FBO)`、`SceneEglCore` pbuffer 回退 |
| R2 | 横滑跟手背景、视差/交叉淡化、移除 Hero 静态回退与整页缩放残留 | 已完成 | `PageSwipeBackdrop.kt`、`HomeScreen.kt` |
| R3 | 静态主题派发去除逐帧全局重组；Pager 状态移出 composition；预组合 1 页；计划缓存；拖动暂 GL；预测返回 layer 读取 | 已完成（非活动页仍保留完整内容壳，见偏差） | `HomeScreen.kt`、`ClimateForegroundOverlay.kt`、`WeatherSceneUi.kt`、`PredictiveBack.kt` |
| R4 | 管理页真实定格帧预览、目标卡片定位、入场背景渐变固定、计划缓存、Dock 跟手联动、弹簧 token | 已完成（Dock 不加模糊，见偏差） | `ManageDestinationsScreen.kt`、`SceneThumbnail.kt`、`FloatingDock.kt`、`MotionTokens.kt` |
| R5 | 定格帧/回退缓存内存上限、低档位降载、单测 | 已完成 | `WeatherSceneSnapshots.kt`（6 张/低档 180 宽）、`WeatherSceneUi.kt`（6 张）、`WeatherSceneModelTest` |
| R6 | 守卫、文档、交叉审计、全量验证、实机冒烟 | 已完成 | `audit_weatherscene.py` 51 项；实机截图 `docs/screenshots/v323_20261228/` |

## 2. 与设计存在差异的落地项（均已登记，不是暗改）

1. **Dock 模糊联动未启用**：设计 R4 提及参考小米底部栏模糊；现有 D8 守卫禁止在场景 Surface 上做模糊采样，且模糊层会增加 GPU 成本。实际改为 `scale + alpha + translationY` 跟手联动。
2. **非活动页内容仍完整组合**：`beyondViewportPageCount = 1` 已收敛为最多 3 页，但未引入 Hero 骨架/延迟列表项；前景层、GL 与滚动桥对非活动页已停止无效更新，后续如需进一步降耗可再拆。
3. **历史步进过渡保持 tween**：确认页/设置页普通淡入淡出保持原 token；城市场景展开/收拢已改弹簧。小米精确阻尼/刚度无法从混淆 AOT 恢复，当前为可调初值。
4. **真实 8 Gen 3 帧率复测待用户设备验证**：本次只完成代码级审计、守卫、JVM/Python 验证与模拟器冒烟；未在用户真机采集 Perfetto 帧时间。

## 3. 验证

- `scripts/verify_all.py`：Python 73、audit_v10 123、audit_deep 175、audit_weatherscene 51、JVM 255/0、instrumented 16/0/3 skipped，总耗时 165.93s，全绿。
- 模拟器冒烟：首页渲染正常；进入目的地管理页显示同源定格帧卡片；选择木星返回首页直接落到木星且无旧页横滑；右滑切回月球第谷撞击坑正常；无 FATAL/GL 报错。
- 实机截图归档：`docs/screenshots/v323_20261228/`（4 张）。
