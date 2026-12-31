# 天体气候视觉与素材覆盖清单

更新：2027-01-01
数据来源：`catalog_v10.json` + `catalog_special_v11.json`

## 1. 总览

- 地点总数：154
- 天体/天体组：70
- 场景类型：25 类，多个场景可共用环境材质；缺失映射：无
- 使用自研离线体积云切片的地点：33 / 154（21.4%）
- 专属程序化场景的地点：121 / 154（78.6%）
- 场景覆盖：154/154 地点有场景映射。分类覆盖不等于逐地点实测或物理验证。

## 2. 按场景类型（视觉覆盖）

| 场景类型 | 地点数 | 代表地点 | 覆盖等级 | 视觉实现与素材 |
|---|---:|---|---|---|
| `EARTH_NIGHT_CLOUD`（地球开放天空） | 21 | 珠穆朗玛峰、死海、撒哈拉腹地 因萨拉赫 等 | 体积云切片 + 程序化 | 云雨雪、雾、闪电、贴附水滴与霜；漫射照度，夜间逐星闪烁 |
| `VENUS_CLOUD`（金星浓霾天空） | 8 | 麦克斯韦山脉、玛阿特山、伊师塔高地 等 | 专属程序化 | 超旋硫酸云层与厚霾，放电仅作云内亮度变化 |
| `MARS_TWILIGHT`（火星稀薄天空） | 11 | 奥林匹斯山、盖尔撞击坑、耶泽罗撞击坑 等 | 体积云切片 + 程序化 | 水冰云、漂移尘带，晨昏方向蓝辉，弱星闪 |
| `TITAN`（土卫六有机霾天空） | 1 | 土卫六 | 体积云切片 + 程序化 | 橙色有机霾与条件触发的甲烷大液滴 |
| `JUPITER_BANDS`（木星云海） | 4 | 赤道带、大红斑纬度带（约 22°S）、北极区（约 75°N+） 等 | 专属程序化 | 纬向急流、暖色涡丝，连续坐标域，无风暴全景 |
| `SATURN_RINGS`（土星云海） | 4 | 赤道带、北极六边形、北中纬带（约 45°N） 等 | 专属程序化 | 低对比局部风带，不再绘制环系 |
| `URANUS_BANDS`（天王星云海） | 4 | 赤道带、北极区（约 80°N）、南极区（约 80°S） 等 | 专属程序化 | 低对比青色风带与卷云纹理 |
| `NEPTUNE_BANDS`（海王星云海） | 4 | 赤道带、北中纬带（约 45°N）、南极区（约 80°S） 等 | 专属程序化 | 高对比蓝色风带与快速涡丝 |
| `EXO_HOT_JUPITER`（热木星云海） | 5 | HD 189733b、HD 209458b、WASP-12b 等 | 专属程序化 | 高温风带与条件触发的横向玻璃雨 |
| `HOT_JUPITER`（超热木星等） | 3 | WASP-76b、KELT-9b、鲁赫曼 16B | 专属程序化 | 高温风带与条件触发的铁雨；褐矮星复用云海 |
| `EXO_SUB_NEPTUNE`（亚海王星等） | 5 | 开普勒-22b、K2-18b、开普勒-452b 等 | 专属程序化 | 不透明局部云海，非大气实测图 |
| `EXO_ROCKY`（系外岩质行星天空） | 12 | TRAPPIST-1e、比邻星 b、LHS 1140b 等 | 专属程序化 | 候选大气用专属薄霾；裸岩配置走无云星场 |
| `LAVA_PLANET`（熔岩行星天空） | 3 | 55 Cancri e、K2-141b、开普勒-10b | 专属程序化 | 热霾与灰柱，岩雨需明确条件，不由岩浆海触发 |
| `MOON_NIGHT`（月球等） | 12 | 第谷撞击坑、哥白尼撞击坑、沙克尔顿撞击坑 等 | 专属程序化 | 黑底稳定星场，无地球大气闪烁 |
| `MERCURY_SOLAR`（水星） | 8 | 卡洛里盆地、拉赫玛尼诺夫撞击坑、莎士比亚撞击坑 等 | 专属程序化 | 极稀薄外逸层按无云星场处理 |
| `PLUTO_ICE`（冰质世界等） | 12 | 汤博区、斯普特尼克平原、贝尔顿区 等 | 专属程序化 | 稳定星场；分层薄霾仅供冥王星和海卫一 |
| `ENCELADUS`（土卫二/木卫二） | 2 | 土卫二、木卫二 | 专属程序化 | 冰粒水汽向上喷射，仅土卫二启用 |
| `IO`（木卫一火山天空） | 1 | 木卫一 | 专属程序化 | SO₂ 羽流上升，霜期降低喷发强度 |
| `SUN_PHOTOSPHERE`（太阳外层等） | 6 | 光球 赤道、日冕 1.5 太阳半径、太阳黑子 本影 等 | 专属程序化 | 第一人称局部磁束、针状喷流与回落暗结；白矮星改用冷光 |
| `BLACK_HOLE`（黑洞/类星体） | 7 | A*、M87*、X-1 等 | 专属程序化 | 局部吸积流，中心在画外 |
| `SUPERNOVA_REMNANT`（超新星遗迹） | 7 | SN 1987A、蟹状星云、A 等 | 专属程序化 | 激波前沿与冷暖等离子体纤维 |
| `SUPERNOVA_PROGENITOR`（超巨星/新星前身） | 4 | 参宿四、海山二、RS Ophiuchi 等 | 专属程序化 | 穿过视野的恒星风与抛射物 |
| `MAGNETAR`（磁星等） | 3 | SGR 1806-20、SGR J1935+2154、蟹状星云脉冲星 | 专属程序化 | 不闭合的磁层细丝与蓝白脉冲 |
| `GALAXY`（银河系与深空探测器） | 6 | 银河系银核观测面、韦布望远镜、旅行者 1 号 等 | 专属程序化 | 银道光带、暗尘与稳定双层星场 |
| `DEEP_SEA`（马里亚纳海沟深水） | 1 | 马里亚纳海沟 | 专属程序化 | 深水暗场、缓慢沉降的海雪与稀疏微光 |

