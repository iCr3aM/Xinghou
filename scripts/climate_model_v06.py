#!/usr/bin/env python3
"""星候 v0.6 紧凑气候模型（唯一值 / 可解释 / 可回测）.

设计目标:
  - 输入: 天体 + 点位(纬度/经度/海拔) + 季节(太阳黄经 Ls 或地球日期) + 一个可选情景旋钮(如火星尘埃 τ)
  - 输出: 一组确定的典型值（当前温度、日内高/低、24h 曲线、气压等），不是实时实测，也不依赖在线数据集。
  - 校准/回测数据只在离线脚本里使用，不随 App 运行。

包含:
  1) Mars: 1D 地表能量平衡 + 土壤热传导 + 2m 气温松弛（全局参数由 MEDA 17 sol 校准）
  2) Moon / Mercury: 1D 月壤/表土热传导（无大气辐射平衡）
  3) Venus: 0–70 km 参考大气查表插值
  4) Giant planets: 1 bar / 0.1 bar 参考层 + 纬度修正
  5) Sun: 参考层 + 磁活动特征温度表（无固体表面）
  6) Exoplanets: 仅平衡温度 Teq 与情景卡，不提供“预报”
"""
from __future__ import annotations
import json, math
from pathlib import Path
import numpy as np

ROOT = Path(__file__).resolve().parent.parent
PROCESSED = ROOT / 'data' / 'processed'

SIGMA = 5.670374419e-8
S0 = 1361.0           # IAU 2015 nominal total solar irradiance, W/m^2
AU_M = 149597870700.0
LSUN_W = 3.828e26     # IAU 2015 nominal solar luminosity, W
RSUN_M = 6.957e8      # IAU 2015 nominal solar radius, m
TSUN_NOMINAL_K = 5772.0

# ---------------------------------------------------------------------------
# Mars compact model (parameters loaded from calibration JSON)
# ---------------------------------------------------------------------------
DEFAULT_MARS_PARAMS = dict(
    albedo=0.44, k_soil=0.0371, h_sens=8.29, eps0=0.51, eps_dust=0.0716,
    tau_air_h=0.538, tdeep0=205.0, tdeep_slope=0.0519, tau0=0.42, tau_peak=0.085,
)
MARS_AREA_RHO_C = 1.2e6   # J m^-3 K^-1, assumed regolith volumetric heat capacity
MARS_LAT_JEZERO = 18.44
MARS_LON_E_JEZERO = 77.45


def load_mars_params() -> dict:
    p = PROCESSED / 'mars_model_params.json'
    if p.exists():
        d = json.loads(p.read_text(encoding='utf-8'))
        return {**DEFAULT_MARS_PARAMS, **d.get('full_fit_params', {})}
    return dict(DEFAULT_MARS_PARAMS)


def _angdiff(a: float, b: float) -> float:
    return (a - b + 180.0) % 360.0 - 180.0


def _cosz_series(ls_deg: float, lat_deg: float, nstep: int) -> np.ndarray:
    """Fractional solar day: step centers 0..24h; zero obliquity approximation is 0.25 deg for Mars."""
    decl = math.radians(math.degrees(math.asin(0.42565 * math.sin(math.radians(ls_deg)))) + 0.25 * math.sin(math.radians(ls_deg)))
    lat = math.radians(lat_deg)
    h = (np.arange(nstep) + 0.5) * (24.0 / nstep)
    ha = np.radians(15.0 * (h - 12.0))
    return np.clip(np.sin(lat) * np.sin(decl) + np.cos(lat) * np.cos(decl) * np.cos(ha), 0.0, None)


def mars_daily_mean_insolation(ls_deg: float, r_au: float, lat_deg: float = MARS_LAT_JEZERO, nstep: int = 144) -> float:
    return float(np.mean(S0 / (r_au ** 2) * _cosz_series(ls_deg, lat_deg, nstep)))


