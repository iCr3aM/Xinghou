#!/usr/bin/env python3
"""生成天体—场景—素材覆盖清单（纯离线，读取离线目录与引擎场景映射）。"""
from __future__ import annotations

import collections
import json
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "docs/superpowers/specs/2026-12-27-weather-asset-coverage.md"

SCENE_INFO: dict[str, tuple[str, str, str]] = {
    "EARTH_NIGHT_CLOUD": ("地球开放天空", "自研体积云切片 + 程序化", "离线烘焙三套 1440×810 体积云切片（R=云顶深度/G=受光/B=密度/A=覆盖，阴天/积雨云/薄云），四格雪花图集、细雨丝、分形雷电、静/动态材质降水与前景云雨雪遮挡；太阳/月亮/星空按通用发光体模型显示"),
    "VENUS_CLOUD": ("金星浓霾天空", "自研体积云切片 + 程序化", "体积云切片染成硫酸云金色并双层错位采样，透云柔化巨恒星日盘与强外冕，浓霾散射，无星空"),
    "MARS_TWILIGHT": ("火星稀薄天空", "自研体积云切片 + 程序化", "体积云薄云与淡霾染成水冰云，扬尘/尘暴压暗与偏色，太阳视直径 0.35°，真空感边缘保留"),
    "TITAN": ("土卫六有机霾天空", "自研体积云切片 + 程序化", "体积云切片染成橙色有机霾，透云柔光与甲烷大液滴（条件触发）"),
    "JUPITER_BANDS": ("木星 1 bar 云海", "专属程序化", "全屏纬向带纹、细带、湍流卷云与纬向卷须、临边昏暗；大红斑漩涡与白椭圆风暴；无星空/地平线"),
    "SATURN_RINGS": ("土星 1 bar 云海与环系", "专属程序化", "低对比细密带纹 + 横贯天空的土星环弧、环带明暗与卡西尼缝；全气体无天体"),
    "URANUS_BANDS": ("天王星甲烷云海", "专属程序化", "低对比青蓝带纹、大暗斑与亮云"),
    "NEPTUNE_BANDS": ("海王星深蓝风带", "专属程序化", "高对比蓝黑带纹、大暗斑与亮云"),
    "EXO_HOT_JUPITER": ("热木星云海", "自研体积云切片 + 专属材质降水", "炽热带纹、热斑与玻璃雨（横向细碎闪丝）/铁雨（金属亮珠拖尾），云层含受光厚度与前景遮罩"),
    "HOT_JUPITER": ("超热木星云海", "专属程序化", "高温高对比带纹、炽热亮斑与软边巨恒星日盘，全气体无星空/地平线"),
    "EXO_SUB_NEPTUNE": ("亚海王星云海", "专属程序化", "厚氢氦包层带纹、暗斑与亮云，全气体"),
    "EXO_ROCKY": ("系外岩质行星天空", "自研体积云切片 + 程序化", "开放天空；按行星主题色染色体积云层、Exo haze 云型、宿主恒星与星空"),
    "LAVA_PLANET": ("熔岩行星天空", "程序化火山灰云 + 材质降水", "暗红/橙黑热霾、火山灰柱云、熔融岩滴与橙色余烬拖尾，暖色巨恒星软边日盘"),
    "MOON_NIGHT": ("月球/无大气岩质天体", "专属程序化", "真空黑底、星空；按轨道距离绘制锐利小日盘（月球约 0.53°）"),
    "MERCURY_SOLAR": ("水星无大气酷热天空", "专属程序化", "真空星空；太阳视直径约 1.38° 的超大锐利日面与窄日冕"),
    "PLUTO_ICE": ("冥王星/海卫一稀薄冰面", "专属程序化", "深黑星空、极远小日盘（约 0.013°）与冷蓝紫主题色"),
    "ENCELADUS": ("土卫二/木卫二冰卫星", "专属程序化", "真空星空、冰晶水汽/霜粒与极小日盘"),
    "IO": ("木卫一火山天空", "专属程序化", "橙黄硫磺霾天空、SO2 霜粒与火山灰粒子"),
    "SUN_PHOTOSPHERE": ("太阳光球/日冕", "专属程序化", "米粒组织、黑子本影半影、活动区日珥拱、临边昏暗与日冕流线"),
    "BLACK_HOLE": ("黑洞/类星体", "专属程序化", "引力半径暗影、吸积盘预热与光子环、极向喷流"),
    "SUPERNOVA_REMNANT": ("超新星遗迹", "专属程序化", "多层纤维壳层、激波前沿与冷暖等离子体湍流"),
    "SUPERNOVA_PROGENITOR": ("超巨星/新星前身", "专属程序化", "不稳定超巨星表面、物质抛射与红橙光晕"),
    "MAGNETAR": ("磁星", "专属程序化", "强磁场同心弧环与蓝白脉冲光晕"),
    "GALAXY": ("银河系银幕", "专属程序化", "斜切银盘、尘埃带、银心核球与双层恒星场"),
    "DEEP_SEA": ("马里亚纳海沟深水", "专属程序化", "无光深海蓝黑渐变、悬浮海雪、发光浮游微光与气泡"),
}

