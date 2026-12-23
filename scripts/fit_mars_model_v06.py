#!/usr/bin/env python3
"""Calibrate the compact Mars model to MEDA seasonal samples and run a holdout test.

Data: 17 sols from meda_seasonal_samples.json (raw ~1.7M rows total).
Sol 1439 is incomplete (20/48 half-hour bins; max 228.5 K) and is excluded from calibration,
then reported separately as a QC/robustness case.
"""
from __future__ import annotations
import json, math, statistics, sys
from pathlib import Path
import numpy as np

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / 'scripts'))
import climate_model_v06 as model

DATA = json.load(open(ROOT / 'data/processed/meda_hourly_curves.json', encoding='utf-8'))
VALID = [d for d in DATA if d['sol'] != 1439]
HOLDOUT_SOLS = {44, 479, 839, 1199}
TRAIN = [d for d in VALID if d['sol'] not in HOLDOUT_SOLS]
TEST = [d for d in VALID if d['sol'] in HOLDOUT_SOLS]
QC = [d for d in DATA if d['sol'] == 1439]

BOUNDS = {
    'albedo': (0.20, 0.50), 'k_soil': (0.015, 0.25), 'h_sens': (2.0, 40.0),
    'eps0': (0.20, 0.90), 'eps_dust': (0.0, 0.15), 'tau_air_h': (0.1, 4.0),
    'tdeep0': (150.0, 240.0), 'tdeep_slope': (0.0, 0.4), 'tau0': (0.1, 1.2), 'tau_peak': (0.0, 2.0),
}
STEP = {
    'albedo': 0.015, 'k_soil': 0.004, 'h_sens': 1.0, 'eps0': 0.025, 'eps_dust': 0.01,
    'tau_air_h': 0.08, 'tdeep0': 2.0, 'tdeep_slope': 0.015, 'tau0': 0.03, 'tau_peak': 0.06,
}
START = dict(albedo=0.44, k_soil=0.0371, h_sens=8.29, eps0=0.51, eps_dust=0.0716,
             tau_air_h=0.538, tdeep0=205.0, tdeep_slope=0.0519, tau0=0.42, tau_peak=0.085)


def evaluate_params(p: dict, dataset: list[dict], nstep: int = 144) -> list[dict]:
    rows = []
    for d in dataset:
        sim = model.simulate_mars(d['ls'], d['r_au'], params=p, nstep=nstep, spinup=7, nlayers=32)
        curve = np.array(sim['curve_k'])
        sim48 = curve.reshape(48, -1).mean(axis=1)
        obs = np.array([np.nan if x is None else x for x in d['curve']], dtype=float)
        mask = ~np.isnan(obs)
        rows.append({
            'sol': d['sol'], 'ls_deg': round(d['ls'], 1),
            'obs_mean_k': d['stats']['avg_k'], 'sim_mean_k': sim['t_mean_k'],
            'obs_max_k': d['stats']['max_k'], 'sim_max_k': sim['t_max_k'],
            'obs_min_k': d['stats']['min_k'], 'sim_min_k': sim['t_min_k'],
            'obs_range_k': d['stats']['diurnal_range_k'], 'sim_range_k': sim['diurnal_range_k'],
            'curve_rmse_k': round(float(np.sqrt(np.mean((sim48[mask] - obs[mask]) ** 2))), 2),
            'n_bins': int(mask.sum()), 'tau_used': sim['tau_used'],
        })
    return rows


def summarize(rows: list[dict]) -> dict:
    def mae(a, b):
        return statistics.fmean(abs(x - y) for x, y in zip(a, b))
    def rmse(a, b):
        return math.sqrt(statistics.fmean((x - y) ** 2 for x, y in zip(a, b)))
    obs_mean = [r['obs_mean_k'] for r in rows]; sim_mean = [r['sim_mean_k'] for r in rows]
    obs_max = [r['obs_max_k'] for r in rows]; sim_max = [r['sim_max_k'] for r in rows]
    obs_min = [r['obs_min_k'] for r in rows]; sim_min = [r['sim_min_k'] for r in rows]
    obs_rng = [r['obs_range_k'] for r in rows]; sim_rng = [r['sim_range_k'] for r in rows]
    return {
        'n_sols': len(rows),
        'mean_bias_k': round(statistics.fmean(s - o for s, o in zip(sim_mean, obs_mean)), 2),
        'mean_mae_k': round(mae(sim_mean, obs_mean), 2), 'mean_rmse_k': round(rmse(sim_mean, obs_mean), 2),
        'max_mae_k': round(mae(sim_max, obs_max), 2), 'max_rmse_k': round(rmse(sim_max, obs_max), 2),
        'min_mae_k': round(mae(sim_min, obs_min), 2), 'min_rmse_k': round(rmse(sim_min, obs_min), 2),
        'range_mae_k': round(mae(sim_rng, obs_rng), 2),
        'curve_rmse_mean_k': round(statistics.fmean(r['curve_rmse_k'] for r in rows), 2),
        'curve_rmse_worst_k': round(max(r['curve_rmse_k'] for r in rows), 2),
    }