def simulate_mars(ls_deg: float, r_au: float, lat_deg: float = MARS_LAT_JEZERO,
                  params: dict | None = None, tau_override: float | None = None,
                  nstep: int = 144, spinup: int = 7, nlayers: int = 32, depth: float = 1.2) -> dict:
    """Return typical-sol result. Output curve has `nstep` samples over one sol.

    Parameters are effective/calibrated constants:
      albedo      : effective column albedo (surface + dust scattering), not surface-only albedo
      k_soil      : effective regolith thermal conductivity, W m^-1 K^-1
      h_sens      : surface-to-2m-air sensible exchange, W m^-2 K^-1
      eps0/eps_dust: effective downward longwave emissivity of clear/dusty atmosphere
      tau_air_h   : 2m air relaxation time (hours) toward surface temperature
      tdeep0/slope: seasonal deep-soil temperature anchor (K) and sensitivity to daily mean insolation
      tau0/tau_peak: seasonal column dust optical depth floor + peak near Ls=280 deg
    """
    p = load_mars_params() if params is None else {**DEFAULT_MARS_PARAMS, **params}
    dt = 86400.0 / nstep
    dz = depth / nlayers
    cosz = _cosz_series(ls_deg, lat_deg, nstep)
    s_toa = S0 / (r_au ** 2) * cosz
    f_day = float(np.mean(s_toa))
    tau = (tau_override if tau_override is not None else
           p['tau0'] + p['tau_peak'] * math.exp(-0.5 * (_angdiff(ls_deg, 280.0) / 35.0) ** 2))
    tau = float(max(0.05, min(4.0, tau)))
    t_deep = max(130.0, min(280.0, p['tdeep0'] + p['tdeep_slope'] * (f_day - 120.0)))
    eps_atm = max(0.0, min(0.98, p['eps0'] + p['eps_dust'] * tau))
    albedo, k, H = p['albedo'], p['k_soil'], p['h_sens']
    tau_air = p['tau_air_h'] * 3600.0
    alpha = k / MARS_AREA_RHO_C
    nsub = max(1, int(math.ceil(alpha * dt / dz ** 2 / 0.4)))
    dts = dt / nsub
    T = np.full(nlayers, t_deep, dtype=float)
    Ts = Ta = t_deep
    cond = k / (dz / 2.0)
    out = np.zeros(nstep)
    for step in range(nstep * (spinup + 1)):
        i = step % nstep
        cz = float(cosz[i])
        trans = 0.25 + 0.75 * math.exp(-tau / max(cz, 0.05))
        f_solar = (1.0 - albedo) * float(s_toa[i]) * trans
        for _ in range(3):
            F = (f_solar - 0.95 * SIGMA * Ts ** 4 + eps_atm * SIGMA * Ta ** 4
                 + H * (Ta - Ts) - cond * (Ts - T[0]))
            dF = -4.0 * 0.95 * SIGMA * Ts ** 3 - H - cond
            Ts = max(40.0, min(450.0, Ts - F / dF))
        Ta += (Ts - Ta) * (1.0 - math.exp(-dt / tau_air))
        for _ in range(nsub):
            G = cond * (Ts - T[0])
            newT = T.copy()
            newT[0] = T[0] + dts * (G + k * (T[1] - T[0]) / dz) / (MARS_AREA_RHO_C * dz)
            newT[1:-1] = T[1:-1] + dts * alpha * (T[2:] - 2 * T[1:-1] + T[:-2]) / (dz ** 2)
            newT[-1] = t_deep
            T = newT
        if step >= nstep * spinup:
            out[i] = Ta
    inertia = math.sqrt(k * MARS_AREA_RHO_C)
    return {
        'body': 'mars', 'ls_deg': ls_deg, 'r_au': r_au, 'lat_deg': lat_deg,
        'tau_used': round(tau, 3), 't_deep_k': round(t_deep, 2),
        'thermal_inertia_si': round(inertia, 1),
        'curve_k': [round(float(x), 2) for x in out],
        't_mean_k': round(float(out.mean()), 2), 't_max_k': round(float(out.max()), 2),
        't_min_k': round(float(out.min()), 2), 'diurnal_range_k': round(float(out.max() - out.min()), 2),
        'curve_interval_minutes': 1440 // nstep,
        'note': '气候典型值（模型估算），不是实时观测；τ 可切换晴/名义/尘暴情景。',
    }


