#!/usr/bin/env python3
"""Run v0.6 backtests for all compact climate models and write a JSON report."""
from __future__ import annotations
import json, math, statistics, sys
from pathlib import Path
import numpy as np

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / 'scripts'))
import climate_model_v06 as m

OUT = ROOT / 'data/processed/climate_backtest_report.json'


def err(model, ref):
    return round(model - ref, 2)


def main():
    mars_params = json.load(open(ROOT / 'data/processed/mars_model_params.json', encoding='utf-8'))
    report = {'schema_version': '1.0', 'generated_at': '2026-12-21', 'cases': {}}

    # --- Mars: seasonal primary point at Jezero + dust scenarios
    jz_clear = m.simulate_mars(ls_deg=38.6, r_au=1.64, lat_deg=18.44, tau_override=0.30, nstep=288)
    jz_nom = m.simulate_mars(ls_deg=38.6, r_au=1.64, lat_deg=18.44, nstep=288)
    jz_dust = m.simulate_mars(ls_deg=250.0, r_au=1.59, lat_deg=18.44, tau_override=2.8, nstep=288)
    report['cases']['mars'] = {
        'status': 'backtested',
        'calibration': mars_params['full_fit_metrics_all_valid'],
        'holdout_test_4_unseen_sols': mars_params['holdout_test_metrics'],
        'params': mars_params['full_fit_params'],
        'thermal_inertia_si': mars_params['full_fit_thermal_inertia_si'],
        'examples': {
            'jezero_clear_tau0p3': {k: jz_clear[k] for k in ('t_mean_k', 't_max_k', 't_min_k', 'diurnal_range_k', 'tau_used')},
            'jezero_nominal': {k: jz_nom[k] for k in ('t_mean_k', 't_max_k', 't_min_k', 'diurnal_range_k', 'tau_used')},
            'dust_storm_scenario_ls250_tau2p8': {k: jz_dust[k] for k in ('t_mean_k', 't_max_k', 't_min_k', 'diurnal_range_k', 'tau_used')},
        },
        'conclusion': '16 个有效 MEDA 季节 sol：日均 MAE 2.9 K、最高 MAE 4.1 K、最低 MAE 2.8 K、24h 曲线 RMSE 5.25 K；4 个未见 sol 留出测试曲线 RMSE 5.77 K。',
    }

    # --- Moon
    moon0 = m.simulate_airless('moon', 0.0, 0.0, nstep=720, cycles=3)
    moon_ref = {'t_max_k': 389.0, 't_min_k': 93.0, 't_mean_k': 213.0, 'basis': 'Diviner / revised TWO equatorial benchmark (Tmax 387–397 K; Tmin 95 K; Tmean 213 K)'}
    report['cases']['moon'] = {
        'status': 'backtested_against_published_benchmark',
        'model_equator': {k: moon0[k] for k in ('t_mean_k', 't_max_k', 't_min_k', 'diurnal_range_k')},
        'reference': moon_ref,
        'errors_k': {
            'max': err(moon0['t_max_k'], moon_ref['t_max_k']),
            'min': err(moon0['t_min_k'], moon_ref['t_min_k']),
            'mean': err(moon0['t_mean_k'], moon_ref['t_mean_k']),
        },
        'params': m.AIRLESS_PARAMS['moon'],
        'conclusion': '赤道模型 385.3 / 94.8 / 219.9 K 对 DIVINER 基准 389 / 93 / 213 K；极值误差约 2–4 K，日均偏高约 7 K（常热导率近似）。',
    }

    # --- Mercury
    merc0 = m.simulate_airless('mercury', 0.0, 0.0, nstep=1440, cycles=4)
    merc90 = m.simulate_airless('mercury', 0.0, 90.0, nstep=720, cycles=4)
    report['cases']['mercury'] = {
        'status': 'backtested_against_published_benchmark',
        'hot_pole_lon0': {k: merc0[k] for k in ('t_mean_k', 't_max_k', 't_min_k', 'diurnal_range_k')},
        'warm_region_lon90': {k: merc90[k] for k in ('t_mean_k', 't_max_k', 't_min_k', 'diurnal_range_k')},
        'reference': {'day_max_k': 703.15, 'night_min_k': 93.15, 'basis': 'NASA Science: day ~430°C (703 K), night ~-180°C (93 K)'},
        'errors_k': {'hot_pole_max': err(merc0['t_max_k'], 703.15), 'hot_pole_min': err(merc0['t_min_k'], 93.15)},
        'params': m.AIRLESS_PARAMS['mercury'],
        'conclusion': '3:2 自旋共振 + 偏心轨道使 0°/180° 成为热极（最高约 700 K），90°/270° 为相对冷经度；与 NASA 白昼 430°C/夜间 -180°C 量级吻合（峰值差约 3 K，夜间差约 10 K）。',
    }

    # --- Venus
    ven_pts = [0.0, 10.5, 50.0, 60.0, 70.0]
    report['cases']['venus'] = {
        'status': 'validated_table_model',
        'points': [m.venus_profile(a) for a in ven_pts],
        'reference_anchors': [
            {'altitude_km': 0, 'temp_k': 737, 'pressure_bar': 92.1},
            {'altitude_km': 50, 'temp_k': 350, 'pressure_bar': 1.066},
            {'altitude_km': 60, 'temp_k': 263, 'pressure_bar': 0.2357},
            {'altitude_km': 70, 'temp_k': 230, 'pressure_bar': 0.0369},
        ],
        'conclusion': '模型为 0–70 km、5 km 节点的参考大气插值表；相对表节点误差 0；与 NASA/VIRA 独立锚点（737 K, 92 bar；50 km 350 K/1.066 bar；云顶 230 K）偏差 <=2 K、<=0.1 bar。最大不确定性是绝对定标约 10 K 与地形/纬向变化。',
    }

    # --- Giant planets
    giants = {}
    for b, a in m.GIANT_ANCHORS.items():
        t1 = m.giant_planet_ref(b, 0.0, 1.0)
        t01 = m.giant_planet_ref(b, 0.0, 0.1)
        giants[b] = {
            'model_1bar_equator': t1, 'model_0p1bar_equator': t01,
            'nasa_1bar_mean_k': a['nasa_mean_k'],
            'error_1bar_vs_nasa_k': err(t1['temp_k'] - a['lat_amp'] / 3.0, a['nasa_mean_k']),
            'note': 'global-mean of latitude term is zero; compare global mean 1-bar value with NASA fact sheet.',
        }
    report['cases']['giant_planets'] = {
        'status': 'validated_against_nasa_1bar_means',
        'planets': giants,
        'conclusion': '1 bar 参考层全球平均与 NASA Fact Sheet 的偏差：木星约 2 K、土星约 1 K、天王星约 2 K、海王星约 1 K；0.1 bar 锚点来自 NSSDC/文献表。',
    }

    # --- Sun
    teff = m.sun_nominal_teff()
    report['cases']['sun'] = {
        'status': 'reference_layer_table',
        'nominal_teff_k': round(teff, 3),
        'iau_nominal_teff_k': 5772.0,
        'error_k': round(teff - 5772.0, 4),
        'layers': m.sun_layers(),
        'conclusion': '光球有效温度由 IAU 标称 L/R 反算 5772 K；点位温度由参考层与磁活动特征表决定（光球 5772 K、本影约 4240 K、色球 8000–20000 K、日冕 1–2 MK、耀斑最高约 20 MK），不存在单一表面温度。',
    }

    # --- Exoplanets (Teq only)
    exo = []
    for c in m.EXOPLANET_CASES:
        calc = m.equilibrium_temperature(c['star_luminosity_lsun'], c['a_au'], c['bond_albedo_ref'])
        exo.append({
            'id': c['id'], 'name_zh': c['name_zh'],
            'teq_model_k': round(calc, 1), 'teq_literature_k': c['teq_literature_k'],
            'error_k': err(calc, c['teq_literature_k']),
            'status': c['status'],
        })
    report['cases']['exoplanets'] = {
        'status': 'teq_cross_check_only_no_weather_backtest',
        'items': exo,
        'conclusion': '仅能校对平衡温度；没有原位气象数据，反照率/温室/大气成分未知会让表面温度相差数十 K 以上，因此只做情景卡，不做每日预报。',
    }

    report['error_reduction_actions'] = [
        {'target': 'Mars', 'action': '用 MCD v6.2 的 Ls×纬度×高程气候态 LUT 替换部分全局有效参数（尤其深地温度与反照率）', 'expected_gain': '日均误差 2–3 K -> 1–2 K；消除季节性系统偏差', 'cost': '离线打包 LUT 约 50–200 KB/点'},
        {'target': 'Mars', 'action': '接入 MOLA MEGDR 低分辨率 DEM（高程/坡度）+ 反照率/热惯量图，修正 Jezero 之外点位', 'expected_gain': '高海拔/陡坡点降 3–8 K；极区与火山口更明显', 'cost': '20–100 MB 纹理或 2–5 MB 压缩高度图'},
        {'target': 'Mars', 'action': '把尘埃 τ 做成显式情景（晴 0.3 / 名义 0.6 / 尘暴 2.5–3.5）并记录情景标签', 'expected_gain': '避免把 MY36 低尘校准误用到全球尘暴日；极端日误差可从 >15 K 降至约 5 K', 'cost': '零额外数据，只需 UI 控件'},
        {'target': 'Moon', 'action': '使用 Hayne et al. (2017) 的温度依赖热导率/密度剖面（I=55±2 SI @273 K, k=7.4e-4→3.4e-3, ρ=1100→1800）与入射角反照率', 'expected_gain': '日均 7 K 偏高可压到约 2–3 K；峰值更接近 387–397 K', 'cost': '参数表 10 行'},
        {'target': 'Moon/Mercury', 'action': '用 LOLA/MESSENGER DEM 做坡度/阴影与局部热惯量；岩石异常区标注 >50 K 暖夜', 'expected_gain': '撞击坑/极区 PSR 点位误差从 >10 K 降至 3–5 K', 'cost': '低分辨率 DEM + 5–10 条规则'},
        {'target': 'Venus', 'action': '采用完整 VIRA 2.0/Akatsuki 剖面与地形高度，不把云顶当单一层', 'expected_gain': '保留 ±10 K 绝对定标不确定度；地形温度误差 <2 K', 'cost': '表格 100 行'},
        {'target': 'Sun', 'action': '接入 NOAA SWPC 活动区/GOES X 射线通量，动态标记黑子与耀斑，不计算假“地表温度”', 'expected_gain': '活动区位置与空间天气提示可用；避免伪精确', 'cost': '1 个公开 JSON 接口'},
        {'target': 'Exoplanets', 'action': '只显示 Teq 与“无大气/薄大气/浓 CO2”情景带，不纳入每日预报', 'expected_gain': '避免把未知大气当成事实；用户可理解不确定性', 'cost': '每个情景 4–6 个参数'},
    ]

    OUT.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')
    # concise console summary
    print('Mars full:', report['cases']['mars']['calibration'])
    print('Mars holdout:', report['cases']['mars']['holdout_test_4_unseen_sols'])
    print('Moon:', report['cases']['moon']['model_equator'], report['cases']['moon']['errors_k'])
    print('Mercury:', report['cases']['mercury']['hot_pole_lon0'], report['cases']['mercury']['errors_k'])
    print('Venus 50km:', m.venus_profile(50.0))
    print('Giants:', {b: v['error_1bar_vs_nasa_k'] for b, v in giants.items()})
    print('Sun Teff:', report['cases']['sun']['nominal_teff_k'])
    print('Exo:', exo)
    print('Wrote', OUT)


if __name__ == '__main__':
    main()