#!/usr/bin/env python3
"""Prototype compact Mars 1D surface-energy-balance model and calibrate to MEDA."""
import json, math, random
import numpy as np

SIGMA = 5.670374419e-8
S0 = 1361.0
RHO_C = 1.2e6  # J m^-3 K^-1 assumed regolith volumetric heat capacity
LAT = 18.44

data = json.load(open('data/processed/meda_hourly_curves.json', encoding='utf-8'))
# Drop obviously incomplete sol 1439 from training objective; keep for QC test.
train = [d for d in data if d['sol'] != 1439]
test_qc = [d for d in data if d['sol'] == 1439]


def angdiff(a, b):
    return (a - b + 180.0) % 360.0 - 180.0


def cosz_series(ls, lat_deg, nstep):
    decl = math.radians(math.degrees(math.asin(0.42565 * math.sin(math.radians(ls)))) + 0.25 * math.sin(math.radians(ls)))
    lat = math.radians(lat_deg)
    h = np.arange(nstep) * (24.0 / nstep) + 0.5 * (24.0 / nstep)
    ha = np.radians(15.0 * (h - 12.0))
    return np.clip(np.sin(lat) * np.sin(decl) + np.cos(lat) * np.cos(decl) * np.cos(ha), 0.0, None)


def simulate(ls, r_au, p, lat_deg=LAT, nstep=288, spinup=10, nlayers=40, depth=1.2):
    dt = 86400.0 / nstep
    dz = depth / nlayers
    cosz = cosz_series(ls, lat_deg, nstep)
    s_toa = S0 / (r_au ** 2) * cosz
    f_day = float(np.mean(s_toa))
    tau = p['tau0'] + p['tau_peak'] * math.exp(-0.5 * (angdiff(ls, 280.0) / 35.0) ** 2)
    t_deep = p['tdeep0'] + p['tdeep_slope'] * (f_day - 120.0)
    t_deep = max(130.0, min(280.0, t_deep))
    eps_atm = max(0.0, min(0.98, p['eps0'] + p['eps_dust'] * tau))
    albedo = p['albedo']
    k = p['k_soil']
    H = p['h_sens']
    tau_air = p['tau_air_h'] * 3600.0
    alpha = k / RHO_C
    # explicit stability check
    if alpha * dt / dz ** 2 > 0.45:
        nsub = int(math.ceil(alpha * dt / dz ** 2 / 0.4))
    else:
        nsub = 1
    dts = dt / nsub
    T = np.full(nlayers, t_deep, dtype=float)
    Ts = t_deep
    Ta = t_deep
    cond = k / (dz / 2.0)
    out = np.zeros(nstep)
    total_steps = nstep * spinup + nstep
    for step in range(total_steps):
        i = step % nstep
        cz = float(cosz[i])
        trans = 0.25 + 0.75 * math.exp(-tau / max(cz, 0.05))
        f_solar = (1.0 - albedo) * float(s_toa[i]) * trans
        # implicit/Newton solve surface energy balance with top soil cell
        for _ in range(3):
            F = (f_solar - 0.95 * SIGMA * Ts ** 4 + eps_atm * SIGMA * Ta ** 4
                 + H * (Ta - Ts) - k * (Ts - T[0]) / (dz / 2.0))
            dF = -4.0 * 0.95 * SIGMA * Ts ** 3 - H - cond
            Ts -= F / dF
            Ts = max(40.0, min(450.0, Ts))
        # air temperature relaxation to surface
        Ta += (Ts - Ta) * (1.0 - math.exp(-dt / tau_air))
        # soil update
        for _ in range(nsub):
            G = k * (Ts - T[0]) / (dz / 2.0)
            newT = T.copy()
            newT[0] = T[0] + dts * (G + k * (T[1] - T[0]) / dz) / (RHO_C * dz)
            newT[1:-1] = T[1:-1] + dts * alpha * (T[2:] - 2 * T[1:-1] + T[:-2]) / (dz ** 2)
            newT[-1] = t_deep
            T = newT
        if step >= nstep * spinup:
            out[i] = Ta
    return out, tau, t_deep