# ---------------------------------------------------------------------------
# Airless bodies: Moon & Mercury
# ---------------------------------------------------------------------------
AIRLESS_PARAMS = {
    'moon': dict(albedo=0.12, inertia_si=55.0, rho_c=1.1e6, emissivity=0.95, t_init=210.0),
    'mercury': dict(albedo=0.10, inertia_si=45.0, rho_c=1.0e6, emissivity=0.95, t_init=320.0),
}
MOON_SOLAR_DAY_S = 29.530588 * 86400.0
MERCURY_ORBIT_S = 87.9691 * 86400.0
MERCURY_E = 0.205630
MERCURY_A_AU = 0.387098


def _airless_solve(solar_fn, period_s: float, p: dict, nstep: int, cycles: int,
                   depth: float = 1.5, nlayers: int = 50) -> np.ndarray:
    dt = period_s / nstep
    dz = depth / nlayers
    rho_c = p['rho_c']
    k = p['inertia_si'] ** 2 / rho_c
    alpha = k / rho_c
    nsub = max(1, int(math.ceil(alpha * dt / dz ** 2 / 0.4)))
    dts = dt / nsub
    eps, A = p['emissivity'], p['albedo']
    T = np.full(nlayers, p['t_init'], dtype=float)
    Ts = p['t_init']
    cond = k / (dz / 2.0)
    out = np.zeros(nstep)
    for step in range(nstep * cycles):
        i = step % nstep
        f_solar = (1.0 - A) * solar_fn(i / nstep * period_s)
        for _ in range(3):
            F = f_solar - eps * SIGMA * Ts ** 4 - cond * (Ts - T[0])
            dF = -4.0 * eps * SIGMA * Ts ** 3 - cond
            Ts = max(20.0, min(900.0, Ts - F / dF))
        for _ in range(nsub):
            G = cond * (Ts - T[0])
            newT = T.copy()
            newT[0] = T[0] + dts * (G + k * (T[1] - T[0]) / dz) / (rho_c * dz)
            newT[1:-1] = T[1:-1] + dts * alpha * (T[2:] - 2 * T[1:-1] + T[:-2]) / (dz ** 2)
            newT[-1] = newT[-2]
            T = newT
        if step >= nstep * (cycles - 1):
            out[i] = Ts
    return out


def simulate_airless(body: str, lat_deg: float, lon_deg_east: float = 0.0,
                     params: dict | None = None, nstep: int | None = None, cycles: int = 3) -> dict:
    p = {**AIRLESS_PARAMS[body.lower()], **(params or {})}
    body = body.lower()
    if body == 'moon':
        # local solar time: noon at 0.5 synodic day; longitude just shifts phase; stats unchanged for flat surface
        def solar(t):
            ha = 2.0 * math.pi * (t / MOON_SOLAR_DAY_S - 0.5)
            return S0 * max(0.0, math.cos(math.radians(lat_deg)) * math.cos(ha))
        period = MOON_SOLAR_DAY_S
        nstep = nstep or 720
        cycles = max(cycles, 3)
    elif body == 'mercury':
        lam = math.radians(lon_deg_east)
        def solar(t):
            M = 2.0 * math.pi * t / MERCURY_ORBIT_S
            E = M
            for _ in range(8):
                E -= (E - MERCURY_E * math.sin(E) - M) / (1.0 - MERCURY_E * math.cos(E))
            nu = 2.0 * math.atan2(math.sqrt(1 + MERCURY_E) * math.sin(E / 2),
                                  math.sqrt(1 - MERCURY_E) * math.cos(E / 2))
            r = MERCURY_A_AU * (1 - MERCURY_E ** 2) / (1 + MERCURY_E * math.cos(nu))
            theta = 1.5 * M  # 3:2 spin-orbit resonance
            H = lam + theta - nu
            return S0 / (r * r) * max(0.0, math.cos(H))  # obliquity ~0.03 deg -> delta ignored
        period = MERCURY_ORBIT_S
        nstep = nstep or 1440
        cycles = max(cycles, 4)  # 4 Mercury years = 2 full solar days
    else:
        raise ValueError('airless body must be moon or mercury')
    out = _airless_solve(solar, period, p, nstep, cycles)
    return {
        'body': body, 'lat_deg': lat_deg, 'lon_deg_east': lon_deg_east,
        'albedo': p['albedo'], 'thermal_inertia_si': p['inertia_si'],
        'curve_k': [round(float(x), 2) for x in out],
        't_mean_k': round(float(out.mean()), 2), 't_max_k': round(float(out.max()), 2),
        't_min_k': round(float(out.min()), 2), 'diurnal_range_k': round(float(out.max() - out.min()), 2),
        'n_samples': nstep, 'cycles': cycles,
        'note': '无大气体 1D 热传导气候估算；实际点位需叠加反照率/热惯量/坡度 DEM 修正。',
    }


