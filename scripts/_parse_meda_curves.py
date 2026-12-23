#!/usr/bin/env python3
"""Parse MEDA seasonal CSVs into 30-min local-time curves (analysis helper)."""
import csv, json, math, sys
from collections import defaultdict
from datetime import datetime, timezone, timedelta
import numpy as np

sys.path.insert(0, 'scripts')
from verify_mars24 import mars24

meta = json.load(open('data/processed/meda_seasonal_samples.json', encoding='utf-8'))
sols = []
for s in meta['samples']:
    sol = s['sol']
    p = s['local_csv'].replace('\\', '/')
    bins = defaultdict(list)
    with open(p, newline='', encoding='utf-8', errors='ignore') as f:
        r = csv.reader(f)
        next(r)
        for row in r:
            if len(row) < 8:
                continue
            lt = row[2].strip()
            if ' ' not in lt:
                continue
            hms = lt.split()[1]
            try:
                hh, mm, ss = hms.split(':')
                t = (int(hh) + int(mm) / 60 + float(ss) / 3600) % 24
            except Exception:
                continue
            vals = []
            for v in row[3:8]:
                try:
                    x = float(v)
                    if 100 < x < 400:
                        vals.append(x)
                except Exception:
                    pass
            if len(vals) >= 3:
                bins[int(t * 2) % 48].append(float(np.mean(vals)))
    curve = [float(np.mean(bins[b])) if b in bins else None for b in range(48)]
    dt = datetime(2021, 2, 18, 20, 55, tzinfo=timezone.utc) + timedelta(days=sol * 1.02749125)
    m = mars24(dt, 18.44, 77.45)
    sols.append({
        'sol': sol,
        'ls': round(m['Ls_deg'], 2),
        'r_au': round(m['r_AU'], 4),
        'curve': curve,
        'stats': s['five_sensor_mean'],
    })
    print(sol, round(m['Ls_deg'], 1), s['five_sensor_mean']['avg_k'], len([x for x in curve if x]))
json.dump(sols, open('data/processed/meda_hourly_curves.json', 'w', encoding='utf-8'), ensure_ascii=False)