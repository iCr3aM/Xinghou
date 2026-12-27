#!/usr/bin/env python3
"""Write data/sources_manifest.csv from the curated source registry.

Checks every referenced local file exists and records size + SHA-256.
"""
from __future__ import annotations

import csv
import hashlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ACCESSED = "2026-12-21"
NA = "https://nssdc.gsfc.nasa.gov/planetary/factsheet"

ROWS = [
    # id, title, publisher, category, url, local_path (relative), capture_status, notes
    ("nasa_factsheet_index", "Planetary Fact Sheets (index)", "NASA NSSDC", "reference", f"{NA}/", "data/raw/nasa_factsheets/index.html", "captured", "太阳系天体基准参数主表"),
    *[(f"nasa_factsheet_{p}", f"{t} Fact Sheet", "NASA NSSDC", "reference", f"{NA}/{p}fact.html", f"data/raw/nasa_factsheets/{p}fact.html", "captured", f"{t} 参数原始页") for p, t in [
        ("mercury", "Mercury"), ("venus", "Venus"), ("earth", "Earth"), ("moon", "Moon"), ("mars", "Mars"),
        ("jupiter", "Jupiter"), ("saturn", "Saturn"), ("uranus", "Uranus"), ("neptune", "Neptune"), ("pluto", "Pluto")]],
    ("nasa_science_mercury", "Mercury: Facts", "NASA Science", "reference", "https://science.nasa.gov/mercury/facts/", "", "fetched_online", "白昼 430°C / 夜间 -180°C；太阳日 176 地球日"),
    ("nasa_venus_lithograph", "Venus Lithograph", "NASA", "reference", "https://www.nasa.gov/wp-content/uploads/2009/12/Venus_Lithograph.pdf", "", "fetched_online", "金星硫酸云、超旋转、表面 >470°C 等"),
    ("venus_clouds_review", "Clouds and Hazes of Venus (Space Science Reviews)", "Springer / ESA", "paper", "https://doi.org/10.1007/s11214-018-0552-z", "", "cited", "云层 48–70 km，上层 57–70 km，硫酸化学"),
    ("akatsuki_venus_nightside_2019", "First global map of Venus nightside surface temperature (Scientific Reports 9:1137)", "Nature Portfolio", "paper", "https://www.nature.com/articles/s41598-018-38117-x", "data/raw/papers/nature_s41598_018_38117_x.html", "captured", "Akatsuki 夜间反演约 698 K；直减率约 7.6 K/km；高原更冷；全文 HTML 已落盘"),
    ("mars24_algorithm", "Mars24 Algorithm and Worked Examples", "NASA GISS", "algorithm", "https://www.giss.nasa.gov/tools/mars24/help/algorithm.html", "", "verified_by_script", "原始页面在抓取时 TLS 连接不稳定；方程由 scripts/verify_mars24.py 按网页公式复现并通过两组官方算例"),
    ("mcd_epsc2026", "The Mars Climate Database version 6.2 (EPSC 2026 abstract)", "LMD / Copernicus", "model", "https://meetingorganizer.copernicus.org/EPSC2026/EPSC2026-776.html", "data/raw/docs/mcd_epsc2026.html", "captured", "MCD v6.2 已描述并验证，2026 年中发布；v0.3 已实测 v6.2 Web Interface 在线（见 mcd_python_v62_web_interface），但原始格点/许可全文仍待补"),
    ("msl_rems_api", "Mars Science Laboratory (Curiosity REMS) Weather API", "NASA/JPL", "live_api", "https://mars.nasa.gov/rss/api/?feed=weather&category=msl&feedtype=json&ver=1.0", "data/raw/live_api/msl_weather.json", "captured", "4,745 个 sol；最新快照 Sol 4995 (2026-08-25)，字段完整但滞后约 4 个月"),
    ("insight_weather_api", "InSight Mars Weather API", "NASA/JPL", "live_api", "https://mars.nasa.gov/rss/api/?feed=weather&category=insight&feedtype=json&ver=1.0", "data/raw/live_api/insight_weather.json", "captured_empty", "任务 2022-12 结束，sol_keys 为空；仅作归档说明"),
    ("mars2020_meda_pds", "Mars 2020 MEDA ATS Calibrated Data — product index (Del 13)", "NASA PDS Atmospheres Node / CAB", "live_api", "https://atmos.nmsu.edu/data_and_services/atmospheres_data/PERSEVERANCE/logs/MARS22_MEDA_ATS_CAlibrated_Del13.csv", "data/raw/live_api/mars2020_meda_ats_del13.csv", "captured", "1,413 条产品索引，Sol 1–1499；生产需再拉取对应 PDS 测量文件"),
    ("meda_munguira_2024", "One Martian Year of Near-Surface Temperatures at Jezero From MEDA Measurements", "JGR Planets / AGU", "paper", "https://agupubs.onlinelibrary.wiley.com/doi/full/10.1029/2024JE008385", "", "cited", "Jezero MY36 日均：地表 210–232 K，1.45 m 209–225 K；MCD 日均大致吻合"),
    ("diviner_williams_2017", "The global surface temperatures of the Moon as measured by Diviner (Icarus 283)", "UCLA / Elsevier", "paper", "https://luna1.diviner.ucla.edu/~dap/pubs/084.pdf", "data/raw/docs/diviner_williams_2017.pdf", "captured", "赤道正午 387–397 K，黎明前约 95 K；晨昏不对称约 30 K"),
    ("diviner_gcp_pds", "LRO Diviner Global Cumulative Product (GCP) data directory", "NASA PDS Geosciences Node", "dataset", "https://pds-geosciences.wustl.edu/lro/urn-nasa-pds-lro_diviner_derived1/data_derived_gcp/", "data/raw/diviner_gcp/collection_data_derived_gcp_inventory.csv; data/raw/diviner_gcp/global_cumul_avg_cyl_00n10n_002.lbl; data/raw/diviner_gcp/global_cumul_avg_cyl_00n10n_002_head250k.bin", "captured_sample", "18 个 .tab 每个精确 156,211,313 bytes（约 2.81 GB），0.5°×0.5°×0.25h；本机直连实测 280 s 仅 13,975,552 bytes（约 50 KB/s），全量约需十余小时，未全下；本地为标签、清单和 250KB 格式样例"),
    ("ode_diviner_gcp", "LRO DIVINER Global Cumulative Product (GCP) description", "PDS Geosciences Node ODE", "dataset_doc", "https://ode.rsl.wustl.edu/MArs/pagehelp/Content/Missions_Instruments/Lunar%20Reconnaissance%20Orbiter%20(LRO)/DIVINER/GCP.htm", "data/raw/docs/ode_diviner_gcp.html", "captured", "GCP 字段与来源说明"),
    ("iau_gazetteer_downloads", "IAU/USGS Gazetteer of Planetary Nomenclature — GIS Downloads", "IAU / USGS Astrogeology", "dataset", "https://planetarynames.wr.usgs.gov/GIS_Downloads", "data/raw/docs/planetarynames_gis.html", "captured", "命名与坐标权威来源；名称会更新（例如 Pluto 的 Belton Regio）"),
    *[(f"iau_{t.lower()}_nomenclature", f"{t} nomenclature center points", "IAU / USGS Astrogeology", "dataset", f"https://asc-planetarynames-data.s3.us-west-2.amazonaws.com/{t}_nomenclature_center_pts.zip", f"data/raw/iau_nomenclature/{t}_nomenclature_center_pts.zip", "captured", f"IAU 命名点位 Shapefile/DBF（抓取日 2026-12-21）") for t in ["MERCURY", "VENUS", "MOON", "MARS", "PLUTO"]],
    ("iau_wgccre_2015", "Report of the IAU WGCCRE: 2015", "IAU / USGS", "standard", "https://doi.org/10.1007/s10569-017-9805-5", "", "cited", "行星坐标/自转模型推荐；气态巨行星经度体系与坐标约定需区分"),
    ("naif_spice", "NAIF SPICE Toolkit & generic PCK kernels", "NASA NAIF / JPL", "tool", "https://naif.jpl.nasa.gov/naif/", "", "cited", "离线航天历表与行星自转模型；生产管线使用 SPICE 生成紧凑星历包"),
    ("noaa_swpc_alerts", "SWPC alerts.json", "NOAA SWPC", "live_api", "https://services.swpc.noaa.gov/products/alerts.json", "data/raw/live_api/swpc_alerts.json", "captured", "空间天气告警；41 条快照（2026-12-21）"),
    ("noaa_swpc_scales", "SWPC noaa-scales.json", "NOAA SWPC", "live_api", "https://services.swpc.noaa.gov/products/noaa-scales.json", "data/raw/live_api/swpc_scales.json", "captured", "R/S/G 当前与未来三天等级"),
    ("noaa_swpc_xray", "GOES primary X-ray flux (1 day)", "NOAA SWPC", "live_api", "https://services.swpc.noaa.gov/json/goes/primary/xrays-1-day.json", "data/raw/live_api/swpc_xray_1day.json", "captured", "X 射线通量时序；用于太阳耀斑/辐射提示"),
    ("noaa_swpc_explanation", "NOAA Space Weather Scales", "NOAA SWPC", "reference", "https://www.swpc.noaa.gov/noaa-scales-explanation", "data/raw/docs/noaa_scales_explanation.html", "captured", "R/S/G 等级含义"),
    ("noaa_swpc_data_access", "SWPC Data Access", "NOAA SWPC", "reference", "https://www.swpc.noaa.gov/content/data-access", "", "fetched_online", "服务基址与 JSON/文本/归档入口"),
    ("open_meteo_forecast_docs", "Open-Meteo Weather Forecast API docs", "Open-Meteo", "docs", "https://open-meteo.com/en/docs", "data/raw/docs/open_meteo_forecast_docs.html", "captured", "地球实时预报字段与分层参数"),
    ("open_meteo_air_quality_docs", "Open-Meteo Air Quality API docs", "Open-Meteo / CAMS", "docs", "https://open-meteo.com/en/docs/air-quality-api", "data/raw/docs/open_meteo_air_quality_docs.html", "captured", "us_aqi/european_aqi；免费非商业 <10,000 次/日；CAMS 署名"),
    ("open_meteo_terms", "Open-Meteo Terms", "Open-Meteo", "license", "https://open-meteo.com/en/terms", "data/raw/docs/open_meteo_terms.html", "captured", "商业发布需购买商业许可"),
    ("open_meteo_shenzhen_forecast", "Open-Meteo sample forecast — Shenzhen", "Open-Meteo", "sample_data", "https://api.open-meteo.com/v1/forecast?latitude=22.5431&longitude=114.0579", "data/raw/earth_openmeteo/shenzhen_forecast.json", "captured", "2026-12-21 本地快照，示例解析"),
    ("open_meteo_shenzhen_aq", "Open-Meteo sample air quality — Shenzhen", "Open-Meteo / CAMS", "sample_data", "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=22.5431&longitude=114.0579", "data/raw/earth_openmeteo/shenzhen_air_quality.json", "captured", "us_aqi=75, pm2_5=32.0（快照）"),
    ("open_meteo_geocoding_sample", "Open-Meteo sample geocoding — Shenzhen", "Open-Meteo", "sample_data", "https://geocoding-api.open-meteo.com/v1/search?name=Shenzhen&count=3&language=zh&format=json", "data/raw/earth_openmeteo/geocoding_shenzhen.json", "captured", "地球地点搜索接口示例"),
    ("aosp_packages_apps", "AOSP packages/apps repository listing", "Android Open Source Project", "platform_evidence", "https://android.googlesource.com/platform/packages/apps/", "", "fetched_online", "AOSP 自带应用列表无 Weather 应用"),
    ("google_weather_guide_9to5", "Google Weather guide (Pixel Weather / Google Weather app going away)", "9to5Google", "platform_evidence", "https://9to5google.com/guides/google-weather/", "data/raw/docs/9to5google_google_weather_guide.html", "captured", "Pixel Weather 为 Pixel 专属；非 Pixel 的 Google Weather 全屏界面逐步被 Search 替代"),
    ("google_weather_deprecated_aa", "Android's Weather 'app' is going away", "Android Authority", "platform_evidence", "https://www.androidauthority.com/google-android-weather-app-deprecated-3643128/", "data/raw/docs/androidauthority_google_weather_deprecated.html", "captured", "2026-02 报道：Google Weather 快捷入口转向搜索页；Pixel Weather 不受影响"),
    ("m3_expressive", "Start building with Material 3 Expressive", "Material Design 3", "design", "https://m3.material.io/blog/building-with-m3-expressive/", "data/raw/docs/m3_expressive.html", "captured", "M3 Expressive 组件、动效与个性化设计语言"),
    ("android_compose_glance", "Create an app widget with Glance", "Android Developers", "docs", "https://developer.android.com/develop/ui/compose/glance/create-app-widget", "data/raw/docs/android_glance_app_widget.html", "captured", "桌面小组件原生方案；原站 developer.android.com 超时，改由 developer.android.google.cn 镜像抓取同页"),
    ("android_workmanager", "WorkManager persistent work", "Android Developers", "docs", "https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work", "data/raw/docs/android_workmanager_define_work.html", "captured", "周期同步最低间隔 15 分钟；由 developer.android.google.cn 镜像抓取"),
    ("giant_planet_review_mdpi", "Mid-Infrared Observations of the Giant Planets", "MDPI Remote Sensing 15(7):1811", "paper", "https://www.mdpi.com/2072-4292/15/7/1811", "data/raw/papers/mdpi_rs15_7_1811.html", "captured", "四颗巨行星温度-气压-纬度结构综述；全文 HTML 已落盘"),
    ("jupiter_cirs_2012", "Emitted Power of Jupiter Based on Cassini CIRS and VIMS Observations", "NASA NTRS", "paper", "https://ntrs.nasa.gov/api/citations/20120015975/downloads/20120015975.pdf", "", "fetched_online", "木星有效温度/辐射的南北不对称与小尺度结构"),
    ("saturn_seasonal_review", "Saturn's seasonally changing atmosphere: thermal structure, composition and aerosols", "arXiv:1510.05690", "paper", "https://arxiv.org/pdf/1510.05690.pdf", "data/raw/papers/saturn_seasonal_atmosphere_arxiv1510.05690.pdf; data/raw/papers/saturn_seasonal_atmosphere_arxiv1510.05690.html", "captured", "土星季节热响应滞后于太阳辐射、1 mbar 夏极可比冬极暖约 40 K；PDF+arXiv HTML 全文已落盘"),
    ("neptune_alma_2025", "Latitudinal variations in Neptune's temperature profile observed with ALMA", "Astronomy & Astrophysics", "paper", "https://www.aanda.org/articles/aa/pdf/forth/aa57802-25.pdf", "", "fetched_online", "海王星 300–600 mbar 南极冷层约 45 K 异常"),
    ("vira_seiff_1985", "Models of the structure of the atmosphere of Venus from the surface to 100 kilometers altitude (VIRA)", "Advances in Space Research 5(11)", "paper", "https://doi.org/10.1016/0273-1177(85)90197-8", "", "cited", "金星 VIRA 标准高度剖面；0 km 737 K/92 bar，50 km 约 350 K/1 bar，60 km 约 236–263 K"),
    ("venus_radio_occultation", "Thermal structure of the Venusian atmosphere from the sub-cloud region to the mesosphere as observed by radio occultation", "Scientific Reports 10:3448", "paper", "https://doi.org/10.1038/s41598-020-59278-8", "", "fetched_online", "VIRA/VIRA-2 对比；云层 48–70 km；冷环约 65° 纬度、65 km 高度"),
    ("mars_ames_2018_gds", "Simulation of the 2018 Global Dust Storm on Mars Using the NASA Ames Mars GCM", "arXiv:1908.02453", "paper", "https://arxiv.org/pdf/1908.02453.pdf", "data/raw/papers/mars_ames_2018_gds_arxiv.pdf", "captured", "MY34 全球尘暴：Ls~181° 起、~250° 结束，约 110 sol；Chryse/Acidalia 等起沙区"),
    ("mars_dust_climatology_2014", "Eight-year Climatology of Dust Optical Depth on Mars", "arXiv:1409.4841 (Montabone et al.)", "paper", "https://arxiv.org/html/1409.4841v1", "data/raw/papers/mars_dust_climatology_2014.html", "captured", "TES/THEMIS/MCS 柱尘光学厚度气候态；为 MCD 尘场景提供输入"),
    ("mars_global_dust_storm_2018_ntrs", "The Mars Global Dust Storm of 2018", "NASA NTRS 20190027303", "paper", "https://ntrs.nasa.gov/api/citations/20190027303/downloads/20190027303.pdf", "data/raw/papers/notes/mars_gds_2018_ntrs_excerpt.md", "captured_excerpt", "已记录全球尘暴全部落在 Ls 185°–315°；MY34 时间线：5月底 Ls185° 起沙、6/12 Ls192° 到 Gale τ=8.5、6/20 Ls197° 绕火一周、Opportunity τ>10.7、峰值略晚于 Ls200°、衰减时标 43 sol（44 地球日）、9月中 Ls250° 回归气候态；原文 PDF 403，仅本地摘录"),
    ("mars_atmosphere_annual_review", "Spacecraft Observations of the Martian Atmosphere", "Annual Review of Earth and Planetary Sciences", "paper", "https://www.annualreviews.org/doi/pdf/10.1146/annurev.earth.36.031207.124334", "", "fetched_online", "近日季 Ls 180–360° 温暖多尘；远日季 Ls 0–180° 冷、多水冰云；区域沙尘暴偏好 Ls~225° 与 315°"),
    # --- v0.2 第二轮交叉审计（2026-12-21）补抓 ---
    ("mcd_v6_1_millour_2022", "The Mars Climate Database, Version 6.1 (7th Mars Atmosphere workshop oral)", "LMD / HAL", "model", "https://insu.hal.science/insu-03690100/file/oral_Millour_Ehouarn.pdf", "data/raw/papers/notes/mcd_v6_1_millour_2022_excerpt.md", "captured_excerpt", "MCD v6.1 介绍：免费但需在线表格申请（freely available upon request via an online form）；变量、4 尘情景、v6.1 改进（InSight 气压参考、每日尘光学厚度、坡面/坡风）；HAL PDF 被反爬拦截，仅本地笔记摘录"),
    ("mcd_v6_1_mars2024", "The Mars Climate Database, MCD Version 6.1 (Tenth International Conference on Mars, 3144)", "USRA / LMD", "model", "https://www.hou.usra.edu/meetings/tenthmars2024/pdf/3144.pdf", "data/raw/papers/notes/mcd_v6_1_mars2024_excerpt.md", "captured_excerpt", "MCD v6.1 于 2022-12 发布；400+ 团队、600+ 论文；对 VL1/VL2/InSight/Perseverance/TES/MCS/EMIRS 的验证清单；USRA PDF 403，仅本地笔记摘录"),
    ("mcd_usage_arxiv2410_00066v2", "Seasonal Performance Evaluation of a Hybrid PV-Wind-Battery Power System for a Mars Base (arXiv:2410.00066v2)", "arXiv", "paper", "https://arxiv.org/html/2410.00066v2", "data/raw/docs/arxiv_2410.00066v2_mcd_usage.html", "captured", "第三方论文（不是 MCD 官方文档）：使用 MCD 数据评估火星基地能源；可用于交叉核对 MCD 网格 5.625°×3.75°、每日约 12 次输出等描述"),
    ("meda_sol0001_calibrated_env", "Mars 2020 MEDA calibrated environment — Sol 1 sample products (ATS, PS, TIRS)", "NASA PDS Atmospheres Node / CAB", "live_api", "https://atmos.nmsu.edu/PDS/data/PDS4/Mars2020/mars2020_meda/data_calibrated_env/sol_0000_0089/sol_0001/", "data/raw/live_api/meda_sol0001/WE__0001___________CAL_ATS_________________P01.CSV; data/raw/live_api/meda_sol0001/WE__0001___________CAL_ATS_________________P01.xml; data/raw/live_api/meda_sol0001/WE__0001___________CAL_PS__________________P02.CSV; data/raw/live_api/meda_sol0001/WE__0001___________CAL_TIRS________________P04.CSV", "captured_sample", "ATS 1,795 行（LTST 15:27:28–15:56:34），五传感器均值 250.66–256.45 K；同索尔气压 PS 与 TIRS 样例各一份；TIRS 的 AIR_TEMP/GROUND_TEMP 语义待按 SIS 核对，暂不入模"),
    ("meda_sol1979_calibrated_ats", "Mars 2020 MEDA calibrated ATS — Sol 1979 (full sol, latest bundle)", "NASA PDS Atmospheres Node / CAB", "live_api", "https://atmos.nmsu.edu/PDS/data/PDS4/Mars2020/mars2020_meda/data_calibrated_env/sol_1860_1979/sol_1979/WE__1979___________CAL_ATS_________________P01.CSV", "data/raw/live_api/meda_sol1979/WE__1979___________CAL_ATS_________________P01.CSV; data/raw/live_api/meda_sol1979/WE__1979___________CAL_ATS_________________P01.xml", "captured", "50,331 行，LTST 1978 23:14:19→1979 23:14:29；五传感器均值最低 196.11 K（−77.0°C）@06:15:58、最高 256.83 K（−16.3°C）@14:08:05、平均 220.53 K（−52.6°C）；bundle 更新 2026-12-08"),
    ("meda_bundle_listings", "Mars 2020 MEDA calibrated/derived environment directory listings and inventory", "NASA PDS Atmospheres Node", "dataset_index", "https://atmos.nmsu.edu/PDS/data/PDS4/Mars2020/mars2020_meda/data_calibrated_env/", "data/raw/live_api/meda_bundle_sol_dirs_20261221.html; data/raw/live_api/meda_sol1860_1979_listing_20261221.html; data/raw/live_api/meda_derived_env_inventory_20261221.csv", "captured", "17 个 sol 分目录（sol_0000_0089 … sol_1860_1979），最新 sol_1979；目录索引写入 bundle 最后修改 2026-12-08；derived 清单 747,676 bytes"),
    ("nmc_china_alarm_snapshot", "国家气象中心（NMC）气象预警接口 findAlarm 快照", "中国气象局国家气象中心", "live_api", "https://www.nmc.cn/rest/findAlarm?pageNo=1&pageSize=20", "data/raw/live_api/nmc_alarm_snapshot.json", "captured", "2026-12-21 12:5x 快照：code=0，total_count=784，totalPage=40（pageSize=20），返回 20 条；含省/市/县三级橙黄蓝红统计；作为地球官方预警源候选，生产接入前需核对使用条款"),
    ("android_compose_animation_guide", "Quick guide to Animations in Compose", "Android Developers", "docs", "https://developer.android.com/develop/ui/compose/animation/quick-guide", "data/raw/docs/android_compose_animation_quick_guide.html", "captured", "Compose 动画快速指南；由 developer.android.google.cn 镜像抓取"),
    ("android_compose_graphics_overview", "Graphics in Compose", "Android Developers", "docs", "https://developer.android.com/develop/ui/compose/graphics/draw/overview", "data/raw/docs/android_compose_graphics_draw_overview.html", "captured", "Compose Canvas/绘制能力（小时曲线、罗盘、仪表盘、Sheet 自绘要用）；由 developer.android.google.cn 镜像抓取"),
    ("vasavada_1999_mercury_moon", "Near-Surface Temperatures on Mercury and the Moon and the Stability of Polar Ice Deposits", "Icarus 141:179–193 / UCLA Diviner", "paper", "https://luna1.diviner.ucla.edu/~dap/pubs/019.pdf", "data/raw/papers/notes/vasavada_1999_excerpt.md", "captured_excerpt", "水星/月球两层月壤热模型参数：顶层 2cm、kc=9.22e-4、χ=1.48；底层 kc=9.3e-3、χ=0.073；反照率 0.10、发射率 0.95；水星太阳日 176 地球日；极区 PSR 冰稳定（水星 10°、月球 13°）；原文 PDF 未落盘，本地笔记摘录"),
    ("paige_2013_mercury_polar", "Thermal Stability of Volatiles in the North Polar Region of Mercury", "Science 339:300–303", "paper", "https://www.science.org/doi/10.1126/science.1231106", "data/raw/papers/notes/paige_2013_excerpt.md", "captured_excerpt", "基于 MESSENGER 地形的水星北极热模型与雷达亮区吻合；102 K 时 1 m 水冰升华约 1 Gyr、210 K 约 35 天；黄赤交角仅 2.04±0.08 arcmin；原文 PDF 403，本地笔记摘录"),
    ("xiaomi_weather_user_screenshots", "小米天气 App 参考截图（用户提供 7 张，1200×2608，内部设计参考）", "用户提供 / 版权归小米或原应用方", "design_reference", "user-provided screenshots (2026-12-21)", "docs/ui_reference/xiaomi_weather/01_home.png; docs/ui_reference/xiaomi_weather/02_hourly_details.png; docs/ui_reference/xiaomi_weather/03_cards_life.png; docs/ui_reference/xiaomi_weather/04_city_manage.png; docs/ui_reference/xiaomi_weather/05_city_search.png; docs/ui_reference/xiaomi_weather/06_15day.png; docs/ui_reference/xiaomi_weather/07_hourly_nextday.png", "captured_user_reference", "仅内部 UI 需求对照，不随 APK/应用商店/公开仓库分发；观察记录见 docs/ui_reference/README.md；对应设计规范见 00 文档 2.2–2.5"),
    # --- v0.3 第三轮数据补全（2026-12-21，VPN 开启）---
    ("mcd_python_v62_web_interface", "Mars Climate Database v6.2: The Web Interface（页面人工摘录）", "LMD/CNRS (Mars Climate Database)", "model", "https://www-mars.lmd.jussieu.fr/mcd_python/", "data/raw/docs/mcd_python_v62_web_interface_notes.md", "captured_excerpt", "web_fetch 2026-12-21 实测在线：标题 v6.2；完整变量表、Ls+LT / Earth UTC 时间坐标、lat/lon/alt 空间坐标、11 个航天器预设、climatology/dust storm/warm/cold/MY24–MY37 情景、绘图选项；未提交表单、未下载原始格点"),
    ("mcd_v61_user_manual", "Mars Climate Database v6.1 User Manual（前段摘录）", "LMD/CNRS / ESTEC Contract 4000128572/19/NL/AS", "model", "https://www-mars.lmd.jussieu.fr/mars/info_web/user_manual_6.1.pdf", "data/raw/docs/mcd_user_manual_v61_excerpt.md", "captured_excerpt", "2022-10；水平网格 5.625°×3.75°、地表至约 300 km、每日 12 次×12 火星月=每格点 144 典型时刻；20 情景（climatology/cold/warm/dust storm τ=5 仅 Ls 180–360°/MY24–MY35）；完整安装约 45 GB；NetCDF + Fortran CALL_MCD 与 C/C++/Python/IDL/Matlab/Scilab 接口；原文 PDF 未落盘，本地为人工摘录"),
    ("mcd_info_web_docs", "Martian Climate Database Documentation（info_web 页面摘录）", "LMD/CNRS", "model", "http://www-mars.lmd.jussieu.fr/mars/info_web/index.html", "data/raw/docs/mcd_python_v62_web_interface_notes.md", "captured_excerpt", "官方文档页：MCD 可免费分发用于工程与科研；引用要求 Forget et al. 1999 + Millour et al. 2018 及各变量专项文献；链接 user_manual_6.1 / ddd_MCD_v6.1 / validation_doc_v6.1（本轮未落盘三份 PDF 原文件）"),
    ("mcd_v6_1_millour_2024_usra3144_pdf", "The Mars Climate Database, MCD Version 6.1 (Tenth International Conference on Mars, 3144) — PDF", "USRA / LMD", "model", "https://www.hou.usra.edu/meetings/tenthmars2024/pdf/3144.pdf", "data/raw/papers/mcd_v6_1_millour_2024_usra3144.pdf", "captured", "经本机 Clash 代理（127.0.0.1:7897）下载成功，298,369 bytes，%PDF 校验通过；MCD v6.1 发布 2022-12、400+ 团队/600+ 论文与验证清单"),
    ("mcd_v5_3_millour_esa_pdf", "The Mars Climate Database (MCD) version 5.3 — PDF", "ESA / LMD", "model", "https://www.cosmos.esa.int/documents/1499429/1583871/Millour_E.pdf", "data/raw/papers/mcd_v5_3_millour.pdf", "captured", "经本机 Clash 代理下载成功，377,499 bytes，%PDF 校验通过；MCD 版本演进与验证背景"),
    ("meda_calibrated_env_inventory", "Mars 2020 MEDA calibrated environment — collection inventory CSV", "NASA PDS Atmospheres Node", "dataset_index", "https://atmos.nmsu.edu/PDS/data/PDS4/Mars2020/mars2020_meda/data_calibrated_env/collection_meda_data_calibrated_env_inventory.csv", "data/raw/live_api/collection_meda_data_calibrated_env_inventory.csv", "captured", "1,142,900 bytes；11,429 条产品行，1,862 个不同 sol（1–1979），ATS 1,861、PS 1,861、RDS 1,860、TIRS 1,859、WS 265"),
    # --- C11 环境折算字段来源 ---
    ("nasa_factsheet_sun", "Sun Fact Sheet", "NASA NSSDC", "reference", f"{NA}/sunfact.html", "", "cited", "太阳表面重力 274 m/s²、赤道自转 25.38 天"),
    ("jpl_sat_phys_par", "Planetary Satellite Physical Parameters", "NASA/JPL Solar System Dynamics", "reference", "https://ssd.jpl.nasa.gov/sats/phys_par/", "", "cited", "Titan/Io/Europa/Enceladus/Triton 等卫星表面重力与半径参数"),
    ("jpl_sat_elem", "Planetary Satellite Mean Orbital Elements", "NASA/JPL Solar System Dynamics", "reference", "https://ssd.jpl.nasa.gov/sats/elem/", "", "cited", "卫星公转周期与轨道要素（潮汐锁定卫星太阳日=公转周期）"),
    ("nasa_exoplanet_archive", "NASA Exoplanet Archive", "NASA / Caltech IPAC", "reference", "https://exoplanetarchive.ipac.caltech.edu/", "", "cited", "系外行星轨道周期参数（KELT-9b 1.481 d、WASP-76b 1.81 d、55 Cnc e 0.7365 d）"),
    # --- C12 概率校准与周期去伪一手文献（2026-12-26 核验；证据笔记见 docs/superpowers/specs/2026-12-25-c12-evidence-notes.md）---
    ("gravity2023_sgr_a_flares", "Polarimetry and Astrometry of NIR Flares as Event Horizon Scale, Dynamical Probes for the Mass of Sgr A* (arXiv:2307.11821)", "GRAVITY Collaboration / arXiv", "paper", "https://arxiv.org/abs/2307.11821", "", "cited", "Sgr A* 宁静态 10 倍亮耀发 1–2 次/天；Poisson 速率 1.0–2.0 /天依据"),
    ("fazio2018_sgr_a_flares", "Multiwavelength Light Curves of Two Remarkable Sagittarius A* Flares (ApJ 864, 58; DOI 10.3847/1538-4357/aad4a2)", "AAS / IOP / arXiv", "paper", "https://arxiv.org/abs/1807.07599", "", "cited", "5–10 mJy 亮态约 4–5 次/天，持续 0.5–2 h；无独立耀发态"),
    ("vonfellenberg2023_sgr_a", "General relativistic effects and the near-infrared and X-ray variability of Sgr A* I (A&A 669, L17; DOI 10.1051/0004-6361/202245575)", "ESO / A&A / arXiv", "paper", "https://arxiv.org/abs/2301.02558", "", "cited", "耀发指数响应 τ≈15 min；特征时标数十分钟"),
    ("matsumoto2020_sgr_a_hotspot", "The origin of hotspots around Sgr A*: orbital or pattern motion? (MNRAS 497, 2385; DOI 10.1093/mnras/staa2095)", "Oxford / MNRAS / arXiv", "paper", "https://arxiv.org/abs/2004.13029", "", "cited", "2018-07-22 耀发持续约 30 min"),
    ("witzel2018_sgr_a_variability", "Variability Timescale and Spectral Index of Sgr A* in the Near Infrared (ApJ 863, 15; DOI 10.3847/1538-4357/aace62)", "AAS / IOP / arXiv", "paper", "https://arxiv.org/abs/1806.00479", "", "cited", "相干时标 243 (+82/−57) min；PSD 低至 8.5 min 无可检测周期特征"),
    ("eht2025_m87_press", "New EHT Images Reveal Unexpected Polarization Flips at M87*", "Event Horizon Telescope Collaboration", "reference", "https://eventhorizontelescope.org/new-eht-images-reveal-unexpected-polarization-flips-at-m87", "", "cited", "2017 单向螺旋、2018 趋稳、2021 反向；证伪 7 天周期"),
    ("eht2025_m87_aa", "Horizon-scale variability of M87* from 2017–2021 EHT observations (A&A 704, A91; DOI 10.1051/0004-6361/202555855)", "EHT Collaboration / EDP Sciences", "paper", "https://doi.org/10.1051/0004-6361/202555855", "", "cited", "2017/2018/2021 多历元偏振；年际演化尺度"),
    ("palmer2005_sgr1806_giant_flare", "A giant γ-ray flare from the magnetar SGR 1806–20 (Nature 434, 1107; DOI 10.1038/nature03525)", "Nature / NASA Swift 托管 PDF", "paper", "https://swift.gsfc.nasa.gov/results/publist/Palmer_Nature_434_1107_2005.pdf", "", "cited", "2004-12-27 巨耀发；主尖峰约 0.5 s；尾巴约 50 个 7.56 s 脉冲周期"),
    ("hurley2005_sgr1806_giant_flare", "An exceptionally bright flare from SGR 1806–20 and the origins of short-duration γ-ray bursts (Nature 434, 1098; DOI 10.1038/nature03519)", "Nature", "paper", "https://doi.org/10.1038/nature03519", "", "cited", "同事件另一篇；Nature 页面反爬，经 Crossref 核验"),
    ("neutron_star_zoo_2025", "The zoo of isolated neutron stars (arXiv:2502.17652)", "arXiv", "paper", "https://arxiv.org/abs/2502.17652", "", "cited", "约 45 年仅 3 次银河系巨耀发（1979/1998/2004）；初始尖峰 0.1–0.2 s"),
    ("ridnaia2021_frb200428", "A peculiar hard X-ray counterpart of a Galactic fast radio burst (Nat Astron 5, 372; DOI 10.1038/s41550-020-01265-0)", "Nature Astronomy / arXiv", "paper", "https://arxiv.org/abs/2005.11178", "", "cited", "SGR J1935+2154 P≈3.24 s；FRB 200428 对应 2020-04-28；FRB 类似事件 0.007–0.04 /年/磁星"),
    ("pei2026_tcrb_recurrence", "When will T Coronae Borealis next erupt as a nova? Constraints from recurrence, orbital phase, and accretion-state evolution (arXiv:2607.15245)", "MNRAS Letters / arXiv", "paper", "https://arxiv.org/abs/2607.15245", "", "cited", "再发间隔 81.44/78.39/79.75 年，均值 79.86 年，sd 1.53 年；截至 2026-07-11 未爆发"),
    ("luna2026_tcrb_accretion", "Evolution of the recent high-accretion state of the recurrent nova T CrB (arXiv:2601.16190)", "A&A / arXiv", "paper", "https://arxiv.org/abs/2601.16190", "", "cited", "2025 年前后 T CrB 处于超活跃态；爆发前吸积变化"),
    ("tcrb_orbit_gaia2026", "The orbit of the recurrent nova T Coronae Borealis as seen by Gaia (arXiv:2612.35597)", "arXiv", "paper", "https://arxiv.org/abs/2612.35597", "", "cited", "2026-12-21 仍称 expected to erupt soon；P_orb≈227.6 d"),
    ("page2022_rs_oph", "The 2021 outburst of the recurrent nova RS Ophiuchi observed in X-rays by the Neil Gehrels Swift Observatory: a comparative study (arXiv:2205.03232)", "MNRAS / arXiv", "paper", "https://arxiv.org/abs/2205.03232", "", "cited", "Page et al. 2022；RS Oph 约每 15 年再发，范围 9–27 年；1985 前间隔 18 年"),
    ("fuchs2006_ss433", "SS 433: a phenomenon imitating a Wolf-Rayet star (arXiv:astro-ph/0512190)", "arXiv", "paper", "https://arxiv.org/abs/astro-ph/0512190", "", "cited", "Fuchs, Koch Miramond & Abraham 2006；P_orb=13.08 d；P_prec=162.375±0.011 d"),
    ("casares1992_v404", "A 6.5-day periodicity in the recurrent nova V404 Cygni implying the presence of a black hole (Nature 355, 614; DOI 10.1038/355614a0)", "Nature", "paper", "https://doi.org/10.1038/355614a0", "", "cited", "V404 Cyg 轨道 6.473±0.001 d；经 Crossref 核验"),
    ("brocksopp1999_cygx1", "An Improved Orbital Ephemeris for Cygnus X-1 (arXiv:astro-ph/9812077)", "arXiv", "paper", "https://arxiv.org/abs/astro-ph/9812077", "", "cited", "Cyg X-1 轨道 5.599829±0.000016 d"),
    ("steeghs2013_grs1915", "The not-so-massive black hole in the microquasar GRS1915+105 (arXiv:1304.1808)", "ApJ / arXiv", "paper", "https://arxiv.org/abs/1304.1808", "", "cited", "GRS 1915+105 轨道 33.85±0.16 d"),
    ("nssdc_joviansat", "Jovian Satellite Fact Sheet", "NASA NSSDC", "reference", "https://nssdc.gsfc.nasa.gov/planetary/factsheet/joviansatfact.html", "", "cited", "Io 1.769138 d；Europa 3.551181 d"),
    ("nssdc_saturniansat", "Saturnian Satellite Fact Sheet", "NASA NSSDC", "reference", "https://nssdc.gsfc.nasa.gov/planetary/factsheet/saturniansatfact.html", "", "cited", "Titan 15.945421 d；Enceladus 1.370218 d"),
    ("nssdc_neptuniansat", "Neptunian Satellite Fact Sheet", "NASA NSSDC", "reference", "https://nssdc.gsfc.nasa.gov/planetary/factsheet/neptuniansatfact.html", "", "cited", "Triton 5.876854 d（逆行）"),
    ("nasa_titan_facts", "Titan: Facts", "NASA Science", "reference", "https://science.nasa.gov/saturn/moons/titan/facts/", "", "cited", "Titan 公转 15 天 22 小时；潮汐锁定同步自转"),
    ("nasa_exoplanet_tap_orbper", "NASA Exoplanet Archive pscomppars TAP 查询（KELT-9 b / WASP-76 b / 55 Cnc e 轨道周期）", "NASA / Caltech IPAC", "reference", "https://exoplanetarchive.ipac.caltech.edu/TAP/sync?query=select+pl_name,pl_orbper+from+pscomppars+where+pl_name+in+(%27WASP-76+b%27,%2755+Cnc+e%27,%27KELT-9+b%27)&format=csv", "", "cited", "KELT-9 b 1.4811235 d；WASP-76 b 1.809882 d；55 Cnc e 0.7365474 d"),
    ("hubble_hd189733b_blue", "Hubble spots azure blue planet (heic1312)", "ESA/Hubble", "reference", "https://esahubble.org/news/heic1312/", "", "cited", "HD 189733b 昼侧 >1000°C、玻璃雨推断与约 7000 km/h 风；深蓝散射"),
    ("nasa_hd189733b_blue", "NASA Hubble Finds a True Blue Planet", "NASA", "reference", "https://www.nasa.gov/news-release/nasa-hubble-finds-a-true-blue-planet/", "", "cited", "HD 189733b 昼侧近 2000°F、玻璃雨可能侧向降落与约 4500 mph 风"),
    ("k2_141b_mnras2020", "Modelling the atmosphere of lava planet K2-141b: implications for low- and high-resolution spectroscopy", "MNRAS / Oxford Academic", "paper", "https://academic.oup.com/mnras/article/499/4/4605/5948140", "", "cited", "K2-141b 岩雨与岩浆洋循环；风速模拟可达约 1.75–2.3 km/s（约 6,300–8,300 km/h）"),
    ("k2_141b_mcgill_release", "Supersonic winds and rocky rains forecasted on a lava planet (K2-141b)", "McGill University", "reference", "https://www.mcgill.ca/channels/fr/channels/news/vents-supersoniques-et-pluies-de-roches-un-cocktail-meteo-sur-une-planete-de-lave-325719", "", "cited", "K2-141b 岩雨、约 100 km 深岩浆洋与超过 5,000 km/h（约 1.4 km/s）的超音速风新闻稿"),
    ("k2_141b_aanda2022", "K2 and Spitzer phase curves of the rocky ultra-short-period planet K2-141 b hint at a tenuous rock vapor atmosphere", "Astronomy & Astrophysics", "paper", "https://www.aanda.org/articles/aa/full_html/2022/08/aa42912-21/aa42912-21.html", "", "cited", "K2-141b 相位曲线昼侧温度约 2049 K；轨道约 0.28 天"),
    ("nasa_k2_141b_discovery", "Discovery alert! Iron-massive super Earth (K2-141b)", "NASA Science", "reference", "https://exoplanets.nasa.gov/news/1480/discovery-alert-iron-massive-super-earth/", "", "cited", "K2-141b 发现于 2018-01-18，K2 任务超短周期岩质行星"),
    ("chandra_crab_pulsar", "Observatories Combine to Crack Open the Crab Nebula", "NASA Chandra X-ray Observatory", "reference", "https://chandra.harvard.edu/blog/node/643", "", "cited", "Crab 脉冲星自转 33 ms"),
    ("russell2016_ceres", "Dawn arrives at Ceres: Exploration of a small, volatile-rich world (Science 353, 1008; DOI 10.1126/science.aaf4219)", "Science / AAAS", "paper", "https://doi.org/10.1126/science.aaf4219", "", "cited", "Ceres 自转 9.074170±0.000001 h"),
    ("nasa_mars_dust_fact_fiction", "The Fact and Fiction of Martian Dust Storms", "NASA", "reference", "https://www.nasa.gov/solar-system/the-fact-and-fiction-of-martian-dust-storms/", "", "cited", "Once every three Mars years (about 5 ½ Earth years), on average"),
    ("nasa_astrobiology_mars_dust", "Forecasting Martian Dust Storms", "NASA Astrobiology", "reference", "https://astrobiology.nasa.gov/news/forecasting-martian-dust-storms/", "", "cited", "roughly every five and a half years (every three martian years)"),
    ("nasa_earthobs_dusty_differences", "Dusty Differences Between Mars and Earth", "NASA Science Earth Observatory", "reference", "https://science.nasa.gov/earth/earth-observatory/dusty-differences-between-mars-and-earth-149926/", "", "cited", "every three to four Mars years (six to eight Earth years)"),
]