## 3. 按天体/天体组（逐项覆盖）

| 天体/天体组 | 地点数 | 场景类型 | 素材/程序化 |
|---|---:|---|---|
| 室女座（3c273）（3C 273 等） | 1 | BLACK_HOLE | 专属程序化 |
| 小行星带（bennu）（贝努 等） | 1 | MOON_NIGHT | 专属程序化 |
| 猎户座（betelgeuse）（参宿四 等） | 1 | SUPERNOVA_PROGENITOR | 专属程序化 |
| 巨蟹座（55 Cancri e 等） | 1 | LAVA_PLANET | 专属程序化 |
| 仙后座（cas_a）（A 等） | 1 | SUPERNOVA_REMNANT | 专属程序化 |
| 小行星带（ceres）（谷神星 等） | 1 | MOON_NIGHT | 专属程序化 |
| 冥王星（charon）（冥卫一 等） | 1 | PLUTO_ICE | 专属程序化 |
| 彗星（comet_67p）（丘泽彗星 67P 等） | 1 | PLUTO_ICE | 专属程序化 |
| 金牛座（crab）（蟹状星云 等） | 1 | SUPERNOVA_REMNANT | 专属程序化 |
| 金牛座（crab_pulsar）（蟹状星云脉冲星 等） | 1 | MAGNETAR | 专属程序化 |
| 天鹅座（cygnus_x1）（X-1 等） | 1 | BLACK_HOLE | 专属程序化 |
| 地球（珠穆朗玛峰 等） | 22 | DEEP_SEA、EARTH_NIGHT_CLOUD | 专属程序化、体积云切片+程序化 |
| 土星（enceladus）（土卫二 等） | 1 | ENCELADUS | 专属程序化 |
| 船底座（eta_carinae）（海山二 等） | 1 | SUPERNOVA_PROGENITOR | 专属程序化 |
| 木星（europa）（木卫二 等） | 1 | ENCELADUS | 专属程序化 |
| 系外行星（exo_hot_jupiter）（HD 189733b 等） | 4 | EXO_HOT_JUPITER | 专属程序化 |
| 系外行星（exo_rocky）（TRAPPIST-1e 等） | 4 | EXO_ROCKY | 专属程序化 |
| 系外行星（exo_sub_neptune）（开普勒-22b 等） | 4 | EXO_SUB_NEPTUNE | 专属程序化 |
| 天鹰座（grs1915）（GRS 1915+105 等） | 1 | BLACK_HOLE | 专属程序化 |
| 木星（io）（木卫一 等） | 1 | IO | 专属程序化 |
| 木星（赤道带 等） | 4 | JUPITER_BANDS | 专属程序化 |
| 日地 L2（jwst_l2）（韦布望远镜 等） | 1 | GALAXY | 专属程序化 |
| K2-141（K2-141b 等） | 1 | LAVA_PLANET | 专属程序化 |
| 天鹅座（KELT-9b 等） | 1 | HOT_JUPITER | 专属程序化 |
| 天龙座（开普勒-10b 等） | 1 | LAVA_PLANET | 专属程序化 |
| 天鹅座（开普勒-16b 等） | 1 | EXO_SUB_NEPTUNE | 专属程序化 |
| 蛇夫座（kepler_snr）（开普勒超新星遗迹 等） | 1 | SUPERNOVA_REMNANT | 专属程序化 |
| 豺狼座（LHS 3844b 等） | 1 | EXO_ROCKY | 专属程序化 |
| 船帆座（luhman_16b）（鲁赫曼 16B 等） | 1 | HOT_JUPITER | 专属程序化 |
| 室女座（m87）（M87* 等） | 1 | BLACK_HOLE | 专属程序化 |
| 火星（奥林匹斯山 等） | 11 | MARS_TWILIGHT | 体积云切片+程序化 |
| 水星（卡洛里盆地 等） | 8 | MERCURY_SOLAR | 专属程序化 |
| 银河系（milky_way）（银河系银核观测面 等） | 1 | GALAXY | 专属程序化 |
| 土星（mimas）（土卫一 等） | 1 | PLUTO_ICE | 专属程序化 |
| 天王星（miranda）（天卫五 等） | 1 | PLUTO_ICE | 专属程序化 |
| 月球（第谷撞击坑 等） | 10 | MOON_NIGHT | 专属程序化 |
| 海王星（赤道带 等） | 4 | NEPTUNE_BANDS | 专属程序化 |
| 金牛座（pioneer_10）（先驱者 10 号 等） | 1 | GALAXY | 专属程序化 |
| 天鹰座（pioneer_11）（先驱者 11 号 等） | 1 | GALAXY | 专属程序化 |
| 冥王星（汤博区 等） | 6 | PLUTO_ICE | 专属程序化 |
| 室女座（Ross 128b 等） | 1 | EXO_ROCKY | 专属程序化 |
| 蛇夫座（rs_ophiuchi）（RS Ophiuchi 等） | 1 | SUPERNOVA_PROGENITOR | 专属程序化 |
| 土星（赤道带 等） | 4 | SATURN_RINGS | 专属程序化 |
| 银河系（sgr_1806）（SGR 1806-20 等） | 1 | MAGNETAR | 专属程序化 |
| 银河系（sgr_1935）（SGR J1935+2154 等） | 1 | MAGNETAR | 专属程序化 |
| 人马座（sgr_a）（A* 等） | 1 | BLACK_HOLE | 专属程序化 |
| 大犬座（sirius_b）（天狼星 B 等） | 1 | SUN_PHOTOSPHERE | 专属程序化 |
| 豺狼座（sn1006）（SN 1006 等） | 1 | SUPERNOVA_REMNANT | 专属程序化 |
| 大麦哲伦云（sn1987a）（SN 1987A 等） | 1 | SUPERNOVA_REMNANT | 专属程序化 |
| 天鹰座（ss433）（SS 433 等） | 1 | BLACK_HOLE | 专属程序化 |
| 太阳（光球 赤道 等） | 5 | SUN_PHOTOSPHERE | 专属程序化 |
| 北冕座（t_coronae_borealis）（T Coronae Borealis 等） | 1 | SUPERNOVA_PROGENITOR | 专属程序化 |
| 土星（titan）（土卫六 等） | 1 | TITAN | 体积云切片+程序化 |
| 剑鱼座（TOI-700 d 等） | 1 | EXO_ROCKY | 专属程序化 |
| 宝瓶座（TRAPPIST-1b 等） | 1 | EXO_ROCKY | 专属程序化 |
| 宝瓶座（TRAPPIST-1c 等） | 1 | EXO_ROCKY | 专属程序化 |
| 宝瓶座（TRAPPIST-1d 等） | 1 | EXO_ROCKY | 专属程序化 |
| 宝瓶座（TRAPPIST-1f 等） | 1 | EXO_ROCKY | 专属程序化 |
| 宝瓶座（TRAPPIST-1g 等） | 1 | EXO_ROCKY | 专属程序化 |
| 宝瓶座（TRAPPIST-1h 等） | 1 | PLUTO_ICE | 专属程序化 |
| 海王星（triton）（海卫一 等） | 1 | PLUTO_ICE | 专属程序化 |
| 仙后座（tycho）（第谷超新星遗迹 等） | 1 | SUPERNOVA_REMNANT | 专属程序化 |
| 天王星（赤道带 等） | 4 | URANUS_BANDS | 专属程序化 |
| 天鹅座（v404_cyg）（V404 Cygni 等） | 1 | BLACK_HOLE | 专属程序化 |
| 船帆座（vela_pulsar）（船帆座脉冲星 等） | 1 | SUPERNOVA_REMNANT | 专属程序化 |
| 金星（麦克斯韦山脉 等） | 8 | VENUS_CLOUD | 专属程序化 |
| 星际空间（voyager_1）（旅行者 1 号 等） | 1 | GALAXY | 专属程序化 |
| 星际空间（voyager_2）（旅行者 2 号 等） | 1 | GALAXY | 专属程序化 |
| 船尾座（WASP-121b 等） | 1 | EXO_HOT_JUPITER | 专属程序化 |
| 飞马座（WASP-76b 等） | 1 | HOT_JUPITER | 专属程序化 |

