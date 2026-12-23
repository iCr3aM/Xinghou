#!/usr/bin/env python3
"""Fetch a small seed catalog of representative exoplanets from NASA Exoplanet Archive TAP."""
from __future__ import annotations
import json, urllib.parse, urllib.request
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / 'data/processed/exoplanet_seed_catalog_v07.json'
NAMES = ['Kepler-22 b', 'TRAPPIST-1 e', 'Proxima Cen b', 'HD 189733 b', 'HD 209458 b', 'WASP-12 b', 'K2-18 b', '51 Peg b', 'Kepler-452 b', 'LHS 1140 b', 'Kepler-186 f', 'GJ 1214 b']
RSUN_IN_AU = 0.00465047


def main():
    proxy = 'http://127.0.0.1:7897'
    q = ("select pl_name,hostname,pl_rade,pl_bmasse,pl_orbper,pl_orbsmax,pl_eqt,st_teff,st_rad,"
         "discoverymethod,disc_year,sy_dist from pscomppars where pl_name in (" + ",".join("'" + n + "'" for n in NAMES) + ")")
    url = 'https://exoplanetarchive.ipac.caltech.edu/TAP/sync?' + urllib.parse.urlencode({'query': q, 'format': 'json'})
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({'http': proxy, 'https': proxy}))
    req = urllib.request.Request(url, headers={'User-Agent': 'xinghou-climate-demo/0.7'})
    with opener.open(req, timeout=60) as r:
        rows = json.loads(r.read().decode('utf-8'))
    by_name = {r['pl_name']: r for r in rows}
    out_rows = []
    for name in NAMES:
        r = by_name.get(name)
        if not r:
            print('MISSING', name)
            continue
        teff = r.get('st_teff'); rs = r.get('st_rad'); a = r.get('pl_orbsmax')
        teq_calc = None
        if teff and rs and a:
            # default Bond albedo 0.3; full redistribution; rs in Rsun, a in AU
            teq_calc = teff * ((rs * RSUN_IN_AU) / (2 * a)) ** 0.5 * ((1 - 0.3) ** 0.25)
        r['teq_calc_A030_K'] = round(teq_calc, 2) if teq_calc else None
        out_rows.append(r)
        print(name, 'st_teff=', teff, 'st_rad=', rs, 'a=', a, 'pl_eqt=', r.get('pl_eqt'), 'calc=', r['teq_calc_A030_K'])
    payload = {
        'schema_version': '1.0',
        'fetched_at_utc': datetime.now(timezone.utc).isoformat(),
        'source': 'NASA Exoplanet Archive, pscomppars table, TAP API',
        'source_url': 'https://exoplanetarchive.ipac.caltech.edu/TAP/sync',
        'query': q,
        'note': 'Seed catalog is a snapshot for offline user-add search. Teq_calc uses Bond albedo 0.3 and full redistribution; pl_eqt is archive value when present. Not a habitable/rocky judgment.',
        'count': len(out_rows),
        'planets': out_rows,
    }
    OUT.write_text(json.dumps(payload, ensure_ascii=False, indent=2), encoding='utf-8')
    print('Wrote', OUT, 'count=', len(out_rows))


if __name__ == '__main__':
    main()