_meda_json = ROOT / "data" / "processed" / "meda_seasonal_samples.json"
if _meda_json.exists():
    import json as _json
    for _s in _json.loads(_meda_json.read_text(encoding="utf-8")).get("samples", []):
        _local = "; ".join(p for p in [_s.get("local_csv"), _s.get("local_xml")] if p)
        _fm = _s.get("five_sensor_mean") or {}
        ROWS.append((
            f"meda_seasonal_sol_{_s['sol']:04d}_calibrated_ats",
            f"Mars 2020 MEDA calibrated ATS — Sol {_s['sol']} ({_s.get('range')} range midpoint sample)",
            "NASA PDS Atmospheres Node / CAB",
            "live_api",
            _s.get("csv_url") or _s.get("pds_sol_url"),
            _local,
            "captured",
            f"{_s.get('rows')} 行；五传感器均值 {_fm.get('avg_k')} K（min {_fm.get('min_k')} K @{_fm.get('min_time_ltst')}，max {_fm.get('max_k')} K @{_fm.get('max_time_ltst')}，日较差 {_fm.get('diurnal_range_k')} K）；CSV SHA-256 记录于 meda_seasonal_samples.json；为校验用均值聚合，非官方 2 m 气温产品",
        ))


def sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def main() -> None:
    out = ROOT / "data" / "sources_manifest.csv"
    total_bytes = 0
    with out.open("w", encoding="utf-8-sig", newline="") as f:
        w = csv.writer(f)
        w.writerow(["id", "title", "publisher", "category", "url", "accessed_date", "local_path", "bytes", "sha256", "capture_status", "notes"])
        for sid, title, pub, cat, url, local, status, notes in ROWS:
            paths = [p.strip() for p in local.split(";") if p.strip()]
            sizes, hashes = [], []
            for rel in paths:
                p = ROOT / rel
                if not p.exists():
                    raise FileNotFoundError(f"{sid}: {rel}")
                sizes.append(str(p.stat().st_size))
                hashes.append(sha256(p))
                total_bytes += p.stat().st_size
            w.writerow([sid, title, pub, cat, url, ACCESSED, local, ",".join(sizes), ",".join(hashes), status, notes])
    print(f"wrote {out} with {len(ROWS)} sources; hashed local bytes={total_bytes:,}")


if __name__ == "__main__":
    main()