## 4. 可见范围与证据边界

天空只展示局部环境，不绘制天体模型。分类名为兼容已有目录而保留，不等于要画出完整天体。
科学依据、条件触发与艺术映射见[第一人称与手势审计](2027-01-01-first-person-atmosphere-motion-audit.md)。

## 5. 已调研的开源/公开素材来源与取舍

| 来源 | 许可 | 调研结论 |
|---|---|---|
| [Poly Haven Pure Sky](https://polyhaven.com/hdris/skies) | CC0 1.0 | 已弃用：实拍天空照片抠图无法提供云顶深度与体积受光，已替换为 `scripts/bake_volumetric_clouds.py` 离线自研体积云切片（无第三方云图素材） |
| [Skycons](https://github.com/darkskyapp/skycons) | Public Domain | 已署名参考：雪晶形态与柔圆锥度设计 |
| [Meteocons](https://github.com/basmilius/weather-icons) | MIT (Bas Milius) | 已署名参考：雪/云的极简符号语言 |
| [Kenney Particle Pack](https://opengameart.org/content/particle-pack-80-sprites) | CC0 1.0 | 已下载实查：80 张粒子为烟雾/光斑/圆弧/spark，无六棱雪花，不采用 |
| [OpenGameArt snow-animation](https://opengameart.org/content/snow-animation) | CC-BY 3.0 / OGA-BY 3.0 | 64×64 像素点阵降雪，不符合写实现实风格，不采用 |
| [OpenGameArt clouds-4](https://opengameart.org/content/clouds-4) 等 | CC0 1.0 | 手绘/矢量卡通云块、简单渐变气泡，无法提供体积层次，不采用 |
| [Wikimedia Commons 雪晶照片](https://commons.wikimedia.org/wiki/Category:Snow_crystals) | CC0 / CC-BY 4.0 | 实拍为窗台雪团簇，不是单晶黑底剪影，直接切片会带背景噪点；保留为后续专业抠图管线候选 |
| [NASA Blue Marble Clouds](https://visibleearth.nasa.gov/images/57747/blue-marble-clouds) | 公有领域（NASA 媒体指南） | 2:1 全球瞬态云量地图，不能直接当望向天空的透视云层；且含第三方遥感数据说明，不纳入包内 |
| [Solar System Scope Textures](https://www.solarsystemscope.com/textures/) | CC BY 4.0 | 球面投影行星全球图，不适合 1 bar 云顶全屏视角；仅作为带纹/配色现实校准参考，不直接贴图 |

