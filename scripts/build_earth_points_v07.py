#!/usr/bin/env python3
"""Build the v0.7 Earth reference point list: 72 representative places.

Selection rule: 7 inhabited continents + Antarctica + Arctic + extreme places,
major countries get multi-climate points; China keeps 7 climate zones; no attempt
to enumerate every country or every city. All points are tested against the
Open-Meteo forecast API in fetch_earth_reference_v07.py.
"""
from __future__ import annotations
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / 'data/processed/earth_reference_points_v07.json'

P = []


def add(id_, zh, en, region, area, lat, lon, elev, category, rationale, surface='land', deep=None):
    item = {
        'id': id_, 'name_zh': zh, 'name_en': en, 'region': region, 'country_or_area': area,
        'lat': round(lat, 4), 'lon': round(lon, 4), 'elevation_m': elev,
        'category': category, 'surface_type': surface, 'climate_rationale': rationale,
    }
    if deep:
        item['deep_reference'] = deep
    P.append(item)


# A. 极地与极端环境 11
add('south_pole', '南极点 阿蒙森-斯科特站', 'South Pole Station', 'polar_extreme', '南极洲', -89.9999, 0.0, 2835, 'polar', '南极冰盖顶点，极夜/极昼与极端低温', 'ice')
add('vostok_station', '东方站 南极寒极', 'Vostok Station', 'polar_extreme', '南极洲', -78.4640, 106.8340, 3488, 'polar', '地球记录最低气温区域之一，典型冰穹气候', 'ice')
add('mcmurdo_station', '麦克默多站 南极海岸', 'McMurdo Station', 'polar_extreme', '南极洲', -77.8419, 166.6863, 10, 'polar', '南极海岸与罗斯海，对比内陆冰穹', 'land')
add('north_pole', '北极点 海冰参考', 'North Pole', 'polar_extreme', '北冰洋', 90.0, 0.0, 0, 'polar_ocean', '北极海冰与北冰洋，无陆地；API 为海平面气温', 'sea_ice')
add('longyearbyen', '朗伊尔城 斯瓦尔巴', 'Longyearbyen', 'polar_extreme', '挪威', 78.2232, 15.6267, 20, 'polar', '北极圈内长期人类聚居点', 'land')
add('summit_greenland', '格陵兰冰盖顶点', 'Summit Station Greenland', 'polar_extreme', '格陵兰', 72.58, -38.46, 3216, 'polar', '格陵兰冰穹，北大西洋高纬冰盖参考', 'ice')
add('everest', '珠穆朗玛峰', 'Mount Everest', 'polar_extreme', '中国 尼泊尔边界', 27.9881, 86.9250, 8849, 'extreme_elevation', '地球最高峰，低气压与低气温高原边界', 'mountain')
add('mariana_trench', '马里亚纳海沟', 'Challenger Deep, Mariana Trench', 'polar_extreme', '西太平洋', 11.3733, 142.5917, 0, 'extreme_ocean', '地球最深海沟（挑战者深渊）；API 只给海面天气，深度温压另列参考', 'ocean', deep={'depth_m': 10935, 'pressure_bar': 1093, 'temperature_c': [1, 4], 'note': '海面天气来自 Open-Meteo；深海温压为参考值，不是预报'})
add('dead_sea', '死海 最低陆地', 'Dead Sea', 'polar_extreme', '约旦 以色列边界', 31.5, 35.5, -430, 'extreme_elevation', '地球最低陆地表面，高气压低海拔参考', 'land')
add('death_valley', '死亡谷 极端高温', 'Death Valley', 'polar_extreme', '美国', 36.505, -117.079, -86, 'extreme_heat', '北美极端干热盆地', 'land')
add('in_salah', '因萨拉赫 撒哈拉', 'In Salah', 'polar_extreme', '阿尔及利亚', 27.234, 2.455, 273, 'extreme_heat', '撒哈拉沙漠腹地，极端干热参考', 'land')

