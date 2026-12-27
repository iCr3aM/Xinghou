# v3.10 收口实机矩阵（2026-12-27）

- 设备：AVD `xinghou_test`（API 35，1080×2340 @440dpi），参数 `-avd xinghou_test -no-window -no-audio -no-boot-anim -gpu host -no-snapshot -memory 2048`；真实离线目录与引擎数据，不填充假数据；脚本 `scripts/capture_c13_acceptance.py --archive-dir docs/screenshots/v310_20261227`。
- 覆盖：默认流程（首页火星、15 日、生活建议、环境折算、管理页删除/撤销/恢复默认、添加页搜索与直达首页、设置与许可）、多形态（320/360/393_150/393_200/320_200/tablet/tablet_200/landscape）、昼夜三态 `45_home_everest_day/dusk/night`、连续帧、性能、低端 2 核、Monkey 与 TalkBack。
- 几何/文本检查：81 项全部 PASS（0 失败），含今日胶囊四向内边距 ≥11.5dp（本轮修复横屏 `82_15day_landscape` 下内边距 0dp：列内容短屏紧凑化后四边 12dp）、叶子文本两两不重叠、底部 16±4dp。
- 性能（`perf/perf_results.json`）：冷启动中位 1226ms；home_scroll 650 帧 P50 18ms / P95 29ms / janky 0.92%；hourly_scroll P50 17ms / 1.5%；fifteen_day_scroll P50 20ms / 0.15%；pager_switch P50 19ms / P95 34ms / janky 2.58%。
- 低端（`perf/lowend.json`）：限 2 核 15 秒采样 P50 350ms / P90 650ms / P95 950ms，场景路径 `AGSL quality=MEDIUM` 降档正常。
- Monkey（`perf/monkey.json`）：seed 42、400 事件，无 FATAL/ANR、App 未崩溃、事后可交互（`interactive_after=true`）。
- TalkBack（`talkback_traversal.json`）：49 步遍历 13 个界面、19 步有焦点、0 禁词命中、服务无崩溃。
- 口径：本轮为 v3.10 H1–H9 与 R1–R7 全部落地后的收口基线；更早基线见 [../README.md](../README.md) 与 [../../archive/README.md](../../archive/README.md)。
