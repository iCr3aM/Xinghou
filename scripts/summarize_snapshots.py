#!/usr/bin/env python3
"""Create a machine-readable summary of the local snapshots captured for the plan."""
from __future__ import annotations

import csv
import datetime as dt
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RAW = ROOT / "data" / "raw"
OUT = ROOT / "data" / "processed"
SNAPSHOT_UTC = "2026-12-21T03:48:55Z"

sys.path.insert(0, str(ROOT / "scripts"))
from verify_mars24 import mars24, hms  # noqa: E402


def main() -> None:
    summary: dict = {
        "schema_version": "1.0",
        "snapshot_utc": SNAPSHOT_UTC,
        "snapshot_local": "2026-12-21T11:48:55+08:00",
        "notes": [
            "这是方案阶段的本地校对快照，用来证明数据源可获取、字段可解析；不是 App 运行时的生产缓存。",
            "API 返回的最新记录时间不一定等于快照时间，必须单独展示 data_time 与 fetched_at。",
        ],
    }

    # --- Mars Science Laboratory / Curiosity REMS ---
    msl = json.loads((RAW / "live_api/msl_weather.json").read_text(encoding="utf-8"))
    sols = msl["soles"]
    latest = sols[0]
    summary["msl_rems"] = {
        "source_url": "https://mars.nasa.gov/rss/api/?feed=weather&category=msl&feedtype=json&ver=1.0",
        "local_file": "data/raw/live_api/msl_weather.json",
        "record_count": len(sols),
        "newest_record": {
            "sol": latest.get("sol"), "terrestrial_date": latest.get("terrestrial_date"),
            "ls_deg": latest.get("ls"), "season": latest.get("season"),
            "min_temp_c": latest.get("min_temp"), "max_temp_c": latest.get("max_temp"),
            "pressure_pa": latest.get("pressure"), "pressure_trend": latest.get("pressure_string"),
            "atmo_opacity": latest.get("atmo_opacity"), "sunrise": latest.get("sunrise"),
            "sunset": latest.get("sunset"), "uv_index": latest.get("local_uv_irradiance_index"),
            "min_ground_temp_c": latest.get("min_gts_temp"), "max_ground_temp_c": latest.get("max_gts_temp"),
        },
        "oldest_record": {"sol": sols[-1].get("sol"), "terrestrial_date": sols[-1].get("terrestrial_date")},
        "finding": "Curiosity/Gale 的 REMS 数据可用且字段完整；但本快照最新仅到 2026-08-25（Sol 4995），相对抓取日滞后约 4 个月，UI 必须显示 record date。",
    }

    # --- InSight (archived, API empty) ---
    insight = json.loads((RAW / "live_api/insight_weather.json").read_text(encoding="utf-8"))
    summary["insight_weather"] = {
        "source_url": "https://mars.nasa.gov/rss/api/?feed=weather&category=insight&feedtype=json&ver=1.0",
        "local_file": "data/raw/live_api/insight_weather.json",
        "sol_keys": insight.get("sol_keys", []),
        "finding": "API 返回 0 个 sol；InSight 任务已于 2022-12 结束。Elysium Planitia 当前只显示 MCD 气候估算或归档数据，不显示‘实时实测’。",
    }

    # --- Mars 2020 / Perseverance MEDA index ---
    meda_path = RAW / "live_api/mars2020_meda_ats_del13.csv"
    with meda_path.open(encoding="utf-8-sig", errors="ignore", newline="") as f:
        rows = list(csv.DictReader(f))
    summary["meda_ats_index"] = {
        "source_url": "https://atmos.nmsu.edu/data_and_services/atmospheres_data/PERSEVERANCE/logs/MARS22_MEDA_ATS_CAlibrated_Del13.csv",
        "local_file": "data/raw/live_api/mars2020_meda_ats_del13.csv",
        "product": "Mars 2020 MEDA Air Temperature Sensor Calibrated Data — product index (Del 13)",
        "rows": len(rows),
        "sol_range": [int(rows[0]["start_sol_number"]), int(rows[-1]["stop_sol_number"])],
        "first_midpoint_utc": rows[0]["Midpoint"], "last_midpoint_utc": rows[-1]["Midpoint"],
        "note": "该 CSV 是 PDS 产品索引（每个文件对应一个 sol/一段观测），不是逐秒温度序列；生产管线需再下载对应 PDS 数据文件。",
    }

    # --- Mars 2020 / Perseverance MEDA calibrated samples (downloaded 2026-12-21) ---
    def meda_ats_stats(folder: str, filename: str) -> dict:
        path = RAW / "live_api" / folder / filename
        with path.open(encoding="utf-8-sig", errors="ignore", newline="") as f:
            rows = list(csv.DictReader(f))
        sensors: dict[str, dict] = {}
        for i in range(1, 6):
            col = f"ATS_LOCAL_TEMP{i}"
            vals = [float(r[col]) for r in rows if r[col] not in ("", "NaN", "nan")]
            sensors[col] = {
                "min_k": round(min(vals), 2), "max_k": round(max(vals), 2),
                "mean_k": round(sum(vals) / len(vals), 2),
            }
        means = [sum(float(r[f"ATS_LOCAL_TEMP{i}"]) for i in range(1, 6)) / 5 for r in rows]
        i_min = min(range(len(means)), key=means.__getitem__)
        i_max = max(range(len(means)), key=means.__getitem__)
        mean_avg = sum(means) / len(means)
        return {
            "local_file": f"data/raw/live_api/{folder}/{filename}",
            "rows": len(rows),
            "ltst_first": rows[0]["LTST"], "ltst_last": rows[-1]["LTST"],
            "sensors": sensors,
            "five_sensor_mean": {
                "min_k": round(min(means), 2), "min_ltst": rows[i_min]["LTST"], "min_c": round(min(means) - 273.15, 2),
                "max_k": round(max(means), 2), "max_ltst": rows[i_max]["LTST"], "max_c": round(max(means) - 273.15, 2),
                "mean_k": round(mean_avg, 2), "mean_c": round(mean_avg - 273.15, 2),
                "daily_range_k": round(max(means) - min(means), 2),
            },
            "note": "ATS_LOCAL_TEMP1..5 为 5 个局地空气温度传感器；五传感器均值是本方案为校验做的聚合，生产应优先采用经质控的气温产品并保留离散度。",
        }

    sol_dirs_html = (RAW / "live_api/meda_bundle_sol_dirs_20261221.html").read_text(errors="ignore")
    latest_dirs_html = (RAW / "live_api/meda_sol1860_1979_listing_20261221.html").read_text(errors="ignore")
    import re
    sol_ranges = re.findall(r'href="(sol_\d+_\d+)/"', sol_dirs_html)
    latest_sol_dirs = re.findall(r'href="(sol_\d+)/"', latest_dirs_html)
    summary["meda_calibrated_env"] = {
        "source_url": "https://atmos.nmsu.edu/PDS/data/PDS4/Mars2020/mars2020_meda/data_calibrated_env/",
        "directory_listing_files": [
            "data/raw/live_api/meda_bundle_sol_dirs_20261221.html",
            "data/raw/live_api/meda_sol1860_1979_listing_20261221.html",
        ],
        "sol_range_directories": len(sol_ranges),
        "first_range": sol_ranges[0] if sol_ranges else None,
        "last_range": sol_ranges[-1] if sol_ranges else None,
        "latest_sol_in_bundle": latest_sol_dirs[-1] if latest_sol_dirs else None,
        "bundle_last_modified": "2026-12-08 (per PDS directory index)",
        "sol_0001_ats": meda_ats_stats("meda_sol0001", "WE__0001___________CAL_ATS_________________P01.CSV"),
        "sol_1979_ats": meda_ats_stats("meda_sol1979", "WE__1979___________CAL_ATS_________________P01.CSV"),
        "finding": "PDS 校准环境数据可直接按 sol 目录取 CSV；Sol 1979 是当前最新完整索尔样本（50,331 行），可直接作为 Jezero 昼夜曲线基线。",
    }

    # --- v0.3: MEDA seasonal samples (17 archive ranges, midpoint sol) ---
    seasonal_path = OUT / "meda_seasonal_samples.json"
    if seasonal_path.exists():
        seasonal = json.loads(seasonal_path.read_text(encoding="utf-8"))
        samples = seasonal.get("samples", [])
        summary["meda_seasonal_samples"] = {
            "local_file": "data/processed/meda_seasonal_samples.json",
            "source_url": seasonal.get("base_url"),
            "sampling_method": seasonal.get("sampling_method"),
            "range_count": seasonal.get("range_count"),
            "sample_count": seasonal.get("sample_count"),
            "sols": [s.get("sol") for s in samples],
            "columns": ["sol", "rows", "avg_k", "min_k", "max_k", "diurnal_range_k"],
            "table": [
                {
                    "sol": s.get("sol"),
                    "rows": (s.get("five_sensor_mean") or {}).get("rows") or s.get("rows"),
                    "avg_k": (s.get("five_sensor_mean") or {}).get("avg_k"),
                    "min_k": (s.get("five_sensor_mean") or {}).get("min_k"),
                    "max_k": (s.get("five_sensor_mean") or {}).get("max_k"),
                    "diurnal_range_k": (s.get("five_sensor_mean") or {}).get("diurnal_range_k"),
                }
                for s in samples
            ],
            "total_csv_bytes": sum(s.get("csv_bytes", 0) for s in samples),
            "finding": "17 个 PDS 档案分段各取中点代表 sol 的全 sol ATS 五传感器均值，可与 Sol 1/1979 合并成 18 个跨季节校验点；数值为局地传感器均值，不是官方 2 m 气温产品。",
        }
    else:
        summary["meda_seasonal_samples"] = {"local_file": "data/processed/meda_seasonal_samples.json", "status": "missing"}

    # --- v0.3: MCD v6.2 web interface + v6.1 manual (notes captured, raw grid still missing) ---
    for name, fname, note in [
        ("mcd_v62_web_interface", "mcd_python_v62_web_interface_notes.md", "web_fetch 实测官方 Web Interface 在线，标题 Mars Climate Database v6.2: The Web Interface；已摘录变量/时间空间坐标/11 个航天器预设/情景/绘图选项；未提交表单、未取得格点"),
        ("mcd_v61_user_manual_excerpt", "mcd_user_manual_v61_excerpt.md", "v6.1 手册前段：5.625°×3.75° 网格、地表至约 300 km、每日 12 次×12 火星月=144 典型时刻、20 情景、dust storm τ=5 仅 Ls 180–360°、完整约 45 GB、MY24–MY35、NetCDF+Fortran/C/Python/IDL/Matlab 接口"),
    ]:
        p = RAW / "docs" / fname
        summary.setdefault("mcd_web_v62", {})[name] = {
            "local_file": f"data/raw/docs/{fname}",
            "exists": p.exists(),
            "bytes": p.stat().st_size if p.exists() else 0,
            "note": note,
        }

    # --- China NMC (CMA) weather alarm snapshot ---
    nmc = json.loads((RAW / "live_api/nmc_alarm_snapshot.json").read_text(encoding="utf-8"))
    nmc_data = nmc.get("data", {})
    nmc_page = nmc_data.get("page", {})
    summary["nmc_china_alerts"] = {
        "source_url": "https://www.nmc.cn/rest/findAlarm?pageNo=1&pageSize=20",
        "local_file": "data/raw/live_api/nmc_alarm_snapshot.json",
        "code": nmc.get("code"), "message": nmc.get("msg"),
        "page_no": nmc_page.get("pageNo"), "page_size": nmc_page.get("pageSize"),
        "total_page": nmc_page.get("totalPage"), "total_count": nmc_page.get("count"),
        "returned_items": len(nmc_page.get("list", [])),
        "top_items": nmc_page.get("list", [])[:3],
        "highest_level_alarms": nmc_data.get("provinceAlarms", []),
        "level_stat": nmc_data.get("stat"),
        "finding": "中国气象局 NMC 预警接口返回结构化 JSON（标题/发布时间/详情 URL/等级图标），可用作地球官方预警源候选；上线前需确认使用条款、频率与缓存策略，并保留原文链接。",
    }

    # --- Diviner GCP ---
    inv = (RAW / "diviner_gcp/collection_data_derived_gcp_inventory.csv").read_text(errors="ignore").splitlines()
    summary["diviner_gcp"] = {
        "source_url": "https://pds-geosciences.wustl.edu/lro/urn-nasa-pds-lro_diviner_derived1/data_derived_gcp/",
        "local_files": [
            "data/raw/diviner_gcp/collection_data_derived_gcp_inventory.csv",
            "data/raw/diviner_gcp/global_cumul_avg_cyl_00n10n_002.lbl",
            "data/raw/diviner_gcp/global_cumul_avg_cyl_00n10n_002_head250k.bin",
        ],
        "products_listed": len(inv),
        "coverage": "2009-07-05 至 2015-04-01；0.5°×0.5°，24 小时当地太阳时每 15 分钟一档（每 10° 纬度带一个 TAB，18 个文件）",
        "sample_row": {"clon": -179.75, "clat": 0.25, "ltim": 1.38, "tbol_k": 101.2984},
        "size_note": "每个纬度带 TAB 约 156 MB，18 个约 2.8 GB；App 只需压缩后的 tbol 查找表：保留 0.5°×0.25h 并量化预计 5–20 MB，降到 1°×1h 约 3 MB。",
    }

    # --- SWPC ---
    alerts = json.loads((RAW / "live_api/swpc_alerts.json").read_text(encoding="utf-8"))
    scales = json.loads((RAW / "live_api/swpc_scales.json").read_text(encoding="utf-8"))
    xray = json.loads((RAW / "live_api/swpc_xray_1day.json").read_text(encoding="utf-8"))
    summary["noaa_swpc"] = {
        "alerts_url": "https://services.swpc.noaa.gov/products/alerts.json",
        "scales_url": "https://services.swpc.noaa.gov/products/noaa-scales.json",
        "xray_url": "https://services.swpc.noaa.gov/json/goes/primary/xrays-1-day.json",
        "alerts_count": len(alerts),
        "latest_alert": {"issue_datetime": alerts[0]["issue_datetime"], "product_id": alerts[0]["product_id"], "first_lines": alerts[0]["message"].splitlines()[:4]},
        "scales_today": scales.get("0"), "scales_tomorrow": scales.get("1"),
        "xray_latest": xray[-1],
        "finding": "空间天气告警与 R/S/G 等级可实时获取；短信/推送端可用于全行星‘太阳活动’提示，但不能等同局地天气预警。",
    }

    # --- Open-Meteo Earth samples ---
    fc = json.loads((RAW / "earth_openmeteo/shenzhen_forecast.json").read_text(encoding="utf-8"))
    aq = json.loads((RAW / "earth_openmeteo/shenzhen_air_quality.json").read_text(encoding="utf-8"))
    summary["open_meteo_earth"] = {
        "forecast_url": "https://api.open-meteo.com/v1/forecast",
        "air_quality_url": "https://air-quality-api.open-meteo.com/v1/air-quality",
        "sample_location": "深圳（22.5431N, 114.0579E）",
        "forecast_current": fc.get("current"),
        "air_quality_current": aq.get("current"),
        "licensing_note": "Open-Meteo 免费非商业 API 限 <10,000 次/日；商业发布需购买商业许可并保留 CAMS/Open-Meteo 署名。",
    }

    # --- Mars24 audit ---
    dt_utc = dt.datetime(2026, 12, 21, 3, 48, 55, tzinfo=dt.timezone.utc)
    gale = mars24(dt_utc, -5.3672, 137.811, 69.184)
    summary["mars24_audit"] = {
        "algorithm_url": "https://www.giss.nasa.gov/tools/mars24/help/algorithm.html",
        "benchmark_1": "2000-01-06T00:00:00Z → MST 23:59:39, Ls 277.1876°, EOT -5.1877°, zenith 154.2618°（已通过脚本断言）",
        "benchmark_2": "Spirit 目标 2004-01-03T13:46:31Z → LTST 00:00:00.7, azimuth 179.994°（已通过脚本断言）",
        "gale_snapshot": {
            "utc": SNAPSHOT_UTC, "lat": -5.3672, "lon_east": 137.811,
            "ls_deg": round(gale["Ls_deg"], 4), "mst": hms(gale["MST_h"]),
            "lmst": hms(gale["LMST_h"]), "ltst": hms(gale["LTST_h"]),
            "subsolar_lat_deg": round(gale["declination_deg"], 4),
            "sun_earth_distance_au": round(gale["r_AU"], 4),
            "solar_zenith_deg": round(gale["zenith_deg"], 3),
            "is_daytime": gale["zenith_deg"] < 90.0,
        },
        "verification_script": "scripts/verify_mars24.py",
    }

    (OUT / "live_snapshot_summary.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
    print("wrote", OUT / "live_snapshot_summary.json")


if __name__ == "__main__":
    main()