# B. China 7
add('beijing', '北京', 'Beijing', 'china', '中国', 39.9042, 116.4074, 44, 'city', '温带季风气候，华北代表')
add('shanghai', '上海', 'Shanghai', 'china', '中国', 31.2304, 121.4737, 4, 'city', '亚热带季风气候，长江口代表')
add('guangzhou', '广州', 'Guangzhou', 'china', '中国', 23.1291, 113.2644, 15, 'city', '南亚热带季风气候，华南代表')
add('harbin', '哈尔滨', 'Harbin', 'china', '中国', 45.8038, 126.5349, 150, 'city', '中温带大陆性季风，东北严寒代表')
add('urumqi', '乌鲁木齐', 'Urumqi', 'china', '中国', 43.8256, 87.6168, 800, 'city', '温带大陆性干旱气候，西北代表')
add('lhasa', '拉萨', 'Lhasa', 'china', '中国', 29.6520, 91.1721, 3650, 'city', '高原高山气候，青藏高原代表')
add('haikou', '海口', 'Haikou', 'china', '中国', 20.0440, 110.3417, 10, 'city', '热带季风气候，海南岛代表')

# C. East Asia 3
add('tokyo', '东京', 'Tokyo', 'east_asia', '日本', 35.6762, 139.6503, 40, 'city', '亚热带季风，太平洋沿岸大城市')
add('sapporo', '札幌', 'Sapporo', 'east_asia', '日本', 43.0618, 141.3545, 26, 'city', '冷温带积雪气候，北海道代表')
add('seoul', '首尔', 'Seoul', 'east_asia', '韩国', 37.5665, 126.9780, 38, 'city', '温带季风，朝鲜半岛代表')

# D. Southeast Asia 4
add('singapore', '新加坡', 'Singapore', 'southeast_asia', '新加坡', 1.3521, 103.8198, 15, 'city', '赤道热带雨林气候，城市国家代表')
add('jakarta', '雅加达', 'Jakarta', 'southeast_asia', '印度尼西亚', -6.2088, 106.8456, 8, 'city', '热带季风，爪哇岛代表')
add('bangkok', '曼谷', 'Bangkok', 'southeast_asia', '泰国', 13.7563, 100.5018, 2, 'city', '热带草原与季风过渡，中南半岛代表')
add('hanoi', '河内', 'Hanoi', 'southeast_asia', '越南', 21.0278, 105.8342, 16, 'city', '亚热带季风，红河三角洲代表')

# E. South Asia 3
add('new_delhi', '新德里', 'New Delhi', 'south_asia', '印度', 28.6139, 77.2090, 216, 'city', '半干旱与季风过渡，南亚北部代表')
add('mumbai', '孟买', 'Mumbai', 'south_asia', '印度', 19.0760, 72.8777, 14, 'city', '热带季风，阿拉伯海沿岸代表')
add('chennai', '金奈', 'Chennai', 'south_asia', '印度', 13.0827, 80.2707, 6, 'city', '热带干湿季，南亚东南沿海代表')

# F. Middle East 3
add('dubai', '迪拜', 'Dubai', 'middle_east', '阿联酋', 25.2048, 55.2708, 5, 'city', '热带沙漠气候，波斯湾沿岸代表')
add('istanbul', '伊斯坦布尔', 'Istanbul', 'middle_east', '土耳其', 41.0082, 28.9784, 39, 'city', '地中海与黑海过渡，欧亚交界代表')
add('tehran', '德黑兰', 'Tehran', 'middle_east', '伊朗', 35.6892, 51.3890, 1200, 'city', '半干旱大陆性气候，伊朗高原代表')

# G. Europe 6
add('london', '伦敦', 'London', 'europe', '英国', 51.5074, -0.1278, 11, 'city', '温带海洋性气候，西欧代表')
add('berlin', '柏林', 'Berlin', 'europe', '德国', 52.5200, 13.4050, 34, 'city', '温带大陆性过渡，中欧代表')
add('rome', '罗马', 'Rome', 'europe', '意大利', 41.9028, 12.4964, 21, 'city', '地中海气候，南欧代表')
add('madrid', '马德里', 'Madrid', 'europe', '西班牙', 40.4168, -3.7038, 667, 'city', '地中海大陆性，伊比利亚高原代表')
add('stockholm', '斯德哥尔摩', 'Stockholm', 'europe', '瑞典', 59.3293, 18.0686, 28, 'city', '冷温带/北方森林气候，北欧代表')
add('reykjavik', '雷克雅未克', 'Reykjavik', 'europe', '冰岛', 64.1466, -21.9426, 61, 'city', '亚极地海洋性气候，北大西洋代表')