# ---------------------------------------------------------------------------
# Venus reference atmosphere table (0–70 km, 5 km steps)
# ---------------------------------------------------------------------------
VENUS_ALT_KM = [0, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55, 60, 65, 70]
VENUS_TEMP_K = [737.0, 697.0, 658.0, 621.0, 581.0, 539.0, 497.0, 455.0, 418.0, 385.0, 350.0, 302.0, 263.0, 235.0, 230.0]
VENUS_PRESS_BAR = [92.1, 66.65, 47.39, 33.04, 22.52, 14.93, 9.851, 5.917, 3.501, 1.979, 1.066, 0.5314, 0.2357, 0.10, 0.0369]


def venus_profile(altitude_km: float) -> dict:
    alt = max(0.0, min(70.0, altitude_km))
    t = float(np.interp(alt, VENUS_ALT_KM, VENUS_TEMP_K))
    p = float(np.interp(alt, VENUS_ALT_KM, VENUS_PRESS_BAR))
    if alt < 48:
        layer = '地表/低层大气'
    elif alt < 60:
        layer = '硫酸云层（下层）'
    else:
        layer = '云顶/上层霾'
    return {
        'body': 'venus', 'altitude_km': alt, 'layer': layer,
        'temp_k': round(t, 2), 'temp_c': round(t - 273.15, 2),
        'pressure_bar': round(p, 4), 'pressure_atm_earth': round(p / 1.01325, 3),
        'note': '金星地表昼夜温差约 0；温度主要由海拔决定（约 7.6–8 K/km）。云层为硫酸云滴，不是地球降雨。',
    }


# ---------------------------------------------------------------------------
# Giant planets: 1 bar and 0.1 bar reference levels
# ---------------------------------------------------------------------------
GIANT_ANCHORS = {
    'jupiter': {'t_1bar': 165.0, 't_0p1bar': 112.0, 'lat_amp': 3.0, 'nasa_mean_k': 163.15},
    'saturn': {'t_1bar': 134.0, 't_0p1bar': 84.0, 'lat_amp': 2.0, 'nasa_mean_k': 133.15},
    'uranus': {'t_1bar': 76.0, 't_0p1bar': 53.0, 'lat_amp': 1.5, 'nasa_mean_k': 78.15},
    'neptune': {'t_1bar': 72.0, 't_0p1bar': 55.0, 'lat_amp': 1.5, 'nasa_mean_k': 73.15},
}


def giant_planet_ref(body: str, lat_deg: float = 0.0, pressure_bar: float = 1.0) -> dict:
    a = GIANT_ANCHORS[body.lower()]
    p = max(0.03, min(5.0, pressure_bar))
    t1, t2 = a['t_1bar'], a['t_0p1bar']
    alpha = math.log10(t1 / t2)  # T = T1 * P^alpha  (P in bar), log-P linear between 1 and 0.1 bar
    t_ref = t1 * (p ** alpha)
    # zero-global-mean P2 latitude term; equator warmer, poles cooler at the 1-bar reference level
    lat_term = a['lat_amp'] * (1.0 / 3.0 - math.sin(math.radians(lat_deg)) ** 2)
    t = t_ref + lat_term
    return {
        'body': body.lower(), 'lat_deg': lat_deg, 'pressure_bar': p,
        'temp_k': round(t, 2), 'temp_c': round(t - 273.15, 2),
        'reference_layer': '1 bar' if abs(p - 1.0) < 1e-6 else f'{p:g} bar',
        'note': '气态/冰巨行星没有固体表面；这是参考气压层温度（1 bar ≈ 地球海平面气压），不是地面气温。',
    }


# ---------------------------------------------------------------------------
# Sun reference layers / features
# ---------------------------------------------------------------------------
def sun_layers() -> list[dict]:
    p = PROCESSED / 'solar_reference_points.json'
    if p.exists():
        return json.loads(p.read_text(encoding='utf-8')).get('layer_temperature_table', [])
    return []


