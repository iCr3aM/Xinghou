#!/usr/bin/env python3
"""Fetch a live Open-Meteo sample for the 31 mainland provincial capitals + 3 optional cities.

Usage:
  python scripts/fetch_earth_forecast.py --proxy http://127.0.0.1:7897
Attribution: Weather data by Open-Meteo.com (CC BY 4.0), non-commercial free API.
"""
from __future__ import annotations
import argparse, json, ssl, urllib.parse, urllib.request
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CITY_FILE = ROOT / 'data/processed/earth_provincial_capitals.json'
OUT_FILE = ROOT / 'data/processed/earth_capitals_live_sample.json'
FORECAST_URL = 'https://api.open-meteo.com/v1/forecast'
AIR_URL = 'https://air-quality-api.open-meteo.com/v1/air-quality'


def get_json(url: str, proxy: str | None, timeout: int = 40):
    handlers = []
    if proxy:
        handlers.append(urllib.request.ProxyHandler({'http': proxy, 'https': proxy}))
    opener = urllib.request.build_opener(*handlers)
    req = urllib.request.Request(url, headers={'User-Agent': 'xinghou-climate-demo/0.6 (research; contact: local-demo)'})
    with opener.open(req, timeout=timeout) as r:
        return json.loads(r.read().decode('utf-8'))


def batched(seq, n):
    for i in range(0, len(seq), n):
        yield seq[i:i + n]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--proxy', default=None)
    ap.add_argument('--batch', type=int, default=8)
    args = ap.parse_args()

    meta = json.load(open(CITY_FILE, encoding='utf-8'))
    cities = meta['cities']
    results = {}
    for chunk in batched(cities, args.batch):
        lats = ','.join(f'{c["lat"]:.4f}' for c in chunk)
        lons = ','.join(f'{c["lon"]:.4f}' for c in chunk)
        params = {
            'latitude': lats, 'longitude': lons,
            'current': 'temperature_2m,relative_humidity_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m,wind_direction_10m,surface_pressure',
            'daily': 'temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max',
            'timezone': 'Asia/Shanghai', 'forecast_days': '3',
        }
        url = FORECAST_URL + '?' + urllib.parse.urlencode(params)
        data = get_json(url, args.proxy)
        items = data if isinstance(data, list) else [data]
        for c, item in zip(chunk, items):
            results[c['id']] = {
                'city': c,
                'forecast': {
                    'timezone': item.get('timezone'),
                    'utc_offset_seconds': item.get('utc_offset_seconds'),
                    'current': item.get('current'),
                    'current_units': item.get('current_units'),
                    'daily': item.get('daily'),
                    'daily_units': item.get('daily_units'),
                },
            }
        print('forecast batch ok:', [c['name_zh'] for c in chunk])

    # Optional air quality (CAMS) for the same points; keep separate from official CN AQI.
    for chunk in batched(cities, args.batch):
        lats = ','.join(f'{c["lat"]:.4f}' for c in chunk)
        lons = ','.join(f'{c["lon"]:.4f}' for c in chunk)
        params = {
            'latitude': lats, 'longitude': lons,
            'current': 'european_aqi,us_aqi,pm2_5,pm10,ozone,uv_index',
            'timezone': 'Asia/Shanghai',
        }
        url = AIR_URL + '?' + urllib.parse.urlencode(params)
        try:
            data = get_json(url, args.proxy)
        except Exception as e:
            print('air quality batch skipped:', e)
            continue
        items = data if isinstance(data, list) else [data]
        for c, item in zip(chunk, items):
            results[c['id']]['air_quality'] = item.get('current')
        print('air quality batch ok:', [c['name_zh'] for c in chunk])

    out = {
        'schema_version': '1.0',
        'generated_at_utc': datetime.now(timezone.utc).isoformat(),
        'provider': 'Open-Meteo (forecast + CAMS air quality)',
        'attribution': 'Weather data by Open-Meteo.com (CC BY 4.0). https://open-meteo.com/',
        'license_note': 'Free API is for non-commercial use <10,000 calls/day, 5,000/hour, 600/min; commercial distribution requires a paid plan or self-hosting.',
        'city_file': 'data/processed/earth_provincial_capitals.json',
        'city_count': len(results),
        'cities': results,
    }
    OUT_FILE.write_text(json.dumps(out, ensure_ascii=False, indent=2), encoding='utf-8')
    print('Wrote', OUT_FILE, 'cities=', len(results))


if __name__ == '__main__':
    main()