# H. Russia 4
add('moscow', '莫斯科', 'Moscow', 'russia', '俄罗斯', 55.7558, 37.6173, 156, 'city', '温带大陆性气候，东欧平原代表')
add('yakutsk', '雅库茨克', 'Yakutsk', 'russia', '俄罗斯', 62.0355, 129.6755, 102, 'city', '极端大陆性亚寒带，北半球寒极城市代表')
add('sochi', '索契', 'Sochi', 'russia', '俄罗斯', 43.6028, 39.7342, 30, 'city', '亚热带湿润气候，黑海沿岸代表')
add('vladivostok', '符拉迪沃斯托克', 'Vladivostok', 'russia', '俄罗斯', 43.1155, 131.8855, 20, 'city', '温带季风，远东太平洋沿岸代表')

# I. North America 10 (US 6 + Canada 3 + Mexico 1)
add('new_york', '纽约', 'New York', 'north_america', '美国', 40.7128, -74.0060, 10, 'city', '湿润大陆性/副热带过渡，美国东北部代表')
add('miami', '迈阿密', 'Miami', 'north_america', '美国', 25.7617, -80.1918, 2, 'city', '热带季风气候，佛罗里达代表')
add('chicago', '芝加哥', 'Chicago', 'north_america', '美国', 41.8781, -87.6298, 181, 'city', '湿润大陆性，五大湖代表')
add('phoenix', '菲尼克斯', 'Phoenix', 'north_america', '美国', 33.4484, -112.0740, 331, 'city', '热带沙漠气候，美国西南部代表')
add('san_francisco', '旧金山', 'San Francisco', 'north_america', '美国', 37.7749, -122.4194, 16, 'city', '地中海气候，加州沿岸代表')
add('anchorage', '安克雷奇', 'Anchorage', 'north_america', '美国', 61.2181, -149.9003, 29, 'city', '亚寒带海洋性/大陆性过渡，阿拉斯加代表')
add('toronto', '多伦多', 'Toronto', 'north_america', '加拿大', 43.6532, -79.3832, 76, 'city', '湿润大陆性，加拿大东部代表')
add('vancouver', '温哥华', 'Vancouver', 'north_america', '加拿大', 49.2827, -123.1207, 2, 'city', '温带海洋性，加拿大西岸代表')
add('yellowknife', '耶洛奈夫', 'Yellowknife', 'north_america', '加拿大', 62.4540, -114.3718, 206, 'city', '亚寒带大陆性，加拿大北部代表')
add('mexico_city', '墨西哥城', 'Mexico City', 'north_america', '墨西哥', 19.4326, -99.1332, 2240, 'city', '热带高原气候，中美洲高原代表')

# J. South America 9
add('bogota', '波哥大', 'Bogota', 'south_america', '哥伦比亚', 4.7110, -74.0721, 2640, 'city', '赤道高原气候，安第斯北段代表')
add('quito', '基多', 'Quito', 'south_america', '厄瓜多尔', -0.1807, -78.4678, 2850, 'city', '赤道高山气候，赤道线代表')
add('lima', '利马', 'Lima', 'south_america', '秘鲁', -12.0464, -77.0428, 154, 'city', '沿海沙漠气候，秘鲁寒流代表')
add('manaus', '马瑙斯', 'Manaus', 'south_america', '巴西', -3.1190, -60.0217, 92, 'city', '热带雨林气候，亚马逊腹地代表')
add('brasilia', '巴西利亚', 'Brasilia', 'south_america', '巴西', -15.7939, -47.8828, 1172, 'city', '热带草原气候，巴西高原代表')
add('sao_paulo', '圣保罗', 'Sao Paulo', 'south_america', '巴西', -23.5505, -46.6333, 760, 'city', '亚热带高原气候，巴西东南部代表')
add('buenos_aires', '布宜诺斯艾利斯', 'Buenos Aires', 'south_america', '阿根廷', -34.6037, -58.3816, 25, 'city', '湿润亚热带气候，拉普拉塔平原代表')
add('ushuaia', '乌斯怀亚', 'Ushuaia', 'south_america', '阿根廷', -54.8019, -68.3030, 23, 'city', '亚极地海洋性气候，火地岛代表')
add('santiago', '圣地亚哥', 'Santiago', 'south_america', '智利', -33.4489, -70.6693, 520, 'city', '地中海气候，智利中部代表')

