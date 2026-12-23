#!/usr/bin/env python3
"""Fetch live Open-Meteo sample for the 72 v0.7 Earth reference points."""
from __future__ import annotations
import argparse, json, time, urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor, as_completed
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
POINT_FILE = ROOT / 'data/processed/earth_reference_points_v07.json'
OUT_FILE = ROOT / 'data/processed/earth_reference_live_sample_v07.json'
FORECAST_URL = 'https://api.open-meteo.com/v1/forecast'
AIR_URL = 'https://air-quality-api.open-meteo.com/v1/air-quality'


def get_json(url: str, proxy: str | None, timeout: int = 40):
    handlers = []
    if proxy:
        handlers.append(urllib.request.ProxyHandler({'http': proxy, 'https': proxy}))
    opener = urllib.request.build_opener(*handlers)
    req = urllib.request.Request(url, headers={'User-Agent': 'xinghou-climate-demo/0.7 (research; contact: local-demo)'})
    last = None
    for attempt in range(3):
        try:
            with opener.open(req, timeout=timeout) as r:
                return json.loads(r.read().decode('utf-8'))
        except Exception as e:
            last = e
            time.sleep(0.8 * (attempt + 1))
    raise last


def fetch_one(p, proxy):
    params = {
        'latitude': f'{p["lat"]:.4f}', 'longitude': f'{p["lon"]:.4f}',
        'elevation': str(p['elevation_m']),
        'current': 'temperature_2m,relative_humidity_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m,wind_direction_10m,surface_pressure',
        'daily': 'temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max',
        'timezone': 'auto', 'forecast_days': '3',
    }
    url = FORECAST_URL + '?' + urllib.parse.urlencode(params)
    d = get_json(url, proxy)
    out = {
        'point': p,
        'forecast': {
            'timezone': d.get('timezone'),
            'utc_offset_seconds': d.get('utc_offset_seconds'),
            'elevation': d.get('elevation'),
            'current': d.get('current'),
            'current_units': d.get('current_units'),
            'daily': d.get('daily'),
            'daily_units': d.get('daily_units'),
        },
    }
    if p['surface_type'] == 'ocean':
        # sea-level atmosphere only; deep values are reference not API
        out['deep_reference'] = p.get('deep_reference')
    # Air quality at the point (CAMS); may be unavailable over poles/oceans
    try:
        aq_params = {
            'latitude': f'{p["lat"]:.4f}', 'longitude': f'{p["lon"]:.4f}',
            'current': 'european_aqi,us_aqi,pm2_5,pm10,ozone,uv_index', 'timezone': 'auto',
        }
        aq = get_json(AIR_URL + '?' + urllib.parse.urlencode(aq_params), proxy, timeout=25)
        out['air_quality'] = aq.get('current')
    except Exception as e:
        out['air_quality_error'] = str(e)
    return p['id'], out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--proxy', default=None)
    ap.add_argument('--workers', type=int, default=6)
    args = ap.parse_args()
    meta = json.load(open(POINT_FILE, encoding='utf-8'))
    points = meta['points']
    results = {}
    errors = {}
    with ThreadPoolExecutor(max_workers=args.workers) as ex:
        futs = {ex.submit(fetch_one, p, args.proxy): p for p in points}
        for fut in as_completed(futs):
            p = futs[fut]
            try:
                pid, res = fut.result()
                results[pid] = res
            except Exception as e:
                errors[p['id']] = str(e)
                print('FAIL', p['id'], p['name_zh'], repr(e))
    out = {
        'schema_version': '1.0',
        'generated_at_utc': datetime.now(timezone.utc).isoformat(),
        'provider': 'Open-Meteo (forecast + CAMS air quality)',
        'attribution': 'Weather data by Open-Meteo.com (CC BY 4.0). https://open-meteo.com/',
        'license_note': 'Free API is for non-commercial use; commercial distribution requires a paid plan or self-hosting.',
        'point_file': 'data/processed/earth_reference_points_v07.json',
        'point_count': len(points),
        'success_count': len(results),
        'error_count': len(errors),
        'errors': errors,
        'points': results,
    }
    OUT_FILE.write_text(json.dumps(out, ensure_ascii=False, indent=2), encoding='utf-8')
    print('Wrote', OUT_FILE, 'success=', len(results), 'errors=', len(errors))
    if results:
        for pid in ['guangzhou', 'everest', 'mariana_trench', 'south_pole', 'north_pole', 'yakutsk', 'manaus', 'reykjavik']:
            if pid in results:
                cur = results[pid]['forecast'].get('current') or {}
                print(pid, 't=', cur.get('temperature_2m'), 'p=', cur.get('surface_pressure'), 'tz=', results[pid]['forecast'].get('timezone'), 'aq=', bool(results[pid].get('air_quality')))


if __name__ == '__main__':
    main()