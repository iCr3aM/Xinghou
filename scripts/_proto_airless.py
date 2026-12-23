#!/usr/bin/env python3
"""Prototype airless-body 1D thermal model (Moon/Mercury)."""
import math
import numpy as np

SIGMA = 5.670374419e-8
S0 = 1361.0


def solve(solar_fn, period_s, p, nstep, cycles=3, depth=1.5, nlayers=50):
    dt = period_s / nstep
    dz = depth / nlayers
    rho_c = p.get('rho_c', 1.1e6)
    k = p['inertia'] ** 2 / rho_c
    alpha = k / rho_c
    nsub = max(1, int(math.ceil(alpha * dt / dz ** 2 / 0.4)))
    dts = dt / nsub
    eps = p.get('emissivity', 0.95)
    A = p['albedo']
    T = np.full(nlayers, p.get('t_init', 200.0))
    Ts = p.get('t_init', 200.0)
    n = nstep
    out = np.zeros(n)
    cond = k / (dz / 2.0)
    for step in range(n * cycles):
        i = step % n
        f_solar = (1 - A) * solar_fn(i / n * period_s)
        for _ in range(3):
            F = f_solar - eps * SIGMA * Ts ** 4 - cond * (Ts - T[0])
            dF = -4 * eps * SIGMA * Ts ** 3 - cond
            Ts -= F / dF
            Ts = max(20.0, min(900.0, Ts))
        for _ in range(nsub):
            G = cond * (Ts - T[0])
            newT = T.copy()
            newT[0] = T[0] + dts * (G + k * (T[1] - T[0]) / dz) / (rho_c * dz)
            newT[1:-1] = T[1:-1] + dts * alpha * (T[2:] - 2 * T[1:-1] + T[:-2]) / (dz ** 2)
            newT[-1] = newT[-2]
            T = newT
        if step >= n * (cycles - 1):
            out[i] = Ts
    return out


def moon():
    Tday = 29.5306 * 86400.0
    lat = 0.0
    def solar(t):
        # noon at t = 0.5*T
        ha = 2 * math.pi * (t / Tday - 0.5)
        cz = max(0.0, math.cos(math.radians(lat)) * math.cos(ha))
        return S0 * cz
    for inertia in (45, 55, 65):
        out = solve(solar, Tday, {'albedo': 0.12, 'inertia': inertia, 'rho_c': 1.1e6}, 1440, cycles=2)
        print('Moon I=', inertia, 'max/min/mean', round(out.max(), 1), round(out.min(), 1), round(out.mean(), 1))


def mercury():
    # time in Mercury orbits (88 d), two orbits = 176 d solar day
    period = 87.969 * 86400.0
    e = 0.20563
    a_au = 0.387098
    def solar_factory(lon_deg):
        lam = math.radians(lon_deg)
        def solar(t):
            M = 2 * math.pi * t / period
            # solve Kepler E - e sinE = M
            E = M
            for _ in range(8):
                E = E - (E - e * math.sin(E) - M) / (1 - e * math.cos(E))
            nu = 2 * math.atan2(math.sqrt(1 + e) * math.sin(E / 2), math.sqrt(1 - e) * math.cos(E / 2))
            r = a_au * (1 - e * e) / (1 + e * math.cos(nu))
            theta = 1.5 * M
            H = lam + theta - nu
            cz = max(0.0, math.cos(H))
            return S0 / (r * r) * cz
        return solar
    for lon in (0, 90, 180):
        for inertia in (30, 45):
            out = solve(solar_factory(lon), period, {'albedo': 0.1, 'inertia': inertia, 'rho_c': 1.0e6}, 1200, cycles=3)
            print('Merc lon', lon, 'I=', inertia, 'max/min/mean', round(out.max(), 1), round(out.min(), 1), round(out.mean(), 1))


if __name__ == '__main__':
    moon()
    mercury()