# K. Africa 6
add('cairo', '开罗', 'Cairo', 'africa', '埃及', 30.0444, 31.2357, 23, 'city', '热带沙漠气候，尼罗河三角洲代表')
add('lagos', '拉各斯', 'Lagos', 'africa', '尼日利亚', 6.5244, 3.3792, 11, 'city', '热带季风气候，西非沿岸代表')
add('nairobi', '内罗毕', 'Nairobi', 'africa', '肯尼亚', -1.2921, 36.8219, 1795, 'city', '热带高原气候，东非高原代表')
add('kinshasa', '金沙萨', 'Kinshasa', 'africa', '刚果民主共和国', -4.4419, 15.2663, 240, 'city', '热带雨林气候，刚果盆地代表')
add('cape_town', '开普敦', 'Cape Town', 'africa', '南非', -33.9249, 18.4241, 15, 'city', '地中海气候，非洲西南端代表')
add('marrakesh', '马拉喀什', 'Marrakesh', 'africa', '摩洛哥', 31.6295, -7.9811, 466, 'city', '半干旱地中海过渡，西北非代表')

# L. Oceania 6
add('sydney', '悉尼', 'Sydney', 'oceania', '澳大利亚', -33.8688, 151.2093, 58, 'city', '湿润亚热带气候，澳大利亚东岸代表')
add('melbourne', '墨尔本', 'Melbourne', 'oceania', '澳大利亚', -37.8136, 144.9631, 31, 'city', '温带海洋性气候，澳大利亚东南代表')
add('perth', '珀斯', 'Perth', 'oceania', '澳大利亚', -31.9505, 115.8605, 15, 'city', '地中海气候，澳大利亚西岸代表')
add('darwin', '达尔文', 'Darwin', 'oceania', '澳大利亚', -12.4634, 130.8456, 30, 'city', '热带草原气候，澳大利亚北部代表')
add('alice_springs', '爱丽斯泉', 'Alice Springs', 'oceania', '澳大利亚', -23.6980, 133.8807, 545, 'city', '热带沙漠气候，澳大利亚内陆代表')
add('auckland', '奥克兰', 'Auckland', 'oceania', '新西兰', -36.8485, 174.7633, 20, 'city', '温带海洋性气候，新西兰代表')

if __name__ == '__main__':
    assert len(P) == 72, len(P)
    assert len({p['id'] for p in P}) == 72
    data = {
        'schema_version': '1.0',
        'generated_at': '2026-12-21',
        'purpose': 'v0.7 Earth representative reference points: 72 places covering 7 continents, polar regions, climate zones of large countries and iconic extremes.',
        'selection_rule': '每个大区选代表性国家；面积/气候跨度大的国家保留 3-7 个不同气候区点位；中国保留 7 个气候区；加入南极/北极/珠峰/马里亚纳海沟/死海/死亡谷/撒哈拉等标志性地点。',
        'total_points': len(P),
        'region_counts': {},
        'points': P,
    }
    for p in P:
        data['region_counts'][p['region']] = data['region_counts'].get(p['region'], 0) + 1
    OUT.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding='utf-8')
    print('Wrote', OUT, 'points=', len(P))
    print('region_counts', data['region_counts'])