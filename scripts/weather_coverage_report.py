#!/usr/bin/env python3
"""生成天体—场景—素材覆盖清单（纯离线，读取离线目录与引擎场景映射）。"""
from __future__ import annotations

import collections
import json
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "docs/superpowers/specs/2026-12-27-weather-asset-coverage.md"

SCENE_INFO: dict[str, tuple[str, str, str]] = {
    "EARTH_NIGHT_CLOUD": ("地球开放天空", "体积云切片 + 程序化", "云雨雪、雾、闪电、贴附水滴与霜；漫射照度，夜间逐星闪烁"),
    "VENUS_CLOUD": ("金星浓霾天空", "专属程序化", "超旋硫酸云层与厚霾，放电仅作云内亮度变化"),
    "MARS_TWILIGHT": ("火星稀薄天空", "体积云切片 + 程序化", "水冰云、漂移尘带，晨昏方向蓝辉，弱星闪"),
    "TITAN": ("土卫六有机霾天空", "体积云切片 + 程序化", "橙色有机霾与条件触发的甲烷大液滴"),
    "JUPITER_BANDS": ("木星云海", "专属程序化", "纬向急流、暖色涡丝，连续坐标域，无风暴全景"),
    "SATURN_RINGS": ("土星云海", "专属程序化", "低对比局部风带，不再绘制环系"),
    "URANUS_BANDS": ("天王星云海", "专属程序化", "低对比青色风带与卷云纹理"),
    "NEPTUNE_BANDS": ("海王星云海", "专属程序化", "高对比蓝色风带与快速涡丝"),
    "EXO_HOT_JUPITER": ("热木星云海", "专属程序化", "高温风带与条件触发的横向玻璃雨"),
    "HOT_JUPITER": ("超热木星等", "专属程序化", "高温风带与条件触发的铁雨；褐矮星复用云海"),
    "EXO_SUB_NEPTUNE": ("亚海王星等", "专属程序化", "不透明局部云海，非大气实测图"),
    "EXO_ROCKY": ("系外岩质行星天空", "专属程序化", "候选大气用专属薄霾；裸岩配置走无云星场"),
    "LAVA_PLANET": ("熔岩行星天空", "专属程序化", "热霾与灰柱，岩雨需明确条件，不由岩浆海触发"),
    "MOON_NIGHT": ("月球等", "专属程序化", "黑底稳定星场，无地球大气闪烁"),
    "MERCURY_SOLAR": ("水星", "专属程序化", "极稀薄外逸层按无云星场处理"),
    "PLUTO_ICE": ("冰质世界等", "专属程序化", "稳定星场；分层薄霾仅供冥王星和海卫一"),
    "ENCELADUS": ("土卫二/木卫二", "专属程序化", "冰粒水汽向上喷射，仅土卫二启用"),
    "IO": ("木卫一火山天空", "专属程序化", "SO₂ 羽流上升，霜期降低喷发强度"),
    "SUN_PHOTOSPHERE": ("太阳外层等", "专属程序化", "第一人称局部磁束、针状喷流与回落暗结；白矮星改用冷光"),
    "BLACK_HOLE": ("黑洞/类星体", "专属程序化", "局部吸积流，中心在画外"),
    "SUPERNOVA_REMNANT": ("超新星遗迹", "专属程序化", "激波前沿与冷暖等离子体纤维"),
    "SUPERNOVA_PROGENITOR": ("超巨星/新星前身", "专属程序化", "穿过视野的恒星风与抛射物"),
    "MAGNETAR": ("磁星等", "专属程序化", "不闭合的磁层细丝与蓝白脉冲"),
    "GALAXY": ("银河系与深空探测器", "专属程序化", "银道光带、暗尘与稳定双层星场"),
    "DEEP_SEA": ("马里亚纳海沟深水", "专属程序化", "深水暗场、缓慢沉降的海雪与稀疏微光"),
}

# 与 FramePlanner.cloudMorphFor 一致；金星为 VENUS_DECK，不走 PHOTO_BANKS。
VOLUMETRIC_CLOUD_KINDS = {"EARTH_NIGHT_CLOUD", "MARS_TWILIGHT", "TITAN"}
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
    lines.append("更新：2027-01-01")
    lines.append("数据来源：`catalog_v10.json` + `catalog_special_v11.json`")
    lines.append("")
    lines.append("## 1. 总览")
    lines.append("")
    lines.append(f"- 地点总数：{total}")
    lines.append(f"- 天体/天体组：{len(by_group)}")
    lines.append(f"- 场景类型：{len(by_kind)} 类，多个场景可共用环境材质；缺失映射：{missing_kinds if missing_kinds else '无'}")
    lines.append(f"- 使用自研离线体积云切片的地点：{real_count} / {total}（{real_count / total * 100:.1f}%）")
    lines.append(f"- 专属程序化场景的地点：{total - real_count} / {total}（{(total - real_count) / total * 100:.1f}%）")
    covered = sum(len(items) for kind, items in by_kind.items() if kind in SCENE_INFO)
    lines.append(f"- 场景覆盖：{covered}/{total} 地点有场景映射。分类覆盖不等于逐地点实测或物理验证。")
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
    lines.append("## 4. 可见范围与证据边界")
    lines.append("")
    lines.append("天空只展示局部环境，不绘制天体模型。分类名为兼容已有目录而保留，不等于要画出完整天体。")
    lines.append("科学依据、条件触发与艺术映射见[第一人称与手势审计](2027-01-01-first-person-atmosphere-motion-audit.md)。")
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
