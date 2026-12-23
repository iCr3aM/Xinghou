#!/usr/bin/env python3
"""Assemble v0.6 point catalog across all bodies (excluding exoplanets, which are scenario cards)."""
from __future__ import annotations
import csv, json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
P = ROOT / 'data/processed'
selected = json.loads((P / 'selected_places.json').read_text(encoding='utf-8'))
earth = json.loads((P / 'earth_provincial_capitals.json').read_text(encoding='utf-8'))
sun = json.loads((P / 'solar_reference_points.json').read_text(encoding='utf-8'))

points = []
for x in selected['places']:
    points.append({
        'id': x['id'], 'body_id': x['body_id'], 'name_zh': x['name_zh'], 'name_en': x.get('name_en'),
        'point_group': x.get('category', 'feature'),
        'lat_deg': x.get('center_lat_deg'), 'lon_deg_east': x.get('center_lon_deg_east'),
        'elevation_m': x.get('elevation_m'),
        'temperature_method': x.get('temperature_method'),
        'display_note': x.get('display_note'),
    })
for c in earth['cities']:
    points.append({
        'id': c['id'], 'body_id': 'earth', 'name_zh': c['name_zh'], 'name_en': None,
        'point_group': c['tier'], 'province_zh': c['province_zh'],
        'lat_deg': c['lat'], 'lon_deg_east': c['lon'], 'elevation_m': c['elevation_m'],
        'timezone': c['timezone'],
        'temperature_method': 'Open-Meteo forecast API (live model data, not simulated by this app)',
    })
for x in sun['reference_points']:
    points.append({
        'id': x['id'], 'body_id': 'sun', 'name_zh': x['name_zh'], 'name_en': None,
        'point_group': x['point_kind'], 'heliographic_lat_deg': x['helio_lat_deg'],
        'carrington_lon_deg': x['carrington_lon_deg'], 'radial_rsun': x['radial_rsun'],
        'layer': x['layer'], 'temp_k': x['temp_k'],
        'temperature_method': 'reference layer + magnetic feature table (no solid surface)',
    })
for r in sun['live_solar_regions_sample']['active_regions']:
    points.append({
        'id': f"sun_noaa_region_{r['region']}_sample", 'body_id': 'sun', 'name_zh': f"太阳活动区 {r['region']}（示例）",
        'point_group': 'live_active_region_sample', 'lat_deg': r['lat_deg'], 'lon_deg_east': r['lon_deg'],
        'heliographic_lat_deg': r['lat_deg'], 'carrington_lon_deg': None,
        'location_text': r['location'], 'area_millionths': r['area'], 'spot_class': r['spot_class'],
        'temperature_method': 'SWPC location sample + photosphere/sunspot temperature band',
    })

body_meta = [
    {'id': 'sun', 'name_zh': '太阳', 'tier': 'v0.6', 'model_tier': 'reference_layer_table', 'default_point': 'sun_photosphere_equator', 'note': '无固体表面；按参考层选点；可叠加 SWPC 活动区。'},
    {'id': 'mercury', 'name_zh': '水星', 'tier': 'v0.6', 'model_tier': 'airless_thermal_1d', 'default_point': 'mercury_001', 'note': '3:2 自旋共振 + 偏心轨道热模型。'},
    {'id': 'venus', 'name_zh': '金星', 'tier': 'v0.6', 'model_tier': 'altitude_table', 'default_point': 'venus_010', 'note': '0–70 km 参考大气查表；地表 737 K/92 bar。'},
    {'id': 'earth', 'name_zh': '地球', 'tier': 'v0.6', 'model_tier': 'live_api', 'default_point': 'earth_guangzhou', 'note': '只保留 31 个大陆省会/首府/直辖市（另 3 个港澳台可选）；Open-Meteo 实时预报。'},
    {'id': 'moon', 'name_zh': '月球', 'tier': 'v0.6', 'model_tier': 'airless_thermal_1d', 'default_point': 'moon_026', 'note': 'Diviner 热惯量/反照率校准；极区永久阴影需 DEM。'},
    {'id': 'mars', 'name_zh': '火星', 'tier': 'v0.6', 'model_tier': 'surface_energy_balance_1d', 'default_point': 'mars_029', 'note': 'MEDA 校准紧凑模型；τ 可切换晴/名义/尘暴情景。'},
    {'id': 'jupiter', 'name_zh': '木星', 'tier': 'v0.6', 'model_tier': 'giant_1bar_reference', 'default_point': None, 'note': '无固体表面；1 bar/0.1 bar 参考层 + 纬度修正。'},
    {'id': 'saturn', 'name_zh': '土星', 'tier': 'v0.6', 'model_tier': 'giant_1bar_reference', 'default_point': None, 'note': '同上。'},
    {'id': 'uranus', 'name_zh': '天王星', 'tier': 'v0.6', 'model_tier': 'giant_1bar_reference', 'default_point': None, 'note': '同上；极端倾角，季节变化待 v1.1 精化。'},
    {'id': 'neptune', 'name_zh': '海王星', 'tier': 'v0.6', 'model_tier': 'giant_1bar_reference', 'default_point': None, 'note': '同上。'},
    {'id': 'pluto', 'name_zh': '冥王星', 'tier': 'optional', 'model_tier': 'reference_table_optional', 'default_point': None, 'note': '24–38 K，可选扩展；不在 v1.0 主包。'},
    {'id': 'exoplanet_lab', 'name_zh': '系外行星情景', 'tier': 'v0.6_scenario', 'model_tier': 'equilibrium_temperature_scenario', 'default_point': None, 'note': '4 张 Teq 情景卡，不做每日预报。'},
]

by_body = {}
for b in body_meta:
    by_body[b['id']] = {'meta': b, 'fixed_point_count': 0, 'sample_point_count': 0}
for pt in points:
    if pt['id'].startswith('sun_noaa_region_'):
        by_body['sun']['sample_point_count'] += 1
    elif pt['body_id'] in by_body:
        by_body[pt['body_id']]['fixed_point_count'] += 1

out = {
    'schema_version': '1.0',
    'generated_at': '2026-12-21',
    'summary': {
        'fixed_points_total': sum(v['fixed_point_count'] for v in by_body.values()),
        'live_solar_sample_points': sum(v['sample_point_count'] for v in by_body.values()),
        'exoplanet_scenario_cards': 4,
        'earth_core_31_plus_optional_3': True,
        'black_hole_supernova': '不纳入天气点位；仅可作为独立“极端宇宙温度”科普卡，不能做气候模型。',
    },
    'bodies': by_body,
    'points': points,
}
(P / 'all_bodies_points_v06.json').write_text(json.dumps(out, ensure_ascii=False, indent=2), encoding='utf-8')

with open(P / 'points_summary_v06.csv', 'w', newline='', encoding='utf-8-sig') as f:
    w = csv.writer(f)
    w.writerow(['id', 'body_id', 'name_zh', 'point_group', 'lat_deg', 'lon_deg_east', 'elevation_m', 'temperature_method'])
    for pt in points:
        w.writerow([pt.get('id'), pt.get('body_id'), pt.get('name_zh'), pt.get('point_group'),
                    pt.get('lat_deg'), pt.get('lon_deg_east'), pt.get('elevation_m'), pt.get('temperature_method')])
print(json.dumps(out['summary'], ensure_ascii=False, indent=2))
print({b: (v['fixed_point_count'], v['sample_point_count']) for b, v in by_body.items()})