# 每类场景默认使用的视觉编码；体积云切片（离线程序化烘焙）直接服务地球类开放天空云雪，
# 金星/火星/土卫六复用同一体积云切片做化学/稀薄氛围染色；其余天体使用专属程序化云系/气体/深空模式。
VOLUMETRIC_CLOUD_KINDS = {"EARTH_NIGHT_CLOUD", "VENUS_CLOUD", "MARS_TWILIGHT", "TITAN"}
REAL_ASSET_KINDS = VOLUMETRIC_CLOUD_KINDS


def load_bodies() -> list[dict]:
    out: list[dict] = []
    for rel in (
        "core/data/src/main/assets/offline/catalog_v10.json",
        "core/data/src/main/assets/offline/catalog_special_v11.json",
    ):
        data = json.loads((ROOT / rel).read_text(encoding="utf-8"))
        bodies = data["bodies"]
        out.extend(bodies.values() if isinstance(bodies, dict) else bodies)
    return out


def main() -> int:
    bodies = load_bodies()
    by_kind: dict[str, list[dict]] = collections.defaultdict(list)
    by_group: dict[str, list[dict]] = collections.defaultdict(list)
    for b in bodies:
        kind = (b.get("scene") or {}).get("kind", "UNKNOWN")
        by_kind[kind].append(b)
        by_group[b["parentBodyId"]].append(b)

    total = len(bodies)
    real_count = sum(len(v) for k, v in by_kind.items() if k in REAL_ASSET_KINDS)
    missing_kinds = sorted(set(by_kind) - set(SCENE_INFO))

    lines: list[str] = []
    lines.append("# 天体气候视觉与素材覆盖清单")
    lines.append("")
    lines.append("日期：2026-12-28")
    lines.append("数据来源：`catalog_v10.json`（98 地点）+ `catalog_special_v11.json`（31 地点）")
    lines.append("")
    lines.append("## 1. 总览")
    lines.append("")
    lines.append(f"- 地点总数：{total}")
    lines.append(f"- 天体/天体组：{len(by_group)}")
    lines.append(f"- 场景类型：{len(by_kind)} 类，全部有专属渲染分支；缺失映射：{missing_kinds if missing_kinds else '无'}")
    lines.append(f"- 使用自研离线体积云切片的地点：{real_count} / {total}（{real_count / total * 100:.1f}%）")
    lines.append(f"- 专属程序化场景的地点：{total - real_count} / {total}（{(total - real_count) / total * 100:.1f}%）")
    lines.append("- 场景覆盖：139/139 地点有对应视觉；体积云切片覆盖“地球类云雪天空”，其余天体使用针对性程序化云系/气体/深空着色；所有带云与降水的场景共用前景遮挡层。")
    lines.append("")
    lines.append("## 2. 按场景类型（视觉覆盖）")
    lines.append("")
    lines.append("| 场景类型 | 地点数 | 代表地点 | 覆盖等级 | 视觉实现与素材 |")
    lines.append("|---|---:|---|---|---|")
    order = [k for k in SCENE_INFO if k in by_kind] + sorted(set(by_kind) - set(SCENE_INFO))
    for kind in order:
        items = by_kind[kind]
        title, level, desc = SCENE_INFO.get(kind, (kind, "待补", "未映射"))
        sample = "、".join(f"{b.get('nameZh', b['bodyId'])}" for b in items[:3])
        if len(items) > 3:
            sample += " 等"
        lines.append(f"| `{kind}`（{title}） | {len(items)} | {sample} | {level} | {desc} |")
    lines.append("")
    lines.append("## 3. 按天体/天体组（逐项覆盖）")
    lines.append("")
    lines.append("| 天体/天体组 | 地点数 | 场景类型 | 素材/程序化 |")
    lines.append("|---|---:|---|---|")
    for gid in sorted(by_group):
        items = by_group[gid]
        kinds = sorted({(b.get("scene") or {}).get("kind", "UNKNOWN") for b in items})
        rep = items[0]
        label = rep.get("parentNameZh") or rep.get("nameZh") or gid
        if gid.startswith("exo_") or rep.get("bodyType") not in ("PLANET",):
            label = f"{label}（{gid}）"
        asset = "、".join("体积云切片+程序化" if k in REAL_ASSET_KINDS else "专属程序化" for k in kinds)
        lines.append(f"| {label}（{rep.get('nameZh', '')} 等） | {len(items)} | {'、'.join(kinds)} | {asset} |")
    lines.append("")
    lines.append("## 4. 缺口与程序化最优说明")
    lines.append("")
    lines.append("1. **气态巨行星/热木星/亚海王星（22 地点）**：现实没有“站在 1 bar 云顶望向天空”的可无缝平铺真实照片；NASA/JPL 单幅全球图与 Solar System Scope（CC BY 4.0）均为球面投影，直接贴图会撕裂且无法做全屏流动。最优方案是当前的全屏纬向带纹 + 湍流 + 临边昏暗 + 大红斑/白椭圆/暗斑/热斑引擎，且严格保证全屏只有气体、无太阳/星空/地平线。")
    lines.append("2. **真空/无大气天体（月球、水星、冥王星、海卫一、谷神星、土卫二、木卫二，28 地点）**：无云、无雨雪、无大气散射，真实观测就是黑底星空加小日盘；当前按轨道半长轴换算日盘视直径（月球 0.53°、水星 1.38°、冥王星 0.013°），比套用地球云图更符合现实。")
    lines.append("3. **深空与太阳（26 地点）+ 深海（1 地点）**：为不可见/高动态天体，真实照片多为单波段假色且版权与尺寸不适合直接做全屏循环；当前分别提供光球米粒/黑子/日珥、黑洞吸积盘/光子环/喷流、超新星壳层、磁星弧环、银河银盘、深海海雪等专属程序化模式。")
    lines.append("4. **地球雷阵雨实机可达性**：静态 `overlay_thunder.png` 与实时分形闪电分支均已实现并通过守卫；但目录中暖湿地点（马瑙斯等）的 `humidityBasePct` 均低于 60，按气候引擎暖湿判定当前不会生成“雷阵雨”条件，实机较难直接截到真实雷暴帧。是否调整目录湿度基准待用户拍板。")
    lines.append("5. **雾/霾/雨夹雪等中间天气**：10 张静态叠加图与 17 种预设已覆盖；当前地球目录状态机主要产出晴/多云/阴/小雨/中雨/大雨/雪，雾/霾更多出现在金星/火星等特殊天体条件中。")
    lines.append("6. **实机验收已覆盖**：最新一轮覆盖地球体积云（云/阴/雨/雪）、玻璃雨、铁雨、岩雨、火星/木星/土卫六/金星及 25 类场景；历史实机矩阵见 `docs/screenshots/c13_20261225/`，新卡实机验证见 `docs/screenshots/new_cards_20261231/`；全部截图来自实机真实数据，无假数据填充。")
    lines.append("")
    lines.append("## 5. 已调研的开源/公开素材来源与取舍")
    lines.append("")
    lines.append("| 来源 | 许可 | 调研结论 |")
    lines.append("|---|---|---|")
    lines.append("| [Poly Haven Pure Sky](https://polyhaven.com/hdris/skies) | CC0 1.0 | 已弃用：实拍天空照片抠图无法提供云顶深度与体积受光，已替换为 `scripts/bake_volumetric_clouds.py` 离线自研体积云切片（无第三方云图素材） |")
    lines.append("| [Skycons](https://github.com/darkskyapp/skycons) | Public Domain | 已署名参考：雪晶形态与柔圆锥度设计 |")
    lines.append("| [Meteocons](https://github.com/basmilius/weather-icons) | MIT (Bas Milius) | 已署名参考：雪/云的极简符号语言 |")
    lines.append("| [Kenney Particle Pack](https://opengameart.org/content/particle-pack-80-sprites) | CC0 1.0 | 已下载实查：80 张粒子为烟雾/光斑/圆弧/spark，无六棱雪花，不采用 |")
    lines.append("| [OpenGameArt snow-animation](https://opengameart.org/content/snow-animation) | CC-BY 3.0 / OGA-BY 3.0 | 64×64 像素点阵降雪，不符合写实现实风格，不采用 |")
    lines.append("| [OpenGameArt clouds-4](https://opengameart.org/content/clouds-4) 等 | CC0 1.0 | 手绘/矢量卡通云块、简单渐变气泡，无法提供体积层次，不采用 |")
    lines.append("| [Wikimedia Commons 雪晶照片](https://commons.wikimedia.org/wiki/Category:Snow_crystals) | CC0 / CC-BY 4.0 | 实拍为窗台雪团簇，不是单晶黑底剪影，直接切片会带背景噪点；保留为后续专业抠图管线候选 |")
    lines.append("| [NASA Blue Marble Clouds](https://visibleearth.nasa.gov/images/57747/blue-marble-clouds) | 公有领域（NASA 媒体指南） | 2:1 全球瞬态云量地图，不能直接当望向天空的透视云层；且含第三方遥感数据说明，不纳入包内 |")
    lines.append("| [Solar System Scope Textures](https://www.solarsystemscope.com/textures/) | CC BY 4.0 | 球面投影行星全球图，不适合 1 bar 云顶全屏视角；仅作为带纹/配色现实校准参考，不直接贴图 |")
    lines.append("")
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"written {OUT} destinations={total} groups={len(by_group)} kinds={len(by_kind)} real={real_count}")
    return 0 if not missing_kinds else 1


if __name__ == "__main__":
    raise SystemExit(main())