def loss(p: dict, dataset: list[dict]) -> float:
    for k, (lo, hi) in BOUNDS.items():
        if not (lo <= p[k] <= hi):
            return 1e9
    rows = evaluate_params(p, dataset, nstep=144)
    s = summarize(rows)
    return (s['curve_rmse_mean_k'] + 0.55 * (s['max_mae_k'] + s['min_mae_k'])
            + 0.35 * s['mean_mae_k'] + 0.20 * abs(s['mean_bias_k']))


def fit(start: dict, dataset: list[dict], rounds: int = 5) -> tuple[dict, list[dict]]:
    p = dict(start)
    best = loss(p, dataset)
    hist = []
    for r in range(rounds):
        scale = 1.0 if r < 2 else (0.4 if r < 4 else 0.2)
        for k in p:
            step = STEP[k] * scale
            for sgn in (1, -1):
                q = dict(p)
                q[k] = min(BOUNDS[k][1], max(BOUNDS[k][0], p[k] + sgn * step))
                l = loss(q, dataset)
                if l < best - 1e-6:
                    best, p = l, q
        hist.append({'round': r + 1, 'loss': round(best, 3), 'params': {k: round(v, 5) for k, v in p.items()}})
        print('  round', r + 1, 'loss', round(best, 3))
    return p, hist


def main():
    print('Train sols:', [d['sol'] for d in TRAIN])
    print('Holdout sols:', [d['sol'] for d in TEST])
    print('Fitting full model (16 valid sols)...')
    full_p, full_hist = fit(START, VALID, rounds=5)
    print('Full params:', {k: round(v, 5) for k, v in full_p.items()})

    print('Fitting holdout model (12 train sols)...')
    hold_p, hold_hist = fit(START, TRAIN, rounds=5)

    full_rows = evaluate_params(full_p, DATA, nstep=288)
    train_rows = evaluate_params(hold_p, TRAIN, nstep=288)
    test_rows = evaluate_params(hold_p, TEST, nstep=288)
    qc_rows = evaluate_params(full_p, QC, nstep=288)

    report = {
        'schema_version': '1.0',
        'generated_at': '2026-12-21',
        'model': '1D surface energy balance + soil conduction + 2m air relaxation (compact Mars climate model)',
        'training_data': 'MEDA CAL_ATS 5-sensor mean, 17 seasonal sols (~1.7M rows); Sol 1439 excluded from fit due to incomplete sampling',
        'parameter_count': len(full_p),
        'params_note': 'albedo is effective column albedo (surface + dust scattering), not surface-only albedo; k_soil gives thermal inertia ~sqrt(k*1.2e6) SI',
        'full_fit_params': {k: round(v, 6) for k, v in full_p.items()},
        'full_fit_thermal_inertia_si': round(math.sqrt(full_p['k_soil'] * model.MARS_AREA_RHO_C), 1),
        'full_fit_metrics_all_valid': summarize([r for r in full_rows if r['sol'] != 1439]),
        'holdout_params_trained_on_12_sols': {k: round(v, 6) for k, v in hold_p.items()},
        'holdout_train_metrics': summarize(train_rows),
        'holdout_test_metrics': summarize(test_rows),
        'holdout_test_rows': test_rows,
        'full_fit_all_rows': full_rows,
        'qc_sol_1439': {'note': 'incomplete sampling; excluded from fit and scored separately', 'row': qc_rows[0]},
        'full_fit_history': full_hist,
    }
    outp = ROOT / 'data/processed/mars_model_params.json'
    outp.write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')
    print('\n=== Full-fit metrics (16 valid sols) ===')
    print(json.dumps(report['full_fit_metrics_all_valid'], ensure_ascii=False, indent=2))
    print('\n=== Holdout test metrics (4 unseen sols) ===')
    print(json.dumps(report['holdout_test_metrics'], ensure_ascii=False, indent=2))
    print('\n=== QC sol 1439 ===')
    print(json.dumps(qc_rows[0], ensure_ascii=False, indent=2))
    print('Wrote', outp)


if __name__ == '__main__':
    main()