def sun_layer(layer: str) -> dict:
    for row in sun_layers():
        if row['layer'] == layer:
            return row
    raise KeyError(layer)


def sun_nominal_teff() -> float:
    """Effective temperature from IAU 2015 nominal L and R (should equal 5772 K)."""
    return (LSUN_W / (4.0 * math.pi * RSUN_M ** 2 * SIGMA)) ** 0.25


# ---------------------------------------------------------------------------
# Exoplanet equilibrium temperature (no weather forecast)
# ---------------------------------------------------------------------------
def equilibrium_temperature(star_luminosity_lsun: float, a_au: float, bond_albedo: float = 0.0) -> float:
    """Zero-greenhouse radiative equilibrium temperature (uniform redistribution)."""
    flux = star_luminosity_lsun * LSUN_W / (4.0 * math.pi * (a_au * AU_M) ** 2)
    return (flux * (1.0 - bond_albedo) / (4.0 * SIGMA)) ** 0.25


EXOPLANET_CASES = [
    {
        'id': 'kepler_22b', 'name_zh': '开普勒-22b', 'status': 'scenario_only',
        'star_luminosity_lsun': 0.78, 'a_au': 0.840, 'bond_albedo_ref': 0.30,
        'teq_literature_k': 262.0, 'teq_zero_albedo_k': 279.0,
        'radius_rearth': 2.38, 'period_days': 289.86,
        'known': '半径 2.38 R⊕；质量仅有上限；是否岩石/是否有大气未知。',
        'climate_estimate': '平衡温度约 262–279 K；若存在适度温室效应，表面可能处于液态水区间，但这是条件性推断，不是观测事实。',
        'ui_copy': '系外情景卡：显示平衡温度与假设带，不显示实时天气或生活建议。',
    },
    {
        'id': 'trappist_1e', 'name_zh': 'TRAPPIST-1e', 'status': 'scenario_only',
        'star_luminosity_lsun': 0.000553, 'a_au': 0.02916, 'bond_albedo_ref': 0.0,
        'teq_literature_k': 246.1, 'teq_zero_albedo_k': 246.1,
        'radius_rearth': 0.915, 'period_days': 6.099,
        'known': '半径 0.915 R⊕、质量 0.772 M⊕；很可能是岩石行星；潮汐锁定候选，大气是否存在未定。',
        'climate_estimate': '零反照率平衡温度约 246–250 K；若存在大气，昼夜温差与温室效应取决于大气成分与环流。',
        'ui_copy': '系外情景卡：可切换“无大气/薄大气/浓 CO2”情景带，不给单一实测值。',
    },
    {
        'id': 'proxima_b', 'name_zh': '比邻星 b', 'status': 'scenario_only',
        'star_luminosity_lsun': 0.00155, 'a_au': 0.0485, 'bond_albedo_ref': 0.30,
        'teq_literature_k': 234.0, 'teq_zero_albedo_k': 250.8,
        'radius_rearth': 1.1, 'period_days': 11.19,
        'known': '质量约 1 M⊕量级、位于宜居带内；宿主红矮星耀斑强烈，大气保留与表面辐射环境不确定。',
        'climate_estimate': '零反照率平衡温度约 251 K；按地球式反照率 0.3 约 229 K；文献值约 234 K（220–240 K）。',
        'ui_copy': '系外情景卡：显示“高不确定性”标签与 Teq 范围。',
    },
    {
        'id': 'hd_189733b', 'name_zh': 'HD 189733b', 'status': 'scenario_only',
        'star_luminosity_lsun': 0.35, 'a_au': 0.0314, 'bond_albedo_ref': 0.0,
        'teq_literature_k': 1200.0, 'teq_zero_albedo_k': 1200.0,
        'radius_rearth': 13.0, 'period_days': 2.219,
        'known': '热木星；Hubble 观测到深蓝色散射、昼面约 2000°F 及高达约 4,500 mph 的风，可能存在硅酸盐“玻璃雨”。',
        'climate_estimate': '昼面约 1200 K；无固体表面，不能做地表天气或生活建议；适合作为极端系外大气情景卡。',
        'ui_copy': '系外情景卡：展示“昼面约 1200 K / 硅酸盐云”叙事，不做每日预报。',
    },
]