#!/usr/bin/env python3
"""Download one representative calibrated MEDA ATS sample from each PDS sol range.

Purpose: Perseverance MEDA calibrated ATS data are archived per-sol on the NASA PDS
Atmospheres Node. Downloading all ~1,861 sols is multi-GB, so this script samples
roughly the midpoint sol of every 90-120 sol archive range (plus existing Sol 1 and
Sol 1979 already fetched) to obtain a traceable seasonal set for model validation.

Notes
-----
* On this Windows workstation direct PDS throughput was measured at only ~6 KB/s,
  while the local Clash proxy gave ~100 KB/s. Downloads therefore use curl.exe and
  honour the MEDA_PROXY environment variable (default http://127.0.0.1:7897).
* Ranges are processed with a small thread pool; each CSV is kept as raw evidence
  and parsed in a single pass for the five ATS local-temperature sensors.

Outputs
-------
data/raw/live_api/meda_samples/sol_XXXX/WE__XXXX...CAL_ATS...P01.CSV (+ .xml)
data/processed/meda_seasonal_samples.json
"""
from __future__ import annotations

import csv
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import time
from concurrent.futures import ThreadPoolExecutor, as_completed
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BASE = "https://atmos.nmsu.edu/PDS/data/PDS4/Mars2020/mars2020_meda/data_calibrated_env/"
OUT = ROOT / "data" / "raw" / "live_api" / "meda_samples"
PROC = ROOT / "data" / "processed" / "meda_seasonal_samples.json"
UA = "Mozilla/5.0 (planet-weather research; contact: local)"
PROXY = os.environ.get("MEDA_PROXY", "http://127.0.0.1:7897").strip()
WORKERS = int(os.environ.get("MEDA_WORKERS", "4"))
CURL = shutil.which("curl.exe") or shutil.which("curl") or "curl"


def _curl_base() -> list[str]:
    cmd = [CURL, "-sS", "-L", "--connect-timeout", "20", "--retry", "2", "--retry-delay", "2", "-A", UA]
    if PROXY:
        cmd += ["-x", PROXY]
    return cmd


def fetch_bytes(url: str, timeout: int = 120, to_path: Path | None = None) -> bytes:
    """Fetch via curl (proxy-aware). If to_path is given, stream straight to disk."""
    last = ""
    for attempt in range(3):
        if to_path is not None:
            tmp = to_path.with_suffix(to_path.suffix + ".part")
            cmd = _curl_base() + ["--max-time", str(timeout), "-o", str(tmp), "-w", "%{http_code}", url]
            p = subprocess.run(cmd, capture_output=True, text=True)
            code = (p.stdout or "").strip()
            if p.returncode == 0 and code == "200" and tmp.exists() and tmp.stat().st_size > 0:
                tmp.replace(to_path)
                return b""
            last = f"curl rc={p.returncode} http={code} {p.stderr.strip()[:160]}"
            if tmp.exists():
                tmp.unlink()
        else:
            cmd = _curl_base() + ["--max-time", str(timeout), url]
            p = subprocess.run(cmd, capture_output=True)
            if p.returncode == 0 and p.stdout:
                return p.stdout
            last = f"curl rc={p.returncode} {p.stderr.decode('utf-8', 'ignore').strip()[:160]}"
        time.sleep(1.5 * (attempt + 1))
    raise RuntimeError(f"failed {url}: {last}")


def fetch_text(url: str, timeout: int = 60) -> str:
    return fetch_bytes(url, timeout=timeout).decode("utf-8", "ignore")


def sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def parse_ats(path: Path) -> dict:
    sensors = [f"ATS_LOCAL_TEMP{i}" for i in range(1, 6)]
    raw: list[tuple[str, list[float]]] = []
    first_ltst = last_ltst = None
    with path.open("r", encoding="utf-8", errors="ignore", newline="") as f:
        rd = csv.DictReader(f)
        for r in rd:
            try:
                vals = [float(r[s]) for s in sensors]
            except (KeyError, TypeError, ValueError):
                continue
            vals = [v for v in vals if 80.0 <= v <= 450.0]
            if len(vals) < 3:
                continue
            lt = (r.get("LTST") or "").strip()
            if lt:
                if first_ltst is None:
                    first_ltst = lt
                last_ltst = lt
            raw.append((lt, vals))
    if not raw:
        return {"rows": 0, "error": "no valid rows"}
    means = [sum(v) / len(v) for _, v in raw]
    lo = min(range(len(raw)), key=means.__getitem__)
    hi = max(range(len(raw)), key=means.__getitem__)
    per_sensor = {}
    for i, s in enumerate(sensors):
        vals = [v[i] for _, v in raw if i < len(v)]
        per_sensor[s] = {"min": round(min(vals), 2), "max": round(max(vals), 2), "avg": round(sum(vals) / len(vals), 2)}
    return {
        "rows": len(raw),
        "ltst_first": first_ltst,
        "ltst_last": last_ltst,
        "five_sensor_mean": {
            "min_k": round(means[lo], 2),
            "min_time_ltst": raw[lo][0],
            "max_k": round(means[hi], 2),
            "max_time_ltst": raw[hi][0],
            "avg_k": round(sum(means) / len(means), 2),
            "diurnal_range_k": round(means[hi] - means[lo], 2),
        },
        "per_sensor_k": per_sensor,
        "same_time_spread_k": round(max(max(v) - min(v) for _, v in raw), 2),
    }