def evaluate(p, dataset):
    rows = []
    for d in dataset:
        sim, tau, tdeep = simulate(d['ls'], d['r_au'], p)
        sim48 = sim.reshape(48, -1).mean(axis=1)
        obs = np.array([np.nan if x is None else x for x in d['curve']], dtype=float)
        m = ~np.isnan(obs)
        rows.append({
            'sol': d['sol'], 'ls': d['ls'], 'tau': tau,
            'obs_mean': d['stats']['avg_k'], 'sim_mean': float(sim.mean()),
            'obs_max': d['stats']['max_k'], 'sim_max': float(sim.max()),
            'obs_min': d['stats']['min_k'], 'sim_min': float(sim.min()),
            'curve_rmse': float(np.sqrt(np.mean((sim48[m] - obs[m]) ** 2))),
            'n_curve': int(m.sum()),
        })
    return rows


def loss(p, dataset=train):
    # penalize missing ranges to keep params physical
    if p['k_soil'] < 0.01 or p['k_soil'] > 0.5 or p['h_sens'] < 0.5 or p['h_sens'] > 60:
        return 1e9
    if not (0.05 <= p['albedo'] <= 0.45 and 0 <= p['eps0'] <= 0.95 and 0 <= p['eps_dust'] <= 0.15):
        return 1e9
    if not (0.1 <= p['tau_air_h'] <= 6.0 and 150 <= p['tdeep0'] <= 240 and 0.01 <= p['tdeep_slope'] <= 0.5):
        return 1e9
    if not (0.1 <= p['tau0'] <= 1.2 and 0.0 <= p['tau_peak'] <= 3.0):
        return 1e9
    rows = evaluate(p, dataset)
    e_mean = np.mean([abs(r['sim_mean'] - r['obs_mean']) for r in rows])
    e_max = np.mean([abs(r['sim_max'] - r['obs_max']) for r in rows])
    e_min = np.mean([abs(r['sim_min'] - r['obs_min']) for r in rows])
    e_curve = np.mean([r['curve_rmse'] for r in rows])
    # bias penalty for curve
    e_bias = abs(np.mean([r['sim_mean'] - r['obs_mean'] for r in rows]))
    return e_curve + 0.6 * e_max + 0.6 * e_min + 0.3 * e_bias


def coord_descent(p, steps, rounds=4):
    best = loss(p)
    keys = list(p.keys())
    for r in range(rounds):
        for k in keys:
            for s in steps:
                for sign in (1, -1):
                    q = dict(p)
                    q[k] = p[k] + sign * s * (abs(p[k]) if abs(p[k]) > 1e-6 else 1.0) if k not in ('albedo', 'eps0', 'tau0') else p[k] + sign * s
                    # relative step for most scale params, absolute for albedo/eps0/tau0
                    if k in ('k_soil', 'h_sens', 'eps_dust', 'tau_peak', 'tau_air_h', 'tdeep0'):
                        q[k] = p[k] * (1 + sign * s)
                    l = loss(q)
                    if l < best:
                        best = l
                        p = q
        print('round', r, 'loss', round(best, 3), {k: round(v, 4) for k, v in p.items()})
    return p


if __name__ == '__main__':
    p = dict(albedo=0.22, k_soil=0.06, h_sens=12.0, eps0=0.72, eps_dust=0.04,
             tau_air_h=1.8, tdeep0=205.0, tdeep_slope=0.18, tau0=0.45, tau_peak=0.55)
    rows = evaluate(p, train)
    print('initial loss', round(loss(p), 2))
    for r in rows[:5]:
        print(r)
    best_p = coord_descent(p, [0.3, 0.15, 0.07, 0.03], rounds=3)
    print('BEST', {k: round(v, 5) for k, v in best_p.items()})
    for r in evaluate(best_p, data):
        print({k: (round(v, 2) if isinstance(v, float) else v) for k, v in r.items()})