def process_range(rng: str) -> dict | None:
    a, b = [int(x) for x in rng.split("_")[1:]]
    listing = fetch_text(BASE + rng + "/")
    sols = sorted(int(x) for x in re.findall(r'href="sol_(\d{4})/"', listing))
    if not sols:
        print(f"  [{rng}] no sols", flush=True)
        return None
    mid = (a + b) // 2
    for cand in sorted(sols, key=lambda s: (abs(s - mid), -s)):
        sd_url = BASE + f"{rng}/sol_{cand:04d}/"
        try:
            s_html = fetch_text(sd_url)
        except Exception as e:  # noqa: BLE001
            print(f"  [{rng}] listing fail sol {cand}: {e}", flush=True)
            continue
        csvs = sorted(set(re.findall(r'href="(WE__\d{4}__[^"]*CAL_ATS[^"]*\.CSV)"', s_html)))
        xmls = sorted(set(re.findall(r'href="(WE__\d{4}__[^"]*CAL_ATS[^"]*\.xml)"', s_html)))
        if not csvs:
            continue
        fname = csvs[0]
        xml_name = xmls[0] if xmls else None
        d = OUT / f"sol_{cand:04d}"
        d.mkdir(parents=True, exist_ok=True)
        csv_path = d / fname
        if not csv_path.exists() or csv_path.stat().st_size == 0:
            print(f"  [{rng}] downloading sol {cand} {fname} ...", flush=True)
            fetch_bytes(sd_url + fname, timeout=900, to_path=csv_path)
        xml_path = None
        if xml_name:
            xml_path = d / xml_name
            if not xml_path.exists() or xml_path.stat().st_size == 0:
                try:
                    fetch_bytes(sd_url + xml_name, timeout=120, to_path=xml_path)
                except Exception as e:  # noqa: BLE001
                    print(f"  [{rng}] xml fail sol {cand}: {e}", flush=True)
                    xml_path = None
        stats = parse_ats(csv_path)
        rec = {
            "range": rng,
            "sol": cand,
            "pds_sol_url": sd_url,
            "csv_filename": fname,
            "csv_url": sd_url + fname,
            "csv_bytes": csv_path.stat().st_size,
            "csv_sha256": sha256(csv_path),
            "xml_url": (sd_url + xml_name) if xml_name else None,
            "local_csv": str(csv_path.relative_to(ROOT)).replace("\\", "/"),
            "local_xml": str(xml_path.relative_to(ROOT)).replace("\\", "/") if xml_path and xml_path.exists() else None,
            **stats,
        }
        fm = stats.get("five_sensor_mean", {})
        print(f"  [{rng}] sol {cand} rows={stats.get('rows')} avg={fm.get('avg_k')} K min={fm.get('min_k')} max={fm.get('max_k')} range={fm.get('diurnal_range_k')}", flush=True)
        return rec
    print(f"  [{rng}] no ATS product in range", flush=True)
    return None


def main() -> int:
    OUT.mkdir(parents=True, exist_ok=True)
    top = fetch_text(BASE, timeout=90)
    ranges = sorted(set(re.findall(r'href="(sol_\d{4}_\d{4})/"', top)))
    print("ranges:", len(ranges), "workers:", WORKERS, "proxy:", PROXY or "(direct)", flush=True)
    records: list[dict] = []
    with ThreadPoolExecutor(max_workers=WORKERS) as ex:
        futs = {ex.submit(process_range, rng): rng for rng in ranges}
        for fut in as_completed(futs):
            try:
                rec = fut.result()
            except Exception as e:  # noqa: BLE001
                print(f"  [{futs[fut]}] ERROR: {e}", flush=True)
                continue
            if rec:
                records.append(rec)
    records.sort(key=lambda r: r["sol"])
    out = {
        "generated_at_utc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "source": "NASA PDS Atmospheres Node / Mars 2020 MEDA calibrated environment",
        "base_url": BASE,
        "sampling_method": "one sol nearest each archive range midpoint; midpoint skipped only if no CAL_ATS product exists",
        "range_count": len(ranges),
        "sample_count": len(records),
        "download_note": "fetched with curl through local proxy (direct PDS throughput ~6 KB/s, proxy ~100 KB/s on 2026-12-21)",
        "samples": records,
    }
    PROC.write_text(json.dumps(out, ensure_ascii=False, indent=2), encoding="utf-8")
    total_bytes = sum(r["csv_bytes"] for r in records)
    print(f"wrote {PROC} samples={len(records)} csv_bytes={total_bytes}", flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())